package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import java.util.Arrays;

/** Computes sea level from the height field based on target ocean ratio. */
public final class SeaLevelStep {

    private SeaLevelStep() {}

    public static SeaLevelResult compute(double[][] heightField, GenerationConfig cfg) {
        int w = heightField.length, h = heightField[0].length;
        int total = w * h;
        double[] sorted = new double[total];
        int idx = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                sorted[idx++] = heightField[q][r];
        Arrays.sort(sorted);

        int oceanIdx = (int) (cfg.seaRatio() * total);
        if (oceanIdx >= total) oceanIdx = total - 1;
        double seaLevel = sorted[oceanIdx];

        boolean[][] oceanMask = new boolean[w][h];
        int oceanCount = 0;
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (heightField[q][r] < seaLevel) {
                    oceanMask[q][r] = true;
                    oceanCount++;
                }
            }
        }
        return new SeaLevelResult(seaLevel, oceanMask, oceanCount, total - oceanCount);
    }

    public record SeaLevelResult(double seaLevel, boolean[][] oceanMask,
                                  int oceanCount, int landCount) {}
}
