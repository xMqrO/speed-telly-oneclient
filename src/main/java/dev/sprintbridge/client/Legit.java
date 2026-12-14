package dev.sprintbridge.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Shapes synthetic camera input the way a real mouse at this player's own
 * sensitivity would produce it.
 *
 * Vanilla turns raw mouse counts into degrees through two stages:
 *
 *   f = sensitivity * 0.6 + 0.2;  scale = f * f * f * 8
 *   Entity.setAngles adds input * 0.15 degrees per unit
 *
 * so one physical count always lands on a whole multiple of
 * 0.15 * scale degrees. Rotations written as raw degrees sit off that
 * lattice and a server-side rotation/GCD check can tell they did not come
 * from a mouse. Every turn here is rounded to whole counts, with the
 * rounding remainder carried forward so the planned path is still followed
 * exactly over a run.
 */
final class Legit {
    private static final String FILE_NAME = "speed-telly-legit.txt";

    private static boolean rotations = true;
    private static boolean humanClicks = true;
    private static double tremorDegrees = 0.35D;

    private static double yawError, pitchError;
    private static double phaseA, phaseB, phaseC;
    private static long epoch = System.nanoTime();

    private Legit() {}

    static void init() {
        yawError = pitchError = 0;
        try {
            Path file = file();
            if (Files.exists(file)) {
                for (String line : Legacy.readString(file).split("\\R")) {
                    int eq = line.indexOf('=');
                    if (eq < 0) continue;
                    String key = line.substring(0, eq).trim();
                    String value = line.substring(eq + 1).trim();
                    if ("rotations".equals(key)) rotations = !"off".equalsIgnoreCase(value);
                    else if ("clicks".equals(key)) humanClicks = !"fast".equalsIgnoreCase(value);
                    else if ("tremor".equals(key)) tremorDegrees = Legacy.clamp(number(value, 0.35D), 0D, 1.5D);
                }
            }
        } catch (IOException | RuntimeException ex) {
            org.apache.logging.log4j.LogManager.getLogger("SpeedTelly").warn("Could not read legit preferences", ex);
        }
        reroll();
    }

    static boolean rotations() { return rotations; }

    static void setRotations(boolean on) {
        rotations = on;
        yawError = pitchError = 0;
        save();
    }

    static boolean humanClicks() { return humanClicks; }

    static void setHumanClicks(boolean on) {
        humanClicks = on;
        save();
    }

    static double tremor() { return tremorDegrees; }

    static void setTremor(double degrees) {
        tremorDegrees = Legacy.clamp(degrees, 0D, 1.5D);
        save();
    }

    static void cycleTremor() {
        double[] steps = {0D, 0.25D, 0.6D, 1.0D};
        int at = 0;
        for (int i = 0; i < steps.length; i++) {
            if (Math.abs(steps[i] - tremorDegrees) < 0.001D) { at = i; break; }
        }
        setTremor(steps[(at + 1) % steps.length]);
    }

    static void reroll() {
        yawError = pitchError = 0;
        epoch = System.nanoTime();
        phaseA = dev.sprintbridge.core.AimRandom.current().nextDouble(0D, Math.PI * 2D);
        phaseB = dev.sprintbridge.core.AimRandom.current().nextDouble(0D, Math.PI * 2D);
        phaseC = dev.sprintbridge.core.AimRandom.current().nextDouble(0D, Math.PI * 2D);
    }

    static String tremorLabel() {
        if (tremorDegrees == 0D) return "OFF";
        return String.format(Locale.ROOT, "%.2f", tremorDegrees) + " deg";
    }

    static String sensitivityLine() {
        Minecraft mc = Minecraft.getMinecraft();
        float sensitivity = mc.gameSettings == null ? 0.5F : mc.gameSettings.mouseSensitivity;
        return "Sensitivity " + Math.round(sensitivity * 100F) + "% - 1 mouse count = "
                + String.format(Locale.ROOT, "%.3f", degreesPerCount(sensitivity)) + " deg";
    }

    static double degreesPerCount() {
        Minecraft mc = Minecraft.getMinecraft();
        return degreesPerCount(mc.gameSettings == null ? 0.5F : mc.gameSettings.mouseSensitivity);
    }

    private static double degreesPerCount(float sensitivity) {
        double f = sensitivity * 0.6D + 0.2D;
        return 0.15D * f * f * f * 8D;
    }

    static void applyLook(EntityPlayerSP player, float yaw, float pitch) {
        double seconds = (System.nanoTime() - epoch) * 1.0e-9D;
        double dYaw = wrap(yaw - player.rotationYaw) + tremor(seconds, 1D);
        double dPitch = Legacy.clamp(pitch, -90D, 90D) - player.rotationPitch + tremor(seconds, 0.7D);
        if (!rotations) {
            player.setAngles((float)(dYaw / 0.15D), (float)(-dPitch / 0.15D));
            yawError = pitchError = 0;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        float sensitivity = mc.gameSettings == null ? 0.5F : mc.gameSettings.mouseSensitivity;
        // Same float arithmetic vanilla uses, so an integer count produces the
        // exact rotation a physical mouse click would at this sensitivity.
        float f = sensitivity * 0.6F + 0.2F;
        float scale = f * f * f * 8.0F;
        double perCount = 0.15D * scale;
        // One call is one frame or one tick sample. A single step bigger than
        // this is a teleport, not a flick; the remainder is picked up next call.
        dYaw = Legacy.clamp(dYaw, -90D, 90D);
        dPitch = Legacy.clamp(dPitch, -45D, 45D);

        double yawWant = dYaw + yawError;
        double pitchWant = dPitch + pitchError;
        int yawCounts = (int)Math.round(yawWant / perCount);
        int pitchCounts = (int)Math.round(pitchWant / perCount);
        yawError = yawWant - yawCounts * perCount;
        pitchError = pitchWant - pitchCounts * perCount;

        player.setAngles(yawCounts * scale, -pitchCounts * scale);
    }

    private static double wrap(double degrees) {
        double wrapped = degrees % 360D;
        if (wrapped >= 180D) wrapped -= 360D;
        if (wrapped < -180D) wrapped += 360D;
        return wrapped;
    }

    /** Three incommensurate hand-tremor tones; shared by every call so the camera wobbles instead of twitching. */
    private static double tremor(double seconds, double scale) {
        if (tremorDegrees == 0D) return 0D;
        double n = Math.sin(seconds * 33.0D + phaseA) * 0.55D
                + Math.sin(seconds * 51.7D + phaseB) * 0.30D
                + Math.sin(seconds * 79.3D + phaseC) * 0.15D;
        return n * tremorDegrees * scale;
    }

    static long clickHoldNanos() {
        if (!humanClicks) return 12000000L;
        // Real button presses bottom out around 25 ms; 28-70 ms keeps the old
        // 12 ms machine pulse out of the input record.
        return 28000000L + (long)(dev.sprintbridge.core.AimRandom.current().nextDouble() * 42000000D);
    }

    private static Path file() {
        return new File(Minecraft.getMinecraft().mcDataDir, "config").toPath().resolve(FILE_NAME);
    }

    private static void save() {
        try {
            Legacy.writeString(file(), "rotations=" + (rotations ? "on" : "off") + "\n"
                    + "clicks=" + (humanClicks ? "human" : "fast") + "\n"
                    + "tremor=" + plain(tremorDegrees) + "\n");
        } catch (IOException ex) {
            org.apache.logging.log4j.LogManager.getLogger("SpeedTelly").warn("Could not save legit preferences", ex);
        }
    }

    private static String plain(double value) {
        return value == Math.rint(value) ? Long.toString((long)value) : Double.toString(value);
    }

    private static double number(String value, double fallback) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
