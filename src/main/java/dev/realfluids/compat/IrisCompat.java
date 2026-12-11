package dev.realfluids.compat;

import dev.realfluids.RealFluids;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * Talks to Iris through its public API (net.irisshaders.iris.api.v0.IrisApi) by reflection,
 * so the mod builds and runs without Iris installed.
 */
public final class IrisCompat {
    private static boolean resolved;
    private static Object api;
    private static Method inUse;

    private IrisCompat() {
    }

    public static boolean isLoaded() {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    public static boolean isShaderPackInUse() {
        if (!resolved) {
            resolved = true;
            if (isLoaded()) {
                try {
                    Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    api = c.getMethod("getInstance").invoke(null);
                    inUse = c.getMethod("isShaderPackInUse");
                } catch (ReflectiveOperationException | LinkageError e) {
                    RealFluids.LOG.warn("Iris is installed but its API could not be reached; shader integration disabled", e);
                    api = null;
                }
            }
        }
        if (api == null) {
            return false;
        }
        try {
            return (Boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
