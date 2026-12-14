package ir.fusionir.retrieval;

import ir.fusionir.experiment.ExperimentConfig;

import java.io.IOException;
import java.io.PrintStream;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 正式實驗前的本地 ONNX 模型與 Tokenizer 驗證工具（對應系統設計 3.2 節）。
 * 檢查本地載入、維度、L2 norm、單筆與批次輸出一致性、長文本截斷與小樣本排序。
 */
public final class ModelVerifier {

    private static final double NORM_TOLERANCE = 1e-3;
    private static final double BATCH_CONSISTENCY_TOLERANCE = 1e-3;

    private ModelVerifier() {
    }

    public static void verify(ExperimentConfig config, PrintStream output) throws IOException {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(output, "output");

        try (OnnxBgeTextEncoder encoder = new OnnxBgeTextEncoder(config)) {
            verifyWithEncoder(encoder, config, output);
        }
    }

    static void verifyWithEncoder(TextEncoder encoder, ExperimentConfig config, PrintStream output)
            throws IOException {
        String query = config.queryPrefix() + "Aspirin lowers heart attack risk.";
        String relevantDoc = "Aspirin reduces myocardial infarction and cardiovascular mortality.";
        String irrelevantDoc = "Orbital resonance governs the motion of exoplanets in binary star systems.";

        float[] singleQuery = encoder.encode(query);
        float[] singleRel = encoder.encode(relevantDoc);
        float[] singleIrr = encoder.encode(irrelevantDoc);

        float[][] batch = encoder.encodeBatch(List.of(query, relevantDoc, irrelevantDoc));
        if (batch.length != 3) {
            throw new IOException("批次編碼筆數錯誤：" + batch.length);
        }

        int dim = singleQuery.length;
        double queryNorm = l2Norm(singleQuery);
        double relNorm = l2Norm(singleRel);
        if (Math.abs(queryNorm - 1.0) > NORM_TOLERANCE || Math.abs(relNorm - 1.0) > NORM_TOLERANCE) {
            throw new IOException(String.format(Locale.ROOT,
                    "L2 norm 異常：query=%.6f, doc=%.6f", queryNorm, relNorm));
        }

        double maxDiff = Math.max(
                maxAbsDiff(singleQuery, batch[0]),
                Math.max(maxAbsDiff(singleRel, batch[1]), maxAbsDiff(singleIrr, batch[2])));
        if (maxDiff > BATCH_CONSISTENCY_TOLERANCE) {
            throw new IOException(String.format(Locale.ROOT,
                    "單筆與批次編碼差異過大：maxAbsDiff=%.6f", maxDiff));
        }

        double simRel = dot(singleQuery, singleRel);
        double simIrr = dot(singleQuery, singleIrr);
        if (!(simRel > simIrr)) {
            throw new IOException(String.format(Locale.ROOT,
                    "小樣本語意排序異常：relevant=%.6f <= irrelevant=%.6f", simRel, simIrr));
        }

        // 驗證超過 maxSequenceLength 的長文本截斷
        encoder.resetTruncatedCount();
        String longText = "scientific evidence ".repeat(Math.max(100, config.maxSequenceLength() + 64));
        float[] longVec = encoder.encode(longText);
        if (longVec.length != dim) {
            throw new IOException("長文本輸出維度不一致：" + longVec.length + " vs " + dim);
        }
        long truncated = encoder.truncatedCount();
        if (truncated < 1) {
            throw new IOException("長文本未觸發預期的尾端截斷計數（maxSequenceLength="
                    + config.maxSequenceLength() + "）");
        }

        output.println("=== FusionIR Model Verification PASSED ===");
        output.println("Model ID:            " + config.modelId());
        output.println("Embedding dimension: " + dim);
        output.printf(Locale.ROOT, "L2 norm (query/doc): %.6f / %.6f%n", queryNorm, relNorm);
        output.printf(Locale.ROOT, "Single vs batch diff: %.6e%n", maxDiff);
        output.printf(Locale.ROOT, "Sample cosine sim:   relevant=%.4f > irrelevant=%.4f%n", simRel, simIrr);
        output.println("Long-text truncated: " + truncated + " (maxSeqLen=" + config.maxSequenceLength() + ")");
    }

    private static double l2Norm(float[] v) {
        double sum = 0.0;
        for (float x : v) {
            sum += (double) x * x;
        }
        return Math.sqrt(sum);
    }

    private static double maxAbsDiff(float[] a, float[] b) throws IOException {
        if (a.length != b.length) {
            throw new IOException("向量維度不一致：" + a.length + " vs " + b.length);
        }
        double max = 0.0;
        for (int i = 0; i < a.length; i++) {
            max = Math.max(max, Math.abs(a[i] - b[i]));
        }
        return max;
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += (double) a[i] * b[i];
        }
        return sum;
    }
}
