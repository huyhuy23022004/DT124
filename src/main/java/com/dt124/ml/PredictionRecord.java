package com.dt124.ml;

/**
 * One out-of-fold or holdout prediction, keyed by the original corpus index so models can be
 * paired for McNemar's test.
 */
public final class PredictionRecord {

    private final int seed;
    private final int fold;
    private final int index;
    private final int actual;
    private final int predicted;
    private final double pPhishing;

    public PredictionRecord(int seed, int fold, int index, int actual, int predicted, double pPhishing) {
        this.seed = seed;
        this.fold = fold;
        this.index = index;
        this.actual = actual;
        this.predicted = predicted;
        this.pPhishing = pPhishing;
    }

    public int getSeed() {
        return seed;
    }

    public int getFold() {
        return fold;
    }

    public int getIndex() {
        return index;
    }

    public int getActual() {
        return actual;
    }

    public int getPredicted() {
        return predicted;
    }

    public double getPPhishing() {
        return pPhishing;
    }

    public boolean correct() {
        return actual == predicted;
    }

    public String key() {
        return seed + ":" + index;
    }
}
