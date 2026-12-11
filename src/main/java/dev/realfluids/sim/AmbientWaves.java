package dev.realfluids.sim;

/**
 * Procedural wind swell added on top of the simulated ripples for sky-exposed surfaces.
 * Three directional components with different wavelengths; output is in [-1, 1].
 */
public final class AmbientWaves {
    private AmbientWaves() {
    }

    public static float sample(double x, double z, double time, double windDirection) {
        double d1 = x * Math.cos(windDirection) + z * Math.sin(windDirection);
        double d2 = x * Math.cos(windDirection + 0.9) + z * Math.sin(windDirection + 0.9);
        double d3 = x * Math.cos(windDirection - 1.3) + z * Math.sin(windDirection - 1.3);
        return (float) (0.55 * Math.sin(d1 * 0.55 - time * 1.6)
                + 0.30 * Math.sin(d2 * 0.95 - time * 2.3 + 1.7)
                + 0.15 * Math.sin(d3 * 1.7 - time * 3.1 + 4.1));
    }
}
