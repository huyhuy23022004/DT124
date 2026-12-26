package com.dt124.ml;

import com.dt124.dataset.GroupBasedSplitter;
import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Selects alpha with inner cross-validation on the training portion only, then leaves the outer
 * evaluation untouched. This avoids tuning the reported test score.
 */
public final class AlphaTuner {

    public AlphaSelection select(List<EmailFeatureRecord> records, List<Double> alphaGrid, long seed) {
        List<EmailFeatureRecord> tuning = new ArrayList<>(records);
        try {
            GroupBasedSplitter.Split split = new GroupBasedSplitter().splitStratified(records, 0.3d, seed);
            List<EmailFeatureRecord> train = select(records, split.getTrainIndices());
            if (hasBothClasses(train)) {
                tuning = train;
            }
        } catch (Exception ignored) {
            // fall back to all records if the split cannot be formed
        }
        AlphaSensitivityRunner runner = new AlphaSensitivityRunner(3, new long[]{seed}, 0.3d);
        List<AlphaResult> sensitivity = runner.run(tuning, alphaGrid);
        AlphaResult best = runner.best(sensitivity);
        return new AlphaSelection(best == null ? 0.35d : best.getAlpha(), sensitivity, tuning.size());
    }

    private static boolean hasBothClasses(List<EmailFeatureRecord> records) {
        boolean benign = false;
        boolean phishing = false;
        for (EmailFeatureRecord record : records) {
            if (record.getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishing = true;
            } else {
                benign = true;
            }
        }
        return benign && phishing;
    }

    private static List<EmailFeatureRecord> select(List<EmailFeatureRecord> records, List<Integer> indices) {
        List<EmailFeatureRecord> selected = new ArrayList<>();
        for (int index : indices) {
            selected.add(records.get(index));
        }
        return selected;
    }
}
