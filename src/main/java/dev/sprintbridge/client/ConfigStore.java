package dev.sprintbridge.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;

/** One JSON file per named config inside the instance's config/speed-telly folder. */
final class ConfigStore {
    static final String FOLDER = "config/speed-telly";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final Path folder;

    ConfigStore() {
        this(new File(Minecraft.getMinecraft().mcDataDir, FOLDER).toPath());
    }

    private ConfigStore(Path folder) {
        this.folder = folder;
    }

    Path folder() { return folder; }

    List<String> names() throws IOException {
        List<String> names = new ArrayList<String>();
        if (!Files.isDirectory(folder)) return names;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, "*.json")) {
            for (Path file : stream) {
                Entry entry = read(file);
                if (entry != null && validName(entry.name) && entry.settings != null) names.add(entry.name);
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    SprintBridge.Settings load(String name) throws IOException {
        Entry entry = read(file(name));
        if (entry == null || entry.settings == null) throw new IOException("Could not read config \"" + name + "\"");
        SprintBridge.Settings raw = entry.settings;
        SprintBridge.Settings checked = new SprintBridge.Settings(raw.turnRight(), raw.changeBlocks(),
                raw.turnWhilePlacing(), raw.centered(), raw.offsetData(), raw.legitRotations(),
                raw.legitTremor(), raw.legitClickHold());
        if (checked.offsetData() != null) {
            try { OffsetProfile.decode(checked.offsetData()); }
            catch (IOException ex) { throw new IOException("Config \"" + name + "\" has invalid offsets", ex); }
        }
        return checked;
    }

    void save(String name, SprintBridge.Settings settings) throws IOException {
        if (!validName(name)) throw new IllegalArgumentException("Use 1-32 letters, numbers, spaces, - _ ( ) +");
        Files.createDirectories(folder);
        Entry entry = new Entry();
        entry.name = name;
        entry.savedAt = STAMP.format(LocalDateTime.now());
        entry.settings = settings;
        Path target = file(name);
        Path temp = Files.createTempFile(folder, "speed-telly-", ".tmp");
        try {
            Legacy.writeString(temp, GSON.toJson(entry), StandardCharsets.UTF_8);
            move(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    void delete(String name) throws IOException {
        if (!Files.deleteIfExists(file(name))) throw new IOException("Config \"" + name + "\" was not found");
    }

    static boolean validName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 32 || !trimmed.equals(name)) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean allowed = Character.isLetterOrDigit(c) || c == ' ' || c == '-' || c == '_' || c == '(' || c == ')' || c == '+';
            if (!allowed) return false;
        }
        return true;
    }

    private Path file(String name) throws IOException {
        if (!validName(name)) throw new IOException("Invalid config name \"" + name + "\"");
        return folder.resolve(name + ".json");
    }

    private Entry read(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return GSON.fromJson(Legacy.readString(file), Entry.class);
        } catch (IOException | JsonParseException ex) {
            return null;
        }
    }

    private void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static final class Entry {
        String name;
        String savedAt;
        SprintBridge.Settings settings;
    }
}
