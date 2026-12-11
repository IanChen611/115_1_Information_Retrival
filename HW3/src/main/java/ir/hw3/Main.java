package ir.hw3;

import ir.hw2.index.SearchIndexBuilder;
import ir.hw2.rank.Weighting;
import ir.hw3.index.RagIndexBuilder;
import ir.hw3.index.SpecialTokens;
import ir.hw3.rag.OllamaClient;
import ir.hw3.rag.PromptBuilder;
import ir.hw3.rag.Retriever;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * HW3 命令列入口：LLM + RAG（retriever function，作業投影片的方法 2）。
 *
 * <pre>
 * java -Xmx4g -jar hw3.jar index --input 10.warc.gz [--inject config/special_tokens.tsv] [--output index]
 * java -jar hw3.jar search [HW2 的選項] 查詢                         HW2 的搜尋功能
 * java -jar hw3.jar rag [選項] Who has student ID 112820042?        單次提問
 * java -jar hw3.jar rag [選項]                                       互動模式 prompt&gt;
 * java -jar hw3.jar rag --prompts p.txt --output out.md              批次（預設同時跑有／無 RAG）
 * </pre>
 */
public final class Main {

    enum Mode {
        RAG("有 RAG"), NO_RAG("無 RAG"), COMPARE("有無 RAG 對照");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (args[0]) {
            case "index" -> index(rest);
            case "search" -> ir.hw2.Main.main(args);
            case "rag" -> rag(rest);
            default -> usage();
        }
    }

    private static void index(String[] args) throws IOException {
        List<Path> inputs = new ArrayList<>();
        Path output = Path.of("index");
        Path inject = null;
        int championSize = SearchIndexBuilder.DEFAULT_CHAMPION_SIZE;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--input" -> inputs.add(Path.of(value(args, ++i)));
                case "--output" -> output = Path.of(value(args, ++i));
                case "--inject" -> inject = Path.of(value(args, ++i));
                case "--champion-size" -> championSize = Integer.parseInt(value(args, ++i));
                default -> usage();
            }
        }
        if (inputs.isEmpty() || championSize < 1) {
            usage();
        }
        SpecialTokens specials = inject == null ? SpecialTokens.none() : SpecialTokens.load(inject);
        RagIndexBuilder.build(inputs, output, specials, championSize, System.err);
    }

    private static void rag(String[] args) throws IOException {
        Path indexDir = Path.of("index");
        String model = "qwen2.5:7b";
        String url = "http://localhost:11434";
        Weighting weighting = Weighting.BM25;
        int topK = 3;
        int passageChars = 1200;
        int contextLength = 8192;
        Mode mode = null;
        boolean showContext = false;
        Path prompts = null;
        Path output = null;
        List<String> words = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--index-dir" -> indexDir = Path.of(value(args, ++i));
                case "--model" -> model = value(args, ++i);
                case "--ollama-url" -> url = value(args, ++i);
                case "--weighting" -> weighting = Weighting.parse(value(args, ++i));
                case "--top-k" -> topK = Integer.parseInt(value(args, ++i));
                case "--passage-chars" -> passageChars = Integer.parseInt(value(args, ++i));
                case "--num-ctx" -> contextLength = Integer.parseInt(value(args, ++i));
                case "--no-rag" -> mode = Mode.NO_RAG;
                case "--compare" -> mode = Mode.COMPARE;
                case "--show-context" -> showContext = true;
                case "--prompts" -> prompts = Path.of(value(args, ++i));
                case "--output" -> output = Path.of(value(args, ++i));
                default -> words.add(args[i]);
            }
        }
        if (mode == null) {
            mode = prompts != null ? Mode.COMPARE : Mode.RAG;
        }

        OllamaClient llm = new OllamaClient(url, model, contextLength);
        PrintStream console = System.out;
        if (output != null && output.toAbsolutePath().getParent() != null) {
            Files.createDirectories(output.toAbsolutePath().getParent());
        }
        try (Retriever retriever = new Retriever(indexDir, weighting, passageChars);
             PrintWriter file = output == null ? null
                     : new PrintWriter(Files.newBufferedWriter(output, StandardCharsets.UTF_8))) {
            Session session = new Session(retriever, llm, topK, showContext, console, file);
            if (file != null) {
                file.printf("# HW3 RAG 執行結果%n%n- 模型：`%s`（Ollama）%n- 檢索：HW2 搜尋引擎（%s），top-%d，"
                                + "每篇取 %d 字元的相關片段%n- 文件數：%d%n- 產生時間：%s%n",
                        model, weighting.label(), topK, passageChars, retriever.documentCount(),
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            }
            if (prompts != null) {
                for (String line : Files.readAllLines(prompts, StandardCharsets.UTF_8)) {
                    if (!line.isBlank() && !line.startsWith("#")) {
                        session.run(line.strip(), mode);
                    }
                }
            } else if (!words.isEmpty()) {
                session.run(String.join(" ", words), mode);
            } else {
                interactive(session, mode, console, retriever.documentCount(), model);
            }
        }
    }

    private static void interactive(Session session, Mode mode, PrintStream console, int documents, String model)
            throws IOException {
        System.err.printf("%d documents loaded, model %s. Mode: %s%n", documents, model, mode.label);
        System.err.println("Commands: :rag  :norag  :compare  (switch mode)   exit (quit)");
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        while (true) {
            console.print("prompt> ");
            console.flush();
            String line = in.readLine();
            if (line == null || line.strip().equalsIgnoreCase("exit")) {
                break;
            }
            line = line.strip();
            switch (line) {
                case "" -> {
                }
                case ":rag" -> mode = Mode.RAG;
                case ":norag" -> mode = Mode.NO_RAG;
                case ":compare" -> mode = Mode.COMPARE;
                default -> session.run(line, mode);
            }
            if (line.startsWith(":")) {
                System.err.println("Mode: " + mode.label);
            }
        }
    }

    /** 執行一個 prompt：檢索 → 組 prompt → 呼叫 LLM，輸出到主控台（與 Markdown 檔）。 */
    private record Session(Retriever retriever, OllamaClient llm, int topK, boolean showContext,
                           PrintStream console, PrintWriter file) {

        void run(String prompt, Mode mode) {
            md("%n---%n%n## Prompt：`%s`%n", prompt);
            try {
                if (mode != Mode.RAG) {
                    section("無 RAG（只把 prompt 交給 LLM）");
                    answer(PromptBuilder.withoutRag(prompt));
                }
                if (mode != Mode.NO_RAG) {
                    long start = System.nanoTime();
                    Retriever.Result result = retriever.retrieve(prompt, topK);
                    double millis = (System.nanoTime() - start) / 1e6;
                    section("有 RAG（先以 HW2 搜尋引擎檢索，再把文件片段放進 prompt）");
                    printRetrieval(result, millis);
                    answer(PromptBuilder.withRag(prompt, result.docs()));
                }
            } catch (IOException e) {
                console.println();
                console.println("錯誤：" + e.getMessage());
                md("%n> 錯誤：%s%n", e.getMessage());
            }
            if (file != null) {
                file.flush();
            }
        }

        private void printRetrieval(Retriever.Result result, double millis) {
            console.printf(Locale.ROOT, "Search query: %s  (%d matching documents, %.1f ms)%n",
                    result.query(), result.matched(), millis);
            md("%n檢索查詢：`%s`（符合 %d 篇，%.1f ms）%n%n", result.query(), result.matched(), millis);
            for (String note : result.notes()) {
                console.println("# " + note);
                md("> %s%n%n", note);
            }
            if (result.docs().isEmpty()) {
                console.println("(no documents retrieved)");
                md("（沒有檢索到文件）%n");
                return;
            }
            md("| # | docId | Document ID (TREC-ID) | BM25 | URL |%n|---|---|---|---|---|%n");
            for (Retriever.Doc doc : result.docs()) {
                console.printf(Locale.ROOT, "  [%d] docId %d  %s  score %.3f  %s%n",
                        doc.rank(), doc.docId(), doc.trecId(), doc.score(), doc.url());
                md("| %d | %d | %s | %.3f | %s |%n", doc.rank(), doc.docId(), doc.trecId(), doc.score(), doc.url());
                if (showContext) {
                    console.println("      " + doc.passage());
                }
            }
            md("%n<details><summary>放進 prompt 的文件片段</summary>%n%n");
            for (Retriever.Doc doc : result.docs()) {
                md("**[Document %d] %s**%n%n> %s%n%n", doc.rank(), doc.trecId(), doc.passage());
            }
            md("</details>%n");
        }

        private void answer(List<PromptBuilder.Message> messages) throws IOException {
            console.printf("%n[%s] ", llm.model());
            console.flush();
            long start = System.nanoTime();
            String text = llm.chat(messages, piece -> {
                console.print(piece);
                console.flush();
            });
            double seconds = (System.nanoTime() - start) / 1e9;
            console.printf(Locale.ROOT, "%n(%.1f s)%n", seconds);
            md("%n**LLM 回答**（%.1f 秒）：%n%n%s%n", seconds, quote(text));
        }

        private void section(String title) {
            console.printf("%n===== %s =====%n", title);
            md("%n### %s%n", title);
        }

        private void md(String format, Object... args) {
            if (file != null) {
                file.printf(Locale.ROOT, format, args);
            }
        }

        private static String quote(String text) {
            return "> " + text.strip().replace("\n", "\n> ");
        }
    }

    private static String value(String[] args, int i) {
        if (i >= args.length) {
            usage();
        }
        return args[i];
    }

    private static void usage() {
        System.err.println("""
                Usage:
                  java -Xmx4g -jar hw3.jar index --input <file.warc.gz> [--input ...] [--output <dir>]
                                               [--inject <special_tokens.tsv>]
                  java -jar hw3.jar search [--index-dir <dir>] [HW2 options] <query words...>
                  java -jar hw3.jar rag [options] <prompt...>                       one prompt
                  java -jar hw3.jar rag [options]                                   interactive (prompt>)
                  java -jar hw3.jar rag [options] --prompts <file> [--output <file.md>]   batch

                rag options:
                  --index-dir <dir>         index directory (default: index)
                  --model <name>            Ollama model (default: qwen2.5:7b)
                  --ollama-url <url>        Ollama server (default: http://localhost:11434)
                  --top-k <N>               documents put into the prompt (default: 3)
                  --weighting tfidf|lnc.ltc|bm25   retrieval ranking (default: bm25)
                  --passage-chars <N>       characters taken from each document (default: 1200)
                  --num-ctx <N>             LLM context length (default: 8192)
                  --no-rag                  ask the LLM only, without retrieval
                  --compare                 answer without RAG, then with RAG (default for --prompts)
                  --show-context            print the passages put into the prompt
                """);
        System.exit(2);
    }
}
