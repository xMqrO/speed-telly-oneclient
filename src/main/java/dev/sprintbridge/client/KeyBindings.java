package dev.sprintbridge.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

/** Appends the mod's bindings after the vanilla options screen has loaded. */
final class KeyBindings {
    private static final List<KeyBinding> PENDING = new ArrayList<KeyBinding>();
    private static boolean installed;

    static void add(KeyBinding binding) {
        PENDING.add(binding);
    }

    static void install() {
        if (PENDING.isEmpty()) return;
        GameSettings settings = Minecraft.getMinecraft().gameSettings;
        if (settings == null) return;
        KeyBinding[] existing = settings.keyBindings;
        KeyBinding[] merged = Arrays.copyOf(existing, existing.length + PENDING.size());
        for (int i = 0; i < PENDING.size(); i++) merged[existing.length + i] = PENDING.get(i);
        settings.keyBindings = merged;
        PENDING.clear();
        installed = true;
    }

    static boolean installed() {
        return installed;
    }

    private KeyBindings() {}
}
