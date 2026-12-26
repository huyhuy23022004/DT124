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
import com.dt124.report.TableFormatter;
import com.dt124.util.PiiAnonymizer;
import weka.classifiers.Classifier;
import weka.core.Instance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * scan-file --input <file.eml> [--out report.json] [--anonymize] [--model path]
 */
public final class ScanFileCommand {

    public int run(Path root, AppConfig config, CliArgs args) throws Exception {
        String input = args.get("input", null);
        if (input == null || input.isBlank()) {
            System.err.println("[scan-file] --input <file.eml> is required");
            return 2;
        }
        Path file = Path.of(input);
        if (!Files.isRegularFile(file)) {
            System.err.println("[scan-file] input not found: " + file);
            return 3;
        }
        CliSupport support = new CliSupport(root, config);
        ModelBundle bundle;
        try {
            bundle = support.loadScanModel(args.get("model", null));
        } catch (IOException e) {
            System.err.println("[scan-file] " + e.getMessage());
            return 4;
        }
        SafeIndicatorRuleEngine rules = support.rules();
        OfflineEmlParser parser = new OfflineEmlParser();
        EmailFeatureExtractor extractor = new EmailFeatureExtractor(rules, "scan-file",
                EmailFeatureRecord.LABEL_BENIGN);
        long start = System.nanoTime();
        var parsed = parser.parseFile(file);
        ExtractionResult extraction = extractor.extract(parsed);
        Instance instance = CliSupport.instanceFor(bundle, extraction.getFeatureRecord());
        Classifier classifier = bundle.getClassifier();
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
        String classification = CliSupport.scanLabel(hybrid);
        List<ScanIndicator> indicators = new ExplainService().explain(extraction, breakdown);
        long elapsed = (System.nanoTime() - start) / 1_000_000L;

        System.out.println();
        System.out.println("=== DT124 scan-file ===");
        System.out.println("File          : " + (args.has("anonymize")
                ? "anon-source-" + PiiAnonymizer.hash(file.toString()) : file));
        System.out.println("Model         : " + bundle.getName() + " (" + bundle.getFeatureCount() + " features)");
        System.out.println("Classification: " + classification);
        System.out.printf(Locale.ROOT, "Threshold     : %.2f%n", CliSupport.SCAN_THRESHOLD);
        System.out.printf(Locale.ROOT, "P_RF          : %.4f%n", pRf);
        System.out.printf(Locale.ROOT, "S_Rule        : %.4f%n", sRule);
        System.out.printf(Locale.ROOT, "Hybrid Score  : %.4f%n", hybrid);
        System.out.println("Hard override : " + (breakdown != null && breakdown.isHardOverride()
                ? breakdown.getOverrideReason() : "no"));
        System.out.printf(Locale.ROOT, "Elapsed       : %d ms%n", elapsed);
        List<String[]> rows = new ArrayList<>();
        for (ScanIndicator indicator : indicators) {
            rows.add(new String[]{indicator.getSeverity(), indicator.getCategory(),
                    indicator.getMessage(), String.format(Locale.ROOT, "%.3f", indicator.getValue())});
        }
        if (!rows.isEmpty()) {
            System.out.print(TableFormatter.table(new String[]{"Severity", "Category", "Indicator", "Value"}, rows));
        }

        if (args.has("out")) {
            Path out = Path.of(args.get("out", ""));
            support.writeJson(out, report(file, bundle, classification, pRf, sRule, hybrid, breakdown,
                    indicators, extraction, elapsed, args.has("anonymize")));
            System.out.println("[scan-file] wrote " + out);
        }
        return parsed.isParsedOk() ? 0 : 4;
    }

    private static Map<String, Object> report(Path file, ModelBundle bundle, String classification,
                                              double pRf, double sRule, double hybrid,
                                              HybridScoringClassifier.ScoreBreakdown breakdown,
                                              List<ScanIndicator> indicators, ExtractionResult extraction,
                                              long elapsed, boolean anonymize) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("file", anonymize ? "anon-source-" + PiiAnonymizer.hash(file.toString()) : file.toString());
        root.put("classification", classification);
        root.put("p_rf", pRf);
        root.put("s_rule", sRule);
        root.put("hybrid_score", hybrid);
        root.put("threshold", CliSupport.SCAN_THRESHOLD);
        root.put("hard_override", breakdown != null && breakdown.isHardOverride());
        root.put("override_reason", breakdown == null ? "" : breakdown.getOverrideReason());
        root.put("elapsed_ms", elapsed);
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("name", bundle.getName());
        model.put("features", bundle.getFeatureCount());
        model.put("alpha", bundle.getAlpha());
        model.put("source", bundle.getSource());
        model.put("trainedAt", bundle.getTrainedAt());
        root.put("model", model);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ScanIndicator indicator : indicators) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("category", indicator.getCategory());
            item.put("message", indicator.getMessage());
            item.put("value", indicator.getValue());
            item.put("severity", indicator.getSeverity());
            items.add(item);
        }
        root.put("indicators", items);
        root.put("features", new LinkedHashMap<>(extraction.getFeatureRecord().getFeatures()));
        if (extraction.getNlpAnalysis() != null) {
            Map<String, Object> nlp = new LinkedHashMap<>();
            nlp.put("urgency", extraction.getNlpAnalysis().getUrgencyScore());
            nlp.put("threat", extraction.getNlpAnalysis().getThreatScore());
            nlp.put("credential", extraction.getNlpAnalysis().getCredentialRequestScore());
            nlp.put("generic_greeting", extraction.getNlpAnalysis().isGenericGreeting());
            nlp.put("uppercase_ratio", extraction.getNlpAnalysis().getUppercaseRatio());
            nlp.put("exclamation_density", extraction.getNlpAnalysis().getExclamationDensity());
            nlp.put("html_text_ratio", extraction.getNlpAnalysis().getHtmlTextRatio());
            root.put("nlp", nlp);
        }
        return root;
    }
}
