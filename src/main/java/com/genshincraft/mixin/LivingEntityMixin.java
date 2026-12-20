package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.party.PartyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float genshincraft$absorbShieldDamage(float amount, ServerLevel level, DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (amount <= 0f) return amount;
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return amount;

        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.hasShield()) {
            Element dmgEl = Element.PHYSICAL;
            if (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA)) {
                dmgEl = Element.PYRO;
            } else if (source.is(DamageTypes.FREEZE)) {
                dmgEl = Element.CRYO;
            } else if (source.is(DamageTypes.LIGHTNING_BOLT)) {
                dmgEl = Element.ELECTRO;
            } else if (source.is(DamageTypes.DROWN)) {
                dmgEl = Element.HYDRO;
            }
            float leftover = aura.absorbShieldDamage(amount, dmgEl);
            if (self instanceof ServerPlayer sp) {
                PartyManager.syncToClient(sp);
            }
            return leftover;
        }
        return amount;
    }

    @Inject(method = "checkTotemDeathProtection", at = @At("HEAD"), cancellable = true)
    private void genshincraft$koAutoSwapBeforeDeath(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayer sp && !source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)) {
            if (PartyManager.handlePotentialKo(sp)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void genshincraft$freezeMovementLock(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide() || self instanceof ServerPlayer) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen()) {
            Vec3 vel = self.getDeltaMovement();
            self.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
        }
    }
}
