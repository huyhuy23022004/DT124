package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.report.ChartData;
import com.dt124.report.ChartDataLoader;
import com.dt124.report.ChartGenerator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Fast chart-only rerender from persisted CSV tables. */
public final class ReplotCommand {

    public int run(Path root, AppConfig config, CliArgs args) throws Exception {
        String dirArg = args.get("dir", null);
        if (dirArg == null || dirArg.isBlank()) {
            System.err.println("[replot] --dir <artifacts/final_report/real|synthetic> is required");
            return 2;
        }
        Path dir = Path.of(dirArg);
        if (!Files.isDirectory(dir)) {
            System.err.println("[replot] directory not found: " + dir);
            return 3;
        }
        ChartData data = new ChartDataLoader().load(dir);
        restoreCvMetrics(data, dir.resolve("model_comparison.csv"));
        new ChartGenerator().render(data, dir);
        System.out.println("[replot] re-rendered charts from " + dir);
        return 0;
    }

    /**
     * ChartDataLoader also merges group_holdout.csv, which overwrites the CV fields. Restore the
     * model_comparison.csv values so model_comparison.png keeps its 5-fold x 3-seed meaning.
     */
    private static void restoreCvMetrics(ChartData data, Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return;
        }
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build();
        try (CSVParser parser = CSVParser.parse(file, StandardCharsets.UTF_8, format)) {
            for (CSVRecord record : parser) {
                ChartData.ModelRow row = data.model(record.get("model"));
                if (row == null) {
                    continue;
                }
                row.features = integer(record.get("features"));
                row.precision = number(record.get("precision_mean"));
                row.recall = number(record.get("recall_mean"));
                row.f1 = number(record.get("f1_mean"));
                row.rocAuc = number(record.get("roc_auc_mean"));
                row.prAuc = number(record.get("pr_auc_mean"));
                row.fpr = number(record.get("fpr_mean"));
                row.specificity = number(record.get("specificity_mean"));
                row.mcc = number(record.get("mcc_mean"));
                row.groupHoldoutF1 = number(record.get("group_holdout_f1"));
            }
        }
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