package dev.realfluids.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import dev.realfluids.RealFluids;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** JSON-backed settings stored in config/realfluids.json. */
public final class RealFluidsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile RealFluidsConfig instance = new RealFluidsConfig();

    public enum Quality {
        OFF(0, 0),
        LOW(6, 2),
        MEDIUM(3, 4),
        HIGH(2, 8);

        /** Client ticks between wave-mesh updates. */
        public final int updateInterval;
        /** Chunk sections re-meshed per update at most. */
        public final int maxSections;

        Quality(int updateInterval, int maxSections) {
            this.updateInterval = updateInterval;
            this.maxSections = maxSections;
        }

        public Quality next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum Preset {
        PERFORMANCE, BALANCED, QUALITY, CUSTOM;

        public Preset next() {
            return switch (this) {
                case PERFORMANCE -> BALANCED;
                case BALANCED -> QUALITY;
                case QUALITY, CUSTOM -> PERFORMANCE;
            };
        }
    }

    public Preset preset = Preset.BALANCED;
    public Quality waterQuality = Quality.MEDIUM;
    public Quality lavaQuality = Quality.MEDIUM;
    public double waveIntensity = 1.0;
    /** Multiplies how fast both fluids spread (server-side tick delay). */
    public double flowSpeed = 1.0;
    /** Extra slowness for lava on top of flowSpeed. */
    public double lavaViscosity = 1.0;
    /** Radius in blocks of the simulated area around the player. */
    public int simulationDistance = 12;
    public double particleDensity = 1.0;
    public boolean shaderIntegration = true;
    public boolean advancedSimulation = true;
    public boolean lavaCoolingColors = true;

    public static RealFluidsConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(RealFluids.MOD_ID + ".json");
    }

    public static void load() {
        Path file = path();
        RealFluidsConfig loaded = null;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                loaded = GSON.fromJson(reader, RealFluidsConfig.class);
            } catch (IOException | JsonParseException e) {
                RealFluids.LOG.warn("Could not read {}, using defaults", file, e);
            }
        }
        if (loaded == null) {
            loaded = new RealFluidsConfig();
        }
        loaded.sanitize();
        instance = loaded;
        loaded.save();
    }

    public void save() {
        Path file = path();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            RealFluids.LOG.warn("Could not save {}", file, e);
        }
    }

    public void applyPreset(Preset p) {
        preset = p;
        switch (p) {
            case PERFORMANCE -> set(Quality.LOW, Quality.LOW, 8, 0.8, 0.5, false);
            case BALANCED -> set(Quality.MEDIUM, Quality.MEDIUM, 12, 1.0, 1.0, true);
            case QUALITY -> set(Quality.HIGH, Quality.HIGH, 20, 1.15, 1.3, true);
            case CUSTOM -> { }
        }
    }

    private void set(Quality water, Quality lava, int distance, double intensity, double particles, boolean advanced) {
        waterQuality = water;
        lavaQuality = lava;
        simulationDistance = distance;
        waveIntensity = intensity;
        particleDensity = particles;
        advancedSimulation = advanced;
    }

    public void sanitize() {
        if (preset == null) preset = Preset.BALANCED;
        if (waterQuality == null) waterQuality = Quality.MEDIUM;
        if (lavaQuality == null) lavaQuality = Quality.MEDIUM;
        waveIntensity = clamp(waveIntensity, 0.0, 2.0);
        flowSpeed = clamp(flowSpeed, 0.5, 2.0);
        lavaViscosity = clamp(lavaViscosity, 0.5, 3.0);
        simulationDistance = (int) clamp(simulationDistance, 6, 24);
        particleDensity = clamp(particleDensity, 0.0, 2.0);
    }

    private static double clamp(double v, double min, double max) {
        if (Double.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }
}
