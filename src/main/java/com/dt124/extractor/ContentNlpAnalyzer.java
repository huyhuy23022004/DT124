package com.dt124.extractor;

import com.dt124.model.ParsedEmail;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, offline social-engineering cue detector. This is intentionally lightweight: it
 * uses transparent keyword cues and surface statistics so every feature can be explained to a
 * reviewer. No external NLP service or code execution is involved.
 */
public final class ContentNlpAnalyzer {

    private static final int MAX_SCAN_CHARS = 256 * 1024;

    private static final List<String> URGENCY = List.of(
            "immediately", "urgent", "within 24 hours", "final notice", "act now", "last chance",
            "as soon as possible", "expires today", "time sensitive", "khẩn cấp", "ngay lập tức",
            "trong 24 giờ", "cuối cùng", "gấp"
    );

    private static final List<String> THREAT = List.of(
            "suspended", "locked", "terminated", "closed", "unauthorized", "unusual",
            "security alert", "legal action", "account will be", "permanently", "compromised",
            "bị khóa", "tạm ngưng", "đình chỉ", "trái phép", "bất thường", "xâm nhập"
    );

    private static final List<String> CREDENTIAL = List.of(
            "verify your account", "confirm your identity", "confirm your account", "update payment",
            "billing information", "password", "sign in", "login", "credentials", "reset your password",
            "xác minh tài khoản", "xác nhận danh tính", "cập nhật thanh toán", "mật khẩu",
            "đăng nhập", "thông tin thanh toán"
    );

    private static final Pattern GENERIC_GREETING = Pattern.compile(
            "(?i)\\b(dear\\s+(customer|user|client|valued\\s+customer)|kính\\s+gửi\\s+quý\\s+khách|thân\\s+gửi\\s+quý\\s+khách)");

    public NlpAnalysis analyze(ParsedEmail email) {
        NlpAnalysis analysis = new NlpAnalysis();
        if (email == null) {
            return analysis;
        }
        String subject = email.getSubject() == null ? "" : email.getSubject();
        String text = cap(email.getTextBody());
        String html = cap(email.getHtmlBody());
        int remaining = MAX_SCAN_CHARS - text.length();
        if (html.length() > remaining) {
            html = html.substring(0, Math.max(0, remaining));
        }
        String visibleHtml = html.replaceAll("(?s)<[^>]+>", " ");
        String haystack = (subject + "\n" + text + "\n" + visibleHtml).toLowerCase(Locale.ROOT);

        int urgency = countAny(haystack, URGENCY, analysis);
        int threat = countAny(haystack, THREAT, analysis);
        int credential = countAny(haystack, CREDENTIAL, analysis);

        analysis.setUrgencyScore(Math.min(1.0d, urgency / 3.0d));
        analysis.setThreatScore(Math.min(1.0d, threat / 3.0d));
        analysis.setCredentialRequestScore(Math.min(1.0d, credential / 3.0d));
        analysis.setGenericGreeting(GENERIC_GREETING.matcher(subject + "\n" + text + "\n" + visibleHtml).find());

        String letters = subject + text + visibleHtml;
        int letterCount = 0;
        int upperCount = 0;
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            if (Character.isLetter(c)) {
                letterCount++;
                if (Character.isUpperCase(c)) {
                    upperCount++;
                }
            }
        }
        analysis.setUppercaseRatio(letterCount == 0 ? 0.0d : (double) upperCount / letterCount);
        int words = Math.max(1, haystack.trim().split("\\s+").length);
        int exclamations = countChar(haystack, '!');
        analysis.setExclamationDensity(Math.min(1.0d, (double) exclamations / words));
        int totalText = text.length() + html.length();
        analysis.setHtmlTextRatio(totalText == 0 ? 0.0d : (double) html.length() / totalText);
        analysis.setTotalCues(urgency + threat + credential + (analysis.isGenericGreeting() ? 1 : 0));
        return analysis;
    }

    private static String cap(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.length() <= MAX_SCAN_CHARS ? value : value.substring(0, MAX_SCAN_CHARS);
    }

    private static int countAny(String haystack, List<String> needles, NlpAnalysis analysis) {
        int total = 0;
        for (String needle : needles) {
            int count = countWord(haystack, needle);
            if (count > 0) {
                total += count;
                analysis.putCue(needle, count);
            }
        }
        return total;
    }

    private static int countWord(String haystack, String needle) {
        Pattern pattern = Pattern.compile("(?i)(?<![a-z0-9])" + Pattern.quote(needle) + "(?![a-z0-9])");
        Matcher matcher = pattern.matcher(haystack);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int countChar(String text, char target) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }
}
