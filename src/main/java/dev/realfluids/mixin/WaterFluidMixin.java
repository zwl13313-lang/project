package dev.realfluids.mixin;

import dev.realfluids.config.FluidTiming;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scales how often water spreads (the "fluid movement speed" setting). Runs on the server. */
@Mixin(WaterFluid.class)
public abstract class WaterFluidMixin {
    @Inject(method = "getTickDelay", at = @At("RETURN"), cancellable = true)
    private void realfluids$scaleTickDelay(LevelReader level, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FluidTiming.water(cir.getReturnValueI()));
    }
}
