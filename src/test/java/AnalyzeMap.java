import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.*;

public class AnalyzeMap {
    public static void main(String[] args) throws Exception {
        BufferedImage img = ImageIO.read(new File(args[0]));
        int w = img.getWidth(), h = img.getHeight();
        System.out.println("Size: " + w + "x" + h);
        Map<String,Integer> terrains = new LinkedHashMap<>();
        int ocean = 0, land = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y) & 0xFFFFFF;
                String hex = String.format("#%06x", rgb);
                terrains.merge(hex, 1, Integer::sum);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (r < 50 && g < 110 && b > 80) ocean++; else land++;
            }
        }
        System.out.println("Ocean: " + ocean + " Land: " + land + " (" + (100*ocean/(ocean+land)) + "% ocean)");
        System.out.println("Terrain colors (" + terrains.size() + " types):");
        terrains.entrySet().stream()
            .sorted((a,b) -> b.getValue() - a.getValue())
            .forEach(e -> System.out.printf("  %s: %d\n", e.getKey(), e.getValue()));
    }
}
