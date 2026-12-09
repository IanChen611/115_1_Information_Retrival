package ir.fusionir.evaluation;

import ir.fusionir.retrieval.RetrievalMethod.Id;

import java.util.List;

/** Cutoff metrics before and after macro-averaging over queries. */
public record EvaluationReport(int cutoff, List<QueryMetrics> perQuery, List<MethodMetrics> perMethod) {
    public EvaluationReport {
        perQuery = List.copyOf(perQuery);
        perMethod = List.copyOf(perMethod);
    }

    public record QueryMetrics(
            String queryId, Id method, double precision, double recall, double averagePrecision, double ndcg) {
    }

    public record MethodMetrics(
            Id method, int queryCount, double meanPrecision, double meanRecall,
            double meanAveragePrecision, double meanNdcg) {
    }
}
