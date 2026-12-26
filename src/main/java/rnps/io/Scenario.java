package rnps.io;

import java.util.ArrayList;
import java.util.List;

public class Scenario {
    public String name;
    public String map; // path relative to scenario def or absolute
    public List<AgentDef> agents = new ArrayList<>();
    public List<EventDef> events = new ArrayList<>();
    public RandomObstaclesDef randomObstacles;
    public int budgetMs = 5;
    public int batchSize = 10;
    public int expansionCap = 20000;

    public static class AgentDef {
        public String id;
        public int[] start; // [x,y]
        public int[] goal;  // [x,y]
    }

    public static class EventDef {
        public long frame;
        public String type; // block, unblock, set_weight, move_goal, move_start
        public int[] cell;
        public String agentId;
        public int[] goal;
        public int[] start;
        public int weight = 1;
    }

    public static class RandomObstaclesDef {
        public long seed = 42;
        public int count = 0;
        public long startFrame = 0;
    }
}
