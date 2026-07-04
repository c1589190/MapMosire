package com.mapmosire.render;

import com.mapmosire.manager.TerraUnitManager;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerrainDef;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.sql.SQLException;
import java.nio.file.Path;
import java.util.*;

/**
 * Imports terrain data from a PNG image.
 * <p>
 * Each pixel (x, y) maps to hex coord (q=x, r=y).
 * The pixel's RGB color is matched against TerrainDef colors
 * to determine the terrain type.
 */
public final class ImageImporter {

    private ImageImporter() {}

    /**
     * Import terrain data from a PNG image.
     *
     * @param imagePath     input PNG file
     * @param terraManager  target terrain manager
     * @param terrains      terrain dictionary for color→ID mapping
     * @return import result with statistics
     */
    public static ImportResult importFromImage(Path imagePath,
                                                TerraUnitManager terraManager,
                                                List<TerrainDef> terrains) throws IOException, SQLException {

        BufferedImage image = ImageIO.read(imagePath.toFile());
        if (image == null) {
            throw new IOException("Failed to read image: " + imagePath);
        }

        // Build color → terrainId lookup table
        Map<Integer, Integer> colorToTerrain = new HashMap<>();
        for (TerrainDef t : terrains) {
            colorToTerrain.put(Color.decode(t.color()).getRGB() & 0xFFFFFF, t.id());
        }

        int width = Math.min(image.getWidth(), terraManager.width());
        int height = Math.min(image.getHeight(), terraManager.height());
        int totalCells = width * height;
        int matchedCells = 0;
        int unmatchedCells = 0;
        Set<Integer> unmatchedColors = new LinkedHashSet<>();

        for (int q = 0; q < width; q++) {
            for (int r = 0; r < height; r++) {
                int rgb = image.getRGB(q, r) & 0xFFFFFF; // strip alpha
                Integer terrainId = colorToTerrain.get(rgb);

                if (terrainId != null) {
                    terraManager.setTerrain(new HexCoord(q, r), terrainId);
                    matchedCells++;
                } else {
                    unmatchedCells++;
                    unmatchedColors.add(rgb);
                }
            }
        }

        return new ImportResult(totalCells, matchedCells, unmatchedCells,
                unmatchedColors.stream()
                        .map(rgb -> new Color(rgb))
                        .toList());
    }

    /**
     * Result of an image import operation.
     */
    public record ImportResult(
            int totalCells,
            int matchedCells,
            int unmatchedCells,
            List<Color> unmatchedColors
    ) {
        public boolean fullyMatched() {
            return unmatchedCells == 0;
        }
    }
}
