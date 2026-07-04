package com.mapmosire.model;

import java.util.Collections;
import java.util.List;

/**
 * Top-level container — corresponds to a manifest.json file.
 * Contains property schemas and one or more map definitions.
 */
public record MapProject(
        int formatVersion,
        List<PropertySchema> propertySchemas,
        List<MapDef> maps
) {
    public static final int CURRENT_FORMAT_VERSION = 1;

    public MapProject {
        if (propertySchemas == null) propertySchemas = Collections.emptyList();
        if (maps == null) maps = Collections.emptyList();
    }

    /** Get the first map (Phase 1 convenience). */
    public MapDef primaryMap() {
        if (maps.isEmpty()) throw new IllegalStateException("Project has no maps");
        return maps.get(0);
    }
}
