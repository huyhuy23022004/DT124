package com.dt124.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic PII pseudonymisation for logs and error-analysis artifacts. Raw email addresses,
 * URLs, IPs and display names never reach the CSV/JSON outputs.
 */
public final class PiiAnonymizer {

    private static final String SALT = "DT124-PII-V1:";
    private static final Pattern EMAIL =
            Pattern.compile("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}");
    private static final Pattern URL =
            Pattern.compile("(?i)\\bhttps?://[^\\s\"'<>]+");
    private static final Pattern IPV4 =
            Pattern.compile("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b");
    private static final Pattern DISPLAY_NAME =
            Pattern.compile("\\b([A-Z][a-z]+(?:\\s+[A-Z][a-z]+){1,3})\\s*<");

    private PiiAnonymizer() {
    }

    public static String anonymizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        return "anon-" + hash(email.trim());
    }

    public static String anonymizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return "";
        }
        return "anon-ip-" + hash(ip.trim());
    }

    public static String anonymizeUrl(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        return "anon-url-" + hash(url.trim());
    }

    public static String anonymizeSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            return "";
        }
        return "subject-" + hash(subject.trim()) + " len=" + subject.length();
    }

    public static String anonymizeText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = EMAIL.matcher(text).replaceAll(m -> "anon-" + hash(m.group()));
        result = URL.matcher(result).replaceAll(m -> "anon-url-" + hash(m.group()));
        result = IPV4.matcher(result).replaceAll(m -> "anon-ip-" + hash(m.group()));
        Matcher names = DISPLAY_NAME.matcher(result);
        result = names.replaceAll(m -> "anon-name <");
        return result;
    }

    public static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((SALT + value).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(Character.forDigit((bytes[i] >> 4) & 0xF, 16));
                sb.append(Character.forDigit(bytes[i] & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "hash-error";
        }
    }
}
