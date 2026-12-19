package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.party.PartyManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks LivingEntity for:
 * 1. Elemental Shield damage absorption (Crystallize, Noelle Breastplate, Xingqiu Rain Swords)
 * 2. Player KO -> Auto-swap to next alive party member instead of dying until all 4 fall!
 * 3. Frozen movement lock on mobs affected by Hydro + Cryo.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float genshincraft$absorbShieldDamage(float amount, DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getWorld().isClient || amount <= 0f) return amount;
        if (source.isOf(DamageTypes.OUT_OF_WORLD) || source.isOf(DamageTypes.GENERIC_KILL)) return amount;

        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.hasShield()) {
            Element dmgEl = Element.PHYSICAL;
            if (source.isOf(DamageTypes.ON_FIRE) || source.isOf(DamageTypes.IN_FIRE) || source.isOf(DamageTypes.LAVA)) {
                dmgEl = Element.PYRO;
            } else if (source.isOf(DamageTypes.FREEZE)) {
                dmgEl = Element.CRYO;
            } else if (source.isOf(DamageTypes.LIGHTNING_BOLT)) {
                dmgEl = Element.ELECTRO;
            } else if (source.isOf(DamageTypes.DROWN)) {
                dmgEl = Element.HYDRO;
            }
            float leftover = aura.absorbShieldDamage(amount, dmgEl);
            if (self instanceof ServerPlayerEntity sp) {
                PartyManager.syncToClient(sp);
            }
            return leftover;
        }
        return amount;
    }

    @Inject(method = "tryUseTotem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$koAutoSwapBeforeDeath(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayerEntity sp && !source.isOf(DamageTypes.OUT_OF_WORLD) && !source.isOf(DamageTypes.GENERIC_KILL)) {
            if (PartyManager.handlePotentialKo(sp)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void genshincraft$freezeMovementLock(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getWorld().isClient || self instanceof ServerPlayerEntity) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen()) {
            Vec3d vel = self.getVelocity();
            self.setVelocity(0.0, Math.min(0.0, vel.y), 0.0);
        }
    }
}
