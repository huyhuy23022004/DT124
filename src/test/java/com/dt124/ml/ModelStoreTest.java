package com.dt124.ml;

import com.dt124.model.EmailFeatureRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelStoreTest {

    @Test
    void savesAndLoadsFeatureMetadataAndClassifier(@TempDir Path dir) throws Exception {
        List<EmailFeatureRecord> records = new ArrayList<>();
        records.add(record(EmailFeatureRecord.LABEL_BENIGN, 0, 12));
        records.add(record(EmailFeatureRecord.LABEL_BENIGN, 0, 15));
        records.add(record(EmailFeatureRecord.LABEL_PHISHING, 3, 42));
        records.add(record(EmailFeatureRecord.LABEL_PHISHING, 2, 37));

        ModelBundle bundle = new ModelTrainer().train(ClassifierFactory.baseline(), records, "unit", 42);
        Path saved = new ModelStore().save(dir, "unit-model", bundle);
        ModelBundle loaded = new ModelStore().load(saved);

        assertEquals(bundle.getName(), loaded.getName());
        assertEquals(bundle.getFeatures(), loaded.getFeatures());
        assertEquals(bundle.getFeatureCount(), loaded.getFeatureCount());
        assertEquals(FeatureSchema.BASELINE.size(), loaded.getFeatureCount());
        assertTrue(loaded.getClassifier() != null);
    }

    private static EmailFeatureRecord record(int label, int keyword, int subjectLength) {
        EmailFeatureRecord record = new EmailFeatureRecord();
        record.setLabel(label);
        record.put("kw_phishing_count", keyword);
        record.put("url_count", label == EmailFeatureRecord.LABEL_PHISHING ? 2 : 0);
        record.put("subject_len", subjectLength);
        return record;
    }
}
