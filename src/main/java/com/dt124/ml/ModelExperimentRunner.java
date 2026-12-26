package com.dt124.ml;

import com.dt124.dataset.ArffBuilder;
import com.dt124.dataset.GroupBasedSplitter;
import com.dt124.model.EmailFeatureRecord;
import weka.classifiers.Classifier;
import weka.classifiers.Evaluation;
import weka.core.Instances;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Runs the controlled experiment matrix: cross-validation over fixed seeds plus a group-disjoint
 * holdout with a validation-locked threshold and calibration diagnostics.
 */
public final class ModelExperimentRunner {

    private static final Logger LOG = Logger.getLogger(ModelExperimentRunner.class.getName());
    private static final double INNER_VALIDATION_FRACTION = 0.25d;

    private final int folds;
    private final long[] seeds;
    private final double groupHoldoutFraction;

    public ModelExperimentRunner(int folds, long[] seeds, double groupHoldoutFraction) {
        this.folds = folds;
        this.seeds = seeds.clone();
        this.groupHoldoutFraction = groupHoldoutFraction;
    }

    public List<ExperimentResult> runAll(List<ModelDefinition> models, List<EmailFeatureRecord> records) {
        List<ExperimentResult> results = new ArrayList<>();
        for (ModelDefinition model : models) {
            results.add(run(model, records));
        }
        return results;
    }

    public ExperimentResult run(ModelDefinition model, List<EmailFeatureRecord> records) {
        Instances data = ArffBuilder.build(records, model.getFeatures(), "dt124_" + sanitize(model.getName()));
        int positiveIndex = data.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);

        List<Long> seedList = new ArrayList<>();
        List<Metrics> perSeed = new ArrayList<>();

        for (long seed : seeds) {
            seedList.add(seed);
            try {
                Classifier classifier = model.createClassifier(seed);
                Evaluation evaluation = new Evaluation(data);
                evaluation.crossValidateModel(classifier, data, folds, new Random(seed));
                perSeed.add(Metrics.fromEvaluation(evaluation, positiveIndex));
            } catch (Exception e) {
                LOG.warning("Model " + model.getName() + " seed " + seed + " failed: " + e.getMessage());
                perSeed.add(Metrics.empty());
            }
        }

        long seed = seeds.length > 0 ? seeds[0] : 42L;
        HoldoutEvaluation holdout = evaluateGroupHoldout(model, records, seed);
        return new ExperimentResult(model.getName(), model.getDescription(),
                model.getFeatures().size(), seedList, perSeed,
                holdout == null ? null : holdout.getLockedMetrics(), holdout);
    }

    private HoldoutEvaluation evaluateGroupHoldout(ModelDefinition model, List<EmailFeatureRecord> records,
                                                   long seed) {
        try {
            GroupBasedSplitter splitter = new GroupBasedSplitter();
            GroupBasedSplitter.Split outer = splitter.splitStratified(records, groupHoldoutFraction, seed);
            if (outer.getTrainIndices().isEmpty() || outer.getTestIndices().isEmpty()) {
                return null;
            }
            List<EmailFeatureRecord> trainRecords = select(records, outer.getTrainIndices());
            List<EmailFeatureRecord> testRecords = select(records, outer.getTestIndices());

            GroupBasedSplitter.Split inner = splitter.splitStratified(
                    trainRecords, INNER_VALIDATION_FRACTION, seed + 17L);
            List<Integer> fitIndices = new ArrayList<>();
            List<Integer> validationIndices = new ArrayList<>();
            List<EmailFeatureRecord> fitRecords = new ArrayList<>();
            List<EmailFeatureRecord> validationRecords = new ArrayList<>();
            if (!inner.getTrainIndices().isEmpty() && !inner.getTestIndices().isEmpty()
                    && hasBothClasses(trainRecords, inner.getTrainIndices())
                    && hasBothClasses(trainRecords, inner.getTestIndices())) {
                for (int index : inner.getTrainIndices()) {
                    fitIndices.add(outer.getTrainIndices().get(index));
                    fitRecords.add(trainRecords.get(index));
                }
                for (int index : inner.getTestIndices()) {
                    validationIndices.add(outer.getTrainIndices().get(index));
                    validationRecords.add(trainRecords.get(index));
                }
            } else {
                fitIndices.addAll(outer.getTrainIndices());
                fitRecords.addAll(trainRecords);
            }

            double lockedThreshold = 0.5d;
            if (!validationRecords.isEmpty()) {
                Instances fitData = ArffBuilder.build(fitRecords, model.getFeatures(), "dt124_threshold_fit");
                Instances validationData = ArffBuilder.build(validationRecords, model.getFeatures(),
                        "dt124_threshold_validation");
                Classifier thresholdModel = model.createClassifier(seed);
                thresholdModel.buildClassifier(fitData);
                int positive = validationData.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
                List<Double> validationProbabilities = probabilities(thresholdModel, validationData, positive);
                List<Integer> validationActual = labels(validationData);
                lockedThreshold = chooseThreshold(validationActual, validationProbabilities);
            }

            Instances train = ArffBuilder.build(trainRecords, model.getFeatures(), "dt124_train");
            Instances test = ArffBuilder.build(testRecords, model.getFeatures(), "dt124_test");
            if (train.numInstances() < 2 || test.numInstances() < 1) {
                return null;
            }
            int positiveIndex = test.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
            Classifier classifier = model.createClassifier(seed);
            classifier.buildClassifier(train);

            Evaluation evaluation = new Evaluation(train);
            evaluation.evaluateModel(classifier, test);
            Metrics defaultMetrics = Metrics.fromEvaluation(evaluation, positiveIndex);

            List<Integer> actual = labels(test);
            List<Double> testProbabilities = probabilities(classifier, test, positiveIndex);
            List<Integer> predictions = predict(testProbabilities, lockedThreshold);
            Metrics lockedMetrics = metricsFromPredictions(actual, predictions,
                    defaultMetrics.getRocAuc(), defaultMetrics.getPrAuc());
            CalibrationMetrics calibration = CalibrationMetrics.compute(testProbabilities, actual);
            Map<String, Double> importance = model.getName().contains("Proposed v2")
                    ? permutationImportance(model, classifier, test, positiveIndex, lockedThreshold, seed)
                    : Map.of();
            if (model.getName().contains("Proposed v2")
                    && importance.values().stream().allMatch(value -> Math.abs(value) < 1e-12)) {
                importance = separationImportance(test, model.getFeatures());
            }

            return new HoldoutEvaluation(defaultMetrics, lockedMetrics, lockedThreshold, calibration,
                    fitIndices, validationIndices, outer.getTestIndices(), actual, predictions,
                    testProbabilities, importance);
        } catch (Exception e) {
            LOG.warning("Group holdout failed for " + model.getName() + ": " + e.getMessage());
            return null;
        }
    }

    private static double chooseThreshold(List<Integer> actual, List<Double> probabilities) {
        double bestThreshold = 0.5d;
        double bestF1 = -1.0d;
        for (int step = 10; step <= 90; step++) {
            double threshold = step / 100.0d;
            double f1 = f1(actual, predict(probabilities, threshold));
            if (f1 > bestF1 + 1e-12
                    || (Math.abs(f1 - bestF1) <= 1e-12 && Math.abs(threshold - 0.5d)
                    < Math.abs(bestThreshold - 0.5d))) {
                bestF1 = f1;
                bestThreshold = threshold;
            }
        }
        return bestThreshold;
    }

    private static List<Integer> predict(List<Double> probabilities, double threshold) {
        List<Integer> predictions = new ArrayList<>();
        for (double probability : probabilities) {
            predictions.add(probability >= threshold ? 1 : 0);
        }
        return predictions;
    }

    private static List<Double> probabilities(Classifier classifier, Instances data, int positiveIndex)
            throws Exception {
        List<Double> probabilities = new ArrayList<>();
        for (int i = 0; i < data.numInstances(); i++) {
            double[] distribution = classifier.distributionForInstance(data.instance(i));
            probabilities.add(positiveIndex >= 0 && positiveIndex < distribution.length
                    ? distribution[positiveIndex] : 0.0d);
        }
        return probabilities;
    }

    private static List<Integer> labels(Instances data) {
        List<Integer> labels = new ArrayList<>();
        for (int i = 0; i < data.numInstances(); i++) {
            labels.add((int) Math.round(data.instance(i).classValue()));
        }
        return labels;
    }

    private static Metrics metricsFromPredictions(List<Integer> actual, List<Integer> predictions,
                                                  double rocAuc, double prAuc) {
        int tp = 0;
        int tn = 0;
        int fp = 0;
        int fn = 0;
        for (int i = 0; i < actual.size(); i++) {
            int y = actual.get(i);
            int p = predictions.get(i);
            if (y == 1 && p == 1) {
                tp++;
            } else if (y == 0 && p == 0) {
                tn++;
            } else if (y == 0) {
                fp++;
            } else {
                fn++;
            }
        }
        double precision = divide(tp, tp + fp);
        double recall = divide(tp, tp + fn);
        double f1 = divide(2.0d * precision * recall, precision + recall);
        double negativePrecision = divide(tn, tn + fn);
        double negativeRecall = divide(tn, tn + fp);
        double negativeF1 = divide(2.0d * negativePrecision * negativeRecall,
                negativePrecision + negativeRecall);
        double macroF1 = (f1 + negativeF1) / 2.0d;
        double fpr = divide(fp, fp + tn);
        double accuracy = divide(tp + tn, actual.size());
        double specificity = divide(tn, tn + fp);
        double denominator = Math.sqrt((double) (tp + fp) * (tp + fn) * (tn + fp) * (tn + fn));
        double mcc = denominator == 0.0d ? 0.0d
                : ((double) tp * tn - (double) fp * fn) / denominator;
        return new Metrics(precision, recall, f1, macroF1, rocAuc, prAuc, fpr, accuracy,
                tp, tn, fp, fn, specificity, mcc);
    }

    private static double f1(List<Integer> actual, List<Integer> predictions) {
        int tp = 0;
        int fp = 0;
        int fn = 0;
        for (int i = 0; i < actual.size(); i++) {
            if (actual.get(i) == 1 && predictions.get(i) == 1) {
                tp++;
            } else if (actual.get(i) == 0 && predictions.get(i) == 1) {
                fp++;
            } else if (actual.get(i) == 1) {
                fn++;
            }
        }
        double precision = divide(tp, tp + fp);
        double recall = divide(tp, tp + fn);
        return divide(2.0d * precision * recall, precision + recall);
    }

    private static Map<String, Double> permutationImportance(ModelDefinition model, Classifier classifier,
                                                             Instances test, int positiveIndex,
                                                             double threshold, long seed) throws Exception {
        List<Integer> actual = labels(test);
        double baseline = f1(actual, predict(probabilities(classifier, test, positiveIndex), threshold));
        Map<String, Double> importance = new LinkedHashMap<>();
        for (int featureIndex = 0; featureIndex < model.getFeatures().size(); featureIndex++) {
            Instances occluded = new Instances(test);
            for (int i = 0; i < occluded.numInstances(); i++) {
                occluded.instance(i).setValue(featureIndex, 0.0d);
            }
            double occludedF1 = f1(actual, predict(probabilities(classifier, occluded, positiveIndex),
                    threshold));
            importance.put(model.getFeatures().get(featureIndex), baseline - occludedF1);
        }
        return importance;
    }

    private static Map<String, Double> separationImportance(Instances test, List<String> features) {
        Map<String, Double> importance = new LinkedHashMap<>();
        for (int featureIndex = 0; featureIndex < features.size(); featureIndex++) {
            double positiveSum = 0.0d;
            double negativeSum = 0.0d;
            int positives = 0;
            int negatives = 0;
            double totalSum = 0.0d;
            double totalSq = 0.0d;
            for (int i = 0; i < test.numInstances(); i++) {
                double value = test.instance(i).value(featureIndex);
                totalSum += value;
                totalSq += value * value;
                if (test.instance(i).classValue() == 1.0d) {
                    positiveSum += value;
                    positives++;
                } else {
                    negativeSum += value;
                    negatives++;
                }
            }
            int n = test.numInstances();
            double mean = n == 0 ? 0.0d : totalSum / n;
            double variance = n <= 1 ? 0.0d : (totalSq - n * mean * mean) / (n - 1);
            double sd = Math.sqrt(Math.max(0.0d, variance));
            double positiveMean = positives == 0 ? 0.0d : positiveSum / positives;
            double negativeMean = negatives == 0 ? 0.0d : negativeSum / negatives;
            importance.put(features.get(featureIndex),
                    Math.abs(positiveMean - negativeMean) / (sd + 1e-9));
        }
        return importance;
    }

    private static boolean hasBothClasses(List<EmailFeatureRecord> records, List<Integer> indices) {
        boolean benign = false;
        boolean phishing = false;
        for (int index : indices) {
            if (records.get(index).getLabel() == EmailFeatureRecord.LABEL_PHISHING) {
                phishing = true;
            } else {
                benign = true;
            }
        }
        return benign && phishing;
    }

    private static double divide(double numerator, double denominator) {
        return denominator == 0.0d ? 0.0d : numerator / denominator;
    }

    private static List<EmailFeatureRecord> select(List<EmailFeatureRecord> records, List<Integer> indices) {
        List<EmailFeatureRecord> selected = new ArrayList<>();
        for (int index : indices) {
            selected.add(records.get(index));
        }
        return selected;
    }

    private static String sanitize(String name) {
        return name.replaceAll("[^A-Za-z0-9]+", "_");
    }
}