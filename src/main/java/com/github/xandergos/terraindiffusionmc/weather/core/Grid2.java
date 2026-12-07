package com.github.xandergos.terraindiffusionmc.weather.core;

/** A rectangular block of cells in world metres, row-major (i + j·nx). Cell centres at x0 + (i + 0.5)·cell. */
public final class Grid2 {
    public final int nx, nz; public final double x0M, z0M, cellM;
    public Grid2(int nx, int nz, double x0M, double z0M, double cellM) { this.nx = nx; this.nz = nz; this.x0M = x0M; this.z0M = z0M; this.cellM = cellM; }
    public int size() { return nx * nz; }
    public int idx(int i, int j) { return i + j * nx; }
    public float[] newField() { return new float[nx * nz]; }
    public double xOf(int i) { return x0M + (i + 0.5) * cellM; }
    public double zOf(int j) { return z0M + (j + 0.5) * cellM; }
    public boolean contains(double xM, double zM) { return xM >= x0M && zM >= z0M && xM < x0M + nx * cellM && zM < z0M + nz * cellM; }
    public float bilinear(float[] f, double xM, double zM) {
        double fx = (xM - x0M) / cellM - 0.5, fz = (zM - z0M) / cellM - 0.5;
        int i0 = (int) Math.floor(fx), j0 = (int) Math.floor(fz);
        double ax = fx - i0, az = fz - j0;
        int i1 = clamp(i0 + 1, nx), j1 = clamp(j0 + 1, nz); i0 = clamp(i0, nx); j0 = clamp(j0, nz);
        double a = f[idx(i0, j0)] + ax * (f[idx(i1, j0)] - f[idx(i0, j0)]);
        double b = f[idx(i0, j1)] + ax * (f[idx(i1, j1)] - f[idx(i0, j1)]);
        return (float) (a + az * (b - a));
    }
    private static int clamp(int i, int n) { return i < 0 ? 0 : i >= n ? n - 1 : i; }
}
