package com.mapmosire.render;

import com.mapmosire.manager.TerraUnitManager;
import com.mapmosire.model.HexCoord;
import com.mapmosire.model.TerrainDef;
import com.mapmosire.model.TerraUnit;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Renders a hex-grid map to a PNG image using AWT Graphics2D.
 *
 * <p>Rendering rules:
 * - Pointy-top hexagons
 * - Terrain color fill
 * - Elevation brightness modulation
 * - River edge-to-center blue lines
 */
public final class HexRenderer {

    private static final double SQRT3 = Math.sqrt(3);

    private HexRenderer() {}

    /**
     * Render the hex grid to a BufferedImage.
     *
     * @param terraManager terrain data source
     * @param terrains     terrain dictionary (color per terrain ID)
     * @param hexSize      hex radius in pixels
     * @return rendered image
     */
    public static BufferedImage render(TerraUnitManager terraManager,
                                       List<TerrainDef> terrains,
                                       int hexSize) throws Exception {

        int width = terraManager.width();
        int height = terraManager.height();

        // Build terrain color lookup
        Map<Integer, Color> colorMap = terrains.stream()
                .collect(Collectors.toMap(TerrainDef::id, t -> Color.decode(t.color())));

        Color defaultColor = Color.GRAY;

        // Calculate image dimensions
        // Axial coords: (q,r) → x = size*(√3*q + √3/2*r), y = size*(1.5*r)
        // Image must cover all hex centers ± hex radius
        double hexWidth = SQRT3 * hexSize;
        double hexHeight = 2.0 * hexSize;
        // max x = size*(√3*w + √3/2*(h-1)) + hexWidth/2 (for hex radius)
        int imgWidth = (int) Math.ceil(hexSize * (SQRT3 * width + SQRT3 / 2 * (height - 1)) + hexWidth) + 2;
        // max y = size*(1.5*h + 0.5) + hexHeight
        int imgHeight = (int) Math.ceil(hexSize * (1.5 * height + 0.5)) + (int) hexHeight + 2;

        BufferedImage image = new BufferedImage(imgWidth, imgHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();

        try {
            // Enable anti-aliasing
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // White background
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, imgWidth, imgHeight);

            List<TerraUnit> cells = terraManager.getAll();
            for (TerraUnit unit : cells) {
                HexCoord coord = unit.coord();
                double cx = hexSize * (SQRT3 * coord.q() + SQRT3 / 2 * coord.r()) + hexWidth / 2;
                double cy = hexSize * (1.5 * coord.r()) + hexSize;

                Path2D hex = hexPolygon(cx, cy, hexSize);

                // Fill with terrain color, modulated by elevation
                Color baseColor = colorMap.getOrDefault(unit.terrainId(), defaultColor);
                Color fillColor = applyElevation(baseColor, unit.elevation());
                g.setColor(fillColor);
                g.fill(hex);

                // Hex outline
                g.setColor(Color.BLACK);
                g.setStroke(new BasicStroke(0.5f));
                g.draw(hex);

                // River, road, and ridge lines
                if (unit.hasRiver()) drawEdgeLines(g, cx, cy, hexSize, unit.riverMask(),
                        new Color(41, 128, 185, 200), 2.0f);
                if (unit.hasRoad())  drawEdgeLines(g, cx, cy, hexSize, unit.roadMask(),
                        new Color(139, 115, 85, 200), 1.5f);
                if (unit.hasRidge()) drawEdgeLines(g, cx, cy, hexSize, unit.ridgeMask(),
                        new Color(74, 55, 40, 180), 3.0f, true);
            }
        } finally {
            g.dispose();
        }

        return image;
    }

    /**
     * Render and save to a PNG file.
     */
    public static void renderToFile(TerraUnitManager terraManager,
                                    List<TerrainDef> terrains,
                                    int hexSize,
                                    Path outputPath) throws Exception {
        BufferedImage image = render(terraManager, terrains, hexSize);
        ImageIO.write(image, "PNG", outputPath.toFile());
    }

    /** Create the polygon shape for a pointy-top hexagon centered at (cx, cy). */
    static Path2D hexPolygon(double cx, double cy, double size) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(30 + 60 * i);
            double x = cx + size * Math.cos(angle);
            double y = cy + size * Math.sin(angle);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.closePath();
        return path;
    }

    /** Apply elevation-based brightness modulation. */
    static Color applyElevation(Color base, int elevation) {
        float factor;
        if (elevation < -5) {
            factor = 0.7f;
        } else if (elevation < 0) {
            factor = 0.7f + 0.3f * (elevation + 5) / 5.0f;
        } else if (elevation < 10) {
            factor = 1.0f + 0.3f * elevation / 10.0f;
        } else {
            factor = 1.3f;
        }

        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        float brightness = Math.min(1.0f, hsb[2] * factor);
        return Color.getHSBColor(hsb[0], hsb[1], brightness);
    }

    /** Draw lines from hex center to each active edge's midpoint. */
    static void drawEdgeLines(Graphics2D g, double cx, double cy, double size,
                               int mask, Color color, float strokeWidth) {
        drawEdgeLines(g, cx, cy, size, mask, color, strokeWidth, false);
    }

    /** Draw edge-to-center lines; if jagged, draw edge-to-edge through center. */
    static void drawEdgeLines(Graphics2D g, double cx, double cy, double size,
                               int mask, Color color, float strokeWidth, boolean jagged) {
        g.setColor(color);
        g.setStroke(new BasicStroke(strokeWidth));

        if (jagged) {
            // Connect pairs of active edges through center (ridge style)
            java.util.List<Integer> dirs = new java.util.ArrayList<>();
            for (int dir = 0; dir < 6; dir++) {
                if ((mask & (1 << dir)) != 0) dirs.add(dir);
            }
            for (int i = 0; i < dirs.size() - 1; i += 2) {
                int d1 = dirs.get(i), d2 = dirs.get(i + 1);
                double[] m1 = edgeMidpoint(cx, cy, size, d1);
                double[] m2 = edgeMidpoint(cx, cy, size, d2);
                g.drawLine((int) m1[0], (int) m1[1], (int) cx, (int) cy);
                g.drawLine((int) cx, (int) cy, (int) m2[0], (int) m2[1]);
            }
            // Odd remaining edge — draw center-to-edge
            if (dirs.size() % 2 == 1) {
                int last = dirs.get(dirs.size() - 1);
                double[] m = edgeMidpoint(cx, cy, size, last);
                g.drawLine((int) cx, (int) cy, (int) m[0], (int) m[1]);
            }
        } else {
            for (int dir = 0; dir < 6; dir++) {
                if ((mask & (1 << dir)) != 0) {
                    double[] m = edgeMidpoint(cx, cy, size, dir);
                    g.drawLine((int) cx, (int) cy, (int) m[0], (int) m[1]);
                }
            }
        }
    }

    /** Midpoint of hex edge at direction d (between vertex d and d+1). */
    private static double[] edgeMidpoint(double cx, double cy, double size, int dir) {
        double a1 = Math.toRadians(30 + 60 * dir);
        double a2 = Math.toRadians(30 + 60 * ((dir + 1) % 6));
        return new double[]{
                cx + size * (Math.cos(a1) + Math.cos(a2)) / 2,
                cy + size * (Math.sin(a1) + Math.sin(a2)) / 2
        };
    }
}
