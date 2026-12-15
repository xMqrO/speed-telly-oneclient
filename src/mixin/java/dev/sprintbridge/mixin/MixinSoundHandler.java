package dev.sprintbridge.mixin;

import dev.sprintbridge.client.ClickSound;
import net.minecraft.unmapped.C_52500310;
import net.minecraft.unmapped.C_53363364;
import net.minecraft.unmapped.C_95503740;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registers the mod's click sound event after every resources reload. */
@Mixin(value = C_95503740.class)
public abstract class MixinSoundHandler {
    @Shadow private C_53363364 f_60912233;

    @Inject(method = "m_94505059", at = @At("RETURN"))
    private void sprintbridge$registerClickSounds(C_52500310 resources, CallbackInfo ci) {
        ClickSound.register(f_60912233);
    }
}
