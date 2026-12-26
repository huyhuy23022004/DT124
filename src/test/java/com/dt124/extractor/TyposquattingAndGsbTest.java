package com.dt124.extractor;

import com.dt124.model.ParsedEmail;
import com.dt124.parser.OfflineEmlParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TyposquattingAndGsbTest {

    private final OfflineEmlParser parser = new OfflineEmlParser();
    private final UrlDomainAnalyzer analyzer = new UrlDomainAnalyzer();

    @Test
    void levenshteinDistanceIsCorrect() {
        assertEquals(1, UrlDomainAnalyzer.levenshtein("paypa1", "paypal"));
        assertEquals(2, UrlDomainAnalyzer.levenshtein("rnicrosoft", "microsoft"));
        assertEquals(0, UrlDomainAnalyzer.levenshtein("apple", "apple"));
    }

    @Test
    void detectsBrandTyposquatting() {
        String eml = "From: a@b.com\nSubject: s\nContent-Type: text/plain\n\n"
                + "https://paypa1.com/login\n";
        UrlAnalysis analysis = analyzer.analyze(parser.parseBytes(
                eml.getBytes(StandardCharsets.UTF_8), "typo"));
        assertTrue(analysis.isBrandTyposquat());
        assertEquals(1, analysis.getBrandTyposquatDistance());
    }

    @Test
    void detectsPunycodeIdn() {
        String eml = "From: a@b.com\nSubject: s\nContent-Type: text/plain\n\n"
                + "https://xn--pypal-4ve.com/login\n";
        UrlAnalysis analysis = analyzer.analyze(parser.parseBytes(
                eml.getBytes(StandardCharsets.UTF_8), "idn"));
        assertTrue(analysis.isPunycodeIdn());
    }

    @Test
    void computesGsbSubdomainBlindspotRisk() {
        String eml = "From: a@b.com\nSubject: s\nContent-Type: text/plain\n\n"
                + "https://login.secure.apple-verify.web.app/document/review/abcdef/"
                + "abcdef/abcdef/abcdef\n";
        UrlAnalysis analysis = analyzer.analyze(parser.parseBytes(
                eml.getBytes(StandardCharsets.UTF_8), "gsb"));
        assertTrue(analysis.isFreeHostingAbuse());
        assertTrue(analysis.getMaxSubdomains() >= 2);
        assertTrue(analysis.getGsbSubdomainBlindspotRisk() >= 2);
    }
}
