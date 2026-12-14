package dev.sprintbridge.mixin;

import dev.sprintbridge.client.MenuButton;
import net.minecraft.unmapped.C_67645866;
import net.minecraft.unmapped.C_85125467;
import net.minecraft.unmapped.C_85740840;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = C_67645866.class)
public abstract class MixinGuiControls {
    @Inject(method = "m_41805697", at = @At("TAIL"))
    private void sprintbridge$addButton(CallbackInfo ci) {
        MenuButton.install((C_85740840)(Object)this);
    }

    @Inject(method = "m_30778170", at = @At("HEAD"), cancellable = true)
    private void sprintbridge$openSettings(C_85125467 button, CallbackInfo ci) {
        if (!MenuButton.handles(button)) return;
        MenuButton.open();
        ci.cancel();
    }
}
