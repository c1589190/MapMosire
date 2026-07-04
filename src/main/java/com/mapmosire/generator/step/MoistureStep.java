package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Moisture propagation: from ocean, along wind direction.
 * Windward = wet, leeward (behind mountains) = dry.
 */
public final class MoistureStep {

    private MoistureStep() {}

    public static double[][] compute(double[][] heightField, boolean[][] oceanMask,
                                      int[][] coastDist, GenerationConfig cfg) {
        int w = heightField.length, h = heightField[0].length;
        double[][] moisture = new double[w][h];
        int windDir = cfg.windDirection();
        double decay = cfg.moistureDecay();

        // Initialize: ocean cells have moisture 1.0
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (oceanMask[q][r]) moisture[q][r] = 1.0;

        // Sweep in wind direction (multiple passes for propagation)
        for (int pass = 0; pass < 3; pass++) {
            for (int q = 0; q < w; q++) {
                qLoop: for (int r = 0; r < h; r++) {
                    if (oceanMask[q][r]) continue;

                    // Windward neighbor = opposite of wind direction
                    int upwind = (windDir + 3) % 6;
                    HexCoord src = new HexCoord(q, r).neighbor(upwind);
                    if (src.q() < 0 || src.q() >= w || src.r() < 0 || src.r() >= h) continue;

                    double srcMoisture = moisture[src.q()][src.r()];
                    if (srcMoisture <= 0) continue;

                    // Moisture decays with distance
                    double m = srcMoisture - decay * coastDist[q][r];

                    // Rain shadow: if this cell is significantly higher than windward, halve moisture
                    if (heightField[q][r] > heightField[src.q()][src.r()] + 0.15)
                        m *= 0.5;

                    // Also check lateral neighbors for moisture access
                    for (HexCoord lat : lateralNeighbors(new HexCoord(q, r), windDir, w, h)) {
                        if (!oceanMask[lat.q()][lat.r()] && moisture[lat.q()][lat.r()] > m)
                            m = moisture[lat.q()][lat.r()] - decay * coastDist[q][r];
                    }

                    if (m > moisture[q][r]) moisture[q][r] = Math.max(0, m);
                }
            }
        }

        return moisture;
    }

    private static List<HexCoord> lateralNeighbors(HexCoord c, int windDir, int w, int h) {
        int left = (windDir + 5) % 6, right = (windDir + 1) % 6;
        List<HexCoord> r = new ArrayList<>();
        for (int d : new int[]{left, right}) {
            HexCoord n = c.neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h) r.add(n);
        }
        return r;
    }
}
