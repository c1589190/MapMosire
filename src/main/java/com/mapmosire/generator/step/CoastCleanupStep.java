package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Computes coast mask and applies edge perturbation to an already-clean continent shape.
 */
public final class CoastCleanupStep {

    private CoastCleanupStep() {}

    public record CoastResult(boolean[][] landMask, boolean[][] oceanMask,
                               boolean[][] coastMask, int landCount, int oceanCount) {}

    public static CoastResult cleanup(boolean[][] landMask, int w, int h) {

        // Edge perturbation
        perturbCoast(landMask, w, h);

        // Re-clean (remove any tiny fragments created by perturbation)
        landMask = removeTinyFragments(landMask, w, h, 6);

        // Fill tiny ocean holes created by perturbation
        boolean[][] ocean = new boolean[w][h];
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) ocean[q][r] = !landMask[q][r];
        ocean = removeTinyFragments(ocean, w, h, 6);
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) landMask[q][r] = !ocean[q][r];

        // Coast mask
        boolean[][] coast = new boolean[w][h];
        int landCount = 0;
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!landMask[q][r]) continue;
                landCount++;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && !landMask[n.q()][n.r()])
                    { coast[q][r] = true; break; }
                }
            }
        }

        boolean[][] oceanMask = new boolean[w][h];
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) oceanMask[q][r] = !landMask[q][r];

        int total = w * h;
        return new CoastResult(landMask, oceanMask, coast, landCount, total - landCount);
    }

    private static void perturbCoast(boolean[][] land, int w, int h) {
        boolean[][] flip = new boolean[w][h];
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!land[q][r]) continue;
                if (!hasOceanNb(q, r, land, w, h)) continue;
                if (pseudoRandom(((long)q<<32)|(r&0xFFFF_FFFFL)) < 0.08) flip[q][r] = true;
            }
        }
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) if (flip[q][r]) land[q][r] = false;

        flip = new boolean[w][h];
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (land[q][r]) continue;
                if (!hasLandNb(q, r, land, w, h)) continue;
                if (pseudoRandom(((long)q<<32)|(r&0xFFFF_FFFFL)^0xABCD) < 0.04) flip[q][r] = true;
            }
        }
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) if (flip[q][r]) land[q][r] = true;
    }

    private static boolean[][] removeTinyFragments(boolean[][] m, int w, int h, int minSz) {
        boolean[][] v = new boolean[w][h], res = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int rr = 0; rr < h; rr++)
                if (m[q][rr] && !v[q][rr]) {
                    List<HexCoord> c = flood(q, rr, m, v, w, h);
                    if (c.size() >= minSz) for (HexCoord hc : c) res[hc.q()][hc.r()] = true;
                }
        return res;
    }

    private static List<HexCoord> flood(int sq, int sr, boolean[][] m, boolean[][] v, int w, int h) {
        List<HexCoord> cells = new ArrayList<>();
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr)); v[sq][sr] = true;
        while (!q.isEmpty()) {
            HexCoord c = q.poll(); cells.add(c);
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q()>=0&&n.q()<w&&n.r()>=0&&n.r()<h&&m[n.q()][n.r()]&&!v[n.q()][n.r()])
                { v[n.q()][n.r()]=true; q.add(n); }
            }
        }
        return cells;
    }

    private static boolean hasOceanNb(int q, int r, boolean[][] l, int w, int h) {
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q()>=0&&n.q()<w&&n.r()>=0&&n.r()<h&&!l[n.q()][n.r()]) return true;
        }
        return false;
    }
    private static boolean hasLandNb(int q, int r, boolean[][] l, int w, int h) {
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q()>=0&&n.q()<w&&n.r()>=0&&n.r()<h&&l[n.q()][n.r()]) return true;
        }
        return false;
    }
    private static double pseudoRandom(long s) {
        s=s^(s>>>33); s=s*0xFF51AFD7ED558CCDL; s=s^(s>>>33);
        return ((double)(s&0x7FFFFFFF))/0x7FFFFFFF;
    }
}
