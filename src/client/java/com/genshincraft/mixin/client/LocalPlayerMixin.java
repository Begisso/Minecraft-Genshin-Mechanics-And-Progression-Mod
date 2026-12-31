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

    /** Applies Genshin gliding speed passives (Xianyun +15%, Chasca/Ifa +8%, Double Anemo +10%) smoothly during Elytra flight! */
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void genshincraft$applyElytraGlidingSpeedPassives(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (!self.isFallFlying() || ClientGenshinState.playerData == null) return;
        double bonus = com.genshincraft.character.CharacterSpecialPassives.computeElytraSpeedBonus(self, ClientGenshinState.playerData);
        if (bonus <= 0.0) return;

        net.minecraft.world.phys.Vec3 vel = self.getDeltaMovement();
        double hSpeed = Math.hypot(vel.x, vel.z);
        double maxSpeed = 1.55 * (1.0 + bonus);
        if (hSpeed > 0.15 && hSpeed < maxSpeed) {
            net.minecraft.world.phys.Vec3 look = self.getLookAngle();
            double lh = Math.hypot(look.x, look.z);
            if (lh > 0.05) {
                double accel = bonus * 0.018;
                self.setDeltaMovement(vel.x + (look.x / lh) * accel, vel.y, vel.z + (look.z / lh) * accel);
            }
        }
    }
}
