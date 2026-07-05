package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Computes elevation from basin gradients within a pre-defined continent shape.
 * Land/ocean is determined by the continent mask, not by basin expansion.
 */
public final class ElevationFieldStep {

    private ElevationFieldStep() {}

    public record EField(double[] elevation, boolean[] coastMask, boolean[] plateauMask,
                          int[] terrainId) {}

    public static EField compute(List<List<HexCoord>> ridges,
                                  BasinStep.BasinResult basins,
                                  boolean[][] mountainMask,
                                  boolean[][] continentMask,
                                  GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        int total = w * h;
        double[] elev = new double[total];
        boolean[] plateau = new boolean[total];
        boolean[] coast = new boolean[total];
        int[] terrain = new int[total];

        BasinStep.Basin[] basinArr = basins.basins().toArray(new BasinStep.Basin[0]);
        boolean[] inEnclosed = ridges.size() >= 2 ? detectEnclosed(ridges, basins, w, h) : new boolean[total];

        double platMin = cfg.plateauDistMin();
        double platMax = cfg.plateauDistMax();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;

                if (!continentMask[q][r]) {
                    double ov = pseudoRandom((long)q * 92837111L ^ (long)r * 689287499L ^ cfg.seed());
                    elev[idx] = -0.15 - ov * 0.15; // ocean
                    terrain[idx] = TerrainResolveStep.OCEAN;
                    continue;
                }

                int bi = basins.basinId()[q][r];
                int dist = basins.nearestRidgeDist()[q][r];

                if (bi < 0 || dist == Integer.MAX_VALUE) {
                    elev[idx] = 0.15; // plain fallback
                    terrain[idx] = TerrainResolveStep.PLAIN;
                    continue;
                }

                BasinStep.Basin basin = basinArr[bi];
                double decay = basin.elevDecay();
                double gradLen = basin.expandDist();

                // Elevation decays from ridge to edge of gradient
                double rawElev = 1.0 - decay * (dist / Math.max(1.0, gradLen));

                // Plateau zone
                boolean isPlateau = false;
                if (basin.isPlateauSide() && dist >= platMin && dist <= platMax) {
                    isPlateau = true;
                    rawElev = Math.max(rawElev, 0.55);
                }
                if (inEnclosed[idx] && dist >= 3) {
                    isPlateau = true;
                    rawElev = Math.max(rawElev, 0.50);
                }
                plateau[idx] = isPlateau;

                // Mountain core
                if (mountainMask[q][r]) rawElev = Math.max(rawElev, 0.75);
                if (dist <= 1) rawElev = Math.max(rawElev, 0.90);

                // Coast: near continent edge
                if (isNearContinentEdge(q, r, continentMask, w, h))
                    rawElev = Math.min(rawElev, 0.12);

                elev[idx] = clamp(rawElev, 0.0, 1.0);

                // ---- terrain ----
                if (hasOceanNeighbor(q, r, continentMask, w, h))
                    coast[idx] = true;

                boolean onPath = onRidgePath(q, r, ridges);
                if (onPath)
                    terrain[idx] = TerrainResolveStep.HIGH_MOUNTAIN;
                else if (mountainMask[q][r])
                    terrain[idx] = TerrainResolveStep.MOUNTAIN;
                else if (coast[idx])
                    terrain[idx] = TerrainResolveStep.COAST;
                else if (plateau[idx])
                    terrain[idx] = TerrainResolveStep.PLATEAU;
                else
                    terrain[idx] = TerrainResolveStep.PLAIN;
            }
        }

        return new EField(elev, coast, plateau, terrain);
    }

    private static boolean isNearContinentEdge(int q, int r, boolean[][] cont, int w, int h) {
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && !cont[n.q()][n.r()])
                return true;
        }
        return false;
    }

    private static boolean hasOceanNeighbor(int q, int r, boolean[][] cont, int w, int h) {
        return isNearContinentEdge(q, r, cont, w, h);
    }

    private static boolean onRidgePath(int q, int r, List<List<HexCoord>> ridges) {
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path)
                if (c.q() == q && c.r() == r) return true;
        return false;
    }

    private static boolean[] detectEnclosed(List<List<HexCoord>> ridges,
                                              BasinStep.BasinResult basins, int w, int h) {
        boolean[] enc = new boolean[w * h];
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r, bi = basins.basinId()[q][r];
                if (bi < 0) continue;
                int d1 = basins.nearestRidgeDist()[q][r], d2 = Integer.MAX_VALUE;
                for (int ri = 0; ri < ridges.size(); ri++) {
                    if (ri == bi / 2) continue;
                    for (HexCoord rc : ridges.get(ri)) {
                        int dd = BasinStep.hexDist(q, r, rc.q(), rc.r());
                        if (dd < d2) d2 = dd;
                    }
                }
                if (d2 < Integer.MAX_VALUE && d1 > 8 && d2 < d1 * 1.4 && d1 < d2 * 1.4)
                    enc[idx] = true;
            }
        }
        return enc;
    }

    private static double pseudoRandom(long s) {
        s = s ^ (s >>> 33); s = s * 0xFF51AFD7ED558CCDL; s = s ^ (s >>> 33);
        return ((double)(s & 0x7FFFFFFF)) / 0x7FFFFFFF;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
