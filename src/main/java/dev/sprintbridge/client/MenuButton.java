package dev.sprintbridge.client;

import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** The small "ST" button added to the vanilla controls screen. */
public final class MenuButton extends GuiButton {
    public static final int ID = 1628;

    public MenuButton() {
        super(ID, 3, 3, 20, 16, "ST");
    }

    public static boolean handles(GuiButton button) {
        return button != null && button.id == ID;
    }

    public static void open() {
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen parent = mc.currentScreen;
        mc.displayGuiScreen(new SpeedTellyScreen(parent));
    }

    public static void openCredits() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) mc.displayGuiScreen(SpeedTellyScreen.notice());
    }

    @SuppressWarnings("unchecked")
    public static void install(GuiScreen screen) {
        for (String name : new String[]{"buttonList", "f_78519977"}) {
            try {
                Field field = GuiScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                List<GuiButton> buttons = (List<GuiButton>) field.get(screen);
                if (buttons == null) throw new IllegalStateException("Controls screen has no button list");
                for (GuiButton button : buttons) if (handles(button)) return;
                buttons.add(new MenuButton());
                return;
            } catch (NoSuchFieldException missing) {
                // Try the next namespace.
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Could not add the Speed Telly button", ex);
            }
        }
        throw new IllegalStateException("Could not find the controls button list");
    }

    private MenuButton(int id, int x, int y, String label) {
        super(id, x, y, 20, 16, label);
    }
}
