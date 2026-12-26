package com.dt124.ml;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalibrationMetricsTest {

    @Test
    void computesEceAndBrierForKnownProbabilities() {
        CalibrationMetrics metrics = CalibrationMetrics.compute(
                List.of(0.05d, 0.15d, 0.85d, 0.95d),
                List.of(0, 0, 1, 1));

        assertEquals(10, metrics.getBins().size());
        assertEquals(0.1d, metrics.getEce(), 1e-9);
        assertEquals(0.0125d, metrics.getBrier(), 1e-9);
        assertTrue(metrics.getBins().get(0).getCount() == 1);
    }
}