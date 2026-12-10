package ir.fusionir.retrieval;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ir.fusionir.experiment.ExperimentConfig;
import ir.fusionir.util.Hashing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 使用 DJL Hugging Face Tokenizers 與 ONNX Runtime Java 在 CPU 執行本地 {@code BAAI/bge-small-en-v1.5} 推論。
 */
public final class OnnxBgeTextEncoder implements TextEncoder {

    private final Path modelPath;
    private final Path tokenizerPath;
    private final String modelId;
    private final int maxSequenceLength;
    private final int intraOpThreads;
    private final int interOpThreads;

    private final OrtEnvironment env;
    private final OrtSession session;
    private final HuggingFaceTokenizer tokenizer;
    private final Set<String> inputNames;
    private final AtomicLong truncatedCount = new AtomicLong();
    private volatile int dimension = -1;
    private volatile String cachedFingerprint;

    public OnnxBgeTextEncoder(ExperimentConfig config) throws IOException {
        this(
                config.modelId(),
                config.modelPath(),
                config.tokenizerPath(),
                config.maxSequenceLength(),
                config.onnxIntraOpThreads(),
                config.onnxInterOpThreads()
        );
    }

    public OnnxBgeTextEncoder(
            String modelId,
            Path modelPath,
            Path tokenizerPath,
            int maxSequenceLength,
            int intraOpThreads,
            int interOpThreads) throws IOException {
        this.modelId = Objects.requireNonNull(modelId, "modelId");
        this.modelPath = Objects.requireNonNull(modelPath, "modelPath");
        this.tokenizerPath = Objects.requireNonNull(tokenizerPath, "tokenizerPath");
        this.maxSequenceLength = maxSequenceLength;
        this.intraOpThreads = intraOpThreads;
        this.interOpThreads = interOpThreads;

        if (!Files.isRegularFile(modelPath)) {
            throw new NoSuchFileException(modelPath.toString(), null, "找不到 ONNX 模型檔：" + modelPath);
        }
        if (!Files.exists(tokenizerPath)) {
            throw new NoSuchFileException(tokenizerPath.toString(), null, "找不到 Tokenizer 檔：" + tokenizerPath);
        }

        this.tokenizer = HuggingFaceTokenizer.builder()
                .optTokenizerPath(tokenizerPath)
                .optMaxLength(maxSequenceLength)
                .optTruncation(true)
                .optPadding(true)
                .optWithOverflowingTokens(true)
                .build();

        try {
            this.env = OrtEnvironment.getEnvironment();
            try (OrtSession.SessionOptions sessionOptions = new OrtSession.SessionOptions()) {
                sessionOptions.setIntraOpNumThreads(intraOpThreads);
                sessionOptions.setInterOpNumThreads(interOpThreads);
                this.session = env.createSession(modelPath.toAbsolutePath().toString(), sessionOptions);
            }
            this.inputNames = session.getInputNames();
        } catch (OrtException e) {
            this.tokenizer.close();
            throw new IOException("初始化 ONNX Runtime Session 失敗：" + modelPath, e);
        }
    }

    @Override
    public float[] encode(String text) throws IOException {
        Objects.requireNonNull(text, "text");
        return encodeBatch(List.of(text))[0];
    }

    @Override
    public float[][] encodeBatch(List<String> texts) throws IOException {
        Objects.requireNonNull(texts, "texts");
        if (texts.isEmpty()) {
            return new float[0][];
        }

        Encoding[] encodings = tokenizer.batchEncode(texts);
        int batchSize = encodings.length;
        int seqLen = 0;
        for (Encoding encoding : encodings) {
            if (encoding.exceedMaxLength() || encoding.getOverflowing().length > 0) {
                truncatedCount.incrementAndGet();
            }
            seqLen = Math.max(seqLen, encoding.getIds().length);
        }

        long[][] inputIds = new long[batchSize][seqLen];
        long[][] attentionMask = new long[batchSize][seqLen];
        long[][] tokenTypeIds = inputNames.contains("token_type_ids") ? new long[batchSize][seqLen] : null;

        for (int i = 0; i < batchSize; i++) {
            long[] ids = encodings[i].getIds();
            long[] mask = encodings[i].getAttentionMask();
            System.arraycopy(ids, 0, inputIds[i], 0, ids.length);
            System.arraycopy(mask, 0, attentionMask[i], 0, mask.length);
            if (tokenTypeIds != null) {
                long[] types = encodings[i].getTypeIds();
                System.arraycopy(types, 0, tokenTypeIds[i], 0, Math.min(types.length, seqLen));
            }
        }

        Map<String, OnnxTensor> inputs = new HashMap<>();
        try {
            if (inputNames.contains("input_ids")) {
                inputs.put("input_ids", OnnxTensor.createTensor(env, inputIds));
            }
            if (inputNames.contains("attention_mask")) {
                inputs.put("attention_mask", OnnxTensor.createTensor(env, attentionMask));
            }
            if (tokenTypeIds != null) {
                inputs.put("token_type_ids", OnnxTensor.createTensor(env, tokenTypeIds));
            }

            try (OrtSession.Result result = session.run(inputs)) {
                Object rawOutput = result.get(0).getValue();
                return extractAndNormalize(rawOutput, batchSize);
            }
        } catch (OrtException e) {
            throw new IOException("ONNX 推論失敗", e);
        } finally {
            for (OnnxTensor tensor : inputs.values()) {
                tensor.close();
            }
        }
    }

    private float[][] extractAndNormalize(Object rawOutput, int batchSize) throws IOException {
        float[][] vectors = new float[batchSize][];
        if (rawOutput instanceof float[][][] hiddenStates) {
            if (hiddenStates.length != batchSize || hiddenStates[0].length == 0) {
                throw new IOException("非預期的 3D ONNX 輸出形狀");
            }
            for (int b = 0; b < batchSize; b++) {
                vectors[b] = normalizeL2(hiddenStates[b][0]);
            }
        } else if (rawOutput instanceof float[][] pooled) {
            if (pooled.length != batchSize) {
                throw new IOException("非預期的 2D ONNX 輸出形狀");
            }
            for (int b = 0; b < batchSize; b++) {
                vectors[b] = normalizeL2(pooled[b]);
            }
        } else {
            throw new IOException("不支援的 ONNX 輸出型別："
                    + (rawOutput == null ? "null" : rawOutput.getClass().getName()));
        }
        return vectors;
    }

    private float[] normalizeL2(float[] raw) throws IOException {
        if (raw.length == 0) {
            throw new IOException("向量維度不可為 0");
        }
        if (dimension < 0) {
            dimension = raw.length;
        } else if (dimension != raw.length) {
            throw new IOException("向量維度不一致：預期 " + dimension + "，實際 " + raw.length);
        }

        double sumSq = 0.0;
        for (float v : raw) {
            if (!Float.isFinite(v)) {
                throw new IOException("Embedding 含有非有限值：" + v);
            }
            sumSq += (double) v * v;
        }
        double norm = Math.sqrt(sumSq);
        if (!Double.isFinite(norm) || norm <= 0.0) {
            throw new IOException("拒絕零向量或非有限 norm：" + norm);
        }

        float[] normalized = Arrays.copyOf(raw, raw.length);
        for (int i = 0; i < normalized.length; i++) {
            normalized[i] = (float) (normalized[i] / norm);
            if (!Float.isFinite(normalized[i])) {
                throw new IOException("正規化後產生非有限值");
            }
        }
        return normalized;
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public long truncatedCount() {
        return truncatedCount.get();
    }

    @Override
    public void resetTruncatedCount() {
        truncatedCount.set(0);
    }

    @Override
    public String fingerprint() throws IOException {
        if (cachedFingerprint == null) {
            String modelHash = Hashing.sha256Hex(modelPath);
            Path actualTokenizer = Files.isDirectory(tokenizerPath)
                    ? tokenizerPath.resolve("tokenizer.json")
                    : tokenizerPath;
            String tokHash = Files.isRegularFile(actualTokenizer)
                    ? Hashing.sha256Hex(actualTokenizer)
                    : Hashing.sha256Hex(tokenizerPath.toString());
            cachedFingerprint = Hashing.sha256Hex(
                    modelId + "|" + modelHash + "|" + tokHash + "|maxLen=" + maxSequenceLength);
        }
        return cachedFingerprint;
    }

    @Override
    public Map<String, Long> modelArtifactSizesBytes() throws IOException {
        Map<String, Long> sizes = new LinkedHashMap<>();
        sizes.put("semantic_model", Files.size(modelPath));
        Path actualTokenizer = Files.isDirectory(tokenizerPath)
                ? tokenizerPath.resolve("tokenizer.json")
                : tokenizerPath;
        if (Files.isRegularFile(actualTokenizer)) {
            sizes.put("semantic_tokenizer", Files.size(actualTokenizer));
        }
        return sizes;
    }

    @Override
    public void close() throws IOException {
        try {
            session.close();
        } catch (OrtException e) {
            throw new IOException("關閉 ONNX Runtime Session 失敗", e);
        } finally {
            tokenizer.close();
        }
    }
}
