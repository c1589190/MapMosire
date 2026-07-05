package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.generator.util.SimplexNoise;

/**
 * Generates the height field by combining three noise layers.
 *
 * <pre>
 *   continental = fbm(q, r, z=0)      — large-scale landmass shapes
 *   ridge       = ridged(q, r, z=1)    — mountain-range structures
 *   detail      = fbm(q, r, z=2)       — local hills / valleys
 *
 *   height = continental * (ridge * 0.7 + detail * 0.15)
 * </pre>
 *
 * Ocean is height &lt; 0 (continental noise naturally centres around 0).
 */
public final class HeightFieldStep {

    private HeightFieldStep() {}

    public static HeightField generate(SimplexNoise noise, GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        double[][] continental = new double[w][h];
        double[][] ridge = new double[w][h];
        double[][] detail = new double[w][h];
        double[][] height = new double[w][h];

        double cScale = cfg.continentalScale();
        int cOct = cfg.continentalOctaves();
        double rScale = cfg.ridgeScale();
        int rOct = cfg.ridgeOctaves();
        double dScale = cfg.detailScale();
        int dOct = cfg.detailOctaves();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                double cx = q * cScale, cy = r * cScale;
                double rx = q * rScale, ry = r * rScale;
                double dx = q * dScale, dy = r * dScale;

                continental[q][r] = noise.fbm(cx, cy, 0.0, cOct, 2.0, 0.5);
                ridge[q][r] = noise.ridged(rx, ry, 1.0, rOct, 2.0, 0.5);
                detail[q][r] = noise.fbm(dx, dy, 2.0, dOct, 2.0, 0.5);

                height[q][r] = continental[q][r] * (ridge[q][r] * 0.7 + detail[q][r] * 0.15);
            }
        }

        return new HeightField(w, h, height, continental, ridge, detail);
    }

    public record HeightField(
        int width, int height,
        double[][] field,
        double[][] continental,
        double[][] ridge,
        double[][] detail
    ) {}
}
