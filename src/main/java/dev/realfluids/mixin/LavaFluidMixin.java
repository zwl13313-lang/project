package dev.realfluids.mixin;

import dev.realfluids.config.FluidTiming;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies lava viscosity and flow speed to lava's spread timing. Runs on the server. */
@Mixin(LavaFluid.class)
public abstract class LavaFluidMixin {
    @Inject(method = "getTickDelay", at = @At("RETURN"), cancellable = true)
    private void realfluids$scaleTickDelay(LevelReader level, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FluidTiming.lava(cir.getReturnValueI()));
    }
}
