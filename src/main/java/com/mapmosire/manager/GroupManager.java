package com.mapmosire.manager;

import com.mapmosire.model.GroupType;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnitGroup;
import com.mapmosire.store.GroupStore;
import com.mapmosire.store.TerraUnitStore;

import java.sql.SQLException;
import java.util.*;

/** Business logic layer above GroupStore. */
public class GroupManager implements AutoCloseable {

    private final GroupStore store;
    private final TerraUnitManager terraManager;

    public GroupManager(GroupStore store, TerraUnitManager terraManager) {
        this.store = store;
        this.terraManager = terraManager;
    }

    /**
     * Create a new group. Validates that all cells exist in the terra database.
     * @throws IllegalArgumentException if any cell is not in the terra data
     */
    public long createGroup(String name, GroupType type,
                            Set<HexCoord> cells, Map<String, String> props) throws SQLException {
        if (cells == null || cells.isEmpty()) {
            throw new IllegalArgumentException("Group must have at least one cell");
        }
        // Validate all cells exist in terra
        for (HexCoord cell : cells) {
            if (terraManager.get(cell) == null) {
                throw new IllegalArgumentException(
                        "Cell " + cell + " does not exist in terra data. Cannot create group '" + name + "'.");
            }
        }
        return store.createGroup(terraManager.getMapId(), name, type, cells, props);
    }

    public TerraUnitGroup getGroup(long id) throws SQLException {
        return store.getGroup(id);
    }

    public List<TerraUnitGroup> getGroupsByMap() throws SQLException {
        return store.getGroupsByMap(terraManager.getMapId());
    }

    public List<TerraUnitGroup> getGroupsAt(HexCoord coord) throws SQLException {
        return store.getGroupsAt(terraManager.getMapId(), coord);
    }

    public void addCells(long groupId, Set<HexCoord> cells) throws SQLException {
        for (HexCoord cell : cells) {
            if (terraManager.get(cell) == null) {
                throw new IllegalArgumentException("Cell " + cell + " does not exist in terra data");
            }
        }
        store.addCells(groupId, cells);
    }

    public void removeCells(long groupId, Set<HexCoord> cells) throws SQLException {
        store.removeCells(groupId, cells);
    }

    public void deleteGroup(long id) throws SQLException {
        store.deleteGroup(id);
    }

    /** Allows ObjectUnitManager to query group cells for validation. */
    Set<HexCoord> getGroupCells(long groupId) throws SQLException {
        return store.getGroupCells(groupId);
    }

    /** Allows ObjectUnitManager to validate group exists. */
    boolean groupExists(long groupId) throws SQLException {
        return store.getGroup(groupId) != null;
    }

    /** Get the map ID (delegates to TerraUnitManager). */
    public String getMapId() { return terraManager.getMapId(); }

    @Override
    public void close() throws SQLException {
        store.close();
    }
}
