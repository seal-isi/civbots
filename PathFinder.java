package civbots.core;

import java.util.*;

/** Small A* search so bots walk around walls, climb one-block steps and avoid big drops. */
public final class PathFinder {
    public record Pos(int x, int y, int z) {}

    public interface Grid {
        /** True if a player could stand with their feet in this block. */
        boolean canStand(int x, int y, int z);
        /** True if a body can pass through this block. */
        boolean isOpen(int x, int y, int z);
    }

    private record Node(Pos pos, double cost, double score) {}

    private PathFinder() {}

    /** Path to the goal, or to the closest point found. Empty if the bot cannot get any closer. */
    public static List<Pos> find(Grid grid, Pos start, Pos goal, int maxNodes) {
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::score));
        Map<Pos, Pos> from = new HashMap<>();
        Map<Pos, Double> best = new HashMap<>();
        open.add(new Node(start, 0, distance(start, goal)));
        best.put(start, 0.0);
        Pos closest = start;
        int visited = 0;
        while (!open.isEmpty() && visited++ < maxNodes) {
            Node node = open.poll();
            Pos p = node.pos();
            if (node.cost() > best.get(p)) continue;
            if (distance(p, goal) < distance(closest, goal)) closest = p;
            if (p.equals(goal)) break;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    // do not cut through corners
                    if (dx != 0 && dz != 0 && !(grid.canStand(p.x() + dx, p.y(), p.z()) && grid.canStand(p.x(), p.y(), p.z() + dz))) continue;
                    Pos next = step(grid, p, dx, dz);
                    if (next == null) continue;
                    double cost = node.cost() + Math.hypot(dx, dz) + Math.abs(next.y() - p.y()) * 0.5;
                    if (cost < best.getOrDefault(next, Double.MAX_VALUE)) {
                        best.put(next, cost);
                        from.put(next, p);
                        open.add(new Node(next, cost, cost + distance(next, goal)));
                    }
                }
            }
        }
        LinkedList<Pos> path = new LinkedList<>();
        for (Pos p = closest; !p.equals(start); p = from.get(p)) path.addFirst(p);
        return path;
    }

    private static Pos step(Grid g, Pos p, int dx, int dz) {
        int x = p.x() + dx, z = p.z() + dz;
        if (g.canStand(x, p.y(), z)) return new Pos(x, p.y(), z);
        if (dx != 0 && dz != 0) return null;
        if (g.isOpen(p.x(), p.y() + 2, p.z()) && g.canStand(x, p.y() + 1, z)) return new Pos(x, p.y() + 1, z);
        if (!g.isOpen(x, p.y(), z) || !g.isOpen(x, p.y() + 1, z)) return null;
        for (int down = 1; down <= 3; down++) {
            if (g.canStand(x, p.y() - down, z)) return new Pos(x, p.y() - down, z);
            if (!g.isOpen(x, p.y() - down, z)) return null;
        }
        return null;
    }

    private static double distance(Pos a, Pos b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }
}
