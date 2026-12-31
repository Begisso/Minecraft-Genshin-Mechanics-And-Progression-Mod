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
import net.minecraft.world.InteractionHand;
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
public abstract class LivingEntityMixin extends Entity {

    protected LivingEntityMixin(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.Level level) {
        super(type, level);
    }

    @org.spongepowered.asm.mixin.Shadow
    protected int fallFlyTicks;

    @org.spongepowered.asm.mixin.Shadow
    protected abstract boolean canGlide();

    @Unique
    private static com.genshincraft.element.MobElementalDamageRules.MobAttackProfile genshincraft$classifyIncoming(DamageSource source) {
        return com.genshincraft.element.MobElementalDamageRules.classifyDamageSource(source);
    }

    @Unique
    private static Element genshincraft$resolveEffectiveIncomingElement(DamageSource source) {
        Element internalEl = ElementalCombatEngine.getCurrentInternalHitElement();
        if (internalEl != null) {
            return internalEl;
        }
        Element el = genshincraft$classifyIncoming(source).element();
        if (source.getEntity() instanceof LivingEntity attackerEntity && !(attackerEntity instanceof ServerPlayer)) {
            AuraState atkAura = GenshinAttachments.getAuraIfPresent(attackerEntity);
            if (atkAura != null && atkAura.isDisrupted()) {
                return Element.CRYO;
            }
        }
        return el;
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void genshincraft$counterGuardImmortal(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)) {
            // Photo + Cryo (Luminescence):
            // - Luminescent attacker CANNOT deal damage.
            // - Luminescent target STILL allows elemental applications & reactions, is immune to direct/non-transformative DMG,
            //   and takes ONLY Transformative reaction DMG (+50%)!
            if (source.getEntity() instanceof LivingEntity attacker) {
                AuraState atkAura = GenshinAttachments.getAuraIfPresent(attacker);
                if (atkAura != null && atkAura.isLuminescent()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
            AuraState selfAura = GenshinAttachments.getAuraIfPresent(self);
            if (selfAura != null && selfAura.isLuminescent()) {
                if (!ElementalCombatEngine.isInternalTransformativeReactionDamage()) {
                    // Still allow Aspect swords, Elemental Arrows, and elemental mob/env hits to apply their aura & trigger reactions!
                    if (!ElementalCombatEngine.isInternalGenshinDamage()) {
                        com.genshincraft.enchantment.ElementalEnchantments.processEnchantedDamageHit(level, source, self, amount);
                        LivingEntity causer = source.getEntity() instanceof LivingEntity le ? le : null;
                        if (!(causer instanceof ServerPlayer) && !(causer instanceof com.genshincraft.entity.ReplicaEntity)) {
                            var profile = genshincraft$classifyIncoming(source);
                            Element incomingEl = profile.element();
                            if (incomingEl != Element.PHYSICAL) {
                                int srcLv = causer != null ? ElementalCombatEngine.estimateMobLevel(causer) : 30;
                                String icdKey = "ext_" + incomingEl.id() + "_" + (causer != null ? causer.getId() : "env");
                                ElementalCombatEngine.applyExternalElement(level, self, causer, incomingEl, 1.0f, srcLv, icdKey);
                            }
                        }
                    }
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
        if (self instanceof ServerPlayer sp
                && !source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && !source.is(DamageTypes.GENERIC_KILL)) {
            var pData = GenshinAttachments.getPlayerData(sp);
            if (pData.keqingUltDarkSkyTicks > 0) {
                // Keqing Q Starward Sword: completely invisible & invulnerable during her slash flurry!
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
    private float genshincraft$preprocessIncomingDamage(float amount, ServerLevel level, DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (amount <= 0f) return amount;
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return amount;

        // 20-second combat swap lock whenever a Survival/Adventure player TAKES or DEALS damage (never in Creative!)
        if (self instanceof ServerPlayer sp && !sp.isCreative()) {
            GenshinAttachments.getPlayerData(sp).triggerCombatSwapLock();
        }
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != self && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }

        var profile = genshincraft$classifyIncoming(source);
        Element incomingEl = profile.element();

        // Abyssal Domain Empowered Arena Mobs (10×) & Weekly Abyssal Moon Mobs (2×): scale non-direct (ranged/magic/arrow/potion/fireball) damage too!
        if (source.getEntity() instanceof LivingEntity rangedAttacker && !source.isDirect()) {
            if (com.genshincraft.world.AbyssalDomainManager.isArenaMob(rangedAttacker)) {
                amount *= (float) com.genshincraft.world.AbyssalDomainManager.MOB_STAT_MULTIPLIER;
            } else if (com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonMob(rangedAttacker)) {
                amount *= (float) com.genshincraft.world.AbyssalMoonManager.HOSTILE_DMG_MULTIPLIER;
            }
        }

        // Abyss + Cryo (Disrupt) on ATTACKER: deals +100% more damage AND converts ALL damage to Cryo!
        if (source.getEntity() instanceof LivingEntity attackerEntity && !(attackerEntity instanceof ServerPlayer)) {
            AuraState atkAura = GenshinAttachments.getAuraIfPresent(attackerEntity);
            if (atkAura != null && atkAura.isDisrupted()) {
                amount *= 2.0f;
                incomingEl = Element.CRYO;
            }
        }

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
            com.genshincraft.enchantment.GenshinCustomEnchantments.onShieldBlockedHit(level, sp, blocking, source);
        }

        // Apply Mob Elemental Damage Types (including Photo, Abyss, Wither Boss/Skeleton Wither reaction, Creeper Overload!)
        // Skip ReplicaEntity here because ReplicaEntity.dealReplicaHit applies its own exact character/Hydro element cleanly (and never triggers Replica!)
        LivingEntity causer = source.getEntity() instanceof LivingEntity le ? le : null;
        // Apply Melee Elemental Aspect, Bow Elemental Arrow, AND Custom Combat Enchantments!
        if (!blockedByShield) {
            amount = com.genshincraft.enchantment.ElementalEnchantments.processEnchantedDamageHit(level, source, self, amount);
            amount = com.genshincraft.enchantment.GenshinCustomEnchantments.processCombatHit(level, source, self, amount);
        }
        if (!(causer instanceof ServerPlayer) && !(causer instanceof com.genshincraft.entity.ReplicaEntity) && !blockedByShield) {
            if (profile.kind() == com.genshincraft.element.MobElementalDamageRules.AttackKind.WITHER_REACTION) {
                // Wither & Wither Skeleton deal Wither reaction damage directly!
                AuraState targetAura = GenshinAttachments.getAura(self);
                int srcLv = causer != null ? ElementalCombatEngine.estimateMobLevel(causer) : 60;
                targetAura.startWither(ReactionCalculator.WITHER_DURATION_TICKS, srcLv, 0.0, null);
                com.genshincraft.network.GenshinNetworking.broadcastPopup(level,
                        self.getX(), self.getY() + self.getBbHeight() + 0.85, self.getZ(),
                        "WITHER", com.genshincraft.element.ReactionType.WITHER.argbColor(), false, true);
                ElementalCombatEngine.syncEntityAura(level, self, targetAura);
            } else if (profile.kind() == com.genshincraft.element.MobElementalDamageRules.AttackKind.OVERLOAD_REACTION) {
                // Creeper deals Overload damage directly!
                ElementalCombatEngine.applyOverloadKnockback(level, self, causer,
                        causer != null ? causer.position() : self.position());
                com.genshincraft.network.GenshinNetworking.broadcastPopup(level,
                        self.getX(), self.getY() + self.getBbHeight() + 0.9, self.getZ(),
                        "OVERLOADED", com.genshincraft.element.ReactionType.OVERLOADED.argbColor(), true, true);
                GenshinSounds.playReaction(level, self.position(), com.genshincraft.element.ReactionType.OVERLOADED, Element.PYRO);
            } else if (incomingEl != Element.PHYSICAL) {
                int srcLv = causer != null ? ElementalCombatEngine.estimateMobLevel(causer) : 30;
                String icdKey = "ext_" + incomingEl.id() + "_" + (causer != null ? causer.getId() : "env");
                ReactionCalculator.ApplicationResult appRes = ElementalCombatEngine.applyExternalElement(
                        level, self, causer, incomingEl, 1.0f, srcLv, icdKey);
                if (incomingEl == Element.ABYSS || incomingEl == Element.ELECTRO) {
                    com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                            level, causer, self, srcLv, 0.0, 0.0);
                }
                double amp = appRes.totalAmplifyingMultiplier();
                if (amp > 1.0) {
                    amount *= (float) Math.min(1.75, 1.0 + (amp - 1.0) * 0.75);
                }
            }
        }

        // Local Legend mechanics hook (Cocijo 34-hit Electro Reflection Shield, He Never Dies Charge Interrupt, & 1-week timer reset!)
        if (com.genshincraft.world.LocalLegendManager.isLocalLegend(self)) {
            boolean blunt = causer != null && causer.getMainHandItem().is(net.minecraft.tags.ItemTags.AXES);
            com.genshincraft.world.LocalLegendManager.onLegendDamaged(level, self, causer, incomingEl, blunt);
        }
        // Reset a Local Legend's independent 1-week despawn timer whenever it deals damage to a player!
        if (self instanceof ServerPlayer spVictim && causer != null && com.genshincraft.world.LocalLegendManager.isLocalLegend(causer)) {
            com.genshincraft.world.LocalLegendManager.onLegendDealtDamageToPlayer(level, causer, spVictim);
        }

        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        // Apply Photo/Abyss vulnerability multipliers & Defender Artifact Elemental RES on non-Genshin vanilla/mob hits too!
        if (aura != null && !(causer instanceof ServerPlayer)) {
            amount *= (float) aura.getPurifyDmgMultiplier(incomingEl);
            amount *= (float) aura.getUltravioletElementalDmgMultiplier(incomingEl);
            if (aura.isDisrupted()) amount *= 1.60f;
            if (self instanceof ServerPlayer spDef && incomingEl != Element.PHYSICAL) {
                double defRes = ElementalCombatEngine.computePlayerDefenseRes(spDef, incomingEl);
                if (defRes > 0.0) {
                    amount *= (float) ElementalCombatEngine.computeResMultiplier(defRes, 0.0);
                }
            }
            aura.recordPhotosynthesisDamage(amount);
        }
        // Let Minecraft's Armor, Armor Toughness, Resistance, and Protection enchantments mitigate incoming damage
        // BEFORE Genshin Kit Damage Reduction and Genshin Shields absorb it (matching Genshin DEF -> DR -> Shield order)!
        return amount;
    }

    /**
     * Runs right AFTER Minecraft's {@code getDamageAfterArmorAbsorb} (Armor + Toughness) and
     * {@code getDamageAfterMagicAbsorb} (Resistance + Protection / Fire / Blast / Projectile Protection / Feather Falling)
     * inside BOTH {@code LivingEntity.actuallyHurt} and {@code Player.actuallyHurt}, BEFORE vanilla Absorption & HP loss!
     * Just like Genshin Impact's DEF & DMG Reduction applying before shields, your Minecraft Armor & Protection
     * enchantments now reduce damage BEFORE Genshin shields absorb it (with zero double-mitigation on overflow!).
     */
    @Inject(method = "getDamageAfterMagicAbsorb", at = @At("RETURN"), cancellable = true)
    private void genshincraft$applyKitDrAndShieldPostArmor(DamageSource source, float originalAmount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self.level() instanceof ServerLevel level)) return;
        float amount = cir.getReturnValue();
        if (amount <= 0f) return;
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return;

        Element incomingEl = genshincraft$resolveEffectiveIncomingElement(source);

        // 1. Genshin Kit Damage Reductions BEFORE shields (authentic Genshin order: Armor/DEF -> Enchantments -> Kit DR -> Shield!)
        boolean hasDehyaSanctum = false;
        if (self instanceof ServerPlayer sp) {
            var pDataDr = GenshinAttachments.getPlayerData(sp);
            // Authentic Clorinde C6 (And So Shall I Never Despair): -80% incoming DMG during Night Vigil!
            var actDr = pDataDr.getActiveCharacter();
            if (actDr != null && "clorinde".equals(actDr.characterId) && actDr.constellation >= 6 && actDr.infusionTicks > 0) {
                amount *= 0.20f;
            }
            if (pDataDr.xingqiuSkillSwordTicks > 0 || pDataDr.xingqiuRaincutterTicks > 0) {
                amount *= 0.70f; // Authentic 30% Rain Sword Damage Reduction!
            }
            boolean hasBeidouQ = false;
            for (var dep : pDataDr.deployables) {
                if ("beidou".equals(dep.ownerCharId) && "coordinated".equals(dep.kind) && dep.remainingTicks > 0) hasBeidouQ = true;
                if ("dehya".equals(dep.ownerCharId) && dep.remainingTicks > 0) hasDehyaSanctum = true;
            }
            if (hasBeidouQ) {
                amount *= 0.75f; // Authentic 25% Stormbreaker Damage Reduction!
            }
            if (pDataDr.isInParty("jean") && com.genshincraft.world.ElementalConstructAndProjectileManager.hasActiveFieldNear(
                    level, sp.getUUID(), com.genshincraft.network.GenshinNetworking.ZONE_JEAN_DANDELION_FIELD, sp.position(), 8.0)) {
                var jean = pDataDr.roster.get("jean");
                if (jean != null && jean.constellation >= 6) amount *= 0.65f; // Jean C6 -35% incoming DMG in Dandelion Field!
            }
            if (incomingEl == Element.PYRO && (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE))
                    && pDataDr.isInParty("emilie")) {
                var emi = pDataDr.roster.get("emilie");
                if (emi != null && emi.hasA1Passive()) amount *= 0.15f; // Emilie A1 -85% Burning DMG!
            }
        }

        // 2. Genshin Shield Absorption (benefits from Armor, Protection enchantments, Resistance, Kit DR, Shield Strength & 250% matching Element!)
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.hasShield() && amount > 0f) {
            String prevShieldOwner = aura.getShieldOwnerCharId();
            float beforeShield = aura.getShieldHp();
            double shieldStr = (self instanceof ServerPlayer spDef)
                    ? ElementalCombatEngine.computePlayerShieldStrength(spDef)
                    : 0.0;
            float leftover;
            if (shieldStr > 0.001) {
                float scaledIn = (float) (amount / (1.0 + shieldStr));
                float scaledLeft = aura.absorbShieldDamage(scaledIn, incomingEl);
                leftover = (float) (scaledLeft * (1.0 + shieldStr));
            } else if (aura.hasShield() && com.genshincraft.world.LocalLegendManager.isLocalLegend(self)) {
                // Elemental counter effectiveness on Local Legend shields (Hydro vs Pyro, Pyro vs Cryo, Dendro/Cryo vs Hydro, Geo/Plunge vs Geo, Photo <-> Abyss!)
                boolean isBlunt = source.getEntity() instanceof LivingEntity atk && (atk.getMainHandItem().is(net.minecraft.tags.ItemTags.AXES) || !atk.onGround());
                float counterMult = com.genshincraft.world.LocalLegendManager.computeElementalShieldDamageMultiplier(
                        aura.getShieldElement(), incomingEl, isBlunt);
                float scaledIn = amount * counterMult;
                float beforeMobSh = aura.getShieldHp();
                float leftScaled = aura.absorbShieldDamage(scaledIn, incomingEl);
                leftover = counterMult > 0.01f ? (leftScaled / counterMult) : leftScaled;
                if (Math.abs(beforeMobSh - aura.getShieldHp()) > 0.5f || !aura.hasShield()) {
                    ElementalCombatEngine.syncEntityAura(level, self, aura);
                    if (!aura.hasShield()) {
                        com.genshincraft.world.LocalLegendManager.onLegendShieldBroken(level, self, source.getEntity() instanceof LivingEntity le ? le : null);
                    }
                }
            } else {
                leftover = aura.absorbShieldDamage(amount, incomingEl);
                if (!(self instanceof ServerPlayer)) {
                    ElementalCombatEngine.syncEntityAura(level, self, aura);
                }
            }
            float absorbed = Math.max(0f, beforeShield - aura.getShieldHp());
            if (self instanceof ServerPlayer sp) {
                var pDataShd = GenshinAttachments.getPlayerData(sp);
                // Authentic Zhongli A1 (Resonant Waves) + C6 (Chrysos: 40% absorbed damage heals active character)!
                if ("zhongli".equals(prevShieldOwner) && absorbed > 0.05f && pDataShd.isInParty("zhongli")) {
                    var zl = pDataShd.roster.get("zhongli");
                    if (zl != null && zl.constellation >= 6) {
                        var active = pDataShd.getActiveCharacter();
                        float healCap = (float) (pDataShd.computeStats(active).maxHp() * 0.08);
                        PartyManager.healCharacter(sp, active, Math.min(healCap, absorbed * 0.40f), false);
                    }
                }
                // Authentic Noelle C4 (To Be Cleaned): 400% ATK Geo explosion when Breastplate breaks!
                if (!aura.hasShield() && "noelle".equals(prevShieldOwner) && pDataShd.isInParty("noelle")) {
                    var noe = pDataShd.roster.get("noelle");
                    if (noe != null && noe.constellation >= 4) {
                        var nSt = pDataShd.computeStats(noe);
                        com.genshincraft.character.AbilityVfxEngine.playShockwave(level, sp.getX(), sp.getY() + 0.3, sp.getZ(), Element.GEO, 5.2f, 0.48f);
                        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(5.2, 3.5, 5.2),
                                e -> ElementalCombatEngine.canAffectEntity(sp, e))) {
                            ElementalCombatEngine.dealElementalHit(level, sp, near, noe, nSt, Element.GEO,
                                    nSt.totalAtk(), 3.20, 1.0, 2.0f, "noelle_c4_break", true, false, false, true);
                        }
                        com.genshincraft.network.GenshinNetworking.broadcastPopup(level, sp.getX(), sp.getY() + 2.2, sp.getZ(),
                                "★ NOELLE C4: BREASTPLATE BLAST!", Element.GEO.argbColor(), true, true);
                    }
                }
                // Authentic Thoma C1 (A Comrade's Duty): taking a hit while protected by Blazing Barrier cuts Thoma's E & Q CD by 3s (20s ICD)!
                if ("thoma".equals(prevShieldOwner) && absorbed > 0.05f && pDataShd.isInParty("thoma")
                        && !pDataShd.gcsim.hasStatus("thoma_c1_icd")) {
                    var thoma = pDataShd.roster.get("thoma");
                    if (thoma != null && thoma.constellation >= 1) {
                        pDataShd.gcsim.setStatus("thoma_c1_icd", "thoma", 400);
                        thoma.skillCooldownTicks = Math.max(0, thoma.skillCooldownTicks - 60);
                        thoma.burstCooldownTicks = Math.max(0, thoma.burstCooldownTicks - 60);
                    }
                }
                // Authentic Kachina C6 (This Time, I've Gotta Win): shield break triggers 200% DEF Geo AoE (5s ICD)!
                if (!aura.hasShield() && pDataShd.isInParty("kachina") && !pDataShd.gcsim.hasStatus("kachina_c6_icd")) {
                    var kach = pDataShd.roster.get("kachina");
                    if (kach != null && kach.constellation >= 6) {
                        pDataShd.gcsim.setStatus("kachina_c6_icd", "kachina", 100);
                        var kSt = pDataShd.computeStats(kach);
                        com.genshincraft.character.AbilityVfxEngine.playShockwave(level, sp.getX(), sp.getY() + 0.3, sp.getZ(), Element.GEO, 4.8f, 0.42f);
                        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(5.0, 3.0, 5.0),
                                e -> ElementalCombatEngine.canAffectEntity(sp, e))) {
                            ElementalCombatEngine.dealElementalHit(level, sp, near, kach, kSt, Element.GEO,
                                    kSt.totalDef(), 2.00, 1.0, 1.0f, "kachina_c6_break", true, false, false, true);
                        }
                    }
                }
                PartyManager.syncToClientThrottled(sp, 5);
            }
            amount = leftover;
        }

        // 2B. Local Legend Void Ward & Nod-Krai Wild Hunt Gray Max-HP (Grief-Stricken) damage interception!
        if (amount > 0f && com.genshincraft.world.LocalLegendManager.isLocalLegend(self)) {
            amount = com.genshincraft.world.LocalLegendManager.interceptWildHuntAndWardDamage(level, self, source, amount);
        }

        // 3. Unshielded HP-loss effects (Dehya Redmane 50% mitigation, HP-decrease hooks, Noelle A1 auto-shield)!
        if (self instanceof ServerPlayer sp && amount > 0f) {
            var pData = GenshinAttachments.getPlayerData(sp);
            if (hasDehyaSanctum && pData.isInParty("dehya")) {
                float mitigated = amount * 0.50f;
                amount -= mitigated;
                pData.dehyaRedmanePool += mitigated; // Deferred Redmane's Blood damage over 10s!
            }
            com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(pData, pData.getActiveCharacter());
            // Authentic Noelle A1 (Devotion): auto-grants 400% DEF Geo shield when active ally drops <30% HP (60s CD)!
            if (sp.getHealth() - amount <= sp.getMaxHealth() * 0.30f && pData.noelleA1CdTicks <= 0 && pData.isInParty("noelle")) {
                var noe = pData.roster.get("noelle");
                if (noe != null && noe.hasA1Passive()) {
                    pData.noelleA1CdTicks = 1200; // 60s CD
                    var nSt = pData.computeStats(noe);
                    float devShd = (float) (10.0 + nSt.totalDef() * 1.45);
                    GenshinAttachments.getAura(sp).grantShield(Element.GEO, devShd, 400, "noelle");
                    com.genshincraft.network.GenshinNetworking.broadcastPopup(level, sp.getX(), sp.getY() + 2.2, sp.getZ(),
                            "✦ NOELLE A1: DEVOTION SHIELD!", Element.GEO.argbColor(), true, true);
                    PartyManager.syncToClient(sp);
                }
            }
        }
        cir.setReturnValue(amount);
    }

    /** Triggers GenshinCraft's 9 Elemental Thorns armor enchantments whenever an attack connects (even onto a shield!). */
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void genshincraft$triggerElementalThorns(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue())) return;
        LivingEntity self = (LivingEntity) (Object) this;
        com.genshincraft.enchantment.ElementalEnchantments.processElementalThornsRetaliation(level, self, source);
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

    /**
     * Lethal-hit priority order:
     * 1) Free kit self-survivals (Hu Tao C6, Kuki C6, off-field Barbara C6) run FIRST so a consumable Totem isn't wasted.
     * 2) Vanilla Totem of Undying in hand (mainhand/offhand) runs NEXT — saving ANY active character before KO/auto-swap!
     * 3) If no Totem popped, KO active character and auto-swap to the next alive teammate (or die if all 4 are down).
     */
    @Inject(method = "checkTotemDeathProtection", at = @At("HEAD"), cancellable = true)
    private void genshincraft$freeKitReviveBeforeTotem(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayer sp && !source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)) {
            if (PartyManager.tryFreeKitSaveBeforeTotem(sp)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "checkTotemDeathProtection", at = @At("RETURN"), cancellable = true)
    private void genshincraft$totemSaveOrKoAutoSwap(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ServerPlayer sp)) return;
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            // Vanilla Totem of Undying popped and saved the active character from being KO'd!
            PartyManager.onVanillaTotemSavedActiveCharacter(sp);
            return;
        }
        if (!source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)) {
            if (PartyManager.handlePotentialKo(sp)) {
                cir.setReturnValue(true);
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
        boolean stunned = !frozen && genshincraft$isElectroStunned(self);

        if (frozen) {
            self.setDeltaMovement(Vec3.ZERO);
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

    @Inject(method = "startUsingItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockStartUsingItemWhileFrozen(InteractionHand hand, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (genshincraft$isFrozenStatue(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "updatingUsingItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$haltUsingItemWhileFrozen(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (genshincraft$isFrozenStatue(self)) {
            if (self.isUsingItem()) {
                self.stopUsingItem();
            }
            ci.cancel();
        }
    }

    @Inject(
            method = "randomTeleport(DDDZLjava/util/function/Predicate;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void genshincraft$blockRandomTeleportWhileFrozen(
            double x, double y, double z, boolean showParticles,
            java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> canTeleportTo,
            CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (genshincraft$isFrozenStatue(self)) {
            cir.setReturnValue(false);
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
        if (genshincraft$isElectroStunned(self)) {
            Vec3 cur = self.getDeltaMovement();
            self.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            ci.cancel();
        }
    }

    /** Allows gliding with an unbroken Elytra equipped in GenshinCraft's dedicated Elytra slot (index 115). */
    @Inject(method = "canGlide", at = @At("RETURN"), cancellable = true)
    private void genshincraft$allowDedicatedElytraSlotGlide(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player
                && !player.onGround()
                && !player.isPassenger()
                && !player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION)
                && !player.getAbilities().flying) {
            ItemStack dedicated = player.getInventory().getItem(
                    com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
            if (com.genshincraft.inventory.ExpandedInventoryRules.isUsableElytra(dedicated)) {
                cir.setReturnValue(true);
            }
        }
    }

    /**
     * Handles player Elytra durability ticking for BOTH the dedicated Elytra slot (index 115)
     * and the Chest armor slot, applying Genshin gliding passives (Amber, Venti, Collei, Chasca, Ifa,
     * Double Anemo Resonance, and Stamina Food) directly as Elytra durability consumption reduction!
     */
    @Inject(method = "updateFallFlying", at = @At("HEAD"), cancellable = true)
    private void genshincraft$playerElytraSlotAndDurabilityPassives(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Player player)) return;

        this.checkFallDistanceAccumulation();
        if (!self.level().isClientSide()) {
            if (!this.canGlide()) {
                this.setSharedFlag(7, false);
                ci.cancel();
                return;
            }
            int nextTicks = this.fallFlyTicks + 1;
            if (nextTicks % 10 == 0) {
                if ((nextTicks / 10) % 2 == 0) {
                    double durReduction = (player instanceof ServerPlayer sp)
                            ? com.genshincraft.character.CharacterSpecialPassives.computeElytraDurabilityReduction(
                                    sp, GenshinAttachments.getPlayerData(sp))
                            : 0.0;
                    if (self.getRandom().nextDouble() >= durReduction) {
                        ItemStack dedicated = player.getInventory().getItem(
                                com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
                        if (com.genshincraft.inventory.ExpandedInventoryRules.isUsableElytra(dedicated)) {
                            dedicated.hurtAndBreak(1, self, EquipmentSlot.CHEST);
                        } else {
                            java.util.List<EquipmentSlot> validSlots = new java.util.ArrayList<>();
                            for (EquipmentSlot eq : EquipmentSlot.VALUES) {
                                ItemStack eqStack = self.getItemBySlot(eq);
                                if (LivingEntity.canGlideUsing(eqStack, eq)) {
                                    validSlots.add(eq);
                                }
                            }
                            if (!validSlots.isEmpty()) {
                                EquipmentSlot chosen = net.minecraft.util.Util.getRandom(validSlots, self.getRandom());
                                self.getItemBySlot(chosen).hurtAndBreak(1, self, chosen);
                            }
                        }
                    }
                }
                self.gameEvent(net.minecraft.world.level.gameevent.GameEvent.ELYTRA_GLIDE);
            }
        }
        ci.cancel();
    }
}
