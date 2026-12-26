package com.dt124.ml;

import com.dt124.model.EmailFeatureRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LeakageAuditServiceTest {

    @Test
    void reportsNoOverlapForDisjointGroupsAndHashes() {
        EmailFeatureRecord a = record("a", "g1");
        EmailFeatureRecord b = record("b", "g1");
        EmailFeatureRecord c = record("c", "g2");
        EmailFeatureRecord d = record("d", "g3");
        List<EmailFeatureRecord> records = List.of(a, b, c, d);
        HoldoutEvaluation evaluation = new HoldoutEvaluation(Metrics.empty(), Metrics.empty(), 0.4d,
                CalibrationMetrics.compute(List.of(), List.of()),
                List.of(0, 1), List.of(), List.of(2, 3),
                List.of(0, 1), List.of(0, 1), List.of(0.1d, 0.9d), Map.of());

        Map<String, Object> audit = new LeakageAuditService().audit(records, evaluation);

        assertEquals(2, audit.get("trainCount"));
        assertEquals(0, audit.get("valCount"));
        assertEquals(2, audit.get("testCount"));
        assertEquals(0, audit.get("sha256OverlapTrainTest"));
        assertEquals(0, audit.get("groupOverlapTrainTest"));
        assertEquals(false, audit.get("yearFeatureIncluded"));
        assertEquals(false, audit.get("sourceCorpusFeatureIncluded"));
    }

    private static EmailFeatureRecord record(String hash, String group) {
        EmailFeatureRecord record = new EmailFeatureRecord();
        record.setContentKey(hash);
        record.setGroupKey(group);
        record.setLabel(EmailFeatureRecord.LABEL_BENIGN);
        return record;
    }
}