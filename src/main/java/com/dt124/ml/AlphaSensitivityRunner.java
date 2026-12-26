package com.dt124.ml;

import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Sweeps the hybrid alpha grid and reports the full metric set for each value.
 */
public final class AlphaSensitivityRunner {

    private final int folds;
    private final long[] seeds;
    private final double groupHoldoutFraction;

    public AlphaSensitivityRunner(int folds, long[] seeds, double groupHoldoutFraction) {
        this.folds = folds;
        this.seeds = seeds.clone();
        this.groupHoldoutFraction = groupHoldoutFraction;
    }

    public List<AlphaResult> run(List<EmailFeatureRecord> records, List<Double> alphaGrid) {
        List<AlphaResult> results = new ArrayList<>();
        ModelExperimentRunner runner = new ModelExperimentRunner(folds, seeds, groupHoldoutFraction);
        for (double alpha : alphaGrid) {
            ExperimentResult result = runner.run(ClassifierFactory.proposedV2(alpha), records);
            results.add(new AlphaResult(alpha, result));
        }
        return results;
    }

    public AlphaResult best(List<AlphaResult> results) {
        AlphaResult best = null;
        for (AlphaResult result : results) {
            if (best == null
                    || result.getResult().getF1().getMean() > best.getResult().getF1().getMean()
                    || (result.getResult().getF1().getMean() == best.getResult().getF1().getMean()
                    && groupHoldout(result.getResult()) > groupHoldout(best.getResult()))) {
                best = result;
            }
        }
        return best;
    }

    private static double groupHoldout(ExperimentResult result) {
        return result.getGroupHoldoutMetrics() == null ? 0.0d : result.getGroupHoldoutMetrics().getF1();
    }
}
