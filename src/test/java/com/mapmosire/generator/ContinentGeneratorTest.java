package com.mapmosire.generator;

import com.mapmosire.generator.step.*;
import com.mapmosire.model.HexCoord;
import org.junit.jupiter.api.Test;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class ContinentGeneratorTest {

    // helper: generate a simple continent for testing
    private static boolean[][] testContinent(int w, int h) {
        boolean[][] c = new boolean[w][h];
        int cx = w/2, cy = h/2, r = Math.min(w,h)/3;
        for (int q = 0; q < w; q++)
            for (int r2 = 0; r2 < h; r2++)
                c[q][r2] = new HexCoord(q, r2).distanceTo(new HexCoord(cx, cy)) < r;
        return c;
    }

    @Test
    void continentShapeIsSingleComponent() {
        var cfg = GenerationConfig.forSize(42L, 200);
        boolean[][] c = ContinentShapeStep.generate(cfg);
        // Verify single connected component
        int total = 0;
        for (int q = 0; q < 200; q++) for (int r = 0; r < 200; r++) if (c[q][r]) total++;
        // BFS from first land cell
        boolean[][] v = new boolean[200][200];
        int reached = 0;
        outer:
        for (int q = 0; q < 200; q++) for (int r = 0; r < 200; r++)
            if (c[q][r]) { reached = bfsCount(q, r, c, v, 200); break outer; }
        assertThat(reached).isEqualTo(total);
    }

    @Test
    void ridgesInBounds() {
        var cfg = GenerationConfig.forSize(42L, 100);
        boolean[][] cont = testContinent(100, 100);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cont, cfg);
        assertThat(ridges).isNotEmpty();
        for (List<HexCoord> path : ridges)
            for (HexCoord c : path) {
                assertThat(c.q()).isBetween(0, 99);
                assertThat(c.r()).isBetween(0, 99);
            }
    }

    @Test
    void ridgeLengthTarget() {
        var cfg = GenerationConfig.forSize(42L, 100);
        boolean[][] cont = testContinent(100, 100);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cont, cfg);
        int minLen = cfg.ridgeMinLength();
        for (List<HexCoord> path : ridges)
            assertThat(path.size()).isGreaterThanOrEqualTo(Math.max(15, minLen / 2));
    }

    @Test
    void basinsCreated() {
        var cfg = GenerationConfig.forSize(42L, 80);
        boolean[][] cont = testContinent(80, 80);
        List<List<HexCoord>> ridges = RidgeLineStep.generate(cont, cfg);
        var basins = BasinStep.partition(ridges, cfg);
        assertThat(basins.basins()).hasSize(ridges.size() * 2);
        for (var b : basins.basins()) {
            assertThat(b.expandDist()).isGreaterThan(0);
            assertThat(b.elevDecay()).isGreaterThan(0);
        }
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
        assertThat((double) maxComp / totalLand).isGreaterThan(0.98); // single continent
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

    private static int bfsCount(int sq, int sr, boolean[][] m, boolean[][] v, int sz) {
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr)); v[sq][sr] = true;
        int c = 0;
        while (!q.isEmpty()) {
            HexCoord h = q.poll(); c++;
            for (int d = 0; d < 6; d++) {
                HexCoord n = h.neighbor(d);
                if (n.q()<0||n.q()>=sz||n.r()<0||n.r()>=sz||v[n.q()][n.r()]) continue;
                if (!m[n.q()][n.r()]) continue;
                v[n.q()][n.r()]=true; q.add(n);
            }
        }
        return c;
    }

    private static int bfsSize(int sq, int sr, GeneratedMap r, boolean[][] v, int sz) {
        Deque<HexCoord> q = new ArrayDeque<>();
        q.add(new HexCoord(sq, sr)); v[sq][sr] = true;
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
