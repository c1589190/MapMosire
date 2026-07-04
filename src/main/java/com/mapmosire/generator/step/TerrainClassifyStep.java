package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;

/** Classifies each cell into a terrain type based on height, slope, moisture, distance. */
public final class TerrainClassifyStep {

    private TerrainClassifyStep() {}

    public static final int OCEAN=0, SHALLOW_SEA=1, COAST=2, PLAIN=3, GRASSLAND=4,
            FOREST=5, HILL=6, MOUNTAIN=7, HIGH_MOUNTAIN=8, PLATEAU=9,
            DESERT=10, BARREN=11, SWAMP=12, LAKE=13, RIVER_VALLEY=14, ICE=15;

    public static int[] classify(double[][] heightField, boolean[][] oceanMask,
                                  int[][] flowAcc, int[][] coastDist,
                                  double[][] moisture, double seaLevel,
                                  boolean[][] lakeMask, double riverThreshold) {
        int w = heightField.length, h = heightField[0].length;
        int[] terrain = new int[w * h];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;

                if (lakeMask[q][r])               { terrain[idx] = LAKE; continue; }
                if (oceanMask[q][r] && coastDist[q][r]==0) { terrain[idx]=OCEAN; continue; }
                if (oceanMask[q][r] && coastDist[q][r]==1) { terrain[idx]=SHALLOW_SEA; continue; }

                // Land cell
                double hVal = heightField[q][r] - seaLevel;
                double slope = slope(q, r, heightField, w, h);
                double moist = moisture[q][r];
                int cDist = coastDist[q][r];
                int flow = flowAcc[q][r];

                if (cDist == 1)                              { terrain[idx] = COAST; }
                else if (flow > riverThreshold*3 && cDist<=3) { terrain[idx] = SWAMP; }
                else if (flow > riverThreshold)               { terrain[idx] = RIVER_VALLEY; }
                else if (hVal > 0.6 && slope > 0.25)          { terrain[idx] = HIGH_MOUNTAIN; }
                else if (hVal > 0.4 && slope > 0.12)          { terrain[idx] = MOUNTAIN; }
                else if (hVal > 0.4 && slope <= 0.12)         { terrain[idx] = PLATEAU; }
                else if (hVal > 0.15 && slope > 0.06)         { terrain[idx] = HILL; }
                else if (moist < 0.12 && cDist > 6)           { terrain[idx] = DESERT; }
                else if (moist < 0.25 && cDist > 8)           { terrain[idx] = BARREN; }
                else if (moist > 0.5 && cDist > 3)            { terrain[idx] = FOREST; }
                else if (moist > 0.35 && cDist > 1)           { terrain[idx] = GRASSLAND; }
                else                                          { terrain[idx] = PLAIN; }
            }
        }
        return terrain;
    }

    private static double slope(int q, int r, double[][] hf, int w, int h) {
        double maxDiff = 0;
        double hv = hf[q][r];
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q()<0||n.q()>=w||n.r()<0||n.r()>=h) continue;
            double diff = Math.abs(hv - hf[n.q()][n.r()]);
            if (diff > maxDiff) maxDiff = diff;
        }
        return maxDiff;
    }
}
