package com.mapmosire.model;

import java.util.Collections;
import java.util.Map;

/**
 * A mobile entity on the map — always belongs to a TerraUnitGroup
 * and is positioned at a specific hex cell within that group.
 *
 * <p>Represents: armies, fleets, organizations, characters, etc.
 */
public record ObjectUnit(
        long id,
        String mapId,
        long groupId,           // parent TerraUnitGroup
        HexCoord position,      // current hex cell (must be within group's cells)
        String name,
        ObjectType type,
        Map<String, String> properties
) {
    public ObjectUnit {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        if (properties == null) properties = Collections.emptyMap();
    }
}
