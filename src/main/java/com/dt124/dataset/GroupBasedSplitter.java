package com.dt124.dataset;

import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Group-aware splitter. Messages are grouped by sender domain (or another grouping key) so that all
 * messages from the same sender/thread stay on one side of the split. This prevents train/test
 * leakage that would otherwise inflate results.
 */
public final class GroupBasedSplitter {

    public static final class Split {
        private final List<Integer> trainIndices = new ArrayList<>();
        private final List<Integer> testIndices = new ArrayList<>();

        public List<Integer> getTrainIndices() {
            return trainIndices;
        }

        public List<Integer> getTestIndices() {
            return testIndices;
        }
    }

    /**
     * Group-disjoint split that keeps both classes represented in train and test when possible.
     * Used for real corpora where all Enron messages are benign and all Phishing Pot messages are
     * phishing; a naive group shuffle can otherwise produce a one-class test set.
     */
    public Split splitStratified(List<EmailFeatureRecord> records, double testFraction, long seed) {
        Split split = new Split();
        if (records.isEmpty()) {
            return split;
        }
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        Map<String, Integer> groupLabel = new LinkedHashMap<>();
        for (int i = 0; i < records.size(); i++) {
            EmailFeatureRecord record = records.get(i);
            String key = record.getGroupKey();
            if (key == null || key.isEmpty()) {
                key = "__singleton_" + i;
            }
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
            groupLabel.putIfAbsent(key, record.getLabel());
        }

        List<String> benignGroups = new ArrayList<>();
        List<String> phishingGroups = new ArrayList<>();
        for (String key : groups.keySet()) {
            if (groupLabel.getOrDefault(key, 0) == EmailFeatureRecord.LABEL_PHISHING) {
                phishingGroups.add(key);
            } else {
                benignGroups.add(key);
            }
        }
        java.util.Collections.shuffle(benignGroups, new Random(seed));
        java.util.Collections.shuffle(phishingGroups, new Random(seed + 1));

        int benignCount = 0;
        int phishingCount = 0;
        for (EmailFeatureRecord record : records) {
            if (record.getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishingCount++;
            } else {
                benignCount++;
            }
        }
        int targetTest = (int) Math.round(records.size() * testFraction);
        int targetBenign = (int) Math.round(benignCount * testFraction);
        int targetPhishing = targetTest - targetBenign;
        if (targetBenign <= 0 && benignCount > 0) {
            targetBenign = 1;
        }
        if (targetPhishing <= 0 && phishingCount > 0) {
            targetPhishing = 1;
        }

        java.util.Set<String> testSet = new java.util.LinkedHashSet<>();
        addClassGroups(testSet, benignGroups, groups, targetBenign);
        addClassGroups(testSet, phishingGroups, groups, targetPhishing);
        ensureClassInTest(testSet, benignGroups, groups);
        ensureClassInTest(testSet, phishingGroups, groups);

        for (String key : groups.keySet()) {
            if (testSet.contains(key)) {
                split.getTestIndices().addAll(groups.get(key));
            } else {
                split.getTrainIndices().addAll(groups.get(key));
            }
        }
        if (!bothClasses(split, records)) {
            return split(records, testFraction, seed);
        }
        return split;
    }

    private static void addClassGroups(java.util.Set<String> selected, List<String> candidates,
                                       Map<String, List<Integer>> groups, int targetCount) {
        if (candidates.size() <= 1 || targetCount <= 0) {
            return;
        }
        List<String> remaining = new ArrayList<>(candidates);
        int selectedCount = 0;
        while (selectedCount < targetCount && remaining.size() > 1) {
            String best = null;
            int bestSize = -1;
            for (String key : remaining) {
                int size = groups.get(key).size();
                if (selectedCount + size <= targetCount && size > bestSize) {
                    best = key;
                    bestSize = size;
                }
            }
            if (best == null) {
                if (selectedCount > 0) {
                    break;
                }
                // No group fits the target: pick the smallest one, but keep at least one group
                // in train. This avoids a single huge group swallowing the whole holdout.
                for (String key : remaining) {
                    int size = groups.get(key).size();
                    if (best == null || size < bestSize) {
                        best = key;
                        bestSize = size;
                    }
                }
            }
            selected.add(best);
            remaining.remove(best);
            selectedCount += groups.get(best).size();
        }
    }

    private static void ensureClassInTest(java.util.Set<String> selected, List<String> candidates,
                                          Map<String, List<Integer>> groups) {
        if (candidates.size() <= 1) {
            return;
        }
        for (String key : candidates) {
            if (selected.contains(key)) {
                return;
            }
        }
        String smallest = candidates.get(0);
        for (String key : candidates) {
            if (groups.get(key).size() < groups.get(smallest).size()) {
                smallest = key;
            }
        }
        selected.add(smallest);
    }

    private static boolean bothClasses(Split split, List<EmailFeatureRecord> records) {
        boolean trainBenign = false;
        boolean trainPhishing = false;
        boolean testBenign = false;
        boolean testPhishing = false;
        for (int index : split.getTrainIndices()) {
            if (records.get(index).getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                trainPhishing = true;
            } else {
                trainBenign = true;
            }
        }
        for (int index : split.getTestIndices()) {
            if (records.get(index).getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                testPhishing = true;
            } else {
                testBenign = true;
            }
        }
        return trainBenign && trainPhishing && testBenign && testPhishing;
    }

    public Split split(List<EmailFeatureRecord> records, double testFraction, long seed) {
        Split split = new Split();
        if (records.isEmpty()) {
            return split;
        }
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < records.size(); i++) {
            EmailFeatureRecord record = records.get(i);
            String key = record.getGroupKey();
            if (key == null || key.isEmpty()) {
                key = "__singleton_" + i;
            }
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
        }

        List<String> groupKeys = new ArrayList<>(groups.keySet());
        java.util.Collections.shuffle(groupKeys, new Random(seed));

        int targetTest = (int) Math.round(records.size() * testFraction);
        int testCount = 0;
        for (String key : groupKeys) {
            List<Integer> indices = groups.get(key);
            if (testCount < targetTest) {
                split.getTestIndices().addAll(indices);
                testCount += indices.size();
            } else {
                split.getTrainIndices().addAll(indices);
            }
        }
        // Safety net: if the fraction produced an empty train or test set, fall back to a naive split.
        if (split.getTrainIndices().isEmpty() || split.getTestIndices().isEmpty()) {
            split.getTrainIndices().clear();
            split.getTestIndices().clear();
            for (int i = 0; i < records.size(); i++) {
                if (i % 5 == 0) {
                    split.getTestIndices().add(i);
                } else {
                    split.getTrainIndices().add(i);
                }
            }
        }
        return split;
    }
}
