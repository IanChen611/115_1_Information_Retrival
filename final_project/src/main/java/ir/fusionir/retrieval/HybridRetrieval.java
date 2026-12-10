package ir.fusionir.retrieval;

import ir.fusionir.dataset.Dataset;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 注入 BM25 與 Semantic 方法的 RRF 排序接入點。 */
public final class HybridRetrieval implements RetrievalMethod {

    private static final Comparator<Hit> BEST_FIRST =
            Comparator.comparingDouble(Hit::score).reversed().thenComparing(Hit::documentId);

    private final RetrievalMethod bm25;
    private final RetrievalMethod semantic;
    private final boolean overrideParams;
    private int rrfK;
    private int candidateDepth;

    public HybridRetrieval(RetrievalMethod bm25, RetrievalMethod semantic) {
        this.bm25 = Objects.requireNonNull(bm25, "bm25");
        this.semantic = Objects.requireNonNull(semantic, "semantic");
        this.overrideParams = false;
        this.rrfK = 60;
        this.candidateDepth = 100;
    }

    public HybridRetrieval(RetrievalMethod bm25, RetrievalMethod semantic, int rrfK, int candidateDepth) {
        this.bm25 = Objects.requireNonNull(bm25, "bm25");
        this.semantic = Objects.requireNonNull(semantic, "semantic");
        if (rrfK < 1 || candidateDepth < 1) {
            throw new IllegalArgumentException("rrfK and candidateDepth must be >= 1");
        }
        this.overrideParams = true;
        this.rrfK = rrfK;
        this.candidateDepth = candidateDepth;
    }

    public RetrievalMethod bm25() {
        return bm25;
    }

    public RetrievalMethod semantic() {
        return semantic;
    }

    @Override
    public Id id() {
        return Id.HYBRID;
    }

    @Override
    public PreparationStats prepare(List<Dataset.Document> corpus, PreparationContext context) throws IOException {
        Objects.requireNonNull(corpus, "corpus");
        Objects.requireNonNull(context, "context");
        if (!overrideParams) {
            this.rrfK = context.config().rrfK();
            this.candidateDepth = context.config().rrfCandidateDepth();
        }

        PreparationStats bm25Stats = bm25.prepare(corpus, context);
        PreparationStats semanticStats = semantic.prepare(corpus, context);

        Map<String, Long> buildTimes = new LinkedHashMap<>();
        buildTimes.putAll(bm25Stats.buildTimesNanos());
        buildTimes.putAll(semanticStats.buildTimesNanos());

        Map<String, Long> artifactSizes = new LinkedHashMap<>();
        artifactSizes.putAll(bm25Stats.artifactSizesBytes());
        artifactSizes.putAll(semanticStats.artifactSizesBytes());

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.putAll(bm25Stats.metadata());
        metadata.putAll(semanticStats.metadata());
        metadata.put("rrf_k", Integer.toString(rrfK));
        metadata.put("rrf_candidate_depth", Integer.toString(candidateDepth));

        return new PreparationStats(buildTimes, artifactSizes, metadata);
    }

    @Override
    public Ranking retrieve(String queryText, int topK) throws IOException {
        if (topK <= 0) {
            return new Ranking(List.of(), List.of());
        }

        Ranking bm25Ranking = bm25.retrieve(queryText, candidateDepth);
        Ranking semanticRanking = semantic.retrieve(queryText, candidateDepth);

        Map<String, Double> fusedScores = new HashMap<>();
        accumulateRrf(fusedScores, bm25Ranking.hits(), rrfK);
        accumulateRrf(fusedScores, semanticRanking.hits(), rrfK);

        List<Hit> fused = new ArrayList<>(fusedScores.size());
        for (Map.Entry<String, Double> entry : fusedScores.entrySet()) {
            fused.add(new Hit(entry.getKey(), entry.getValue()));
        }
        fused.sort(BEST_FIRST);
        if (fused.size() > topK) {
            fused = new ArrayList<>(fused.subList(0, topK));
        }

        List<SourceRanking> sources = List.of(
                new SourceRanking(bm25.id(), bm25Ranking.hits()),
                new SourceRanking(semantic.id(), semanticRanking.hits())
        );
        return new Ranking(fused, sources);
    }

    private static void accumulateRrf(Map<String, Double> scores, List<Hit> hits, int rrfK) {
        for (int i = 0; i < hits.size(); i++) {
            int rank = i + 1;
            double contribution = 1.0 / (rrfK + rank);
            scores.merge(hits.get(i).documentId(), contribution, Double::sum);
        }
    }

    @Override
    public void close() throws IOException {
        IOException firstError = null;
        try {
            bm25.close();
        } catch (IOException e) {
            firstError = e;
        }
        try {
            semantic.close();
        } catch (IOException e) {
            if (firstError != null) {
                firstError.addSuppressed(e);
            } else {
                firstError = e;
            }
        }
        if (firstError != null) {
            throw firstError;
        }
    }
}
