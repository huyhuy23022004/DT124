package com.dt124.ml;

import java.util.ArrayList;
import java.util.List;

/**
 * Detailed result for statistical testing: per-fold metrics, out-of-fold predictions and
 * group-holdout predictions.
 */
public final class PairedResult {

    private final String modelName;
    private final List<FoldMetric> foldMetrics = new ArrayList<>();
    private final List<PredictionRecord> cvPredictions = new ArrayList<>();
    private final List<PredictionRecord> holdoutPredictions = new ArrayList<>();
    private long trainMillis;
    private long inferenceMillis;

    public PairedResult(String modelName) {
        this.modelName = modelName;
    }

    public String getModelName() {
        return modelName;
    }

    public List<FoldMetric> getFoldMetrics() {
        return foldMetrics;
    }

    public List<PredictionRecord> getCvPredictions() {
        return cvPredictions;
    }

    public List<PredictionRecord> getHoldoutPredictions() {
        return holdoutPredictions;
    }

    public long getTrainMillis() {
        return trainMillis;
    }

    public void addTrainMillis(long millis) {
        trainMillis += millis;
    }

    public long getInferenceMillis() {
        return inferenceMillis;
    }

    public void addInferenceMillis(long millis) {
        inferenceMillis += millis;
    }
}
