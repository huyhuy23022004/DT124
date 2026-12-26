package com.dt124.ml;

import weka.classifiers.Classifier;

import java.io.Serializable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Persisted classifier plus the exact feature schema and hybrid configuration used to train it.
 * Keeping this metadata with the model prevents silently scoring with the wrong feature layout.
 */
public final class ModelBundle implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String name;
    private final String source;
    private final String schemaVersion;
    private final List<String> features;
    private final double alpha;
    private final long seed;
    private final String trainedAt;
    private final Classifier classifier;

    public ModelBundle(String name, String source, String schemaVersion, List<String> features,
                       double alpha, long seed, Classifier classifier) {
        this.name = name == null ? "model" : name;
        this.source = source == null ? "unknown" : source;
        this.schemaVersion = schemaVersion == null ? "expanded-v1" : schemaVersion;
        this.features = new ArrayList<>(features);
        this.alpha = alpha;
        this.seed = seed;
        this.trainedAt = Instant.now().toString();
        this.classifier = classifier;
    }

    public String getName() {
        return name;
    }

    public String getSource() {
        return source;
    }

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public List<String> getFeatures() {
        return new ArrayList<>(features);
    }

    public int getFeatureCount() {
        return features.size();
    }

    public double getAlpha() {
        return alpha;
    }

    public long getSeed() {
        return seed;
    }

    public String getTrainedAt() {
        return trainedAt;
    }

    public Classifier getClassifier() {
        return classifier;
    }
}
