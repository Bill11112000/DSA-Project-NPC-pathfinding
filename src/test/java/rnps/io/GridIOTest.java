package rnps.io;

import rnps.core.Grid;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

public class GridIOTest {
    @Test
    void csvRoundTrip() throws Exception {
        int[][] w = {
            {1,2,0},
            {4,1,9}
        };
        Grid g = new Grid(w);
        Path tmp = Files.createTempFile("grid", ".csv");
        try {
            CsvGridIO.save(g, tmp);
            Grid loaded = CsvGridIO.load(tmp);
            assertEquals(g.getWidth(), loaded.getWidth());
            assertEquals(g.getHeight(), loaded.getHeight());
            for (int y = 0; y < g.getHeight(); y++) {
                for (int x = 0; x < g.getWidth(); x++) {
                    assertEquals(g.getWeight(x, y), loaded.getWeight(x, y));
                }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Test
    void asciiLoad() throws Exception {
        Path tmp = Files.createTempFile("grid", ".ascii");
        try {
            Files.writeString(tmp, ".#~\n11.\n");
            Grid g = AsciiGridIO.load(tmp);
            assertEquals(3, g.getWidth());
            assertEquals(2, g.getHeight());
            assertEquals(1, g.getWeight(0,0));
            assertEquals(0, g.getWeight(1,0));
            assertEquals(4, g.getWeight(2,0));
            assertEquals(1, g.getWeight(2,1));
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
