package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Inertial hex random walk mountain ridges, constrained within a continent shape.
 */
public final class RidgeLineStep {

    private RidgeLineStep() {}

    public static List<List<HexCoord>> generate(boolean[][] continentMask,
                                                 GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();
        int numRidges = cfg.numRidges();
        int minLen = cfg.ridgeMinLength();
        int maxLen = cfg.ridgeMaxLength();
        int spacing = cfg.minRidgeSpacing();

        List<HexCoord> starts = pickStartsInContinent(continentMask, w, h, numRidges, spacing, rng);

        List<List<HexCoord>> allRidges = new ArrayList<>();
        Set<Long> allRidgeCellsWide = new HashSet<>();

        for (int ri = 0; ri < starts.size(); ri++) {
            HexCoord start = starts.get(ri);
            int targetLen = minLen + rng.nextInt(maxLen - minLen + 1);

            List<HexCoord> path = walkRidge(start, targetLen, w, h, spacing,
                    allRidgeCellsWide, continentMask, rng);
            if (path.size() < Math.max(15, minLen / 2)) continue;

            allRidges.add(path);
            for (HexCoord c : path) allRidgeCellsWide.add(pack(c));
            for (int i = 1; i < path.size(); i++) {
                int stepDir = direction(path.get(i - 1), path.get(i));
                for (int perp : new int[]{(stepDir + 1) % 6, (stepDir + 5) % 6}) {
                    HexCoord side = path.get(i).neighbor(perp);
                    if (inBounds(side, w, h)) allRidgeCellsWide.add(pack(side));
                }
            }
        }

        return allRidges;
    }

    public static boolean[][] buildMask(List<List<HexCoord>> ridges, int w, int h) {
        boolean[][] mask = new boolean[w][h];
        for (List<HexCoord> path : ridges) {
            for (HexCoord c : path) mask[c.q()][c.r()] = true;
            for (int i = 1; i < path.size(); i++) {
                int stepDir = direction(path.get(i - 1), path.get(i));
                for (int perp : new int[]{(stepDir + 1) % 6, (stepDir + 5) % 6}) {
                    HexCoord side = path.get(i).neighbor(perp);
                    if (inBounds(side, w, h)) mask[side.q()][side.r()] = true;
                }
            }
        }
        return mask;
    }

    private static List<HexCoord> pickStartsInContinent(boolean[][] continent, int w, int h,
                                                         int n, int spacing, Random rng) {
        List<HexCoord> cand = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (continent[q][r]) cand.add(new HexCoord(q, r));
        Collections.shuffle(cand, rng);

        List<HexCoord> starts = new ArrayList<>();
        for (HexCoord c : cand) {
            if (starts.size() >= n) break;
            boolean ok = true;
            for (HexCoord s : starts)
                if (c.distanceTo(s) < spacing) { ok = false; break; }
            if (ok) starts.add(c);
        }
        return starts;
    }

    private static List<HexCoord> walkRidge(HexCoord start, int targetLen,
                                             int w, int h, int minSpacing,
                                             Set<Long> otherRidges,
                                             boolean[][] continent, Random rng) {
        List<HexCoord> path = new ArrayList<>();
        Set<Long> own = new HashSet<>();
        path.add(start); own.add(pack(start));

        int cx = continentCentroidQ(continent, w, h);
        int cy = continentCentroidR(continent, w, h);
        int dir = bestDirToward(start.q(), start.r(), cx, cy, rng);

        HexCoord cur = start;
        int stuck = 0;

        while (path.size() < targetLen && stuck < 40) {
            double roll = rng.nextDouble();
            int nextDir;
            if (roll < 0.70)       nextDir = dir;
            else if (roll < 0.82)  nextDir = (dir + 5) % 6;
            else if (roll < 0.94)  nextDir = (dir + 1) % 6;
            else                   nextDir = (dir + 2 + rng.nextInt(3)) % 6;

            HexCoord next = cur.neighbor(nextDir);
            if (!inBounds(next, w, h)) { stuck++; continue; }
            if (own.contains(pack(next))) { stuck++; continue; }

            // Prefer staying in continent; allow short excursions
            if (!continent[next.q()][next.r()] && rng.nextDouble() < 0.85) {
                // Try to steer back in
                boolean found = false;
                for (int a = 1; a < 6; a++) {
                    int ad = (nextDir + a) % 6;
                    HexCoord alt = cur.neighbor(ad);
                    if (inBounds(alt, w, h) && continent[alt.q()][alt.r()]
                            && !own.contains(pack(alt))) {
                        next = alt; nextDir = ad; found = true; break;
                    }
                }
                if (!found) { stuck++; continue; }
            }

            if (tooCloseToOther(next, otherRidges, minSpacing)) {
                boolean found = false;
                for (int a = 0; a < 6; a++) {
                    int ad = (nextDir + a) % 6;
                    HexCoord alt = cur.neighbor(ad);
                    if (inBounds(alt, w, h) && !own.contains(pack(alt))
                            && !tooCloseToOther(alt, otherRidges, minSpacing / 2)) {
                        next = alt; nextDir = ad; found = true; break;
                    }
                }
                if (!found) { stuck++; continue; }
            }

            path.add(next); own.add(pack(next));
            cur = next; dir = nextDir; stuck = 0;
        }
        return path;
    }

    private static int continentCentroidQ(boolean[][] c, int w, int h) {
        long sq = 0; int n = 0;
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++)
            if (c[q][r]) { sq += q; n++; }
        return n > 0 ? (int)(sq / n) : w / 2;
    }

    private static int continentCentroidR(boolean[][] c, int w, int h) {
        long sr = 0; int n = 0;
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++)
            if (c[q][r]) { sr += r; n++; }
        return n > 0 ? (int)(sr / n) : h / 2;
    }

    private static boolean tooCloseToOther(HexCoord c, Set<Long> others, int minDist) {
        if (others.isEmpty()) return false;
        for (int dq = -minDist; dq <= minDist; dq++)
            for (int dr = -minDist; dr <= minDist; dr++) {
                if (Math.abs(dq) + Math.abs(dr) + Math.abs(-dq-dr) > 2*minDist) continue;
                if (others.contains(pack(new HexCoord(c.q()+dq, c.r()+dr)))
                        && c.distanceTo(new HexCoord(c.q()+dq, c.r()+dr)) < minDist)
                    return true;
            }
        return false;
    }

    private static int bestDirToward(int q, int r, int tx, int ty, Random rng) {
        double best = -Double.MAX_VALUE; int bd = 0;
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            double dot = (n.q()-q)*(tx-q) + (n.r()-r)*(ty-r);
            if (dot > best) { best = dot; bd = d; }
        }
        if (rng.nextDouble() < 0.3) bd = (bd + (rng.nextBoolean() ? 1 : 5)) % 6;
        return bd;
    }

    static int direction(HexCoord a, HexCoord b) {
        for (int d = 0; d < 6; d++) if (a.neighbor(d).equals(b)) return d;
        return -1;
    }
    static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }
    static long pack(HexCoord c) { return ((long)c.q()<<32) | (c.r() & 0xFFFF_FFFFL); }
}
