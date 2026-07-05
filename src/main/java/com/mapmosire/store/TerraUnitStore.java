package com.mapmosire.store;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnit;

import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite store for terra_units.db — the hex-cell terrain data.
 */
public class TerraUnitStore implements AutoCloseable {

    private final Connection conn;

    public TerraUnitStore(Path dbPath) throws SQLException {
        String url = "jdbc:sqlite:" + dbPath.toAbsolutePath();
        this.conn = DriverManager.getConnection(url);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL");
            stmt.execute("PRAGMA foreign_keys=ON");
        }
        createTable();
    }

    private void createTable() throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS cells (
                    map_id     TEXT NOT NULL,
                    q          INTEGER NOT NULL,
                    r          INTEGER NOT NULL,
                    terrain_id INTEGER NOT NULL DEFAULT 0,
                    elevation  INTEGER NOT NULL DEFAULT 0,
                    river_mask INTEGER NOT NULL DEFAULT 0,
                    road_mask  INTEGER NOT NULL DEFAULT 0,
                    ridge_mask INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (map_id, q, r)
                )
                """);
            // Add columns if upgrading from old schema
            addColumnIfMissing(stmt, "cells", "road_mask", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(stmt, "cells", "ridge_mask", "INTEGER NOT NULL DEFAULT 0");
            stmt.execute("""
                CREATE INDEX IF NOT EXISTS idx_cells_coord
                ON cells(map_id, q, r)
                """);
        }
    }

    private void addColumnIfMissing(Statement stmt, String table, String col, String def) throws SQLException {
        try {
            stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + col + " " + def);
        } catch (SQLException e) {
            // column already exists — ignore
        }
    }

    public void deleteAll(String mapId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM cells WHERE map_id = ?")) {
            ps.setString(1, mapId);
            ps.executeUpdate();
        }
    }

    public void put(String mapId, TerraUnit unit) throws SQLException {
        String sql = """
            INSERT OR REPLACE INTO cells
            (map_id, q, r, terrain_id, elevation, river_mask, road_mask, ridge_mask)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            ps.setInt(2, unit.coord().q());
            ps.setInt(3, unit.coord().r());
            ps.setInt(4, unit.terrainId());
            ps.setInt(5, unit.elevation());
            ps.setInt(6, unit.riverMask());
            ps.setInt(7, unit.roadMask());
            ps.setInt(8, unit.ridgeMask());
            ps.executeUpdate();
        }
    }

    public TerraUnit get(String mapId, HexCoord coord) throws SQLException {
        String sql = """
            SELECT terrain_id, elevation, river_mask, road_mask, ridge_mask
            FROM cells WHERE map_id = ? AND q = ? AND r = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            ps.setInt(2, coord.q());
            ps.setInt(3, coord.r());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new TerraUnit(coord,
                            rs.getInt("terrain_id"),
                            rs.getInt("elevation"),
                            rs.getInt("river_mask"),
                            rs.getInt("road_mask"),
                            rs.getInt("ridge_mask"));
                }
            }
        }
        return null;
    }

    public void putBatch(String mapId, List<TerraUnit> units) throws SQLException {
        String sql = """
            INSERT OR REPLACE INTO cells
            (map_id, q, r, terrain_id, elevation, river_mask, road_mask, ridge_mask)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        conn.setAutoCommit(false);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (TerraUnit unit : units) {
                ps.setString(1, mapId);
                ps.setInt(2, unit.coord().q());
                ps.setInt(3, unit.coord().r());
                ps.setInt(4, unit.terrainId());
                ps.setInt(5, unit.elevation());
                ps.setInt(6, unit.riverMask());
                ps.setInt(7, unit.roadMask());
                ps.setInt(8, unit.ridgeMask());
                ps.addBatch();
            }
            ps.executeBatch();
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    public void fill(String mapId, int fromQ, int toQ, int fromR, int toR,
                     int terrainId, int elevation, int riverMask,
                     int roadMask, int ridgeMask) throws SQLException {
        String sql = """
            INSERT OR REPLACE INTO cells
            (map_id, q, r, terrain_id, elevation, river_mask, road_mask, ridge_mask)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        conn.setAutoCommit(false);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int q = fromQ; q <= toQ; q++) {
                for (int r = fromR; r <= toR; r++) {
                    ps.setString(1, mapId);
                    ps.setInt(2, q);
                    ps.setInt(3, r);
                    ps.setInt(4, terrainId);
                    ps.setInt(5, elevation);
                    ps.setInt(6, riverMask);
                    ps.setInt(7, roadMask);
                    ps.setInt(8, ridgeMask);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    /** Convenience: fill with no edge features. */
    public void fill(String mapId, int fromQ, int toQ, int fromR, int toR,
                     int terrainId, int elevation) throws SQLException {
        fill(mapId, fromQ, toQ, fromR, toR, terrainId, elevation, 0, 0, 0);
    }

    public List<TerraUnit> getAll(String mapId) throws SQLException {
        String sql = """
            SELECT q, r, terrain_id, elevation, river_mask, road_mask, ridge_mask
            FROM cells WHERE map_id = ?
            """;
        List<TerraUnit> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new TerraUnit(
                            new HexCoord(rs.getInt("q"), rs.getInt("r")),
                            rs.getInt("terrain_id"),
                            rs.getInt("elevation"),
                            rs.getInt("river_mask"),
                            rs.getInt("road_mask"),
                            rs.getInt("ridge_mask")));
                }
            }
        }
        return result;
    }

    public int count(String mapId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM cells WHERE map_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        return 0;
    }

    @Override
    public void close() throws SQLException {
        conn.close();
    }
}
