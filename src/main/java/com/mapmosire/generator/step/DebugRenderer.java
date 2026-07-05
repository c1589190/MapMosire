package com.mapmosire.generator.step;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

public final class DebugRenderer {

    private DebugRenderer() {}

    public static void renderMask(boolean[][] mask, int w, int h, Path path) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++)
                    img.setRGB(q, r, mask[q][r] ? 0xFFFFFF : 0x000000);
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) { err(path, e); }
    }

    public static void renderMask1D(boolean[] mask, int w, int h, Path path) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++)
                    img.setRGB(q, r, mask[q * h + r] ? 0xFFFFFF : 0x000000);
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) { err(path, e); }
    }

    public static void renderTerrain(int[] terrainId, int w, int h, Path path) {
        try {
            int[] colors = {0x1b4f72, 0xf5deb3, 0x7dae5a, 0xb8a45a, 0xc4a46c, 0x8a8a8a, 0xe8e8e8};
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++)
                for (int r = 0; r < h; r++) {
                    int tid = terrainId[q * h + r];
                    img.setRGB(q, r, tid < colors.length ? colors[tid] : 0xFF00FF);
                }
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) { err(path, e); }
    }

    public static void renderElevation(double[] elevation, int w, int h, Path path) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int q = 0; q < w; q++) {
                for (int r = 0; r < h; r++) {
                    double e = elevation[q * h + r];
                    int v = (int)((e + 0.2) / 1.2 * 255);
                    v = Math.max(0, Math.min(255, v));
                    int gray = (v << 16) | (v << 8) | v;
                    img.setRGB(q, r, gray);
                }
            }
            ImageIO.write(img, "PNG", path.toFile());
        } catch (Exception e) { err(path, e); }
    }

    private static void err(Path p, Exception e) {
        System.err.println("Debug render failed: " + p + " — " + e.getMessage());
    }
}
