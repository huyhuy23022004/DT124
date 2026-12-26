package com.dt124.ml;

import org.apache.commons.math3.distribution.ChiSquaredDistribution;
import org.apache.commons.math3.distribution.TDistribution;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Paired t-test over per-fold F1 values and McNemar test over paired holdout predictions.
 * Both tests are two-sided; p < alpha is reported as significant.
 */
public final class StatisticalSignificanceTester {

    private final double alpha;

    public StatisticalSignificanceTester(double alpha) {
        this.alpha = alpha;
    }

    public List<TestResult> compare(PairedResult first, PairedResult second) {
        List<TestResult> results = new ArrayList<>();
        String comparison = first.getModelName() + " vs " + second.getModelName();
        results.add(pairedTTest(first, second, comparison));
        results.add(mcNemar(first, second, comparison));
        return results;
    }

    public TestResult pairedTTest(PairedResult first, PairedResult second, String comparison) {
        Map<String, Double> a = foldF1(first);
        Map<String, Double> b = foldF1(second);
        List<Double> left = new ArrayList<>();
        List<Double> right = new ArrayList<>();
        for (String key : a.keySet()) {
            if (b.containsKey(key)) {
                left.add(a.get(key));
                right.add(b.get(key));
            }
        }
        int n = left.size();
        if (n < 2) {
            return new TestResult(comparison, "paired_t_test", 0.0d, 0.0d, 1.0d, false, n,
                    "insufficient paired folds");
        }
        double[] diffs = new double[n];
        double mean = 0.0d;
        for (int i = 0; i < n; i++) {
            diffs[i] = left.get(i) - right.get(i);
            mean += diffs[i];
        }
        mean /= n;
        double variance = 0.0d;
        for (double diff : diffs) {
            variance += Math.pow(diff - mean, 2);
        }
        double sd = Math.sqrt(variance / (n - 1));
        if (sd == 0.0d) {
            double p = mean == 0.0d ? 1.0d : 0.0d;
            return new TestResult(comparison, "paired_t_test", mean == 0.0d ? 0.0d : Double.POSITIVE_INFINITY,
                    n - 1, p, p < alpha, n, "zero variance");
        }
        double t = mean / (sd / Math.sqrt(n));
        TDistribution distribution = new TDistribution(n - 1);
        double p = 2.0d * (1.0d - distribution.cumulativeProbability(Math.abs(t)));
        p = Math.max(0.0d, Math.min(1.0d, p));
        return new TestResult(comparison, "paired_t_test", t, n - 1, p, p < alpha, n,
                String.format(java.util.Locale.ROOT, "mean_diff=%.6f", mean));
    }

    public TestResult mcNemar(PairedResult first, PairedResult second, String comparison) {
        Map<String, Boolean> a = correctness(first);
        Map<String, Boolean> b = correctness(second);
        int firstOnly = 0;
        int secondOnly = 0;
        int n = 0;
        for (String key : a.keySet()) {
            if (!b.containsKey(key)) {
                continue;
            }
            n++;
            boolean ca = a.get(key);
            boolean cb = b.get(key);
            if (ca && !cb) {
                firstOnly++;
            } else if (!ca && cb) {
                secondOnly++;
            }
        }
        if (firstOnly + secondOnly == 0) {
            return new TestResult(comparison, "mcnemar", 0.0d, 1.0d, 1.0d, false, n,
                    "no discordant pairs");
        }
        double statistic = Math.pow(Math.abs(firstOnly - secondOnly) - 1.0d, 2)
                / (firstOnly + secondOnly);
        ChiSquaredDistribution distribution = new ChiSquaredDistribution(1);
        double p = 1.0d - distribution.cumulativeProbability(statistic);
        p = Math.max(0.0d, Math.min(1.0d, p));
        return new TestResult(comparison, "mcnemar", statistic, 1.0d, p, p < alpha, n,
                String.format(java.util.Locale.ROOT, "b=%d c=%d", firstOnly, secondOnly));
    }

    private static Map<String, Double> foldF1(PairedResult result) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (FoldMetric fold : result.getFoldMetrics()) {
            map.put(fold.key(), fold.getMetrics().getF1());
        }
        return map;
    }

    private static Map<String, Boolean> correctness(PairedResult result) {
        Map<String, Boolean> map = new LinkedHashMap<>();
        if (!result.getHoldoutPredictions().isEmpty()) {
            for (PredictionRecord prediction : result.getHoldoutPredictions()) {
                map.put(prediction.key(), prediction.correct());
            }
            return map;
        }
        for (PredictionRecord prediction : result.getCvPredictions()) {
            map.put(prediction.key(), prediction.correct());
        }
        return map;
    }
}
