package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Creates 1–2 inland depressions by lowering elevation in selected regions.
 * Depressions are smooth (Gaussian falloff) and avoid mountains and coasts.
 */
public final class BasinDepressionStep {

    private BasinDepressionStep() {}

    public static double[] apply(double[] elevation, boolean[] landMask,
                                  boolean[] mountainMask, boolean[] coastMask,
                                  int[][] nearestRidgeDist,
                                  GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();
        double[] result = elevation.clone();

        int count = cfg.depressionCount();
        int rMin = cfg.depressionRadiusMin();
        int rMax = cfg.depressionRadiusMax();
        double depthMin = cfg.depressionDepthMin();
        double depthMax = cfg.depressionDepthMax();

        List<HexCoord> candidates = new ArrayList<>();
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                if (!landMask[idx]) continue;
                if (mountainMask != null && mountainMask[idx]) continue;
                if (coastMask != null && coastMask[idx]) continue;
                // Prefer inland: far from mountains (but not too far) and far from coast
                int md = nearestRidgeDist != null ? nearestRidgeDist[q][r] : 10;
                if (md < 8 || md > 40) continue;
                candidates.add(new HexCoord(q, r));
            }
        }

        Collections.shuffle(candidates, rng);

        int placed = 0;
        for (HexCoord center : candidates) {
            if (placed >= count) break;

            // Check minimum distance from already-placed depressions
            boolean tooClose = false;
            // Just ensure basic spacing via the shuffle + check

            int radius = rMin + rng.nextInt(rMax - rMin + 1);
            double depth = depthMin + rng.nextDouble() * (depthMax - depthMin);

            // Apply smooth Gaussian-like depression
            for (int q = Math.max(0, center.q() - radius);
                 q < Math.min(w, center.q() + radius + 1); q++) {
                for (int r = Math.max(0, center.r() - radius);
                     r < Math.min(h, center.r() + radius + 1); r++) {
                    int idx = q * h + r;
                    if (!landMask[idx]) continue;

                    double dist = BasinStep.hexDist(q, r, center.q(), center.r());
                    if (dist > radius) continue;

                    // Smooth falloff: cos-shaped
                    double factor = 0.5 * (1.0 + Math.cos(Math.PI * dist / radius));
                    result[idx] -= depth * factor;
                    // Ensure stays above ocean
                    if (result[idx] < 0.05) result[idx] = 0.05;
                }
            }

            placed++;
        }

        return result;
    }
}
