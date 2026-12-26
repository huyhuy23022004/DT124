package com.dt124.ml;

import com.dt124.model.EmailFeatureRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Ablation study: measures how the proposed model degrades when each feature group is removed in
 * turn. Provides the "Full vs w/o Header-Auth vs w/o Paper-URL vs w/o Attachment-YARA" table.
 */
public final class AblationStudyRunner {

    private final ModelExperimentRunner runner;

    public AblationStudyRunner(ModelExperimentRunner runner) {
        this.runner = runner;
    }

    public List<ExperimentResult> run(List<EmailFeatureRecord> records) {
        List<ModelDefinition> definitions = new ArrayList<>();
        definitions.add(config("Ablation: Full", FeatureSchema.ALL));
        definitions.add(config("Ablation: w/o Header-Auth", FeatureSchema.allExcept(FeatureSchema.HEADER_AUTH)));
        definitions.add(config("Ablation: w/o Paper-URL", FeatureSchema.allExcept(FeatureSchema.PAPER_URL)));
        definitions.add(config("Ablation: w/o Attachment-YARA",
                FeatureSchema.allExcept(concat(FeatureSchema.ATTACHMENT, FeatureSchema.YARA))));
        return runner.runAll(definitions, records);
    }

    /**
     * Expanded ablation for Proposed v2: one group removed at a time from the 45-feature schema.
     */
    public List<ExperimentResult> runExpanded(List<EmailFeatureRecord> records, double alpha) {
        List<ModelDefinition> definitions = new ArrayList<>();
        definitions.add(configExpanded("Ablation v2: Full", FeatureSchema.EXPANDED, alpha));
        definitions.add(configExpanded("Ablation v2: w/o Header-Auth",
                FeatureSchema.allExceptExpanded(FeatureSchema.HEADER_AUTH), alpha));
        definitions.add(configExpanded("Ablation v2: w/o Paper-URL",
                FeatureSchema.allExceptExpanded(FeatureSchema.PAPER_URL), alpha));
        definitions.add(configExpanded("Ablation v2: w/o Attachment-YARA",
                FeatureSchema.allExceptExpanded(concat(FeatureSchema.ATTACHMENT, FeatureSchema.YARA)), alpha));
        definitions.add(configExpanded("Ablation v2: w/o Typosquat",
                FeatureSchema.allExceptExpanded(FeatureSchema.TYPOSQUAT), alpha));
        definitions.add(configExpanded("Ablation v2: w/o NLP",
                FeatureSchema.allExceptExpanded(FeatureSchema.NLP), alpha));
        definitions.add(configExpanded("Ablation v2: w/o GSB-Risk",
                FeatureSchema.allExceptExpanded(FeatureSchema.GSB_RISK), alpha));
        definitions.add(configExpanded("Ablation v2: w/o Auth-Risk",
                FeatureSchema.allExceptExpanded(FeatureSchema.AUTH_RISK), alpha));
        definitions.add(configExpanded("Ablation v2: w/o All-Auth",
                FeatureSchema.allExceptExpanded(concat(FeatureSchema.HEADER_AUTH,
                        FeatureSchema.AUTH_RISK)), alpha));
        definitions.add(configExpanded("Ablation v2: w/o All-URL",
                FeatureSchema.allExceptExpanded(concat(concat(FeatureSchema.PAPER_URL,
                        FeatureSchema.TYPOSQUAT), FeatureSchema.GSB_RISK)), alpha));
        definitions.add(configExpanded("Ablation v2: Era-Agnostic",
                FeatureSchema.allExceptExpanded(FeatureSchema.ERA_SENSITIVE), alpha));
        return runner.runAll(definitions, records);
    }

    private ModelDefinition configExpanded(String name, List<String> features, double alpha) {
        return new ModelDefinition(
                name,
                "Proposed v2 hybrid with features: " + features,
                features,
                seed -> {
                    HybridScoringClassifier classifier = new HybridScoringClassifier();
                    classifier.setSeed((int) seed);
                    classifier.setAlpha(alpha);
                    return classifier;
                });
    }

    private ModelDefinition config(String name, List<String> features) {
        return new ModelDefinition(
                name,
                "Proposed hybrid model with features: " + features,
                features,
                seed -> {
                    HybridScoringClassifier classifier = new HybridScoringClassifier();
                    classifier.setSeed((int) seed);
                    return classifier;
                });
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> combined = new ArrayList<>(a);
        combined.addAll(b);
        return combined;
    }
}
