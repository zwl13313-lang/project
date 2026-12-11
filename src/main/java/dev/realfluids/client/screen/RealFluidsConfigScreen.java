package dev.realfluids.client.screen;

import dev.realfluids.client.FluidHeightHook;
import dev.realfluids.client.FluidSurfaceManager;
import dev.realfluids.compat.CompatState;
import dev.realfluids.compat.IrisCompat;
import dev.realfluids.config.RealFluidsConfig;
import dev.realfluids.config.RealFluidsConfig.Quality;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/** In-game settings, built only from vanilla widgets so no config library is needed. */
public final class RealFluidsConfigScreen extends Screen {
    private static final int WIDGET_WIDTH = 150;
    private static final int ROW = 24;

    @Nullable
    private final Screen parent;
    private final RealFluidsConfig cfg = RealFluidsConfig.get();
    private final boolean lavaColorsAtOpen;
    private Button presetButton;

    public RealFluidsConfigScreen(@Nullable Screen parent) {
        this(parent, RealFluidsConfig.get().lavaCoolingColors);
    }

    private RealFluidsConfigScreen(@Nullable Screen parent, boolean lavaColorsAtOpen) {
        super(Component.translatable("realfluids.config.title"));
        this.parent = parent;
        this.lavaColorsAtOpen = lavaColorsAtOpen;
    }

    @Override
    protected void init() {
        int left = this.width / 2 - WIDGET_WIDTH - 5;
        int right = this.width / 2 + 5;
        int y = 44;

        presetButton = addRenderableWidget(Button.builder(presetLabel(), b -> {
            cfg.applyPreset(cfg.preset.next());
            this.minecraft.setScreen(new RealFluidsConfigScreen(parent, lavaColorsAtOpen));
        }).bounds(left, y, WIDGET_WIDTH, 20).tooltip(tip("preset")).build());
        addRenderableWidget(toggle(right, y, "advanced", () -> cfg.advancedSimulation,
                v -> cfg.advancedSimulation = v, true));

        y += ROW;
        addRenderableWidget(quality(left, y, "water_quality", () -> cfg.waterQuality, q -> cfg.waterQuality = q));
        addRenderableWidget(quality(right, y, "lava_quality", () -> cfg.lavaQuality, q -> cfg.lavaQuality = q));

        y += ROW;
        addRenderableWidget(new Slider(left, y, "wave_intensity", 0.0, 2.0, cfg.waveIntensity,
                v -> { cfg.waveIntensity = round2(v); markCustom(); }, RealFluidsConfigScreen::percent));
        addRenderableWidget(new Slider(right, y, "sim_distance", 6, 24, cfg.simulationDistance,
                v -> { cfg.simulationDistance = (int) Math.round(v); markCustom(); },
                v -> Math.round(v) + " blocks"));

        y += ROW;
        addRenderableWidget(new Slider(left, y, "flow_speed", 0.5, 2.0, cfg.flowSpeed,
                v -> cfg.flowSpeed = round2(v), RealFluidsConfigScreen::multiplier));
        addRenderableWidget(new Slider(right, y, "lava_viscosity", 0.5, 3.0, cfg.lavaViscosity,
                v -> cfg.lavaViscosity = round2(v), RealFluidsConfigScreen::multiplier));

        y += ROW;
        addRenderableWidget(new Slider(left, y, "particle_density", 0.0, 2.0, cfg.particleDensity,
                v -> { cfg.particleDensity = round2(v); markCustom(); }, RealFluidsConfigScreen::percent));
        addRenderableWidget(toggle(right, y, "shader_integration", () -> cfg.shaderIntegration,
                v -> cfg.shaderIntegration = v, false));

        y += ROW;
        addRenderableWidget(toggle(left, y, "lava_colors", () -> cfg.lavaCoolingColors,
                v -> cfg.lavaCoolingColors = v, false));

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font, statusLine(), this.width / 2, 27, 0xFFA8A8A8);
    }

    private Component statusLine() {
        String shaders = !IrisCompat.isLoaded() ? "no Iris" : (IrisCompat.isShaderPackInUse() ? "pack on" : "pack off");
        String mesh;
        if (FluidHeightHook.sodiumHookActive) {
            mesh = "Sodium";
        } else if (FluidHeightHook.vanillaHookActive) {
            mesh = "vanilla";
        } else if (Boolean.FALSE.equals(CompatState.sodiumHookAccepted)) {
            mesh = "unavailable";
        } else {
            mesh = "waiting";
        }
        FluidSurfaceManager m = FluidSurfaceManager.get();
        return Component.translatable("realfluids.config.status", shaders, mesh, m.waterCells(), m.lavaCells());
    }

    @Override
    public void onClose() {
        cfg.sanitize();
        cfg.save();
        if (cfg.lavaCoolingColors != lavaColorsAtOpen && this.minecraft.level != null) {
            this.minecraft.levelRenderer.allChanged();
        }
        this.minecraft.setScreen(parent);
    }

    // ------------------------------------------------------------------ widgets

    private void markCustom() {
        cfg.preset = RealFluidsConfig.Preset.CUSTOM;
        if (presetButton != null) {
            presetButton.setMessage(presetLabel());
        }
    }

    private Component presetLabel() {
        return Component.translatable("realfluids.option.preset").append(": ")
                .append(Component.translatable("realfluids.preset." + cfg.preset.name().toLowerCase(Locale.ROOT)));
    }

    private Button toggle(int x, int y, String key, BooleanSupplier get, Consumer<Boolean> set, boolean affectsPreset) {
        return Button.builder(toggleLabel(key, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            if (affectsPreset) {
                markCustom();
            }
            b.setMessage(toggleLabel(key, get.getAsBoolean()));
        }).bounds(x, y, WIDGET_WIDTH, 20).tooltip(tip(key)).build();
    }

    private static Component toggleLabel(String key, boolean on) {
        return Component.translatable("realfluids.option." + key).append(": ")
                .append(on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private Button quality(int x, int y, String key, Supplier<Quality> get, Consumer<Quality> set) {
        return Button.builder(qualityLabel(key, get.get()), b -> {
            set.accept(get.get().next());
            markCustom();
            b.setMessage(qualityLabel(key, get.get()));
        }).bounds(x, y, WIDGET_WIDTH, 20).tooltip(tip(key)).build();
    }

    private static Component qualityLabel(String key, Quality q) {
        return Component.translatable("realfluids.option." + key).append(": ")
                .append(Component.translatable("realfluids.quality." + q.name().toLowerCase(Locale.ROOT)));
    }

    private static Tooltip tip(String key) {
        return Tooltip.create(Component.translatable("realfluids.option." + key + ".tooltip"));
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String percent(double v) {
        return Math.round(v * 100) + "%";
    }

    private static String multiplier(double v) {
        return String.format(Locale.ROOT, "%.2fx", v);
    }

    private static final class Slider extends AbstractSliderButton {
        private final String key;
        private final double min;
        private final double max;
        private final DoubleConsumer setter;
        private final DoubleFunction<String> format;

        Slider(int x, int y, String key, double min, double max, double current,
               DoubleConsumer setter, DoubleFunction<String> format) {
            super(x, y, WIDGET_WIDTH, 20, Component.empty(), (current - min) / (max - min));
            this.key = key;
            this.min = min;
            this.max = max;
            this.setter = setter;
            this.format = format;
            setTooltip(tip(key));
            updateMessage();
        }

        private double real() {
            return min + this.value * (max - min);
        }

        @Override
        protected void updateMessage() {
            if (key == null) {
                return; // called from the super constructor before fields are set
            }
            setMessage(Component.translatable("realfluids.option." + key).append(": " + format.apply(real())));
        }

        @Override
        protected void applyValue() {
            setter.accept(real());
        }
    }
}
