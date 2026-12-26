package rnps;

import rnps.benchmark.BenchmarkRunner;
import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.MapGenerator;
import rnps.core.PathResult;
import rnps.core.Planner;
import rnps.gui.SandboxApp;
import rnps.io.AsciiGridIO;
import rnps.io.CsvGridIO;
import rnps.io.Scenario;
import rnps.io.ScenarioIO;
import rnps.sim.Agent;
import rnps.sim.FrameBudgetScheduler;

import java.nio.file.Path;
import java.util.Locale;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            SandboxApp.launch();
            return;
        }
        String cmd = args[0].toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "gui" -> {
                if (argPath(args, "--scenario", null) != null) {
                    System.err.println("The GUI no longer supports --scenario; run 'gui' for the single sandbox window.");
                    System.exit(2);
                }
                SandboxApp.launch();
            }
            case "benchmark" -> BenchmarkRunner.main(tail(args));
            case "scenario" -> runScenario(args);
            case "route" -> runSingleRoute(args);
            case "generate-map", "random-map" -> generateMap(args);
            case "help", "-h", "--help" -> printUsage();
            default -> {
                System.err.println("Unknown command: " + cmd);
                printUsage();
                System.exit(2);
            }
        }
    }

    private static void runScenario(String[] args) throws Exception {
        Path scenarioPath = argPath(args, "--scenario", null);
        if (scenarioPath == null) throw new IllegalArgumentException("Missing --scenario <path>");
        Scenario scenario = ScenarioIO.load(scenarioPath);
        Path base = scenarioPath.toAbsolutePath().getParent();
        Grid grid = loadGrid(resolve(base, scenario.map));
        Planner planner = new Planner(grid);
        FrameBudgetScheduler scheduler = new FrameBudgetScheduler(planner);
        scheduler.setBudgetMs(scenario.budgetMs);
        scheduler.setBatchSize(scenario.batchSize);
        scheduler.setExpansionCap(scenario.expansionCap);
        for (Scenario.AgentDef a : scenario.agents) {
            scheduler.addAgent(new Agent(a.id, new Coord(a.start[0], a.start[1]), new Coord(a.goal[0], a.goal[1])));
        }
        scheduler.addEvents(ScenarioIO.toSimEvents(scenario));
        if (scenario.randomObstacles != null && scenario.randomObstacles.count > 0) {
            scheduler.addEvents(FrameBudgetScheduler.generateRandomObstacleEvents(grid, scenario.randomObstacles.count, scenario.randomObstacles.startFrame, scenario.randomObstacles.seed));
        }
        int frames = argInt(args, "--frames", 200);
        for (int i = 0; i < frames; i++) {
            var r = scheduler.tick();
            if (i % 10 == 0 || i == frames - 1) {
                System.out.printf(Locale.ROOT, "frame=%d completed=%d deferred=%d stale=%d overruns=%d avgMs=%.3f p95Ms=%.3f peakMb=%.1f%n",
                        r.frame, r.queriesCompleted, r.queriesDeferred, r.staleAgents, r.budgetOverruns, r.avgQueryMs, r.p95QueryMs, r.peakMemoryMb);
            }
        }
        System.out.println("Done. totalQueries=" + scheduler.getMetrics().getTotalQueries() + " totalOverruns=" + scheduler.getBudgetOverrunsTotal());
    }

    private static void runSingleRoute(String[] args) throws Exception {
        Path mapPath = argPath(args, "--map", null);
        if (mapPath == null) throw new IllegalArgumentException("Missing --map <path>");
        Grid grid = loadGrid(mapPath);
        Coord start = parseCoord(argString(args, "--start", "0,0"));
        Coord goal = parseCoord(argString(args, "--goal", (grid.getWidth() - 1) + "," + (grid.getHeight() - 1)));
        Planner planner = new Planner(grid);
        PathResult r = planner.route(start, goal);
        System.out.println(r);
        if (r.found) System.out.println("path=" + r.path);
    }

    private static void generateMap(String[] args) throws Exception {
        int width = argInt(args, "--width", 30);
        int height = argInt(args, "--height", 20);
        long seed = Long.parseLong(argString(args, "--seed", "42"));
        double blocked = Double.parseDouble(argString(args, "--blocked", String.valueOf(MapGenerator.DEFAULT_BLOCKED_RATIO)));
        boolean connected = hasFlag(args, "--connected");
        String format = argString(args, "--format", "csv").toLowerCase(Locale.ROOT);
        String outArg = argString(args, "--out", null);
        if (outArg == null) throw new IllegalArgumentException("Missing --out <path>");

        Grid grid = MapGenerator.generate(width, height, seed, blocked, connected);
        Path out = Path.of(outArg);
        if (out.toAbsolutePath().getParent() != null) {
            java.nio.file.Files.createDirectories(out.toAbsolutePath().getParent());
        }
        if (format.equals("ascii")) AsciiGridIO.save(grid, out);
        else if (format.equals("csv")) CsvGridIO.save(grid, out);
        else throw new IllegalArgumentException("--format must be csv or ascii");

        System.out.println("Generated " + width + "x" + height + " " + format.toUpperCase(Locale.ROOT)
                + " map (seed=" + seed + ", blocked=" + blocked + ", connected=" + connected + ") -> " + out.toAbsolutePath());
    }

    public static Grid loadGrid(Path path) throws Exception {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".csv")) return CsvGridIO.load(path);
        return AsciiGridIO.load(path);
    }

    public static Path resolve(Path base, String relOrAbs) {
        Path p = Path.of(relOrAbs);
        if (p.isAbsolute()) return p;
        // also try classpath-style relative to cwd
        Path fromBase = base.resolve(p).normalize();
        if (fromBase.toFile().exists()) return fromBase;
        if (p.toFile().exists()) return p;
        return fromBase;
    }

    private static Coord parseCoord(String s) {
        String[] parts = s.split(",");
        if (parts.length != 2) throw new IllegalArgumentException("Coord must be x,y: " + s);
        return new Coord(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
    }

    private static String argString(String[] args, String name, String def) {
        for (int i = 0; i < args.length - 1; i++) if (args[i].equals(name)) return args[i + 1];
        return def;
    }

    private static int argInt(String[] args, String name, int def) {
        String v = argString(args, name, null);
        return v == null ? def : Integer.parseInt(v);
    }

    private static boolean hasFlag(String[] args, String flag) {
        for (String a : args) if (a.equals(flag)) return true;
        return false;
    }

    private static Path argPath(String[] args, String name, String def) {
        String v = argString(args, name, def);
        return v == null ? null : Path.of(v);
    }

    private static String[] tail(String[] args) {
        if (args.length <= 1) return new String[0];
        String[] out = new String[args.length - 1];
        System.arraycopy(args, 1, out, 0, out.length);
        return out;
    }

    private static void printUsage() {
        System.out.println("Reactive NPC Pathfinding Sandbox (Java, Dijkstra-only, 4-direction)");
        System.out.println("Usage:");
        System.out.println("  gui                           (single GUI window; Multi-NPC / Single-NPC modes)");
        System.out.println("  scenario --scenario <path> [--frames N]");
        System.out.println("  route --map <map.csv|.ascii> --start x,y --goal x,y");
        System.out.println("  generate-map --width 30 --height 20 --seed 42 --blocked 0.12 --format csv|ascii --out <path> [--connected]");
        System.out.println("  benchmark --sizes 50,100,200,300,500 --out benchmarks/results/latest.csv");
    }
}
