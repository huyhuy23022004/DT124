package com.dt124.extractor;

import com.dt124.ml.FeatureSchema;
import com.dt124.model.AuthResult;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.model.ParsedEmail;
import com.dt124.util.HashUtil;

import java.util.List;
import java.util.Locale;

/**
 * Orchestrates all offline extractors for a single message and produces a fully-populated
 * {@link EmailFeatureRecord}. This is the boundary where the four feature groups are assembled:
 * Header/Auth, Paper tyag020 URL/Domain, Safe Attachment and YARA-style indicators.
 */
public final class EmailFeatureExtractor {

    private static final int MAX_SCAN_CHARS = 256 * 1024;

    private static final List<String> PHISHING_KEYWORDS = List.of(
            "verify", "account", "suspended", "urgent", "click", "login", "password", "secure",
            "update", "billing", "payment", "confirm", "banking", "invoice", "delivery", "parcel",
            "refund", "winner", "prize", "gift", "crypto", "wallet", "bitcoin", "limited",
            "warning", "alert", "unauthorized", "expire", "reset", "ssn", "social security",
            "immediately", "confirm your", "sign in"
    );

    private final AuthHeaderValidator authValidator = new AuthHeaderValidator();
    private final UrlDomainAnalyzer urlAnalyzer = new UrlDomainAnalyzer();
    private final SafeAttachmentInspector attachmentInspector = new SafeAttachmentInspector();
    private final ContentNlpAnalyzer nlpAnalyzer = new ContentNlpAnalyzer();
    private final SafeIndicatorRuleEngine ruleEngine;
    private final String sourceCorpus;
    private final int label;

    public EmailFeatureExtractor(SafeIndicatorRuleEngine ruleEngine, String sourceCorpus, int label) {
        this.ruleEngine = ruleEngine;
        this.sourceCorpus = sourceCorpus;
        this.label = label;
    }

    public ExtractionResult extract(ParsedEmail email) {
        AuthResult auth = authValidator.validate(email);
        UrlAnalysis urlAnalysis = urlAnalyzer.analyze(email);
        AttachmentAnalysis attachmentAnalysis = attachmentInspector.inspect(email.getAttachments());
        IndicatorAnalysis indicators = ruleEngine.scan(buildScanText(email, attachmentAnalysis));
        NlpAnalysis nlpAnalysis = nlpAnalyzer.analyze(email);

        EmailFeatureRecord record = new EmailFeatureRecord();
        record.setSourceCorpus(sourceCorpus);
        record.setLabel(label);
        record.setSourcePath(email.getSourcePath());
        record.setAuthResult(auth);
        record.setAttachmentCount(email.getAttachments().size());
        record.setContentKey(HashUtil.contentKey(email.getSubject(), email.combinedBody()));

        String senderDomain = AuthHeaderValidator.extractDomain(email.getFrom());
        String groupKey = senderDomain;
        if (groupKey.isEmpty()) {
            groupKey = AuthHeaderValidator.extractDomain(email.getReturnPath());
        }
        if (groupKey.isEmpty()) {
            groupKey = urlAnalysis.getPrimaryHost();
        }
        if (isEnronCorpus(senderDomain)) {
            String senderAddress = AuthHeaderValidator.extractAddress(email.getFrom());
            String userFolder = enronUserFolder(email.getSourcePath());
            if (!senderAddress.isEmpty()) {
                groupKey = "enron-sender:" + senderAddress;
            } else if (!userFolder.isEmpty()) {
                groupKey = "enron-user:" + userFolder;
            }
        }
        record.setGroupKey(groupKey);
        record.setId(email.getMessageId().isEmpty()
                ? record.getContentKey().substring(0, 16)
                : email.getMessageId());

        putHeaderFeatures(record, auth, email);
        putBaselineFeatures(record, email);
        putUrlFeatures(record, urlAnalysis);
        putAttachmentFeatures(record, attachmentAnalysis);
        putIndicatorFeatures(record, indicators);
        putAuthRiskFeatures(record, auth);
        putTyposquatFeatures(record, urlAnalysis);
        putGsbRiskFeatures(record, urlAnalysis);
        putNlpFeatures(record, nlpAnalysis);

        // Ensure every schema feature exists (zeros for anything not explicitly set).
        for (String feature : FeatureSchema.EXPANDED) {
            record.getFeatures().putIfAbsent(feature, 0.0d);
        }

        return new ExtractionResult(email, record, urlAnalysis, attachmentAnalysis, indicators, nlpAnalysis);
    }

    private boolean isEnronCorpus(String senderDomain) {
        return (sourceCorpus != null && sourceCorpus.toLowerCase(Locale.ROOT).contains("enron"))
                || "enron.com".equalsIgnoreCase(senderDomain);
    }

    private static String enronUserFolder(String sourcePath) {
        if (sourcePath == null || sourcePath.isEmpty()) {
            return "";
        }
        String normalized = sourcePath.replace('\\', '/');
        int maildir = normalized.indexOf("maildir/");
        if (maildir < 0) {
            return "";
        }
        String rest = normalized.substring(maildir + "maildir/".length());
        int slash = rest.indexOf('/');
        return slash > 0 ? rest.substring(0, slash) : "";
    }

    private void putHeaderFeatures(EmailFeatureRecord record, AuthResult auth, ParsedEmail email) {
        record.put("received_hops", auth.getReceivedHops());
        record.put("from_return_path_mismatch", auth.isFromReturnPathMismatch() ? 1.0d : 0.0d);
        record.put("from_reply_to_mismatch", auth.isFromReplyToMismatch() ? 1.0d : 0.0d);
        record.put("spf_missing", auth.getSpf() == AuthResult.Status.MISSING ? 1.0d : 0.0d);
        record.put("spf_fail",
                isFail(auth.getSpf()) ? 1.0d : 0.0d);
        record.put("dkim_missing", auth.getDkim() == AuthResult.Status.MISSING ? 1.0d : 0.0d);
        record.put("dkim_fail", isFail(auth.getDkim()) ? 1.0d : 0.0d);
        record.put("dmarc_missing", auth.getDmarc() == AuthResult.Status.MISSING ? 1.0d : 0.0d);
        record.put("dmarc_fail", isFail(auth.getDmarc()) ? 1.0d : 0.0d);
        record.put("reply_to_free_mail", auth.isReplyToFreeMail() ? 1.0d : 0.0d);
    }

    private void putBaselineFeatures(EmailFeatureRecord record, ParsedEmail email) {
        String haystack = (email.getSubject() + "\n" + cap(email.combinedBody(), MAX_SCAN_CHARS))
                .toLowerCase(Locale.ROOT);
        int keywordCount = 0;
        for (String keyword : PHISHING_KEYWORDS) {
            // Presence-based, word-boundary counting: repeated occurrences in a benign
            // marketing body must not inflate this baseline feature (e.g. 31x "account").
            if (containsKeyword(haystack, keyword)) {
                keywordCount++;
            }
        }
        record.put("kw_phishing_count", keywordCount);
        record.put("subject_len", email.getSubject().length());
    }

    private void putUrlFeatures(EmailFeatureRecord record, UrlAnalysis analysis) {
        record.put("url_count", analysis.getUrlCount());
        record.put("url_ip_count", analysis.getIpUrlCount());
        record.put("url_free_hosting_abuse", analysis.isFreeHostingAbuse() ? 1.0d : 0.0d);
        record.put("url_suspicious_tld", analysis.isSuspiciousTld() ? 1.0d : 0.0d);
        record.put("url_brand_hyphen", analysis.isBrandHyphen() ? 1.0d : 0.0d);
        record.put("url_max_subdomains", analysis.getMaxSubdomains());
        record.put("domain_entropy_max", analysis.getMaxDomainEntropy());
        record.put("html_anchor_mismatch", analysis.isHtmlAnchorMismatch() ? 1.0d : 0.0d);
    }

    private void putAttachmentFeatures(EmailFeatureRecord record, AttachmentAnalysis analysis) {
        record.put("att_count", analysis.getCount());
        record.put("att_dangerous_ext", analysis.getDangerousExtensionCount());
        record.put("att_double_ext", analysis.getDoubleExtensionCount());
        record.put("att_magic_mismatch", analysis.getMagicMismatchCount());
        record.put("att_max_entropy", analysis.getMaxEntropy());
    }

    private void putIndicatorFeatures(EmailFeatureRecord record, IndicatorAnalysis indicators) {
        record.put("yara_eval_obfuscation", indicators.get("eval_obfuscation"));
        record.put("yara_base64_blob", indicators.get("base64_blob"));
        record.put("yara_hidden_login_form", indicators.get("hidden_login_form"));
        record.put("yara_onload_js", indicators.get("onload_js"));
        record.put("yara_total_hits", indicators.getTotalHits());
    }

    private void putAuthRiskFeatures(EmailFeatureRecord record, AuthResult auth) {
        record.put("spf_risk", risk(auth.getSpf()));
        record.put("dkim_risk", risk(auth.getDkim()));
        record.put("dmarc_risk", risk(auth.getDmarc()));
        record.put("received_hops_bucket", hopsBucket(auth.getReceivedHops()));
    }

    private void putTyposquatFeatures(EmailFeatureRecord record, UrlAnalysis analysis) {
        record.put("url_brand_typosquat", analysis.isBrandTyposquat() ? 1.0d : 0.0d);
        record.put("url_brand_typosquat_distance", analysis.getBrandTyposquatDistance());
        record.put("url_punycode_idn", analysis.isPunycodeIdn() ? 1.0d : 0.0d);
    }

    private void putGsbRiskFeatures(EmailFeatureRecord record, UrlAnalysis analysis) {
        record.put("gsb_subdomain_blindspot_risk", analysis.getGsbSubdomainBlindspotRisk());
    }

    private void putNlpFeatures(EmailFeatureRecord record, NlpAnalysis analysis) {
        record.put("nlp_urgency_score", analysis.getUrgencyScore());
        record.put("nlp_threat_score", analysis.getThreatScore());
        record.put("nlp_credential_request_score", analysis.getCredentialRequestScore());
        record.put("nlp_generic_greeting", analysis.isGenericGreeting() ? 1.0d : 0.0d);
        record.put("nlp_uppercase_ratio", analysis.getUppercaseRatio());
        record.put("nlp_exclamation_density", analysis.getExclamationDensity());
        record.put("nlp_html_text_ratio", analysis.getHtmlTextRatio());
    }

    private static double risk(AuthResult.Status status) {
        if (status == null) {
            return 1.0d;
        }
        return switch (status) {
            case PASS -> 0.0d;
            case MISSING, NONE, NEUTRAL -> 1.0d;
            case FAIL, SOFTFAIL -> 2.0d;
        };
    }

    private static double hopsBucket(int hops) {
        if (hops <= 1) {
            return 0.0d;
        }
        if (hops == 2) {
            return 1.0d;
        }
        if (hops <= 4) {
            return 2.0d;
        }
        return 3.0d;
    }

    private String buildScanText(ParsedEmail email, AttachmentAnalysis attachmentAnalysis) {
        StringBuilder sb = new StringBuilder();
        sb.append("Subject: ").append(email.getSubject()).append('\n');
        sb.append("From: ").append(email.getFrom()).append('\n');
        sb.append("Return-Path: ").append(email.getReturnPath()).append('\n');
        sb.append("Reply-To: ").append(email.getReplyTo()).append('\n');
        sb.append("Authentication-Results: ").append(email.getAuthResults()).append('\n');
        List<String> headerLines = email.getRawHeaders().get("__lines__");
        if (headerLines != null) {
            for (String line : headerLines) {
                sb.append(line).append('\n');
            }
        }
        sb.append("\n--- TEXT BODY ---\n").append(cap(email.getTextBody(), MAX_SCAN_CHARS / 2)).append('\n');
        sb.append("\n--- HTML BODY ---\n").append(cap(email.getHtmlBody(), MAX_SCAN_CHARS / 2)).append('\n');
        if (attachmentAnalysis != null) {
            sb.append("\n--- ATTACHMENTS ---\n");
            for (var meta : attachmentAnalysis.getAttachments()) {
                sb.append(meta.getFileName()).append(' ').append(meta.getDetectedType()).append('\n');
            }
        }
        return cap(sb.toString(), MAX_SCAN_CHARS);
    }

    private static String cap(String value, int max) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static boolean isFail(AuthResult.Status status) {
        return status == AuthResult.Status.FAIL || status == AuthResult.Status.SOFTFAIL;
    }

    private static boolean containsKeyword(String haystack, String needle) {
        int index = 0;
        while ((index = haystack.indexOf(needle, index)) >= 0) {
            int end = index + needle.length();
            boolean startBoundary = index == 0 || !Character.isLetterOrDigit(haystack.charAt(index - 1));
            boolean endBoundary = end >= haystack.length() || !Character.isLetterOrDigit(haystack.charAt(end));
            if (startBoundary && endBoundary) {
                return true;
            }
            index = end;
        }
        return false;
    }

    private static int countOccurrences(String haystack, String needle) {
        if (haystack.isEmpty() || needle.isEmpty()) {
            return 0;
        }
        int count = 0;
        int index = 0;
        while ((index = haystack.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }
}
