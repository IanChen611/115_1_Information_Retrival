package ir.fusionir.evaluation;

import ir.fusionir.dataset.Dataset;
import ir.fusionir.retrieval.RetrievalMethod.Hit;
import ir.fusionir.retrieval.RetrievalMethod.Id;
import ir.fusionir.retrieval.RetrievalMethod.QueryRanking;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Calculates Precision, Recall, AP and NDCG at the requested cutoff. */
public final class TopKEvaluator implements Evaluator {

    private static final double LOG2 = Math.log(2.0);

    @Override
    public EvaluationReport evaluate(
            List<Dataset.Query> queries,
            List<Dataset.Judgment> judgments,
            List<QueryRanking> rankings,
            int cutoff) {
        Objects.requireNonNull(queries, "queries");
        Objects.requireNonNull(judgments, "judgments");
        Objects.requireNonNull(rankings, "rankings");
        if (cutoff < 1) {
            throw new IllegalArgumentException("cutoff must be >= 1");
        }

        Map<String, Map<String, Integer>> qrelsByQuery = new HashMap<>();
        for (Dataset.Judgment j : judgments) {
            qrelsByQuery
                    .computeIfAbsent(j.queryId(), ignored -> new HashMap<>())
                    .put(j.documentId(), j.relevance());
        }

        Map<Id, Map<String, QueryRanking>> byMethod = new EnumMap<>(Id.class);
        for (QueryRanking qr : rankings) {
            Objects.requireNonNull(qr, "queryRanking");
            Objects.requireNonNull(qr.ranking(), "ranking");
            validateHits(qr);
            Map<String, QueryRanking> methodMap = byMethod.computeIfAbsent(qr.method(), ignored -> new HashMap<>());
            if (methodMap.putIfAbsent(qr.queryId(), qr) != null) {
                throw new IllegalArgumentException("重複的評估排名：" + qr.method() + " / " + qr.queryId());
            }
        }

        List<EvaluationReport.QueryMetrics> perQuery = new ArrayList<>();
        List<EvaluationReport.MethodMetrics> perMethod = new ArrayList<>();

        for (Id method : Id.values()) {
            Map<String, QueryRanking> methodRankings = byMethod.get(method);
            if (methodRankings == null) {
                continue;
            }
            double sumP = 0.0;
            double sumR = 0.0;
            double sumAp = 0.0;
            double sumNdcg = 0.0;

            for (Dataset.Query query : queries) {
                QueryRanking qr = methodRankings.get(query.id());
                if (qr == null) {
                    throw new IllegalArgumentException("方法 " + method + " 缺少查詢排名：" + query.id());
                }
                Map<String, Integer> qrels = qrelsByQuery.getOrDefault(query.id(), Map.of());
                EvaluationReport.QueryMetrics qm = evaluateQuery(query.id(), method, qrels, qr.ranking().hits(), cutoff);
                perQuery.add(qm);
                sumP += qm.precision();
                sumR += qm.recall();
                sumAp += qm.averagePrecision();
                sumNdcg += qm.ndcg();
            }

            int n = queries.size();
            perMethod.add(new EvaluationReport.MethodMetrics(
                    method,
                    n,
                    n == 0 ? 0.0 : sumP / n,
                    n == 0 ? 0.0 : sumR / n,
                    n == 0 ? 0.0 : sumAp / n,
                    n == 0 ? 0.0 : sumNdcg / n
            ));
        }

        return new EvaluationReport(cutoff, perQuery, perMethod);
    }

    private static void validateHits(QueryRanking qr) {
        Set<String> seenDocs = new HashSet<>();
        for (Hit hit : qr.ranking().hits()) {
            Objects.requireNonNull(hit, "hit");
            if (!Double.isFinite(hit.score())) {
                throw new IllegalArgumentException("排名分數必須為有限值：" + qr.method() + " / " + qr.queryId());
            }
            if (!seenDocs.add(hit.documentId())) {
                throw new IllegalArgumentException("排名內出現重複文件 ID："
                        + qr.method() + " / " + qr.queryId() + " / " + hit.documentId());
            }
        }
    }

    private static EvaluationReport.QueryMetrics evaluateQuery(
            String queryId,
            Id method,
            Map<String, Integer> qrels,
            List<Hit> hits,
            int cutoff) {
        int totalRelevant = 0;
        List<Integer> positiveScores = new ArrayList<>();
        for (int rel : qrels.values()) {
            if (rel > 0) {
                totalRelevant++;
                positiveScores.add(rel);
            }
        }
        positiveScores.sort(Comparator.reverseOrder());

        double idcg = 0.0;
        int idealLimit = Math.min(cutoff, positiveScores.size());
        for (int i = 0; i < idealLimit; i++) {
            int rank = i + 1;
            idcg += positiveScores.get(i) / (Math.log(rank + 1.0) / LOG2);
        }

        int hitsRelevant = 0;
        double apSum = 0.0;
        double dcg = 0.0;
        int limit = Math.min(cutoff, hits.size());
        for (int i = 0; i < limit; i++) {
            int rank = i + 1;
            int rel = qrels.getOrDefault(hits.get(i).documentId(), 0);
            if (rel > 0) {
                hitsRelevant++;
                apSum += (double) hitsRelevant / rank;
                dcg += rel / (Math.log(rank + 1.0) / LOG2);
            }
        }

        double precision = (double) hitsRelevant / cutoff;
        double recall = totalRelevant == 0 ? 0.0 : (double) hitsRelevant / totalRelevant;
        double ap = totalRelevant == 0 ? 0.0 : apSum / totalRelevant;
        double ndcg = idcg == 0.0 ? 0.0 : dcg / idcg;
        return new EvaluationReport.QueryMetrics(queryId, method, precision, recall, ap, ndcg);
    }
}
