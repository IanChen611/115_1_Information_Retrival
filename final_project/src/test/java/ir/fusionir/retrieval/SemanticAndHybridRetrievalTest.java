package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.experiment.ExperimentConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SemanticAndHybridRetrievalTest {

    @TempDir
    Path tempDir;

    @Test
    void semanticRetrievalRanksExactCosineAppliesPrefixAndCachesEmbeddings() throws IOException {
        List<Dataset.Document> corpus = List.of(
                new Dataset.Document("doc_b", "", "cell biology"),
                new Dataset.Document("doc_a", "", "biology"),
                new Dataset.Document("doc_c", "", "astronomy")
        );
        AtomicInteger encodeCalls = new AtomicInteger();
        FakeEncoder encoder = new FakeEncoder(encodeCalls, 10);
        RetrievalMethod.PreparationContext ctx = context();

        try (SemanticRetrieval sem = new SemanticRetrieval(cfg -> encoder)) {
            RetrievalMethod.PreparationStats stats = sem.prepare(corpus, ctx);
            assertEquals("false", stats.metadata().get("semantic_cache_hit"));
            assertEquals(Set.of("semantic_encoder_init", "semantic_embeddings_build"),
                    stats.buildTimesNanos().keySet());
            assertEquals("1", stats.metadata().get("doc_truncated_count"));
            assertEquals(3, encodeCalls.get());

            RetrievalMethod.Ranking ranking = sem.retrieve("biology", 10);
            assertEquals(List.of("doc_a", "doc_b", "doc_c"),
                    ranking.hits().stream().map(RetrievalMethod.Hit::documentId).toList());
            assertTrue(ranking.hits().get(0).score() > ranking.hits().get(2).score());
            assertEquals(1L, sem.queryTruncatedCount());
            sem.resetQueryTruncatedCount();
            assertEquals(0L, sem.queryTruncatedCount());
        }

        // 第二次應命中快取，不再重新編碼語料，且仍保留原本的 build 時間
        int callsBeforeSecondPrepare = encodeCalls.get();
        FakeEncoder encoder2 = new FakeEncoder(encodeCalls, 10);
        try (SemanticRetrieval sem2 = new SemanticRetrieval(cfg -> encoder2)) {
            RetrievalMethod.PreparationStats stats2 = sem2.prepare(corpus, ctx);
            assertEquals("true", stats2.metadata().get("semantic_cache_hit"));
            assertEquals(Set.of("semantic_encoder_init", "semantic_embeddings_build", "semantic_embeddings_load"),
                    stats2.buildTimesNanos().keySet());
            assertEquals(callsBeforeSecondPrepare, encodeCalls.get());
        }
    }

    @Test
    void hybridRetrievalComputesRrfAndPreservesSources() throws IOException {
        List<Dataset.Document> corpus = List.of(
                new Dataset.Document("d1", "", "alpha beta"),
                new Dataset.Document("d2", "", "alpha"),
                new Dataset.Document("d3", "", "gamma"),
                new Dataset.Document("d4", "", "delta")
        );

        RetrievalMethod fakeBm25 = new StubMethod(RetrievalMethod.Id.BM25, Map.of(
                "q1", List.of(new RetrievalMethod.Hit("d1", 5.0), new RetrievalMethod.Hit("d2", 3.0)),
                "empty", List.of()
        ));
        RetrievalMethod fakeSemantic = new StubMethod(RetrievalMethod.Id.SEMANTIC, Map.of(
                "q1", List.of(new RetrievalMethod.Hit("d2", 0.9), new RetrievalMethod.Hit("d3", 0.8)),
                "empty", List.of()
        ));

        try (HybridRetrieval hybrid = new HybridRetrieval(fakeBm25, fakeSemantic, 60, 100)) {
            hybrid.prepare(corpus, context());

            // d2: rank 2 in BM25 + rank 1 in Semantic -> 1/62 + 1/61
            // d1: rank 1 in BM25 only -> 1/61
            // d3: rank 2 in Semantic only -> 1/62
            RetrievalMethod.Ranking ranking = hybrid.retrieve("q1", 10);
            assertEquals(3, ranking.hits().size());
            assertEquals("d2", ranking.hits().get(0).documentId());
            assertEquals(1.0 / 62.0 + 1.0 / 61.0, ranking.hits().get(0).score(), 1e-12);
            assertEquals("d1", ranking.hits().get(1).documentId());
            assertEquals(1.0 / 61.0, ranking.hits().get(1).score(), 1e-12);
            assertEquals("d3", ranking.hits().get(2).documentId());
            assertEquals(1.0 / 62.0, ranking.hits().get(2).score(), 1e-12);

            assertEquals(2, ranking.sources().size());
            assertEquals(RetrievalMethod.Id.BM25, ranking.sources().get(0).method());
            assertEquals(RetrievalMethod.Id.SEMANTIC, ranking.sources().get(1).method());

            assertTrue(hybrid.retrieve("empty", 10).hits().isEmpty());
        }
    }

    private RetrievalMethod.PreparationContext context() {
        Path cacheDir = tempDir.resolve("cache");
        ExperimentConfig config = new ExperimentConfig(
                tempDir, DatasetLoader.Split.TEST, cacheDir,
                "fake-model", tempDir.resolve("m.onnx"), tempDir.resolve("tok.json"),
                ExperimentConfig.DEFAULT_QUERY_PREFIX, 512, 2, 1, 1,
                true, false, true,
                100, 10, 60, 100, 1, 0, 42L, false, "-Xmx1g", null
        );
        return new RetrievalMethod.PreparationContext(config, cacheDir);
    }

    private static final class FakeEncoder implements TextEncoder {
        private final AtomicInteger calls;
        private final int truncateThreshold;
        private long truncated;

        FakeEncoder(AtomicInteger calls, int truncateThreshold) {
            this.calls = calls;
            this.truncateThreshold = truncateThreshold;
        }

        @Override
        public float[] encode(String text) {
            calls.incrementAndGet();
            if (text.length() > truncateThreshold) {
                truncated++;
            }
            boolean isBio = text.contains("biology");
            float[] v = isBio ? new float[]{1.0f, 0.0f} : new float[]{0.0f, 1.0f};
            return v;
        }

        @Override
        public float[][] encodeBatch(List<String> texts) {
            float[][] out = new float[texts.size()][];
            for (int i = 0; i < texts.size(); i++) {
                out[i] = encode(texts.get(i));
            }
            return out;
        }

        @Override
        public int dimension() {
            return 2;
        }

        @Override
        public long truncatedCount() {
            return truncated;
        }

        @Override
        public void resetTruncatedCount() {
            truncated = 0;
        }

        @Override
        public String fingerprint() {
            return "fake-encoder-v1";
        }

        @Override
        public Map<String, Long> modelArtifactSizesBytes() {
            return Map.of("semantic_model", 1024L);
        }

        @Override
        public void close() {
        }
    }

    private record StubMethod(Id id, Map<String, List<Hit>> responses) implements RetrievalMethod {
        @Override
        public PreparationStats prepare(List<Dataset.Document> corpus, PreparationContext context) {
            return PreparationStats.empty();
        }

        @Override
        public Ranking retrieve(String queryText, int topK) {
            List<Hit> hits = responses.getOrDefault(queryText, List.of());
            return new Ranking(hits.subList(0, Math.min(topK, hits.size())), List.of());
        }
    }
}
