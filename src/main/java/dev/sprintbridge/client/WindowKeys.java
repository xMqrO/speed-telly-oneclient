package dev.sprintbridge.client;

import com.sun.jna.platform.win32.User32;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.lwjgl.opengl.Display;
import org.lwjgl.input.Keyboard;

/** Keyboard messages for the Minecraft window. No global desktop input. */
final class WindowKeys {
    private static final Object impl;
    private static final Method hwnd, sendMessage;
    static {
        Object found = null;
        Method hwndMethod = null, messageMethod = null;
        try {
            Field f = Display.class.getDeclaredField("display_impl");
            f.setAccessible(true);
            found = f.get(null);
            if (found != null) {
                hwndMethod = found.getClass().getDeclaredMethod("getHwnd");
                messageMethod = found.getClass().getDeclaredMethod("sendMessage", long.class, long.class, long.class, long.class);
                hwndMethod.setAccessible(true);
                messageMethod.setAccessible(true);
            }
        } catch (Throwable incompatibleWindow) {
            found = null;
            hwndMethod = null;
            messageMethod = null;
        }
        impl = found;
        hwnd = hwndMethod;
        sendMessage = messageMethod;
    }

    private static final int[] virtualKeys = readGameKeyMap();

    // Invert the same table LWJGL uses to interpret WM_KEYDOWN. PC scan codes
    // alone alias Numpad 7 with Home and depend on the active keyboard layout.
    private static int[] readGameKeyMap() {
        int size = 256;
        try { size = Keyboard.KEYBOARD_SIZE; } catch (Throwable ignored) {}
        int[] keys = new int[size];
        try {
            Class<?> table = Class.forName("org.lwjgl.opengl.WindowsKeycodes");
            Method decode = table.getDeclaredMethod("mapVirtualKeyToLWJGLCode", int.class);
            decode.setAccessible(true);
            for (int vk = 1; vk <= 255; vk++) {
                if (vk >= 0x10 && vk <= 0x12) continue; // Use the side-specific modifier codes.
                int code = (Integer) decode.invoke(null, vk);
                if (code > 0 && code < keys.length && keys[code] == 0) keys[code] = vk;
            }
        } catch (Throwable noLwjgl2Window) {
            // Pylon and other LWJGL3 layers do not expose this table.
        }
        return keys;
    }

    static boolean available() {
        return impl != null && hwnd != null && sendMessage != null;
    }

    private static int virtualKey(int code) {
        return code > 0 && code < virtualKeys.length ? virtualKeys[code] : 0;
    }

    /**
     * JNA's native library can fail to initialise on some launchers/JVMs
     * (User32.<clinit> throws NoClassDefFoundError). Every call goes through
     * this guard so a broken JNA only loses async key state, never the game.
     */
    static short asyncKeyState(int virtualKey) {
        try {
            return User32.INSTANCE.GetAsyncKeyState(virtualKey);
        } catch (Throwable unavailable) {
            return 0;
        }
    }

    static boolean hardwareDown(int code) {
        if (!available()) {
            return code > 0 && code < Keyboard.KEYBOARD_SIZE && Keyboard.isCreated() && Keyboard.isKeyDown(code);
        }
        int key = virtualKey(code);
        if (key == 0) return false;
        return asyncKeyState(key) < 0;
    }

    /** Returns false when the active window backend cannot accept synthetic key messages. */
    static boolean send(int code, boolean down) {
        if (!available() || !Display.isCreated()) return false;
        int key = virtualKey(code);
        if (key == 0) return false;
        int vk = key;
        if (key == 0xa0 || key == 0xa1) vk = 0x10;
        if (key == 0xa2 || key == 0xa3) vk = 0x11;
        if (key == 0xa4 || key == 0xa5) vk = 0x12;
        long flags = 1L | ((long)(code & 0x7f) << 16) | (code >= 0x80 ? 1L << 24 : 0) | (down ? 0 : 3L << 30);
        try {
            long window = (Long) hwnd.invoke(impl);
            if (window == 0) return false;
            sendMessage.invoke(null, window, down ? 0x100L : 0x101L, (long) vk, flags);
            Keyboard.poll();
            return true;
        } catch (Throwable unavailable) {
            return false;
        }
    }
    private WindowKeys() {}
}
