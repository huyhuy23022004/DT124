package com.dt124.ml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Central definition of the feature schema and feature groups. Keeping the schema in one place
 * guarantees that the parser, the ARFF builder and every ML experiment agree on names/order.
 */
public final class FeatureSchema {

    public static final String CLASS_ATTRIBUTE = "class";
    public static final String POSITIVE_CLASS = "phishing";
    public static final String NEGATIVE_CLASS = "benign";

    /** Minimal features used by the Baseline model. */
    public static final List<String> BASELINE;

    /** Header / authentication / delivery-context features (paper limitation 2). */
    public static final List<String> HEADER_AUTH;

    /** URL / domain features reproducing the tyag020 paper (RQ1-RQ2, limitation 1 & 3). */
    public static final List<String> PAPER_URL;

    /** Safe attachment metadata features (limitation 5). */
    public static final List<String> ATTACHMENT;

    /** YARA-style safe-indicator rule hits. */
    public static final List<String> YARA;

    /** Full ordered, de-duplicated feature list used to build Weka instances. */
    public static final List<String> ALL;

    /** Brand typosquatting / IDN homoglyph signals (paper RQ2 extension). */
    public static final List<String> TYPOSQUAT;

    /** GSB subdomain blind-spot risk (paper RQ4 extension). */
    public static final List<String> GSB_RISK;

    /** Offline social-engineering / NLP cues. */
    public static final List<String> NLP;

    /** Normalised authentication risk levels (temporal-leakage safe). */
    public static final List<String> AUTH_RISK;

    /**
     * Features that can encode era/source artefacts (raw auth missingness, auth failure, HTML
     * ratio, hop counts). Used only for the real-corpus Era-Agnostic ablation, never for training
     * the reported model.
     */
    public static final List<String> ERA_SENSITIVE;

    /** Full feature set for Proposed v2 (legacy 30 + 15 new = 45 unique). */
    public static final List<String> EXPANDED;

    static {
        BASELINE = List.of(
                "kw_phishing_count",
                "url_count",
                "subject_len"
        );

        HEADER_AUTH = List.of(
                "received_hops",
                "from_return_path_mismatch",
                "from_reply_to_mismatch",
                "spf_missing",
                "spf_fail",
                "dkim_missing",
                "dkim_fail",
                "dmarc_missing",
                "dmarc_fail",
                "reply_to_free_mail"
        );

        PAPER_URL = List.of(
                "url_count",
                "url_ip_count",
                "url_free_hosting_abuse",
                "url_suspicious_tld",
                "url_brand_hyphen",
                "url_max_subdomains",
                "domain_entropy_max",
                "html_anchor_mismatch"
        );

        ATTACHMENT = List.of(
                "att_count",
                "att_dangerous_ext",
                "att_double_ext",
                "att_magic_mismatch",
                "att_max_entropy"
        );

        YARA = List.of(
                "yara_eval_obfuscation",
                "yara_base64_blob",
                "yara_hidden_login_form",
                "yara_onload_js",
                "yara_total_hits"
        );

        Set<String> ordered = new LinkedHashSet<>();
        ordered.addAll(BASELINE);
        ordered.addAll(HEADER_AUTH);
        ordered.addAll(PAPER_URL);
        ordered.addAll(ATTACHMENT);
        ordered.addAll(YARA);
        ALL = Collections.unmodifiableList(new ArrayList<>(ordered));

        TYPOSQUAT = List.of(
                "url_brand_typosquat",
                "url_brand_typosquat_distance",
                "url_punycode_idn"
        );

        GSB_RISK = List.of(
                "gsb_subdomain_blindspot_risk"
        );

        NLP = List.of(
                "nlp_urgency_score",
                "nlp_threat_score",
                "nlp_credential_request_score",
                "nlp_generic_greeting",
                "nlp_uppercase_ratio",
                "nlp_exclamation_density",
                "nlp_html_text_ratio"
        );

        AUTH_RISK = List.of(
                "spf_risk",
                "dkim_risk",
                "dmarc_risk",
                "received_hops_bucket"
        );

        ERA_SENSITIVE = List.of(
                "spf_missing",
                "dkim_missing",
                "dmarc_missing",
                "spf_fail",
                "dkim_fail",
                "dmarc_fail",
                "spf_risk",
                "dkim_risk",
                "dmarc_risk",
                "received_hops",
                "received_hops_bucket",
                "reply_to_free_mail",
                "nlp_html_text_ratio"
        );

        Set<String> expanded = new LinkedHashSet<>(ALL);
        expanded.addAll(TYPOSQUAT);
        expanded.addAll(GSB_RISK);
        expanded.addAll(NLP);
        expanded.addAll(AUTH_RISK);
        EXPANDED = Collections.unmodifiableList(new ArrayList<>(expanded));
    }

    private FeatureSchema() {
    }

    /**
     * Returns the full feature list minus the named group. Used by the ablation study.
     */
    public static List<String> allExcept(List<String> group) {
        return allExcept(ALL, group);
    }

    public static List<String> allExceptExpanded(List<String> group) {
        return allExcept(EXPANDED, group);
    }

    public static List<String> allExcept(List<String> base, List<String> group) {
        List<String> result = new ArrayList<>(base);
        result.removeAll(group);
        return result;
    }
}
