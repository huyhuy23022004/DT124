package com.dt124.ml;

import com.dt124.dataset.ArffBuilder;
import com.dt124.dataset.GroupBasedSplitter;
import com.dt124.model.EmailFeatureRecord;
import weka.classifiers.Classifier;
import weka.classifiers.Evaluation;
import weka.core.Instances;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Manual cross-validation that keeps the same fold assignment across models and records every
 * out-of-fold prediction. This is what makes paired t-tests and McNemar tests valid.
 */
public final class PairedEvaluationRunner {

    private final int folds;
    private final long[] seeds;
    private final double groupHoldoutFraction;

    public PairedEvaluationRunner(int folds, long[] seeds, double groupHoldoutFraction) {
        this.folds = Math.max(2, folds);
        this.seeds = seeds.clone();
        this.groupHoldoutFraction = groupHoldoutFraction;
    }

    public PairedResult run(ModelDefinition model, List<EmailFeatureRecord> records) throws Exception {
        PairedResult result = new PairedResult(model.getName());
        if (records.size() < 2) {
            return result;
        }
        for (long seedLong : seeds) {
            int seed = (int) seedLong;
            int[] foldOf = foldAssignment(records.size(), folds, seed);
            for (int fold = 0; fold < folds; fold++) {
                List<EmailFeatureRecord> trainRecords = new ArrayList<>();
                List<EmailFeatureRecord> testRecords = new ArrayList<>();
                List<Integer> testIndices = new ArrayList<>();
                for (int i = 0; i < records.size(); i++) {
                    if (foldOf[i] == fold) {
                        testRecords.add(records.get(i));
                        testIndices.add(i);
                    } else {
                        trainRecords.add(records.get(i));
                    }
                }
                if (trainRecords.isEmpty() || testRecords.isEmpty()) {
                    continue;
                }
                Instances train = ArffBuilder.build(trainRecords, model.getFeatures(),
                        "paired_train_" + seed + "_" + fold);
                Instances test = ArffBuilder.build(testRecords, model.getFeatures(),
                        "paired_test_" + seed + "_" + fold);
                int positiveIndex = test.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
                Classifier classifier = model.createClassifier(seed);
                long trainStart = System.nanoTime();
                classifier.buildClassifier(train);
                result.addTrainMillis((System.nanoTime() - trainStart) / 1_000_000L);

                Evaluation evaluation = new Evaluation(train);
                long inferenceStart = System.nanoTime();
                evaluation.evaluateModel(classifier, test);
                result.addInferenceMillis((System.nanoTime() - inferenceStart) / 1_000_000L);
                result.getFoldMetrics().add(new FoldMetric(seed, fold,
                        Metrics.fromEvaluation(evaluation, positiveIndex)));
                collectPredictions(result.getCvPredictions(), evaluation, testIndices, seed, fold, positiveIndex);
            }
        }

        GroupBasedSplitter.Split split = new GroupBasedSplitter()
                .splitStratified(records, groupHoldoutFraction, seeds.length == 0 ? 42L : seeds[0]);
        if (!split.getTrainIndices().isEmpty() && !split.getTestIndices().isEmpty()) {
            List<EmailFeatureRecord> trainRecords = select(records, split.getTrainIndices());
            List<EmailFeatureRecord> testRecords = select(records, split.getTestIndices());
            Instances train = ArffBuilder.build(trainRecords, model.getFeatures(), "paired_holdout_train");
            Instances test = ArffBuilder.build(testRecords, model.getFeatures(), "paired_holdout_test");
            int positiveIndex = test.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
            Classifier classifier = model.createClassifier(seeds.length == 0 ? 42L : seeds[0]);
            classifier.buildClassifier(train);
            Evaluation evaluation = new Evaluation(train);
            evaluation.evaluateModel(classifier, test);
            collectPredictions(result.getHoldoutPredictions(), evaluation, split.getTestIndices(),
                    seeds.length == 0 ? 42 : (int) seeds[0], -1, positiveIndex);
        }
        return result;
    }

    private static void collectPredictions(List<PredictionRecord> target, Evaluation evaluation,
                                           List<Integer> indices, int seed, int fold, int positiveIndex) {
        List<weka.classifiers.evaluation.Prediction> predictions = evaluation.predictions();
        int limit = Math.min(indices.size(), predictions.size());
        for (int i = 0; i < limit; i++) {
            var prediction = predictions.get(i);
            int actual = (int) prediction.actual();
            int predicted = (int) prediction.predicted();
            double pPhishing;
            if (prediction instanceof weka.classifiers.evaluation.NominalPrediction nominal
                    && positiveIndex < nominal.distribution().length) {
                pPhishing = nominal.distribution()[positiveIndex];
            } else {
                pPhishing = predicted == positiveIndex ? 1.0d : 0.0d;
            }
            target.add(new PredictionRecord(seed, fold, indices.get(i), actual, predicted, pPhishing));
        }
    }

    private static int[] foldAssignment(int size, int folds, int seed) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            order.add(i);
        }
        Collections.shuffle(order, new Random(seed));
        int[] foldOf = new int[size];
        for (int position = 0; position < order.size(); position++) {
            foldOf[order.get(position)] = position % folds;
        }
        return foldOf;
    }

    private static List<EmailFeatureRecord> select(List<EmailFeatureRecord> records, List<Integer> indices) {
        List<EmailFeatureRecord> selected = new ArrayList<>();
        for (int index : indices) {
            selected.add(records.get(index));
        }
        return selected;
    }
}
