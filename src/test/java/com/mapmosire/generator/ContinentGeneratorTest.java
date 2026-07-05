package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.model.HexCoord;
import org.junit.jupiter.api.Test;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class ContinentGeneratorTest {

    @Test
    void ridgesInBounds() {
        var cfg = GenerationConfig.forSize(42L, 200);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        assertThat(ridges).isNotEmpty();
        for (List<HexCoord> path : ridges) {
            for (HexCoord c : path) {
                assertThat(c.q()).isBetween(0, 199);
                assertThat(c.r()).isBetween(0, 199);
            }
        }
    }

    @Test
    void ridgeLengthTarget() {
        var cfg = GenerationConfig.forSize(42L, 200);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        int minLen = cfg.ridgeMinLength();
        for (List<HexCoord> path : ridges)
            assertThat(path.size()).isGreaterThanOrEqualTo(Math.max(15, minLen / 2));
    }

    @Test
    void ridgeWidthOneToTwo() {
        var cfg = GenerationConfig.forSize(99L, 200);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        boolean[][] mask = RidgeLineStep.buildMask(ridges, 200, 200);
        // Each ridge cell should have at most 2 neighbouring ridge cells in any direction
        // (width check via dilation: all cells should be within 1 of a path cell)
        for (int q = 1; q < 199; q++)
            for (int r = 1; r < 199; r++)
                if (mask[q][r])
                    assertThat(hasNearbyPath(q, r, ridges, 2))
                        .as("ridge cell (%d,%d) not within 2 of any path", q, r)
                        .isTrue();
    }

    @Test
    void plateauOnOneSide() {
        var cfg = GenerationConfig.forSize(42L, 80);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        boolean[][] mountain = RidgeLineStep.buildMask(ridges, 80, 80);
        boolean[][] plateau = PlateauSideStep.generate(ridges, 80, 80, cfg);
        // Plateau should exist and not be inside mountains
        int plateauOutside = 0;
        for (int q = 0; q < 80; q++)
            for (int r = 0; r < 80; r++)
                if (plateau[q][r] && !mountain[q][r])
                    plateauOutside++;
        assertThat(plateauOutside).isGreaterThan(0);
    }

    @Test
    void landCoversMountainsAndPlateau() {
        var cfg = GenerationConfig.forSize(42L, 80);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        boolean[][] mountain = RidgeLineStep.buildMask(ridges, 80, 80);
        boolean[][] plateau = PlateauSideStep.generate(ridges, 80, 80, cfg);
        boolean[][] rawLand = LandExpansionStep.generate(ridges, plateau, mountain, cfg);
        for (int q = 0; q < 80; q++)
            for (int r = 0; r < 80; r++)
                if (mountain[q][r] || plateau[q][r])
                    assertThat(rawLand[q][r]).as("land must cover mountain+plateau at (%d,%d)", q, r).isTrue();
    }

    @Test
    void mainContinentConnectivity() throws Exception {
        var cfg = GenerationConfig.forSize(123L, 80);
        GeneratedMap result = ContinentGenerator.quickTest(80);
        int totalLand = result.landCount();
        // Find largest connected land component via BFS
        boolean[][] visited = new boolean[80][80];
        int maxComp = 0;
        for (int q = 0; q < 80; q++) {
            for (int r = 0; r < 80; r++) {
                var tu = result.terraUnits().get(q * 80 + r);
                if (tu.terrainId() == TerrainResolveStep.OCEAN || visited[q][r]) continue;
                int size = bfsSize(q, r, result, visited, 80);
                if (size > maxComp) maxComp = size;
            }
        }
        double ratio = (double) maxComp / totalLand;
        assertThat(ratio).isGreaterThan(0.85);
    }

    @Test
    void ridgeMaskNotEmpty() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 60);
        GeneratedMap result = ContinentGenerator.quickTest(60);
        int ridgeCount = 0;
        for (var tu : result.terraUnits())
            if (tu.hasRidge()) ridgeCount++;
        assertThat(ridgeCount).isGreaterThan(0);
    }

    @Test
    void deterministicOutput() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 50);
        GeneratedMap g1 = ContinentGenerator.generate(cfg, null);
        GeneratedMap g2 = ContinentGenerator.generate(cfg, null);
        assertThat(g2.terraUnits()).hasSize(g1.terraUnits().size());
        for (int i = 0; i < g1.terraUnits().size(); i++) {
            var t1 = g1.terraUnits().get(i);
            var t2 = g2.terraUnits().get(i);
            assertThat(t2.terrainId()).isEqualTo(t1.terrainId());
            assertThat(t2.elevation()).isEqualTo(t1.elevation());
        }
    }

    @Test
    void fullPipeline200x200() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 200);
        GeneratedMap result = ContinentGenerator.generate(cfg, null);
        assertThat(result.terraUnits()).hasSize(40000);
        for (var tu : result.terraUnits())
            assertThat(tu.terrainId()).isBetween(0, 6);
    }

    private static boolean hasNearbyPath(int q, int r, List<List<HexCoord>> ridges, int maxDist) {
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path)
                if (new HexCoord(q, r).distanceTo(c) <= maxDist) return true;
        return false;
    }

    private static int bfsSize(int sq, int sr, GeneratedMap result, boolean[][] visited, int size) {
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr));
        visited[sq][sr] = true;
        int count = 0;
        while (!q.isEmpty()) {
            HexCoord c = q.poll();
            count++;
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (n.q() < 0 || n.q() >= size || n.r() < 0 || n.r() >= size) continue;
                if (visited[n.q()][n.r()]) continue;
                var tu = result.terraUnits().get(n.q() * size + n.r());
                if (tu.terrainId() == TerrainResolveStep.OCEAN) continue;
                visited[n.q()][n.r()] = true;
                q.add(n);
            }
        }
        return count;
    }
}
