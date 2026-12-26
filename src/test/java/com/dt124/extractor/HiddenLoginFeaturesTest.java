package com.dt124.extractor;

import com.dt124.dataset.ArffBuilder;
import com.dt124.ml.FeatureSchema;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.model.ParsedEmail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HiddenLoginFeaturesTest {
    @ParameterizedTest
    @CsvSource({
            "'', 0",
            "'<input type=password>', 0",
            "'display:none', 0",
            "'<input type=password style=display:none>', 2",
            "'<input type=password> <input type=password>', 0"
    })
    void exposesPatternCountsInBothFeatures(String html, int hits) {
        SafeIndicatorRuleEngine engine = new SafeIndicatorRuleEngine(Path.of("rules/safe_indicators.yar"));
        ExtractionResult result = extract(engine, html);
        assertEquals(hits, result.getIndicatorAnalysis().get("hidden_login_form"));
        assertEquals(hits, result.getIndicatorAnalysis().getTotalHits(), "fixture matches no other rule");
        EmailFeatureRecord record = result.getFeatureRecord();
        assertEquals(hits, record.get("yara_hidden_login_form"));
        assertEquals(hits, record.get("yara_total_hits"));
    }

    @Test
    void vectorPreservesAll45FeatureNamesAndTheirOrder() {
        List<String> expected = List.of(
                "kw_phishing_count", "url_count", "subject_len",
                "received_hops", "from_return_path_mismatch", "from_reply_to_mismatch",
                "spf_missing", "spf_fail", "dkim_missing", "dkim_fail", "dmarc_missing", "dmarc_fail",
                "reply_to_free_mail", "url_ip_count", "url_free_hosting_abuse", "url_suspicious_tld",
                "url_brand_hyphen", "url_max_subdomains", "domain_entropy_max", "html_anchor_mismatch",
                "att_count", "att_dangerous_ext", "att_double_ext", "att_magic_mismatch", "att_max_entropy",
                "yara_eval_obfuscation", "yara_base64_blob", "yara_hidden_login_form",
                "yara_onload_js", "yara_total_hits", "url_brand_typosquat", "url_brand_typosquat_distance",
                "url_punycode_idn", "gsb_subdomain_blindspot_risk", "nlp_urgency_score", "nlp_threat_score",
                "nlp_credential_request_score", "nlp_generic_greeting", "nlp_uppercase_ratio",
                "nlp_exclamation_density", "nlp_html_text_ratio", "spf_risk", "dkim_risk", "dmarc_risk",
                "received_hops_bucket");
        assertEquals(45, expected.size());
        assertEquals(expected, FeatureSchema.EXPANDED);
        var result = extract(new SafeIndicatorRuleEngine(), "<input type=password style=display:none>");
        var instances = ArffBuilder.build(List.of(result.getFeatureRecord()), FeatureSchema.EXPANDED, "test");
        assertEquals(46, instances.numAttributes());
        assertEquals(45, instances.classIndex());
        assertEquals(expected, IntStream.range(0, instances.classIndex())
                .mapToObj(index -> instances.attribute(index).name()).toList());
        assertEquals(2.0d, instances.instance(0).value(expected.indexOf("yara_hidden_login_form")));
        assertEquals(2.0d, instances.instance(0).value(expected.indexOf("yara_total_hits")));
    }

    private static ExtractionResult extract(SafeIndicatorRuleEngine engine, String html) {
        ParsedEmail email = new ParsedEmail();
        email.setHtmlBody(html);
        return new EmailFeatureExtractor(engine, "fixture", EmailFeatureRecord.LABEL_BENIGN).extract(email);
    }
}
