package ir.fusionir.experiment;

import com.fasterxml.jackson.databind.ObjectMapper;
import ir.fusionir.dataset.Dataset;
import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.dataset.SciFactDatasetLoader;
import ir.fusionir.evaluation.EvaluationReport;
import ir.fusionir.evaluation.Evaluator;
import ir.fusionir.retrieval.Bm25Retrieval;
import ir.fusionir.retrieval.HybridRetrieval;
import ir.fusionir.retrieval.RetrievalMethod;
import ir.fusionir.retrieval.RetrievalMethod.Hit;
import ir.fusionir.retrieval.RetrievalMethod.Id;
import ir.fusionir.retrieval.RetrievalMethod.PreparationContext;
import ir.fusionir.retrieval.RetrievalMethod.PreparationStats;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;
import ir.fusionir.retrieval.RetrievalMethod.Ranking;
import ir.fusionir.retrieval.SemanticRetrieval;
import ir.fusionir.retrieval.TfIdfRetrieval;
import ir.fusionir.util.Hashing;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** The composition point for running the same benchmark against all registered methods. */
public final class ExperimentRunner {

    @FunctionalInterface
    public interface MethodFactory {
        RetrievalMethod create(Id id);
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String VERSION = "0.1.0-SNAPSHOT";

    private final DatasetLoader datasetLoader;
    private final List<RetrievalMethod> methods;
    private final List<Id> methodOrder;
    private final MethodFactory methodFactory;
    private final Evaluator evaluator;

    public ExperimentRunner(DatasetLoader datasetLoader, List<RetrievalMethod> methods, Evaluator evaluator) {
        this.datasetLoader = Objects.requireNonNull(datasetLoader, "datasetLoader");
        this.methods = List.copyOf(Objects.requireNonNull(methods, "methods"));
        this.methodOrder = this.methods.stream().map(RetrievalMethod::id).toList();
        this.methodFactory = null;
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public ExperimentRunner(
            DatasetLoader datasetLoader,
            List<Id> methodOrder,
            MethodFactory methodFactory,
            Evaluator evaluator) {
        this.datasetLoader = Objects.requireNonNull(datasetLoader, "datasetLoader");
        this.methods = List.of();
        this.methodOrder = List.copyOf(Objects.requireNonNull(methodOrder, "methodOrder"));
        this.methodFactory = Objects.requireNonNull(methodFactory, "methodFactory");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public static MethodFactory defaultMethodFactory() {
        return id -> switch (id) {
            case TF_IDF -> new TfIdfRetrieval();
            case BM25 -> new Bm25Retrieval();
            case SEMANTIC -> new SemanticRetrieval();
            case HYBRID -> new HybridRetrieval(new Bm25Retrieval(), new SemanticRetrieval());
        };
    }

    public ExperimentResult run(Path configFile) throws IOException {
        Objects.requireNonNull(configFile, "configFile");
        String configSha256 = Hashing.sha256Hex(configFile);
        ExperimentConfig config = ExperimentConfig.load(configFile);
        Dataset evalDataset = datasetLoader.load(config.datasetDir(), config.evalSplit());

        TrainData trainData = loadTrainData(config, evalDataset);
        List<Dataset.Query> orderedEvalQueries = orderQueries(evalDataset.queries(), config.randomSeed());

        Map<Id, List<QueryRanking>> roundOneRankings = new EnumMap<>(Id.class);
        List<ExperimentResult.LatencySample> allLatencySamples = new ArrayList<>();
        Map<Id, ExperimentResult.MethodCost> costsByMethod = new EnumMap<>(Id.class);
        Map<String, String> extraMetadata = new TreeMap<>();
        extraMetadata.put("config_path", configFile.toAbsolutePath().normalize().toString());
        extraMetadata.put("config_sha256", configSha256);
        extraMetadata.put("java_vendor", System.getProperty("java.vendor", ""));
        extraMetadata.put("java_runtime_version", System.getProperty("java.runtime.version", ""));
        extraMetadata.put("source_revision", System.getProperty("fusionir.revision", "unknown"));
        extraMetadata.put("invocation", System.getProperty("sun.java.command", ""));
        extraMetadata.put("warmup_query_ids", String.join(",", trainData.warmupQueries().stream()
                .map(Dataset.Query::id).toList()));
        if (trainData.qrelsSha256() != null) {
            extraMetadata.put("train_qrels_sha256", trainData.qrelsSha256());
        }
        if (config.queryLabelsPath() != null) {
            SciFactDatasetLoader.loadQueryLabels(config.queryLabelsPath(), evalDataset.queries());
            extraMetadata.put("query_labels_sha256", Hashing.sha256Hex(config.queryLabelsPath()));
        }
        String samplingMethod = "unknown";

        Map<Id, RetrievalMethod> sharedInstances = null;
        Map<Id, PreparationStats> sharedStats = new EnumMap<>(Id.class);
        if (!config.isolatedJvm() && methodFactory == null) {
            sharedInstances = new EnumMap<>(Id.class);
            PreparationContext prepContext = new PreparationContext(config, config.assetCacheDir());
            for (RetrievalMethod m : methods) {
                sharedInstances.put(m.id(), m);
                sharedStats.put(m.id(), m.prepare(evalDataset.corpus(), prepContext));
            }
        }

        try {
            int methodCount = methodOrder.size();
            int totalSteps = config.benchmarkRounds() * methodCount;
            int currentStep = 0;
            for (int round = 1; round <= config.benchmarkRounds(); round++) {
                int offset = methodCount == 0 ? 0 : (round - 1) % methodCount;
                for (int i = 0; i < methodCount; i++) {
                    Id methodId = methodOrder.get((offset + i) % methodCount);
                    currentStep++;
                    long stepStart = System.nanoTime();
                    System.err.printf(Locale.ROOT, "[FusionIR] Round %d/%d (%d/%d) %s ...%n",
                            round, config.benchmarkRounds(), currentStep, totalSteps, methodId.name());
                    WorkerResult workerResult;
                    if (config.isolatedJvm()) {
                        workerResult = runInIsolatedJvm(configFile, config, methodId, round);
                    } else if (methodFactory != null) {
                        try (RetrievalMethod method = methodFactory.create(methodId)) {
                            PreparationStats stats = method.prepare(
                                    evalDataset.corpus(), new PreparationContext(config, config.assetCacheDir()));
                            workerResult = executeMethodRound(
                                    method, stats, trainData.warmupQueries(), orderedEvalQueries, config, round);
                        }
                    } else {
                        RetrievalMethod method = sharedInstances.get(methodId);
                        PreparationStats stats = sharedStats.get(methodId);
                        workerResult = executeMethodRound(
                                method, stats, trainData.warmupQueries(), orderedEvalQueries, config, round);
                    }
                    double stepSec = (System.nanoTime() - stepStart) / 1_000_000_000.0;
                    System.err.printf(Locale.ROOT, "[FusionIR] Round %d/%d (%d/%d) %s done (%.2fs)%n",
                            round, config.benchmarkRounds(), currentStep, totalSteps, methodId.name(), stepSec);

                    samplingMethod = workerResult.memorySamplingMethod();
                    allLatencySamples.addAll(workerResult.latencySamples());
                    workerResult.metadata().forEach((key, value) -> {
                        if (key.endsWith("_cache_hit")) {
                            extraMetadata.putIfAbsent(methodId.name() + ".first_round." + key, value);
                        } else {
                            extraMetadata.put(key, value);
                        }
                    });

                    if (round == 1) {
                        roundOneRankings.put(methodId, workerResult.rankings());
                        costsByMethod.put(methodId, workerResult.methodCost());
                    } else {
                        verifyRankingsConsistent(roundOneRankings.get(methodId), workerResult.rankings(), round);
                        ExperimentResult.MethodCost existing = costsByMethod.get(methodId);
                        Map<String, Long> firstTimings = new LinkedHashMap<>(existing.buildTimesNanos());
                        workerResult.methodCost().buildTimesNanos().forEach(firstTimings::putIfAbsent);
                        long maxPeak = Math.max(
                                existing.peakProcessMemoryBytes(),
                                workerResult.methodCost().peakProcessMemoryBytes());
                        costsByMethod.put(methodId, new ExperimentResult.MethodCost(
                                methodId,
                                firstTimings,
                                existing.artifactSizesBytes(),
                                maxPeak));
                    }
                }
            }
        } finally {
            if (sharedInstances != null) {
                IOException closeErr = null;
                for (RetrievalMethod m : methods) {
                    try {
                        m.close();
                    } catch (IOException e) {
                        if (closeErr == null) {
                            closeErr = e;
                        } else {
                            closeErr.addSuppressed(e);
                        }
                    }
                }
                if (closeErr != null) {
                    throw closeErr;
                }
            }
        }

        List<QueryRanking> finalRankings = new ArrayList<>();
        List<ExperimentResult.MethodCost> finalCosts = new ArrayList<>();
        for (Id id : methodOrder) {
            List<QueryRanking> list = roundOneRankings.get(id);
            if (list != null) {
                finalRankings.addAll(list);
            }
            ExperimentResult.MethodCost cost = costsByMethod.get(id);
            if (cost != null) {
                finalCosts.add(cost);
            }
        }

        EvaluationReport report = evaluator.evaluate(
                evalDataset.queries(),
                evalDataset.judgments(),
                finalRankings,
                config.evaluationCutoff());

        if (!configSha256.equals(Hashing.sha256Hex(configFile))) {
            throw new IOException("實驗期間設定檔已變更：" + configFile);
        }

        RunManifest manifest = buildManifest(
                config,
                evalDataset,
                trainData.overlapNote(),
                samplingMethod,
                extraMetadata);

        return new ExperimentResult(manifest, finalRankings, allLatencySamples, finalCosts, report);
    }

    /** 供獨立子程序 {@code run-method} 執行單一方法與單一輪次並輸出 {@code worker-result.json}。 */
    public void runSingleMethod(Path configFile, Id methodId, int round, Path workerOutDir) throws IOException {
        Objects.requireNonNull(configFile, "configFile");
        Objects.requireNonNull(methodId, "methodId");
        Objects.requireNonNull(workerOutDir, "workerOutDir");
        if (round < 1) {
            throw new IllegalArgumentException("round must be >= 1");
        }

        ExperimentConfig config = ExperimentConfig.load(configFile);
        Dataset evalDataset = datasetLoader.load(config.datasetDir(), config.evalSplit());
        TrainData trainData = loadTrainData(config, evalDataset);
        List<Dataset.Query> orderedEvalQueries = orderQueries(evalDataset.queries(), config.randomSeed());

        MethodFactory factory = methodFactory != null ? methodFactory : defaultMethodFactory();
        Files.createDirectories(workerOutDir);

        WorkerResult result;
        try (RetrievalMethod method = factory.create(methodId)) {
            PreparationStats stats = method.prepare(
                    evalDataset.corpus(), new PreparationContext(config, config.assetCacheDir()));
            result = executeMethodRound(method, stats, trainData.warmupQueries(), orderedEvalQueries, config, round);
        }

        MAPPER.writerWithDefaultPrettyPrinter()
                .writeValue(workerOutDir.resolve("worker-result.json").toFile(), result);
    }

    private WorkerResult executeMethodRound(
            RetrievalMethod method,
            PreparationStats prepStats,
            List<Dataset.Query> warmupQueries,
            List<Dataset.Query> evalQueries,
            ExperimentConfig config,
            int round) throws IOException {
        for (Dataset.Query warmup : warmupQueries) {
            method.retrieve(warmup.text(), config.topK());
        }
        if (method instanceof SemanticRetrieval semantic) {
            semantic.resetQueryTruncatedCount();
        } else if (method instanceof HybridRetrieval hybrid
                && hybrid.semantic() instanceof SemanticRetrieval semantic) {
            semantic.resetQueryTruncatedCount();
        }

        List<QueryRanking> rankings = new ArrayList<>(evalQueries.size());
        List<ExperimentResult.LatencySample> samples = new ArrayList<>(evalQueries.size());

        for (Dataset.Query query : evalQueries) {
            long start = System.nanoTime();
            Ranking ranking = method.retrieve(query.text(), config.topK());
            long elapsed = System.nanoTime() - start;

            rankings.add(new QueryRanking(query.id(), method.id(), ranking));
            samples.add(new ExperimentResult.LatencySample(query.id(), method.id(), round, elapsed));
        }

        ProcessMemoryProbe.ProbeResult mem = ProcessMemoryProbe.samplePeakMemory();
        Map<String, String> metadata = new LinkedHashMap<>(prepStats.metadata());
        if (method instanceof SemanticRetrieval semantic) {
            metadata.put("query_truncated_count_semantic", Long.toString(semantic.queryTruncatedCount()));
        } else if (method instanceof HybridRetrieval hybrid
                && hybrid.semantic() instanceof SemanticRetrieval semantic) {
            metadata.put("query_truncated_count_hybrid", Long.toString(semantic.queryTruncatedCount()));
        }

        ExperimentResult.MethodCost cost = new ExperimentResult.MethodCost(
                method.id(),
                prepStats.buildTimesNanos(),
                prepStats.artifactSizesBytes(),
                mem.peakBytes());

        return new WorkerResult(rankings, samples, cost, mem.method(), metadata);
    }

    private WorkerResult runInIsolatedJvm(
            Path configFile, ExperimentConfig config, Id methodId, int round) throws IOException {
        Path workerDir = Files.createTempDirectory("fusionir-worker-");
        try {
            String javaBin = Path.of(
                    System.getProperty("java.home"),
                    "bin",
                    System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java")
                    .toString();

            List<String> cmd = new ArrayList<>();
            cmd.add(javaBin);
            if (!config.jvmArgs().isBlank()) {
                Collections.addAll(cmd, config.jvmArgs().strip().split("\\s+"));
            }
            cmd.add("-Dsun.stdout.encoding=UTF-8");
            cmd.add("-Dsun.stderr.encoding=UTF-8");
            cmd.add("-Dstdout.encoding=UTF-8");
            cmd.add("-Dstderr.encoding=UTF-8");
            cmd.add("-cp");
            cmd.add(System.getProperty("java.class.path"));
            cmd.add("ir.fusionir.cli.Main");
            cmd.add("run-method");
            cmd.add("--config");
            cmd.add(configFile.toAbsolutePath().toString());
            cmd.add("--method");
            cmd.add(methodId.name());
            cmd.add("--round");
            cmd.add(Integer.toString(round));
            cmd.add("--out");
            cmd.add(workerDir.toAbsolutePath().toString());

            Process process = new ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .start();
            StringBuilder logBuffer = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    logBuffer.append(line).append(System.lineSeparator());
                    if (line.startsWith("[FusionIR]")) {
                        System.err.println(line);
                    }
                }
            }
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IOException("子 JVM 執行失敗（method=" + methodId + ", round=" + round
                        + ", exit=" + exitCode + "）：\n" + logBuffer);
            }
            Path resultFile = workerDir.resolve("worker-result.json");
            return MAPPER.readValue(resultFile.toFile(), WorkerResult.class);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("等待子 JVM 執行時被中斷", e);
        } finally {
            deleteRecursively(workerDir);
        }
    }

    private static void verifyRankingsConsistent(
            List<QueryRanking> expectedList, List<QueryRanking> actualList, int round) throws IOException {
        Map<String, List<String>> expectedIds = new HashMap<>();
        for (QueryRanking qr : expectedList) {
            expectedIds.put(qr.queryId(), qr.ranking().hits().stream().map(Hit::documentId).toList());
        }
        for (QueryRanking qr : actualList) {
            List<String> actualIds = qr.ranking().hits().stream().map(Hit::documentId).toList();
            List<String> ref = expectedIds.get(qr.queryId());
            if (!Objects.equals(ref, actualIds)) {
                throw new IOException("第 " + round + " 輪排名與第 1 輪不一致："
                        + qr.method() + " / " + qr.queryId());
            }
        }
    }

    private TrainData loadTrainData(ExperimentConfig config, Dataset evalDataset) throws IOException {
        int requested = config.warmupQueryCount();
        Path trainQrels = config.datasetDir().resolve("qrels").resolve("train.tsv");
        if (!Files.isRegularFile(trainQrels)) {
            if (requested > 0) {
                throw new IOException("暖機需要 train.tsv：" + trainQrels);
            }
            return new TrainData(List.of(), "train.tsv not found; warmup disabled", null);
        }
        if (config.evalSplit() == DatasetLoader.Split.TRAIN) {
            if (requested > 0) {
                throw new IOException("評估 TRAIN split 時請設定 benchmark.warmup.queries=0，以免暖機和評估使用相同查詢");
            }
            return new TrainData(List.of(), "TRAIN split; warmup disabled", Hashing.sha256Hex(trainQrels));
        }
        Dataset trainDataset = datasetLoader.load(config.datasetDir(), DatasetLoader.Split.TRAIN);

        Set<String> evalIds = new HashSet<>();
        Set<String> evalTexts = new HashSet<>();
        for (Dataset.Query q : evalDataset.queries()) {
            evalIds.add(q.id());
            evalTexts.add(normalizeQueryText(q.text()));
        }
        int idOverlap = 0;
        int textOverlap = 0;
        int excluded = 0;
        List<Dataset.Query> eligible = new ArrayList<>();
        for (Dataset.Query q : trainDataset.queries()) {
            boolean sameId = evalIds.contains(q.id());
            boolean sameText = evalTexts.contains(normalizeQueryText(q.text()));
            idOverlap += sameId ? 1 : 0;
            textOverlap += sameText ? 1 : 0;
            if (sameId || sameText) {
                excluded++;
            } else {
                eligible.add(q);
            }
        }
        if (eligible.size() < requested) {
            throw new IOException("可用暖機查詢不足：需要 " + requested + " 筆，排除評估重複後有 " + eligible.size() + " 筆");
        }
        eligible.sort(Comparator.comparing(Dataset.Query::id));
        String note = "trainCount=" + trainDataset.queries().size()
                + ", idOverlap=" + idOverlap
                + ", normalizedTextOverlap=" + textOverlap
                + ", excluded=" + excluded
                + ", warmupCount=" + requested;
        return new TrainData(List.copyOf(eligible.subList(0, requested)), note, Hashing.sha256Hex(trainQrels));
    }

    private static String normalizeQueryText(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", " ").strip();
    }

    private static List<Dataset.Query> orderQueries(List<Dataset.Query> queries, long seed) {
        List<Dataset.Query> ordered = new ArrayList<>(queries);
        ordered.sort(Comparator.comparing(Dataset.Query::id));
        Collections.shuffle(ordered, new Random(seed));
        return ordered;
    }

    private static RunManifest buildManifest(
            ExperimentConfig config,
            Dataset evalDataset,
            String overlapNote,
            String samplingMethod,
            Map<String, String> extra) throws IOException {
        String qrelsName = config.evalSplit() == DatasetLoader.Split.TRAIN ? "train.tsv" : "test.tsv";
        Path corpusFile = config.datasetDir().resolve("corpus.jsonl");
        Path queriesFile = config.datasetDir().resolve("queries.jsonl");
        Path qrelsFile = config.datasetDir().resolve("qrels").resolve(qrelsName);

        String modelSha = Files.isRegularFile(config.modelPath())
                ? Hashing.sha256Hex(config.modelPath())
                : "not-present";
        Path actualTokenizer = Files.isDirectory(config.tokenizerPath())
                ? config.tokenizerPath().resolve("tokenizer.json")
                : config.tokenizerPath();
        String tokSha = Files.isRegularFile(actualTokenizer)
                ? Hashing.sha256Hex(actualTokenizer)
                : "not-present";

        String lexicalOpts = "caseFolding=" + config.caseFolding()
                + ",removeStopwords=" + config.removeStopwords()
                + ",stemming=" + config.stemming();
        String semanticOpts = "maxSeqLen=" + config.maxSequenceLength()
                + ",batchSize=" + config.embeddingBatchSize()
                + ",intraThreads=" + config.onnxIntraOpThreads()
                + ",interThreads=" + config.onnxInterOpThreads()
                + ",queryPrefix=" + config.queryPrefix();

        return new RunManifest(
                VERSION,
                Instant.now().toString(),
                config.datasetDir().toString(),
                config.evalSplit().name(),
                Hashing.sha256Hex(corpusFile),
                Hashing.sha256Hex(queriesFile),
                Hashing.sha256Hex(qrelsFile),
                evalDataset.corpus().size(),
                evalDataset.queries().size(),
                overlapNote,
                config.modelId(),
                modelSha,
                tokSha,
                lexicalOpts,
                semanticOpts,
                config.topK(),
                config.evaluationCutoff(),
                config.rrfK(),
                config.rrfCandidateDepth(),
                config.benchmarkRounds(),
                config.warmupQueryCount(),
                config.randomSeed(),
                config.isolatedJvm(),
                config.jvmArgs(),
                System.getProperty("java.version", ""),
                System.getProperty("os.name", ""),
                System.getProperty("os.arch", ""),
                Runtime.getRuntime().availableProcessors(),
                samplingMethod,
                config.queryLabelsPath() == null ? null : config.queryLabelsPath().toString(),
                extra
        );
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            List<Path> entries = stream.sorted(Comparator.reverseOrder()).toList();
            for (Path entry : entries) {
                Files.deleteIfExists(entry);
            }
        }
    }

    private record TrainData(List<Dataset.Query> warmupQueries, String overlapNote, String qrelsSha256) {
    }

    public record WorkerResult(
            List<QueryRanking> rankings,
            List<ExperimentResult.LatencySample> latencySamples,
            ExperimentResult.MethodCost methodCost,
            String memorySamplingMethod,
            Map<String, String> metadata) {
    }
}
