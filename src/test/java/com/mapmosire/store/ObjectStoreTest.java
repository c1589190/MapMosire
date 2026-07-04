package com.mapmosire.store;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.ObjectType;
import com.mapmosire.model.ObjectUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ObjectStoreTest {

    private Path dbPath;
    private ObjectStore store;
    private static final String MAP_ID = "test";

    @BeforeEach
    void setUp() throws Exception {
        dbPath = Files.createTempFile("object-test-", ".db");
        store = new ObjectStore(dbPath);
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
        Files.deleteIfExists(dbPath);
    }

    @Test
    void createAndGet() throws Exception {
        HexCoord pos = new HexCoord(4, 3);
        long id = store.createObject(MAP_ID, 100L, pos, "第三舰队",
                ObjectType.FLEET, Map.of("strength", "80"));

        ObjectUnit obj = store.getObject(id);
        assertThat(obj.name()).isEqualTo("第三舰队");
        assertThat(obj.type()).isEqualTo(ObjectType.FLEET);
        assertThat(obj.groupId()).isEqualTo(100L);
        assertThat(obj.position()).isEqualTo(pos);
        assertThat(obj.properties()).containsEntry("strength", "80");
    }

    @Test
    void getObjectsAt() throws Exception {
        HexCoord pos = new HexCoord(5, 5);
        store.createObject(MAP_ID, 1L, pos, "Army A", ObjectType.ARMY, Map.of());
        store.createObject(MAP_ID, 2L, pos, "Character X", ObjectType.CHARACTER, Map.of());
        store.createObject(MAP_ID, 1L, new HexCoord(3, 3), "Army B", ObjectType.ARMY, Map.of());

        List<ObjectUnit> atPos = store.getObjectsAt(MAP_ID, pos);
        assertThat(atPos).hasSize(2);
    }

    @Test
    void getObjectsByGroup() throws Exception {
        store.createObject(MAP_ID, 10L, new HexCoord(0, 0), "A", ObjectType.ARMY, Map.of());
        store.createObject(MAP_ID, 10L, new HexCoord(1, 1), "B", ObjectType.FLEET, Map.of());
        store.createObject(MAP_ID, 20L, new HexCoord(0, 0), "C", ObjectType.ORGANIZATION, Map.of());

        List<ObjectUnit> group10 = store.getObjectsByGroup(10L);
        assertThat(group10).hasSize(2);

        List<ObjectUnit> group20 = store.getObjectsByGroup(20L);
        assertThat(group20).hasSize(1);
    }

    @Test
    void moveObject() throws Exception {
        long id = store.createObject(MAP_ID, 1L, new HexCoord(0, 0),
                "Unit", ObjectType.ARMY, Map.of());

        store.moveObject(id, new HexCoord(5, 5));
        ObjectUnit moved = store.getObject(id);
        assertThat(moved.position()).isEqualTo(new HexCoord(5, 5));
    }

    @Test
    void transferObject() throws Exception {
        long id = store.createObject(MAP_ID, 1L, new HexCoord(0, 0),
                "Unit", ObjectType.ARMY, Map.of());

        store.transferObject(id, 2L, new HexCoord(3, 3));
        ObjectUnit transferred = store.getObject(id);
        assertThat(transferred.groupId()).isEqualTo(2L);
        assertThat(transferred.position()).isEqualTo(new HexCoord(3, 3));
    }

    @Test
    void deleteObject() throws Exception {
        long id = store.createObject(MAP_ID, 1L, new HexCoord(0, 0),
                "Unit", ObjectType.ARMY, Map.of());
        store.deleteObject(id);
        assertThat(store.getObject(id)).isNull();
    }
}
