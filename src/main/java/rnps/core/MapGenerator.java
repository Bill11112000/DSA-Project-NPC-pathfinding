package rnps.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Deterministic randomized map layout generator for 4-directional grids.
 * Produces blocked cells (0) and positive integer terrain weights.
 */
public final class MapGenerator {
    public static final double DEFAULT_BLOCKED_RATIO = 0.12;
    /** Default terrain palette: mostly road (1), some rough (2), occasional swamp (4). */
    public static final int[] DEFAULT_TERRAIN_WEIGHTS = {1, 1, 1, 1, 1, 1, 2, 2, 4};

    private MapGenerator() {}

    /** Default random layout: 12% blocked, single 4-connected walkable region. */
    public static Grid generate(int width, int height, long seed) {
        return generate(width, height, seed, DEFAULT_BLOCKED_RATIO, true, DEFAULT_TERRAIN_WEIGHTS);
    }

    public static Grid generate(int width, int height, long seed, double blockedRatio, boolean ensureConnected) {
        return generate(width, height, seed, blockedRatio, ensureConnected, DEFAULT_TERRAIN_WEIGHTS);
    }

    /**
     * Generates a randomized grid layout.
     *
     * @param width                    grid width (> 0)
     * @param height                   grid height (> 0)
     * @param seed                     RNG seed (same seed always yields the same map)
     * @param blockedRatio             fraction of blocked cells in [0, 0.95)
     * @param ensureConnected          when true, blocks all cells outside the largest 4-connected
     *                                 walkable region so every walkable cell is mutually reachable
     * @param terrainWeights           non-empty palette of positive integer walkable costs
     */
    public static Grid generate(int width, int height, long seed, double blockedRatio,
                                boolean ensureConnected, int[] terrainWeights) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Grid dimensions must be positive");
        if (blockedRatio < 0.0 || blockedRatio >= 0.95) {
            throw new IllegalArgumentException("blockedRatio must be in [0, 0.95)");
        }
        if (terrainWeights == null || terrainWeights.length == 0) {
            throw new IllegalArgumentException("terrainWeights must be non-empty");
        }
        for (int w : terrainWeights) {
            if (w <= 0) throw new IllegalArgumentException("terrainWeights must be positive integers");
        }

        Random rnd = new Random(seed);
        int[][] weights = new int[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                weights[y][x] = rnd.nextDouble() < blockedRatio
                        ? 0
                        : terrainWeights[rnd.nextInt(terrainWeights.length)];
            }
        }

        if (ensureConnected) {
            keepLargestConnectedRegion(weights);
        }
        return new Grid(weights);
    }

    /** Returns the coordinates of the largest 4-connected walkable region, in deterministic BFS order. */
    public static List<Coord> largestConnectedRegion(Grid grid) {
        int[][] weights = grid.snapshotWeights();
        return findLargestRegion(weights);
    }

    private static void keepLargestConnectedRegion(int[][] weights) {
        int height = weights.length;
        int width = weights[0].length;
        List<Coord> largest = findLargestRegion(weights);

        boolean[][] keep = new boolean[height][width];
        for (Coord c : largest) keep[c.y][c.x] = true;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (weights[y][x] > 0 && !keep[y][x]) {
                    weights[y][x] = 0;
                }
            }
        }

        // Ensure at least two adjacent walkable cells for start/goal pairs.
        if (largest.size() >= 2) return;
        weights[0][0] = 1;
        if (width > 1) weights[0][1] = 1;
        else if (height > 1) weights[1][0] = 1;
    }

    private static List<Coord> findLargestRegion(int[][] weights) {
        int height = weights.length;
        int width = weights[0].length;
        boolean[][] visited = new boolean[height][width];
        List<Coord> best = new ArrayList<>();
        int[] dx = {0, 1, 0, -1};
        int[] dy = {-1, 0, 1, 0};

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (weights[y][x] <= 0 || visited[y][x]) continue;
                List<Coord> region = new ArrayList<>();
                Deque<Coord> queue = new ArrayDeque<>();
                visited[y][x] = true;
                queue.add(new Coord(x, y));
                while (!queue.isEmpty()) {
                    Coord cur = queue.poll();
                    region.add(cur);
                    for (int i = 0; i < 4; i++) {
                        int nx = cur.x + dx[i];
                        int ny = cur.y + dy[i];
                        if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                        if (weights[ny][nx] <= 0 || visited[ny][nx]) continue;
                        visited[ny][nx] = true;
                        queue.add(new Coord(nx, ny));
                    }
                }
                if (region.size() > best.size()) best = region;
            }
        }
        return best;
    }
}
