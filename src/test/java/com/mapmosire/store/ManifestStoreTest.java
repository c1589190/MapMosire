package com.mapmosire.store;

import com.mapmosire.model.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ManifestStoreTest {

    @Test
    void roundTrip() throws Exception {
        MapProject project = new MapProject(1,
                List.of(
                        new PropertySchema("population", "人口", PropertyType.INT, "0", null),
                        new PropertySchema("controller", "控制者", PropertyType.STRING, "", null)
                ),
                List.of(
                        new MapDef("main", "主地图",
                                new GridDef(120, 80, "hex_axial"),
                                List.of(
                                        new TerrainDef(0, "海洋", "#1a5276"),
                                        new TerrainDef(1, "平原", "#27ae60"),
                                        new TerrainDef(2, "丘陵", "#7d8c4e"),
                                        new TerrainDef(3, "山地", "#7f7f7f")
                                ),
                                Map.of(
                                        "terraUnits", "terra.db",
                                        "terraUnitGroups", "groups.db",
                                        "objectUnits", "objects.db"
                                )
                        )
                )
        );

        Path manifestPath = Files.createTempFile("manifest-test-", ".json");
        try {
            ManifestStore.save(project, manifestPath);
            MapProject loaded = ManifestStore.load(manifestPath);

            assertThat(loaded.formatVersion()).isEqualTo(1);
            assertThat(loaded.propertySchemas()).hasSize(2);
            assertThat(loaded.maps()).hasSize(1);

            MapDef map = loaded.primaryMap();
            assertThat(map.id()).isEqualTo("main");
            assertThat(map.grid().width()).isEqualTo(120);
            assertThat(map.grid().height()).isEqualTo(80);
            assertThat(map.grid().topology()).isEqualTo("hex_axial");
            assertThat(map.terrains()).hasSize(4);
            assertThat(map.terraPath()).isEqualTo("terra.db");
            assertThat(map.groupPath()).isEqualTo("groups.db");
            assertThat(map.objectPath()).isEqualTo("objects.db");
        } finally {
            Files.deleteIfExists(manifestPath);
        }
    }
}
