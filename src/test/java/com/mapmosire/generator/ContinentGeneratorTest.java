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
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path) {
                assertThat(c.q()).isBetween(0, 199);
                assertThat(c.r()).isBetween(0, 199);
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
        for (int q = 1; q < 199; q++)
            for (int r = 1; r < 199; r++)
                if (mask[q][r])
                    assertThat(hasNearbyPath(q, r, ridges, 2))
                        .as("ridge cell (%d,%d) not within 2 of any path", q, r).isTrue();
    }

    @Test
    void basinsCreated() {
        var cfg = GenerationConfig.forSize(42L, 80);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        var basins = BasinStep.partition(ridges, cfg);
        assertThat(basins.basins()).hasSize(ridges.size() * 2);
        // Each basin should have valid parameters
        for (var b : basins.basins()) {
            assertThat(b.expandDist()).isGreaterThan(0);
            assertThat(b.elevDecay()).isGreaterThan(0);
        }
    }

    @Test
    void elevationFieldProducesLandAndOcean() {
        var cfg = GenerationConfig.forSize(42L, 80);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cfg);
        boolean[][] mountain = RidgeLineStep.buildMask(ridges, 80, 80);
        var basins = BasinStep.partition(ridges, cfg);
        var ef = ElevationFieldStep.compute(ridges, basins, mountain, cfg);
        int land = 0, ocean = 0;
        for (boolean b : ef.landMask()) { if (b) land++; else ocean++; }
        assertThat(land).isGreaterThan(0);
        assertThat(ocean).isGreaterThan(0);
    }

    @Test
    void mainContinentConnectivity() throws Exception {
        var cfg = GenerationConfig.forSize(123L, 80);
        GeneratedMap result = ContinentGenerator.quickTest(80);
        int totalLand = result.landCount();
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
        assertThat((double) maxComp / totalLand).isGreaterThan(0.85);
    }

    @Test
    void ridgeMaskNotEmpty() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 60);
        GeneratedMap result = ContinentGenerator.quickTest(60);
        int rc = 0;
        for (var tu : result.terraUnits()) if (tu.hasRidge()) rc++;
        assertThat(rc).isGreaterThan(0);
    }

    @Test
    void deterministicOutput() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 50);
        GeneratedMap g1 = ContinentGenerator.generate(cfg, null);
        GeneratedMap g2 = ContinentGenerator.generate(cfg, null);
        assertThat(g2.terraUnits()).hasSize(g1.terraUnits().size());
        for (int i = 0; i < g1.terraUnits().size(); i++) {
            assertThat(g2.terraUnits().get(i).terrainId())
                .isEqualTo(g1.terraUnits().get(i).terrainId());
            assertThat(g2.terraUnits().get(i).elevation())
                .isEqualTo(g1.terraUnits().get(i).elevation());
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

    private static boolean hasNearbyPath(int q, int r, List<List<HexCoord>> ridges, int md) {
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path)
                if (new HexCoord(q, r).distanceTo(c) <= md) return true;
        return false;
    }

    private static int bfsSize(int sq, int sr, GeneratedMap r, boolean[][] v, int sz) {
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr));
        v[sq][sr] = true;
        int c = 0;
        while (!q.isEmpty()) {
            HexCoord h = q.poll(); c++;
            for (int d = 0; d < 6; d++) {
                HexCoord n = h.neighbor(d);
                if (n.q()<0||n.q()>=sz||n.r()<0||n.r()>=sz||v[n.q()][n.r()]) continue;
                if (r.terraUnits().get(n.q()*sz+n.r()).terrainId()==TerrainResolveStep.OCEAN) continue;
                v[n.q()][n.r()]=true; q.add(n);
            }
        }
        return c;
    }
}
