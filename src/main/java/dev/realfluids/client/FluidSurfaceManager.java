package dev.realfluids.client;

import dev.realfluids.compat.IrisCompat;
import dev.realfluids.config.RealFluidsConfig;
import dev.realfluids.config.RealFluidsConfig.Quality;
import dev.realfluids.sim.AmbientWaves;
import dev.realfluids.sim.FluidParams;
import dev.realfluids.sim.SectionKey;
import dev.realfluids.sim.SurfaceField;
import dev.realfluids.sim.WaveGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Client-side fluid surface simulation around the player.
 *
 * Each tick it (1) rescans part of the window for water/lava surfaces, flow and waterfalls,
 * (2) feeds disturbances from entities, rain and waterfall impacts into two WaveGrids,
 * (3) steps the physics, and every few ticks (4) publishes an immutable SurfaceField and asks
 * the chunk renderer to rebuild only the sections whose surface moved noticeably.
 */
public final class FluidSurfaceManager {
    private static final FluidSurfaceManager INSTANCE = new FluidSurfaceManager();
    private static volatile SurfaceField current;

    private static final int NONE = Integer.MIN_VALUE;
    private static final int SCAN_UP = 10;
    private static final int SCAN_DOWN = 14;
    private static final float REMESH_THRESHOLD = 0.012f;
    private static final float TICK_SECONDS = 0.05f;

    private final WaveGrid water = new WaveGrid(FluidParams.WATER, 25);
    private final WaveGrid lava = new WaveGrid(FluidParams.LAVA, 25);
    private final SplittableRandom random = new SplittableRandom();
    private final Set<Long> pendingFlush = new HashSet<>();
    private final Map<Long, Float> sectionDiff = new HashMap<>();
    private final BlockPos.MutableBlockPos scanPos = new BlockPos.MutableBlockPos();

    private int radius = -1;
    private int size = 25;
    private int originX;
    private int originZ;
    private int centerY;
    private boolean[] sky;
    private boolean[] steam;
    private int[] impactY;
    private byte[] impactType;
    private float[] meshed;
    private int[] meshedY;
    private ClientLevel level;
    private boolean initialized;
    private int scanRow;
    private long ticks;
    private float windDirection = 0.7f;
    private int lastRemeshCount;

    private FluidSurfaceManager() {
        allocate(size);
    }

    public static FluidSurfaceManager get() {
        return INSTANCE;
    }

    /** Snapshot read by the mesher hooks; null when nothing is simulated. */
    public static SurfaceField current() {
        return current;
    }

    public int waterCells() {
        return water.activeCells();
    }

    public int lavaCells() {
        return lava.activeCells();
    }

    public int lastRemeshCount() {
        return lastRemeshCount;
    }

    private void allocate(int s) {
        int n = s * s;
        sky = new boolean[n];
        steam = new boolean[n];
        impactY = new int[n];
        impactType = new byte[n];
        meshed = new float[n];
        meshedY = new int[n];
        Arrays.fill(impactY, NONE);
        Arrays.fill(meshedY, NONE);
    }

    public void tick(Minecraft mc) {
        RealFluidsConfig cfg = RealFluidsConfig.get();
        ClientLevel lvl = mc.level;
        if (lvl == null || mc.player == null) {
            if (level != null) {
                reset();
                level = null;
            }
            return;
        }
        if (lvl != level) {
            reset();
            level = lvl;
        }
        if (mc.isPaused()) {
            return;
        }

        boolean waterOn = cfg.waterQuality != Quality.OFF;
        boolean lavaOn = cfg.lavaQuality != Quality.OFF;
        if (!waterOn && !lavaOn) {
            flushAll(lvl);
            return;
        }

        if (cfg.simulationDistance != radius) {
            flushAll(lvl);
            radius = cfg.simulationDistance;
            size = radius * 2 + 1;
            water.configure(size);
            lava.configure(size);
            water.clear();
            lava.clear();
            allocate(size);
            initialized = false;
        }

        int px = Mth.floor(mc.player.getX());
        int py = Mth.floor(mc.player.getY());
        int pz = Mth.floor(mc.player.getZ());
        int move = Math.max(2, radius / 3);
        if (!initialized || Math.abs(px - (originX + radius)) > move || Math.abs(pz - (originZ + radius)) > move
                || Math.abs(py - centerY) > 6) {
            recenter(px - radius, pz - radius, py);
            scanRows(lvl, 0, size);
            initialized = true;
        } else {
            int rows = Math.max(1, size / 16);
            scanRows(lvl, scanRow, rows);
            scanRow = (scanRow + rows) % size;
        }

        ticks++;
        windDirection += (float) ((random.nextDouble() - 0.5) * 0.01);

        disturbFromEntities(lvl, cfg, waterOn, lavaOn);
        if (cfg.advancedSimulation) {
            disturbFromRain(lvl, cfg, waterOn);
            disturbFromWaterfalls(cfg, waterOn, lavaOn);
        }
        spawnParticles(lvl, cfg, waterOn, lavaOn);

        if (waterOn) {
            water.step(TICK_SECONDS, cfg.advancedSimulation);
        }
        if (lavaOn) {
            lava.step(TICK_SECONDS, cfg.advancedSimulation);
        }

        int interval = Math.min(waterOn ? cfg.waterQuality.updateInterval : Integer.MAX_VALUE,
                lavaOn ? cfg.lavaQuality.updateInterval : Integer.MAX_VALUE);
        int maxSections = Math.max(waterOn ? cfg.waterQuality.maxSections : 0,
                lavaOn ? cfg.lavaQuality.maxSections : 0);
        if (ticks % interval == 0) {
            publish(lvl, cfg, waterOn, lavaOn, maxSections);
        }
    }

    // ------------------------------------------------------------------ scanning

    private void recenter(int newOriginX, int newOriginZ, int y) {
        int dx = newOriginX - originX;
        int dz = newOriginZ - originZ;
        if (dx != 0 || dz != 0) {
            float[] newMeshed = new float[meshed.length];
            int[] newMeshedY = new int[meshedY.length];
            Arrays.fill(newMeshedY, NONE);
            for (int lz = 0; lz < size; lz++) {
                for (int lx = 0; lx < size; lx++) {
                    int i = lz * size + lx;
                    if (meshedY[i] == NONE) {
                        continue;
                    }
                    int nx = lx - dx;
                    int nz = lz - dz;
                    if (nx >= 0 && nz >= 0 && nx < size && nz < size) {
                        newMeshed[nz * size + nx] = meshed[i];
                        newMeshedY[nz * size + nx] = meshedY[i];
                    } else if (meshed[i] != 0f) {
                        // Leaving the window: rebuild it flat so no frozen waves stay behind.
                        pendingFlush.add(SectionKey.pack((originX + lx) >> 4, meshedY[i] >> 4, (originZ + lz) >> 4));
                    }
                }
            }
            meshed = newMeshed;
            meshedY = newMeshedY;
        }
        originX = newOriginX;
        originZ = newOriginZ;
        centerY = y;
        water.setOrigin(newOriginX, newOriginZ);
        lava.setOrigin(newOriginX, newOriginZ);
    }

    private void scanRows(ClientLevel lvl, int startRow, int rows) {
        int top = centerY + SCAN_UP;
        int bottom = centerY - SCAN_DOWN;
        for (int k = 0; k < rows; k++) {
            int lz = (startRow + k) % size;
            for (int lx = 0; lx < size; lx++) {
                scanColumn(lvl, lx, lz, top, bottom);
            }
        }
    }

    private void scanColumn(ClientLevel lvl, int lx, int lz, int top, int bottom) {
        int i = lz * size + lx;
        int wx = originX + lx;
        int wz = originZ + lz;
        impactY[i] = NONE;
        steam[i] = false;
        sky[i] = false;
        boolean foundWater = false;
        boolean foundLava = false;
        BlockPos.MutableBlockPos pos = scanPos;

        for (int y = top; y >= bottom; y--) {
            pos.set(wx, y, wz);
            FluidState fs = lvl.getFluidState(pos);
            if (fs.isEmpty()) {
                continue;
            }
            boolean isLava = fs.is(FluidTags.LAVA);
            if (!isLava && !fs.is(FluidTags.WATER)) {
                break; // another mod's fluid: leave it alone
            }
            if (isFalling(fs)) {
                // Follow the fall down to where it lands in a pool.
                for (int yy = y - 1; yy >= bottom; yy--) {
                    pos.set(wx, yy, wz);
                    FluidState below = lvl.getFluidState(pos);
                    if (below.isEmpty() || below.is(FluidTags.LAVA) != isLava) {
                        break;
                    }
                    if (!isFalling(below)) {
                        impactY[i] = yy;
                        impactType[i] = isLava ? SurfaceField.LAVA : SurfaceField.WATER;
                        break;
                    }
                }
                break;
            }
            pos.set(wx, y + 1, wz);
            if (lvl.getFluidState(pos).is(isLava ? FluidTags.LAVA : FluidTags.WATER)) {
                break; // scan started underwater: no open surface in this column
            }
            pos.set(wx, y, wz);
            Vec3 flow = fs.getFlow(lvl, pos);
            sky[i] = lvl.canSeeSky(pos.above());
            if (isLava) {
                lava.setCell(i, y, (float) flow.x, (float) flow.z);
                steam[i] = touchesWater(lvl, wx, y, wz);
                foundLava = true;
            } else {
                water.setCell(i, y, (float) flow.x, (float) flow.z);
                foundWater = true;
            }
            break;
        }
        if (!foundWater) {
            water.clearCell(i);
        }
        if (!foundLava) {
            lava.clearCell(i);
        }
    }

    private static boolean isFalling(FluidState fs) {
        return !fs.isSource() && fs.hasProperty(FlowingFluid.FALLING) && fs.getValue(FlowingFluid.FALLING);
    }

    private boolean touchesWater(ClientLevel lvl, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        return lvl.getFluidState(p.set(x + 1, y, z)).is(FluidTags.WATER)
                || lvl.getFluidState(p.set(x - 1, y, z)).is(FluidTags.WATER)
                || lvl.getFluidState(p.set(x, y, z + 1)).is(FluidTags.WATER)
                || lvl.getFluidState(p.set(x, y, z - 1)).is(FluidTags.WATER)
                || lvl.getFluidState(p.set(x, y + 1, z)).is(FluidTags.WATER);
    }

    // ------------------------------------------------------------------ disturbances

    private void disturbFromEntities(ClientLevel lvl, RealFluidsConfig cfg, boolean waterOn, boolean lavaOn) {
        AABB box = new AABB(originX, centerY - SCAN_DOWN, originZ,
                originX + size, centerY + SCAN_UP + 2, originZ + size);
        float intensity = (float) cfg.waveIntensity;
        if (intensity <= 0f) {
            return;
        }
        for (Entity e : lvl.getEntities((Entity) null, box, ent -> !ent.isSpectator())) {
            int i = water.index(Mth.floor(e.getX()), Mth.floor(e.getZ()));
            if (i < 0) {
                continue;
            }
            WaveGrid grid;
            if (waterOn && water.isFluid(i)) {
                grid = water;
            } else if (lavaOn && lava.isFluid(i)) {
                grid = lava;
            } else {
                continue;
            }
            double surface = grid.levelY(i) + 0.9;
            double feet = e.getY();
            double head = feet + e.getBbHeight();
            if (feet > surface + 0.15 || head < surface - 0.3) {
                continue;
            }
            double dx = e.getX() - e.xo;
            double dy = e.getY() - e.yo;
            double dz = e.getZ() - e.zo;
            float width = Math.max(0.3f, e.getBbWidth());
            float amount = (float) (Math.sqrt(dx * dx + dz * dz) * width * 3.0);
            if (dy < -0.18 && e.yo >= surface - 0.05 && feet < surface) {
                amount += (float) (-dy * width * 6.0);
                splash(lvl, cfg, e.getX(), surface, e.getZ(), width, (float) -dy, grid == lava);
            }
            if (amount > 0.004f) {
                grid.impulse(e.getX(), e.getZ(), -amount * grid.params().impulseScale * intensity,
                        Math.max(0.6f, width * 0.8f));
            }
        }
    }

    private void disturbFromRain(ClientLevel lvl, RealFluidsConfig cfg, boolean waterOn) {
        if (!waterOn || !lvl.isRaining() || water.activeCells() == 0) {
            return;
        }
        float rain = lvl.getRainLevel(1f);
        int n = size * size;
        int drops = (int) (n * 0.004f * rain);
        float strength = -0.25f * (float) cfg.waveIntensity;
        for (int k = 0; k < drops; k++) {
            int i = random.nextInt(n);
            if (water.isFluid(i) && sky[i]) {
                water.impulse(originX + (i % size) + random.nextDouble(), originZ + (i / size) + random.nextDouble(),
                        strength, 0.5f);
            }
        }
    }

    private void disturbFromWaterfalls(RealFluidsConfig cfg, boolean waterOn, boolean lavaOn) {
        float intensity = (float) cfg.waveIntensity;
        for (int i = 0; i < impactY.length; i++) {
            if (impactY[i] == NONE) {
                continue;
            }
            boolean isLava = impactType[i] == SurfaceField.LAVA;
            if (isLava ? !lavaOn : !waterOn) {
                continue;
            }
            WaveGrid grid = isLava ? lava : water;
            double wx = originX + (i % size) + 0.5 + (random.nextDouble() - 0.5) * 1.6;
            double wz = originZ + (i / size) + 0.5 + (random.nextDouble() - 0.5) * 1.6;
            float strength = (isLava ? 0.25f : 0.6f) * intensity * (0.5f + (float) random.nextDouble());
            grid.impulse(wx, wz, -strength, 0.8f);
        }
    }

    // ------------------------------------------------------------------ particles

    private void splash(ClientLevel lvl, RealFluidsConfig cfg, double x, double y, double z,
                        float width, float speed, boolean isLava) {
        int count = Math.min(24, (int) (width * 10f * speed * cfg.particleDensity) + 1);
        for (int k = 0; k < count; k++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = width * (0.4 + random.nextDouble() * 0.5);
            double px = x + Math.cos(a) * r;
            double pz = z + Math.sin(a) * r;
            if (isLava) {
                lvl.addParticle(ParticleTypes.LAVA, px, y + 0.1, pz, 0, 0, 0);
            } else {
                lvl.addParticle(ParticleTypes.SPLASH, px, y + 0.1, pz, Math.cos(a) * 0.1, 0.15, Math.sin(a) * 0.1);
            }
        }
    }

    private void spawnParticles(ClientLevel lvl, RealFluidsConfig cfg, boolean waterOn, boolean lavaOn) {
        double density = cfg.particleDensity;
        if (density <= 0) {
            return;
        }
        int n = size * size;
        for (int i = 0; i < n; i++) {
            double x = originX + (i % size) + random.nextDouble();
            double z = originZ + (i / size) + random.nextDouble();
            if (impactY[i] != NONE && cfg.advancedSimulation) {
                double y = impactY[i] + 1.0;
                if (impactType[i] == SurfaceField.WATER && waterOn) {
                    if (random.nextDouble() < 0.6 * density) {
                        lvl.addParticle(ParticleTypes.SPLASH, x, y, z, 0, 0.1, 0);
                    }
                    if (random.nextDouble() < 0.12 * density) {
                        lvl.addParticle(ParticleTypes.CLOUD, x, y + 0.2, z,
                                (random.nextDouble() - 0.5) * 0.04, 0.03, (random.nextDouble() - 0.5) * 0.04);
                    }
                } else if (impactType[i] == SurfaceField.LAVA && lavaOn && random.nextDouble() < 0.2 * density) {
                    lvl.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
                }
            }
            if (lavaOn && steam[i] && lava.isFluid(i) && random.nextDouble() < 0.1 * density) {
                lvl.addParticle(ParticleTypes.CLOUD, x, lava.levelY(i) + 1.1, z, 0, 0.05, 0);
            }
        }
        if (lavaOn && lava.activeCells() > 0) {
            double expected = n * 0.0025 * density;
            int attempts = (int) expected + (random.nextDouble() < expected - Math.floor(expected) ? 1 : 0);
            for (int k = 0; k < attempts; k++) {
                int i = random.nextInt(n);
                if (!lava.isFluid(i)) {
                    continue;
                }
                double x = originX + (i % size) + random.nextDouble();
                double z = originZ + (i / size) + random.nextDouble();
                double y = lava.levelY(i) + 0.95;
                if (random.nextDouble() < 0.7) {
                    lvl.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0.03 + random.nextDouble() * 0.04, 0);
                } else {
                    lvl.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
                }
            }
        }
    }

    // ------------------------------------------------------------------ publishing

    private void publish(ClientLevel lvl, RealFluidsConfig cfg, boolean waterOn, boolean lavaOn, int maxSections) {
        int n = size * size;
        int[] ys = new int[n];
        byte[] types = new byte[n];
        float[] offsets = new float[n];
        boolean shaderPack = cfg.shaderIntegration && IrisCompat.isShaderPackInUse();
        // Shader packs usually add their own vertex waves; scale ours down so they don't stack.
        float scale = (float) cfg.waveIntensity * (shaderPack ? 0.6f : 1f);
        float weather = 1f + lvl.getRainLevel(1f) * 0.8f + lvl.getThunderLevel(1f) * 1.2f;
        double time = ticks * TICK_SECONDS;
        float waterLimit = FluidParams.WATER.maxAmplitude * 1.5f;
        float lavaLimit = FluidParams.LAVA.maxAmplitude * 1.5f;

        for (int i = 0; i < n; i++) {
            double wx = originX + (i % size) + 0.5;
            double wz = originZ + (i / size) + 0.5;
            if (waterOn && water.isFluid(i)) {
                float ambient = sky[i]
                        ? AmbientWaves.sample(wx, wz, time, windDirection) * FluidParams.WATER.ambientAmplitude * weather
                        : 0f;
                offsets[i] = Mth.clamp((water.height(i) + ambient) * scale, -waterLimit, waterLimit);
                ys[i] = water.levelY(i);
                types[i] = SurfaceField.WATER;
            } else if (lavaOn && lava.isFluid(i)) {
                float ambient = AmbientWaves.sample(wx, wz, time * 0.3, windDirection + 1.3)
                        * FluidParams.LAVA.ambientAmplitude;
                offsets[i] = Mth.clamp((lava.height(i) + ambient) * scale, -lavaLimit, lavaLimit);
                ys[i] = lava.levelY(i);
                types[i] = SurfaceField.LAVA;
            } else {
                ys[i] = NONE;
            }
        }
        current = new SurfaceField(originX, originZ, size, ys, types, offsets);
        scheduleRemesh(lvl, ys, offsets, maxSections);
    }

    private void scheduleRemesh(ClientLevel lvl, int[] ys, float[] offsets, int maxSections) {
        sectionDiff.clear();
        int n = ys.length;
        for (int i = 0; i < n; i++) {
            int wx = originX + (i % size);
            int wz = originZ + (i / size);
            if (meshedY[i] != ys[i]) {
                if (meshedY[i] != NONE && meshed[i] != 0f) {
                    pendingFlush.add(SectionKey.pack(wx >> 4, meshedY[i] >> 4, wz >> 4));
                }
                meshed[i] = 0f;
                meshedY[i] = ys[i];
            }
            if (ys[i] == NONE) {
                continue;
            }
            float diff = Math.abs(offsets[i] - meshed[i]);
            if (diff > 0f) {
                sectionDiff.merge(SectionKey.pack(wx >> 4, ys[i] >> 4, wz >> 4), diff, Math::max);
            }
        }

        List<Map.Entry<Long, Float>> candidates = new ArrayList<>();
        for (Map.Entry<Long, Float> e : sectionDiff.entrySet()) {
            if (e.getValue() > REMESH_THRESHOLD) {
                candidates.add(e);
            }
        }
        candidates.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
        Set<Long> chosen = new HashSet<>();
        for (int k = 0; k < Math.min(maxSections, candidates.size()); k++) {
            chosen.add(candidates.get(k).getKey());
        }
        if (!chosen.isEmpty()) {
            for (int i = 0; i < n; i++) {
                if (ys[i] != NONE && chosen.contains(SectionKey.pack((originX + (i % size)) >> 4, ys[i] >> 4,
                        (originZ + (i / size)) >> 4))) {
                    meshed[i] = offsets[i];
                }
            }
        }
        chosen.addAll(pendingFlush);
        pendingFlush.clear();
        for (long key : chosen) {
            markSectionDirty(lvl, key);
        }
        lastRemeshCount = chosen.size();
    }

    /** Asks the active chunk renderer (vanilla or Sodium) to rebuild one section. */
    private static void markSectionDirty(ClientLevel lvl, long key) {
        BlockPos p = new BlockPos((SectionKey.x(key) << 4) + 8, (SectionKey.y(key) << 4) + 8, (SectionKey.z(key) << 4) + 8);
        BlockState state = lvl.getBlockState(p);
        lvl.sendBlockUpdated(p, state, state, 0);
    }

    /** Removes all wave offsets and rebuilds the affected sections flat. */
    private void flushAll(ClientLevel lvl) {
        boolean any = current != null;
        current = null;
        for (int i = 0; i < meshed.length; i++) {
            if (meshedY[i] != NONE && meshed[i] != 0f) {
                pendingFlush.add(SectionKey.pack((originX + (i % size)) >> 4, meshedY[i] >> 4, (originZ + (i / size)) >> 4));
                any = true;
            }
            meshed[i] = 0f;
            meshedY[i] = NONE;
        }
        if (any) {
            for (long key : pendingFlush) {
                markSectionDirty(lvl, key);
            }
        }
        pendingFlush.clear();
        initialized = false;
    }

    private void reset() {
        current = null;
        water.clear();
        lava.clear();
        Arrays.fill(meshed, 0f);
        Arrays.fill(meshedY, NONE);
        Arrays.fill(impactY, NONE);
        Arrays.fill(steam, false);
        Arrays.fill(sky, false);
        pendingFlush.clear();
        initialized = false;
        ticks = 0;
    }
}
