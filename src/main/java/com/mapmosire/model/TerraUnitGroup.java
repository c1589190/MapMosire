package com.mapmosire.model;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * A named grouping of hex cells — geographical packaging unit.
 *
 * <p>Examples: "Shanghai" (CITY), "Yangtze River Delta" (REGION), "Jiangsu" (PROVINCE).
 * A hex cell can belong to multiple TerraUnitGroups (nesting/overlap allowed).
 */
public record TerraUnitGroup(
        long id,
        String mapId,
        String name,
        GroupType type,
        Set<HexCoord> cells,
        Map<String, String> properties
) {
    public TerraUnitGroup {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
        if (cells == null) cells = Collections.emptySet();
        if (properties == null) properties = Collections.emptyMap();
    }

    @JsonIgnore
    public int cellCount() {
        return cells.size();
    }
}
