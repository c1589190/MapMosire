package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Generates region-based hill patches via seeded region growth.
 *
 * <p>Hills form contiguous patches (diameter 6–18) in the transition zone
 * between mountains/plateaus and plains. No salt-and-pepper noise.
 */
public final class HillPatchStep {

    private HillPatchStep() {}

    public static boolean[][] generate(boolean[][] landMask, boolean[][] mountainMask,
                                        boolean[][] plateauMask, boolean[][] coastMask,
                                        GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();

        // ---- Build candidate zone ----
        // Exclude: ocean, mountain core, immediate coast
        boolean[][] candidate = new boolean[w][h];
        int candidateCount = 0;

        // Compute distance from mountain edges
        int[][] mountainDist = distanceField(mountainMask, w, h);
        int maxMDist = 0;
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (mountainDist[q][r] > maxMDist) maxMDist = mountainDist[q][r];

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (!landMask[q][r]) continue;
                if (coastMask[q][r]) continue;
                // Exclude mountain core (inside mountain, > 1 from edge)
                if (mountainMask[q][r] && mountainDist[q][r] > 1) continue;

                // Preferred: near mountains, near plateaus, not in deep interior
                int md = mountainDist[q][r];
                boolean nearMountain = md <= 6 && md >= 1;
                boolean onPlateau = plateauMask[q][r] && md >= 1;

                if (nearMountain || onPlateau || (md <= 15 && rng.nextDouble() < 0.3)) {
                    candidate[q][r] = true;
                    candidateCount++;
                }
            }
        }

        // ---- Place seeds ----
        int numPatches = (int)(candidateCount * cfg.hillDensity()) + 3;
        List<HexCoord> seeds = new ArrayList<>();
        int minSpacing = 10;
        int attempts = 0;
        List<HexCoord> candList = new ArrayList<>();
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                if (candidate[q][r]) candList.add(new HexCoord(q, r));
        Collections.shuffle(candList, rng);

        for (HexCoord c : candList) {
            if (seeds.size() >= numPatches) break;
            boolean ok = true;
            for (HexCoord s : seeds)
                if (c.distanceTo(s) < minSpacing) { ok = false; break; }
            if (ok) seeds.add(c);
        }

        // ---- Grow each seed into a patch ----
        boolean[][] hill = new boolean[w][h];
        int minRadius = cfg.hillPatchMinDiam() / 2;
        int maxRadius = cfg.hillPatchMaxDiam() / 2;

        for (HexCoord seed : seeds) {
            int radius = minRadius + rng.nextInt(maxRadius - minRadius + 1);
            int targetSize = (int)(Math.PI * radius * radius * 0.8); // hex approximation

            Set<Long> patch = new HashSet<>();
            Deque<HexCoord> queue = new ArrayDeque<>();
            Set<Long> visited = new HashSet<>();
            queue.add(seed);
            visited.add(pack(seed));

            while (!queue.isEmpty() && patch.size() < targetSize) {
                HexCoord c = queue.poll();
                if (!candidate[c.q()][c.r()] && patch.size() > 3) continue;
                patch.add(pack(c));

                for (int d = 0; d < 6; d++) {
                    HexCoord n = c.neighbor(d);
                    if (!inBounds(n, w, h)) continue;
                    if (visited.contains(pack(n))) continue;
                    visited.add(pack(n));
                    if (!landMask[n.q()][n.r()]) continue;
                    if (mountainMask[n.q()][n.r()]) continue;
                    if (c.distanceTo(seed) > radius + 2) continue;
                    queue.add(n);
                }
            }

            // Commit patch if big enough
            if (patch.size() >= 6) {
                for (long key : patch) {
                    int q = (int)(key >> 32);
                    int r = (int) key;
                    hill[q][r] = true;
                }
            }
        }

        return hill;
    }

    /** BFS distance field from true cells in mask. */
    private static int[][] distanceField(boolean[][] mask, int w, int h) {
        int[][] dist = new int[w][h];
        for (int q = 0; q < w; q++) Arrays.fill(dist[q], Integer.MAX_VALUE);
        Deque<HexCoord> queue = new ArrayDeque<>();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                if (mask[q][r]) {
                    dist[q][r] = 0;
                    queue.add(new HexCoord(q, r));
                }
            }
        }

        while (!queue.isEmpty()) {
            HexCoord c = queue.poll();
            int nd = dist[c.q()][c.r()] + 1;
            for (int d = 0; d < 6; d++) {
                HexCoord n = c.neighbor(d);
                if (!inBounds(n, w, h)) continue;
                if (dist[n.q()][n.r()] <= nd) continue;
                dist[n.q()][n.r()] = nd;
                queue.add(n);
            }
        }
        return dist;
    }

    static boolean inBounds(HexCoord c, int w, int h) {
        return c.q() >= 0 && c.q() < w && c.r() >= 0 && c.r() < h;
    }

    static long pack(HexCoord c) { return ((long) c.q() << 32) | (c.r() & 0xFFFF_FFFFL); }
}
