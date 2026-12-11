package dev.realfluids.mixin.client;

import dev.realfluids.client.FluidHeightHook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sodium (required by Iris) meshes fluids with its own renderer, so the wave offset has to be
 * applied there too. RealFluidsMixinPlugin inspects Sodium's class first and skips this mixin
 * if the method doesn't match, so a Sodium update can't crash the game.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class SodiumFluidRendererMixin {
    @Inject(method = "fluidHeight", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void realfluids$waveHeight(BlockAndTintGetter world, Fluid fluid, BlockPos pos, Direction direction,
                                       CallbackInfoReturnable<Float> cir) {
        float height = cir.getReturnValueF();
        float adjusted = FluidHeightHook.adjust(fluid, pos, height, true);
        if (adjusted != height) {
            cir.setReturnValue(adjusted);
        }
    }
}
