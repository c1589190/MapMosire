package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.model.*;
import com.mapmosire.render.HexRenderer;
import com.mapmosire.store.TerraUnitStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Elevation-gradient-driven continent generator.
 *
 * <pre>
 *   RidgeLineStep → ridges, mountainMask
 *   BasinStep → basin partition + per-basin params
 *   ElevationFieldStep → elevation[], landMask, oceanMask, coastMask, plateauMask, terrain[]
 *   CoastCleanupStep → cleaned land/ocean/coast (with perturbation)
 *   BasinDepressionStep → inland depressions in elevation
 *   HillPatchStep → hill patches
 *   TerrainResolveStep.applyHills → update terrain
 *   HexExportStep → TerraUnits
 * </pre>
 */
public final class ContinentGenerator {

    private ContinentGenerator() {}

    public static GeneratedMap generate(GenerationConfig cfg, Path outputDir) throws Exception {
        int w = cfg.width(), h = cfg.height();
        Path debug = outputDir != null ? outputDir.resolve("debug") : null;
        if (debug != null) Files.createDirectories(debug);

        // 1. Ridge lines
        List<List<HexCoord>> ridgePaths = RidgeLineStep.generate(cfg);
        boolean[][] mountainMask = RidgeLineStep.buildMask(ridgePaths, w, h);
        if (debug != null) DebugRenderer.renderMask(mountainMask, w, h, debug.resolve("mountain_mask.png"));

        // 2. Basin partition
        BasinStep.BasinResult basins = BasinStep.partition(ridgePaths, cfg);

        // 3. Elevation field + land mask + terrain classification
        ElevationFieldStep.EField ef = ElevationFieldStep.compute(ridgePaths, basins, mountainMask, cfg);
        if (debug != null) {
            DebugRenderer.renderElevation(ef.elevation(), w, h, debug.resolve("elevation_raw.png"));
            DebugRenderer.renderMask1D(ef.landMask(), w, h, debug.resolve("land_mask_raw.png"));
            DebugRenderer.renderTerrain(ef.terrainId(), w, h, debug.resolve("terrain_raw.png"));
        }

        // 4. Coast cleanup + perturbation
        boolean[][] land2D = to2D(ef.landMask(), w, h);
        CoastCleanupStep.CoastResult coast = CoastCleanupStep.cleanup(land2D, w, h);
        // Update land/ocean/coast from cleanup
        boolean[] landFlat = flatten(coast.landMask(), w, h);
        boolean[] oceanFlat = flatten(coast.oceanMask(), w, h);
        boolean[] coastFlat = flatten(coast.coastMask(), w, h);
        if (debug != null) {
            DebugRenderer.renderMask(coast.landMask(), w, h, debug.resolve("land_mask.png"));
            DebugRenderer.renderMask(coast.coastMask(), w, h, debug.resolve("coast_mask.png"));
        }

        // 5. Inland depressions
        double[] elevation = BasinDepressionStep.apply(
                ef.elevation(), landFlat, flatten(mountainMask, w, h), coastFlat,
                basins.nearestRidgeDist(), cfg);
        if (debug != null) DebugRenderer.renderElevation(elevation, w, h, debug.resolve("elevation.png"));

        // 6. Hill patches
        boolean[][] hillMask = HillPatchStep.generate(
                landFlat, flatten(mountainMask, w, h), ef.plateauMask(), coastFlat,
                basins.nearestRidgeDist(), cfg);
        if (debug != null) DebugRenderer.renderMask(hillMask, w, h, debug.resolve("hill_patch.png"));

        // 7. Final terrain: sync with cleanup masks, apply hills
        int[] terrain = ef.terrainId().clone();
        // Cells that became land after cleanup (filled ocean holes) → plain
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (landFlat[q * h + r] && terrain[q * h + r] == TerrainResolveStep.OCEAN)
                    terrain[q * h + r] = TerrainResolveStep.PLAIN;
        // Apply ocean and coast from cleanup
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++) {
                if (oceanFlat[q * h + r]) terrain[q * h + r] = TerrainResolveStep.OCEAN;
                else if (coastFlat[q * h + r]) {
                    // Only override if currently plain or plateau (not mountain)
                    int t = terrain[q * h + r];
                    if (t == TerrainResolveStep.PLAIN || t == TerrainResolveStep.PLATEAU)
                        terrain[q * h + r] = TerrainResolveStep.COAST;
                }
            }
        TerrainResolveStep.applyHills(terrain, hillMask, w, h);
        if (debug != null) DebugRenderer.renderTerrain(terrain, w, h, debug.resolve("terrain.png"));

        // 8. Ridge mask
        int[][] ridgeMask = TerrainResolveStep.buildRidgeMask(ridgePaths, w, h);

        // 9. Export
        List<TerraUnit> terraUnits = HexExportStep.export(terrain, elevation, ridgeMask, w, h);

        // 10. Write
        int oceanCount = 0, landCount = 0;
        for (int i = 0; i < w * h; i++)
            if (oceanFlat[i]) oceanCount++; else landCount++;

        if (outputDir != null) writeOutput(cfg, terraUnits, outputDir, terrain);

        return new GeneratedMap(cfg, terraUnits, 0f, oceanCount, landCount);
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
                new TerraUnitStore(projDir.resolve("terra.db")), "main", cfg.width(), cfg.height());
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
        String[] tn = {"海洋","海岸","平原","丘陵","高原","山脉","高山"};
        int[] counts = new int[32];
        for (var tu : result.terraUnits()) counts[tu.terrainId()]++;
        System.out.println("Terrain:");
        for (int i = 0; i <= 6; i++)
            if (counts[i] > 0) System.out.printf("  %s: %d (%.1f%%)\n", tn[i], counts[i],
                    100.0 * counts[i] / result.terraUnits().size());
        System.out.println("Output: " + out.resolve("output/map.png"));
        System.out.println("Debug:  " + out.resolve("debug/"));
    }

    private static boolean[][] to2D(boolean[] flat, int w, int h) {
        boolean[][] m = new boolean[w][h];
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) m[q][r] = flat[q * h + r];
        return m;
    }
    private static boolean[] flatten(boolean[][] m, int w, int h) {
        boolean[] f = new boolean[w * h];
        for (int q = 0; q < w; q++) for (int r = 0; r < h; r++) f[q * h + r] = m[q][r];
        return f;
    }
}
