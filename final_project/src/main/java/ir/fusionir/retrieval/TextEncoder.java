package ir.fusionir.retrieval;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** 語意向量編碼器介面，供 ONNX 實作與測試替身共用。 */
public interface TextEncoder extends AutoCloseable {

    float[] encode(String text) throws IOException;

    float[][] encodeBatch(List<String> texts) throws IOException;

    int dimension();

    long truncatedCount();

    void resetTruncatedCount();

    String fingerprint() throws IOException;

    Map<String, Long> modelArtifactSizesBytes() throws IOException;

    @Override
    void close() throws IOException;
}
