# Advanced Realistic Fluid Physics (RealFluids)

A Fabric mod for **Minecraft Java 1.21.11** that turns the surface of water and lava into a
simulated fluid: ripples and wakes from anything that moves, splashes when something falls in,
waterfalls that churn their pools, currents that carry ripples downstream, slow heavy lava with a
cooling crust, embers and steam. It works with vanilla rendering and with Sodium + Iris shader packs.

## Requirements

- Minecraft Java 1.21.11
- Fabric Loader 0.18.1 or newer
- Fabric API 0.139.5+1.21.11 or newer
- Optional: Sodium and Iris (for shader packs), Mod Menu (for a config button)
- Java 21 (bundled with the official launcher)

## Installing

1. Install Fabric Loader for 1.21.11 with the Fabric installer.
2. Put `realfluids-1.0.0.jar` and Fabric API in `.minecraft/mods`.
3. Add Sodium and Iris too if you use shader packs.
4. Launch the Fabric 1.21.11 profile.

For the flow-speed and lava-viscosity settings to affect a multiplayer world, the mod must also be on
the server. Everything visual is client-side and works on any server.

## Opening the settings

Type `/realfluids` in chat, or use the config button in Mod Menu. Settings are saved to
`config/realfluids.json`.

| Setting | What it does |
|---|---|
| Preset | Performance, Balanced, Quality. Touching a visual setting switches to Custom. |
| Advanced Simulation | Ripples drift with currents, rain disturbs open water, waterfalls churn their pools. |
| Water Physics / Lava Physics | Off, Low, Medium, High: how often waves update and how many chunk sections may rebuild per update. |
| Wave Intensity | Scales wave height and every disturbance. |
| Simulation Distance | Radius (6–24 blocks) that is simulated around you. |
| Fluid Flow Speed | How fast water and lava spread in the world (server-side). |
| Lava Viscosity | Extra slowness for lava spreading. 1.00x is vanilla. |
| Particle Density | Splashes, waterfall mist, embers, steam. |
| Shader Integration | With an Iris pack active, scales our waves down so they don't double up with the pack's own wave animation. |
| Lava Cooling Colours | Darkens thin spreading lava and lava touching water into a crust. |

The line under the title shows whether a shader pack is active, which mesh hook is drawing waves
(`Sodium` or `vanilla`), and how many water and lava cells are being simulated.

## How it works

**Surface simulation (client).** Around the player, every water and lava surface column is a cell
in a 2D height field. Each fluid has its own grid and constants (wave speed, damping, viscosity,
restoring force). The grid solves a damped wave equation with sub-stepping for stability; shores
and steps reflect waves, the window edge absorbs them, and flowing fluid advects ripples
downstream. Entities moving through the surface push it down in proportion to their speed and
size; falling into it adds a splash impulse. Sky-exposed water also gets a procedural wind swell
that grows with rain and thunder.

**Getting waves into the world.** The simulated height is added to each fluid block's surface
height inside the chunk mesher, in both vanilla's `LiquidBlockRenderer` and Sodium's fluid
renderer. Corners are averaged from neighbouring blocks, so the surface is smooth. Only chunk
sections whose surface actually moved are rebuilt, a few at a time, largest change first.
Because the waves are real geometry in the terrain mesh, Iris shader packs light, shadow, reflect,
refract and fog them exactly like normal water. Nothing replaces the pack's rendering.

**Lava.** Lava has its own grid: slower, much more damped and viscous, with a slow churning surface.
A wrapped Fabric `FluidRenderHandler` tints lava by an estimated temperature: sources and falls stay
bright, thin spreading edges and lava touching water darken. Embers rise off lava surfaces and steam
forms where lava meets water.

**Flow speed.** Server-side mixins scale water's and lava's spread tick delay.

## Building

The project uses Mojang mappings and Loom 1.14. No Gradle wrapper JAR is included.

**On GitHub (no local setup):** create a repository, upload the contents of this folder (keep the
folder structure, including `.github`), and open the **Actions** tab. The *Build JAR* workflow
runs the tests and builds the mod; download the `realfluids-jar` artifact from the run.

**Locally:** install JDK 21 and Gradle 9.2 or newer, then run `gradle build` in this folder
(or `gradle wrapper` once to create `./gradlew`). The JAR appears in `build/libs/`.

`gradle test` runs the physics tests in `src/test` (stability, damping, symmetry, lava vs water
speed, walls at height steps, flow advection, window recentring).

## Limitations (read this)

- **Waves update in steps, not every frame.** Waves are baked into chunk meshes, which rebuild at
  roughly 3–10 updates per second depending on quality. Smooth per-frame animation would need a
  vertex shader; with an Iris pack, the pack's own wave animation provides that motion on top.
- **Wave height is limited** to about ±0.16 blocks so shorelines and the vanilla corner-weighting
  stay continuous.
- **Reflections, refraction, Fresnel, depth colour and underwater fog are not drawn by this mod.**
  With a shader pack, the pack does them on our geometry. Without one they would require replacing
  the terrain shader, which Sodium doesn't allow, so there is no fallback version of those effects.
- **No heat-shimmer distortion.** That needs a post-processing pass; shader packs can provide it.
- **Block-level flow is still Minecraft's.** The mod changes spread speed and lava viscosity, not
  how much fluid a block holds; fluids are not volume-conserving.
- **Sodium hook is version-checked.** If a Sodium update changes its fluid renderer, the mod logs a
  warning and waves are skipped under Sodium instead of crashing. Everything else keeps working.
- **Cost.** Each wave update rebuilds a few chunk sections. On weak CPUs/iGPUs use the Performance
  preset or a lower Simulation Distance.
- Waves are client-side, so other players see their own simulation.

## License

MIT
