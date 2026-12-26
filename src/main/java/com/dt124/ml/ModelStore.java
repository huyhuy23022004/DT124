package com.dt124.ml;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import weka.core.SerializationHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Saves/loads a {@link ModelBundle} using Weka's Java serialization plus a human-readable JSON
 * sidecar. No network, no external model registry.
 */
public final class ModelStore {

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public Path save(Path modelDir, String baseName, ModelBundle bundle) throws Exception {
        Files.createDirectories(modelDir);
        Path modelFile = modelDir.resolve(baseName + ".model");
        Path jsonFile = modelDir.resolve(baseName + ".json");
        try (OutputStream out = Files.newOutputStream(modelFile)) {
            SerializationHelper.write(out, bundle);
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("name", bundle.getName());
        meta.put("source", bundle.getSource());
        meta.put("schemaVersion", bundle.getSchemaVersion());
        meta.put("features", bundle.getFeatures());
        meta.put("featureCount", bundle.getFeatureCount());
        meta.put("alpha", bundle.getAlpha());
        meta.put("seed", bundle.getSeed());
        meta.put("trainedAt", bundle.getTrainedAt());
        mapper.writeValue(jsonFile.toFile(), meta);
        return modelFile;
    }

    public ModelBundle load(Path modelFile) throws Exception {
        if (modelFile == null || !Files.isRegularFile(modelFile)) {
            throw new IOException("Model file not found: " + modelFile);
        }
        try (InputStream in = Files.newInputStream(modelFile)) {
            Object object = SerializationHelper.read(in);
            if (!(object instanceof ModelBundle bundle)) {
                throw new IOException("Not a DT124 ModelBundle: " + modelFile);
            }
            return bundle;
        }
    }
}
