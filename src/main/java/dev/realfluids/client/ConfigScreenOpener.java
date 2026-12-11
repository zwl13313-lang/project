package dev.realfluids.client;

import dev.realfluids.client.screen.RealFluidsConfigScreen;
import net.minecraft.client.Minecraft;

/** Opens the config screen one tick after /realfluids, once the chat screen has closed. */
public final class ConfigScreenOpener {
    private static boolean requested;

    private ConfigScreenOpener() {
    }

    public static void request() {
        requested = true;
    }

    public static void tick(Minecraft mc) {
        if (requested && mc.screen == null) {
            requested = false;
            mc.setScreen(new RealFluidsConfigScreen(null));
        }
    }
}
