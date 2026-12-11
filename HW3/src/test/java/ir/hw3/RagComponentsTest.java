package ir.hw3;

import com.sun.net.httpserver.HttpServer;
import ir.hw1.text.DefaultTokenizer;
import ir.hw1.text.StopwordList;
import ir.hw1.text.TokenizerOptions;
import ir.hw3.rag.OllamaClient;
import ir.hw3.rag.PassageExtractor;
import ir.hw3.rag.PromptBuilder;
import ir.hw3.rag.QuerySanitizer;
import ir.hw3.rag.Retriever;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RagComponentsTest {

    @Test
    void sanitizerRemovesQuerySyntax() {
        assertEquals("What is open source and Linux", QuerySanitizer.toFreeText("What is \"open source\" AND Linux"));
        assertEquals("a b c d", QuerySanitizer.toFreeText("a (b) c*/d"));
        assertEquals("cats or dogs not birds", QuerySanitizer.toFreeText("cats OR dogs NOT birds")
                .toLowerCase());
        assertEquals("", QuerySanitizer.toFreeText(" \"\" "));
    }

    @Test
    void passageExtractorPicksTheMatchingWindow() {
        var tokenizer = new DefaultTokenizer(TokenizerOptions.all(), StopwordList.loadDefault());
        PassageExtractor extractor = new PassageExtractor(tokenizer, 200);
        String filler = "lorem ipsum dolor sit amet consectetur ".repeat(40);
        String text = filler + "The marker 112820042 appears exactly here in the middle. " + filler;
        String passage = extractor.extract(text, Map.of("112820042", 4.0));
        assertTrue(passage.contains("112820042"), passage);
        assertTrue(passage.length() < 300, "片段長度應接近設定值：" + passage.length());
        assertTrue(passage.startsWith("… ") && passage.endsWith(" …"));
        assertEquals("", extractor.extract("   ", Map.of("x", 1.0)));
    }

    @Test
    void ragPromptListsDocumentsThenQuestion() {
        var docs = List.of(new Retriever.Doc(1, 7, "clueweb09-en0000-10-00006", "http://a.test/", 3.2, "passage A"));
        List<PromptBuilder.Message> messages = PromptBuilder.withRag("Who is 112820042?", docs);
        assertEquals("system", messages.get(0).role());
        String user = messages.get(1).content();
        assertTrue(user.contains("[Document 1]"));
        assertTrue(user.contains("Document ID: clueweb09-en0000-10-00006 (docId 7)"));
        assertTrue(user.indexOf("passage A") < user.indexOf("Question: Who is 112820042?"));

        assertEquals(List.of(new PromptBuilder.Message("user", "hi")), PromptBuilder.withoutRag("hi"));
        assertTrue(PromptBuilder.withRag("q", List.of()).get(1).content().contains("no matching documents"));
    }

    @Test
    void ollamaClientStreamsChatResponse() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = fakeOllama(200, """
                {"message":{"role":"assistant","content":"Hello"},"done":false}
                {"message":{"role":"assistant","content":", 世界"},"done":false}
                {"message":{"role":"assistant","content":""},"done":true}
                """, requestBody);
        try {
            OllamaClient client = new OllamaClient(url(server), "qwen2.5:7b", 4096);
            StringBuilder streamed = new StringBuilder();
            String answer = client.chat(PromptBuilder.withoutRag("hi"), streamed::append);
            assertEquals("Hello, 世界", answer);
            assertEquals(answer, streamed.toString());
            String body = requestBody.get();
            assertTrue(body.contains("\"model\":\"qwen2.5:7b\""), body);
            assertTrue(body.contains("\"stream\":true"), body);
            assertTrue(body.contains("\"num_ctx\":4096"), body);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void ollamaClientReportsErrors() throws Exception {
        HttpServer server = fakeOllama(404, "{\"error\":\"model 'nope' not found\"}", new AtomicReference<>());
        try {
            OllamaClient client = new OllamaClient(url(server), "nope", 4096);
            IOException e = assertThrows(IOException.class, () -> client.chat(PromptBuilder.withoutRag("hi"), s -> {
            }));
            assertTrue(e.getMessage().contains("model 'nope' not found"), e.getMessage());
            assertTrue(e.getMessage().contains("ollama pull nope"), e.getMessage());
        } finally {
            server.stop(0);
        }

        OllamaClient offline = new OllamaClient("http://127.0.0.1:1", "qwen2.5:7b", 4096);
        IOException e = assertThrows(IOException.class, () -> offline.chat(PromptBuilder.withoutRag("hi"), s -> {
        }));
        assertTrue(e.getMessage().contains("無法連線到 Ollama"), e.getMessage());
    }

    private static HttpServer fakeOllama(int status, String body, AtomicReference<String> request) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }
}
