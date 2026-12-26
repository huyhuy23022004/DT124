package com.dt124.report;

import com.dt124.ml.AlphaResult;
import com.dt124.ml.ErrorCase;
import com.dt124.ml.ExperimentResult;
import com.dt124.ml.HoldoutEvaluation;
import com.dt124.ml.MetricAggregate;
import com.dt124.ml.Metrics;
import com.dt124.ml.ReplicationReport;
import com.dt124.ml.TestResult;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.util.CostMetrics;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Writes raw and aggregated experiment results to CSV using commons-csv.
 */
public final class CsvReportWriter {

    private static final String[] HEADERS = {
            "model", "features", "precision_mean", "precision_sd", "recall_mean", "recall_sd",
            "f1_mean", "f1_sd", "macro_f1_mean", "roc_auc_mean", "pr_auc_mean", "fpr_mean",
            "accuracy_mean", "specificity_mean", "mcc_mean", "mcc_sd", "f1_ci95", "group_holdout_f1"
    };

    public void writeModelComparison(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer,
                     CSVFormat.DEFAULT.builder().setHeader(HEADERS).build())) {
            for (ExperimentResult result : results) {
                printer.printRecord(
                        result.getModelName(),
                        result.getFeatureCount(),
                        round(result.getPrecision().getMean()), round(result.getPrecision().getSd()),
                        round(result.getRecall().getMean()), round(result.getRecall().getSd()),
                        round(result.getF1().getMean()), round(result.getF1().getSd()),
                        round(result.getMacroF1().getMean()),
                        round(result.getRocAuc().getMean()),
                        round(result.getPrAuc().getMean()),
                        round(result.getFpr().getMean()),
                        round(result.getAccuracy().getMean()),
                        round(result.getSpecificity().getMean()),
                        round(result.getMcc().getMean()),
                        round(result.getMcc().getSd()),
                        round(result.getF1().getCi95()),
                        result.getGroupHoldoutMetrics() == null ? ""
                                : round(result.getGroupHoldoutMetrics().getF1()));
            }
        }
    }

    public void writeGroupHoldout(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "features", "precision", "recall", "f1", "macro_f1",
                             "roc_auc", "pr_auc", "fpr", "accuracy", "specificity", "mcc",
                             "tp", "tn", "fp", "fn", "locked_threshold", "ece", "brier",
                             "train_count", "val_count", "test_count").build())) {
            for (ExperimentResult result : results) {
                HoldoutEvaluation evaluation = result.getHoldoutEvaluation();
                Metrics metric = evaluation == null ? result.getGroupHoldoutMetrics() : evaluation.getLockedMetrics();
                if (metric == null) {
                    continue;
                }
                printer.printRecord(result.getModelName(), result.getFeatureCount(),
                        round(metric.getPrecision()), round(metric.getRecall()),
                        round(metric.getF1()), round(metric.getMacroF1()),
                        round(metric.getRocAuc()), round(metric.getPrAuc()),
                        round(metric.getFpr()), round(metric.getAccuracy()),
                        round(metric.getSpecificity()), round(metric.getMcc()),
                        Math.round(metric.getTruePositives()), Math.round(metric.getTrueNegatives()),
                        Math.round(metric.getFalsePositives()), Math.round(metric.getFalseNegatives()),
                        evaluation == null ? "" : round(evaluation.getLockedThreshold()),
                        evaluation == null ? "" : round(evaluation.getCalibration().getEce()),
                        evaluation == null ? "" : round(evaluation.getCalibration().getBrier()),
                        evaluation == null ? "" : evaluation.getFitIndices().size(),
                        evaluation == null ? "" : evaluation.getValidationIndices().size(),
                        evaluation == null ? "" : evaluation.getTestIndices().size());
            }
        }
    }

    public void writeHoldoutPredictions(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "actual", "p_phishing", "locked_threshold").build())) {
            for (ExperimentResult result : results) {
                HoldoutEvaluation evaluation = result.getHoldoutEvaluation();
                if (evaluation == null) {
                    continue;
                }
                List<Integer> actual = evaluation.getActual();
                List<Double> probabilities = evaluation.getProbabilities();
                for (int i = 0; i < actual.size() && i < probabilities.size(); i++) {
                    printer.printRecord(result.getModelName(), actual.get(i),
                            round(probabilities.get(i)), round(evaluation.getLockedThreshold()));
                }
            }
        }
    }

    public void writeEdaSummary(Path output, List<EmailFeatureRecord> records,
                                HoldoutEvaluation evaluation) throws IOException {
        createParent(output);
        ChartData.EdaSummary eda = ChartData.EdaSummary.from(records, evaluation);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("section", "label", "benign", "phishing").build())) {
            printer.printRecord("split", "train", eda.trainBenign, eda.trainPhishing);
            printer.printRecord("split", "validation", eda.valBenign, eda.valPhishing);
            printer.printRecord("split", "test", eda.testBenign, eda.testPhishing);
            printer.printRecord("indicator", "url_present", round(eda.urlBenign), round(eda.urlPhishing));
            printer.printRecord("indicator", "spf_risk_positive", round(eda.spfBenign), round(eda.spfPhishing));
            printer.printRecord("indicator", "nlp_urgency_positive", round(eda.urgencyBenign), round(eda.urgencyPhishing));
            printer.printRecord("indicator", "nlp_credential_positive", round(eda.credentialBenign), round(eda.credentialPhishing));
        }
    }

    public void writeCalibrationMetrics(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "locked_threshold", "ece_10bin", "brier",
                             "train_count", "val_count", "test_count").build())) {
            for (ExperimentResult result : results) {
                HoldoutEvaluation evaluation = result.getHoldoutEvaluation();
                if (evaluation == null) {
                    continue;
                }
                printer.printRecord(result.getModelName(), round(evaluation.getLockedThreshold()),
                        round(evaluation.getCalibration().getEce()),
                        round(evaluation.getCalibration().getBrier()),
                        evaluation.getFitIndices().size(), evaluation.getValidationIndices().size(),
                        evaluation.getTestIndices().size());
            }
        }
    }

    public void writeFeatureImportance(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "feature", "permutation_importance").build())) {
            for (ExperimentResult result : results) {
                HoldoutEvaluation evaluation = result.getHoldoutEvaluation();
                if (evaluation == null) {
                    continue;
                }
                evaluation.getFeatureImportance().entrySet().stream()
                        .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                        .forEach(entry -> {
                            try {
                                printer.printRecord(result.getModelName(), entry.getKey(),
                                        round(entry.getValue()));
                            } catch (IOException e) {
                                throw new RuntimeException(e);
                            }
                        });
            }
        }
    }

    public void writePerSeed(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "seed", "precision", "recall", "f1", "macro_f1",
                             "roc_auc", "pr_auc", "fpr", "accuracy", "specificity", "mcc",
                             "tp", "tn", "fp", "fn").build())) {
            for (ExperimentResult result : results) {
                List<Long> seeds = result.getSeeds();
                List<Metrics> metrics = result.getPerSeedMetrics();
                for (int i = 0; i < seeds.size() && i < metrics.size(); i++) {
                    Metrics metric = metrics.get(i);
                    printer.printRecord(result.getModelName(), seeds.get(i),
                            round(metric.getPrecision()), round(metric.getRecall()),
                            round(metric.getF1()), round(metric.getMacroF1()),
                            round(metric.getRocAuc()), round(metric.getPrAuc()),
                            round(metric.getFpr()), round(metric.getAccuracy()),
                            round(metric.getSpecificity()), round(metric.getMcc()),
                            Math.round(metric.getTruePositives()), Math.round(metric.getTrueNegatives()),
                            Math.round(metric.getFalsePositives()), Math.round(metric.getFalseNegatives()));
                }
            }
        }
    }

    public void writeConfusionMatrix(Path output, List<ExperimentResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("model", "seed", "tp", "tn", "fp", "fn", "specificity", "mcc").build())) {
            for (ExperimentResult result : results) {
                List<Long> seeds = result.getSeeds();
                List<Metrics> metrics = result.getPerSeedMetrics();
                for (int i = 0; i < seeds.size() && i < metrics.size(); i++) {
                    Metrics metric = metrics.get(i);
                    printer.printRecord(result.getModelName(), seeds.get(i),
                            Math.round(metric.getTruePositives()), Math.round(metric.getTrueNegatives()),
                            Math.round(metric.getFalsePositives()), Math.round(metric.getFalseNegatives()),
                            round(metric.getSpecificity()), round(metric.getMcc()));
                }
            }
        }
    }

    public void writeReplication(Path output, ReplicationReport report) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("metric", "value").build())) {
            printer.printRecord("emails_analysed", report.getEmailsAnalysed());
            printer.printRecord("unique_domains", report.getUniqueDomains());
            printer.printRecord("domains_with_https", report.getDomainsWithHttps());
            printer.printRecord("valid_tls_percent_proxy", round(report.getValidTlsPercent()));
            printer.printRecord("free_hosting_percent", round(report.getFreeHostingPercent()));
            printer.printRecord("brand_hyphen_percent", round(report.getBrandHyphenPercent()));
            printer.printRecord("ip_url_percent", round(report.getIpUrlPercent()));
            printer.printRecord("subdomain_phishing_percent", round(report.getSubdomainPhishingPercent()));
            printer.printRecord("avg_subdomain_depth", round(report.getAvgSubdomainDepth()));
            printer.printRecord("max_subdomain_depth", report.getMaxSubdomainDepth());
        }
    }

    public void writeTldDistribution(Path output, Map<String, Integer> tldCounts) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("tld", "count").build())) {
            tldCounts.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                    .forEach(entry -> {
                        try {
                            printer.printRecord(entry.getKey(), entry.getValue());
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
    }

    public void writeAlphaSensitivity(Path output, List<AlphaResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("alpha", "precision_mean", "recall_mean", "f1_mean", "f1_sd",
                             "roc_auc_mean", "pr_auc_mean", "fpr_mean", "specificity_mean",
                             "mcc_mean", "group_holdout_f1").build())) {
            for (AlphaResult alpha : results) {
                ExperimentResult r = alpha.getResult();
                printer.printRecord(round(alpha.getAlpha()), round(r.getPrecision().getMean()),
                        round(r.getRecall().getMean()), round(r.getF1().getMean()), round(r.getF1().getSd()),
                        round(r.getRocAuc().getMean()), round(r.getPrAuc().getMean()),
                        round(r.getFpr().getMean()), round(r.getSpecificity().getMean()),
                        round(r.getMcc().getMean()),
                        r.getGroupHoldoutMetrics() == null ? "" : round(r.getGroupHoldoutMetrics().getF1()));
            }
        }
    }

    public void writeStatisticalTests(Path output, List<TestResult> results) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("comparison", "test", "statistic", "df", "p_value", "significant", "n", "note")
                     .build())) {
            for (TestResult result : results) {
                printer.printRecord(result.getComparison(), result.getTest(), round(result.getStatistic()),
                        round(result.getDegreesOfFreedom()), round(result.getPValue()),
                        result.isSignificant(), result.getN(), result.getNote());
            }
        }
    }

    public void writeErrorCases(Path output, List<ErrorCase> cases) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("type", "source_anonymized", "subject_anonymized", "indicators").build())) {
            for (ErrorCase error : cases) {
                StringBuilder indicators = new StringBuilder();
                error.getIndicators().forEach((name, value) -> {
                    if (indicators.length() > 0) {
                        indicators.append("; ");
                    }
                    indicators.append(name).append('=')
                            .append(String.format(java.util.Locale.ROOT, "%.4f", value));
                });
                printer.printRecord(error.getType(), error.getSourceAnonymized(),
                        error.getSubjectAnonymized(), indicators.toString());
            }
        }
    }

    public void writeCost(Path output, String mode, CostMetrics cost) throws IOException {
        createParent(output);
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                     .setHeader("mode", "emails", "load_ms", "processing_ms", "ms_per_email", "emails_per_sec",
                             "train_ms", "inference_ms", "peak_heap_mb").build())) {
            printer.printRecord(mode, cost.getEmails(), cost.getLoadMillis(), cost.getProcessingMillis(),
                    round(cost.getMsPerEmail()),
                    round(cost.getEmailsPerSecond()), cost.getTrainMillis(), cost.getInferenceMillis(),
                    round(cost.getPeakHeapMb()));
        }
    }

    private static double round(double value) {
        return Math.round(value * 10000.0d) / 10000.0d;
    }

    private static void createParent(Path output) throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
    }

    public static String summaryLine(ExperimentResult result) {
        MetricAggregate f1 = result.getF1();
        return result.getModelName() + " F1=" + f1.formatted();
    }
}
