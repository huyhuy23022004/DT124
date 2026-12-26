package com.dt124.ml;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One anonymised false-positive / false-negative case for the error-analysis section.
 */
public final class ErrorCase {

    private final String type;
    private final String sourceAnonymized;
    private final String subjectAnonymized;
    private final Map<String, Double> indicators = new LinkedHashMap<>();

    public ErrorCase(String type, String sourceAnonymized, String subjectAnonymized) {
        this.type = type;
        this.sourceAnonymized = sourceAnonymized;
        this.subjectAnonymized = subjectAnonymized;
    }

    public String getType() {
        return type;
    }

    public String getSourceAnonymized() {
        return sourceAnonymized;
    }

    public String getSubjectAnonymized() {
        return subjectAnonymized;
    }

    public Map<String, Double> getIndicators() {
        return indicators;
    }

    public void putIndicator(String name, double value) {
        indicators.put(name, value);
    }
}
