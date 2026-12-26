package com.dt124.ml;

import com.dt124.dataset.ArffBuilder;
import com.dt124.dataset.GroupBasedSplitter;
import com.dt124.model.EmailFeatureRecord;
import com.dt124.util.PiiAnonymizer;
import weka.classifiers.Classifier;
import weka.classifiers.Evaluation;
import weka.core.Instances;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Produces representative False Positive / False Negative cases on a group-disjoint holdout. All
 * identifiers and subjects are pseudonymised before they can reach an artifact.
 */
public final class ErrorAnalyzer {

    private static final int MAX_EXAMPLES = 20;

    public List<ErrorCase> analyzeCases(ModelDefinition model, List<EmailFeatureRecord> records,
                                        double testFraction, long seed) {
        List<ErrorCase> cases = new ArrayList<>();
        try {
            GroupBasedSplitter.Split split = new GroupBasedSplitter().splitStratified(records, testFraction, seed);
            List<EmailFeatureRecord> trainRecords = select(records, split.getTrainIndices());
            List<EmailFeatureRecord> testRecords = select(records, split.getTestIndices());
            if (trainRecords.isEmpty() || testRecords.isEmpty()) {
                return cases;
            }
            Instances train = ArffBuilder.build(trainRecords, model.getFeatures(), "err_train");
            Instances test = ArffBuilder.build(testRecords, model.getFeatures(), "err_test");
            if (train.numInstances() < 2 || test.numInstances() < 1) {
                return cases;
            }
            int positiveIndex = test.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);

            Classifier classifier = model.createClassifier(seed);
            classifier.buildClassifier(train);
            Evaluation evaluation = new Evaluation(train);
            evaluation.evaluateModel(classifier, test);

            int fp = 0;
            int fn = 0;
            for (int i = 0; i < test.numInstances() && (fp < MAX_EXAMPLES || fn < MAX_EXAMPLES); i++) {
                var prediction = evaluation.predictions().get(i);
                double actual = prediction.actual();
                double predicted = prediction.predicted();
                if (actual == predicted) {
                    continue;
                }
                EmailFeatureRecord record = testRecords.get(i);
                String type;
                if (actual == EmailFeatureRecord.LABEL_BENIGN) {
                    if (fp >= MAX_EXAMPLES) {
                        continue;
                    }
                    fp++;
                    type = "FP";
                } else {
                    if (fn >= MAX_EXAMPLES) {
                        continue;
                    }
                    fn++;
                    type = "FN";
                }
                String subject = record.getAuthResult() == null ? "" : record.getAuthResult().getSubject();
                ErrorCase error = new ErrorCase(type,
                        "anon-source-" + PiiAnonymizer.hash(shortPath(record.getSourcePath())),
                        PiiAnonymizer.anonymizeSubject(subject));
                put(error, record, "spf_risk");
                put(error, record, "dkim_risk");
                put(error, record, "dmarc_risk");
                put(error, record, "from_return_path_mismatch");
                put(error, record, "url_count");
                put(error, record, "url_brand_typosquat");
                put(error, record, "url_punycode_idn");
                put(error, record, "url_brand_typosquat_distance");
                put(error, record, "gsb_subdomain_blindspot_risk");
                put(error, record, "nlp_urgency_score");
                put(error, record, "nlp_threat_score");
                put(error, record, "nlp_credential_request_score");
                put(error, record, "att_magic_mismatch");
                put(error, record, "att_double_ext");
                put(error, record, "yara_total_hits");
                put(error, record, "kw_phishing_count");
                cases.add(error);
            }
        } catch (Exception e) {
            // Keep the report usable even if one model cannot be evaluated.
        }
        return cases;
    }

    /**
     * Backward-compatible textual view used by the legacy demo.
     */
    public List<String> analyze(ModelDefinition model, List<EmailFeatureRecord> records,
                                double testFraction, long seed) {
        List<String> lines = new ArrayList<>();
        for (ErrorCase error : analyzeCases(model, records, testFraction, seed)) {
            StringBuilder sb = new StringBuilder(String.format(Locale.ROOT,
                    "%-2s src=%s subject=%s", error.getType(), error.getSourceAnonymized(),
                    error.getSubjectAnonymized()));
            error.getIndicators().forEach((name, value) ->
                    sb.append(' ').append(name).append('=').append(String.format(Locale.ROOT, "%.2f", value)));
            lines.add(sb.toString());
        }
        return lines;
    }

    private static void put(ErrorCase error, EmailFeatureRecord record, String feature) {
        double value = record.get(feature);
        if (value != 0.0d) {
            error.putIndicator(feature, value);
        }
    }

    private static String shortPath(String path) {
        if (path == null) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static List<EmailFeatureRecord> select(List<EmailFeatureRecord> records, List<Integer> indices) {
        List<EmailFeatureRecord> selected = new ArrayList<>();
        for (int index : indices) {
            selected.add(records.get(index));
        }
        return selected;
    }
}
