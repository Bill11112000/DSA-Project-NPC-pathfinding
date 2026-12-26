package rnps.io;

import rnps.core.Coord;
import rnps.sim.SimEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal JSON parser/loader for our controlled scenario format (no external deps).
 * Supports the Scenario structure used by built-in scenarios.
 */
public final class ScenarioIO {
    private ScenarioIO() {}

    public static Scenario load(Path path) throws IOException {
        String json = Files.readString(path);
        Scenario s = new Scenario();
        s.name = getString(json, "name", path.getFileName().toString());
        s.map = getString(json, "map", null);
        s.budgetMs = getInt(json, "budgetMs", 5);
        s.batchSize = getInt(json, "batchSize", 10);
        s.expansionCap = getInt(json, "expansionCap", 20000);
        s.agents = parseAgents(json);
        s.events = parseEvents(json);
        s.randomObstacles = parseRandomObstacles(json);
        return s;
    }

    public static List<SimEvent> toSimEvents(Scenario scenario) {
        List<SimEvent> out = new ArrayList<>();
        for (Scenario.EventDef e : scenario.events) {
            String t = e.type == null ? "" : e.type.toLowerCase();
            switch (t) {
                case "block" -> out.add(SimEvent.block(e.frame, toCoord(e.cell, "cell")));
                case "unblock" -> out.add(SimEvent.unblock(e.frame, toCoord(e.cell, "cell"), e.weight <= 0 ? 1 : e.weight));
                case "set_weight", "setweight", "weight" -> out.add(SimEvent.setWeight(e.frame, toCoord(e.cell, "cell"), e.weight));
                case "move_goal", "movegoal" -> out.add(SimEvent.moveGoal(e.frame, e.agentId, toCoord(e.goal, "goal")));
                case "move_start", "movestart" -> out.add(SimEvent.moveStart(e.frame, e.agentId, toCoord(e.start, "start")));
                default -> throw new IllegalArgumentException("Unknown event type: " + e.type);
            }
        }
        return out;
    }

    private static Coord toCoord(int[] arr, String name) {
        if (arr == null || arr.length != 2) throw new IllegalArgumentException("Invalid coord for " + name);
        return new Coord(arr[0], arr[1]);
    }

    private static String getString(String json, String key, String def) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"(.*?)\"", Pattern.DOTALL);
        Matcher m = p.matcher(json);
        return m.find() ? unescape(m.group(1)) : def;
    }

    private static int getInt(String json, String key, int def) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)");
        Matcher m = p.matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    private static long getLong(String json, String key, long def) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)");
        Matcher m = p.matcher(json);
        return m.find() ? Long.parseLong(m.group(1)) : def;
    }

    private static List<Scenario.AgentDef> parseAgents(String json) {
        List<Scenario.AgentDef> list = new ArrayList<>();
        String arr = getArray(json, "agents");
        if (arr == null) return list;
        for (String obj : splitObjects(arr)) {
            Scenario.AgentDef a = new Scenario.AgentDef();
            a.id = getString(obj, "id", "a" + list.size());
            a.start = getIntArray(obj, "start");
            a.goal = getIntArray(obj, "goal");
            if (a.start != null && a.goal != null) list.add(a);
        }
        return list;
    }

    private static List<Scenario.EventDef> parseEvents(String json) {
        List<Scenario.EventDef> list = new ArrayList<>();
        String arr = getArray(json, "events");
        if (arr == null) return list;
        for (String obj : splitObjects(arr)) {
            Scenario.EventDef e = new Scenario.EventDef();
            e.frame = getLong(obj, "frame", 0);
            e.type = getString(obj, "type", "");
            e.cell = getIntArray(obj, "cell");
            e.agentId = getString(obj, "agentId", getString(obj, "agent", null));
            e.goal = getIntArray(obj, "goal");
            e.start = getIntArray(obj, "start");
            e.weight = getInt(obj, "weight", 1);
            list.add(e);
        }
        return list;
    }

    private static Scenario.RandomObstaclesDef parseRandomObstacles(String json) {
        String obj = getObject(json, "randomObstacles");
        if (obj == null) return null;
        Scenario.RandomObstaclesDef r = new Scenario.RandomObstaclesDef();
        r.seed = getLong(obj, "seed", 42);
        r.count = getInt(obj, "count", 0);
        r.startFrame = getLong(obj, "startFrame", 0);
        return r;
    }

    private static String getArray(String json, String key) {
        int keyIdx = indexOfKey(json, key);
        if (keyIdx < 0) return null;
        int colon = json.indexOf(':', keyIdx);
        int start = json.indexOf('[', colon);
        if (start < 0) return null;
        int end = findMatching(json, start, '[', ']');
        return json.substring(start + 1, end);
    }

    private static String getObject(String json, String key) {
        int keyIdx = indexOfKey(json, key);
        if (keyIdx < 0) return null;
        int colon = json.indexOf(':', keyIdx);
        int start = json.indexOf('{', colon);
        if (start < 0) return null;
        int end = findMatching(json, start, '{', '}');
        return json.substring(start + 1, end);
    }

    private static int indexOfKey(String json, String key) {
        String needle = "\"" + key + "\"";
        return json.indexOf(needle);
    }

    private static int findMatching(String s, int start, char open, char close) {
        int depth = 0;
        boolean inStr = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' && (i == 0 || s.charAt(i - 1) != '\\')) inStr = !inStr;
            if (inStr) continue;
            if (c == open) depth++;
            else if (c == close) {
                depth--;
                if (depth == 0) return i;
            }
        }
        return s.length() - 1;
    }

    private static List<String> splitObjects(String arrayContent) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < arrayContent.length()) {
            char c = arrayContent.charAt(i);
            if (c == '{') {
                int end = findMatching(arrayContent, i, '{', '}');
                out.add(arrayContent.substring(i + 1, end));
                i = end + 1;
            } else {
                i++;
            }
        }
        return out;
    }

    private static int[] getIntArray(String obj, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*\\]");
        Matcher m = p.matcher(obj);
        if (!m.find()) return null;
        return new int[] { Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) };
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\");
    }
}
