package com.mapmosire.store;

import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerraUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TerraUnitStoreTest {

    private Path dbPath;
    private TerraUnitStore store;
    private static final String MAP_ID = "test";

    @BeforeEach
    void setUp() throws Exception {
        dbPath = Files.createTempFile("terra-test-", ".db");
        store = new TerraUnitStore(dbPath);
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
        Files.deleteIfExists(dbPath);
    }

    @Test
    void putAndGet() throws Exception {
        HexCoord coord = new HexCoord(3, 2);
        TerraUnit unit = new TerraUnit(coord, 1, 100);
        store.put(MAP_ID, unit);

        TerraUnit got = store.get(MAP_ID, coord);
        assertThat(got).isNotNull();
        assertThat(got.terrainId()).isEqualTo(1);
        assertThat(got.elevation()).isEqualTo(100);
        assertThat(got.riverMask()).isEqualTo(0);
    }

    @Test
    void getMissingReturnsNull() throws Exception {
        assertThat(store.get(MAP_ID, new HexCoord(999, 999))).isNull();
    }

    @Test
    void fillRegion() throws Exception {
        store.fill(MAP_ID, 0, 2, 0, 1, 3, 50); // 3x2=6 cells

        assertThat(store.get(MAP_ID, new HexCoord(0, 0)).terrainId()).isEqualTo(3);
        assertThat(store.get(MAP_ID, new HexCoord(2, 1)).elevation()).isEqualTo(50);
        assertThat(store.count(MAP_ID)).isEqualTo(6);
    }

    @Test
    void putBatch() throws Exception {
        List<TerraUnit> units = List.of(
                new TerraUnit(new HexCoord(0, 0), 0, -10),
                new TerraUnit(new HexCoord(0, 1), 1, 0, 3, 0, 0),   // riverMask=0b000011
                new TerraUnit(new HexCoord(1, 0), 2, 10, (1 << 1) | (1 << 4), 0, 0) // edges 1,4
        );
        store.putBatch(MAP_ID, units);

        assertThat(store.count(MAP_ID)).isEqualTo(3);
        TerraUnit riverCell = store.get(MAP_ID, new HexCoord(0, 1));
        assertThat(riverCell.hasRiver()).isTrue();
        assertThat(riverCell.hasRiverOnEdge(0)).isTrue();
        assertThat(riverCell.hasRiverOnEdge(1)).isTrue();
        assertThat(riverCell.hasRiverOnEdge(2)).isFalse();

        TerraUnit multiRiverCell = store.get(MAP_ID, new HexCoord(1, 0));
        assertThat(multiRiverCell.hasRiverOnEdge(1)).isTrue();
        assertThat(multiRiverCell.hasRiverOnEdge(4)).isTrue();
    }

    @Test
    void overwriteCell() throws Exception {
        HexCoord coord = new HexCoord(1, 1);
        store.put(MAP_ID, new TerraUnit(coord, 0, 0));
        store.put(MAP_ID, new TerraUnit(coord, 4, 200, 7, 0, 0));
        TerraUnit updated = store.get(MAP_ID, coord);
        assertThat(updated.terrainId()).isEqualTo(4);
        assertThat(updated.elevation()).isEqualTo(200);
    }
}
