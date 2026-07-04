package com.mapmosire.manager;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnit;
import com.mapmosire.store.TerraUnitStore;
import com.mapmosire.util.HexMath;

import java.sql.SQLException;
import java.util.List;

/** Business logic layer above TerraUnitStore. */
public class TerraUnitManager implements AutoCloseable {

    private final TerraUnitStore store;
    private final String mapId;
    private final int width;
    private final int height;

    public TerraUnitManager(TerraUnitStore store, String mapId, int width, int height) {
        this.store = store;
        this.mapId = mapId;
        this.width = width;
        this.height = height;
    }

    /** Fill a region with all masks specified. */
    public void fill(int fromQ, int toQ, int fromR, int toR,
                     int terrainId, int elevation,
                     int riverMask, int roadMask, int ridgeMask) throws SQLException {
        store.fill(mapId, fromQ, toQ, fromR, toR, terrainId, elevation,
                riverMask, roadMask, ridgeMask);
    }

    /** Fill with terrain+elevation only (no edge features). */
    public void fill(int fromQ, int toQ, int fromR, int toR,
                     int terrainId, int elevation) throws SQLException {
        fill(fromQ, toQ, fromR, toR, terrainId, elevation, 0, 0, 0);
    }

    public TerraUnit get(HexCoord coord) throws SQLException {
        return store.get(mapId, coord);
    }

    public void set(HexCoord coord, int terrainId, int elevation,
                    int riverMask, int roadMask, int ridgeMask) throws SQLException {
        store.put(mapId, new TerraUnit(coord, terrainId, elevation, riverMask, roadMask, ridgeMask));
    }

    /** Convenience: set with no edge features. */
    public void set(HexCoord coord, int terrainId, int elevation) throws SQLException {
        set(coord, terrainId, elevation, 0, 0, 0);
    }

    public void setTerrain(HexCoord coord, int terrainId) throws SQLException {
        TerraUnit e = get(coord);
        if (e == null) { set(coord, terrainId, 0); return; }
        set(coord, terrainId, e.elevation(), e.riverMask(), e.roadMask(), e.ridgeMask());
    }

    public void setElevation(HexCoord coord, int elevation) throws SQLException {
        TerraUnit e = get(coord);
        if (e == null) { set(coord, 0, elevation); return; }
        set(coord, e.terrainId(), elevation, e.riverMask(), e.roadMask(), e.ridgeMask());
    }

    public void setRiver(HexCoord coord, int mask) throws SQLException {
        TerraUnit e = get(coord);
        if (e == null) { set(coord, 0, 0, mask, 0, 0); return; }
        set(coord, e.terrainId(), e.elevation(), mask, e.roadMask(), e.ridgeMask());
    }

    public void setRoad(HexCoord coord, int mask) throws SQLException {
        TerraUnit e = get(coord);
        if (e == null) { set(coord, 0, 0, 0, mask, 0); return; }
        set(coord, e.terrainId(), e.elevation(), e.riverMask(), mask, e.ridgeMask());
    }

    public void setRidge(HexCoord coord, int mask) throws SQLException {
        TerraUnit e = get(coord);
        if (e == null) { set(coord, 0, 0, 0, 0, mask); return; }
        set(coord, e.terrainId(), e.elevation(), e.riverMask(), e.roadMask(), mask);
    }

    public List<TerraUnit> getAll() throws SQLException { return store.getAll(mapId); }
    public int cellCount() throws SQLException              { return store.count(mapId); }
    public boolean inBounds(HexCoord coord)                 { return HexMath.inBounds(coord, width, height); }
    public int width()                                      { return width; }
    public int height()                                     { return height; }
    public String getMapId()                                { return mapId; }

    @Override
    public void close() throws SQLException { store.close(); }
}
