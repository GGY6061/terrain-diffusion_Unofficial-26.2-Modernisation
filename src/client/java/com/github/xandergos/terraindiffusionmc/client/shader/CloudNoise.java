package com.github.xandergos.terraindiffusionmc.client.shader;

import java.util.Random;
import java.util.stream.IntStream;

/**
 * The noise the clouds are made of, as two tiling 3D textures (RGBA, one byte a channel), made
 * once on a worker thread. Pure Java: no game or GL classes, so it can be made and tested anywhere.
 *
 * <ul>
 *   <li><b>Shape</b>, {@link #SHAPE}³: R Perlin-Worley (billowing Perlin noise, its low parts
 *   eaten by cellular noise: the round heaps of cumulus), G, B and A cellular (Worley) noise at
 *   4, 8 and 16 cells across, inverted so the cells are bright: the bulges of a cloud.</li>
 *   <li><b>Detail</b>, {@link #DETAIL}³: R, G and B cellular noise at 4, 8 and 16 cells across,
 *   inverted; A Perlin noise at 4 cells: wisps and the small cauliflower billows at the edges.</li>
 * </ul>
 *
 * <p>Every channel tiles in all three directions, so the shader can scale it freely.
 */
public final class CloudNoise {
    public static final int SHAPE = 128, DETAIL = 64;

    private CloudNoise() {
    }

    /** The shape texture, {@code SHAPE³ * 4} bytes, x fastest, then y, then z. */
    public static byte[] shape(long seed) {
        int n = SHAPE;
        Worley w4 = new Worley(4, seed ^ 0x11), w8 = new Worley(8, seed ^ 0x22), w16 = new Worley(16, seed ^ 0x33);
        Worley w32 = new Worley(32, seed ^ 0x44);
        Perlin perlin = new Perlin(4, seed ^ 0x55);
        byte[] out = new byte[n * n * n * 4];
        IntStream.range(0, n).parallel().forEach(z -> {
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    double u = (x + 0.5) / n, v = (y + 0.5) / n, s = (z + 0.5) / n;
                    double c4 = 1.0 - w4.distance(u, v, s), c8 = 1.0 - w8.distance(u, v, s);
                    double c16 = 1.0 - w16.distance(u, v, s), c32 = 1.0 - w32.distance(u, v, s);
                    // Perlin fbm, 0..1, dilated by the cells: its low values survive only inside a cell
                    double p = Math.max(0.0, Math.min(1.0, perlin.fbm(u, v, s, 4) * 0.5 + 0.5));
                    double cells = c4 * 0.625 + c8 * 0.25 + c16 * 0.125;
                    double pw = remap(p, 0.0, 1.0, cells, 1.0);
                    int o = ((z * n + y) * n + x) * 4;
                    out[o] = unit(pw);
                    out[o + 1] = unit(c4);
                    out[o + 2] = unit(c8 * 0.75 + c16 * 0.25);
                    out[o + 3] = unit(c16 * 0.75 + c32 * 0.25);
                }
            }
        });
        stretch(out, 0);
        return out;
    }

    /** The detail texture, {@code DETAIL³ * 4} bytes. */
    public static byte[] detail(long seed) {
        int n = DETAIL;
        Worley w4 = new Worley(4, seed ^ 0x66), w8 = new Worley(8, seed ^ 0x77), w16 = new Worley(16, seed ^ 0x88);
        Perlin perlin = new Perlin(4, seed ^ 0x99);
        byte[] out = new byte[n * n * n * 4];
        IntStream.range(0, n).parallel().forEach(z -> {
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    double u = (x + 0.5) / n, v = (y + 0.5) / n, s = (z + 0.5) / n;
                    int o = ((z * n + y) * n + x) * 4;
                    out[o] = unit(1.0 - w4.distance(u, v, s));
                    out[o + 1] = unit(1.0 - w8.distance(u, v, s));
                    out[o + 2] = unit(1.0 - w16.distance(u, v, s));
                    out[o + 3] = unit(perlin.fbm(u, v, s, 3) * 0.5 + 0.5);
                }
            }
        });
        for (int c = 0; c < 4; c++) stretch(out, c);
        return out;
    }

    /** Stretches one channel to span 0..255 (cell noise rarely reaches either end). */
    private static void stretch(byte[] data, int channel) {
        int lo = 255, hi = 0;
        for (int i = channel; i < data.length; i += 4) {
            int v = data[i] & 0xff;
            if (v < lo) lo = v;
            if (v > hi) hi = v;
        }
        if (hi <= lo) return;
        float k = 255f / (hi - lo);
        for (int i = channel; i < data.length; i += 4) data[i] = (byte) Math.round(((data[i] & 0xff) - lo) * k);
    }

    private static double remap(double v, double lo, double hi, double newLo, double newHi) {
        return newLo + (v - lo) / (hi - lo) * (newHi - newLo);
    }

    private static byte unit(double v) {
        return (byte) Math.max(0, Math.min(255, Math.round(v * 255.0)));
    }

    /** Cellular noise tiling over the unit cube: distance to the nearest of one point per cell, ~0..1. */
    static final class Worley {
        private final int cells;
        private final double[] px, py, pz;

        Worley(int cells, long seed) {
            this.cells = cells;
            int n = cells * cells * cells;
            px = new double[n];
            py = new double[n];
            pz = new double[n];
            Random r = new Random(seed);
            for (int i = 0; i < n; i++) {
                px[i] = r.nextDouble();
                py[i] = r.nextDouble();
                pz[i] = r.nextDouble();
            }
        }

        double distance(double u, double v, double w) {
            double x = u * cells, y = v * cells, z = w * cells;
            int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
            double best = 9.0;
            for (int dz = -1; dz <= 1; dz++) {
                int cz = Math.floorMod(iz + dz, cells);
                for (int dy = -1; dy <= 1; dy++) {
                    int cy = Math.floorMod(iy + dy, cells);
                    for (int dx = -1; dx <= 1; dx++) {
                        int cx = Math.floorMod(ix + dx, cells);
                        int k = (cz * cells + cy) * cells + cx;
                        double ex = ix + dx + px[k] - x, ey = iy + dy + py[k] - y, ez = iz + dz + pz[k] - z;
                        double d = ex * ex + ey * ey + ez * ez;
                        if (d < best) best = d;
                    }
                }
            }
            return Math.min(1.0, Math.sqrt(best));
        }
    }

    /** Gradient noise tiling over the unit cube, about -1..1, with octaves that tile too. */
    static final class Perlin {
        private final int period;
        private final int[] perm = new int[512];

        Perlin(int period, long seed) {
            this.period = period;
            int[] p = new int[256];
            for (int i = 0; i < 256; i++) p[i] = i;
            Random r = new Random(seed);
            for (int i = 255; i > 0; i--) {
                int j = r.nextInt(i + 1);
                int t = p[i];
                p[i] = p[j];
                p[j] = t;
            }
            for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
        }

        double fbm(double u, double v, double w, int octaves) {
            double sum = 0, amp = 1, norm = 0;
            int f = period;
            for (int o = 0; o < octaves; o++) {
                sum += amp * noise(u * f, v * f, w * f, f);
                norm += amp;
                amp *= 0.5;
                f *= 2;
            }
            return sum / norm * 1.6;
        }

        private double noise(double x, double y, double z, int rep) {
            int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
            double xf = x - xi, yf = y - yi, zf = z - zi;
            double u = fade(xf), v = fade(yf), w = fade(zf);
            int x0 = Math.floorMod(xi, rep), y0 = Math.floorMod(yi, rep), z0 = Math.floorMod(zi, rep);
            int x1 = (x0 + 1) % rep, y1 = (y0 + 1) % rep, z1 = (z0 + 1) % rep;
            double a = lerp(u, grad(hash(x0, y0, z0), xf, yf, zf), grad(hash(x1, y0, z0), xf - 1, yf, zf));
            double b = lerp(u, grad(hash(x0, y1, z0), xf, yf - 1, zf), grad(hash(x1, y1, z0), xf - 1, yf - 1, zf));
            double c = lerp(u, grad(hash(x0, y0, z1), xf, yf, zf - 1), grad(hash(x1, y0, z1), xf - 1, yf, zf - 1));
            double d = lerp(u, grad(hash(x0, y1, z1), xf, yf - 1, zf - 1), grad(hash(x1, y1, z1), xf - 1, yf - 1, zf - 1));
            return lerp(w, lerp(v, a, b), lerp(v, c, d));
        }

        private int hash(int x, int y, int z) {
            return perm[perm[perm[x & 255] + (y & 255)] + (z & 255)];
        }

        private static double fade(double t) {
            return t * t * t * (t * (t * 6 - 15) + 10);
        }

        private static double lerp(double t, double a, double b) {
            return a + t * (b - a);
        }

        private static double grad(int h, double x, double y, double z) {
            switch (h & 15) {
                case 0: return x + y;
                case 1: return -x + y;
                case 2: return x - y;
                case 3: return -x - y;
                case 4: return x + z;
                case 5: return -x + z;
                case 6: return x - z;
                case 7: return -x - z;
                case 8: return y + z;
                case 9: return -y + z;
                case 10: return y - z;
                case 11: return -y - z;
                case 12: return x + y;
                case 13: return -y + z;
                case 14: return -x + y;
                default: return -y - z;
            }
        }
    }
}
