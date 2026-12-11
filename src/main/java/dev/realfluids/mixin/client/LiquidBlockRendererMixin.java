package dev.realfluids.mixin.client;

import dev.realfluids.client.FluidHeightHook;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla fluid mesher: adds the simulated wave offset to each fluid block's surface height.
 * Corner heights are averaged from these per-block heights, so the surface stays smooth.
 * Shader packs then shade this real geometry like any other water.
 */
@Mixin(LiquidBlockRenderer.class)
public abstract class LiquidBlockRendererMixin {
    @Inject(
            method = "getHeight(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F",
            at = @At("RETURN"),
            cancellable = true,
            require = 0
    )
    private void realfluids$waveHeight(BlockAndTintGetter level, Fluid fluid, BlockPos pos, BlockState blockState,
                                       FluidState fluidState, CallbackInfoReturnable<Float> cir) {
        float height = cir.getReturnValueF();
        float adjusted = FluidHeightHook.adjust(fluid, pos, height, false);
        if (adjusted != height) {
            cir.setReturnValue(adjusted);
        }
    }
}
