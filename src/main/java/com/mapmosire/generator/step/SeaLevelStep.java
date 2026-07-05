package com.mapmosire.generator.step;

/**
 * Computes ocean mask using a fixed sea-level threshold (0.0).
 * The height field is already zero-centred by construction
 * ({@code continental * (ridge + detail)}), so this naturally
 * splits land from ocean.
 */
public final class SeaLevelStep {

    private SeaLevelStep() {}

    public static SeaLevelResult compute(double[][] heightField) {
        int w = heightField.length, h = heightField[0].length;
        boolean[][] oceanMask = new boolean[w][h];
        int oceanCount = 0;

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (heightField[q][r] < 0.0) {
                    oceanMask[q][r] = true;
                    oceanCount++;
                }
            }
        }

        int total = w * h;
        return new SeaLevelResult(0.0, oceanMask, oceanCount, total - oceanCount);
    }

    public record SeaLevelResult(double seaLevel, boolean[][] oceanMask,
                                  int oceanCount, int landCount) {}
}
