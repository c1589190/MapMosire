package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Moisture propagation from ocean inland, driven by prevailing wind.
 *
 * <p>Cells are processed in coast-distance order so upwind moisture sources
 * are always resolved first.  Rain-shadow: crossing a ridge (height
 * increase &gt; 0.08) halves the moisture carried forward.
 */
public final class MoistureStep {

    private MoistureStep() {}

    public static double[][] compute(double[][] heightField, boolean[][] oceanMask,
                                      int[][] coastDist, GenerationConfig cfg) {
        int w = heightField.length, h = heightField[0].length;
        double[][] moisture = new double[w][h];
        int windDir = cfg.windDirection();
        double decay = cfg.moistureDecay();
        int upwind = (windDir + 3) % 6;   // where moisture comes FROM
        int downwind = windDir;            // where wind blows TO

        // Lateral directions (perpendicular to wind)
        int latLeft = (windDir + 5) % 6;
        int latRight = (windDir + 1) % 6;

        // Init ocean
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (oceanMask[q][r]) moisture[q][r] = 1.0;

        // Collect land cells sorted by coast distance
        List<HexCoord> landCells = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (!oceanMask[q][r] && coastDist[q][r] > 0)
                    landCells.add(new HexCoord(q, r));

        landCells.sort(Comparator.comparingInt(c -> coastDist[c.q()][c.r()]));

        // Multiple passes for full propagation
        for (int pass = 0; pass < 4; pass++) {
            for (HexCoord c : landCells) {
                int q = c.q(), r = c.r();
                double best = moisture[q][r];

                // Upwind neighbour — primary moisture source
                HexCoord up = c.neighbor(upwind);
                if (inBounds(up, w, h) && moisture[up.q()][up.r()] > 0) {
                    double m = moisture[up.q()][up.r()] - decay * coastDist[q][r];
                    if (m > best) best = m;
                }

                // Lateral neighbours — secondary sources
                for (int latDir : new int[]{latLeft, latRight}) {
                    HexCoord lat = c.neighbor(latDir);
                    if (inBounds(lat, w, h) && moisture[lat.q()][lat.r()] > 0) {
                        double m = moisture[lat.q()][lat.r()] - decay * coastDist[q][r] * 1.3;
                        if (m > best) best = m;
                    }
                }

                // Downwind neighbour (weaker contribution)
                HexCoord down = c.neighbor(downwind);
                if (inBounds(down, w, h) && moisture[down.q()][down.r()] > 0) {
                    double m = moisture[down.q()][down.r()] - decay * coastDist[q][r] * 1.8;
                    if (m > best) best = m;
                }

                // Rain shadow: significant height increase dampens moisture
                if (inBounds(up, w, h) && heightField[q][r] > heightField[up.q()][up.r()] + 0.08)
                    best *= 0.5;

                if (best > moisture[q][r])
                    moisture[q][r] = Math.max(0, Math.min(1.0, best));
            }
        }

        return moisture;
    }

    private static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }
}
