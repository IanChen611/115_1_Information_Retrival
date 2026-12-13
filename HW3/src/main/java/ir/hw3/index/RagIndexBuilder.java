package ir.hw3.index;

import ir.hw1.index.Indexer;
import ir.hw1.index.PositionalIndexer;
import ir.hw1.parser.Document;
import ir.hw1.parser.DocumentSource;
import ir.hw1.parser.WarcReader;
import ir.hw1.text.DefaultTokenizer;
import ir.hw1.text.StopwordList;
import ir.hw1.text.Tokenizer;
import ir.hw1.text.TokenizerOptions;
import ir.hw2.index.SearchIndexBuilder;
import ir.hw3.store.DocumentStore;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * HW3 的建索引流程：HW1 位置索引 + HW2 搜尋檔（lexicon、norms、champions），
 * 再加上 RAG 需要的文件全文庫（{@link DocumentStore}）與特殊 token 的埋入。
 */
public final class RagIndexBuilder {

    private RagIndexBuilder() {
    }

    /** @return 建立的文件數 */
    public static int build(List<Path> inputs, Path output, SpecialTokens specials, int championSize,
                            PrintStream log) throws IOException {
        // 與 HW2 相同：case folding + 停用詞 + stemming，選項寫進 meta.properties 供查詢沿用
        TokenizerOptions options = TokenizerOptions.all();
        Tokenizer tokenizer = new DefaultTokenizer(options, StopwordList.loadDefault());
        Files.createDirectories(output);
        Path work = output.resolve("blocks-tmp");
        Indexer indexer = new PositionalIndexer(work, 128L * 1024 * 1024);

        long start = System.currentTimeMillis();
        int count = 0;
        Set<String> injected = new HashSet<>();
        try (DocumentSource source = new WarcReader(inputs);
             BufferedWriter docs = Files.newBufferedWriter(output.resolve("docs.txt"), StandardCharsets.UTF_8);
             DocumentStore.Writer store = new DocumentStore.Writer(output)) {
            while (source.hasNext()) {
                Document doc = source.next();
                String text = specials.apply(doc.trecId(), doc.text());
                if (!text.equals(doc.text())) {
                    injected.add(doc.trecId());
                    log.printf("Special token embedded in docId %d (%s)%n", doc.docId(), doc.trecId());
                }
                docs.write(doc.docId() + "\t" + doc.trecId() + "\t" + doc.url());
                docs.newLine();
                indexer.addDocument(doc.docId(), tokenizer.tokenize(text));
                store.add(doc.docId(), text);
                if (++count % 5000 == 0) {
                    log.printf("Indexed %d documents%n", count);
                }
            }
        }
        indexer.finish(output);
        deleteRecursively(work);
        for (String trecId : specials.trecIds()) {
            if (!injected.contains(trecId)) {
                log.printf("WARNING: %s 不在輸入的文件集中，特殊 token 沒有埋入%n", trecId);
            }
        }
        log.printf("Inverted index + document store: %d documents in %.1f s%n", count,
                (System.currentTimeMillis() - start) / 1000.0);

        long prepare = System.currentTimeMillis();
        SearchIndexBuilder.build(output, options, championSize);
        log.printf("Search files (lexicon, norms, champions): %.1f s, output in %s%n",
                (System.currentTimeMillis() - prepare) / 1000.0, output.toAbsolutePath());
        return count;
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }
}
