package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnit;
import com.mapmosire.model.TerrainDef;

import java.util.ArrayList;
import java.util.List;

/** Converts generator arrays into MapCore TerraUnit list. */
public final class HexExportStep {

    private HexExportStep() {}

    public static List<TerraUnit> export(int[] terrainId, double[] elevation,
                                          int[][] ridgeMask,
                                          int width, int height) {
        List<TerraUnit> result = new ArrayList<>(width * height);
        for (int q = 0; q < width; q++) {
            for (int r = 0; r < height; r++) {
                int idx = q * height + r;
                int elev = (int) Math.round(elevation[idx] * 10000);
                int rivM = 0; // no rivers yet
                int ridM = ridgeMask != null ? ridgeMask[q][r] : 0;
                result.add(new TerraUnit(new HexCoord(q, r), terrainId[idx], elev, rivM, 0, ridM));
            }
        }
        return result;
    }

    /** 7 core terrain types. IDs 7–31 reserved for future expansion. */
    public static List<TerrainDef> terrainDict() {
        return List.of(
            new TerrainDef(0, "海洋",     "#1b4f72"),
            new TerrainDef(1, "海岸",     "#f5deb3"),
            new TerrainDef(2, "平原",     "#7dae5a"),
            new TerrainDef(3, "丘陵",     "#b8a45a"),
            new TerrainDef(4, "高原",     "#c4a46c"),
            new TerrainDef(5, "山脉",     "#8a8a8a"),
            new TerrainDef(6, "高山",     "#e8e8e8")
        );
    }
}
