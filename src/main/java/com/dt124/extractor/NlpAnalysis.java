package com.dt124.extractor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Offline social-engineering cues extracted from subject/body text. No API, no model execution.
 */
public final class NlpAnalysis {

    private double urgencyScore;
    private double threatScore;
    private double credentialRequestScore;
    private boolean genericGreeting;
    private double uppercaseRatio;
    private double exclamationDensity;
    private double htmlTextRatio;
    private int totalCues;
    private final Map<String, Integer> cues = new LinkedHashMap<>();

    public double getUrgencyScore() {
        return urgencyScore;
    }

    public void setUrgencyScore(double urgencyScore) {
        this.urgencyScore = urgencyScore;
    }

    public double getThreatScore() {
        return threatScore;
    }

    public void setThreatScore(double threatScore) {
        this.threatScore = threatScore;
    }

    public double getCredentialRequestScore() {
        return credentialRequestScore;
    }

    public void setCredentialRequestScore(double credentialRequestScore) {
        this.credentialRequestScore = credentialRequestScore;
    }

    public boolean isGenericGreeting() {
        return genericGreeting;
    }

    public void setGenericGreeting(boolean genericGreeting) {
        this.genericGreeting = genericGreeting;
    }

    public double getUppercaseRatio() {
        return uppercaseRatio;
    }

    public void setUppercaseRatio(double uppercaseRatio) {
        this.uppercaseRatio = uppercaseRatio;
    }

    public double getExclamationDensity() {
        return exclamationDensity;
    }

    public void setExclamationDensity(double exclamationDensity) {
        this.exclamationDensity = exclamationDensity;
    }

    public double getHtmlTextRatio() {
        return htmlTextRatio;
    }

    public void setHtmlTextRatio(double htmlTextRatio) {
        this.htmlTextRatio = htmlTextRatio;
    }

    public int getTotalCues() {
        return totalCues;
    }

    public void setTotalCues(int totalCues) {
        this.totalCues = totalCues;
    }

    public Map<String, Integer> getCues() {
        return cues;
    }

    public void putCue(String cue, int count) {
        if (count > 0) {
            cues.put(cue, count);
        }
    }
}
