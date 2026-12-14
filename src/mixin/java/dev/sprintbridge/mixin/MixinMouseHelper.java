package dev.sprintbridge.mixin;

import dev.sprintbridge.client.CameraLock;
import net.minecraft.unmapped.C_49760106;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = C_49760106.class)
public abstract class MixinMouseHelper {
    @Shadow public int f_95796491;
    @Shadow public int f_78011092;

    @Inject(method = "m_33715851", at = @At("RETURN"))
    private void sprintbridge$lockCamera(CallbackInfo ci) {
        if (!CameraLock.engaged()) return;
        f_95796491 = 0;
        f_78011092 = 0;
    }
}
