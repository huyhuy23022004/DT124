package com.dt124.cli;

import com.dt124.extractor.ExtractionResult;
import com.dt124.extractor.IndicatorAnalysis;
import com.dt124.extractor.NlpAnalysis;
import com.dt124.ml.HybridScoringClassifier;
import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts a feature record + hybrid score into a short, human-readable list of violated safe
 * indicators. This is intentionally rule/value based (no SHAP), so every line is auditable.
 */
public final class ExplainService {

    public List<ScanIndicator> explain(ExtractionResult result,
                                       HybridScoringClassifier.ScoreBreakdown breakdown) {
        List<ScanIndicator> indicators = new ArrayList<>();
        EmailFeatureRecord record = result.getFeatureRecord();
        if (breakdown != null && breakdown.isHardOverride()) {
            indicators.add(new ScanIndicator("HARD_OVERRIDE", breakdown.getOverrideReason(), 1.0d, "high"));
        }
        add(indicators, record, "spf_risk", "SPF fail/spoof", 2.0d, "high");
        add(indicators, record, "dkim_risk", "DKIM fail/spoof", 2.0d, "high");
        add(indicators, record, "dmarc_risk", "DMARC fail/spoof", 2.0d, "high");
        add(indicators, record, "from_return_path_mismatch", "From/Return-Path mismatch", 1.0d, "high");
        add(indicators, record, "from_reply_to_mismatch", "From/Reply-To mismatch", 1.0d, "medium");
        add(indicators, record, "reply_to_free_mail", "Reply-To free mail", 1.0d, "medium");
        add(indicators, record, "url_brand_typosquat", "Brand typosquatting", 1.0d, "high");
        add(indicators, record, "url_punycode_idn", "Punycode/IDN homoglyph", 1.0d, "high");
        add(indicators, record, "url_brand_hyphen", "Brand + hyphen domain", 1.0d, "high");
        add(indicators, record, "url_free_hosting_abuse", "Free-hosting abuse", 1.0d, "medium");
        add(indicators, record, "url_suspicious_tld", "Suspicious TLD", 1.0d, "medium");
        add(indicators, record, "url_ip_count", "URL uses raw IP", 1.0d, "high");
        add(indicators, record, "gsb_subdomain_blindspot_risk", "GSB subdomain blind-spot risk", 1.0d, "medium");
        add(indicators, record, "html_anchor_mismatch", "HTML anchor mismatch", 1.0d, "high");
        add(indicators, record, "att_magic_mismatch", "Magic-byte mismatch", 1.0d, "high");
        add(indicators, record, "att_double_ext", "Double extension", 1.0d, "high");
        add(indicators, record, "att_dangerous_ext", "Dangerous extension", 1.0d, "high");
        add(indicators, record, "nlp_urgency_score", "Urgency cues", 0.0d, "medium");
        add(indicators, record, "nlp_threat_score", "Account/financial threat cues", 0.0d, "medium");
        add(indicators, record, "nlp_credential_request_score", "Credential request cues", 0.0d, "high");
        add(indicators, record, "nlp_generic_greeting", "Generic greeting", 0.0d, "low");

        IndicatorAnalysis yara = result.getIndicatorAnalysis();
        if (yara != null) {
            for (var entry : yara.getHits().entrySet()) {
                if (entry.getValue() > 0) {
                    indicators.add(new ScanIndicator("YARA", entry.getKey(),
                            entry.getValue(), "medium"));
                }
            }
        }
        NlpAnalysis nlp = result.getNlpAnalysis();
        if (nlp != null) {
            if (nlp.getUppercaseRatio() >= 0.35d) {
                indicators.add(new ScanIndicator("NLP", "High uppercase ratio",
                        nlp.getUppercaseRatio(), "low"));
            }
            if (nlp.getExclamationDensity() >= 0.04d) {
                indicators.add(new ScanIndicator("NLP", "High exclamation density",
                        nlp.getExclamationDensity(), "low"));
            }
            if (nlp.getHtmlTextRatio() >= 0.7d) {
                indicators.add(new ScanIndicator("NLP", "HTML-heavy message",
                        nlp.getHtmlTextRatio(), "low"));
            }
        }
        return indicators;
    }

    private static void add(List<ScanIndicator> indicators, EmailFeatureRecord record,
                            String feature, String message, double threshold, String severity) {
        double value = record.get(feature);
        if (value >= threshold && value > 0.0d) {
            indicators.add(new ScanIndicator("FEATURE", message + " (" + feature + ")",
                    value, severity));
        }
    }
}
