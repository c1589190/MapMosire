package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Percentile-based terrain classification.
 *
 * <p>Terrain IDs (0–12 core, 13–31 reserved):
 * <pre>
 *   0  DEEP_OCEAN    深海
 *   1  SHALLOW_SEA   浅海
 *   2  COAST         海岸
 *   3  PLAIN         平原
 *   4  GRASSLAND     草原
 *   5  FOREST        森林
 *   6  HILL          丘陵
 *   7  MOUNTAIN      山脉
 *   8  HIGH_MOUNTAIN 高山
 *   9  DESERT        沙漠
 *  10  SWAMP         沼泽
 *  11  LAKE          湖泊
 *  12  RIVER_VALLEY  河谷
 * </pre>
 */
public final class TerrainClassifyStep {

    public static final int DEEP_OCEAN    = 0;
    public static final int SHALLOW_SEA   = 1;
    public static final int COAST         = 2;
    public static final int PLAIN         = 3;
    public static final int GRASSLAND     = 4;
    public static final int FOREST        = 5;
    public static final int HILL          = 6;
    public static final int MOUNTAIN      = 7;
    public static final int HIGH_MOUNTAIN = 8;
    public static final int DESERT        = 9;
    public static final int SWAMP         = 10;
    public static final int LAKE          = 11;
    public static final int RIVER_VALLEY  = 12;
    public static final int MAX_ID        = 31;

    private TerrainClassifyStep() {}

    public static int[] classify(double[][] heightField, boolean[][] oceanMask,
                                  int[][] flowAcc, int[][] coastDist,
                                  double[][] moisture, int[][] strahler,
                                  boolean[][] lakeMask, boolean[][] estuary,
                                  double riverThreshold) {
        int w = heightField.length, h = heightField[0].length;
        int[] terrain = new int[w * h];

        // Ocean distance from land (BFS from coast into ocean)
        int[][] oceanDist = new int[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(oceanDist[q], -1);
        Deque<HexCoord> oq = new ArrayDeque<>();
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!oceanMask[q][r]) continue;
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                            && !oceanMask[n.q()][n.r()]) {
                        oceanDist[q][r] = 0;
                        oq.add(new HexCoord(q, r));
                        break;
                    }
                }
            }
        }
        while (!oq.isEmpty()) {
            HexCoord c = oq.poll();
            int nd = oceanDist[c.q()][c.r()] + 1;
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                        && oceanMask[n.q()][n.r()] && oceanDist[n.q()][n.r()] < 0) {
                    oceanDist[n.q()][n.r()] = nd;
                    oq.add(n);
                }
            }
        }
        int maxOceanDist = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (oceanDist[q][r] > maxOceanDist) maxOceanDist = oceanDist[q][r];
        int shallowLimit = Math.max(2, maxOceanDist / 3);

        // --- Collect land-cell statistics ---
        int landCount = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (!oceanMask[q][r]) landCount++;

        double[] landHeights = new double[landCount];
        double[] landSlopes = new double[landCount];
        double[] landMoisture = new double[landCount];
        int li = 0;
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) continue;
                landHeights[li] = heightField[q][r];
                landSlopes[li] = slope(q, r, heightField, w, h);
                landMoisture[li] = moisture[q][r];
                li++;
            }
        }

        Arrays.sort(landHeights);
        Arrays.sort(landSlopes);
        Arrays.sort(landMoisture);

        double hP50 = pct(landHeights, 0.50);
        double hP65 = pct(landHeights, 0.65);
        double hP80 = pct(landHeights, 0.80);
        double hP92 = pct(landHeights, 0.92);
        double hP98 = pct(landHeights, 0.98);
        double sP25 = pct(landSlopes, 0.25);
        double sP40 = pct(landSlopes, 0.40);
        double sP70 = pct(landSlopes, 0.70);
        double mP10 = pct(landMoisture, 0.10);
        double mP15 = pct(landMoisture, 0.15);
        double mP20 = pct(landMoisture, 0.20);
        double mP30 = pct(landMoisture, 0.30);
        double mP60 = pct(landMoisture, 0.60);
        double mP80 = pct(landMoisture, 0.80);

        int maxFlow = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (flowAcc[q][r] > maxFlow) maxFlow = flowAcc[q][r];
        double absRiverThreshold = riverThreshold * maxFlow;
        if (absRiverThreshold < 2) absRiverThreshold = 2;

        // Max coast distance on land for scaling desert thresholds
        int maxCoastDist = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (!oceanMask[q][r] && coastDist[q][r] > maxCoastDist)
                    maxCoastDist = coastDist[q][r];
        if (maxCoastDist < 1) maxCoastDist = 1;

        // --- Classify each cell ---
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;

                // Water cells — classify by distance from land
                if (oceanMask[q][r]) {
                    if (oceanDist[q][r] < 0)       terrain[idx] = SHALLOW_SEA; // isolated ocean
                    else if (oceanDist[q][r] == 0) terrain[idx] = SHALLOW_SEA;
                    else if (oceanDist[q][r] <= shallowLimit) terrain[idx] = SHALLOW_SEA;
                    else                            terrain[idx] = DEEP_OCEAN;
                    continue;
                }

                // Lake
                if (lakeMask[q][r]) { terrain[idx] = LAKE; continue; }

                // Coast
                if (coastDist[q][r] == 1) { terrain[idx] = COAST; continue; }

                double hVal = heightField[q][r];
                double sVal = slope(q, r, heightField, w, h);
                double mVal = moisture[q][r];
                int flow = flowAcc[q][r];

                // Swamp / estuary — near coast, flat, decent moisture
                if (coastDist[q][r] <= 4 && sVal < sP40 && mVal > mP30) {
                    terrain[idx] = SWAMP; continue;
                }
                // Estuary delta — river mouth
                if (estuary[q][r] && coastDist[q][r] <= 2) {
                    terrain[idx] = SWAMP; continue;
                }

                // River valley
                if (flow > absRiverThreshold) { terrain[idx] = RIVER_VALLEY; continue; }

                // Mountains
                if (hVal > hP98 && sVal > sP70)      { terrain[idx] = HIGH_MOUNTAIN; continue; }
                if (hVal > hP92 && sVal > sP40)       { terrain[idx] = HIGH_MOUNTAIN; continue; }
                if (hVal > hP80 && sVal > sP25)       { terrain[idx] = MOUNTAIN; continue; }

                // Desert — driest land cells, further inland gets priority
                int desertNear = Math.max(2, maxCoastDist / 4);
                if (mVal <= mP10 && coastDist[q][r] >= desertNear)       { terrain[idx] = DESERT; continue; }
                if (mVal <= mP20 && coastDist[q][r] >= desertNear * 2)   { terrain[idx] = DESERT; continue; }
                if (mVal <= mP30 && coastDist[q][r] >= desertNear * 3)   { terrain[idx] = DESERT; continue; }

                // Forest
                if (mVal > mP80 && coastDist[q][r] > 2) { terrain[idx] = FOREST; continue; }
                if (mVal > mP60 && hVal < hP65)          { terrain[idx] = FOREST; continue; }

                // Grassland
                if (mVal > mP30 && coastDist[q][r] > 1) { terrain[idx] = GRASSLAND; continue; }

                // Hills
                if (hVal > hP65) { terrain[idx] = HILL; continue; }

                // Default
                terrain[idx] = PLAIN;
            }
        }

        return terrain;
    }

    private static double slope(int q, int r, double[][] hf, int w, int h) {
        double maxDiff = 0;
        double hv = hf[q][r];
        for (int d = 0; d < 6; d++) {
            HexCoord n = new HexCoord(q, r).neighbor(d);
            if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
            double diff = Math.abs(hv - hf[n.q()][n.r()]);
            if (diff > maxDiff) maxDiff = diff;
        }
        return maxDiff;
    }

    private static double pct(double[] sorted, double p) {
        if (sorted.length == 0) return 0;
        int i = (int) (p * (sorted.length - 1));
        if (i < 0) i = 0;
        if (i >= sorted.length) i = sorted.length - 1;
        return sorted[i];
    }
}
