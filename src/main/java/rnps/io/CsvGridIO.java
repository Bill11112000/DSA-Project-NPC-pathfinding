package rnps.io;

import rnps.core.Grid;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class CsvGridIO {
    private CsvGridIO() {}

    /**
     * CSV format: rows of integers separated by commas.
     * 0 = blocked, positive integer = terrain movement cost.
     */
    public static Grid load(Path path) throws IOException {
        List<int[]> rows = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(path)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (line.startsWith("#")) continue;
                String[] parts = line.split(",");
                int[] row = new int[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    String p = parts[i].trim();
                    if (p.isEmpty()) throw new IOException("Empty CSV cell in " + path);
                    row[i] = Integer.parseInt(p);
                }
                rows.add(row);
            }
        }
        if (rows.isEmpty()) throw new IOException("CSV grid is empty: " + path);
        int width = rows.get(0).length;
        int[][] weights = new int[rows.size()][width];
        for (int y = 0; y < rows.size(); y++) {
            if (rows.get(y).length != width) throw new IOException("Jagged CSV grid in " + path);
            weights[y] = rows.get(y);
        }
        return new Grid(weights);
    }

    public static void save(Grid grid, Path path) throws IOException {
        try (BufferedWriter bw = Files.newBufferedWriter(path)) {
            for (int y = 0; y < grid.getHeight(); y++) {
                StringBuilder sb = new StringBuilder();
                for (int x = 0; x < grid.getWidth(); x++) {
                    if (x > 0) sb.append(',');
                    sb.append(grid.getWeight(x, y));
                }
                bw.write(sb.toString());
                bw.newLine();
            }
        }
    }
}
