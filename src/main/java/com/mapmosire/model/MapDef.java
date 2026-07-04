package com.mapmosire.model;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Definition of a single map within a MapProject.
 * Stored in manifest.json, points to three data databases.
 */
public record MapDef(
        String id,
        String name,
        GridDef grid,
        List<TerrainDef> terrains,
        Map<String, String> dataPaths  // keys: terraUnits, terraUnitGroups, objectUnits
) {
    public MapDef {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (grid == null) throw new IllegalArgumentException("grid must not be null");
        if (terrains == null) terrains = Collections.emptyList();
        if (dataPaths == null) dataPaths = Collections.emptyMap();
    }

    public String terraPath() { return dataPaths.get("terraUnits"); }
    public String groupPath() { return dataPaths.get("terraUnitGroups"); }
    public String objectPath() { return dataPaths.get("objectUnits"); }
}
