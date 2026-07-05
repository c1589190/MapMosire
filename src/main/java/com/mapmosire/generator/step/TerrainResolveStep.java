package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Resolves terrain IDs and elevation from all masks.
 *
 * <p>Priority: ocean → coast → high_mountain → mountain → plateau → hill → plain.
 * Elevation ranges are type-specific with deterministic per-cell variation.
 */
public final class TerrainResolveStep {

    public static final int OCEAN         = 0;
    public static final int COAST         = 1;
    public static final int PLAIN         = 2;
    public static final int HILL          = 3;
    public static final int PLATEAU       = 4;
    public static final int MOUNTAIN      = 5;
    public static final int HIGH_MOUNTAIN = 6;

    private TerrainResolveStep() {}

    public record TerrainResult(int[] terrainId, double[] elevation, int[][] ridgeMask) {}

    public static TerrainResult resolve(boolean[][] oceanMask, boolean[][] coastMask,
                                         boolean[][] landMask, boolean[][] mountainMask,
                                         boolean[][] plateauMask, boolean[][] hillMask,
                                         List<List<HexCoord>> ridgePaths,
                                         GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        int n = w * h;
        int[] terrain = new int[n];
        double[] elevation = new double[n];
        int[][] ridgeMask = new int[w][h];

        // Build high-mountain mask from ridge centerlines (undilated core)
        boolean[][] highMountain = new boolean[w][h];
        for (List<HexCoord> path : ridgePaths) {
            for (HexCoord c : path) {
                highMountain[c.q()][c.r()] = true;
                ridgeMask[c.q()][c.r()] = 0x3F; // all 6 edges for ridge visualization
            }
        }

        // Mountain mask excluding high-mountain core
        boolean[][] mountainOnly = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mountainMask[q][r] && !highMountain[q][r])
                    mountainOnly[q][r] = true;

        Random rng = cfg.rng();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                double vary = vary(q, r, cfg.seed()); // -1..1 deterministic hash

                if (oceanMask[q][r]) {
                    terrain[idx] = OCEAN;
                    // -0.2 to 0.0
                    elevation[idx] = -0.2 + vary * 0.1 + 0.1;
                    elevation[idx] = clamp(elevation[idx], -0.2, 0.0);
                } else if (coastMask[q][r]) {
                    terrain[idx] = COAST;
                    elevation[idx] = 0.02 + (vary * 0.5 + 0.5) * 0.10;
                    elevation[idx] = clamp(elevation[idx], 0.02, 0.12);
                } else if (highMountain[q][r]) {
                    terrain[idx] = HIGH_MOUNTAIN;
                    elevation[idx] = 0.95 + (vary * 0.5 + 0.5) * 0.05;
                    elevation[idx] = clamp(elevation[idx], 0.95, 1.0);
                } else if (mountainOnly[q][r]) {
                    terrain[idx] = MOUNTAIN;
                    elevation[idx] = 0.75 + (vary * 0.5 + 0.5) * 0.20;
                    elevation[idx] = clamp(elevation[idx], 0.75, 0.95);
                } else if (plateauMask[q][r]) {
                    terrain[idx] = PLATEAU;
                    elevation[idx] = 0.55 + (vary * 0.5 + 0.5) * 0.20;
                    elevation[idx] = clamp(elevation[idx], 0.55, 0.75);
                } else if (hillMask[q][r]) {
                    terrain[idx] = HILL;
                    elevation[idx] = 0.35 + (vary * 0.5 + 0.5) * 0.20;
                    elevation[idx] = clamp(elevation[idx], 0.35, 0.55);
                } else if (landMask[q][r]) {
                    terrain[idx] = PLAIN;
                    elevation[idx] = 0.12 + (vary * 0.5 + 0.5) * 0.23;
                    elevation[idx] = clamp(elevation[idx], 0.12, 0.35);
                } else {
                    // Shouldn't happen, but fallback to ocean
                    terrain[idx] = OCEAN;
                    elevation[idx] = -0.1;
                }
            }
        }

        return new TerrainResult(terrain, elevation, ridgeMask);
    }

    private static double vary(int q, int r, long seed) {
        long h = ((long)q * 92837111L) ^ ((long)r * 689287499L) ^ (seed * 28374203L);
        h = h ^ (h >>> 33);
        h = h * 0xFF51AFD7ED558CCDL;
        h = h ^ (h >>> 33);
        return ((double)(h & 0x7FFFFFFF)) / 0x7FFFFFFF * 2.0 - 1.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
