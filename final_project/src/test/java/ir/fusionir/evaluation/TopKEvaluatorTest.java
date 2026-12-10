package ir.fusionir.evaluation;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.retrieval.RetrievalMethod.Hit;
import ir.fusionir.retrieval.RetrievalMethod.Id;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;
import ir.fusionir.retrieval.RetrievalMethod.Ranking;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopKEvaluatorTest {

    private static final TopKEvaluator EVALUATOR = new TopKEvaluator();

    @Test
    void distinguishesRank10VsRank11AndHandlesEmptyAndShortLists() {
        List<Dataset.Query> queries = List.of(
                new Dataset.Query("q_rank10", "ten"),
                new Dataset.Query("q_rank11", "eleven"),
                new Dataset.Query("q_short", "short"),
                new Dataset.Query("q_empty", "empty"),
                new Dataset.Query("q_norel", "norel")
        );
        List<Dataset.Judgment> judgments = List.of(
                new Dataset.Judgment("q_rank10", "rel_doc", 1),
                new Dataset.Judgment("q_rank11", "rel_doc", 1),
                new Dataset.Judgment("q_short", "rel_doc", 1),
                new Dataset.Judgment("q_empty", "rel_doc", 1)
        );

        List<Hit> rank10Hits = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            rank10Hits.add(new Hit("irr" + i, 10.0 - i));
        }
        rank10Hits.add(new Hit("rel_doc", 0.5));

        List<Hit> rank11Hits = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            rank11Hits.add(new Hit("irr" + i, 10.0 - i));
        }
        rank11Hits.add(new Hit("rel_doc", 0.5));

        List<QueryRanking> rankings = List.of(
                new QueryRanking("q_rank10", Id.BM25, new Ranking(rank10Hits, List.of())),
                new QueryRanking("q_rank11", Id.BM25, new Ranking(rank11Hits, List.of())),
                new QueryRanking("q_short", Id.BM25, new Ranking(List.of(new Hit("rel_doc", 1.0)), List.of())),
                new QueryRanking("q_empty", Id.BM25, new Ranking(List.of(), List.of())),
                new QueryRanking("q_norel", Id.BM25, new Ranking(List.of(new Hit("irr1", 1.0)), List.of()))
        );

        EvaluationReport report = EVALUATOR.evaluate(queries, judgments, rankings, 10);
        Map<String, EvaluationReport.QueryMetrics> byQ = new java.util.HashMap<>();
        for (EvaluationReport.QueryMetrics qm : report.perQuery()) {
            byQ.put(qm.queryId(), qm);
        }

        // rank 10
        EvaluationReport.QueryMetrics q10 = byQ.get("q_rank10");
        assertEquals(0.1, q10.precision(), 1e-9);
        assertEquals(1.0, q10.recall(), 1e-9);
        assertEquals(0.1, q10.averagePrecision(), 1e-9);
        assertEquals(1.0 / (Math.log(11.0) / Math.log(2.0)), q10.ndcg(), 1e-9);

        // rank 11: cutoff=10 應全為 0
        EvaluationReport.QueryMetrics q11 = byQ.get("q_rank11");
        assertEquals(0.0, q11.precision(), 1e-9);
        assertEquals(0.0, q11.recall(), 1e-9);
        assertEquals(0.0, q11.averagePrecision(), 1e-9);
        assertEquals(0.0, q11.ndcg(), 1e-9);

        // short list: 只有 1 筆命中仍除以 10
        EvaluationReport.QueryMetrics qShort = byQ.get("q_short");
        assertEquals(0.1, qShort.precision(), 1e-9);
        assertEquals(1.0, qShort.recall(), 1e-9);
        assertEquals(1.0, qShort.averagePrecision(), 1e-9);
        assertEquals(1.0, qShort.ndcg(), 1e-9);

        // empty & no relevant
        assertEquals(0.0, byQ.get("q_empty").ndcg(), 1e-9);
        assertEquals(0.0, byQ.get("q_norel").ndcg(), 1e-9);
    }

    @Test
    void handlesMoreThanTenRelevantAndMultiGradeRelevance() {
        List<Dataset.Query> queries = List.of(
                new Dataset.Query("q_many", "many"),
                new Dataset.Query("q_graded", "graded")
        );
        List<Dataset.Judgment> judgments = new ArrayList<>();
        List<Hit> manyHits = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            judgments.add(new Dataset.Judgment("q_many", "d" + i, 1));
            if (i <= 10) {
                manyHits.add(new Hit("d" + i, 20.0 - i));
            }
        }
        judgments.add(new Dataset.Judgment("q_graded", "g1", 2));
        judgments.add(new Dataset.Judgment("q_graded", "g2", 1));

        List<Hit> gradedHits = List.of(new Hit("g2", 2.0), new Hit("g1", 1.0));

        EvaluationReport report = EVALUATOR.evaluate(
                queries,
                judgments,
                List.of(
                        new QueryRanking("q_many", Id.TF_IDF, new Ranking(manyHits, List.of())),
                        new QueryRanking("q_graded", Id.TF_IDF, new Ranking(gradedHits, List.of()))
                ),
                10);

        EvaluationReport.QueryMetrics qMany = report.perQuery().get(0);
        assertEquals(1.0, qMany.precision(), 1e-9);
        assertEquals(10.0 / 12.0, qMany.recall(), 1e-9);
        assertEquals(10.0 / 12.0, qMany.averagePrecision(), 1e-9);
        assertEquals(1.0, qMany.ndcg(), 1e-9);

        EvaluationReport.QueryMetrics qGraded = report.perQuery().get(1);
        double dcg = 1.0 / 1.0 + 2.0 / (Math.log(3.0) / Math.log(2.0));
        double idcg = 2.0 / 1.0 + 1.0 / (Math.log(3.0) / Math.log(2.0));
        assertEquals(dcg / idcg, qGraded.ndcg(), 1e-9);
    }

    @Test
    void pairedBootstrapIsDeterministicAndReflectsPositiveDifference() {
        List<String> qids = List.of("q1", "q2", "q3", "q4");
        Map<String, Double> base = Map.of("q1", 0.2, "q2", 0.3, "q3", 0.4, "q4", 0.5);
        Map<String, Double> treat = Map.of("q1", 0.5, "q2", 0.6, "q3", 0.7, "q4", 0.8);

        PairedBootstrap.Comparison c1 = PairedBootstrap.compare(qids, base, treat, 42L, 1000);
        PairedBootstrap.Comparison c2 = PairedBootstrap.compare(qids, base, treat, 42L, 1000);

        assertEquals(0.3, c1.meanDiff(), 1e-9);
        assertEquals(4, c1.wins());
        assertEquals(0, c1.ties());
        assertEquals(0, c1.losses());
        assertEquals(c1.ciLow95(), c2.ciLow95(), 1e-12);
        assertEquals(c1.ciHigh95(), c2.ciHigh95(), 1e-12);
        assertTrue(c1.ciLow95() > 0.0);
    }
}
