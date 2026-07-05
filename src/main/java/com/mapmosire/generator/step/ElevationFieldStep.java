package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Computes elevation and land mask from basin partitions.
 *
 * <p>Elevation decays from ridge outward with basin-specific rates.
 * Coastline is perturbed by coarse noise on expansion limits.
 * Plateau zones (enclosed ridge regions) get elevated base height.
 */
public final class ElevationFieldStep {

    private ElevationFieldStep() {}

    public record EField(double[] elevation, boolean[] landMask, boolean[] oceanMask,
                          boolean[] coastMask, boolean[] plateauMask,
                          int[] terrainId) {}

    public static EField compute(List<List<HexCoord>> ridges,
                                  BasinStep.BasinResult basins,
                                  boolean[][] mountainMask,
                                  GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        int total = w * h;
        Random rng = cfg.rng();
        double[] elev = new double[total];
        boolean[] land = new boolean[total];
        boolean[] plateau = new boolean[total];

        BasinStep.Basin[] basinArr = basins.basins().toArray(new BasinStep.Basin[0]);

        // --- Plateaus: detect enclosed regions between ridges ---
        boolean[] inEnclosed = new boolean[total];
        if (ridges.size() >= 2) {
            inEnclosed = detectEnclosed(ridges, basins, w, h);
        }

        // --- Compute elevation and land mask ---
        double plateauDistMin = cfg.plateauDistMin();
        double plateauDistMax = cfg.plateauDistMax();
        double noiseAmp = cfg.coastalNoiseAmp();

        // Build noise field for coastal perturbation
        double[][] coastNoise = new double[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                coastNoise[q][r] = coarseNoise(q, r, cfg.seed());

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                int bi = basins.basinId()[q][r];
                int dist = basins.nearestRidgeDist()[q][r];

                if (bi < 0 || dist == Integer.MAX_VALUE) {
                    elev[idx] = -0.5;
                    continue;
                }

                BasinStep.Basin basin = basinArr[bi];

                // Coastal noise perturbation on expansion limit
                int noiseOffset = (int)(coastNoise[q][r] * noiseAmp * basin.expandDist());
                int effectiveLimit = basin.expandDist() + noiseOffset;
                if (effectiveLimit < 2) effectiveLimit = 2;

                boolean isLand = dist <= effectiveLimit;
                land[idx] = isLand;

                if (!isLand) {
                    // Ocean: deeper further from land
                    int oceanDist = dist - effectiveLimit;
                    elev[idx] = -0.05 - Math.min(0.35, oceanDist * 0.03);
                    continue;
                }

                // Land elevation: decay from ridge
                double maxElev = 1.0;
                double decay = basin.elevDecay();
                // Elevation = max - decay * dist, clamped
                double rawElev = maxElev - decay * (dist / (double) effectiveLimit);

                // Plateau uplift
                boolean isPlateau = false;
                if (basin.isPlateauSide() && dist >= plateauDistMin && dist <= plateauDistMax) {
                    isPlateau = true;
                    rawElev = Math.max(rawElev, 0.55); // ensure plateau range
                }
                if (inEnclosed[idx] && dist >= 3) {
                    isPlateau = true;
                    rawElev = Math.max(rawElev, 0.50);
                }
                plateau[idx] = isPlateau;

                // Mountain core
                if (mountainMask[q][r]) {
                    rawElev = Math.max(rawElev, 0.75);
                }
                // High mountain (ridge centerline)
                if (dist <= 1) {
                    rawElev = Math.max(rawElev, 0.90);
                }

                // Coast: low elevation near land/sea boundary
                if (dist >= effectiveLimit - 2) {
                    rawElev = Math.min(rawElev, 0.12);
                }

                elev[idx] = clamp(rawElev, 0.0, 1.0);
            }
        }

        // --- Build derived masks from elevation ---
        boolean[] oceanMask = new boolean[total];
        boolean[] coastMask = new boolean[total];
        int[] terrain = new int[total];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                double e = elev[idx];

                if (!land[idx]) {
                    oceanMask[idx] = true;
                    terrain[idx] = TerrainResolveStep.OCEAN;
                    continue;
                }

                // Coast: land cell with ocean neighbor
                boolean isCoast = false;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && !land[n.q() * h + n.r()]) {
                        isCoast = true;
                        break;
                    }
                }
                coastMask[idx] = isCoast;

                // Terrain: high_mountain = ridge path cell, mountain = dilated mask cell
                boolean onPath = false;
                for (List<HexCoord> path : ridges) {
                    for (HexCoord pc : path) {
                        if (pc.q() == q && pc.r() == r) { onPath = true; break; }
                    }
                    if (onPath) break;
                }
                if (onPath)
                    terrain[idx] = TerrainResolveStep.HIGH_MOUNTAIN;
                else if (mountainMask[q][r])
                    terrain[idx] = TerrainResolveStep.MOUNTAIN;
                else if (isCoast)
                    terrain[idx] = TerrainResolveStep.COAST;
                else if (plateau[idx])
                    terrain[idx] = TerrainResolveStep.PLATEAU;
                else
                    terrain[idx] = TerrainResolveStep.PLAIN; // hills overlaid later
            }
        }

        return new EField(elev, land, oceanMask, coastMask, plateau, terrain);
    }

    /** Detect regions enclosed by multiple ridges. */
    private static boolean[] detectEnclosed(List<List<HexCoord>> ridges,
                                              BasinStep.BasinResult basins,
                                              int w, int h) {
        boolean[] enclosed = new boolean[w * h];

        // Enclosed = cell whose nearest ridges from different ridge chains
        // are all roughly equidistant (suggests it's in the middle)
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                int bi = basins.basinId()[q][r];
                if (bi < 0) continue;

                // Check if this cell is roughly between two ridges
                int d1 = basins.nearestRidgeDist()[q][r];
                // Find second-nearest ridge distance
                int d2 = Integer.MAX_VALUE;
                for (int ri = 0; ri < ridges.size(); ri++) {
                    if (ri == bi / 2) continue;
                    for (HexCoord rc : ridges.get(ri)) {
                        int dd = BasinStep.hexDist(q, r, rc.q(), rc.r());
                        if (dd < d2) d2 = dd;
                    }
                }

                // If two ridges are within 1.5x of each other's distance, cell is "between" them
                if (d2 < Integer.MAX_VALUE && d1 > 8 && d2 < d1 * 1.4 && d1 < d2 * 1.4) {
                    enclosed[idx] = true;
                }
            }
        }

        return enclosed;
    }

    /** Coarse deterministic noise for coastal perturbation. */
    static double coarseNoise(int q, int r, long seed) {
        // Simple 2D value noise at coarse scale
        int bx = q / 8, by = r / 8;
        long h = ((long)bx * 92837111L) ^ ((long)by * 689287499L) ^ (seed * 28374203L);
        h = h ^ (h >>> 33);
        h = h * 0xFF51AFD7ED558CCDL;
        h = h ^ (h >>> 33);
        // Linear interpolation between grid points
        double fx = (q % 8) / 8.0, fy = (r % 8) / 8.0;
        double v00 = hashToDouble(h);
        double v10 = hashToDouble(h ^ 0x1234567L);
        double v01 = hashToDouble(h ^ 0x89ABCDEL);
        double v11 = hashToDouble(h ^ 0xFEDCBA9L);
        double v0 = v00 + (v10 - v00) * fx;
        double v1 = v01 + (v11 - v01) * fx;
        return (v0 + (v1 - v0) * fy) * 2.0 - 1.0; // -1..1
    }

    private static double hashToDouble(long h) {
        h = h ^ (h >>> 33);
        h = h * 0xFF51AFD7ED558CCDL;
        h = h ^ (h >>> 33);
        return ((double)(h & 0x7FFFFFFF)) / 0x7FFFFFFF;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
