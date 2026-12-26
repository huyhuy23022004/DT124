package com.dt124.cli;

import com.dt124.config.AppConfig;
import com.dt124.ml.FeatureSchema;
import com.dt124.ml.ModelBundle;
import com.dt124.ml.ModelStore;
import com.dt124.testutil.EmlFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import weka.classifiers.AbstractClassifier;
import weka.core.Instance;
import weka.core.Instances;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliCommandsTest {

    @Test
    void scanFileWritesJsonReport(@TempDir Path dir) throws Exception {
        Path model = fixtureModel(dir.resolve("models"), "cli-unit", 0.75d);
        Path eml = dir.resolve("sample.eml");
        Files.writeString(eml, EmlFixtures.PHISHING_EML);
        Path out = dir.resolve("report.json");

        int code = new ScanFileCommand().run(dir, new AppConfig(), new CliArgs(new String[]{
                "--input", eml.toString(), "--out", out.toString(), "--model", model.toString()
        }));

        assertEquals(0, code);
        assertTrue(Files.isRegularFile(out));
        var report = new ObjectMapper().readTree(out.toFile());
        assertEquals("PHISHING", report.get("classification").asText());
        assertEquals(0.50d, report.get("threshold").asDouble());
    }

    @Test
    void scanDirWritesSummaryCsv(@TempDir Path dir) throws Exception {
        Path model = fixtureModel(dir.resolve("models"), "cli-unit", 0.25d);
        Path input = dir.resolve("inbox");
        Files.createDirectories(input);
        Files.writeString(input.resolve("benign.eml"), EmlFixtures.BENIGN_EML);
        Files.writeString(input.resolve("phishing.eml"), EmlFixtures.PHISHING_EML);
        Path out = dir.resolve("summary.csv");

        int code = new ScanDirCommand().run(dir, new AppConfig(), new CliArgs(new String[]{
                "--input", input.toString(), "--out", out.toString(), "--model", model.toString()
        }));

        assertEquals(0, code);
        assertTrue(Files.isRegularFile(out));
        String csv = Files.readString(out);
        assertTrue(csv.contains("file,prediction"));
        assertTrue(csv.contains("benign.eml"));
        assertTrue(csv.contains("phishing.eml"));
        assertEquals(2, Files.readAllLines(out).stream().skip(1).filter(row -> row.contains(",BENIGN,")).count());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    void bothCommandsUseInclusiveThresholdAndExistingDefault(int position, @TempDir Path dir) throws Exception {
        double score = switch (position) {
            case -1 -> Math.nextDown(0.50d);
            case 1 -> Math.nextUp(0.50d);
            default -> 0.50d;
        };
        String expected = position < 0 ? "BENIGN" : "PHISHING";
        AppConfig config = new AppConfig();
        fixtureModel(dir.resolve(config.modelDir), "proposed_v2_synthetic", score);
        Path inbox = Files.createDirectory(dir.resolve("inbox"));
        Path input = Files.writeString(inbox.resolve("sample.eml"), EmlFixtures.BENIGN_EML);
        Path json = dir.resolve("report.json");
        Path csv = dir.resolve("summary.csv");
        assertEquals(0, scan(dir, config, false, input, json, null));
        assertEquals(0, scan(dir, config, true, inbox, csv, null));
        var report = new ObjectMapper().readTree(json.toFile());
        assertEquals(0.50d, report.get("threshold").asDouble());
        assertEquals(score, report.get("hybrid_score").asDouble());
        assertEquals(expected, report.get("classification").asText());
        assertTrue(Files.readAllLines(csv).get(1).contains("," + expected + ","));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "directory", "corrupt", "default"})
    void invalidModelsFailWithoutWritingAnything(String kind, @TempDir Path dir) throws Exception {
        AppConfig config = new AppConfig();
        config.regenerateSamples = true;
        Path inbox = Files.createDirectory(dir.resolve("inbox"));
        Path input = Files.writeString(inbox.resolve("sample.eml"), EmlFixtures.BENIGN_EML);
        Path explicit = switch (kind) {
            case "directory" -> Files.createDirectory(dir.resolve("not-a-file"));
            case "corrupt" -> Files.writeString(dir.resolve("corrupt.model"), "invalid fixture serialization");
            case "default" -> null;
            default -> dir.resolve("absent.model");
        };
        Path existingDefault = explicit == null ? null
                : fixtureModel(dir.resolve(config.modelDir), "proposed_v2_synthetic", 0.25d);
        Path sidecar = dir.resolve(config.modelDir).resolve("proposed_v2_synthetic.json");
        byte[] bundleBefore = existingDefault == null ? null : Files.readAllBytes(existingDefault);
        byte[] sidecarBefore = existingDefault == null ? null : Files.readAllBytes(sidecar);
        List<Path> before = filesAndDirectories(dir);
        Path json = dir.resolve("untouched/report.json");
        Path csv = dir.resolve("untouched/summary.csv");

        ByteArrayOutputStream diagnostics = new ByteArrayOutputStream();
        PrintStream originalError = System.err;
        try (PrintStream capture = new PrintStream(diagnostics, true, StandardCharsets.UTF_8)) {
            System.setErr(capture);
            assertEquals(4, scan(dir, config, false, input, json, explicit));
            assertEquals(4, scan(dir, config, true, inbox, csv, explicit));
        } finally {
            System.setErr(originalError);
        }
        String message = diagnostics.toString(StandardCharsets.UTF_8);
        assertTrue(message.lines().anyMatch(line -> line.startsWith("[scan-file]") && line.contains("--model")));
        assertTrue(message.lines().anyMatch(line -> line.startsWith("[scan-dir]") && line.contains("--model")));
        assertTrue(message.contains(switch (kind) {
            case "default" -> "Default model";
            case "corrupt" -> "Cannot load";
            default -> "not a regular file";
        }));
        assertEquals(before, filesAndDirectories(dir));
        assertFalse(Files.exists(dir.resolve("data/samples_v2")));
        if (existingDefault != null) {
            assertArrayEquals(bundleBefore, Files.readAllBytes(existingDefault));
            assertArrayEquals(sidecarBefore, Files.readAllBytes(sidecar));
        }
    }

    private static int scan(Path root, AppConfig config, boolean directory,
                            Path input, Path output, Path model) throws Exception {
        List<String> args = new ArrayList<>(List.of("--input", input.toString(), "--out", output.toString()));
        if (model != null) {
            args.add("--model");
            args.add(model.toString());
        }
        CliArgs cli = new CliArgs(args.toArray(String[]::new));
        return directory ? new ScanDirCommand().run(root, config, cli) : new ScanFileCommand().run(root, config, cli);
    }

    private static List<Path> filesAndDirectories(Path dir) throws Exception {
        try (var paths = Files.walk(dir)) {
            return paths.sorted().toList();
        }
    }

    private static Path fixtureModel(Path dir, String name, double score) throws Exception {
        ModelBundle bundle = new ModelBundle("CLI fixture", "test", "expanded-v1",
                FeatureSchema.BASELINE, 0.0d, 42, new FixedScoreClassifier(score));
        return new ModelStore().save(dir, name, bundle);
    }

    private static final class FixedScoreClassifier extends AbstractClassifier {
        private static final long serialVersionUID = 1L;
        private final double score;

        private FixedScoreClassifier(double score) {
            this.score = score;
        }

        @Override
        public void buildClassifier(Instances data) {
            throw new AssertionError("Scan must use the existing model without fitting");
        }

        @Override
        public double[] distributionForInstance(Instance instance) {
            return new double[]{1.0d - score, score};
        }
    }
}
