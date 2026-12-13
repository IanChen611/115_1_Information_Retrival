package ir.hw3;

import ir.hw2.rank.Weighting;
import ir.hw3.index.RagIndexBuilder;
import ir.hw3.index.SpecialTokens;
import ir.hw3.rag.Retriever;
import ir.hw3.store.DocumentStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 建索引（含文件全文庫與特殊 token）→ 檢索的整合測試。 */
class RagIndexTest {

    private static final PrintStream QUIET = new PrintStream(OutputStream.nullOutputStream());

    @Test
    void documentStoreRoundTrip(@TempDir Path dir) throws Exception {
        try (DocumentStore.Writer writer = new DocumentStore.Writer(dir)) {
            writer.add(1, "first document");
            writer.add(2, "");
            writer.add(3, "中文內容 with ümlauts");
        }
        try (DocumentStore store = new DocumentStore(dir)) {
            assertEquals(3, store.documentCount());
            assertEquals("first document", store.text(1));
            assertEquals("", store.text(2));
            assertEquals("中文內容 with ümlauts", store.text(3));
            assertThrows(IllegalArgumentException.class, () -> store.text(4));
        }
    }

    @Test
    void documentStoreRequiresDocIdOrder(@TempDir Path dir) throws Exception {
        try (DocumentStore.Writer writer = new DocumentStore.Writer(dir)) {
            assertThrows(IllegalArgumentException.class, () -> writer.add(2, "skipped docId 1"));
        }
    }

    @Test
    void specialTokenIsIndexedAndRetrieved(@TempDir Path dir) throws Exception {
        Path index = dir.resolve("index");
        SpecialTokens specials = new SpecialTokens(Map.of(
                "clueweb09-en0000-00-00002", "Secret marker: the student ID 112820042 belongs to this page."));
        int count = RagIndexBuilder.build(List.of(sampleWarc()), index, specials, 50, QUIET);
        assertTrue(count >= 2);

        try (DocumentStore store = new DocumentStore(index)) {
            long withToken = java.util.stream.IntStream.rangeClosed(1, store.documentCount())
                    .filter(id -> store.text(id).contains("112820042")).count();
            assertEquals(1, withToken, "只有指定的那一篇被埋入");
        }

        try (Retriever retriever = new Retriever(index, Weighting.BM25, 400)) {
            Retriever.Result result = retriever.retrieve("Who has student ID 112820042?", 3);
            assertFalse(result.docs().isEmpty());
            Retriever.Doc top = result.docs().get(0);
            assertEquals("clueweb09-en0000-00-00002", top.trecId());
            assertTrue(top.passage().contains("112820042"), top.passage());
        }
    }

    @Test
    void loadSpecialTokensFile(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("tokens.tsv");
        Files.writeString(file, "# comment\n\nclueweb09-a\tID 1 here\nclueweb09-b\tID 2 here\n");
        SpecialTokens tokens = SpecialTokens.load(file);
        assertEquals(List.of("clueweb09-a", "clueweb09-b"), List.copyOf(tokens.trecIds()));
        assertEquals("text", tokens.apply("clueweb09-c", "text"));
        assertTrue(tokens.apply("clueweb09-a", "one two three. four five six").contains("ID 1 here"));

        Files.writeString(file, "no-tab-here\n");
        assertThrows(java.io.IOException.class, () -> SpecialTokens.load(file));
    }

    private static Path sampleWarc() throws URISyntaxException {
        return Path.of(RagIndexTest.class.getResource("/warc/sample.warc").toURI());
    }
}
