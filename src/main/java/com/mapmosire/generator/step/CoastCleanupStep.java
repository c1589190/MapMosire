package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Cleans up the land mask: removes small fragments, fills small holes,
 * ensures main continent connectivity, and produces coast / ocean masks.
 */
public final class CoastCleanupStep {

    private CoastCleanupStep() {}

    public record CoastResult(boolean[][] landMask, boolean[][] oceanMask,
                               boolean[][] coastMask, int landCount, int oceanCount) {}

    public static CoastResult cleanup(boolean[][] landMask, int w, int h) {
        int total = w * h;

        // ---- Remove small land fragments ----
        boolean[][] clean = removeSmallComponents(landMask, w, h, true, total / 80);

        // ---- Fill small inland ocean holes ----
        boolean[][] oceanTmp = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                oceanTmp[q][r] = !clean[q][r];
        boolean[][] oceanClean = removeSmallComponents(oceanTmp, w, h, false, total / 50);

        // ---- Final masks ----
        boolean[][] finalLand = new boolean[w][h];
        boolean[][] finalOcean = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++) {
                finalLand[q][r] = !oceanClean[q][r];
                finalOcean[q][r] = oceanClean[q][r];
            }

        // ---- Coast mask: land cells adjacent to ocean ----
        boolean[][] coast = new boolean[w][h];
        int landCount = 0;
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!finalLand[q][r]) continue;
                landCount++;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                            && finalOcean[n.q()][n.r()]) {
                        coast[q][r] = true;
                        break;
                    }
                }
            }
        }

        return new CoastResult(finalLand, finalOcean, coast, landCount, total - landCount);
    }

    /**
     * Remove connected components smaller than minSize.
     * @param keepLargest if true, only keep the single largest component (continents).
     *                    if false, remove small ocean holes but keep all large ones.
     */
    private static boolean[][] removeSmallComponents(boolean[][] mask, int w, int h,
                                                      boolean keepLargest, int minSize) {
        boolean[][] visited = new boolean[w][h];
        List<List<HexCoord>> components = new ArrayList<>();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!mask[q][r] || visited[q][r]) continue;
                List<HexCoord> comp = floodCollect(q, r, mask, visited, w, h);
                if (!comp.isEmpty()) components.add(comp);
            }
        }

        components.sort((a, b) -> Integer.compare(b.size(), a.size()));

        boolean[][] result = new boolean[w][h];
        if (keepLargest && !components.isEmpty()) {
            // Keep only the largest component
            for (HexCoord c : components.get(0))
                result[c.q()][c.r()] = true;
        } else {
            // Remove small holes, keep larger ones
            for (List<HexCoord> comp : components) {
                if (comp.size() >= minSize) {
                    for (HexCoord c : comp) result[c.q()][c.r()] = true;
                }
            }
        }

        return result;
    }

    private static List<HexCoord> floodCollect(int sq, int sr, boolean[][] mask,
                                                boolean[][] visited, int w, int h) {
        List<HexCoord> cells = new ArrayList<>();
        Deque<HexCoord> queue = new ArrayDeque<>();
        queue.add(new HexCoord(sq, sr));
        visited[sq][sr] = true;

        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            cells.add(c);
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                if (!mask[n.q()][n.r()] || visited[n.q()][n.r()]) continue;
                visited[n.q()][n.r()] = true;
                queue.add(n);
            }
        }
        return cells;
    }
}
