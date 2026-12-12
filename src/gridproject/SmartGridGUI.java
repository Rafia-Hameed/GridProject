
package gridproject;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.util.*;

public class SmartGridGUI extends JFrame {

    private JTextField nodesField;
    private JTextField faultField;
    private JTextArea connectionsField;

    private JTextArea initialArea;
    private JTextArea faultArea;
    private JTextArea isolationArea;
    private JTextArea rollbackArea;
    private JTextArea finalArea;
    private JTextArea logArea;
    private JTextArea inputArea;
    private JTextArea exitArea;

    private ArrayList<int[]> connections = new ArrayList<>();
    private boolean[] active;

    private int nodes = 6;
    private int faultIndex = -1;
    private boolean gridLoaded = false;
    private boolean faultDetected = false;
    private boolean isolated = false;

    private JPanel mainPanel;

    public SmartGridGUI() {
        setTitle("Smart Grid Fault Isolation with DSU Rollback");
        setSize(1250, 850);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        getContentPane().setBackground(new Color(8, 20, 42));
        setLayout(new BorderLayout(5, 5));

        JLabel title = new JLabel(
            "Smart Grid Fault Isolation with DSU Rollback",
            SwingConstants.CENTER
        );

        title.setFont(new Font("Arial", Font.BOLD, 25));
        title.setForeground(Color.WHITE);
        title.setOpaque(true);
        title.setBackground(new Color(15, 47, 105));
        title.setBorder(new EmptyBorder(18, 5, 18, 5));

        add(title, BorderLayout.NORTH);

        mainPanel = new JPanel(new GridLayout(2, 4, 7, 7));
        mainPanel.setBackground(new Color(8, 20, 42));
        mainPanel.setBorder(new EmptyBorder(5, 5, 5, 5));

        inputArea = new JTextArea();
        initialArea = new JTextArea();
        faultArea = new JTextArea();
        isolationArea = new JTextArea();
        rollbackArea = new JTextArea();
        finalArea = new JTextArea();
        logArea = new JTextArea();
        exitArea = new JTextArea();

        addPanel("1. Import / Input Grid", inputArea);
        addPanel("2. Initial Grid Status", initialArea);
        addPanel("3. Fault Detected", faultArea);
        addPanel("4. After Isolation", isolationArea);
        addPanel("5. DSU Rollback - Restore", rollbackArea);
        addPanel("6. Final Grid Status", finalArea);
        addPanel("7. Summary / Logs", logArea);
        addPanel("8. Exit", exitArea);

        add(mainPanel, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new GridLayout(2, 1, 5, 5));
        bottomPanel.setBackground(new Color(8, 20, 42));

        JPanel fields = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 5));
        fields.setBackground(new Color(8, 20, 42));

        nodesField = new JTextField("6", 4);
        faultField = new JTextField("2 4", 6);

        connectionsField = new JTextArea(
            "1 2\n1 3\n2 4\n3 4\n4 5\n5 6\n2 6", 4, 10
        );

        connectionsField.setFont(new Font("Monospaced", Font.PLAIN, 13));

        fields.add(label("Nodes:"));
        fields.add(nodesField);
        fields.add(label("Connections (u v):"));
        fields.add(new JScrollPane(connectionsField));
        fields.add(label("Fault (u v):"));
        fields.add(faultField);

        bottomPanel.add(fields);

        JPanel buttons = new JPanel(
            new FlowLayout(FlowLayout.CENTER, 12, 8)
        );

        buttons.setBackground(new Color(8, 20, 42));

        JButton importButton = makeButton("Import Grid");
        JButton detectButton = makeButton("Detect Fault");
        JButton isolateButton = makeButton("Isolate Fault");
        JButton rollbackButton = makeButton("Rollback / Restore");
        JButton resetButton = makeButton("Reset");
        JButton exitButton = makeButton("Exit");

        buttons.add(importButton);
        buttons.add(detectButton);
        buttons.add(isolateButton);
        buttons.add(rollbackButton);
        buttons.add(resetButton);
        buttons.add(exitButton);

        bottomPanel.add(buttons);

        add(bottomPanel, BorderLayout.SOUTH);

        showWelcome();

        importButton.addActionListener(e -> importGrid());
        detectButton.addActionListener(e -> detectFault());
        isolateButton.addActionListener(e -> isolateFault());
        rollbackButton.addActionListener(e -> restoreGrid());
        resetButton.addActionListener(e -> resetGrid());
        exitButton.addActionListener(e -> dispose());

        setVisible(true);
    }

    private JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(Color.WHITE);
        l.setFont(new Font("Arial", Font.BOLD, 13));
        return l;
    }

    private JButton makeButton(String text) {
        JButton b = new JButton(text);
        b.setFont(new Font("Arial", Font.BOLD, 12));
        b.setBackground(new Color(25, 70, 135));
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        return b;
    }

    private void addPanel(String heading, JTextArea area) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(new Color(3, 10, 20));
        panel.setBorder(new LineBorder(new Color(95, 150, 210), 2));

        JLabel title = new JLabel(heading);
        title.setOpaque(true);
        title.setBackground(new Color(17, 55, 105));
        title.setForeground(Color.WHITE);
        title.setFont(new Font("Arial", Font.BOLD, 14));
        title.setBorder(new EmptyBorder(10, 7, 10, 5));

        area.setEditable(false);
        area.setBackground(new Color(3, 10, 20));
        area.setForeground(new Color(100, 255, 170));
        area.setCaretColor(Color.WHITE);
        area.setFont(new Font("Monospaced", Font.PLAIN, 12));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(8, 7, 8, 7));

        panel.add(title, BorderLayout.NORTH);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);

        mainPanel.add(panel);
    }

    private void showWelcome() {
        inputArea.setText("SMART GRID SYSTEM\n\nClick Import Grid to begin.");
        initialArea.setText("Initial Grid Topology:\n\nImport the grid first.");
        faultArea.setText("No fault detected yet.");
        isolationArea.setText("No connection isolated yet.");
        rollbackArea.setText("Waiting for restoration...");
        finalArea.setText("Final status will appear here.");
        logArea.setText("EVENT LOG\n\nNo events yet.");
        exitArea.setText("Grid ready.\nChoose the next operation.");
    }

    private void importGrid() {
        try {
            nodes = Integer.parseInt(nodesField.getText().trim());
            connections.clear();
            String[] lines = connectionsField.getText().trim().split("\\n");

            for (String line : lines) {
                String[] parts = line.trim().split("\\s+");
                int u = Integer.parseInt(parts[0]);
                int v = Integer.parseInt(parts[1]);
                connections.add(new int[]{u, v});
            }

            active = new boolean[connections.size()];
            Arrays.fill(active, true);

            gridLoaded = true;
            faultDetected = false;
            isolated = false;

            inputArea.setText("Grid loaded successfully!\nNodes: " + nodes + "\nConnections: " + connections.size());
            initialArea.setText("Initial Grid Topology:\n" + connectionText() + "\nConnected components: " + countComponents(active));
            logArea.setText("EVENT LOG\n1. Grid imported.\n");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error in input format!", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void detectFault() {
        if (!gridLoaded) { JOptionPane.showMessageDialog(this, "Import grid first!"); return; }
        try {
            String[] parts = faultField.getText().trim().split("\\s+");
            int fu = Integer.parseInt(parts[0]);
            int fv = Integer.parseInt(parts[1]);

            faultIndex = -1;
            for (int i = 0; i < connections.size(); i++) {
                int[] c = connections.get(i);
                if ((c[0] == fu && c[1] == fv) || (c[0] == fv && c[1] == fu)) {
                    faultIndex = i;
                    break;
                }
            }

            if (faultIndex == -1) { JOptionPane.showMessageDialog(this, "Fault link not found!"); return; }

            faultDetected = true;
            faultArea.setText("[!] FAULT DETECTED!\nFaulty Line: " + fu + " - " + fv);
            logArea.append("2. Fault detected on line (" + fu + ", " + fv + ").\n");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Enter valid fault u v!");
        }
    }

    private void isolateFault() {
        if (!faultDetected) { JOptionPane.showMessageDialog(this, "Detect fault first!"); return; }
        active[faultIndex] = false;
        isolated = true;
        int components = countComponents(active);

        isolationArea.setText("[X] FAULT ISOLATED\nLink Index: " + faultIndex + "\nComponents: " + components);
        logArea.append("3. Fault isolated.\n");
    }

    private void restoreGrid() {
        if (!isolated) { JOptionPane.showMessageDialog(this, "Isolate fault first!"); return; }
        Arrays.fill(active, true);
        rollbackArea.setText("[v] DSU ROLLBACK & RESTORE\nAll power lines synchronized.");
        finalArea.setText("[OK] SYSTEM STABLE\nPower supply fully restored.");
        logArea.append("4. DSU rollback completed.\n");
        JOptionPane.showMessageDialog(this, "Grid successfully restored!", "Success", JOptionPane.INFORMATION_MESSAGE);
    }

    private void resetGrid() {
        showWelcome();
        gridLoaded = false;
        faultDetected = false;
        isolated = false;
        connections.clear();
    }

    private String connectionText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < connections.size(); i++) {
            int[] c = connections.get(i);
            sb.append("L").append(i).append(": ").append(c[0]).append(" - ").append(c[1]);
            if (active != null && !active[i]) sb.append(" [ISOLATED]");
            sb.append("\n");
        }
        return sb.toString();
    }

    private int countComponents(boolean[] activeState) {
        int[] parent = new int[nodes + 1];
        for (int i = 1; i <= nodes; i++) parent[i] = i;

        for (int i = 0; i < connections.size(); i++) {
            if (activeState[i]) {
                int[] c = connections.get(i);
                int rootU = find(parent, c[0]);
                int rootV = find(parent, c[1]);
                if (rootU != rootV) parent[rootU] = rootV;
            }
        }

        HashSet<Integer> uniqueRoots = new HashSet<>();
        for (int i = 1; i <= nodes; i++) uniqueRoots.add(find(parent, i));
        return uniqueRoots.size();
    }

    private int find(int[] parent, int i) {
        if (parent[i] == i) return i;
        return parent[i] = find(parent, parent[i]);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new SmartGridGUI());
    }
}