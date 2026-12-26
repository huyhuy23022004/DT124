package com.dt124.report;

import com.dt124.config.AppConfig;
import com.dt124.dataset.LoadStatistics;
import com.dt124.util.HashUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** Writes aggregate parser and deduplication counters for one benchmark track. */
public final class ParserCoverageReport {
    public static final String FILE_NAME = "parser_coverage.json";
    private static final String BUILD_PROPERTIES =
            "/META-INF/maven/com.dt124/dt124-offline-phishing-email-analysis/pom.properties";

    private ParserCoverageReport() {
    }

    public static void write(Path outDir, String runId, String mode, LoadStatistics stats,
                             AppConfig config) throws IOException {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("runId", runId);
        report.put("mode", mode);
        report.put("totalFiles", stats.getTotalFiles());
        report.put("parsedOk", stats.getParsedOk());
        report.put("failed", stats.getFailed());
        report.put("recordsBeforeDedup", stats.getRecordsBeforeDedup());
        report.put("duplicatesRemoved", stats.getDuplicatesRemoved());
        report.put("recordsAfterDedup", stats.getRecordsAfterDedup());
        report.put("coveragePct", stats.getTotalFiles() == 0 ? null : stats.getCoveragePercent());
        if (stats.getTotalFiles() == 0) {
            report.put("coverageNote", "No input files were counted before deduplication.");
        }
        report.put("configSource", config.source());
        report.put("configSha256", config.sourceSha256());
        report.put("projectVersion", projectVersion());
        report.put("jarSha256", jarSha256());

        Files.createDirectories(outDir);
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)
                .writeValue(outDir.resolve(FILE_NAME).toFile(), report);
    }

    private static String projectVersion() {
        try (InputStream in = ParserCoverageReport.class.getResourceAsStream(BUILD_PROPERTIES)) {
            if (in != null) {
                Properties properties = new Properties();
                properties.load(in);
                return properties.getProperty("version");
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Build metadata is optional when running from classes.
        }
        return null;
    }

    private static String jarSha256() {
        var source = ParserCoverageReport.class.getProtectionDomain().getCodeSource();
        if (source != null && "file".equals(source.getLocation().getProtocol())) {
            try {
                Path location = Path.of(source.getLocation().toURI());
                if (Files.isRegularFile(location) && location.getFileName().toString().endsWith(".jar")) {
                    return HashUtil.sha256Hex(location);
                }
            } catch (IOException | URISyntaxException | IllegalArgumentException ignored) {
                // Keep missing or unreadable build provenance unknown.
            }
        }
        return null;
    }
}
