package ir.fusionir.experiment;

import ir.fusionir.evaluation.EvaluationReport;
import ir.fusionir.retrieval.RetrievalMethod.Id;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Data retained from a single benchmark run for later analysis and export. */
public record ExperimentResult(
        RunManifest manifest,
        List<QueryRanking> rankings,
        List<LatencySample> latencySamples,
        List<MethodCost> methodCosts,
        EvaluationReport evaluation) {

    public ExperimentResult {
        Objects.requireNonNull(manifest, "manifest");
        rankings = List.copyOf(rankings);
        latencySamples = List.copyOf(latencySamples);
        methodCosts = List.copyOf(methodCosts);
        Objects.requireNonNull(evaluation, "evaluation");
    }

    public record LatencySample(String queryId, Id method, int round, long elapsedNanos) {
    }

    public record MethodCost(
            Id method,
            Map<String, Long> buildTimesNanos,
            Map<String, Long> artifactSizesBytes,
            long peakProcessMemoryBytes) {
        public MethodCost {
            buildTimesNanos = Map.copyOf(buildTimesNanos);
            artifactSizesBytes = Map.copyOf(artifactSizesBytes);
        }
    }
}
