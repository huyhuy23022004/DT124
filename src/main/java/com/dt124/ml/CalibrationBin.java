package com.dt124.ml;

/**
 * One reliability-diagram bin for calibration reporting.
 */
public final class CalibrationBin {

    private final int index;
    private final double lower;
    private final double upper;
    private final int count;
    private final double averageConfidence;
    private final double fractionPositive;

    public CalibrationBin(int index, double lower, double upper, int count,
                          double averageConfidence, double fractionPositive) {
        this.index = index;
        this.lower = lower;
        this.upper = upper;
        this.count = count;
        this.averageConfidence = averageConfidence;
        this.fractionPositive = fractionPositive;
    }

    public int getIndex() {
        return index;
    }

    public double getLower() {
        return lower;
    }

    public double getUpper() {
        return upper;
    }

    public int getCount() {
        return count;
    }

    public double getAverageConfidence() {
        return averageConfidence;
    }

    public double getFractionPositive() {
        return fractionPositive;
    }
}