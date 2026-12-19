package dev.sprintbridge.client;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;

final class SpeedTellyScreen extends GuiScreen {
    private static final ResourceLocation CIRCLE = new ResourceLocation("sprintbridge", "textures/gui/circle.png");
    private static final int MAIN = 0, PATTERNS = 1, PRESETS = 2, CONFIGS = 3, LEGIT = 4, HELP = 5, CREDITS = 6, SOUNDS = 7, NOTICE = 8;
    private static final String[] TABS = {"Main", "Patterns", "Presets", "Configs", "Legit", "Help", "Credits", "Sounds"};
    private static final String[] TAB_TIPS = {
            "Last run info and the main toggles.",
            "Telly bridge block patterns: click a preset to use it.",
            "Quick presets kept together in one file.",
            "Named config files stored in this instance.",
            "Human input, mouse-safe aim and click timing.",
            "Step-by-step instructions.",
            "Authors and license info.",
            "Click sound packs: pick, test and reload folders of .ogg files."
    };
    private static final String PRESET_FILE = "config/speed-telly-presets.json";

    private final GuiScreen parent;
    private int page, selected, left, top, wide;
    private boolean dragging, statusError;
    private GuiTextField field;
    private PresetBook presets;
    private ConfigStore configs;
    private List<String> configNames = Collections.emptyList();
    private String deleteArmed;
    private String status = "";

    SpeedTellyScreen(GuiScreen parent) { this.parent = parent; }
    static SpeedTellyScreen notice() { SpeedTellyScreen screen = new SpeedTellyScreen(null); screen.page = NOTICE; return screen; }

    @Override public void initGui() {
        buttonList.clear();
        wide = Math.min(360, width - 24);
        left = (width - wide) / 2;
        top = Math.max(2, (height - 208) / 2);
        int half = (wide - 4) / 2;
        int third = (wide - 8) / 3;
        field = null;
        dragging = false;
        deleteArmed = null;
        if (page != NOTICE) {
            int gap = 2;
            int tabWidth = (wide - 4 - (TABS.length - 1) * gap) / TABS.length;
            for (int i = 0; i < TABS.length; i++) {
                String label = page == i ? "[" + TABS[i] + "]" : TABS[i];
                label = fontRendererObj.trimStringToWidth(label, tabWidth);
                buttonList.add(new GuiButton(110 + i, left + 2 + i * (tabWidth + gap), top + 4, tabWidth, 18, label));
            }
        }
        if (page == PATTERNS) {
            for (int i = 0; i < 5; i++) button(60 + i, 0, 50 + i * 24, wide, "");
        }
        if (page == MAIN) {
            button(0, 0, 74, half, "");
            button(2, half + 4, 74, half, "");
            button(1, 0, 98, half, "");
            button(3, half + 4, 98, half, "");
            button(4, 0, 158, half, "");
            button(5, half + 4, 158, half, "");
            field = new GuiTextField(0, fontRendererObj, left + wide - 48, top + 120, 44, 16);
            field.setMaxStringLength(3);
            field.setText(Integer.toString(SprintBridge.settings().turnWhilePlacing()));
        } else if (page == PRESETS) {
            try {
                presets = new PresetBook(new File(mc.mcDataDir, PRESET_FILE).toPath());
            } catch (IOException ex) {
                presets = null;
                fail(ex.getMessage());
            }
            field = new GuiTextField(1, fontRendererObj, left + 2, top + 98, wide - 4, 18);
            field.setMaxStringLength(40);
            button(20, 0, 66, half, "Previous");
            button(21, half + 4, 66, half, "Next");
            button(22, 0, 118, half, "Save current");
            button(23, half + 4, 118, half, "Rename selected");
            button(24, 0, 142, wide, "Apply selected");
        } else if (page == CONFIGS) {
            configs = new ConfigStore();
            reloadConfigs();
            field = new GuiTextField(2, fontRendererObj, left + 2, top + 98, wide - 4, 18);
            field.setMaxStringLength(32);
            String current = configName();
            field.setText(current == null ? "My config" : current);
            button(30, 0, 66, third, "Previous");
            button(31, third + 4, 66, third, "Next");
            button(32, 2 * (third + 4), 66, wide - 2 * (third + 4), "Refresh");
            button(33, 0, 118, half, "Save current");
            button(34, half + 4, 118, half, "Load selected");
            button(35, 0, 142, wide, "Delete selected");
        } else if (page == LEGIT) {
            button(40, 0, 46, wide, "");
            button(42, 0, 68, wide, "");
            button(45, 0, 90, wide, "");
            button(44, 0, 112, wide, "");
            button(43, 0, 134, wide, "Reset to defaults");
        } else if (page == SOUNDS) {
            button(50, 0, 66, half, "Previous pack");
            button(51, half + 4, 66, half, "Next pack");
            button(52, 0, 94, half, "Test sound");
            button(53, half + 4, 94, half, "Reload packs");
            button(54, 0, 122, wide, "");
        }
        buttonList.add(new GuiButton(90, left, top + 184, wide, 20, "Done"));
    }

    private void button(int id, int x, int y, int w, String label) {
        buttonList.add(new GuiButton(id, left + x, top + y, w, 20, label));
    }

    private GuiButton find(int id) {
        for (GuiButton button : buttonList) if (button.id == id) return button;
        return null;
    }

    private void relabel(int id, String label) {
        GuiButton button = find(id);
        if (button != null) button.displayString = fontRendererObj.trimStringToWidth(label, button.width - 8);
    }

    private void ok(String message) {
        status = message == null ? "" : message;
        statusError = false;
    }

    private void fail(String message) {
        status = message == null ? "Something went wrong" : message;
        statusError = true;
    }

    private void reloadConfigs() {
        try {
            configNames = configs.names();
        } catch (IOException ex) {
            configNames = Collections.emptyList();
            fail("Could not read config folder");
        }
        selected = configNames.isEmpty() ? 0 : Math.floorMod(selected, configNames.size());
    }

    private String presetName() {
        if (presets == null) return null;
        List<String> names = presets.names();
        return names.isEmpty() ? null : names.get(Math.floorMod(selected, names.size()));
    }

    private String configName() {
        return configNames.isEmpty() ? null : configNames.get(Math.floorMod(selected, configNames.size()));
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id >= 110 && button.id < 110 + TABS.length) {
            if (page != button.id - 110) {
                page = button.id - 110;
                status = "";
                statusError = false;
                deleteArmed = null;
                initGui();
            }
            return;
        }
        switch (button.id) {
            case 90: closePage(); return;
            case 0:
                SprintBridge.toggleTurnDirection();
                ok("Bridge will place toward the " + (SprintBridge.settings().turnRight() ? "right" : "left"));
                return;
            case 4:
                SprintBridge.toggleFirstTelly();
                ok(SprintBridge.firstTelly() ? "Runs start with a normal telly" : "Runs start with the 4B flat");
                return;
            case 5:
                SprintBridge.toggleRelaxedPace();
                ok("Speed pace: " + (SprintBridge.relaxedPace() ? "relaxed (one tick later)" : "normal"));
                return;
            case 1: mc.displayGuiScreen(new OffsetScreen(this)); return;
            case 2:
                SprintBridge.toggleBlockStacks();
                ok("Auto block switch is " + (SprintBridge.settings().changeBlocks() ? "on" : "off"));
                return;
            case 3:
                SprintBridge.queueMiss();
                ok("The next jump will miss on purpose");
                return;
            default:
                break;
        }
        if (page == PATTERNS) actionPatterns(button.id);
        else if (page == PRESETS) actionPresets(button.id);
        else if (page == CONFIGS) actionConfigs(button.id);
        else if (page == LEGIT) actionLegit(button.id);
        else if (page == SOUNDS) actionSounds(button.id);
    }

    private void actionPatterns(int id) {
        if (id < 60 || id > 64) return;
        int index = id - 60;
        SprintBridge.setTellyPattern(index);
        ok("Telly pattern: " + SprintBridge.tellyPatternName(index));
    }

    private void actionSounds(int id) {
        if (id == 50 || id == 51) {
            ClickSound.cyclePack(id == 50 ? -1 : 1);
            ok("Sound pack: " + ClickSound.packName() + " (" + ClickSound.packSoundCount() + " sounds)");
        } else if (id == 52) {
            ClickSound.test(mc);
            ok("Played a sound from " + ClickSound.packName());
        } else if (id == 53) {
            ClickSound.reloadPacks();
            ok("Reloaded packs: " + ClickSound.packCount() + " available");
        } else if (id == 54) {
            ClickSound.setEnabled(!ClickSound.enabled());
            ok("Click sounds: " + (ClickSound.enabled() ? "on" : "off"));
        }
    }

    private void actionLegit(int id) {
        if (id == 40) {
            Legit.setRotations(!Legit.rotations());
            ok("Mouse-safe aim is " + (Legit.rotations() ? "on" : "off"));
        } else if (id == 42) {
            Legit.setHumanClicks(!Legit.humanClicks());
            ok("Click hold is " + (Legit.humanClicks() ? "28-70 ms (human)" : "12 ms (fast)"));
        } else if (id == 43) {
            Legit.setRotations(true);
            Legit.setHumanClicks(true);
            Legit.setLegitJumps(false);
            Legit.reroll();
            ok("Legit input reset to defaults");
        } else if (id == 44) {
            ClickSound.setEnabled(!ClickSound.enabled());
            ok("Click sounds: " + (ClickSound.enabled() ? "on" : "off"));
        } else if (id == 45) {
            Legit.setLegitJumps(!Legit.legitJumps());
            ok("Legit jumps: " + (Legit.legitJumps() ? "on (one jump per press)" : "off (auto rebound chain)"));
        }
    }

    private void actionPresets(int id) {
        if (presets == null) return;
        String name = presetName();
        try {
            if (id == 20 || id == 21) {
                int size = presets.names().size();
                if (size == 0) { fail("No saved presets yet"); return; }
                selected = Math.floorMod(selected + (id == 20 ? -1 : 1), size);
                ok((size == 1 ? "1 preset" : size + " presets") + " - showing \"" + presetName() + "\"");
            } else if (id == 22) {
                String typed = field.getText().trim();
                presets.save(typed, SprintBridge.presetSnapshot());
                selected = Math.max(0, presets.names().indexOf(typed));
                field.setText(typed);
                ok("Saved preset \"" + typed + "\"");
            } else if (id == 23) {
                if (name == null) { fail("No preset selected"); return; }
                String typed = field.getText().trim();
                presets.rename(name, typed);
                selected = Math.max(0, presets.names().indexOf(typed));
                field.setText(typed);
                ok("Renamed to \"" + typed + "\"");
            } else if (id == 24) {
                if (name == null) { fail("No preset selected"); return; }
                SprintBridge.applyPreset(presets.get(name));
                ok("Applied preset \"" + name + "\"");
            }
        } catch (IOException | IllegalArgumentException ex) {
            fail(ex.getMessage());
        }
    }

    private void actionConfigs(int id) {
        if (configs == null) return;
        String name = configName();
        try {
            if (id == 30 || id == 31) {
                if (configNames.isEmpty()) { fail("No configs yet - save one first"); return; }
                selected = Math.floorMod(selected + (id == 30 ? -1 : 1), configNames.size());
                deleteArmed = null;
                field.setText(configName());
                ok("Selected \"" + configName() + "\"");
            } else if (id == 32) {
                reloadConfigs();
                field.setText(configName() == null ? "My config" : configName());
                ok(configNames.isEmpty() ? "No configs yet" : "Found " + configNames.size() + " config(s)");
            } else if (id == 33) {
                String typed = field.getText().trim();
                configs.save(typed, SprintBridge.presetSnapshot());
                reloadConfigs();
                selected = Math.max(0, configNames.indexOf(typed));
                field.setText(typed);
                deleteArmed = null;
                ok("Saved \"" + typed + "\" in " + ConfigStore.FOLDER);
            } else if (id == 34) {
                String typed = field.getText().trim();
                SprintBridge.applyPreset(configs.load(typed));
                ok("Loaded \"" + typed + "\"");
            } else if (id == 35) {
                if (name == null) { fail("No config selected"); return; }
                if (!name.equals(deleteArmed)) {
                    deleteArmed = name;
                    fail("Click Delete again to remove \"" + name + "\"");
                    return;
                }
                configs.delete(name);
                deleteArmed = null;
                selected = 0;
                reloadConfigs();
                field.setText(configName() == null ? "My config" : configName());
                ok("Deleted \"" + name + "\"");
            }
        } catch (IOException | IllegalArgumentException ex) {
            fail(ex.getMessage());
        }
    }

    private void closePage() {
        if (page == MAIN || page == NOTICE) mc.displayGuiScreen(parent);
        else {
            page = MAIN;
            status = "";
            statusError = false;
            initGui();
        }
    }

    private void drag(int x) {
        int amount = Legacy.clamp(Math.round((x - left - 4) * 100f / (wide - 8)), 0, 100);
        SprintBridge.setPlacementTurnAmount(amount);
        field.setText(Integer.toString(amount));
    }

    @Override protected void mouseClicked(int x, int y, int key) throws IOException {
        if (field != null) field.mouseClicked(x, y, key);
        dragging = page == MAIN && key == 0 && x >= left && x <= left + wide && y >= top + 139 && y <= top + 151;
        if (dragging) drag(x);
        else super.mouseClicked(x, y, key);
    }

    @Override protected void mouseClickMove(int x, int y, int key, long elapsed) {
        if (dragging) drag(x);
    }

    @Override protected void mouseReleased(int x, int y, int key) {
        dragging = false;
        super.mouseReleased(x, y, key);
    }

    @Override protected void keyTyped(char ch, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) { closePage(); return; }
        if (field != null && field.isFocused()) {
            String before = field.getText();
            if (field.textboxKeyTyped(ch, key) && page == MAIN && !field.getText().isEmpty()) {
                try {
                    int value = Integer.parseInt(field.getText());
                    if (value >= 0 && value <= 100) SprintBridge.setPlacementTurnAmount(value);
                    else field.setText(before);
                } catch (NumberFormatException ex) { field.setText(before); }
            }
        } else super.keyTyped(ch, key);
    }

    @Override public void updateScreen() {
        if (field == null) return;
        field.updateCursorCounter();
        if (page == MAIN && !field.isFocused()) {
            String value = Integer.toString(SprintBridge.settings().turnWhilePlacing());
            if (!field.getText().equals(value)) field.setText(value);
        }
    }

    private void roundedPanel(int x, int y, int w, int h, int r, int shade) {
        int color = 0xff000000 | shade * 0x010101;
        drawRect(x + r, y, x + w - r, y + h, color);
        drawRect(x, y + r, x + r, y + h - r, color);
        drawRect(x + w - r, y + r, x + w, y + h - r, color);
        mc.getTextureManager().bindTexture(CIRCLE);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        float tint = shade / 255f;
        GlStateManager.color(tint, tint, tint, 1);
        for (int corner = 0; corner < 4; corner++) {
            boolean right = (corner & 1) != 0, bottom = (corner & 2) != 0;
            drawScaledCustomSizeModalRect(right ? x + w - r : x, bottom ? y + h - r : y,
                    right ? 64 : 0, bottom ? 64 : 0, 64, 64, r, r, 128, 128);
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.disableBlend();
    }

    private String clip(String text) {
        if (fontRendererObj.getStringWidth(text) <= wide - 8) return text;
        return fontRendererObj.trimStringToWidth(text, wide - 8 - fontRendererObj.getStringWidth("...")) + "...";
    }

    @Override public void drawScreen(int x, int y, float partial) {
        drawDefaultBackground();
        roundedPanel(left - 8, top - 4, wide + 16, 212, 9, 244);
        roundedPanel(left - 7, top - 3, wide + 14, 210, 8, 8);
        if (page == MAIN) {
            if (CreditArtwork.available()) CreditArtwork.draw(width / 2, top + 26, 86, 0, 444, 84);
            else drawCenteredString(fontRendererObj, "Speed Telly", width / 2, top + 28, 0xffffff);
            SprintBridge.Settings s = SprintBridge.settings();
            relabel(0, "Place toward: " + (s.turnRight() ? "RIGHT" : "LEFT"));
            relabel(2, "Auto block switch: " + (s.changeBlocks() ? "ON" : "OFF"));
            relabel(1, "Edit offsets... (" + (s.centered() ? "Center" : "Side") + ")");
            relabel(3, SprintBridge.missQueued() ? "Miss queued (next jump)" : "Queue miss (next jump)");
            relabel(4, "First jump: " + (SprintBridge.firstTelly() ? "TELLY" : "4B FLAT"));
            relabel(5, "Speed pace: " + (SprintBridge.relaxedPace() ? "RELAXED" : "NORMAL"));
            drawCenteredString(fontRendererObj, "Last speed: " + SprintBridge.lastSpeed(), width / 2, top + 48, 0xeeeeee);
            drawCenteredString(fontRendererObj, clip("Last opener: " + SprintBridge.lastOpener()), width / 2, top + 60, 0xeeeeee);
            drawString(fontRendererObj, "Turn", left + wide - 92, top + 124, 0xffffff);
        } else if (page == PATTERNS) {
            drawCenteredString(fontRendererObj, "Telly bridge pattern", width / 2, top + 30, 0xffffff);
            for (int i = 0; i < 5; i++) {
                String name = SprintBridge.tellyPatternName(i);
                relabel(60 + i, name + (i == SprintBridge.tellyPattern() ? "   [ IN USE ]" : ""));
            }
            drawCenteredString(fontRendererObj, clip(status), width / 2, top + 172, statusError ? 0xff7777 : 0xcccccc);
        } else if (page == PRESETS) {
            drawCenteredString(fontRendererObj, "Quick presets", width / 2, top + 30, 0xffffff);
            drawCenteredString(fontRendererObj, "Saved in " + PRESET_FILE, width / 2, top + 42, 0x999999);
            String name = presetName();
            drawCenteredString(fontRendererObj, name == null ? "No saved presets" : name, width / 2, top + 54, 0xffffff);
            drawString(fontRendererObj, "Preset name (up to 40 characters)", left + 2, top + 88, 0xffffff);
            drawCenteredString(fontRendererObj, status, width / 2, top + 164, statusError ? 0xff7777 : 0xcccccc);
        } else if (page == CONFIGS) {
            drawCenteredString(fontRendererObj, "Config files", width / 2, top + 30, 0xffffff);
            drawCenteredString(fontRendererObj, "Folder: " + ConfigStore.FOLDER, width / 2, top + 42, 0x999999);
            String name = configName();
            drawCenteredString(fontRendererObj, name == null ? "No configs yet" : name, width / 2, top + 54, 0xffffff);
            drawString(fontRendererObj, "Name: letters, numbers, spaces, - _ ( ) +", left + 2, top + 88, 0xffffff);
            drawCenteredString(fontRendererObj, status, width / 2, top + 164, statusError ? 0xff7777 : 0xcccccc);
            relabel(35, name != null && name.equals(deleteArmed) ? "Confirm delete" : "Delete selected");
        } else if (page == LEGIT) {
            relabel(40, "Mouse-safe aim: " + (Legit.rotations() ? "ON" : "OFF"));
            relabel(42, "Click hold: " + (Legit.humanClicks() ? "HUMAN (28-70 ms)" : "FAST (12 ms)"));
            relabel(45, "Legit jumps: " + (Legit.legitJumps() ? "ON (1 jump per press)" : "OFF (auto chain)"));
            relabel(44, "Click sounds: " + (ClickSound.enabled() ? "ON" : "OFF"));
            drawCenteredString(fontRendererObj, "Human input", width / 2, top + 22, 0xffffff);
            drawCenteredString(fontRendererObj, Legit.sensitivityLine(), width / 2, top + 34, 0xffff55);
            drawCenteredString(fontRendererObj, clip("Saved in config/speed-telly-legit.txt"), width / 2, top + 160, 0x999999);
            drawCenteredString(fontRendererObj, status, width / 2, top + 172, statusError ? 0xff7777 : 0xcccccc);
        } else if (page == SOUNDS) {
            relabel(54, "Click sounds: " + (ClickSound.enabled() ? "ON" : "OFF"));
            drawCenteredString(fontRendererObj, "Sound pack", width / 2, top + 28, 0xffffff);
            drawCenteredString(fontRendererObj, clip(ClickSound.packName()), width / 2, top + 42, 0xffff55);
            drawCenteredString(fontRendererObj, ClickSound.packSoundCount() + " sounds  ("
                    + (ClickSound.packIndex() + 1) + "/" + Math.max(1, ClickSound.packCount()) + ")", width / 2, top + 54, 0xeeeeee);
            drawCenteredString(fontRendererObj, clip("Own packs: config/speed-telly-sounds/<pack>/*.ogg"), width / 2, top + 150, 0x999999);
            drawCenteredString(fontRendererObj, clip("Also reads config/creamykeys_keyboards/<pack>/*.ogg"), width / 2, top + 160, 0x999999);
            drawCenteredString(fontRendererObj, status, width / 2, top + 172, statusError ? 0xff7777 : 0xcccccc);
        } else if (page == HELP) {
            drawString(fontRendererObj, "How it works", left + 8, top + 32, 0xffff55);
            drawString(fontRendererObj, "1. Fill your hotbar with building blocks.", left + 8, top + 46, 0xffffff);
            drawString(fontRendererObj, "2. Stand at the start, facing the gap.", left + 8, top + 58, 0xffffff);
            drawString(fontRendererObj, "3. Hold B to run; release to stop.", left + 8, top + 70, 0xffffff);
            drawString(fontRendererObj, "   V = unbraked   N = flat   J = miss", left + 8, top + 82, 0xaaaaaa);
            drawString(fontRendererObj, "4. Edit offsets if a run misses its aim.", left + 8, top + 96, 0xffffff);
            drawString(fontRendererObj, "Saving your setup", left + 8, top + 112, 0xffff55);
            drawString(fontRendererObj, "5. Configs store named files per instance.", left + 8, top + 126, 0xffffff);
            drawString(fontRendererObj, "   Presets are quick slots kept in one file.", left + 8, top + 138, 0xaaaaaa);
            drawString(fontRendererObj, "Keybinds: Options > Controls > Movement.", left + 8, top + 154, 0xaaaaaa);
            drawString(fontRendererObj, "Legit tab: mouse-safe aim and click hold.", left + 8, top + 166, 0xaaaaaa);
        } else if (page == CREDITS) {
            if (CreditArtwork.available()) {
                CreditArtwork.draw(width / 2, top + 50, Math.min(wide, 270), 400, 720, 230);
            } else {
                drawCenteredString(fontRendererObj, "Speed Telly 1.7.13", width / 2, top + 52, 0xffffff);
                drawCenteredString(fontRendererObj, "Developer: DanielAtias", width / 2, top + 72, 0xffffff);
                drawCenteredString(fontRendererObj, "Playtester: GriGlow", width / 2, top + 90, 0xffffff);
                drawCenteredString(fontRendererObj, "Security guardian: aliaggah", width / 2, top + 108, 0xffffff);
                drawCenteredString(fontRendererObj, "GPL-3.0-only", width / 2, top + 130, 0xaaaaaa);
            }
        } else if (page == NOTICE && CreditArtwork.available()) {
            int w = Math.min(wide, 300);
            CreditArtwork.draw(width / 2, top + 22, w, 84, 720, 158);
            CreditArtwork.draw(width / 2, top + 99, w, 242, 720, 158);
        } else if (page == NOTICE) {
            drawCenteredString(fontRendererObj, "Speed Telly", width / 2, top + 52, 0xffffff);
            drawCenteredString(fontRendererObj, "GPL-3.0-only", width / 2, top + 72, 0xaaaaaa);
        }
        if (field != null) field.drawTextBox();
        super.drawScreen(x, y, partial);
        if (page == MAIN) {
            int amount = SprintBridge.settings().turnWhilePlacing();
            int thumb = left + 4 + (wide - 8) * amount / 100;
            drawRect(left + 4, top + 145, left + wide - 4, top + 147, 0xff808080);
            drawRect(thumb - 2, top + 142, thumb + 3, top + 150, 0xffeeeeee);
        }
        drawTooltips(x, y);
    }

    private void drawTooltips(int x, int y) {
        for (GuiButton button : buttonList) {
            if (x >= button.xPosition && x < button.xPosition + button.width
                    && y >= button.yPosition && y < button.yPosition + button.height) {
                String tip = tip(button.id);
                if (tip != null) drawHoveringText(Collections.singletonList(tip), x, y);
                return;
            }
        }
        if (page == MAIN && x >= left && x < left + wide && y >= top + 139 && y < top + 154) {
            drawHoveringText(Collections.singletonList(
                    "Extra turn while placing the last block. 0 = none, 100 = full."), x, y);
        } else if (page == CONFIGS && y >= top + 38 && y < top + 50) {
            drawHoveringText(fontRendererObj.listFormattedStringToWidth(
                    "Full path: " + configs.folder().toAbsolutePath(), 220), x, y);
        } else if (page == MAIN && y >= top + 56 && y < top + 68) {
            drawHoveringText(fontRendererObj.listFormattedStringToWidth(
                    "Last opener: " + SprintBridge.lastOpener(), 220), x, y);
        }
    }

    private String tip(int id) {
        if (id >= 110 && id < 110 + TABS.length) return TAB_TIPS[id - 110];
        if (id == 90) return "Close the Speed Telly screen.";
        if (page == PATTERNS) {
            switch (id) {
                case 60: return "Classic: base, step, forward, forward, cap above the middle. The original 5-block speed telly.";
                case 61: return "Two Supports: base, step, support, top block, landing. 5 blocks per jump, two supports under a raised row.";
                case 62: return "Buildup rise 1: base, step, run, landing. 4 blocks per jump, no cap.";
                case 63: return "Buildup rise 2: base, flat, step, landing. 4 blocks per jump, no cap.";
                case 64: return "Buildup rise 3: base, flat, flat, top landing. 4 blocks per jump, no cap.";
                default: return null;
            }
        }
        if (page == MAIN) {
            switch (id) {
                case 0: return "Side the bridge is placed toward. Click to switch left/right.";
                case 1: return "Open the offset editor to fine-tune aim, turns and landing.";
                case 2: return "Switch to the next hotbar block stack automatically between runs.";
                case 3: return "Make the next jump miss on purpose, to practice recovery.";
                case 4: return "Start the run with a normal speed telly instead of the 4B flat. Click to switch back.";
                case 5: return "Relaxed stretches the entry sweep from three ticks to six, so the mouse turns half as fast and the clicks spread through the flight. Click for the original sweep.";
                default: return null;
            }
        }
        if (page == PRESETS) {
            switch (id) {
                case 20: return "Select the previous saved preset.";
                case 21: return "Select the next saved preset.";
                case 22: return "Save the current settings under the name above.";
                case 23: return "Rename the selected preset to the name above.";
                case 24: return "Apply the selected preset's settings and offsets.";
                default: return null;
            }
        }
        if (page == CONFIGS) {
            switch (id) {
                case 30: return "Select the previous config file.";
                case 31: return "Select the next config file.";
                case 32: return "Reload the list from the config folder.";
                case 33: return "Save the current settings as a config file.";
                case 34: return "Apply the config file named above.";
                case 35: return "Delete the selected config file. Asks for a second click.";
                default: return null;
            }
        }
        if (page == LEGIT) {
            switch (id) {
                case 40: return "Rounds every turn to whole mouse counts at your sensitivity. A rotation off that grid cannot come from a mouse.";
                case 42: return "Human holds the use button 28-70 ms. Fast restores the original 12 ms pulse.";
                case 43: return "Mouse-safe aim on, human click hold, legit jumps on.";
                case 44: return "Plays a click sound for every right click the mod places (each block placement, drag-click chain, clutch and HH click).";
                case 45: return "Legit jumps: after landing the run ends on the block and you press again for the next jump. Stops the nonstop automatic rebound jump chain that can flag as Fly.";
                default: return null;
            }
        }
        if (page == SOUNDS) {
            switch (id) {
                case 50: return "Previous sound pack.";
                case 51: return "Next sound pack. Packs are folders of .ogg files under config/speed-telly-sounds/ (or config/creamykeys_keyboards/).";
                case 52: return "Plays one random sound from the selected pack so you can hear it.";
                case 53: return "Rescan the pack folders after adding or removing sounds.";
                case 54: return "Turn click sounds on or off.";
                default: return null;
            }
        }
        return null;
    }
}

