package dev.sprintbridge.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;

/**
 * Feeds Polyfrost OneConfig's input events for the mod's synthetic Use
 * clicks. EvergreenHUD's CPS module (and other OneConfig HUDs) count clicks
 * from MouseInputEvent / KeyInputEvent posted by OneConfig's mixins into
 * LWJGL Mouse.next / Keyboard.next. Clicks injected through KeyBinding.onTick
 * or window messages never pass those mixins, so the CPS stayed at zero; this
 * posts the same events directly on OneConfig's EventManager.
 */
final class InputEvents {
    private static boolean lookedUp, available;
    private static Object manager;
    private static Method postMethod, fromLegacyMethod, keyValueMethod;
    private static Constructor<?> mouseCtor, keyCtor;
    private static boolean warned;

    private InputEvents() {}

    private static void lookup() {
        if (lookedUp) return;
        lookedUp = true;
        try {
            Class<?> eventManager = Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager");
            Field instance = eventManager.getField("INSTANCE");
            manager = instance.get(null);
            for (Method m : eventManager.getMethods()) {
                if (m.getName().equals("post") && m.getParameterTypes().length == 1) {
                    postMethod = m;
                    break;
                }
            }
            Class<?> mouseEvent = Class.forName("org.polyfrost.oneconfig.api.event.v1.events.MouseInputEvent");
            mouseCtor = mouseEvent.getConstructor(int.class, int.class);
            Class<?> keyEvent = Class.forName("org.polyfrost.oneconfig.api.event.v1.events.KeyInputEvent");
            keyCtor = keyEvent.getConstructor(int.class, char.class, int.class);
            try {
                Class<?> keyCodes = Class.forName("org.polyfrost.oneconfig.internal.legacy.KeyCodes");
                fromLegacyMethod = keyCodes.getMethod("fromLegacy", int.class);
                Class<?> key = Class.forName("org.polyfrost.oneconfig.internal.legacy.InputConstants$Key");
                keyValueMethod = key.getMethod("getValue");
            } catch (Throwable ignored) {
                // Keyboard-bound use keys only; mouse bindings still work.
            }
            available = manager != null && postMethod != null && mouseCtor != null;
        } catch (Throwable missing) {
            available = false;
        }
    }

    /** Same legacy-button mapping OneConfig's KeyCodes.mouseFromLegacy uses. */
    private static int oneConfigMouseButton(int legacyButton) {
        if (legacyButton == 0) return 1;
        if (legacyButton == 1) return 3;
        if (legacyButton == 2) return 2;
        if (legacyButton >= 3) return legacyButton + 1;
        return 0;
    }

    static void postUse(Minecraft mc, boolean pressed) {
        if (mc == null || mc.gameSettings == null) return;
        lookup();
        if (!available) return;
        try {
            int code = mc.gameSettings.keyBindUseItem.getKeyCode();
            if (code < 0) {
                int button = oneConfigMouseButton(code + 100);
                if (button <= 0) return;
                postMethod.invoke(manager, mouseCtor.newInstance(button, pressed ? 1 : 0));
            } else if (code > 0 && keyCtor != null && fromLegacyMethod != null && keyValueMethod != null) {
                Object key = fromLegacyMethod.invoke(null, code);
                int value = (Integer) keyValueMethod.invoke(key);
                if (value > 0) postMethod.invoke(manager, keyCtor.newInstance(value, (char) 0, pressed ? 1 : 0));
            }
        } catch (Throwable failed) {
            if (!warned) {
                warned = true;
                org.apache.logging.log4j.LogManager.getLogger("SpeedTelly")
                        .warn("Could not post OneConfig input event", failed);
            }
        }
    }
}
