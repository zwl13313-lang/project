package dev.realfluids.sim;

import java.util.Arrays;

/**
 * Height-field surface simulation for one fluid type: a damped 2D wave equation
 * with viscosity, a restoring force, reflective shorelines, an absorbing border
 * and semi-Lagrangian advection along the fluid's flow.
 *
 * Pure Java with no Minecraft classes, so it is unit-tested on its own.
 * Cell (lx, lz) covers world column (originX + lx, originZ + lz); index = lz * size + lx.
 * Only cells marked as fluid surface take part; neighbours at a different surface
 * height act as walls, so a waterfall step or a shore reflects waves.
 */
public final class WaveGrid {
    public static final int NO_LEVEL = Integer.MIN_VALUE;
    private static final int SPONGE_CELLS = 3;
    private static final float SPONGE_STRENGTH = 6.0f;
    private static final float MAX_COURANT = 0.5f;

    private final FluidParams params;
    private int size;
    private int originX;
    private int originZ;
    private float[] h;
    private float[] v;
    private float[] tmpH;
    private float[] tmpV;
    private float[] flowX;
    private float[] flowZ;
    private float[] edge;
    private boolean[] mask;
    private int[] levelY;
    private int activeCells;

    public WaveGrid(FluidParams params, int size) {
        this.params = params;
        configure(size);
    }

    /** Resizes the grid. Existing state is discarded only if the size actually changes. */
    public void configure(int newSize) {
        if (newSize < 3) {
            throw new IllegalArgumentException("size must be at least 3");
        }
        if (newSize == size && h != null) {
            return;
        }
        size = newSize;
        int n = size * size;
        h = new float[n];
        v = new float[n];
        tmpH = new float[n];
        tmpV = new float[n];
        flowX = new float[n];
        flowZ = new float[n];
        edge = new float[n];
        mask = new boolean[n];
        levelY = new int[n];
        Arrays.fill(levelY, NO_LEVEL);
        activeCells = 0;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int d = Math.min(Math.min(x, z), Math.min(size - 1 - x, size - 1 - z));
                edge[z * size + x] = d >= SPONGE_CELLS ? 0f : (SPONGE_CELLS - d) / (float) SPONGE_CELLS;
            }
        }
    }

    public void clear() {
        Arrays.fill(h, 0f);
        Arrays.fill(v, 0f);
        Arrays.fill(flowX, 0f);
        Arrays.fill(flowZ, 0f);
        Arrays.fill(mask, false);
        Arrays.fill(levelY, NO_LEVEL);
        activeCells = 0;
    }

    /** Moves the window to a new world origin, keeping the state of overlapping cells. */
    public void setOrigin(int newOriginX, int newOriginZ) {
        int dx = newOriginX - originX;
        int dz = newOriginZ - originZ;
        if (dx == 0 && dz == 0) {
            return;
        }
        originX = newOriginX;
        originZ = newOriginZ;
        if (Math.abs(dx) >= size || Math.abs(dz) >= size) {
            clear();
            return;
        }
        shiftFloats(h, dx, dz);
        shiftFloats(v, dx, dz);
        shiftFloats(flowX, dx, dz);
        shiftFloats(flowZ, dx, dz);
        boolean[] newMask = new boolean[mask.length];
        int[] newLevel = new int[levelY.length];
        activeCells = 0;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int sx = x + dx;
                int sz = z + dz;
                int i = z * size + x;
                if (sx >= 0 && sz >= 0 && sx < size && sz < size) {
                    int j = sz * size + sx;
                    newMask[i] = mask[j];
                    newLevel[i] = levelY[j];
                    if (newMask[i]) {
                        activeCells++;
                    }
                } else {
                    newLevel[i] = NO_LEVEL;
                }
            }
        }
        mask = newMask;
        levelY = newLevel;
    }

    private void shiftFloats(float[] a, int dx, int dz) {
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int sx = x + dx;
                int sz = z + dz;
                tmpH[z * size + x] = (sx >= 0 && sz >= 0 && sx < size && sz < size) ? a[sz * size + sx] : 0f;
            }
        }
        System.arraycopy(tmpH, 0, a, 0, a.length);
    }

    /** Marks a cell as a fluid surface at world height y with a flow vector (blocks/s, horizontal). */
    public void setCell(int idx, int y, float fx, float fz) {
        if (!mask[idx]) {
            mask[idx] = true;
            activeCells++;
        } else if (levelY[idx] != y) {
            h[idx] = 0f;
            v[idx] = 0f;
        }
        levelY[idx] = y;
        flowX[idx] = fx;
        flowZ[idx] = fz;
    }

    public void clearCell(int idx) {
        if (mask[idx]) {
            mask[idx] = false;
            activeCells--;
        }
        h[idx] = 0f;
        v[idx] = 0f;
        flowX[idx] = 0f;
        flowZ[idx] = 0f;
        levelY[idx] = NO_LEVEL;
    }

    /** Adds a Gaussian velocity impulse centred on a world position. Negative pushes the surface down. */
    public void impulse(double worldX, double worldZ, float amount, float radius) {
        if (activeCells == 0 || amount == 0f) {
            return;
        }
        float r = Math.max(0.5f, radius);
        int reach = (int) Math.ceil(r * 2f);
        double cx = worldX - originX - 0.5;
        double cz = worldZ - originZ - 0.5;
        int x0 = (int) Math.floor(cx) - reach;
        int z0 = (int) Math.floor(cz) - reach;
        int x1 = (int) Math.ceil(cx) + reach;
        int z1 = (int) Math.ceil(cz) + reach;
        float invR2 = 1f / (r * r);
        for (int z = Math.max(0, z0); z <= Math.min(size - 1, z1); z++) {
            for (int x = Math.max(0, x0); x <= Math.min(size - 1, x1); x++) {
                int i = z * size + x;
                if (!mask[i]) {
                    continue;
                }
                double ddx = x - cx;
                double ddz = z - cz;
                float w = (float) Math.exp(-(ddx * ddx + ddz * ddz) * invR2);
                v[i] += amount * w;
            }
        }
    }

    /** Advances the simulation by dt seconds, sub-stepping to stay numerically stable. */
    public void step(float dt, boolean advect) {
        if (activeCells == 0 || dt <= 0f) {
            return;
        }
        final float c = params.waveSpeed;
        final float c2 = c * c;
        final int sub = Math.max(1, (int) Math.ceil(dt * c / MAX_COURANT));
        final float sdt = dt / sub;
        final float limit = params.maxAmplitude * 4f;
        final float vLimit = limit * 20f;
        final boolean viscous = params.viscosity > 0f;
        for (int s = 0; s < sub; s++) {
            if (viscous) {
                System.arraycopy(v, 0, tmpV, 0, v.length);
            }
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    int i = z * size + x;
                    if (!mask[i]) {
                        continue;
                    }
                    float hi = h[i];
                    int y = levelY[i];
                    float lap = sample(h, x - 1, z, y, hi) + sample(h, x + 1, z, y, hi)
                            + sample(h, x, z - 1, y, hi) + sample(h, x, z + 1, y, hi) - 4f * hi;
                    float vi = v[i] + (c2 * lap - params.restoring * hi) * sdt;
                    if (viscous) {
                        float vo = tmpV[i];
                        float lapV = sample(tmpV, x - 1, z, y, vo) + sample(tmpV, x + 1, z, y, vo)
                                + sample(tmpV, x, z - 1, y, vo) + sample(tmpV, x, z + 1, y, vo) - 4f * vo;
                        vi += params.viscosity * lapV * sdt;
                    }
                    float damp = params.damping + edge[i] * SPONGE_STRENGTH;
                    vi /= (1f + damp * sdt);
                    v[i] = clamp(vi, -vLimit, vLimit);
                }
            }
            for (int i = 0; i < h.length; i++) {
                if (mask[i]) {
                    h[i] = clamp(h[i] + v[i] * sdt, -limit, limit);
                }
            }
        }
        if (advect) {
            advect(dt);
        }
    }

    private void advect(float dt) {
        float carry = params.flowCarry * dt;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int i = z * size + x;
                float fx = flowX[i] * carry;
                float fz = flowZ[i] * carry;
                if (!mask[i] || (fx == 0f && fz == 0f)) {
                    tmpH[i] = h[i];
                    tmpV[i] = v[i];
                    continue;
                }
                float px = x - fx;
                float pz = z - fz;
                tmpH[i] = bilinear(h, px, pz, levelY[i], h[i]);
                tmpV[i] = bilinear(v, px, pz, levelY[i], v[i]);
            }
        }
        float[] swap = h;
        h = tmpH;
        tmpH = swap;
        swap = v;
        v = tmpV;
        tmpV = swap;
    }

    private float bilinear(float[] a, float px, float pz, int y, float self) {
        int x0 = (int) Math.floor(px);
        int z0 = (int) Math.floor(pz);
        float tx = px - x0;
        float tz = pz - z0;
        float a00 = sample(a, x0, z0, y, self);
        float a10 = sample(a, x0 + 1, z0, y, self);
        float a01 = sample(a, x0, z0 + 1, y, self);
        float a11 = sample(a, x0 + 1, z0 + 1, y, self);
        float top = a00 + (a10 - a00) * tx;
        float bottom = a01 + (a11 - a01) * tx;
        return top + (bottom - top) * tz;
    }

    /** Neighbour value, or the cell's own value across a wall (reflective boundary). */
    private float sample(float[] a, int x, int z, int y, float self) {
        if (x < 0 || z < 0 || x >= size || z >= size) {
            return self;
        }
        int j = z * size + x;
        return (mask[j] && levelY[j] == y) ? a[j] : self;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    public int index(int worldX, int worldZ) {
        int lx = worldX - originX;
        int lz = worldZ - originZ;
        if (lx < 0 || lz < 0 || lx >= size || lz >= size) {
            return -1;
        }
        return lz * size + lx;
    }

    public float maxAbsHeight() {
        float m = 0f;
        for (int i = 0; i < h.length; i++) {
            if (mask[i]) {
                m = Math.max(m, Math.abs(h[i]));
            }
        }
        return m;
    }

    public FluidParams params() { return params; }
    public int size() { return size; }
    public int originX() { return originX; }
    public int originZ() { return originZ; }
    public int activeCells() { return activeCells; }
    public boolean isFluid(int idx) { return mask[idx]; }
    public int levelY(int idx) { return levelY[idx]; }
    public float height(int idx) { return h[idx]; }
}
