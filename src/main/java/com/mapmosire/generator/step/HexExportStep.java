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

    /** 12 core terrain types + reserved slots up to ID 31. */
    public static List<TerrainDef> terrainDict() {
        return List.of(
            new TerrainDef(0,  "深海",    "#0b3d5c"),
            new TerrainDef(1,  "浅海",    "#1a6b9a"),
            new TerrainDef(2,  "海岸",    "#e8d5a3"),
            new TerrainDef(3,  "平原",    "#7dae5a"),
            new TerrainDef(4,  "草原",    "#a4c97a"),
            new TerrainDef(5,  "森林",    "#2d7d3f"),
            new TerrainDef(6,  "丘陵",    "#8a9a5b"),
            new TerrainDef(7,  "山脉",    "#7a7a7a"),
            new TerrainDef(8,  "高山",    "#e8e8e8"),
            new TerrainDef(9,  "沙漠",    "#d4a853"),
            new TerrainDef(10, "沼泽",    "#3d7a5c"),
            new TerrainDef(11, "湖泊",    "#1a5c8a"),
            new TerrainDef(12, "河谷",    "#5ab87a")
        );
    }
}
