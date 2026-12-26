package rnps.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PathResult {
    public final boolean found;
    public final List<Coord> path;
    public final int pathCost; // -1 if no path
    public final int expandedCells;
    public final long timeNanos;

    public PathResult(boolean found, List<Coord> path, int pathCost, int expandedCells, long timeNanos) {
        this.found = found;
        this.path = path == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(path));
        this.pathCost = pathCost;
        this.expandedCells = expandedCells;
        this.timeNanos = timeNanos;
    }

    public double timeMs() {
        return timeNanos / 1_000_000.0;
    }

    public static PathResult noPath(int expandedCells, long timeNanos) {
        return new PathResult(false, Collections.emptyList(), -1, expandedCells, timeNanos);
    }

    @Override
    public String toString() {
        return "PathResult{found=" + found + ", cost=" + pathCost + ", expanded=" + expandedCells + ", timeMs=" + String.format("%.3f", timeMs()) + ", pathLen=" + path.size() + "}";
    }
}
