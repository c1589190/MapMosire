package com.mapmosire.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mapmosire.model.GroupType;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnitGroup;

import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/**
 * SQLite store for terra_unit_groups.db — geographic groupings of hex cells.
 *
 * <pre>
 * CREATE TABLE groups (
 *     id         INTEGER PRIMARY KEY AUTOINCREMENT,
 *     map_id     TEXT NOT NULL,
 *     name       TEXT NOT NULL,
 *     group_type TEXT NOT NULL,
 *     props_json TEXT DEFAULT '{}'
 * );
 *
 * CREATE TABLE group_cells (
 *     group_id INTEGER NOT NULL,
 *     q        INTEGER NOT NULL,
 *     r        INTEGER NOT NULL,
 *     PRIMARY KEY (group_id, q, r),
 *     FOREIGN KEY (group_id) REFERENCES groups(id) ON DELETE CASCADE
 * );
 * </pre>
 */
public class GroupStore implements AutoCloseable {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Connection conn;

    public GroupStore(Path dbPath) throws SQLException {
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
                CREATE TABLE IF NOT EXISTS groups (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    map_id     TEXT NOT NULL,
                    name       TEXT NOT NULL,
                    group_type TEXT NOT NULL,
                    props_json TEXT DEFAULT '{}'
                )
                """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS group_cells (
                    group_id INTEGER NOT NULL,
                    q        INTEGER NOT NULL,
                    r        INTEGER NOT NULL,
                    PRIMARY KEY (group_id, q, r),
                    FOREIGN KEY (group_id) REFERENCES groups(id) ON DELETE CASCADE
                )
                """);
            stmt.execute("""
                CREATE INDEX IF NOT EXISTS idx_gc_coord ON group_cells(q, r)
                """);
        }
    }

    /** Create a new group with its cells. Returns the auto-generated ID. */
    public long createGroup(String mapId, String name, GroupType type,
                            Set<HexCoord> cells, Map<String, String> props) throws SQLException {
        String propsJson;
        try {
            propsJson = MAPPER.writeValueAsString(props != null ? props : Map.of());
        } catch (JsonProcessingException e) {
            propsJson = "{}";
        }

        conn.setAutoCommit(false);
        try {
            // Insert group
            long groupId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO groups (map_id, name, group_type, props_json) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, mapId);
                ps.setString(2, name);
                ps.setString(3, type.name());
                ps.setString(4, propsJson);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (!rs.next()) throw new SQLException("Failed to get generated group ID");
                    groupId = rs.getLong(1);
                }
            }

            // Insert cells
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO group_cells (group_id, q, r) VALUES (?, ?, ?)")) {
                for (HexCoord cell : cells) {
                    ps.setLong(1, groupId);
                    ps.setInt(2, cell.q());
                    ps.setInt(3, cell.r());
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            conn.commit();
            return groupId;
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    /** Get a group by ID. */
    public TerraUnitGroup getGroup(long id) throws SQLException {
        String sql = "SELECT id, map_id, name, group_type, props_json FROM groups WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Set<HexCoord> cells = getGroupCells(id);
                    return new TerraUnitGroup(
                            rs.getLong("id"),
                            rs.getString("map_id"),
                            rs.getString("name"),
                            GroupType.valueOf(rs.getString("group_type")),
                            cells,
                            parseProps(rs.getString("props_json")));
                }
            }
        }
        return null;
    }

    /** Get all groups for a map. */
    public List<TerraUnitGroup> getGroupsByMap(String mapId) throws SQLException {
        String sql = "SELECT id FROM groups WHERE map_id = ? ORDER BY id";
        List<TerraUnitGroup> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(getGroup(rs.getLong(1)));
                }
            }
        }
        return result;
    }

    /** Get the set of cells belonging to a group. */
    public Set<HexCoord> getGroupCells(long groupId) throws SQLException {
        String sql = "SELECT q, r FROM group_cells WHERE group_id = ?";
        Set<HexCoord> cells = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    cells.add(new HexCoord(rs.getInt("q"), rs.getInt("r")));
                }
            }
        }
        return cells;
    }

    /** Find all groups that contain a specific hex cell. */
    public List<TerraUnitGroup> getGroupsAt(String mapId, HexCoord coord) throws SQLException {
        String sql = """
            SELECT DISTINCT g.id FROM groups g
            JOIN group_cells gc ON g.id = gc.group_id
            WHERE g.map_id = ? AND gc.q = ? AND gc.r = ?
            """;
        List<TerraUnitGroup> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            ps.setInt(2, coord.q());
            ps.setInt(3, coord.r());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(getGroup(rs.getLong(1)));
                }
            }
        }
        return result;
    }

    /** Add cells to an existing group. */
    public void addCells(long groupId, Set<HexCoord> cells) throws SQLException {
        String sql = "INSERT OR IGNORE INTO group_cells (group_id, q, r) VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (HexCoord cell : cells) {
                ps.setLong(1, groupId);
                ps.setInt(2, cell.q());
                ps.setInt(3, cell.r());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Remove cells from a group. */
    public void removeCells(long groupId, Set<HexCoord> cells) throws SQLException {
        String sql = "DELETE FROM group_cells WHERE group_id = ? AND q = ? AND r = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (HexCoord cell : cells) {
                ps.setLong(1, groupId);
                ps.setInt(2, cell.q());
                ps.setInt(3, cell.r());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Delete a group and all its cell memberships (cascading). */
    public void deleteGroup(long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM groups WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> parseProps(String json) {
        if (json == null || json.isEmpty() || "{}".equals(json)) return Map.of();
        try {
            return MAPPER.readValue(json, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    @Override
    public void close() throws SQLException {
        conn.close();
    }
}
