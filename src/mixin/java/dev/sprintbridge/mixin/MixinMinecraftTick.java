package dev.sprintbridge.mixin;

import dev.sprintbridge.client.BsTelly;
import dev.sprintbridge.client.MenuButton;
import dev.sprintbridge.client.MovementKeys;
import dev.sprintbridge.client.SpeedTellyFabric;
import dev.sprintbridge.client.SprintBridge;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Minecraft.class)
public abstract class MixinMinecraftTick {
    @Unique private boolean sprintbridge$creditsWasDown;

    @Inject(method = "m_67975642", at = @At("HEAD"))
    private void sprintbridge$tickStart(CallbackInfo ci) {
        Minecraft mc = (Minecraft)(Object)this;
        SpeedTellyFabric.ensureReady();
        BsTelly.tick(mc);
        if (!BsTelly.running()) {
                    SprintBridge.tickLook();
                    SprintBridge.queueUse(mc);
        }
        MovementKeys.update(mc);
        creditsKey(mc);
    }

    @Inject(method = "m_67975642", at = @At("RETURN"))
    private void sprintbridge$tickEnd(CallbackInfo ci) {
        Minecraft mc = (Minecraft)(Object)this;
        SprintBridge.finishUse(mc);
        SprintBridge.nextInputs(mc);
        MovementKeys.update(mc);
    }

    @Unique
    private void creditsKey(Minecraft mc) {
        boolean down = false;
        try {
            down = Keyboard.isCreated() && Keyboard.isKeyDown(Keyboard.KEY_UP);
        } catch (Throwable ignored) {
            // No keyboard backend is available while the window is being created.
        }
        if (down && !sprintbridge$creditsWasDown && mc.f_70816363 == null && mc.f_28396371 != null) {
            MenuButton.openCredits();
        }
        sprintbridge$creditsWasDown = down;
    }
}
