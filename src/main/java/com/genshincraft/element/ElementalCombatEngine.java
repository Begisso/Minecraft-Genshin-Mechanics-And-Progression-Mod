package com.genshincraft.element;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.StatCalculator;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class ElementalCombatEngine {
    private static final Random RNG = new Random();
    /** Vanilla Minecraft Knockback I horizontal impulse strength (0.5). */
    public static final double OVERLOAD_KNOCKBACK_STRENGTH = 0.5;

    private ElementalCombatEngine() {}

    /** True for Bosses (Ender Dragon, Wither, Warden, Elder Guardian, or >= 150 HP boss mobs) which are immune to Freeze! Players are NOT freeze-immune (their Freeze duration is quartered instead!). */
    public static boolean isFreezeImmune(LivingEntity mob) {
        if (mob == null) return true;
        if (mob instanceof Player) return false;
        return mob instanceof EnderDragon
                || mob instanceof WitherBoss
                || mob instanceof Warden
                || mob instanceof ElderGuardian
                || mob.getMaxHealth() >= 150.0f;
    }

    /** True if {@code target} is a tamed dog (Wolf) that must never be affected by Genshin attacks or reactions. */
    public static boolean isProtectedTamedDog(LivingEntity target) {
        return target instanceof net.minecraft.world.entity.animal.wolf.Wolf wolf && wolf.isTame();
    }

    /** True if {@code attacker} is allowed to hit {@code target} (protects tamed dogs; respects PvP rules; never self-hits). */
    public static boolean canAffectEntity(ServerPlayer attacker, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (target == attacker) return false;
        if (isProtectedTamedDog(target)) return false;
        if (target instanceof ServerPlayer other) {
            return attacker != null && attacker.canHarmPlayer(other);
        }
        return true;
    }

    /**
     * Applies Minecraft Knockback 1 (strength 0.5) from an Overload blast to {@code victim},
     * strictly exempting {@code causer} (the entity that triggered Overload) and tamed dogs.
     */
    public static void applyOverloadKnockback(ServerLevel world, LivingEntity victim, LivingEntity causer, Vec3 blastCenter) {
        if (victim == null || !victim.isAlive() || victim == causer || isProtectedTamedDog(victim)) return;
        double dx = blastCenter.x - victim.getX();
        double dz = blastCenter.z - victim.getZ();
        if (dx * dx + dz * dz < 1.0e-4 && causer != null) {
            dx = causer.getX() - victim.getX();
            dz = causer.getZ() - victim.getZ();
        }
        if (dx * dx + dz * dz < 1.0e-4) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            dx = Math.cos(ang);
            dz = Math.sin(ang);
        }
        DamageSource kbSrc = world.damageSources().explosion(causer, causer);
        victim.knockback(OVERLOAD_KNOCKBACK_STRENGTH, dx, dz, kbSrc, 0.0f);
        victim.syncVelocity = true;
    }

    /**
     * Applies a 0.25-second (5-tick) Electro-Charged microstun to any target (mob or player).
     */
    public static void applyElectroChargedMicrostun(ServerLevel world, LivingEntity target) {
        if (target == null || !target.isAlive() || isProtectedTamedDog(target)) return;
        AuraState aura = GenshinAttachments.getAura(target);
        aura.applyElectroStun(AuraState.ELECTRO_CHARGED_MICROSTUN_TICKS);
        if (!(target instanceof EnderDragon)) {
            Vec3 cur = target.getDeltaMovement();
            target.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            target.syncVelocity = true;
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setJumping(false);
            }
            if (target instanceof ServerPlayer sp) {
                sp.setSprinting(false);
            }
        }
        spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(), Element.ELECTRO, 6);
        syncEntityAura(world, target, aura);
    }

    public static double dealElementalHit(
            ServerLevel world,
            ServerPlayer attacker,
            LivingEntity target,
            CharacterInstance charInst,
            ComputedStats stats,
            Element element,
            double scalingStat,
            double motionValue,
            double talentLevelFactor,
            float gaugeUnits,
            String icdKey,
            boolean ignoreIcd,
            boolean isNormal,
            boolean isBurst,
            boolean isBlunt
    ) {
        if (target == null || !target.isAlive() || isProtectedTamedDog(target)) return 0.0;
        if (attacker != null && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }

        AuraState aura = GenshinAttachments.getAura(target);
        long nowTick = world.getGameTime();
        boolean passesIcd = aura.checkAndConsumeIcd(icdKey, nowTick, ignoreIcd);

        double reactionDmgBonus = 0.0;
        if (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) && element == Element.PYRO) reactionDmgBonus += 0.40;
        if (stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER) && element == Element.ANEMO) reactionDmgBonus += 0.60;
        if (stats.hasFourPiece(ArtifactSet.THUNDERING_FURY) && element == Element.ELECTRO) reactionDmgBonus += 0.40;
        if (stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST)) reactionDmgBonus += 0.80;

        if (element == Element.PYRO || element == Element.ELECTRO) {
            triggerNearbyDendroCores(world, attacker, target.position(), element, charInst.level, stats.em(), reactionDmgBonus);
        }

        ReactionCalculator.ApplicationResult appResult = passesIcd
                ? ReactionCalculator.applyElement(aura, element, gaugeUnits, charInst.level, stats.em(), reactionDmgBonus, isBlunt, target instanceof Player)
                : new ReactionCalculator.ApplicationResult(false, List.of());

        int targetLevel = estimateMobLevel(target);
        double defIgnore = ("raiden".equals(charInst.characterId) && isBurst && charInst.constellation >= 2) ? 0.25 : 0.0;
        if (attacker != null && aura.isQuickened()) {
            PlayerGenshinData pDataDef = GenshinAttachments.getPlayerData(attacker);
            if (pDataDef.isInParty("nahida") && pDataDef.roster.get("nahida") != null
                    && pDataDef.roster.get("nahida").constellation >= 2) {
                // Authentic Nahida C2: Quicken / Aggravate / Spread shreds enemy DEF by 30%!
                defIgnore = Math.min(0.85, defIgnore + 0.30);
            }
        }
        PlayerGenshinData pDataBridge = attacker != null ? GenshinAttachments.getPlayerData(attacker) : null;
        var gcsimKind = com.genshincraft.gcsim.GcsimCombatBridge.classifyAttack(icdKey, isNormal, isBurst);
        var gcsimHit = com.genshincraft.gcsim.GcsimCombatBridge.evaluateAllHitBonuses(
                attacker, pDataBridge, charInst, stats, target, aura, element, gcsimKind);

        double targetDefShred = aura.getTotalDefShred();
        double effectiveDefReduction = Math.min(0.90, 1.0 - (1.0 - targetDefShred) * (1.0 - Math.min(0.85, defIgnore + gcsimHit.extraDefIgnore())));

        double dmgBonus = stats.dmgBonusFor(element, isNormal, isBurst) + gcsimHit.extraDmgBonus();
        double critRate = stats.critRate() + gcsimHit.extraCritRate();
        double critDmg = stats.critDmg() + gcsimHit.extraCritDmg();

        if (stats.hasFourPiece(ArtifactSet.BLIZZARD_STRAYER)) {
            if (aura.isFrozen()) critRate += 0.40;
            else if (aura.hasAura(Element.CRYO)) critRate += 0.20;
        }
        if (stats.hasFourPiece(ArtifactSet.THUNDERSOOTHER) && aura.hasAura(Element.ELECTRO)) dmgBonus += 0.35;
        if (stats.hasFourPiece(ArtifactSet.LAVAWALKER) && aura.hasAura(Element.PYRO)) dmgBonus += 0.35;
        if (stats.hasFourPiece(ArtifactSet.UNFINISHED_REVERIE) && aura.isBurning()) dmgBonus += 0.50;

        if ("kaeya".equals(charInst.characterId) && (aura.hasAura(Element.CRYO) || aura.isFrozen())
                && (charInst.hasA4Passive() || charInst.constellation >= 1)) {
            critRate += 0.15;
        }
        if ("diluc".equals(charInst.characterId) && charInst.hasA4Passive() && appResult.totalAmplifyingMultiplier() > 1.0) {
            critDmg += 0.15;
        }

        double flatKitBonus = 0.0;
        if (attacker != null) {
            PlayerGenshinData pDataPre = GenshinAttachments.getPlayerData(attacker);
            // Shenhe Icy Quills: boosts party Cryo hits with flat ATK-scaled bonus!
            if (element == Element.CRYO && pDataPre.shenheQuillCharges > 0 && pDataPre.isInParty("shenhe")) {
                flatKitBonus += pDataPre.shenheQuillBonus;
                pDataPre.shenheQuillCharges--;
            }
            // Yun Jin Flying Cloud Flag: boosts party Normal Attacks with flat DEF-scaled bonus!
            if (isNormal && pDataPre.yunjinFlagTicks > 0 && pDataPre.isInParty("yunjin")) {
                flatKitBonus += pDataPre.yunjinFlagBonus;
            }
        }

        StatCalculator.DamageRoll roll = StatCalculator.calculateDamage(
                scalingStat, motionValue, talentLevelFactor,
                charInst.def().constellationPowerFactor(charInst.constellation),
                appResult.totalAdditiveBonus() + flatKitBonus + gcsimHit.extraFlatDmg(), dmgBonus, critRate, critDmg,
                appResult.totalAmplifyingMultiplier(), charInst.level, targetLevel,
                effectiveDefReduction, 0.10, aura.getTotalResShred(element), RNG
        );

        double finalDmg = roll.finalDamage();
        // Mob holding ANY of the 7 Elemental Shields (including vanilla Dendro Shield!) blocks until broken by counter-elements!
        if (!(target instanceof ServerPlayer)) {
            EquipmentSlot shieldSlot = ElementalShieldItem.elementOf(target.getItemBySlot(EquipmentSlot.OFFHAND)) != null
                    ? EquipmentSlot.OFFHAND
                    : (ElementalShieldItem.elementOf(target.getItemBySlot(EquipmentSlot.MAINHAND)) != null ? EquipmentSlot.MAINHAND : null);
            if (shieldSlot != null) {
                ItemStack shieldStack = target.getItemBySlot(shieldSlot);
                Element shieldEl = ElementalShieldItem.elementOf(shieldStack);
                double breakMult = ElementalShieldItem.shieldBreakMultiplier(shieldEl, element, isBlunt);
                int durLoss = Math.max(14, (int) Math.round(finalDmg * 3.8 * breakMult));
                int nextDmg = shieldStack.getDamageValue() + durLoss;
                if (nextDmg >= shieldStack.getMaxDamage()) {
                    target.setItemSlot(shieldSlot, ItemStack.EMPTY);
                    GenshinSounds.play(world, target.getX(), target.getY() + 0.7, target.getZ(),
                            GenshinSounds.COMBAT_SHIELD_BREAK, SoundSource.HOSTILE, 0.95f, 1.0f);
                    spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), shieldEl, 22);
                    GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.9, target.getZ(),
                            "★ " + shieldEl.displayName().toUpperCase() + " SHIELD BROKEN! ★", shieldEl.argbColor(), true, true);
                } else {
                    shieldStack.setDamageValue(nextDmg);
                    finalDmg *= (element == shieldEl && shieldEl != Element.GEO) ? 0.15 : (breakMult >= 3.0 ? 0.50 : 0.35);
                    GenshinSounds.playShieldBlock(world, target.position(), shieldEl, breakMult >= 3.0);
                    spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), shieldEl, 10);
                    if (breakMult >= 3.0) {
                        GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.7, target.getZ(),
                                "SHIELD SHRED!", shieldEl.argbColor(), false, true);
                    }
                }
            }
        }

        target.setInvulnerableTime(0);
        DamageSource source = attacker != null
                ? world.damageSources().playerAttack(attacker)
                : world.damageSources().magic();
        target.hurtServer(world, source, (float) finalDmg);
        GenshinSounds.playHitImpact(world, target.position(), charInst.def().weaponType(), roll.isCrit() || isBurst);
        if (pDataBridge != null) {
            com.genshincraft.gcsim.GcsimCombatBridge.onHitLanded(
                    world, attacker, pDataBridge, charInst, stats, target, aura, element, gcsimKind, roll.isCrit());
        }

        spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), element, 8);
        String dmgLabel = String.format("%.1f%s", roll.finalDamage(), roll.isCrit() ? "!" : "");
        GenshinNetworking.broadcastPopup(world,
                target.getX() + (RNG.nextDouble() - 0.5) * 0.6,
                target.getY() + target.getBbHeight() + 0.35,
                target.getZ() + (RNG.nextDouble() - 0.5) * 0.6,
                dmgLabel, element.argbColor(), roll.isCrit(), false);

        if (element == Element.GEO && attacker != null && gaugeUnits >= 0.5f) {
            double geoOreRadius = isBurst ? 3.6 : (gaugeUnits >= 1.5f ? 2.6 : 1.8);
            ElementalOreBreaker.breakOresInSphere(world, attacker, target.position().add(0, 0.5, 0), geoOreRadius, gaugeUnits);
        }

        if (!appResult.reactions().isEmpty()) {
            PlayerGenshinData pData = attacker != null ? GenshinAttachments.getPlayerData(attacker) : null;
            if (pData != null) {
                com.genshincraft.character.CharacterSpecialPassives.applyReactionSpecialPassives(pData, aura, element, null);
                for (ReactionCalculator.ReactionOutcome r : appResult.reactions()) {
                    com.genshincraft.character.CharacterSpecialPassives.applyReactionSpecialPassives(pData, aura, element, r.type());
                    boolean isLunarRx = (r.type() == ReactionType.BLOOM && hasLunarBloomEnabler(pData))
                            || (r.type() == ReactionType.ELECTRO_CHARGED && pData.hasLunarChargedEnabler())
                            || (r.type() == ReactionType.CRYSTALLIZE && r.swirledOrShardElement() == Element.HYDRO && pData.hasLunarCrystallizeEnabler());
                    com.genshincraft.gcsim.GcsimCombatBridge.onReaction(
                            world, attacker, pData, charInst, stats, aura, r.type(), element, r.swirledOrShardElement(), isLunarRx);
                    handleReactionEffects(world, attacker, pData, charInst, stats, target, aura, r, gaugeUnits);
                }
            } else {
                for (ReactionCalculator.ReactionOutcome r : appResult.reactions()) {
                    handleReactionEffects(world, attacker, null, charInst, stats, target, aura, r, gaugeUnits);
                }
            }
            if (aura.hasSeedOfSkandha() && attacker != null && pData != null && pData.isInParty("nahida")
                    && pData.nahidaTriKarmaCooldownTicks <= 0) {
                pData.nahidaTriKarmaCooldownTicks = 45; // ~2.25s authentic Tri-Karma Purification trigger interval
                CharacterInstance nahida = pData.roster.get("nahida");
                ComputedStats nStats = pData.computeStats(nahida);
                double triKarma = (nStats.totalAtk() * 1.40 + nStats.em() * 0.022) * 0.35;
                // Seed of Skandha links ALL marked enemies within 16 blocks to receive simultaneous Tri-Karma Purification + glowing green tethers!
                AABB linkBox = target.getBoundingBox().inflate(16.0, 6.0, 16.0);
                List<LivingEntity> linkedMobs = world.getEntitiesOfClass(LivingEntity.class, linkBox,
                        e -> e.isAlive() && !(e instanceof ServerPlayer) && !isProtectedTamedDog(e) && GenshinAttachments.getAura(e).hasSeedOfSkandha());
                for (LivingEntity linked : linkedMobs) {
                    dealRawReactionDamage(world, attacker, linked, triKarma, Element.DENDRO, ReactionType.SPREAD);
                    spawnElementParticles(world, linked.getX(), linked.getY() + 1.0, linked.getZ(), Element.DENDRO, 10);
                    if (linked != target) {
                        Vec3 from = target.position().add(0, target.getBbHeight() * 0.55, 0);
                        Vec3 diff = linked.position().add(0, linked.getBbHeight() * 0.55, 0).subtract(from);
                        float tYaw = (float) Math.atan2(-diff.x, diff.z);
                        float tPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                                from.x, from.y, from.z, tYaw, tPitch,
                                (float) Math.max(1.0, diff.length()), 0.36f, 0x8CFF48, 1);
                    }
                }
            }
            if (pData != null && element == Element.PYRO && pData.isInParty("mavuika") && pData.roster.get("mavuika").hasA1Passive()) {
                pData.mavuikaBuffTicks = Math.max(pData.mavuikaBuffTicks, 200);
            }
        }

        // Qiqi Fortune-Preserving Talisman: hitting a marked enemy heals the attacking active character!
        if (attacker != null && aura.hasQiqiTalisman()) {
            PlayerGenshinData pDataTalisman = GenshinAttachments.getPlayerData(attacker);
            if (pDataTalisman.isInParty("qiqi")) {
                CharacterInstance qiqi = pDataTalisman.roster.get("qiqi");
                ComputedStats qSt = pDataTalisman.computeStats(qiqi);
                float talismanHeal = (float) (1.6 + qSt.totalAtk() * 0.24) * (float) (1.0 + qSt.healingBonus());
                com.genshincraft.party.PartyManager.healCharacter(attacker, pDataTalisman.getActiveCharacter(), talismanHeal, false);
                world.sendParticles(ParticleTypes.HEART, attacker.getX(), attacker.getY() + 1.4, attacker.getZ(), 3, 0.35, 0.25, 0.35, 0.02);
            }
        }

        // Escoffier Hydro+Cryo passive also triggers directly on Hydro/Cryo hits even without a reaction!
        if (attacker != null && (element == Element.HYDRO || element == Element.CRYO)) {
            PlayerGenshinData pDataHit = GenshinAttachments.getPlayerData(attacker);
            com.genshincraft.character.CharacterSpecialPassives.applyReactionSpecialPassives(pDataHit, aura, element, null);
        }

        syncEntityAura(world, target, aura);
        return roll.finalDamage();
    }

    public static void triggerNearbyDendroCores(ServerLevel world, ServerPlayer attacker, Vec3 center,
                                                Element triggerElement, int level, double em, double reactionBonus) {
        triggerNearbyDendroCores(world, attacker, center, triggerElement, 4.8, level, em, reactionBonus);
    }

    /** Triggers Burgeon (Pyro) or Hyperbloom (Electro) on any eligible Dendro Core within {@code radius} blocks of {@code center}! */
    public static void triggerNearbyDendroCores(ServerLevel world, ServerPlayer attacker, Vec3 center,
                                                Element triggerElement, double radius, int level, double em, double reactionBonus) {
        if (world == null || center == null || (triggerElement != Element.PYRO && triggerElement != Element.ELECTRO)) return;
        double r = Math.max(1.5, radius);
        AABB box = AABB.ofSize(center, r * 2.0, 5.0, r * 2.0);
        List<DendroCoreEntity> cores = world.getEntitiesOfClass(DendroCoreEntity.class, box, DendroCoreEntity::isAlive);
        double rSq = r * r;
        for (DendroCoreEntity core : cores) {
            double dx = core.getX() - center.x;
            double dz = core.getZ() - center.z;
            if (dx * dx + dz * dz > rSq) continue;
            if (triggerElement == Element.PYRO) {
                core.triggerBurgeon(world, attacker, level, em, reactionBonus);
            } else if (triggerElement == Element.ELECTRO) {
                core.triggerHyperbloom(world, attacker, level, em, reactionBonus);
            }
        }
    }

    private static void handleReactionEffects(
            ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
            CharacterInstance charInst, ComputedStats stats, LivingEntity target,
            AuraState targetAura, ReactionCalculator.ReactionOutcome r, float triggerGauge
    ) {
        if (!(r.type() == ReactionType.FROZEN && isFreezeImmune(target))) {
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 0.85, target.getZ(),
                    r.type().displayName().toUpperCase(), r.type().argbColor(), false, true);
            GenshinSounds.playReaction(world, target.position(), r.type(), r.swirledOrShardElement());
        }

        switch (r.type()) {
            case OVERLOADED -> {
                AABB aoe = target.getBoundingBox().inflate(4.0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                        e -> e.isAlive() && (e == target || canAffectEntity(attacker, e)))) {
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), Element.PYRO, ReactionType.OVERLOADED);
                    applyOverloadKnockback(world, mob, attacker, target.position());
                }
                if (attacker != null) {
                    ElementalOreBreaker.breakOresInSphere(world, attacker, target.position().add(0, 0.5, 0), 3.4, Math.max(1.0f, triggerGauge));
                }
                world.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.6, target.getZ(), 2, 0.4, 0.3, 0.4, 0.02);
            }
            case SUPERCONDUCT -> {
                AABB aoe = target.getBoundingBox().inflate(4.0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                        e -> e.isAlive() && (e == target || canAffectEntity(attacker, e)))) {
                    GenshinAttachments.getAura(mob).applySuperconduct(240);
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), Element.CRYO, ReactionType.SUPERCONDUCT);
                }
                spawnElementParticles(world, target.getX(), target.getY() + 0.7, target.getZ(), Element.CRYO, 14);
            }
            case ELECTRO_CHARGED -> {
                if (pData != null && pData.hasLunarChargedEnabler()) {
                    triggerLunarChargedReaction(world, attacker, pData, charInst, stats, target);
                } else {
                    dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                    applyElectroChargedMicrostun(world, target);
                    AABB chain = target.getBoundingBox().inflate(5.0);
                    for (LivingEntity other : world.getEntitiesOfClass(LivingEntity.class, chain,
                            e -> e != target && e.isAlive() && canAffectEntity(attacker, e) && GenshinAttachments.getAura(e).hasAura(Element.HYDRO))) {
                        dealRawReactionDamage(world, attacker, other, r.transformativeDamage() * 0.85, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                        applyElectroChargedMicrostun(world, other);
                    }
                }
            }
            case SWIRL -> {
                Element swirled = r.swirledOrShardElement();
                if ("traveler_anemo".equals(charInst.characterId)) {
                    if (charInst.hasA1Passive()) targetAura.applyNamedResShred("trav_anemo_a1", swirled, 0.15, 160);
                    if (charInst.hasA4Passive() && pData != null) {
                        pData.travelerEmBuffTicks = 160;
                        charInst.currentHp = Math.min((float) stats.maxHp(), charInst.currentHp + (float) (stats.maxHp() * 0.04));
                    }
                }
                // Kazuha A4 (Poetics of Fuubutsu): Swirl grants party Elemental DMG Bonus scaling with Kazuha EM!
                if ("kazuha".equals(charInst.characterId) && charInst.hasA4Passive() && pData != null) {
                    pData.kazuhaDmgBonusTicks = 160;
                    pData.kazuhaDmgBonus = Math.min(0.40, stats.em() * 0.0004);
                }
                // Sucrose A1/A4: Swirl shares +50 EM (+20% Sucrose EM at A4) with the whole party!
                if ("sucrose".equals(charInst.characterId) && pData != null) {
                    pData.sucroseEmShareTicks = 160;
                    pData.sucroseEmShare = 50.0 + (charInst.hasA4Passive() ? stats.em() * 0.20 : 0.0);
                }
                AABB spread = target.getBoundingBox().inflate(5.0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, spread,
                        e -> e.isAlive() && (e == target || canAffectEntity(attacker, e)))) {
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), swirled, ReactionType.SWIRL);
                    if (mob != target) {
                        AuraState otherAura = GenshinAttachments.getAura(mob);
                        ReactionCalculator.applyElement(otherAura, swirled, 1.0f, charInst.level, stats.em(), 0.0, false, mob instanceof Player);
                        syncEntityAura(world, mob, otherAura);
                    }
                }
                if (swirled == Element.PYRO || swirled == Element.ELECTRO) {
                    double swBonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60
                            : (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) ? 0.40 : 0.0);
                    triggerNearbyDendroCores(world, attacker, target.position(), swirled, 5.2, charInst.level, stats.em(), swBonus);
                }
                spawnElementParticles(world, target.getX(), target.getY() + 0.8, target.getZ(), swirled, 14);
            }
            case SHATTER, BURNING -> dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), r.type().defaultDamageElement(), r.type());
            case BLOOM -> {
                List<DendroCoreEntity> existing = world.getEntitiesOfClass(DendroCoreEntity.class,
                        target.getBoundingBox().inflate(16.0), DendroCoreEntity::isAlive);
                if (existing.size() >= 5) existing.get(0).discard();

                // Authentic Genshin Lunar-Bloom:
                // - Lunar-Bloom is the base reaction when a Nod-Krai enabler (Lauma / Columbina / Nefer+Nod-Krai) is in party:
                //   it generates Verdant Dew (up to 3 crescent moons) AND spawns a regular Bloom core — or Nilou's Bountiful Core
                //   if Nilou is in a strict Hydro+Dendro party (Nilou + Lauma FULLY STACK!), or Nefer's Seed of Deceit!
                boolean lunarBloomReaction = hasLunarBloomEnabler(pData);
                if (lunarBloomReaction && pData != null) {
                    boolean gainedDew = pData.grantVerdantDew();
                    // Columbina Lunar Domain A4: grants extra Verdant Dew on Lunar-Bloom inside Domain!
                    if (!gainedDew && pData.columbinaDomainTicks > 0 && pData.verdantDewStacks < 3 && pData.isInParty("columbina")) {
                        pData.verdantDewStacks = Math.min(3, pData.verdantDewStacks + 1);
                        gainedDew = true;
                    }
                    pData.notifyColumbinaLunarReaction(0);
                    GenshinNetworking.broadcastPopup(world,
                            target.getX(), target.getY() + target.getBbHeight() + 1.25, target.getZ(),
                            gainedDew ? "☽ LUNAR-BLOOM (+DEW)" : "☽ LUNAR-BLOOM", 0xFF8CFFCE, false, true);
                    world.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 0.9, target.getZ(), 6, 0.45, 0.35, 0.45, 0.04);
                    if (gainedDew && attacker != null) {
                        com.genshincraft.party.PartyManager.syncToClient(attacker);
                    }
                }

                DendroCoreEntity.BloomVariant variant = resolveBloomVariant(pData, charInst);
                double bonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60 : 0.0;

                // Authentic Bloom CRIT stacking (independent of core variant!):
                // - Nilou alone: 0% Bloom CRIT (Bountiful Cores only!)
                // - Lauma A1: +15% CRIT Rate / 100% CRIT DMG on Bloom, Bountiful, Hyperbloom, Burgeon!
                // - Nahida C2: +20% CRIT Rate / 100% CRIT DMG (STACKS with Lauma -> 35% CRIT Rate!)
                BloomCritProfile critProfile = computeBloomCritProfile(pData);
                double bloomCritRate = critProfile.critRate();
                double bloomCritDmg = critProfile.critDmg();

                if (variant == DendroCoreEntity.BloomVariant.BOUNTIFUL && pData != null && pData.isInParty("nilou")) {
                    ComputedStats nilouStats = pData.computeStats(pData.roster.get("nilou"));
                    // Nilou A4: scales Bountiful Core DMG up to +150% based on Max HP!
                    bonus += Math.min(1.50, Math.max(0.30, (nilouStats.maxHp() - 20.0) * 0.03));
                } else if (variant == DendroCoreEntity.BloomVariant.KAVEH_RUPTURE) {
                    bonus += 0.45;
                } else if (variant == DendroCoreEntity.BloomVariant.SEED_OF_DECEIT) {
                    bloomCritRate = Math.max(bloomCritRate, 0.30);
                    bloomCritDmg = Math.max(bloomCritDmg, 1.10);
                    bonus += 0.35;
                }

                DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, world);
                core.snapTo(
                        target.getX() + (RNG.nextDouble() - 0.5) * 1.4,
                        target.getY() + 0.1,
                        target.getZ() + (RNG.nextDouble() - 0.5) * 1.4, 0, 0);
                core.configure(attacker != null ? attacker.getUUID() : null, charInst.level, stats.em(),
                        variant, bonus, bloomCritRate, bloomCritDmg, false);
                world.addFreshEntity(core);
            }
            case CRYSTALLIZE -> {
                if (r.swirledOrShardElement() == Element.HYDRO && pData != null && pData.hasLunarCrystallizeEnabler()) {
                    triggerLunarCrystallizeReaction(world, attacker, pData, charInst, stats, target);
                } else {
                    CrystallizeShardEntity shard = new CrystallizeShardEntity(ModEntities.CRYSTALLIZE_SHARD, world);
                    shard.snapTo(
                            target.getX() + (RNG.nextDouble() - 0.5) * 1.8,
                            target.getY() + 0.25,
                            target.getZ() + (RNG.nextDouble() - 0.5) * 1.8, 0, 0);
                    shard.configure(r.swirledOrShardElement(), r.crystallizeShieldHp());
                    world.addFreshEntity(shard);
                }
            }
            case FROZEN -> {
                if (isFreezeImmune(target)) {
                    targetAura.clearFrozen();
                    GenshinNetworking.broadcastPopup(world,
                            target.getX(), target.getY() + target.getBbHeight() + 1.15, target.getZ(),
                            "FREEZE IMMUNE", 0xFFAADDEE, false, true);
                } else {
                    target.setDeltaMovement(Vec3.ZERO);
                    target.syncVelocity = true;
                    if (target instanceof Mob mob) {
                        mob.getNavigation().stop();
                        mob.setJumping(false);
                    }
                    spawnElementParticles(world, target.getX(), target.getY() + 0.8, target.getZ(), Element.CRYO, 18);
                }
            }
            default -> {}
        }

        if (pData != null && attacker != null && isElectroReaction(r.type()) && pData.isInParty("fischl")) {
            CharacterInstance fischl = pData.roster.get("fischl");
            boolean ozActive = pData.deployables.stream().anyMatch(d -> "turret_fischl".equals(d.kind));
            if (ozActive && fischl.hasA4Passive()) {
                ComputedStats fStats = pData.computeStats(fischl);
                dealRawReactionDamage(world, attacker, target, fStats.totalAtk() * 1.10 * 0.35, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                spawnElementParticles(world, target.getX(), target.getY() + 1.2, target.getZ(), Element.ELECTRO, 8);
            }
        }
    }

    private static boolean isElectroReaction(ReactionType type) {
        return type == ReactionType.OVERLOADED || type == ReactionType.ELECTRO_CHARGED
                || type == ReactionType.SUPERCONDUCT || type == ReactionType.QUICKEN
                || type == ReactionType.AGGRAVATE || type == ReactionType.HYPERBLOOM;
    }

    public static void dealRawReactionDamage(ServerLevel world, ServerPlayer attacker, LivingEntity target,
                                             double rawDamage, Element element, ReactionType reactionType) {
        if (target == null || !target.isAlive() || isProtectedTamedDog(target) || rawDamage <= 0.05) return;
        if (attacker != null && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }
        AuraState aura = GenshinAttachments.getAura(target);
        double netRes = 0.10 - aura.getTotalResShred(element);
        double resMult = netRes < 0 ? (1.0 - netRes / 2.0) : (1.0 - Math.min(0.75, netRes));
        double finalDmg = Math.max(0.15, rawDamage * resMult);

        target.setInvulnerableTime(0);
        DamageSource source = attacker != null
                ? world.damageSources().playerAttack(attacker)
                : world.damageSources().magic();
        target.hurtServer(world, source, (float) finalDmg);
        GenshinNetworking.broadcastPopup(world,
                target.getX() + (RNG.nextDouble() - 0.5) * 0.7,
                target.getY() + target.getBbHeight() + 0.5,
                target.getZ() + (RNG.nextDouble() - 0.5) * 0.7,
                String.format("%.1f", finalDmg), reactionType.argbColor(), false, false);
    }

    /** Exact gcsim triangle offsets for the 3 Lunar-Crystallize Moondrift Statues (scaled cleanly to MC blocks). */
    public static final double[][] MOONDRIFT_OFFSETS = {
            {0.0, 1.9},
            {1.65, -0.95},
            {-1.65, -0.95}
    };

    /** Rebalance factor for all Lunar-Charged reaction & Direct Lunar-Charged hits (3x reduction). */
    public static final double LUNAR_CHARGED_DAMAGE_MULTIPLIER = 1.0 / 3.0;

    public static double scaleLunarBaseDamage(Element element, double baseScaledValue) {
        return element == Element.ELECTRO ? (baseScaledValue * LUNAR_CHARGED_DAMAGE_MULTIPLIER) : baseScaledValue;
    }

    /**
     * Authentic gcsim Lunar Reaction / Direct Lunar Damage roll:
     * - Ignores 100% enemy DEF
     * - CAN CRIT using actor CRIT Rate & CRIT DMG (plus Columbina C6 +80% CRIT DMG inside Domain!)
     * - Scales with EM + Nod-Krai Lunar Base DMG bonuses (Ineffa ATK, Zibai DEF, Columbina HP, Lunar Domain, Zibai C2)
     */
    public static double dealLunarDamage(ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
                                         CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                         Element element, double baseScaledValue, double extraReactBonus,
                                         int popupColorArgb) {
        if (target == null || !target.isAlive() || isProtectedTamedDog(target) || baseScaledValue <= 0.02) return 0.0;
        double effectiveBase = scaleLunarBaseDamage(element, baseScaledValue);
        if (attacker != null && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }
        double em = stats != null ? stats.em() : 0.0;
        double cr = stats != null ? stats.critRate() : 0.05;
        double cd = stats != null ? stats.critDmg() : 0.50;

        double lunarBaseBonus = 0.0;
        double lunarReactBonus = extraReactBonus;
        if (pData != null && actor != null && stats != null) {
            var lunarHit = com.genshincraft.gcsim.GcsimCombatBridge.evaluateAllHitBonuses(
                    attacker, pData, actor, stats, target, GenshinAttachments.getAura(target),
                    element, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.LUNAR);
            lunarReactBonus += lunarHit.extraLunarDmg() + lunarHit.extraReactionDmg();
            cr += lunarHit.extraCritRate();
            cd += lunarHit.extraCritDmg();
        }
        if (pData != null) {
            if (pData.isInParty("columbina")) {
                CharacterInstance col = pData.roster.get("columbina");
                if (col != null) {
                    ComputedStats cSt = pData.computeStats(col);
                    lunarBaseBonus += Math.min(0.07, (cSt.maxHp() * 2.0) / 100.0 * 0.002);
                    if (pData.columbinaDomainTicks > 0) {
                        lunarReactBonus += 0.35; // Lunar Domain reaction DMG bonus!
                        if (col.constellation >= 6) cd += 0.80; // Columbina C6 +80% CRIT DMG!
                    }
                    if (col.constellation >= 1) {
                        double[] elev = {0.0, 0.015, 0.085, 0.10, 0.115, 0.13, 0.20};
                        lunarBaseBonus += elev[Math.min(6, col.constellation)];
                    }
                }
            }
            if (element == Element.ELECTRO && pData.isInParty("ineffa")) {
                CharacterInstance inef = pData.roster.get("ineffa");
                if (inef != null) {
                    ComputedStats iSt = pData.computeStats(inef);
                    lunarBaseBonus += Math.min(0.14, iSt.totalAtk() * 0.007);
                    if (inef.constellation >= 1) lunarReactBonus += Math.min(0.50, iSt.totalAtk() * 0.025);
                }
            }
            if (element == Element.GEO && pData.isInParty("zibai")) {
                CharacterInstance zb = pData.roster.get("zibai");
                if (zb != null) {
                    ComputedStats zSt = pData.computeStats(zb);
                    lunarBaseBonus += Math.min(0.14, zSt.totalDef() * 0.007);
                    if (zb.constellation >= 2 && pData.zibaiPhaseTicks > 0) lunarReactBonus += 0.30;
                }
            }
        }

        boolean isCrit = RNG.nextDouble() < Math.min(1.0, Math.max(0.0, cr));
        double critMult = isCrit ? (1.0 + cd) : 1.0;
        double emMult = 1.0 + ReactionCalculator.transformativeEmBonus(em) * 0.45 + lunarReactBonus;
        AuraState aura = GenshinAttachments.getAura(target);
        double netRes = 0.10 - aura.getTotalResShred(element);
        double resMult = netRes < 0 ? (1.0 - netRes / 2.0) : (1.0 - Math.min(0.75, netRes));

        double finalDmg = Math.max(0.15, effectiveBase * (1.0 + lunarBaseBonus) * emMult * critMult * resMult);
        target.setInvulnerableTime(0);
        DamageSource source = attacker != null
                ? world.damageSources().playerAttack(attacker)
                : world.damageSources().magic();
        target.hurtServer(world, source, (float) finalDmg);
        spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), element, 10);
        GenshinNetworking.broadcastPopup(world,
                target.getX() + (RNG.nextDouble() - 0.5) * 0.7,
                target.getY() + target.getBbHeight() + 0.55,
                target.getZ() + (RNG.nextDouble() - 0.5) * 0.7,
                String.format("%.1f%s", finalDmg, isCrit ? "!" : ""), popupColorArgb, isCrit, false);
        return finalDmg;
    }

    /**
     * Authentic gcsim Lunar-Charged reaction (Ineffa / Columbina / Flins):
     * Spawns / refreshes a hovering Thundercloud (5.5s = 110 ticks) that strikes enemies every 2.0s
     * with DEF-ignoring CRIT-capable Electro lightning!
     */
    public static void triggerLunarChargedReaction(ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
                                                   CharacterInstance actor, ComputedStats stats, LivingEntity target) {
        pData.thundercloudTicks = 110; // Authentic 5.5s Thundercloud duration!
        pData.thundercloudX = target.getX();
        pData.thundercloudY = target.getY() + target.getBbHeight() + 2.8;
        pData.thundercloudZ = target.getZ();
        pData.notifyColumbinaLunarReaction(1);

        double base = ReactionCalculator.levelMultiplier(actor.level) * 1.80;
        fireLunarThundercloudBolt(world, attacker, pData, actor, stats, target, base);
        applyElectroChargedMicrostun(world, target);
        GenshinNetworking.broadcastPopup(world,
                target.getX(), target.getY() + target.getBbHeight() + 1.25, target.getZ(),
                "⚡ LUNAR-CHARGED!", 0xFFD2A6FF, true, true);
        if (attacker != null) {
            com.genshincraft.party.PartyManager.syncToClient(attacker);
        }
    }

    public static void fireLunarThundercloudBolt(ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
                                                 CharacterInstance actor, ComputedStats stats, LivingEntity target, double baseVal) {
        double cx = pData.thundercloudX;
        double cy = pData.thundercloudY;
        double cz = pData.thundercloudZ;
        Vec3 diff = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(cx, cy, cz);
        float yaw = (float) Math.atan2(-diff.x, diff.z);
        float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.THUNDERCLOUD_BOLT,
                cx, cy, cz, yaw, pitch, (float) Math.max(2.0, diff.length()), 0.34f, 0xCFA8FF, 0);
        dealLunarDamage(world, attacker, pData, actor, stats, target, Element.ELECTRO, baseVal, 0.0, 0xFFD2A6FF);
        GenshinSounds.playReaction(world, target.position(), ReactionType.ELECTRO_CHARGED, Element.ELECTRO);
    }

    /**
     * Authentic gcsim Lunar-Crystallize reaction (Zibai / Columbina / Illuga / Linnea):
     * Summons 3 glowing Geo Moondrift Statues in a triangle (9.0s = 180 ticks); every 3 triggers fires
     * Moondrift Harmony — 3 simultaneous DEF-ignoring CRIT-capable Geo beams!
     */
    public static void triggerLunarCrystallizeReaction(ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
                                                       CharacterInstance actor, ComputedStats stats, LivingEntity target) {
        boolean firstSpawn = pData.moondriftTicks <= 0;
        pData.moondriftTicks = 180; // Authentic 9.0s construct duration!
        if (firstSpawn || target.distanceToSqr(pData.moondriftX, pData.moondriftY, pData.moondriftZ) > 12.0 * 12.0) {
            pData.moondriftX = target.getX();
            pData.moondriftY = target.getY();
            pData.moondriftZ = target.getZ();
        }
        pData.moondriftTriggerCount = Math.min(6, pData.moondriftTriggerCount + 1);
        pData.notifyColumbinaLunarReaction(2);

        // Zibai Ascendant Gleam / Lunar Phase Shift passive: +35 Radiance on Lunar-Crystallize (4s ICD, reset by Spirit Steed!)
        if (pData.zibaiPhaseTicks > 0 && pData.zibaiRadianceLcrIcdTicks <= 0) {
            pData.zibaiRadianceLcrIcdTicks = 80;
            pData.addZibaiRadiance(35f);
        }

        if (firstSpawn) {
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 1.25, target.getZ(),
                    "✦ 3 MOONDRIFT STATUES!", 0xFFFFE499, true, true);
        } else {
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 1.20, target.getZ(),
                    "✦ LUNAR-CRYSTALLIZE (" + Math.min(3, pData.moondriftTriggerCount) + "/3)", 0xFFFFE499, false, true);
        }

        // Every 3 Lunar-Crystallize triggers -> Moondrift Harmony!
        if (pData.moondriftTriggerCount >= 3 && pData.moondriftHarmonyIcdTicks <= 0) {
            pData.moondriftTriggerCount -= 3;
            pData.moondriftHarmonyIcdTicks = 12;
            triggerMoondriftHarmony(world, attacker, pData, actor, stats, target);
        }
        if (attacker != null) {
            com.genshincraft.party.PartyManager.syncToClient(attacker);
        }
    }

    /** Fires 3 simultaneous CRIT-capable Geo Moondrift Harmony beams from the 3 Geo Moondrift Statues! */
    public static void triggerMoondriftHarmony(ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
                                               CharacterInstance actor, ComputedStats stats, LivingEntity primaryTarget) {
        if (pData == null || pData.moondriftTicks <= 0) return;
        pData.moondriftTicks = 180; // Extend construct duration by 9s on Harmony per gcsim!
        if (pData.isInParty("zibai")) {
            pData.zibaiSelenicDescentTicks = 80; // Authentic Zibai A1: +60% DEF (or +550% C2) for 4s!
        }

        Vec3 center = new Vec3(pData.moondriftX, pData.moondriftY, pData.moondriftZ);
        List<LivingEntity> nearby = world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, 18.0, 8.0, 18.0),
                e -> e.isAlive() && canAffectEntity(attacker, e));
        if (nearby.isEmpty() && primaryTarget != null && primaryTarget.isAlive()) {
            nearby = List.of(primaryTarget);
        }
        if (nearby.isEmpty()) return;

        // Prefer Zibai / Geo contributor stats when computing Moondrift Harmony scaling!
        CharacterInstance beamActor = actor;
        ComputedStats beamStats = stats;
        if (pData.isInParty("zibai") && pData.roster.get("zibai") != null) {
            beamActor = pData.roster.get("zibai");
            beamStats = pData.computeStats(beamActor);
        }
        double baseBeamDmg = ReactionCalculator.levelMultiplier(beamActor.level) * 1.45
                + (beamStats != null ? beamStats.totalDef() * 0.08 : 0.0);

        int hits = 3;
        // Authentic gcsim Columbina A4: inside Lunar Domain, 33% chance per statue for an extra Moondrift strike!
        if (pData.columbinaDomainTicks > 0 && pData.isInParty("columbina") && RNG.nextDouble() < 0.33) {
            hits = 4;
        }
        for (int i = 0; i < hits; i++) {
            double[] off = MOONDRIFT_OFFSETS[i % 3];
            double sx = pData.moondriftX + off[0];
            double sy = pData.moondriftY + 1.55;
            double sz = pData.moondriftZ + off[1];
            LivingEntity hitMob = nearby.get(i % nearby.size());
            Vec3 diff = hitMob.position().add(0, hitMob.getBbHeight() * 0.55, 0).subtract(sx, sy, sz);
            float yaw = (float) Math.atan2(-diff.x, diff.z);
            float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.MOONDRIFT_BEAM,
                    sx, sy, sz, yaw, pitch, (float) Math.max(1.5, diff.length()), 0.42f, 0xFFE688, i);
            dealLunarDamage(world, attacker, pData, beamActor, beamStats, hitMob, Element.GEO, baseBeamDmg, 0.0, 0xFFFFE488);
        }
        GenshinSounds.playReaction(world, center, ReactionType.CRYSTALLIZE, Element.GEO);
        GenshinNetworking.broadcastPopup(world,
                center.x, center.y + 2.5, center.z,
                "★ MOONDRIFT HARMONY ×" + hits + "! ★", 0xFFFFEA99, true, true);
    }

    /**
     * Applies an external elemental application (from mob attacks, environmental hazards, elemental shields, or PvP)
     * onto ANY LivingEntity — including Players! Triggers authentic reactions (quartered Freeze on players,
     * 0.25s Electro-Charged microstun, Overload Knockback 1 except to causer, Vaporize/Melt/Burning/etc.).
     */
    public static ReactionCalculator.ApplicationResult applyExternalElement(
            ServerLevel world,
            LivingEntity target,
            LivingEntity causer,
            Element element,
            float gaugeUnits,
            int sourceLevel,
            String icdKey
    ) {
        if (target == null || !target.isAlive() || element == null || element == Element.PHYSICAL || gaugeUnits <= 0f) {
            return new ReactionCalculator.ApplicationResult(false, List.of());
        }
        AuraState aura = GenshinAttachments.getAura(target);
        long nowTick = world.getGameTime();
        if (icdKey != null && !icdKey.isEmpty() && !aura.checkAndConsumeIcd(icdKey, nowTick, false)) {
            return new ReactionCalculator.ApplicationResult(false, List.of());
        }

        boolean isPlayerTarget = target instanceof Player;
        ReactionCalculator.ApplicationResult res = ReactionCalculator.applyElement(
                aura, element, gaugeUnits, Math.max(1, sourceLevel), 0.0, 0.0, false, isPlayerTarget);

        if (res.auraApplied() || !res.reactions().isEmpty()) {
            spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), element, 6);
        }

        for (ReactionCalculator.ReactionOutcome r : res.reactions()) {
            handleExternalReactionEffect(world, target, causer, aura, r, isPlayerTarget);
        }

        syncEntityAura(world, target, aura);
        return res;
    }

    /**
     * Applies an authentic self-elemental aura to a player (e.g., Barbara E self-Hydro, Bennett Q self-Pyro,
     * Xingqiu E self-Hydro, Diona E self-Cryo). Can cleanse opposing auras or react (e.g., quartered self-Freeze
     * if Hydro is applied onto Cryo, 0.25s EC stun, or Overload with NO knockback on self since player is causer!).
     */
    public static void applySelfElement(ServerLevel world, ServerPlayer player, Element element, float gaugeUnits, String icdKey) {
        if (player == null || !player.isAlive() || element == null || element == Element.PHYSICAL) return;
        AuraState aura = GenshinAttachments.getAura(player);
        long nowTick = world.getGameTime();
        if (icdKey != null && !icdKey.isEmpty() && !aura.checkAndConsumeIcd(icdKey, nowTick, false)) {
            return;
        }
        ReactionCalculator.ApplicationResult res = ReactionCalculator.applyElement(
                aura, element, gaugeUnits, 25, 0.0, 0.0, false, true);
        for (ReactionCalculator.ReactionOutcome r : res.reactions()) {
            if (r.type() == ReactionType.FROZEN) {
                player.setDeltaMovement(Vec3.ZERO);
                player.syncVelocity = true;
                spawnElementParticles(world, player.getX(), player.getY() + 0.8, player.getZ(), Element.CRYO, 14);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + player.getBbHeight() + 0.85, player.getZ(),
                        "FROZEN", ReactionType.FROZEN.argbColor(), false, true);
            } else if (r.type() == ReactionType.ELECTRO_CHARGED) {
                applyElectroChargedMicrostun(world, player);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + player.getBbHeight() + 0.85, player.getZ(),
                        "ELECTRO-CHARGED", ReactionType.ELECTRO_CHARGED.argbColor(), false, true);
            } else if (r.type() == ReactionType.OVERLOADED) {
                // Player caused this self-Overload -> nearby enemies get Knockback 1, player does NOT!
                AABB aoe = player.getBoundingBox().inflate(3.5);
                for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, aoe, e -> e.isAlive() && e != player && !isProtectedTamedDog(e))) {
                    applyOverloadKnockback(world, near, player, player.position());
                }
                world.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.6, player.getZ(), 2, 0.35, 0.25, 0.35, 0.02);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + player.getBbHeight() + 0.85, player.getZ(),
                        "OVERLOADED", ReactionType.OVERLOADED.argbColor(), false, true);
            } else {
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + player.getBbHeight() + 0.85, player.getZ(),
                        r.type().displayName().toUpperCase(), r.type().argbColor(), false, true);
            }
        }
        syncEntityAura(world, player, aura);
    }

    private static void handleExternalReactionEffect(
            ServerLevel world, LivingEntity target, LivingEntity causer,
            AuraState targetAura, ReactionCalculator.ReactionOutcome r, boolean isPlayerTarget
    ) {
        if (!(r.type() == ReactionType.FROZEN && isFreezeImmune(target))) {
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 0.85, target.getZ(),
                    r.type().displayName().toUpperCase(), r.type().argbColor(), false, true);
            GenshinSounds.playReaction(world, target.position(), r.type(), r.swirledOrShardElement());
        }
        ServerPlayer spCauser = causer instanceof ServerPlayer sp ? sp : null;
        // Scale incoming environmental/mob reaction damage cleanly for Minecraft player HP
        double rxDmg = isPlayerTarget ? Math.min(4.0, Math.max(0.5, r.transformativeDamage() * 0.55)) : r.transformativeDamage();

        switch (r.type()) {
            case OVERLOADED -> {
                AABB aoe = target.getBoundingBox().inflate(3.5);
                for (LivingEntity affected : world.getEntitiesOfClass(LivingEntity.class, aoe, e -> e.isAlive() && e != causer && !isProtectedTamedDog(e))) {
                    double d = (affected instanceof Player) ? Math.min(4.0, Math.max(0.5, r.transformativeDamage() * 0.55)) : r.transformativeDamage();
                    dealRawReactionDamage(world, spCauser, affected, d, Element.PYRO, ReactionType.OVERLOADED);
                    applyOverloadKnockback(world, affected, causer, target.position());
                }
                world.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.6, target.getZ(), 2, 0.4, 0.3, 0.4, 0.02);
            }
            case ELECTRO_CHARGED -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                applyElectroChargedMicrostun(world, target);
            }
            case FROZEN -> {
                if (isFreezeImmune(target)) {
                    targetAura.clearFrozen();
                } else {
                    target.setDeltaMovement(Vec3.ZERO);
                    target.syncVelocity = true;
                    if (target instanceof Mob mob) {
                        mob.getNavigation().stop();
                        mob.setJumping(false);
                    }
                    if (target instanceof ServerPlayer sp) {
                        sp.setSprinting(false);
                    }
                    spawnElementParticles(world, target.getX(), target.getY() + 0.8, target.getZ(), Element.CRYO, 16);
                }
            }
            case SUPERCONDUCT -> {
                targetAura.applySuperconduct(240);
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.CRYO, ReactionType.SUPERCONDUCT);
                spawnElementParticles(world, target.getX(), target.getY() + 0.7, target.getZ(), Element.CRYO, 12);
            }
            case SHATTER, BURNING, SWIRL -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, r.type().defaultDamageElement(), r.type());
            }
            default -> {}
        }
    }

    public static void tickEntityAura(ServerLevel world, LivingEntity entity) {
        AuraState aura = GenshinAttachments.getAuraIfPresent(entity);
        boolean envChanged = false;

        if ((world.getGameTime() + entity.getId()) % 10 == 0) {
            if (entity.isInWaterOrRain() || entity instanceof Drowned) {
                aura = GenshinAttachments.getAura(entity);
                if (aura.hasAura(Element.PYRO) || aura.hasAura(Element.CRYO) || aura.hasAura(Element.ELECTRO) || aura.hasAura(Element.DENDRO)) {
                    applyExternalElement(world, entity, null, Element.HYDRO, 1.0f, 25, "env_hydro");
                } else {
                    aura.setAura(Element.HYDRO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                }
                envChanged = true;
            }
            if (entity.isOnFire() || entity.isInLava() || entity instanceof Blaze || entity instanceof MagmaCube) {
                aura = GenshinAttachments.getAura(entity);
                if (aura.hasAura(Element.HYDRO) || aura.hasAura(Element.CRYO) || aura.hasAura(Element.ELECTRO) || aura.hasAura(Element.DENDRO) || aura.isFrozen()) {
                    applyExternalElement(world, entity, null, Element.PYRO, 1.0f, 25, "env_pyro");
                } else {
                    aura.setAura(Element.PYRO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                }
                envChanged = true;
            }
            if (entity.isInPowderSnow || entity.getInBlockState().is(Blocks.POWDER_SNOW)
                    || entity instanceof Stray || entity instanceof SnowGolem) {
                aura = GenshinAttachments.getAura(entity);
                if (aura.hasAura(Element.HYDRO) || aura.hasAura(Element.PYRO) || aura.hasAura(Element.ELECTRO)) {
                    applyExternalElement(world, entity, null, Element.CRYO, 1.0f, 25, "env_cryo");
                } else {
                    aura.setAura(Element.CRYO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                }
                envChanged = true;
            }
        }

        if (aura == null) return;

        if (aura.isFrozen() && isFreezeImmune(entity)) {
            aura.clearFrozen();
            envChanged = true;
        }
        boolean wasFrozen = aura.isFrozen();
        boolean wasStunned = aura.isElectroStunned();

        AuraState.TickEvents events = aura.tick();
        if (wasFrozen != aura.isFrozen() || wasStunned != aura.isElectroStunned()) {
            envChanged = true;
        }
        if (events.triggerElectroCharged()) {
            double rawDmg = ReactionCalculator.computeTransformativeDamage(
                    ReactionType.ELECTRO_CHARGED, aura.getElectroChargedSourceLevel(), aura.getElectroChargedSourceEm(), 0.0);
            double dmg = (entity instanceof Player) ? Math.min(3.5, Math.max(0.5, rawDmg * 0.5)) : rawDmg;
            dealRawReactionDamage(world, null, entity, dmg, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
            applyElectroChargedMicrostun(world, entity);
            GenshinSounds.playReaction(world, entity.position(), ReactionType.ELECTRO_CHARGED, Element.ELECTRO);
        }
        if (events.triggerBurning()) {
            double rawDmg = ReactionCalculator.computeTransformativeDamage(
                    ReactionType.BURNING, aura.getBurningSourceLevel(), aura.getBurningSourceEm(), 0.0);
            double dmg = (entity instanceof Player) ? Math.min(2.0, Math.max(0.25, rawDmg * 0.45)) : rawDmg;
            dealRawReactionDamage(world, null, entity, dmg, Element.PYRO, ReactionType.BURNING);
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.8, entity.getZ(), Element.PYRO, 4);
            if (world.getGameTime() % 20 == 0) {
                GenshinSounds.playReaction(world, entity.position(), ReactionType.BURNING, Element.PYRO);
            }
        }
        if (events.triggerNilouAeon()) {
            // Authentic Nilou 2nd Burst Hit (Lingering Aeon — delayed water lotus eruption 2.0s after Burst!)
            ServerPlayer owner = aura.getNilouAeonOwnerUuid() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getNilouAeonOwnerUuid());
            if (owner != null) {
                PlayerGenshinData nd = GenshinAttachments.getPlayerData(owner);
                CharacterInstance nilou = nd.roster.get("nilou");
                if (nilou != null) {
                    ComputedStats nSt = nd.computeStats(nilou);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, entity.getX(), entity.getY() + 0.1, entity.getZ(), Element.HYDRO, 5.2f, 0.48f);
                    GenshinSounds.playCharacterSkill(world, entity.position(), "nilou", Element.HYDRO, false);
                    dealElementalHit(world, owner, entity, nilou, nSt, Element.HYDRO,
                            aura.getNilouAeonScaling(), aura.getNilouAeonMult(), 1.0, 2.0f,
                            "nilou_lingering_aeon", true, false, true, false);
                    GenshinNetworking.broadcastPopup(world, entity.getX(), entity.getY() + entity.getBbHeight() + 1.05, entity.getZ(),
                            "★ LINGERING AEON ★", Element.HYDRO.argbColor(), true, true);
                }
            }
        }
        if (aura.isFrozen() && world.getGameTime() % 5 == 0) {
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.7, entity.getZ(), Element.CRYO, 3);
        }
        if (aura.isElectroStunned() && world.getGameTime() % 2 == 0) {
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.8, entity.getZ(), Element.ELECTRO, 3);
        }

        if (envChanged || world.getGameTime() % 10 == 0) {
            syncEntityAura(world, entity, aura);
        }
    }

    public static void syncEntityAura(ServerLevel world, LivingEntity entity, AuraState aura) {
        List<String> ids = new ArrayList<>();
        for (Element e : aura.getActiveAuraElements()) ids.add(e.id());
        GenshinNetworking.broadcastAura(world, entity.getId(), entity.getX(), entity.getY(), entity.getZ(),
                ids, aura.isFrozen(), aura.isQuickened(), aura.isBurning(), aura.isElectroStunned(), aura.hasSeedOfSkandha());
    }

    public static void spawnElementParticles(ServerLevel world, double x, double y, double z, Element element, int count) {
        ParticleOptions particle = switch (element) {
            case PYRO -> ParticleTypes.FLAME;
            case HYDRO -> ParticleTypes.SPLASH;
            case CRYO -> ParticleTypes.SNOWFLAKE;
            case ELECTRO -> ParticleTypes.ELECTRIC_SPARK;
            case ANEMO -> ParticleTypes.CLOUD;
            case GEO -> ParticleTypes.END_ROD;
            case DENDRO -> ParticleTypes.HAPPY_VILLAGER;
            case PHYSICAL -> ParticleTypes.CRIT;
        };
        world.sendParticles(particle, x, y, z, count, 0.35, 0.35, 0.35, 0.05);
    }

    public record BloomCritProfile(double critRate, double critDmg) {}

    /**
     * Authentic Genshin Bloom / Bountiful Core / Hyperbloom / Burgeon CRIT stacking:
     * - Nilou grants 0% Bloom CRIT (only Bountiful Cores!).
     * - Lauma A1 (Light for the Frosty Night): +15% CRIT Rate, 100% CRIT DMG.
     * - Nahida C2 (The Root of All Fullness): +20% CRIT Rate, 100% CRIT DMG.
     * - Lauma + Nahida C2 STACK (+35% CRIT Rate, 100% CRIT DMG) — including on Nilou's Bountiful Cores!
     */
    public static BloomCritProfile computeBloomCritProfile(PlayerGenshinData pData) {
        if (pData == null) return new BloomCritProfile(0.0, 1.0);
        double rate = 0.0;
        double cdmg = 1.0;
        if (pData.isInParty("lauma")) {
            rate += 0.15;
        }
        if (pData.isInParty("nahida")) {
            CharacterInstance nahida = pData.roster.get("nahida");
            if (nahida != null && nahida.constellation >= 2) {
                rate += 0.20;
            }
        }
        return new BloomCritProfile(Math.min(1.0, rate), cdmg);
    }

    /** True when the party triggers Lunar-Bloom (base reaction spawning normal/Bountiful core + generating Verdant Dew). */
    public static boolean hasLunarBloomEnabler(PlayerGenshinData pData) {
        return pData != null && pData.hasLunarBloomEnabler();
    }

    public static DendroCoreEntity.BloomVariant resolveBloomVariant(PlayerGenshinData pData, CharacterInstance active) {
        if (pData == null) return DendroCoreEntity.BloomVariant.STANDARD;

        boolean hasNefer = false;
        boolean hasNilou = false;
        boolean hasLunarEnabler = false;
        boolean hasNodKraiAlly = false;
        boolean strictlyHydroDendro = true;
        int partyMembers = 0;

        for (int i = 0; i < 4; i++) {
            CharacterInstance m = pData.getPartyCharacter(i);
            if (m == null) continue;
            partyMembers++;
            String cid = m.characterId;
            Element el = m.def().element();
            if ("nefer".equals(cid)) hasNefer = true;
            if ("nilou".equals(cid)) hasNilou = true;
            if ("lauma".equals(cid) || "columbina".equals(cid)) hasLunarEnabler = true;
            if ("Nod-Krai".equalsIgnoreCase(m.def().region()) && !"nefer".equals(cid)) hasNodKraiAlly = true;
            if (el != Element.HYDRO && el != Element.DENDRO) strictlyHydroDendro = false;
        }

        String activeId = active != null ? active.characterId : "";
        // 1. Nefer (Ascendant Gleam / active) transforms Blooms into Seeds of Deceit (special Nefer Bloom variant!)
        if (hasNefer && ("nefer".equals(activeId) || hasNodKraiAlly || hasLunarEnabler)) {
            return DendroCoreEntity.BloomVariant.SEED_OF_DECEIT;
        }
        // 2. Nilou (strict Hydro + Dendro party) creates Bountiful Cores (fully stacks with Lauma & Nahida C2!)
        if (hasNilou && ((partyMembers > 0 && strictlyHydroDendro) || "nilou".equals(activeId))) {
            return DendroCoreEntity.BloomVariant.BOUNTIFUL;
        }
        // 3. Kaveh on-field creates Architect Rupture Cores!
        if ("kaveh".equals(activeId)) {
            return DendroCoreEntity.BloomVariant.KAVEH_RUPTURE;
        }
        // 4. Lunar-Bloom as a base reaction spawns a regular STANDARD Bloom core (+ Verdant Dew) — no separate Lunar-Bloom core!
        return DendroCoreEntity.BloomVariant.STANDARD;
    }

    public static int estimateMobLevel(LivingEntity mob) {
        float maxHp = mob.getMaxHealth();
        if (maxHp >= 300f) return 90;
        if (maxHp >= 180f) return 80;
        if (maxHp >= 60f) return 60;
        if (maxHp >= 30f) return 40;
        return 20;
    }
}
