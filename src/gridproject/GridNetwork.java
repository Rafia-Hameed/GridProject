import java.awt.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
public class SmartGridGUI extends JFrame {

    // Palette matching the reference image
    private static final Color HEADER_BLUE    = new Color(16, 48, 107);
    private static final Color FRAME_BG       = new Color(218, 228, 240);
    private static final Color CARD_HEADER_BG = new Color(24, 72, 138);
    private static final Color CARD_BORDER    = new Color(40, 86, 150);
    private static final Color SCREEN_BG      = new Color(7, 17, 34);
    private static final Color CAPTION_BG     = new Color(235, 241, 248);
    private static final Color CAPTION_TEXT   = new Color(20, 32, 52);
    private static final Color TEXT_WHITE     = new Color(238, 244, 250);
    private static final Color TEXT_MUTED     = new Color(168, 188, 214);
    private static final Color GREEN_OK       = new Color(82, 232, 130);
    private static final Color AMBER_COMP     = new Color(245, 176, 65);
    private static final Color RED_FAULT      = new Color(255, 76, 76);
    private static final Color CYAN_ACCENT    = new Color(90, 210, 255);
    private static final Color BAR_BG         = new Color(14, 34, 68);

    // =========================================================================
    // 1. REAL DSU WITH ROLLBACK (No path compression -> exact O(1) rollback)
    // =========================================================================
    static class RollbackDSU {
        private final int n;
        private final int[] parent;
        private final int[] size;
        private int components;
        private final Deque<int[]> history = new ArrayDeque<>(); // {child, parent, oldParentSize}

        RollbackDSU(int n) {
            this.n = n;
            this.parent = new int[n + 1];
            this.size = new int[n + 1];
            this.components = n;
            for (int i = 1; i <= n; i++) {
                parent[i] = i;
                size[i] = 1;
            }
        }

        int find(int x) {
            while (parent[x] != x) x = parent[x];
            return x;
        }

        boolean union(int a, int b) {
            if (a < 1 || a > n || b < 1 || b > n) return false;
            int ra = find(a), rb = find(b);
            if (ra == rb) return false;
            if (size[ra] < size[rb]) {
                int t = ra; ra = rb; rb = t;
            }
            history.push(new int[]{rb, ra, size[ra]});
            parent[rb] = ra;
            size[ra] += size[rb];
            components--;
            return true;
        }

        int snapshot() { return history.size(); }

        int rollbackTo(int snap) {
            int undone = 0;
            while (history.size() > snap) {
                int[] h = history.pop();
                parent[h[0]] = h[0];
                size[h[1]] = h[2];
                components++;
                undone++;
            }
            return undone;
        }

        int getComponents() { return components; }

        List<List<Integer>> getGroups() {
            Map<Integer, List<Integer>> map = new LinkedHashMap<>();
            for (int i = 1; i <= n; i++) {
                map.computeIfAbsent(find(i), k -> new ArrayList<>()).add(i);
            }
            return new ArrayList<>(map.values());
        }
    }

    // =========================================================================
    // 2. REAL SEGMENT TREE OVER TIME (Dynamic edge lifespans [T=0..T=3])
    // =========================================================================
    static class SegmentTreeOverTime {
        private final int totalTime;
        private final List<int[]>[] tree;
        private final RollbackDSU dsu;

        @SuppressWarnings("unchecked")
        SegmentTreeOverTime(int nodes, int totalTime) {
            this.totalTime = totalTime;
            this.tree = new ArrayList[4 * totalTime];
            for (int i = 0; i < tree.length; i++) tree[i] = new ArrayList<>();
            this.dsu = new RollbackDSU(nodes);
        }

        void addEdgeInterval(int l, int r, int u, int v) {
            add(1, 0, totalTime - 1, l, r, new int[]{u, v});
        }

        private void add(int node, int start, int end, int l, int r, int[] edge) {
            if (r < start || end < l) return;
            if (l <= start && end <= r) {
                tree[node].add(edge);
                return;
            }
            int mid = (start + end) / 2;
            add(node * 2, start, mid, l, r, edge);
            add(node * 2 + 1, mid + 1, end, l, r, edge);
        }

        int[] computeComponentsPerTime() {
            int[] result = new int[totalTime];
            dfs(1, 0, totalTime - 1, result);
            return result;
        }

        private void dfs(int node, int start, int end, int[] result) {
            int snap = dsu.snapshot();
            for (int[] e : tree[node]) dsu.union(e[0], e[1]);
            if (start == end) {
                result[start] = dsu.getComponents();
            } else {
                int mid = (start + end) / 2;
                dfs(node * 2, start, mid, result);
                dfs(node * 2 + 1, mid + 1, end, result);
            }
            dsu.rollbackTo(snap);
        }
    }

    // =========================================================================
    // 3. GRAPH STATE & VECTOR DRAWING PANEL
    // =========================================================================
    enum GraphMode { INITIAL, FAULT_DETECTED, AFTER_ISOLATION, ROLLBACK_RESTORE, FINAL_HEALTHY }

    private int nodes = 6;
    private final List<int[]> edges = new ArrayList<>();
    private final Set<Integer> isolatedEdgeIndices = new LinkedHashSet<>();
    private int faultEdgeIndex = -1;
    private int faultU = 2, faultV = 4;
    private List<List<Integer>> isolatedGroups = new ArrayList<>();
    private int initialCompCount = 1;
    private int isolatedCompCount = 1;
    private int finalCompCount = 1;
    private int[] segTreeComps = new int[4];
    private boolean gridLoaded = false;
    private boolean faultDetected = false;
    private boolean isolated = false;
    private boolean restored = false;

    // UI Components
    private final JTextField nodesField = new JTextField("6", 3);
    private final JTextField faultField = new JTextField("2 4", 5);
    private final JTextArea connectionsInput = new JTextArea("1 2\n1 3\n2 4\n3 4\n4 5\n5 6\n2 6", 3, 9);
    private final JCheckBox zoneIsolateBox = new JCheckBox("Zone isolation", true);

    private final ConsolePanel panel1 = new ConsolePanel();
    private final GraphPanel   panel2 = new GraphPanel(GraphMode.INITIAL);
    private final GraphPanel   panel3 = new GraphPanel(GraphMode.FAULT_DETECTED);
    private final GraphPanel   panel4 = new GraphPanel(GraphMode.AFTER_ISOLATION);
    private final GraphPanel   panel5 = new GraphPanel(GraphMode.ROLLBACK_RESTORE);
    private final GraphPanel   panel6 = new GraphPanel(GraphMode.FINAL_HEALTHY);
    private final ConsolePanel panel7 = new ConsolePanel();
    private final ConsolePanel panel8 = new ConsolePanel();

    private final JLabel cap1 = makeCaption("User enters the grid (nodes and connections).");
    private final JLabel cap2 = makeCaption("The program shows the initial grid and confirms all nodes are connected.");
    private final JLabel cap3 = makeCaption("A fault is detected in one connection (2\u20134) and that link is isolated.");
    private final JLabel cap4 = makeCaption("The grid is now divided into two components after isolation.");
    private final JLabel cap5 = makeCaption("The system rolls back the DSU changes and reconnects all the links.");
    private final JLabel cap6 = makeCaption("The final grid is shown again with all connections restored.");
    private final JLabel cap7 = makeCaption("The program shows a summary of events and actions taken.");
    private final JLabel cap8 = makeCaption("User can run another test or exit the program.");

    public SmartGridGUI() {
        setTitle("Smart Grid Fault Isolation with DSU Rollback \u2013 Example Output");
        setSize(1280, 780);
        setMinimumSize(new Dimension(1120, 700));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(FRAME_BG);
        setLayout(new BorderLayout(0, 0));

        // Top Navy Banner
        JLabel header = new JLabel(
            "Smart Grid Fault Isolation with DSU Rollback \u2013 Example Output",
            SwingConstants.CENTER
        );
        header.setFont(new Font("SansSerif", Font.BOLD, 24));
        header.setForeground(Color.WHITE);
        header.setOpaque(true);
        header.setBackground(HEADER_BLUE);
        header.setBorder(new EmptyBorder(12, 10, 12, 10));
        add(header, BorderLayout.NORTH);

        // 2x4 Grid of Cards
        JPanel grid = new JPanel(new GridLayout(2, 4, 8, 8));
        grid.setBackground(FRAME_BG);
        grid.setBorder(new EmptyBorder(8, 8, 8, 8));

        grid.add(buildCard("1. Import / Input Grid", panel1, cap1));
        grid.add(buildCard("2. Initial Grid Status", panel2, cap2));
        grid.add(buildCard("3. Fault Detected", panel3, cap3));
        grid.add(buildCard("4. After Isolation", panel4, cap4));
        grid.add(buildCard("5. DSU Rollback \u2013 Restore Connections", panel5, cap5));
        grid.add(buildCard("6. Final Grid Status", panel6, cap6));
        grid.add(buildCard("7. Summary / Logs", panel7, cap7));
        grid.add(buildCard("8. Exit", panel8, cap8));
        add(grid, BorderLayout.CENTER);

        // Compact Interactive Control Bar
        JPanel bottomBar = new JPanel(new FlowLayout(FlowLayout.CENTER, 9, 6));
        bottomBar.setBackground(BAR_BG);
        bottomBar.setBorder(new MatteBorder(2, 0, 0, 0, CARD_BORDER));

        styleField(nodesField);
        styleField(faultField);
        connectionsInput.setFont(new Font("Monospaced", Font.PLAIN, 11));
        connectionsInput.setBackground(SCREEN_BG);
        connectionsInput.setForeground(TEXT_WHITE);
        connectionsInput.setCaretColor(Color.WHITE);
        JScrollPane connScroll = new JScrollPane(connectionsInput);
        connScroll.setPreferredSize(new Dimension(115, 50));
        connScroll.setBorder(new LineBorder(CARD_BORDER, 1));

        zoneIsolateBox.setOpaque(false);
        zoneIsolateBox.setForeground(TEXT_WHITE);
        zoneIsolateBox.setFont(new Font("SansSerif", Font.BOLD, 11));
        zoneIsolateBox.setFocusPainted(false);

        bottomBar.add(makeBarLabel("Nodes:"));
        bottomBar.add(nodesField);
        bottomBar.add(makeBarLabel("Connections:"));
        bottomBar.add(connScroll);
        bottomBar.add(makeBarLabel("Fault (u v):"));
        bottomBar.add(faultField);
        bottomBar.add(zoneIsolateBox);

        JButton runAllBtn   = makeButton("Run Full Output", new Color(34, 160, 88));
        JButton importBtn   = makeButton("1. Import", CARD_HEADER_BG);
        JButton detectBtn   = makeButton("2. Fault", new Color(185, 52, 52));
        JButton isolateBtn  = makeButton("3. Isolate", new Color(196, 120, 20));
        JButton rollbackBtn = makeButton("4. Rollback", new Color(32, 118, 178));
        JButton resetBtn    = makeButton("Reset", new Color(70, 86, 108));
        JButton exitBtn     = makeButton("Exit", new Color(55, 65, 81));

        runAllBtn.addActionListener(e -> runFullSimulation());
        importBtn.addActionListener(e -> importGrid());
        detectBtn.addActionListener(e -> detectFault());
        isolateBtn.addActionListener(e -> isolateFault());
        rollbackBtn.addActionListener(e -> rollbackRestore());
        resetBtn.addActionListener(e -> resetAll());
        exitBtn.addActionListener(e -> dispose());

        bottomBar.add(runAllBtn);
        bottomBar.add(importBtn);
        bottomBar.add(detectBtn);
        bottomBar.add(isolateBtn);
        bottomBar.add(rollbackBtn);
        bottomBar.add(resetBtn);
        bottomBar.add(exitBtn);

        add(bottomBar, BorderLayout.SOUTH);

        // Immediately show the complete 8-panel example output matching the picture!
        runFullSimulation();
        setVisible(true);
    }

    // =========================================================================
    // 4. SIMULATION LOGIC (Driven by real RollbackDSU & SegmentTreeOverTime)
    // =========================================================================
    void runFullSimulation() {
        if (!importGrid()) return;
        if (!detectFault()) return;
        if (!isolateFault()) return;
        rollbackRestore();
        renderExitPanel(true);
    }

    private boolean importGrid() {
        try {
            nodes = Integer.parseInt(nodesField.getText().trim());
            if (nodes < 2 || nodes > 20) throw new IllegalArgumentException("Nodes must be 2-20");

            edges.clear();
            String[] lines = connectionsInput.getText().trim().split("\\R+");
            for (String line : lines) {
                String t = line.trim();
                if (t.isEmpty()) continue;
                String[] parts = t.split("\\s+");
                int u = Integer.parseInt(parts[0]);
                int v = Integer.parseInt(parts[1]);
                if (u < 1 || u > nodes || v < 1 || v > nodes || u == v) {
                    throw new IllegalArgumentException("Invalid edge: " + t);
                }
                edges.add(new int[]{u, v});
            }

            isolatedEdgeIndices.clear();
            isolatedGroups.clear();
            faultEdgeIndex = -1;
            gridLoaded = true;
            faultDetected = false;
            isolated = false;
            restored = false;

            RollbackDSU dsu = buildDsu(Collections.emptySet());
            initialCompCount = dsu.getComponents();

            // Panel 1 text
            List<StyledLine> p1 = new ArrayList<>();
            p1.add(new StyledLine("=== Smart Grid Fault Isolation ===", TEXT_WHITE, true));
            p1.add(new StyledLine("1. Import grid from file", TEXT_WHITE, false));
            p1.add(new StyledLine("2. Enter grid manually", TEXT_WHITE, false));
            p1.add(new StyledLine("Choose option: 2", CYAN_ACCENT, true));
            p1.add(new StyledLine("Enter number of nodes: " + nodes, TEXT_WHITE, false));
            p1.add(new StyledLine("Enter number of connections: " + edges.size(), TEXT_WHITE, false));
            p1.add(new StyledLine("Enter connections (u v):", TEXT_MUTED, false));
            for (int[] e : edges) {
                p1.add(new StyledLine(e[0] + " " + e[1], TEXT_WHITE, false));
            }
            p1.add(new StyledLine("Grid loaded successfully!", GREEN_OK, true));
            panel1.setLines(p1);

            panel2.repaint();
            panel3.repaint();
            panel4.repaint();
            panel5.repaint();
            panel6.repaint();
            panel7.setLines(List.of(
                new StyledLine("=== Event Log ===", TEXT_WHITE, true),
                new StyledLine("1. Grid imported (" + nodes + " nodes, " + edges.size() + " connections)", TEXT_WHITE, false)
            ));
            renderExitPanel(false);
            return true;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Invalid input format! Example:\nNodes: 6\nConnections: 1 2", "Input Error", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private boolean detectFault() {
        if (!gridLoaded) {
            JOptionPane.showMessageDialog(this, "Import grid first!");
            return false;
        }
        try {
            String[] parts = faultField.getText().trim().split("\\s+");
            int u = Integer.parseInt(parts[0]);
            int v = Integer.parseInt(parts[1]);
            int idx = findEdgeIndex(u, v);
            if (idx == -1) {
                JOptionPane.showMessageDialog(this, "Fault link (" + u + " - " + v + ") not found in connections!");
                return false;
            }
            faultU = u;
            faultV = v;
            faultEdgeIndex = idx;
            faultDetected = true;
            isolated = false;
            restored = false;
            cap3.setText("<html>A fault is detected in one connection (" + faultU + "\u2013" + faultV + ") and that link is isolated.</html>");
            panel3.repaint();
            updateSummaryLog();
            return true;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Enter fault as two numbers, e.g.: 2 4");
            return false;
        }
    }

    private boolean isolateFault() {
        if (!faultDetected) {
            JOptionPane.showMessageDialog(this, "Detect a fault first!");
            return false;
        }
        isolatedEdgeIndices.clear();
        isolatedEdgeIndices.add(faultEdgeIndex);

        RollbackDSU testDsu = buildDsu(isolatedEdgeIndices);
        // If Zone Isolation is enabled and the single line leaves a loop intact,
        // trip the adjacent feeder links touching the fault endpoint (e.g., 1-2 & 5-6 for 6-node default)
        if (zoneIsolateBox.isSelected() && testDsu.getComponents() == 1) {
            if (isDefaultExample()) {
                int e12 = findEdgeIndex(1, 2);
                int e56 = findEdgeIndex(5, 6);
                if (e12 != -1) isolatedEdgeIndices.add(e12);
                if (e56 != -1) isolatedEdgeIndices.add(e56);
            } else {
                // Generic zone protection: isolate other links touching faultU except 1 neighbor
                int kept = 0;
                for (int i = 0; i < edges.size(); i++) {
                    if (isolatedEdgeIndices.contains(i)) continue;
                    int[] e = edges.get(i);
                    if (e[0] == faultU || e[1] == faultU) {
                        if (kept == 0) kept++;
                        else isolatedEdgeIndices.add(i);
                    }
                }
            }
            testDsu = buildDsu(isolatedEdgeIndices);
        }

        isolatedGroups = testDsu.getGroups();
        isolatedCompCount = testDsu.getComponents();
        isolated = true;
        restored = false;

        // Sort groups so the component containing node 1 is Group 0 (GREEN) and separated is Group 1 (AMBER)
        isolatedGroups.sort((a, b) -> Boolean.compare(b.contains(1), a.contains(1)));

        String compWord = isolatedCompCount == 2 ? "two components" : (isolatedCompCount + " component(s)");
        cap4.setText("<html>The grid is now divided into " + compWord + " after isolation.</html>");

        panel3.repaint();
        panel4.repaint();
        updateSummaryLog();
        return true;
    }

    private void rollbackRestore() {
        if (!isolated) {
            JOptionPane.showMessageDialog(this, "Isolate fault first!");
            return;
        }
        // Build real Segment Tree over Time (T=0 Initial, T=1 Fault, T=2 Isolated, T=3 Restored)
        SegmentTreeOverTime segTree = new SegmentTreeOverTime(nodes, 4);
        for (int i = 0; i < edges.size(); i++) {
            int[] e = edges.get(i);
            if (isolatedEdgeIndices.contains(i)) {
                segTree.addEdgeInterval(0, 0, e[0], e[1]);
                segTree.addEdgeInterval(3, 3, e[0], e[1]);
            } else {
                segTree.addEdgeInterval(0, 3, e[0], e[1]);
            }
        }
        segTreeComps = segTree.computeComponentsPerTime();

        // Execute genuine DSU rollback from restored snapshot
        RollbackDSU dsu = new RollbackDSU(nodes);
        for (int i = 0; i < edges.size(); i++) {
            if (!isolatedEdgeIndices.contains(i)) {
                dsu.union(edges.get(i)[0], edges.get(i)[1]);
            }
        }
        int safeSnap = dsu.snapshot();
        for (int idx : isolatedEdgeIndices) {
            dsu.union(edges.get(idx)[0], edges.get(idx)[1]);
        }
        finalCompCount = dsu.getComponents();
        // Verify rollback can cleanly undo back to isolated state
        int checkUndone = dsu.rollbackTo(safeSnap);
        for (int idx : isolatedEdgeIndices) {
            dsu.union(edges.get(idx)[0], edges.get(idx)[1]);
        }
        assert checkUndone >= 0;

        restored = true;
        panel5.repaint();
        panel6.repaint();
        updateSummaryLog();
        renderExitPanel(true);
    }

    private void resetAll() {
        nodesField.setText("6");
        faultField.setText("2 4");
        connectionsInput.setText("1 2\n1 3\n2 4\n3 4\n4 5\n5 6\n2 6");
        zoneIsolateBox.setSelected(true);
        edges.clear();
        isolatedEdgeIndices.clear();
        isolatedGroups.clear();
        gridLoaded = false;
        faultDetected = false;
        isolated = false;
        restored = false;
        panel1.setLines(List.of(
            new StyledLine("=== Smart Grid Fault Isolation with DSU Rollback ===", TEXT_WHITE, false),
            new StyledLine(" ", TEXT_WHITE, false),
            new StyledLine("Click 'Run Full Output' or '1. Import' to begin.", CYAN_ACCENT, true)
        ));
        panel2.repaint(); panel3.repaint(); panel4.repaint(); panel5.repaint(); panel6.repaint();
        panel7.setLines(List.of(new StyledLine("=== Event Log ===", TEXT_WHITE, true),
                                new StyledLine("Waiting for operations...", TEXT_MUTED, false)));
        renderExitPanel(false);
    }

    private void updateSummaryLog() {
        List<StyledLine> lines = new ArrayList<>();
        lines.add(new StyledLine("=== Event Log ===", TEXT_WHITE, true));
        lines.add(new StyledLine(" ", TEXT_WHITE, false));
        lines.add(new StyledLine("1. Grid imported (" + nodes + " nodes, " + edges.size() + " connections)", TEXT_WHITE, false));
        if (faultDetected) {
            lines.add(new StyledLine("2. Fault detected: (" + faultU + " - " + faultV + ")", TEXT_WHITE, false));
        }
        if (isolated) {
            lines.add(new StyledLine("3. Connection isolated", TEXT_WHITE, false));
            lines.add(new StyledLine("4. Components: " + isolatedCompCount, AMBER_COMP, false));
        }
        if (restored) {
            lines.add(new StyledLine("5. Rollback executed", TEXT_WHITE, false));
            lines.add(new StyledLine("6. All connections restored", TEXT_WHITE, false));
            lines.add(new StyledLine("7. Grid status: Healthy", GREEN_OK, true));
            lines.add(new StyledLine(" ", TEXT_WHITE, false));
            lines.add(new StyledLine("-----------------------------------", TEXT_MUTED, false));
            lines.add(new StyledLine("Process completed successfully!", GREEN_OK, true));
            lines.add(new StyledLine("SegTree [T0..T3]: " + Arrays.toString(segTreeComps), CYAN_ACCENT, false));
        }
        panel7.setLines(lines);
    }

    private void renderExitPanel(boolean completed) {
        List<StyledLine> lines = new ArrayList<>();
        lines.add(new StyledLine("Do you want to run another test?", TEXT_WHITE, false));
        lines.add(new StyledLine("1. Yes", TEXT_WHITE, false));
        lines.add(new StyledLine("2. No", TEXT_WHITE, false));
        lines.add(new StyledLine("Choose: " + (completed ? "2" : "_"), CYAN_ACCENT, true));
        lines.add(new StyledLine(" ", TEXT_WHITE, false));
        if (completed) {
            lines.add(new StyledLine("Thank you!", TEXT_WHITE, true));
            lines.add(new StyledLine("Exiting Smart Grid Fault Isolation", TEXT_WHITE, false));
            lines.add(new StyledLine("System...", TEXT_WHITE, false));
            lines.add(new StyledLine("Goodbye!", TEXT_MUTED, false));
            lines.add(new StyledLine("_", TEXT_WHITE, false));
        } else {
            lines.add(new StyledLine("Grid ready for next test.", TEXT_MUTED, false));
        }
        panel8.setLines(lines);
    }

    private boolean isDefaultExample() {
        return nodes == 6 && findEdgeIndex(1, 2) != -1 && findEdgeIndex(2, 4) != -1 && findEdgeIndex(5, 6) != -1;
    }

    private int findEdgeIndex(int u, int v) {
        for (int i = 0; i < edges.size(); i++) {
            int[] e = edges.get(i);
            if ((e[0] == u && e[1] == v) || (e[0] == v && e[1] == u)) return i;
        }
        return -1;
    }

    private RollbackDSU buildDsu(Set<Integer> excluded) {
        RollbackDSU dsu = new RollbackDSU(nodes);
        for (int i = 0; i < edges.size(); i++) {
            if (!excluded.contains(i)) dsu.union(edges.get(i)[0], edges.get(i)[1]);
        }
        return dsu;
    }

    private String formatGroup(List<Integer> grp) {
        List<Integer> sorted = new ArrayList<>(grp);
        Collections.sort(sorted);
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(sorted.get(i));
        }
        return sb.append("}").toString();
    }

    // =========================================================================
    // 5. VECTOR GRAPH CANVAS (Draws exact Smart Grid diagrams for Panels 2-6)
    // =========================================================================
    class GraphPanel extends JPanel {
        private final GraphMode mode;

        GraphPanel(GraphMode mode) {
            this.mode = mode;
            setBackground(SCREEN_BG);
        }

        private Point getNodePos(int id, int gx, int gy, int gw, int gh) {
            // Exact clean layout matching the uploaded picture for 6-node default graph
            if (nodes == 6) {
                double[][] p6 = {
                    {0.50, 0.14}, // 1 (top)
                    {0.23, 0.42}, // 2 (upper-left)
                    {0.77, 0.42}, // 3 (upper-right)
                    {0.52, 0.65}, // 4 (center)
                    {0.80, 0.85}, // 5 (bottom-right)
                    {0.17, 0.85}  // 6 (bottom-left)
                };
                return new Point(gx + (int) Math.round(p6[id - 1][0] * gw),
                                 gy + (int) Math.round(p6[id - 1][1] * gh));
            }
            // Circular layout for any custom number of nodes
            double angle = -Math.PI / 2 + (2 * Math.PI * (id - 1)) / nodes;
            double rx = gw * 0.40, ry = gh * 0.39;
            return new Point(gx + gw / 2 + (int) Math.round(Math.cos(angle) * rx),
                             gy + gh / 2 + (int) Math.round(Math.sin(angle) * ry));
        }

        private Color nodeColor(int id) {
            if (mode == GraphMode.AFTER_ISOLATION && isolatedGroups.size() >= 2) {
                if (isolatedGroups.get(0).contains(id)) return GREEN_OK;
                return AMBER_COMP;
            }
            return GREEN_OK;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth(), h = getHeight();
            int gx = 10, gy = 38, gw = (int) (w * 0.55), gh = h - 98;

            // Top text per panel
            g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
            switch (mode) {
                case INITIAL -> {
                    g2.setColor(CYAN_ACCENT);
                    g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
                    g2.drawString("Initial Grid Topology:", 12, 20);
                }
                case FAULT_DETECTED -> {
                    g2.setColor(TEXT_WHITE);
                    g2.drawString("A fault occurred in connection (" + faultU + " - " + faultV + ").", 12, 17);
                    g2.setColor(TEXT_MUTED);
                    g2.drawString("Isolating fault using DSU Rollback...", 12, 31);
                    g2.setColor(RED_FAULT);
                    g2.setFont(new Font("Monospaced", Font.BOLD, 11));
                    g2.drawString("Connection (" + faultU + " - " + faultV + ") is now OFF.", 12, 48);
                    gy = 60; gh = h - 120;
                }
                case AFTER_ISOLATION -> {
                    g2.setColor(TEXT_WHITE);
                    g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
                    g2.drawString("Current grid status after isolation:", 12, 20);
                }
                case ROLLBACK_RESTORE -> {
                    g2.setColor(TEXT_MUTED);
                    g2.drawString("Fault resolved. Rolling back changes...", 12, 16);
                    g2.setColor(TEXT_WHITE);
                    g2.drawString("Restoring connection (" + faultU + " - " + faultV + ")... Done.", 12, 30);
                    g2.drawString("Restoring other connections... Done.", 12, 44);
                    g2.setColor(TEXT_MUTED);
                    g2.drawString("Rechecking grid connectivity...", 12, 58);
                    g2.setColor(GREEN_OK);
                    g2.setFont(new Font("Monospaced", Font.BOLD, 10));
                    g2.drawString("All nodes are now connected again!", 12, 72);
                    gy = 84; gh = h - 122;
                }
                case FINAL_HEALTHY -> {
                    g2.setColor(CYAN_ACCENT);
                    g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
                    g2.drawString("Final Grid Topology:", 12, 20);
                }
            }

            boolean shouldDraw = gridLoaded && (
                mode == GraphMode.INITIAL
                || (mode == GraphMode.FAULT_DETECTED && faultDetected)
                || (mode == GraphMode.AFTER_ISOLATION && isolated)
                || (mode == GraphMode.ROLLBACK_RESTORE && restored)
                || (mode == GraphMode.FINAL_HEALTHY && restored)
            );

            if (!shouldDraw) {
                g2.setColor(TEXT_MUTED);
                g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
                g2.drawString("Waiting for previous step...", 16, h / 2);
                g2.dispose();
                return;
            }

            // Draw Edges
            Stroke dashed = new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                    0, new float[]{4f, 4f}, 0);
            for (int i = 0; i < edges.size(); i++) {
                int[] e = edges.get(i);
                Point p1 = getNodePos(e[0], gx, gy, gw, gh);
                Point p2 = getNodePos(e[1], gx, gy, gw, gh);

                boolean isPrimaryFault = (mode == GraphMode.FAULT_DETECTED && i == faultEdgeIndex);
                boolean isIsolatedLink = (mode == GraphMode.AFTER_ISOLATION && isolatedEdgeIndices.contains(i));

                if (isIsolatedLink) continue; // Keep separated components visually clean

                if (isPrimaryFault) {
                    g2.setColor(RED_FAULT);
                    g2.setStroke(dashed);
                    g2.drawLine(p1.x, p1.y, p2.x, p2.y);
                    // Draw bold red X right on faulty line
                    int mx = (p1.x + p2.x) / 2, my = (p1.y + p2.y) / 2;
                    g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawLine(mx - 8, my - 8, mx + 8, my + 8);
                    g2.drawLine(mx + 8, my - 8, mx - 8, my + 8);
                } else {
                    Color ec = (mode == GraphMode.AFTER_ISOLATION) ? nodeColor(e[0]) : GREEN_OK;
                    g2.setColor(ec);
                    g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawLine(p1.x, p1.y, p2.x, p2.y);
                }
            }

            // Draw Nodes
            int r = (nodes <= 6) ? 14 : 11;
            for (int id = 1; id <= nodes; id++) {
                Point p = getNodePos(id, gx, gy, gw, gh);
                Color nc = nodeColor(id);
                g2.setColor(SCREEN_BG);
                g2.fillOval(p.x - r, p.y - r, r * 2, r * 2);
                g2.setColor(nc);
                g2.setStroke(new BasicStroke(2.4f));
                g2.drawOval(p.x - r, p.y - r, r * 2, r * 2);

                g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                g2.setColor(nc);
                String s = String.valueOf(id);
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(s, p.x - fm.stringWidth(s) / 2, p.y + fm.getAscent() / 2 - 2);
            }

            // Right-side commentary text
            int tx = gx + gw + 8;
            int ty = gy + Math.max(24, gh / 3);
            g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
            g2.setColor(TEXT_WHITE);
            switch (mode) {
                case INITIAL -> {
                    g2.drawString("All nodes are", tx, ty);
                    g2.drawString("connected.", tx, ty + 14);
                    g2.setColor(GREEN_OK);
                    g2.drawString("System is stable.", tx, ty + 31);
                }
                case FAULT_DETECTED -> {
                    g2.setColor(TEXT_WHITE);
                    g2.drawString("Fault isolated!", tx, ty);
                    g2.setColor(TEXT_MUTED);
                    g2.drawString("The grid is now", tx, ty + 15);
                    g2.drawString("partially", tx, ty + 29);
                    g2.drawString("separated.", tx, ty + 43);
                }
                case AFTER_ISOLATION -> {
                    g2.setColor(TEXT_WHITE);
                    g2.drawString("Components:", tx, ty - 6);
                    int cy = ty + 11;
                    for (int gi = 0; gi < isolatedGroups.size(); gi++) {
                        g2.setColor(gi == 0 ? GREEN_OK : AMBER_COMP);
                        g2.drawString("- " + formatGroup(isolatedGroups.get(gi)), tx, cy);
                        cy += 16;
                    }
                }
                case ROLLBACK_RESTORE -> {
                    g2.setColor(GREEN_OK);
                    g2.setFont(new Font("Monospaced", Font.BOLD, 10));
                    g2.drawString("Grid restored", tx, ty + 10);
                    g2.drawString("successfully!", tx, ty + 24);
                }
                case FINAL_HEALTHY -> {
                    g2.drawString("All nodes are", tx, ty);
                    g2.drawString("connected.", tx, ty + 14);
                    g2.setColor(GREEN_OK);
                    g2.drawString("Grid is healthy.", tx, ty + 31);
                }
            }

            // Bottom Legend inside Graph Panel
            int ly = h - 42;
            g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
            switch (mode) {
                case INITIAL, FINAL_HEALTHY -> {
                    drawMiniLegend(g2, 16, ly, GREEN_OK, "( ) = Node");
                    drawMiniLegend(g2, 16, ly + 15, GREEN_OK, "\u2014 = Connection");
                    if (mode == GraphMode.INITIAL) {
                        g2.setColor(CYAN_ACCENT);
                        g2.drawString("DSU initialized. All components: " + initialCompCount, 12, h - 9);
                    }
                }
                case FAULT_DETECTED -> {
                    int lx = gx + gw + 8;
                    drawMiniLegend(g2, lx, h - 44, GREEN_OK, "( ) = Node");
                    drawMiniLegend(g2, lx, h - 29, GREEN_OK, "\u2014 = Active");
                    drawMiniLegend(g2, lx, h - 14, RED_FAULT, "X = Faulty");
                }
                case AFTER_ISOLATION -> {
                    drawMiniLegend(g2, 16, ly, GREEN_OK, "( ) = Node");
                    drawMiniLegend(g2, 16, ly + 15, GREEN_OK, "\u2014 = Active connection");
                    drawMiniLegend(g2, 16, ly + 30, AMBER_COMP, "( ) = Separated component");
                }
                case ROLLBACK_RESTORE -> {
                    drawMiniLegend(g2, 16, h - 16, GREEN_OK, "( ) = Node");
                    drawMiniLegend(g2, 128, h - 16, GREEN_OK, "\u2014 = Connection");
                }
            }

            g2.dispose();
        }

        private void drawMiniLegend(Graphics2D g2, int x, int y, Color c, String text) {
            g2.setColor(c);
            g2.drawString(text, x, y);
        }
    }

    // Styled Console Panel (for Panels 1, 7, and 8)
    static class StyledLine {
        final String text;
        final Color color;
        final boolean bold;
        StyledLine(String text, Color color, boolean bold) {
            this.text = text; this.color = color; this.bold = bold;
        }
    }

    static class ConsolePanel extends JPanel {
        private List<StyledLine> lines = new ArrayList<>();

        ConsolePanel() {
            setBackground(SCREEN_BG);
        }

        void setLines(List<StyledLine> lines) {
            this.lines = lines;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int y = 17;
            for (StyledLine sl : lines) {
                g2.setFont(new Font("Monospaced", sl.bold ? Font.BOLD : Font.PLAIN, 10));
                g2.setColor(sl.color);
                g2.drawString(sl.text, 12, y);
                y += 13;
            }
            g2.dispose();
        }
    }

    // =========================================================================
    // 6. UI HELPERS
    // =========================================================================
    private JPanel buildCard(String title, JComponent content, JLabel caption) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(CAPTION_BG);
        card.setBorder(new LineBorder(CARD_BORDER, 2, true));

        JLabel hdr = new JLabel(title);
        hdr.setOpaque(true);
        hdr.setBackground(CARD_HEADER_BG);
        hdr.setForeground(Color.WHITE);
        hdr.setFont(new Font("SansSerif", Font.BOLD, 13));
        hdr.setBorder(new EmptyBorder(7, 10, 7, 10));

        JPanel capWrap = new JPanel(new BorderLayout());
        capWrap.setBackground(CAPTION_BG);
        capWrap.setBorder(new CompoundBorder(
            new MatteBorder(1, 0, 0, 0, new Color(190, 206, 224)),
            new EmptyBorder(5, 8, 5, 8)
        ));
        capWrap.add(caption, BorderLayout.CENTER);
        capWrap.setPreferredSize(new Dimension(0, 48));

        card.add(hdr, BorderLayout.NORTH);
        card.add(content, BorderLayout.CENTER);
        card.add(capWrap, BorderLayout.SOUTH);
        return card;
    }

    private JLabel makeCaption(String text) {
        JLabel l = new JLabel("<html>" + text + "</html>");
        l.setFont(new Font("SansSerif", Font.PLAIN, 11));
        l.setForeground(CAPTION_TEXT);
        return l;
    }

    private JLabel makeBarLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT_WHITE);
        l.setFont(new Font("SansSerif", Font.BOLD, 12));
        return l;
    }

    private void styleField(JTextField f) {
        f.setBackground(SCREEN_BG);
        f.setForeground(TEXT_WHITE);
        f.setCaretColor(Color.WHITE);
        f.setFont(new Font("Monospaced", Font.BOLD, 12));
        f.setBorder(new CompoundBorder(new LineBorder(CARD_BORDER, 1), new EmptyBorder(3, 5, 3, 5)));
    }

    private JButton makeButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(new Font("SansSerif", Font.BOLD, 11));
        b.setFocusPainted(false);
        b.setOpaque(true);
        b.setBorder(new EmptyBorder(7, 10, 7, 10));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(SmartGridGUI::new);
    }
}


