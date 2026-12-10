package ir.fusionir.cli;

import ir.fusionir.analysis.ResultAnalysis;
import ir.fusionir.dataset.SciFactDatasetLoader;
import ir.fusionir.evaluation.TopKEvaluator;
import ir.fusionir.experiment.ExperimentRunner;
import ir.fusionir.retrieval.RetrievalMethod.Id;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Main {
    private static final String USAGE = """
            FusionIR
              run --config <file> --out <run-directory>
              compare --run-dir <run-directory> --query-id <query-id>
              export --run-dir <run-directory>
              run-method --config <file> --method <method-id> --round <n> --out <worker-directory>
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

        var datasetLoader = new SciFactDatasetLoader();
        var evaluator = new TopKEvaluator();
        var analysis = new ResultAnalysis(datasetLoader, evaluator);
        var runner = new ExperimentRunner(
                datasetLoader,
                List.of(Id.TF_IDF, Id.BM25, Id.SEMANTIC, Id.HYBRID),
                ExperimentRunner.defaultMethodFactory(),
                evaluator);

        try {
            switch (args[0]) {
                case "run" -> {
                    var options = parseOptions(args, "--config", "--out");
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
                case "run-method" -> {
                    var options = parseOptions(args, "--config", "--method", "--round", "--out");
                    Id methodId = Id.valueOf(options.get("--method").strip().toUpperCase(Locale.ROOT));
                    int round = Integer.parseInt(options.get("--round").strip());
                    runner.runSingleMethod(
                            Path.of(options.get("--config")),
                            methodId,
                            round,
                            Path.of(options.get("--out")));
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
