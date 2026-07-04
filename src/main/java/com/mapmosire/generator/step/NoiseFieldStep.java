package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.generator.util.SimplexNoise;

/** Pre-generates a 3-level noise field for the entire map. */
public final class NoiseFieldStep {

    private NoiseFieldStep() {}

    public static NoiseField generate(SimplexNoise noise, GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        double[][] base  = new double[w][h];
        double[][] mid   = new double[w][h];
        double[][] coarse = new double[w][h];

        double scale = cfg.ridgeNoiseScale();
        int octaves = cfg.ridgeNoiseOctaves();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                double wx = q * scale, wy = r * scale;
                base[q][r]  = noise.fbm(wx, wy, 0.0, octaves, 2.0, 0.5);
                mid[q][r]   = noise.fbm(wx, wy, 1.0, octaves - 1, 2.5, 0.55);
                coarse[q][r] = noise.fbm(wx, wy, 2.0, 3, 3.0, 0.5);
            }
        }
        return new NoiseField(w, h, base, mid, coarse);
    }

    public record NoiseField(int width, int height,
                             double[][] base, double[][] mid, double[][] coarse) {
        public boolean inBounds(int q, int r) { return q >= 0 && q < width && r >= 0 && r < height; }
    }
}
