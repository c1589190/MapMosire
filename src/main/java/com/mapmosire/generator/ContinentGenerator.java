package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.generator.util.SimplexNoise;
import com.mapmosire.model.*;
import com.mapmosire.render.HexRenderer;
import com.mapmosire.store.TerraUnitStore;

import java.util.List;

/** Main orchestrator for continent generation. */
public final class ContinentGenerator {

    private ContinentGenerator() {}

    public static GeneratedMap generate(GenerationConfig cfg, java.nio.file.Path outputDir)
            throws Exception {
        SimplexNoise noise = new SimplexNoise(cfg.seed());

        // 1. Height field — three-layer noise combination
        HeightFieldStep.HeightField hf = HeightFieldStep.generate(noise, cfg);

        // 2. Ocean mask — fixed threshold at 0.0
        SeaLevelStep.SeaLevelResult sea = SeaLevelStep.compute(hf.field());

        // 3. Coast distance — BFS from ocean
        int[][] coastDist = CoastDistanceStep.compute(cfg.width(), cfg.height(), sea.oceanMask());

        // 4. Lakes — local minima flood-fill
        boolean[][] lakeMask = LakeStep.detect(hf.field(), sea.oceanMask(), coastDist);

        // 5. Flow — enhanced D8 with Strahler ordering
        FlowStep.FlowResult flow = FlowStep.compute(hf.field(), sea.oceanMask(), cfg);

        // 6. Moisture — wind-driven propagation
        double[][] moisture = MoistureStep.compute(
                hf.field(), sea.oceanMask(), coastDist, cfg);

        // 7. Terrain classification — percentile-based
        int[] terrainId = TerrainClassifyStep.classify(
                hf.field(), sea.oceanMask(), flow.flowAcc(), coastDist,
                moisture, flow.strahler(), lakeMask, flow.estuary(),
                cfg.riverThreshold());

        // 8. Export to TerraUnits
        List<TerraUnit> terraUnits = HexExportStep.export(
                terrainId, hf.field(), flow.riverMask(),
                sea.seaLevel(), cfg.width(), cfg.height());

        // 9. Write output + render
        if (outputDir != null) {
            writeOutput(cfg, terraUnits, outputDir);
        }

        return new GeneratedMap(cfg, terraUnits, (float) sea.seaLevel(),
                sea.oceanCount(), sea.landCount());
    }

    private static void writeOutput(GenerationConfig cfg, List<TerraUnit> units,
                                     java.nio.file.Path dir) throws Exception {
        var projDir = dir.resolve("output");
        java.nio.file.Files.createDirectories(projDir);

        try (TerraUnitStore store = new TerraUnitStore(projDir.resolve("terra.db"))) {
            store.putBatch("main", units);
        }

        var terrainList = HexExportStep.terrainDict();
        var grid = new GridDef(cfg.width(), cfg.height(), "hex_axial");
        var dataPaths = new java.util.LinkedHashMap<String, String>();
        dataPaths.put("terraUnits", "terra.db");
        dataPaths.put("terraUnitGroups", "groups.db");
        dataPaths.put("objectUnits", "objects.db");
        var mapDef = new MapDef("main", "生成地图", grid, terrainList, dataPaths);
        var project = new MapProject(1, List.of(), List.of(mapDef));

        com.mapmosire.store.ManifestStore.save(project, projDir.resolve("manifest.json"));

        var tm = new com.mapmosire.manager.TerraUnitManager(
                new TerraUnitStore(projDir.resolve("terra.db")),
                "main", cfg.width(), cfg.height());
        HexRenderer.renderToFile(tm, terrainList, 4, projDir.resolve("map.png"));
        tm.close();
    }

    /** Quick generate with default config for the given size. */
    public static GeneratedMap quickTest(int size) throws Exception {
        var cfg = GenerationConfig.forSize(42L, size);
        return generate(cfg, null);
    }

    public static void main(String[] args) throws Exception {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 42L;
        int size = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        var cfg = GenerationConfig.forSize(seed, size);
        java.nio.file.Path out = java.nio.file.Path.of("/home/cna/MapMosire/test-data/generated");
        System.out.println("Seed=" + seed + " Size=" + size + "x" + size);
        long start = System.currentTimeMillis();
        GeneratedMap result = generate(cfg, out);
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("Done in " + elapsed + "ms. Ocean: " + result.oceanCount()
                + " Land: " + result.landCount()
                + " (" + (100 * result.landCount() / (result.oceanCount() + result.landCount()))
                + "% land)");

        String[] tn = {"深海","浅海","海岸","平原","草原","森林","丘陵","山脉","高山","沙漠","沼泽","湖泊","河谷"};
        int[] counts = new int[32];
        for (var tu : result.terraUnits()) counts[tu.terrainId()]++;
        System.out.println("Terrain:");
        for (int i = 0; i <= 12; i++)
            if (counts[i] > 0)
                System.out.printf("  %s: %d (%.1f%%)\n", i < tn.length ? tn[i] : "?", counts[i],
                    100.0 * counts[i] / result.terraUnits().size());
        System.out.println("Output: " + out.resolve("output/map.png"));
    }
}
