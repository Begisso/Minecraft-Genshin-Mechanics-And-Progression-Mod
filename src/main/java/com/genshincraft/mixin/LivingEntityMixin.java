package com.genshincraft.mixin;

import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.party.PartyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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

        // 20-second combat swap lock whenever a player TAKES or DEALS damage!
        if (self instanceof ServerPlayer sp) {
            GenshinAttachments.getPlayerData(sp).triggerCombatSwapLock();
        }
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != self) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }

        // Player blocking with ANY of the 7 Elemental Shields (vanilla Shield = Dendro!):
        // Applies 1U elemental aura onto melee attackers + grants 250% resistance against matching elemental damage!
        if (self instanceof ServerPlayer sp && self.isBlocking()) {
            ItemStack blocking = self.getItemBlockingWith();
            Element shieldEl = ElementalShieldItem.elementOf(blocking);
            if (shieldEl != null) {
                Element dmgEl = Element.PHYSICAL;
                if (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA)) dmgEl = Element.PYRO;
                else if (source.is(DamageTypes.FREEZE)) dmgEl = Element.CRYO;
                else if (source.is(DamageTypes.LIGHTNING_BOLT)) dmgEl = Element.ELECTRO;
                else if (source.is(DamageTypes.DROWN)) dmgEl = Element.HYDRO;

                if (dmgEl == shieldEl) {
                    amount *= 0.40f; // 250% effective absorption vs matching element!
                }
                if (source.getEntity() instanceof LivingEntity attacker && attacker != self) {
                    AuraState attAura = GenshinAttachments.getAura(attacker);
                    ReactionCalculator.applyElement(attAura, shieldEl, 1.0f, 50, 0.0, 0.0, false);
                    ElementalCombatEngine.syncEntityAura(level, attacker, attAura);
                    ElementalCombatEngine.spawnElementParticles(level, attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.5, attacker.getZ(), shieldEl, 8);
                }
            }
        }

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

    @Inject(method = "checkTotemDeathProtection", at = @At("RETURN"))
    private void genshincraft$syncVanillaTotemRevive(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (Boolean.TRUE.equals(cir.getReturnValue()) && self instanceof ServerPlayer sp) {
            var data = GenshinAttachments.getPlayerData(sp);
            var active = data.getActiveCharacter();
            if (active != null && active.ko) {
                active.ko = false;
                active.currentHp = Math.max(1.0f, sp.getHealth());
                PartyManager.enforceHotbarSlots(sp);
                PartyManager.syncToClient(sp);
            }
        }
    }

    @Unique
    private boolean genshincraft$isFrozenStatue(LivingEntity self) {
        if (self instanceof Player || self.isDeadOrDying()) return false;
        if (self.level().isClientSide()) {
            return HoldAttackAndSprintRules.clientFrozenEntityPredicate.test(self.getId());
        }
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        return aura != null && aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self);
    }

    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void genshincraft$allowWaterWalking(FluidState fluidState, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player
                && fluidState.is(FluidTags.WATER)
                && HoldAttackAndSprintRules.canPlayerWalkOnWater(player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void genshincraft$freezeAndWaterFloat(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player) {
            // Smoothly pop player onto top of water if they wade into shallow water while water-walking (like Strider!)
            if (HoldAttackAndSprintRules.canPlayerWalkOnWater(player)
                    && player.isInWater()
                    && !player.isCrouching()
                    && !player.level().getFluidState(player.blockPosition().above()).is(FluidTags.WATER)) {
                Vec3 vel = player.getDeltaMovement();
                if (vel.y < 0.20) {
                    player.setDeltaMovement(vel.x, 0.22, vel.z);
                }
                player.fallDistance = 0f;
            }
            return;
        }
        if (genshincraft$isFrozenStatue(self)) {
            self.setDeltaMovement(Vec3.ZERO);
            self.xxa = 0f;
            self.yya = 0f;
            self.zza = 0f;
            self.setYRot(self.yRotO);
            self.setXRot(self.xRotO);
            self.yHeadRot = self.yHeadRotO;
            self.yBodyRot = self.yBodyRotO;
            if (self instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setJumping(false);
            }
        }
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void genshincraft$freezeTravelLock(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (genshincraft$isFrozenStatue(self)) {
            self.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }
}
