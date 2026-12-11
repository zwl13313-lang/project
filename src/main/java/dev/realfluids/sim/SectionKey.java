package dev.realfluids.sim;

/** Packs a chunk-section coordinate into a long (22 bits x, 22 bits z, 20 bits y, all signed). */
public final class SectionKey {
    private SectionKey() {
    }

    public static long pack(int sx, int sy, int sz) {
        return ((long) sx << 42) | (((long) sz & 0x3FFFFFL) << 20) | ((long) sy & 0xFFFFFL);
    }

    public static int x(long key) {
        return (int) (key >> 42);
    }

    public static int z(long key) {
        return (int) ((key << 22) >> 42);
    }

    public static int y(long key) {
        return (int) ((key << 44) >> 44);
    }
}
