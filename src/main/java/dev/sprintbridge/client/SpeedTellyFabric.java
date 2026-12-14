package dev.sprintbridge.client;

import net.fabricmc.api.ModInitializer;

/** Fabric entry point. The Forge event handlers are replaced by the mixins. */
public final class SpeedTellyFabric implements ModInitializer {
    private static boolean initialised;
    private static boolean ready;

    @Override
    public void onInitialize() {
        initOnce();
    }

    private static synchronized void initOnce() {
        if (initialised) return;
        initialised = true;
        SprintBridge.init();
    }

    /** Called from the first client tick, after the options table exists. */
    public static void ensureReady() {
        initOnce();
        if (ready) return;
        ready = true;
        KeyBindings.install();
    }
}
