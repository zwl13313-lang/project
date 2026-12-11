package dev.realfluids.sim;

/**
 * Immutable snapshot of surface offsets, published by the client tick and read by
 * chunk-meshing threads. Never mutated after construction, so it is safe to share.
 */
public final class SurfaceField {
    public static final byte NONE = 0;
    public static final byte WATER = 1;
    public static final byte LAVA = 2;

    private final int originX;
    private final int originZ;
    private final int size;
    private final int[] surfaceY;
    private final byte[] type;
    private final float[] offset;

    public SurfaceField(int originX, int originZ, int size, int[] surfaceY, byte[] type, float[] offset) {
        this.originX = originX;
        this.originZ = originZ;
        this.size = size;
        this.surfaceY = surfaceY;
        this.type = type;
        this.offset = offset;
    }

    /** Wave offset (blocks) for the surface block at (x, y, z), or 0 if it isn't a simulated surface. */
    public float offset(boolean lava, int x, int y, int z) {
        int lx = x - originX;
        int lz = z - originZ;
        if (lx < 0 || lz < 0 || lx >= size || lz >= size) {
            return 0f;
        }
        int i = lz * size + lx;
        byte t = type[i];
        if (t == NONE || surfaceY[i] != y || (t == LAVA) != lava) {
            return 0f;
        }
        return offset[i];
    }

    /**
     * Applies an offset to a vanilla fluid height (0..1) without crossing the 0.8 threshold
     * that vanilla and Sodium use to weight corner averages, so shorelines stay continuous.
     */
    public static float applyOffset(float height, float off) {
        float r = height + off;
        if (height >= 0.8f) {
            return Math.max(0.8f, Math.min(0.995f, r));
        }
        return Math.max(0.02f, Math.min(0.795f, r));
    }
}
