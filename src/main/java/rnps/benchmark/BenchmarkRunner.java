package rnps.benchmark;

import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.MapGenerator;
import rnps.core.Metrics;
import rnps.core.PathResult;
import rnps.core.Planner;
import rnps.sim.Agent;
import rnps.sim.FrameBudgetScheduler;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class BenchmarkRunner {
    public static void main(String[] args) throws Exception {
        List<Integer> sizes = parseSizes(argString(args, "--sizes", "50,100,200,300,500"));
        Path out = Path.of(argString(args, "--out", "benchmarks/results/latest.csv"));
        int queriesPerSize = argInt(args, "--queries", 200);
        int agents = argInt(args, "--agents", 100);
        int frames = argInt(args, "--frames", 50);
        int budgetMs = argInt(args, "--budget-ms", 5);
        int batchSize = argInt(args, "--batch-size", 20);
        int expansionCap = argInt(args, "--expansion-cap", 200000);
        long seed = Long.parseLong(argString(args, "--seed", "42"));

        Files.createDirectories(out.toAbsolutePath().getParent());
        List<String> lines = new ArrayList<>();
        lines.add("algorithm,size,queries,avg_ms,p95_ms,expanded_total,peak_mb,no_path,queries_per_frame,budget_overruns,notes");

        for (int size : sizes) {
            System.out.println("Benchmarking Dijkstra on " + size + "x" + size + "...");
            Result r = runCase(size, queriesPerSize, agents, frames, budgetMs, batchSize, expansionCap, seed + size);
            lines.add(String.format(Locale.ROOT,
                    "dijkstra,%d,%d,%.4f,%.4f,%d,%.2f,%d,%.2f,%d,%s",
                    size, r.queries, r.avgMs, r.p95Ms, r.expandedTotal, r.peakMb, r.noPath, r.queriesPerFrame, r.budgetOverruns,
                    quote("4-dir;terrain=1..4;dynamic_obstacles")));
        }

        try (BufferedWriter bw = Files.newBufferedWriter(out)) {
            for (String line : lines) { bw.write(line); bw.newLine(); }
        }
        System.out.println("Benchmark written to " + out.toAbsolutePath());
        for (String line : lines) System.out.println(line);
    }

    private static Result runCase(int size, int queriesPerSize, int agentCount, int frames, int budgetMs, int batchSize, int expansionCap, long seed) {
        Grid grid = makeGrid(size, size, seed);
        Planner planner = new Planner(grid);
        FrameBudgetScheduler scheduler = new FrameBudgetScheduler(planner);
        scheduler.setBudgetMs(budgetMs);
        scheduler.setBatchSize(batchSize);
        scheduler.setExpansionCap(expansionCap);
        scheduler.setMoveAgents(false); // keep benchmark focused on query throughput

        Random rnd = new Random(seed);
        for (int i = 0; i < agentCount; i++) {
            Coord start = randomWalkable(grid, rnd);
            Coord goal = randomWalkable(grid, rnd);
            scheduler.addAgent(new Agent("a" + i, start, goal));
        }
        // dynamic obstacles during frames
        scheduler.addEvents(FrameBudgetScheduler.generateRandomObstacleEvents(grid, Math.min(size, 200), 0, seed ^ 0x55AA55AAL));

        Metrics m = scheduler.getMetrics();
        int totalCompleted = 0;
        for (int f = 0; f < frames; f++) {
            var report = scheduler.tick();
            totalCompleted += report.queriesCompleted;
            // refresh some goals to keep load realistic
            if (f % 5 == 0) {
                for (int i = 0; i < Math.min(10, scheduler.getAgents().size()); i++) {
                    Agent a = scheduler.getAgents().get(rnd.nextInt(scheduler.getAgents().size()));
                    a.setGoal(randomWalkable(grid, rnd));
                }
            }
        }

        // If still short on queries (e.g. very tight budget), run direct routing to hit target count for algorithm stats.
        while (m.getTotalQueries() < queriesPerSize) {
            Coord s = randomWalkable(grid, rnd);
            Coord g = randomWalkable(grid, rnd);
            PathResult pr = planner.route(s, g);
            m.record(pr);
            totalCompleted++;
        }

        double queriesPerFrame = frames == 0 ? 0 : (double) totalCompleted / frames;
        return new Result((int) m.getTotalQueries(), m.avgTimeMs(), m.p95TimeMs(), m.getTotalExpanded(), m.getPeakMemoryMb(), m.getNoPathCount(), queriesPerFrame, scheduler.getBudgetOverrunsTotal());
    }

    private static Grid makeGrid(int w, int h, long seed) {
        Grid grid = MapGenerator.generate(w, h, seed, 0.12, false);
        // keep corners usable to reduce trivial all-blocked starts
        grid.unblock(new Coord(0, 0), 1);
        grid.unblock(new Coord(w - 1, h - 1), 1);
        return grid;
    }

    private static Coord randomWalkable(Grid grid, Random rnd) {
        for (int i = 0; i < 10000; i++) {
            int x = rnd.nextInt(grid.getWidth());
            int y = rnd.nextInt(grid.getHeight());
            if (grid.isWalkable(x, y)) return new Coord(x, y);
        }
        return new Coord(0, 0);
    }

    private static List<Integer> parseSizes(String s) {
        List<Integer> out = new ArrayList<>();
        for (String p : s.split(",")) {
            p = p.trim();
            if (!p.isEmpty()) out.add(Integer.parseInt(p));
        }
        return out;
    }

    private static String argString(String[] args, String name, String def) {
        for (int i = 0; i < args.length - 1; i++) if (args[i].equals(name)) return args[i + 1];
        return def;
    }
    private static int argInt(String[] args, String name, int def) {
        String v = argString(args, name, null); return v == null ? def : Integer.parseInt(v);
    }
    private static String quote(String s) { return "\"" + s.replace("\"", "'") + "\""; }

    private static class Result {
        final int queries; final double avgMs; final double p95Ms; final long expandedTotal; final double peakMb; final long noPath; final double queriesPerFrame; final int budgetOverruns;
        Result(int queries, double avgMs, double p95Ms, long expandedTotal, double peakMb, long noPath, double queriesPerFrame, int budgetOverruns) {
            this.queries = queries; this.avgMs = avgMs; this.p95Ms = p95Ms; this.expandedTotal = expandedTotal; this.peakMb = peakMb; this.noPath = noPath; this.queriesPerFrame = queriesPerFrame; this.budgetOverruns = budgetOverruns;
        }
    }
}
