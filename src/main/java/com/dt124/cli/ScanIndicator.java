package com.dt124.cli;

/**
 * One explainable indicator shown by scan-file/scan-dir.
 */
public final class ScanIndicator {

    private final String category;
    private final String message;
    private final double value;
    private final String severity;

    public ScanIndicator(String category, String message, double value, String severity) {
        this.category = category;
        this.message = message;
        this.value = value;
        this.severity = severity;
    }

    public String getCategory() {
        return category;
    }

    public String getMessage() {
        return message;
    }

    public double getValue() {
        return value;
    }

    public String getSeverity() {
        return severity;
    }
}
