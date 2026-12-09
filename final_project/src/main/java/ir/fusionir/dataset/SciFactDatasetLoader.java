package ir.fusionir.dataset;

import java.io.IOException;
import java.nio.file.Path;

/** Entry point for the BEIR SciFact JSONL and TSV files. */
public final class SciFactDatasetLoader implements DatasetLoader {
    @Override
    public Dataset load(Path directory, Split split) throws IOException {
        throw new UnsupportedOperationException("SciFact 資料載入尚未實作。");
    }
}
