package rnps.io;

import rnps.core.Grid;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class AsciiGridIO {
    private AsciiGridIO() {}

    /**
     * Loads an ASCII grid.
     * Supported chars:
     *   '#' = blocked
     *   '.' = cost 1
     *   '~' = cost 4
     *   '1'-'9' = that numeric cost
     *   'S' = cost 1 (start marker convenience)
     *   'G' = cost 1 (goal marker convenience)
     * Spaces are ignored at line ends. Empty lines ignored.
     */
    public static Grid load(Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(path)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.replace("\r", "");
                if (line.trim().isEmpty()) continue;
                // Allow comments
                if (line.trim().startsWith("//") || line.trim().startsWith("#!") ) continue;
                lines.add(line);
            }
        }
        if (lines.isEmpty()) throw new IOException("ASCII grid is empty: " + path);
        int width = 0;
        for (String l : lines) width = Math.max(width, l.length());
        int height = lines.size();
        int[][] weights = new int[height][width];
        for (int y = 0; y < height; y++) {
            String line = lines.get(y);
            for (int x = 0; x < width; x++) {
                char c = x < line.length() ? line.charAt(x) : '.';
                weights[y][x] = charToWeight(c);
            }
        }
        return new Grid(weights);
    }

    public static void save(Grid grid, Path path) throws IOException {
        try (BufferedWriter bw = Files.newBufferedWriter(path)) {
            for (int y = 0; y < grid.getHeight(); y++) {
                StringBuilder sb = new StringBuilder();
                for (int x = 0; x < grid.getWidth(); x++) {
                    sb.append(weightToChar(grid.getWeight(x, y)));
                }
                bw.write(sb.toString());
                bw.newLine();
            }
        }
    }

    private static int charToWeight(char c) {
        return switch (c) {
            case '#' -> 0;
            case '.', 'S', 'G' -> 1;
            case '~' -> 4;
            case ':' -> 2;
            case '=' -> 3;
            default -> {
                if (c >= '1' && c <= '9') yield c - '0';
                throw new IllegalArgumentException("Unsupported ASCII grid char: '" + c + "'");
            }
        };
    }

    private static char weightToChar(int w) {
        if (w <= 0) return '#';
        if (w == 1) return '.';
        if (w == 2) return ':';
        if (w == 3) return '=';
        if (w == 4) return '~';
        if (w >= 5 && w <= 9) return (char) ('0' + w);
        return '9'; // clamp display; CSV preserves exact values
    }
}
