package rnps.gui;

import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.SearchSnapshot;
import rnps.sim.Agent;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@SuppressWarnings({"serial", "this-escape"})
public class GridCanvas extends JPanel {
    private static final long serialVersionUID = 1L;

    private Grid grid;
    private List<Agent> agents = new ArrayList<>();
    private List<Coord> currentPath = new ArrayList<>();
    private Coord selectedStart;
    private Coord selectedGoal;
    private Set<Coord> frontier = new HashSet<>();
    private Set<Coord> explored = new HashSet<>();
    private Coord currentNode;
    private Coord hoverCell;

    private static final Color[] PAIR_COLORS = {
        new Color(220, 70, 70),    new Color(230, 130, 40),   new Color(70, 160, 220),
        new Color(150, 90, 220),   new Color(40, 170, 130),   new Color(200, 80, 160),
        new Color(120, 150, 40),   new Color(60, 120, 210),   new Color(210, 100, 100),
        new Color(40, 150, 180),   new Color(170, 110, 60),   new Color(110, 80, 180)
    };

    private int cellSize = 24;

    public GridCanvas(Grid grid) {
        this.grid = grid;
        setBackground(new Color(30, 30, 30));
        setPreferredSize(new Dimension(grid.getWidth() * cellSize + 1, grid.getHeight() * cellSize + 1));
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    public void setAgents(List<Agent> agents) { this.agents = agents; repaint(); }
    public void setCurrentPath(List<Coord> path) { this.currentPath = path == null ? List.of() : path; repaint(); }
    public void setSelectedStart(Coord c) { this.selectedStart = c; repaint(); }
    public void setSelectedGoal(Coord c) { this.selectedGoal = c; repaint(); }
    public void setHoverCell(Coord c) { this.hoverCell = c; }

    public void setInspectionSnapshot(SearchSnapshot snap) {
        if (snap == null) {
            frontier.clear(); explored.clear(); currentNode = null;
        } else {
            frontier = new HashSet<>(snap.frontier);
            explored = new HashSet<>(snap.explored);
            currentNode = snap.current;
        }
        repaint();
    }

    public void clearInspection() {
        frontier.clear(); explored.clear(); currentNode = null; repaint();
    }

    public Coord toCell(Point p) {
        if (grid == null) return null;
        int x = p.x / cellSize;
        int y = p.y / cellSize;
        if (x < 0 || y < 0 || x >= grid.getWidth() || y >= grid.getHeight()) return null;
        return new Coord(x, y);
    }

    @Override
    public String getToolTipText(java.awt.event.MouseEvent event) {
        Coord c = toCell(event.getPoint());
        if (c == null || grid == null) return null;
        int w = grid.getWeight(c);
        String terrain = (w <= 0) ? "blocked" : "weight=" + w;
        return c + " " + terrain;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        if (grid == null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = grid.getWidth();
        int h = grid.getHeight();

        // cells
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int weight = grid.getWeight(x, y);
                g.setColor(colorForWeight(weight));
                g.fillRect(x * cellSize, y * cellSize, cellSize, cellSize);
            }
        }

        // explored/frontier overlays
        g.setColor(new Color(80, 140, 255, 70));
        for (Coord c : explored) {
            g.fillRect(c.x * cellSize, c.y * cellSize, cellSize, cellSize);
        }
        g.setColor(new Color(255, 220, 60, 110));
        for (Coord c : frontier) {
            g.fillRect(c.x * cellSize, c.y * cellSize, cellSize, cellSize);
        }
        if (currentNode != null) {
            g.setColor(new Color(255, 120, 0, 180));
            g.fillRect(currentNode.x * cellSize, currentNode.y * cellSize, cellSize, cellSize);
        }

        // selected path
        if (currentPath.size() > 1) {
            Stroke oldStroke = g.getStroke();
            g.setColor(new Color(0, 255, 200, 200));
            g.setStroke(new BasicStroke(Math.max(2f, cellSize * 0.18f)));
            for (int i = 0; i < currentPath.size() - 1; i++) {
                Coord a = currentPath.get(i);
                Coord b = currentPath.get(i + 1);
                g.drawLine(a.x * cellSize + cellSize / 2, a.y * cellSize + cellSize / 2,
                        b.x * cellSize + cellSize / 2, b.y * cellSize + cellSize / 2);
            }
            g.setStroke(oldStroke);
        }

        // grid lines
        g.setColor(new Color(60, 60, 60));
        for (int x = 0; x <= w; x++) g.drawLine(x * cellSize, 0, x * cellSize, h * cellSize);
        for (int y = 0; y <= h; y++) g.drawLine(0, y * cellSize, w * cellSize, y * cellSize);

        // weights
        if (cellSize >= 22) {
            g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(9, cellSize / 2 - 2)));
            FontMetrics fm = g.getFontMetrics();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int weight = grid.getWeight(x, y);
                    String s = weight <= 0 ? "#" : String.valueOf(weight);
                    g.setColor(weight <= 0 ? Color.WHITE : new Color(230, 230, 230, 180));
                    int tx = x * cellSize + (cellSize - fm.stringWidth(s)) / 2;
                    int ty = y * cellSize + (cellSize + fm.getAscent() - fm.getDescent()) / 2;
                    g.drawString(s, tx, ty);
                }
            }
        }

        // agents and goals, paired by index: a0 <-> g0, a1 <-> g1, ...
        for (int i = 0; i < agents.size(); i++) {
            Agent a = agents.get(i);
            Coord goal = a.getGoal();
            if (goal != null) {
                g.setColor(colorForPair(i));
                fillCenteredOval(g, goal.x, goal.y, 0.72);
                g.setColor(Color.WHITE);
                drawCenteredString(g, goal.x, goal.y, "g" + i);
            }
        }
        for (int i = 0; i < agents.size(); i++) {
            Agent a = agents.get(i);
            Coord pos = a.getPosition();
            if (pos != null) {
                int size = (int) (cellSize * 0.78);
                int ox = pos.x * cellSize + (cellSize - size) / 2;
                int oy = pos.y * cellSize + (cellSize - size) / 2;
                g.setColor(colorForAgentStatus(a));
                g.fillOval(ox, oy, size, size);
                g.setColor(colorForPair(i));
                g.setStroke(new BasicStroke(2f));
                g.drawOval(ox + 1, oy + 1, size - 2, size - 2);
                g.setColor(Color.BLACK);
                drawCenteredString(g, pos.x, pos.y, "a" + i);
            }
        }

        // selected start/goal markers
        if (selectedStart != null) {
            g.setColor(new Color(60, 220, 90, 220));
            g.setStroke(new BasicStroke(2f));
            g.drawRect(selectedStart.x * cellSize + 2, selectedStart.y * cellSize + 2, cellSize - 4, cellSize - 4);
            drawCornerTag(g, selectedStart, "S", new Color(60, 220, 90, 220));
        }
        if (selectedGoal != null) {
            g.setColor(new Color(255, 90, 90, 220));
            g.setStroke(new BasicStroke(2f));
            g.drawRect(selectedGoal.x * cellSize + 2, selectedGoal.y * cellSize + 2, cellSize - 4, cellSize - 4);
            drawCornerTag(g, selectedGoal, "T", new Color(255, 90, 90, 220));
        }

        // hover
        if (hoverCell != null && grid.inBounds(hoverCell)) {
            g.setColor(new Color(255, 255, 255, 120));
            g.setStroke(new BasicStroke(2f));
            g.drawRect(hoverCell.x * cellSize + 1, hoverCell.y * cellSize + 1, cellSize - 2, cellSize - 2);
        }

        g.dispose();
    }

    private Color colorForWeight(int weight) {
        if (weight <= 0) return new Color(45, 45, 48);
        if (weight == 1) return new Color(210, 210, 210);
        if (weight == 2) return new Color(185, 205, 160);
        if (weight == 3) return new Color(160, 190, 130);
        if (weight == 4) return new Color(120, 170, 110);
        // darker for heavier
        int v = Math.max(60, 140 - Math.min(weight, 10) * 8);
        return new Color(v, 150, v);
    }

    private Color colorForAgentStatus(Agent a) {
        return switch (a.getStatus()) {
            case READY, ARRIVED -> new Color(70, 170, 255);
            case STALE -> new Color(255, 200, 60);
            case DEFERRED -> new Color(255, 140, 0);
            case NO_PATH -> new Color(220, 70, 70);
        };
    }

    private void fillCenteredOval(Graphics2D g, int cx, int cy, double scale) {
        int size = (int) (cellSize * scale);
        int ox = cx * cellSize + (cellSize - size) / 2;
        int oy = cy * cellSize + (cellSize - size) / 2;
        g.fillOval(ox, oy, size, size);
    }

    private void drawCenteredString(Graphics2D g, int cx, int cy, String s) {
        Font old = g.getFont();
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(9, cellSize / 3)));
        FontMetrics fm = g.getFontMetrics();
        int tx = cx * cellSize + (cellSize - fm.stringWidth(s)) / 2;
        int ty = cy * cellSize + (cellSize + fm.getAscent() - fm.getDescent()) / 2;
        g.drawString(s, tx, ty);
        g.setFont(old);
    }

    private void drawCornerTag(Graphics2D g, Coord c, String s, Color bg) {
        Font old = g.getFont();
        g.setFont(new Font("SansSerif", Font.BOLD, 10));
        FontMetrics fm = g.getFontMetrics();
        int pad = 2;
        int bw = fm.stringWidth(s) + pad * 2;
        int bh = fm.getAscent() + pad;
        int x = c.x * cellSize + 1;
        int y = c.y * cellSize + 1;
        g.setColor(bg);
        g.fillRect(x, y, bw, bh);
        g.setColor(Color.BLACK);
        g.drawString(s, x + pad, y + fm.getAscent() - 1);
        g.setFont(old);
    }

    private static Color colorForPair(int index) {
        return PAIR_COLORS[Math.floorMod(index, PAIR_COLORS.length)];
    }
}
