package ir.fusionir.evaluation;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;

import java.util.List;

/** Calculates Precision, Recall, AP and NDCG at the requested cutoff. */
public final class TopKEvaluator implements Evaluator {
    @Override
    public EvaluationReport evaluate(
            List<Dataset.Query> queries,
            List<Dataset.Judgment> judgments,
            List<QueryRanking> rankings,
            int cutoff) {
        throw new UnsupportedOperationException("Top-K 評估尚未實作。");
    }
}
