package dev.realfluids.sim;

/**
 * Physical constants for one fluid's surface simulation.
 * Units: blocks (1 block = 1 m) and seconds.
 */
public final class FluidParams {
    /** Water: fast, lightly damped ripples that drift with the current. */
    public static final FluidParams WATER = new FluidParams(4.0f, 0.9f, 0.02f, 1.2f, 0.11f, 0.035f, 1.6f, 1.0f);
    /** Lava: slow, heavy, strongly damped surface with high viscosity. */
    public static final FluidParams LAVA = new FluidParams(1.1f, 2.4f, 0.35f, 0.8f, 0.06f, 0.02f, 0.45f, 0.45f);

    /** Surface wave propagation speed (blocks per second). */
    public final float waveSpeed;
    /** Linear velocity damping per second (energy loss). */
    public final float damping;
    /** Kinematic viscosity: diffuses surface velocity between neighbours. */
    public final float viscosity;
    /** Spring constant pulling the surface back to rest height. */
    public final float restoring;
    /** Largest displacement the renderer will show (blocks). */
    public final float maxAmplitude;
    /** Amplitude of the procedural ambient swell (blocks). */
    public final float ambientAmplitude;
    /** How strongly ripples are carried along by the fluid's flow. */
    public final float flowCarry;
    /** How much a moving entity disturbs this fluid. */
    public final float impulseScale;

    public FluidParams(float waveSpeed, float damping, float viscosity, float restoring,
                       float maxAmplitude, float ambientAmplitude, float flowCarry, float impulseScale) {
        this.waveSpeed = waveSpeed;
        this.damping = damping;
        this.viscosity = viscosity;
        this.restoring = restoring;
        this.maxAmplitude = maxAmplitude;
        this.ambientAmplitude = ambientAmplitude;
        this.flowCarry = flowCarry;
        this.impulseScale = impulseScale;
    }
}
