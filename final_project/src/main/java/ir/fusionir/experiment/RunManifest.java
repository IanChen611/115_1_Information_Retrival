package ir.fusionir.experiment;

import java.util.Map;

/** 記錄單次實驗的所有設定、資料雜湊、環境與重現資訊。 */
public record RunManifest(
        String fusionIrVersion,
        String timestampUtc,
        String datasetDir,
        String evalSplit,
        String corpusSha256,
        String queriesSha256,
        String qrelsSha256,
        int corpusCount,
        int queryCount,
        String trainTestOverlapNote,
        String modelId,
        String modelSha256,
        String tokenizerSha256,
        String lexicalOptions,
        String semanticOptions,
        int topK,
        int evaluationCutoff,
        int rrfK,
        int rrfCandidateDepth,
        int benchmarkRounds,
        int warmupQueryCount,
        long randomSeed,
        boolean isolatedJvm,
        String jvmArgs,
        String javaVersion,
        String osName,
        String osArch,
        int availableProcessors,
        String memorySamplingMethod,
        String queryLabelsPath,
        Map<String, String> extra) {

    public RunManifest {
        extra = extra == null ? Map.of() : Map.copyOf(extra);
    }
}
