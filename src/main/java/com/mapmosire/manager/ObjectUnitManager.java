package com.mapmosire.manager;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.ObjectType;
import com.mapmosire.model.ObjectUnit;
import com.mapmosire.store.ObjectStore;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** Business logic layer above ObjectStore. */
public class ObjectUnitManager implements AutoCloseable {

    private final ObjectStore store;
    private final GroupManager groupManager;

    public ObjectUnitManager(ObjectStore store, GroupManager groupManager) {
        this.store = store;
        this.groupManager = groupManager;
    }

    /**
     * Create a new object. Validates that:
     * - The group exists
     * - The position is within the group's cell set
     */
    public long createObject(long groupId, HexCoord position,
                             String name, ObjectType type,
                             Map<String, String> props) throws SQLException {
        if (!groupManager.groupExists(groupId)) {
            throw new IllegalArgumentException("Group " + groupId + " does not exist");
        }
        var groupCells = groupManager.getGroupCells(groupId);
        if (!groupCells.contains(position)) {
            throw new IllegalArgumentException(
                    "Position " + position + " is not within group " + groupId + " cells");
        }
        return store.createObject(groupManager.getMapId(), groupId, position, name, type, props);
    }

    public ObjectUnit getObject(long id) throws SQLException {
        return store.getObject(id);
    }

    public List<ObjectUnit> getObjectsAt(HexCoord coord) throws SQLException {
        return store.getObjectsAt(groupManager.getMapId(), coord);
    }

    public List<ObjectUnit> getObjectsByGroup(long groupId) throws SQLException {
        return store.getObjectsByGroup(groupId);
    }

    /**
     * Move object to a new position within the same group.
     * Validates the new position is still within the group.
     */
    public void moveObject(long id, HexCoord newPosition) throws SQLException {
        ObjectUnit obj = store.getObject(id);
        if (obj == null) throw new IllegalArgumentException("Object " + id + " does not exist");
        var groupCells = groupManager.getGroupCells(obj.groupId());
        if (!groupCells.contains(newPosition)) {
            throw new IllegalArgumentException(
                    "Cannot move object " + id + " to " + newPosition
                            + " — position is outside group " + obj.groupId());
        }
        store.moveObject(id, newPosition);
    }

    /**
     * Transfer an object to a different group and position.
     * Validates the new position is within the new group.
     */
    public void transferObject(long id, long newGroupId, HexCoord newPosition) throws SQLException {
        if (!groupManager.groupExists(newGroupId)) {
            throw new IllegalArgumentException("Group " + newGroupId + " does not exist");
        }
        var groupCells = groupManager.getGroupCells(newGroupId);
        if (!groupCells.contains(newPosition)) {
            throw new IllegalArgumentException(
                    "Position " + newPosition + " is not within group " + newGroupId + " cells");
        }
        store.transferObject(id, newGroupId, newPosition);
    }

    @Override
    public void close() throws SQLException {
        store.close();
    }
}
