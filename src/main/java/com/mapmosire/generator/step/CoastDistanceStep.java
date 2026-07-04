package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/** Computes distance from coast and detects inland lake basins (pits). */
public final class CoastDistanceStep {

    private CoastDistanceStep() {}

    public static CoastResult compute(double[][] heightField, boolean[][] oceanMask,
                                       int[][] flowDir) {
        int w = heightField.length, h = heightField[0].length;
        int[][] coastDist = new int[w][h];
        boolean[][] lakeMask = new boolean[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(coastDist[q], -1);

        Deque<HexCoord> queue = new ArrayDeque<>();

        // Seed BFS from ocean cells
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) {
                    coastDist[q][r] = 0;
                    queue.add(new HexCoord(q, r));
                }
            }
        }

        // BFS expand distance
        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            int nd = coastDist[c.q()][c.r()] + 1;
            for (HexCoord n : neighbors(c, w, h)) {
                if (coastDist[n.q()][n.r()] >= 0) continue; // already visited
                coastDist[n.q()][n.r()] = nd;
                queue.add(n);
            }
        }

        // Detect lakes: land cells that are pits (no flow out)
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) continue;
                if (flowDir[q][r] < 0 && coastDist[q][r] > 0) {
                    lakeMask[q][r] = true;
                }
            }
        }

        return new CoastResult(coastDist, lakeMask);
    }

    private static List<HexCoord> neighbors(HexCoord c, int w, int h) {
        List<HexCoord> r = new ArrayList<>(6);
        for (int d = 0; d < 6; d++) {
            HexCoord n = c.neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h) r.add(n);
        }
        return r;
    }

    public record CoastResult(int[][] coastDist, boolean[][] lakeMask) {}
}
