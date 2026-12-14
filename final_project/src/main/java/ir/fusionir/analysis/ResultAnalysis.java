package ir.fusionir.analysis;

import com.fasterxml.jackson.databind.ObjectMapper;
import ir.fusionir.dataset.Dataset;
import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.dataset.SciFactDatasetLoader;
import ir.fusionir.evaluation.EvaluationReport;
import ir.fusionir.evaluation.Evaluator;
import ir.fusionir.evaluation.PairedBootstrap;
import ir.fusionir.experiment.ExperimentResult;
import ir.fusionir.experiment.RunManifest;
import ir.fusionir.retrieval.RetrievalMethod.Hit;
import ir.fusionir.retrieval.RetrievalMethod.Id;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;
import ir.fusionir.retrieval.RetrievalMethod.Ranking;
import ir.fusionir.retrieval.RetrievalMethod.SourceRanking;
import ir.fusionir.util.Hashing;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Writes raw runs and provides analysis commands over saved results. */
public record ResultAnalysis(DatasetLoader datasetLoader, Evaluator evaluator) {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public ResultAnalysis {
        Objects.requireNonNull(datasetLoader, "datasetLoader");
        Objects.requireNonNull(evaluator, "evaluator");
    }

    public void save(ExperimentResult result, Path runDirectory) throws IOException {
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(runDirectory, "runDirectory");
        Files.createDirectories(runDirectory);
        saveQueryLabels(runDirectory, result.manifest());

        MAPPER.writerWithDefaultPrettyPrinter()
                .writeValue(runDirectory.resolve("manifest.json").toFile(), result.manifest());

        try (BufferedWriter writer = Files.newBufferedWriter(
                runDirectory.resolve("rankings.jsonl"), StandardCharsets.UTF_8)) {
            for (QueryRanking qr : result.rankings()) {
                RankingRecord record = toRankingRecord(qr);
                writer.write(MAPPER.writeValueAsString(record));
                writer.newLine();
            }
        }

        try (BufferedWriter writer = Files.newBufferedWriter(
                runDirectory.resolve("latency.tsv"), StandardCharsets.UTF_8)) {
            writer.write("method\tquery_id\tround\telapsed_nanos");
            writer.newLine();
            for (ExperimentResult.LatencySample s : result.latencySamples()) {
                writer.write(s.method().name());
                writer.write('\t');
                writer.write(s.queryId());
                writer.write('\t');
                writer.write(Integer.toString(s.round()));
                writer.write('\t');
                writer.write(Long.toString(s.elapsedNanos()));
                writer.newLine();
            }
        }

        Map<String, Long> observedBuilds = new HashMap<>();
        for (ExperimentResult.MethodCost cost : result.methodCosts()) {
            cost.buildTimesNanos().forEach((key, nanos) -> {
                if (key.endsWith("_build")) {
                    observedBuilds.putIfAbsent(key, nanos);
                }
            });
        }
        try (BufferedWriter writer = Files.newBufferedWriter(
                runDirectory.resolve("costs.tsv"), StandardCharsets.UTF_8)) {
            writer.write("method\tmetric_type\tmetric_name\tvalue");
            writer.newLine();
            for (ExperimentResult.MethodCost cost : result.methodCosts()) {
                for (Map.Entry<String, Long> e : cost.buildTimesNanos().entrySet()) {
                    String name = e.getKey();
                    String timingType = name.endsWith("_load") ? "load_time_nanos"
                            : name.endsWith("_init") ? "initialization_time_nanos" : "build_time_nanos";
                    writeCostRow(writer, cost.method(), timingType, name, e.getValue());
                }
                writeColdAssetCosts(writer, cost, observedBuilds);
                for (Map.Entry<String, Long> e : cost.artifactSizesBytes().entrySet()) {
                    writeCostRow(writer, cost.method(), "artifact_size_bytes", e.getKey(), e.getValue());
                }
                writeCostRow(writer, cost.method(), "peak_process_memory_bytes",
                        "peak_working_set", cost.peakProcessMemoryBytes());
            }
        }
    }

    private static void saveQueryLabels(Path runDirectory, RunManifest manifest) throws IOException {
        String expected = manifest.extra().get("query_labels_sha256");
        if (expected == null) {
            return;
        }
        Path target = runDirectory.resolve("query_labels.tsv");
        if (Files.exists(target)) {
            verifyHash(target, expected, "query_labels.tsv");
            return;
        }
        byte[] bytes = Files.readAllBytes(Path.of(manifest.queryLabelsPath()));
        if (!expected.equals(Hashing.sha256Hex(bytes))) {
            throw new IOException("實驗期間 query_labels.tsv 已變更");
        }
        Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
    }

    private static void writeColdAssetCosts(
            BufferedWriter writer, ExperimentResult.MethodCost cost, Map<String, Long> observedBuilds)
            throws IOException {
        boolean lexical = cost.artifactSizesBytes().containsKey("lexical_index");
        boolean semantic = cost.artifactSizesBytes().containsKey("corpus_embeddings");
        Long lexicalBuild = observedBuilds.get("lexical_index_build");
        Long vectorBuild = observedBuilds.get("semantic_embeddings_build");
        if (lexical && lexicalBuild != null) {
            writeCostRow(writer, cost.method(), "cold_asset_build_time_nanos", "lexical_index_build", lexicalBuild);
        }
        if (semantic && vectorBuild != null) {
            writeCostRow(writer, cost.method(), "cold_asset_build_time_nanos", "semantic_embeddings_build", vectorBuild);
        }
        if ((lexical || semantic) && (!lexical || lexicalBuild != null) && (!semantic || vectorBuild != null)) {
            long total = (lexical ? lexicalBuild : 0L) + (semantic ? vectorBuild : 0L);
            writeCostRow(writer, cost.method(), "cold_asset_build_time_nanos", "total", total);
        }
    }

    public void compare(Path runDirectory, String queryId, PrintStream output) throws IOException {
        compare(runDirectory, queryId, null, output);
    }

    public void compare(Path runDirectory, String queryId, Path datasetDirOverride, PrintStream output)
            throws IOException {
        Objects.requireNonNull(runDirectory, "runDirectory");
        Objects.requireNonNull(queryId, "queryId");
        Objects.requireNonNull(output, "output");

        RunManifest manifest = loadManifest(runDirectory);
        List<QueryRanking> allRankings = loadRankings(runDirectory);
        Path datasetDir = resolveDatasetDir(manifest, runDirectory, datasetDirOverride);
        Dataset dataset = loadDataset(datasetDir, manifest);

        Dataset.Query targetQuery = dataset.queries().stream()
                .filter(q -> q.id().equals(queryId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("找不到查詢 ID：" + queryId));

        Map<String, Dataset.Document> docsById = new HashMap<>(dataset.corpus().size() * 2);
        for (Dataset.Document doc : dataset.corpus()) {
            docsById.put(doc.id(), doc);
        }

        List<Dataset.Judgment> queryJudgments = dataset.judgments().stream()
                .filter(j -> j.queryId().equals(queryId))
                .toList();
        Map<String, Integer> qrelMap = new LinkedHashMap<>();
        for (Dataset.Judgment j : queryJudgments) {
            qrelMap.put(j.documentId(), j.relevance());
        }

        List<QueryRanking> queryRankings = allRankings.stream()
                .filter(qr -> qr.queryId().equals(queryId))
                .toList();
        if (queryRankings.isEmpty()) {
            throw new IllegalArgumentException("實驗結果中沒有查詢 " + queryId + " 的排名");
        }

        EvaluationReport report = evaluator.evaluate(
                List.of(targetQuery), queryJudgments, queryRankings, manifest.evaluationCutoff());

        output.println("=== Query " + targetQuery.id() + " ===");
        output.println("Text: " + targetQuery.text());
        output.println();
        output.println("Official Qrels:");
        if (qrelMap.isEmpty()) {
            output.println("  (none)");
        } else {
            for (Map.Entry<String, Integer> e : qrelMap.entrySet()) {
                Dataset.Document doc = docsById.get(e.getKey());
                String title = doc == null ? "" : doc.title();
                output.printf(Locale.ROOT, "  doc=%s  rel=%d  title=%s%n", e.getKey(), e.getValue(), title);
            }
        }
        output.println();
        output.println("Metrics (@" + manifest.evaluationCutoff() + "):");
        for (EvaluationReport.QueryMetrics qm : report.perQuery()) {
            output.printf(Locale.ROOT, "  %-9s P=%.4f  R=%.4f  AP=%.4f  NDCG=%.4f%n",
                    qm.method().name(), qm.precision(), qm.recall(), qm.averagePrecision(), qm.ndcg());
        }

        Map<Id, QueryRanking> byMethod = new EnumMap<>(Id.class);
        for (QueryRanking qr : queryRankings) {
            byMethod.put(qr.method(), qr);
        }

        output.println();
        output.println("Top-10 Rankings:");
        for (Id id : Id.values()) {
            QueryRanking qr = byMethod.get(id);
            if (qr == null) {
                continue;
            }
            output.println("  [" + id.name() + "]");
            List<Hit> hits = qr.ranking().hits();
            int limit = Math.min(10, hits.size());
            if (limit == 0) {
                output.println("    (empty)");
            }
            for (int i = 0; i < limit; i++) {
                Hit h = hits.get(i);
                int rel = qrelMap.getOrDefault(h.documentId(), 0);
                String relTag = rel > 0 ? " [REL=" + rel + "]" : "";
                Dataset.Document doc = docsById.get(h.documentId());
                String title = doc == null ? "" : truncate(doc.title(), 70);
                output.printf(Locale.ROOT, "    #%2d  doc=%-10s  score=%10.6f%s  %s%n",
                        i + 1, h.documentId(), h.score(), relTag, title);
            }
        }

        QueryRanking hybridQr = byMethod.get(Id.HYBRID);
        if (hybridQr != null && !hybridQr.ranking().sources().isEmpty()) {
            output.println();
            output.println("Hybrid RRF Source Breakdown (rrfK=" + manifest.rrfK() + "):");
            Map<String, Integer> bm25Ranks = new HashMap<>();
            Map<String, Double> bm25Scores = new HashMap<>();
            Map<String, Integer> semRanks = new HashMap<>();
            Map<String, Double> semScores = new HashMap<>();
            for (SourceRanking sr : hybridQr.ranking().sources()) {
                for (int i = 0; i < sr.hits().size(); i++) {
                    Hit h = sr.hits().get(i);
                    if (sr.method() == Id.BM25) {
                        bm25Ranks.put(h.documentId(), i + 1);
                        bm25Scores.put(h.documentId(), h.score());
                    } else if (sr.method() == Id.SEMANTIC) {
                        semRanks.put(h.documentId(), i + 1);
                        semScores.put(h.documentId(), h.score());
                    }
                }
            }
            List<Hit> hybridHits = hybridQr.ranking().hits();
            int limit = Math.min(10, hybridHits.size());
            for (int i = 0; i < limit; i++) {
                Hit h = hybridHits.get(i);
                String docId = h.documentId();
                String bRank = bm25Ranks.containsKey(docId)
                        ? "#" + bm25Ranks.get(docId) + " (" + String.format(Locale.ROOT, "%.4f", bm25Scores.get(docId)) + ")"
                        : "-";
                String sRank = semRanks.containsKey(docId)
                        ? "#" + semRanks.get(docId) + " (" + String.format(Locale.ROOT, "%.4f", semScores.get(docId)) + ")"
                        : "-";
                int rel = qrelMap.getOrDefault(docId, 0);
                String relTag = rel > 0 ? " [REL=" + rel + "]" : "";
                output.printf(Locale.ROOT, "  #%2d  doc=%-10s  RRF=%.6f  BM25=%-18s  SEMANTIC=%-18s%s%n",
                        i + 1, docId, h.score(), bRank, sRank, relTag);
            }
        }
    }

    public void export(Path runDirectory) throws IOException {
        export(runDirectory, null);
    }

    public void export(Path runDirectory, Path datasetDirOverride) throws IOException {
        Objects.requireNonNull(runDirectory, "runDirectory");
        RunManifest manifest = loadManifest(runDirectory);
        List<QueryRanking> rankings = loadRankings(runDirectory);
        List<ExperimentResult.LatencySample> latencySamples = loadLatencies(runDirectory);
        requireFile(runDirectory.resolve("costs.tsv"));

        Path datasetDir = resolveDatasetDir(manifest, runDirectory, datasetDirOverride);
        Dataset dataset = loadDataset(datasetDir, manifest);
        verifyDatasetHashes(datasetDir, manifest);
        Map<String, Set<String>> queryLabels = resolveQueryLabels(runDirectory, manifest, dataset.queries());

        int cutoff = manifest.evaluationCutoff();
        EvaluationReport report = evaluator.evaluate(
                dataset.queries(), dataset.judgments(), rankings, cutoff);

        Map<Id, Map<String, EvaluationReport.QueryMetrics>> metricsByMethodQuery = new EnumMap<>(Id.class);
        for (EvaluationReport.QueryMetrics qm : report.perQuery()) {
            metricsByMethodQuery
                    .computeIfAbsent(qm.method(), ignored -> new HashMap<>())
                    .put(qm.queryId(), qm);
        }

        Map<Id, Map<String, Double>> medianLatencyMsByMethodQuery = computePerQueryMedianLatencyMs(latencySamples);
        Map<Id, LatencySummary> pooledLatencyByMethod = computePooledLatencyMs(latencySamples);

        writePerQueryTsv(runDirectory.resolve("per_query.tsv"), dataset.queries(),
                metricsByMethodQuery, medianLatencyMsByMethodQuery);

        List<String> allQueryIds = dataset.queries().stream().map(Dataset.Query::id).toList();
        Map<Id, Map<String, Double>> ndcgByMethodQuery = extractNdcgMap(metricsByMethodQuery);

        PairedBootstrap.Comparison hybridVsBm25 = compareIfPresent(
                allQueryIds, ndcgByMethodQuery, Id.BM25, Id.HYBRID, manifest.randomSeed());
        PairedBootstrap.Comparison hybridVsSemantic = compareIfPresent(
                allQueryIds, ndcgByMethodQuery, Id.SEMANTIC, Id.HYBRID, manifest.randomSeed());

        writeSummaryTsv(runDirectory.resolve("summary.tsv"), report.perMethod(),
                pooledLatencyByMethod, hybridVsBm25, hybridVsSemantic);

        List<ChartRenderer.QueryTypeDelta> deltas = writeByQueryTypeTsv(
                runDirectory.resolve("by_query_type.tsv"),
                dataset.queries(),
                queryLabels,
                metricsByMethodQuery,
                medianLatencyMsByMethodQuery,
                ndcgByMethodQuery);

        writeCasesMd(runDirectory.resolve("cases.md"), dataset, rankings, metricsByMethodQuery, cutoff);

        Path chartsDir = runDirectory.resolve("charts");
        Files.createDirectories(chartsDir);
        ChartRenderer.renderQualityComparison(chartsDir.resolve("quality_comparison.png"),
                cutoff, report.perMethod());

        List<ChartRenderer.MethodLatencyPoint> points = new ArrayList<>();
        for (EvaluationReport.MethodMetrics mm : report.perMethod()) {
            LatencySummary lat = pooledLatencyByMethod.getOrDefault(mm.method(), new LatencySummary(0, 0, 0));
            points.add(new ChartRenderer.MethodLatencyPoint(mm.method(), mm.meanNdcg(), lat.p95Ms()));
        }
        ChartRenderer.renderNdcgVsLatency(chartsDir.resolve("ndcg_vs_p95_latency.png"), cutoff, points);
        ChartRenderer.renderQueryTypeDelta(chartsDir.resolve("query_type_delta.png"), cutoff, deltas);
    }

    private Dataset loadDataset(Path datasetDir, RunManifest manifest) throws IOException {
        return datasetLoader.load(
                datasetDir,
                DatasetLoader.Split.valueOf(manifest.evalSplit()));
    }

    private static Path resolveDatasetDir(RunManifest manifest, Path runDirectory, Path datasetDirOverride)
            throws IOException {
        if (datasetDirOverride != null) {
            Path resolved = datasetDirOverride.toAbsolutePath().normalize();
            if (!Files.isDirectory(resolved)) {
                throw new NoSuchFileException(resolved.toString(), null,
                        "指定的 --dataset-dir 不存在：" + resolved);
            }
            return resolved;
        }
        Path recorded = Path.of(manifest.datasetDir());
        if (Files.isDirectory(recorded) && Files.isRegularFile(recorded.resolve("corpus.jsonl"))) {
            return recorded;
        }
        Path cwdFallback = Path.of("data", "scifact").toAbsolutePath().normalize();
        if (Files.isRegularFile(cwdFallback.resolve("corpus.jsonl"))) {
            return cwdFallback;
        }
        Path parent = runDirectory.toAbsolutePath().normalize().getParent();
        if (parent != null && parent.getParent() != null) {
            Path relativeFallback = parent.getParent().resolve("data").resolve("scifact");
            if (Files.isRegularFile(relativeFallback.resolve("corpus.jsonl"))) {
                return relativeFallback;
            }
        }
        throw new NoSuchFileException(recorded.toString(), null,
                "找不到 manifest.json 記錄的資料集目錄：" + recorded + "。請使用 --dataset-dir <path> 指定目前機器的資料集路徑。");
    }

    private static void verifyDatasetHashes(Path datasetDir, RunManifest manifest) throws IOException {
        String qrelsName = DatasetLoader.Split.valueOf(manifest.evalSplit()) == DatasetLoader.Split.TRAIN
                ? "train.tsv" : "test.tsv";
        verifyHash(datasetDir.resolve("corpus.jsonl"), manifest.corpusSha256(), "corpus.jsonl");
        verifyHash(datasetDir.resolve("queries.jsonl"), manifest.queriesSha256(), "queries.jsonl");
        verifyHash(datasetDir.resolve("qrels").resolve(qrelsName), manifest.qrelsSha256(), qrelsName);
    }

    private static void verifyHash(Path file, String expected, String label) throws IOException {
        String actual = Hashing.sha256Hex(file);
        if (!actual.equals(expected)) {
            throw new IOException(label + " SHA-256 核對失敗：預期 " + expected + "，實際 " + actual);
        }
    }

    private static Map<String, Set<String>> resolveQueryLabels(
            Path runDirectory, RunManifest manifest, List<Dataset.Query> queries) throws IOException {
        Path localLabels = runDirectory.resolve("query_labels.tsv");
        String expected = manifest.extra().get("query_labels_sha256");
        if (expected != null) {
            verifyHash(localLabels, expected, "query_labels.tsv");
            return SciFactDatasetLoader.loadQueryLabels(localLabels, queries);
        }
        if (Files.isRegularFile(localLabels)) {
            return SciFactDatasetLoader.loadQueryLabels(localLabels, queries);
        }
        if (manifest.queryLabelsPath() != null && !manifest.queryLabelsPath().isBlank()) {
            Path configured = Path.of(manifest.queryLabelsPath());
            if (Files.isRegularFile(configured)) {
                return SciFactDatasetLoader.loadQueryLabels(configured, queries);
            }
        }
        return Map.of();
    }

    private static void writePerQueryTsv(
            Path file,
            List<Dataset.Query> queries,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            Map<Id, Map<String, Double>> medianLatencies) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("query_id\tmethod\tprecision_at_k\trecall_at_k\tap_at_k\tndcg_at_k\tmedian_latency_ms");
            writer.newLine();
            for (Dataset.Query q : queries) {
                for (Id id : Id.values()) {
                    Map<String, EvaluationReport.QueryMetrics> byQ = metrics.get(id);
                    if (byQ == null || !byQ.containsKey(q.id())) {
                        continue;
                    }
                    EvaluationReport.QueryMetrics qm = byQ.get(q.id());
                    double medMs = medianLatencies.getOrDefault(id, Map.of()).getOrDefault(q.id(), 0.0);
                    writer.write(String.format(Locale.ROOT, "%s\t%s\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f%n",
                            q.id(), id.name(), qm.precision(), qm.recall(),
                            qm.averagePrecision(), qm.ndcg(), medMs));
                }
            }
        }
    }

    private static void writeSummaryTsv(
            Path file,
            List<EvaluationReport.MethodMetrics> methodMetrics,
            Map<Id, LatencySummary> latencySummaries,
            PairedBootstrap.Comparison vsBm25,
            PairedBootstrap.Comparison vsSemantic) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("method\tquery_count\tmean_precision\tmean_recall\tmean_ap\tmean_ndcg"
                    + "\tmean_latency_ms\tp50_latency_ms\tp95_latency_ms"
                    + "\tndcg_diff_vs_bm25\tbm25_wtl\tbm25_ci95"
                    + "\tndcg_diff_vs_semantic\tsemantic_wtl\tsemantic_ci95");
            writer.newLine();
            for (EvaluationReport.MethodMetrics mm : methodMetrics) {
                LatencySummary lat = latencySummaries.getOrDefault(mm.method(), new LatencySummary(0, 0, 0));
                String diffBm25 = "-";
                String wtlBm25 = "-";
                String ciBm25 = "-";
                String diffSem = "-";
                String wtlSem = "-";
                String ciSem = "-";
                if (mm.method() == Id.HYBRID) {
                    if (vsBm25 != null) {
                        diffBm25 = String.format(Locale.ROOT, "%+.6f", vsBm25.meanDiff());
                        wtlBm25 = vsBm25.wins() + "/" + vsBm25.ties() + "/" + vsBm25.losses();
                        ciBm25 = String.format(Locale.ROOT, "[%+.6f, %+.6f]", vsBm25.ciLow95(), vsBm25.ciHigh95());
                    }
                    if (vsSemantic != null) {
                        diffSem = String.format(Locale.ROOT, "%+.6f", vsSemantic.meanDiff());
                        wtlSem = vsSemantic.wins() + "/" + vsSemantic.ties() + "/" + vsSemantic.losses();
                        ciSem = String.format(Locale.ROOT, "[%+.6f, %+.6f]",
                                vsSemantic.ciLow95(), vsSemantic.ciHigh95());
                    }
                }
                writer.write(String.format(Locale.ROOT,
                        "%s\t%d\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%s\t%s\t%s\t%s\t%s\t%s%n",
                        mm.method().name(), mm.queryCount(),
                        mm.meanPrecision(), mm.meanRecall(), mm.meanAveragePrecision(), mm.meanNdcg(),
                        lat.meanMs(), lat.p50Ms(), lat.p95Ms(),
                        diffBm25, wtlBm25, ciBm25, diffSem, wtlSem, ciSem));
            }
        }
    }

    private static List<ChartRenderer.QueryTypeDelta> writeByQueryTypeTsv(
            Path file,
            List<Dataset.Query> queries,
            Map<String, Set<String>> queryLabels,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            Map<Id, Map<String, Double>> medianLatencies,
            Map<Id, Map<String, Double>> ndcgByMethodQuery) throws IOException {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        List<String> allIds = queries.stream().map(Dataset.Query::id).toList();
        groups.put("ALL", allIds);

        if (!queryLabels.isEmpty()) {
            Set<String> labelNames = new LinkedHashSet<>();
            List<String> allLabelsSorted = queryLabels.values().stream()
                    .flatMap(Set::stream)
                    .distinct()
                    .sorted()
                    .toList();
            labelNames.addAll(allLabelsSorted);
            for (String label : labelNames) {
                List<String> ids = new ArrayList<>();
                for (Dataset.Query q : queries) {
                    if (queryLabels.getOrDefault(q.id(), Set.of()).contains(label)) {
                        ids.add(q.id());
                    }
                }
                if (!ids.isEmpty()) {
                    groups.put(label, ids);
                }
            }
            List<String> unlabeled = new ArrayList<>();
            for (Dataset.Query q : queries) {
                if (queryLabels.getOrDefault(q.id(), Set.of()).isEmpty()) {
                    unlabeled.add(q.id());
                }
            }
            if (!unlabeled.isEmpty()) {
                groups.put("UNLABELED", unlabeled);
            }
        }

        List<ChartRenderer.QueryTypeDelta> deltas = new ArrayList<>();
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("query_type\tquery_count\tmethod\tmean_precision\tmean_recall\tmean_ap\tmean_ndcg"
                    + "\tmean_latency_ms\tndcg_diff_vs_bm25\tndcg_diff_vs_semantic");
            writer.newLine();

            for (Map.Entry<String, List<String>> entry : groups.entrySet()) {
                String groupName = entry.getKey();
                List<String> groupQueryIds = entry.getValue();
                int count = groupQueryIds.size();

                double deltaBm25 = meanDiff(groupQueryIds, ndcgByMethodQuery.get(Id.BM25),
                        ndcgByMethodQuery.get(Id.HYBRID));
                double deltaSem = meanDiff(groupQueryIds, ndcgByMethodQuery.get(Id.SEMANTIC),
                        ndcgByMethodQuery.get(Id.HYBRID));
                deltas.add(new ChartRenderer.QueryTypeDelta(groupName, count, deltaBm25, deltaSem));

                for (Id id : Id.values()) {
                    Map<String, EvaluationReport.QueryMetrics> methodMap = metrics.get(id);
                    if (methodMap == null) {
                        continue;
                    }
                    double sumP = 0, sumR = 0, sumAp = 0, sumNdcg = 0, sumLat = 0;
                    for (String qid : groupQueryIds) {
                        EvaluationReport.QueryMetrics qm = methodMap.get(qid);
                        if (qm != null) {
                            sumP += qm.precision();
                            sumR += qm.recall();
                            sumAp += qm.averagePrecision();
                            sumNdcg += qm.ndcg();
                        }
                        sumLat += medianLatencies.getOrDefault(id, Map.of()).getOrDefault(qid, 0.0);
                    }
                    String dBm25Str = id == Id.HYBRID ? String.format(Locale.ROOT, "%+.6f", deltaBm25) : "-";
                    String dSemStr = id == Id.HYBRID ? String.format(Locale.ROOT, "%+.6f", deltaSem) : "-";
                    writer.write(String.format(Locale.ROOT,
                            "%s\t%d\t%s\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%s\t%s%n",
                            groupName, count, id.name(),
                            count == 0 ? 0.0 : sumP / count,
                            count == 0 ? 0.0 : sumR / count,
                            count == 0 ? 0.0 : sumAp / count,
                            count == 0 ? 0.0 : sumNdcg / count,
                            count == 0 ? 0.0 : sumLat / count,
                            dBm25Str, dSemStr));
                }
            }
        }
        return deltas;
    }

    private static void writeCasesMd(
            Path file,
            Dataset dataset,
            List<QueryRanking> rankings,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            int cutoff) throws IOException {
        Map<String, Dataset.Query> queryMap = new HashMap<>();
        for (Dataset.Query q : dataset.queries()) {
            queryMap.put(q.id(), q);
        }
        Map<String, Dataset.Document> docMap = new HashMap<>();
        for (Dataset.Document d : dataset.corpus()) {
            docMap.put(d.id(), d);
        }
        Map<String, Map<String, Integer>> qrelsMap = new HashMap<>();
        for (Dataset.Judgment j : dataset.judgments()) {
            qrelsMap.computeIfAbsent(j.queryId(), ignored -> new LinkedHashMap<>())
                    .put(j.documentId(), j.relevance());
        }
        Map<String, Map<Id, QueryRanking>> rankingLookup = new HashMap<>();
        for (QueryRanking qr : rankings) {
            rankingLookup.computeIfAbsent(qr.queryId(), ignored -> new EnumMap<>(Id.class))
                    .put(qr.method(), qr);
        }

        List<String> queryIds = dataset.queries().stream().map(Dataset.Query::id).toList();
        List<CaseEntry> bm25Diffs = buildCaseDiffs(queryIds, metrics, Id.BM25, Id.HYBRID);
        List<CaseEntry> semDiffs = buildCaseDiffs(queryIds, metrics, Id.SEMANTIC, Id.HYBRID);

        List<CaseEntry> bm25Improved = bm25Diffs.stream()
                .filter(c -> c.diff() > 1e-12)
                .sorted(Comparator.comparingDouble(CaseEntry::diff).reversed().thenComparing(CaseEntry::queryId))
                .limit(3).toList();
        List<CaseEntry> bm25Regressed = bm25Diffs.stream()
                .filter(c -> c.diff() < -1e-12)
                .sorted(Comparator.comparingDouble(CaseEntry::diff).thenComparing(CaseEntry::queryId))
                .limit(3).toList();

        List<CaseEntry> semImproved = semDiffs.stream()
                .filter(c -> c.diff() > 1e-12)
                .sorted(Comparator.comparingDouble(CaseEntry::diff).reversed().thenComparing(CaseEntry::queryId))
                .limit(3).toList();
        List<CaseEntry> semRegressed = semDiffs.stream()
                .filter(c -> c.diff() < -1e-12)
                .sorted(Comparator.comparingDouble(CaseEntry::diff).thenComparing(CaseEntry::queryId))
                .limit(3).toList();

        List<String> allMissQueries = new ArrayList<>();
        for (String qid : queryIds) {
            Map<String, Integer> qrels = qrelsMap.getOrDefault(qid, Map.of());
            boolean hasRel = qrels.values().stream().anyMatch(v -> v > 0);
            if (!hasRel) {
                continue;
            }
            boolean anyHitTopK = false;
            for (Id id : Id.values()) {
                QueryRanking qr = rankingLookup.getOrDefault(qid, Map.of()).get(id);
                if (qr != null) {
                    List<Hit> hits = qr.ranking().hits();
                    for (int i = 0; i < Math.min(cutoff, hits.size()); i++) {
                        if (qrels.getOrDefault(hits.get(i).documentId(), 0) > 0) {
                            anyHitTopK = true;
                            break;
                        }
                    }
                }
                if (anyHitTopK) {
                    break;
                }
            }
            if (!anyHitTopK) {
                allMissQueries.add(qid);
            }
            if (allMissQueries.size() == 3) {
                break;
            }
        }

        try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write("# FusionIR Query Cases Analysis\n\n");
            writeCaseSection(w, "Hybrid vs BM25 — Top Improvements", bm25Improved,
                    queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);
            writeCaseSection(w, "Hybrid vs BM25 — Top Regressions", bm25Regressed,
                    queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);
            writeCaseSection(w, "Hybrid vs Semantic — Top Improvements", semImproved,
                    queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);
            writeCaseSection(w, "Hybrid vs Semantic — Top Regressions", semRegressed,
                    queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);

            w.write("## All Methods Missed Top-" + cutoff + "\n\n");
            if (allMissQueries.isEmpty()) {
                w.write("No queries where all four methods missed Top-" + cutoff + ".\n\n");
            } else {
                for (String qid : allMissQueries) {
                    writeSingleCaseDetail(w, qid, null, queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);
                }
            }
        }
    }

    private static void writeCaseSection(
            BufferedWriter w,
            String title,
            List<CaseEntry> cases,
            Map<String, Dataset.Query> queryMap,
            Map<String, Dataset.Document> docMap,
            Map<String, Map<String, Integer>> qrelsMap,
            Map<String, Map<Id, QueryRanking>> rankingLookup,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            int cutoff) throws IOException {
        w.write("## " + title + "\n\n");
        if (cases.isEmpty()) {
            w.write("No cases in this category.\n\n");
            return;
        }
        for (CaseEntry entry : cases) {
            writeSingleCaseDetail(w, entry.queryId(), entry.diff(),
                    queryMap, docMap, qrelsMap, rankingLookup, metrics, cutoff);
        }
    }

    private static void writeSingleCaseDetail(
            BufferedWriter w,
            String qid,
            Double ndcgDiff,
            Map<String, Dataset.Query> queryMap,
            Map<String, Dataset.Document> docMap,
            Map<String, Map<String, Integer>> qrelsMap,
            Map<String, Map<Id, QueryRanking>> rankingLookup,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            int cutoff) throws IOException {
        Dataset.Query q = queryMap.get(qid);
        w.write("### Query `" + qid + "`"
                + (ndcgDiff != null ? String.format(Locale.ROOT, " (ΔNDCG@%d = %+.4f)", cutoff, ndcgDiff) : "")
                + "\n\n");
        w.write("- **Query text:** " + (q == null ? "" : q.text()) + "\n");

        w.write("- **NDCG@" + cutoff + ":** ");
        List<String> parts = new ArrayList<>();
        for (Id id : Id.values()) {
            EvaluationReport.QueryMetrics qm = metrics.getOrDefault(id, Map.of()).get(qid);
            if (qm != null) {
                parts.add(id.name() + "=" + String.format(Locale.ROOT, "%.4f", qm.ndcg()));
            }
        }
        w.write(String.join(", ", parts) + "\n\n");

        Map<Id, QueryRanking> methodRankings = rankingLookup.getOrDefault(qid, Map.of());
        Map<String, Integer> qrels = qrelsMap.getOrDefault(qid, Map.of());

        w.write("| Relevant Doc ID | Rel | TF_IDF Rank | BM25 Rank | SEMANTIC Rank | HYBRID Rank | Hybrid Sources (BM25 / SEMANTIC) | RRF movement | Title |\n");
        w.write("| --- | ---: | ---: | ---: | ---: | ---: | --- | --- | --- |\n");
        for (Map.Entry<String, Integer> relEntry : qrels.entrySet()) {
            if (relEntry.getValue() <= 0) {
                continue;
            }
            String docId = relEntry.getKey();
            String tfidfRank = findRankText(methodRankings.get(Id.TF_IDF), docId, cutoff);
            String bm25Rank = findRankText(methodRankings.get(Id.BM25), docId, cutoff);
            String semRank = findRankText(methodRankings.get(Id.SEMANTIC), docId, cutoff);
            QueryRanking hybrid = methodRankings.get(Id.HYBRID);
            String hybRank = findRankText(hybrid, docId, cutoff);
            String srcInfo = findHybridSourceRanks(hybrid, docId);
            String movement = describeFusionMovement(hybrid, docId, cutoff);
            Dataset.Document doc = docMap.get(docId);
            String title = doc == null ? "" : truncate(doc.title().replace("|", "\\|"), 60);
            w.write(String.format(Locale.ROOT, "| %s | %d | %s | %s | %s | %s | %s | %s | %s |\n",
                    docId, relEntry.getValue(), tfidfRank, bm25Rank, semRank, hybRank, srcInfo, movement, title));
        }
        w.write("\n");

        w.write("| Rank | TF_IDF | BM25 | SEMANTIC | HYBRID |\n");
        w.write("| ---: | --- | --- | --- | --- |\n");
        for (int r = 0; r < cutoff; r++) {
            w.write("| " + (r + 1));
            for (Id id : Id.values()) {
                QueryRanking qr = methodRankings.get(id);
                String cell = "-";
                if (qr != null && r < qr.ranking().hits().size()) {
                    Hit h = qr.ranking().hits().get(r);
                    int rel = qrels.getOrDefault(h.documentId(), 0);
                    cell = h.documentId() + (rel > 0 ? " **" + "[REL=" + rel + "]" + "**" : "");
                }
                w.write(" | " + cell);
            }
            w.write(" |\n");
        }
        w.write("\n");
    }

    private static String findRankText(QueryRanking qr, String docId, int cutoff) {
        if (qr == null) {
            return "-";
        }
        int rank = findRank(qr.ranking().hits(), docId);
        if (rank == 0) {
            return "unretrieved";
        }
        return rank <= cutoff ? "#" + rank : "#" + rank + " (" + (cutoff + 1) + "+)";
    }

    private static int findRank(List<Hit> hits, String docId) {
        for (int i = 0; i < hits.size(); i++) {
            if (hits.get(i).documentId().equals(docId)) {
                return i + 1;
            }
        }
        return 0;
    }

    private static String describeFusionMovement(QueryRanking hybrid, String docId, int cutoff) {
        if (hybrid == null || hybrid.ranking().sources().isEmpty()) {
            return "-";
        }
        int bestSourceRank = Integer.MAX_VALUE;
        for (SourceRanking source : hybrid.ranking().sources()) {
            int rank = findRank(source.hits(), docId);
            if (rank > 0) {
                bestSourceRank = Math.min(bestSourceRank, rank);
            }
        }
        if (bestSourceRank == Integer.MAX_VALUE) {
            return "Outside both candidate lists";
        }
        int fusedRank = findRank(hybrid.ranking().hits(), docId);
        boolean fusedTop = fusedRank > 0 && fusedRank <= cutoff;
        if (bestSourceRank <= cutoff) {
            return fusedTop ? "Kept in Top-" + cutoff : "Moved out of Top-" + cutoff;
        }
        return fusedTop ? "Moved into Top-" + cutoff : "Outside Top-" + cutoff;
    }

    private static String findHybridSourceRanks(QueryRanking hybridQr, String docId) {
        if (hybridQr == null || hybridQr.ranking().sources().isEmpty()) {
            return "-";
        }
        String bm25 = "unretrieved";
        String sem = "unretrieved";
        for (SourceRanking sr : hybridQr.ranking().sources()) {
            for (int i = 0; i < sr.hits().size(); i++) {
                if (sr.hits().get(i).documentId().equals(docId)) {
                    if (sr.method() == Id.BM25) {
                        bm25 = "#" + (i + 1);
                    } else if (sr.method() == Id.SEMANTIC) {
                        sem = "#" + (i + 1);
                    }
                    break;
                }
            }
        }
        return bm25 + " / " + sem;
    }

    private static List<CaseEntry> buildCaseDiffs(
            List<String> queryIds,
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metrics,
            Id baseline,
            Id treatment) {
        List<CaseEntry> list = new ArrayList<>();
        Map<String, EvaluationReport.QueryMetrics> baseMap = metrics.get(baseline);
        Map<String, EvaluationReport.QueryMetrics> treatMap = metrics.get(treatment);
        if (baseMap == null || treatMap == null) {
            return list;
        }
        for (String qid : queryIds) {
            EvaluationReport.QueryMetrics b = baseMap.get(qid);
            EvaluationReport.QueryMetrics t = treatMap.get(qid);
            if (b != null && t != null) {
                list.add(new CaseEntry(qid, t.ndcg() - b.ndcg()));
            }
        }
        return list;
    }

    private static PairedBootstrap.Comparison compareIfPresent(
            List<String> queryIds,
            Map<Id, Map<String, Double>> ndcgByMethodQuery,
            Id baseline,
            Id treatment,
            long seed) {
        Map<String, Double> baseMap = ndcgByMethodQuery.get(baseline);
        Map<String, Double> treatMap = ndcgByMethodQuery.get(treatment);
        if (baseMap == null || treatMap == null) {
            return null;
        }
        return PairedBootstrap.compare(queryIds, baseMap, treatMap, seed);
    }

    private static Map<Id, Map<String, Double>> extractNdcgMap(
            Map<Id, Map<String, EvaluationReport.QueryMetrics>> metricsByMethodQuery) {
        Map<Id, Map<String, Double>> out = new EnumMap<>(Id.class);
        for (Map.Entry<Id, Map<String, EvaluationReport.QueryMetrics>> entry : metricsByMethodQuery.entrySet()) {
            Map<String, Double> map = new HashMap<>();
            for (Map.Entry<String, EvaluationReport.QueryMetrics> qe : entry.getValue().entrySet()) {
                map.put(qe.getKey(), qe.getValue().ndcg());
            }
            out.put(entry.getKey(), map);
        }
        return out;
    }

    private static double meanDiff(
            List<String> queryIds, Map<String, Double> baseMap, Map<String, Double> treatMap) {
        if (queryIds.isEmpty() || baseMap == null || treatMap == null) {
            return 0.0;
        }
        double sum = 0.0;
        for (String qid : queryIds) {
            sum += treatMap.getOrDefault(qid, 0.0) - baseMap.getOrDefault(qid, 0.0);
        }
        return sum / queryIds.size();
    }

    private static Map<Id, Map<String, Double>> computePerQueryMedianLatencyMs(
            List<ExperimentResult.LatencySample> samples) {
        Map<Id, Map<String, List<Long>>> grouped = new EnumMap<>(Id.class);
        for (ExperimentResult.LatencySample s : samples) {
            grouped.computeIfAbsent(s.method(), ignored -> new HashMap<>())
                    .computeIfAbsent(s.queryId(), ignored -> new ArrayList<>())
                    .add(s.elapsedNanos());
        }
        Map<Id, Map<String, Double>> medians = new EnumMap<>(Id.class);
        for (Map.Entry<Id, Map<String, List<Long>>> me : grouped.entrySet()) {
            Map<String, Double> byQ = new HashMap<>();
            for (Map.Entry<String, List<Long>> qe : me.getValue().entrySet()) {
                List<Long> vals = qe.getValue();
                Collections.sort(vals);
                double medianNanos = percentileSorted(vals, 0.50);
                byQ.put(qe.getKey(), medianNanos / 1_000_000.0);
            }
            medians.put(me.getKey(), byQ);
        }
        return medians;
    }

    private static Map<Id, LatencySummary> computePooledLatencyMs(
            List<ExperimentResult.LatencySample> samples) {
        Map<Id, List<Long>> grouped = new EnumMap<>(Id.class);
        for (ExperimentResult.LatencySample s : samples) {
            grouped.computeIfAbsent(s.method(), ignored -> new ArrayList<>()).add(s.elapsedNanos());
        }
        Map<Id, LatencySummary> summaries = new EnumMap<>(Id.class);
        for (Map.Entry<Id, List<Long>> entry : grouped.entrySet()) {
            List<Long> vals = entry.getValue();
            Collections.sort(vals);
            double sum = 0.0;
            for (long v : vals) {
                sum += v;
            }
            double meanMs = vals.isEmpty() ? 0.0 : (sum / vals.size()) / 1_000_000.0;
            double p50Ms = percentileSorted(vals, 0.50) / 1_000_000.0;
            double p95Ms = percentileSorted(vals, 0.95) / 1_000_000.0;
            summaries.put(entry.getKey(), new LatencySummary(meanMs, p50Ms, p95Ms));
        }
        return summaries;
    }

    private static double percentileSorted(List<Long> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0.0;
        }
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        double idx = p * (sorted.size() - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        double frac = idx - lo;
        return sorted.get(lo) * (1.0 - frac) + sorted.get(hi) * frac;
    }

    private static RunManifest loadManifest(Path runDirectory) throws IOException {
        Path file = requireFile(runDirectory.resolve("manifest.json"));
        return MAPPER.readValue(file.toFile(), RunManifest.class);
    }

    private static List<QueryRanking> loadRankings(Path runDirectory) throws IOException {
        Path file = requireFile(runDirectory.resolve("rankings.jsonl"));
        List<QueryRanking> list = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                RankingRecord rec = MAPPER.readValue(line, RankingRecord.class);
                list.add(fromRankingRecord(rec));
            }
        }
        return list;
    }

    private static List<ExperimentResult.LatencySample> loadLatencies(Path runDirectory) throws IOException {
        Path file = requireFile(runDirectory.resolve("latency.tsv"));
        List<ExperimentResult.LatencySample> list = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                return list;
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] cols = line.split("\t", -1);
                if (cols.length != 4) {
                    throw new IOException("latency.tsv 格式錯誤：" + line);
                }
                list.add(new ExperimentResult.LatencySample(
                        cols[1],
                        Id.valueOf(cols[0]),
                        Integer.parseInt(cols[2]),
                        Long.parseLong(cols[3])));
            }
        }
        return list;
    }

    private static Path requireFile(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(file.toString(), null, "找不到實驗輸出檔：" + file);
        }
        return file;
    }

    private static void writeCostRow(
            BufferedWriter writer, Id method, String type, String name, long value) throws IOException {
        writer.write(method.name());
        writer.write('\t');
        writer.write(type);
        writer.write('\t');
        writer.write(name);
        writer.write('\t');
        writer.write(Long.toString(value));
        writer.newLine();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) {
            return "";
        }
        String singleLine = s.replace('\n', ' ').replace('\r', ' ');
        return singleLine.length() <= maxLen ? singleLine : singleLine.substring(0, maxLen - 3) + "...";
    }

    private static RankingRecord toRankingRecord(QueryRanking qr) {
        List<RankedHit> hits = new ArrayList<>(qr.ranking().hits().size());
        for (int i = 0; i < qr.ranking().hits().size(); i++) {
            Hit h = qr.ranking().hits().get(i);
            hits.add(new RankedHit(i + 1, h.documentId(), h.score()));
        }
        List<RankedSource> sources = new ArrayList<>(qr.ranking().sources().size());
        for (SourceRanking sr : qr.ranking().sources()) {
            List<RankedHit> sHits = new ArrayList<>(sr.hits().size());
            for (int i = 0; i < sr.hits().size(); i++) {
                Hit h = sr.hits().get(i);
                sHits.add(new RankedHit(i + 1, h.documentId(), h.score()));
            }
            sources.add(new RankedSource(sr.method(), sHits));
        }
        return new RankingRecord(qr.queryId(), qr.method(), hits, sources);
    }

    private static QueryRanking fromRankingRecord(RankingRecord rec) {
        List<Hit> hits = new ArrayList<>(rec.hits().size());
        for (RankedHit rh : rec.hits()) {
            hits.add(new Hit(rh.documentId(), rh.score()));
        }
        List<SourceRanking> sources = new ArrayList<>(rec.sources().size());
        for (RankedSource rs : rec.sources()) {
            List<Hit> sHits = new ArrayList<>(rs.hits().size());
            for (RankedHit rh : rs.hits()) {
                sHits.add(new Hit(rh.documentId(), rh.score()));
            }
            sources.add(new SourceRanking(rs.method(), sHits));
        }
        return new QueryRanking(rec.queryId(), rec.method(), new Ranking(hits, sources));
    }

    private record RankedHit(int rank, String documentId, double score) {
    }

    private record RankedSource(Id method, List<RankedHit> hits) {
    }

    private record RankingRecord(String queryId, Id method, List<RankedHit> hits, List<RankedSource> sources) {
    }

    private record LatencySummary(double meanMs, double p50Ms, double p95Ms) {
    }

    private record CaseEntry(String queryId, double diff) {
    }
}
