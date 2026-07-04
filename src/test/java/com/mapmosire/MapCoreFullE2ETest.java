package com.mapmosire;

import com.mapmosire.manager.*;
import com.mapmosire.model.*;
import com.mapmosire.render.*;
import com.mapmosire.store.*;
import com.mapmosire.validate.*;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class MapCoreFullE2ETest {

    @Test
    void fullRoundTrip() throws Exception {
        Path dir = Files.createTempDirectory("mapmosire-full-");
        try {
            MapProject project = MapCore.create(dir, "演示地图", 16, 12);
            MapDef mapDef = project.primaryMap();

            TerraUnitManager tm = new TerraUnitManager(
                    MapCore.openTerraStore(mapDef, dir), mapDef.id(), 16, 12);

            // Fill terrain pattern
            for (int q = 0; q < 16; q++) {
                for (int r = 0; r < 12; r++) {
                    int t, e = 0;
                    if (q < 2 || r < 2)      { t = 0; e = -5; }
                    else if (q > 12 || r > 9) { t = 3; e = 8; }
                    else if (q > 9 && r > 6)  { t = 4; e = 3; }
                    else if ((q + r) % 3 == 0) { t = 2; e = 2; }
                    else                       { t = 1; e = 0; }
                    tm.set(new HexCoord(q, r), t, e);
                }
            }

            // Rivers (blue)
            for (int i = 5; i <= 7; i++)
                tm.setRiver(new HexCoord(i, 4), (1 << 0) | (1 << 3));
            tm.setRiver(new HexCoord(3, 3), (1 << 1) | (1 << 4));

            // Roads (brown) — horizontal road across plains
            for (int q = 4; q <= 10; q++)
                tm.setRoad(new HexCoord(q, 6), (1 << 0) | (1 << 3));

            // Ridges (dark gray) — mountain range
            for (int q = 11; q <= 14; q++) {
                tm.setRidge(new HexCoord(q, 8), (1 << 0) | (1 << 3));
                tm.setRidge(new HexCoord(q, 9), (1 << 0) | (1 << 3));
            }
            tm.setRidge(new HexCoord(13, 9), (1 << 1) | (1 << 4));

            assertThat(tm.cellCount()).isEqualTo(192);

            // Export PNG
            Path pngPath = dir.resolve("map.png");
            HexRenderer.renderToFile(tm, mapDef.terrains(), 30, pngPath);
            assertThat(Files.size(pngPath)).isGreaterThan(1000);

            // Import exact-color PNG test
            Path importPng = dir.resolve("import-src.png");
            BufferedImage src = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
            src.setRGB(0,0, java.awt.Color.decode("#1a5276").getRGB());
            src.setRGB(1,0, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(2,0, java.awt.Color.decode("#d4a853").getRGB());
            src.setRGB(3,0, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(0,1, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(1,1, java.awt.Color.decode("#d4a853").getRGB());
            src.setRGB(2,1, java.awt.Color.decode("#1a5276").getRGB());
            src.setRGB(3,1, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(0,2, java.awt.Color.decode("#d4a853").getRGB());
            src.setRGB(1,2, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(2,2, java.awt.Color.decode("#27ae60").getRGB());
            src.setRGB(3,2, java.awt.Color.decode("#d4a853").getRGB());
            javax.imageio.ImageIO.write(src, "PNG", importPng.toFile());

            TerraUnitManager tm2 = new TerraUnitManager(
                    new TerraUnitStore(Files.createTempFile(dir, "imp-", ".db")), "imported", 4, 3);
            tm2.fill(0, 3, 0, 2, 0, 0);
            var r = ImageImporter.importFromImage(importPng, tm2, mapDef.terrains());
            assertThat(r.matchedCells()).isEqualTo(12);
            assertThat(r.fullyMatched()).isTrue();
            tm2.close();

            // Groups + Objects + Validate
            GroupManager gm = new GroupManager(MapCore.openGroupStore(mapDef, dir), tm);
            long cid = gm.createGroup("港口城", GroupType.CITY,
                    Set.of(new HexCoord(4,4),new HexCoord(5,4),new HexCoord(4,5),
                            new HexCoord(5,5),new HexCoord(6,5)),
                    Map.of("population","50000"));
            ObjectUnitManager om = new ObjectUnitManager(MapCore.openObjectStore(mapDef, dir), gm);
            om.createObject(cid, new HexCoord(4,4), "第一舰队", ObjectType.FLEET,
                    Map.of("strength","100"));
            assertThat(MapValidator.validate(
                    MapCore.openTerraStore(mapDef, dir),
                    MapCore.openGroupStore(mapDef, dir),
                    MapCore.openObjectStore(mapDef, dir), mapDef.id()).valid()).isTrue();

            // Save + reload
            MapCore.save(project, dir);
            MapProject reloaded = MapCore.open(dir.resolve("manifest.json"));
            assertThat(reloaded.primaryMap().name()).isEqualTo("演示地图");

            // Save demo PNG
            Path demoDir = Path.of("/home/cna/MapMosire/test-data/demo");
            Files.createDirectories(demoDir);
            Files.copy(pngPath, demoDir.resolve("map.png"), StandardCopyOption.REPLACE_EXISTING);

            tm.close(); gm.close(); om.close();
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(Comparator.reverseOrder())
                        .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
            }
        }
    }
}
