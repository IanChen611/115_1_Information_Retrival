package ir.fusionir.dataset;

import java.util.List;

/** The complete corpus and the queries and judgments for a single split. */
public record Dataset(List<Document> corpus, List<Query> queries, List<Judgment> judgments) {
    public Dataset {
        corpus = List.copyOf(corpus);
        queries = List.copyOf(queries);
        judgments = List.copyOf(judgments);
    }

    public record Document(String id, String title, String text) {
    }

    public record Query(String id, String text) {
    }

    public record Judgment(String queryId, String documentId, int relevance) {
    }
}
