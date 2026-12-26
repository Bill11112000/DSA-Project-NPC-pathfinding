package rnps.core;

import java.util.function.Consumer;

public class Planner {
    private final Grid grid;
    private final DijkstraPathfinder pathfinder;

    public Planner(Grid grid) {
        if (grid == null) throw new IllegalArgumentException("grid is null");
        this.grid = grid;
        this.pathfinder = new DijkstraPathfinder();
    }

    public Grid getGrid() {
        return grid;
    }

    public PathResult route(Coord start, Coord goal) {
        return pathfinder.findPath(grid, start, goal, null);
    }

    public PathResult route(Coord start, Coord goal, Consumer<SearchSnapshot> snapshotConsumer) {
        return pathfinder.findPath(grid, start, goal, snapshotConsumer);
    }

    public void block(Coord cell) {
        grid.block(cell);
    }

    public void unblock(Coord cell) {
        grid.unblock(cell, 1);
    }

    public void unblock(Coord cell, int weight) {
        grid.unblock(cell, weight);
    }

    public void setWeight(Coord cell, int weight) {
        grid.setWeight(cell, weight);
    }
}
