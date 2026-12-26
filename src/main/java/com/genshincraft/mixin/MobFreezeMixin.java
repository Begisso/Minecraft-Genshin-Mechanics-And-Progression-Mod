package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.ElementalCombatEngine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Completely halts mob AI, melee attacks, and ambient sounds while Frozen by Cryo + Hydro
 * (never affects Bosses such as Wither, Ender Dragon, Warden, or Elder Guardian)
 * OR during the 0.25-second (5-tick) Electro-Charged microstun!
 */
@Mixin(Mob.class)
public abstract class MobFreezeMixin {

    @Unique
    private boolean genshincraft$isFrozenMob(Mob self) {
        if (self.isDeadOrDying()) return false;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        return aura != null && aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void genshincraft$haltAiWhileFrozen(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (self.isDeadOrDying()) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura == null) return;
        boolean frozen = aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self);
        boolean stunned = aura.isElectroStunned();
        if (frozen || stunned) {
            self.getNavigation().stop();
            self.setJumping(false);
            if (frozen) {
                self.setDeltaMovement(Vec3.ZERO);
            } else {
                Vec3 cur = self.getDeltaMovement();
                self.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            }
            self.xxa = 0f;
            self.yya = 0f;
            self.zza = 0f;
            ci.cancel();
        }
    }

    @Inject(method = "playAmbientSound", at = @At("HEAD"), cancellable = true)
    private void genshincraft$silenceFrozenAmbientSound(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (genshincraft$isFrozenMob(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockFrozenMeleeAttack(ServerLevel level, Entity target, CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (self.isDeadOrDying()) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura == null) return;
        boolean frozen = aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self);
        if (frozen || aura.isElectroStunned()) {
            cir.setReturnValue(false);
        }
    }
}
