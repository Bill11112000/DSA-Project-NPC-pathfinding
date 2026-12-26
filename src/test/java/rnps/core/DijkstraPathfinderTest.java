package rnps.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class DijkstraPathfinderTest {

    @Test
    void identicalStartAndGoal() {
        Grid g = new Grid(5, 5, 1);
        Planner p = new Planner(g);
        PathResult r = p.route(new Coord(2, 2), new Coord(2, 2));
        assertTrue(r.found);
        assertEquals(0, r.pathCost);
        assertEquals(1, r.path.size());
        assertEquals(new Coord(2, 2), r.path.get(0));
    }

    @Test
    void noPathWhenBlocked() {
        int[][] w = {
            {1,1,1},
            {0,0,0},
            {1,1,1}
        };
        Grid g = new Grid(w);
        Planner p = new Planner(g);
        PathResult r = p.route(new Coord(0, 0), new Coord(0, 2));
        assertFalse(r.found);
        assertEquals(-1, r.pathCost);
        assertTrue(r.path.isEmpty());
        assertTrue(r.expandedCells > 0);
    }

    @Test
    void weightedDetourPreferredOverExpensiveShortcut() {
        // S . . . G on top row, but middle direct route costs high; bottom detour cheap
        // Layout (5x3):
        // 1 9 9 9 1
        // 1 1 1 1 1
        // 9 9 9 9 9
        // Best from (0,0) to (4,0) is down, right,right,right,right, up = cost 1(start counted? no)+? path includes start.
        int[][] w = {
            {1, 9, 9, 9, 1},
            {1, 1, 1, 1, 1},
            {9, 9, 9, 9, 9}
        };
        Grid g = new Grid(w);
        Planner p = new Planner(g);
        PathResult r = p.route(new Coord(0, 0), new Coord(4, 0));
        assertTrue(r.found);
        // direct top row: (0,0),(1,0),(2,0),(3,0),(4,0) cost = 9+9+9+1 = 28
        // detour: (0,0),(0,1),(1,1),(2,1),(3,1),(4,1),(4,0) cost = 1+1+1+1+1+1 = 6
        assertEquals(6, r.pathCost);
        assertEquals(new Coord(0, 0), r.path.get(0));
        assertEquals(new Coord(4, 0), r.path.get(r.path.size() - 1));
        assertTrue(r.path.contains(new Coord(2, 1)));
    }
}
