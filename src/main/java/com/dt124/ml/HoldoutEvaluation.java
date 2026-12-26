package com.dt124.ml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rich group-holdout result: validation-locked threshold, thresholded metrics, calibration and the
 * raw test predictions needed by ROC/PR and reliability charts.
 */
public final class HoldoutEvaluation {

    private final Metrics defaultMetrics;
    private final Metrics lockedMetrics;
    private final double lockedThreshold;
    private final CalibrationMetrics calibration;
    private final List<Integer> fitIndices;
    private final List<Integer> validationIndices;
    private final List<Integer> testIndices;
    private final List<Integer> actual;
    private final List<Integer> predictions;
    private final List<Double> probabilities;
    private final Map<String, Double> featureImportance;

    public HoldoutEvaluation(Metrics defaultMetrics, Metrics lockedMetrics, double lockedThreshold,
                             CalibrationMetrics calibration,
                             List<Integer> fitIndices, List<Integer> validationIndices,
                             List<Integer> testIndices, List<Integer> actual,
                             List<Integer> predictions, List<Double> probabilities,
                             Map<String, Double> featureImportance) {
        this.defaultMetrics = defaultMetrics == null ? Metrics.empty() : defaultMetrics;
        this.lockedMetrics = lockedMetrics == null ? Metrics.empty() : lockedMetrics;
        this.lockedThreshold = lockedThreshold;
        this.calibration = calibration == null
                ? CalibrationMetrics.compute(List.of(), List.of()) : calibration;
        this.fitIndices = new ArrayList<>(fitIndices == null ? List.of() : fitIndices);
        this.validationIndices = new ArrayList<>(validationIndices == null ? List.of() : validationIndices);
        this.testIndices = new ArrayList<>(testIndices == null ? List.of() : testIndices);
        this.actual = new ArrayList<>(actual == null ? List.of() : actual);
        this.predictions = new ArrayList<>(predictions == null ? List.of() : predictions);
        this.probabilities = new ArrayList<>(probabilities == null ? List.of() : probabilities);
        this.featureImportance = new LinkedHashMap<>(
                featureImportance == null ? Map.of() : featureImportance);
    }

    public Metrics getDefaultMetrics() {
        return defaultMetrics;
    }

    public Metrics getLockedMetrics() {
        return lockedMetrics;
    }

    public double getLockedThreshold() {
        return lockedThreshold;
    }

    public CalibrationMetrics getCalibration() {
        return calibration;
    }

    public List<Integer> getFitIndices() {
        return new ArrayList<>(fitIndices);
    }

    public List<Integer> getValidationIndices() {
        return new ArrayList<>(validationIndices);
    }

    public List<Integer> getTestIndices() {
        return new ArrayList<>(testIndices);
    }

    public List<Integer> getActual() {
        return new ArrayList<>(actual);
    }

    public List<Integer> getPredictions() {
        return new ArrayList<>(predictions);
    }

    public List<Double> getProbabilities() {
        return new ArrayList<>(probabilities);
    }

    public Map<String, Double> getFeatureImportance() {
        return new LinkedHashMap<>(featureImportance);
    }
}