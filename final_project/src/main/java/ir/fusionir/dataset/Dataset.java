package ir.fusionir.dataset;

import java.util.List;
import java.util.Objects;

/** The complete corpus and the queries and judgments for a single split. */
public record Dataset(List<Document> corpus, List<Query> queries, List<Judgment> judgments) {
    public Dataset {
        corpus = List.copyOf(corpus);
        queries = List.copyOf(queries);
        judgments = List.copyOf(judgments);
    }

    public record Document(String id, String title, String text) {
        public Document {
            Objects.requireNonNull(id, "id");
            title = title == null ? "" : title;
            text = text == null ? "" : text;
        }

        /** 依設計規格拼接標題與摘要，空標題僅回傳摘要。 */
        public String fullText() {
            if (title == null || title.isBlank()) {
                return text == null ? "" : text;
            }
            return title + "\n" + (text == null ? "" : text);
        }
    }

    public record Query(String id, String text) {
        public Query {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(text, "text");
        }
    }

    public record Judgment(String queryId, String documentId, int relevance) {
        public Judgment {
            Objects.requireNonNull(queryId, "queryId");
            Objects.requireNonNull(documentId, "documentId");
        }
    }
}
