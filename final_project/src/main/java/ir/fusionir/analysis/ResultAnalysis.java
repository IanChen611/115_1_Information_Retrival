package ir.fusionir.analysis;

import ir.fusionir.evaluation.Evaluator;
import ir.fusionir.experiment.ExperimentResult;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;

/** Writes raw runs and provides analysis commands over saved results. */
public record ResultAnalysis(Evaluator evaluator) {
    public void save(ExperimentResult result, Path runDirectory) throws IOException {
        throw new UnsupportedOperationException("實驗結果儲存尚未實作。");
    }

    public void compare(Path runDirectory, String queryId, PrintStream output) throws IOException {
        throw new UnsupportedOperationException("指定查詢比較尚未實作。");
    }

    public void export(Path runDirectory) throws IOException {
        throw new UnsupportedOperationException("分析與圖表匯出尚未實作。");
    }
}
