package rnps.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PlannerDynamicTest {

    @Test
    void dynamicObstacleChangeForcesDetour() {
        int[][] w = {
            {1,1,1,1,1},
            {1,1,1,1,1},
            {1,1,1,1,1}
        };
        Planner p = new Planner(new Grid(w));
        Coord start = new Coord(0, 1);
        Coord goal = new Coord(4, 1);

        PathResult r1 = p.route(start, goal);
        assertTrue(r1.found);
        assertEquals(4, r1.pathCost); // straight line
        assertTrue(r1.path.contains(new Coord(2, 1)));

        // block the middle corridor cell
        p.block(new Coord(2, 1));
        PathResult r2 = p.route(start, goal);
        assertTrue(r2.found);
        assertFalse(r2.path.contains(new Coord(2, 1)));
        assertTrue(r2.pathCost >= 4);

        // unblock with high terrain cost - should still route but maybe around
        p.unblock(new Coord(2, 1), 9);
        PathResult r3 = p.route(start, goal);
        assertTrue(r3.found);
        // detour cost 6 (go around row 0 or 2) vs through middle 1+1+9+1=12
        assertEquals(6, r3.pathCost);
        assertFalse(r3.path.contains(new Coord(2, 1)));
    }

    @Test
    void hundredConsecutiveObstacleChanges() {
        Grid g = new Grid(10, 10, 1);
        Planner p = new Planner(g);
        Coord start = new Coord(0, 0);
        Coord goal = new Coord(9, 9);

        for (int i = 0; i < 100; i++) {
            int x = (i % 8) + 1; // keep border path available
            int y = ((i / 8) % 8) + 1;
            Coord cell = new Coord(x, y);
            if (cell.equals(start) || cell.equals(goal)) continue;
            if (i % 3 == 0) {
                p.block(cell);
            } else if (i % 3 == 1) {
                p.unblock(cell, 1 + (i % 4));
            } else {
                p.setWeight(cell, 1 + (i % 5));
            }

            PathResult r = p.route(start, goal);
            // Should always return a valid result object (found or not) without throwing
            assertNotNull(r);
            if (r.found) {
                assertEquals(start, r.path.get(0));
                assertEquals(goal, r.path.get(r.path.size() - 1));
                assertTrue(r.pathCost >= 0);
                // verify path continuity and walkability
                for (int k = 0; k < r.path.size(); k++) {
                    Coord c = r.path.get(k);
                    assertTrue(g.isWalkable(c), "Path uses blocked cell at step " + k + " iter " + i + " cell " + c);
                    if (k > 0) {
                        Coord prev = r.path.get(k - 1);
                        int man = Math.abs(prev.x - c.x) + Math.abs(prev.y - c.y);
                        assertEquals(1, man, "Non-4-direction step at iter " + i);
                    }
                }
            }
        }

        // after churn, clear and ensure path exists
        for (int y = 0; y < g.getHeight(); y++) for (int x = 0; x < g.getWidth(); x++) g.unblock(new Coord(x,y), 1);
        PathResult finalResult = p.route(start, goal);
        assertTrue(finalResult.found);
        assertEquals(18, finalResult.pathCost); // Manhattan on empty 10x10
    }
}
