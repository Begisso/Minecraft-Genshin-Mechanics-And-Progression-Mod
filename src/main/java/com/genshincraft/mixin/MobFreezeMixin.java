package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.ElementalCombatEngine;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Completely halts mob AI (Brain, GoalSelector, TargetSelector, LookControl, MoveControl, melee/ranged attacks)
 * while Frozen by Cryo + Hydro (never affects Bosses such as Wither, Ender Dragon, Warden, or Elder Guardian).
 */
@Mixin(Mob.class)
public abstract class MobFreezeMixin {

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void genshincraft$haltAiWhileFrozen(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (self.isDeadOrDying()) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self)) {
            self.getNavigation().stop();
            self.setJumping(false);
            self.setDeltaMovement(Vec3.ZERO);
            self.xxa = 0f;
            self.yya = 0f;
            self.zza = 0f;
            ci.cancel();
        }
    }
}
