package com.mapmosire;

import com.mapmosire.model.*;
import com.mapmosire.store.*;
import com.mapmosire.validate.MapValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class MapCoreIntegrationTest {

    private Path projectDir;

    @BeforeEach
    void setUp() throws Exception {
        projectDir = Files.createTempDirectory("mapmosire-e2e-");
    }

    @AfterEach
    void tearDown() throws Exception {
        try (var files = Files.walk(projectDir)) {
            files.sorted(Comparator.reverseOrder())
                    .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
        }
    }

    @Test
    void createFillValidateSaveReload() throws Exception {
        MapProject project = MapCore.create(projectDir, "测试地图", 10, 8);
        MapDef mapDef = project.primaryMap();
        assertThat(mapDef.grid().width()).isEqualTo(10);

        try (TerraUnitStore ts = MapCore.openTerraStore(mapDef, projectDir)) {
            ts.fill(mapDef.id(), 0, 9, 0, 7, 1, 0);
            assertThat(ts.count(mapDef.id())).isEqualTo(80);
        }

        long groupId;
        try (GroupStore gs = MapCore.openGroupStore(mapDef, projectDir)) {
            groupId = gs.createGroup(mapDef.id(), "上海", GroupType.CITY,
                    Set.of(new HexCoord(3,2),new HexCoord(4,2),new HexCoord(3,3),
                            new HexCoord(4,3),new HexCoord(5,3),new HexCoord(4,4)),
                    Map.of("population","24000000"));
        }

        try (ObjectStore os = MapCore.openObjectStore(mapDef, projectDir)) {
            long objId = os.createObject(mapDef.id(), groupId,
                    new HexCoord(4,3), "第三舰队", ObjectType.FLEET, Map.of("strength","80"));
            assertThat(objId).isGreaterThan(0);
        }

        try (var ts = MapCore.openTerraStore(mapDef, projectDir);
             var gs = MapCore.openGroupStore(mapDef, projectDir);
             var os = MapCore.openObjectStore(mapDef, projectDir)) {
            assertThat(MapValidator.validate(ts, gs, os, mapDef.id()).valid()).isTrue();
        }

        MapCore.save(project, projectDir);
        MapProject reloaded = MapCore.open(projectDir.resolve("manifest.json"));
        MapDef rm = reloaded.primaryMap();

        try (TerraUnitStore ts = MapCore.openTerraStore(rm, projectDir)) {
            assertThat(ts.get(rm.id(), new HexCoord(4,3)).terrainId()).isEqualTo(1);
        }
        try (GroupStore gs = MapCore.openGroupStore(rm, projectDir)) {
            assertThat(gs.getGroupsAt(rm.id(), new HexCoord(4,3))).hasSize(1);
        }
        try (ObjectStore os = MapCore.openObjectStore(rm, projectDir)) {
            assertThat(os.getObjectsAt(rm.id(), new HexCoord(4,3))).hasSize(1);
        }
    }
}
