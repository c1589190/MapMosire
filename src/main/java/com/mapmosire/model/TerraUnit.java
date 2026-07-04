package com.mapmosire.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * A single hex cell in the terrain grid.
 *
 * @param coord      axial hex coordinate (q, r)
 * @param terrainId  terrain type ID (references TerrainDef.id)
 * @param elevation  altitude in meters (negative = below sea level)
 * @param riverMask  6-bit bitmask — bit N=1 means river crosses edge N
 * @param roadMask   6-bit bitmask — bit N=1 means road crosses edge N
 * @param ridgeMask  6-bit bitmask — bit N=1 means mountain ridge crosses edge N
 */
public record TerraUnit(
        HexCoord coord,
        int terrainId,
        int elevation,
        int riverMask,
        int roadMask,
        int ridgeMask
) {
    public TerraUnit {
        EdgeMask.validate(riverMask);
        EdgeMask.validate(roadMask);
        EdgeMask.validate(ridgeMask);
    }

    /** Convenience: plain terrain, no features. */
    public TerraUnit(HexCoord coord, int terrainId, int elevation) {
        this(coord, terrainId, elevation, 0, 0, 0);
    }

    @JsonIgnore public boolean hasRiver()     { return EdgeMask.any(riverMask); }
    @JsonIgnore public boolean hasRoad()      { return EdgeMask.any(roadMask); }
    @JsonIgnore public boolean hasRidge()     { return EdgeMask.any(ridgeMask); }

    @JsonIgnore
    public boolean hasRiverOnEdge(int d) { return EdgeMask.has(riverMask, d); }

    @JsonIgnore
    public boolean hasRoadOnEdge(int d)  { return EdgeMask.has(roadMask, d); }

    @JsonIgnore
    public boolean hasRidgeOnEdge(int d) { return EdgeMask.has(ridgeMask, d); }
}
