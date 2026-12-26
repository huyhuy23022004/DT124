package com.dt124.extractor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafeIndicatorRuleEngineTest {

    private final SafeIndicatorRuleEngine engine = new SafeIndicatorRuleEngine();

    @Test
    void loadsDefaultRules() {
        assertTrue(engine.ruleNames().contains("eval_obfuscation"));
        assertTrue(engine.ruleNames().contains("hidden_login_form"));
        assertTrue(engine.ruleNames().size() >= 8);
    }

    @Test
    void detectsObfuscationAndBase64() {
        String text = "var x = eval(atob('QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg5')) ;";
        IndicatorAnalysis analysis = engine.scan(text);

        assertTrue(analysis.get("eval_obfuscation") > 0);
        assertTrue(analysis.getTotalHits() > 0);
    }

    @Test
    void detectsHiddenLoginForm() {
        String html = "<form action=\"http://evil.top\"><input type=\"password\" style=\"display:none\"></form>";
        IndicatorAnalysis analysis = engine.scan(html);

        assertTrue(analysis.get("hidden_login_form") > 0);
    }

    @Test
    void detectsCredentialHarvestLanguage() {
        IndicatorAnalysis analysis = engine.scan("Please verify your account immediately, unusual sign-in detected.");

        assertTrue(analysis.get("credential_harvest") > 0);
    }

    @Test
    void benignTextHasNoHits() {
        IndicatorAnalysis analysis = engine.scan("Hi, please review the attached schedule before Friday. Thanks.");

        assertEquals(0, analysis.getTotalHits());
    }

    @ParameterizedTest(name = "{0}, next line = {1}")
    @CsvSource({
            "all of them, false, 0", "all of them, true, 0",
            "any of them, false, 1", "any of them, true, 1",
            "2 of them, false, 0", "2 of them, true, 0"
    })
    void countsDistinctPatternsForBothLayouts(String condition, boolean nextLine,
                                              int singleHit, @TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("sample.yar"), rule("sample", condition, nextLine));
        assertHitMatrix(new SafeIndicatorRuleEngine(file), "sample",
                "ALPHA_SAMPLE", "BETA_SAMPLE", singleHit);
    }

    @ParameterizedTest(name = "fallback = {0}")
    @ValueSource(booleans = {false, true})
    void hiddenLoginRequiresBothSignals(boolean fallback, @TempDir Path dir) {
        Path file = fallback ? dir.resolve("missing.yar") : Path.of("rules/safe_indicators.yar");
        assertEquals(!fallback, Files.isRegularFile(file));
        assertHitMatrix(new SafeIndicatorRuleEngine(file), "hidden_login_form",
                "<input type=password>", "display:none", 0);
    }

    @Test
    void keepsConditionsWithinTheirOwnRules(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("chain.yar"),
                rule("both", "all of them", true) + rule("either", "any of them", true)
                        + rule("two", "2 of them", true));
        SafeIndicatorRuleEngine engine = new SafeIndicatorRuleEngine(file);
        assertAll(
                () -> assertHitMatrix(engine, "both", "ALPHA_SAMPLE", "BETA_SAMPLE", 0),
                () -> assertHitMatrix(engine, "either", "ALPHA_SAMPLE", "BETA_SAMPLE", 1),
                () -> assertHitMatrix(engine, "two", "ALPHA_SAMPLE", "BETA_SAMPLE", 0));
    }

    @Test
    void rejectsUnfinishedConditionBeforeNextRule(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("unfinished.yar"),
                rule("unfinished", "", true) + rule("next", "any of them", false));
        var error = assertThrows(IllegalArgumentException.class, () -> new SafeIndicatorRuleEngine(file));
        assertTrue(error.getMessage().contains("unfinished"));
    }

    private static String rule(String name, String condition, boolean nextLine) {
        return """
                rule %s {
                  strings:
                    $a = "ALPHA_SAMPLE"
                    $b = "BETA_SAMPLE"
                  condition:%s%s
                }
                """.formatted(name, nextLine ? "\n    // Condition follows\n    " : " ", condition);
    }

    private static void assertHitMatrix(SafeIndicatorRuleEngine engine, String rule,
                                        String a, String b, int singleHit) {
        assertAll(rule,
                () -> assertEquals(0, engine.scan("NO_MATCH").get(rule), "neither"),
                () -> assertEquals(singleHit, engine.scan(a).get(rule), "only A"),
                () -> assertEquals(singleHit, engine.scan(b).get(rule), "only B"),
                () -> assertEquals(2, engine.scan(a + " " + b).get(rule), "A and B"),
                () -> assertEquals(singleHit, engine.scan(a + " " + a).get(rule), "repeated A"));
    }
}
