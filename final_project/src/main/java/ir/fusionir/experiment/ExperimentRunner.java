package ir.fusionir.experiment;

import ir.fusionir.dataset.DatasetLoader;
import ir.fusionir.evaluation.Evaluator;
import ir.fusionir.retrieval.RetrievalMethod;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** The composition point for running the same benchmark against all registered methods. */
public record ExperimentRunner(
        DatasetLoader datasetLoader, List<RetrievalMethod> methods, Evaluator evaluator) {

    public ExperimentRunner {
        methods = List.copyOf(methods);
    }

    public ExperimentResult run(Path configFile) throws IOException {
        throw new UnsupportedOperationException("Benchmark 執行流程尚未實作。");
    }
}
