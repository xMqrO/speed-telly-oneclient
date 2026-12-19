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
 *
 * The turn itself is applied exactly as planned. No idle wobble is added on
 * top: a hand resting on a mouse does not shake the view, and a camera that
 * drifts while the crosshair is supposed to be still is the least believable
 * part of a synthetic bridge.
 */
final class Legit {
    private static final String FILE_NAME = "speed-telly-legit.txt";

    private static boolean rotations = true;
    private static boolean humanClicks = true;
    private static boolean legitJumps = false;

    private static double yawError, pitchError;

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
                    else if ("jumps".equals(key)) legitJumps = !"auto".equalsIgnoreCase(value);
                }
            }
        } catch (IOException | RuntimeException ex) {
            org.apache.logging.log4j.LogManager.getLogger("SpeedTelly").warn("Could not read legit preferences", ex);
        }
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

    static boolean legitJumps() { return legitJumps; }

    static void setLegitJumps(boolean on) {
        legitJumps = on;
        save();
    }

    /** Drop the sub-count remainder so a new run starts on the lattice. */
    static void reroll() {
        yawError = pitchError = 0;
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
        double dYaw = wrap(yaw - player.rotationYaw);
        double dPitch = Legacy.clamp(pitch, -90D, 90D) - player.rotationPitch;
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
                    + "jumps=" + (legitJumps ? "legit" : "auto") + "\n");
        } catch (IOException ex) {
            org.apache.logging.log4j.LogManager.getLogger("SpeedTelly").warn("Could not save legit preferences", ex);
        }
    }
}
