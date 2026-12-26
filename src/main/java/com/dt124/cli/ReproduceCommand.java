package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.dataset.LoadStatistics;
import com.dt124.extractor.ExtractionResult;
import com.dt124.ml.PaperReplicationService;
import com.dt124.ml.ReplicationReport;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.report.CsvReportWriter;
import com.dt124.report.FinalReportWriter;
import com.dt124.report.JsonReportWriter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * reproduce --mode synthetic|real|all
 */
public final class ReproduceCommand {

    public int run(Path root, AppConfig config, CliArgs args) throws Exception {
        String mode = args.get("mode", "synthetic");
        int maxBenign = args.has("full") ? 0 : args.getInt("max-benign", config.maxRealBenign);
        int maxPhishing = args.has("full") ? 0 : args.getInt("max-phishing", config.maxRealPhishing);
        Path baseOut = Path.of(args.get("out", config.finalReportDir));
        CliSupport support = new CliSupport(root, config);

        if ("all".equalsIgnoreCase(mode)) {
            int code = reproduceOne("synthetic", support, config, baseOut.resolve("synthetic"), 0, 0);
            if (code != 0) {
                return code;
            }
            return reproduceOne("real", support, config, baseOut.resolve("real"), maxBenign, maxPhishing);
        }
        return reproduceOne(mode.toLowerCase(), support, config, baseOut, maxBenign, maxPhishing);
    }

    private int reproduceOne(String mode, CliSupport support, AppConfig config, Path outDir,
                             int maxBenign, int maxPhishing) throws Exception {
        LoadStatistics stats = new LoadStatistics();
        List<ExtractionResult> results;
        if ("real".equals(mode)) {
            results = support.realResults(maxBenign, maxPhishing, stats);
        } else if ("synthetic".equals(mode)) {
            results = support.syntheticV1Results(stats);
        } else {
            System.err.println("[reproduce] unknown mode: " + mode);
            return 2;
        }
        List<ExtractionResult> phishing = new ArrayList<>();
        for (ExtractionResult result : results) {
            if (result.getFeatureRecord().getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishing.add(result);
            }
        }
        ReplicationReport report = new PaperReplicationService().replicate(phishing);
        Files.createDirectories(outDir);
        new CsvReportWriter().writeReplication(outDir.resolve("replication.csv"), report);
        new CsvReportWriter().writeTldDistribution(outDir.resolve("tld_distribution.csv"), report.getTldCounts());
        new JsonReportWriter().writeReplication(outDir.resolve("replication.json"), report);
        FinalReportWriter.writePaperMapping(outDir.resolve("paper_mapping_table.md"), report);

        System.out.println();
        System.out.println("=== DT124 reproduce (" + mode + ") ===");
        System.out.println("Emails analysed : " + report.getEmailsAnalysed());
        System.out.println("Unique hosts    : " + report.getUniqueDomains());
        System.out.printf(java.util.Locale.ROOT, "Valid TLS proxy : %.2f%%%n", report.getValidTlsPercent());
        System.out.printf(java.util.Locale.ROOT, "Free-hosting    : %.2f%%%n", report.getFreeHostingPercent());
        System.out.printf(java.util.Locale.ROOT, "Brand + hyphen  : %.2f%%%n", report.getBrandHyphenPercent());
        System.out.printf(java.util.Locale.ROOT, "Subdomain       : %.2f%%%n", report.getSubdomainPhishingPercent());
        System.out.println("Coverage        : " + String.format(java.util.Locale.ROOT, "%.2f%%",
                stats.getCoveragePercent()) + " (" + stats.getParsedOk() + "/" + stats.getTotalFiles() + ")");
        System.out.println("Duplicates      : " + stats.getDuplicatesRemoved());
        System.out.println("[reproduce] wrote " + outDir);
        return 0;
    }
}
