package com.dt124.dataset;

import com.dt124.model.EmailFeatureRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupBasedSplitterTest {

    private static EmailFeatureRecord record(int label, String group) {
        EmailFeatureRecord record = new EmailFeatureRecord();
        record.setLabel(label);
        record.setGroupKey(group);
        return record;
    }

    @Test
    void stratifiedSplitApproximatesRequestedFractionWithManyGroups() {
        List<EmailFeatureRecord> records = new ArrayList<>();
        for (int g = 0; g < 10; g++) {
            for (int i = 0; i < 10; i++) {
                records.add(record(EmailFeatureRecord.LABEL_BENIGN, "benign-" + g));
            }
        }
        for (int g = 0; g < 10; g++) {
            for (int i = 0; i < 10; i++) {
                records.add(record(EmailFeatureRecord.LABEL_PHISHING, "phishing-" + g));
            }
        }

        GroupBasedSplitter.Split split = new GroupBasedSplitter().splitStratified(records, 0.3, 11);

        int testSize = split.getTestIndices().size();
        assertTrue(testSize >= 40 && testSize <= 80,
                "30% of 200 records should be near 60, got " + testSize);
        assertTrue(hasLabel(records, split.getTrainIndices(), EmailFeatureRecord.LABEL_BENIGN));
        assertTrue(hasLabel(records, split.getTrainIndices(), EmailFeatureRecord.LABEL_PHISHING));
        assertTrue(hasLabel(records, split.getTestIndices(), EmailFeatureRecord.LABEL_BENIGN));
        assertTrue(hasLabel(records, split.getTestIndices(), EmailFeatureRecord.LABEL_PHISHING));
    }

    @Test
    void stratifiedSplitKeepsBothClassesInTrainAndTestAndGroupsDisjoint() {
        List<EmailFeatureRecord> records = new ArrayList<>();
        for (int g = 0; g < 5; g++) {
            for (int i = 0; i < 5; i++) {
                records.add(record(EmailFeatureRecord.LABEL_BENIGN, "benign-" + g));
            }
        }
        for (int g = 0; g < 5; g++) {
            for (int i = 0; i < 5; i++) {
                records.add(record(EmailFeatureRecord.LABEL_PHISHING, "phishing-" + g));
            }
        }

        GroupBasedSplitter.Split split = new GroupBasedSplitter().splitStratified(records, 0.4, 7);

        assertTrue(hasLabel(records, split.getTrainIndices(), EmailFeatureRecord.LABEL_BENIGN));
        assertTrue(hasLabel(records, split.getTrainIndices(), EmailFeatureRecord.LABEL_PHISHING));
        assertTrue(hasLabel(records, split.getTestIndices(), EmailFeatureRecord.LABEL_BENIGN));
        assertTrue(hasLabel(records, split.getTestIndices(), EmailFeatureRecord.LABEL_PHISHING));

        Set<String> trainGroups = groups(records, split.getTrainIndices());
        Set<String> testGroups = groups(records, split.getTestIndices());
        trainGroups.retainAll(testGroups);
        assertTrue(trainGroups.isEmpty(), "train/test groups must be disjoint");
        assertEquals(records.size(), split.getTrainIndices().size() + split.getTestIndices().size());
    }

    private static boolean hasLabel(List<EmailFeatureRecord> records, List<Integer> indices, int label) {
        for (int index : indices) {
            if (records.get(index).getLabel() == label) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> groups(List<EmailFeatureRecord> records, List<Integer> indices) {
        Set<String> groups = new HashSet<>();
        for (int index : indices) {
            groups.add(records.get(index).getGroupKey());
        }
        return groups;
    }
}
