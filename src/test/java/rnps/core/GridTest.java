package rnps.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class GridTest {
    @Test
    void neighborsAreFourDirectionalOnly() {
        Grid g = new Grid(3, 3, 1);
        var n = g.neighbors4(new Coord(1, 1));
        assertEquals(4, n.size());
        assertTrue(n.contains(new Coord(1, 0))); // up
        assertTrue(n.contains(new Coord(2, 1))); // right
        assertTrue(n.contains(new Coord(1, 2))); // down
        assertTrue(n.contains(new Coord(0, 1))); // left
        // diagonals must NOT be present
        assertFalse(n.contains(new Coord(0, 0)));
        assertFalse(n.contains(new Coord(2, 2)));
    }

    @Test
    void blockAndUnblockAffectsWalkability() {
        Grid g = new Grid(5, 5, 1);
        Coord c = new Coord(2, 2);
        assertTrue(g.isWalkable(c));
        g.block(c);
        assertFalse(g.isWalkable(c));
        assertEquals(0, g.getWeight(c));
        g.unblock(c, 3);
        assertTrue(g.isWalkable(c));
        assertEquals(3, g.getWeight(c));
    }
}
