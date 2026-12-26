package com.dt124.extractor;

import com.dt124.model.ParsedEmail;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentNlpAnalyzerTest {

    @Test
    void detectsEnglishSocialEngineeringCues() {
        ParsedEmail email = new ParsedEmail();
        email.setSubject("URGENT: account suspended - act now!");
        email.setTextBody("Dear Customer,\n\nYour account will be closed unless you verify your account "
                + "and confirm your password immediately! Security alert: unauthorized access.");
        NlpAnalysis analysis = new ContentNlpAnalyzer().analyze(email);

        assertTrue(analysis.getUrgencyScore() > 0.0d);
        assertTrue(analysis.getThreatScore() > 0.0d);
        assertTrue(analysis.getCredentialRequestScore() > 0.0d);
        assertTrue(analysis.isGenericGreeting());
        assertTrue(analysis.getUppercaseRatio() > 0.0d);
        assertTrue(analysis.getExclamationDensity() > 0.0d);
        assertTrue(analysis.getTotalCues() > 0);
    }

    @Test
    void detectsVietnameseCues() {
        ParsedEmail email = new ParsedEmail();
        email.setSubject("THÔNG BÁO: tài khoản sẽ bị khóa");
        email.setTextBody("Kính gửi quý khách, vui lòng xác minh tài khoản và xác nhận mật khẩu ngay lập tức!");
        NlpAnalysis analysis = new ContentNlpAnalyzer().analyze(email);

        assertTrue(analysis.getThreatScore() > 0.0d);
        assertTrue(analysis.getCredentialRequestScore() > 0.0d);
        assertTrue(analysis.isGenericGreeting());
    }
}
