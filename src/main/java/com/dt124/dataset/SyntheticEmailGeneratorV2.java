package com.dt124.dataset;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Extended synthetic generator for Proposed v2. It keeps the legacy generator untouched (so the
 * 505-sample fast reproduction remains bit-compatible at the schema level) and adds v2 samples
 * exercising typosquatting, punycode/IDN, GSB subdomain blind spots and social-engineering cues.
 */
public final class SyntheticEmailGeneratorV2 {

    private final Random random;
    private final long seed;

    private static final String[] TYPOSQUAT_HOSTS = {
            "paypa1.com", "rnicrosoft.com", "app1e.com", "amaz0n.com",
            "royalmai1.com", "dh1l.com", "santanderr.com", "usps1.com"
    };
    private static final String[] PUNYCODE_HOSTS = {
            "xn--pypal-4ve.com", "xn--micrsoft-4ve.com", "xn--amazn-4ve.com"
    };
    private static final String[] FREE_HOSTS = {
            "account-review.example.com", "secure-document.example.net", "billing-portal.example.org"
    };
    private static final String[] V2_BENIGN_SUBJECTS = {
            "Quarterly account statement is ready",
            "Your order has been dispatched",
            "Security notice: review your recent sign-in",
            "Billing information confirmation"
    };
    private static final String[] V2_BENIGN_SENDERS = {
            "ops@acme-energy.test", "finance@northwind-grid.test", "hr@globex-power.test",
            "legal@contoso-util.test", "it@fabrikam-sys.test", "sales@initech-corp.test",
            "audit@umbrella-fin.test", "support@soylent-log.test", "admin@hooli-infra.test",
            "billing@piedpiper-ops.test"
    };

    public SyntheticEmailGeneratorV2(long seed) {
        this.seed = seed;
        this.random = new Random(seed);
    }

    public int generate(Path benignDir, Path phishingDir, int benignCount, int phishingCount)
            throws IOException {
        Files.createDirectories(benignDir);
        Files.createDirectories(phishingDir);
        int v2Benign = Math.min(50, benignCount);
        int v2Phishing = Math.min(50, phishingCount);
        int baseBenign = Math.max(0, benignCount - v2Benign);
        int basePhishing = Math.max(0, phishingCount - v2Phishing);

        SyntheticEmailGenerator legacy = new SyntheticEmailGenerator(seed);
        legacy.generate(benignDir, phishingDir, baseBenign, basePhishing);

        for (int i = 0; i < v2Benign; i++) {
            Files.writeString(benignDir.resolve(String.format(Locale.ROOT, "benign_v2_%04d.eml", i)),
                    buildV2Benign(i), StandardCharsets.UTF_8);
        }
        for (int i = 0; i < v2Phishing; i++) {
            Files.writeString(phishingDir.resolve(String.format(Locale.ROOT, "phishing_v2_%04d.eml", i)),
                    buildV2Phishing(i), StandardCharsets.UTF_8);
        }
        return benignCount + 5 + phishingCount;
    }

    private String buildV2Benign(int index) {
        String sender = V2_BENIGN_SENDERS[index % V2_BENIGN_SENDERS.length];
        String subject = V2_BENIGN_SUBJECTS[index % V2_BENIGN_SUBJECTS.length];
        String body = "Dear customer,\n\nYour account statement and billing information are ready. "
                + "Please sign in through the official portal if you want to review them. "
                + "No immediate action is required.\n\nThank you. [ref " + ref(index) + "]";
        String url = "https://www." + domainOf(sender) + "/account/statement";
        return message(index, "v2-benign", sender, "employee" + (index % 30) + "@" + domainOf(sender),
                subject, body + "\n" + url, true, false, false, null);
    }

    private String buildV2Phishing(int index) {
        return switch (index % 5) {
            case 0 -> typosquatPhishing(index);
            case 1 -> punycodePhishing(index);
            case 2 -> gsbBlindspotPhishing(index);
            case 3 -> nlpOnlyPhishing(index);
            default -> attachmentPhishing(index);
        };
    }

    private String typosquatPhishing(int index) {
        String host = TYPOSQUAT_HOSTS[index % TYPOSQUAT_HOSTS.length];
        String subject = "Document available for review";
        String body = "Please review the document at the link below. [ref " + ref(index) + "]\n"
                + "https://" + host + "/document/" + token(index);
        return message(index, "v2-typosquat", "notice@" + host, "victim" + (index % 40) + "@example.com",
                subject, body, true, false, false, null);
    }

    private String punycodePhishing(int index) {
        String host = PUNYCODE_HOSTS[index % PUNYCODE_HOSTS.length];
        String subject = "Document available for review";
        String body = "Please review the document at the link below. [ref " + ref(index) + "]\n"
                + "https://" + host + "/document/" + token(index);
        return message(index, "v2-punycode", "notice@" + host, "victim" + (index % 40) + "@example.com",
                subject, body, true, false, false, null);
    }

    private String gsbBlindspotPhishing(int index) {
        String host = FREE_HOSTS[index % FREE_HOSTS.length];
        String path = "/document/review/" + token(index) + "/" + token(index + 7) + "/"
                + token(index + 13) + "/" + token(index + 19);
        String subject = "Document available for review";
        String body = "Please review the document at the link below. [ref " + ref(index) + "]\n"
                + "https://" + host + path;
        return message(index, "v2-gsb", "notice@" + host, "victim" + (index % 40) + "@example.com",
                subject, body, true, false, false, null);
    }

    private String nlpOnlyPhishing(int index) {
        String subject = "THÔNG BÁO: tài khoản của bạn sẽ bị khóa!";
        String body = "Kính gửi quý khách,\n\nTài khoản của bạn sẽ bị tạm ngưng. "
                + "Vui lòng xác minh tài khoản và xác nhận mật khẩu ngay lập tức! "
                + "Đây là cảnh báo an ninh về truy cập trái phép. [ref " + ref(index) + "]";
        return message(index, "v2-nlp", "notice@example.com", "victim" + (index % 40) + "@example.com",
                subject, body, true, false, false, null);
    }

    private String attachmentPhishing(int index) {
        String subject = "Invoice enclosed";
        String body = "Dear Customer,\n\nPlease find the invoice enclosed and confirm your billing "
                + "information.\n\nThank you. [ref " + ref(index) + "]";
        byte[] payload = index % 2 == 0 ? pePayload(index) : pdfPayload(index);
        String fileName = index % 2 == 0 ? "invoice.pdf.exe" : "statement.pdf";
        return message(index, "v2-attachment", "billing@example.com",
                "victim" + (index % 40) + "@example.com", subject, body,
                false, false, true, new Attachment(fileName, payload));
    }

    private String message(int index, String family, String from, String to, String subject, String body,
                           boolean authPass, boolean html, boolean withLink, Attachment attachment) {
        String domain = domainOf(from);
        String messageId = "<" + family + "-" + index + "-" + UUID.randomUUID() + "@" + domain + ">";
        StringBuilder sb = new StringBuilder();
        sb.append("From: ").append(from).append("\r\n");
        sb.append("To: ").append(to).append("\r\n");
        sb.append("Subject: ").append(subject).append("\r\n");
        sb.append("Date: Tue, 25 Mar 2025 10:0").append(index % 10).append(":00 +0000\r\n");
        sb.append("Message-ID: ").append(messageId).append("\r\n");
        for (int i = 0; i < 3 + (index % 3); i++) {
            sb.append("Received: from relay").append(i).append(" (relay").append(i)
                    .append(".example.net [192.0.2.").append(100 + i).append("]) by mx")
                    .append(i).append(".example.com; Tue, 25 Mar 2025 10:00:00 +0000\r\n");
        }
        if (authPass) {
            sb.append("Return-Path: <").append(from).append(">\r\n");
            sb.append("Reply-To: ").append(from).append("\r\n");
            sb.append("Authentication-Results: mx.example.com; spf=pass smtp.mailfrom=").append(domain)
                    .append("; dkim=pass header.d=").append(domain)
                    .append("; dmarc=pass header.from=").append(domain).append("\r\n");
            sb.append("Received-SPF: pass (mx.example.com: domain of ").append(from)
                    .append(" designates 192.0.2.10 as permitted sender)\r\n");
            sb.append("DKIM-Signature: v=1; a=rsa-sha256; d=").append(domain)
                    .append("; s=sel; h=from:to:subject;\r\n");
        } else {
            sb.append("Return-Path: <bounce@mail-").append(Integer.toHexString(domain.hashCode()))
                    .append(".top>\r\n");
            sb.append("Reply-To: recovery").append(index % 10).append("@gmail.com\r\n");
            sb.append("Authentication-Results: mx.example.com; spf=fail smtp.mailfrom=mail-")
                    .append(Integer.toHexString(domain.hashCode()))
                    .append(".top; dkim=fail header.d=").append(domain)
                    .append("; dmarc=fail header.from=").append(domain).append("\r\n");
            sb.append("Received-SPF: fail (mx.example.com: domain of ").append(from)
                    .append(" does not designate 203.0.113.10 as permitted sender)\r\n");
            sb.append("DKIM-Signature: v=1; a=rsa-sha256; d=").append(domain)
                    .append("; s=default; h=from:to:subject;\r\n");
        }
        sb.append("MIME-Version: 1.0\r\n");
        String boundary = "v2-" + index + "-" + Integer.toHexString(random.nextInt());
        if (attachment != null) {
            sb.append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append("\"\r\n\r\n");
            textPart(sb, boundary, body);
            if (html) {
                htmlPart(sb, boundary, html(body, withLink));
            }
            sb.append("--").append(boundary).append("\r\n");
            sb.append("Content-Type: application/octet-stream; name=\"").append(attachment.name).append("\"\r\n");
            sb.append("Content-Transfer-Encoding: base64\r\n");
            sb.append("Content-Disposition: attachment; filename=\"").append(attachment.name).append("\"\r\n\r\n");
            sb.append(Base64.getEncoder().encodeToString(attachment.payload)).append("\r\n");
            sb.append("--").append(boundary).append("--\r\n");
        } else if (html) {
            sb.append("Content-Type: multipart/alternative; boundary=\"").append(boundary).append("\"\r\n\r\n");
            textPart(sb, boundary, body);
            htmlPart(sb, boundary, html(body, withLink));
            sb.append("--").append(boundary).append("--\r\n");
        } else {
            sb.append("Content-Type: text/plain; charset=\"UTF-8\"\r\n\r\n").append(body).append("\r\n");
        }
        return sb.toString();
    }

    private static void textPart(StringBuilder sb, String boundary, String body) {
        sb.append("--").append(boundary).append("\r\n");
        sb.append("Content-Type: text/plain; charset=\"UTF-8\"\r\n\r\n").append(body).append("\r\n");
    }

    private static void htmlPart(StringBuilder sb, String boundary, String html) {
        sb.append("--").append(boundary).append("\r\n");
        sb.append("Content-Type: text/html; charset=\"UTF-8\"\r\n\r\n").append(html).append("\r\n");
    }

    private static String html(String body, boolean withLink) {
        String escaped = body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\n", "<br/>");
        String link = withLink ? "<p><a href=\"https://paypa1.top/login\">https://www.paypal.com/signin</a></p>" : "";
        return "<html><body>" + escaped + link
                + "<form action=\"https://paypa1.top/login\"><input type=\"password\" style=\"display:none\"/></form>"
                + "<script>eval(atob('QUJDRA=='))</script></body></html>";
    }

    private static String domainOf(String address) {
        int at = address.indexOf('@');
        return at >= 0 ? address.substring(at + 1) : "example.com";
    }

    private static String token(int index) {
        return Long.toHexString((index * 2654435761L) & 0xFFFFFFFL);
    }

    private static String ref(int index) {
        return "V2-" + Long.toHexString((index * 40503L + 17L) & 0xFFFFFFL);
    }

    private static byte[] pePayload(int index) {
        byte[] data = new byte[640];
        data[0] = 'M';
        data[1] = 'Z';
        data[2] = (byte) 0x90;
        Random r = new Random(index * 7919L);
        for (int i = 3; i < data.length; i++) {
            data[i] = (byte) r.nextInt(256);
        }
        return data;
    }

    private static byte[] pdfPayload(int index) {
        byte[] header = "%PDF-1.4\n1 0 obj<</Type/Catalog>>endobj\n".getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[384];
        System.arraycopy(header, 0, data, 0, header.length);
        Random r = new Random(index * 104729L);
        for (int i = header.length; i < data.length; i++) {
            data[i] = (byte) r.nextInt(256);
        }
        return data;
    }

    private static final class Attachment {
        private final String name;
        private final byte[] payload;

        private Attachment(String name, byte[] payload) {
            this.name = name;
            this.payload = payload;
        }
    }
}
