package com.dt124.report;

import com.dt124.ml.AlphaResult;
import com.dt124.ml.ExperimentResult;
import com.dt124.ml.HoldoutEvaluation;
import com.dt124.ml.Metrics;
import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plot-ready snapshot of the experiment tables. It contains no classifier logic; it exists so the
 * benchmark and the fast {@code replot} command can render exactly the same figures.
 */
public final class ChartData {

    public static final class ModelRow {
        public String model;
        public int features;
        public double precision;
        public double recall;
        public double f1;
        public double rocAuc;
        public double prAuc;
        public double fpr;
        public double specificity;
        public double mcc;
        public double groupHoldoutF1;
        public double lockedThreshold;
        public double ece;
        public double brier;
        public int tp;
        public int tn;
        public int fp;
        public int fn;
        public int trainCount;
        public int valCount;
        public int testCount;
    }

    public static final class AlphaRow {
        public double alpha;
        public double innerF1;
        public double groupF1;
    }

    public static final class AblationRow {
        public String name;
        public int features;
        public double f1;
        public double recall;
        public double mcc;
    }

    public static final class PredictionRow {
        public String model;
        public int actual;
        public double pPhishing;
        public double threshold;
    }

    public static final class FeatureRow {
        public String model;
        public String feature;
        public double importance;
    }

    public static final class EdaSummary {
        public int trainBenign;
        public int trainPhishing;
        public int valBenign;
        public int valPhishing;
        public int testBenign;
        public int testPhishing;
        public double urlBenign;
        public double urlPhishing;
        public double spfBenign;
        public double spfPhishing;
        public double urgencyBenign;
        public double urgencyPhishing;
        public double credentialBenign;
        public double credentialPhishing;

        public static EdaSummary from(List<EmailFeatureRecord> records, HoldoutEvaluation evaluation) {
            EdaSummary summary = new EdaSummary();
            if (evaluation != null) {
                summary.trainBenign = count(records, evaluation.getFitIndices(), 0);
                summary.trainPhishing = count(records, evaluation.getFitIndices(), 1);
                summary.valBenign = count(records, evaluation.getValidationIndices(), 0);
                summary.valPhishing = count(records, evaluation.getValidationIndices(), 1);
                summary.testBenign = count(records, evaluation.getTestIndices(), 0);
                summary.testPhishing = count(records, evaluation.getTestIndices(), 1);
            }
            summary.urlBenign = percent(records, 0, "url_count");
            summary.urlPhishing = percent(records, 1, "url_count");
            summary.spfBenign = percent(records, 0, "spf_risk");
            summary.spfPhishing = percent(records, 1, "spf_risk");
            summary.urgencyBenign = percent(records, 0, "nlp_urgency_score");
            summary.urgencyPhishing = percent(records, 1, "nlp_urgency_score");
            summary.credentialBenign = percent(records, 0, "nlp_credential_request_score");
            summary.credentialPhishing = percent(records, 1, "nlp_credential_request_score");
            return summary;
        }

        private static int count(List<EmailFeatureRecord> records, List<Integer> indices, int label) {
            int count = 0;
            for (int index : indices) {
                if (index >= 0 && index < records.size() && records.get(index).getLabel() == label) {
                    count++;
                }
            }
            return count;
        }

        private static double percent(List<EmailFeatureRecord> records, int label, String feature) {
            int total = 0;
            int positive = 0;
            for (EmailFeatureRecord record : records) {
                if (record.getLabel() == label) {
                    total++;
                    if (record.get(feature) > 0.0d) {
                        positive++;
                    }
                }
            }
            return total == 0 ? 0.0d : 100.0d * positive / total;
        }
    }

    public final List<ModelRow> models = new ArrayList<>();
    public final List<AlphaRow> alphaRows = new ArrayList<>();
    public final List<AblationRow> ablationRows = new ArrayList<>();
    public final List<PredictionRow> predictions = new ArrayList<>();
    public final List<FeatureRow> featureRows = new ArrayList<>();
    public EdaSummary eda = new EdaSummary();

    public ModelRow model(String name) {
        for (ModelRow row : models) {
            if (row.model.equals(name)) {
                return row;
            }
        }
        return null;
    }

    public List<PredictionRow> predictionsFor(String model) {
        List<PredictionRow> rows = new ArrayList<>();
        for (PredictionRow row : predictions) {
            if (row.model.equals(model)) {
                rows.add(row);
            }
        }
        return rows;
    }

    public List<FeatureRow> featuresFor(String model) {
        List<FeatureRow> rows = new ArrayList<>();
        for (FeatureRow row : featureRows) {
            if (row.model.equals(model)) {
                rows.add(row);
            }
        }
        return rows;
    }

    public static ChartData fromObjects(List<ExperimentResult> models, List<ExperimentResult> ablation,
                                        List<AlphaResult> sensitivity, List<EmailFeatureRecord> records,
                                        HoldoutEvaluation evaluation) {
        ChartData data = new ChartData();
        for (ExperimentResult result : models) {
            ModelRow row = new ModelRow();
            row.model = result.getModelName();
            row.features = result.getFeatureCount();
            row.precision = result.getPrecision().getMean();
            row.recall = result.getRecall().getMean();
            row.f1 = result.getF1().getMean();
            row.rocAuc = result.getRocAuc().getMean();
            row.prAuc = result.getPrAuc().getMean();
            row.fpr = result.getFpr().getMean();
            row.specificity = result.getSpecificity().getMean();
            row.mcc = result.getMcc().getMean();
            HoldoutEvaluation holdout = result.getHoldoutEvaluation();
            Metrics group = holdout == null ? result.getGroupHoldoutMetrics() : holdout.getLockedMetrics();
            row.groupHoldoutF1 = group == null ? 0.0d : group.getF1();
            if (holdout != null) {
                row.lockedThreshold = holdout.getLockedThreshold();
                row.ece = holdout.getCalibration().getEce();
                row.brier = holdout.getCalibration().getBrier();
                row.tp = (int) Math.round(holdout.getLockedMetrics().getTruePositives());
                row.tn = (int) Math.round(holdout.getLockedMetrics().getTrueNegatives());
                row.fp = (int) Math.round(holdout.getLockedMetrics().getFalsePositives());
                row.fn = (int) Math.round(holdout.getLockedMetrics().getFalseNegatives());
                row.trainCount = holdout.getFitIndices().size();
                row.valCount = holdout.getValidationIndices().size();
                row.testCount = holdout.getTestIndices().size();
                for (int i = 0; i < holdout.getActual().size() && i < holdout.getProbabilities().size(); i++) {
                    PredictionRow prediction = new PredictionRow();
                    prediction.model = row.model;
                    prediction.actual = holdout.getActual().get(i);
                    prediction.pPhishing = holdout.getProbabilities().get(i);
                    prediction.threshold = holdout.getLockedThreshold();
                    data.predictions.add(prediction);
                }
                for (Map.Entry<String, Double> entry : holdout.getFeatureImportance().entrySet()) {
                    FeatureRow feature = new FeatureRow();
                    feature.model = row.model;
                    feature.feature = entry.getKey();
                    feature.importance = entry.getValue();
                    data.featureRows.add(feature);
                }
            }
            data.models.add(row);
        }
        for (AlphaResult alpha : sensitivity) {
            AlphaRow row = new AlphaRow();
            row.alpha = alpha.getAlpha();
            row.innerF1 = alpha.getResult().getF1().getMean();
            Metrics group = alpha.getResult().getGroupHoldoutMetrics();
            row.groupF1 = group == null ? 0.0d : group.getF1();
            data.alphaRows.add(row);
        }
        for (ExperimentResult result : ablation) {
            AblationRow row = new AblationRow();
            row.name = result.getModelName();
            row.features = result.getFeatureCount();
            row.f1 = result.getF1().getMean();
            row.recall = result.getRecall().getMean();
            row.mcc = result.getMcc().getMean();
            data.ablationRows.add(row);
        }
        data.eda = EdaSummary.from(records, evaluation);
        return data;
    }

    public Map<String, ModelRow> byName() {
        Map<String, ModelRow> map = new LinkedHashMap<>();
        for (ModelRow row : models) {
            map.put(row.model, row);
        }
        return map;
    }
}