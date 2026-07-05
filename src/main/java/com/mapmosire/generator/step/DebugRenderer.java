package com.mapmosire.generator.step;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/**
 * Renders boolean and elevation masks as simple PNG images for debugging.
 * Each hex cell = 1 pixel (or scaled).
 */
public final class DebugRenderer {

    private DebugRenderer() {}

    /** Render a boolean mask as a grayscale PNG (white=true, black=false). */
    public static void renderMask(boolean[][] mask, int w, int h, Path path) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++)
                    img.setRGB(q, r, mask[q][r] ? 0xFFFFFF : 0x000000);
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) {
            System.err.println("Debug render failed: " + path + " — " + e.getMessage());
        }
    }

    /** Render an int terrain-id array as a color PNG. */
    public static void renderTerrain(int[] terrainId, int w, int h, Path path) {
        try {
            int[] colors = {
                0x1b4f72, // ocean
                0xf5deb3, // coast
                0x7dae5a, // plain
                0xb8a45a, // hill
                0xc4a46c, // plateau
                0x8a8a8a, // mountain
                0xe8e8e8, // high mountain
            };
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++) {
                    int tid = terrainId[q * h + r];
                    img.setRGB(q, r, tid < colors.length ? colors[tid] : 0xFF00FF);
                }
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) {
            System.err.println("Debug render failed: " + path + " — " + e.getMessage());
        }
    }

    /** Render elevation as grayscale (bright = high, dark = low). */
    public static void renderElevation(double[] elevation, int w, int h, Path path) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++) {
                for (int r = 0; r < h; r++) {
                    double e = elevation[q * h + r];
                    // Map [-0.2, 1.0] → [0, 255]
                    int v = (int)((e + 0.2) / 1.2 * 255);
                    v = Math.max(0, Math.min(255, v));
                    int gray = (v << 16) | (v << 8) | v;
                    img.setRGB(q, r, gray);
                }
            }
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) {
            System.err.println("Debug render failed: " + path + " — " + e.getMessage());
        }
    }
}
