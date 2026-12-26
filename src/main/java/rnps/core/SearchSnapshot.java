package rnps.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SearchSnapshot {
    public final Coord current;
    public final List<Coord> frontier;
    public final Set<Coord> explored;
    public final int expandedSoFar;

    public SearchSnapshot(Coord current, List<Coord> frontier, Set<Coord> explored, int expandedSoFar) {
        this.current = current;
        this.frontier = frontier == null ? List.of() : List.copyOf(frontier);
        this.explored = explored == null ? Set.of() : new HashSet<>(explored);
        this.expandedSoFar = expandedSoFar;
    }
}
