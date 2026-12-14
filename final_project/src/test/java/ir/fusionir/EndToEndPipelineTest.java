package ir.fusionir;

import ir.fusionir.analysis.ResultAnalysis;
import ir.fusionir.dataset.Dataset;
import ir.fusionir.dataset.SciFactDatasetLoader;
import ir.fusionir.evaluation.TopKEvaluator;
import ir.fusionir.experiment.ExperimentResult;
import ir.fusionir.experiment.ExperimentRunner;
import ir.fusionir.retrieval.Bm25Retrieval;
import ir.fusionir.retrieval.HybridRetrieval;
import ir.fusionir.retrieval.RetrievalMethod;
import ir.fusionir.retrieval.SemanticRetrieval;
import ir.fusionir.retrieval.TextEncoder;
import ir.fusionir.retrieval.TfIdfRetrieval;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EndToEndPipelineTest {

    @TempDir
    Path tempDir;

    @Test
    void runsBenchmarkSavesCompareAndExportsReportsAndCharts() throws IOException {
        Path datasetDir = tempDir.resolve("scifact");
        Files.createDirectories(datasetDir.resolve("qrels"));
        Files.writeString(datasetDir.resolve("corpus.jsonl"), """
                {"_id": "d1", "title": "Aspirin Heart Study", "text": "Aspirin reduces myocardial infarction risk."}
                {"_id": "d2", "title": "Vitamin D Trial", "text": "Vitamin D does not prevent bone fractures."}
                {"_id": "d3", "title": "Insulin Signaling", "text": "Insulin regulates glucose uptake in muscle."}
                {"_id": "d4", "title": "Sleep Deprivation", "text": "Chronic sleep loss impairs memory."}
                """, StandardCharsets.UTF_8);

        Files.writeString(datasetDir.resolve("queries.jsonl"), """
                {"_id": "a_duplicate", "text": "  ASPIRIN   lowers heart attack risk  "}
                {"_id": "train_1", "text": "Insulin glucose uptake"}
                {"_id": "q1", "text": "Aspirin lowers heart attack risk"}
                {"_id": "q2", "text": "Vitamin D prevents fractures"}
                {"_id": "q3", "text": "Unrelated astrophysics topic"}
                """, StandardCharsets.UTF_8);

        Files.writeString(datasetDir.resolve("qrels/train.tsv"),
                "query-id\tcorpus-id\tscore\na_duplicate\td1\t1\nq2\td2\t1\ntrain_1\td3\t1\n",
                StandardCharsets.UTF_8);
        Files.writeString(datasetDir.resolve("qrels/test.tsv"),
                "query-id\tcorpus-id\tscore\nq1\td1\t1\nq2\td2\t1\nq3\td4\t1\n",
                StandardCharsets.UTF_8);

        Path labelsFile = tempDir.resolve("query_labels.tsv");
        Files.writeString(labelsFile,
                "query_id\tlabels\nq1\t專有術語或識別名\nq2\t否定或比較方向\n",
                StandardCharsets.UTF_8);

        Path configFile = tempDir.resolve("experiment.properties");
        Files.writeString(configFile, """
                dataset.dir=scifact
                dataset.split=TEST
                cache.dir=cache
                semantic.model.id=test-bge-stub
                semantic.model.path=missing_model.onnx
                semantic.tokenizer.path=missing_tok.json
                retrieval.top.k=10
                evaluation.cutoff=10
                hybrid.rrf.k=60
                hybrid.candidate.depth=10
                benchmark.rounds=2
                benchmark.warmup.queries=1
                benchmark.seed=42
                benchmark.isolated.jvm=false
                analysis.query.labels=query_labels.tsv
                """, StandardCharsets.UTF_8);

        ExperimentRunner.MethodFactory factory = id -> switch (id) {
            case TF_IDF -> new TfIdfRetrieval();
            case BM25 -> new Bm25Retrieval();
            case SEMANTIC -> new SemanticRetrieval(cfg -> new KeywordVectorEncoder());
            case HYBRID -> new HybridRetrieval(
                    new Bm25Retrieval(),
                    new SemanticRetrieval(cfg -> new KeywordVectorEncoder()));
        };

        var loader = new SciFactDatasetLoader();
        var evaluator = new TopKEvaluator();
        var runner = new ExperimentRunner(
                loader,
                List.of(RetrievalMethod.Id.TF_IDF, RetrievalMethod.Id.BM25,
                        RetrievalMethod.Id.SEMANTIC, RetrievalMethod.Id.HYBRID),
                factory,
                evaluator);

        ExperimentResult result = runner.run(configFile);
        assertEquals(4, result.evaluation().perMethod().size());
        assertEquals(3 * 4 * 2, result.latencySamples().size());
        assertEquals("train_1", result.manifest().extra().get("warmup_query_ids"));
        assertTrue(result.manifest().trainTestOverlapNote().contains("idOverlap=1"));
        assertTrue(result.manifest().trainTestOverlapNote().contains("normalizedTextOverlap=2"));
        assertTrue(result.manifest().trainTestOverlapNote().contains("excluded=2"));

        Path runDir = tempDir.resolve("results/run-1");
        var analysis = new ResultAnalysis(loader, evaluator);
        analysis.save(result, runDir);
        assertEquals(-1, Files.mismatch(labelsFile, runDir.resolve("query_labels.tsv")));
        Files.writeString(labelsFile, "query_id\tlabels\nq1\tmodified\n");

        ByteArrayOutputStream compareBuf = new ByteArrayOutputStream();
        analysis.compare(runDir, "q1", new PrintStream(compareBuf, true, StandardCharsets.UTF_8));
        String compareOut = compareBuf.toString(StandardCharsets.UTF_8);
        assertTrue(compareOut.contains("Hybrid RRF Source Breakdown"));
        assertTrue(compareOut.contains("d1"));

        analysis.export(runDir);

        for (String expectedFile : List.of(
                "manifest.json", "rankings.jsonl", "latency.tsv", "costs.tsv", "query_labels.tsv",
                "per_query.tsv", "summary.tsv", "by_query_type.tsv", "cases.md",
                "charts/quality_comparison.png", "charts/ndcg_vs_p95_latency.png", "charts/query_type_delta.png")) {
            Path p = runDir.resolve(expectedFile);
            assertTrue(Files.isRegularFile(p), "缺少輸出檔案：" + expectedFile);
            assertTrue(Files.size(p) > 0, "輸出檔案為空：" + expectedFile);
        }

        byte[] pngHeader = Files.readAllBytes(runDir.resolve("charts/quality_comparison.png"));
        assertEquals((byte) 0x89, pngHeader[0]);
        assertEquals((byte) 'P', pngHeader[1]);
        assertEquals((byte) 'N', pngHeader[2]);
        assertEquals((byte) 'G', pngHeader[3]);

        String byType = Files.readString(runDir.resolve("by_query_type.tsv"), StandardCharsets.UTF_8);
        assertTrue(byType.contains("ALL"));
        assertTrue(byType.contains("專有術語或識別名"));
        assertTrue(byType.contains("UNLABELED"));

        // 驗證 --dataset-dir 覆寫（即使 manifest.json 內路徑改為不存在的舊路徑仍可 export）
        Path manifestFile = runDir.resolve("manifest.json");
        String origManifest = Files.readString(manifestFile, StandardCharsets.UTF_8);
        String movedManifest = origManifest.replace(
                datasetDir.toString().replace("\\", "\\\\"),
                "Z:\\\\nonexistent\\\\moved_scifact");
        Files.writeString(manifestFile, movedManifest, StandardCharsets.UTF_8);
        analysis.export(runDir, datasetDir);
        Files.writeString(manifestFile, origManifest, StandardCharsets.UTF_8);

        String costs = Files.readString(runDir.resolve("costs.tsv"), StandardCharsets.UTF_8);
        assertTrue(costs.contains("TF_IDF\tload_time_nanos\tlexical_index_load"));
        assertTrue(costs.contains("BM25\tcold_asset_build_time_nanos\tlexical_index_build"));
        assertTrue(costs.contains("SEMANTIC\tload_time_nanos\tsemantic_embeddings_load"));
        assertTrue(costs.contains("SEMANTIC\tinitialization_time_nanos\tsemantic_encoder_init"));
        assertTrue(costs.contains("HYBRID\tcold_asset_build_time_nanos\ttotal"));
        assertTrue(Files.readString(runDir.resolve("cases.md")).contains("RRF movement"));

        Files.writeString(runDir.resolve("query_labels.tsv"), "query_id\tlabels\nq1\tcorrupted\n");
        assertTrue(assertThrows(IOException.class, () -> analysis.export(runDir))
                .getMessage().contains("query_labels.tsv SHA-256"));

        Files.writeString(configFile, Files.readString(configFile).replace("warmup.queries=1", "warmup.queries=2"));
        assertTrue(assertThrows(IOException.class, () -> runner.run(configFile))
                .getMessage().contains("可用暖機查詢不足"));
    }

    @Test
    void stopsBeforePreparingRetrieversWhenWarmupDataIsMissing() throws IOException {
        Path config = Files.writeString(tempDir.resolve("experiment.properties"),
                "dataset.dir=scifact\nbenchmark.warmup.queries=1\n");
        var runner = new ExperimentRunner(
                (dir, split) -> new Dataset(List.of(), List.of(), List.of()),
                List.of(RetrievalMethod.Id.BM25),
                id -> { throw new AssertionError("Prepared retriever before validating warmup data"); },
                new TopKEvaluator());
        assertTrue(assertThrows(IOException.class, () -> runner.run(config))
                .getMessage().contains("train.tsv"));
    }

    private static final class KeywordVectorEncoder implements TextEncoder {
        @Override
        public float[] encode(String text) {
            String lower = text.toLowerCase();
            float[] v = new float[]{
                    (lower.contains("aspirin") || lower.contains("heart")) ? 1.0f : 0.1f,
                    (lower.contains("vitamin") || lower.contains("fracture")) ? 1.0f : 0.1f,
                    (lower.contains("insulin") || lower.contains("glucose")) ? 1.0f : 0.1f,
                    lower.contains("sleep") ? 1.0f : 0.1f
            };
            double norm = 0;
            for (float x : v) {
                norm += x * x;
            }
            norm = Math.sqrt(norm);
            for (int i = 0; i < v.length; i++) {
                v[i] /= (float) norm;
            }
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
            return 4;
        }

        @Override
        public long truncatedCount() {
            return 0;
        }

        @Override
        public void resetTruncatedCount() {
        }

        @Override
        public String fingerprint() {
            return "keyword-vector-v1";
        }

        @Override
        public Map<String, Long> modelArtifactSizesBytes() {
            return Map.of("semantic_model", 512L);
        }

        @Override
        public void close() {
        }
    }
}
