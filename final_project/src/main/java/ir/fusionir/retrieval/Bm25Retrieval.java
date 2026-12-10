package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.lexical.hw2.Weighting;

import java.io.IOException;
import java.util.List;

/** HW2 BM25 排序與文件長度統計的接入點。 */
public final class Bm25Retrieval implements RetrievalMethod {

    private final LexicalBase base = new LexicalBase();

    @Override
    public Id id() {
        return Id.BM25;
    }

    @Override
    public PreparationStats prepare(List<Dataset.Document> corpus, PreparationContext context) throws IOException {
        return base.prepare(corpus, context);
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        return base.retrieve(queryText, topK, Weighting.BM25);
    }

    @Override
    public void close() throws IOException {
        base.close();
    }
}
