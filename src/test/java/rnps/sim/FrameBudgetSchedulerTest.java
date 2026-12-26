package rnps.sim;

import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.Planner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class FrameBudgetSchedulerTest {
    @Test
    void schedulerProcessesAgentsAndReports() {
        Grid g = new Grid(20, 20, 1);
        Planner p = new Planner(g);
        FrameBudgetScheduler s = new FrameBudgetScheduler(p);
        s.setBudgetMs(10);
        s.setBatchSize(5);
        s.setExpansionCap(100000);
        for (int i = 0; i < 20; i++) {
            s.addAgent(new Agent("a" + i, new Coord(0, i), new Coord(19, i)));
        }
        FrameReport r1 = s.tick();
        assertTrue(r1.queriesCompleted > 0);
        assertTrue(r1.queriesCompleted <= 5);
        // run a few more frames to finish
        for (int i = 0; i < 10; i++) s.tick();
        long done = s.getAgents().stream().filter(a -> a.getStatus() == AgentStatus.READY || a.getStatus() == AgentStatus.ARRIVED).count();
        assertTrue(done >= 15);
    }
}
