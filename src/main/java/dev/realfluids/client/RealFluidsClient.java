package dev.realfluids.client;

import dev.realfluids.RealFluids;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.world.level.material.Fluids;

public final class RealFluidsClient implements ClientModInitializer {
    private static boolean lavaHandlerInstalled;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            installLavaHandler();
            FluidSurfaceManager.get().tick(client);
            ConfigScreenOpener.tick(client);
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(ClientCommandManager.literal("realfluids").executes(context -> {
                    ConfigScreenOpener.request();
                    return 1;
                })));
    }

    /** Deferred to the first client tick so Fabric API's built-in lava handler already exists. */
    private static void installLavaHandler() {
        if (lavaHandlerInstalled) {
            return;
        }
        FluidRenderHandler current = FluidRenderHandlerRegistry.INSTANCE.get(Fluids.LAVA);
        if (current == null) {
            return;
        }
        lavaHandlerInstalled = true;
        if (!(current instanceof LavaTemperatureRenderHandler)) {
            FluidRenderHandlerRegistry.INSTANCE.register(Fluids.LAVA, Fluids.FLOWING_LAVA,
                    new LavaTemperatureRenderHandler(current));
            RealFluids.LOG.info("Lava temperature colouring installed");
        }
    }
}
