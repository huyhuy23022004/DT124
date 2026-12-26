package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.dataset.ArffBuilder;
import com.dt124.dataset.DatasetLoader;
import com.dt124.dataset.Deduplicator;
import com.dt124.dataset.LoadStatistics;
import com.dt124.dataset.RealCorpusLoader;
import com.dt124.dataset.SyntheticEmailGenerator;
import com.dt124.dataset.SyntheticEmailGeneratorV2;
import com.dt124.extractor.EmailFeatureExtractor;
import com.dt124.extractor.ExtractionResult;
import com.dt124.extractor.SafeIndicatorRuleEngine;
import com.dt124.ml.ModelBundle;
import com.dt124.ml.ModelStore;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.parser.OfflineEmlParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import weka.core.Instance;
import weka.core.Instances;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared wiring for the CLI commands: config, rules, models and corpus loading.
 */
public final class CliSupport {

    static final double SCAN_THRESHOLD = 0.50d;
    static final String DEFAULT_SCAN_MODEL = "proposed_v2_synthetic.model";

    private final Path root;
    private final AppConfig config;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public CliSupport(Path root, AppConfig config) {
        this.root = root;
        this.config = config;
    }

    public Path getRoot() {
        return root;
    }

    public AppConfig getConfig() {
        return config;
    }

    public SafeIndicatorRuleEngine rules() {
        return new SafeIndicatorRuleEngine(root.resolve(config.rulesPath));
    }

    public ModelBundle loadScanModel(String explicitModel) throws IOException {
        Path modelFile;
        try {
            modelFile = explicitModel == null ? root.resolve(config.modelDir).resolve(DEFAULT_SCAN_MODEL)
                    : Path.of(explicitModel);
        } catch (InvalidPathException e) {
            throw new IOException("Invalid --model path.", e);
        }
        if (!Files.isRegularFile(modelFile)) {
            String message = explicitModel == null
                    ? "Default model " + DEFAULT_SCAN_MODEL + " is missing or not a regular file."
                    : "The --model file is missing or not a regular file.";
            throw new IOException(message + " Select an existing DT124 bundle with --model <file.model>.");
        }
        try {
            ModelBundle bundle = new ModelStore().load(modelFile);
            if (bundle.getClassifier() == null) {
                throw new IOException("Model bundle has no classifier.");
            }
            return bundle;
        } catch (Exception e) {
            throw new IOException("Cannot load the DT124 model (" + e.getClass().getSimpleName()
                    + "). Select a readable DT124 bundle with --model <file.model>.", e);
        }
    }

    static String scanLabel(double score) {
        return score >= SCAN_THRESHOLD ? "PHISHING" : "BENIGN";
    }

    public List<ExtractionResult> syntheticV2Results(LoadStatistics stats) throws Exception {
        Path samples = root.resolve("data/samples_v2");
        Path benign = samples.resolve("benign");
        Path phishing = samples.resolve("phishing");
        if (config.regenerateSamples || !Files.isDirectory(benign) || !Files.isDirectory(phishing)
                || isEmpty(benign) || isEmpty(phishing)) {
            new SyntheticEmailGeneratorV2(config.syntheticV2Seed)
                    .generate(benign, phishing, config.benignCount, config.phishingCount);
        }
        return loadDirectories(benign, phishing, "synthetic-v2", stats);
    }

    public List<ExtractionResult> syntheticV1Results(LoadStatistics stats) throws Exception {
        Path samples = root.resolve(config.samplesDir);
        Path benign = samples.resolve("benign");
        Path phishing = samples.resolve("phishing");
        if (config.regenerateSamples || !Files.isDirectory(benign) || !Files.isDirectory(phishing)
                || isEmpty(benign) || isEmpty(phishing)) {
            new SyntheticEmailGenerator(config.generatorSeed)
                    .generate(benign, phishing, config.benignCount, config.phishingCount);
        }
        return loadDirectories(benign, phishing, "synthetic-v1", stats);
    }

    public List<ExtractionResult> realResults(int maxBenign, int maxPhishing, LoadStatistics stats)
            throws Exception {
        SafeIndicatorRuleEngine rules = rules();
        OfflineEmlParser parser = new OfflineEmlParser();
        RealCorpusLoader loader = new RealCorpusLoader(parser, rules);
        List<ExtractionResult> results = new ArrayList<>();
        Path enron = root.resolve(config.realEnronTar);
        if (Files.isRegularFile(enron)) {
            results.addAll(loader.loadEnronTarGz(enron, maxBenign, stats));
        }
        Path zip = root.resolve(config.realPhishingZip);
        if (Files.isRegularFile(zip)) {
            results.addAll(loader.loadPhishingZip(zip, maxPhishing, stats));
        }
        Path dir = root.resolve(config.realPhishingDir);
        if (Files.isDirectory(dir)) {
            results.addAll(loader.loadPhishingDir(dir, maxPhishing, stats));
        }
        if (results.isEmpty()) {
            throw new IOException("No real corpus loaded. Expected "
                    + config.realEnronTar + " and/or " + config.realPhishingZip);
        }
        deduplicate(results, stats);
        return results;
    }

    public List<ExtractionResult> loadDirectories(Path benignDir, Path phishingDir, String corpus,
                                                  LoadStatistics stats) throws Exception {
        SafeIndicatorRuleEngine rules = rules();
        OfflineEmlParser parser = new OfflineEmlParser();
        DatasetLoader benignLoader = new DatasetLoader(parser,
                new EmailFeatureExtractor(rules, corpus + "-benign", EmailFeatureRecord.LABEL_BENIGN));
        DatasetLoader phishingLoader = new DatasetLoader(parser,
                new EmailFeatureExtractor(rules, corpus + "-phishing", EmailFeatureRecord.LABEL_PHISHING));
        List<ExtractionResult> results = new ArrayList<>();
        results.addAll(benignLoader.load(benignDir, corpus + "-benign",
                EmailFeatureRecord.LABEL_BENIGN, true, 0, stats));
        results.addAll(phishingLoader.load(phishingDir, corpus + "-phishing",
                EmailFeatureRecord.LABEL_PHISHING, true, 0, stats));
        deduplicate(results, stats);
        return results;
    }

    private static void deduplicate(List<ExtractionResult> results, LoadStatistics stats) {
        int before = results.size();
        int removed = new Deduplicator().deduplicate(results);
        if (stats != null) {
            stats.recordDeduplication(before, removed, results.size());
        }
    }

    public static List<EmailFeatureRecord> records(List<ExtractionResult> results) {
        List<EmailFeatureRecord> records = new ArrayList<>();
        for (ExtractionResult result : results) {
            records.add(result.getFeatureRecord());
        }
        return records;
    }

    public static boolean hasBothClasses(List<EmailFeatureRecord> records) {
        boolean benign = false;
        boolean phishing = false;
        for (EmailFeatureRecord record : records) {
            if (record.getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishing = true;
            } else {
                benign = true;
            }
        }
        return benign && phishing;
    }

    public static Instance instanceFor(ModelBundle bundle, EmailFeatureRecord record) {
        Instances data = ArffBuilder.build(List.of(record), bundle.getFeatures(), "dt124_scan");
        data.setClassIndex(data.numAttributes() - 1);
        return data.instance(0);
    }

    public void writeJson(Path output, Object value) throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        mapper.writeValue(output.toFile(), value);
    }

    private static boolean isEmpty(Path dir) {
        try (var stream = Files.list(dir)) {
            return stream.findAny().isEmpty();
        } catch (IOException e) {
            return true;
        }
    }
}
