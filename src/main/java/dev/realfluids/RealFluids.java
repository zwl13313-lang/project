package dev.realfluids;

import dev.realfluids.config.RealFluidsConfig;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RealFluids implements ModInitializer {
    public static final String MOD_ID = "realfluids";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        RealFluidsConfig.load();
        LOG.info("Advanced Realistic Fluid Physics loaded (flow speed x{}, lava viscosity x{})",
                RealFluidsConfig.get().flowSpeed, RealFluidsConfig.get().lavaViscosity);
    }
}
