package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Generates 2–5 continuous mountain ridge lines via inertial hex random walk.
 *
 * <p>Walk probabilities: 70% keep direction, 12% left, 12% right, 6% large turn.
 * Ridges are 1–2 hex wide and must stay in bounds with minimum mutual spacing.
 */
public final class RidgeLineStep {

    private RidgeLineStep() {}

    /** Result: list of ridge paths (each path is an ordered list of hex cells). */
    public static List<List<HexCoord>> generate(GenerationConfig cfg) {
        Random rng = cfg.rng();
        int w = cfg.width(), h = cfg.height();
        int numRidges = cfg.numRidges();
        int minLen = cfg.ridgeMinLength();
        int maxLen = cfg.ridgeMaxLength();
        int spacing = cfg.minRidgeSpacing();

        // --- Pick starting positions spread across the map interior ---
        List<HexCoord> starts = pickStarts(w, h, numRidges, spacing, rng);

        List<List<HexCoord>> allRidges = new ArrayList<>();
        Set<Long> allRidgeCells = new HashSet<>(); // for collision detection
        Set<Long> allRidgeCellsWide = new HashSet<>(); // dilated ridge cells

        for (int ri = 0; ri < starts.size(); ri++) {
            HexCoord start = starts.get(ri);
            int targetLen = minLen + rng.nextInt(maxLen - minLen + 1);

            List<HexCoord> path = walkRidge(start, targetLen, w, h, spacing,
                    allRidgeCellsWide, rng);
            if (path.size() < Math.max(15, minLen / 2)) continue; // too short, discard

            allRidges.add(path);
            for (HexCoord c : path) allRidgeCells.add(pack(c));

            // Dilate ridge to 1–2 hex width (perpendicular to local direction)
            for (int i = 0; i < path.size(); i++) {
                allRidgeCellsWide.add(pack(path.get(i)));
                if (rng.nextDouble() < 0.35 && i > 0) {
                    // Add a cell perpendicular to the step direction
                    int stepDir = direction(path.get(i - 1), path.get(i));
                    int perp = (stepDir + (rng.nextBoolean() ? 1 : 5)) % 6;
                    HexCoord side = path.get(i).neighbor(perp);
                    if (inBounds(side, w, h)) {
                        allRidgeCellsWide.add(pack(side));
                        allRidgeCells.add(pack(side));
                    }
                }
            }
        }

        return allRidges;
    }

    /** Build the ridge mask from all ridge paths (including width dilation). */
    public static boolean[][] buildMask(List<List<HexCoord>> ridges, int w, int h) {
        boolean[][] mask = new boolean[w][h];
        for (List<HexCoord> path : ridges) {
            for (HexCoord c : path) mask[c.q()][c.r()] = true;
            // Add perpendicular dilations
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

    // ---- internals ----

    private static List<HexCoord> pickStarts(int w, int h, int n, int spacing, Random rng) {
        List<HexCoord> starts = new ArrayList<>();
        int margin = Math.max(10, Math.min(w, h) / 8);
        int attempts = 0;
        while (starts.size() < n && attempts < 200) {
            attempts++;
            int q = margin + rng.nextInt(w - 2 * margin);
            int r = margin + rng.nextInt(h - 2 * margin);
            HexCoord c = new HexCoord(q, r);
            boolean tooClose = false;
            for (HexCoord s : starts) {
                if (c.distanceTo(s) < spacing) { tooClose = true; break; }
            }
            if (!tooClose) starts.add(c);
        }
        return starts;
    }

    /** Inertial hex random walk producing a ridge path. */
    private static List<HexCoord> walkRidge(HexCoord start, int targetLen,
                                             int w, int h, int minSpacing,
                                             Set<Long> otherRidges, Random rng) {
        List<HexCoord> path = new ArrayList<>();
        Set<Long> ownCells = new HashSet<>();
        path.add(start);
        ownCells.add(pack(start));

        // Pick initial direction toward map center
        int cx = w / 2, cy = h / 2;
        int dir = bestDirToward(start.q(), start.r(), cx, cy, rng);

        HexCoord cur = start;
        int stuck = 0;

        while (path.size() < targetLen && stuck < 30) {
            // Choose next direction with inertia
            double roll = rng.nextDouble();
            int nextDir;
            if (roll < 0.70)       nextDir = dir;
            else if (roll < 0.82)  nextDir = (dir + 5) % 6; // left
            else if (roll < 0.94)  nextDir = (dir + 1) % 6; // right
            else                   nextDir = (dir + 2 + rng.nextInt(3)) % 6; // big turn

            HexCoord next = cur.neighbor(nextDir);

            // Validity checks
            if (!inBounds(next, w, h)) { stuck++; continue; }
            if (ownCells.contains(pack(next))) { stuck++; continue; }
            if (tooCloseToOther(next, otherRidges, minSpacing)) {
                // Try steering away
                boolean found = false;
                for (int attempt = 0; attempt < 6; attempt++) {
                    int altDir = (nextDir + attempt) % 6;
                    HexCoord alt = cur.neighbor(altDir);
                    if (inBounds(alt, w, h) && !ownCells.contains(pack(alt))
                            && !tooCloseToOther(alt, otherRidges, minSpacing / 2)) {
                        next = alt;
                        nextDir = altDir;
                        found = true;
                        break;
                    }
                }
                if (!found) { stuck++; continue; }
            }

            // Accept step
            path.add(next);
            ownCells.add(pack(next));
            cur = next;
            dir = nextDir;
            stuck = 0;
        }

        return path;
    }

    private static boolean tooCloseToOther(HexCoord c, Set<Long> others, int minDist) {
        if (others.isEmpty()) return false;
        // Check a bounding box for efficiency
        for (int dq = -minDist; dq <= minDist; dq++) {
            for (int dr = -minDist; dr <= minDist; dr++) {
                if (Math.abs(dq) + Math.abs(dr) + Math.abs(-dq - dr) > 2 * minDist) continue;
                HexCoord check = new HexCoord(c.q() + dq, c.r() + dr);
                if (others.contains(pack(check))) {
                    if (c.distanceTo(check) < minDist) return true;
                }
            }
        }
        return false;
    }

    private static int bestDirToward(int q, int r, int tx, int ty, Random rng) {
        double bestDot = -Double.MAX_VALUE;
        int bestDir = 0;
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            double dot = (n.q() - q) * (tx - q) + (n.r() - r) * (ty - r);
            if (dot > bestDot) { bestDot = dot; bestDir = d; }
        }
        // Add slight randomness
        if (rng.nextDouble() < 0.3) bestDir = (bestDir + (rng.nextBoolean() ? 1 : 5)) % 6;
        return bestDir;
    }

    /** Determine the hex direction from a to b (must be adjacent). */
    static int direction(HexCoord a, HexCoord b) {
        for (int d = 0; d < 6; d++)
            if (a.neighbor(d).equals(b)) return d;
        return -1;
    }

    static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }

    static long pack(HexCoord c) { return ((long) c.q() << 32) | (c.r() & 0xFFFF_FFFFL); }
}
