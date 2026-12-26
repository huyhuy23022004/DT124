package com.dt124.extractor;

import com.dt124.model.EmailFeatureRecord;
import com.dt124.model.ParsedEmail;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GroupKeyTest {

    @Test
    void enronCorpusUsesSenderAddressInsteadOfSharedDomain() {
        ParsedEmail email = new ParsedEmail();
        email.setSourcePath("maildir/alice/1.");
        email.setFrom("alice@example-corp.test");
        email.setTo("bob@example-corp.test");
        email.setSubject("schedule");
        email.setTextBody("hello");

        var result = new EmailFeatureExtractor(new SafeIndicatorRuleEngine(), "enron",
                EmailFeatureRecord.LABEL_BENIGN).extract(email);

        assertEquals("enron-sender:alice@example-corp.test", result.getFeatureRecord().getGroupKey());
    }

    @Test
    void enronCorpusFallsBackToUserFolderWhenSenderIsMissing() {
        ParsedEmail email = new ParsedEmail();
        email.setSourcePath("maildir/bob/2.");
        email.setSubject("schedule");
        email.setTextBody("hello");

        var result = new EmailFeatureExtractor(new SafeIndicatorRuleEngine(), "enron",
                EmailFeatureRecord.LABEL_BENIGN).extract(email);

        assertEquals("enron-user:bob", result.getFeatureRecord().getGroupKey());
    }

    @Test
    void syntheticCorpusStillGroupsBySenderDomain() {
        ParsedEmail email = new ParsedEmail();
        email.setFrom("ops@acme-energy.test");
        email.setTo("employee@acme-energy.test");
        email.setSubject("schedule");
        email.setTextBody("hello");

        var result = new EmailFeatureExtractor(new SafeIndicatorRuleEngine(), "synthetic-benign",
                EmailFeatureRecord.LABEL_BENIGN).extract(email);

        assertEquals("acme-energy.test", result.getFeatureRecord().getGroupKey());
    }
}
