package com.mapmosire.render;

import com.mapmosire.manager.TerraUnitManager;
import com.mapmosire.model.*;
import com.mapmosire.store.TerraUnitStore;
import org.junit.jupiter.api.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class HexRendererTest {

    private Path dbPath;
    private TerraUnitManager tm;
    private List<TerrainDef> terrains;

    @BeforeEach
    void setUp() throws Exception {
        dbPath = Files.createTempFile("hr-", ".db");
        tm = new TerraUnitManager(new TerraUnitStore(dbPath), "test", 6, 4);
        terrains = List.of(
                new TerrainDef(0,"海洋","#1a5276"), new TerrainDef(1,"平原","#27ae60"),
                new TerrainDef(2,"丘陵","#7d8c4e"), new TerrainDef(3,"山地","#7f7f7f"),
                new TerrainDef(4,"沙漠","#d4a853"));
    }

    @AfterEach
    void tearDown() throws Exception { tm.close(); Files.deleteIfExists(dbPath); }

    @Test
    void renderBasic() throws Exception {
        for (int q=0;q<6;q++) for (int r=0;r<4;r++)
            tm.set(new HexCoord(q,r), (q+r)%terrains.size(), 0);
        BufferedImage img = HexRenderer.render(tm, terrains, 24);
        assertThat(img.getWidth()).isGreaterThan(100);
    }

    @Test
    void renderWithFeatures() throws Exception {
        tm.set(new HexCoord(2,2), 1, 0, (1<<0)|(1<<3), 0, 0);       // river
        tm.set(new HexCoord(3,2), 1, 0, 0, (1<<1)|(1<<4), 0);       // road
        tm.set(new HexCoord(4,2), 3, 8, 0, 0, (1<<0)|(1<<3));       // ridge
        BufferedImage img = HexRenderer.render(tm, terrains, 24);
        assertThat(img).isNotNull();
    }

    @Test
    void saveToFile() throws Exception {
        tm.fill(0,5,0,3,1,0);
        Path out = Files.createTempFile("map-", ".png");
        try { HexRenderer.renderToFile(tm, terrains, 24, out);
              assertThat(Files.size(out)).isGreaterThan(100); }
        finally { Files.deleteIfExists(out); }
    }

    @Test
    void hexPolygonClosed() {
        var p = HexRenderer.hexPolygon(100,100,30);
        assertThat(p.contains(100,100)).isTrue();
    }

    @Test
    void elevationBrightness() {
        Color base = new Color(100,150,50);
        Color lo = HexRenderer.applyElevation(base, -10);
        Color hi = HexRenderer.applyElevation(base, 15);
        float[] loHSB = Color.RGBtoHSB(lo.getRed(), lo.getGreen(), lo.getBlue(), null);
        float[] hiHSB = Color.RGBtoHSB(hi.getRed(), hi.getGreen(), hi.getBlue(), null);
        assertThat(hiHSB[2]).isGreaterThan(loHSB[2]);
    }
}
