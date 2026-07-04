package com.mapmosire.generator;

import com.mapmosire.generator.step.HexExportStep;
import com.mapmosire.manager.TerraUnitManager;
import com.mapmosire.model.TerrainDef;
import com.mapmosire.render.HexRenderer;
import com.mapmosire.store.TerraUnitStore;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuickRenderTest {

    @Test
    void renderVisibleHex() throws Exception {
        long seed = 777L;
        int w = 120, h = 80, hexSize = 6;

        var cfg = new GenerationConfig(seed, w, h,
                0.5f, 8, 0.8f, 10f, 0.03f, 4, 0.45f, 30f, 0, 0.003f);
        GeneratedMap result = ContinentGenerator.generate(cfg, null);
        assertThat(result.terraUnits()).hasSize(w * h);

        Path tmpDir = Files.createTempDirectory("qr-");
        Path dbPath = tmpDir.resolve("terra.db");
        try (TerraUnitStore store = new TerraUnitStore(dbPath)) {
            store.putBatch("main", result.terraUnits());
        }

        TerraUnitManager tm = new TerraUnitManager(
                new TerraUnitStore(dbPath), "main", w, h);
        List<TerrainDef> terrains = HexExportStep.terrainDict();
        Path out = Path.of("/home/cna/MapMosire/test-data/generated/quick.png");
        Files.createDirectories(out.getParent());
        HexRenderer.renderToFile(tm, terrains, hexSize, out);
        tm.close();

        System.out.println("Rendered " + out + " (" + Files.size(out) + " bytes)");
        assertThat(Files.size(out)).isGreaterThan(1000);
    }
}
