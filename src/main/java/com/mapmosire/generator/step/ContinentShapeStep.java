package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Generates a single connected continent outline via angular-sector radii
 * perturbed by coarse noise.  Result is guaranteed to be one component.
 *
 * <p>Algorithm:
 * <ol>
 *   <li>Pick continent centroid (slightly offset from map center).</li>
 *   <li>Divide 360° into N sectors, each with a base radius.</li>
 *   <li>Perturb each radius with coarse noise (±20–40%).</li>
 *   <li>Smooth radii across sectors (moving average).</li>
 *   <li>For each cell, interpolate sector radius at its angle;
 *       cell is land if its distance to centroid ≤ interpolated radius.</li>
 *   <li>Apply 1-cell edge perturbation for natural coastline.</li>
 * </ol>
 */
public final class ContinentShapeStep {

    private static final int SECTORS = 20;

    private ContinentShapeStep() {}

    public static boolean[][] generate(GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();

        // Continent centroid: offset from map center by ±15%
        double cx = w * (0.35 + rng.nextDouble() * 0.30);
        double cy = h * (0.35 + rng.nextDouble() * 0.30);

        // Base radius: ~35-55% of map diagonal
        double diag = Math.sqrt(w * w + h * h);
        double baseR = diag * (0.36 + rng.nextDouble() * 0.18);

        // Generate sector radii with noise
        double[] radii = new double[SECTORS];
        for (int i = 0; i < SECTORS; i++) {
            double noise = coarseNoise1D(i, cfg.seed()) * 0.35;
            radii[i] = baseR * (1.0 + noise);
            // Clamp to map bounds
            radii[i] = Math.max(diag * 0.08, Math.min(diag * 0.60, radii[i]));
        }

        // Smooth radii (moving average, 2 passes)
        for (int pass = 0; pass < 2; pass++) {
            double[] smoothed = new double[SECTORS];
            for (int i = 0; i < SECTORS; i++) {
                double sum = 0;
                int count = 0;
                for (int j = -2; j <= 2; j++) {
                    int idx = (i + j + SECTORS) % SECTORS;
                    sum += radii[idx];
                    count++;
                }
                smoothed[i] = sum / count;
            }
            radii = smoothed;
        }

        // Build land mask
        boolean[][] land = new boolean[w][h];
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                // Convert hex axial to approximate Cartesian for angle/distance
                double x = 1.5 * q;
                double y = SQRT3 * (r + q * 0.5);
                double dx = x - cx * 1.5;
                double dy = y - cy * SQRT3;
                double dist = Math.sqrt(dx * dx + dy * dy);
                double angle = Math.atan2(dy, dx);
                if (angle < 0) angle += 2 * Math.PI;

                // Interpolate radius at this angle
                double sectorF = angle / (2 * Math.PI) * SECTORS;
                int si = (int) sectorF;
                double frac = sectorF - si;
                int s0 = si % SECTORS;
                int s1 = (si + 1) % SECTORS;
                double rAtAngle = radii[s0] * (1.0 - frac) + radii[s1] * frac;

                // Edge noise: ±8% perturbation
                double edgeNoise = coarseNoise2D(q, r, cfg.seed() + 1) * 0.08;
                double effectiveR = rAtAngle * (1.0 + edgeNoise);

                land[q][r] = dist <= effectiveR;
            }
        }

        // Edge perturbation: flip ~5% of coastal cells
        perturbEdges(land, w, h, rng);

        // Ensure single component (should already be, but safety check)
        land = keepLargestOnly(land, w, h);

        return land;
    }

    /** 1-cell edge perturbation for natural coastline. */
    private static void perturbEdges(boolean[][] land, int w, int h, Random rng) {
        boolean[][] flip = new boolean[w][h];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!land[q][r]) continue;
                // Only perturb cells near the edge
                if (!hasOceanNeighbor(q, r, land, w, h)) continue;
                long seed = ((long)q << 32) | (r & 0xFFFF_FFFFL);
                double roll = pseudoRandom(seed);
                if (roll < 0.08) flip[q][r] = true; // land → ocean
            }
        }
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (flip[q][r]) land[q][r] = false;

        // Small ocean → land flips for peninsulas
        flip = new boolean[w][h];
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (land[q][r]) continue;
                if (!hasLandNeighbor(q, r, land, w, h)) continue;
                long seed = ((long)q << 32) | (r & 0xFFFF_FFFFL);
                if (pseudoRandom(seed ^ 0xABCD) < 0.04) flip[q][r] = true;
            }
        }
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (flip[q][r]) land[q][r] = true;
    }

    private static boolean[][] keepLargestOnly(boolean[][] mask, int w, int h) {
        boolean[][] visited = new boolean[w][h];
        List<List<HexCoord>> comps = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mask[q][r] && !visited[q][r])
                    comps.add(flood(q, r, mask, visited, w, h));
        comps.sort((a, b) -> Integer.compare(b.size(), a.size()));
        boolean[][] result = new boolean[w][h];
        if (!comps.isEmpty())
            for (HexCoord c : comps.get(0)) result[c.q()][c.r()] = true;
        return result;
    }

    private static List<HexCoord> flood(int sq, int sr, boolean[][] m, boolean[][] v, int w, int h) {
        List<HexCoord> cells = new ArrayList<>();
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr));
        v[sq][sr] = true;
        while (!q.isEmpty()) {
            HexCoord c = q.poll(); cells.add(c);
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && m[n.q()][n.r()] && !v[n.q()][n.r()])
                { v[n.q()][n.r()] = true; q.add(n); }
            }
        }
        return cells;
    }

    private static boolean hasOceanNeighbor(int q, int r, boolean[][] land, int w, int h) {
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && !land[n.q()][n.r()]) return true;
        }
        return false;
    }

    private static boolean hasLandNeighbor(int q, int r, boolean[][] land, int w, int h) {
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h && land[n.q()][n.r()]) return true;
        }
        return false;
    }

    private static double coarseNoise1D(int i, long seed) {
        long h = ((long)i * 92837111L) ^ (seed * 28374203L);
        h = h ^ (h >>> 33);
        h = h * 0xFF51AFD7ED558CCDL;
        h = h ^ (h >>> 33);
        return ((double)(h & 0x7FFFFFFF)) / 0x7FFFFFFF * 2.0 - 1.0;
    }

    private static double coarseNoise2D(int q, int r, long seed) {
        int bx = q / 6, by = r / 6;
        long h = ((long)bx * 92837111L) ^ ((long)by * 689287499L) ^ (seed * 28374203L);
        h = h ^ (h >>> 33); h = h * 0xFF51AFD7ED558CCDL; h = h ^ (h >>> 33);
        double fx = (q % 6) / 6.0, fy = (r % 6) / 6.0;
        double v00 = hash01(h), v10 = hash01(h ^ 0x123), v01 = hash01(h ^ 0x456), v11 = hash01(h ^ 0x789);
        return lerp(lerp(v00, v10, fx), lerp(v01, v11, fx), fy) * 2.0 - 1.0;
    }

    private static double hash01(long h) {
        h = h ^ (h >>> 33); h = h * 0xFF51AFD7ED558CCDL; h = h ^ (h >>> 33);
        return ((double)(h & 0x7FFFFFFF)) / 0x7FFFFFFF;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    private static double pseudoRandom(long seed) {
        seed = seed ^ (seed >>> 33);
        seed = seed * 0xFF51AFD7ED558CCDL;
        seed = seed ^ (seed >>> 33);
        return ((double)(seed & 0x7FFFFFFF)) / 0x7FFFFFFF;
    }

    private static final double SQRT3 = Math.sqrt(3);
}
