
package com.dt124.ml;

import weka.classifiers.RandomizableClassifier;
import weka.classifiers.trees.RandomForest;
import weka.core.Attribute;
import weka.core.Instance;
import weka.core.Instances;

/**
 * DT124 proposed model: a weighted hybrid of a Random Forest classifier (over the full feature set)
 * and an explicit expert rule score derived from high-value phishing indicators (authentication
 * mismatches, anchor mismatch, dangerous / magic-mismatched attachments, obfuscation indicators).
 *
 * <p>The rule score is combined with the forest's phishing probability, which sharpens decisions on
 * the rare, high-confidence signals that a tree ensemble alone can underweight on small datasets.
 * Implemented as a Weka classifier so that it can be evaluated with standard cross-validation.</p>
 */
public final class HybridScoringClassifier extends RandomizableClassifier {

    private static final long serialVersionUID = 1L;

    private static final double RULE_SCALE = 8.0d;

    private double alpha = 0.35d;
    private RandomForest forest;
    private Instances header;
    private int phishingIndex;

    public double getAlpha() {
        return alpha;
    }

    public void setAlpha(double alpha) {
        this.alpha = Math.max(0.0d, Math.min(1.0d, alpha));
    }

    /**
     * Human-readable breakdown used by the CLI explanation layer. Not part of the Weka API.
     */
    public static final class ScoreBreakdown {
        private final double forestProbability;
        private final double ruleProbability;
        private final double hybridScore;
        private final boolean hardOverride;
        private final String overrideReason;

        public ScoreBreakdown(double forestProbability, double ruleProbability, double hybridScore,
                              boolean hardOverride, String overrideReason) {
            this.forestProbability = forestProbability;
            this.ruleProbability = ruleProbability;
            this.hybridScore = hybridScore;
            this.hardOverride = hardOverride;
            this.overrideReason = overrideReason == null ? "" : overrideReason;
        }

        public double getForestProbability() {
            return forestProbability;
        }

        public double getRuleProbability() {
            return ruleProbability;
        }

        public double getHybridScore() {
            return hybridScore;
        }

        public boolean isHardOverride() {
            return hardOverride;
        }

        public String getOverrideReason() {
            return overrideReason;
        }
    }

    @Override
    public void buildClassifier(Instances data) throws Exception {
        Instances training = new Instances(data);
        training.deleteWithMissingClass();
        header = new Instances(training, 0);
        phishingIndex = training.classAttribute().indexOfValue(FeatureSchema.POSITIVE_CLASS);
        if (phishingIndex < 0) {
            phishingIndex = 1;
        }

        forest = new RandomForest();
        forest.setNumIterations(150);
        forest.setSeed(getSeed());
        forest.setNumFeatures(0);
        forest.setMaxDepth(0);
        forest.buildClassifier(training);
    }

    @Override
    public double[] distributionForInstance(Instance instance) throws Exception {
        ScoreBreakdown breakdown = classify(instance);
        int numClasses = instance.numClasses();
        double combined = breakdown.getHybridScore();
        double[] output = new double[numClasses];
        output[phishingIndex] = combined;
        int benignIndex = phishingIndex == 0 ? 1 : 0;
        if (benignIndex < numClasses) {
            output[benignIndex] = 1.0d - combined;
        }
        return output;
    }

    /**
     * Scores one instance and returns the RF probability, rule score, hybrid score and whether a
     * critical hard override fired.
     */
    public ScoreBreakdown classify(Instance instance) throws Exception {
        double[] forestDistribution = forest.distributionForInstance(instance);
        double forestPhishing = phishingIndex < forestDistribution.length
                ? forestDistribution[phishingIndex] : forestDistribution[forestDistribution.length - 1];

        double ruleProbability = ruleScore(instance);
        double combined = (1.0d - alpha) * forestPhishing + alpha * ruleProbability;

        boolean magic = value(instance, "att_magic_mismatch") >= 1.0d;
        boolean doubleExtSpfFail = value(instance, "att_double_ext") >= 1.0d
                && value(instance, "spf_risk") >= 2.0d;
        String reason = "";
        if (magic || doubleExtSpfFail) {
            combined = 1.0d;
            if (magic && doubleExtSpfFail) {
                reason = "magic_bytes_mismatch+double_extension_with_spf_fail";
            } else if (magic) {
                reason = "magic_bytes_mismatch";
            } else {
                reason = "double_extension_with_spf_fail";
            }
        }
        combined = Math.max(0.0d, Math.min(1.0d, combined));
        return new ScoreBreakdown(forestPhishing, ruleProbability, combined, !reason.isEmpty(), reason);
    }

    private double ruleScore(Instance instance) {
        double score = 0.0d;
        score += 3.0d * value(instance, "att_magic_mismatch");
        score += 2.0d * value(instance, "att_double_ext");
        score += 2.0d * value(instance, "att_dangerous_ext");
        score += 2.0d * value(instance, "from_return_path_mismatch");
        score += 1.5d * value(instance, "spf_fail");
        score += 1.0d * value(instance, "dkim_fail");
        score += 1.0d * value(instance, "dmarc_fail");
        score += 1.5d * value(instance, "html_anchor_mismatch");
        score += 1.0d * value(instance, "url_free_hosting_abuse");
        score += 1.5d * value(instance, "url_ip_count");
        score += 1.0d * value(instance, "url_brand_hyphen");
        score += 1.0d * value(instance, "url_suspicious_tld");
        score += 2.0d * value(instance, "yara_eval_obfuscation");
        score += 1.5d * value(instance, "yara_hidden_login_form");
        score += 1.0d * value(instance, "yara_base64_blob");
        score += 0.5d * value(instance, "yara_total_hits");
        score += 0.2d * value(instance, "kw_phishing_count");
        score += 0.5d * value(instance, "spf_missing");
        score += 0.4d * value(instance, "domain_entropy_max");

        // v2 signals: paper RQ2 typosquatting/IDN, RQ4 GSB blind spot, NLP and auth-risk levels.
        score += 2.0d * value(instance, "url_brand_typosquat");
        score += 0.5d * value(instance, "url_brand_typosquat_distance");
        score += 2.0d * value(instance, "url_punycode_idn");
        score += 1.0d * value(instance, "gsb_subdomain_blindspot_risk");
        score += 1.0d * value(instance, "nlp_urgency_score");
        score += 1.0d * value(instance, "nlp_threat_score");
        score += 1.0d * value(instance, "nlp_credential_request_score");
        score += 0.5d * value(instance, "nlp_generic_greeting");
        score += 1.0d * value(instance, "nlp_uppercase_ratio");
        score += 0.5d * value(instance, "nlp_exclamation_density");
        score += 0.3d * value(instance, "nlp_html_text_ratio");
        score += 0.75d * value(instance, "spf_risk");
        score += 0.5d * value(instance, "dkim_risk");
        score += 0.5d * value(instance, "dmarc_risk");
        score += 0.2d * value(instance, "received_hops_bucket");
        return score / (score + RULE_SCALE);
    }

    private double value(Instance instance, String attributeName) {
        if (header == null) {
            return 0.0d;
        }
        Attribute attribute = header.attribute(attributeName);
        if (attribute == null) {
            return 0.0d;
        }
        int index = attribute.index();
        if (index >= instance.numAttributes() || instance.isMissing(index)) {
            return 0.0d;
        }
        return instance.value(index);
    }

    @Override
    public String toString() {
        return HybridScoringClassifier.class.getSimpleName()
                + " (RandomForest + rule score, alpha=" + alpha
                + ", RF weight=" + (1.0d - alpha) + ")";
    }
}
