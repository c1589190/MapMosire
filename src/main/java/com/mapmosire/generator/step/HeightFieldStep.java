package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Multi-source distance decay height field.
 * Each mountain ridge line produces its own decay field, then all are merged via max().
 */
public final class HeightFieldStep {

    private HeightFieldStep() {}

    public static double[][] generate(RidgeDetectionStep.RidgeResult ridges,
                                       NoiseFieldStep.NoiseField noise,
                                       GenerationConfig cfg) {
        int w = noise.width(), h = noise.height();
        double[][] height = new double[w][h];

        // Start each ridge line as a separate decay field
        double maxDist = cfg.mountainWidth();
        double rugged = cfg.ruggedness();

        for (HexCoord peak : ridges.peaks()) {
            double[][] field = singlePeakDecay(peak, ridges.ridgeMask(), w, h, maxDist, rugged,
                    noise);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++)
                    height[q][r] = Math.max(height[q][r], field[q][r]);
        }

        // Add subtle noise detail
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                height[q][r] += noise.mid()[q][r] * 0.08;

        return height;
    }

    private static double[][] singlePeakDecay(HexCoord peak, boolean[][] ridgeMask,
                                               int w, int h, double maxDist, double rugged,
                                               NoiseFieldStep.NoiseField noise) {
        double[][] field = new double[w][h];
        Deque<HexCoord> queue = new ArrayDeque<>();
        double[][] dist = new double[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(dist[q], Double.MAX_VALUE);

        // Seed: BFS from ridge cells, starting from the peak
        queue.add(peak);
        dist[peak.q()][peak.r()] = 0;
        double peakHeight = 1.0 + noise.base()[peak.q()][peak.r()] * 0.3;

        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            double d = dist[c.q()][c.r()];
            if (d > maxDist) continue;

            double hVal = peakHeight / (1.0 + rugged * d);
            hVal += noise.mid()[c.q()][c.r()] * 0.05 * (1.0 - d / maxDist);
            field[c.q()][c.r()] = Math.max(field[c.q()][c.r()], hVal);

            for (int dir = 0; dir < 6; dir++) {
                HexCoord n = c.neighbor(dir);
                if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                double nd = d + 1;
                if (nd < dist[n.q()][n.r()]) {
                    dist[n.q()][n.r()] = nd;
                    queue.add(n);
                }
            }
        }
        return field;
    }
}
