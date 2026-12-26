package com.dt124.ml;

import weka.classifiers.bayes.NaiveBayes;
import weka.classifiers.functions.Logistic;
import weka.classifiers.meta.AdaBoostM1;
import weka.classifiers.trees.J48;
import weka.classifiers.trees.RandomForest;

import java.util.List;

/**
 * Factory for the three models compared in the experiments:
 * <ol>
 *   <li><b>Baseline</b> - Naive Bayes over the minimal keyword/URL feature set.</li>
 *   <li><b>Paper URL-Only Variant</b> - Random Forest over the tyag020 URL/domain features only.</li>
 *   <li><b>Proposed Full Model</b> - the weighted hybrid Random Forest + rule score over all
 *       four feature groups.</li>
 * </ol>
 */
public final class ClassifierFactory {

    private ClassifierFactory() {
    }

    public static ModelDefinition baseline() {
        return new ModelDefinition(
                "Baseline (NaiveBayes)",
                "Naive Bayes on keyword + url_count + subject_len only",
                FeatureSchema.BASELINE,
                seed -> new NaiveBayes());
    }

    public static ModelDefinition baselineLogistic() {
        return new ModelDefinition(
                "Baseline-LR (Logistic)",
                "Logistic regression on keyword + url_count + subject_len only",
                FeatureSchema.BASELINE,
                seed -> new Logistic());
    }

    public static ModelDefinition paperUrlOnly() {
        return new ModelDefinition(
                "Paper URL-Only (RandomForest)",
                "Random Forest over tyag020 URL/domain features only",
                FeatureSchema.PAPER_URL,
                seed -> {
                    RandomForest forest = new RandomForest();
                    forest.setNumIterations(150);
                    forest.setSeed((int) seed);
                    return forest;
                });
    }

    public static ModelDefinition proposedFull() {
        return new ModelDefinition(
                "Proposed v1 (RF + Rule)",
                "Weighted hybrid RandomForest + rule score over the legacy 30-feature schema",
                FeatureSchema.ALL,
                seed -> {
                    HybridScoringClassifier classifier = new HybridScoringClassifier();
                    classifier.setSeed((int) seed);
                    classifier.setAlpha(0.35d);
                    return classifier;
                });
    }

    public static ModelDefinition proposedV1() {
        return proposedFull();
    }

    public static ModelDefinition proposedV2(double alpha) {
        return new ModelDefinition(
                "Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)",
                "Tuned hybrid over the 45-feature expanded schema (typosquatting, IDN, GSB risk, NLP, auth risk)",
                FeatureSchema.EXPANDED,
                seed -> {
                    HybridScoringClassifier classifier = new HybridScoringClassifier();
                    classifier.setSeed((int) seed);
                    classifier.setAlpha(alpha);
                    return classifier;
                });
    }

    public static ModelDefinition j48() {
        return new ModelDefinition(
                "J48 (Expanded Features)",
                "J48 decision tree over the expanded 45-feature schema",
                FeatureSchema.EXPANDED,
                seed -> new J48());
    }

    public static ModelDefinition adaboost() {
        return new ModelDefinition(
                "AdaBoostM1 (Expanded Features)",
                "AdaBoostM1 over the expanded 45-feature schema",
                FeatureSchema.EXPANDED,
                seed -> {
                    AdaBoostM1 classifier = new AdaBoostM1();
                    classifier.setClassifier(new J48());
                    classifier.setSeed((int) seed);
                    return classifier;
                });
    }

    public static List<ModelDefinition> allThree() {
        return List.of(baseline(), paperUrlOnly(), proposedFull());
    }

    public static List<ModelDefinition> allSeven(double alpha) {
        return List.of(baseline(), baselineLogistic(), paperUrlOnly(),
                proposedFull(), proposedV2(alpha), j48(), adaboost());
    }
}
