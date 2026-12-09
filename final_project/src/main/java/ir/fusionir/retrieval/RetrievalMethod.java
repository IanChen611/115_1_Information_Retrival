package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.io.IOException;
import java.util.List;

/** 檢索方法只接收語料和查詢文字，相關性標註由評估器使用。 */
public interface RetrievalMethod {

    enum Id {
        TF_IDF,
        BM25,
        SEMANTIC,
        HYBRID
    }

    Id id();

    /** 在計時前建置或載入此方法使用的文件資產。 */
    void prepare(List<Dataset.Document> corpus) throws IOException;

    /** 回傳至多 topK 筆依分數排序的結果。 */
    Ranking retrieve(String queryText, int topK) throws IOException;

    record Hit(String documentId, double score) {
    }

    /** 某一路融合來源的候選排名。文件名次為清單索引加一。 */
    record SourceRanking(Id method, List<Hit> hits) {

        public SourceRanking {
            hits = List.copyOf(hits);
        }
    }

    /** 最終排名和可追查的來源排名。文件名次為清單索引加一。 */
    record Ranking(List<Hit> hits, List<SourceRanking> sources) {

        public Ranking {
            hits = List.copyOf(hits);
            sources = List.copyOf(sources);
        }
    }

    /** 保留官方查詢 ID，以及一種方法對該查詢的排名。 */
    record QueryRanking(String queryId, Id method, Ranking ranking) {
    }
}
