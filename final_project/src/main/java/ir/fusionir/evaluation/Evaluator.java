package ir.fusionir.evaluation;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;

import java.util.List;

/** Evaluates saved rankings against the judgments for the entire query set. */
public interface Evaluator {
    EvaluationReport evaluate(
            List<Dataset.Query> queries,
            List<Dataset.Judgment> judgments,
            List<QueryRanking> rankings,
            int cutoff);
}
