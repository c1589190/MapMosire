package com.mapmosire.render;

import com.mapmosire.manager.TerraUnitManager;
import com.mapmosire.model.*;
import com.mapmosire.store.TerraUnitStore;
import org.junit.jupiter.api.*;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ImageImporterTest {

    private Path dbPath;
    private TerraUnitManager tm;
    private List<TerrainDef> terrains;

    @BeforeEach
    void setUp() throws Exception {
        dbPath = Files.createTempFile("ii-", ".db");
        tm = new TerraUnitManager(new TerraUnitStore(dbPath), "test", 4, 3);
        terrains = List.of(
                new TerrainDef(0,"海洋","#1a5276"), new TerrainDef(1,"平原","#27ae60"),
                new TerrainDef(2,"沙漠","#d4a853"));
    }

    @AfterEach
    void tearDown() throws Exception { tm.close(); Files.deleteIfExists(dbPath); }

    @Test
    void importSolidColor() throws Exception {
        BufferedImage img = new BufferedImage(4,3, BufferedImage.TYPE_INT_RGB);
        Color g = Color.decode("#27ae60");
        for (int x=0;x<4;x++) for (int y=0;y<3;y++) img.setRGB(x,y,g.getRGB());
        Path p = Files.createTempFile("s-",".png");
        try { ImageIO.write(img,"PNG",p.toFile());
              tm.fill(0,3,0,2,2,0);
              var r = ImageImporter.importFromImage(p,tm,terrains);
              assertThat(r.matchedCells()).isEqualTo(12);
              assertThat(tm.get(new HexCoord(0,0)).terrainId()).isEqualTo(1);
        } finally { Files.deleteIfExists(p); }
    }

    @Test
    void importMixedColors() throws Exception {
        BufferedImage img = new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB);
        img.setRGB(0,0,Color.decode("#1a5276").getRGB());
        img.setRGB(1,0,Color.decode("#27ae60").getRGB());
        img.setRGB(0,1,Color.decode("#d4a853").getRGB());
        img.setRGB(1,1,Color.decode("#27ae60").getRGB());
        Path p = Files.createTempFile("m-",".png");
        try { ImageIO.write(img,"PNG",p.toFile());
              var r = ImageImporter.importFromImage(p,tm,terrains);
              assertThat(r.matchedCells()).isEqualTo(4);
              assertThat(tm.get(new HexCoord(0,0)).terrainId()).isEqualTo(0);
              assertThat(tm.get(new HexCoord(1,0)).terrainId()).isEqualTo(1);
        } finally { Files.deleteIfExists(p); }
    }

    @Test
    void unmatchedColor() throws Exception {
        BufferedImage img = new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB);
        img.setRGB(0,0,new Color(255,0,255).getRGB());
        img.setRGB(1,0,Color.decode("#27ae60").getRGB());
        img.setRGB(0,1,Color.decode("#27ae60").getRGB());
        img.setRGB(1,1,Color.decode("#27ae60").getRGB());
        Path p = Files.createTempFile("u-",".png");
        try { ImageIO.write(img,"PNG",p.toFile());
              var r = ImageImporter.importFromImage(p,tm,terrains);
              assertThat(r.matchedCells()).isEqualTo(3);
              assertThat(r.unmatchedCells()).isEqualTo(1);
        } finally { Files.deleteIfExists(p); }
    }
}
