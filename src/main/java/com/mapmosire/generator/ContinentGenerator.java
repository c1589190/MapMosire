package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.model.*;
import com.mapmosire.render.HexRenderer;
import com.mapmosire.store.TerraUnitStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Mask-driven continent generator.
 *
 * <p>Pipeline:
 * <pre>
 *   RidgeLineStep → mountainMask, ridgePaths
 *   PlateauSideStep → plateauMask
 *   LandExpansionStep → landMask (raw)
 *   CoastCleanupStep → landMask, oceanMask, coastMask
 *   HillPatchStep → hillMask
 *   TerrainResolveStep → terrainId[], elevation[], ridgeMask
 *   HexExportStep → List&lt;TerraUnit&gt;
 * </pre>
 */
public final class ContinentGenerator {

    private ContinentGenerator() {}

    public static GeneratedMap generate(GenerationConfig cfg, Path outputDir)
            throws Exception {
        int w = cfg.width(), h = cfg.height();
        Path debug = outputDir != null ? outputDir.resolve("debug") : null;
        if (debug != null) Files.createDirectories(debug);

        // 1. Ridge lines → mountain mask
        List<List<HexCoord>> ridgePaths = RidgeLineStep.generate(cfg);
        boolean[][] mountainMask = RidgeLineStep.buildMask(ridgePaths, w, h);
        if (debug != null) DebugRenderer.renderMask(mountainMask, w, h,
                debug.resolve("mountain_mask.png"));

        // 2. Plateau side diffusion
        boolean[][] plateauMask = PlateauSideStep.generate(ridgePaths, w, h, cfg);
        if (debug != null) DebugRenderer.renderMask(plateauMask, w, h,
                debug.resolve("plateau_mask.png"));

        // 3. Land expansion from ridges+plateaus
        boolean[][] rawLand = LandExpansionStep.generate(ridgePaths, plateauMask, mountainMask, cfg);
        if (debug != null) DebugRenderer.renderMask(rawLand, w, h,
                debug.resolve("land_mask_raw.png"));

        // 4. Coast cleanup: remove fragments, fill holes
        CoastCleanupStep.CoastResult coast = CoastCleanupStep.cleanup(rawLand, w, h);
        boolean[][] landMask = coast.landMask();
        boolean[][] oceanMask = coast.oceanMask();
        boolean[][] coastMask = coast.coastMask();
        if (debug != null) {
            DebugRenderer.renderMask(landMask, w, h, debug.resolve("land_mask.png"));
            DebugRenderer.renderMask(coastMask, w, h, debug.resolve("coast_mask.png"));
        }

        // 5. Hill patches
        boolean[][] hillMask = HillPatchStep.generate(
                landMask, mountainMask, plateauMask, coastMask, cfg);
        if (debug != null) DebugRenderer.renderMask(hillMask, w, h,
                debug.resolve("hill_patch.png"));

        // 6. Terrain classification + elevation
        TerrainResolveStep.TerrainResult tr = TerrainResolveStep.resolve(
                oceanMask, coastMask, landMask, mountainMask, plateauMask, hillMask,
                ridgePaths, cfg);
        if (debug != null) {
            DebugRenderer.renderElevation(tr.elevation(), w, h,
                    debug.resolve("elevation.png"));
            DebugRenderer.renderTerrain(tr.terrainId(), w, h,
                    debug.resolve("terrain.png"));
        }

        // 7. Export TerraUnits
        List<TerraUnit> terraUnits = HexExportStep.export(
                tr.terrainId(), tr.elevation(), tr.ridgeMask(), w, h);

        // 8. Write output
        if (outputDir != null) {
            writeOutput(cfg, terraUnits, outputDir, tr.terrainId());
        }

        return new GeneratedMap(cfg, terraUnits, 0f, coast.oceanCount(), coast.landCount());
    }

    private static void writeOutput(GenerationConfig cfg, List<TerraUnit> units,
                                     Path dir, int[] terrainId) throws Exception {
        var projDir = dir.resolve("output");
        Files.createDirectories(projDir);

        try (TerraUnitStore store = new TerraUnitStore(projDir.resolve("terra.db"))) {
            store.putBatch("main", units);
        }

        var terrainList = HexExportStep.terrainDict();
        var grid = new GridDef(cfg.width(), cfg.height(), "hex_axial");
        var dataPaths = new LinkedHashMap<String, String>();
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

    public static GeneratedMap quickTest(int size) throws Exception {
        return generate(GenerationConfig.forSize(42L, size), null);
    }

    public static void main(String[] args) throws Exception {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 42L;
        int size = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        var cfg = GenerationConfig.forSize(seed, size);
        Path out = Path.of("/home/cna/MapMosire/test-data/generated");
        System.out.println("Seed=" + seed + " Size=" + size + "x" + size);
        long start = System.currentTimeMillis();
        GeneratedMap result = generate(cfg, out);
        long elapsed = System.currentTimeMillis() - start;
        System.out.println("Done in " + elapsed + "ms. Ocean: " + result.oceanCount()
                + " Land: " + result.landCount()
                + " (" + (100 * result.landCount() / (result.oceanCount() + result.landCount()))
                + "% land)");

        // Terrain distribution
        String[] tn = {"海洋","海岸","平原","丘陵","高原","山脉","高山"};
        int[] counts = new int[32];
        for (var tu : result.terraUnits()) counts[tu.terrainId()]++;
        System.out.println("Terrain:");
        for (int i = 0; i <= 6; i++)
            if (counts[i] > 0)
                System.out.printf("  %s: %d (%.1f%%)\n", tn[i], counts[i],
                    100.0 * counts[i] / result.terraUnits().size());
        System.out.println("Output: " + out.resolve("output/map.png"));
        System.out.println("Debug:  " + out.resolve("debug/"));
    }
}
