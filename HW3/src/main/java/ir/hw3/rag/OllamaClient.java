package ir.hw3.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * 呼叫本機 Ollama 的 REST API（{@code POST /api/chat}，串流模式）。
 *
 * <p>串流回應是一行一個 JSON：{@code {"message":{"role":"assistant","content":"..."},"done":false}}，
 * 最後一行 {@code done=true}。每收到一段文字就交給 {@code onToken}，讓終端機能逐字顯示。
 */
public final class OllamaClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final URI chatUri;
    private final String baseUrl;
    private final String model;
    private final int contextLength;
    private final HttpClient http;

    public OllamaClient(String baseUrl, String model, int contextLength) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.chatUri = URI.create(this.baseUrl + "/api/chat");
        this.model = model;
        this.contextLength = contextLength;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public String model() {
        return model;
    }

    /** @return LLM 的完整回應 */
    public String chat(List<PromptBuilder.Message> messages, Consumer<String> onToken) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(chatUri)
                .timeout(Duration.ofMinutes(10))              // 第一次呼叫要載入模型，可能較久
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(messages), StandardCharsets.UTF_8))
                .build();
        HttpResponse<InputStream> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (ConnectException | HttpConnectTimeoutException e) {
            throw new IOException("無法連線到 Ollama（" + baseUrl + "）。請先安裝並啟動 Ollama，"
                    + "再執行：ollama pull " + model, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }

        try (BufferedReader in = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            if (response.statusCode() != 200) {
                String body = in.lines().reduce("", String::concat);
                throw new IOException("Ollama 回傳 HTTP " + response.statusCode() + "：" + errorMessage(body)
                        + (response.statusCode() == 404 ? "（模型不存在時請執行 ollama pull " + model + "）" : ""));
            }
            StringBuilder answer = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JsonNode node = JSON.readTree(line);
                if (node.hasNonNull("error")) {
                    throw new IOException("Ollama 錯誤：" + node.get("error").asText());
                }
                String piece = node.path("message").path("content").asText("");
                if (!piece.isEmpty()) {
                    answer.append(piece);
                    onToken.accept(piece);
                }
                if (node.path("done").asBoolean(false)) {
                    break;
                }
            }
            return answer.toString();
        }
    }

    String requestBody(List<PromptBuilder.Message> messages) throws IOException {
        ObjectNode root = JSON.createObjectNode();
        root.put("model", model);
        root.put("stream", true);
        ArrayNode array = root.putArray("messages");
        for (PromptBuilder.Message m : messages) {
            array.addObject().put("role", m.role()).put("content", m.content());
        }
        ObjectNode options = root.putObject("options");
        options.put("temperature", 0);                 // 讓同一個 prompt 的回答穩定，方便比較有無 RAG
        options.put("seed", 42);
        options.put("num_ctx", contextLength);
        return JSON.writeValueAsString(root);
    }

    private static String errorMessage(String body) {
        try {
            JsonNode node = JSON.readTree(body);
            if (node.hasNonNull("error")) {
                return node.get("error").asText();
            }
        } catch (IOException ignored) {
            // 不是 JSON 就原樣顯示
        }
        return body;
    }
}
