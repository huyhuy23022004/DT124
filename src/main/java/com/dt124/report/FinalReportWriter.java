package com.dt124.report;

import com.dt124.ml.AlphaResult;
import com.dt124.ml.ErrorCase;
import com.dt124.ml.ExperimentResult;
import com.dt124.ml.HoldoutEvaluation;
import com.dt124.ml.LeakageAuditService;
import com.dt124.ml.PaperReplicationService;
import com.dt124.ml.ReplicationReport;
import com.dt124.ml.TestResult;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.util.CostMetrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Writes every table and chart needed by the final Word report into one directory.
 */
public final class FinalReportWriter {

    public void write(Path outDir, String mode, ReplicationReport replication,
                      List<ExperimentResult> models, List<ExperimentResult> ablation,
                      List<AlphaResult> sensitivity, List<TestResult> statisticalTests,
                      List<ErrorCase> errorCases, CostMetrics cost, double bestAlpha,
                      List<EmailFeatureRecord> records) throws Exception {
        Files.createDirectories(outDir);
        CsvReportWriter csv = new CsvReportWriter();
        csv.writeModelComparison(outDir.resolve("model_comparison.csv"), models);
        csv.writePerSeed(outDir.resolve("per_seed_metrics.csv"), models);
        csv.writeGroupHoldout(outDir.resolve("group_holdout.csv"), models);
        csv.writeCalibrationMetrics(outDir.resolve("calibration_metrics.csv"), models);
        csv.writeFeatureImportance(outDir.resolve("feature_importance.csv"), models);
        csv.writeHoldoutPredictions(outDir.resolve("holdout_predictions.csv"), models);
        csv.writeConfusionMatrix(outDir.resolve("confusion_matrix.csv"), models);
        csv.writeModelComparison(outDir.resolve("ablation_study.csv"), ablation);
        csv.writeAlphaSensitivity(outDir.resolve("alpha_sensitivity.csv"), sensitivity);
        csv.writeStatisticalTests(outDir.resolve("statistical_tests.csv"), statisticalTests);
        csv.writeErrorCases(outDir.resolve("error_analysis_anonymized.csv"), errorCases);
        csv.writeCost(outDir.resolve("computational_cost.csv"), mode, cost);
        csv.writeReplication(outDir.resolve("replication.csv"), replication);
        csv.writeTldDistribution(outDir.resolve("tld_distribution.csv"), replication.getTldCounts());

        JsonReportWriter json = new JsonReportWriter();
        json.writeExperiments(outDir.resolve("experiments.json"), models, 5, seeds(models));
        json.writeReplication(outDir.resolve("replication.json"), replication);

        writePaperMapping(outDir.resolve("paper_mapping_table.md"), replication, bestAlpha);
        ChartGenerator charts = new ChartGenerator();

        ExperimentResult v2 = models.stream()
                .filter(result -> result.getModelName().contains("Proposed v2"))
                .findFirst().orElse(models.isEmpty() ? null : models.get(0));
        HoldoutEvaluation evaluation = v2 == null ? null : v2.getHoldoutEvaluation();
        csv.writeEdaSummary(outDir.resolve("eda_summary.csv"), records, evaluation);
        if (evaluation != null) {
            new LeakageAuditService().write(outDir.resolve("leakage_audit.json"), records, evaluation);
        }
        ChartData chartData = ChartData.fromObjects(models, ablation, sensitivity, records, evaluation);
        charts.render(chartData, outDir);
    }

    public static void writePaperMapping(Path output, ReplicationReport report) throws IOException {
        writePaperMapping(output, report, Double.NaN);
    }

    public static void writePaperMapping(Path output, ReplicationReport report, double bestAlpha) throws IOException {
        StringBuilder md = new StringBuilder();
        md.append("# Paper mapping - tyag020 (RQ1-RQ4) vs DT124 offline proxy\n\n");
        md.append("Paper: Agarwal & Vasek (2026), DOI 10.1093/cybsec/tyag020.\n\n");
        md.append("| RQ | Metric | Paper | DT124 offline | Comparable |\n");
        md.append("|---|---|---|---|---|\n");
        row(md, "RQ1", "Newly registered phishing domains",
                String.valueOf(PaperReplicationService.PAPER_NRD_COUNT),
                report.getEmailsAnalysed() + " emails / " + report.getUniqueDomains() + " hosts",
                "proxy (scale differs)");
        row(md, "RQ1", "Valid TLS (%)", fmt(PaperReplicationService.PAPER_VALID_TLS_PERCENT),
                fmt(report.getValidTlsPercent()) + " (https-URL proxy)", "different definition");
        row(md, "RQ1", "Domains with >50 certs",
                String.valueOf(PaperReplicationService.PAPER_DOMAINS_OVER_50_CERTS),
                "n/a (CT logs required online)", "n/a");
        row(md, "RQ1", "Cloudflare proxy (%)",
                fmt(PaperReplicationService.PAPER_CLOUDFLARE_PROXY_PERCENT),
                "n/a (live DNS/ASN required)", "n/a");
        row(md, "RQ1", "Free-hosting abuse", "qualitative (Firebase web.app)",
                fmt(report.getFreeHostingPercent()) + "%", "reproducible proxy");
        row(md, "RQ2", "Brand + hyphen domains", "qualitative (pay-ap[.]com)",
                fmt(report.getBrandHyphenPercent()) + "%", "reproducible proxy");
        row(md, "RQ3", "Mean active lifetime (days)",
                fmt(PaperReplicationService.PAPER_MEAN_LIFETIME_DAYS),
                "n/a (longitudinal DNS required)", "n/a");
        row(md, "RQ3", "Re-registered domains (%)",
                fmt(PaperReplicationService.PAPER_REREGISTERED_PERCENT),
                "n/a (historical WHOIS required)", "n/a");
        row(md, "RQ4", "Subdomain blind spot", "API vs transparency report",
                fmt(report.getSubdomainPhishingPercent()) + "% emails on subdomains", "proxy");
        if (Double.isNaN(bestAlpha)) {
            md.append("\nSelected alpha: n/a (reproduce mode). Online-only metrics are marked n/a, not fabricated.\n");
        } else {
            md.append("\nSelected alpha (inner CV): **").append(String.format(Locale.ROOT, "%.2f", bestAlpha))
                    .append("**. Online-only metrics are marked n/a, not fabricated.\n");
        }
        md.append("\n## Limitations\n\n");
        md.append("The real benchmark pairs Enron (1999-2002) benign mail with modern Phishing Pot phishing mail. ");
        md.append("After excluding Year and normalizing authentication fields, the two sources still differ in era, ");
        md.append("headers, language, and URL usage. A near-perfect real-data score therefore measures source/era ");
        md.append("separability, not deployment performance; the group-disjoint split is reported as a leakage check. ");
        md.append("A fair deployment estimate requires a same-era benign corpus.\n");
        md.append("\n### Era-Agnostic Subset\n\n");
        md.append("`Ablation v2: Era-Agnostic` removes raw auth missingness/failure/risk, hop counts, ");
        md.append("reply-to free-mail, and HTML/text ratio (`spf_missing`, `dkim_missing`, `dmarc_missing`, ");
        md.append("`spf_fail`, `dkim_fail`, `dmarc_fail`, `spf_risk`, `dkim_risk`, `dmarc_risk`, ");
        md.append("`received_hops`, `received_hops_bucket`, `reply_to_free_mail`, `nlp_html_text_ratio`). ");
        md.append("Compare this row with `Ablation v2: Full` to see how much of the real-data score is ");
        md.append("source/era separability rather than phishing semantics.\n");
        Files.writeString(output, md.toString(), StandardCharsets.UTF_8);
    }

    private static void row(StringBuilder md, String rq, String metric, String paper,
                            String offline, String comparable) {
        md.append("| ").append(rq).append(" | ").append(metric).append(" | ")
                .append(paper).append(" | ").append(offline).append(" | ")
                .append(comparable).append(" |\n");
    }

    private static long[] seeds(List<ExperimentResult> models) {
        if (models.isEmpty()) {
            return new long[]{42L, 100L, 2026L};
        }
        return models.get(0).getSeeds().stream().mapToLong(Long::longValue).toArray();
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
