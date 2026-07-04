package com.mapmosire;

import com.mapmosire.model.*;
import com.mapmosire.store.*;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** MapMosire MapCore — main entry point for map operations. */
public final class MapCore {
    private MapCore() {}

    /** Open an existing project from a manifest.json path. */
    public static MapProject open(Path manifestPath) throws IOException {
        return ManifestStore.load(manifestPath);
    }

    /** Create a new project with one map. */
    public static MapProject create(Path projectDir, String name, int width, int height) throws IOException {
        String mapId = "main";

        // Default terrains
        List<TerrainDef> terrains = List.of(
                new TerrainDef(0, "海洋", "#1a5276"),
                new TerrainDef(1, "平原", "#27ae60"),
                new TerrainDef(2, "丘陵", "#7d8c4e"),
                new TerrainDef(3, "山地", "#7f7f7f"),
                new TerrainDef(4, "沙漠", "#d4a853")
        );

        GridDef grid = new GridDef(width, height, "hex_axial");

        Map<String, String> dataPaths = new HashMap<>();
        dataPaths.put("terraUnits", "terra.db");
        dataPaths.put("terraUnitGroups", "groups.db");
        dataPaths.put("objectUnits", "objects.db");

        MapDef mapDef = new MapDef(mapId, name, grid, terrains, dataPaths);
        MapProject project = new MapProject(
                MapProject.CURRENT_FORMAT_VERSION,
                List.of(),
                List.of(mapDef));

        // Write manifest.json
        ManifestStore.save(project, projectDir.resolve("manifest.json"));

        // Create the three empty databases
        try (TerraUnitStore ts = new TerraUnitStore(projectDir.resolve(dataPaths.get("terraUnits")));
             GroupStore gs = new GroupStore(projectDir.resolve(dataPaths.get("terraUnitGroups")));
             ObjectStore os = new ObjectStore(projectDir.resolve(dataPaths.get("objectUnits")))) {
            // Just create tables (already done in constructors)
        } catch (SQLException e) {
            throw new IOException("Failed to create database files", e);
        }

        return project;
    }

    /** Save a project's manifest. */
    public static void save(MapProject project, Path projectDir) throws IOException {
        ManifestStore.save(project, projectDir.resolve("manifest.json"));
    }

    // ---- Store factories (resolve paths relative to project directory) ----

    public static TerraUnitStore openTerraStore(MapDef map, Path projectDir) throws SQLException {
        String path = map.terraPath();
        if (path == null) throw new IllegalStateException("Map has no terraUnits data path");
        return new TerraUnitStore(projectDir.resolve(path));
    }

    public static GroupStore openGroupStore(MapDef map, Path projectDir) throws SQLException {
        String path = map.groupPath();
        if (path == null) throw new IllegalStateException("Map has no terraUnitGroups data path");
        return new GroupStore(projectDir.resolve(path));
    }

    public static ObjectStore openObjectStore(MapDef map, Path projectDir) throws SQLException {
        String path = map.objectPath();
        if (path == null) throw new IllegalStateException("Map has no objectUnits data path");
        return new ObjectStore(projectDir.resolve(path));
    }
}
