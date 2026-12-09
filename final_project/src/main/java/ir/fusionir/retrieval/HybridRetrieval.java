package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.util.List;
import java.util.Objects;

/** 注入 BM25 與 Semantic 方法的 RRF 排序接入點。 */
public record HybridRetrieval(RetrievalMethod bm25, RetrievalMethod semantic)
        implements RetrievalMethod {

    public HybridRetrieval {
        Objects.requireNonNull(bm25, "bm25");
        Objects.requireNonNull(semantic, "semantic");
    }

    @Override
    public Id id() {
        return Id.HYBRID;
    }

    @Override
    public void prepare(List<Dataset.Document> corpus) {
        throw new UnsupportedOperationException("Hybrid 檢索資產準備尚未實作");
    }

    @Override
    public Ranking retrieve(String queryText, int topK) {
        throw new UnsupportedOperationException("Hybrid RRF 檢索尚未實作");
    }
}
