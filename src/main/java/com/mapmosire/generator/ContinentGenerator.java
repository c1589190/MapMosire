package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.generator.util.SimplexNoise;
import com.mapmosire.model.*;
import com.mapmosire.render.HexRenderer;
import com.mapmosire.store.TerraUnitStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Main orchestrator for continent generation. */
public final class ContinentGenerator {

    private ContinentGenerator() {}

    public static GeneratedMap generate(GenerationConfig cfg, Path outputDir) throws Exception {
        SimplexNoise noise = new SimplexNoise(cfg.seed());

        // 1. Noise field
        NoiseFieldStep.NoiseField nf = NoiseFieldStep.generate(noise, cfg);

        // 2. Ridge detection
        RidgeDetectionStep.RidgeResult ridges = RidgeDetectionStep.detect(nf, cfg);

        // 3. Height field
        double[][] heightField = HeightFieldStep.generate(ridges, nf, cfg);

        // 4. Sea level
        SeaLevelStep.SeaLevelResult sea = SeaLevelStep.compute(heightField, cfg);

        // 5. Flow
        FlowStep.FlowResult flow = FlowStep.compute(heightField, sea.oceanMask(), cfg);

        // 6. Coast distance + lakes
        CoastDistanceStep.CoastResult coast = CoastDistanceStep.compute(
                heightField, sea.oceanMask(), flow.flowDir());

        // 7. Moisture
        double[][] moisture = MoistureStep.compute(
                heightField, sea.oceanMask(), coast.coastDist(), cfg);

        // 8. Terrain classification
        int[] terrainId = TerrainClassifyStep.classify(
                heightField, sea.oceanMask(), flow.flowAcc(), coast.coastDist(),
                moisture, sea.seaLevel(), coast.lakeMask(), cfg.riverThreshold());

        // 9. Export to TerraUnits
        List<TerraUnit> terraUnits = HexExportStep.export(
                terrainId, heightField, flow.riverMask(),
                sea.seaLevel(), cfg.width(), cfg.height());

        // 10. Write to store + render PNG
        if (outputDir != null) {
            writeOutput(cfg, terraUnits, outputDir);
        }

        return new GeneratedMap(cfg, terraUnits, (float) sea.seaLevel(),
                sea.oceanCount(), sea.landCount());
    }

    private static void writeOutput(GenerationConfig cfg, List<TerraUnit> units,
                                     Path dir) throws Exception {
        var projDir = dir.resolve("output");
        java.nio.file.Files.createDirectories(projDir);

        // Write terra_units.db
        try (TerraUnitStore store = new TerraUnitStore(projDir.resolve("terra.db"))) {
            store.putBatch("main", units);
        }

        // Write manifest.json
        var terrainList = HexExportStep.terrainDict();
        var grid = new GridDef(cfg.width(), cfg.height(), "hex_axial");
        var dataPaths = new java.util.LinkedHashMap<String, String>();
        dataPaths.put("terraUnits", "terra.db");
        dataPaths.put("terraUnitGroups", "groups.db");
        dataPaths.put("objectUnits", "objects.db");
        var mapDef = new MapDef("main", "生成地图", grid, terrainList, dataPaths);
        var project = new MapProject(1, List.of(), List.of(mapDef));

        com.mapmosire.store.ManifestStore.save(project, projDir.resolve("manifest.json"));

        // Render PNG
        var tm = new com.mapmosire.manager.TerraUnitManager(
                new TerraUnitStore(projDir.resolve("terra.db")),
                "main", cfg.width(), cfg.height());
        HexRenderer.renderToFile(tm, terrainList, 1, projDir.resolve("map.png"));
        tm.close();
    }

    /** Quick generate with default config — for testing. */
    public static GeneratedMap quickTest(int size) throws Exception {
        var cfg = new GenerationConfig(42L, size, size,
                0.5f, 12, 0.8f, 15f, 0.02f, 4, 0.45f, 50f, 0, 0.003f);
        return generate(cfg, null);
    }

    public static void main(String[] args) throws Exception {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 42L;
        int size = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        var cfg = new GenerationConfig(seed, size, size,
                0.5f, 12, 0.8f, 12f, 0.02f, 4, 0.45f, 50f, 0, 0.003f);
        Path out = java.nio.file.Path.of("/home/cna/MapMosire/test-data/generated");
        System.out.println("Seed=" + seed + " Size=" + size + "x" + size);
        long start = System.currentTimeMillis();
        GeneratedMap result = generate(cfg, out);
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("Done in " + elapsed + "ms. Ocean: " + result.oceanCount()
                + " Land: " + result.landCount());
        System.out.println("Output: " + out.resolve("output/map.png"));
    }
}
