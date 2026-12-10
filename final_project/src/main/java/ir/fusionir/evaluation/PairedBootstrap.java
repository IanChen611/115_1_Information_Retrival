package ir.fusionir.evaluation;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 計算兩個檢索方法在相同查詢集合上的配對差值與 95% Bootstrap 信賴區間。
 */
public final class PairedBootstrap {

    public static final int DEFAULT_RESAMPLES = 10_000;
    private static final double TIE_EPSILON = 1e-12;

    private PairedBootstrap() {
    }

    public record Comparison(
            int queryCount,
            double meanDiff,
            int wins,
            int ties,
            int losses,
            double ciLow95,
            double ciHigh95) {
    }

    public static Comparison compare(
            List<String> queryIds,
            Map<String, Double> baselineByQuery,
            Map<String, Double> treatmentByQuery,
            long seed) {
        return compare(queryIds, baselineByQuery, treatmentByQuery, seed, DEFAULT_RESAMPLES);
    }

    public static Comparison compare(
            List<String> queryIds,
            Map<String, Double> baselineByQuery,
            Map<String, Double> treatmentByQuery,
            long seed,
            int resamples) {
        if (resamples < 1) {
            throw new IllegalArgumentException("resamples must be >= 1");
        }
        int n = queryIds.size();
        if (n == 0) {
            return new Comparison(0, 0.0, 0, 0, 0, 0.0, 0.0);
        }

        double[] diffs = new double[n];
        double sum = 0.0;
        int wins = 0;
        int ties = 0;
        int losses = 0;
        for (int i = 0; i < n; i++) {
            String qid = queryIds.get(i);
            double base = baselineByQuery.getOrDefault(qid, 0.0);
            double treat = treatmentByQuery.getOrDefault(qid, 0.0);
            double d = treat - base;
            diffs[i] = d;
            sum += d;
            if (d > TIE_EPSILON) {
                wins++;
            } else if (d < -TIE_EPSILON) {
                losses++;
            } else {
                ties++;
            }
        }
        double meanDiff = sum / n;

        Random rng = new Random(seed);
        double[] sampleMeans = new double[resamples];
        for (int r = 0; r < resamples; r++) {
            double sampleSum = 0.0;
            for (int i = 0; i < n; i++) {
                sampleSum += diffs[rng.nextInt(n)];
            }
            sampleMeans[r] = sampleSum / n;
        }
        Arrays.sort(sampleMeans);
        int lowIdx = (int) Math.floor(0.025 * (resamples - 1));
        int highIdx = (int) Math.ceil(0.975 * (resamples - 1));
        return new Comparison(n, meanDiff, wins, ties, losses, sampleMeans[lowIdx], sampleMeans[highIdx]);
    }
}
