package com.mapmosire.generator;

import java.util.Random;

/** Configuration for mask-driven continent generation. */
public record GenerationConfig(
    long seed,
    int width,
    int height,
    int numRidges,
    double ridgeLengthRatioMin,
    double ridgeLengthRatioMax,
    int narrowExpansionMin,
    int narrowExpansionMax,
    int wideExpansionMin,
    int wideExpansionMax,
    double plateauWideProb,
    int minRidgeSpacing,
    int hillPatchMinDiam,
    int hillPatchMaxDiam,
    double hillDensity
) {
    public static GenerationConfig forSize(long seed, int size) {
        int minDim = size;
        return new GenerationConfig(
            seed, size, size,
            3,                              // numRidges
            0.25, 0.45,                     // ridge length ratios
            6,  18,                          // narrow expansion
            35, 80,                          // wide expansion
            0.75,                            // plateau-wide probability
            14,                              // min ridge spacing
            6,  18,                          // hill patch diameter range
            0.0007                           // hill density (patches per land cell)
        );
    }

    public int ridgeMinLength() { return (int)(Math.min(width, height) * ridgeLengthRatioMin()); }
    public int ridgeMaxLength() { return (int)(Math.min(width, height) * ridgeLengthRatioMax()); }

    public int totalCells() { return width * height; }

    public Random rng() { return new Random(seed); }
}
