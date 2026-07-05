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
        int w = 120, h = 80, hexSize = 6;

        var cfg = GenerationConfig.forSize(777L, Math.max(w, h));
        // Override size to match w,h
        cfg = new GenerationConfig(777L, w, h,
                cfg.continentalScale(), cfg.continentalOctaves(),
                cfg.ridgeScale(), cfg.ridgeOctaves(),
                cfg.detailScale(), cfg.detailOctaves(),
                cfg.riverThreshold(), cfg.windDirection(), cfg.moistureDecay());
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
