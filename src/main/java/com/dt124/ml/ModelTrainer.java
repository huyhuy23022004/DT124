package com.dt124.ml;

import com.dt124.dataset.ArffBuilder;
import com.dt124.model.EmailFeatureRecord;
import weka.classifiers.Classifier;
import weka.core.Instances;

import java.util.List;

/**
 * Trains one model on a full labelled corpus and wraps it with the exact feature list used.
 */
public final class ModelTrainer {

    public ModelBundle train(ModelDefinition definition, List<EmailFeatureRecord> records,
                             String source, long seed) throws Exception {
        if (records == null || records.isEmpty()) {
            throw new IllegalArgumentException("Cannot train on an empty corpus");
        }
        Instances data = ArffBuilder.build(records, definition.getFeatures(),
                "dt124_" + definition.getName().replaceAll("[^A-Za-z0-9]+", "_"));
        Classifier classifier = definition.createClassifier(seed);
        classifier.buildClassifier(data);
        double alpha = classifier instanceof HybridScoringClassifier hybrid ? hybrid.getAlpha() : 0.0d;
        return new ModelBundle(definition.getName(), source, "expanded-v1",
                definition.getFeatures(), alpha, seed, classifier);
    }
}
