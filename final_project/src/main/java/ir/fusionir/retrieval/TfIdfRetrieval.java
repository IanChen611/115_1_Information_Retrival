package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.lexical.hw2.Weighting;

import java.io.IOException;
import java.util.List;

/** HW2 TF-IDF 排序與文件向量長度的接入點。 */
public final class TfIdfRetrieval implements RetrievalMethod {

    private final LexicalBase base = new LexicalBase();

    @Override
    public Id id() {
        return Id.TF_IDF;
    }

    @Override
    public PreparationStats prepare(List<Dataset.Document> corpus, PreparationContext context) throws IOException {
        return base.prepare(corpus, context);
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        return base.retrieve(queryText, topK, Weighting.TFIDF);
    }

    @Override
    public void close() throws IOException {
        base.close();
    }
}
