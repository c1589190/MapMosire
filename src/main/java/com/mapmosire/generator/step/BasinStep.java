package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Partitions the map into watershed basins around each ridge.
 *
 * <p>Each ridge creates two basins (one per side).  Each basin has its own
 * expansion distance, elevation decay rate, and plateau flag.
 */
public final class BasinStep {

    private BasinStep() {}

    public record Basin(int ridgeIdx, int sideDir, int expandDist, double elevDecay,
                         boolean isPlateauSide, boolean isWideSide) {}

    public record BasinResult(List<Basin> basins, int[][] basinId, int[][] nearestRidgeDist) {}

    public static BasinResult partition(List<List<HexCoord>> ridges,
                                         GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();
        int numRidges = ridges.size();

        // Compute centroid for plateau-side determination
        double centQ = 0, centR = 0;
        int rc = 0;
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path) { centQ += c.q(); centR += c.r(); rc++; }
        if (rc > 0) { centQ /= rc; centR /= rc; }

        // Create basins
        List<Basin> basins = new ArrayList<>();
        int[][] basinId = new int[w][h];
        int[][] nearestRidgeDist = new int[w][h];
        for (int q = 0; q < w; q++) {
            Arrays.fill(basinId[q], -1);
            Arrays.fill(nearestRidgeDist[q], Integer.MAX_VALUE);
        }

        for (int ri = 0; ri < numRidges; ri++) {
            List<HexCoord> path = ridges.get(ri);

            // Determine plateau direction (toward centroid)
            double rq = 0, rr = 0;
            for (HexCoord c : path) { rq += c.q(); rr += c.r(); }
            rq /= path.size(); rr /= path.size();
            int plateauDir = dominantPerpToward(path, centQ, centR, rng);

            // Two sides
            int sideA = plateauDir;
            int sideB = (plateauDir + 3) % 6;

            boolean plateauIsWide = rng.nextDouble() < cfg.plateauWideProb();
            int wideD = cfg.wideExpansionMin() + rng.nextInt(cfg.wideExpansionMax() - cfg.wideExpansionMin() + 1);
            int narrowD = cfg.narrowExpansionMin() + rng.nextInt(cfg.narrowExpansionMax() - cfg.narrowExpansionMin() + 1);

            int expandA = plateauIsWide ? wideD : narrowD;
            int expandB = plateauIsWide ? narrowD : wideD;

            double decayA = cfg.elevDecayMin() + rng.nextDouble() * (cfg.elevDecayMax() - cfg.elevDecayMin());
            double decayB = cfg.elevDecayMin() + rng.nextDouble() * (cfg.elevDecayMax() - cfg.elevDecayMin());

            basins.add(new Basin(ri, sideA, expandA, decayA, true, plateauIsWide));
            basins.add(new Basin(ri, sideB, expandB, decayB, false, !plateauIsWide));
        }

        // Assign each cell to nearest ridge + side
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int bestRi = -1, bestDist = Integer.MAX_VALUE;
                HexCoord bestRC = null;

                for (int ri = 0; ri < numRidges; ri++) {
                    for (HexCoord rc2 : ridges.get(ri)) {
                        int d = hexDist(q, r, rc2.q(), rc2.r());
                        if (d < bestDist) { bestDist = d; bestRi = ri; bestRC = rc2; }
                    }
                }

                if (bestRi < 0) continue;
                nearestRidgeDist[q][r] = bestDist;

                // Which side?
                int dq = q - bestRC.q(), dr = r - bestRC.r();
                Basin bA = basins.get(bestRi * 2);
                Basin bB = basins.get(bestRi * 2 + 1);
                HexCoord vecA = new HexCoord(0, 0).neighbor(bA.sideDir());
                double dot = dq * vecA.q() + dr * vecA.r();
                basinId[q][r] = (dot >= 0) ? bestRi * 2 : bestRi * 2 + 1;
            }
        }

        return new BasinResult(basins, basinId, nearestRidgeDist);
    }

    static int dominantPerpToward(List<HexCoord> path, double tq, double tr, Random rng) {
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
                if (Math.abs(n.q()-tq)+Math.abs(n.r()-tr) < Math.abs(other.q()-tq)+Math.abs(other.r()-tr))
                    votes[perp]++;
            }
        }
        int best = 0, bv = 0;
        for (int d = 0; d < 6; d++) if (votes[d] > bv) { bv = votes[d]; best = d; }
        return bv > 0 ? best : (rng.nextInt(6) + 1) % 6;
    }

    static int hexDist(int q1, int r1, int q2, int r2) {
        int s1 = -q1 - r1, s2 = -q2 - r2;
        return (Math.abs(q1-q2) + Math.abs(r1-r2) + Math.abs(s1-s2)) / 2;
    }

    static long pack(HexCoord c) { return ((long)c.q()<<32) | (c.r() & 0xFFFF_FFFFL); }
}
