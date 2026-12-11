package dev.realfluids.sim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaveGridTest {
    private static WaveGrid pool(FluidParams p, int size, int y) {
        WaveGrid g = new WaveGrid(p, size);
        for (int i = 0; i < size * size; i++) {
            g.setCell(i, y, 0f, 0f);
        }
        return g;
    }

    @Test
    void staysFiniteAndBoundedUnderRandomDisturbance() {
        WaveGrid g = pool(FluidParams.WATER, 41, 62);
        java.util.Random r = new java.util.Random(7);
        for (int t = 0; t < 4000; t++) {
            if (t % 3 == 0) {
                g.impulse(r.nextDouble() * 41, r.nextDouble() * 41, (r.nextFloat() - 0.5f) * 4f, 1f);
            }
            g.step(0.05f, false);
        }
        float m = g.maxAbsHeight();
        assertFalse(Float.isNaN(m));
        assertTrue(m <= FluidParams.WATER.maxAmplitude * 4f + 1e-6f);
    }

    @Test
    void rippleDecaysOverTime() {
        WaveGrid g = pool(FluidParams.WATER, 31, 62);
        g.impulse(15.5, 15.5, -2f, 1f);
        g.step(0.05f, false);
        float early = g.maxAbsHeight();
        for (int t = 0; t < 200; t++) {
            g.step(0.05f, false);
        }
        assertTrue(early > 0.01f, "impulse should displace the surface");
        assertTrue(g.maxAbsHeight() < early * 0.05f, "ripple should mostly die out after 10 s");
    }

    @Test
    void propagationIsSymmetric() {
        WaveGrid g = pool(FluidParams.WATER, 31, 62);
        g.impulse(15.5, 15.5, -2f, 1f);
        for (int t = 0; t < 10; t++) {
            g.step(0.05f, false);
        }
        float east = g.height(g.index(19, 15));
        float south = g.height(g.index(15, 19));
        assertEquals(east, south, 1e-5f);
    }

    @Test
    void lavaRipplesTravelSlowerThanWater() {
        WaveGrid water = pool(FluidParams.WATER, 41, 10);
        WaveGrid lava = pool(FluidParams.LAVA, 41, 10);
        water.impulse(20.5, 20.5, -2f, 1f);
        lava.impulse(20.5, 20.5, -2f, 1f);
        for (int t = 0; t < 20; t++) {
            water.step(0.05f, false);
            lava.step(0.05f, false);
        }
        int probe = water.index(26, 20);
        assertTrue(Math.abs(water.height(probe)) > Math.abs(lava.height(probe)) * 3f);
    }

    @Test
    void cellsAtAnotherHeightActAsWalls() {
        WaveGrid g = pool(FluidParams.WATER, 21, 62);
        for (int z = 0; z < 21; z++) {
            for (int x = 11; x < 21; x++) {
                g.setCell(z * 21 + x, 58, 0f, 0f);
            }
        }
        g.impulse(5.5, 10.5, -2f, 1f);
        for (int t = 0; t < 60; t++) {
            g.step(0.05f, false);
        }
        assertEquals(0f, g.height(g.index(16, 10)), 0f, "lower pool must not receive ripples across the step");
    }

    @Test
    void flowCarriesRipplesDownstream() {
        int size = 41;
        WaveGrid still = pool(FluidParams.WATER, size, 62);
        WaveGrid river = new WaveGrid(FluidParams.WATER, size);
        for (int i = 0; i < size * size; i++) {
            river.setCell(i, 62, 1f, 0f);
        }
        still.impulse(14.5, 20.5, -2f, 1f);
        river.impulse(14.5, 20.5, -2f, 1f);
        for (int t = 0; t < 30; t++) {
            still.step(0.05f, true);
            river.step(0.05f, true);
        }
        assertTrue(centroidX(river, size) > centroidX(still, size) + 0.5);
    }

    private static double centroidX(WaveGrid g, int size) {
        double sum = 0;
        double weight = 0;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                float a = Math.abs(g.height(z * size + x));
                sum += a * x;
                weight += a;
            }
        }
        return sum / weight;
    }

    @Test
    void recenterKeepsOverlappingState() {
        WaveGrid g = pool(FluidParams.WATER, 21, 62);
        g.impulse(10.5, 10.5, -2f, 1f);
        g.step(0.05f, false);
        float before = g.height(g.index(10, 10));
        g.setOrigin(3, -2);
        assertEquals(before, g.height(g.index(10, 10)), 0f);
        assertFalse(g.isFluid(g.index(3 + 20, 10)), "newly exposed column is unknown until rescanned");
    }

    @Test
    void sectionKeysRoundTrip() {
        int[][] cases = {{0, 0, 0}, {-1, -4, -1}, {1874999, 2047, -1874999}, {-37, 19, 125}};
        for (int[] c : cases) {
            long k = SectionKey.pack(c[0], c[1], c[2]);
            assertEquals(c[0], SectionKey.x(k));
            assertEquals(c[1], SectionKey.y(k));
            assertEquals(c[2], SectionKey.z(k));
        }
    }

    @Test
    void offsetsNeverCrossVanillaWeightingThreshold() {
        assertTrue(SurfaceField.applyOffset(0.8889f, -0.2f) >= 0.8f);
        assertTrue(SurfaceField.applyOffset(0.7f, 0.2f) < 0.8f);
        assertTrue(SurfaceField.applyOffset(0.1f, -0.2f) > 0f);
    }
}
