package dev.realfluids.client;

import dev.realfluids.config.RealFluidsConfig;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/**
 * Wraps the lava render handler to tint lava by an estimated temperature: sources and falls
 * stay white-hot, thin spreading edges and lava touching water darken into a cooling crust.
 * Sprites and texture reloads are delegated to the original handler.
 */
public final class LavaTemperatureRenderHandler implements FluidRenderHandler {
    private static final int COOL_R = 0x6E;
    private static final int COOL_G = 0x46;
    private static final int COOL_B = 0x3A;

    private final FluidRenderHandler original;

    public LavaTemperatureRenderHandler(FluidRenderHandler original) {
        this.original = original;
    }

    @Override
    public TextureAtlasSprite[] getFluidSprites(@Nullable BlockAndTintGetter view, @Nullable BlockPos pos, FluidState state) {
        return original.getFluidSprites(view, pos, state);
    }

    @Override
    public int getFluidColor(@Nullable BlockAndTintGetter view, @Nullable BlockPos pos, FluidState state) {
        int base = original.getFluidColor(view, pos, state);
        if (view == null || pos == null || !RealFluidsConfig.get().lavaCoolingColors) {
            return base;
        }
        float t = temperature(view, pos, state);
        int r = (int) (COOL_R + (255 - COOL_R) * t);
        int g = (int) (COOL_G + (255 - COOL_G) * t);
        int b = (int) (COOL_B + (255 - COOL_B) * t);
        return multiply(base, (r << 16) | (g << 8) | b);
    }

    @Override
    public void reloadTextures(TextureAtlas textureAtlas) {
        original.reloadTextures(textureAtlas);
    }

    /** 1 = molten, 0 = crusting over. */
    static float temperature(BlockAndTintGetter view, BlockPos pos, FluidState state) {
        boolean falling = state.hasProperty(FlowingFluid.FALLING) && state.getValue(FlowingFluid.FALLING);
        float t = (state.isSource() || falling) ? 1f : 0.45f + 0.55f * (state.getAmount() / 8f);
        if (view.getFluidState(pos.above()).is(FluidTags.WATER)) {
            t -= 0.5f;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (view.getFluidState(pos.relative(d)).is(FluidTags.WATER)) {
                t -= 0.35f;
            }
        }
        return Math.max(0f, Math.min(1f, t));
    }

    private static int multiply(int a, int b) {
        int r = ((a >> 16) & 0xFF) * ((b >> 16) & 0xFF) / 255;
        int g = ((a >> 8) & 0xFF) * ((b >> 8) & 0xFF) / 255;
        int bl = (a & 0xFF) * (b & 0xFF) / 255;
        return (r << 16) | (g << 8) | bl;
    }
}
