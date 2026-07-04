package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Steepest-descent flow direction, flow accumulation, and river mask generation.
 */
public final class FlowStep {

    private FlowStep() {}

    public static FlowResult compute(double[][] heightField, boolean[][] oceanMask,
                                      GenerationConfig cfg) {
        int w = heightField.length, h = heightField[0].length;
        int[][] flowDir = new int[w][h];
        int[][] flowAcc = new int[w][h];
        int[][] inDegree = new int[w][h];
        int[][] riverMaskOut = new int[w][h];

        // Step 1: Determine flow direction for each land cell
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
                if (bestDir == -1) { flowDir[q][r] = -1; continue; } // pit
                flowDir[q][r] = bestDir;

                // Increment in-degree of target
                HexCoord target = new HexCoord(q, r).neighbor(bestDir);
                if (target.q() >= 0 && target.q() < w && target.r() >= 0 && target.r() < h)
                    inDegree[target.q()][target.r()]++;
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
            flowAcc[c.q()][c.r()]++; // self contributes

            int dir = flowDir[c.q()][c.r()];
            if (dir < 0) continue;
            HexCoord down = c.neighbor(dir);
            if (down.q() < 0 || down.q() >= w || down.r() < 0 || down.r() >= h) continue;

            flowAcc[down.q()][down.r()] += flowAcc[c.q()][c.r()];
            inDegree[down.q()][down.r()]--;
            if (inDegree[down.q()][down.r()] == 0)
                queue.add(down);
        }

        // Step 3: Set riverMask where flow exceeds threshold
        double threshold = cfg.riverThreshold();
        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (oceanMask[q][r]) continue;
                int dir = flowDir[q][r];
                if (dir < 0) continue;
                if (flowAcc[q][r] >= threshold) {
                    // Set bit on this cell's outflow edge
                    riverMaskOut[q][r] |= (1 << dir);

                    // Set bit on downstream cell's inflow edge (direction + 3 mod 6)
                    HexCoord down = new HexCoord(q, r).neighbor(dir);
                    if (down.q() >= 0 && down.q() < w && down.r() >= 0 && down.r() < h) {
                        int inflowDir = (dir + 3) % 6;
                        riverMaskOut[down.q()][down.r()] |= (1 << inflowDir);
                    }
                }
            }
        }

        return new FlowResult(flowDir, flowAcc, riverMaskOut);
    }

    public record FlowResult(int[][] flowDir, int[][] flowAcc, int[][] riverMask) {}
}
