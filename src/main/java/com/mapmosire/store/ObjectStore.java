package com.mapmosire.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.ObjectType;
import com.mapmosire.model.ObjectUnit;

import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * SQLite store for object_units.db — mobile entities on the map.
 *
 * <pre>
 * CREATE TABLE objects (
 *     id         INTEGER PRIMARY KEY AUTOINCREMENT,
 *     map_id     TEXT NOT NULL,
 *     group_id   INTEGER NOT NULL,
 *     q          INTEGER NOT NULL,
 *     r          INTEGER NOT NULL,
 *     name       TEXT NOT NULL,
 *     obj_type   TEXT NOT NULL,
 *     props_json TEXT DEFAULT '{}'
 * );
 * </pre>
 */
public class ObjectStore implements AutoCloseable {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Connection conn;

    public ObjectStore(Path dbPath) throws SQLException {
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
                CREATE TABLE IF NOT EXISTS objects (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    map_id     TEXT NOT NULL,
                    group_id   INTEGER NOT NULL,
                    q          INTEGER NOT NULL,
                    r          INTEGER NOT NULL,
                    name       TEXT NOT NULL,
                    obj_type   TEXT NOT NULL,
                    props_json TEXT DEFAULT '{}'
                )
                """);
            stmt.execute("""
                CREATE INDEX IF NOT EXISTS idx_obj_coord ON objects(map_id, q, r)
                """);
            stmt.execute("""
                CREATE INDEX IF NOT EXISTS idx_obj_group ON objects(group_id)
                """);
        }
    }

    /** Create a new object. Returns the auto-generated ID. */
    public long createObject(String mapId, long groupId, HexCoord position,
                             String name, ObjectType type,
                             Map<String, String> props) throws SQLException {
        String propsJson;
        try {
            propsJson = MAPPER.writeValueAsString(props != null ? props : Map.of());
        } catch (JsonProcessingException e) {
            propsJson = "{}";
        }

        String sql = """
            INSERT INTO objects (map_id, group_id, q, r, name, obj_type, props_json)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, mapId);
            ps.setLong(2, groupId);
            ps.setInt(3, position.q());
            ps.setInt(4, position.r());
            ps.setString(5, name);
            ps.setString(6, type.name());
            ps.setString(7, propsJson);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Failed to get generated object ID");
                return rs.getLong(1);
            }
        }
    }

    /** Get an object by ID. */
    public ObjectUnit getObject(long id) throws SQLException {
        String sql = """
            SELECT id, map_id, group_id, q, r, name, obj_type, props_json
            FROM objects WHERE id = ?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rowToObject(rs);
                }
            }
        }
        return null;
    }

    /** Get all objects in a group. */
    public List<ObjectUnit> getObjectsByGroup(long groupId) throws SQLException {
        String sql = """
            SELECT id, map_id, group_id, q, r, name, obj_type, props_json
            FROM objects WHERE group_id = ? ORDER BY id
            """;
        List<ObjectUnit> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(rowToObject(rs));
                }
            }
        }
        return result;
    }

    /** Get all objects at a specific hex coordinate. */
    public List<ObjectUnit> getObjectsAt(String mapId, HexCoord coord) throws SQLException {
        String sql = """
            SELECT id, map_id, group_id, q, r, name, obj_type, props_json
            FROM objects WHERE map_id = ? AND q = ? AND r = ? ORDER BY id
            """;
        List<ObjectUnit> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, mapId);
            ps.setInt(2, coord.q());
            ps.setInt(3, coord.r());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(rowToObject(rs));
                }
            }
        }
        return result;
    }

    /** Move an object to a new position. */
    public void moveObject(long id, HexCoord newPosition) throws SQLException {
        String sql = "UPDATE objects SET q = ?, r = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, newPosition.q());
            ps.setInt(2, newPosition.r());
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    /** Transfer an object to a different group and position. */
    public void transferObject(long id, long newGroupId, HexCoord newPosition) throws SQLException {
        String sql = "UPDATE objects SET group_id = ?, q = ?, r = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, newGroupId);
            ps.setInt(2, newPosition.q());
            ps.setInt(3, newPosition.r());
            ps.setLong(4, id);
            ps.executeUpdate();
        }
    }

    /** Delete an object. */
    public void deleteObject(long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM objects WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private ObjectUnit rowToObject(ResultSet rs) throws SQLException {
        return new ObjectUnit(
                rs.getLong("id"),
                rs.getString("map_id"),
                rs.getLong("group_id"),
                new HexCoord(rs.getInt("q"), rs.getInt("r")),
                rs.getString("name"),
                ObjectType.valueOf(rs.getString("obj_type")),
                parseProps(rs.getString("props_json")));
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
