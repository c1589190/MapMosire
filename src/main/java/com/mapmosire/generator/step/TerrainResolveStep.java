package com.mapmosire.generator.step;

import java.util.List;
import com.mapmosire.model.HexCoord;

/** Terrain type constants and ridge mask builder. */
public final class TerrainResolveStep {

    public static final int OCEAN         = 0;
    public static final int COAST         = 1;
    public static final int PLAIN         = 2;
    public static final int HILL          = 3;
    public static final int PLATEAU       = 4;
    public static final int MOUNTAIN      = 5;
    public static final int HIGH_MOUNTAIN = 6;

    private TerrainResolveStep() {}

    /** Build the ridge edge mask for rendering (all 6 edges lit). */
    public static int[][] buildRidgeMask(List<List<HexCoord>> ridgePaths, int w, int h) {
        int[][] rm = new int[w][h];
        for (List<HexCoord> path : ridgePaths)
            for (HexCoord c : path)
                rm[c.q()][c.r()] = 0x3F;
        return rm;
    }

    /** Reclassify terrain for cells that were overridden by hill patches. */
    public static void applyHills(int[] terrain, boolean[][] hillMask, int w, int h) {
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (hillMask[q][r] && terrain[q * h + r] == PLAIN)
                    terrain[q * h + r] = HILL;
    }
}
