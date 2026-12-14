package dev.sprintbridge.mixin;

import dev.sprintbridge.client.MovementKeys;
import dev.sprintbridge.client.SprintBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.unmapped.C_03140863;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = C_03140863.class)
public abstract class MixinEntityRenderer {
    @Inject(method = "m_08357947", at = @At("RETURN"))
    private void sprintbridge$frame(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Minecraft mc = Minecraft.m_20213497();
        SprintBridge.frameLook(mc, partialTicks);
        MovementKeys.update(mc);
    }
}
