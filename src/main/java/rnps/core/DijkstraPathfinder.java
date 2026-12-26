package rnps.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;

public class DijkstraPathfinder {

    private static final class Node {
        final int x;
        final int y;
        final int dist;
        final long seq;
        Node(int x, int y, int dist, long seq) { this.x = x; this.y = y; this.dist = dist; this.seq = seq; }
    }

    public PathResult findPath(Grid grid, Coord start, Coord goal) {
        return findPath(grid, start, goal, null);
    }

    /**
     * Dijkstra shortest path on a 4-direction grid with positive integer terrain costs.
     * Movement cost to enter a cell is that cell's weight. 4-directional only.
     */
    public PathResult findPath(Grid grid, Coord start, Coord goal, Consumer<SearchSnapshot> snapshotConsumer) {
        if (grid == null) throw new IllegalArgumentException("grid is null");
        if (start == null || goal == null) throw new IllegalArgumentException("start/goal is null");
        long t0 = System.nanoTime();
        if (!grid.inBounds(start) || !grid.inBounds(goal) || !grid.isWalkable(start) || !grid.isWalkable(goal)) {
            return PathResult.noPath(0, System.nanoTime() - t0);
        }

        final int w = grid.getWidth();
        final int h = grid.getHeight();
        final int total = w * h;
        final int[] dist = new int[total];
        final int[] parent = new int[total];
        final boolean[] closed = new boolean[total];
        Arrays.fill(dist, Integer.MAX_VALUE);
        Arrays.fill(parent, -1);

        PriorityQueue<Node> pq = new PriorityQueue<>(Comparator.comparingInt((Node n) -> n.dist).thenComparingLong(n -> n.seq));
        long seq = 0;
        int startIdx = idx(start.x, start.y, w);
        int goalIdx = idx(goal.x, goal.y, w);
        dist[startIdx] = 0;
        pq.add(new Node(start.x, start.y, 0, seq++));

        // Trace state maintained incrementally when inspection is enabled.
        final Set<Coord> exploredCoords = snapshotConsumer != null ? new HashSet<>() : null;
        final Set<Coord> frontierCoords = snapshotConsumer != null ? new HashSet<>() : null;
        if (frontierCoords != null) frontierCoords.add(start);

        int expanded = 0;
        // Direction order: Up, Right, Down, Left (deterministic)
        final int[] dx = {0, 1, 0, -1};
        final int[] dy = {-1, 0, 1, 0};

        while (!pq.isEmpty()) {
            Node cur = pq.poll();
            int curIdx = idx(cur.x, cur.y, w);
            if (closed[curIdx]) continue;
            if (cur.dist != dist[curIdx]) continue; // stale entry
            closed[curIdx] = true;
            expanded++;

            Coord curCoord = new Coord(cur.x, cur.y);
            if (exploredCoords != null) {
                exploredCoords.add(curCoord);
                frontierCoords.remove(curCoord);
            }

            if (curIdx == goalIdx) {
                if (snapshotConsumer != null) {
                    snapshotConsumer.accept(new SearchSnapshot(curCoord, new ArrayList<>(frontierCoords), exploredCoords, expanded));
                }
                List<Coord> path = reconstructPath(parent, w, startIdx, goalIdx);
                return new PathResult(true, path, dist[goalIdx], expanded, System.nanoTime() - t0);
            }

            for (int i = 0; i < 4; i++) {
                int nx = cur.x + dx[i];
                int ny = cur.y + dy[i];
                if (!grid.inBounds(nx, ny)) continue;
                int nIdx = idx(nx, ny, w);
                if (closed[nIdx]) continue;
                int stepCost = grid.getWeight(nx, ny);
                if (stepCost <= 0) continue; // blocked
                int nd = cur.dist + stepCost;
                if (nd < dist[nIdx]) {
                    dist[nIdx] = nd;
                    parent[nIdx] = curIdx;
                    pq.add(new Node(nx, ny, nd, seq++));
                    if (frontierCoords != null) frontierCoords.add(new Coord(nx, ny));
                }
            }

            if (snapshotConsumer != null) {
                snapshotConsumer.accept(new SearchSnapshot(curCoord, new ArrayList<>(frontierCoords), exploredCoords, expanded));
            }
        }

        if (snapshotConsumer != null) {
            snapshotConsumer.accept(new SearchSnapshot(null, Collections.emptyList(), exploredCoords, expanded));
        }
        return PathResult.noPath(expanded, System.nanoTime() - t0);
    }

    private static int idx(int x, int y, int w) { return y * w + x; }

    private static List<Coord> reconstructPath(int[] parent, int w, int startIdx, int goalIdx) {
        ArrayList<Coord> rev = new ArrayList<>();
        int cur = goalIdx;
        while (cur != -1) {
            int x = cur % w;
            int y = cur / w;
            rev.add(new Coord(x, y));
            if (cur == startIdx) break;
            cur = parent[cur];
        }
        if (rev.isEmpty() || rev.get(rev.size() - 1).x != (startIdx % w) || rev.get(rev.size() - 1).y != (startIdx / w)) {
            return Collections.emptyList();
        }
        Collections.reverse(rev);
        return rev;
    }

}
