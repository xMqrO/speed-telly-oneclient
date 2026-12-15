package dev.sprintbridge.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.client.audio.SoundRegistry;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;

/**
 * Click sounds for the mod's synthetic right clicks (block placements, the
 * drag-click cadence, clutch and HH contacts). The audio pools are bundled
 * from CreamyKeys under assets/sprintbridge/sounds and played through the
 * vanilla sound handler: one sound for every click, no throttling, so a
 * 36-39 CPS drag chain still gets a sound per contact.
 */
public final class ClickSound {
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

    /**
     * Registers the "click" sound event in the vanilla sound registry. 1.8.9's
     * SoundHandler only reads sounds.json from the domains its resource manager
     * reports, and mod assets are not in that list, so the event is built here
     * after every resource reload (called from the SoundHandler mixin).
     */
    public static void register(SoundRegistry registry) {
        if (registry == null) return;
        try {
            ResourceLocation event = new ResourceLocation("sprintbridge", "click");
            if (registry.getObject(event) != null) return;
            SoundEventAccessorComposite composite = new SoundEventAccessorComposite(event, 1.0D, 1.0D, SoundCategory.PLAYERS);
            java.lang.reflect.Constructor<SoundEventAccessor> ctor =
                    SoundEventAccessor.class.getDeclaredConstructor(SoundPoolEntry.class, int.class);
            ctor.setAccessible(true);
            for (String name : POOL) {
                ResourceLocation file = new ResourceLocation("sprintbridge", "sounds/" + name + ".ogg");
                SoundPoolEntry entry = new SoundPoolEntry(file, 1.0D, 1.0D, false);
                composite.addSoundToEventPool(ctor.newInstance(entry, 1));
            }
            registry.registerSound(composite);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            LogManager.getLogger("SpeedTelly").warn("Could not register click sounds", ex);
        }
    }

    /** One sound per click. Drag-click chains call this for every contact. */
    static void play(Minecraft mc) {
        if (!enabled || mc == null) return;
        SoundHandler sounds = mc.getSoundHandler();
        if (sounds == null) return;
        // The ISound location is the sound event; the registered composite
        // picks a random sample from the pool.
        float pitch = .94f + ThreadLocalRandom.current().nextFloat() * .12f;
        sounds.playSound(new OneShot(new ResourceLocation("sprintbridge", "click"), 1f, pitch));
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
