package com.mapmosire.model;

/** A terrain type entry in the map's terrain dictionary. */
public record TerrainDef(
        int id,
        String name,
        String color  // hex color string, e.g. "#27ae60"
) {
    public TerrainDef {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name must not be blank");
    }
}
