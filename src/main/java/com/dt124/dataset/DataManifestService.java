package com.dt124.dataset;

import com.dt124.util.HashUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Produces a data manifest with provenance metadata and SHA-256 checksums for every input file, as
 * required by the data-management rules (section 4 of the requirements).
 */
public final class DataManifestService {

    public static final class DatasetEntry {
        private final String name;
        private final Path directory;
        private final String version;
        private final String license;

        public DatasetEntry(String name, Path directory, String version, String license) {
            this.name = name;
            this.directory = directory;
            this.version = version;
            this.license = license;
        }

        public String getName() {
            return name;
        }

        public Path getDirectory() {
            return directory;
        }

        public String getVersion() {
            return version;
        }

        public String getLicense() {
            return license;
        }
    }

    public void writeJson(Path output, List<DatasetEntry> entries, Map<String, Object> extra)
            throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        Map<String, Object> root = new java.util.LinkedHashMap<>();
        root.put("generatedAt", Instant.now().toString());
        root.put("algorithm", "SHA-256");
        root.putAll(extra == null ? Map.of() : extra);
        List<Map<String, Object>> datasets = new ArrayList<>();
        for (DatasetEntry entry : entries) {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("name", entry.name);
            item.put("version", entry.version);
            item.put("license", entry.license);
            item.put("present", Files.exists(entry.directory));
            if (Files.isRegularFile(entry.directory)) {
                item.put("sha256", hashFile(entry.directory));
                item.put("bytes", Files.size(entry.directory));
            } else if (Files.isDirectory(entry.directory)) {
                long files = 0;
                long bytes = 0;
                try (Stream<Path> stream = Files.walk(entry.directory)) {
                    List<Path> filesInDir = new ArrayList<>();
                    stream.filter(Files::isRegularFile).forEach(filesInDir::add);
                    for (Path path : filesInDir) {
                        files++;
                        bytes += Files.size(path);
                    }
                }
                item.put("fileCount", files);
                item.put("bytes", bytes);
            }
            datasets.add(item);
        }
        root.put("datasets", datasets);
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)
                .writeValue(output.toFile(), root);
    }

    public void writeManifest(Path output, List<DatasetEntry> entries) throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write("# DT124 Data Manifest");
            writer.newLine();
            writer.write("# generated: " + Instant.now());
            writer.newLine();
            writer.write("# algorithm: SHA-256");
            writer.newLine();
            writer.newLine();

            long grandTotalFiles = 0;
            long grandTotalBytes = 0;
            for (DatasetEntry entry : entries) {
                long files = 0;
                long bytes = 0;
                writer.write("[dataset] " + entry.name);
                writer.newLine();
                writer.write("version=" + entry.version);
                writer.newLine();
                writer.write("license=" + entry.license);
                writer.newLine();
                writer.write("directory=" + entry.directory);
                writer.newLine();
                if (!Files.isDirectory(entry.directory)) {
                    writer.write("status=NOT_PRESENT");
                    writer.newLine();
                    writer.newLine();
                    continue;
                }
                List<Path> filesInDir = new ArrayList<>();
                try (Stream<Path> stream = Files.walk(entry.directory)) {
                    stream.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(Path::toString))
                            .forEach(filesInDir::add);
                }
                for (Path file : filesInDir) {
                    String hash = hashFile(file);
                    String relative = entry.directory.relativize(file).toString().replace('\\', '/');
                    writer.write(hash + "  " + relative);
                    writer.newLine();
                    files++;
                    bytes += Files.size(file);
                }
                writer.write("file_count=" + files);
                writer.newLine();
                writer.write("total_bytes=" + bytes);
                writer.newLine();
                writer.newLine();
                grandTotalFiles += files;
                grandTotalBytes += bytes;
            }
            writer.write("[summary] files=" + grandTotalFiles + " bytes=" + grandTotalBytes);
            writer.newLine();
        }
    }

    private String hashFile(Path file) {
        try {
            return HashUtil.sha256Hex(file);
        } catch (IOException e) {
            return "ERROR";
        }
    }
}
