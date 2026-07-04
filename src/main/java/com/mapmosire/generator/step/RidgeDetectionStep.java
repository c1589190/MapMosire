package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/** Detects mountain ridges and selects peak cells from noise. */
public final class RidgeDetectionStep {

    private RidgeDetectionStep() {}

    public static RidgeResult detect(NoiseFieldStep.NoiseField noise, GenerationConfig cfg) {
        int w = noise.width(), h = noise.height();
        boolean[][] ridgeMask = new boolean[w][h];

        // Ridging: invert and square to sharpen ridges
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                double v = 1.0 - Math.abs(noise.base()[q][r]);
                v = v * v;
                ridgeMask[q][r] = v > cfg.ridgeThreshold();
            }
        }

        // Extract connected ridge lines, pick peaks from each
        List<HexCoord> peaks = new ArrayList<>();
        boolean[][] visited = new boolean[w][h];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!ridgeMask[q][r] || visited[q][r]) continue;

                // BFS to find this ridge line's cells
                List<HexCoord> line = new ArrayList<>();
                Deque<HexCoord> queue = new ArrayDeque<>();
                queue.add(new HexCoord(q, r));
                visited[q][r] = true;

                while (!queue.isEmpty()) {
                    HexCoord c = queue.poll();
                    line.add(c);
                    for (HexCoord n : neighbors(c, w, h)) {
                        if (ridgeMask[n.q()][n.r()] && !visited[n.q()][n.r()]) {
                            visited[n.q()][n.r()] = true;
                            queue.add(n);
                        }
                    }
                }

                // Pick the highest-noise cell in this line as a peak
                if (line.size() >= 3) {
                    HexCoord best = line.get(0);
                    double bestVal = noise.base()[best.q()][best.r()];
                    for (HexCoord c : line) {
                        double val = noise.base()[c.q()][c.r()];
                        if (val > bestVal) { best = c; bestVal = val; }
                    }
                    peaks.add(best);
                }
            }
        }

        // Limit to numPeaks, picking highest-value peaks
        if (peaks.size() > cfg.numPeaks()) {
            peaks.sort((a, b) -> Double.compare(
                    noise.base()[b.q()][b.r()], noise.base()[a.q()][a.r()]));
            peaks = peaks.subList(0, cfg.numPeaks());
        }

        return new RidgeResult(ridgeMask, List.copyOf(peaks));
    }

    private static List<HexCoord> neighbors(HexCoord c, int w, int h) {
        List<HexCoord> result = new ArrayList<>(6);
        for (int d = 0; d < 6; d++) {
            HexCoord n = c.neighbor(d);
            if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h)
                result.add(n);
        }
        return result;
    }

    public record RidgeResult(boolean[][] ridgeMask, List<HexCoord> peaks) {}
}
