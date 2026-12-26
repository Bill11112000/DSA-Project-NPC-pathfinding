package rnps.sim;

import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.Metrics;
import rnps.core.PathResult;
import rnps.core.Planner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public class FrameBudgetScheduler {
    private final Planner planner;
    private final List<Agent> agents = new ArrayList<>();
    private final List<SimEvent> events = new ArrayList<>();
    private final Metrics metrics = new Metrics();

    private long frame = 0;
    private int nextAgentIndex = 0;
    private int budgetMs = 5;
    private int expansionCap = 20000;
    private int batchSize = 10;
    private boolean moveAgents = true;

    private int budgetOverrunsTotal = 0;
    private boolean obstacleWaveActive = false;
    private long lastObstacleMs = -1;
    private final List<Double> responsivenessMsSamples = new ArrayList<>();

    public FrameBudgetScheduler(Planner planner) {
        this.planner = planner;
    }

    public List<Agent> getAgents() { return agents; }
    public Metrics getMetrics() { return metrics; }
    public long getFrame() { return frame; }
    public int getBudgetOverrunsTotal() { return budgetOverrunsTotal; }

    public void setBudgetMs(int budgetMs) { this.budgetMs = Math.max(1, budgetMs); }
    public void setExpansionCap(int expansionCap) { this.expansionCap = Math.max(1, expansionCap); }
    public void setBatchSize(int batchSize) { this.batchSize = Math.max(1, batchSize); }
    public void setMoveAgents(boolean moveAgents) { this.moveAgents = moveAgents; }
    public int getBudgetMs() { return budgetMs; }
    public int getExpansionCap() { return expansionCap; }
    public int getBatchSize() { return batchSize; }

    public void addAgent(Agent agent) { agents.add(agent); }

    public void clearAgents() { agents.clear(); nextAgentIndex = 0; }

    public void addEvents(List<SimEvent> evs) { events.addAll(evs); events.sort(Comparator.comparingLong(e -> e.frame)); }

    public List<SimEvent> getEvents() { return events; }

    public void reset() {
        frame = 0;
        nextAgentIndex = 0;
        budgetOverrunsTotal = 0;
        obstacleWaveActive = false;
        lastObstacleMs = -1;
        responsivenessMsSamples.clear();
        metrics.reset();
        for (Agent a : agents) a.markStale();
    }

    public FrameReport tick() {
        long tFrameStart = System.nanoTime();
        int eventsApplied = applyDueEvents();
        int completed = 0;
        int deferred = 0;
        boolean overrun = false;
        List<Double> queryTimes = new ArrayList<>();

        int attempts = 0;
        int maxAttempts = Math.max(agents.size(), 1);
        while (attempts < maxAttempts && completed < batchSize && hasNeedingReplan()) {
            attempts++;
            Agent agent = nextAgentNeedingReplan();
            if (agent == null) break;

            long elapsedMs = (System.nanoTime() - tFrameStart) / 1_000_000;
            if (elapsedMs >= budgetMs) {
                overrun = true;
                break;
            }

            PathResult result = planner.route(agent.getPosition(), agent.getGoal());
            metrics.record(result);
            agent.setRouteResult(result);
            queryTimes.add(result.timeMs());
            completed++;

            if (obstacleWaveActive) {
                responsivenessMsSamples.add((double) (System.currentTimeMillis() - lastObstacleMs));
            }

            if (result.expandedCells > expansionCap) {
                overrun = true;
            }

            long elapsedMsAfter = (System.nanoTime() - tFrameStart) / 1_000_000;
            if (elapsedMsAfter >= budgetMs && hasNeedingReplan()) {
                overrun = true;
                break;
            }
        }

        // defer remaining stale agents (they were not serviced this frame)
        for (Agent a : agents) {
            if (a.needsReplan()) {
                a.defer();
                deferred++;
            }
        }

        if (overrun) budgetOverrunsTotal++;

        if (moveAgents) {
            for (Agent a : agents) {
                if (a.getStatus() == AgentStatus.READY) a.stepAlongPath();
            }
        }

        double avg = avg(queryTimes);
        double p95 = p95(queryTimes);
        int staleAgents = countNeedingReplan();
        double respAvg = avg(responsivenessMsSamples);
        // responsiveness sample is coarse (wall clock per completed replan after obstacle) - keep limited
        if (responsivenessMsSamples.size() > 500) {
            responsivenessMsSamples.subList(0, responsivenessMsSamples.size() - 500).clear();
        }
        // clear obstacle marker once no one is stale from this wave
        if (!hasNeedingReplan()) { obstacleWaveActive = false; lastObstacleMs = -1; }

        metrics.sampleMemory();
        FrameReport report = new FrameReport(frame, completed, deferred, staleAgents, overrun ? 1 : 0,
                avg, p95, eventsApplied, completed, respAvg, metrics.getPeakMemoryMb());
        frame++;
        return report;
    }

    private int applyDueEvents() {
        int applied = 0;
        boolean obstacleChanged = false;
        for (SimEvent e : events) {
            if (e.frame != frame) continue;
            applied++;
            switch (e.type) {
                case BLOCK -> {
                    planner.block(e.cell);
                    obstacleChanged = true;
                }
                case UNBLOCK -> {
                    planner.unblock(e.cell, e.weight <= 0 ? 1 : e.weight);
                    obstacleChanged = true;
                }
                case SET_WEIGHT -> {
                    planner.setWeight(e.cell, Math.max(0, e.weight));
                    obstacleChanged = true;
                }
                case MOVE_GOAL -> {
                    Agent a = findAgent(e.agentId);
                    if (a != null) a.setGoal(e.goal);
                }
                case MOVE_START -> {
                    Agent a = findAgent(e.agentId);
                    if (a != null) { a.setPosition(e.cell); a.markStale(); }
                }
            }
        }
        if (obstacleChanged) {
            for (Agent a : agents) a.markStale();
            obstacleWaveActive = true;
            lastObstacleMs = System.currentTimeMillis();
        }
        return applied;
    }

    private Agent findAgent(String id) {
        for (Agent a : agents) if (a.getId().equals(id)) return a;
        return null;
    }

    private boolean hasNeedingReplan() {
        for (Agent a : agents) if (a.needsReplan()) return true;
        return false;
    }

    private int countNeedingReplan() {
        int c = 0;
        for (Agent a : agents) if (a.needsReplan()) c++;
        return c;
    }

    private Agent nextAgentNeedingReplan() {
        if (agents.isEmpty()) return null;
        int n = agents.size();
        for (int i = 0; i < n; i++) {
            int idx = (nextAgentIndex + i) % n;
            Agent a = agents.get(idx);
            if (a.needsReplan()) {
                nextAgentIndex = (idx + 1) % n;
                return a;
            }
        }
        return null;
    }

    private static double avg(List<Double> vals) {
        if (vals.isEmpty()) return 0.0;
        double s = 0; for (double v : vals) s += v; return s / vals.size();
    }

    private static double p95(List<Double> vals) {
        if (vals.isEmpty()) return 0.0;
        List<Double> copy = new ArrayList<>(vals);
        copy.sort(Double::compareTo);
        int idx = (int) Math.ceil(0.95 * copy.size()) - 1;
        idx = Math.max(0, Math.min(idx, copy.size() - 1));
        return copy.get(idx);
    }

    // Utility to generate random obstacles as events
    public static List<SimEvent> generateRandomObstacleEvents(Grid grid, int count, long startFrame, long seed) {
        List<SimEvent> out = new ArrayList<>();
        Random rnd = new Random(seed);
        for (int i = 0; i < count; i++) {
            int x = rnd.nextInt(grid.getWidth());
            int y = rnd.nextInt(grid.getHeight());
            long frame = startFrame + i;
            if (rnd.nextBoolean()) out.add(SimEvent.block(frame, new Coord(x, y)));
            else out.add(SimEvent.unblock(frame, new Coord(x, y), 1 + rnd.nextInt(4)));
        }
        return out;
    }
}
