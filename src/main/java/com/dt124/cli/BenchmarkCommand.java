package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.dataset.DataManifestService;
import com.dt124.dataset.LoadStatistics;
import com.dt124.extractor.ExtractionResult;
import com.dt124.ml.AblationStudyRunner;
import com.dt124.ml.AlphaResult;
import com.dt124.ml.AlphaSelection;
import com.dt124.ml.AlphaTuner;
import com.dt124.ml.ClassifierFactory;
import com.dt124.ml.ErrorAnalyzer;
import com.dt124.ml.ExperimentResult;
import com.dt124.ml.ModelBundle;
import com.dt124.ml.ModelExperimentRunner;
import com.dt124.ml.ModelStore;
import com.dt124.ml.ModelTrainer;
import com.dt124.ml.PairedEvaluationRunner;
import com.dt124.ml.PairedResult;
import com.dt124.ml.PaperReplicationService;
import com.dt124.ml.ReplicationReport;
import com.dt124.ml.StatisticalSignificanceTester;
import com.dt124.ml.TestResult;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.report.FinalReportWriter;
import com.dt124.report.ParserCoverageReport;
import com.dt124.util.CostMetrics;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * benchmark --mode synthetic|real|all [--max-benign N] [--max-phishing N] [--full]
 */
public final class BenchmarkCommand {

    public int run(Path root, AppConfig config, CliArgs args) throws Exception {
        String mode = args.get("mode", "synthetic");
        int maxBenign = args.has("full") ? 0 : args.getInt("max-benign", config.maxRealBenign);
        int maxPhishing = args.has("full") ? 0 : args.getInt("max-phishing", config.maxRealPhishing);
        Path baseOut = Path.of(args.get("out", config.finalReportDir));
        CliSupport support = new CliSupport(root, config);

        if ("all".equalsIgnoreCase(mode)) {
            int code = benchmarkOne("synthetic", support, config, baseOut.resolve("synthetic"), 0, 0);
            if (code != 0) {
                return code;
            }
            return benchmarkOne("real", support, config, baseOut.resolve("real"), maxBenign, maxPhishing);
        }
        return benchmarkOne(mode.toLowerCase(), support, config, baseOut, maxBenign, maxPhishing);
    }

    private static void writeDatasetManifest(Path outDir, String runId, String mode, Path root, AppConfig config,
                                              int maxBenign, int maxPhishing, int emails) throws Exception {
        List<DataManifestService.DatasetEntry> entries = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("runId", runId);
        extra.put("mode", mode);
        extra.put("parserCoverageFile", ParserCoverageReport.FILE_NAME);
        extra.put("emailsAfterDedup", emails);
        Map<String, Object> caps = new LinkedHashMap<>();
        caps.put("maxBenign", maxBenign);
        caps.put("maxPhishing", maxPhishing);
        caps.put("full", maxBenign == 0 && maxPhishing == 0);
        extra.put("caps", caps);
        if ("real".equalsIgnoreCase(mode)) {
            entries.add(new DataManifestService.DatasetEntry("enron-email-dataset",
                    root.resolve(config.realEnronTar), "enron_mail_20150507", "CMU Enron research use"));
            entries.add(new DataManifestService.DatasetEntry("phishing-pot",
                    root.resolve(config.realPhishingZip), "phishing_pot", "CC BY-NC 4.0"));
            extra.put("labelNoise", "All Phishing Pot messages are treated as phishing; label noise acknowledged.");
            extra.put("eraCaveat", "Enron (1999-2002) vs modern Phishing Pot is source/era-separated; "
                    + "see Era-Agnostic ablation and paper_mapping_table.md.");
        } else {
            entries.add(new DataManifestService.DatasetEntry("synthetic-v2",
                    root.resolve("data/samples_v2"), "seed=" + config.syntheticV2Seed, "synthetic (generated)"));
            extra.put("labelNoise", false);
            extra.put("note", "Synthetic corpus uses fictional .test domains only; no real personal data.");
        }
        new DataManifestService().writeJson(outDir.resolve("dataset_manifest.json"), entries, extra);
    }

    private int benchmarkOne(String mode, CliSupport support, AppConfig config, Path outDir,
                             int maxBenign, int maxPhishing) throws Exception {
        LoadStatistics stats = new LoadStatistics();
        long loadStart = System.nanoTime();
        List<ExtractionResult> results;
        if ("real".equals(mode)) {
            results = support.realResults(maxBenign, maxPhishing, stats);
        } else if ("synthetic".equals(mode)) {
            results = support.syntheticV2Results(stats);
        } else {
            System.err.println("[benchmark] unknown mode: " + mode);
            return 2;
        }
        long loadMillis = (System.nanoTime() - loadStart) / 1_000_000L;
        List<EmailFeatureRecord> records = CliSupport.records(results);
        if (!CliSupport.hasBothClasses(records)) {
            System.err.println("[benchmark] corpus must contain both benign and phishing messages");
            return 3;
        }

        String runId = UUID.randomUUID().toString();
        long seed = config.seeds.isEmpty() ? 42L : config.seeds.get(0);
        AlphaSelection selection = new AlphaTuner().select(records, config.alphaGrid, seed);
        double bestAlpha = selection.getBestAlpha();

        ModelExperimentRunner runner = new ModelExperimentRunner(config.folds, config.seedArray(),
                config.groupHoldoutFraction);
        List<ExperimentResult> models = runner.runAll(ClassifierFactory.allSeven(bestAlpha), records);
        List<ExperimentResult> ablation = new AblationStudyRunner(runner).runExpanded(records, bestAlpha);
        List<com.dt124.ml.ErrorCase> errors = new ErrorAnalyzer()
                .analyzeCases(ClassifierFactory.proposedV2(bestAlpha), records,
                        config.groupHoldoutFraction, seed);
        if (errors.isEmpty()) {
            errors = new ErrorAnalyzer().analyzeCases(ClassifierFactory.paperUrlOnly(), records,
                    config.groupHoldoutFraction, seed);
        }
        if (errors.isEmpty()) {
            errors = new ErrorAnalyzer().analyzeCases(ClassifierFactory.baseline(), records,
                    config.groupHoldoutFraction, seed);
        }

        PairedEvaluationRunner pairedRunner = new PairedEvaluationRunner(config.folds,
                config.seedArray(), config.groupHoldoutFraction);
        PairedResult baselinePaired = pairedRunner.run(ClassifierFactory.baseline(), records);
        PairedResult paperPaired = pairedRunner.run(ClassifierFactory.paperUrlOnly(), records);
        PairedResult v2Paired = pairedRunner.run(ClassifierFactory.proposedV2(bestAlpha), records);
        StatisticalSignificanceTester tester = new StatisticalSignificanceTester(config.statisticalAlpha);
        List<TestResult> tests = new ArrayList<>();
        tests.addAll(tester.compare(baselinePaired, paperPaired));
        tests.addAll(tester.compare(baselinePaired, v2Paired));
        tests.addAll(tester.compare(paperPaired, v2Paired));

        long trainMillis = baselinePaired.getTrainMillis() + paperPaired.getTrainMillis()
                + v2Paired.getTrainMillis();
        long inferenceMillis = baselinePaired.getInferenceMillis() + paperPaired.getInferenceMillis()
                + v2Paired.getInferenceMillis();
        CostMetrics cost = new CostMetrics(loadMillis, stats.getProcessingMillis(), records.size(),
                trainMillis, inferenceMillis);

        List<ExtractionResult> phishing = new ArrayList<>();
        for (ExtractionResult result : results) {
            if (result.getFeatureRecord().getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishing.add(result);
            }
        }
        ReplicationReport replication = new PaperReplicationService().replicate(phishing);

        ModelStore store = new ModelStore();
        ModelTrainer trainer = new ModelTrainer();
        ModelBundle v1Bundle = trainer.train(ClassifierFactory.proposedV1(), records, mode, seed);
        ModelBundle v2Bundle = trainer.train(ClassifierFactory.proposedV2(bestAlpha), records, mode, seed);
        store.save(support.getRoot().resolve(config.modelDir), "proposed_v1_" + mode, v1Bundle);
        store.save(support.getRoot().resolve(config.modelDir), "proposed_v2_" + mode, v2Bundle);

        new FinalReportWriter().write(outDir, mode, replication, models, ablation,
                selection.getSensitivity(), tests, errors, cost, bestAlpha, records);
        ParserCoverageReport.write(outDir, runId, mode, stats, config);
        writeDatasetManifest(outDir, runId, mode, support.getRoot(), config, maxBenign, maxPhishing, records.size());

        ExperimentResult best = models.stream()
                .max((a, b) -> {
                    int f1 = Double.compare(a.getF1().getMean(), b.getF1().getMean());
                    if (f1 != 0) {
                        return f1;
                    }
                    boolean aV2 = a.getModelName().contains("Proposed v2");
                    boolean bV2 = b.getModelName().contains("Proposed v2");
                    if (aV2 != bV2) {
                        return aV2 ? 1 : -1;
                    }
                    return Double.compare(a.getMcc().getMean(), b.getMcc().getMean());
                })
                .orElse(models.get(0));
        System.out.println();
        System.out.println("=== DT124 benchmark (" + mode + ") ===");
        System.out.println("Run ID          : " + runId);
        System.out.println("Emails          : " + records.size());
        System.out.println("Coverage        : " + String.format(java.util.Locale.ROOT, "%.2f%%",
                stats.getCoveragePercent()));
        System.out.println("Duplicates      : " + stats.getDuplicatesRemoved());
        System.out.println("Best alpha      : " + String.format(java.util.Locale.ROOT, "%.2f", bestAlpha));
        System.out.println("Best model      : " + best.getModelName());
        System.out.printf(java.util.Locale.ROOT, "Best F1         : %.4f%n", best.getF1().getMean());
        System.out.printf(java.util.Locale.ROOT, "Cost            : %.3f ms/email, %.0f emails/sec, load %.0f ms, peak %.1f MB%n",
                cost.getMsPerEmail(), cost.getEmailsPerSecond(), (double) cost.getLoadMillis(), cost.getPeakHeapMb());
        System.out.println("[benchmark] wrote reports for run " + runId);
        return 0;
    }
}
