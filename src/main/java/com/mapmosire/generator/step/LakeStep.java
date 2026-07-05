package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Detects inland lakes by finding significant local minima and flood-filling
 * their basins.  Guards against runaway fills with a size cap and a minimum
 * basin-depth requirement.
 */
public final class LakeStep {

    private static final int MAX_LAKE_CELLS = 150;
    private static final double MIN_BASIN_DEPTH = 0.008;

    private LakeStep() {}

    public static boolean[][] detect(double[][] heightField, boolean[][] oceanMask,
                                     int[][] coastDist) {
        int w = heightField.length, h = heightField[0].length;
        boolean[][] lakeMask = new boolean[w][h];

        // Find local minima: cell whose 6 neighbours are all strictly higher
        List<HexCoord> minima = new ArrayList<>();
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) continue;
                if (coastDist[q][r] <= 2) continue;
                double hv = heightField[q][r];
                boolean isMin = true;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                    if (heightField[n.q()][n.r()] <= hv) { isMin = false; break; }
                }
                if (isMin) minima.add(new HexCoord(q, r));
            }
        }

        // Sort minima by elevation (lowest first — deepest basins)
        minima.sort(Comparator.comparingDouble(c -> heightField[c.q()][c.r()]));

        for (HexCoord seed : minima) {
            if (lakeMask[seed.q()][seed.r()]) continue;

            double spillElev = findSpill(seed, heightField, oceanMask, lakeMask, w, h);
            if (Double.isNaN(spillElev)) continue;

            double depth = spillElev - heightField[seed.q()][seed.r()];
            if (depth < MIN_BASIN_DEPTH) continue;

            floodFill(seed, spillElev, heightField, oceanMask, lakeMask, w, h);
        }

        return lakeMask;
    }

    /** Dijkstra-like search for the lowest saddle that exits the basin. */
    private static double findSpill(HexCoord seed, double[][] hf,
                                     boolean[][] oceanMask, boolean[][] lakeMask,
                                     int w, int h) {
        PriorityQueue<Node> pq = new PriorityQueue<>(Comparator.comparingDouble(n -> n.elev));
        double[][] best = new double[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(best[q], Double.POSITIVE_INFINITY);

        pq.add(new Node(seed, hf[seed.q()][seed.r()]));
        best[seed.q()][seed.r()] = hf[seed.q()][seed.r()];
        double seedH = hf[seed.q()][seed.r()];

        while (!pq.isEmpty()) {
            Node cur = pq.poll();
            int q = cur.coord.q(), r = cur.coord.r();
            if (cur.elev > best[q][r]) continue;

            for (int d = 0; d < 6; d++) {
                HexCoord n = cur.coord.neighbor(d);
                if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;

                // Spill: reached ocean, an existing lake, or lower ground outside basin
                if (oceanMask[n.q()][n.r()] || lakeMask[n.q()][n.r()]) return cur.elev;
                if (hf[n.q()][n.r()] < seedH) return cur.elev;

                double pathMax = Math.max(cur.elev, hf[n.q()][n.r()]);
                if (pathMax >= best[n.q()][n.r()]) continue;
                best[n.q()][n.r()] = pathMax;
                pq.add(new Node(n, pathMax));
            }
        }
        return Double.NaN;
    }

    /** Flood-fill basin cells whose elevation is below spillElev. */
    private static void floodFill(HexCoord seed, double spillElev, double[][] hf,
                                   boolean[][] oceanMask, boolean[][] lakeMask,
                                   int w, int h) {
        Deque<HexCoord> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        List<HexCoord> filled = new ArrayList<>();
        queue.add(seed);
        visited.add(pack(seed));

        while (!queue.isEmpty() && filled.size() < MAX_LAKE_CELLS) {
            HexCoord c = queue.poll();
            if (hf[c.q()][c.r()] >= spillElev) continue;
            if (oceanMask[c.q()][c.r()]) continue;
            filled.add(c);

            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                long key = pack(n);
                if (visited.contains(key)) continue;
                visited.add(key);
                if (hf[n.q()][n.r()] < spillElev && !oceanMask[n.q()][n.r()])
                    queue.add(n);
            }
        }

        // Only commit if the lake is a reasonable size (>= 3 cells)
        if (filled.size() >= 3 && filled.size() < MAX_LAKE_CELLS) {
            for (HexCoord c : filled) lakeMask[c.q()][c.r()] = true;
        }
    }

    private static long pack(HexCoord c) { return ((long) c.q() << 32) | (c.r() & 0xFFFF_FFFFL); }

    private record Node(HexCoord coord, double elev) {}
}
