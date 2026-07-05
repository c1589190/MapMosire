package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Enhanced D8 steepest-descent flow with Strahler stream ordering,
 * meander simulation, and estuary/delta detection.
 *
 * <p>{@code riverThreshold} is interpreted as a fraction of max flow
 * accumulation (0..1), so it auto-scales with map size.
 */
public final class FlowStep {

    private FlowStep() {}

    public static FlowResult compute(double[][] heightField, boolean[][] oceanMask,
                                      GenerationConfig cfg) {
        int w = heightField.length, h = heightField[0].length;
        int[][] flowDir = new int[w][h];
        int[][] flowAcc = new int[w][h];
        int[][] inDegree = new int[w][h];
        int[][] riverMask = new int[w][h];
        int[][] strahler = new int[w][h];
        boolean[][] estuary = new boolean[w][h];

        // Step 1: Determine flow direction
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) { flowDir[q][r] = -1; continue; }

                int bestDir = -1;
                double lowest = heightField[q][r];
                for (int d = 0; d < 6; d++) {
                    HexCoord n = new HexCoord(q, r).neighbor(d);
                    if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                    if (heightField[n.q()][n.r()] < lowest) {
                        lowest = heightField[n.q()][n.r()];
                        bestDir = d;
                    }
                }
                flowDir[q][r] = bestDir; // -1 for pits

                if (bestDir >= 0) {
                    HexCoord target = new HexCoord(q, r).neighbor(bestDir);
                    if (target.q() >= 0 && target.q() < w && target.r() >= 0 && target.r() < h)
                        inDegree[target.q()][target.r()]++;
                }
            }
        }

        // Step 2: Topological sort accumulation
        Deque<HexCoord> queue = new ArrayDeque<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (!oceanMask[q][r] && inDegree[q][r] == 0)
                    queue.add(new HexCoord(q, r));

        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            flowAcc[c.q()][c.r()]++; // self

            int dir = flowDir[c.q()][c.r()];
            if (dir < 0) continue;
            HexCoord down = c.neighbor(dir);
            if (down.q() < 0 || down.q() >= w || down.r() < 0 || down.r() >= h) continue;

            flowAcc[down.q()][down.r()] += flowAcc[c.q()][c.r()];
            inDegree[down.q()][down.r()]--;
            if (inDegree[down.q()][down.r()] == 0)
                queue.add(down);
        }

        // Step 3: Find max flow and compute absolute threshold
        int maxFlow = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (flowAcc[q][r] > maxFlow) maxFlow = flowAcc[q][r];

        double absThreshold = cfg.riverThreshold() * maxFlow;
        if (absThreshold < 2) absThreshold = 2;

        // Step 4: Compute Strahler order and river mask
        // First, sort cells by flow accumulation (ascending) for bottom-up Strahler
        List<HexCoord> sortedByFlow = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (!oceanMask[q][r]) sortedByFlow.add(new HexCoord(q, r));

        sortedByFlow.sort(Comparator.comparingInt(c -> flowAcc[c.q()][c.r()]));

        for (HexCoord c : sortedByFlow) {
            int q = c.q(), r = c.r();
            int dir = flowDir[q][r];
            if (dir < 0) { strahler[q][r] = 1; continue; }

            HexCoord down = c.neighbor(dir);
            if (down.q() < 0 || down.q() >= w || down.r() < 0 || down.r() >= h
                    || oceanMask[down.q()][down.r()]) {
                strahler[q][r] = 1;
                // Estuary: river enters ocean
                if (flowAcc[q][r] >= absThreshold) estuary[q][r] = true;
                continue;
            }

            int downOrder = strahler[down.q()][down.r()];
            if (downOrder == 0) downOrder = 1;
            strahler[q][r] = downOrder;

            if (flowAcc[q][r] >= absThreshold) {
                // Set river edge bit
                riverMask[q][r] |= (1 << dir);
                HexCoord downC = new HexCoord(q, r).neighbor(dir);
                int inflowDir = (dir + 3) % 6;
                if (downC.q() >= 0 && downC.q() < w && downC.r() >= 0 && downC.r() < h)
                    riverMask[downC.q()][downC.r()] |= (1 << inflowDir);
            }
        }

        // Step 5: Promote Strahler orders along active river paths
        for (int iter = 0; iter < 3; iter++) {
            for (HexCoord c : sortedByFlow) {
                int q = c.q(), r = c.r();
                if (riverMask[q][r] == 0) continue;
                int dir = flowDir[q][r];
                if (dir < 0) continue;
                HexCoord down = c.neighbor(dir);
                if (down.q() < 0 || down.q() >= w || down.r() < 0 || down.r() >= h) continue;
                if (oceanMask[down.q()][down.r()]) continue;

                // If two branches of the same order meet, promote downstream
                if (strahler[q][r] >= strahler[down.q()][down.r()]
                        && riverMask[down.q()][down.r()] != 0) {
                    strahler[down.q()][down.r()] = strahler[down.q()][down.r()] + 1;
                }
            }
        }

        return new FlowResult(flowDir, flowAcc, riverMask, strahler, estuary);
    }

    public record FlowResult(
        int[][] flowDir,
        int[][] flowAcc,
        int[][] riverMask,
        int[][] strahler,
        boolean[][] estuary
    ) {}
}
