package ir.fusionir.experiment;

import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.lexical.hw2.TokenizerOptions;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/** 強型別實驗設定，從 UTF-8 {@code .properties} 檔案載入並解析相對路徑。 */
public record ExperimentConfig(
        Path datasetDir,
        DatasetLoader.Split evalSplit,
        Path assetCacheDir,
        String modelId,
        Path modelPath,
        Path tokenizerPath,
        String queryPrefix,
        int maxSequenceLength,
        int embeddingBatchSize,
        int onnxIntraOpThreads,
        int onnxInterOpThreads,
        boolean caseFolding,
        boolean removeStopwords,
        boolean stemming,
        int topK,
        int evaluationCutoff,
        int rrfK,
        int rrfCandidateDepth,
        int benchmarkRounds,
        int warmupQueryCount,
        long randomSeed,
        boolean isolatedJvm,
        String jvmArgs,
        Path queryLabelsPath) {

    public static final String DEFAULT_QUERY_PREFIX =
            "Represent this sentence for searching relevant passages: ";

    public ExperimentConfig {
        Objects.requireNonNull(datasetDir, "datasetDir");
        Objects.requireNonNull(evalSplit, "evalSplit");
        Objects.requireNonNull(assetCacheDir, "assetCacheDir");
        Objects.requireNonNull(modelId, "modelId");
        Objects.requireNonNull(modelPath, "modelPath");
        Objects.requireNonNull(tokenizerPath, "tokenizerPath");
        Objects.requireNonNull(queryPrefix, "queryPrefix");
        Objects.requireNonNull(jvmArgs, "jvmArgs");
        if (maxSequenceLength < 2) {
            throw new IllegalArgumentException("maxSequenceLength must be >= 2");
        }
        if (embeddingBatchSize < 1) {
            throw new IllegalArgumentException("embeddingBatchSize must be >= 1");
        }
        if (onnxIntraOpThreads < 1 || onnxInterOpThreads < 1) {
            throw new IllegalArgumentException("ONNX thread counts must be >= 1");
        }
        if (topK < 1 || evaluationCutoff < 1 || rrfCandidateDepth < 1) {
            throw new IllegalArgumentException("topK, evaluationCutoff and rrfCandidateDepth must be >= 1");
        }
        if (rrfK < 1) {
            throw new IllegalArgumentException("rrfK must be >= 1");
        }
        if (benchmarkRounds < 1) {
            throw new IllegalArgumentException("benchmarkRounds must be >= 1");
        }
        if (warmupQueryCount < 0) {
            throw new IllegalArgumentException("warmupQueryCount must be >= 0");
        }
    }

    public TokenizerOptions tokenizerOptions() {
        return new TokenizerOptions(caseFolding, removeStopwords, stemming);
    }

    public static ExperimentConfig load(Path configFile) throws IOException {
        Objects.requireNonNull(configFile, "configFile");
        Path absConfig = configFile.toAbsolutePath().normalize();
        Path baseDir = absConfig.getParent() != null ? absConfig.getParent() : Path.of("").toAbsolutePath();

        Properties props = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(absConfig, StandardCharsets.UTF_8)) {
            props.load(reader);
        }

        String rawDatasetDir = props.getProperty("dataset.dir");
        if (rawDatasetDir == null || rawDatasetDir.isBlank()) {
            throw new IllegalArgumentException("設定檔缺少必要欄位 dataset.dir：" + configFile);
        }

        DatasetLoader.Split split = DatasetLoader.Split.valueOf(
                props.getProperty("dataset.split", "TEST").strip().toUpperCase(Locale.ROOT));

        String rawLabels = props.getProperty("analysis.query.labels");
        Path labelsPath = (rawLabels == null || rawLabels.isBlank()) ? null : resolvePath(baseDir, rawLabels.strip());

        String queryPrefix = props.containsKey("semantic.query.prefix")
                ? props.getProperty("semantic.query.prefix")
                : DEFAULT_QUERY_PREFIX;

        return new ExperimentConfig(
                resolvePath(baseDir, rawDatasetDir.strip()),
                split,
                resolvePath(baseDir, props.getProperty("cache.dir", "data/cache").strip()),
                props.getProperty("semantic.model.id", "BAAI/bge-small-en-v1.5").strip(),
                resolvePath(baseDir, props.getProperty("semantic.model.path",
                        "data/models/bge-small-en-v1.5/onnx/model.onnx").strip()),
                resolvePath(baseDir, props.getProperty("semantic.tokenizer.path",
                        "data/models/bge-small-en-v1.5/tokenizer.json").strip()),
                queryPrefix,
                parseInt(props, "semantic.max.seq.length", 512),
                parseInt(props, "semantic.batch.size", 32),
                parseInt(props, "semantic.onnx.intra.threads", 4),
                parseInt(props, "semantic.onnx.inter.threads", 1),
                parseBoolean(props, "lexical.case.folding", true),
                parseBoolean(props, "lexical.remove.stopwords", false),
                parseBoolean(props, "lexical.stemming", true),
                parseInt(props, "retrieval.top.k", 100),
                parseInt(props, "evaluation.cutoff", 10),
                parseInt(props, "hybrid.rrf.k", 60),
                parseInt(props, "hybrid.candidate.depth", 100),
                parseInt(props, "benchmark.rounds", 5),
                parseInt(props, "benchmark.warmup.queries", 50),
                parseLong(props, "benchmark.seed", 42L),
                parseBoolean(props, "benchmark.isolated.jvm", true),
                props.getProperty("benchmark.jvm.args", "-Xmx4g").strip(),
                labelsPath);
    }

    private static Path resolvePath(Path baseDir, String raw) {
        Path p = Path.of(raw);
        return p.isAbsolute() ? p.normalize() : baseDir.resolve(p).normalize();
    }

    private static int parseInt(Properties props, String key, int defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.strip());
    }

    private static long parseLong(Properties props, String key, long defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Long.parseLong(raw.strip());
    }

    private static boolean parseBoolean(Properties props, String key, boolean defaultValue) {
        String raw = props.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(raw.strip());
    }
}
