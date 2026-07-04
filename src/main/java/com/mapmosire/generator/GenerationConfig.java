package com.mapmosire.generator;

/** Configuration for continent generation. */
public record GenerationConfig(
    long seed,
    int width,
    int height,
    float seaRatio,
    int numPeaks,
    float ruggedness,
    float mountainWidth,
    float ridgeNoiseScale,
    int ridgeNoiseOctaves,
    float ridgeThreshold,
    float riverThreshold,
    int windDirection,
    float moistureDecay
) {
    public static final GenerationConfig DEFAULT = new GenerationConfig(
        42L, 2000, 2000,
        0.5f,       // seaRatio
        12,         // numPeaks
        0.8f,       // ruggedness
        15f,        // mountainWidth
        0.02f,      // ridgeNoiseScale
        4,          // ridgeNoiseOctaves
        0.45f,      // ridgeThreshold
        50f,        // riverThreshold
        0,          // windDirection (E)
        0.003f      // moistureDecay
    );

    public int totalCells() { return width * height; }
}
