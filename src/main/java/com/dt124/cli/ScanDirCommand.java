package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.extractor.EmailFeatureExtractor;
import com.dt124.extractor.ExtractionResult;
import com.dt124.extractor.SafeIndicatorRuleEngine;
import com.dt124.ml.FeatureSchema;
import com.dt124.ml.HybridScoringClassifier;
import com.dt124.ml.ModelBundle;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.parser.OfflineEmlParser;
import com.dt124.util.PiiAnonymizer;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import weka.classifiers.Classifier;
import weka.core.Instance;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * scan-dir --input <folder> --out <summary.csv> [--anonymize] [--model path]
 */
public final class ScanDirCommand {

    public int run(Path root, AppConfig config, CliArgs args) throws Exception {
        String input = args.get("input", null);
        if (input == null || input.isBlank()) {
            System.err.println("[scan-dir] --input <folder> is required");
            return 2;
        }
        Path dir = Path.of(input);
        if (!Files.isDirectory(dir)) {
            System.err.println("[scan-dir] input directory not found: " + dir);
            return 3;
        }
        Path out = Path.of(args.get("out", "artifacts/final_report/scan_dir_summary.csv"));
        CliSupport support = new CliSupport(root, config);
        ModelBundle bundle;
        try {
            bundle = support.loadScanModel(args.get("model", null));
        } catch (IOException e) {
            System.err.println("[scan-dir] " + e.getMessage());
            return 4;
        }
        SafeIndicatorRuleEngine rules = support.rules();
        OfflineEmlParser parser = new OfflineEmlParser();
        EmailFeatureExtractor extractor = new EmailFeatureExtractor(rules, "scan-dir",
                EmailFeatureRecord.LABEL_BENIGN);
        ExplainService explain = new ExplainService();
        Classifier classifier = bundle.getClassifier();
        boolean anonymize = args.has("anonymize");

        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".eml") || name.endsWith(".txt") || name.endsWith(".mail");
                    })
                    .sorted()
                    .forEach(files::add);
        }
        Files.createDirectories(out.getParent());
        long start = System.nanoTime();
        int phishing = 0;
        int benign = 0;
        try (BufferedWriter writer = Files.newBufferedWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("file", "prediction", "p_rf", "s_rule", "hybrid", "hard_override",
                             "top_indicators", "url_count", "spf_risk", "typosquat", "nlp_urgency",
                             "elapsed_ms").build())) {
            for (Path file : files) {
                long fileStart = System.nanoTime();
                var parsed = parser.parseFile(file);
                ExtractionResult extraction = extractor.extract(parsed);
                Instance instance = CliSupport.instanceFor(bundle, extraction.getFeatureRecord());
                HybridScoringClassifier.ScoreBreakdown breakdown = null;
                double pRf;
                double sRule;
                double hybrid;
                if (classifier instanceof HybridScoringClassifier hybridClassifier) {
                    breakdown = hybridClassifier.classify(instance);
                    pRf = breakdown.getForestProbability();
                    sRule = breakdown.getRuleProbability();
                    hybrid = breakdown.getHybridScore();
                } else {
                    int positive = instance.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
                    double[] distribution = classifier.distributionForInstance(instance);
                    pRf = positive >= 0 && positive < distribution.length ? distribution[positive] : 0.0d;
                    sRule = 0.0d;
                    hybrid = pRf;
                }
                String prediction = CliSupport.scanLabel(hybrid);
                if ("PHISHING".equals(prediction)) {
                    phishing++;
                } else {
                    benign++;
                }
                List<ScanIndicator> indicators = explain.explain(extraction, breakdown);
                String top = indicators.stream().limit(4)
                        .map(i -> i.getCategory() + ":" + i.getMessage())
                        .reduce((a, b) -> a + " | " + b).orElse("");
                String display = anonymize
                        ? "anon-source-" + PiiAnonymizer.hash(file.toString()) : file.toString();
                long fileElapsed = (System.nanoTime() - fileStart) / 1_000_000L;
                printer.printRecord(display, prediction, round(pRf), round(sRule), round(hybrid),
                        breakdown != null && breakdown.isHardOverride(),
                        top, extraction.getFeatureRecord().get("url_count"),
                        extraction.getFeatureRecord().get("spf_risk"),
                        extraction.getFeatureRecord().get("url_brand_typosquat"),
                        extraction.getFeatureRecord().get("nlp_urgency_score"), fileElapsed);
            }
        }
        long elapsed = (System.nanoTime() - start) / 1_000_000L;
        System.out.printf(Locale.ROOT,
                "[scan-dir] files=%d phishing=%d benign=%d threshold=%.2f elapsed=%d ms throughput=%.2f emails/sec%n",
                files.size(), phishing, benign, CliSupport.SCAN_THRESHOLD, elapsed,
                elapsed == 0 ? 0.0d : files.size() * 1000.0d / elapsed);
        System.out.println("[scan-dir] wrote " + out);
        return 0;
    }

    private static double round(double value) {
        return Math.round(value * 10000.0d) / 10000.0d;
    }
}
