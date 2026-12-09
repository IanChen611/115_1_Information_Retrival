package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.util.List;

/** 本地 Embedding 推論與精確向量檢索的接入點。 */
public final class SemanticRetrieval implements RetrievalMethod {

    @Override
    public Id id() {
        return Id.SEMANTIC;
    }

    @Override
    public void prepare(List<Dataset.Document> corpus) {
        throw new UnsupportedOperationException("Semantic 文件向量準備尚未實作");
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        throw new UnsupportedOperationException("Semantic 檢索尚未實作");
    }
}
