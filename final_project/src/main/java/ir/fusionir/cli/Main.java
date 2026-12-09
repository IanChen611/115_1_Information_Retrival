package ir.fusionir.cli;

import ir.fusionir.analysis.ResultAnalysis;
import ir.fusionir.dataset.SciFactDatasetLoader;
import ir.fusionir.evaluation.TopKEvaluator;
import ir.fusionir.experiment.ExperimentRunner;
import ir.fusionir.retrieval.Bm25Retrieval;
import ir.fusionir.retrieval.HybridRetrieval;
import ir.fusionir.retrieval.SemanticRetrieval;
import ir.fusionir.retrieval.TfIdfRetrieval;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Main {
    private static final String USAGE = """
            FusionIR
              run --config <file> --out <run-directory>
              compare --run-dir <run-directory> --query-id <query-id>
              export --run-dir <run-directory>
              --help
            """;

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(execute(args, System.out, System.err));
    }

    static int execute(String[] args, PrintStream output, PrintStream errors) {
        if (args.length == 0 || (args.length == 1 && args[0].equals("--help"))) {
            output.print(USAGE);
            return 0;
        }

        var evaluator = new TopKEvaluator();
        var analysis = new ResultAnalysis(evaluator);

        try {
            switch (args[0]) {
                case "run" -> {
                    var options = parseOptions(args, "--config", "--out");
                    var bm25 = new Bm25Retrieval();
                    var semantic = new SemanticRetrieval();
                    var runner = new ExperimentRunner(
                            new SciFactDatasetLoader(),
                            List.of(new TfIdfRetrieval(), bm25, semantic, new HybridRetrieval(bm25, semantic)),
                            evaluator);
                    var result = runner.run(Path.of(options.get("--config")));
                    analysis.save(result, Path.of(options.get("--out")));
                }
                case "compare" -> {
                    var options = parseOptions(args, "--run-dir", "--query-id");
                    analysis.compare(Path.of(options.get("--run-dir")), options.get("--query-id"), output);
                }
                case "export" -> {
                    var options = parseOptions(args, "--run-dir");
                    analysis.export(Path.of(options.get("--run-dir")));
                }
                default -> throw new IllegalArgumentException("未知命令 " + args[0]);
            }
            return 0;
        } catch (IllegalArgumentException error) {
            errors.println(error.getMessage());
            errors.print(USAGE);
            return 2;
        } catch (IOException | UnsupportedOperationException error) {
            errors.println(error.getMessage());
            return 1;
        }
    }

    private static Map<String, String> parseOptions(String[] args, String... required) {
        var names = Set.of(required);
        if (args.length != 1 + 2 * names.size()) {
            throw new IllegalArgumentException("請提供命令所需的參數和值。");
        }

        Map<String, String> options = new HashMap<>();
        for (int i = 1; i < args.length; i += 2) {
            String flag = args[i];
            String value = args[i + 1];
            if (!names.contains(flag)) {
                throw new IllegalArgumentException("未知參數 " + flag);
            }
            if (value.isBlank() || value.startsWith("--")) {
                throw new IllegalArgumentException("缺少參數值 " + flag);
            }
            if (options.putIfAbsent(flag, value) != null) {
                throw new IllegalArgumentException("重複參數 " + flag);
            }
        }
        return options;
    }
}
