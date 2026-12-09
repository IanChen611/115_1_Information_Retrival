package ir.fusionir.dataset;

import java.io.IOException;
import java.nio.file.Path;

/** Loads the corpus and the official queries and judgments for a selected split. */
public interface DatasetLoader {
    enum Split {
        TRAIN, TEST
    }

    Dataset load(Path directory, Split split) throws IOException;
}
