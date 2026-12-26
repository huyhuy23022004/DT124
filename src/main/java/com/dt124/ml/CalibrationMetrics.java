package com.dt124.ml;

import java.util.ArrayList;
import java.util.List;

/**
 * Expected Calibration Error (10 equal-width bins) and Brier score for a binary classifier.
 */
public final class CalibrationMetrics {

    public static final int DEFAULT_BINS = 10;

    private final double ece;
    private final double brier;
    private final List<CalibrationBin> bins;

    private CalibrationMetrics(double ece, double brier, List<CalibrationBin> bins) {
        this.ece = ece;
        this.brier = brier;
        this.bins = new ArrayList<>(bins);
    }

    public static CalibrationMetrics compute(List<Double> probabilities, List<Integer> actual) {
        int n = Math.min(probabilities == null ? 0 : probabilities.size(),
                actual == null ? 0 : actual.size());
        if (n == 0) {
            return new CalibrationMetrics(0.0d, 0.0d, List.of());
        }
        int[] counts = new int[DEFAULT_BINS];
        double[] confidenceSum = new double[DEFAULT_BINS];
        int[] positiveCounts = new int[DEFAULT_BINS];
        double brierSum = 0.0d;
        for (int i = 0; i < n; i++) {
            double p = Math.max(0.0d, Math.min(1.0d, probabilities.get(i)));
            int y = actual.get(i) == 1 ? 1 : 0;
            int bin = Math.min(DEFAULT_BINS - 1, (int) Math.floor(p * DEFAULT_BINS));
            counts[bin]++;
            confidenceSum[bin] += p;
            positiveCounts[bin] += y;
            brierSum += Math.pow(p - y, 2);
        }
        List<CalibrationBin> bins = new ArrayList<>();
        double ece = 0.0d;
        for (int i = 0; i < DEFAULT_BINS; i++) {
            double lower = (double) i / DEFAULT_BINS;
            double upper = (double) (i + 1) / DEFAULT_BINS;
            if (counts[i] == 0) {
                bins.add(new CalibrationBin(i, lower, upper, 0, 0.0d, 0.0d));
                continue;
            }
            double averageConfidence = confidenceSum[i] / counts[i];
            double fractionPositive = (double) positiveCounts[i] / counts[i];
            ece += ((double) counts[i] / n) * Math.abs(fractionPositive - averageConfidence);
            bins.add(new CalibrationBin(i, lower, upper, counts[i], averageConfidence, fractionPositive));
        }
        return new CalibrationMetrics(ece, brierSum / n, bins);
    }

    public double getEce() {
        return ece;
    }

    public double getBrier() {
        return brier;
    }

    public List<CalibrationBin> getBins() {
        return new ArrayList<>(bins);
    }
}