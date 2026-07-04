package com.mapmosire.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

/** Grid configuration for a map. */
public record GridDef(
        int width,
        int height,
        String topology
) {
    public GridDef {
        if (width <= 0) throw new IllegalArgumentException("width must be > 0, got: " + width);
        if (height <= 0) throw new IllegalArgumentException("height must be > 0, got: " + height);
        if (topology == null || topology.isBlank()) topology = "hex_axial";
    }

    @JsonIgnore
    public boolean isValid() {
        return width > 0 && height > 0 && "hex_axial".equals(topology);
    }

    /** Total number of hex cells in the grid. */
    @JsonIgnore
    public int cellCount() {
        return width * height;
    }
}
