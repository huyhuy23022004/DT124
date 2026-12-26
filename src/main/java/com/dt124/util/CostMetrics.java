package com.dt124.util;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;

/**
 * Lightweight computational-cost metrics for the report: parsing/throughput, training/inference
 * time and peak JVM heap. Uses only JDK management beans; no external profiler.
 */
public final class CostMetrics {

    private final long loadMillis;
    private final long processingMillis;
    private final int emails;
    private final long trainMillis;
    private final long inferenceMillis;
    private final double peakHeapMb;

    public CostMetrics(long loadMillis, long processingMillis, int emails, long trainMillis, long inferenceMillis) {
        this.loadMillis = loadMillis;
        this.processingMillis = processingMillis;
        this.emails = emails;
        this.trainMillis = trainMillis;
        this.inferenceMillis = inferenceMillis;
        this.peakHeapMb = peakHeapMb();
    }

    public long getLoadMillis() {
        return loadMillis;
    }

    public int getEmails() {
        return emails;
    }

    public long getProcessingMillis() {
        return processingMillis;
    }

    public double getMsPerEmail() {
        return emails == 0 ? 0.0d : (double) processingMillis / emails;
    }

    public double getEmailsPerSecond() {
        return processingMillis == 0 ? 0.0d : emails * 1000.0d / processingMillis;
    }

    public long getTrainMillis() {
        return trainMillis;
    }

    public long getInferenceMillis() {
        return inferenceMillis;
    }

    public double getPeakHeapMb() {
        return peakHeapMb;
    }

    public static double peakHeapMb() {
        double peak = 0.0d;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP) {
                long value = pool.getPeakUsage() == null ? 0L : pool.getPeakUsage().getUsed();
                peak += value;
            }
        }
        if (peak <= 0.0d) {
            long used = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
            peak = used;
        }
        return peak / (1024.0d * 1024.0d);
    }
}
