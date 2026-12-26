package rnps.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Grid {
    private final int width;
    private final int height;
    private final int[][] weights; // 0 = blocked, >0 = movement cost
    private long version = 0;

    public Grid(int width, int height, int defaultWeight) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Grid dimensions must be positive");
        if (defaultWeight <= 0) throw new IllegalArgumentException("Default weight must be positive");
        this.width = width;
        this.height = height;
        this.weights = new int[height][width];
        for (int y = 0; y < height; y++) Arrays.fill(this.weights[y], defaultWeight);
    }

    public Grid(int[][] weights) {
        if (weights == null || weights.length == 0 || weights[0].length == 0) {
            throw new IllegalArgumentException("weights must be non-empty");
        }
        this.height = weights.length;
        this.width = weights[0].length;
        this.weights = new int[height][width];
        for (int y = 0; y < height; y++) {
            if (weights[y].length != width) throw new IllegalArgumentException("Jagged weight grid");
            for (int x = 0; x < width; x++) {
                int w = weights[y][x];
                if (w < 0) throw new IllegalArgumentException("Weight cannot be negative at " + x + "," + y);
                this.weights[y][x] = w;
            }
        }
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public long getVersion() { return version; }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public boolean inBounds(Coord c) {
        return c != null && inBounds(c.x, c.y);
    }

    public int getWeight(int x, int y) {
        checkBounds(x, y);
        return weights[y][x];
    }

    public int getWeight(Coord c) {
        return getWeight(c.x, c.y);
    }

    public boolean isWalkable(int x, int y) {
        return inBounds(x, y) && weights[y][x] > 0;
    }

    public boolean isWalkable(Coord c) {
        return c != null && isWalkable(c.x, c.y);
    }

    public void block(Coord cell) {
        setWeight(cell, 0);
    }

    public void unblock(Coord cell, int weight) {
        if (weight <= 0) throw new IllegalArgumentException("Unblock weight must be positive");
        setWeight(cell, weight);
    }

    public void setWeight(Coord cell, int weight) {
        if (cell == null) throw new IllegalArgumentException("cell is null");
        if (weight < 0) throw new IllegalArgumentException("weight cannot be negative");
        checkBounds(cell.x, cell.y);
        if (weights[cell.y][cell.x] != weight) {
            weights[cell.y][cell.x] = weight;
            version++;
        }
    }

    public void setWeight(int x, int y, int weight) {
        setWeight(new Coord(x, y), weight);
    }

    /** 4-directional neighbors in deterministic order: Up, Right, Down, Left. */
    public List<Coord> neighbors4(Coord c) {
        List<Coord> out = new ArrayList<>(4);
        int x = c.x;
        int y = c.y;
        // Up
        if (isWalkable(x, y - 1)) out.add(new Coord(x, y - 1));
        // Right
        if (isWalkable(x + 1, y)) out.add(new Coord(x + 1, y));
        // Down
        if (isWalkable(x, y + 1)) out.add(new Coord(x, y + 1));
        // Left
        if (isWalkable(x - 1, y)) out.add(new Coord(x - 1, y));
        return out;
    }

    /** Replaces this grid's cell weights in-place (same dimensions), bumping version on change. */
    public void replaceWith(Grid source) {
        if (source == null) throw new IllegalArgumentException("source is null");
        if (source.width != width || source.height != height) {
            throw new IllegalArgumentException("Source dimensions must match: expected " + width + "x" + height
                    + ", got " + source.width + "x" + source.height);
        }
        for (int y = 0; y < height; y++) {
            System.arraycopy(source.weights[y], 0, this.weights[y], 0, width);
        }
        version++;
    }

    public int[][] snapshotWeights() {
        int[][] copy = new int[height][width];
        for (int y = 0; y < height; y++) System.arraycopy(weights[y], 0, copy[y], 0, width);
        return copy;
    }

    private void checkBounds(int x, int y) {
        if (!inBounds(x, y)) throw new IllegalArgumentException("Out of bounds: " + x + "," + y);
    }
}
