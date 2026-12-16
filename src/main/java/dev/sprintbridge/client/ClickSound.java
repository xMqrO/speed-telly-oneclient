package dev.sprintbridge.client;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
 * drag-click cadence, clutch and HH contacts). The bundled CreamyKeys pool
 * plays through the vanilla sound handler; packs dropped as folders of .ogg
 * files under config/speed-telly-sounds (or the old creamykeys_keyboards
 * folder) play straight through the client's SoundSystem so any file works.
 */
public final class ClickSound {
    private static final Path CONFIG_DIR = new File(Minecraft.getMinecraft().mcDataDir, "config").toPath();
    private static final Path PREFERENCE = CONFIG_DIR.resolve("speed-telly-click-sounds.txt");
    private static final Path PACK_PREFERENCE = CONFIG_DIR.resolve("speed-telly-sound-pack.txt");
    private static final Path[] PACK_ROOTS = {
            CONFIG_DIR.resolve("speed-telly-sounds"),
            CONFIG_DIR.resolve("creamykeys_keyboards")
    };
    private static final String BUNDLED = "bundled";
    private static final String[] POOL = buildPool();
    private static final List<Pack> packs = new ArrayList<>();
    private static String selectedKey = BUNDLED;
    private static boolean enabled = true;

    private ClickSound() {}

    private static final class Pack {
        final String key, label;
        final File[] files;
        Pack(String key, String label, File[] files) { this.key = key; this.label = label; this.files = files; }
        int count() { return files == null ? POOL.length : files.length; }
    }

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

    // ---------- preferences & packs ----------

    static void init() {
        try {
            if (Files.exists(PREFERENCE)) enabled = !"off".equalsIgnoreCase(Legacy.readString(PREFERENCE).trim());
        } catch (IOException | RuntimeException ex) {
            LogManager.getLogger("SpeedTelly").warn("Could not read click sound preference", ex);
        }
        try {
            if (Files.exists(PACK_PREFERENCE)) selectedKey = Legacy.readString(PACK_PREFERENCE).trim();
        } catch (IOException | RuntimeException ex) {
            selectedKey = BUNDLED;
        }
        scanPacks();
    }

    static void reloadPacks() {
        scanPacks();
        savePack();
    }

    private static void scanPacks() {
        packs.clear();
        packs.add(new Pack(BUNDLED, "CreamyKeys (bundled)", null));
        List<String> labels = new ArrayList<>();
        labels.add("CreamyKeys (bundled)");
        for (Path root : PACK_ROOTS) {
            File dir = root.toFile();
            if (!dir.isDirectory()) continue;
            File[] subs = dir.listFiles();
            if (subs == null) continue;
            Arrays.sort(subs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File sub : subs) {
                if (!sub.isDirectory()) continue;
                List<File> oggs = new ArrayList<>();
                collectOggs(sub, oggs);
                if (oggs.isEmpty()) continue;
                String base = sub.getName();
                String label = base;
                for (int n = 2; labels.contains(label); n++) label = base + " (" + n + ")";
                labels.add(label);
                packs.add(new Pack(root.getFileName() + "/" + sub.getName(), label,
                        oggs.toArray(new File[0])));
            }
        }
        boolean found = false;
        for (Pack p : packs) if (p.key.equals(selectedKey)) { found = true; break; }
        if (!found) selectedKey = BUNDLED;
    }

    private static void collectOggs(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File f : files) {
            if (f.isDirectory()) collectOggs(f, out);
            else if (f.getName().toLowerCase().endsWith(".ogg")) out.add(f);
        }
    }

    private static Pack currentPack() {
        for (Pack p : packs) if (p.key.equals(selectedKey)) return p;
        return packs.isEmpty() ? null : packs.get(0);
    }

    static void cyclePack(int direction) {
        if (packs.isEmpty()) scanPacks();
        if (packs.isEmpty()) return;
        int index = 0;
        for (int i = 0; i < packs.size(); i++) if (packs.get(i).key.equals(selectedKey)) { index = i; break; }
        index = Math.floorMod(index + direction, packs.size());
        selectedKey = packs.get(index).key;
        savePack();
    }

    private static void savePack() {
        try {
            Files.createDirectories(PACK_PREFERENCE.getParent());
            Files.write(PACK_PREFERENCE, selectedKey.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            LogManager.getLogger("SpeedTelly").warn("Could not save sound pack preference", ex);
        }
    }

    static int packIndex() {
        for (int i = 0; i < packs.size(); i++) if (packs.get(i).key.equals(selectedKey)) return i;
        return 0;
    }

    static int packCount() { return packs.size(); }

    static String packName() {
        Pack p = currentPack();
        return p == null ? "CreamyKeys (bundled)" : p.label;
    }

    static int packSoundCount() {
        Pack p = currentPack();
        return p == null ? POOL.length : p.count();
    }

    static boolean isCustomPack() {
        Pack p = currentPack();
        return p != null && p.files != null && p.files.length > 0;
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

    // ---------- bundled registration ----------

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

    // ---------- playback ----------

    /** One sound per click. Drag-click chains call this for every contact. */
    static void play(Minecraft mc) {
        if (!enabled) return;
        playOnce(mc, false);
    }

    /** Test button in the Sounds tab: plays even when click sounds are off. */
    static void test(Minecraft mc) {
        playOnce(mc, true);
    }

    private static void playOnce(Minecraft mc, boolean force) {
        if (mc == null) return;
        float pitch = .94f + ThreadLocalRandom.current().nextFloat() * .12f;
        Pack pack = currentPack();
        if (pack != null && pack.files != null && pack.files.length > 0) {
            File file = pack.files[ThreadLocalRandom.current().nextInt(pack.files.length)];
            if (playRaw(mc, file, pitch)) return;
        }
        playBundled(mc, pitch);
    }

    private static void playBundled(Minecraft mc, float pitch) {
        SoundHandler sounds = mc.getSoundHandler();
        if (sounds == null) return;
        // The ISound location is the sound event; the registered composite
        // picks a random sample from the pool.
        sounds.playSound(new OneShot(new ResourceLocation("sprintbridge", "click"), 1f, pitch));
    }

    // ---------- direct SoundSystem playback for config-folder packs ----------

    private static final int SLOTS = 24;
    private static int slotCounter;
    private static Field sndManagerField, sndSystemField;
    private static Method newSourceMethod, playMethod, setPitchMethod, setVolumeMethod, playingMethod;
    private static boolean reflectionReady, reflectionTried, rawWarned;

    private static boolean ensureReflection() {
        if (reflectionReady) return true;
        if (reflectionTried) return false;
        reflectionTried = true;
        try {
            // Runtime class/field names are remapped, so pick the SoundManager
            // field by its compiled type instead of a name string.
            Class<?> managerClass = net.minecraft.client.audio.SoundManager.class;
            for (Field f : SoundHandler.class.getDeclaredFields()) {
                if (f.getType() == managerClass) {
                    f.setAccessible(true);
                    sndManagerField = f;
                    break;
                }
            }
            if (sndManagerField == null) throw new NoSuchFieldException("SoundManager");
            Class<?> systemClass = Class.forName("paulscode.sound.SoundSystem");
            newSourceMethod = systemClass.getMethod("newSource", boolean.class, String.class, URL.class, String.class,
                    boolean.class, float.class, float.class, float.class, int.class, float.class);
            playMethod = systemClass.getMethod("play", String.class);
            setPitchMethod = systemClass.getMethod("setPitch", String.class, float.class);
            setVolumeMethod = systemClass.getMethod("setVolume", String.class, float.class);
            playingMethod = systemClass.getMethod("playing", String.class);
            reflectionReady = true;
            return true;
        } catch (Throwable ex) {
            LogManager.getLogger("SpeedTelly").warn("SoundSystem not reachable; custom sound packs disabled", ex);
            return false;
        }
    }

    private static boolean isSoundSystem(Object value) {
        Class<?> type = value.getClass();
        while (type != null) {
            if (type.getName().equals("paulscode.sound.SoundSystem")) return true;
            type = type.getSuperclass();
        }
        return false;
    }

    private static Object soundSystem(SoundHandler handler) throws IllegalAccessException {
        Object manager = sndManagerField.get(handler);
        if (manager == null) return null;
        if (sndSystemField == null) {
            for (Field f : net.minecraft.client.audio.SoundManager.class.getDeclaredFields()) {
                f.setAccessible(true);
                Object value = f.get(manager);
                if (value != null && isSoundSystem(value)) {
                    sndSystemField = f;
                    break;
                }
            }
        }
        return sndSystemField == null ? null : sndSystemField.get(manager);
    }

    private static boolean playRaw(Minecraft mc, File file, float pitch) {
        if (!ensureReflection()) return false;
        try {
            SoundHandler handler = mc.getSoundHandler();
            if (handler == null) return false;
            Object system = soundSystem(handler);
            if (system == null) return false;
            float volume = mc.gameSettings.getSoundLevel(SoundCategory.PLAYERS);
            if (volume <= 0.001f) return true;
            URL url = file.toURI().toURL();
            String name = null;
            for (int i = 0; i < SLOTS; i++) {
                int idx = (slotCounter + i) % SLOTS;
                String candidate = "sprintbridge_click_" + idx;
                if (!(Boolean) playingMethod.invoke(system, candidate)) {
                    name = candidate;
                    slotCounter = (idx + 1) % SLOTS;
                    break;
                }
            }
            if (name == null) {
                name = "sprintbridge_click_" + slotCounter;
                slotCounter = (slotCounter + 1) % SLOTS;
            }
            newSourceMethod.invoke(system, false, name, url, "ogg", false, 0f, 0f, 0f, 0, 0f);
            setPitchMethod.invoke(system, name, pitch);
            setVolumeMethod.invoke(system, name, volume);
            playMethod.invoke(system, name);
            return true;
        } catch (Throwable ex) {
            if (!rawWarned) {
                rawWarned = true;
                LogManager.getLogger("SpeedTelly").warn("Could not play custom click sound {}", file, ex);
            }
            return false;
        }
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
