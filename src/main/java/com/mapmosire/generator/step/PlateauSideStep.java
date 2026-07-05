package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Chooses the "inner" side for each ridge and diffuses a narrow plateau band.
 *
 * <p>Strategy: compute the centroid of all ridge cells, then for each ridge
 * pick the perpendicular direction that faces toward that centroid.  If only
 * one ridge exists or the direction is ambiguous, fall back to random choice.
 * Plateau diffusion is limited to 2–6 hexes.
 */
public final class PlateauSideStep {

    private PlateauSideStep() {}

    public static boolean[][] generate(List<List<HexCoord>> ridges, int w, int h,
                                        GenerationConfig cfg) {
        boolean[][] plateau = new boolean[w][h];
        if (ridges.isEmpty()) return plateau;

        // Compute centroid of all ridge cells
        double sumQ = 0, sumR = 0;
        int count = 0;
        for (List<HexCoord> path : ridges) {
            for (HexCoord c : path) { sumQ += c.q(); sumR += c.r(); count++; }
        }
        double centQ = sumQ / count, centR = sumR / count;

        Random rng = cfg.rng();
        int maxDist = 2 + rng.nextInt(5); // 2–6

        for (List<HexCoord> path : ridges) {
            // Determine which perpendicular side faces the centroid
            int plateauDir = pickPlateauDir(path, centQ, centR, rng);

            // Diffuse from ridge cells toward plateau side
            Set<Long> ridgeSet = new HashSet<>();
            for (HexCoord c : path) ridgeSet.add(pack(c));

            Deque<HexCoord> queue = new ArrayDeque<>();
            int[][] dist = new int[w][h];
            for (int q = 0; q < w; q++) Arrays.fill(dist[q], -1);

            for (HexCoord c : path) {
                HexCoord side = c.neighbor(plateauDir);
                if (inBounds(side, w, h) && !ridgeSet.contains(pack(side))) {
                    queue.add(side);
                    dist[side.q()][side.r()] = 1;
                }
                // Also try the opposite perpendicular (small foothill)
                int opposite = (plateauDir + 3) % 6;
                HexCoord opp = c.neighbor(opposite);
                if (inBounds(opp, w, h) && !ridgeSet.contains(pack(opp)) && rng.nextDouble() < 0.3) {
                    plateau[opp.q()][opp.r()] = true;
                }
            }

            while (!queue.isEmpty()) {
                HexCoord c = queue.poll();
                int d = dist[c.q()][c.r()];
                if (d > maxDist) continue;
                plateau[c.q()][c.r()] = true;
                for (int dir = 0; dir < 6; dir++) {
                    HexCoord n = c.neighbor(dir);
                    if (!inBounds(n, w, h) || dist[n.q()][n.r()] >= 0) continue;
                    if (ridgeSet.contains(pack(n))) continue;
                    dist[n.q()][n.r()] = d + 1;
                    queue.add(n);
                }
            }
        }

        return plateau;
    }

    /** Pick which perpendicular side of the ridge faces toward the centroid. */
    private static int pickPlateauDir(List<HexCoord> path, double centQ, double centR,
                                       Random rng) {
        // Sample several points along the ridge to determine dominant perpendicular
        int step = Math.max(1, path.size() / 6);
        int[] sideVotes = new int[6];

        for (int i = 0; i < path.size(); i += step) {
            HexCoord c = path.get(i);
            // For each of the 2 perpendiculars to the local ridge direction,
            // test which one points more toward the centroid
            int ridgeDir = (i + 1 < path.size())
                    ? RidgeLineStep.direction(path.get(i), path.get(i + 1))
                    : (i > 0 ? RidgeLineStep.direction(path.get(i - 1), path.get(i)) : rng.nextInt(6));

            if (ridgeDir < 0) continue;

            int perpA = (ridgeDir + 1) % 6; // one perpendicular
            int perpB = (ridgeDir + 5) % 6; // the other perpendicular

            HexCoord na = c.neighbor(perpA);
            HexCoord nb = c.neighbor(perpB);

            double distA = Math.abs(na.q() - centQ) + Math.abs(na.r() - centR);
            double distB = Math.abs(nb.q() - centQ) + Math.abs(nb.r() - centR);

            if (distA < distB) sideVotes[perpA]++;
            else sideVotes[perpB]++;
        }

        // Pick the direction with most votes
        int bestDir = -1;
        int bestVotes = 0;
        for (int d = 0; d < 6; d++) {
            if (sideVotes[d] > bestVotes) { bestVotes = sideVotes[d]; bestDir = d; }
        }

        if (bestDir < 0 || bestVotes == 0) {
            // Fallback: random perpendicular
            int base = rng.nextInt(6);
            return (base + (rng.nextBoolean() ? 1 : 5)) % 6;
        }

        return bestDir;
    }

    static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }

    static long pack(HexCoord c) { return ((long) c.q() << 32) | (c.r() & 0xFFFF_FFFFL); }
}
