package com.dt124.report;

import com.dt124.cli.CliSupport;
import com.dt124.config.AppConfig;
import com.dt124.dataset.LoadStatistics;
import com.dt124.util.HashUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParserCoverageReportTest {
    @Test
    void failedParseCanStillCountAsARecordBeforeDedup(@TempDir Path dir) throws Exception {
        Path config = Files.writeString(dir.resolve("test-config.json"), "{\"folds\":5}");
        LoadStatistics stats = new LoadStatistics();
        for (int i = 0; i < 4; i++) {
            stats.registerFile("fixture");
        }
        for (int i = 0; i < 3; i++) {
            stats.registerParsed("fixture");
        }
        stats.registerFailed();
        // All four inputs produced records, including the failed parse. Two were duplicates.
        stats.recordDeduplication(4, 2, 2);

        ParserCoverageReport.write(dir, "fixture-run", "synthetic", stats, AppConfig.load(config));
        JsonNode report = readReport(dir);
        assertEquals("fixture-run", report.get("runId").asText());
        assertEquals("synthetic", report.get("mode").asText());
        assertCounts(report, 4, 3, 1, 4, 2, 2);
        assertEquals(75.0d, report.get("coveragePct").asDouble());
        assertEquals("JSON config file", report.get("configSource").asText());
        assertEquals(HashUtil.sha256Hex(config), report.get("configSha256").asText());
        assertTrue(!report.toString().contains("test-config.json"));
    }

    @Test
    void serializesEmptyCoverageAsNull(@TempDir Path dir) throws Exception {
        ParserCoverageReport.write(dir, "empty-run", "real", new LoadStatistics(), new AppConfig());
        JsonNode report = readReport(dir);
        assertCounts(report, 0, 0, 0, 0, 0, 0);
        assertTrue(report.get("coveragePct").isNull());
        assertTrue(report.get("coverageNote").asText().contains("No input files"));
        assertTrue(report.get("configSha256").isNull());
    }

    @Test
    void loaderReportsCountsAroundDeduplication(@TempDir Path dir) throws Exception {
        Path benign = Files.createDirectory(dir.resolve("benign"));
        Path phishing = Files.createDirectory(dir.resolve("phishing"));
        String message = "Subject: A fixture\r\nMessage-ID: <fixture@example.test>\r\n\r\nPlain body.";
        Files.writeString(benign.resolve("first.eml"), message);
        Files.writeString(benign.resolve("copy.eml"), message);
        LoadStatistics stats = new LoadStatistics();
        AppConfig config = new AppConfig();
        var results = new CliSupport(dir, config).loadDirectories(benign, phishing, "fixture", stats);
        assertEquals(1, results.size());
        ParserCoverageReport.write(dir.resolve("reports"), "loader-run", "synthetic", stats, config);
        JsonNode report = readReport(dir.resolve("reports"));
        assertCounts(report, 2, 2, 0, 2, 1, 1);
        assertEquals(100.0d, report.get("coveragePct").asDouble());
    }

    private static JsonNode readReport(Path dir) throws Exception {
        return new ObjectMapper().readTree(dir.resolve(ParserCoverageReport.FILE_NAME).toFile());
    }

    private static void assertCounts(JsonNode report, int files, int parsed, int failed,
                                     int before, int removed, int after) {
        for (String field : new String[]{"totalFiles", "parsedOk", "failed", "recordsBeforeDedup",
                "duplicatesRemoved", "recordsAfterDedup"}) {
            assertTrue(report.get(field).isIntegralNumber(), field);
        }
        assertEquals(files, report.get("totalFiles").asInt());
        assertEquals(parsed, report.get("parsedOk").asInt());
        assertEquals(failed, report.get("failed").asInt());
        assertEquals(before, report.get("recordsBeforeDedup").asInt());
        assertEquals(removed, report.get("duplicatesRemoved").asInt());
        assertEquals(after, report.get("recordsAfterDedup").asInt());
        assertEquals(report.get("totalFiles").asInt(),
                report.get("parsedOk").asInt() + report.get("failed").asInt());
        assertEquals(report.get("recordsAfterDedup").asInt(),
                report.get("recordsBeforeDedup").asInt() - report.get("duplicatesRemoved").asInt());
    }
}
