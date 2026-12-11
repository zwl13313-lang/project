package dev.realfluids.client;

import dev.realfluids.sim.SurfaceField;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Called from chunk-meshing threads; only reads the immutable published snapshot. */
public final class FluidHeightHook {
    public static volatile boolean vanillaHookActive;
    public static volatile boolean sodiumHookActive;

    private FluidHeightHook() {
    }

    public static float adjust(Fluid fluid, BlockPos pos, float height, boolean fromSodium) {
        if (fromSodium) {
            if (!sodiumHookActive) sodiumHookActive = true;
        } else if (!vanillaHookActive) {
            vanillaHookActive = true;
        }
        // 0 / -1 mean "no fluid here", 1 means fluid above: leave those alone.
        if (!(height > 0f) || height >= 1f) {
            return height;
        }
        SurfaceField field = FluidSurfaceManager.current();
        if (field == null) {
            return height;
        }
        boolean lava;
        if (fluid.isSame(Fluids.LAVA)) {
            lava = true;
        } else if (fluid.isSame(Fluids.WATER)) {
            lava = false;
        } else {
            return height;
        }
        float off = field.offset(lava, pos.getX(), pos.getY(), pos.getZ());
        return off == 0f ? height : SurfaceField.applyOffset(height, off);
    }
}
