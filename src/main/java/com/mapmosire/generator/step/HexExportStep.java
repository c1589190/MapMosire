package com.mapmosire.generator.step;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnit;
import com.mapmosire.model.TerrainDef;

import java.util.ArrayList;
import java.util.List;

/** Converts internal generator arrays into MapCore TerraUnit list. */
public final class HexExportStep {

    private HexExportStep() {}

    public static List<TerraUnit> export(int[] terrainId, double[][] heightField,
                                          int[][] riverMask,
                                          double seaLevel, int width, int height) {
        List<TerraUnit> result = new ArrayList<>(width * height);
        for (int q = 0; q < width; q++) {
            for (int r = 0; r < height; r++) {
                int idx = q * height + r;
                int elev = (int) Math.round((heightField[q][r] - seaLevel) * 10000);
                int rivM = riverMask != null ? riverMask[q][r] : 0;
                result.add(new TerraUnit(new HexCoord(q, r), terrainId[idx], elev, rivM, 0, 0));
            }
        }
        return result;
    }

    /** Generate terrain dict matching the 16 terrain types. */
    public static List<TerrainDef> terrainDict() {
        return List.of(
            new TerrainDef(0,  "海洋",         "#1a5276"),
            new TerrainDef(1,  "浅海",         "#2e86c1"),
            new TerrainDef(2,  "海岸",         "#f5deb3"),
            new TerrainDef(3,  "平原",         "#27ae60"),
            new TerrainDef(4,  "草原",         "#82e0aa"),
            new TerrainDef(5,  "森林",         "#1e8449"),
            new TerrainDef(6,  "丘陵",         "#7d8c4e"),
            new TerrainDef(7,  "山脉",         "#7f7f7f"),
            new TerrainDef(8,  "高山",         "#5d5d5d"),
            new TerrainDef(9,  "高原",         "#b8956a"),
            new TerrainDef(10, "沙漠",         "#d4a853"),
            new TerrainDef(11, "荒原",         "#a0845c"),
            new TerrainDef(12, "沼泽",         "#2d6a4f"),
            new TerrainDef(13, "湖泊",         "#1b4f72"),
            new TerrainDef(14, "河谷",         "#58d68d"),
            new TerrainDef(15, "冰原",         "#e8f8f5"));
    }
}
