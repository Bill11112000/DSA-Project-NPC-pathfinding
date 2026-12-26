package rnps.sim;

import rnps.core.Coord;
import rnps.core.PathResult;

import java.util.Collections;
import java.util.List;

public class Agent {
    private final String id;
    private Coord position;
    private Coord goal;
    private AgentStatus status = AgentStatus.STALE;
    private List<Coord> path = Collections.emptyList();
    private int pathIndex = 0; // index in path for current position
    private PathResult lastResult;

    public Agent(String id, Coord position, Coord goal) {
        this.id = id;
        this.position = position;
        this.goal = goal;
    }

    public String getId() { return id; }
    public Coord getPosition() { return position; }
    public void setPosition(Coord position) { this.position = position; }
    public Coord getGoal() { return goal; }
    public void setGoal(Coord goal) {
        if (goal != null && !goal.equals(this.goal)) {
            this.goal = goal;
            markStale();
        }
    }
    public AgentStatus getStatus() { return status; }
    public List<Coord> getPath() { return path; }
    public PathResult getLastResult() { return lastResult; }

    public void markStale() {
        if (status != AgentStatus.ARRIVED || (position != null && goal != null && !position.equals(goal))) {
            status = AgentStatus.STALE;
        }
        // keep last path for display but it is stale
    }

    public void setRouteResult(PathResult result) {
        this.lastResult = result;
        if (result != null && result.found) {
            this.path = result.path;
            this.pathIndex = 0;
            this.status = position.equals(goal) ? AgentStatus.ARRIVED : AgentStatus.READY;
        } else {
            this.path = Collections.emptyList();
            this.pathIndex = 0;
            this.status = AgentStatus.NO_PATH;
        }
    }

    public void defer() {
        if (status == AgentStatus.STALE) status = AgentStatus.DEFERRED;
    }

    public boolean needsReplan() {
        return status == AgentStatus.STALE || status == AgentStatus.DEFERRED;
    }

    public void stepAlongPath() {
        if (path == null || path.isEmpty()) return;
        // find current index if needed
        if (pathIndex < path.size() && path.get(pathIndex).equals(position)) {
            int next = pathIndex + 1;
            if (next < path.size()) {
                position = path.get(next);
                pathIndex = next;
            }
        } else {
            // resync
            for (int i = 0; i < path.size(); i++) {
                if (path.get(i).equals(position)) { pathIndex = i; break; }
            }
            if (pathIndex + 1 < path.size()) {
                pathIndex++;
                position = path.get(pathIndex);
            }
        }
        if (position.equals(goal)) status = AgentStatus.ARRIVED;
    }
}
