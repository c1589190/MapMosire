package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/** BFS distance from the nearest ocean cell. */
public final class CoastDistanceStep {

    private CoastDistanceStep() {}

    public static int[][] compute(int w, int h, boolean[][] oceanMask) {
        int[][] coastDist = new int[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(coastDist[q], -1);

        Deque<HexCoord> queue = new ArrayDeque<>();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) {
                    coastDist[q][r] = 0;
                    queue.add(new HexCoord(q, r));
                }
            }
        }

        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            int nd = coastDist[c.q()][c.r()] + 1;
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                if (coastDist[n.q()][n.r()] >= 0) continue;
                coastDist[n.q()][n.r()] = nd;
                queue.add(n);
            }
        }

        return coastDist;
    }
}
