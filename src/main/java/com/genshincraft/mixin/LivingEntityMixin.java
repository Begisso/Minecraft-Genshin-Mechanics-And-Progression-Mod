package com.genshincraft.mixin;

import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.skeleton.Bogged;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.zombie.Drowned;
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

    @Unique
    private static Element genshincraft$inferIncomingElement(DamageSource source) {
        if (source == null) return Element.PHYSICAL;
        if (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.FIREBALL)
                || source.is(DamageTypes.UNATTRIBUTED_FIREBALL)) {
            return Element.PYRO;
        }
        if (source.is(DamageTypes.FREEZE)) return Element.CRYO;
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return Element.ELECTRO;
        if (source.is(DamageTypes.DROWN)) return Element.HYDRO;
        if (source.is(DamageTypes.WIND_CHARGE)) return Element.ANEMO;
        if (source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.CACTUS)) return Element.DENDRO;
        if (source.is(DamageTypes.FALLING_ANVIL) || source.is(DamageTypes.FALLING_STALACTITE)) return Element.GEO;

        Entity attacker = source.getEntity();
        if (attacker instanceof LivingEntity le) {
            Element shieldEl = ElementalShieldItem.elementOf(le.getItemBySlot(EquipmentSlot.OFFHAND));
            if (shieldEl == null) shieldEl = ElementalShieldItem.elementOf(le.getItemBySlot(EquipmentSlot.MAINHAND));
            if (shieldEl != null && !(le instanceof Player)) return shieldEl;
        }
        if (attacker instanceof Blaze || attacker instanceof MagmaCube || attacker instanceof Ghast) return Element.PYRO;
        if (attacker instanceof Stray || attacker instanceof SnowGolem) return Element.CRYO;
        if (attacker instanceof Drowned || attacker instanceof Guardian || attacker instanceof ElderGuardian) return Element.HYDRO;
        if (attacker instanceof Creeper c && c.isPowered()) return Element.ELECTRO;
        if (attacker instanceof Breeze || attacker instanceof Phantom) return Element.ANEMO;
        if (attacker instanceof Bogged || attacker instanceof CaveSpider || attacker instanceof Slime || attacker instanceof Bee) return Element.DENDRO;
        if (attacker instanceof IronGolem || attacker instanceof Ravager || attacker instanceof Shulker) return Element.GEO;
        return Element.PHYSICAL;
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void genshincraft$burstInvulnerability(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayer sp
                && !source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && !source.is(DamageTypes.GENERIC_KILL)) {
            var pData = GenshinAttachments.getPlayerData(sp);
            if (pData.burstAnimTicks > 0) {
                // Authentic Genshin Elemental Burst animation i-frames: completely invulnerable (no damage, knockback, or shield drain)!
                cir.setReturnValue(false);
                return;
            }
            if (pData.counterHoldImmortalTicks > 0) {
                // Beidou / Yun Jin / Candace Hold-E counter stance: completely immortal while holding E!
                GenshinSounds.play(level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        GenshinSounds.COMBAT_SHIELD_BLOCK, SoundSource.PLAYERS, 0.85f, 1.20f);
                com.genshincraft.network.GenshinNetworking.broadcastPopup(level, sp.getX(), sp.getY() + 2.1, sp.getZ(),
                        "✦ COUNTER GUARD!", pData.getActiveCharacter().def().element().argbColor(), true, true);
                cir.setReturnValue(false);
            }
        }
    }

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float genshincraft$absorbShieldDamage(float amount, ServerLevel level, DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (amount <= 0f) return amount;
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return amount;

        // 20-second combat swap lock whenever a Survival/Adventure player TAKES or DEALS damage (never in Creative!)
        if (self instanceof ServerPlayer sp) {
            var pDataDmg = GenshinAttachments.getPlayerData(sp);
            if (!sp.isCreative()) {
                pDataDmg.triggerCombatSwapLock();
            }
            com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(pDataDmg, pDataDmg.getActiveCharacter());
        }
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != self && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }

        Element incomingEl = genshincraft$inferIncomingElement(source);

        // Player blocking with ANY of the 7 Elemental Shields (vanilla Shield = Dendro!):
        // Applies 1U elemental aura onto melee attackers + grants 250% resistance against matching elemental damage!
        boolean blockedByShield = false;
        if (self instanceof ServerPlayer sp && self.isBlocking()) {
            ItemStack blocking = self.getItemBlockingWith();
            Element shieldEl = ElementalShieldItem.elementOf(blocking);
            if (shieldEl != null) {
                blockedByShield = true;
                if (incomingEl == shieldEl) {
                    amount *= 0.40f; // 250% effective absorption vs matching element!
                }
                if (source.getEntity() instanceof LivingEntity attacker && attacker != self) {
                    ElementalCombatEngine.applyExternalElement(level, attacker, sp, shieldEl, 1.0f, 50, "shield_reflect");
                }
            }
        }

        // Players can get elemental applications too (from elemental mobs, elemental shields, lightning, fire, powder snow, etc.)!
        if (self instanceof ServerPlayer sp && !blockedByShield && incomingEl != Element.PHYSICAL) {
            LivingEntity causer = source.getEntity() instanceof LivingEntity le ? le : null;
            int srcLv = causer != null ? ElementalCombatEngine.estimateMobLevel(causer) : 30;
            String icdKey = "ext_" + incomingEl.id() + "_" + (causer != null ? causer.getId() : "env");
            ReactionCalculator.ApplicationResult appRes = ElementalCombatEngine.applyExternalElement(
                    level, sp, causer, incomingEl, 1.0f, srcLv, icdKey);
            double amp = appRes.totalAmplifyingMultiplier();
            if (amp > 1.0) {
                // Fair Vaporize/Melt amplification against players (capped cleanly so it feels impactful without unfair 1-shots)
                amount *= (float) Math.min(1.75, 1.0 + (amp - 1.0) * 0.75);
            }
        }

        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.hasShield()) {
            float leftover = aura.absorbShieldDamage(amount, incomingEl);
            if (self instanceof ServerPlayer sp) {
                PartyManager.syncToClient(sp);
            }
            return leftover;
        }
        return amount;
    }

    /**
     * Drinking a vanilla Milk Bucket calls ClearAllStatusEffectsConsumeEffect -> LivingEntity.removeAllEffects().
     * Clears ALL active elemental applications (auras, Frozen, Quicken, Burning, Electro-Charged stun, etc.) too!
     */
    @Inject(method = "removeAllEffects", at = @At("RETURN"), cancellable = true)
    private void genshincraft$milkClearsElementalApplications(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() instanceof ServerLevel sw) {
            AuraState aura = GenshinAttachments.getAuraIfPresent(self);
            if (aura != null && aura.clearElementalApplications()) {
                ElementalCombatEngine.syncEntityAura(sw, self, aura);
                GenshinSounds.play(sw, self.getX(), self.getY() + 1.0, self.getZ(),
                        GenshinSounds.COMBAT_MILK_CLEANSE, SoundSource.PLAYERS, 0.85f, 1.05f);
                if (self instanceof ServerPlayer sp) {
                    sp.sendOverlayMessage(Component.literal("✦ Milk cleansed all Elemental Applications!")
                            .withStyle(s -> s.withColor(0xE8F8FF)));
                }
                cir.setReturnValue(true);
            }
        }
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
        if (self.isDeadOrDying() || self.isSpectator()) return false;
        if (self.level().isClientSide()) {
            return HoldAttackAndSprintRules.clientFrozenEntityPredicate.test(self.getId());
        }
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        return aura != null && aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self);
    }

    @Unique
    private boolean genshincraft$isElectroStunned(LivingEntity self) {
        if (self.isDeadOrDying() || self.isSpectator() || self instanceof EnderDragon) return false;
        if (self.level().isClientSide()) {
            return HoldAttackAndSprintRules.clientStunnedEntityPredicate.test(self.getId());
        }
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        return aura != null && aura.isElectroStunned();
    }

    @Unique
    private boolean genshincraft$isBurstAnimationLocked(LivingEntity self) {
        if (!(self instanceof Player) || self.isDeadOrDying() || self.isSpectator()) return false;
        if (self.level().isClientSide()) {
            return HoldAttackAndSprintRules.clientBurstLockedPredicate.test(self.getId());
        }
        if (self instanceof ServerPlayer sp) {
            return GenshinAttachments.getPlayerData(sp).burstAnimTicks > 0;
        }
        return false;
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
        boolean frozen = genshincraft$isFrozenStatue(self);
        boolean burstLocked = !frozen && genshincraft$isBurstAnimationLocked(self);
        boolean stunned = !frozen && !burstLocked && genshincraft$isElectroStunned(self);

        if (frozen || burstLocked) {
            Vec3 cur = self.getDeltaMovement();
            self.setDeltaMovement(frozen ? Vec3.ZERO : new Vec3(0.0, Math.min(0.0, cur.y), 0.0));
            self.xxa = 0f;
            self.yya = 0f;
            self.zza = 0f;
            self.setJumping(false);
            if (self instanceof Player player) {
                player.setSprinting(false);
            } else {
                self.setYRot(self.yRotO);
                self.setXRot(self.xRotO);
                self.yHeadRot = self.yHeadRotO;
                self.yBodyRot = self.yBodyRotO;
                if (self instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
            }
            return;
        }

        if (stunned) {
            Vec3 cur = self.getDeltaMovement();
            self.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            self.xxa = 0f;
            self.zza = 0f;
            self.setJumping(false);
            if (self instanceof Player player) {
                player.setSprinting(false);
            } else if (self instanceof Mob mob) {
                mob.getNavigation().stop();
            }
            return;
        }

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
        }
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void genshincraft$freezeTravelLock(Vec3 travelVector, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (genshincraft$isFrozenStatue(self)) {
            self.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
            return;
        }
        if (genshincraft$isBurstAnimationLocked(self) || genshincraft$isElectroStunned(self)) {
            Vec3 cur = self.getDeltaMovement();
            self.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            ci.cancel();
        }
    }
}
