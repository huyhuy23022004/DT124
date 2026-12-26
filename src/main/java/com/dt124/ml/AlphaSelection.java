package com.dt124.ml;

import java.util.ArrayList;
import java.util.List;

/**
 * Result of inner-CV alpha tuning on the training portion of the corpus.
 */
public final class AlphaSelection {

    private final double bestAlpha;
    private final List<AlphaResult> sensitivity;
    private final int tuningRecords;

    public AlphaSelection(double bestAlpha, List<AlphaResult> sensitivity, int tuningRecords) {
        this.bestAlpha = bestAlpha;
        this.sensitivity = new ArrayList<>(sensitivity);
        this.tuningRecords = tuningRecords;
    }

    public double getBestAlpha() {
        return bestAlpha;
    }

    public List<AlphaResult> getSensitivity() {
        return sensitivity;
    }

    public int getTuningRecords() {
        return tuningRecords;
    }
}
