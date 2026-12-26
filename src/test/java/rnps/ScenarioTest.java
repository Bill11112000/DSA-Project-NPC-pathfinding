package rnps;

import org.junit.jupiter.api.Test;
import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.PathResult;
import rnps.core.Planner;
import rnps.io.Scenario;
import rnps.io.ScenarioIO;
import rnps.sim.Agent;
import rnps.sim.FrameBudgetScheduler;
import rnps.sim.FrameReport;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ScenarioTest {

    @Test
    void churn100ScenarioLoadsAndGeneratesEvents() throws Exception {
        Path p = Path.of("src/main/resources/scenarios/defs/churn_100.json");
        Scenario s = ScenarioIO.load(p);
        assertEquals("churn_100", s.name);
        assertEquals(5, s.agents.size());
        assertNotNull(s.randomObstacles);
        assertEquals(100, s.randomObstacles.count);
        assertEquals(42, s.randomObstacles.seed);
        List<rnps.sim.SimEvent> evs = ScenarioIO.toSimEvents(s);
        assertEquals(0, evs.size());
    }

    @Test
    void hundredConsecutiveObstacleChangesViaScheduler() throws Exception {
        Path p = Path.of("src/main/resources/scenarios/defs/churn_100.json").toAbsolutePath();
        Scenario s = ScenarioIO.load(p);
        Grid grid = Main.loadGrid(Main.resolve(p.getParent(), s.map));
        Planner planner = new Planner(grid);
        FrameBudgetScheduler scheduler = new FrameBudgetScheduler(planner);
        scheduler.setMoveAgents(false);
        scheduler.setBatchSize(100);
        scheduler.setBudgetMs(100);
        for (Scenario.AgentDef a : s.agents) {
            scheduler.addAgent(new Agent(a.id, new Coord(a.start[0], a.start[1]), new Coord(a.goal[0], a.goal[1])));
        }
        scheduler.addEvents(FrameBudgetScheduler.generateRandomObstacleEvents(grid, s.randomObstacles.count, s.randomObstacles.startFrame, s.randomObstacles.seed));
        assertEquals(100, scheduler.getEvents().size());
        for (int i = 0; i < 100; i++) {
            FrameReport r = scheduler.tick();
            assertEquals(1, r.eventsApplied);
        }
        long completed = scheduler.getMetrics().getTotalQueries();
        assertTrue(completed >= 100);
        for (Agent a : scheduler.getAgents()) {
            PathResult last = a.getLastResult();
            assertNotNull(last);
            if (last.found) {
                assertEquals(a.getPosition(), last.path.get(0));
                assertEquals(a.getGoal(), last.path.get(last.path.size() - 1));
                for (int i = 1; i < last.path.size(); i++) {
                    Coord prev = last.path.get(i - 1);
                    Coord cur = last.path.get(i);
                    assertEquals(1, Math.abs(prev.x - cur.x) + Math.abs(prev.y - cur.y));
                }
            }
        }
    }
}
