package com.mapmosire.generator;

import java.util.Random;

public record GenerationConfig(
    long seed, int width, int height,
    int numRidges,
    double ridgeLengthRatioMin, double ridgeLengthRatioMax,
    int narrowExpansionMin, int narrowExpansionMax,
    int wideExpansionMin, int wideExpansionMax,
    double plateauWideProb,
    int minRidgeSpacing,
    // --- plateau ---
    int plateauDistMin, int plateauDistMax,
    // --- hills ---
    int hillZoneMin, int hillZoneMax,
    int hillPatchMinDiam, int hillPatchMaxDiam,
    double hillDensity,
    // --- coast fractal ---
    double coastalNoiseAmp,
    // --- inland depression ---
    int depressionCount,
    int depressionRadiusMin, int depressionRadiusMax,
    double depressionDepthMin, double depressionDepthMax,
    // --- elevation decay ---
    double elevDecayMin, double elevDecayMax
) {
    public static GenerationConfig forSize(long seed, int size) {
        int minDim = size;
        return new GenerationConfig(
            seed, size, size,
            3, 0.25, 0.45,                    // ridges
            6, 18, 35, 80, 0.75, 14,           // expansion
            8, 15,                              // plateau dist (narrower)
            3, 25, 6, 18, 0.0012,               // hills
            0.35,                               // coastal noise
            2, 12, 35, 0.08, 0.18,              // depressions
            0.50, 0.85                          // elevation decay
        );
    }

    public int ridgeMinLength() { return (int)(Math.min(width, height) * ridgeLengthRatioMin()); }
    public int ridgeMaxLength() { return (int)(Math.min(width, height) * ridgeLengthRatioMax()); }
    public int totalCells() { return width * height; }
    public Random rng() { return new Random(seed); }
}
