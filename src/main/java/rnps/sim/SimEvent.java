package rnps.sim;

import rnps.core.Coord;

public class SimEvent {
    public enum Type {
        BLOCK,
        UNBLOCK,
        SET_WEIGHT,
        MOVE_GOAL,
        MOVE_START
    }

    public final long frame;
    public final Type type;
    public final Coord cell;
    public final String agentId;
    public final Coord goal;
    public final int weight;

    public SimEvent(long frame, Type type, Coord cell, String agentId, Coord goal, int weight) {
        this.frame = frame;
        this.type = type;
        this.cell = cell;
        this.agentId = agentId;
        this.goal = goal;
        this.weight = weight;
    }

    public static SimEvent block(long frame, Coord cell) { return new SimEvent(frame, Type.BLOCK, cell, null, null, 0); }
    public static SimEvent unblock(long frame, Coord cell, int weight) { return new SimEvent(frame, Type.UNBLOCK, cell, null, null, weight); }
    public static SimEvent setWeight(long frame, Coord cell, int weight) { return new SimEvent(frame, Type.SET_WEIGHT, cell, null, null, weight); }
    public static SimEvent moveGoal(long frame, String agentId, Coord goal) { return new SimEvent(frame, Type.MOVE_GOAL, null, agentId, goal, 0); }
    public static SimEvent moveStart(long frame, String agentId, Coord start) { return new SimEvent(frame, Type.MOVE_START, start, agentId, null, 0); }
}
