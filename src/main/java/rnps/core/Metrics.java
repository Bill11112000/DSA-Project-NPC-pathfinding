package rnps.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Metrics {
    private final List<Double> queryTimesMs = new ArrayList<>();
    private long totalExpanded = 0;
    private long totalQueries = 0;
    private long noPathCount = 0;
    private long peakMemoryBytes = 0;

    public synchronized void record(PathResult result) {
        if (result == null) return;
        queryTimesMs.add(result.timeMs());
        totalExpanded += result.expandedCells;
        totalQueries++;
        if (!result.found) noPathCount++;
        sampleMemory();
    }

    public synchronized void sampleMemory() {
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        if (used > peakMemoryBytes) peakMemoryBytes = used;
    }

    public synchronized double avgTimeMs() {
        if (queryTimesMs.isEmpty()) return 0.0;
        double sum = 0;
        for (double v : queryTimesMs) sum += v;
        return sum / queryTimesMs.size();
    }

    public synchronized double p95TimeMs() {
        if (queryTimesMs.isEmpty()) return 0.0;
        List<Double> copy = new ArrayList<>(queryTimesMs);
        Collections.sort(copy);
        int idx = (int) Math.ceil(0.95 * copy.size()) - 1;
        idx = Math.max(0, Math.min(idx, copy.size() - 1));
        return copy.get(idx);
    }

    public synchronized long getTotalExpanded() { return totalExpanded; }
    public synchronized long getTotalQueries() { return totalQueries; }
    public synchronized long getNoPathCount() { return noPathCount; }

    public synchronized double getPeakMemoryMb() {
        return peakMemoryBytes / (1024.0 * 1024.0);
    }

    public synchronized void reset() {
        queryTimesMs.clear();
        totalExpanded = 0;
        totalQueries = 0;
        noPathCount = 0;
        peakMemoryBytes = 0;
    }
}
