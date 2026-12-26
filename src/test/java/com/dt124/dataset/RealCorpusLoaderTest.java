package com.dt124.dataset;

import com.dt124.extractor.EmailFeatureExtractor;
import com.dt124.extractor.ExtractionResult;
import com.dt124.extractor.SafeIndicatorRuleEngine;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.parser.OfflineEmlParser;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RealCorpusLoaderTest {

    private static final String EML = """
            From: sender@example.com
            To: victim@example.com
            Subject: test message
            Content-Type: text/plain; charset="UTF-8"

            hello world
            """;

    @Test
    void streamsEnronTarGzWithoutExtracting(@TempDir Path dir) throws Exception {
        Path archive = dir.resolve("enron.tar.gz");
        try (OutputStream file = Files.newOutputStream(archive);
             GzipCompressorOutputStream gzip = new GzipCompressorOutputStream(file);
             TarArchiveOutputStream tar = new TarArchiveOutputStream(gzip)) {
            byte[] bytes = EML.getBytes(StandardCharsets.UTF_8);
            TarArchiveEntry entry = new TarArchiveEntry("maildir/user/inbox/1.");
            entry.setSize(bytes.length);
            tar.putArchiveEntry(entry);
            tar.write(bytes);
            tar.closeArchiveEntry();
        }
        LoadStatistics stats = new LoadStatistics();
        RealCorpusLoader loader = new RealCorpusLoader(new OfflineEmlParser(), new SafeIndicatorRuleEngine());
        List<ExtractionResult> results = loader.loadEnronTarGz(archive, 10, stats);

        assertEquals(1, results.size());
        assertEquals(EmailFeatureRecord.LABEL_BENIGN, results.get(0).getFeatureRecord().getLabel());
        assertEquals(1, stats.getParsedOk());
        assertTrue(stats.getProcessingMillis() >= 0);
    }

    @Test
    void streamsPhishingPotZipAndLabelsPhishing(@TempDir Path dir) throws Exception {
        Path archive = dir.resolve("phishing.zip");
        try (OutputStream file = Files.newOutputStream(archive);
             ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry("phishing_pot-main/email/sample-1.eml"));
            zip.write(EML.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("phishing_pot-main/readme.txt"));
            zip.write("ignored".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        LoadStatistics stats = new LoadStatistics();
        RealCorpusLoader loader = new RealCorpusLoader(new OfflineEmlParser(), new SafeIndicatorRuleEngine());
        List<ExtractionResult> results = loader.loadPhishingZip(archive, 10, stats);

        assertEquals(1, results.size());
        assertEquals(EmailFeatureRecord.LABEL_PHISHING, results.get(0).getFeatureRecord().getLabel());
        assertEquals(1, stats.getParsedOk());
    }
}
