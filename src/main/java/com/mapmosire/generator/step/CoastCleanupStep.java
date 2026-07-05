package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Cleans up the land mask and applies 1-cell coastal perturbation.
 */
public final class CoastCleanupStep {

    private CoastCleanupStep() {}

    public record CoastResult(boolean[][] landMask, boolean[][] oceanMask,
                               boolean[][] coastMask, int landCount, int oceanCount) {}

    public static CoastResult cleanup(boolean[][] rawLand, int w, int h) {
        int total = w * h;

        // Remove small land fragments (keep all components >= minSize)
        boolean[][] clean = removeSmallComponents(rawLand, w, h, Math.max(8, total / 500));

        // Fill small inland ocean holes
        boolean[][] oceanTmp = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                oceanTmp[q][r] = !clean[q][r];
        boolean[][] oceanClean = removeSmallComponents(oceanTmp, w, h, total / 50);

        boolean[][] finalLand = new boolean[w][h];
        boolean[][] finalOcean = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++) {
                finalLand[q][r] = !oceanClean[q][r];
                finalOcean[q][r] = oceanClean[q][r];
            }

        // 1-cell coastal perturbation: randomly add/remove single coastal cells
        perturbCoast(finalLand, finalOcean, w, h);

        // Re-clean after perturbation (remove tiny fragments)
        finalLand = removeSmallComponents(finalLand, w, h, Math.max(8, total / 500));
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                finalOcean[q][r] = !finalLand[q][r];

        // Coast mask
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

    /** Randomly flip coastal cells to add micro-variation. */
    private static void perturbCoast(boolean[][] land, boolean[][] ocean, int w, int h) {
        // For each land cell adjacent to ocean, ~20% chance to flip to ocean
        // For each ocean cell adjacent to land, ~10% chance to flip to land
        boolean[][] flipToOcean = new boolean[w][h];
        boolean[][] flipToLand = new boolean[w][h];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!land[q][r]) continue;
                boolean hasOceanNb = false;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && ocean[n.q()][n.r()])
                    { hasOceanNb = true; break; }
                }
                if (hasOceanNb && pseudoRandom(q, r) < 0.12) flipToOcean[q][r] = true;
            }
        }

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!ocean[q][r]) continue;
                boolean hasLandNb = false;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && land[n.q()][n.r()])
                    { hasLandNb = true; break; }
                }
                if (hasLandNb && pseudoRandom(q, r) < 0.06) flipToLand[q][r] = true;
            }
        }

        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++) {
                if (flipToOcean[q][r]) { land[q][r] = false; ocean[q][r] = true; }
                if (flipToLand[q][r])  { land[q][r] = true;  ocean[q][r] = false; }
            }
    }

    private static double pseudoRandom(int q, int r) {
        long h = ((long)q * 0x9E3779B9L) ^ ((long)r * 0x85EBCA77L);
        h = h ^ (h >>> 33);
        h = h * 0xFF51AFD7ED558CCDL;
        h = h ^ (h >>> 33);
        return ((double)(h & 0x7FFFFFFF)) / 0x7FFFFFFF;
    }

    private static boolean[][] keepLargestComponent(boolean[][] mask, int w, int h) {
        boolean[][] visited = new boolean[w][h];
        List<List<HexCoord>> components = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mask[q][r] && !visited[q][r])
                    components.add(flood(q, r, mask, visited, w, h));

        components.sort((a, b) -> Integer.compare(b.size(), a.size()));
        boolean[][] result = new boolean[w][h];
        if (!components.isEmpty())
            for (HexCoord c : components.get(0)) result[c.q()][c.r()] = true;
        return result;
    }

    private static boolean[][] removeSmallComponents(boolean[][] mask, int w, int h, int minSize) {
        boolean[][] visited = new boolean[w][h];
        boolean[][] result = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mask[q][r] && !visited[q][r]) {
                    List<HexCoord> comp = flood(q, r, mask, visited, w, h);
                    if (comp.size() >= minSize)
                        for (HexCoord c : comp) result[c.q()][c.r()] = true;
                }
        return result;
    }

    private static List<HexCoord> flood(int sq, int sr, boolean[][] mask,
                                         boolean[][] visited, int w, int h) {
        List<HexCoord> cells = new ArrayList<>();
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr));
        visited[sq][sr] = true;
        while (!q.isEmpty()) {
            HexCoord c = q.poll();
            cells.add(c);
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                        && mask[n.q()][n.r()] && !visited[n.q()][n.r()]) {
                    visited[n.q()][n.r()] = true;
                    q.add(n);
                }
            }
        }
        return cells;
    }
}
