/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package gridproject;


import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

public class GridNetwork {
    private int nodes;
    private ArrayList<int[]> connections;
    private boolean[] active;

    public GridNetwork(int nodes) {
        this.nodes = nodes;
        this.connections = new ArrayList<>();
    }

    public void addConnection(int u, int v) {
        connections.add(new int[]{u, v});
    }

    public void initializeActiveState() {
        active = new boolean[connections.size()];
        Arrays.fill(active, true);
    }

    public int getNodes() {
        return nodes;
    }

    public ArrayList<int[]> getConnections() {
        return connections;
    }

    public boolean[] getActive() {
        return active;
    }

    public void isolateLine(int index) {
        if (index >= 0 && index < active.length) {
            active[index] = false;
        }
    }

    public void restoreAll() {
        if (active != null) {
            Arrays.fill(active, true);
        }
    }

    public int countComponents() {
        DisjointSet dsu = new DisjointSet(nodes);

        for (int i = 0; i < connections.size(); i++) {
            if (active[i]) {
                int[] c = connections.get(i);
                dsu.union(c[0], c[1]);
            }
        }

        HashSet<Integer> uniqueRoots = new HashSet<>();
        for (int i = 1; i <= nodes; i++) {
            uniqueRoots.add(dsu.find(i));
        }
        return uniqueRoots.size();
    }
}