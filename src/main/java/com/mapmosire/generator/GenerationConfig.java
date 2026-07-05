package com.mapmosire.generator;

/** Configuration for continent generation. */
public record GenerationConfig(
    long seed,
    int width,
    int height,
    float continentalScale,
    int continentalOctaves,
    float ridgeScale,
    int ridgeOctaves,
    float detailScale,
    int detailOctaves,
    float riverThreshold,
    int windDirection,
    float moistureDecay
) {
    /** Sensible defaults for a 200×200 hex map. */
    public static GenerationConfig forSize(long seed, int size) {
        return new GenerationConfig(
            seed, size, size,
            0.008f,  3,     // continental: 1-2 landmasses
            0.03f,   4,     // ridge: mountain ranges
            0.12f,   3,     // detail: hills/valleys
            0.12f,           // riverThreshold (fraction of max flow)
            0,               // windDirection (E)
            0.015f           // moistureDecay
        );
    }

    public int totalCells() { return width * height; }
}
