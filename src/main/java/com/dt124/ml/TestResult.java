package com.dt124.ml;

/**
 * One statistical test result for the final report.
 */
public final class TestResult {

    private final String comparison;
    private final String test;
    private final double statistic;
    private final double degreesOfFreedom;
    private final double pValue;
    private final boolean significant;
    private final int n;
    private final String note;

    public TestResult(String comparison, String test, double statistic, double degreesOfFreedom,
                      double pValue, boolean significant, int n, String note) {
        this.comparison = comparison;
        this.test = test;
        this.statistic = statistic;
        this.degreesOfFreedom = degreesOfFreedom;
        this.pValue = pValue;
        this.significant = significant;
        this.n = n;
        this.note = note == null ? "" : note;
    }

    public String getComparison() {
        return comparison;
    }

    public String getTest() {
        return test;
    }

    public double getStatistic() {
        return statistic;
    }

    public double getDegreesOfFreedom() {
        return degreesOfFreedom;
    }

    public double getPValue() {
        return pValue;
    }

    public boolean isSignificant() {
        return significant;
    }

    public int getN() {
        return n;
    }

    public String getNote() {
        return note;
    }
}
