package dev.sprintbridge.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;

/**
 * Click sounds for the mod's synthetic right clicks (block placements, the
 * drag-click cadence, clutch and HH contacts). The audio pools are bundled
 * from CreamyKeys under assets/sprintbridge/sounds and played through the
 * vanilla sound handler: one sound for every click, no throttling, so a
 * 36-39 CPS drag chain still gets a sound per contact.
 */
final class ClickSound {
    private static final Path PREFERENCE = new java.io.File(Minecraft.getMinecraft().mcDataDir, "config")
            .toPath().resolve("speed-telly-click-sounds.txt");
    private static final String[] POOL = buildPool();
    private static boolean enabled = true;

    private ClickSound() {}

    private static String[] buildPool() {
        String[] names = new String[9 + 40];
        names[0] = "click/corsair_lmb_down";
        names[1] = "click/corsair_mmb_down";
        names[2] = "click/hit";
        names[3] = "click/hit1";
        names[4] = "click/hit2";
        names[5] = "click/hit3";
        names[6] = "click/hit4_f";
        names[7] = "click/laser";
        names[8] = "click/ponk";
        for (int i = 0; i < 40; i++) names[9 + i] = "keys/key_" + (i < 9 ? "0" : "") + (i + 1);
        return names;
    }

    static void init() {
        try {
            if (Files.exists(PREFERENCE)) enabled = !"off".equalsIgnoreCase(Legacy.readString(PREFERENCE).trim());
        } catch (IOException | RuntimeException ex) {
            LogManager.getLogger("SpeedTelly").warn("Could not read click sound preference", ex);
        }
    }

    static boolean enabled() { return enabled; }

    static void setEnabled(boolean on) {
        enabled = on;
        try {
            Files.createDirectories(PREFERENCE.getParent());
            Files.write(PREFERENCE, (on ? "on" : "off").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            LogManager.getLogger("SpeedTelly").warn("Could not save click sound preference", ex);
        }
    }

    /** One sound per click. Drag-click chains call this for every contact. */
    static void play(Minecraft mc) {
        if (!enabled || mc == null) return;
        SoundHandler sounds = mc.getSoundHandler();
        if (sounds == null) return;
        String name = POOL[ThreadLocalRandom.current().nextInt(POOL.length)];
        float pitch = .94f + ThreadLocalRandom.current().nextFloat() * .12f;
        sounds.playSound(new OneShot(new ResourceLocation("sprintbridge", name), 1f, pitch));
    }

    /** A non-positioned one-shot so rapid clicks all play at full volume wherever the player is. */
    private static final class OneShot implements ISound {
        private final ResourceLocation location;
        private final float volume, pitch;

        OneShot(ResourceLocation location, float volume, float pitch) {
            this.location = location;
            this.volume = volume;
            this.pitch = pitch;
        }

        public ResourceLocation getSoundLocation() { return location; }
        public boolean canRepeat() { return false; }
        public int getRepeatDelay() { return 0; }
        public float getVolume() { return volume; }
        public float getPitch() { return pitch; }
        public float getXPosF() { return 0; }
        public float getYPosF() { return 0; }
        public float getZPosF() { return 0; }
        public ISound.AttenuationType getAttenuationType() { return ISound.AttenuationType.NONE; }
    }
}
