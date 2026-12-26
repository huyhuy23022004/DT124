package com.dt124.ml;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticalSignificanceTesterTest {

    private static Metrics f1(double value) {
        return new Metrics(0, 0, value, 0, 0, 0, 0, 0);
    }

    private static PairedResult folds(String name, double... values) {
        PairedResult result = new PairedResult(name);
        for (int i = 0; i < values.length; i++) {
            result.getFoldMetrics().add(new FoldMetric(1, i, f1(values[i])));
        }
        return result;
    }

    @Test
    void pairedTTestDetectsConsistentDifference() {
        PairedResult a = folds("A", 0.8, 0.9, 1.0);
        PairedResult b = folds("B", 0.7, 0.8, 0.9);

        TestResult result = new StatisticalSignificanceTester(0.05).pairedTTest(a, b, "A vs B");

        assertEquals("paired_t_test", result.getTest());
        assertEquals(3, result.getN());
        assertTrue(result.isSignificant());
        assertTrue(result.getPValue() < 0.05);
    }

    @Test
    void mcnemarReportsNoDiscordantPairsWhenModelsAgree() {
        PairedResult a = new PairedResult("A");
        PairedResult b = new PairedResult("B");
        for (int i = 0; i < 10; i++) {
            a.getHoldoutPredictions().add(new PredictionRecord(1, -1, i, 1, 1, 0.9));
            b.getHoldoutPredictions().add(new PredictionRecord(1, -1, i, 1, 1, 0.9));
        }

        TestResult result = new StatisticalSignificanceTester(0.05).mcNemar(a, b, "A vs B");

        assertEquals("mcnemar", result.getTest());
        assertEquals(10, result.getN());
        assertFalse(result.isSignificant());
        assertEquals("no discordant pairs", result.getNote());
    }

    @Test
    void compareReturnsBothTests() {
        List<TestResult> results = new StatisticalSignificanceTester(0.05)
                .compare(folds("A", 0.8, 0.9), folds("B", 0.7, 0.8));
        assertEquals(2, results.size());
        assertEquals("paired_t_test", results.get(0).getTest());
        assertEquals("mcnemar", results.get(1).getTest());
    }
}
