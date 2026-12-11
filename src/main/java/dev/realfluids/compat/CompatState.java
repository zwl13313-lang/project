package dev.realfluids.compat;

/** Plain flags (no Minecraft classes) so the mixin plugin can write them early. */
public final class CompatState {
    /** Whether the Sodium fluid-height hook was accepted at startup. Null = Sodium not checked. */
    public static volatile Boolean sodiumHookAccepted;

    private CompatState() {
    }
}
