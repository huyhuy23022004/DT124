package com.dt124.ml;

/**
 * Metrics for one cross-validation fold, used for paired t-tests across folds/seeds.
 */
public final class FoldMetric {

    private final int seed;
    private final int fold;
    private final Metrics metrics;

    public FoldMetric(int seed, int fold, Metrics metrics) {
        this.seed = seed;
        this.fold = fold;
        this.metrics = metrics;
    }

    public int getSeed() {
        return seed;
    }

    public int getFold() {
        return fold;
    }

    public Metrics getMetrics() {
        return metrics;
    }

    public String key() {
        return seed + ":" + fold;
    }
}
