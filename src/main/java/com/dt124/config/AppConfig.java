package com.dt124.config;

import com.dt124.util.HashUtil;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Experiment configuration, loaded from {@code configs/experiment_config.json} when present.
 * Sensible defaults are used otherwise so the demo always runs.
 */
public final class AppConfig {

    public List<Integer> seeds = new ArrayList<>(List.of(42, 100, 2026));
    public int folds = 5;
    public int benignCount = 250;
    public int phishingCount = 250;
    public long generatorSeed = 20260101L;
    public double groupHoldoutFraction = 0.3d;
    public int maxEnronFiles = 0;
    public String samplesDir = "data/samples";
    public String enronDir = "data/raw/enron";
    public String phishingDir = "data/raw/phishing_eml";
    public String artifactsDir = "artifacts";
    public String rulesPath = "rules/safe_indicators.yar";
    public String manifestPath = "data/manifests/checksums_sha256.txt";
    public boolean regenerateSamples = false;

    public String realEnronTar = "data/raw/enron_mail_20150507.tar.gz";
    public String realPhishingZip = "data/raw/phishing_pot.zip";
    public String realPhishingDir = "data/raw/phishing_real";
    public int maxRealBenign = 2000;
    public int maxRealPhishing = 2000;
    public List<Double> alphaGrid = new ArrayList<>(List.of(0.0d, 0.1d, 0.2d, 0.3d, 0.4d, 0.5d));
    public double defaultAlpha = 0.35d;
    public String modelDir = "artifacts/models";
    public String finalReportDir = "artifacts/final_report";
    public long syntheticV2Seed = 20260202L;
    public boolean anonymizeArtifacts = true;
    public double statisticalAlpha = 0.05d;

    private String source = "built-in defaults";
    private String sourceSha256;

    public static AppConfig load(Path path) {
        AppConfig config = new AppConfig();
        if (path != null && Files.isRegularFile(path)) {
            try {
                ObjectMapper mapper = new ObjectMapper();
                byte[] input = Files.readAllBytes(path);
                config = mapper.readValue(input, AppConfig.class);
                config.source = "JSON config file";
                config.sourceSha256 = HashUtil.sha256Hex(input);
            } catch (IOException e) {
                System.err.println("[config] Could not load the JSON config. Using built-in defaults.");
                config = new AppConfig();
            }
        }
        if (config.seeds == null || config.seeds.isEmpty()) {
            config.seeds = new ArrayList<>(List.of(42, 100, 2026));
        }
        if (config.folds < 2) {
            config.folds = 5;
        }
        if (config.alphaGrid == null || config.alphaGrid.isEmpty()) {
            config.alphaGrid = new ArrayList<>(List.of(0.0d, 0.1d, 0.2d, 0.3d, 0.4d, 0.5d));
        }
        if (config.maxRealBenign < 0) {
            config.maxRealBenign = 2000;
        }
        if (config.maxRealPhishing < 0) {
            config.maxRealPhishing = 2000;
        }
        if (config.modelDir == null || config.modelDir.isBlank()) {
            config.modelDir = "artifacts/models";
        }
        if (config.finalReportDir == null || config.finalReportDir.isBlank()) {
            config.finalReportDir = "artifacts/final_report";
        }
        return config;
    }

    public String source() {
        return source;
    }

    public String sourceSha256() {
        return sourceSha256;
    }

    public long[] seedArray() {
        long[] array = new long[seeds.size()];
        for (int i = 0; i < seeds.size(); i++) {
            array[i] = seeds.get(i);
        }
        return array;
    }
}
