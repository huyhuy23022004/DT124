package com.dt124.report;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the persisted benchmark tables for the fast {@code replot} path.
 */
public final class ChartDataLoader {

    public ChartData load(Path dir) throws IOException {
        ChartData data = new ChartData();
        Map<String, ChartData.ModelRow> rows = new LinkedHashMap<>();
        for (Map<String, String> row : read(dir.resolve("model_comparison.csv"))) {
            ChartData.ModelRow model = rows.computeIfAbsent(row.get("model"), key -> new ChartData.ModelRow());
            model.model = row.get("model");
            model.features = integer(row.get("features"));
            model.precision = number(row.get("precision_mean"));
            model.recall = number(row.get("recall_mean"));
            model.f1 = number(row.get("f1_mean"));
            model.rocAuc = number(row.get("roc_auc_mean"));
            model.prAuc = number(row.get("pr_auc_mean"));
            model.fpr = number(row.get("fpr_mean"));
            model.specificity = number(row.get("specificity_mean"));
            model.mcc = number(row.get("mcc_mean"));
            model.groupHoldoutF1 = number(row.get("group_holdout_f1"));
        }
        for (Map<String, String> row : read(dir.resolve("group_holdout.csv"))) {
            ChartData.ModelRow model = rows.computeIfAbsent(row.get("model"), key -> new ChartData.ModelRow());
            model.model = row.get("model");
            model.features = integer(row.get("features"));
            model.precision = number(row.get("precision"));
            model.recall = number(row.get("recall"));
            model.f1 = number(row.get("f1"));
            model.rocAuc = number(row.get("roc_auc"));
            model.prAuc = number(row.get("pr_auc"));
            model.fpr = number(row.get("fpr"));
            model.specificity = number(row.get("specificity"));
            model.mcc = number(row.get("mcc"));
            model.tp = integer(row.get("tp"));
            model.tn = integer(row.get("tn"));
            model.fp = integer(row.get("fp"));
            model.fn = integer(row.get("fn"));
            model.lockedThreshold = number(row.get("locked_threshold"));
            model.ece = number(row.get("ece"));
            model.brier = number(row.get("brier"));
            model.trainCount = integer(row.get("train_count"));
            model.valCount = integer(row.get("val_count"));
            model.testCount = integer(row.get("test_count"));
            model.groupHoldoutF1 = model.f1;
        }
        for (Map<String, String> row : read(dir.resolve("calibration_metrics.csv"))) {
            ChartData.ModelRow model = rows.computeIfAbsent(row.get("model"), key -> new ChartData.ModelRow());
            model.model = row.get("model");
            model.lockedThreshold = number(row.get("locked_threshold"));
            model.ece = number(row.get("ece_10bin"));
            model.brier = number(row.get("brier"));
            model.trainCount = integer(row.get("train_count"));
            model.valCount = integer(row.get("val_count"));
            model.testCount = integer(row.get("test_count"));
        }
        data.models.addAll(rows.values());

        for (Map<String, String> row : read(dir.resolve("alpha_sensitivity.csv"))) {
            ChartData.AlphaRow alpha = new ChartData.AlphaRow();
            alpha.alpha = number(row.get("alpha"));
            alpha.innerF1 = number(row.get("f1_mean"));
            alpha.groupF1 = number(row.get("group_holdout_f1"));
            data.alphaRows.add(alpha);
        }
        for (Map<String, String> row : read(dir.resolve("ablation_study.csv"))) {
            ChartData.AblationRow ablation = new ChartData.AblationRow();
            ablation.name = row.get("model");
            ablation.features = integer(row.get("features"));
            ablation.f1 = number(row.get("f1_mean"));
            ablation.recall = number(row.get("recall_mean"));
            ablation.mcc = number(row.get("mcc_mean"));
            data.ablationRows.add(ablation);
        }
        for (Map<String, String> row : read(dir.resolve("holdout_predictions.csv"))) {
            ChartData.PredictionRow prediction = new ChartData.PredictionRow();
            prediction.model = row.get("model");
            prediction.actual = integer(row.get("actual"));
            prediction.pPhishing = number(row.get("p_phishing"));
            prediction.threshold = number(row.get("locked_threshold"));
            data.predictions.add(prediction);
        }
        for (Map<String, String> row : read(dir.resolve("feature_importance.csv"))) {
            ChartData.FeatureRow feature = new ChartData.FeatureRow();
            feature.model = row.get("model");
            feature.feature = row.get("feature");
            feature.importance = number(row.get("permutation_importance"));
            data.featureRows.add(feature);
        }
        for (Map<String, String> row : read(dir.resolve("eda_summary.csv"))) {
            String section = row.get("section");
            String label = row.get("label");
            int benign = integer(row.get("benign"));
            int phishing = integer(row.get("phishing"));
            if ("split".equals(section)) {
                if ("train".equals(label)) {
                    data.eda.trainBenign = benign;
                    data.eda.trainPhishing = phishing;
                } else if ("validation".equals(label)) {
                    data.eda.valBenign = benign;
                    data.eda.valPhishing = phishing;
                } else if ("test".equals(label)) {
                    data.eda.testBenign = benign;
                    data.eda.testPhishing = phishing;
                }
            } else if ("indicator".equals(section)) {
                double benignPercent = number(row.get("benign"));
                double phishingPercent = number(row.get("phishing"));
                switch (label) {
                    case "url_present" -> {
                        data.eda.urlBenign = benignPercent;
                        data.eda.urlPhishing = phishingPercent;
                    }
                    case "spf_risk_positive" -> {
                        data.eda.spfBenign = benignPercent;
                        data.eda.spfPhishing = phishingPercent;
                    }
                    case "nlp_urgency_positive" -> {
                        data.eda.urgencyBenign = benignPercent;
                        data.eda.urgencyPhishing = phishingPercent;
                    }
                    case "nlp_credential_positive" -> {
                        data.eda.credentialBenign = benignPercent;
                        data.eda.credentialPhishing = phishingPercent;
                    }
                    default -> {
                    }
                }
            }
        }
        return data;
    }

    private static List<Map<String, String>> read(Path path) throws IOException {
        List<Map<String, String>> rows = new ArrayList<>();
        if (!Files.isRegularFile(path)) {
            return rows;
        }
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
        try (CSVParser parser = CSVParser.parse(path, StandardCharsets.UTF_8, format)) {
            for (CSVRecord record : parser) {
                Map<String, String> row = new LinkedHashMap<>();
                for (String name : parser.getHeaderNames()) {
                    row.put(name, record.isMapped(name) ? record.get(name) : "");
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private static double number(String value) {
        if (value == null || value.isBlank()) {
            return 0.0d;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0.0d;
        }
    }

    private static int integer(String value) {
        return (int) Math.round(number(value));
    }
}