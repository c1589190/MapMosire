package com.mapmosire.validate;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.ObjectUnit;
import com.mapmosire.model.TerraUnitGroup;
import com.mapmosire.model.ValidationResult;
import com.mapmosire.store.GroupStore;
import com.mapmosire.store.ObjectStore;
import com.mapmosire.store.TerraUnitStore;

import java.sql.SQLException;
import java.util.*;

/**
 * Validates referential integrity across the three databases.
 */
public final class MapValidator {

    private MapValidator() {}

    /**
     * Validate that every ObjectUnit's position is within its parent Group's cell set.
     */
    public static ValidationResult validateObjectsInGroups(
            ObjectStore objStore, GroupStore grpStore, String mapId) throws SQLException {

        List<String> errors = new ArrayList<>();
        // Get all groups for this map and collect all objects
        List<TerraUnitGroup> groups = grpStore.getGroupsByMap(mapId);
        Set<Long> groupIds = new HashSet<>();
        Map<Long, Set<HexCoord>> groupCellCache = new HashMap<>();

        for (TerraUnitGroup g : groups) {
            groupIds.add(g.id());
            groupCellCache.put(g.id(), g.cells());
        }

        // Check each object's position against its group's cells
        for (TerraUnitGroup group : groups) {
            for (ObjectUnit obj : objStore.getObjectsByGroup(group.id())) {
                Set<HexCoord> groupCells = groupCellCache.get(obj.groupId());
                if (groupCells == null) {
                    errors.add("Object " + obj.id() + " (" + obj.name()
                            + ") references non-existent group " + obj.groupId());
                } else if (!groupCells.contains(obj.position())) {
                    errors.add("Object " + obj.id() + " (" + obj.name()
                            + ") at " + obj.position()
                            + " is outside its group " + obj.groupId()
                            + " (" + group.name() + ") cells");
                }
            }
        }

        if (errors.isEmpty()) {
            return ValidationResult.ok();
        }
        return ValidationResult.fail(errors);
    }

    /**
     * Validate that all Group cells reference existing TerraUnits.
     */
    public static ValidationResult validateGroupCellsExist(
            TerraUnitStore terraStore, GroupStore grpStore, String mapId) throws SQLException {

        List<String> errors = new ArrayList<>();
        List<TerraUnitGroup> groups = grpStore.getGroupsByMap(mapId);

        for (TerraUnitGroup group : groups) {
            for (HexCoord cell : group.cells()) {
                if (terraStore.get(mapId, cell) == null) {
                    errors.add("Group " + group.id() + " (" + group.name()
                            + ") references cell " + cell
                            + " which does not exist in terra units");
                }
            }
        }

        if (errors.isEmpty()) {
            return ValidationResult.ok();
        }
        return ValidationResult.fail(errors);
    }

    /**
     * Full validation: groups → terra integrity, then objects → group integrity.
     */
    public static ValidationResult validate(
            TerraUnitStore terraStore, GroupStore grpStore,
            ObjectStore objStore, String mapId) throws SQLException {

        List<String> allErrors = new ArrayList<>();

        ValidationResult groupCheck = validateGroupCellsExist(terraStore, grpStore, mapId);
        if (!groupCheck.valid()) {
            allErrors.addAll(groupCheck.errors());
        }

        ValidationResult objectCheck = validateObjectsInGroups(objStore, grpStore, mapId);
        if (!objectCheck.valid()) {
            allErrors.addAll(objectCheck.errors());
        }

        if (allErrors.isEmpty()) {
            return ValidationResult.ok();
        }
        return ValidationResult.fail(allErrors);
    }
}
