package rnps.gui;

import rnps.core.Coord;
import rnps.core.Grid;
import rnps.core.MapGenerator;
import rnps.core.PathResult;
import rnps.core.Planner;
import rnps.core.SearchSnapshot;
import rnps.sim.Agent;
import rnps.sim.FrameBudgetScheduler;
import rnps.sim.FrameReport;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SandboxApp {

    private static final String MODE_MULTI = "Multi-NPC";
    private static final String MODE_SINGLE = "Single-NPC";
    private static final int SINGLE_INSTANCE_PORT = 47831;
    private static ServerSocket instanceGuard;

    private final Planner planner;
    private final FrameBudgetScheduler scheduler;
    private final GridCanvas canvas;
    private final JFrame frame;
    private final Timer timer;

    private String mode = MODE_MULTI;
    private String brushMode = "block"; // block, unblock, weight
    private int paintWeight = 4;
    private Coord selectedStart = new Coord(0, 0);
    private Coord selectedGoal;
    private Agent selectedAgent = null;

    private final JLabel statusLabel = new JLabel("Ready");
    private final DefaultListModel<String> eventLogModel = new DefaultListModel<>();
    private final JList<String> eventLogList = new JList<>(eventLogModel);
    private final List<SearchSnapshot> lastTrace = new ArrayList<>();
    private int traceIndex = -1;
    private JSlider traceSliderRef;
    private JSlider speedSlider;
    private JButton stepBtn;
    private JPanel multiBudgetPanel;
    private JPanel multiAgentPanel;
    private JComboBox<String> pairPicker;
    private JSpinner startXSpinner;
    private JSpinner startYSpinner;
    private JSpinner goalXSpinner;
    private JSpinner goalYSpinner;
    private final DefaultListModel<String> pairMetricsModel = new DefaultListModel<>();
    private boolean loadingPairEditor = false;

    // metric labels
    private final JLabel mFrameLabel = new JLabel("Frame:");
    private final JLabel mFrame = new JLabel("0");
    private final JLabel mCompleted = new JLabel("0");
    private final JLabel mDeferred = new JLabel("0");
    private final JLabel mStale = new JLabel("0");
    private final JLabel mOverruns = new JLabel("0");
    private final JLabel mAvg = new JLabel("0.000 ms");
    private final JLabel mP95 = new JLabel("0.000 ms");
    private final JLabel mExpanded = new JLabel("0");
    private final JLabel mPathCost = new JLabel("-");
    private final JLabel mQueriesFrame = new JLabel("0");
    private final JLabel mPeakMem = new JLabel("0 MB");
    private final JLabel mResponsiveness = new JLabel("-");
    private final JLabel mLastResult = new JLabel("-");
    private PathResult lastSingleResult;

    public SandboxApp(Grid grid) {
        this.planner = new Planner(grid);
        this.scheduler = new FrameBudgetScheduler(planner);
        this.canvas = new GridCanvas(grid);
        this.frame = new JFrame("Reactive NPC Pathfinding Sandbox (Dijkstra, 4-dir)");

        if (grid.isWalkable(0, 0)) selectedStart = new Coord(0, 0);
        selectedGoal = new Coord(grid.getWidth() - 1, grid.getHeight() - 1);
        if (!grid.isWalkable(selectedGoal)) selectedGoal = findWalkable(grid);
        canvas.setSelectedStart(selectedStart);
        canvas.setSelectedGoal(selectedGoal);

        scheduler.setMoveAgents(false);
        buildUI();
        this.timer = new Timer(150, e -> {
            if (singleMode()) doTraceStep();
            else doFrame();
        });

        resizeAgents(20);
        updateModeControls();
        updateMetrics(null);
        log("Default sandbox loaded (" + grid.getWidth() + "x" + grid.getHeight() + ", 20 agents). Use brush to edit the map.");
    }

    /** Single GUI instance only; a second launch shows a notice and exits. */
    public static void launch() {
        try {
            instanceGuard = new ServerSocket(SINGLE_INSTANCE_PORT, 1, InetAddress.getLoopbackAddress());
        } catch (IOException ex) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    "Reactive NPC Pathfinding Sandbox is already running.\nClose the existing window first.",
                    "Already running", JOptionPane.INFORMATION_MESSAGE));
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                SandboxApp app = new SandboxApp(makeDefaultGrid(40, 25));
                app.frame.setVisible(true);
            } catch (Exception ex) {
                ex.printStackTrace();
                closeGuard();
                JOptionPane.showMessageDialog(null, "Failed to launch GUI: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static void closeGuard() {
        if (instanceGuard != null) {
            try { instanceGuard.close(); } catch (IOException ignored) {}
            instanceGuard = null;
        }
    }

    private boolean singleMode() { return MODE_SINGLE.equals(mode); }

    private Agent singleAgent() {
        return singleMode() && !scheduler.getAgents().isEmpty() ? scheduler.getAgents().get(0) : null;
    }

    private void buildUI() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        canvas.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { handleCanvasClick(e); }
        });
        canvas.addMouseMotionListener(new MouseAdapter() {
            @Override public void mouseDragged(MouseEvent e) { handleCanvasDrag(e); }
            @Override public void mouseMoved(MouseEvent e) {
                Coord c = canvas.toCell(e.getPoint());
                canvas.setHoverCell(c);
                if (c != null) statusLabel.setText("Hover " + c + " weight=" + planner.getGrid().getWeight(c) + " | brush=" + brushMode + " | 4-dir Dijkstra");
            }
        });

        JScrollPane canvasScroll = new JScrollPane(canvas);
        canvasScroll.getViewport().setBackground(new Color(30, 30, 30));
        frame.add(canvasScroll, BorderLayout.CENTER);
        frame.add(buildControlPanel(), BorderLayout.EAST);
        frame.add(buildBottomPanel(), BorderLayout.SOUTH);

        frame.pack();
        frame.setSize(Math.min(1500, frame.getWidth() + 80), Math.min(920, frame.getHeight() + 60));
        frame.setLocationRelativeTo(null);
    }

    /**
     * Right-hand panel: Live Metrics is pinned in NORTH so it is never clipped,
     * while all controls live in a scrollable CENTER pane.
     */
    private JPanel buildControlPanel() {
        JPanel root = new JPanel(new BorderLayout(0, 6));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        root.setPreferredSize(new Dimension(370, 820));

        JPanel metrics = buildMetricsPanel();
        root.add(metrics, BorderLayout.NORTH);

        JPanel controls = new ControlsPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(buildSimulationPanel());
        controls.add(buildBrushPanel());
        controls.add(buildRandomMapPanel());
        controls.add(buildAgentPanel());
        controls.add(buildInspectionPanel());
        controls.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(controls);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        root.add(scroll, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildMetricsPanel() {
        JPanel outer = new JPanel(new BorderLayout(0, 4));
        outer.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel metrics = section("Live Metrics");
        metrics.setLayout(new GridLayout(0, 2, 4, 2));
        metrics.add(mFrameLabel); metrics.add(mFrame);
        metrics.add(new JLabel("Queries/frame:")); metrics.add(mQueriesFrame);
        metrics.add(new JLabel("Completed total:")); metrics.add(mCompleted);
        metrics.add(new JLabel("Deferred queries:")); metrics.add(mDeferred);
        metrics.add(new JLabel("Stale agents:")); metrics.add(mStale);
        metrics.add(new JLabel("Budget overruns:")); metrics.add(mOverruns);
        metrics.add(new JLabel("Avg query time:")); metrics.add(mAvg);
        metrics.add(new JLabel("P95 query time:")); metrics.add(mP95);
        metrics.add(new JLabel("Expanded (last/current):")); metrics.add(mExpanded);
        metrics.add(new JLabel("Path cost (last):")); metrics.add(mPathCost);
        metrics.add(new JLabel("Peak memory:")); metrics.add(mPeakMem);
        metrics.add(new JLabel("Trace / responsiveness:")); metrics.add(mResponsiveness);
        outer.add(metrics, BorderLayout.CENTER);

        JPanel last = section("Last result");
        mLastResult.setFont(new Font("SansSerif", Font.PLAIN, 12));
        last.add(mLastResult);
        outer.add(last, BorderLayout.SOUTH);
        return outer;
    }

    private JPanel buildSimulationPanel() {
        JPanel sim = section("Simulation (4-dir Dijkstra only)");
        JComboBox<String> modeBox = new JComboBox<>(new String[]{MODE_MULTI, MODE_SINGLE});
        modeBox.setSelectedItem(mode);
        modeBox.addActionListener(e -> switchMode((String) modeBox.getSelectedItem()));
        sim.add(labeled("Mode:", modeBox));

        JButton playBtn = new JButton("Play");
        JButton pauseBtn = new JButton("Pause");
        stepBtn = new JButton("Step Frame");
        JButton resetBtn = new JButton("Reset");
        playBtn.addActionListener(e -> startPlayback());
        pauseBtn.addActionListener(e -> pausePlayback());
        stepBtn.addActionListener(e -> {
            if (singleMode()) doTraceStep();
            else doFrame();
        });
        resetBtn.addActionListener(e -> resetSim());
        sim.add(row(playBtn, pauseBtn));
        sim.add(row(stepBtn, resetBtn));

        speedSlider = new JSlider(1, 10, 5);
        speedSlider.setMajorTickSpacing(1);
        speedSlider.setPaintTicks(false);
        JLabel speedLabel = new JLabel(traceSpeedText());
        speedSlider.addChangeListener(e -> {
            int delay = traceDelayMs();
            timer.setDelay(delay);
            speedLabel.setText(traceSpeedText());
        });
        JPanel speedRow = labeled("Trace speed:", speedSlider);
        speedRow.add(speedLabel, BorderLayout.EAST);
        sim.add(speedRow);

        multiBudgetPanel = new JPanel();
        multiBudgetPanel.setLayout(new BoxLayout(multiBudgetPanel, BoxLayout.Y_AXIS));
        multiBudgetPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JSpinner budgetSpinner = new JSpinner(new SpinnerNumberModel(scheduler.getBudgetMs(), 1, 1000, 1));
        JSpinner batchSpinner = new JSpinner(new SpinnerNumberModel(scheduler.getBatchSize(), 1, 500, 1));
        JSpinner capSpinner = new JSpinner(new SpinnerNumberModel(scheduler.getExpansionCap(), 100, 5_000_000, 100));
        budgetSpinner.addChangeListener(e -> scheduler.setBudgetMs((Integer) budgetSpinner.getValue()));
        batchSpinner.addChangeListener(e -> scheduler.setBatchSize((Integer) batchSpinner.getValue()));
        capSpinner.addChangeListener(e -> scheduler.setExpansionCap((Integer) capSpinner.getValue()));
        multiBudgetPanel.add(labeled("Frame budget (ms):", budgetSpinner));
        multiBudgetPanel.add(labeled("Batch size:", batchSpinner));
        multiBudgetPanel.add(labeled("Expansion cap:", capSpinner));
        JCheckBox moveAgents = new JCheckBox("Move agents along path", false);
        moveAgents.addActionListener(e -> scheduler.setMoveAgents(moveAgents.isSelected()));
        multiBudgetPanel.add(moveAgents);
        sim.add(multiBudgetPanel);
        return sim;
    }

    private JPanel buildBrushPanel() {
        JPanel brush = section("Map Editing (click/drag)");
        JComboBox<String> brushBox = new JComboBox<>(new String[]{"block", "unblock (weight=1)", "paint weight"});
        brushBox.addActionListener(e -> {
            int idx = brushBox.getSelectedIndex();
            brushMode = idx == 0 ? "block" : idx == 1 ? "unblock" : "weight";
        });
        JSpinner weightSpinner = new JSpinner(new SpinnerNumberModel(4, 1, 99, 1));
        weightSpinner.addChangeListener(e -> paintWeight = (Integer) weightSpinner.getValue());
        brush.add(labeled("Brush:", brushBox));
        brush.add(labeled("Paint weight:", weightSpinner));
        JButton clearWalls = new JButton("Clear blocks");
        clearWalls.addActionListener(e -> { clearBlocks(); log("Cleared blocks"); });
        brush.add(clearWalls);
        JLabel help = new JLabel("<html><small>Left click/drag: apply brush.<br/>Shift+click: set start (Single-NPC replays trace).<br/>Ctrl+click: set goal (Single-NPC replays trace).<br/>No diagonal movement (4-dir only).</small></html>");
        brush.add(help);
        return brush;
    }

    private JPanel buildRandomMapPanel() {
        JPanel randomPanel = section("Randomized Map Layout");
        JSpinner seedSpinner = new JSpinner(new SpinnerNumberModel(42L, 0L, Long.MAX_VALUE, 1L));
        JSpinner blockedSpinner = new JSpinner(new SpinnerNumberModel(MapGenerator.DEFAULT_BLOCKED_RATIO, 0.0, 0.90, 0.01));
        JCheckBox connectedBox = new JCheckBox("Single 4-connected region", true);
        JButton randomizeBtn = new JButton("Generate layout");
        JButton newSeedBtn = new JButton("Pick new seed");
        randomizeBtn.addActionListener(e -> applyRandomMap(
                (Long) seedSpinner.getValue(),
                (Double) blockedSpinner.getValue(),
                connectedBox.isSelected()));
        newSeedBtn.addActionListener(e -> {
            long newSeed = Math.abs(new java.util.Random().nextLong());
            seedSpinner.setValue(newSeed == Long.MIN_VALUE ? 0L : newSeed);
            applyRandomMap((Long) seedSpinner.getValue(), (Double) blockedSpinner.getValue(), connectedBox.isSelected());
        });
        randomPanel.add(labeled("Seed:", seedSpinner));
        randomPanel.add(labeled("Blocked ratio:", blockedSpinner));
        randomPanel.add(connectedBox);
        randomPanel.add(row(newSeedBtn, randomizeBtn));
        return randomPanel;
    }

    private JPanel buildAgentPanel() {
        multiAgentPanel = section("Agents (Multi-NPC)");
        JSpinner agentCountSpinner = new JSpinner(new SpinnerNumberModel(Math.max(20, scheduler.getAgents().size()), 20, 100, 1));
        JButton applyAgents = new JButton("Apply agent count (20-100)");
        applyAgents.addActionListener(e -> {
            int n = (Integer) agentCountSpinner.getValue();
            n = Math.max(20, Math.min(100, n));
            agentCountSpinner.setValue(n);
            resizeAgents(n);
            updateMetrics(null);
            log("Set agents=" + n + " (existing pairs preserved)");
            canvas.repaint();
        });
        multiAgentPanel.add(labeled("Agent count:", agentCountSpinner));
        multiAgentPanel.add(applyAgents);
        JButton routeSel = new JButton("Route selected pair (trace)");
        routeSel.addActionListener(e -> routeSelectedAgentWithTrace());
        multiAgentPanel.add(routeSel);

        // Per-agent start/goal editor, paired by index: a0 -> g0, a1 -> g1, ...
        pairPicker = new JComboBox<>();
        pairPicker.addActionListener(e -> {
            if (loadingPairEditor) return;
            loadPairIntoEditor(pairPicker.getSelectedIndex());
            Agent a = agentAt(pairPicker.getSelectedIndex());
            if (a != null) {
                selectedAgent = a;
                canvas.repaint();
            }
        });
        multiAgentPanel.add(labeled("Edit pair:", pairPicker));

        Grid g = planner.getGrid();
        startXSpinner = new JSpinner(new SpinnerNumberModel(0, 0, g.getWidth() - 1, 1));
        startYSpinner = new JSpinner(new SpinnerNumberModel(0, 0, g.getHeight() - 1, 1));
        goalXSpinner = new JSpinner(new SpinnerNumberModel(0, 0, g.getWidth() - 1, 1));
        goalYSpinner = new JSpinner(new SpinnerNumberModel(0, 0, g.getHeight() - 1, 1));
        multiAgentPanel.add(coordRow("Start x:", startXSpinner, startYSpinner));
        multiAgentPanel.add(coordRow("Goal  x:", goalXSpinner, goalYSpinner));

        JButton applyPair = new JButton("Apply pair coordinates");
        applyPair.addActionListener(e -> applyPairEditor());
        multiAgentPanel.add(applyPair);

        JButton pickStart = new JButton("Pick start on canvas");
        JButton pickGoal = new JButton("Pick goal on canvas");
        pickStart.addActionListener(e ->
                statusLabel.setText("Shift+click a walkable cell to set start for " + pairPicker.getSelectedItem()));
        pickGoal.addActionListener(e ->
                statusLabel.setText("Ctrl+click a walkable cell to set goal for " + pairPicker.getSelectedItem()));
        multiAgentPanel.add(row(pickStart, pickGoal));

        JList<String> pairMetricsList = new JList<>(pairMetricsModel);
        pairMetricsList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
        pairMetricsList.setVisibleRowCount(6);
        JScrollPane pairScroll = new JScrollPane(pairMetricsList);
        pairScroll.setBorder(new TitledBorder("Pair metrics (a<i> -> g<i>)"));
        pairScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        pairScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        pairScroll.setPreferredSize(new Dimension(316, 125));
        pairScroll.setMaximumSize(new Dimension(316, 150));
        multiAgentPanel.add(pairScroll);

        rebuildPairEditor();
        return multiAgentPanel;
    }

    private Agent agentAt(int index) {
        List<Agent> agents = scheduler.getAgents();
        return index >= 0 && index < agents.size() ? agents.get(index) : null;
    }

    private int indexOfAgent(Agent agent) {
        return scheduler.getAgents().indexOf(agent);
    }

    private void rebuildPairEditor() {
        if (pairPicker == null) return;
        int n = scheduler.getAgents().size();
        int selected = pairPicker.getSelectedIndex();
        if (selected >= n) selected = n - 1;
        if (selected < 0) selected = 0;
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        for (int i = 0; i < n; i++) model.addElement("a" + i + " -> g" + i);
        loadingPairEditor = true;
        pairPicker.setModel(model);
        if (n > 0) pairPicker.setSelectedIndex(selected);
        loadPairIntoEditor(pairPicker.getSelectedIndex());
        loadingPairEditor = false;
    }

    private void loadPairIntoEditor(int idx) {
        Agent a = agentAt(idx);
        if (a == null || a.getPosition() == null || a.getGoal() == null) return;
        loadingPairEditor = true;
        startXSpinner.setValue(a.getPosition().x);
        startYSpinner.setValue(a.getPosition().y);
        goalXSpinner.setValue(a.getGoal().x);
        goalYSpinner.setValue(a.getGoal().y);
        loadingPairEditor = false;
    }

    private void applyPairEditor() {
        int idx = pairPicker.getSelectedIndex();
        Agent a = agentAt(idx);
        if (a == null) return;
        Coord start = new Coord((Integer) startXSpinner.getValue(), (Integer) startYSpinner.getValue());
        Coord goal = new Coord((Integer) goalXSpinner.getValue(), (Integer) goalYSpinner.getValue());
        Grid grid = planner.getGrid();
        if (!grid.inBounds(start) || !grid.inBounds(goal)) {
            statusLabel.setText("Pair coordinates out of bounds");
            return;
        }
        if (!grid.isWalkable(start) || !grid.isWalkable(goal)) {
            statusLabel.setText("Start and goal must be walkable (weight > 0)");
            return;
        }
        a.setPosition(start);
        a.setGoal(goal);
        a.markStale();
        selectedAgent = a;
        canvas.setAgents(scheduler.getAgents());
        updateMetrics(null);
        log(String.format(Locale.ROOT, "a%d start=%s -> g%d goal=%s", idx, start, idx, goal));
    }

    private void applyCanvasPairCoord(int idx, boolean isStart, Coord c) {
        Agent a = agentAt(idx);
        if (a == null) return;
        Grid grid = planner.getGrid();
        if (!grid.isWalkable(c)) {
            statusLabel.setText((isStart ? "Start" : "Goal") + " must be walkable: " + c);
            return;
        }
        if (isStart) a.setPosition(c);
        else a.setGoal(c);
        a.markStale();
        selectedAgent = a;
        loadPairIntoEditor(idx);
        canvas.setAgents(scheduler.getAgents());
        updateMetrics(null);
        log(String.format(Locale.ROOT, "a%d %s=%s (g%d)", idx, isStart ? "start" : "goal", c, idx));
    }

    private void refreshPairMetrics() {
        List<Agent> agents = scheduler.getAgents();
        pairMetricsModel.clear();
        for (int i = 0; i < agents.size(); i++) {
            Agent a = agents.get(i);
            PathResult r = a.getLastResult();
            String cost = r != null ? (r.found ? String.valueOf(r.pathCost) : "NO PATH") : "-";
            String expanded = r != null ? String.valueOf(r.expandedCells) : "-";
            pairMetricsModel.addElement(String.format(Locale.ROOT,
                    "a%-2d->g%-2d S%-8s G%-8s %-8s c=%-4s e=%-5s",
                    i, i, a.getPosition(), a.getGoal(), a.getStatus(), cost, expanded));
        }
    }

    private JPanel buildInspectionPanel() {
        JPanel inspect = section("Step-by-step Inspection");
        JButton stepTrace = new JButton("Step trace");
        JButton prevTrace = new JButton("Prev trace");
        JButton clearTrace = new JButton("Clear trace");
        JSlider traceSlider = new JSlider(0, 0, 0);
        traceSlider.addChangeListener(e -> {
            if (traceSlider.getValueIsAdjusting() || lastTrace.isEmpty() || traceSlider.getValue() == traceIndex) return;
            setTraceIndex(traceSlider.getValue());
        });
        stepTrace.addActionListener(e -> {
            if (lastTrace.isEmpty()) {
                if (singleMode()) computeSingleTrace();
                else routeSelectedAgentWithTrace();
            }
            if (!lastTrace.isEmpty()) setTraceIndex(Math.min(traceIndex + 1, lastTrace.size() - 1));
        });
        prevTrace.addActionListener(e -> {
            if (!lastTrace.isEmpty()) setTraceIndex(Math.max(traceIndex - 1, 0));
        });
        clearTrace.addActionListener(e -> {
            lastTrace.clear();
            traceIndex = -1;
            traceSlider.setMaximum(0);
            canvas.clearInspection();
            if (singleMode()) canvas.setCurrentPath(List.of());
            updateMetrics(null);
            log("Trace cleared");
        });
        inspect.add(row(prevTrace, stepTrace));
        inspect.add(clearTrace);
        inspect.add(labeled("Trace scrub:", traceSlider));
        this.traceSliderRef = traceSlider;
        return inspect;
    }

    private JPanel buildBottomPanel() {
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        statusLabel.setText("Left click=brush, Shift+click=set start, Ctrl+click=set goal. 4-dir Dijkstra only.");
        bottom.add(statusLabel, BorderLayout.NORTH);

        eventLogList.setVisibleRowCount(5);
        JScrollPane logScroll = new JScrollPane(eventLogList);
        logScroll.setBorder(new TitledBorder("Event / frame log"));
        bottom.add(logScroll, BorderLayout.CENTER);
        return bottom;
    }

    private JPanel section(String title) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createCompoundBorder(new TitledBorder(title), BorderFactory.createEmptyBorder(4, 4, 4, 4)));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private JPanel row(JComponent a, JComponent b) {
        JPanel p = new JPanel(new GridLayout(1, 2, 4, 4));
        p.add(a); p.add(b);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        return p;
    }

    private JPanel labeled(String label, JComponent comp) {
        JPanel p = new JPanel(new BorderLayout(4, 4));
        p.add(new JLabel(label), BorderLayout.WEST);
        p.add(comp, BorderLayout.CENTER);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        return p;
    }

    private JPanel coordRow(String label, JSpinner xSpinner, JSpinner ySpinner) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        p.add(new JLabel(label));
        p.add(xSpinner);
        p.add(new JLabel("y:"));
        p.add(ySpinner);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        return p;
    }

    private void setEnabledRecursive(Container c, boolean enabled) {
        c.setEnabled(enabled);
        for (Component comp : c.getComponents()) {
            comp.setEnabled(enabled);
            if (comp instanceof Container child) setEnabledRecursive(child, enabled);
        }
    }

    private void updateModeControls() {
        boolean isSingle = singleMode();
        stepBtn.setText(isSingle ? "Step Trace" : "Step Frame");
        speedSlider.setEnabled(isSingle);
        setEnabledRecursive(multiBudgetPanel, !isSingle);
        setEnabledRecursive(multiAgentPanel, !isSingle);
        mFrameLabel.setText(isSingle ? "Trace step:" : "Frame:");
    }

    private int traceDelayMs() {
        int speed = speedSlider == null ? 5 : speedSlider.getValue();
        return Math.max(50, 600 / speed);
    }

    private String traceSpeedText() {
        return speedSlider.getValue() + "x (" + traceDelayMs() + " ms)";
    }

    private void startPlayback() {
        if (singleMode() && lastTrace.isEmpty()) computeSingleTrace();
        if (singleMode() && !lastTrace.isEmpty() && traceIndex >= lastTrace.size() - 1 && lastTrace.size() > 1) {
            setTraceIndex(0); // replay from the beginning
        }
        timer.setDelay(singleMode() ? traceDelayMs() : 150);
        timer.start();
        log("Play (" + mode + ")");
    }

    private void pausePlayback() {
        timer.stop();
        log("Pause");
    }

    private void handleCanvasClick(MouseEvent e) {
        Coord c = canvas.toCell(e.getPoint());
        if (c == null) return;
        if (e.isShiftDown()) {
            if (!planner.getGrid().isWalkable(c)) {
                statusLabel.setText("Start must be walkable: " + c);
                return;
            }
            selectedStart = c;
            canvas.setSelectedStart(c);
            if (singleMode()) {
                Agent a = singleAgent();
                if (a != null) { a.setPosition(c); a.markStale(); }
                computeSingleTrace();
            } else {
                int idx = pairPicker.getSelectedIndex();
                applyCanvasPairCoord(idx, true, c);
                routeSelectedAgentWithTrace();
            }
            return;
        }
        if (e.isControlDown()) {
            if (!planner.getGrid().isWalkable(c)) {
                statusLabel.setText("Goal must be walkable: " + c);
                return;
            }
            selectedGoal = c;
            canvas.setSelectedGoal(c);
            if (singleMode()) {
                Agent a = singleAgent();
                if (a != null) a.setGoal(c);
                computeSingleTrace();
            } else {
                int idx = pairPicker.getSelectedIndex();
                applyCanvasPairCoord(idx, false, c);
                routeSelectedAgentWithTrace();
            }
            return;
        }
        applyBrush(c);
    }

    private void handleCanvasDrag(MouseEvent e) {
        if (e.isShiftDown() || e.isControlDown()) return;
        Coord c = canvas.toCell(e.getPoint());
        if (c == null) return;
        applyBrush(c);
    }

    private void applyBrush(Coord c) {
        switch (brushMode) {
            case "block" -> { planner.block(c); logEvent("block " + c); }
            case "unblock" -> { planner.unblock(c, 1); logEvent("unblock " + c); }
            case "weight" -> { planner.setWeight(c, paintWeight); logEvent("weight " + c + "=" + paintWeight); }
        }
        for (Agent a : scheduler.getAgents()) a.markStale();
        if (singleMode()) computeSingleTrace();
        else updateMetrics(null);
        canvas.repaint();
    }

    private void logEvent(String s) {
        statusLabel.setText(s);
    }

    private void doFrame() {
        FrameReport r = scheduler.tick();
        updateMetrics(r);
        canvas.setAgents(scheduler.getAgents());
        Agent a = selectedAgent != null ? selectedAgent : (!scheduler.getAgents().isEmpty() ? scheduler.getAgents().get(0) : null);
        if (a != null && a.getPath() != null) canvas.setCurrentPath(a.getPath());
        log(String.format(Locale.ROOT, "frame %d: completed=%d deferred=%d stale=%d overruns=%d avg=%.3fms p95=%.3fms q/frame=%d",
                r.frame, r.queriesCompleted, r.queriesDeferred, r.staleAgents, r.budgetOverruns, r.avgQueryMs, r.p95QueryMs, r.queriesCompleted));
    }

    /** Single-NPC mode: replays Dijkstra snapshots one expansion per timer tick. */
    private void doTraceStep() {
        if (lastTrace.isEmpty()) {
            computeSingleTrace();
            return;
        }
        if (traceIndex < lastTrace.size() - 1) {
            setTraceIndex(traceIndex + 1);
        } else {
            timer.stop();
            log(String.format(Locale.ROOT, "Trace complete (%d steps): %s", lastTrace.size(), describeLastResult()));
        }
    }

    /** Runs Dijkstra once, capturing frontier/explored/current snapshots for live playback. */
    private void computeSingleTrace() {
        Agent a = singleAgent();
        Coord s = a != null ? a.getPosition() : selectedStart;
        Coord g = a != null ? a.getGoal() : selectedGoal;
        if (s == null || g == null) return;

        lastTrace.clear();
        traceIndex = -1;
        PathResult result = planner.route(s, g, snap -> {
            if (lastTrace.size() < 5000) lastTrace.add(snap);
        });
        lastSingleResult = result;
        scheduler.getMetrics().record(result);
        if (a != null) a.setRouteResult(result);
        mPathCost.setText(result.found ? String.valueOf(result.pathCost) : "NO PATH");
        mLastResult.setText(lastResultHtml(result));

        if (!lastTrace.isEmpty()) {
            setTraceIndex(0);
        } else {
            canvas.clearInspection();
            canvas.setCurrentPath(List.of());
            if (traceSliderRef != null) traceSliderRef.setMaximum(0);
        }
        canvas.setAgents(scheduler.getAgents());
        updateMetrics(null);
        log(String.format(Locale.ROOT, "Single-NPC route %s -> %s : %s (trace %d steps)",
                s, g, describeLastResult(), lastTrace.size()));
    }

    /** Multi-NPC mode: routes the selected start/goal and shows its Dijkstra trace. */
    private void routeSelectedAgentWithTrace() {
        Coord start = selectedStart != null ? selectedStart : new Coord(0, 0);
        Coord goal = selectedGoal != null ? selectedGoal : new Coord(planner.getGrid().getWidth() - 1, planner.getGrid().getHeight() - 1);
        Agent a = selectedAgent;
        if (a != null) {
            start = a.getPosition();
            goal = a.getGoal();
        }
        final Coord s = start;
        final Coord g = goal;
        lastTrace.clear();
        traceIndex = -1;
        PathResult result = planner.route(s, g, snap -> {
            if (lastTrace.size() < 5000) lastTrace.add(snap);
        });
        scheduler.getMetrics().record(result);
        lastSingleResult = result;
        if (a != null) {
            a.setRouteResult(result);
            canvas.setCurrentPath(a.getPath());
        } else {
            canvas.setCurrentPath(result.path);
        }
        mPathCost.setText(result.found ? String.valueOf(result.pathCost) : "NO PATH");
        mLastResult.setText(lastResultHtml(result));
        if (!lastTrace.isEmpty()) {
            traceIndex = lastTrace.size() - 1;
            if (traceSliderRef != null) { traceSliderRef.setMaximum(lastTrace.size() - 1); traceSliderRef.setValue(traceIndex); }
            canvas.setInspectionSnapshot(lastTrace.get(traceIndex));
        } else {
            canvas.clearInspection();
        }
        canvas.setAgents(scheduler.getAgents());
        updateMetrics(null);
        String pairTag = a != null ? "a" + indexOfAgent(a) + "->g" + indexOfAgent(a) + " " : "";
        log(String.format(Locale.ROOT, "Route %s%s -> %s : %s (trace %d steps)",
                pairTag, s, g, describeLastResult(), lastTrace.size()));
    }

    private void setTraceIndex(int idx) {
        if (lastTrace.isEmpty()) return;
        traceIndex = Math.max(0, Math.min(idx, lastTrace.size() - 1));
        SearchSnapshot snap = lastTrace.get(traceIndex);
        canvas.setInspectionSnapshot(snap);
        boolean done = traceIndex == lastTrace.size() - 1;
        if (singleMode()) {
            canvas.setCurrentPath(done && lastSingleResult != null ? lastSingleResult.path : List.of());
        }
        if (traceSliderRef != null) {
            traceSliderRef.setMaximum(lastTrace.size() - 1);
            if (traceSliderRef.getValue() != traceIndex) traceSliderRef.setValue(traceIndex);
        }
        statusLabel.setText(String.format(Locale.ROOT, "Trace step %d/%d expanded=%d current=%s frontier=%d%s",
                traceIndex + 1, lastTrace.size(), snap.expandedSoFar, snap.current, snap.frontier.size(),
                (singleMode() && done) ? " | final path shown" : ""));
        updateMetrics(null);
    }

    private String lastResultHtml(PathResult result) {
        return String.format(Locale.ROOT, "<html>%s cost=%s expanded=%d time=%.3fms</html>",
                result.found ? "FOUND" : "NO PATH", result.found ? String.valueOf(result.pathCost) : "-",
                result.expandedCells, result.timeMs());
    }

    private String describeLastResult() {
        if (lastSingleResult == null) return "NO TRACE";
        return String.format(Locale.ROOT, "%s cost=%s expanded=%d %.3fms",
                lastSingleResult.found ? "FOUND" : "NO PATH",
                lastSingleResult.found ? String.valueOf(lastSingleResult.pathCost) : "-",
                lastSingleResult.expandedCells, lastSingleResult.timeMs());
    }

    private int countStaleAgents() {
        int stale = 0;
        for (Agent a : scheduler.getAgents()) if (a.needsReplan()) stale++;
        return stale;
    }

    private void updateMetrics(FrameReport r) {
        mFrame.setText(String.valueOf(scheduler.getFrame()));
        mCompleted.setText(String.valueOf(scheduler.getMetrics().getTotalQueries()));
        mOverruns.setText(String.valueOf(scheduler.getBudgetOverrunsTotal()));
        mAvg.setText(String.format(Locale.ROOT, "%.3f ms", scheduler.getMetrics().avgTimeMs()));
        mP95.setText(String.format(Locale.ROOT, "%.3f ms", scheduler.getMetrics().p95TimeMs()));
        mPeakMem.setText(String.format(Locale.ROOT, "%.1f MB", scheduler.getMetrics().getPeakMemoryMb()));
        mStale.setText(String.valueOf(countStaleAgents()));

        if (singleMode()) {
            SearchSnapshot snap = (traceIndex >= 0 && traceIndex < lastTrace.size()) ? lastTrace.get(traceIndex) : null;
            mFrame.setText(lastTrace.isEmpty() ? "0" : (traceIndex + 1) + "/" + lastTrace.size());
            mQueriesFrame.setText(lastSingleResult != null ? "1" : "0");
            mDeferred.setText("0");
            mExpanded.setText(snap != null ? String.valueOf(snap.expandedSoFar)
                    : (lastSingleResult != null ? String.valueOf(lastSingleResult.expandedCells) : "0"));
            mResponsiveness.setText(snap != null
                    ? String.format(Locale.ROOT, "current=%s frontier=%d", snap.current, snap.frontier.size())
                    : "-");
        } else {
            if (r != null) {
                mDeferred.setText(String.valueOf(r.queriesDeferred));
                mStale.setText(String.valueOf(r.staleAgents));
                mQueriesFrame.setText(String.valueOf(r.queriesCompleted));
                mResponsiveness.setText(r.avgResponsivenessMs > 0
                        ? String.format(Locale.ROOT, "%.1f ms (%d replans)", r.avgResponsivenessMs, r.replansAfterObstacle)
                        : "-");
            } else {
                mDeferred.setText("0");
                mQueriesFrame.setText("0");
                mResponsiveness.setText("-");
            }
            if (lastSingleResult != null) mExpanded.setText(String.valueOf(lastSingleResult.expandedCells));
        }
        refreshPairMetrics();
    }

    private void switchMode(String newMode) {
        if (newMode == null || newMode.equals(mode)) return;
        timer.stop();

        mode = newMode;
        lastTrace.clear();
        traceIndex = -1;
        lastSingleResult = null;
        canvas.clearInspection();
        canvas.setCurrentPath(List.of());
        if (traceSliderRef != null) traceSliderRef.setMaximum(0);
        mPathCost.setText("-");
        mExpanded.setText("0");
        mLastResult.setText("-");

        scheduler.clearAgents();
        scheduler.reset();
        scheduler.getMetrics().reset();
        selectedAgent = null;
        canvas.setSelectedStart(null);
        canvas.setSelectedGoal(null);

        Grid g = planner.getGrid();
        if (singleMode()) {
            selectedStart = g.isWalkable(0, 0) ? new Coord(0, 0) : findWalkable(g);
            selectedGoal = findWalkable(g);
            if (selectedGoal.equals(selectedStart)) {
                List<Coord> free = walkableCells(g);
                for (Coord c : free) if (!c.equals(selectedStart)) { selectedGoal = c; break; }
            }
            canvas.setSelectedStart(selectedStart);
            canvas.setSelectedGoal(selectedGoal);
            Agent single = new Agent("single", selectedStart, selectedGoal);
            scheduler.addAgent(single);
            scheduler.setMoveAgents(false);
            selectedAgent = single;
            computeSingleTrace();
            log("Switched to Single-NPC mode: one agent, live Dijkstra trace with Play/Pause/Step/Speed.");
        } else {
            selectedStart = g.isWalkable(0, 0) ? new Coord(0, 0) : findWalkable(g);
            selectedGoal = findWalkable(g);
            canvas.setSelectedStart(selectedStart);
            canvas.setSelectedGoal(selectedGoal);
            resizeAgents(20);
            log("Switched to Multi-NPC mode: 20 agents, frame-budgeted Dijkstra queries.");
        }
        updateModeControls();
        updateMetrics(null);
        canvas.repaint();
    }

    private void resetSim() {
        timer.stop();
        scheduler.reset();
        for (Agent a : scheduler.getAgents()) { a.setRouteResult(null); a.markStale(); }
        canvas.clearInspection();
        canvas.setCurrentPath(List.of());
        lastTrace.clear();
        traceIndex = -1;
        lastSingleResult = null;
        if (traceSliderRef != null) traceSliderRef.setMaximum(0);
        mPathCost.setText("-");
        mExpanded.setText("0");
        mLastResult.setText("-");
        updateMetrics(null);
        canvas.repaint();
        log("Simulation reset (" + mode + ")");
    }

    private void applyRandomMap(long seed, double blockedRatio, boolean ensureConnected) {
        Grid current = planner.getGrid();
        Grid generated = MapGenerator.generate(current.getWidth(), current.getHeight(), seed, blockedRatio, ensureConnected);
        current.replaceWith(generated);
        relocateAgentsToWalkable(seed);
        if (singleMode()) {
            Agent a = singleAgent();
            if (a != null) {
                selectedStart = a.getPosition();
                selectedGoal = a.getGoal();
            } else {
                selectedStart = findWalkable(current);
                selectedGoal = findWalkable(current);
            }
            canvas.setSelectedStart(selectedStart);
            canvas.setSelectedGoal(selectedGoal);
            computeSingleTrace();
        } else {
            selectedStart = findWalkable(current);
            selectedGoal = findWalkable(current);
            canvas.setSelectedStart(selectedStart);
            canvas.setSelectedGoal(selectedGoal);
            routeSelectedAgentWithTrace();
        }
        if (!singleMode()) loadPairIntoEditor(pairPicker.getSelectedIndex());
        updateMetrics(null);
        canvas.repaint();
        log(String.format(Locale.ROOT, "Random map: %dx%d seed=%d blocked=%.2f connected=%s",
                current.getWidth(), current.getHeight(), seed, blockedRatio, ensureConnected));
    }

    private void relocateAgentsToWalkable(long seed) {
        Grid g = planner.getGrid();
        List<Coord> free = walkableCells(g);
        if (free.isEmpty()) return;
        java.util.Random rnd = new java.util.Random(seed ^ 0x9E3779B97F4A7C15L);
        for (Agent a : scheduler.getAgents()) {
            if (!g.isWalkable(a.getPosition())) a.setPosition(free.get(rnd.nextInt(free.size())));
            if (!g.isWalkable(a.getGoal())) a.setGoal(free.get(rnd.nextInt(free.size())));
            if (a.getPosition().equals(a.getGoal()) && free.size() > 1) {
                for (int i = 0; i < 10 && a.getPosition().equals(a.getGoal()); i++) {
                    a.setGoal(free.get(rnd.nextInt(free.size())));
                }
            }
            a.markStale();
        }
        canvas.setAgents(scheduler.getAgents());
    }

    private static List<Coord> walkableCells(Grid g) {
        List<Coord> free = new ArrayList<>();
        for (int y = 0; y < g.getHeight(); y++) {
            for (int x = 0; x < g.getWidth(); x++) {
                if (g.isWalkable(x, y)) free.add(new Coord(x, y));
            }
        }
        return free;
    }

    private void clearBlocks() {
        Grid g = planner.getGrid();
        for (int y = 0; y < g.getHeight(); y++) {
            for (int x = 0; x < g.getWidth(); x++) {
                if (g.getWeight(x, y) == 0) g.unblock(new Coord(x, y), 1);
            }
        }
        for (Agent a : scheduler.getAgents()) a.markStale();
        if (singleMode()) computeSingleTrace();
        else updateMetrics(null);
        canvas.repaint();
    }

    /** Resizes the ordered agent list while preserving existing a<i> -> g<i> pairs and edits. */
    private void resizeAgents(int n) {
        List<Agent> current = scheduler.getAgents();
        while (current.size() > n) current.remove(current.size() - 1);
        if (current.size() < n) {
            Grid g = planner.getGrid();
            List<Coord> free = walkableCells(g);
            if (free.isEmpty()) free.add(new Coord(0, 0));
            java.util.Random rnd = new java.util.Random(42 + current.size());
            for (int i = current.size(); i < n; i++) {
                Coord start = free.get(rnd.nextInt(free.size()));
                Coord goal = free.get(rnd.nextInt(free.size()));
                Agent a = new Agent("a" + i, start, goal);
                a.markStale();
                scheduler.addAgent(a);
            }
        }
        selectedAgent = current.isEmpty() ? null : current.get(0);
        canvas.setAgents(current);
        rebuildPairEditor();
        refreshPairMetrics();
    }

    private void log(String msg) {
        eventLogModel.addElement(msg);
        int last = eventLogModel.size() - 1;
        if (last >= 0) {
            eventLogList.ensureIndexIsVisible(last);
            while (eventLogModel.size() > 500) eventLogModel.remove(0);
        }
    }

    /** Forces the scrollable control column to match the viewport width (never clips on x axis). */
    @SuppressWarnings("serial")
    private static final class ControlsPanel extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) { return 120; }
    }

    private static Coord findWalkable(Grid g) {
        for (int y = g.getHeight() - 1; y >= 0; y--) {
            for (int x = g.getWidth() - 1; x >= 0; x--) {
                if (g.isWalkable(x, y)) return new Coord(x, y);
            }
        }
        return new Coord(0, 0);
    }

    private static Grid makeDefaultGrid(int w, int h) {
        Grid g = new Grid(w, h, 1);
        for (int x = 5; x < 35 && x < w; x++) g.block(new Coord(x, Math.min(10, h - 1)));
        if (20 < w && 10 < h) g.unblock(new Coord(20, 10), 1);
        for (int y = 3; y < 20 && y < h; y++) if (15 < w) g.setWeight(new Coord(15, y), 4);
        for (int y = 2; y < 18 && y < h; y++) if (30 < w) g.setWeight(new Coord(30, y), 2);
        for (int x = 8; x < 14 && x < w; x++) for (int y = 14; y < 18 && y < h; y++) g.block(new Coord(x, y));
        return g;
    }
}
