package com.dt124.ml;

/**
 * Metrics for one alpha value in the hybrid sensitivity analysis.
 */
public final class AlphaResult {

    private final double alpha;
    private final ExperimentResult result;

    public AlphaResult(double alpha, ExperimentResult result) {
        this.alpha = alpha;
        this.result = result;
    }

    public double getAlpha() {
        return alpha;
    }

    public ExperimentResult getResult() {
        return result;
    }
}
