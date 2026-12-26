package com.dt124.report;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Java2D academic charts. All bars use fillRect; no rounded corners and no GUI. */
public final class ChartGenerator {

    private static final int SCALE = 3;
    private static final Color NAVY = new Color(0x0F2740);
    private static final Color TEAL = new Color(0x0E7C86);
    private static final Color ORANGE = new Color(0xEA580C);
    private static final Color GREEN = new Color(0x16A34A);
    private static final Color MUTED = new Color(0x5A6B7B);
    private static final Color GRID = new Color(0xE3E9EF);
    private static final Color WHITE = Color.WHITE;
    private static final Color EDA_BENIGN = new Color(0x0F766E);
    private static final Color EDA_PHISHING = new Color(0xEA580C);
    private static final String[] MODEL_ORDER = {
            "Baseline (NaiveBayes)", "Baseline-LR (Logistic)", "Paper URL-Only (RandomForest)",
            "Proposed v1 (RF + Rule)", "Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)",
            "J48 (Expanded Features)", "AdaBoostM1 (Expanded Features)"
    };
    private static final Color[] MODEL_COLORS = {
            new Color(0x0F766E), new Color(0xEA580C), new Color(0x0F172A),
            new Color(0x7E57C2), new Color(0x16A34A), new Color(0x64748B), new Color(0xB91C1C)
    };

    public void render(ChartData data, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        modelComparison(data, outDir.resolve("model_comparison.png"));
        ablation(data, outDir.resolve("ablation_study.png"));
        alphaSensitivity(data, outDir.resolve("alpha_sensitivity.png"));
        groupHoldout(data, outDir.resolve("group_holdout.png"));
        rocPrCurves(data, outDir.resolve("roc_pr_curves.png"), loadGroupAuc(outDir.resolve("group_holdout.csv")));
        confusionMatrices(data, outDir.resolve("confusion_matrices.png"));
        featureImportance(data, outDir.resolve("feature_importance.png"));
        calibrationReliability(data, outDir.resolve("calibration_reliability.png"));
        edaDistribution(data, outDir.resolve("eda_distribution.png"));
    }

    private void modelComparison(ChartData data, Path output) throws IOException {
        int width = 2000;
        int height = 1150;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Model comparison", "Mean score over 5-fold CV x 3 seeds");
        if (data.models.isEmpty()) {
            empty(g, "No model data");
            g.dispose();
            write(image, output);
            return;
        }
        List<ChartData.ModelRow> ordered = orderedModels(data);
        String[] metrics = {"F1", "ROC-AUC", "PR-AUC", "Specificity"};
        int left = 120;
        int right = width - 50;
        int top = 235;
        int bottom = height - 135;
        drawCategoryAxes(g, left, right, top, bottom, "Models", "Mean Score (5-Fold CV x 3 Seeds)");
        double groupWidth = (double) (right - left) / metrics.length;
        int n = ordered.size();
        double barWidth = Math.min(48.0d, groupWidth * 0.72d / Math.max(1, n));
        for (int m = 0; m < metrics.length; m++) {
            double center = left + groupWidth * m + groupWidth / 2.0d;
            double start = center - (barWidth * n + 6 * (n - 1)) / 2.0d;
            for (int i = 0; i < n; i++) {
                ChartData.ModelRow row = ordered.get(i);
                double value = switch (m) {
                    case 0 -> row.f1;
                    case 1 -> row.rocAuc;
                    case 2 -> row.prAuc;
                    default -> row.specificity;
                };
                int x = (int) Math.round(start + i * (barWidth + 6));
                int y = bottom - (int) Math.round(Math.max(0.0d, Math.min(1.0d, value)) * (bottom - top));
                g.setColor(modelColor(row.model));
                g.fillRect(x, y, (int) Math.round(barWidth), bottom - y);
                g.setColor(NAVY);
                g.setFont(new Font("SansSerif", Font.BOLD, 9));
                drawRotatedText(g, String.format(Locale.ROOT, "%.3f", value),
                        x + barWidth / 2.0d + 3, y - 9, -Math.PI / 2.0d);
            }
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            int labelWidth = g.getFontMetrics().stringWidth(metrics[m]);
            g.drawString(metrics[m], (int) center - labelWidth / 2, bottom + 28);
        }
        List<LegendEntry> legend = new ArrayList<>();
        for (ChartData.ModelRow row : ordered) {
            legend.add(new LegendEntry(shortName(row.model), modelColor(row.model), null));
        }
        drawLegend(g, legend, left, 95, width - left - 40, 2);
        g.dispose();
        write(image, output);
    }

    private void ablation(ChartData data, Path output) throws IOException {
        int width = 1800;
        int height = 1350;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Ablation study", "Feature-group removal - horizontal grouped bars");
        if (data.ablationRows.isEmpty()) {
            empty(g, "No ablation data");
            g.dispose();
            write(image, output);
            return;
        }
        int left = 390;
        int right = width - 80;
        int top = 135;
        int bottom = height - 90;
        drawHorizontalAxes(g, left, right, top, bottom, "Score", "");
        int rows = data.ablationRows.size();
        double rowHeight = (double) (bottom - top) / rows;
        String[] series = {"F1", "Recall", "MCC"};
        Color[] colors = {TEAL, ORANGE, NAVY};
        for (int r = 0; r < rows; r++) {
            ChartData.AblationRow row = data.ablationRows.get(r);
            int yCenter = top + (int) Math.round(r * rowHeight + rowHeight / 2.0d);
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString(row.name.replace("Ablation v2: ", ""), 20, yCenter + 5);
            double barHeight = Math.min(24.0d, rowHeight * 0.62d / 3.0d);
            double[] values = {row.f1, row.recall, row.mcc};
            for (int s = 0; s < 3; s++) {
                int y = yCenter - (int) Math.round(barHeight * 1.5d) + s * (int) Math.round(barHeight + 3);
                int w = (int) Math.round(Math.max(0.0d, Math.min(1.0d, values[s])) * (right - left));
                g.setColor(colors[s]);
                g.fillRect(left, y, w, (int) Math.round(barHeight));
                g.setColor(NAVY);
                g.setFont(new Font("SansSerif", Font.BOLD, 12));
                g.drawString(String.format(Locale.ROOT, "%.3f", values[s]), left + w + 5, y + 14);
            }
        }
        List<LegendEntry> legend = new ArrayList<>();
        for (int s = 0; s < 3; s++) {
            legend.add(new LegendEntry(series[s], colors[s], null));
        }
        drawLegend(g, legend, left, 95, width - left - 40, 1, 13);
        g.dispose();
        write(image, output);
    }

    private void alphaSensitivity(ChartData data, Path output) throws IOException {
        int width = 1100;
        int height = 700;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Alpha sensitivity", "Inner-CV F1 vs group-holdout F1");
        if (data.alphaRows.isEmpty()) {
            empty(g, "No alpha data");
            g.dispose();
            write(image, output);
            return;
        }
        int left = 105;
        int right = width - 60;
        int top = 145;
        int bottom = height - 105;
        drawAlphaAxes(g, left, right, top, bottom, data);
        double minAlpha = data.alphaRows.stream().mapToDouble(row -> row.alpha).min().orElse(0.0d);
        double maxAlpha = data.alphaRows.stream().mapToDouble(row -> row.alpha).max().orElse(1.0d);
        double span = Math.max(0.0001d, maxAlpha - minAlpha);
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{8.0f, 5.0f}, 0.0f));
        g.setColor(MUTED);
        int prevX = -1;
        int prevY = -1;
        for (ChartData.AlphaRow row : data.alphaRows) {
            int x = left + (int) Math.round((row.alpha - minAlpha) / span * (right - left));
            int y = bottom - (int) Math.round(row.innerF1 * (bottom - top));
            if (prevX >= 0) {
                g.drawLine(prevX, prevY, x, y);
            }
            prevX = x;
            prevY = y;
        }
        g.setStroke(new BasicStroke(3.0f));
        g.setColor(TEAL);
        prevX = -1;
        prevY = -1;
        for (ChartData.AlphaRow row : data.alphaRows) {
            int x = left + (int) Math.round((row.alpha - minAlpha) / span * (right - left));
            int y = bottom - (int) Math.round(row.groupF1 * (bottom - top));
            if (prevX >= 0) {
                g.drawLine(prevX, prevY, x, y);
            }
            g.fillRect(x - 4, y - 4, 8, 8);
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.BOLD, 10));
            g.drawString(String.format(Locale.ROOT, "%.3f", row.groupF1), x - 16, y - 10);
            g.setColor(TEAL);
            prevX = x;
            prevY = y;
        }
        List<LegendEntry> legend = new ArrayList<>();
        legend.add(new LegendEntry("Inner-CV F1", MUTED, new float[]{8.0f, 5.0f}));
        legend.add(new LegendEntry("Group-Holdout F1", TEAL, null));
        drawLegend(g, legend, left, 92, width - left - 40, 1);
        g.dispose();
        write(image, output);
    }

    private void groupHoldout(ChartData data, Path output) throws IOException {
        int width = 1500;
        int height = 720;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Group-disjoint holdout", "Leakage-free test F1");
        if (data.models.isEmpty()) {
            empty(g, "No holdout data");
            g.dispose();
            write(image, output);
            return;
        }
        int left = 105;
        int right = width - 55;
        int top = 155;
        int bottom = height - 115;
        List<ChartData.ModelRow> ordered = orderedModels(data);
        drawCategoryAxes(g, left, right, top, bottom, "Model", "Group-Disjoint Holdout F1");
        double groupWidth = (double) (right - left) / ordered.size();
        double barWidth = Math.min(75.0d, groupWidth * 0.58d);
        for (int i = 0; i < ordered.size(); i++) {
            ChartData.ModelRow row = ordered.get(i);
            int x = (int) Math.round(left + groupWidth * i + (groupWidth - barWidth) / 2.0d);
            int y = bottom - (int) Math.round(Math.max(0.0d, Math.min(1.0d, row.groupHoldoutF1)) * (bottom - top));
            g.setColor(modelColor(row.model));
            g.fillRect(x, y, (int) Math.round(barWidth), bottom - y);
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.BOLD, 10));
            g.drawString(String.format(Locale.ROOT, "%.3f", row.groupHoldoutF1), x + 2, y - 7);
            g.setFont(new Font("SansSerif", Font.PLAIN, 9));
            g.drawString(shortName(row.model), x - 2, bottom + 22);
        }
        g.dispose();
        write(image, output);
    }

    private void rocPrCurves(ChartData data, Path output, Map<String, double[]> groupAuc) throws IOException {
        int width = 1320;
        int height = 760;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "ROC and Precision-Recall curves", "Group-disjoint test set (threshold sweep)");
        if (data.predictions.isEmpty()) {
            empty(g, "No holdout predictions");
            g.dispose();
            write(image, output);
            return;
        }
        int left = 105;
        int right = 620;
        int left2 = 790;
        int right2 = width - 55;
        int top = 235;
        int bottom = height - 100;
        drawUnitAxes(g, left, right, top, bottom, "False Positive Rate", "True Positive Rate");
        drawUnitAxes(g, left2, right2, top, bottom, "Recall", "Precision");
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.BOLD, 13));
        g.drawString("(a) ROC Curve", left, 170);
        g.drawString("(b) Precision-Recall Curve", left2, 170);
        g.setColor(new Color(0xB8C2CC));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{7.0f, 5.0f}, 0.0f));
        g.drawLine(left, bottom, right, top);
        double prevalence = prevalence(data);
        int prevalenceY = bottom - (int) Math.round(prevalence * (bottom - top));
        g.drawLine(left2, prevalenceY, right2, prevalenceY);
        g.setColor(MUTED);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.drawString(String.format(Locale.ROOT, "Baseline = prevalence %.3f", prevalence),
                left2 + 8, prevalenceY - 7);
        List<String> modelNames = new ArrayList<>();
        for (ChartData.ModelRow row : orderedModels(data)) {
            if (!data.predictionsFor(row.model).isEmpty() && !row.model.contains("Proposed v2")) {
                modelNames.add(row.model);
            }
        }
        for (ChartData.ModelRow row : orderedModels(data)) {
            if (row.model.contains("Proposed v2") && !data.predictionsFor(row.model).isEmpty()) {
                modelNames.add(row.model);
            }
        }
        List<LegendEntry> legend = new ArrayList<>();
        for (int index = 0; index < modelNames.size(); index++) {
            String model = modelNames.get(index);
            List<ChartData.PredictionRow> predictions = data.predictionsFor(model);
            Color color = modelColor(model);
            float[] dash = dashFor(model);
            g.setColor(color);
            g.setStroke(new BasicStroke(model.contains("Proposed v2") ? 3.5f : 1.8f,
                    BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10.0f, dash, 0.0f));
            List<double[]> rocPoints = rocPoints(predictions);
            List<double[]> prPoints = prPoints(predictions);
            drawCurve(g, rocPoints, left, right, top, bottom);
            drawCurve(g, prPoints, left2, right2, top, bottom);
            double[] group = groupAuc.get(model);
            double roc = group == null ? auc(rocPoints) : group[0];
            double pr = group == null ? auc(prPoints) : group[1];
            legend.add(new LegendEntry(shortName(model) + String.format(Locale.ROOT,
                    " (ROC=%.2f, PR=%.2f)", roc, pr), color, dash));
        }
        drawLegend(g, legend, 35, 95, width - 70, 2);
        g.dispose();
        write(image, output);
    }

    private void confusionMatrices(ChartData data, Path output) throws IOException {
        int width = 1550;
        int height = 680;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        int testCount = data.models.stream().mapToInt(row -> row.testCount).max().orElse(0);
        drawTitle(g, "Confusion matrices", "Counts and share of total test set (N = " + testCount + ")");
        List<ChartData.ModelRow> selected = selectedModels(data);
        int panelWidth = 400;
        int gap = 55;
        int startX = 125;
        int top = 185;
        for (int i = 0; i < selected.size(); i++) {
            drawConfusionMatrix(g, startX + i * (panelWidth + gap), top, panelWidth, selected.get(i));
        }
        g.dispose();
        write(image, output);
    }

    private void featureImportance(ChartData data, Path output) throws IOException {
        int width = 1500;
        int height = 850;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Top feature importance", "Standardized class separation (occlusion drop = 0)");
        List<ChartData.FeatureRow> rows = new ArrayList<>();
        for (ChartData.ModelRow model : data.models) {
            if (model.model.contains("Proposed v2")) {
                rows = data.featuresFor(model.model);
                break;
            }
        }
        if (rows.isEmpty()) {
            empty(g, "No feature importance data");
            g.dispose();
            write(image, output);
            return;
        }
        rows.sort(Comparator.comparingDouble((ChartData.FeatureRow row) -> row.importance).reversed());
        int topN = Math.min(15, rows.size());
        double max = Math.max(1e-9, rows.get(0).importance);
        int left = 340;
        int right = width - 100;
        int top = 145;
        int bottom = height - 100;
        drawHorizontalValueAxes(g, left, right, top, bottom, "Importance Score", "", max);
        int rowHeight = (bottom - top) / topN;
        for (int i = 0; i < topN; i++) {
            ChartData.FeatureRow row = rows.get(i);
            int y = top + i * rowHeight;
            int barHeight = Math.max(10, rowHeight - 10);
            int barWidth = (int) Math.round(Math.max(0.0d, row.importance) / max * (right - left));
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            g.drawString(row.feature, 20, y + barHeight / 2 + 4);
            g.setColor(TEAL);
            g.fillRect(left, y + 4, barWidth, barHeight);
            g.setColor(MUTED);
            g.setFont(new Font("SansSerif", Font.PLAIN, 9));
            g.drawString(String.format(Locale.ROOT, "%.4f", row.importance),
                    left + barWidth + 6, y + barHeight / 2 + 3);
        }
        g.dispose();
        write(image, output);
    }

    private void calibrationReliability(ChartData data, Path output) throws IOException {
        int width = 1100;
        int height = 760;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "Calibration reliability", "10 equal-width bins - group-disjoint test");
        int left = 105;
        int right = width - 55;
        int top = 165;
        int bottom = height - 105;
        drawUnitAxes(g, left, right, top, bottom, "Mean predicted probability",
                "Observed Positive Frequency");
        g.setColor(new Color(0xB8C2CC));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{7.0f, 5.0f}, 0.0f));
        g.drawLine(left, bottom, right, top);
        g.setColor(MUTED);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.drawString("Perfect calibration", right - 125, top - 8);
        List<ChartData.ModelRow> ordered = orderedModels(data);
        ordered.removeIf(row -> row.model.contains("Proposed v2"));
        for (ChartData.ModelRow row : orderedModels(data)) {
            if (row.model.contains("Proposed v2")) {
                ordered.add(row);
            }
        }
        List<LegendEntry> legend = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            ChartData.ModelRow row = ordered.get(i);
            List<ChartData.PredictionRow> predictions = data.predictionsFor(row.model);
            if (predictions.isEmpty()) {
                continue;
            }
            List<double[]> bins = calibrationBins(predictions);
            Color color = modelColor(row.model);
            g.setColor(color);
            g.setStroke(new BasicStroke(row.model.contains("Proposed v2") ? 3.0f : 1.6f));
            int prevX = -1;
            int prevY = -1;
            for (double[] bin : bins) {
                if (bin[2] == 0) {
                    continue;
                }
                int x = left + (int) Math.round(bin[0] * (right - left));
                int y = bottom - (int) Math.round(bin[1] * (bottom - top));
                if (prevX >= 0) {
                    g.drawLine(prevX, prevY, x, y);
                }
                int size = row.model.contains("Proposed v2") ? 10 : 6;
                g.fillRect(x - size / 2, y - size / 2, size, size);
                prevX = x;
                prevY = y;
            }
            legend.add(new LegendEntry(shortName(row.model) + String.format(Locale.ROOT,
                    " (ECE=%.3f, Brier=%.3f)", row.ece, row.brier), color, null));
        }
        drawLegend(g, legend, 35, 92, width - 70, 2);
        g.dispose();
        write(image, output);
    }

    private void edaDistribution(ChartData data, Path output) throws IOException {
        int width = 1650;
        int height = 760;
        BufferedImage image = image(width, height);
        Graphics2D g = graphics(image);
        drawTitle(g, "EDA - split composition and indicator prevalence", "Benign vs phishing");
        int left = 95;
        int right = 745;
        int left2 = 910;
        int right2 = width - 55;
        int top = 185;
        int bottom = height - 125;
        int maxCount = Math.max(1, Math.max(Math.max(data.eda.trainBenign, data.eda.trainPhishing),
                Math.max(Math.max(data.eda.valBenign, data.eda.valPhishing),
                        Math.max(data.eda.testBenign, data.eda.testPhishing))));
        drawAxes(g, left, right, top, bottom, "Dataset split", "Email count", maxCount, false);
        int[][] counts = {{data.eda.trainBenign, data.eda.trainPhishing},
                {data.eda.valBenign, data.eda.valPhishing},
                {data.eda.testBenign, data.eda.testPhishing}};
        String[] splitLabels = {"Train", "Validation", "Test"};
        double groupWidth = (double) (right - left) / 3.0d;
        double barWidth = Math.min(65.0d, groupWidth * 0.28d);
        for (int i = 0; i < 3; i++) {
            double center = left + groupWidth * i + groupWidth / 2.0d;
            for (int s = 0; s < 2; s++) {
                int x = (int) Math.round(center - barWidth - 5 + s * (barWidth + 10));
                int y = bottom - (int) Math.round((double) counts[i][s] / maxCount * (bottom - top));
                g.setColor(s == 0 ? EDA_BENIGN : EDA_PHISHING);
                g.fillRect(x, y, (int) Math.round(barWidth), bottom - y);
                g.setColor(NAVY);
                g.setFont(new Font("SansSerif", Font.BOLD, 10));
                g.drawString(String.valueOf(counts[i][s]), x + 2, y - 6);
            }
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.PLAIN, 10));
            int lw = g.getFontMetrics().stringWidth(splitLabels[i]);
            g.drawString(splitLabels[i], (int) center - lw / 2, bottom + 24);
        }
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.drawString("(a) Dataset Split Composition (Email Counts)", left, 160);
        drawCategoryAxes(g, left2, right2, top, bottom, "Indicator", "Prevalence (%)", 100.0d);
        String[] indicators = {"URL present", "SPF risk > 0", "NLP urgency > 0", "NLP credential > 0"};
        double[][] prevalence = {{data.eda.urlBenign, data.eda.urlPhishing},
                {data.eda.spfBenign, data.eda.spfPhishing},
                {data.eda.urgencyBenign, data.eda.urgencyPhishing},
                {data.eda.credentialBenign, data.eda.credentialPhishing}};
        double indicatorGroup = (double) (right2 - left2) / indicators.length;
        double indicatorBar = Math.min(42.0d, indicatorGroup * 0.28d);
        for (int i = 0; i < indicators.length; i++) {
            double center = left2 + indicatorGroup * i + indicatorGroup / 2.0d;
            for (int s = 0; s < 2; s++) {
                double value = prevalence[i][s];
                int x = (int) Math.round(center - indicatorBar - 4 + s * (indicatorBar + 8));
                int y = bottom - (int) Math.round(Math.max(0.0d, Math.min(100.0d, value))
                        / 100.0d * (bottom - top));
                g.setColor(s == 0 ? EDA_BENIGN : EDA_PHISHING);
                g.fillRect(x, y, (int) Math.round(indicatorBar), bottom - y);
                g.setColor(NAVY);
                g.setFont(new Font("SansSerif", Font.BOLD, 9));
                g.drawString(String.format(Locale.ROOT, "%.1f%%", value), x - 2, y - 6);
            }
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.PLAIN, 9));
            int lw = g.getFontMetrics().stringWidth(indicators[i]);
            g.drawString(indicators[i], (int) center - lw / 2, bottom + 24);
        }
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.drawString("(b) Key Indicator Prevalence (% of Emails with Feature > 0)", left2, 160);
        drawLegend(g, List.of(new LegendEntry("Benign", EDA_BENIGN, null),
                new LegendEntry("Phishing", EDA_PHISHING, null)), left, 92, width - left - 40, 1);
        g.dispose();
        write(image, output);
    }

    private void drawConfusionMatrix(Graphics2D g, int x, int y, int width, ChartData.ModelRow row) {
        int cell = width / 2;
        int total = Math.max(1, row.tp + row.tn + row.fp + row.fn);
        int[][] values = {{row.tn, row.fp}, {row.fn, row.tp}};
        String[][] labels = {{"TN", "FP"}, {"FN", "TP"}};
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.drawString(shortName(row.model) + String.format(Locale.ROOT, " (tau* = %.2f)",
                row.lockedThreshold), x, y - 18);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.drawString("Pred: Benign", x + cell / 2 - 30, y - 4);
        g.drawString("Pred: Phishing", x + cell + cell / 2 - 35, y - 4);
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 2; c++) {
                int value = values[r][c];
                int shade = Math.max(0, 235 - (int) Math.round(150.0d * value / total));
                g.setColor(new Color(shade, shade + 6, shade + 10));
                g.fillRect(x + c * cell, y + r * cell, cell, cell);
                g.setColor(NAVY);
                g.drawRect(x + c * cell, y + r * cell, cell, cell);
                g.setFont(new Font("SansSerif", Font.BOLD, 12));
                g.drawString(labels[r][c], x + c * cell + 8, y + r * cell + 20);
                g.setFont(new Font("SansSerif", Font.BOLD, 16));
                g.drawString(String.valueOf(value), x + c * cell + 8, y + r * cell + 45);
                g.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g.drawString(String.format(Locale.ROOT, "%.1f%%", 100.0d * value / total),
                        x + c * cell + 8, y + r * cell + 63);
            }
        }
        g.setFont(new Font("SansSerif", Font.BOLD, 10));
        int benignWidth = g.getFontMetrics().stringWidth("Actual: Benign");
        int phishingWidth = g.getFontMetrics().stringWidth("Actual: Phishing");
        drawRotatedText(g, "Actual: Benign", x - 14, y + cell / 2.0d + benignWidth / 2.0d, -Math.PI / 2.0d);
        drawRotatedText(g, "Actual: Phishing", x - 14, y + cell + cell / 2.0d + phishingWidth / 2.0d,
                -Math.PI / 2.0d);
    }

    private static List<ChartData.ModelRow> selectedModels(ChartData data) {
        List<ChartData.ModelRow> selected = new ArrayList<>();
        for (String key : List.of("Baseline (NaiveBayes)", "Paper URL-Only (RandomForest)",
                "Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)")) {
            for (ChartData.ModelRow row : data.models) {
                if (row.model.equals(key)) {
                    selected.add(row);
                    break;
                }
            }
        }
        if (selected.isEmpty()) {
            selected.addAll(data.models.subList(0, Math.min(3, data.models.size())));
        }
        return selected;
    }

    private static List<double[]> rocPoints(List<ChartData.PredictionRow> predictions) {
        List<ChartData.PredictionRow> sorted = new ArrayList<>(predictions);
        sorted.sort((a, b) -> Double.compare(b.pPhishing, a.pPhishing));
        int positives = 0;
        int negatives = 0;
        for (ChartData.PredictionRow row : sorted) {
            if (row.actual == 1) {
                positives++;
            } else {
                negatives++;
            }
        }
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{0.0d, 0.0d});
        int tp = 0;
        int fp = 0;
        for (ChartData.PredictionRow row : sorted) {
            if (row.actual == 1) {
                tp++;
            } else {
                fp++;
            }
            points.add(new double[]{negatives == 0 ? 0.0d : (double) fp / negatives,
                    positives == 0 ? 0.0d : (double) tp / positives});
        }
        points.add(new double[]{1.0d, 1.0d});
        return points;
    }

    private static List<double[]> prPoints(List<ChartData.PredictionRow> predictions) {
        List<ChartData.PredictionRow> sorted = new ArrayList<>(predictions);
        sorted.sort((a, b) -> Double.compare(b.pPhishing, a.pPhishing));
        int positives = 0;
        for (ChartData.PredictionRow row : sorted) {
            if (row.actual == 1) {
                positives++;
            }
        }
        List<double[]> points = new ArrayList<>();
        int tp = 0;
        int fp = 0;
        for (ChartData.PredictionRow row : sorted) {
            if (row.actual == 1) {
                tp++;
            } else {
                fp++;
            }
            if (tp == 0) {
                continue;
            }
            double recall = positives == 0 ? 0.0d : (double) tp / positives;
            double precision = (double) tp / (tp + fp);
            if (points.isEmpty()) {
                points.add(new double[]{0.0d, precision});
            }
            points.add(new double[]{recall, precision});
        }
        if (points.isEmpty()) {
            points.add(new double[]{0.0d, 1.0d});
        }
        double[] last = points.get(points.size() - 1);
        if (last[0] < 1.0d) {
            points.add(new double[]{1.0d, last[1]});
        }
        return points;
    }

    private static List<double[]> calibrationBins(List<ChartData.PredictionRow> predictions) {
        int bins = 10;
        int[] counts = new int[bins];
        double[] confidence = new double[bins];
        int[] positive = new int[bins];
        for (ChartData.PredictionRow row : predictions) {
            int bin = Math.min(bins - 1, (int) Math.floor(Math.max(0.0d,
                    Math.min(1.0d, row.pPhishing)) * bins));
            counts[bin]++;
            confidence[bin] += row.pPhishing;
            positive[bin] += row.actual;
        }
        List<double[]> result = new ArrayList<>();
        for (int i = 0; i < bins; i++) {
            if (counts[i] == 0) {
                result.add(new double[]{(i + 0.5d) / bins, 0.0d, 0.0d});
            } else {
                result.add(new double[]{confidence[i] / counts[i],
                        (double) positive[i] / counts[i], counts[i]});
            }
        }
        return result;
    }

    private static Map<String, double[]> loadGroupAuc(Path file) {
        Map<String, double[]> values = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return values;
        }
        try {
            List<String> lines = Files.readAllLines(file);
            if (lines.isEmpty()) {
                return values;
            }
            String[] header = lines.get(0).split(",");
            int modelIndex = -1;
            int rocIndex = -1;
            int prIndex = -1;
            for (int i = 0; i < header.length; i++) {
                if ("model".equals(header[i])) {
                    modelIndex = i;
                } else if ("roc_auc".equals(header[i])) {
                    rocIndex = i;
                } else if ("pr_auc".equals(header[i])) {
                    prIndex = i;
                }
            }
            if (modelIndex < 0 || rocIndex < 0 || prIndex < 0) {
                return values;
            }
            for (int i = 1; i < lines.size(); i++) {
                String[] cells = lines.get(i).split(",");
                if (cells.length > Math.max(modelIndex, Math.max(rocIndex, prIndex))) {
                    values.put(cells[modelIndex],
                            new double[]{Double.parseDouble(cells[rocIndex]),
                                    Double.parseDouble(cells[prIndex])});
                }
            }
        } catch (Exception ignored) {
            // fall back to AUC computed from holdout predictions
        }
        return values;
    }

    private static double auc(List<double[]> points) {
        double area = 0.0d;
        for (int i = 1; i < points.size(); i++) {
            double x0 = points.get(i - 1)[0];
            double y0 = points.get(i - 1)[1];
            double x1 = points.get(i)[0];
            double y1 = points.get(i)[1];
            area += (x1 - x0) * (y0 + y1) / 2.0d;
        }
        return Math.max(0.0d, Math.min(1.0d, area));
    }

    private static double prevalence(ChartData data) {
        for (ChartData.ModelRow row : data.models) {
            List<ChartData.PredictionRow> predictions = data.predictionsFor(row.model);
            if (!predictions.isEmpty()) {
                int positive = 0;
                for (ChartData.PredictionRow prediction : predictions) {
                    if (prediction.actual == 1) {
                        positive++;
                    }
                }
                return (double) positive / predictions.size();
            }
        }
        return 0.5d;
    }

    private static float[] dashFor(String model) {
        if (model.contains("Proposed v1")) {
            return new float[]{10.0f, 5.0f};
        }
        if (model.contains("J48")) {
            return new float[]{2.0f, 4.0f};
        }
        if (model.contains("AdaBoost")) {
            return new float[]{9.0f, 4.0f, 2.0f, 4.0f};
        }
        return null;
    }

    private static void drawCurve(Graphics2D g, List<double[]> points, int left, int right,
                                  int top, int bottom) {
        int[] xs = new int[points.size()];
        int[] ys = new int[points.size()];
        for (int i = 0; i < points.size(); i++) {
            xs[i] = left + (int) Math.round(points.get(i)[0] * (right - left));
            ys[i] = bottom - (int) Math.round(points.get(i)[1] * (bottom - top));
        }
        g.drawPolyline(xs, ys, points.size());
    }

    private static void drawTitle(Graphics2D g, String title, String subtitle) {
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.BOLD, 20));
        g.drawString(title, 40, 42);
        g.setColor(MUTED);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString(subtitle, 40, 64);
    }

    private static List<ChartData.ModelRow> orderedModels(ChartData data) {
        List<ChartData.ModelRow> ordered = new ArrayList<>();
        for (String name : MODEL_ORDER) {
            for (ChartData.ModelRow row : data.models) {
                if (row.model.equals(name)) {
                    ordered.add(row);
                    break;
                }
            }
        }
        for (ChartData.ModelRow row : data.models) {
            if (!ordered.contains(row)) {
                ordered.add(row);
            }
        }
        return ordered;
    }

    private static Color modelColor(String model) {
        for (int i = 0; i < MODEL_ORDER.length; i++) {
            if (model != null && model.equals(MODEL_ORDER[i])) {
                return MODEL_COLORS[i];
            }
        }
        for (int i = 0; i < MODEL_ORDER.length; i++) {
            if (model != null && model.contains(shortName(MODEL_ORDER[i]))) {
                return MODEL_COLORS[i];
            }
        }
        return MUTED;
    }

    private static void drawAlphaAxes(Graphics2D g, int left, int right, int top, int bottom,
                                      ChartData data) {
        drawCategoryAxes(g, left, right, top, bottom, "Alpha weight (alpha)", "F1-Score");
        List<ChartData.AlphaRow> rows = new ArrayList<>(data.alphaRows);
        rows.sort(Comparator.comparingDouble(row -> row.alpha));
        double min = rows.isEmpty() ? 0.0d : rows.get(0).alpha;
        double max = rows.isEmpty() ? 1.0d : rows.get(rows.size() - 1).alpha;
        double span = Math.max(0.0001d, max - min);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        for (ChartData.AlphaRow row : rows) {
            int x = left + (int) Math.round((row.alpha - min) / span * (right - left));
            g.setColor(new Color(0xC8D3DD));
            g.drawLine(x, bottom, x, bottom + 5);
            g.setColor(MUTED);
            g.drawString(String.format(Locale.ROOT, "%.1f", row.alpha), x - 8, bottom + 20);
        }
    }
    private static void drawCategoryAxes(Graphics2D g, int left, int right, int top, int bottom,
                                         String xLabel, String yLabel) {
        drawCategoryAxes(g, left, right, top, bottom, xLabel, yLabel, 1.0d);
    }

    private static void drawCategoryAxes(Graphics2D g, int left, int right, int top, int bottom,
                                         String xLabel, String yLabel, double maxY) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int i = 0; i <= 5; i++) {
            int y = bottom - (int) Math.round((bottom - top) * i / 5.0d);
            g.setColor(GRID);
            g.drawLine(left, y, right, y);
            g.setColor(MUTED);
            g.drawString(String.format(Locale.ROOT, "%.1f", maxY * i / 5.0d), left - 42, y + 4);
        }
        g.setColor(new Color(0xC8D3DD));
        g.drawLine(left, bottom, right, bottom);
        g.drawLine(left, top, left, bottom);
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int xWidth = g.getFontMetrics().stringWidth(xLabel);
        g.drawString(xLabel, (left + right) / 2 - xWidth / 2, bottom + 44);
        if (!yLabel.isEmpty()) {
            drawRotatedText(g, yLabel, Math.max(10, left - 72), (top + bottom) / 2
                    + g.getFontMetrics().stringWidth(yLabel) / 2, -Math.PI / 2.0d);
        }
    }

    private static void drawHorizontalAxes(Graphics2D g, int left, int right, int top, int bottom,
                                           String xLabel, String yLabel) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int i = 0; i <= 5; i++) {
            int x = left + (int) Math.round((right - left) * i / 5.0d);
            g.setColor(new Color(0xC8D3DD));
            g.drawLine(x, bottom, x, bottom + 5);
            g.setColor(MUTED);
            g.drawString(String.format(Locale.ROOT, "%.1f", i / 5.0d), x - 12, bottom + 20);
        }
        g.setColor(new Color(0xC8D3DD));
        g.drawLine(left, bottom, right, bottom);
        g.drawLine(left, top, left, bottom);
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int xWidth = g.getFontMetrics().stringWidth(xLabel);
        g.drawString(xLabel, (left + right) / 2 - xWidth / 2, bottom + 44);
        if (!yLabel.isEmpty()) {
            drawRotatedText(g, yLabel, Math.max(10, left - 72), (top + bottom) / 2
                    + g.getFontMetrics().stringWidth(yLabel) / 2, -Math.PI / 2.0d);
        }
    }

    private static void drawHorizontalValueAxes(Graphics2D g, int left, int right, int top, int bottom,
                                                String xLabel, String yLabel, double maxX) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int i = 0; i <= 5; i++) {
            int x = left + (int) Math.round((right - left) * i / 5.0d);
            g.setColor(GRID);
            g.drawLine(x, top, x, bottom);
            g.setColor(MUTED);
            g.drawString(String.format(Locale.ROOT, "%.2f", maxX * i / 5.0d), x - 14, bottom + 20);
        }
        g.setColor(new Color(0xC8D3DD));
        g.drawLine(left, bottom, right, bottom);
        g.drawLine(left, top, left, bottom);
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int xWidth = g.getFontMetrics().stringWidth(xLabel);
        g.drawString(xLabel, (left + right) / 2 - xWidth / 2, bottom + 44);
        if (!yLabel.isEmpty()) {
            drawRotatedText(g, yLabel, Math.max(10, left - 72), (top + bottom) / 2
                    + g.getFontMetrics().stringWidth(yLabel) / 2, -Math.PI / 2.0d);
        }
    }
    private static void drawUnitAxes(Graphics2D g, int left, int right, int top, int bottom,
                                     String xLabel, String yLabel) {
        drawAxes(g, left, right, top, bottom, xLabel, yLabel, 1.0d, true);
    }

    private static void drawAxes(Graphics2D g, int left, int right, int top, int bottom,
                                 String xLabel, String yLabel, double maxY, boolean unitTicks) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int i = 0; i <= 5; i++) {
            int y = bottom - (int) Math.round((bottom - top) * i / 5.0d);
            g.setColor(GRID);
            g.drawLine(left, y, right, y);
            g.setColor(MUTED);
            g.drawString(unitTicks ? String.format(Locale.ROOT, "%.1f", i / 5.0d)
                    : String.valueOf(Math.round(maxY * i / 5.0d)), left - 38, y + 4);
        }
        if (unitTicks) {
            for (int i = 0; i <= 5; i++) {
                int x = left + (int) Math.round((right - left) * i / 5.0d);
                g.setColor(new Color(0xC8D3DD));
                g.drawLine(x, bottom, x, bottom + 5);
                g.setColor(MUTED);
                g.drawString(String.format(Locale.ROOT, "%.1f", i / 5.0d), x - 12, bottom + 20);
            }
        }
        g.setColor(new Color(0xC8D3DD));
        g.drawLine(left, bottom, right, bottom);
        g.drawLine(left, top, left, bottom);
        g.setColor(NAVY);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int xWidth = g.getFontMetrics().stringWidth(xLabel);
        g.drawString(xLabel, (left + right) / 2 - xWidth / 2, bottom + 44);
        if (!yLabel.isEmpty()) {
            drawRotatedText(g, yLabel, Math.max(10, left - 72), (top + bottom) / 2
                    + g.getFontMetrics().stringWidth(yLabel) / 2, -Math.PI / 2.0d);
        }
    }

    private static void drawRotatedText(Graphics2D g, String text, double x, double y, double angle) {
        AffineTransform original = g.getTransform();
        g.translate(x, y);
        g.rotate(angle);
        g.drawString(text, 0, 0);
        g.setTransform(original);
    }

    private static void drawLegend(Graphics2D g, List<LegendEntry> entries, int startX, int startY,
                                   int maxWidth, int columns) {
        drawLegend(g, entries, startX, startY, maxWidth, columns, 10);
    }

    private static void drawLegend(Graphics2D g, List<LegendEntry> entries, int startX, int startY,
                                   int maxWidth, int columns, int fontSize) {
        g.setFont(new Font("SansSerif", Font.PLAIN, fontSize));
        int x = startX;
        int y = startY;
        int column = 0;
        for (LegendEntry entry : entries) {
            int width = g.getFontMetrics().stringWidth(entry.label) + 25;
            if (column >= columns || x + width > startX + maxWidth) {
                x = startX;
                y += fontSize + 10;
                column = 0;
            }
            g.setColor(entry.color);
            g.fillRect(x, y - fontSize, fontSize + 1, fontSize + 1);
            g.setColor(NAVY);
            g.setFont(new Font("SansSerif", Font.PLAIN, fontSize));
            g.drawString(entry.label, x + fontSize + 6, y);
            x += width + 16;
            column++;
        }
    }

    private static void empty(Graphics2D g, String text) {
        g.setColor(MUTED);
        g.setFont(new Font("SansSerif", Font.PLAIN, 16));
        g.drawString(text, 40, 160);
    }

    private static BufferedImage image(int width, int height) {
        return new BufferedImage(width * SCALE, height * SCALE, BufferedImage.TYPE_INT_RGB);
    }

    private static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(SCALE, SCALE);
        g.setColor(WHITE);
        g.fillRect(0, 0, image.getWidth() / SCALE, image.getHeight() / SCALE);
        return g;
    }

    private static void write(BufferedImage image, Path output) throws IOException {
        Files.createDirectories(output.getParent());
        ImageIO.write(image, "png", output.toFile());
    }

    private static String shortName(String name) {
        if (name == null) {
            return "";
        }
        return name.replace("Baseline (NaiveBayes)", "Baseline")
                .replace("Baseline-LR (Logistic)", "Baseline-LR")
                .replace("Paper URL-Only (RandomForest)", "Paper URL-only")
                .replace("Proposed v1 (RF + Rule)", "Proposed v1")
                .replace("Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)", "Proposed v2")
                .replace("J48 (Expanded Features)", "J48")
                .replace("AdaBoostM1 (Expanded Features)", "AdaBoostM1")
                .replace("Ablation v2: ", "");
    }

    private static final class LegendEntry {
        private final String label;
        private final Color color;
        private final float[] dash;

        private LegendEntry(String label, Color color, float[] dash) {
            this.label = label;
            this.color = color;
            this.dash = dash;
        }
    }
}
