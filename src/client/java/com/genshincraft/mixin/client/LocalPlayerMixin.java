package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla's damage-taking camera shake & red hurt flash inside {@code LocalPlayer.hurtTo(float)}
 * when a character or team preset swap lowers the active character's HP / Max HP!
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Shadow
    private boolean flashOnSetHealth;

    @Inject(method = "hurtTo", at = @At("HEAD"), cancellable = true)
    private void genshincraft$suppressSwapHealthShake(float newHealth, CallbackInfo ci) {
        if (ClientGenshinState.shouldSuppressHealthShake()) {
            LocalPlayer self = (LocalPlayer) (Object) this;
            self.setHealth(newHealth);
            self.hurtTime = 0;
            self.hurtDuration = 0;
            this.flashOnSetHealth = true;
            ci.cancel();
        }
    }
}
