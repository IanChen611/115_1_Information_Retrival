package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.util.List;

/** HW2 TF-IDF 排序與文件向量長度的接入點。 */
public final class TfIdfRetrieval implements RetrievalMethod {

    @Override
    public Id id() {
        return Id.TF_IDF;
    }

    @Override
    public void prepare(List<Dataset.Document> corpus) {
        throw new UnsupportedOperationException("TF-IDF 索引準備尚未實作");
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        throw new UnsupportedOperationException("TF-IDF 檢索尚未實作");
    }
}
