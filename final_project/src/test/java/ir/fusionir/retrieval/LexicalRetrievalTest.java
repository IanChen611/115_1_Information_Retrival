package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.experiment.ExperimentConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LexicalRetrievalTest {

    @TempDir
    Path tempDir;

    @Test
    void verifiesHandCalculatedTfIdfAndBm25ScoresAndTieBreaking() throws IOException {
        List<Dataset.Document> corpus = List.of(
                new Dataset.Document("d1", "", "alpha beta"),
                new Dataset.Document("d2", "", "alpha alpha gamma"),
                new Dataset.Document("d3", "", "delta")
        );
        RetrievalMethod.PreparationContext ctx = context();

        double idfAlphaTfidf = Math.log10(3.0 / 2.0);
        double idfBetaTfidf = Math.log10(3.0 / 1.0);
        double qNorm = Math.sqrt(idfAlphaTfidf * idfAlphaTfidf + idfBetaTfidf * idfBetaTfidf);
        double expectedTfidfD1 = 1.0;
        double d2Norm = Math.sqrt(Math.pow((1.0 + Math.log10(2.0)) * idfAlphaTfidf, 2)
                + Math.pow(idfBetaTfidf, 2));
        double expectedTfidfD2 = (idfAlphaTfidf * (1.0 + Math.log10(2.0)) * idfAlphaTfidf) / (d2Norm * qNorm);

        try (TfIdfRetrieval tfidf = new TfIdfRetrieval()) {
            RetrievalMethod.PreparationStats stats = tfidf.prepare(corpus, ctx);
            assertEquals("false", stats.metadata().get("lexical_cache_hit"));
            assertEquals(Set.of("lexical_index_build", "lexical_index_load"), stats.buildTimesNanos().keySet());

            RetrievalMethod.Ranking ranking = tfidf.retrieve("alpha beta", 10);
            assertEquals(2, ranking.hits().size());
            assertEquals("d1", ranking.hits().get(0).documentId());
            assertEquals(expectedTfidfD1, ranking.hits().get(0).score(), 1e-9);
            assertEquals("d2", ranking.hits().get(1).documentId());
            assertEquals(expectedTfidfD2, ranking.hits().get(1).score(), 1e-9);

            // 未知詞回傳空排名
            assertTrue(tfidf.retrieve("nonexistent", 10).hits().isEmpty());
        }

        // 第二次 prepare 應命中快取，且仍保留原本的 build 時間
        try (Bm25Retrieval bm25 = new Bm25Retrieval()) {
            RetrievalMethod.PreparationStats stats = bm25.prepare(corpus, ctx);
            assertEquals("true", stats.metadata().get("lexical_cache_hit"));
            assertEquals(Set.of("lexical_index_load", "lexical_index_build"), stats.buildTimesNanos().keySet());

            double bm25IdfAlpha = Math.log(1.0 + (3.0 - 2.0 + 0.5) / (2.0 + 0.5));
            double bm25IdfBeta = Math.log(1.0 + (3.0 - 1.0 + 0.5) / (1.0 + 0.5));
            double expectedBm25D1 = bm25IdfAlpha + bm25IdfBeta;
            double expectedBm25D2 = bm25IdfAlpha * (2.0 * 2.2) / (2.0 + 1.2 * (0.25 + 0.75 * 3.0 / 2.0));

            RetrievalMethod.Ranking ranking = bm25.retrieve("alpha beta", 10);
            assertEquals(2, ranking.hits().size());
            assertEquals("d1", ranking.hits().get(0).documentId());
            assertEquals(expectedBm25D1, ranking.hits().get(0).score(), 1e-9);
            assertEquals("d2", ranking.hits().get(1).documentId());
            assertEquals(expectedBm25D2, ranking.hits().get(1).score(), 1e-9);
        }
    }

    @Test
    void breaksTiesByLexicographicalDocumentId() throws IOException {
        List<Dataset.Document> corpus = List.of(
                new Dataset.Document("doc_b", "", "gene therapy"),
                new Dataset.Document("doc_a", "", "gene therapy"),
                new Dataset.Document("doc_10", "", "gene therapy")
        );
        try (Bm25Retrieval bm25 = new Bm25Retrieval()) {
            bm25.prepare(corpus, context());
            RetrievalMethod.Ranking ranking = bm25.retrieve("gene", 10);
            assertEquals(List.of("doc_10", "doc_a", "doc_b"),
                    ranking.hits().stream().map(RetrievalMethod.Hit::documentId).toList());
        }
    }

    private RetrievalMethod.PreparationContext context() {
        Path cacheDir = tempDir.resolve("cache");
        ExperimentConfig config = new ExperimentConfig(
                tempDir, DatasetLoader.Split.TEST, cacheDir,
                "fake", tempDir.resolve("m.onnx"), tempDir.resolve("tok.json"),
                ExperimentConfig.DEFAULT_QUERY_PREFIX, 512, 32, 1, 1,
                true, false, true,
                100, 10, 60, 100, 1, 0, 42L, false, "-Xmx1g", null
        );
        return new RetrievalMethod.PreparationContext(config, cacheDir);
    }
}
