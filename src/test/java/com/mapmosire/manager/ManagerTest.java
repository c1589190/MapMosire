package com.mapmosire.manager;

import com.mapmosire.model.*;
import com.mapmosire.store.*;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

class ManagerTest {

    private Path terraPath, groupPath, objectPath;
    private TerraUnitManager terraManager;
    private GroupManager groupManager;
    private ObjectUnitManager objectManager;

    @BeforeEach
    void setUp() throws Exception {
        terraPath = Files.createTempFile("mgr-terra-", ".db");
        groupPath = Files.createTempFile("mgr-group-", ".db");
        objectPath = Files.createTempFile("mgr-obj-", ".db");
        terraManager = new TerraUnitManager(new TerraUnitStore(terraPath), "test", 10, 8);
        groupManager = new GroupManager(new GroupStore(groupPath), terraManager);
        objectManager = new ObjectUnitManager(new ObjectStore(objectPath), groupManager);
    }

    @AfterEach
    void tearDown() throws Exception {
        objectManager.close(); groupManager.close(); terraManager.close();
        Files.deleteIfExists(terraPath); Files.deleteIfExists(groupPath); Files.deleteIfExists(objectPath);
    }

    @Test
    void createGroupWithMissingCellThrows() throws Exception {
        terraManager.fill(0, 2, 0, 2, 1, 0);
        assertThatThrownBy(() -> groupManager.createGroup("Bad", GroupType.CITY,
                Set.of(new HexCoord(5,5)), Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not exist");
    }

    @Test
    void createObjectOutsideGroupThrows() throws Exception {
        terraManager.fill(0, 9, 0, 7, 1, 0);
        long gid = groupManager.createGroup("T", GroupType.CITY,
                Set.of(new HexCoord(3,2)), Map.of());
        assertThatThrownBy(() -> objectManager.createObject(gid,
                new HexCoord(9,7), "Bad", ObjectType.ARMY, Map.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not within group");
    }

    @Test
    void moveObjectOutsideGroupThrows() throws Exception {
        terraManager.fill(0, 9, 0, 7, 1, 0);
        long gid = groupManager.createGroup("T", GroupType.CITY,
                Set.of(new HexCoord(3,2),new HexCoord(4,2)), Map.of());
        long oid = objectManager.createObject(gid, new HexCoord(3,2), "U", ObjectType.ARMY, Map.of());
        assertThatThrownBy(() -> objectManager.moveObject(oid, new HexCoord(9,9)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("outside group");
    }

    @Test
    void transferObjectWorks() throws Exception {
        terraManager.fill(0, 9, 0, 7, 1, 0);
        long ga = groupManager.createGroup("A", GroupType.CITY,
                Set.of(new HexCoord(1,1),new HexCoord(2,2)), Map.of());
        long gb = groupManager.createGroup("B", GroupType.PROVINCE,
                Set.of(new HexCoord(5,5),new HexCoord(6,6)), Map.of());
        long oid = objectManager.createObject(ga, new HexCoord(1,1), "T", ObjectType.ARMY, Map.of());
        objectManager.transferObject(oid, gb, new HexCoord(5,5));
        ObjectUnit obj = objectManager.getObject(oid);
        assertThat(obj.groupId()).isEqualTo(gb);
        assertThat(obj.position()).isEqualTo(new HexCoord(5,5));
    }

    @Test
    void terraPartialUpdate() throws Exception {
        terraManager.set(new HexCoord(1,1), 1, 100);
        terraManager.setTerrain(new HexCoord(1,1), 3);
        assertThat(terraManager.get(new HexCoord(1,1)).terrainId()).isEqualTo(3);
        assertThat(terraManager.get(new HexCoord(1,1)).elevation()).isEqualTo(100);
        terraManager.setElevation(new HexCoord(1,1), 200);
        assertThat(terraManager.get(new HexCoord(1,1)).elevation()).isEqualTo(200);
    }
}
