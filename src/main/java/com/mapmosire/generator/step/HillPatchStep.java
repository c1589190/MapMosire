package com.mapmosire.generator.step;

import com.mapmosire.generator.GenerationConfig;
import com.mapmosire.model.HexCoord;
import java.util.*;

/**
 * Region-based hill patches in transition zones between mountains and plains.
 * Candidate zone: 3–25 cells from mountains, plus plateau edges and basin transitions.
 */
public final class HillPatchStep {

    private HillPatchStep() {}

    public static boolean[][] generate(boolean[] landMask, boolean[] mountainMask,
                                        boolean[] plateauMask, boolean[] coastMask,
                                        int[][] nearestRidgeDist,
                                        GenerationConfig cfg) {
        int w = cfg.width(), h = cfg.height();
        Random rng = cfg.rng();

        int hillMin = cfg.hillZoneMin();
        int hillMax = cfg.hillZoneMax();

        // Build candidate zone
        boolean[] candidate = new boolean[w * h];
        List<HexCoord> candList = new ArrayList<>();

        for (int q = 0; q < w; q++) {
            for (int r = 0; r < h; r++) {
                int idx = q * h + r;
                if (!landMask[idx]) continue;
                if (coastMask[idx]) continue;
                if (mountainMask[idx]) continue;

                int md = nearestRidgeDist[q][r];
                boolean inHillZone = md >= hillMin && md <= hillMax;

                // Plateau edge: near plateau boundary
                boolean plateauEdge = false;
                if (plateauMask[idx]) {
                    for (int d = 0; d < 6; d++) {
                        HexCoord n = new HexCoord(q, r).neighbor(d);
                        if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                                && !plateauMask[n.q() * h + n.r()]
                                && landMask[n.q() * h + n.r()]) {
                            plateauEdge = true; break;
                        }
                    }
                }

                // Near plateau but not in it
                boolean nearPlateau = false;
                if (!plateauMask[idx]) {
                    for (int d = 0; d < 6; d++) {
                        HexCoord n = new HexCoord(q, r).neighbor(d);
                        if (n.q() >= 0 && n.q() < w && n.r() >= 0 && n.r() < h
                                && plateauMask[n.q() * h + n.r()]) {
                            nearPlateau = true; break;
                        }
                    }
                }

                if (inHillZone || plateauEdge || nearPlateau) {
                    candidate[idx] = true;
                    candList.add(new HexCoord(q, r));
                }
            }
        }

        // Place seeds with spacing
        int numPatches = (int)(candList.size() * cfg.hillDensity()) + 3;
        List<HexCoord> seeds = new ArrayList<>();
        int minSpacing = 8;
        Collections.shuffle(candList, rng);

        for (HexCoord c : candList) {
            if (seeds.size() >= numPatches) break;
            boolean ok = true;
            for (HexCoord s : seeds)
                if (c.distanceTo(s) < minSpacing) { ok = false; break; }
            if (ok) seeds.add(c);
        }

        // Grow patches
        boolean[] hill = new boolean[w * h];
        int minRadius = cfg.hillPatchMinDiam() / 2;
        int maxRadius = cfg.hillPatchMaxDiam() / 2;

        for (HexCoord seed : seeds) {
            int radius = minRadius + rng.nextInt(maxRadius - minRadius + 1);
            int targetSize = (int)(Math.PI * radius * radius * 0.8);

            Set<Long> patch = new HashSet<>();
            Deque<HexCoord> queue = new ArrayDeque<>();
            Set<Long> visited = new HashSet<>();
            queue.add(seed);
            visited.add(pack(seed));

            while (!queue.isEmpty() && patch.size() < targetSize) {
                HexCoord c = queue.poll();
                int idx = c.q() * h + c.r();
                if (!candidate[idx] && patch.size() > 3) continue;
                patch.add(pack(c));

                for (int d = 0; d < 6; d++) {
                    HexCoord n = c.neighbor(d);
                    if (n.q() < 0 || n.q() >= w || n.r() < 0 || n.r() >= h) continue;
                    if (visited.contains(pack(n))) continue;
                    visited.add(pack(n));
                    int nidx = n.q() * h + n.r();
                    if (!landMask[nidx]) continue;
                    if (mountainMask[nidx]) continue;
                    if (n.distanceTo(seed) > radius + 2) continue;
                    queue.add(n);
                }
            }

            if (patch.size() >= 6) {
                for (long key : patch) {
                    int q = (int)(key >> 32), r = (int) key;
                    hill[q * h + r] = true;
                }
            }
        }

        return debool(hill, w, h);
    }

    private static boolean[][] debool(boolean[] flat, int w, int h) {
        boolean[][] m = new boolean[w][h];
        for (int q = 0; q < w; q++)
            for (int r = 0; r < h; r++)
                m[q][r] = flat[q * h + r];
        return m;
    }

    static long pack(HexCoord c) { return ((long)c.q()<<32) | (c.r() & 0xFFFF_FFFFL); }
}
