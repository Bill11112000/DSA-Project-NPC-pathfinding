package rnps.core;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class MapGeneratorTest {

    @Test
    void sameSeedIsDeterministicDifferentSeedDiffers() {
        Grid a = MapGenerator.generate(30, 20, 42);
        Grid b = MapGenerator.generate(30, 20, 42);
        Grid c = MapGenerator.generate(30, 20, 43);
        assertEquals(a.getWidth(), b.getWidth());
        assertEquals(a.getHeight(), b.getHeight());
        boolean same = true;
        boolean differs = false;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getWeight(x, y) != b.getWeight(x, y)) same = false;
                if (a.getWeight(x, y) != c.getWeight(x, y)) differs = true;
            }
        }
        assertTrue(same, "Same seed must produce identical map");
        assertTrue(differs, "Different seed should produce a different map");
    }

    @Test
    void generatedWeightsAreZeroOrFromPalette() {
        int[] palette = {1, 4};
        Grid g = MapGenerator.generate(40, 40, 7, 0.25, false, palette);
        Set<Integer> allowed = new HashSet<>();
        allowed.add(0);
        allowed.add(1);
        allowed.add(4);
        int blocked = 0;
        for (int y = 0; y < g.getHeight(); y++) {
            for (int x = 0; x < g.getWidth(); x++) {
                int w = g.getWeight(x, y);
                assertTrue(allowed.contains(w), "Unexpected weight " + w);
                if (w == 0) blocked++;
            }
        }
        // 0.25 over 1600 cells -> expect roughly 400 blocked; allow generous sampling slack
        assertTrue(blocked > 250 && blocked < 550, "Blocked count out of expected range: " + blocked);
    }

    @Test
    void ensureConnectedMakesAllWalkableCellsMutuallyReachable() {
        Grid g = MapGenerator.generate(25, 25, 99, 0.30, true);
        Set<Coord> region = new HashSet<>(MapGenerator.largestConnectedRegion(g));
        int walkable = 0;
        for (int y = 0; y < g.getHeight(); y++) {
            for (int x = 0; x < g.getWidth(); x++) {
                if (g.isWalkable(x, y)) {
                    walkable++;
                    assertTrue(region.contains(new Coord(x, y)), "Walkable cell outside largest region: " + x + "," + y);
                }
            }
        }
        assertTrue(walkable >= 2);
        Planner planner = new Planner(g);
        for (int i = 0; i < 10; i++) {
            Coord start = region.stream().skip(i * 7L).findFirst().orElseThrow();
            Coord goal = region.stream().skip(i * 11L + 3).findFirst().orElseThrow();
            PathResult r = planner.route(start, goal);
            assertTrue(r.found, "Expected path between walkable cells " + start + " -> " + goal);
        }
    }

    @Test
    void replaceWithMutatesInPlaceAndBumpsVersion() {
        Grid g = new Grid(5, 4, 1);
        long before = g.getVersion();
        Grid generated = MapGenerator.generate(5, 4, 123, 0.0, false);
        g.replaceWith(generated);
        assertTrue(g.getVersion() > before);
        for (int y = 0; y < g.getHeight(); y++) {
            for (int x = 0; x < g.getWidth(); x++) {
                assertEquals(generated.getWeight(x, y), g.getWeight(x, y));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> g.replaceWith(new Grid(6, 4, 1)));
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(0, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(10, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(10, 10, 1, -0.1, false));
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(10, 10, 1, 0.95, false));
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(10, 10, 1, 0.1, false, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> MapGenerator.generate(10, 10, 1, 0.1, false, new int[]{1, 0}));
    }
}
