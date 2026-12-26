package rnps.sim;

public class FrameReport {
    public final long frame;
    public final int queriesCompleted;
    public final int queriesDeferred;
    public final int staleAgents;
    public final int budgetOverruns;
    public final double avgQueryMs;
    public final double p95QueryMs;
    public final int eventsApplied;
    public final long replansAfterObstacle;
    public final double avgResponsivenessMs; // for replans triggered by obstacle changes
    public final double peakMemoryMb;

    public FrameReport(long frame, int queriesCompleted, int queriesDeferred, int staleAgents, int budgetOverruns,
                       double avgQueryMs, double p95QueryMs, int eventsApplied,
                       long replansAfterObstacle, double avgResponsivenessMs, double peakMemoryMb) {
        this.frame = frame;
        this.queriesCompleted = queriesCompleted;
        this.queriesDeferred = queriesDeferred;
        this.staleAgents = staleAgents;
        this.budgetOverruns = budgetOverruns;
        this.avgQueryMs = avgQueryMs;
        this.p95QueryMs = p95QueryMs;
        this.eventsApplied = eventsApplied;
        this.replansAfterObstacle = replansAfterObstacle;
        this.avgResponsivenessMs = avgResponsivenessMs;
        this.peakMemoryMb = peakMemoryMb;
    }
}
