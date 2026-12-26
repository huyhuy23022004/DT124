package com.dt124.ml;

import com.dt124.model.EmailFeatureRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Explicit leakage audit for the group-disjoint evaluation split.
 */
public final class LeakageAuditService {

    public Map<String, Object> audit(List<EmailFeatureRecord> records, HoldoutEvaluation evaluation) {
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("trainCount", evaluation.getFitIndices().size());
        audit.put("valCount", evaluation.getValidationIndices().size());
        audit.put("testCount", evaluation.getTestIndices().size());

        Set<String> trainHashes = hashes(records, evaluation.getFitIndices());
        Set<String> testHashes = hashes(records, evaluation.getTestIndices());
        Set<String> trainGroups = groups(records, evaluation.getFitIndices());
        Set<String> testGroups = groups(records, evaluation.getTestIndices());

        Set<String> hashOverlap = new HashSet<>(trainHashes);
        hashOverlap.retainAll(testHashes);
        Set<String> groupOverlap = new HashSet<>(trainGroups);
        groupOverlap.retainAll(testGroups);

        audit.put("sha256OverlapTrainTest", hashOverlap.size());
        audit.put("groupOverlapTrainTest", groupOverlap.size());
        audit.put("yearFeatureIncluded", FeatureSchema.EXPANDED.stream()
                .anyMatch(feature -> feature.toLowerCase(java.util.Locale.ROOT).contains("year")));
        audit.put("sourceCorpusFeatureIncluded", FeatureSchema.EXPANDED.stream()
                .anyMatch(feature -> {
                    String normalized = feature.toLowerCase(java.util.Locale.ROOT);
                    return normalized.contains("source") || normalized.contains("corpus");
                }));
        audit.put("trainGroups", trainGroups.size());
        audit.put("testGroups", testGroups.size());
        audit.put("hashAlgorithm", "SHA-256");
        return audit;
    }

    public void write(Path output, List<EmailFeatureRecord> records, HoldoutEvaluation evaluation)
            throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT)
                .writeValue(output.toFile(), audit(records, evaluation));
    }

    private static Set<String> hashes(List<EmailFeatureRecord> records, List<Integer> indices) {
        Set<String> values = new HashSet<>();
        for (int index : indices) {
            if (index >= 0 && index < records.size()) {
                values.add(records.get(index).getContentKey());
            }
        }
        return values;
    }

    private static Set<String> groups(List<EmailFeatureRecord> records, List<Integer> indices) {
        Set<String> values = new HashSet<>();
        for (int index : indices) {
            if (index >= 0 && index < records.size()) {
                values.add(records.get(index).getGroupKey());
            }
        }
        return values;
    }
}