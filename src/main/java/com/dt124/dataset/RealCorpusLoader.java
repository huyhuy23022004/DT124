package com.dt124.dataset;

import com.dt124.extractor.EmailFeatureExtractor;
import com.dt124.extractor.ExtractionResult;
import com.dt124.extractor.SafeIndicatorRuleEngine;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.parser.OfflineEmlParser;
import com.dt124.util.SafeIoUtil;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Streams real corpora without extracting malicious attachments or messages to disk.
 *
 * <p>Enron is a maildir archive (extension-less files under {@code maildir/}); Phishing Pot is a
 * zip whose messages live under a path containing {@code /email/} and ending in {@code .eml}.
 * Every message is read into a bounded byte array (5 MB) and parsed from memory.</p>
 */
public final class RealCorpusLoader {

    private final OfflineEmlParser parser;
    private final SafeIndicatorRuleEngine rules;

    public RealCorpusLoader(OfflineEmlParser parser, SafeIndicatorRuleEngine rules) {
        this.parser = parser;
        this.rules = rules;
    }

    public List<ExtractionResult> loadEnronTarGz(Path archive, int maxFiles, LoadStatistics stats)
            throws IOException {
        if (archive == null || !Files.isRegularFile(archive)) {
            throw new IOException("Enron archive not found: " + archive);
        }
        List<ExtractionResult> results = new ArrayList<>();
        EmailFeatureExtractor extractor = new EmailFeatureExtractor(rules, "enron", EmailFeatureRecord.LABEL_BENIGN);
        try (InputStream file = Files.newInputStream(archive);
             InputStream buffered = new BufferedInputStream(file);
             GzipCompressorInputStream gzip = new GzipCompressorInputStream(buffered);
             TarArchiveInputStream tar = new TarArchiveInputStream(gzip)) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextTarEntry()) != null) {
                if (maxFiles > 0 && results.size() >= maxFiles) {
                    break;
                }
                String name = entry.getName().replace('\\', '/');
                if (entry.isDirectory() || !name.startsWith("maildir/") || name.endsWith("/")) {
                    continue;
                }
                if (name.contains("__MACOSX") || name.contains("/.")) {
                    continue;
                }
                byte[] bytes = SafeIoUtil.readUpTo(tar, SafeIoUtil.MAX_ATTACHMENT_BYTES);
                addResult(bytes, name, extractor, "enron", stats, results);
            }
        }
        return results;
    }

    public List<ExtractionResult> loadPhishingZip(Path archive, int maxFiles, LoadStatistics stats)
            throws IOException {
        if (archive == null || !Files.isRegularFile(archive)) {
            throw new IOException("Phishing archive not found: " + archive);
        }
        List<ExtractionResult> results = new ArrayList<>();
        EmailFeatureExtractor extractor = new EmailFeatureExtractor(rules, "phishing-pot",
                EmailFeatureRecord.LABEL_PHISHING);
        try (InputStream file = Files.newInputStream(archive);
             InputStream buffered = new BufferedInputStream(file);
             ZipInputStream zip = new ZipInputStream(buffered)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (maxFiles > 0 && results.size() >= maxFiles) {
                    break;
                }
                String name = entry.getName().replace('\\', '/');
                String lower = name.toLowerCase(Locale.ROOT);
                if (entry.isDirectory() || !lower.endsWith(".eml") || !name.contains("/email/")) {
                    continue;
                }
                if (name.contains("__MACOSX")) {
                    continue;
                }
                byte[] bytes = SafeIoUtil.readUpTo(zip, SafeIoUtil.MAX_ATTACHMENT_BYTES);
                addResult(bytes, name, extractor, "phishing-pot", stats, results);
            }
        }
        return results;
    }

    public List<ExtractionResult> loadPhishingDir(Path directory, int maxFiles, LoadStatistics stats)
            throws IOException {
        if (directory == null || !Files.isDirectory(directory)) {
            return new ArrayList<>();
        }
        EmailFeatureExtractor extractor = new EmailFeatureExtractor(rules, "public-phishing",
                EmailFeatureRecord.LABEL_PHISHING);
        DatasetLoader loader = new DatasetLoader(parser, extractor);
        return loader.load(directory, "public-phishing", EmailFeatureRecord.LABEL_PHISHING,
                true, maxFiles, stats);
    }

    private void addResult(byte[] bytes, String name, EmailFeatureExtractor extractor, String corpus,
                           LoadStatistics stats, List<ExtractionResult> results) {
        if (stats != null) {
            stats.registerFile(corpus);
        }
        try {
            long processingStart = System.nanoTime();
            var parsed = parser.parseBytes(bytes, name);
            var result = extractor.extract(parsed);
            if (stats != null) {
                stats.registerProcessingTime(System.nanoTime() - processingStart);
            }
            result.getFeatureRecord().setSourcePath(name);
            result.getFeatureRecord().setSourceCorpus(corpus);
            results.add(result);
            if (stats != null) {
                if (parsed.isParsedOk()) {
                    stats.registerParsed(corpus);
                } else {
                    stats.registerFailed();
                }
            }
        } catch (Exception e) {
            if (stats != null) {
                stats.registerFailed();
            }
        }
    }
}
