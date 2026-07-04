package com.mapmosire.store;

import com.mapmosire.model.GroupType;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnitGroup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GroupStoreTest {

    private Path dbPath;
    private GroupStore store;
    private static final String MAP_ID = "test";

    @BeforeEach
    void setUp() throws Exception {
        dbPath = Files.createTempFile("group-test-", ".db");
        store = new GroupStore(dbPath);
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
        Files.deleteIfExists(dbPath);
    }

    @Test
    void createAndGet() throws Exception {
        Set<HexCoord> cells = Set.of(
                new HexCoord(3, 2), new HexCoord(4, 2), new HexCoord(3, 3),
                new HexCoord(4, 3), new HexCoord(5, 3), new HexCoord(4, 4));
        long id = store.createGroup(MAP_ID, "上海", GroupType.CITY, cells,
                Map.of("population", "24000000"));

        TerraUnitGroup group = store.getGroup(id);
        assertThat(group.name()).isEqualTo("上海");
        assertThat(group.type()).isEqualTo(GroupType.CITY);
        assertThat(group.cells()).containsExactlyInAnyOrderElementsOf(cells);
        assertThat(group.properties()).containsEntry("population", "24000000");
    }

    @Test
    void getGroupNotFound() throws Exception {
        assertThat(store.getGroup(99999)).isNull();
    }

    @Test
    void getGroupsAt() throws Exception {
        // Create two overlapping groups
        Set<HexCoord> city1 = Set.of(new HexCoord(5, 5), new HexCoord(6, 5));
        Set<HexCoord> region1 = Set.of(new HexCoord(5, 5), new HexCoord(6, 5), new HexCoord(5, 6));
        store.createGroup(MAP_ID, "CityA", GroupType.CITY, city1, Map.of());
        store.createGroup(MAP_ID, "RegionA", GroupType.REGION, region1, Map.of());

        // (5,5) should be in both groups
        List<TerraUnitGroup> groups = store.getGroupsAt(MAP_ID, new HexCoord(5, 5));
        assertThat(groups).hasSize(2);

        // (5,6) should be in RegionA only
        groups = store.getGroupsAt(MAP_ID, new HexCoord(5, 6));
        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).name()).isEqualTo("RegionA");
    }

    @Test
    void addAndRemoveCells() throws Exception {
        long id = store.createGroup(MAP_ID, "TestProv", GroupType.PROVINCE,
                Set.of(new HexCoord(0, 0)), Map.of());

        store.addCells(id, Set.of(new HexCoord(0, 1), new HexCoord(1, 0)));
        TerraUnitGroup group = store.getGroup(id);
        assertThat(group.cells()).hasSize(3);

        store.removeCells(id, Set.of(new HexCoord(0, 1)));
        group = store.getGroup(id);
        assertThat(group.cells()).hasSize(2);
        assertThat(group.cells()).doesNotContain(new HexCoord(0, 1));
    }

    @Test
    void deleteGroup() throws Exception {
        long id = store.createGroup(MAP_ID, "ToDelete", GroupType.CITY,
                Set.of(new HexCoord(0, 0)), Map.of());
        store.deleteGroup(id);
        assertThat(store.getGroup(id)).isNull();
        assertThat(store.getGroupCells(id)).isEmpty();
    }
}
