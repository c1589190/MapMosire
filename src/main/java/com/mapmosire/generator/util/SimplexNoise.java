package com.mapmosire.generator.util;

import java.util.Random;

/**
 * Lightweight 3D Simplex noise with fBM and ridged multifractal.
 * Adapted from Stefan Gustavson's public-domain implementation.
 */
public final class SimplexNoise {

    private static final int[][] GRAD3 = {
        {1,1,0},{-1,1,0},{1,-1,0},{-1,-1,0},
        {1,0,1},{-1,0,1},{1,0,-1},{-1,0,-1},
        {0,1,1},{0,-1,1},{0,1,-1},{0,-1,-1}
    };

    private final short[] perm = new short[512];
    private final short[] permMod12 = new short[512];

    public SimplexNoise(long seed) {
        Random rng = new Random(seed);
        short[] p = new short[256];
        for (int i = 0; i < 256; i++) p[i] = (short) i;
        for (int i = 255; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            short tmp = p[i]; p[i] = p[j]; p[j] = tmp;
        }
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
            permMod12[i] = (short) (perm[i] % 12);
        }
    }

    /** Raw 3D simplex noise in [-1, 1]. */
    public double noise(double x, double y, double z) {
        double s = (x + y + z) * (1.0 / 3.0);
        int i = fastFloor(x + s), j = fastFloor(y + s), k = fastFloor(z + s);
        double t = (i + j + k) * (1.0 / 6.0);
        double X0 = i - t, Y0 = j - t, Z0 = k - t;
        double x0 = x - X0, y0 = y - Y0, z0 = z - Z0;

        int i1, j1, k1, i2, j2, k2;
        if (x0 >= y0) {
            if (y0 >= z0)      { i1=1;j1=0;k1=0;i2=1;j2=1;k2=0; }
            else if (x0 >= z0) { i1=1;j1=0;k1=0;i2=1;j2=0;k2=1; }
            else               { i1=0;j1=0;k1=1;i2=1;j2=0;k2=1; }
        } else {
            if (y0 < z0)       { i1=0;j1=0;k1=1;i2=0;j2=1;k2=1; }
            else if (x0 < z0)  { i1=0;j1=1;k1=0;i2=0;j2=1;k2=1; }
            else               { i1=0;j1=1;k1=0;i2=1;j2=1;k2=0; }
        }

        double x1 = x0 - i1 + (1.0/6.0), y1 = y0 - j1 + (1.0/6.0), z1 = z0 - k1 + (1.0/6.0);
        double x2 = x0 - i2 + (2.0/6.0), y2 = y0 - j2 + (2.0/6.0), z2 = z0 - k2 + (2.0/6.0);
        double x3 = x0 - 1.0 + (3.0/6.0), y3 = y0 - 1.0 + (3.0/6.0), z3 = z0 - 1.0 + (3.0/6.0);

        int ii = i & 255, jj = j & 255, kk = k & 255;
        int gi0 = permMod12[ii + perm[jj + perm[kk]]];
        int gi1 = permMod12[ii + i1 + perm[jj + j1 + perm[kk + k1]]];
        int gi2 = permMod12[ii + i2 + perm[jj + j2 + perm[kk + k2]]];
        int gi3 = permMod12[ii + 1 + perm[jj + 1 + perm[kk + 1]]];

        double n0 = dot(gi0, x0, y0, z0);
        double n1 = dot(gi1, x1, y1, z1);
        double n2 = dot(gi2, x2, y2, z2);
        double n3 = dot(gi3, x3, y3, z3);

        return 32.0 * (n0 + n1 + n2 + n3);
    }

    /** Fractional Brownian Motion — smooth noise summing. */
    public double fbm(double x, double y, double z, int octaves, double lacunarity, double gain) {
        double sum = 0, amp = 1, freq = 1, max = 0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise(x * freq, y * freq, z * freq);
            max += amp;
            amp *= gain;
            freq *= lacunarity;
        }
        return sum / max;
    }

    /** Ridged multifractal — sharp ridges for mountain generation. */
    public double ridged(double x, double y, double z, int octaves, double lacunarity, double gain) {
        double sum = 0, amp = 1, freq = 1, max = 0;
        for (int i = 0; i < octaves; i++) {
            double n = Math.abs(noise(x * freq, y * freq, z * freq));
            n = 1.0 - n; // invert so ridges are high
            n *= n;      // sharpen
            sum += amp * n;
            max += amp;
            amp *= gain;
            freq *= lacunarity;
        }
        return sum / max;
    }

    private static int fastFloor(double x) {
        int xi = (int) x;
        return x < xi ? xi - 1 : xi;
    }

    private static double dot(int gi, double x, double y, double z) {
        int[] g = GRAD3[gi];
        return g[0] * x + g[1] * y + g[2] * z;
    }
}
