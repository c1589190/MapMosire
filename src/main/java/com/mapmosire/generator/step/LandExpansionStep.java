package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Asymmetric land expansion: BFS from each ridge with direction-dependent distance limits.
 */
public final class LandExpansionStep {

    private LandExpansionStep() {}

    public static boolean[][] generate(List<List<HexCoord>> ridges,
                                        boolean[][] plateauMask,
                                        boolean[][] mountainMask,
                                        GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();
        boolean[][] land = new boolean[w][h];

        if (ridges.isEmpty()) return land;

        // For each ridge: compute "side A" direction (toward plateau/centroid)
        int numRidges = ridges.size();
        int[] sideADir = new int[numRidges];
        int[] expandA = new int[numRidges];
        int[] expandB = new int[numRidges];

        for (int ri = 0; ri < numRidges; ri++) {
            List<HexCoord> path = ridges.get(ri);
            int shortD = cfg.narrowExpansionMin()
                    + rng.nextInt(cfg.narrowExpansionMax() - cfg.narrowExpansionMin() + 1);
            int longD = cfg.wideExpansionMin()
                    + rng.nextInt(cfg.wideExpansionMax() - cfg.wideExpansionMin() + 1);

            double cq = 0, cr = 0;
            for (HexCoord c : path) { cq += c.q(); cr += c.r(); }
            cq /= path.size(); cr /= path.size();
            sideADir[ri] = dominantPerpToward(path, cq, cr, rng);

            if (rng.nextDouble() < cfg.plateauWideProb()) {
                expandA[ri] = longD; expandB[ri] = shortD;
            } else {
                expandA[ri] = shortD; expandB[ri] = longD;
            }
        }

        // BFS from each ridge with asymmetric distance limits
        for (int ri = 0; ri < numRidges; ri++) {
            List<HexCoord> path = ridges.get(ri);
            int[][] dist = new int[w][h];
            for (int q = 0; q < w; q++) Arrays.fill(dist[q], -1);
            Deque<HexCoord> queue = new ArrayDeque<>();
            Set<Long> ridgeSet = new HashSet<>();

            for (int pi = 0; pi < path.size(); pi++) {
                HexCoord c = path.get(pi);
                ridgeSet.add(pack(c));
                dist[c.q()][c.r()] = 0;
                queue.add(c);

                // Pre-expand to adjacent non-ridge cells
                for (int d = 0; d < 6; d++) {
                    HexCoord n = c.neighbor(d);
                    if (!inBounds(n, w, h) || ridgeSet.contains(pack(n))) continue;
                    if (dist[n.q()][n.r()] >= 0) continue;
                    dist[n.q()][n.r()] = 1;
                    queue.add(n);
                }
            }

            // Build path direction lookup for local perpendicular
            int[] pathDir = new int[path.size()];
            for (int pi = 0; pi < path.size(); pi++) {
                if (pi < path.size() - 1)
                    pathDir[pi] = RidgeLineStep.direction(path.get(pi), path.get(pi + 1));
                else if (pi > 0)
                    pathDir[pi] = RidgeLineStep.direction(path.get(pi - 1), path.get(pi));
                else
                    pathDir[pi] = 0;
            }

            // Find nearest path point for each cell (approximate: track during BFS)
            int[][] nearestPi = new int[w][h];
            for (int q = 0; q < w; q++) Arrays.fill(nearestPi[q], -1);
            for (int pi = 0; pi < path.size(); pi++) {
                HexCoord c = path.get(pi);
                nearestPi[c.q()][c.r()] = pi;
            }

            while (!queue.isEmpty()) {
                HexCoord c = queue.poll();
                int d = dist[c.q()][c.r()];
                int npi = nearestPi[c.q()][c.r()];

                // Determine expansion limit for this cell's side
                int limit = getLimit(c.q(), c.r(), ri, npi, path, pathDir,
                        sideADir[ri], expandA[ri], expandB[ri]);

                if (d > limit) continue;
                if (!mountainMask[c.q()][c.r()]) land[c.q()][c.r()] = true;

                for (int dir = 0; dir < 6; dir++) {
                    HexCoord n = c.neighbor(dir);
                    if (!inBounds(n, w, h) || dist[n.q()][n.r()] >= 0) continue;

                    dist[n.q()][n.r()] = d + 1;
                    // Propagate nearest path point
                    if (npi >= 0) nearestPi[n.q()][n.r()] = npi;
                    else nearestPi[n.q()][n.r()] = nearestPi[c.q()][c.r()];
                    queue.add(n);
                }
            }
        }

        // Always include mountain + plateau
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mountainMask[q][r] || plateauMask[q][r])
                    land[q][r] = true;

        return land;
    }

    /** Compute the distance limit for a cell based on which side of the ridge it's on. */
    private static int getLimit(int q, int r, int ri, int npi,
                                 List<HexCoord> path, int[] pathDir,
                                 int sideADir, int limitA, int limitB) {
        if (npi < 0 || npi >= path.size()) return Math.max(limitA, limitB);

        int ridgeDir = pathDir[npi];
        if (ridgeDir < 0) return Math.max(limitA, limitB);

        int localPerpA = (ridgeDir + 1) % 6;
        HexCoord nearestRC = path.get(npi);
        int dq = q - nearestRC.q(), dr = r - nearestRC.r();
        HexCoord perpVec = new HexCoord(0, 0).neighbor(localPerpA);

        // Dot product in axial coords (approximate side check)
        double dot = dq * perpVec.q() + dr * perpVec.r();

        // localPerpA matches sideADir? Check angular distance
        boolean perpAIsSideA = hexDirDist(localPerpA, sideADir) <= hexDirDist((localPerpA + 3) % 6, sideADir);

        int limit;
        if (perpAIsSideA)
            limit = (dot >= -0.5) ? limitA : limitB;
        else
            limit = (dot >= -0.5) ? limitB : limitA;

        return limit;
    }

    private static int dominantPerpToward(List<HexCoord> path, double tq, double tr, Random rng) {
        int step = Math.max(1, path.size() / 6);
        int[] votes = new int[6];
        for (int i = 0; i < path.size(); i += step) {
            HexCoord c = path.get(i);
            int ridgeDir = (i + 1 < path.size())
                    ? RidgeLineStep.direction(path.get(i), path.get(i + 1)) : -1;
            if (ridgeDir < 0) continue;
            for (int perp : new int[]{(ridgeDir + 1) % 6, (ridgeDir + 5) % 6}) {
                HexCoord n = c.neighbor(perp);
                HexCoord other = c.neighbor((perp + 3) % 6);
                double dn = Math.abs(n.q() - tq) + Math.abs(n.r() - tr);
                double dnO = Math.abs(other.q() - tq) + Math.abs(other.r() - tr);
                if (dn < dnO) votes[perp]++;
            }
        }
        int best = 0, bv = 0;
        for (int d = 0; d < 6; d++) if (votes[d] > bv) { bv = votes[d]; best = d; }
        return bv > 0 ? best : (rng.nextInt(6) + 1) % 6;
    }

    static int hexDirDist(int a, int b) { int d = Math.abs(a - b); return Math.min(d, 6 - d); }

    static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }

    static long pack(HexCoord c) { return ((long) c.q() << 32) | (c.r() & 0xFFFF_FFFFL); }
}
