package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.util.List;

/** HW2 BM25 排序與文件長度統計的接入點。 */
public final class Bm25Retrieval implements RetrievalMethod {

    @Override
    public Id id() {
        return Id.BM25;
    }

    @Override
    public void prepare(List<Dataset.Document> corpus) {
        throw new UnsupportedOperationException("BM25 索引準備尚未實作");
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        throw new UnsupportedOperationException("BM25 檢索尚未實作");
    }
}
