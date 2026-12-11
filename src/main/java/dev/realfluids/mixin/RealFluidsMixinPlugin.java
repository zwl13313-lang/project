package dev.realfluids.mixin;

import dev.realfluids.compat.CompatState;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

/** Applies the Sodium hook only when Sodium's fluid renderer has the exact method we expect. */
public final class RealFluidsMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("realfluids");
    private static final String SODIUM_FLUID_RENDERER =
            "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".SodiumFluidRendererMixin")) {
            if (!FabricLoader.getInstance().isModLoaded("sodium")) {
                return false;
            }
            boolean ok = sodiumMethodMatches();
            CompatState.sodiumHookAccepted = ok;
            if (ok) {
                LOG.info("Sodium fluid renderer found; wave geometry enabled under Sodium/Iris");
            } else {
                LOG.warn("Sodium is installed but its fluid renderer changed; waves will not show under Sodium. "
                        + "Lava colours, particles and flow settings still work.");
            }
            return ok;
        }
        return true;
    }

    private static boolean sodiumMethodMatches() {
        String resource = SODIUM_FLUID_RENDERER.replace('.', '/') + ".class";
        try (InputStream in = RealFluidsMixinPlugin.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                return false;
            }
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
            for (MethodNode m : node.methods) {
                if (!"fluidHeight".equals(m.name) || Type.getReturnType(m.desc).getSort() != Type.FLOAT) {
                    continue;
                }
                Type[] args = Type.getArgumentTypes(m.desc);
                if (args.length == 4
                        && is(args[0], "class_1920", "BlockAndTintGetter")
                        && is(args[1], "class_3611", "Fluid")
                        && is(args[2], "class_2338", "BlockPos")
                        && is(args[3], "class_2350", "Direction")) {
                    return true;
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not inspect Sodium's fluid renderer", e);
        }
        return false;
    }

    private static boolean is(Type t, String intermediary, String named) {
        if (t.getSort() != Type.OBJECT) {
            return false;
        }
        String n = t.getInternalName();
        return n.endsWith("/" + intermediary) || n.endsWith("/" + named);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
