package dev.realfluids.config;

/** Server-side spread timing: how many game ticks a fluid waits before spreading again. */
public final class FluidTiming {
    private FluidTiming() {
    }

    public static int water(int vanillaDelay) {
        RealFluidsConfig cfg = RealFluidsConfig.get();
        return Math.max(1, (int) Math.round(vanillaDelay / cfg.flowSpeed));
    }

    public static int lava(int vanillaDelay) {
        RealFluidsConfig cfg = RealFluidsConfig.get();
        return Math.max(2, (int) Math.round(vanillaDelay * cfg.lavaViscosity / cfg.flowSpeed));
    }
}
