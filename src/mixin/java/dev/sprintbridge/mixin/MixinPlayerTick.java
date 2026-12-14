package dev.sprintbridge.mixin;

import dev.sprintbridge.client.SpeedTellyFabric;
import dev.sprintbridge.client.SprintBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.unmapped.C_57778754;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = C_57778754.class)
public abstract class MixinPlayerTick {
    @Inject(method = "m_24884718", at = @At("HEAD"))
    private void sprintbridge$beforePlayerUpdate(CallbackInfo ci) {
        Minecraft mc = Minecraft.m_20213497();
        SpeedTellyFabric.ensureReady();
        if (mc.f_28396371 == (C_57778754)(Object)this) {
            SprintBridge.finishUse(mc);
        }
    }
}
