package com.genshincraft.character;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ElementalOreBreaker;
import com.genshincraft.entity.BaronBunnyEntity;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AbilityExecutor {
    // Per-player server state for Kaeya Glacial Waltz icicle-touch cooldowns & Anemo Traveler Palm Vortex hold absorption
    private static final Map<UUID, Map<Long, Long>> KAEYA_ICICLE_HIT_TICKS = new HashMap<>();
    private static final Map<UUID, Element> ANEMO_PALM_ABSORBED = new HashMap<>();
    private static final Map<UUID, Long> ANEMO_PALM_LAST_TICK = new HashMap<>();

    private AbilityExecutor() {}

    /**
     * Computes authentic Barbara Skill (Let the Show Begin♪) party heal per Normal or Charged Attack hit:
     * Charged Attacks restore 4× the HP of Normal Attacks, scaling with Barbara's Max HP, Skill Talent, and Healing Bonus!
     */
    public static float computeBarbaraBasicHeal(ComputedStats stats, int skillTalent, boolean charged) {
        double tf = CharacterDef.talentLevelFactor(skillTalent);
        double base = charged ? (1.40 + stats.maxHp() * 0.18) : (0.38 + stats.maxHp() * 0.045);
        return (float) (base * tf * (1.0 + stats.healingBonus()));
    }

    private static boolean hasActiveDeployable(PlayerGenshinData data, String kindPrefix) {
        for (PlayerGenshinData.ActiveDeployable dep : data.deployables) {
            if (dep.kind.startsWith(kindPrefix) && dep.remainingTicks > 0) return true;
        }
        return false;
    }

    private static boolean isPlayerIncapacitated(ServerPlayer player) {
        var aura = GenshinAttachments.getAuraIfPresent(player);
        return aura != null && (aura.isFrozen() || aura.isElectroStunned());
    }

    public static void performNormalAttack(ServerPlayer player, boolean charged) {
        if (isPlayerIncapacitated(player) || HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        // Snappy Hold Attack cancel window: allow Charged Attacks to cancel Normal recovery (eliminates sluggish polearm/sword hold delay!)
        if (data.normalAttackCooldownTicks > (charged ? 4 : 0)) return;

        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();

        if (charged) {
            if (HoldAttackAndSprintRules.isOneBurstCatalystCharged(ci.characterId, def.weaponType())) {
                if (data.catalystChargedCdTicks > 0) return;
                data.catalystChargedCdTicks = 8; // Snappy short cooldown between Catalyst Charged Attacks while held!
            }
            float hungerCost = CharacterSpecialPassives.computeChargedAttackHungerCost(data, ci);
            if (hungerCost > 0f) {
                player.causeFoodExhaustion(hungerCost);
            }
        }

        // === NILOU MULTI-STEP E COMBO VIA LEFT-CLICK (Sword Dance -> Luminous Illusion!) ===
        if (!charged && "nilou".equals(ci.characterId) && ci.skillRecastStep > 0 && ci.skillRecastWindowTicks > 0) {
            advanceNilouPirouette(world, player, data, ci, stats, false);
            return;
        }

        // === KAZUHA MIDARE RANZAN / GAMING CHARMED CLOUDSTRIDER AIRBORNE PLUNGE SLAM ON LMB (min 2-block height!) ===
        if (!charged && HoldAttackAndSprintRules.hasPlungeMinHeightClearance(world, player) && ci.infusionTicks > 0
                && ("kazuha".equals(ci.characterId) || "gaming".equals(ci.characterId))) {
            ci.infusionTicks = 0;
            launchPlayer(player, lookDirX(player) * 0.25, -1.10, lookDirZ(player) * 0.25);
            Element plungeEl = def.element();
            double sc = def.extractScalingValue(stats, ci.level);
            double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
            Vec3 pos = player.position();
            if ("kazuha".equals(ci.characterId)) {
                AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 6.8f, 0.55f);
            }
            AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, plungeEl, 6.8f, 0.48f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(7.0, 4.5, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, plungeEl,
                        sc, def.skillMultiplier() * 1.40, tf, 2.0f, ci.characterId + "_plunge", true, false, false, true);
            }
            String label = "kazuha".equals(ci.characterId) ? "MIDARE RANZAN!" : "CHARMED CLOUDSTRIDER!";
            GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z, label, plungeEl.argbColor(), true, true);
            PartyManager.syncToClient(player);
            return;
        }

        // === XIANYUN SKYLADDER DIVE SLAM ON LEFT-CLICK ===
        if ("xianyun".equals(ci.characterId) && ci.skillRecastStep > 0 && ci.skillRecastWindowTicks > 0) {
            ci.skillRecastStep = 0;
            ci.skillRecastWindowTicks = 0;
            consumeSkillChargeOrStartCd(data, ci, def.skillCooldownTicks());
            launchPlayer(player, lookDirX(player) * 0.25, -1.05, lookDirZ(player) * 0.25);
            double sc = def.extractScalingValue(stats, ci.level);
            double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
            Vec3 pos = player.position();
            AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 6.5f, 0.55f);
            AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ANEMO, 7.0f, 0.45f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(7.0, 3.5, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                        sc, def.skillMultiplier() * 1.45, tf, 2.0f, "xianyun_driftcloud", true, false, false, true);
            }
            GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z, "DRIFTCLOUD WAVE!", Element.ANEMO.argbColor(), true, true);
            PartyManager.syncToClient(player);
            return;
        }

        int hitStep = data.normalComboStep;
        data.normalComboStep = (data.normalComboStep + 1) % 4;
        data.comboResetTicks = 35;
        data.normalAttackCooldownTicks = charged ? 8 : switch (def.weaponType()) {
            case CLAYMORE -> 11;
            case SWORD, POLEARM -> 7;
            case BOW, CATALYST -> 8;
        };

        // Authentic gcsim Columbina Moondew Cleanse CA: if Verdant Dew > 0, costs 0 hunger/stamina,
        // consumes 1 Verdant Dew, and deals 3 rapid HP-scaled DEF-ignoring CRIT Dendro Lunar-Bloom hits!
        if (charged && "columbina".equals(ci.characterId) && data.verdantDewStacks > 0) {
            data.consumeVerdantDew(1);
            data.notifyColumbinaLunarReaction(0);
            Vec3 eyeP = player.getEyePosition();
            Vec3 lookP = player.getLookAngle();
            List<LivingEntity> dewTargets = findTargetsInFront(world, player, 12.0, true);
            Vec3 hitCenter = dewTargets.isEmpty() ? eyeP.add(lookP.scale(7.0)) : dewTargets.get(0).position().add(0, 0.5, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                    hitCenter.x, hitCenter.y, hitCenter.z, 0f, 0f, 4.6f, 0.58f, 0x7CFFDC, 1);
            AbilityVfxEngine.playFieldCircle(world, hitCenter.x, player.getY(), hitCenter.z, Element.DENDRO, 4.2f, 0.60f);
            GenshinSounds.playCharacterAttack(world, hitCenter, "columbina", WeaponType.CATALYST, true, 3);
            double dewBase = (stats.maxHp() * 0.24 + 1.2) * CharacterDef.talentLevelFactor(ci.normalTalent);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(hitCenter, 8.0, 4.5, 8.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                for (int h = 0; h < 3; h++) {
                    ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob,
                            Element.DENDRO, dewBase, 0.0, 0xFF8CFFCE);
                }
            }
            GenshinNetworking.broadcastPopup(world, hitCenter.x, hitCenter.y + 1.6, hitCenter.z,
                    "☽ MOONDEW CLEANSE ×3!", 0xFF8CFFCE, true, true);
            PartyManager.syncToClient(player);
            return;
        }

        Element attackElement = resolveAttackElement(data, ci, charged);
        if (attackElement == Element.CRYO) {
            freezeWaterUnderCryoAttack(world, player, def.weaponType().isRanged() ? 12.0 : 4.5, charged ? 3 : 2);
        }
        if ("chasca".equals(ci.characterId) && ci.infusionTicks > 0) {
            List<Element> pech = data.getPartyElements().stream()
                    .filter(e -> e == Element.PYRO || e == Element.HYDRO || e == Element.CRYO || e == Element.ELECTRO)
                    .toList();
            if (!pech.isEmpty()) {
                attackElement = pech.get(data.normalComboStep % pech.size());
            }
        }

        boolean nilouSwordWave = "nilou".equals(ci.characterId) && ci.infusionTicks > 0;
        boolean clorindePistol = "clorinde".equals(ci.characterId) && ci.infusionTicks > 0;
        boolean tartagliaMelee = "tartaglia".equals(ci.characterId) && ci.infusionTicks > 0;
        boolean sandroneMech = "sandrone".equals(ci.characterId) && data.sandroneMechTicks > 0;
        double reach = sandroneMech ? 36.0
                : (nilouSwordWave ? 8.0 : (clorindePistol ? 14.0 : (tartagliaMelee ? 4.8 : def.weaponType().attackReach())));
        boolean ranged = sandroneMech || nilouSwordWave || clorindePistol || (!tartagliaMelee && def.weaponType().isRanged());

        double scaling = def.extractScalingValue(stats, ci.level);
        double mv = charged ? def.chargedMultiplier() : def.normalMultiplier() * (1.0 + data.normalComboStep * 0.08);
        if (nilouSwordWave) mv *= 1.35;
        int effectiveNaTalent = ci.normalTalent + CharacterSpecialPassives.bonusPartyNormalTalent(data);
        double talentFactor = CharacterDef.talentLevelFactor(effectiveNaTalent);
        List<LivingEntity> targets = findTargetsInFront(world, player, reach, ranged);

        // Bow Charged Attack kit consumers (Tighnari E, Ganyu C6, Lyney, Sara A1, Faruzan A1, Yelan Breakthrough, Sethos Energy, Amber C2 Manual Bunny Detonation!)
        if (charged && def.weaponType() == WeaponType.BOW) {
            boolean usedFastCharge = data.consumeBowFastCharge(ci.characterId);
            if ("sethos".equals(ci.characterId) && ci.hasA1Passive() && ci.currentEnergy >= 10.0f) {
                ci.currentEnergy = Math.max(0.0f, ci.currentEnergy - 10.0f);
            }
            if ("amber".equals(ci.characterId)) {
                Vec3 eyeA = player.getEyePosition();
                Vec3 lookA = player.getLookAngle();
                Vec3 rayEnd = eyeA.add(lookA.scale(24.0));
                for (BaronBunnyEntity bunny : world.getEntitiesOfClass(BaronBunnyEntity.class,
                        player.getBoundingBox().inflate(24.0), b -> b.isAlive() && player.getUUID().equals(b.getOwnerUuid()))) {
                    if (bunny.getBoundingBox().inflate(0.35).clip(eyeA, rayEnd).isPresent()) {
                        AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.PYRO, 3, true, bunny);
                        bunny.detonate(true);
                        PartyManager.syncToClient(player);
                        return;
                    }
                }
            }
            if ("yelan".equals(ci.characterId) && usedFastCharge) {
                LivingEntity primaryY = targets.isEmpty() ? null : targets.get(0);
                Vec3 impactY = primaryY != null ? primaryY.position().add(0, primaryY.getBbHeight() * 0.5, 0)
                        : player.getEyePosition().add(player.getLookAngle().scale(14.0));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.HYDRO, 3, true, primaryY);
                AbilityVfxEngine.playShockwave(world, impactY.x, impactY.y, impactY.z, Element.HYDRO, 5.2f, 0.45f);
                GenshinSounds.playCharacterAttack(world, impactY, ci.characterId, WeaponType.BOW, true, 3);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impactY, 9.5, 4.5, 9.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), mv * 1.15, talentFactor, 2.0f,
                            mob == primaryY ? "yelan_breakthrough_arrow" : "yelan_breakthrough_bloom", true, true, false, false);
                }
                GenshinNetworking.broadcastPopup(world, impactY.x, impactY.y + 1.5, impactY.z,
                        "★ BREAKTHROUGH BARB!", Element.HYDRO.argbColor(), true, true);
                PartyManager.syncToClient(player);
                return;
            }
        }

        // === 0. CHARACTER-SPECIFIC CUSTOM PROJECTILE / SPECIAL BASIC & CHARGED KITS ===
        if (CharacterKitSpecialExecutor.tryCustomNormalOrCharged(
                world, player, data, ci, def, stats, attackElement, scaling, mv, talentFactor, charged, targets)) {
            if (!targets.isEmpty()) PartyManager.grantBasicAttackEnergy(player, charged);
            PartyManager.syncToClient(player);
            return;
        }

        // === CHARACTER-SPECIFIC CHARGED ATTACK MECHANICS (Hold Left-Click!) ===
        if (charged && handleSpecialChargedAttack(world, player, data, ci, def, stats, attackElement, scaling, mv, talentFactor, targets)) {
            if ("keqing".equals(ci.characterId) && data.keqingStilettoTicks > 0) {
                detonateKeqingStiletto(world, player, data, ci, def, stats, scaling);
            }
            if ("nefer".equals(ci.characterId)) {
                consumeNeferSeeds(world, player, ci, stats, 3);
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
            PartyManager.syncToClient(player);
            return;
        }

        // Rich 3D + elemental particle weapon VFX for EVERY weapon class & character (always pass hitStep so VFX & SFX never drift by +1!)
        if (!"barbara".equals(ci.characterId)) {
            AbilityVfxEngine.playWeaponAttackVfx(world, player,
                    clorindePistol ? WeaponType.BOW : def.weaponType(),
                    attackElement, hitStep, charged,
                    targets.isEmpty() ? null : targets.get(0));
        }
        // Signature character-accurate attack visuals matching official Genshin gameplay!
        if ("nahida".equals(ci.characterId) && !charged) {
            Vec3 kPos = targets.isEmpty()
                    ? player.getEyePosition().add(player.getLookAngle().scale(4.2))
                    : targets.get(0).position().add(0, 0.12, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NAHIDA_KEYCAP,
                    kPos.x, player.getY() + 0.12, kPos.z,
                    (float) Math.toRadians(-player.getYRot()), 0f, 1.35f, 0.55f, 0x8CFF52, hitStep);
        } else if ("barbara".equals(ci.characterId)) {
            if (charged) {
                Vec3 fPos = targets.isEmpty()
                        ? player.getEyePosition().add(player.getLookAngle().scale(4.6))
                        : targets.get(0).position();
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BARBARA_FOUNTAIN,
                        fPos.x, player.getY() + 0.06, fPos.z,
                        (float) Math.toRadians(-player.getYRot()), 0f, 3.1f, 1.25f, 0x62D8FF, 1);
            } else {
                Vec3 sPos = targets.isEmpty()
                        ? player.getEyePosition().add(player.getLookAngle().scale(hitStep == 3 ? 2.8 : 2.1)).add(0, -0.25, 0)
                        : targets.get(0).position().add(0, targets.get(0).getBbHeight() * 0.55, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BARBARA_NA_SPLASH,
                        sPos.x, sPos.y, sPos.z,
                        (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                        hitStep == 3 ? 1.95f : 1.32f, hitStep == 3 ? 0.96f : 0.52f, 0x68E4FF, hitStep);
            }
        } else if ("nilou".equals(ci.characterId)) {
            Vec3 wavePos = player.getEyePosition().add(player.getLookAngle().scale(nilouSwordWave ? 3.8 : 2.3)).add(0, -0.25, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NILOU_CRESCENT,
                    wavePos.x, wavePos.y, wavePos.z,
                    (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                    nilouSwordWave ? 4.4f : 2.7f, nilouSwordWave ? 0.44f : 0.30f,
                    nilouSwordWave ? 0x4CE2FF : 0xFFE680, hitStep);
        } else if ("lauma".equals(ci.characterId)) {
            Vec3 lPos = player.getEyePosition().add(player.getLookAngle().scale(charged ? 3.6 : 2.5)).add(0, -0.22, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NILOU_CRESCENT,
                    lPos.x, lPos.y, lPos.z,
                    (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                    charged ? 3.8f : 2.6f, charged ? 0.46f : 0.34f,
                    0x72FFCE, 10 + hitStep);
        }

        GenshinSounds.playCharacterAttack(world, player.position(), ci.characterId, def.weaponType(), charged, hitStep);

        // Authentic Genshin Gauge Units: Charged Bow shots & Charged Geo/Claymore Geo swings = 2U; light attacks = 1U!
        float naGauge = attackElement == Element.PHYSICAL ? 0f
                : ((charged && (def.weaponType() == WeaponType.BOW || attackElement == Element.GEO))
                || (attackElement == Element.GEO && def.weaponType() == WeaponType.CLAYMORE) ? 2.0f : 1.0f);

        // Pyro or Electro attacks trigger Burgeon / Hyperbloom on nearby Dendro Cores even without directly hitting a mob!
        if (attackElement == Element.PYRO || attackElement == Element.ELECTRO) {
            triggerCoresForPyroElectroAction(world, player, ci, stats, attackElement,
                    player.position().add(player.getLookAngle().scale(Math.min(reach * 0.55, 4.5))),
                    charged ? 5.2 : 4.2, ranged ? reach : 0.0);
        }

        // Geo attacks instantly shatter ores along the attack path (1U = Stone Pickaxe tier, 2U = Iron Pickaxe tier, NO Silk Touch!)
        if (attackElement == Element.GEO) {
            ElementalOreBreaker.breakOresAlongPath(world, player,
                    player.getEyePosition().add(0, -0.35, 0), player.getLookAngle(),
                    Math.min(reach, 8.5), charged ? 1.85 : 1.35, naGauge);
        }

        for (LivingEntity target : targets) {
            ElementalCombatEngine.dealElementalHit(
                    world, player, target, ci, stats,
                    attackElement, scaling, mv, talentFactor,
                    naGauge,
                    ci.characterId + "_na", false, true, false, def.weaponType().isBlunt()
            );

            if ("raiden".equals(ci.characterId) && ci.infusionTicks > 0) {
                for (int i = 0; i < 4; i++) data.getPartyCharacter(i).addEnergy(2.5f, 1.0);
            }
            // Authentic Barbara Let the Show Begin♪: Normal & Charged Attacks during Melody Loop heal ENTIRE party (4× on Charged)!
            if ("barbara".equals(ci.characterId) && data.barbaraLoopTicks > 0) {
                float barbHeal = computeBarbaraBasicHeal(stats, ci.effectiveSkillTalent(), charged);
                PartyManager.healEntireParty(player, barbHeal, false);
                world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(),
                        charged ? 6 : 2, 0.45, 0.3, 0.45, 0.02);
            }
            // Authentic Qiqi Herald of Frost: Normal & Charged Attacks during Skill heal ENTIRE party (ATK-scaling),
            // and Qiqi A4 (A Glimpse into Arcanum) applies a 6s Fortune-Preserving Talisman on hit!
            if ("qiqi".equals(ci.characterId)) {
                if (hasActiveDeployable(data, "heal_ring_qiqi")) {
                    float qiqiHeal = (float) ((charged ? 1.25 : 0.70) + stats.totalAtk() * (charged ? 0.14 : 0.08))
                            * (float) (1.0 + stats.healingBonus());
                    PartyManager.healEntireParty(player, qiqiHeal, false);
                    world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(),
                            2, 0.4, 0.3, 0.4, 0.02);
                }
                if (ci.hasA4Passive() && world.getRandom().nextFloat() < 0.50f) {
                    GenshinAttachments.getAura(target).applyQiqiTalisman(120);
                }
            }
            if (("noelle".equals(ci.characterId) && GenshinAttachments.getAura(player).hasShield())
                    || "jean".equals(ci.characterId)
                    || ("kokomi".equals(ci.characterId) && ci.infusionTicks > 0)) {
                float healAmt = (float) (0.85 + scaling * 0.09) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, healAmt, false);
                world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(),
                        2, 0.4, 0.3, 0.4, 0.02);
            }
            if ("traveler_anemo".equals(ci.characterId) && data.normalComboStep == 3 && ci.hasA1Passive()) {
                ElementalCombatEngine.dealElementalHit(world, player, target, ci, stats,
                        Element.ANEMO, scaling, 1.10, talentFactor, 1.0f,
                        "traveler_windblade", true, false, false, false);
                AbilityVfxEngine.playVortex(world, target.getX(), target.getY(), target.getZ(), Element.ANEMO, 2.5f, 0.35f);
            }
            // Authentic gcsim Zibai Lunar Phase Shift NAs: +5 Radiance per NA hit (0.5s ICD) + N4 Lunar-Crystallize bonus strike!
            if ("zibai".equals(ci.characterId) && data.zibaiPhaseTicks > 0) {
                if (!charged && data.zibaiRadianceNaIcdTicks <= 0) {
                    data.zibaiRadianceNaIcdTicks = 10; // 0.5s ICD
                    data.addZibaiRadiance(5f);
                }
                if (!charged && hitStep == 3) {
                    double n4Mult = data.zibaiC4ScattermoonReady ? 2.5 : 1.0;
                    data.zibaiC4ScattermoonReady = false;
                    double n4Base = (stats.totalDef() * 0.16 + 1.1) * talentFactor * n4Mult;
                    ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, target,
                            Element.GEO, n4Base, 0.0, 0xFFFFE699);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                            target.getX(), target.getY() + 0.3, target.getZ(), 0f, 0f, 2.6f, 0.32f, 0xFFE688, 0);
                }
            }

            triggerCoordinatedNormalAttacks(world, player, data, target, ci, stats, hitStep, charged);

            // Tartaglia Melee Riptide Slash AoE when hitting Riptide-marked foes in dagger stance!
            if (tartagliaMelee && GenshinAttachments.getAura(target).hasMark("riptide")
                    && !data.gcsim.hasStatus("tartaglia_riptide_icd")) {
                data.gcsim.setStatus("tartaglia_riptide_icd", "tartaglia", 30);
                AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.5, target.getZ(), Element.HYDRO, 3.8f, 0.36f);
                for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                        target.getBoundingBox().inflate(3.6, 2.5, 3.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, near, ci, stats, Element.HYDRO,
                            scaling, 0.72, talentFactor, 1.0f, "tartaglia_riptide_slash", true, false, false, false);
                }
            }

            if (def.weaponType() == WeaponType.BOW && !clorindePistol && !tartagliaMelee) break;
        }

        // Keqing Charged Attack detonates her active Lightning Stiletto remotely (Thunderclap Slash)!
        if (charged && "keqing".equals(ci.characterId) && data.keqingStilettoTicks > 0) {
            detonateKeqingStiletto(world, player, data, ci, def, stats, scaling);
        }

        // Nefer Charged Attack absorbs up to 3 nearby Seeds of Deceit for Lunar-Bloom Phantasm bursts!
        if (charged && "nefer".equals(ci.characterId)) {
            consumeNeferSeeds(world, player, ci, stats, 3);
        }

        CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, charged);

        if (!targets.isEmpty()) {
            PartyManager.grantBasicAttackEnergy(player, charged);
            PartyManager.syncToClient(player);
        }
    }

    private static void triggerCoordinatedNormalAttacks(ServerLevel world, ServerPlayer player,
                                                        PlayerGenshinData data, LivingEntity target) {
        CharacterInstance act = data.getActiveCharacter();
        triggerCoordinatedNormalAttacks(world, player, data, target, act, act != null ? data.computeStats(act) : null, data.normalComboStep, false);
    }

    private static void triggerCoordinatedNormalAttacks(ServerLevel world, ServerPlayer player,
                                                        PlayerGenshinData data, LivingEntity target,
                                                        CharacterInstance activeCi, ComputedStats activeStats,
                                                        int hitStep, boolean charged) {
        if (data.raidenEyeTicks > 0 && data.isInParty("raiden")) {
            CharacterInstance r = data.roster.get("raiden");
            ComputedStats st = data.computeStats(r);
            ElementalCombatEngine.dealElementalHit(world, player, target, r, st,
                    Element.ELECTRO, r.def().extractScalingValue(st, r.level), 0.90,
                    CharacterDef.talentLevelFactor(r.effectiveSkillTalent()), 1.0f,
                    "raiden_eye", false, false, false, false);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    0f, 0f, 2.4f, 0.28f, Element.ELECTRO.rgbColor(), 2);
        }
        // (Razor Q Wolf Within coordinated hits are handled uniformly for EVERY Razor attack via triggerRazorWolfOnHits!)
        // Alhaitham Chisel-Light Mirror Projection coordinated Dendro rain on NA/CA (1.6s ICD)!
        if (activeCi != null && "alhaitham".equals(activeCi.characterId) && activeStats != null
                && data.gcsim.getStacks("alhaitham_mirrors") > 0 && !data.gcsim.hasStatus("alhaitham_proj_icd")) {
            data.gcsim.setStatus("alhaitham_proj_icd", "alhaitham", 32);
            int mirrors = data.gcsim.getStacks("alhaitham_mirrors");
            double sc = activeCi.def().extractScalingValue(activeStats, activeCi.level);
            double tf = CharacterDef.talentLevelFactor(activeCi.effectiveSkillTalent());
            AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.DENDRO, 3.6f, 0.34f);
            for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                    target.getBoundingBox().inflate(3.5, 2.5, 3.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, near, activeCi, activeStats,
                        Element.DENDRO, sc, 0.45 * mirrors, tf, 1.0f, "alhaitham_projection", true, false, false, false);
            }
        }
        // Odette Q Crystalline Mirror coordinated Cryo follow-up on NA (1.2s ICD)!
        if (activeCi != null && "odette".equals(activeCi.characterId) && activeCi.infusionTicks > 0 && activeStats != null
                && !data.gcsim.hasStatus("odette_mirror_icd")) {
            data.gcsim.setStatus("odette_mirror_icd", "odette", 24);
            double sc = activeCi.def().extractScalingValue(activeStats, activeCi.level);
            double tf = CharacterDef.talentLevelFactor(activeCi.effectiveBurstTalent());
            ElementalCombatEngine.dealElementalHit(world, player, target, activeCi, activeStats,
                    Element.CRYO, sc, 0.65, tf, 1.0f, "odette_mirror", true, false, true, false);
            AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.5, target.getZ(), Element.CRYO, 2.8f, 0.30f);
        }
        // Klee Hexerei Secret Rite: 3rd Normal Attack triggers a coordinated Boom-Boom Pyro strike!
        if (activeCi != null && "klee".equals(activeCi.characterId) && !charged && hitStep == 2 && activeStats != null
                && SpecialQuestBuffs.isHexereiSecretRiteActive(data)) {
            double sc = activeCi.def().extractScalingValue(activeStats, activeCi.level);
            double tf = CharacterDef.talentLevelFactor(activeCi.normalTalent);
            AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.4, target.getZ(), Element.PYRO, 3.2f, 0.34f);
            ElementalCombatEngine.dealElementalHit(world, player, target, activeCi, activeStats,
                    Element.PYRO, sc, 0.95, tf, 1.0f, "klee_hex_boom", true, true, false, true);
        }
        // Mika Q Eagleplume: Normal Attacks heal the active character (2.5s ICD)!
        if (data.mikaBurstHealTicks > 0 && data.isInParty("mika") && !data.gcsim.hasStatus("mika_heal_icd")) {
            CharacterInstance mika = data.roster.get("mika");
            if (mika != null) {
                data.gcsim.setStatus("mika_heal_icd", "mika", 50);
                ComputedStats mSt = data.computeStats(mika);
                float heal = (float) (1.2 + mSt.maxHp() * 0.08) * (float) (1.0 + mSt.healingBonus());
                PartyManager.healCharacter(player, data.getActiveCharacter(), heal, false);
                world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 2, 0.35, 0.25, 0.35, 0.02);
            }
        }
        // Xianyun Q Starwicker coordinated Anemo wave on ally attacks (1.5s ICD)!
        if (data.gcsim.getStacks("xianyun_adeptal") > 0 && data.isInParty("xianyun") && !data.gcsim.hasStatus("xianyun_starwicker_icd")) {
            CharacterInstance xy = data.roster.get("xianyun");
            if (xy != null) {
                data.gcsim.setStatus("xianyun_starwicker_icd", "xianyun", 30);
                ComputedStats xSt = data.computeStats(xy);
                double tf = CharacterDef.talentLevelFactor(xy.effectiveBurstTalent());
                ElementalCombatEngine.dealElementalHit(world, player, target, xy, xSt,
                        Element.ANEMO, xSt.totalAtk(), 0.72, tf, 1.0f, "xianyun_starwicker", true, false, true, false);
                AbilityVfxEngine.playVortex(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.ANEMO, 2.8f, 0.32f);
            }
        }
        for (PlayerGenshinData.ActiveDeployable dep : data.deployables) {
            if ("coordinated".equals(dep.kind)) {
                if (!data.isInParty(dep.ownerCharId)) continue;
                CharacterInstance owner = data.roster.get(dep.ownerCharId);
                if (owner == null) continue;
                ComputedStats st = data.computeStats(owner);
                ElementalCombatEngine.dealElementalHit(world, player, target, owner, st,
                        dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                        dep.ownerCharId + "_coord", false, false, true, false);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        player.getX(), player.getEyeY() - 0.15, player.getZ(),
                        (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                        (float) Math.max(2.0, player.distanceTo(target)), 0.24f, dep.element.rgbColor(), 0);
            }
        }
    }

    public static void castElementalSkill(ServerPlayer player) {
        castElementalSkill(player, false, 0.0f);
    }

    public static void castElementalSkill(ServerPlayer player, boolean held) {
        castElementalSkill(player, held, held ? 1.0f : 0.0f);
    }

    public static void castElementalSkill(ServerPlayer player, boolean held, float holdRatio) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();

        // === 0. ZIBAI SPIRIT STEED'S STRIDE SPECIAL HORSE E (manually unleash at >= 70/100 Radiance!) ===
        if ("zibai".equals(ci.characterId) && (data.zibaiPhaseTicks > 0 || data.zibaiRadiance >= 70f)) {
            castZibaiSpiritSteedStride(player.level(), player, data, ci, def, data.computeStats(ci));
            return;
        }
        // === 0B. WANDERER WINDFAVORED FLIGHT EARLY CANCEL ON E RECAST ===
        if ("wanderer".equals(ci.characterId) && data.wandererFlyingActive) {
            endWandererFlight(player, data, true);
            player.sendOverlayMessage(Component.literal("✦ Windfavored ended!").withStyle(s -> s.withColor(Element.ANEMO.rgbColor())));
            PartyManager.syncToClient(player);
            return;
        }
        // === 0C. ILLUGA PATHLIGHT QOL TOGGLE (HOLD E -> DYNAMIC MAX-POWER LIGHT EMITTER, 1 ENERGY/S) ===
        if ("illuga".equals(ci.characterId) && held) {
            com.genshincraft.world.IllugaPathlightManager.togglePathlight(player, data);
            return;
        }

        boolean bypassCdForToggle = ("kachina".equals(ci.characterId) && data.kachinaMountedTicks > 0)
                || ("chasca".equals(ci.characterId) && data.chascaFlightTicks > 0)
                || ("ifa".equals(ci.characterId) && data.ifaFlightTicks > 0)
                || ("sandrone".equals(ci.characterId) && data.sandroneMechTicks > 0)
                || ("vesna".equals(ci.characterId) && data.vesnaSpecialEReadyTicks > 0)
                || ("tartaglia".equals(ci.characterId) && ci.infusionTicks > 0)
                || ("kinich".equals(ci.characterId) && data.kinichGrappleTicks > 0 && data.kinichNightsoulCannonPts >= 10)
                || ("durin".equals(ci.characterId) && data.durinFormWindowTicks > 0 && data.durinFormWindowTicks <= 115 && data.durinForm == 0);
        boolean inRecastWindow = ci.skillRecastStep > 0 && ci.skillRecastWindowTicks > 0;
        int maxCharges = SkillKitRules.maxSkillCharges(ci.characterId, ci.constellation);
        if (!inRecastWindow && !bypassCdForToggle) {
            if (maxCharges > 1) {
                if (ci.skillCharges <= 0) {
                    player.sendOverlayMessage(Component.literal(def.skillName() + " recharging (" + String.format("%.1fs", ci.skillCooldownTicks / 20.0) + ")")
                            .withStyle(s -> s.withColor(0xFFAA66)));
                    return;
                }
            } else if (ci.skillCooldownTicks > 0) {
                player.sendOverlayMessage(Component.literal(def.skillName() + " on cooldown (" + String.format("%.1fs", ci.skillCooldownTicks / 20.0) + ")")
                        .withStyle(s -> s.withColor(0xFFAA66)));
                return;
            }
        }

        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();
        double scaling = def.extractScalingValue(stats, ci.level);
        double talentFactor = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        Element el = def.element();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        if (el == Element.CRYO) {
            freezeWaterUnderCryoAttack(world, player, 8.0, 3);
        }
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        // === 1. MULTI-STEP / RECAST CHARACTER KITS ===
        if ("nilou".equals(ci.characterId)) {
            advanceNilouPirouette(world, player, data, ci, stats, true);
            return;
        }
        if ("diluc".equals(ci.characterId)) {
            castDilucComboSkill(world, player, data, ci, stats, scaling, talentFactor);
            return;
        }
        if ("keqing".equals(ci.characterId)) {
            castKeqingStilettoSkill(world, player, data, ci, stats, scaling, talentFactor);
            return;
        }
        if ("xianyun".equals(ci.characterId)) {
            castXianyunSkyladder(world, player, data, ci, stats, scaling, talentFactor);
            return;
        }
        if ("clorinde".equals(ci.characterId)) {
            castClorindeSkill(world, player, data, ci, stats, scaling, talentFactor);
            return;
        }

        // === 2. CHARACTER-SPECIFIC TAP vs. HOLD E KITS ===
        if (CharacterKitSpecialExecutor.tryCustomSkill(world, player, data, ci, def, stats, held, holdRatio)) {
            // Durin 1st E tap & Odette 1st E open recast windows without consuming full CD; 2nd E tap MUST go on full CD!
            // Vesna Special E fires even during existing CD and doesn't reset a longer remaining CD!
            boolean isDurinSecondTap = "durin".equals(ci.characterId) && data.durinForm == 1;
            boolean isOdetteFirstStep = "odette".equals(ci.characterId) && ci.skillRecastStep == 1 && ci.skillRecastWindowTicks > 0;
            boolean isFreminetFirstStep = "freminet".equals(ci.characterId) && ci.skillRecastStep == 1 && ci.skillRecastWindowTicks > 0;
            boolean isChioriFirstStep = "chiori".equals(ci.characterId) && ci.skillRecastStep == 1 && ci.skillRecastWindowTicks > 0;
            boolean isTartagliaStance = "tartaglia".equals(ci.characterId);
            boolean isKinichGrappleOpen = "kinich".equals(ci.characterId) && data.kinichGrappleTicks > 0;
            boolean isVesnaSpecialE = "vesna".equals(ci.characterId) && bypassCdForToggle;
            boolean skipCdSpend = !isDurinSecondTap && (bypassCdForToggle
                    || isOdetteFirstStep
                    || isFreminetFirstStep
                    || isChioriFirstStep
                    || isTartagliaStance
                    || isKinichGrappleOpen
                    || ("durin".equals(ci.characterId) && data.durinFormWindowTicks > 0 && data.durinForm == 0));
            if (isVesnaSpecialE && ci.skillCooldownTicks <= 0) {
                ci.skillCooldownTicks = 20; // Brief 1s lockout after Special E
            }
            if (!skipCdSpend) {
                int baseCustomCd = resolveCustomSkillBaseCooldown(ci.characterId, def.skillCooldownTicks(), held);
                int customCd = computeAdjustedSkillCd(data, ci, baseCustomCd);
                if ("xiao".equals(ci.characterId) && data.xiaoC6FreeSkillTicks > 0) {
                    customCd = 4; // Xiao C6 1s free E spam window!
                }
                consumeSkillChargeOrStartCd(data, ci, customCd);
            }
            com.genshincraft.gcsim.GcsimCombatBridge.onSkillCast(world, player, data, ci, stats, held);
            PartyManager.syncToClient(player);
            return;
        }
        if (handleCharacterSpecificTapHold(world, player, data, ci, def, stats, scaling, talentFactor, held, holdRatio)) {
            return;
        }

        // === 3. GENERAL SKILL STYLE EXECUTION (WITH RICH VFX + HOLD BOOST) ===
        // Shenhe Spring Spirit Summoning: Tap = 5 Icy Quills, Hold = 7 Icy Quills (buffs all party Cryo hits!)
        if ("shenhe".equals(ci.characterId)) {
            data.shenheQuillCharges = held ? 7 : 5;
            data.shenheQuillBonus = stats.totalAtk() * (held ? 0.55 : 0.45) * talentFactor;
            GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                    "ICY QUILLS ×" + data.shenheQuillCharges + "!", Element.CRYO.argbColor(), true, true);
        }
        int cd = computeAdjustedSkillCd(data, ci, def.skillCooldownTicks() + (held ? 40 : 0));
        consumeSkillChargeOrStartCd(data, ci, cd);
        double holdMult = held ? 1.38 : 1.0;

        List<LivingEntity> aoeTargets = world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(held ? 8.5 : 6.5, 3.5, held ? 8.5 : 6.5),
                e -> ElementalCombatEngine.canAffectEntity(player, e));

        switch (def.skillStyle()) {
            case VORTEX_PULL -> {
                Vec3 center = pos.add(look.scale(3.0));
                double radius = held ? 9.5 : 7.5;
                AbilityVfxEngine.playVortex(world, center.x, center.y, center.z, el, (float) radius, held ? 0.80f : 0.55f);
                List<LivingEntity> pulled = world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, radius * 2, 6.0, radius * 2),
                        e -> ElementalCombatEngine.canAffectEntity(player, e));
                for (LivingEntity mob : pulled) {
                    Vec3 toCenter = center.subtract(mob.position()).scale(held ? 0.55 : 0.42);
                    mob.push(toCenter.x, held ? 0.38 : 0.28, toCenter.z);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * holdMult, talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, false);
                }
                if ("mizuki".equals(ci.characterId)) {
                    // Mizuki Dreamdrifter state: floating & pulsing rapid EM-scaled Anemo Swirls!
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_mizuki", "mizuki", Element.ANEMO, pos.x, pos.y, pos.z,
                            true, 160, 20, scaling, 0.95 * talentFactor));
                }
            }
            case DASH_STRIKE -> {
                double dashScale = held ? 1.55 : 1.15;
                double upBoost = ("alhaitham".equals(ci.characterId) || "chiori".equals(ci.characterId))
                        ? Math.max(0.28, look.y * dashScale * 0.85 + 0.26)
                        : (held ? 0.36 : 0.22);
                launchPlayer(player, look.x * dashScale, upBoost, look.z * dashScale);
                Vec3 mid = pos.add(look.scale(2.8)).add(0, 0.8, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        mid.x, mid.y, mid.z, yaw, pitch, held ? 4.4f : 3.2f, 0.40f, el.rgbColor(), 4);
                AbilityVfxEngine.playShockwave(world, mid.x, pos.y + 0.1, mid.z, el, held ? 6.5f : 4.5f, 0.42f);
                AABB path = player.getBoundingBox().inflate(held ? 9.5 : 7.5, 3.5, held ? 9.5 : 7.5);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, path,
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if ("xilonen".equals(ci.characterId)) {
                        data.xilonenSampleHits = 0;
                        AuraState mobAura = GenshinAttachments.getAura(mob);
                        for (Element pech : new Element[]{Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.GEO}) {
                            mobAura.applyNamedResShred("xilonen", pech, 0.36, 300);
                        }
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * holdMult, talentFactor, def.skillGaugeUnits(),
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                }
                if ("alyosha".equals(ci.characterId)) {
                    // Alyosha Voltaic Pike leaves a crackling off-field Electro discharge field!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_alyosha_e", "alyosha", Element.ELECTRO, mid.x, pos.y, mid.z,
                            false, 180, 26, scaling, 0.90 * talentFactor));
                }
            }
            case OFF_FIELD_TURRET -> {
                boolean isEscoffier = "escoffier".equals(ci.characterId);
                boolean follows = "furina".equals(ci.characterId) || isEscoffier;
                Vec3 turPos;
                if (isEscoffier) {
                    float yRad = (float) Math.toRadians(-player.getYRot());
                    double rightX = -Math.cos(yRad);
                    double rightZ = Math.sin(yRad);
                    turPos = pos.add(rightX * 0.92 - Math.sin(yRad) * 0.25, 1.52, rightZ * 0.92 - Math.cos(yRad) * 0.25);
                } else {
                    turPos = pos.add(look.scale(2.5)).add(0, 1.2, 0);
                }
                AbilityVfxEngine.playFieldCircle(world, turPos.x, pos.y, turPos.z, el, 4.0f, 0.75f);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                        turPos.x, turPos.y, turPos.z, yaw, pitch, 1.8f, 0.65f, el.rgbColor(), 1);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "turret_" + ci.characterId, ci.characterId, el, turPos.x, turPos.y, turPos.z,
                        follows, isEscoffier ? 400 : 280, isEscoffier ? 20 : 28, scaling, 1.25 * talentFactor));
                if ("chiori".equals(ci.characterId)) {
                    // Chiori deploys 2nd Tamoto doll when paired with Geo ally/construct or at C1+!
                    long geoCount = data.getPartyElements().stream().filter(e -> e == Element.GEO).count();
                    if (ci.constellation >= 1 || geoCount >= 2) {
                        Vec3 secondPos = pos.add(-look.z * 2.2, 1.2, look.x * 2.2);
                        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                                "turret_chiori_2", "chiori", Element.GEO, secondPos.x, secondPos.y, secondPos.z,
                                false, 340, 32, scaling, 1.15 * talentFactor));
                    }
                    ci.infusionTicks = Math.max(ci.infusionTicks, 100);
                }
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * 0.85, talentFactor, 1.0f,
                            ci.characterId + "_e_init", true, false, false, false);
                }
                if ("kokomi".equals(ci.characterId) || "yaoyao".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "heal_pulse_" + ci.characterId, ci.characterId, el, turPos.x, turPos.y, turPos.z,
                            false, 240, 40, stats.maxHp(), 0.08));
                }
            }
            case ORBIT_RING -> {
                boolean heals = (def.role() == CharacterRole.HEALER_SUPPORT);
                if ("barbara".equals(ci.characterId)) {
                    data.barbaraLoopTicks = 300;
                    data.barbaraHasA4 = ci.hasA4Passive();
                    // Authentic Barbara E: self-applies Hydro for EXACTLY 1 tick on cast!
                    ElementalCombatEngine.applyTransientSelfElement(world, player, Element.HYDRO, 1);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BARBARA_SKILL_BURST,
                            pos.x, pos.y + 0.95, pos.z, (float) Math.toRadians(-player.getYRot()), 0f,
                            1.58f, 1.65f, 0x72E4FF, 0);
                } else if ("xingqiu".equals(ci.characterId)) {
                    // Authentic Xingqiu E brief self-Hydro application!
                    ElementalCombatEngine.applySelfElement(world, player, Element.HYDRO, 0.5f, "self_xingqiu");
                }
                if (!"barbara".equals(ci.characterId)) {
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, el, 4.5f, 0.75f);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, el, 5.5f, 0.45f);
                }
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        heals ? "heal_ring_" + ci.characterId : "ring_" + ci.characterId,
                        ci.characterId, el, pos.x, pos.y, pos.z,
                        true, 300, "barbara".equals(ci.characterId) ? 72 : 36, scaling, (heals ? 0.85 : 1.45) * talentFactor));
                if (heals) {
                    float initHeal = (float) (2.2 + stats.maxHp() * 0.09) * (float) (1.0 + stats.healingBonus());
                    PartyManager.healCharacter(player, ci, initHeal, false);
                }
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.0f,
                            ci.characterId + "_e", true, false, false, false);
                }
            }
            case SHIELD_CAST -> {
                float shieldBase = (float) (6.5 + scaling * 0.85 * talentFactor) * (held ? 1.35f : 1.0f);
                GenshinAttachments.getAura(player).grantShield(el, shieldBase, held ? 360 : 300, ci.characterId);
                AbilityVfxEngine.playShieldDome(world, player, el, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, el, held ? 6.5f : 4.8f, 0.48f);
                if ("xinyan".equals(ci.characterId)) {
                    // Xinyan Shield pulses periodic Pyro waves!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_xinyan", "xinyan", Element.PYRO, pos.x, pos.y, pos.z,
                            true, 240, 40, scaling, 0.85 * talentFactor));
                } else if ("layla".equals(ci.characterId)) {
                    // Layla Shield fires periodic homing Shooting Stars!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_layla", "layla", Element.CRYO, pos.x, pos.y + 1.4, pos.z,
                            true, 240, 30, scaling, 0.82 * talentFactor));
                } else if ("citlali".equals(ci.characterId)) {
                    // Citlali Shield summons Itzpapa pulsing off-field Cryo AoE!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_citlali", "citlali", Element.CRYO, pos.x, pos.y, pos.z,
                            true, 320, 32, scaling, 1.15 * talentFactor));
                }
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * holdMult, talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, true);
                }
            }
            case INFUSION_ENTER -> {
                ci.infusionTicks = 200;
                if ("hu_tao".equals(ci.characterId)) {
                    if (player.getHealth() > 4f) {
                        float nextHp = Math.max(2f, player.getHealth() * 0.70f);
                        player.setHealth(nextHp);
                        ci.currentHp = nextHp;
                        com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(data, ci);
                    }
                    // Authentic Hu Tao Paramita Papilio: converts Max HP -> massive Flat ATK (capped at 400% Base ATK)!
                    double hpToAtk = Math.min(stats.baseAtk() * 4.0, stats.maxHp() * 0.42 * talentFactor);
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("hutao_e_hp_atk", "hu_tao", false, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 180).flatAtk(hpToAtk));
                    data.gcsim.setStatus("hutao_e_active", "hu_tao", 180);
                    // A1 Flutter By: +12% party CRIT Rate for 8s after Paramita Papilio!
                    if (ci.hasA1Passive()) {
                        data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("hutao_a1_cr", "hu_tao", true, false, null,
                                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 340).critRate(0.12));
                    }
                }
                if ("wanderer".equals(ci.characterId)) {
                    // Wanderer E: Authentic Creative Flight with Kuugoryoku bar (1x normal, 2x Shift speedup, 4x ascending!)
                    startWandererFlight(player, data, ci);
                } else if ("chasca".equals(ci.characterId) || "ifa".equals(ci.characterId)) {
                    launchPlayer(player, look.x * 0.35, 0.86, look.z * 0.35);
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
                }
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, el, 4.8f, 0.45f);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, def.weaponType(), el, 3, true, null);
                List<LivingEntity> front = findTargetsInFront(world, player, 6.0, def.weaponType().isRanged());
                for (LivingEntity mob : front) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                }
            }
            case MARK_CHAIN -> {
                if ("raiden".equals(ci.characterId)) data.raidenEyeTicks = 500;
                if ("mitya".equals(ci.characterId)) {
                    // Mitya chains Electro seals that pulse periodically across nearby foes!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_mitya_e", "mitya", Element.ELECTRO, pos.x + look.x * 3.0, pos.y, pos.z + look.z * 3.0,
                            false, 200, 28, scaling, 0.95 * talentFactor));
                }
                double rad = "nahida".equals(ci.characterId) ? 6.8 : 9.5;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, el, (float) rad, 0.55f);
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, el, (float) rad, 0.75f);
                AABB wide = player.getBoundingBox().inflate(rad, 4.0, rad);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, wide,
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if ("nahida".equals(ci.characterId)) {
                        GenshinAttachments.getAura(mob).applySeedOfSkandha(500);
                        AbilityVfxEngine.playCameraLockMark(world, mob, Element.DENDRO);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
            }
            case RANGED_SHOT -> {
                List<LivingEntity> line = findTargetsInFront(world, player, held ? 20.0 : 16.0, true);
                AbilityVfxEngine.playWeaponAttackVfx(world, player,
                        def.weaponType() == WeaponType.CATALYST ? WeaponType.CATALYST : WeaponType.BOW,
                        el, 3, true, line.isEmpty() ? null : line.get(0));
                if ("traveler_hydro".equals(ci.characterId)) {
                    // Hydro Traveler rapid Dewdrop water stream pulsing 4 rapid Hydro hits!
                    spawnMultiHitBurst(data, ci.characterId, Element.HYDRO, pos.add(look.scale(4.5)), true, 4, 6, scaling, def.skillMultiplier() * 0.35 * talentFactor);
                }
                if ("charlotte".equals(ci.characterId)) {
                    // Charlotte Snappy Silhouette marks enemies for periodic Cryo hits!
                    for (LivingEntity mob : line) {
                        GenshinAttachments.getAura(mob).applyCharlotteMark(held ? 240 : 120, player.getUUID(), scaling, talentFactor);
                    }
                    Vec3 markPos = line.isEmpty() ? pos.add(look.scale(5.0)) : line.get(0).position();
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_charlotte", "charlotte", Element.CRYO, markPos.x, markPos.y + 1.0, markPos.z,
                            false, 180, 30, scaling, 0.78 * talentFactor));
                }
                if ("ifa".equals(ci.characterId)) {
                    float ifaHeal = (float) (1.8 + stats.em() * 0.008 + stats.totalAtk() * 0.14) * (float) (1.0 + stats.healingBonus());
                    PartyManager.healEntireParty(player, ifaHeal, false);
                }
                if ("dori".equals(ci.characterId) && ci.constellation >= 6) {
                    ci.infusionTicks = Math.max(ci.infusionTicks, 60);
                }
                for (LivingEntity mob : line) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * holdMult, talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
                if ("navia".equals(ci.characterId)) ci.infusionTicks = Math.max(ci.infusionTicks, 100);
            }
            case TEAM_BUFF_HEAL -> {
                float healAmt = (float) (3.0 + stats.maxHp() * 0.14) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, healAmt, false);
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, el, 5.5f, 0.75f);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.4, pos.z, 10, 0.9, 0.5, 0.9, 0.02);
                if ("baizhu".equals(ci.characterId)) {
                    // Gossamer Sprite strikes Dendro 3 times!
                    spawnMultiHitBurst(data, "baizhu", Element.DENDRO, pos.add(look.scale(3.0)), true, 2, 8, scaling, def.skillMultiplier() * 0.45 * talentFactor);
                }
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
            }
            case CLEAVE -> {
                if ("ayaka".equals(ci.characterId)) ci.infusionTicks = Math.max(ci.infusionTicks, 160);
                if ("chongyun".equals(ci.characterId)) {
                    ci.infusionTicks = Math.max(ci.infusionTicks, 200);
                    data.chongyunFieldTicks = 200; // Authentic 10s party-wide melee Cryo infusion field!
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.CRYO, 6.2f, 1.0f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "✦ FROST FIELD (PARTY CRYO INFUSION)!", Element.CRYO.argbColor(), false, true);
                }
                if ("kaveh".equals(ci.characterId)) {
                    for (DendroCoreEntity core : world.getEntitiesOfClass(DendroCoreEntity.class,
                            player.getBoundingBox().inflate(10.0), DendroCoreEntity::isAlive)) {
                        core.triggerKavehRupture(world, player, ci.level, stats.em());
                    }
                }
                AbilityVfxEngine.playWeaponAttackVfx(world, player, def.weaponType(), el, 3, true, null);
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.0, pos.y, pos.z + look.z * 2.0, el, held ? 6.0f : 4.5f, 0.42f);
                List<LivingEntity> front = findTargetsInFront(world, player, held ? 7.5 : 6.0, false);
                for (LivingEntity mob : front) {
                    if ("eula".equals(ci.characterId) && held) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        ma.applyNamedResShred("eula_e", Element.CRYO, 0.25, 160);
                        ma.applyNamedResShred("eula_e", Element.PHYSICAL, 0.25, 160);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * holdMult, talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                    if ("kaeya".equals(ci.characterId) && ci.hasA1Passive()) {
                        PartyManager.healCharacter(player, ci, (float) (scaling * 0.18), false);
                    }
                }
            }
        }

        if ("nefer".equals(ci.characterId)) {
            consumeNeferSeeds(world, player, ci, stats, 3);
        }

        // Geo Elemental Skills shatter nearby ores on path / AoE even without mobs (1U = Stone Pickaxe, 2U = Iron Pickaxe!)
        if (el == Element.GEO) {
            float skillGeoGauge = (held || def.skillStyle() == CharacterDef.SkillStyle.SHIELD_CAST
                    || def.skillStyle() == CharacterDef.SkillStyle.CLEAVE || def.skillGaugeUnits() >= 1.5f) ? 2.0f : 1.0f;
            if (def.skillStyle() == CharacterDef.SkillStyle.RANGED_SHOT || def.skillStyle() == CharacterDef.SkillStyle.DASH_STRIKE) {
                ElementalOreBreaker.breakOresAlongPath(world, player,
                        player.getEyePosition().add(0, -0.35, 0), look,
                        held ? 12.0 : 8.5, held ? 2.4 : 1.85, skillGeoGauge);
            } else {
                ElementalOreBreaker.breakOresInSphere(world, player,
                        pos.add(0, 0.6, 0), held ? 5.8 : 4.2, skillGeoGauge);
            }
        }

        finishSkillCast(world, player, el, def.skillName() + (held ? " (Hold)" : ""), def.skillParticles() + (held ? 1 : 0));
    }

    /**
     * Authentic Nahida / Charlotte Hold-E Camera Viewfinder snap!
     * Marks & damages up to 8 (Nahida) / 5 (Charlotte) scanned enemies at up to 24 blocks,
     * AND for Nahida harvests nearby collectible flowers/mushrooms/fungi in her viewfinder cone!
     */
    public static void castViewfinderSkill(ServerPlayer player, List<Integer> lockedEntityIds) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko || !SkillKitRules.isViewfinderHoldSkill(ci.characterId)) {
            castElementalSkill(player, true);
            return;
        }
        CharacterDef def = ci.def();
        if (ci.skillCooldownTicks > 0) {
            player.sendOverlayMessage(Component.literal(def.skillName() + " on cooldown (" + String.format("%.1fs", ci.skillCooldownTicks / 20.0) + ")")
                    .withStyle(s -> s.withColor(0xFFAA66)));
            return;
        }

        ServerLevel world = player.level();
        ComputedStats stats = data.computeStats(ci);
        double scaling = def.extractScalingValue(stats, ci.level);
        double talentFactor = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        Element el = def.element();
        boolean isNahida = "nahida".equals(ci.characterId);
        int maxTargets = SkillKitRules.viewfinderMaxTargets(ci.characterId);
        double maxRange = SkillKitRules.viewfinderRange(ci.characterId) + 4.0;

        int cd = computeAdjustedSkillCd(data, ci, isNahida ? 120 : 220);
        consumeSkillChargeOrStartCd(data, ci, cd);

        Set<LivingEntity> targets = new LinkedHashSet<>();
        if (lockedEntityIds != null) {
            for (int eid : lockedEntityIds) {
                if (targets.size() >= maxTargets) break;
                Entity e = world.getEntity(eid);
                if (e instanceof LivingEntity mob && ElementalCombatEngine.canAffectEntity(player, mob)
                        && mob.distanceToSqr(player) <= maxRange * maxRange) {
                    targets.add(mob);
                }
            }
        }
        // If player snapped immediately without sweeping, auto-lock enemies in their center cone
        if (targets.isEmpty()) {
            for (LivingEntity mob : findTargetsInFront(world, player, maxRange * 0.8, true)) {
                targets.add(mob);
                if (targets.size() >= maxTargets) break;
            }
        }

        AbilityVfxEngine.playFieldCircle(world, player.getX(), player.getY(), player.getZ(), el, 4.5f, 0.65f);
        for (LivingEntity mob : targets) {
            if (isNahida) {
                GenshinAttachments.getAura(mob).applySeedOfSkandha(500); // 25s linked Seed of Skandha!
            } else if ("charlotte".equals(ci.characterId)) {
                GenshinAttachments.getAura(mob).applyCharlotteMark(240, player.getUUID(), scaling, talentFactor); // 12s Focused Impression Cryo DoT!
            }
            AbilityVfxEngine.playCameraLockMark(world, mob, el);
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                    scaling, def.skillMultiplier() * 1.45, talentFactor, 1.5f,
                    ci.characterId + "_e_hold", true, false, false, false);
        }
        if (!isNahida && "charlotte".equals(ci.characterId) && !targets.isEmpty()) {
            // Charlotte Focused Impression: 12s periodic Cryo marks!
            Vec3 markCenter = targets.iterator().next().position();
            replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                    "turret_charlotte", "charlotte", Element.CRYO, markCenter.x, markCenter.y + 1.0, markCenter.z,
                    false, 240, 28, scaling, 0.92 * talentFactor));
        }

        int harvested = isNahida ? harvestFloraInViewfinder(world, player, 6) : 0;
        String suffix = isNahida
                ? " (" + targets.size() + " Linked" + (harvested > 0 ? ", +" + harvested + " Flora!" : "!") + ")"
                : " (" + targets.size() + " Snapped!)";

        GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.COMBAT_VIEWFINDER_SNAP, SoundSource.PLAYERS, 0.92f, 1.0f);
        GenshinSounds.playCharacterSkill(world, player.position(), ci.characterId, el, true);
        PartyManager.grantElementalParticles(player, el, def.skillParticles() + (targets.isEmpty() ? 0 : 1));
        GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.35, player.getZ(),
                def.skillName() + suffix, el.argbColor(), true, true);
        PartyManager.syncToClient(player);
    }

    /** Nahida Hold-E signature exploration perk: harvests up to {@code maxCount} nearby flowers/mushrooms/fungi in her viewfinder cone! */
    private static int harvestFloraInViewfinder(ServerLevel world, ServerPlayer player, int maxCount) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        BlockPos origin = player.blockPosition();
        int harvested = 0;
        for (int r = 1; r <= 11 && harvested < maxCount; r++) {
            for (int dy = -2; dy <= 3 && harvested < maxCount; dy++) {
                for (int dx = -r; dx <= r && harvested < maxCount; dx++) {
                    for (int dz = -r; dz <= r && harvested < maxCount; dz++) {
                        if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                        BlockPos bp = origin.offset(dx, dy, dz);
                        BlockState st = world.getBlockState(bp);
                        if (!isNahidaHarvestable(st)) continue;
                        Vec3 toBlock = Vec3.atCenterOf(bp).subtract(eye).normalize();
                        if (toBlock.dot(look) < 0.55) continue;

                        ItemStack drop = st.is(Blocks.SWEET_BERRY_BUSH)
                                ? new ItemStack(Items.SWEET_BERRIES, 2)
                                : new ItemStack(st.getBlock().asItem(), 1);
                        if (!drop.isEmpty()) {
                            BlockPos normPos = com.genshincraft.world.WorldGenPlantTracker.normalizePlantPos(world, bp, st);
                            String pKey = com.genshincraft.data.GenshinWorldData.plantKey(
                                    world.dimension().identifier().toString(), normPos);
                            world.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
                            if (!player.getInventory().add(drop)) {
                                player.spawnAtLocation(world, drop);
                            }
                            com.genshincraft.world.WorldGenPlantTracker.tryHealOnWorldGenPlantPickup(player, pKey);
                            ElementalCombatEngine.spawnElementParticles(world, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, Element.DENDRO, 6);
                            harvested++;
                        }
                    }
                }
            }
        }
        return harvested;
    }

    public static boolean isNahidaHarvestable(BlockState st) {
        return st.is(BlockTags.FLOWERS)
                || st.is(Blocks.RED_MUSHROOM) || st.is(Blocks.BROWN_MUSHROOM)
                || st.is(Blocks.CRIMSON_FUNGUS) || st.is(Blocks.WARPED_FUNGUS)
                || st.is(Blocks.LILY_PAD) || st.is(Blocks.NETHER_SPROUTS)
                || st.is(Blocks.SPORE_BLOSSOM) || st.is(Blocks.PINK_PETALS)
                || st.is(Blocks.SWEET_BERRY_BUSH);
    }

    // =========================================================================
    // CHARACTER-SPECIFIC CHARGED ATTACKS, CONTINUOUS HOLD-LMB MORPHS/BEAMS,
    // AND HOLD-RUN / HOLD-SHIFT ALTERNATE SPRINTS!
    // =========================================================================

    private static void detonateKeqingStiletto(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                               CharacterInstance ci, CharacterDef def, ComputedStats stats, double scaling) {
        data.keqingStilettoTicks = 0;
        ci.skillRecastStep = 0;
        ci.skillRecastWindowTicks = 0;
        consumeSkillChargeOrStartCd(data, ci, def.skillCooldownTicks());
        AbilityVfxEngine.playShockwave(world, data.keqingStilettoX, data.keqingStilettoY, data.keqingStilettoZ, Element.ELECTRO, 5.5f, 0.45f);
        AABB detBox = AABB.ofSize(new Vec3(data.keqingStilettoX, data.keqingStilettoY, data.keqingStilettoZ), 11.0, 5.0, 11.0);
        double skillTf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, detBox, e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                    scaling, def.skillMultiplier() * 1.45, skillTf,
                    2.0f, "keqing_thunderclap", true, false, false, false);
        }
        GenshinNetworking.broadcastPopup(world, data.keqingStilettoX, data.keqingStilettoY + 1.5, data.keqingStilettoZ,
                "THUNDERCLAP SLASH!", Element.ELECTRO.argbColor(), true, true);
    }

    private static boolean handleSpecialChargedAttack(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                      CharacterInstance ci, CharacterDef def, ComputedStats stats,
                                                      Element attackElement, double scaling, double mv, double talentFactor,
                                                      List<LivingEntity> frontTargets) {
        HoldAttackAndSprintRules.HoldAttackStyle style = HoldAttackAndSprintRules.holdAttackStyle(ci.characterId);
        if (style == HoldAttackAndSprintRules.HoldAttackStyle.STANDARD_CHARGED
                || HoldAttackAndSprintRules.isContinuousHoldAttack(ci.characterId)) {
            return false;
        }
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        switch (style) {
            case FROSTFLAKE_BLOOM -> {
                LivingEntity primary = frontTargets.isEmpty() ? null : frontTargets.get(0);
                Vec3 impact = primary != null ? primary.position().add(0, primary.getBbHeight() * 0.5, 0) : eye.add(look.scale(16.0));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.CRYO, 3, true, primary);
                AbilityVfxEngine.playShockwave(world, impact.x, impact.y, impact.z, Element.CRYO, 6.8f, 0.55f);
                GenshinSounds.playCharacterAttack(world, impact, ci.characterId, WeaponType.BOW, true, 3);
                if (primary != null) {
                    ElementalCombatEngine.dealElementalHit(world, player, primary, ci, stats, Element.CRYO,
                            scaling, mv * 0.95, talentFactor, 1.0f, "ganyu_arrow", true, true, false, false);
                }
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impact, 13.0, 5.5, 13.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, mv * 1.55, talentFactor, 1.5f, "ganyu_bloom", true, true, false, false);
                }
                GenshinNetworking.broadcastPopup(world, impact.x, impact.y + 1.5, impact.z, "FROSTFLAKE BLOOM!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case WREATH_HOMING -> {
                LivingEntity primary = frontTargets.isEmpty() ? null : frontTargets.get(0);
                Vec3 impact = primary != null ? primary.position().add(0, primary.getBbHeight() * 0.5, 0) : eye.add(look.scale(15.0));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.DENDRO, 3, true, primary);
                if (primary != null) {
                    ElementalCombatEngine.dealElementalHit(world, player, primary, ci, stats, Element.DENDRO,
                            scaling, mv, talentFactor, 1.0f, "tighnari_wreath", true, true, false, false);
                }
                List<LivingEntity> nearby = world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impact, 20.0, 8.0, 20.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
                if (!nearby.isEmpty()) {
                    for (int k = 0; k < 4; k++) {
                        LivingEntity homed = nearby.get(k % nearby.size());
                        Vec3 diff = homed.position().add(0, homed.getBbHeight() * 0.5, 0).subtract(impact);
                        float hYaw = (float) Math.atan2(-diff.x, diff.z);
                        float hPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                                impact.x, impact.y + 0.4, impact.z, hYaw, hPitch,
                                (float) Math.max(1.5, diff.length()), 0.30f, Element.DENDRO.rgbColor(), 1);
                        ElementalCombatEngine.dealElementalHit(world, player, homed, ci, stats, Element.DENDRO,
                                scaling, mv * 0.48, talentFactor, 1.0f, "tighnari_cluster_" + k, true, true, false, false);
                    }
                    GenshinNetworking.broadcastPopup(world, impact.x, impact.y + 1.6, impact.z, "4× CLUSTERBLOOM!", Element.DENDRO.argbColor(), false, true);
                }
                return true;
            }
            case PROP_ARROW -> {
                LivingEntity primary = frontTargets.isEmpty() ? null : frontTargets.get(0);
                Vec3 impact = primary != null ? primary.position().add(0, 0.5, 0) : eye.add(look.scale(14.0));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.PYRO, 3, true, primary);
                AbilityVfxEngine.playShockwave(world, impact.x, impact.y, impact.z, Element.PYRO, 5.5f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impact, 10.0, 4.5, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, mv * 1.35, talentFactor, 1.5f, "lyney_prop", true, true, false, false);
                }
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "turret_lyney", "lyney", Element.PYRO, impact.x, impact.y + 0.5, impact.z,
                        false, 160, 32, scaling, 1.25 * talentFactor));
                GenshinNetworking.broadcastPopup(world, impact.x, impact.y + 1.5, impact.z, "GRIN-MALKIN HAT!", Element.PYRO.argbColor(), false, true);
                return true;
            }
            case HURRICANE_VORTEX -> {
                LivingEntity primary = frontTargets.isEmpty() ? null : frontTargets.get(0);
                Vec3 impact = primary != null ? primary.position() : eye.add(look.scale(14.0));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.ANEMO, 3, true, primary);
                AbilityVfxEngine.playVortex(world, impact.x, impact.y, impact.z, Element.ANEMO, 6.5f, 0.65f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impact, 13.0, 5.0, 13.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 pull = impact.subtract(mob.position()).scale(0.45);
                    mob.push(pull.x, 0.25, pull.z);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, mv * 1.25, talentFactor, 1.5f, "faruzan_collapse", true, true, false, false);
                }
                GenshinNetworking.broadcastPopup(world, impact.x, impact.y + 1.5, impact.z, "PRESSURIZED COLLAPSE!", Element.ANEMO.argbColor(), false, true);
                return true;
            }
            case JUDGEMENT_CUT -> {
                Vec3 center = eye.add(look.scale(3.6)).add(0, -0.25, 0);
                Element slashEl = ci.infusionTicks > 0 ? Element.CRYO : attackElement;
                for (int k = 0; k < 3; k++) {
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                            center.x, center.y + (k - 1) * 0.25, center.z, yaw, pitch, 3.6f, 0.36f, slashEl.rgbColor(), k);
                }
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.2, center.z, slashEl, 4.5f, 0.36f);
                GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.SWORD, true, 3);
                List<LivingEntity> cone = findTargetsInFront(world, player, 6.8, false);
                for (LivingEntity mob : cone) {
                    for (int h = 0; h < 3; h++) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, slashEl,
                                scaling, mv * 0.56, talentFactor, h == 0 ? 1.0f : 0f,
                                "ayaka_ca_" + h, h == 0, true, false, false);
                    }
                    triggerCoordinatedNormalAttacks(world, player, data, mob);
                }
                return true;
            }
            case ARKHE_TOGGLE -> {
                data.furinaPneumaMode = !data.furinaPneumaMode;
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.HYDRO, 4.2f, 0.65f);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.SWORD, Element.HYDRO, 3, true, null);
                GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.SWORD, true, 3);
                // Immediately convert active Salon Solitaire / Singer of Many Waters deployable!
                boolean hadFurinaSummon = data.deployables.removeIf(d -> "turret_furina".equals(d.kind) || "heal_pulse_furina".equals(d.kind));
                if (hadFurinaSummon) {
                    Vec3 turPos = pos.add(look.scale(2.0)).add(0, 1.2, 0);
                    double skillTf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
                    if (data.furinaPneumaMode) {
                        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                                "heal_pulse_furina", "furina", Element.HYDRO, turPos.x, turPos.y, turPos.z,
                                false, 300, 36, stats.maxHp(), 0.11));
                    } else {
                        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                                "turret_furina", "furina", Element.HYDRO, turPos.x, turPos.y, turPos.z,
                                true, 300, 24, scaling, 1.35 * skillTf));
                    }
                }
                for (LivingEntity mob : findTargetsInFront(world, player, 5.2, false)) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, mv, talentFactor, 1.0f, "furina_arkhe", true, true, false, false);
                }
                String modeName = data.furinaPneumaMode ? "Pneuma (Healing Oceanid)" : "Ousia (Salon Solitaire DPS)";
                player.sendOverlayMessage(Component.literal("✦ Furina Arkhe Alignment -> " + modeName)
                        .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
                return true;
            }
            case POLEARM_DRILL -> {
                launchPlayer(player, look.x * 1.12, Math.max(0.14, player.getDeltaMovement().y + 0.10), look.z * 1.12);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.POLEARM, attackElement, 3, true, null);
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.8, pos.y + 0.1, pos.z + look.z * 2.8, attackElement, 4.2f, 0.38f);
                GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.POLEARM, true, 3);
                List<LivingEntity> drillHits = findTargetsInFront(world, player, 6.8, false);
                for (LivingEntity mob : drillHits) {
                    double drillMult = "hu_tao".equals(ci.characterId) && ci.infusionTicks > 0 ? mv * 1.38 : mv * 1.15;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, attackElement,
                            scaling, drillMult, talentFactor, attackElement == Element.PHYSICAL ? 0f : 1.5f,
                            ci.characterId + "_drill", true, true, false, false);
                    triggerCoordinatedNormalAttacks(world, player, data, mob);
                }
                return true;
            }
            case KESAGIRI_SLASH -> {
                Element hitEl = ci.infusionTicks > 0 ? Element.GEO : attackElement;
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, hitEl, 3, true, null);
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.4, pos.y, pos.z + look.z * 2.4, hitEl, 5.5f, 0.45f);
                GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.CLAYMORE, true, 3);
                for (LivingEntity mob : findTargetsInFront(world, player, 6.2, false)) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, hitEl,
                            scaling, mv * 1.42, talentFactor, hitEl == Element.PHYSICAL ? 0f : 1.5f,
                            "itto_kesagiri", true, true, false, true);
                    triggerCoordinatedNormalAttacks(world, player, data, mob);
                }
                return true;
            }
            case CATALYST_SIGIL -> {
                LivingEntity primary = frontTargets.isEmpty() ? null : frontTargets.get(0);
                Vec3 impact = primary != null ? primary.position().add(0, 0.5, 0) : eye.add(look.scale(7.5));
                Element el = def.element();
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CATALYST, el, 3, true, primary);
                if ("wriothesley".equals(ci.characterId)) {
                    AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.2, pos.y + 0.5, pos.z + look.z * 2.2, Element.CRYO, 4.8f, 0.42f);
                    PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * 0.22), false);
                    world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 5, 0.4, 0.3, 0.4, 0.02);
                    for (LivingEntity mob : findTargetsInFront(world, player, 5.5, false)) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, mv * 1.45, talentFactor, 1.5f, "wrio_vaulting", true, true, false, true);
                    }
                    return true;
                }
                if ("shikanoin_heizou".equals(ci.characterId)) {
                    AbilityVfxEngine.playVortex(world, pos.x + look.x * 2.5, pos.y, pos.z + look.z * 2.5, Element.ANEMO, 5.2f, 0.50f);
                } else if ("klee".equals(ci.characterId) || "yanfei".equals(ci.characterId)) {
                    AbilityVfxEngine.playBurstPillar(world, impact.x, impact.y, impact.z, Element.PYRO, 5.2f, true);
                } else if ("nahida".equals(ci.characterId)) {
                    AbilityVfxEngine.playFieldCircle(world, impact.x, impact.y, impact.z, Element.DENDRO, 5.8f, 0.65f);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NAHIDA_DRAG_BOX,
                            impact.x, player.getY() + 0.14, impact.z, yaw, 0f, 3.6f, 0.75f, 0x8CFF48, 0);
                } else {
                    AbilityVfxEngine.playShockwave(world, impact.x, impact.y, impact.z, el, 5.2f, 0.45f);
                }
                GenshinSounds.playCharacterAttack(world, impact, ci.characterId, WeaponType.CATALYST, true, 3);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(impact, 10.5, 4.5, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if ("nahida".equals(ci.characterId)) AbilityVfxEngine.playCameraLockMark(world, mob, Element.DENDRO);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, mv * 1.25, talentFactor, 1.5f, ci.characterId + "_ca", true, true, false,
                            "klee".equals(ci.characterId) || "yanfei".equals(ci.characterId) || el == Element.GEO);
                    triggerCoordinatedNormalAttacks(world, player, data, mob);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /**
     * Continuous Hold Left-Click channeling tick (called every 4 ticks while holding LMB on morph/beam/spin characters):
     * - Lauma: Spirit Envoy Stag Morph (high-speed glide + water-skimming + luminous stag aura + pass-through Dendro ticks!)
     * - Neuvillette: Equitable Judgment continuous 18-block piercing Hydro Pump laser!
     * - Arlecchino: Crimson Moon Wing Glide over land & water!
     * - Claymore Spinners (Noelle/Razor/Beidou/Xinyan/Chongyun/Mavuika): 360° Spinning Cyclone!
     */
    public static void handleChargedHoldTick(ServerPlayer player) {
        if (isPlayerIncapacitated(player) || HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko || !HoldAttackAndSprintRules.isContinuousHoldAttack(ci.characterId)) return;

        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();
        boolean firstTick = data.activeChannelTicks <= 0;
        data.activeChannelTicks = 12;

        // Continuous channeled Hold Attacks also drain hunger smoothly (respecting kit 0-cost passives like Neuvillette!)
        float chanHunger = CharacterSpecialPassives.computeChargedAttackHungerCost(data, ci);
        if (chanHunger > 0f) {
            player.causeFoodExhaustion(chanHunger * 0.25f);
        }

        double scaling = def.extractScalingValue(stats, ci.level);
        int effectiveNa = ci.normalTalent + CharacterSpecialPassives.bonusPartyNormalTalent(data);
        double tf = CharacterDef.talentLevelFactor(effectiveNa);
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        switch (HoldAttackAndSprintRules.holdAttackStyle(ci.characterId)) {
            case SPIRIT_ENVOY_MORPH -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 16, 2, true, false));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 16, 1, true, false));
                applyWaterSkimBuoyancy(world, player, true);

                // Luminous cyan-emerald Spirit Envoy Stag aura & trail!
                DustParticleOptions stagGlow = new DustParticleOptions(0x52FFCC, 1.55f);
                world.sendParticles(stagGlow, pos.x, pos.y + 1.0, pos.z, 10, 0.55, 0.45, 0.55, 0.02);
                world.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.75, pos.z, 3, 0.35, 0.2, 0.35, 0.01);
                if (firstTick) {
                    AbilityVfxEngine.playShieldDome(world, player, Element.DENDRO, 2.3f);
                    GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.CATALYST, true, 3);
                    player.sendOverlayMessage(Component.literal("✦ Spirit Envoy Stag Morph! Glide over water · Release [LMB] for Lunar-Dendro Burst!")
                            .withStyle(s -> s.withColor(0x66FFCC)));
                } else {
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                            pos.x, pos.y + 0.15, pos.z, 0f, 0f, 2.5f, 0.28f, 0x52FFCC, 0);
                }
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(3.4, 2.0, 3.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.chargedMultiplier() * 0.58, tf, 1.0f, "lauma_morph", false, true, false, false);
                }
            }
            case HYDRO_PUMP_BEAM -> {
                if (firstTick) {
                    PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * 0.16), false);
                    GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.CATALYST, true, 3);
                    player.sendOverlayMessage(Component.literal("✦ Equitable Judgment — Hydro Pump Active!")
                            .withStyle(s -> s.withColor(0x55DDFF)));
                }
                Vec3 beamStart = eye.add(look.scale(1.0)).add(0, -0.15, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        beamStart.x, beamStart.y, beamStart.z, yaw, pitch, 18.0f, 0.28f, 0x44CCFF, 1);
                DustParticleOptions hydroDust = new DustParticleOptions(0x44CCFF, 1.5f);
                for (int i = 2; i <= 16; i += 2) {
                    Vec3 p = beamStart.add(look.scale(i));
                    world.sendParticles(hydroDust, p.x, p.y, p.z, 2, 0.14, 0.14, 0.14, 0.0);
                }
                Vec3 tip = beamStart.add(look.scale(16.0));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                        tip.x, tip.y, tip.z, 0f, 0f, 2.8f, 0.24f, 0x44CCFF, 0);

                List<LivingEntity> beamHits = findTargetsInBeam(world, player, 18.0, 1.95);
                for (LivingEntity mob : beamHits) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.chargedMultiplier() * 0.88, tf, 1.0f, "neuvillette_pump", false, true, false, false);
                }
                if (!beamHits.isEmpty()) {
                    PartyManager.grantElementalParticles(player, Element.HYDRO, 1);
                }
            }
            case WINGED_DASH -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 16, 2, true, false));
                applyWaterSkimBuoyancy(world, player, true);
                // Left-side crimson feather embers matching Arlecchino's single asymmetrical red LEFT wing!
                Vec3 leftDir = new Vec3(look.z, 0, -look.x);
                if (leftDir.lengthSqr() > 0.001) leftDir = leftDir.normalize();
                DustParticleOptions crimson = new DustParticleOptions(0xFF2238, 1.55f);
                for (double dist : new double[]{0.85, 1.85, 2.75}) {
                    Vec3 wing = pos.add(0, 1.35 + dist * 0.22, 0).add(leftDir.scale(dist)).add(look.scale(-0.45 - dist * 0.18));
                    world.sendParticles(crimson, wing.x, wing.y, wing.z, 3, 0.16, 0.20, 0.16, 0.01);
                }
                if (firstTick) {
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.PYRO, 3.6f, 0.35f);
                    GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.POLEARM, true, 3);
                    player.sendOverlayMessage(Component.literal("✦ Crimson Moon Wing Glide! Release [LMB] for Blood-Debt Cleave!")
                            .withStyle(s -> s.withColor(0xFF5566)));
                }
            }
            case CLAYMORE_SPIN -> {
                Element spinEl = resolveAttackElement(data, ci, true);
                int rgb = spinEl == Element.PHYSICAL ? 0xE6EEF8 : (spinEl.rgbColor() & 0xFFFFFF);
                boolean noelleQ = "noelle".equals(ci.characterId) && data.noelleBurstTicks > 0;
                if ("noelle".equals(ci.characterId)) {
                    data.noelleSpinTicks = 10;
                    PartyManager.syncToClient(player);
                }
                float spinVisR = noelleQ ? 6.2f : 3.8f;
                double spinHitR = noelleQ ? 6.6 : 4.6;
                double spinScale = noelleQ ? (scaling + stats.totalDef() * (ci.constellation >= 6 ? 1.35 : 0.85)) : scaling;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CLAYMORE_SLAM,
                        pos.x, pos.y + 0.9, pos.z, yaw + (world.getGameTime() % 6) * 1.05f, 0f, spinVisR, 0.26f, rgb, 4);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                        pos.x, pos.y + 0.2, pos.z, 0f, 0f, spinVisR + 0.5f, 0.25f, rgb, 0);
                GenshinSounds.playCharacterAttack(world, pos, ci.characterId, WeaponType.CLAYMORE, true, (int) (world.getGameTime() % 4));
                List<LivingEntity> spinHits = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(spinHitR, 2.4, spinHitR), e -> ElementalCombatEngine.canAffectEntity(player, e));
                for (LivingEntity mob : spinHits) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, spinEl,
                            spinScale, def.chargedMultiplier() * 0.78, tf, spinEl == Element.PHYSICAL ? 0f : 1.0f,
                            ci.characterId + "_spin", false, true, false, true);
                }
                if ("razor".equals(ci.characterId) && data.razorWolfBurstTicks > 0 && !spinHits.isEmpty()) {
                    CharacterKitSpecialExecutor.triggerRazorWolfOnHits(world, player, ci, stats, spinHits);
                }
                if ("noelle".equals(ci.characterId) && GenshinAttachments.getAura(player).hasShield()) {
                    float heal = (float) (0.7 + scaling * 0.06) * (float) (1.0 + stats.healingBonus());
                    PartyManager.healEntireParty(player, heal, false);
                }
            }
            default -> {}
        }
    }

    /** Release finisher for continuous Hold Left-Click morph/beam/glide/spin characters! */
    public static void handleChargedRelease(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        // If Neuvillette releases Hold-LMB before completing his 4.0s charge bar, cancel charge cleanly!
        if (data.neuvChargeTicks > 0 && data.neuvBeamTicks <= 0) {
            data.neuvChargeTicks = 0;
            PartyManager.syncToClient(player);
        }
        if (data.activeChannelTicks <= 0) return;
        data.activeChannelTicks = 0;
        if (HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) {
            PartyManager.syncToClient(player);
            return;
        }

        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.normalTalent + CharacterSpecialPassives.bonusPartyNormalTalent(data));
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        float yaw = (float) Math.toRadians(-player.getYRot());

        switch (HoldAttackAndSprintRules.holdAttackStyle(ci.characterId)) {
            case SPIRIT_ENVOY_MORPH -> {
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.DENDRO, 7.2f, 0.75f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.DENDRO, 7.6f, 0.55f);
                GenshinSounds.playCharacterSkill(world, pos, ci.characterId, Element.DENDRO, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 3.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.chargedMultiplier() * 1.65, tf, 2.0f, "lauma_morph_burst", true, true, false, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z, "★ SPIRIT ENVOY BURST ★", 0xFF66FFCC, true, true);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 2);
                PartyManager.syncToClient(player);
            }
            case WINGED_DASH -> {
                Vec3 slashPos = pos.add(look.scale(2.6)).add(0, 1.0, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        slashPos.x, slashPos.y, slashPos.z, yaw, 0f, 4.5f, 0.42f, Element.PYRO.rgbColor(), 4);
                AbilityVfxEngine.playShockwave(world, slashPos.x, pos.y, slashPos.z, Element.PYRO, 6.2f, 0.48f);
                GenshinSounds.playCharacterSkill(world, pos, ci.characterId, Element.PYRO, true);
                for (LivingEntity mob : findTargetsInFront(world, player, 7.2, false)) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.chargedMultiplier() * 1.70, tf, 2.0f, "arlecchino_cleave", true, true, false, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z, "★ BLOOD-DEBT CLEAVE ★", Element.PYRO.argbColor(), true, true);
                PartyManager.syncToClient(player);
            }
            case CLAYMORE_SPIN -> {
                Element el = resolveAttackElement(data, ci, true);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, el, 3, true, null);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, el, 5.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 2.8, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.chargedMultiplier() * 1.50, tf, el == Element.PHYSICAL ? 0f : 1.5f,
                            ci.characterId + "_spin_end", true, true, false, true);
                }
                PartyManager.syncToClient(player);
            }
            case HYDRO_PUMP_BEAM -> {
                Vec3 end = player.getEyePosition().add(look.scale(10.0));
                AbilityVfxEngine.playShockwave(world, end.x, end.y, end.z, Element.HYDRO, 4.0f, 0.35f);
                PartyManager.syncToClient(player);
            }
            default -> {}
        }
    }

    /**
     * Hold-Run / Hold-Shift Alternate Sprint & Genshin Dash I-Frame handler (called every 4 ticks while holding Run)!
     */
    public static void handleSprintTick(ServerPlayer player) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;

        ServerLevel world = player.level();
        CharacterDef def = ci.def();
        Element el = def.element();
        boolean startOfSprint = data.activeSprintTicks <= 0;
        data.activeSprintTicks = 10;
        // Alternate sprint / Genshin dash maps Stamina consumption directly into Hunger exhaustion (reduced by sprint/food passives)!
        player.causeFoodExhaustion(0.05f);

        // Authentic Genshin Dash Dodge I-Frames on initial dash tap (0.35s i-frames on 1.5s CD — silent!)
        if (startOfSprint && data.dashIframeCooldownTicks <= 0) {
            player.setInvulnerableTime(7);
            data.dashIframeCooldownTicks = 30;
            ElementalCombatEngine.spawnElementParticles(world, player.getX(), player.getY() + 0.8, player.getZ(), el, 8);
        }

        // Double-Anemo Resonance (Impetuous Winds): permanent +Speed while sprinting!
        long anemoCount = data.getPartyElements().stream().filter(e -> e == Element.ANEMO).count();
        if (anemoCount >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 0, true, false));
        }

        // Extra character sprint behaviors (Ayaka/Mona invisibility + Jahoda periodic Anemo running DMG!)
        CharacterKitSpecialExecutorPart2.onSprintTickExtra(world, player, data, ci);

        HoldAttackAndSprintRules.AlternateSprintStyle style = HoldAttackAndSprintRules.alternateSprintStyle(ci.characterId);
        if (style == HoldAttackAndSprintRules.AlternateSprintStyle.STANDARD_DASH) return;

        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        if (HoldAttackAndSprintRules.canSkimWater(style)) {
            applyWaterSkimBuoyancy(world, player,
                    style == HoldAttackAndSprintRules.AlternateSprintStyle.SHARKY_SURF
                            || style == HoldAttackAndSprintRules.AlternateSprintStyle.FLAMESTRIDER_TURBO);
        }

        switch (style) {
            case SENHO_FROST -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 1, true, false));
                world.sendParticles(new DustParticleOptions(0x99F2FF, 1.45f), pos.x, pos.y + 0.35, pos.z, 8, 0.45, 0.25, 0.45, 0.01);
                if (startOfSprint || world.getGameTime() % 8 == 0) {
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                            pos.x, pos.y + 0.1, pos.z, 0f, 0f, 2.2f, 0.30f, 0x99F2FF, 0);
                }
            }
            case ILLUSORY_TORRENT -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                world.sendParticles(new DustParticleOptions(0x33A8FF, 1.5f), pos.x, pos.y + 0.25, pos.z, 9, 0.45, 0.2, 0.45, 0.02);
                world.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.2, pos.z, 6, 0.4, 0.1, 0.4, 0.05);
            }
            case SPIRIT_ENVOY_STRIDE -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 14, 1, true, false));
                world.sendParticles(new DustParticleOptions(0x52FFCC, 1.5f), pos.x, pos.y + 0.9, pos.z, 9, 0.5, 0.4, 0.5, 0.02);
                world.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.65, pos.z, 2, 0.3, 0.15, 0.3, 0.01);
            }
            case CRIMSON_WING_GLIDE -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                world.sendParticles(new DustParticleOptions(0xFF2848, 1.45f), pos.x, pos.y + 1.1, pos.z, 8, 0.55, 0.25, 0.55, 0.01);
            }
            case FLAMESTRIDER_TURBO -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.25, pos.z, 7, 0.35, 0.15, 0.35, 0.02);
                world.sendParticles(new DustParticleOptions(0xFF6622, 1.4f), pos.x, pos.y + 0.4, pos.z, 6, 0.35, 0.2, 0.35, 0.01);
            }
            case SHARKY_SURF -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                world.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.2, pos.z, 10, 0.5, 0.15, 0.5, 0.08);
                world.sendParticles(new DustParticleOptions(0x44DDFF, 1.45f), pos.x, pos.y + 0.3, pos.z, 6, 0.4, 0.15, 0.4, 0.02);
            }
            case ROLLERBLADE_SKATE -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 14, 1, true, false));
                world.sendParticles(new DustParticleOptions(0xFFCC44, 1.35f), pos.x, pos.y + 0.15, pos.z, 7, 0.35, 0.1, 0.35, 0.02);
            }
            case WATER_WALK -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 0, true, false));
                world.sendParticles(new DustParticleOptions(0x66CCFF, 1.15f), pos.x, pos.y + 0.1, pos.z, 5, 0.35, 0.08, 0.35, 0.01);
            }
            case ELEMENTAL_SURGE -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 2, true, false));
                if ("kirara".equals(ci.characterId) || "kachina".equals(ci.characterId) || "varesa".equals(ci.characterId)) {
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 14, 1, true, false));
                }
                world.sendParticles(new DustParticleOptions(el.rgbColor() & 0xFFFFFF, 1.35f), pos.x, pos.y + 0.7, pos.z, 7, 0.35, 0.3, 0.35, 0.02);
            }
            case WINDBORNE_HOVER -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 1, true, false));
                if (!player.onGround()) {
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 16, 0, true, false));
                    Vec3 v = player.getDeltaMovement();
                    if (v.y < -0.02) {
                        launchPlayer(player, v.x * 0.75 + look.x * 0.32, 0.04, v.z * 0.75 + look.z * 0.32);
                    }
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                            pos.x, pos.y, pos.z, 0f, 0f, 1.8f, 0.25f, el.rgbColor(), 0);
                }
                world.sendParticles(new DustParticleOptions(el.rgbColor() & 0xFFFFFF, 1.3f), pos.x, pos.y + 0.5, pos.z, 6, 0.4, 0.2, 0.4, 0.02);
            }
            case BUTTERFLY_DASH -> {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 14, 1, true, false));
                world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.9, pos.z, 5, 0.4, 0.35, 0.4, 0.02);
                world.sendParticles(new DustParticleOptions(0xFF4433, 1.4f), pos.x, pos.y + 1.0, pos.z, 6, 0.45, 0.35, 0.45, 0.02);
            }
            default -> {}
        }
    }

    /** Alternate Sprint exit effects (Ayaka Senho Cryo Splash + 5s Cryo Infusion, Mona Wet Splash, Lauma Spirit Pulse)! */
    public static void handleSprintRelease(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.activeSprintTicks <= 0) return;
        data.activeSprintTicks = 0;

        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterKitSpecialExecutorPart2.onSprintReleaseExtra(player.level(), player, data, ci);
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();
        Vec3 pos = player.position();
        double scaling = def.extractScalingValue(stats, ci.level);

        switch (HoldAttackAndSprintRules.alternateSprintStyle(ci.characterId)) {
            case SENHO_FROST -> {
                ci.infusionTicks = Math.max(ci.infusionTicks, 100); // Authentic 5s Cryo Infusion on Senho exit!
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.CRYO, 5.5f, 0.45f);
                GenshinSounds.playCharacterSkill(world, pos, ci.characterId, Element.CRYO, false);
                boolean hitAny = false;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.5, 2.5, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 0.85, 1.0, 1.5f, "ayaka_senho_exit", true, false, false, false);
                    hitAny = true;
                }
                if (hitAny && ci.hasA4Passive()) {
                    // Authentic Ayaka A4 (Kanten Senmyou Blessing): +10 Stamina on Senho hit -> restores Hunger!
                    CharacterSpecialPassives.restoreHungerFromStamina(player, 2, 0.75f);
                }
                player.sendOverlayMessage(Component.literal("✦ Senho Emerge: 5s Cryo Infusion!" + (hitAny && ci.hasA4Passive() ? " (+Hunger)" : ""))
                        .withStyle(s -> s.withColor(Element.CRYO.rgbColor())));
                PartyManager.syncToClient(player);
            }
            case ILLUSORY_TORRENT -> {
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 5.5f, 0.45f);
                GenshinSounds.playCharacterSkill(world, pos, ci.characterId, Element.HYDRO, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.5, 2.5, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, 0.70, 1.0, 1.5f, "mona_torrent_exit", true, false, false, false);
                }
            }
            case SPIRIT_ENVOY_STRIDE -> {
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.DENDRO, 5.5f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.5, 2.5, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, 0.85, 1.0, 1.5f, "lauma_stride_exit", true, false, false, false);
                }
            }
            case SHARKY_SURF -> {
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 5.0f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.0, 2.5, 5.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, 0.90, 1.0, 1.5f, "mualani_surf_exit", true, false, false, false);
                }
            }
            default -> {}
        }
    }

    /**
     * Authentic 1x Mid-Air Double Jump (Lauma Spirit Envoy Stag Double Jump, Ororon/Citlali Night-Wind High Leap).
     * Never turns into infinite flight — client enforces exactly 1 jump per takeoff and resets on landing!
     */
    public static void handleDoubleJump(ServerPlayer player) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko || !HoldAttackAndSprintRules.hasMidAirDoubleJump(ci.characterId)) return;
        if ("mavuika".equals(ci.characterId) && data.mavuikaBikeTicks <= 0) return;

        ServerLevel world = player.level();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        boolean isLauma = "lauma".equals(ci.characterId);
        double vy = isLauma ? 0.72 : 0.84;
        Vec3 cur = player.getDeltaMovement();
        launchPlayer(player, cur.x + look.x * 0.24, vy, cur.z + look.z * 0.24);
        if (!isLauma) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 65, 0, true, false));
        }

        int rgb = isLauma ? 0x52FFCC : (ci.def().element().rgbColor() & 0xFFFFFF);
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                pos.x, pos.y + 0.1, pos.z, 0f, 0f, 2.8f, 0.35f, rgb, 0);
        world.sendParticles(new DustParticleOptions(rgb, 1.45f), pos.x, pos.y + 0.3, pos.z, 12, 0.5, 0.15, 0.5, 0.02);
        world.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.35, pos.z, 5, 0.35, 0.1, 0.35, 0.02);
        GenshinSounds.play(world, pos.x, pos.y + 0.5, pos.z, GenshinSounds.COMBAT_DOUBLE_JUMP, SoundSource.PLAYERS, 0.88f, 1.0f);
    }

    /**
     * Fontaine / Kokomi / Vodyanitsa Dolphin High Jump out of water!
     * Launches the player high into the air with a shimmering aqua splash ring when jumping from water.
     */
    public static void handleWaterLeap(ServerPlayer player) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !CharacterSpecialPassives.canBreatheAndHighJumpInWater(ci.characterId)) return;

        ServerLevel world = player.level();
        boolean nearWater = player.isInWater() || player.isUnderWater()
                || world.getFluidState(player.blockPosition()).is(net.minecraft.tags.FluidTags.WATER)
                || world.getFluidState(player.blockPosition().below()).is(net.minecraft.tags.FluidTags.WATER);
        if (!nearWater) return;

        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        if (horiz.lengthSqr() > 1e-4) horiz = horiz.normalize();
        launchPlayer(player, horiz.x * 0.36, 0.96, horiz.z * 0.36);
        player.setAirSupply(player.getMaxAirSupply());

        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                pos.x, pos.y + 0.12, pos.z, 0f, 0f, 2.9f, 0.40f, 0x62E6FF, 0);
        world.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.4, pos.z, 22, 0.55, 0.25, 0.55, 0.14);
        world.sendParticles(ParticleTypes.BUBBLE_POP, pos.x, pos.y + 0.5, pos.z, 12, 0.45, 0.3, 0.45, 0.06);
        GenshinSounds.play(world, pos.x, pos.y + 0.5, pos.z, net.minecraft.sounds.SoundEvents.DOLPHIN_JUMP, SoundSource.PLAYERS, 0.95f, 1.05f);
    }

    /** Sets player velocity and IMMEDIATELY sends ClientboundSetEntityMotionPacket so the client ALWAYS moves! */
    public static void launchPlayer(ServerPlayer player, double vx, double vy, double vz) {
        player.setDeltaMovement(vx, vy, vz);
        player.fallDistance = 0f;
        player.syncVelocity = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }

    private static double lookDirX(ServerPlayer player) {
        return player.getLookAngle().x;
    }

    private static double lookDirZ(ServerPlayer player) {
        return player.getLookAngle().z;
    }

    /** Gentle surface lift ONLY if wading at water's top surface (solid surface walking itself is handled by LiquidBlockMixin!). */
    private static void applyWaterSkimBuoyancy(ServerLevel world, ServerPlayer player, boolean extraForwardBoost) {
        BlockPos feet = player.blockPosition();
        boolean atSurface = player.isInWater() && !world.getFluidState(feet.above()).is(FluidTags.WATER);
        if (!atSurface) return;
        Vec3 vel = player.getDeltaMovement();
        Vec3 look = player.getLookAngle();
        double horizBoost = extraForwardBoost ? 0.12 : 0.04;
        launchPlayer(player, vel.x + look.x * horizBoost, Math.max(vel.y, 0.22), vel.z + look.z * horizBoost);
    }

    private static List<LivingEntity> findTargetsInBeam(ServerLevel world, ServerPlayer player, double length, double halfWidth) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().expandTowards(look.scale(length)).inflate(halfWidth + 1.0);
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box,
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            Vec3 toMob = mob.position().add(0, mob.getBbHeight() * 0.5, 0).subtract(eye);
            double along = toMob.dot(look);
            if (along < 0.0 || along > length) continue;
            double perpSq = toMob.subtract(look.scale(along)).lengthSqr();
            double maxR = halfWidth + mob.getBbWidth() * 0.5;
            if (perpSq <= maxR * maxR) {
                hits.add(mob);
            }
        }
        return hits;
    }

    // =========================================================================
    // AUTHENTIC MULTI-STEP & MULTI-CHARGE CHARACTER KITS
    // =========================================================================

    /**
     * Authentic Nilou 3-Step Dance of Haftkarsvar!
     * - Press [R] -> Pirouette Step 1/3 (0 CD yet, 10s dance window)
     * - Next 2 inputs can be ANY mix of [R] (Whirling Steps) or [Left-Click] (Sword Dance)!
     * - 3rd Step = [R] -> Water Wheel -> 12s Tranquility Aura (pulsing Hydro ring!) + 30s Golden Chalice's Bounty!
     * - 3rd Step = [Left-Click] -> Luminous Illusion -> 8s Sword Dance (piercing Hydro waves!) + 30s Golden Chalice's Bounty!
     */
    private static void advanceNilouPirouette(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                              CharacterInstance ci, ComputedStats stats, boolean usedSkillKey) {
        CharacterDef def = ci.def();
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        int nextStep = ci.skillRecastStep + 1;
        data.normalAttackCooldownTicks = 6;

        if (nextStep == 1) {
            ci.skillRecastStep = 1;
            ci.skillRecastWindowTicks = 200; // 10s dance window
            AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 4.5f, 0.42f);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    pos.x + look.x * 2.0, pos.y + 1.0, pos.z + look.z * 2.0, yaw, pitch, 3.2f, 0.34f, Element.HYDRO.rgbColor(), 0);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(5.5, 3.0, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                        scaling, def.skillMultiplier() * 0.70, tf, 1.0f, "nilou_step1", true, false, false, false);
            }
            player.sendOverlayMessage(Component.literal("✦ Pirouette 1/3 — Press [R] (Whirling) or [LMB] (Sword Dance)!")
                    .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
            PartyManager.grantElementalParticles(player, Element.HYDRO, 1);
        } else if (nextStep == 2) {
            ci.skillRecastStep = 2;
            ci.skillRecastWindowTicks = 200;
            Vec3 slashCenter = pos.add(look.scale(usedSkillKey ? 0.5 : 2.5)).add(0, 1.0, 0);
            if (usedSkillKey) {
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.1, pos.z, Element.HYDRO, 5.5f, 0.45f);
            } else {
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        slashCenter.x, slashCenter.y, slashCenter.z, yaw, pitch, 3.8f, 0.36f, Element.HYDRO.rgbColor(), 1);
            }
            List<LivingEntity> hits = usedSkillKey
                    ? world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0, 3.0, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                    : findTargetsInFront(world, player, 7.5, true);
            for (LivingEntity mob : hits) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                        scaling, def.skillMultiplier() * 0.85, tf, 1.0f, "nilou_step2", true, false, false, false);
            }
            player.sendOverlayMessage(Component.literal("✦ Pirouette 2/3 — 3rd hit: [R]=Tranquility Ring | [LMB]=Hydro Waves!")
                    .withStyle(s -> s.withColor(0x66EEFF)));
            PartyManager.grantElementalParticles(player, Element.HYDRO, 1);
        } else {
            // STEP 3 FINISHER!
            ci.skillRecastStep = 0;
            ci.skillRecastWindowTicks = 0;
            consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
            data.nilouBountyTicks = 600; // 30s Golden Chalice's Bounty (Bountiful Cores!)

            if (usedSkillKey) {
                // WATER WHEEL -> Tranquility Aura (12s persistent rippling Hydro lotus pool around active character!)
                data.nilouWaterRingTicks = 240;
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.HYDRO, 6.0f, 0.90f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 7.0f, 0.55f);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NILOU_CRESCENT,
                        pos.x, pos.y + 0.9, pos.z, yaw, 0f, 4.8f, 0.55f, 0x48DCFF, 4);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "ring_nilou", "nilou", Element.HYDRO, pos.x, pos.y, pos.z,
                        true, 240, 26, scaling, 0.95 * tf));
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.5, 3.0, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.skillMultiplier() * 1.15, tf, 2.0f, "nilou_water_wheel", true, false, false, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "★ WATER WHEEL · TRANQUILITY AURA ★", Element.HYDRO.argbColor(), true, true);
                player.sendOverlayMessage(Component.literal("★ Water Wheel! Tranquility Aura (12s) + Golden Chalice's Bounty (30s)!")
                        .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
            } else {
                // LUMINOUS ILLUSION -> Sword Dance (8s piercing Hydro crescent waves!)
                ci.infusionTicks = 160;
                Vec3 wavePos = pos.add(look.scale(3.5)).add(0, 1.0, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        wavePos.x, wavePos.y, wavePos.z, yaw, pitch, 4.6f, 0.45f, Element.HYDRO.rgbColor(), 4);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 5.5f, 0.45f);
                for (LivingEntity mob : findTargetsInFront(world, player, 9.5, true)) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.skillMultiplier() * 1.35, tf, 2.0f, "nilou_luminous", true, false, false, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "★ LUMINOUS ILLUSION · SWORD DANCE ★", Element.HYDRO.argbColor(), true, true);
                player.sendOverlayMessage(Component.literal("★ Luminous Illusion! Sword Dance Waves (8s) + Golden Chalice's Bounty (30s)!")
                        .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
            }
            PartyManager.grantElementalParticles(player, Element.HYDRO, 2);
        }

        GenshinSounds.playCharacterSkill(world, pos, "nilou", Element.HYDRO, nextStep >= 3);
        PartyManager.syncToClient(player);
    }

    private static void castDilucComboSkill(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                            CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        int step = ci.skillRecastStep + 1;
        double mult = switch (step) {
            case 1 -> 0.90;
            case 2 -> 1.12;
            default -> 1.48;
        };
        if (step >= 3) {
            ci.skillRecastStep = 0;
            ci.skillRecastWindowTicks = 0;
            consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
        } else {
            ci.skillRecastStep = step;
            ci.skillRecastWindowTicks = 80; // 4s combo window
        }
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        launchPlayer(player, look.x * 0.55, Math.max(0.12, player.getDeltaMovement().y), look.z * 0.55);
        AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, Element.PYRO, step, step == 3, null);
        if (step == 3) {
            AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.5, pos.y, pos.z + look.z * 2.5, Element.PYRO, 5.5f, 0.48f);
        }
        for (LivingEntity mob : findTargetsInFront(world, player, step == 3 ? 6.5 : 5.5, false)) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                    scaling, def.skillMultiplier() * mult, tf, 1.0f, "diluc_e_" + step, true, false, false, true);
        }
        finishSkillCast(world, player, Element.PYRO, "Searing Onslaught " + step + "/3", 1);
    }

    private static void castKeqingStilettoSkill(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        if (ci.skillRecastStep == 1 && data.keqingStilettoTicks > 0) {
            // STEP 2: BLINK TELEPORT TO STILETTO + ELECTRO INFUSION!
            ci.skillRecastStep = 0;
            ci.skillRecastWindowTicks = 0;
            data.keqingStilettoTicks = 0;
            ci.infusionTicks = 160;
            consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));

            double tx = data.keqingStilettoX, ty = data.keqingStilettoY, tz = data.keqingStilettoZ;
            if (world.getBlockState(BlockPos.containing(tx, ty, tz)).isAir()) {
                player.teleportTo(tx, ty, tz);
            }
            AbilityVfxEngine.playShockwave(world, tx, ty, tz, Element.ELECTRO, 5.8f, 0.45f);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    tx, ty + 1.0, tz, (float) Math.toRadians(-player.getYRot()), 0f, 3.8f, 0.36f, Element.ELECTRO.rgbColor(), 4);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(new Vec3(tx, ty, tz), 11.0, 5.0, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                        scaling, def.skillMultiplier() * 1.30, tf, 2.0f, "keqing_blink", true, false, false, false);
            }
            finishSkillCast(world, player, Element.ELECTRO, "Stellar Restoration · Blink!", 2);
        } else {
            // STEP 1: THROW LIGHTNING STILETTO FORWARD!
            Vec3 dest = pos.add(0, 1.0, 0).add(look.scale(8.0));
            for (int step = 8; step >= 1; step--) {
                Vec3 probe = pos.add(0, 0.8, 0).add(look.scale(step));
                if (world.getBlockState(BlockPos.containing(probe)).isAir()) {
                    dest = probe;
                    break;
                }
            }
            data.keqingStilettoX = dest.x;
            data.keqingStilettoY = dest.y;
            data.keqingStilettoZ = dest.z;
            data.keqingStilettoTicks = 100; // 5s recast window
            ci.skillRecastStep = 1;
            ci.skillRecastWindowTicks = 100;

            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                    player.getX(), player.getEyeY() - 0.15, player.getZ(),
                    (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                    (float) Math.max(2.0, pos.distanceTo(dest)), 0.36f, Element.ELECTRO.rgbColor(), 1);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                    dest.x, dest.y, dest.z, 0f, 0f, 1.6f, 1.4f, Element.ELECTRO.rgbColor(), 1);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(dest, 7.0, 4.0, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                        scaling, def.skillMultiplier() * 0.65, tf, 1.0f, "keqing_stiletto", true, false, false, false);
            }
            player.sendOverlayMessage(Component.literal("✦ Stiletto Placed! Press [R] to Blink+Infuse or Hold [LMB] to Detonate!")
                    .withStyle(s -> s.withColor(Element.ELECTRO.rgbColor())));
            finishSkillCast(world, player, Element.ELECTRO, "Lightning Stiletto!", 1);
        }
    }

    private static void castXianyunSkyladder(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                             CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        int step = ci.skillRecastStep + 1;
        Vec3 look = player.getLookAngle();
        launchPlayer(player, look.x * 0.92, 0.78, look.z * 0.92);
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 65, 0, false, false));
        AbilityVfxEngine.playVortex(world, player.getX(), player.getY(), player.getZ(), Element.ANEMO, 4.0f, 0.45f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(5.5, 3.0, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                    scaling, def.skillMultiplier() * 0.70, tf, 1.0f, "xianyun_leap_" + step, true, false, false, false);
        }
        if (step >= 3) {
            ci.skillRecastStep = 3;
            ci.skillRecastWindowTicks = 60; // 3s to plunge-slam with LMB!
        } else {
            ci.skillRecastStep = step;
            ci.skillRecastWindowTicks = 70;
        }
        finishSkillCast(world, player, Element.ANEMO, "Skyladder " + step + "/3 (LMB: Dive!)", 2);
    }

    private static void castDehyaSkill(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                       CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        boolean recast = ci.skillRecastStep == 1 && ci.skillRecastWindowTicks > 0;
        if (recast) {
            ci.skillRecastStep = 0;
            ci.skillRecastWindowTicks = 0;
            consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
            launchPlayer(player, look.x * 0.95, 0.28, look.z * 0.95);
        } else {
            ci.skillRecastStep = 1;
            ci.skillRecastWindowTicks = 180;
        }
        Vec3 center = pos.add(look.scale(2.0));
        AbilityVfxEngine.playFieldCircle(world, center.x, pos.y, center.z, Element.PYRO, 6.0f, 1.1f);
        AbilityVfxEngine.playShockwave(world, center.x, pos.y, center.z, Element.PYRO, 6.2f, 0.50f);
        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                "zone_dehya", "dehya", Element.PYRO, center.x, pos.y, center.z,
                false, 240, 36, scaling, 1.15 * tf));
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, 11.0, 4.0, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                    scaling, def.skillMultiplier() * (recast ? 1.35 : 0.95), tf, 2.0f, "dehya_e", true, false, false, true);
        }
        finishSkillCast(world, player, Element.PYRO, recast ? "Ranging Flame!" : "Fiery Sanctum! (Press R to Reposition)", 2);
    }

    private static void castClorindeSkill(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                          CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        if (ci.skillRecastStep == 1 && ci.infusionTicks > 0) {
            // IMPALE THE NIGHT LUNGE + BoL-SCALED 3-HIT PACT LUNGE & SELF-HEAL!
            int bol = data.gcsim.getBondOfLife("clorinde");
            data.gcsim.setBondOfLife("clorinde", 0);
            launchPlayer(player, look.x * 1.38, 0.18, look.z * 1.38);
            AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.POLEARM, Element.ELECTRO, 3, true, null);
            AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.5, pos.y, pos.z + look.z * 2.5, Element.ELECTRO, bol >= 100 ? 6.2f : 4.8f, 0.44f);
            List<LivingEntity> hitMobs = findTargetsInFront(world, player, bol >= 100 ? 8.2 : 7.0, false);
            if (bol >= 100) {
                // >=100% Bond of Life: authentic 3-hit AoE Pact Lunge + 110% BoL self-heal!
                for (int h = 0; h < 3; h++) {
                    for (LivingEntity mob : hitMobs) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier() * 0.72, tf, h == 0 ? 1.5f : 0f, "clorinde_impale_pact_" + h, h == 0, false, false, false);
                    }
                }
                PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * Math.min(0.55, bol * 0.0028)), false);
                finishSkillCast(world, player, Element.ELECTRO, "⚡ IMPALE THE NIGHT: PACT ×3!", 1);
            } else {
                double mult = bol > 0 ? 1.55 : 1.25;
                for (LivingEntity mob : hitMobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier() * mult, tf, 1.5f, "clorinde_impale", true, false, false, false);
                }
                PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * (bol > 0 ? 0.24 : 0.12)), false);
                finishSkillCast(world, player, Element.ELECTRO, "Impale the Night!", 1);
            }
        } else {
            ci.infusionTicks = 150;
            ci.skillRecastStep = 1;
            ci.skillRecastWindowTicks = 150;
            AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ELECTRO, 4.2f, 0.42f);
            player.sendOverlayMessage(Component.literal("✦ Night Vigil Active! LMB: Swift Hunt Pistols · [R]: Impale the Night!")
                    .withStyle(s -> s.withColor(Element.ELECTRO.rgbColor())));
            finishSkillCast(world, player, Element.ELECTRO, "Hunter's Vigil!", 2);
        }
    }

    private static void castYaeMikoSakura(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                          CharacterInstance ci, ComputedStats stats, double scaling, double tf) {
        CharacterDef def = ci.def();
        consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, 80)); // 4s per charge, 3 charges!
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        launchPlayer(player, -look.x * 0.65, 0.20, -look.z * 0.65); // Graceful evasive back-dash!

        long existingSakura = data.deployables.stream().filter(d -> d.kind.startsWith("sakura_yae_")).count();
        int slotIdx = (int) (existingSakura % 3) + 1;
        double linkMult = 1.0 + Math.min(2, existingSakura) * 0.25; // Up to 1.50x with 3 linked totems!
        Vec3 totPos = pos.add(look.scale(1.8)).add(0, 0.6, 0);
        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                "sakura_yae_" + slotIdx, "yae_miko", Element.ELECTRO, totPos.x, totPos.y, totPos.z,
                false, 280, 32, scaling, 1.15 * linkMult * tf));
        AbilityVfxEngine.playFieldCircle(world, totPos.x, pos.y, totPos.z, Element.ELECTRO, 3.2f, 0.65f);
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                totPos.x, totPos.y + 0.5, totPos.z, 0f, 0f, 1.4f, 0.75f, Element.ELECTRO.rgbColor(), 1);
        finishSkillCast(world, player, Element.ELECTRO, "Sesshou Sakura (" + Math.min(3, existingSakura + 1) + "/3)", 1);
    }

    // =========================================================================
    // CHARACTER-SPECIFIC TAP vs. HOLD E KITS
    // =========================================================================

    private static boolean handleCharacterSpecificTapHold(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                          CharacterInstance ci, CharacterDef def, ComputedStats stats,
                                                          double scaling, double tf, boolean held, float holdRatio) {
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        Element el = def.element();

        switch (ci.characterId) {
            case "amber" -> {
                // Amber Explosive Puppet (Baron Bunny): tap tosses in front; hold throws further (capped);
                // 2x Amber Max HP, 5-block aggro taunt, detonates on timeout or destruction!
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                int maxBunnies = ci.constellation >= 4 ? 2 : 1;
                List<BaronBunnyEntity> existing = world.getEntitiesOfClass(BaronBunnyEntity.class,
                        player.getBoundingBox().inflate(48.0), b -> b.isAlive() && player.getUUID().equals(b.getOwnerUuid()));
                while (existing.size() >= maxBunnies) {
                    BaronBunnyEntity oldest = existing.remove(0);
                    oldest.detonate(false);
                }

                float clampedRatio = held ? Math.max(0.0f, Math.min(1.0f, holdRatio)) : 0.0f;
                BaronBunnyEntity bunny = ModEntities.BARON_BUNNY.create(world, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (bunny != null) {
                    Vec3 spawnPos = player.getEyePosition().add(look.scale(0.65)).add(0, -0.35, 0);
                    bunny.snapTo(spawnPos.x, spawnPos.y, spawnPos.z, player.getYRot(), 0.0f);
                    bunny.configureForAmber(player, stats, ci, scaling, def.skillMultiplier(), tf);
                    double hSpeed = SkillKitRules.computeAmberThrowSpeed(clampedRatio);
                    double upSpeed = SkillKitRules.computeAmberThrowUpward(clampedRatio) + Math.max(-0.15, look.y * 0.45);
                    Vec3 flatDir = new Vec3(look.x, 0.0, look.z);
                    if (flatDir.lengthSqr() > 1e-4) flatDir = flatDir.normalize();
                    else flatDir = new Vec3(0.0, 0.0, 1.0);
                    bunny.setDeltaMovement(flatDir.x * hSpeed, upSpeed, flatDir.z * hSpeed);
                    world.addFreshEntity(bunny);
                    world.sendParticles(ParticleTypes.FLAME, spawnPos.x, spawnPos.y + 0.3, spawnPos.z, 10, 0.25, 0.2, 0.25, 0.04);
                }
                GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z, SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.9f, 0.85f);
                finishSkillCast(world, player, Element.PYRO,
                        clampedRatio > 0.1f ? "Go Go Baron Bunny! (Far Throw!)" : "Go Go Baron Bunny!", 0);
                return true;
            }
            case "kaeya" -> {
                // Kaeya Frostgnaw: crisp short-duration forward Cryo fan cone (2U Cryo + A1 heal + Cryo particles!)
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
                if (flatLook.lengthSqr() > 1e-4) flatLook = flatLook.normalize();
                else flatLook = new Vec3(0.0, 0.0, 1.0);
                float yaw = (float) Math.toRadians(-player.getYRot());
                double fanRange = 5.8;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KAEYA_FROSTGNAW_FAN,
                        pos.x + flatLook.x * 0.9, pos.y + 1.05, pos.z + flatLook.z * 0.9,
                        yaw, 0f, (float) fanRange, 0.50f, Element.CRYO.rgbColor(), 0);
                GenshinSounds.playCharacterSkill(world, pos, "kaeya", Element.CRYO, false);

                int hitCount = 0;
                int frozenHits = 0;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(fanRange + 0.5, 3.0, fanRange + 0.5),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 toMob = mob.position().subtract(pos);
                    double horizDist = Math.hypot(toMob.x, toMob.z);
                    if (horizDist > fanRange || Math.abs(toMob.y) > 2.6) continue;
                    double dot = horizDist < 1.5 ? 1.0 : (toMob.x * flatLook.x + toMob.z * flatLook.z) / horizDist;
                    if (dot < 0.68) continue; // ~94-degree total forward fan cone!
                    hitCount++;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 2.0f, "kaeya_frostgnaw", true, false, false, false);
                    AuraState mAura = GenshinAttachments.getAuraIfPresent(mob);
                    if (mAura != null && mAura.isFrozen()) frozenHits++;
                }
                // Kaeya A1 (Cold-Blooded Strike): heals Kaeya for 15% of ATK per opponent hit!
                if (hitCount > 0 && ci.hasA1Passive()) {
                    float heal = (float) (stats.totalAtk() * 0.15 * hitCount * (1.0 + stats.healingBonus()));
                    PartyManager.healCharacter(player, ci, heal, false);
                    world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, Math.min(6, hitCount * 2), 0.35, 0.25, 0.35, 0.02);
                }
                int particles = 3 + (ci.hasA4Passive() ? Math.min(2, frozenHits) : 0);
                finishSkillCast(world, player, Element.CRYO, "Frostgnaw!", particles);
                return true;
            }
            case "zhongli" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 240 : 80));
                if (held) {
                    float shieldBase = (float) (9.0 + scaling * 1.15 * tf);
                    GenshinAttachments.getAura(player).grantShield(Element.GEO, shieldBase, 400, "zhongli");
                    AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.8f);
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.GEO, 7.5f, 0.85f);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.GEO, 8.5f, 0.55f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(9.0, 4.0, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        for (Element allEl : Element.values()) ma.applyNamedResShred("zhongli", allEl, 0.20, 360);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                                scaling, def.skillMultiplier() * 1.35, tf, 2.0f, "zhongli_e_hold", true, false, false, true);
                    }
                    finishSkillCast(world, player, Element.GEO, "Dominus Lapidis · Jade Shield!", 3);
                } else {
                    Vec3 stelePos = pos.add(look.scale(2.5));
                    AbilityVfxEngine.playShockwave(world, stelePos.x, pos.y, stelePos.z, Element.GEO, 5.2f, 0.45f);
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_zhongli", "zhongli", Element.GEO, stelePos.x, pos.y + 1.0, stelePos.z,
                            false, 320, 40, scaling, 0.95 * tf));
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(stelePos, 9.0, 4.0, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                                scaling, def.skillMultiplier() * 0.85, tf, 1.5f, "zhongli_stele", true, false, false, true);
                    }
                    finishSkillCast(world, player, Element.GEO, "Stone Stele!", 2);
                }
                return true;
            }
            case "kazuha" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 180 : 120));
                double rad = held ? 10.5 : 6.8;
                AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, (float) rad, held ? 0.85f : 0.55f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ANEMO, (float) rad, 0.50f);
                // Authentic Kazuha Chihayaburu vertical launch (~4.5 blocks Tap E, ~8.5 blocks Hold E) + safe fall + Midare Ranzan Plunge!
                launchPlayer(player, look.x * 0.25, held ? 1.24 : 0.88, look.z * 0.25);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, held ? 110 : 75, 0, false, false));
                ci.infusionTicks = Math.max(ci.infusionTicks, ci.constellation >= 6 ? 100 : 80);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(rad, 4.5, rad), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 pull = pos.subtract(mob.position()).scale(held ? 0.58 : 0.44);
                    mob.push(pull.x, held ? 0.42 : 0.28, pull.z);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * (held ? 1.45 : 1.0), tf, held ? 2.0f : 1.0f,
                            "kazuha_e", true, false, false, false);
                }
                finishSkillCast(world, player, Element.ANEMO, held ? "Chihayaburu (Hold · LMB Plunge!)" : "Chihayaburu!", held ? 4 : 3);
                return true;
            }
            case "venti" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 280 : 120));
                if (held) {
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 9.0f, 1.0f);
                    launchPlayer(player, 0.0, 1.28, 0.0);
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(8.5, 5.0, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        mob.push(0, 0.65, 0);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.skillMultiplier() * 1.45, tf, 2.0f, "venti_updraft", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.ANEMO, "Skyward Sonnet · Updraft!", 4);
                } else {
                    Vec3 center = pos.add(look.scale(6.0));
                    AbilityVfxEngine.playVortex(world, center.x, center.y, center.z, Element.ANEMO, 5.5f, 0.55f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(center, 9.0, 5.0, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        mob.push(0, 0.45, 0);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.skillMultiplier(), tf, 2.0f, "venti_tap", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.ANEMO, "Skyward Sonnet!", 3);
                }
                return true;
            }
            case "bennett" -> {
                int baseCd = held ? 150 : 100;
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, baseCd));
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.SWORD, Element.PYRO, 3, held, null);
                if (held) {
                    AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.2, pos.y, pos.z + look.z * 2.2, Element.PYRO, 6.2f, 0.50f);
                    if (data.bennettFieldTicks <= 0) {
                        launchPlayer(player, -look.x * 0.72, 0.28, -look.z * 0.72); // Authentic Bennett Hold E self-knockback outside Burst!
                    }
                }
                for (LivingEntity mob : findTargetsInFront(world, player, held ? 7.0 : 5.5, false)) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier() * (held ? 1.80 : 1.0), tf, 2.0f, "bennett_e", true, false, false, held);
                }
                finishSkillCast(world, player, Element.PYRO, held ? "Passion Overload (Charged!)" : "Passion Overload!", held ? 3 : 2);
                return true;
            }
            case "diona" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 280 : 120));
                float shieldHp = (float) ((held ? 11.5 : 6.0) + scaling * (held ? 1.05 : 0.65) * tf);
                GenshinAttachments.getAura(player).grantShield(Element.CRYO, shieldHp, held ? 260 : 120, "diona");
                // Authentic Diona E brief self-Cryo application!
                ElementalCombatEngine.applySelfElement(world, player, Element.CRYO, 0.5f, "self_diona");
                AbilityVfxEngine.playShieldDome(world, player, Element.CRYO, 2.2f);
                List<LivingEntity> targets = findTargetsInFront(world, player, 15.0, true);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.CRYO, 3, held, targets.isEmpty() ? null : targets.get(0));
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier() * (held ? 1.65 : 0.90), tf, 1.0f, "diona_paws", true, false, false, false);
                }
                finishSkillCast(world, player, Element.CRYO, held ? "Icy Paws (5× Heavy Shield!)" : "Icy Paws (2×)!", held ? 5 : 2);
                return true;
            }
            case "furina" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 40 : 160));
                if (held) {
                    data.furinaPneumaMode = !data.furinaPneumaMode;
                }
                Vec3 turPos = pos.add(look.scale(2.2)).add(0, 1.2, 0);
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.HYDRO, 5.0f, 0.75f);
                if (data.furinaPneumaMode) {
                    // PNEUMA: Singer of Many Waters (active healing Oceanid!)
                    data.deployables.removeIf(d -> "turret_furina".equals(d.kind));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "heal_pulse_furina", "furina", Element.HYDRO, turPos.x, turPos.y, turPos.z,
                            false, 360, 36, stats.maxHp(), 0.11));
                    finishSkillCast(world, player, Element.HYDRO, "Pneuma · Singer of Many Waters (Heal!)", 2);
                } else {
                    // OUSIA: Salon Solitaire (3 attacking Hydro pets!)
                    data.deployables.removeIf(d -> "heal_pulse_furina".equals(d.kind));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_furina", "furina", Element.HYDRO, turPos.x, turPos.y, turPos.z,
                            true, 360, 24, scaling, 1.35 * tf));
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.0, 3.5, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                scaling, def.skillMultiplier() * 0.9, tf, 1.0f, "furina_salon", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.HYDRO, "Ousia · Salon Solitaire!", 3);
                }
                return true;
            }
            case "mavuika" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                if (held) {
                    // FLAMESTRIDER INFUSION STANCE!
                    ci.infusionTicks = 220;
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 1, false, false));
                    AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, Element.PYRO, 3, true, null);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.PYRO, 6.2f, 0.50f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(6.5, 3.0, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.skillMultiplier() * 1.25, tf, 2.0f, "mavuika_flamestrider", true, false, false, true);
                    }
                    finishSkillCast(world, player, Element.PYRO, "Flamestrider Stance!", 4);
                } else {
                    // RING OF SEARING RADIANCE (Off-Field Pulsing Pyro Ring!)
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.PYRO, 5.5f, 0.85f);
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_mavuika", "mavuika", Element.PYRO, pos.x, pos.y, pos.z,
                            true, 260, 34, scaling, 1.45 * tf));
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(6.5, 3.0, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.skillMultiplier() * 0.90, tf, 1.0f, "mavuika_ring", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.PYRO, "Ring of Searing Radiance!", 3);
                }
                return true;
            }
            case "lisa" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 240 : 30));
                if (held) {
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 9.5f, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(10.0, 5.0, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier() * 2.25, tf, 2.0f, "lisa_e_hold", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.ELECTRO, "Violet Arc (Full Sky Strike!)", 5);
                } else {
                    List<LivingEntity> line = findTargetsInFront(world, player, 15.0, true);
                    AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CATALYST, Element.ELECTRO, 1, false, line.isEmpty() ? null : line.get(0));
                    for (LivingEntity mob : line) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier() * 0.65, tf, 1.0f, "lisa_e_tap", true, false, false, false);
                    }
                    finishSkillCast(world, player, Element.ELECTRO, "Violet Arc!", 1);
                }
                return true;
            }
            case "razor" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 200 : 120));
                if (held) {
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ELECTRO, 8.0f, 0.55f);
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 6.0f, false);
                    ci.addEnergy(15.0f, stats.er());
                    List<LivingEntity> holdHits = world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(8.0, 4.0, 8.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
                    for (LivingEntity mob : holdHits) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier() * 1.60, tf, 2.0f, "razor_e_hold", true, false, false, true);
                    }
                    if (data.razorWolfBurstTicks > 0 && !holdHits.isEmpty()) {
                        CharacterKitSpecialExecutor.triggerRazorWolfOnHits(world, player, ci, stats, holdHits);
                    }
                    finishSkillCast(world, player, Element.ELECTRO, "Claw & Thunder (Overload Nova!)", 4);
                } else {
                    AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, Element.ELECTRO, 2, false, null);
                    List<LivingEntity> tapHits = findTargetsInFront(world, player, 5.5, false);
                    for (LivingEntity mob : tapHits) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier(), tf, 1.5f, "razor_e_tap", true, false, false, true);
                    }
                    if (data.razorWolfBurstTicks > 0 && !tapHits.isEmpty()) {
                        CharacterKitSpecialExecutor.triggerRazorWolfOnHits(world, player, ci, stats, tapHits);
                    }
                    finishSkillCast(world, player, Element.ELECTRO, "Claw & Thunder!", 3);
                }
                return true;
            }
            case "beidou", "yunjin", "candace" -> {
                data.counterHoldImmortalTicks = 0;
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 160 : 120));
                float shieldHp = (float) ((held ? 9.5 : 5.5) + stats.maxHp() * (held ? 0.28 : 0.16));
                GenshinAttachments.getAura(player).grantShield(el, shieldHp, held ? 140 : 80, ci.characterId);
                AbilityVfxEngine.playShieldDome(world, player, el, 2.3f);
                if (held) {
                    AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.CLAYMORE, el, 3, true, null);
                    AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.0, pos.y, pos.z + look.z * 2.0, el, 7.2f, 0.50f);
                }
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(held ? 7.5 : 5.5, 3.5, held ? 7.5 : 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * (held ? 1.75 : 0.95), tf, 2.0f, ci.characterId + "_counter", true, false, false, true);
                }
                finishSkillCast(world, player, el, def.skillName() + (held ? " (Full Counter!)" : "!"), held ? 4 : 2);
                return true;
            }
            case "jean" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 160 : 110));
                Vec3 front = pos.add(look.scale(3.5));
                if (held) {
                    AbilityVfxEngine.playVortex(world, front.x, front.y, front.z, Element.ANEMO, 6.8f, 0.72f);
                }
                AbilityVfxEngine.playShockwave(world, front.x, pos.y, front.z, Element.ANEMO, held ? 6.5f : 4.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(front, held ? 12.0 : 8.5, 5.0, held ? 12.0 : 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    mob.push(look.x * (held ? 1.25 : 0.85), held ? 0.45 : 0.25, look.z * (held ? 1.25 : 0.85));
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * (held ? 1.55 : 1.0), tf, 2.0f, ci.characterId + "_e", true, false, false, false);
                }
                finishSkillCast(world, player, Element.ANEMO, def.skillName() + (held ? " (Vortex Blast!)" : "!"), held ? 4 : 3);
                return true;
            }
            case "traveler_anemo" -> {
                // Anemo Traveler Palm Vortex:
                // - Tap [R]: quick Anemo blast (5.0s CD)
                // - Hold [R]: periodically hits & groups enemies WHILE holding (via handleSkillHoldTick),
                //   then releases a final Storm Explosion (Anemo + Absorbed Element!) on release (8.0s CD)!
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 160 : 100));
                Vec3 blastPos = player.getEyePosition().add(look.scale(2.8));
                Element absorbed = held ? ANEMO_PALM_ABSORBED.remove(player.getUUID()) : null;
                ANEMO_PALM_LAST_TICK.remove(player.getUUID());
                if (held && absorbed == null) {
                    absorbed = detectAnemoAbsorptionAt(world, blastPos, 4.5);
                }
                int blastColor = absorbed != null ? absorbed.rgbColor() : Element.ANEMO.rgbColor();
                AbilityVfxEngine.playShockwave(world, blastPos.x, pos.y + 0.2, blastPos.z,
                        absorbed != null ? absorbed : Element.ANEMO, held ? 6.8f : 4.6f, 0.48f);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ANEMO_PALM_VORTEX,
                        blastPos.x, blastPos.y, blastPos.z,
                        (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                        held ? 3.2f : 2.1f, 0.36f, blastColor, 1);

                double blastRad = held ? 6.8 : 4.6;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(blastPos, blastRad * 2.0, 5.2, blastRad * 2.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    mob.push(look.x * (held ? 1.15 : 0.78), held ? 0.42 : 0.24, look.z * (held ? 1.15 : 0.78));
                    mob.syncVelocity = true;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * (held ? 1.48 : 0.95), tf, 2.0f, "anemo_mc_palm_blast", true, false, false, false);
                    if (absorbed != null) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, absorbed,
                                scaling, def.skillMultiplier() * 0.52, tf, 1.0f, "anemo_mc_palm_abs", true, false, false, false);
                    }
                }
                String lbl = held
                        ? (absorbed != null ? "Palm Vortex (" + absorbed.displayName() + " Blast!)" : "Palm Vortex (Storm Blast!)")
                        : "Palm Vortex!";
                finishSkillCast(world, player, Element.ANEMO, lbl, held ? 4 : 2);
                return true;
            }
            case "xiao" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                launchPlayer(player, look.x * 1.48, Math.max(0.24, look.y * 0.95), look.z * 1.48);
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.POLEARM, Element.ANEMO, 3, true, null);
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 3.0, pos.y + 0.5, pos.z + look.z * 3.0, Element.ANEMO, 5.2f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 3.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "xiao_e", true, false, false, false);
                }
                finishSkillCast(world, player, Element.ANEMO, "Lemniscatic Wind Cycling!", 3);
                return true;
            }
            case "gaming" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                launchPlayer(player, look.x * 0.85, 0.96, look.z * 0.85);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 75, 0, false, false));
                ci.infusionTicks = 100;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.PYRO, 5.2f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.5, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier() * 0.85, tf, 1.5f, "gaming_leap", true, false, false, true);
                }
                finishSkillCast(world, player, Element.PYRO, "Bestial Ascent! (LMB Plunge!)", 3);
                return true;
            }
            case "kinich" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                launchPlayer(player, look.x * 1.55, Math.max(0.55, look.y * 1.15 + 0.35), look.z * 1.55);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 85, 0, false, false));
                ci.infusionTicks = 160;
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 2.5, pos.y + 0.5, pos.z + look.z * 2.5, Element.DENDRO, 5.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(8.5, 4.0, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "kinich_grapple", true, false, false, false);
                }
                finishSkillCast(world, player, Element.DENDRO, "Canopy Hunter · Grapple!", 3);
                return true;
            }
            case "lauma" -> {
                // Authentic Lauma Runo: Dawnless Rest of Karsikko!
                // - Tap E: Dendro AoE + 12s Frostgrove Sanctuary ring (-25% Dendro & Hydro RES shred!)
                // - Hold E: Consumes up to 3 Verdant Dew stacks -> massive direct Lunar-Bloom nuke + Moon Song stacks (convert to Pale Hymn on Burst) + 12s Frostgrove Sanctuary!
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, def.skillCooldownTicks()));
                data.laumaSanctuaryTicks = 240;
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "ring_lauma", "lauma", Element.DENDRO, pos.x, pos.y, pos.z,
                        true, 240, 32, scaling, 1.15 * tf));
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.DENDRO, held ? 7.8f : 6.2f, 0.95f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.DENDRO, held ? 8.5f : 6.5f, 0.55f);

                int consumedDew = held ? data.consumeVerdantDew(3) : 0;
                if (consumedDew > 0) {
                    data.laumaMoonSongStacks = Math.min(3, data.laumaMoonSongStacks + consumedDew);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                            pos.x, pos.y + 0.6, pos.z, 0f, 0f, 5.8f + consumedDew * 0.8f, 0.65f, 0x72FFCE, 1);
                }

                double mult = held ? (def.skillMultiplier() * (1.25 + consumedDew * 0.95)) : def.skillMultiplier();
                double hitRad = held ? 9.5 : 7.0;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(hitRad, 4.0, hitRad), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applyNamedResShred("lauma", Element.DENDRO, 0.25, 200);
                    ma.applyNamedResShred("lauma", Element.HYDRO, 0.25, 200);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, mult, tf, held ? 2.0f : 1.5f,
                            held ? "lauma_e_hold_lunar" : "lauma_e_tap", true, false, false, false);
                }
                String label = held
                        ? (consumedDew > 0
                            ? "☽ LUNAR-BLOOM SANCTUARY (" + consumedDew + " DEW · +" + (consumedDew * 6) + " HYMN)!"
                            : "☽ FROSTGROVE SANCTUARY (HOLD)!")
                        : "☽ FROSTGROVE SANCTUARY!";
                finishSkillCast(world, player, Element.DENDRO, label, held ? 4 : 3);
                return true;
            }
            case "columbina" -> {
                // Authentic gcsim Columbina Eternal Tides (Gravity Ripple):
                // - Initial HP-scaled AoE Hydro strike
                // - 25s (500-tick) orbiting Gravity Ripple following active character, pulsing AoE Hydro every 2.0s!
                // - Accumulates Gravity (0..60) from Lunar reactions -> triggers Kuuvahki Interference!
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, 340)); // 17s CD per gcsim!
                if (data.columbinaRippleTicks <= 0) {
                    data.columbinaGravity = 0f;
                    data.columbinaGravLc = 0f;
                    data.columbinaGravLb = 0f;
                    data.columbinaGravLcr = 0f;
                }
                data.columbinaRippleTicks = 500; // 25s Gravity Ripple!
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.HYDRO, 6.2f, 0.90f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 6.6f, 0.55f);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "columbina_ripple", "columbina", Element.HYDRO, pos.x, pos.y, pos.z,
                        true, 500, 40, scaling, 1.30 * tf));
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.5, 4.0, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "columbina_e_init", true, false, false, false);
                }
                // Authentic Columbina C1: immediate free Kuuvahki Interference on Skill cast!
                if (ci.constellation >= 1) {
                    triggerColumbinaGravityInterference(world, player, data, ci, stats, false);
                }
                finishSkillCast(world, player, Element.HYDRO, "☽ Eternal Tides · Gravity Ripple!", 3);
                return true;
            }
            case "ineffa" -> {
                // Authentic gcsim Ineffa Cleaning Mode: Carrier Frequency:
                // - Initial AoE Electro strike
                // - 20s ATK-scaling Optical Flow Shield Barrier
                // - 20s Birgitta off-field periodic Electro drone (strikes every 2.0s + A1 extra 65% ATK Lunar-Charged discharge!)
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, 320)); // 16s CD per gcsim!
                float shieldHp = (float) (7.5 + stats.totalAtk() * 1.15 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, shieldHp, 400, "ineffa");
                AbilityVfxEngine.playShieldDome(world, player, Element.ELECTRO, 2.5f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ELECTRO, 5.2f, 0.48f);

                Vec3 birgPos = pos.add(look.scale(2.0)).add(0, 1.5, 0);
                data.ineffaBirgittaTicks = 400; // 20s Birgitta duration!
                data.ineffaBirgittaX = birgPos.x;
                data.ineffaBirgittaY = birgPos.y;
                data.ineffaBirgittaZ = birgPos.z;
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "birgitta_ineffa", "ineffa", Element.ELECTRO, birgPos.x, birgPos.y, birgPos.z,
                        false, 400, 40, scaling, 1.25 * tf));

                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.2, 3.5, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "ineffa_e_init", true, false, false, false);
                }
                finishSkillCast(world, player, Element.ELECTRO, "⚡ Optical Flow Shield + Birgitta!", 2);
                return true;
            }
            case "zibai" -> {
                // Authentic gcsim Zibai Heaven and Earth Made Manifest -> 15s Lunar Phase Shift mode!
                // - Geo Sword infusion (cannot be overridden) + Phase Shift Radiance (0..100) bar
                // - Press [R] at >=70 Radiance -> Spirit Steed's Stride white horse charge (up to 4x, 5x at C1)!
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, 360)); // 18s CD per gcsim!
                data.zibaiPhaseTicks = 300; // 15s Lunar Phase Shift!
                ci.infusionTicks = 300;
                data.zibaiStridesUsed = 0;
                data.zibaiRadiance = ci.constellation >= 1 ? 100f : 15f; // C1 immediately grants 100 Radiance!
                data.zibaiC1FirstStrideBonus = ci.constellation >= 1;
                data.zibaiSelenicDescentTicks = 80; // A1 Selenic Descent (4s)!

                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.GEO, 5.2f, 0.80f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.GEO, 5.5f, 0.48f);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ZIBAI_HORSE_CHARGE,
                        pos.x, pos.y + 0.4, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 3.8f, 0.55f, 0xFFE899, 0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.0, 3.0, 5.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.skillMultiplier() * 0.70, tf, 1.0f, "zibai_e_enter", true, false, false, true);
                }
                player.sendOverlayMessage(Component.literal("✦ Lunar Phase Shift Active! Build 70 Radiance -> Press [R] for Spirit Steed's Stride!")
                        .withStyle(s -> s.withColor(0xFFE888)));
                finishSkillCast(world, player, Element.GEO, "✦ LUNAR PHASE SHIFT!", 2);
                return true;
            }
            case "yelan", "sayu", "kirara", "mualani" -> {
                consumeSkillChargeOrStartCd(data, ci, computeAdjustedSkillCd(data, ci, held ? 200 : 140));
                double boost = held ? 1.65 : 1.12;
                launchPlayer(player, look.x * boost, 0.26, look.z * boost);
                if (held) {
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 2, false, false));
                    if ("kirara".equals(ci.characterId)) {
                        GenshinAttachments.getAura(player).grantShield(Element.DENDRO, (float) (8.0 + stats.maxHp() * 0.25), 280, "kirara");
                        AbilityVfxEngine.playShieldDome(world, player, Element.DENDRO, 2.2f);
                    }
                }
                AbilityVfxEngine.playShockwave(world, pos.x + look.x * 3.0, pos.y, pos.z + look.z * 3.0, el, held ? 7.0f : 4.8f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(held ? 9.5 : 6.5, 3.5, held ? 9.5 : 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier() * (held ? 1.50 : 1.0), tf, 1.5f, ci.characterId + "_dash", true, false, false, false);
                }
                finishSkillCast(world, player, el, def.skillName() + (held ? " (Surge!)" : "!"), held ? 4 : 3);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Resolves authentic Tap vs Hold base skill cooldowns for custom-handled character kits (e.g., Lisa 1s Tap vs 16s Hold). */
    public static int resolveCustomSkillBaseCooldown(String charId, int defaultSkillCdTicks, boolean held) {
        if ("lisa".equals(charId)) {
            return held ? SkillKitRules.LISA_HOLD_SKILL_CD_TICKS : SkillKitRules.LISA_TAP_SKILL_CD_TICKS;
        }
        return defaultSkillCdTicks + (held ? 30 : 0);
    }

    private static int computeAdjustedSkillCd(PlayerGenshinData data, CharacterInstance ci, int baseCd) {
        int cd = baseCd;
        if (data.barbaraLoopTicks > 0) cd = (int) (cd * 0.85);
        if ("bennett".equals(ci.characterId)) {
            if (ci.hasA1Passive()) cd = (int) (cd * 0.80);
            if (ci.hasA4Passive() && data.bennettFieldTicks > 0) cd = (int) (cd * 0.50);
        }
        com.genshincraft.weapon.WeaponInstance eqWep = data.getEquippedWeapon(ci);
        int chronoLv = eqWep != null
                ? eqWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CHRONO_HASTE) : 0;
        if (chronoLv > 0) {
            cd = (int) Math.round(cd * Math.max(0.45, 1.0 - 0.04 * chronoLv));
        }
        return Math.max(20, cd);
    }

    private static void consumeSkillChargeOrStartCd(PlayerGenshinData data, CharacterInstance ci, int cdTicks) {
        int maxCharges = SkillKitRules.maxSkillCharges(ci.characterId, ci.constellation);
        if (maxCharges > 1) {
            ci.skillCharges = Math.max(0, ci.skillCharges - 1);
            if (ci.skillCooldownTicks <= 0) {
                ci.skillCooldownTicks = cdTicks;
            }
        } else {
            ci.skillCooldownTicks = cdTicks;
        }
    }

    private static void finishSkillCast(ServerLevel world, ServerPlayer player, Element el, String popupName, int particles) {
        Vec3 pos = player.position();
        PlayerGenshinData pData = GenshinAttachments.getPlayerData(player);
        CharacterInstance activeCi = pData.getActiveCharacter();
        String cid = activeCi.characterId;
        boolean isHeld = popupName != null && popupName.contains("Hold");
        com.genshincraft.gcsim.GcsimCombatBridge.onSkillCast(world, player, pData, activeCi, pData.computeStats(activeCi), isHeld);
        com.genshincraft.weapon.WeaponInstance skillWep = pData.getEquippedWeapon(activeCi);
        int sanctLv = skillWep != null
                ? skillWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.GUARDIAN_SANCTUARY) : 0;
        if (sanctLv > 0 && world.getGameTime() >= pData.sanctuaryEnchantCdTick) {
            pData.sanctuaryEnchantCdTick = world.getGameTime() + 120L;
            PartyManager.healEntireParty(player, 1.5f + 0.6f * sanctLv, false);
        }
        // Broadcast authentic 3D SkillObj model on Skill cast (for characters without an already-active persistent deployable)!
        // Raiden's Chakra ring is rendered persistently directly behind the active player for the full 25s raidenEyeTicks!
        var skillObj = com.genshincraft.model3d.SkillObjRegistry.forSkill(cid);
        if (skillObj != null && !"raiden".equals(cid)) {
            boolean alreadyDeployed = false;
            for (var dep : pData.deployables) {
                if (cid.equals(dep.ownerCharId) && dep.remainingTicks > 0
                        && com.genshincraft.model3d.SkillObjRegistry.forDeployable(dep.ownerCharId, dep.kind) != null) {
                    alreadyDeployed = true;
                    break;
                }
            }
            if (!alreadyDeployed) {
                Vec3 look = player.getLookAngle();
                double ox = skillObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.ORBIT_PLAYER
                        ? pos.x : pos.x + look.x * 2.1;
                double oz = skillObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.ORBIT_PLAYER
                        ? pos.z : pos.z + look.z * 2.1;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKILL_OBJ_3D,
                        ox, pos.y, oz, (float) Math.toRadians(-player.getYRot()), 0f,
                        1.0f, Math.min(4.5f, skillObj.defaultDurationSec()), el.rgbColor(), skillObj.index());
            }
        }
        // Pyro or Electro Elemental Skills trigger Burgeon / Hyperbloom on nearby Dendro Cores!
        if (el == Element.PYRO || el == Element.ELECTRO) {
            triggerCoresForPyroElectroAction(world, player, activeCi, pData.computeStats(activeCi), el,
                    pos.add(player.getLookAngle().scale(2.2)), isHeld ? 7.2 : 5.8, 0.0);
        }
        PartyManager.grantElementalParticles(player, el, particles);
        ElementalCombatEngine.spawnElementParticles(world, pos.x, pos.y + 1.0, pos.z, el, 18);
        GenshinSounds.playCharacterSkill(world, pos, cid, el, isHeld);
        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z, popupName, el.argbColor(), false, true);
        PartyManager.syncToClient(player);
    }

    /**
     * Freezes the top water layer beneath any Cryo attack path & impact point (including empty-water swings,
     * ranged Cryo catalysts/bows, Cryo skills, and Cryo bursts!).
     */
    private static void freezeWaterUnderCryoAttack(ServerLevel world, ServerPlayer player, double maxRange, int radius) {
        if (world == null || player == null) return;
        ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), Math.min(2, radius));
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double step = 1.5;
        for (double d = 1.5; d <= maxRange; d += step) {
            Vec3 sample = eye.add(look.scale(d));
            int frozen = ElementalCombatEngine.freezeWaterLayerAround(world, sample.x, sample.y, sample.z, d >= maxRange - 1.5 ? radius : 1);
            if (frozen > 0 && d > 4.0) break;
        }
    }

    public static void castElementalBurst(ServerPlayer player) {
        castElementalBurst(player, false);
    }

    public static void castElementalBurst(ServerPlayer player, boolean holdBurst) {
        if (isPlayerIncapacitated(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();

        // Varesa & Flins: Tap Q after E spends ONLY 30 Energy for special auto-plunge Burst (bypasses full Q CD)!
        boolean isMiniBurst = !holdBurst && (
                ("varesa".equals(ci.characterId) && data.varesaPlungeReadyTicks > 0)
                || ("flins".equals(ci.characterId) && data.flinsMiniBurstReadyTicks > 0));
        if (isMiniBurst) {
            if (ci.currentEnergy < 30.0f) {
                player.sendOverlayMessage(Component.literal("Special Burst needs 30 Energy ("
                        + (int) ci.currentEnergy + "/30)")
                        .withStyle(s -> s.withColor(0xFFCC55)));
                return;
            }
            ci.currentEnergy = Math.max(0f, ci.currentEnergy - 30.0f);
            ci.burstCooldownTicks = 20; // Short 1.0s lockout (cleared immediately on next E!)
            data.burstAnimTicks = 0;
            data.activeChannelTicks = 0;
            data.activeSprintTicks = 0;
            ComputedStats miniStats = data.computeStats(ci);
            ServerLevel miniWorld = player.level();
            CharacterKitSpecialExecutor.tryCustomBurst(miniWorld, player, data, ci, def, miniStats, false);
            GenshinSounds.playCharacterBurst(miniWorld, player.position(), ci.characterId, def.element());
            PartyManager.syncToClient(player);
            return;
        }
        if (ci.burstCooldownTicks > 0) {
            player.sendOverlayMessage(Component.literal(def.burstName() + " on cooldown (" + String.format("%.1fs", ci.burstCooldownTicks / 20.0) + ")")
                    .withStyle(s -> s.withColor(0xFFAA66)));
            return;
        }
        boolean skirkFreeBurst = "skirk".equals(ci.characterId)
                && (data.skirkStanceTicks > 0 || data.skirkVoidRifts > 0 || data.gcsim.getStacks("skirk_subtlety") >= 50);
        boolean mavuikaSpiritBurst = "mavuika".equals(ci.characterId)
                && data.gcsim.getStacks("fighting_spirit") >= 100;
        if (!skirkFreeBurst && !mavuikaSpiritBurst && ci.currentEnergy < def.burstEnergyCost()) {
            player.sendOverlayMessage(Component.literal(def.burstName() + " needs Energy ("
                    + (int) ci.currentEnergy + "/" + def.burstEnergyCost() + ")")
                    .withStyle(s -> s.withColor(0xFFCC55)));
            return;
        }
        if (mavuikaSpiritBurst) {
            int fs = data.gcsim.getStacks("fighting_spirit");
            data.gcsim.setStacks("fighting_spirit", "mavuika", 0, 200);
            double qBonus = Math.min(0.45, fs * 0.0022);
            data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("mavuika_fighting_spirit_q", "mavuika", false, false, null,
                    com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 160).dmgBonus(qBonus));
        }

        ci.currentEnergy = 0f;
        com.genshincraft.weapon.WeaponInstance preBurstWep = data.getEquippedWeapon(ci);
        int burstChronoLv = preBurstWep != null
                ? preBurstWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CHRONO_HASTE) : 0;
        ci.burstCooldownTicks = burstChronoLv > 0
                ? Math.max(40, (int) Math.round(def.burstCooldownTicks() * Math.max(0.45, 1.0 - 0.04 * burstChronoLv)))
                : def.burstCooldownTicks();
        data.burstAnimTicks = 0;
        data.activeChannelTicks = 0;
        data.activeSprintTicks = 0;

        ComputedStats stats = data.computeStats(ci);
        ServerLevel world = player.level();
        double scaling = def.extractScalingValue(stats, ci.level);
        double talentFactor = CharacterDef.talentLevelFactor(ci.effectiveBurstTalent());
        Element el = def.element();
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        if (el == Element.CRYO) {
            freezeWaterUnderCryoAttack(world, player, 10.0, 4);
        }

        if (stats.hasFourPiece(ArtifactSet.THE_EXILE)) {
            for (int i = 0; i < 4; i++) {
                CharacterInstance ally = data.getPartyCharacter(i);
                if (ally != ci) ally.addEnergy(6.0f, 1.0);
            }
        }
        com.genshincraft.weapon.WeaponInstance burstWep = data.getEquippedWeapon(ci);
        int archonLv = burstWep != null
                ? burstWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ARCHON_RESONANCE) : 0;
        if (archonLv > 0) {
            float bonusEnergy = 3.0f + archonLv;
            for (int i = 0; i < 4; i++) {
                CharacterInstance ally = data.getPartyCharacter(i);
                if (ally != null && !ally.ko) ally.addEnergy(bonusEnergy, 1.0);
            }
        }
        com.genshincraft.gcsim.GcsimCombatBridge.onBurstCast(world, player, data, ci, stats);

        if (CharacterKitSpecialExecutor.tryCustomBurst(world, player, data, ci, def, stats, holdBurst)) {
            GenshinSounds.playCharacterBurst(world, pos, ci.characterId, el);
            PartyManager.syncToClient(player);
            return;
        }

        boolean nahidaBurst = "nahida".equals(ci.characterId);
        boolean sandroneBurst = "sandrone".equals(ci.characterId);
        double burstR = sandroneBurst ? 24.0 : (nahidaBurst ? 18.0 : 9.0);
        AABB burstBox = player.getBoundingBox().inflate(burstR, (nahidaBurst || sandroneBurst) ? 10.0 : 4.5, burstR);
        List<LivingEntity> targets = world.getEntitiesOfClass(LivingEntity.class, burstBox,
                e -> ElementalCombatEngine.canAffectEntity(player, e));

        boolean meteorBurst = "zhongli".equals(ci.characterId) || "mavuika".equals(ci.characterId)
                || "diluc".equals(ci.characterId) || "klee".equals(ci.characterId) || "eula".equals(ci.characterId);
        if ("lauma".equals(ci.characterId)) {
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.MOON_ANTLER_BURST,
                    pos.x, pos.y, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 8.5f, 1.85f, 0x62FFBE, 0);
            AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.DENDRO, 9.2f, 1.4f);
        } else if ("barbara".equals(ci.characterId)) {
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BARBARA_FOUNTAIN,
                    pos.x, pos.y + 0.06, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 6.2f, 2.45f, 0x72E4FF, 2);
        } else if ("nilou".equals(ci.characterId)) {
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NILOU_LOTUS_BURST,
                    pos.x, pos.y + 0.12, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 7.6f, 2.15f, 0x5EEAFF, 0);
        } else if ("arlecchino".equals(ci.characterId) || "mavuika".equals(ci.characterId)) {
            int crestVar = "arlecchino".equals(ci.characterId) ? 99 : 98;
            int burstKind = "mavuika".equals(ci.characterId)
                    ? GenshinNetworking.SkillVfxPayload.METEOR_IMPACT : GenshinNetworking.SkillVfxPayload.BURST_PILLAR;
            GenshinNetworking.broadcastSkillVfx(world, burstKind,
                    pos.x, pos.y, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 8.8f, 1.35f, el.rgbColor() & 0xFFFFFF, crestVar);
        } else {
            AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, el, 8.8f, meteorBurst);
        }

        // Broadcast authentic 3D SkillObj model for Elemental Burst (Phoenix, Monoceros Whale, Boo Tao, Wolf, Kitsune, Planetarium, etc.)!
        var burstObj = com.genshincraft.model3d.SkillObjRegistry.forBurst(ci.characterId);
        if (burstObj != null && !("raiden".equals(ci.characterId) && data.raidenEyeTicks > 0)) {
            boolean centered = burstObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.ORBIT_PLAYER
                    || burstObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.SKY_RISE;
            double bx = centered ? pos.x : pos.x + look.x * 1.9;
            double bz = centered ? pos.z : pos.z + look.z * 1.9;
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKILL_OBJ_3D,
                    bx, pos.y, bz, (float) Math.toRadians(-player.getYRot()), 0f,
                    1.0f, Math.min(4.5f, burstObj.defaultDurationSec()), el.rgbColor(), burstObj.index());
        }

        // Geo Elemental Bursts (2U) shatter all Iron-pickaxe-tier ores in the blast zone!
        if (el == Element.GEO) {
            ElementalOreBreaker.breakOresInSphere(world, player, pos.add(0, 0.8, 0), 6.2, 2.0f);
        } else if (el == Element.PYRO || el == Element.ELECTRO) {
            triggerCoresForPyroElectroAction(world, player, ci, stats, el, pos, 9.5, 0.0);
        }

        switch (def.burstStyle()) {
            case NUKE_AOE -> {
                double extraSakuraBonus = 0.0;
                int consumedSakura = 0;
                if ("yae_miko".equals(ci.characterId)) {
                    // Authentic Yae Miko Burst: consumes all active Sesshou Sakura totems for extra Tenko Thunderbolts!
                    Iterator<PlayerGenshinData.ActiveDeployable> it = data.deployables.iterator();
                    while (it.hasNext()) {
                        if (it.next().kind.startsWith("sakura_yae_")) {
                            it.remove();
                            consumedSakura++;
                        }
                    }
                    extraSakuraBonus = consumedSakura * 0.45;
                    ci.skillCharges = SkillKitRules.maxSkillCharges("yae_miko", ci.constellation); // Resets Sakura charges!
                }
                boolean hasJadeOrIso = "ningguang".equals(ci.characterId)
                        ? data.gcsim.hasMod("ning_jade_screen")
                        : ("albedo".equals(ci.characterId) && data.deployables.stream().anyMatch(d -> "turret_albedo".equals(d.kind)));
                int mirrorWaves = "alhaitham".equals(ci.characterId) ? Math.max(4, 4 + data.gcsim.getStacks("alhaitham_mirrors") * 2) : 0;
                int extraWaves = "yae_miko".equals(ci.characterId) ? consumedSakura
                        : ("alhaitham".equals(ci.characterId) ? Math.max(0, mirrorWaves - 1)
                        : ("kuki_shinobu".equals(ci.characterId) ? (ci.currentHp <= stats.maxHp() * 0.50 ? 11 : 6)
                        : multiHitBurstExtraWaves(ci.characterId, ci.constellation, hasJadeOrIso)));
                double initShare = extraWaves > 0 ? Math.max(0.18, 1.15 / (extraWaves + 1.0)) : 1.0;

                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.burstMultiplier() * (1.0 + extraSakuraBonus) * initShare, talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, def.weaponType().isBlunt());
                    if ("zhongli".equals(ci.characterId) && !ElementalCombatEngine.isFreezeImmune(mob)) {
                        GenshinAttachments.getAura(mob).applyFrozen(2.5f);
                    }
                    if ("nilou".equals(ci.characterId)) {
                        // Authentic Nilou 2nd Burst Hit (Lingering Aeon): marks hit enemies to detonate 2.0s later!
                        GenshinAttachments.getAura(mob).applyNilouLingeringAeon(40, player.getUUID(),
                                scaling, def.burstMultiplier() * 0.85 * talentFactor);
                    }
                }
                if (extraWaves > 0) {
                    int stepTicks = multiHitBurstIntervalTicks(ci.characterId);
                    double waveMv = def.burstMultiplier() * (1.0 + extraSakuraBonus) * (1.15 / (extraWaves + 1.0)) * talentFactor;
                    Vec3 burstCenter = pos.add(look.scale(2.8));
                    boolean follows = "kuki_shinobu".equals(ci.characterId) || "keqing".equals(ci.characterId)
                            || "xinyan".equals(ci.characterId) || "sigewinne".equals(ci.characterId)
                            || "lyney".equals(ci.characterId) || "traveler_geo".equals(ci.characterId);
                    spawnMultiHitBurst(data, ci.characterId, el, follows ? pos : burstCenter, follows,
                            extraWaves, stepTicks, scaling, waveMv);
                }
                if ("hu_tao".equals(ci.characterId)) {
                    boolean lowHp = ci.currentHp <= stats.maxHp() * 0.50;
                    if (lowHp) {
                        for (LivingEntity mob : targets) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                                    scaling, def.burstMultiplier() * 0.28, talentFactor, 0f, "hutao_q_lowhp_bonus", false, false, true, false);
                        }
                    }
                    PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * (lowHp ? 0.42 : 0.30)), false);
                } else if ("arlecchino".equals(ci.characterId)) {
                    int bol = data.gcsim.getBondOfLife("arlecchino");
                    data.gcsim.setBondOfLife("arlecchino", 0);
                    float arleHeal = (float) Math.max(stats.maxHp() * 0.35, stats.maxHp() * (bol * 0.0045) + stats.totalAtk() * 0.45);
                    PartyManager.healCharacter(player, ci, arleHeal, false, true); // Bypasses Arlecchino combat heal immunity!
                    ci.skillCooldownTicks = 0; // Authentic Balemoon Rising resets E CD!
                }
                if ("fischl".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_fischl", "fischl", Element.ELECTRO, pos.x + look.x * 2.5, pos.y + 1.5, pos.z + look.z * 2.5,
                            false, 240, 24, scaling, 1.35 * talentFactor));
                }
                // Authentic gcsim Zibai Tri-Sphere Eminence Burst: 2-hit DEF-scaled Geo nuke (2nd hit = Direct Lunar-Crystallize!) + extends Lunar Phase Shift +1.7s!
                if ("zibai".equals(ci.characterId)) {
                    if (data.zibaiPhaseTicks > 0) {
                        data.zibaiPhaseTicks += 34; // +1.7s exact gcsim extension!
                        ci.infusionTicks = Math.max(ci.infusionTicks, data.zibaiPhaseTicks);
                    }
                    double q2Base = (stats.totalDef() * 0.45 + 2.2) * talentFactor;
                    for (LivingEntity mob : targets) {
                        ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob,
                                Element.GEO, q2Base, 0.0, 0xFFFFEA99);
                    }
                    if (data.moondriftTicks > 0 && !targets.isEmpty()) {
                        ElementalCombatEngine.triggerMoondriftHarmony(world, player, data, ci, stats, targets.get(0));
                    }
                }
                world.sendParticles(ParticleTypes.EXPLOSION, pos.x, pos.y + 1.0, pos.z, 3, 2.0, 0.8, 2.0, 0.05);
            }
            case INFUSION_STANCE -> {
                ci.infusionTicks = "cyno".equals(ci.characterId) ? 360 : ("noelle".equals(ci.characterId) || "xiao".equals(ci.characterId) || "razor".equals(ci.characterId) ? 300 : 240);
                if ("mavuika".equals(ci.characterId)) data.mavuikaBuffTicks = 200;
                if ("xiao".equals(ci.characterId)) {
                    // Authentic Xiao Bane of All Evil sky-high Plunge Jump Boost!
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 240, 3, false, false));
                }
                if ("gaming".equals(ci.characterId)) {
                    // Authentic Gaming Burst: Man Chai repeatedly returns every 3s to reset Bestial Ascent Skill CD!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "man_chai_gaming", "gaming", Element.PYRO, pos.x, pos.y, pos.z,
                            true, 240, 60, stats.maxHp(), 0.12));
                }
                AbilityVfxEngine.playWeaponAttackVfx(world, player, def.weaponType(), el, 3, true, null);
                ComputedStats infused = data.computeStats(ci);
                double infScale = def.extractScalingValue(infused, ci.level);
                int stanceExtra = multiHitBurstExtraWaves(ci.characterId, ci.constellation, false);
                double initShare = stanceExtra > 0 ? Math.max(0.20, 1.15 / (stanceExtra + 1.0)) : 1.0;
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, infused, el,
                            infScale, def.burstMultiplier() * initShare, talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, def.weaponType().isBlunt());
                }
                if (stanceExtra > 0) {
                    spawnMultiHitBurst(data, ci.characterId, el, pos, true,
                            stanceExtra, multiHitBurstIntervalTicks(ci.characterId),
                            infScale, def.burstMultiplier() * (1.15 / (stanceExtra + 1.0)) * talentFactor);
                }
            }
            case COORDINATED_STRIKES -> {
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, el, 6.5f, 1.0f);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "coordinated", ci.characterId, el, pos.x, pos.y, pos.z,
                        true, 300, 9999, scaling, 1.25 * talentFactor));
                if ("candace".equals(ci.characterId)) {
                    // Authentic Candace Q: grants party-wide Hydro Infusion to Sword/Claymore/Polearm allies + 3 Swap Hydro Waves!
                    data.candaceInfusionTicks = ci.constellation >= 1 ? 240 : 180;
                    data.candaceSwapWavesLeft = 3;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "✦ WAGTAIL'S TIDE (PARTY HYDRO INFUSION)!", Element.HYDRO.argbColor(), false, true);
                }
                if ("beidou".equals(ci.characterId) || "thoma".equals(ci.characterId)) {
                    GenshinAttachments.getAura(player).grantShield(el, (float) (5.0 + stats.maxHp() * 0.22), 300, ci.characterId);
                    AbilityVfxEngine.playShieldDome(world, player, el, 2.5f);
                }
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, 1.90, talentFactor, 1.0f,
                            ci.characterId + "_q_init", true, false, true, false);
                }
            }
            case ORBIT_PULSE_ZONE -> {
                if ("traveler_anemo".equals(ci.characterId)) {
                    // Authentic Genshin Anemo Traveler Gust Surge: towering traveling Tornado that pulls enemies,
                    // absorbs Cryo > Pyro > Hydro > Electro, and STAYS cleanly once it meets any obstacle!
                    Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
                    Vec3 dir = flatLook.lengthSqr() > 1e-4 ? flatLook.normalize() : new Vec3(0.0, 0.0, 1.0);
                    double spawnDist = 0.4;
                    boolean blockedOnSpawn = false;
                    for (double d = 0.6; d <= 1.85; d += 0.35) {
                        double tx = pos.x + dir.x * d;
                        double tz = pos.z + dir.z * d;
                        if (isAnemoTornadoObstacle(world, tx, pos.y, tz, dir.x, dir.z)) {
                            blockedOnSpawn = true;
                            break;
                        }
                        spawnDist = d;
                    }
                    data.anemoTornadoTicks = PlayerGenshinData.ANEMO_TORNADO_DURATION_TICKS;
                    data.anemoTornadoX = pos.x + dir.x * spawnDist;
                    data.anemoTornadoY = pos.y;
                    data.anemoTornadoZ = pos.z + dir.z * spawnDist;
                    data.anemoTornadoDirX = blockedOnSpawn ? 0.0 : dir.x;
                    data.anemoTornadoDirZ = blockedOnSpawn ? 0.0 : dir.z;
                    data.anemoTornadoElement = Element.ANEMO;
                    data.anemoTornadoHitCd = 0;

                    AbilityVfxEngine.playVortex(world, data.anemoTornadoX, data.anemoTornadoY, data.anemoTornadoZ, Element.ANEMO, 5.2f, 0.70f);
                    GenshinNetworking.broadcastPopup(world, data.anemoTornadoX, data.anemoTornadoY + 3.2, data.anemoTornadoZ,
                            "✦ GUST SURGE TORNADO!", Element.ANEMO.argbColor(), true, true);
                    // Immediate absorption check + initial hit so casting into a Pyro/Cryo/Hydro/Electro enemy infuses instantly!
                    tryAbsorbAnemoTornadoElement(world, player, data);
                    tickAnemoTornadoDamage(world, player, data, ci, stats);
                    PartyManager.syncToClient(player);
                    break;
                }
                if ("amber".equals(ci.characterId)) {
                    // Amber Ultimate — Fiery Rain: chooses closest enemy, places big static red circle on its position,
                    // rains lots of Pyro arrows from above for 3.0s (60 ticks)!
                    List<LivingEntity> candidates = world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(24.0, 12.0, 24.0),
                            e -> ElementalCombatEngine.canAffectEntity(player, e));
                    candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
                    Vec3 rainCenter;
                    if (!candidates.isEmpty()) {
                        rainCenter = candidates.get(0).position();
                    } else {
                        Vec3 flatL = new Vec3(look.x, 0.0, look.z);
                        if (flatL.lengthSqr() > 1e-4) flatL = flatL.normalize();
                        else flatL = new Vec3(0.0, 0.0, 1.0);
                        rainCenter = pos.add(flatL.scale(6.5));
                    }
                    data.amberRainTicks = PlayerGenshinData.AMBER_RAIN_DURATION_TICKS;
                    data.amberRainX = rainCenter.x;
                    data.amberRainY = rainCenter.y;
                    data.amberRainZ = rainCenter.z;
                    data.amberRainRadius = ci.hasA1Passive() ? 6.2f : 5.4f;
                    data.amberRainWaveCd = 0;
                    GenshinNetworking.broadcastPopup(world, rainCenter.x, rainCenter.y + 2.8, rainCenter.z,
                            "★ FIERY RAIN! ★", Element.PYRO.argbColor(), true, true);
                    tickAmberFieryRain(world, player, data);
                    PartyManager.syncToClient(player);
                    break;
                }
                if ("kaeya".equals(ci.characterId)) {
                    // Kaeya Burst — Glacial Waltz: 3 spinning Cryo icicles (4 at C6 + 15 Energy refund!) dealing Cryo DMG on touch!
                    data.kaeyaBurstTicks = PlayerGenshinData.KAEYA_BURST_BASE_TICKS;
                    data.kaeyaBurstAgeTicks = 0;
                    data.kaeyaIcicleCount = PlayerGenshinData.kaeyaIcicleCountForConstellation(ci.constellation);
                    data.kaeyaC2ExtendedTicks = 0;
                    KAEYA_ICICLE_HIT_TICKS.remove(player.getUUID());
                    if (ci.constellation >= 6) {
                        ci.addEnergy(15.0f, 1.0); // Authentic Kaeya C6: restores 15 Energy!
                    }
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.CRYO, 4.2f, 0.45f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z,
                            ci.constellation >= 6 ? "★ GLACIAL WALTZ (4 ICICLES)! ★" : "★ GLACIAL WALTZ! ★",
                            Element.CRYO.argbColor(), true, true);
                    PartyManager.syncToClient(player);
                    break;
                }
                if ("ineffa".equals(ci.characterId)) {
                    // Authentic gcsim Ineffa Burst: Huge AoE Electro rocket punch + refreshes Birgitta (20s) + A4 party EM buff (+6% ATK for 20s) + C2 shield/nuke!
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 7.5f, false);
                    for (LivingEntity mob : targets) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.burstMultiplier(), talentFactor, 1.0f, "ineffa_q", true, false, true, false);
                        if (ci.constellation >= 2) {
                            ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob,
                                    Element.ELECTRO, stats.totalAtk() * 0.42 * talentFactor, 0.0, 0xFFD2A6FF);
                        }
                    }
                    Vec3 bPos = pos.add(look.scale(2.4)).add(0, 1.5, 0);
                    data.ineffaBirgittaTicks = 400;
                    data.ineffaBirgittaX = bPos.x;
                    data.ineffaBirgittaY = bPos.y;
                    data.ineffaBirgittaZ = bPos.z;
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "birgitta_ineffa", "ineffa", Element.ELECTRO, bPos.x, bPos.y, bPos.z,
                            false, 400, 40, scaling, 1.25 * CharacterDef.talentLevelFactor(ci.effectiveSkillTalent())));
                    if (ci.hasA4Passive()) {
                        data.ineffaA4EmTicks = 400;
                        data.ineffaA4EmBonus = Math.min(220.0, stats.totalAtk() * 3.2); // Minecraft-scaled equivalent of 6% GI ATK (~120-180 EM!)
                    }
                    if (ci.constellation >= 2) {
                        GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, (float) (7.5 + stats.totalAtk() * 1.15), 400, "ineffa");
                        AbilityVfxEngine.playShieldDome(world, player, Element.ELECTRO, 2.5f);
                    }
                    break;
                }
                boolean follows = "xiangling".equals(ci.characterId) || "kaeya".equals(ci.characterId);
                Vec3 center = follows ? pos : pos.add(look.scale(3.5));
                AbilityVfxEngine.playFieldCircle(world, center.x, pos.y, center.z, el, 7.5f, 1.2f);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "zone_" + ci.characterId, ci.characterId, el, center.x, center.y, center.z,
                        follows, 240, 24, scaling, 1.30 * talentFactor));
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, 2.00, talentFactor, 2.0f,
                            ci.characterId + "_q_init", true, false, true, false);
                }
            }
            case TEAM_BUFF_FIELD -> {
                if (!"bennett".equals(ci.characterId)) {
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, el, 9.5f, 1.6f);
                }
                if ("bennett".equals(ci.characterId) || "iansan".equals(ci.characterId)) {
                    data.bennettFieldTicks = 240;
                    data.bennettBaseAtkBuff = stats.baseAtk() * (ci.constellation >= 1 ? 0.45 : 0.35);
                    data.bennettFieldOwnerCharId = ci.characterId;
                    data.bennettFieldX = pos.x;
                    data.bennettFieldY = pos.y;
                    data.bennettFieldZ = pos.z;
                    if ("bennett".equals(ci.characterId)) {
                        // Authentic Bennett Q self-Pyro application (ZERO ICD!) + doubled 12-block radius red Thumbs-Up field!
                        ElementalCombatEngine.applySelfElement(world, player, Element.PYRO, 1.0f, null);
                    }
                }
                if ("furina".equals(ci.characterId)) {
                    data.furinaBurstTicks = 300;
                    data.furinaHasC1 = ci.constellation >= 1;
                    data.furinaFanfareStacks = ci.constellation >= 1 ? 40 : 0; // Authentic C1 instant Fanfare!
                }
                if ("yunjin".equals(ci.characterId)) {
                    data.yunjinFlagTicks = 240;
                    data.yunjinFlagBonus = stats.totalDef() * 0.42 * talentFactor;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "FLYING CLOUD FLAG!", Element.GEO.argbColor(), true, true);
                }
                if ("baizhu".equals(ci.characterId)) {
                    // Authentic Baizhu Holistic Revivification: Seamless Shield refreshes every 2.5s + Heal + Spiritvein!
                    GenshinAttachments.getAura(player).grantShield(Element.DENDRO, (float) (3.0 + stats.maxHp() * 0.16), 60, "baizhu");
                    AbilityVfxEngine.playShieldDome(world, player, Element.DENDRO, 2.2f);
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "baizhu_seamless", "baizhu", Element.DENDRO, pos.x, pos.y, pos.z,
                            true, 280, 50, stats.maxHp(), 0.14 * talentFactor));
                }
                if ("nahida".equals(ci.characterId)) {
                    data.nahidaShrineTicks = 300;
                    data.nahidaEmShare = Math.min(200.0, stats.em() * 0.25 + 60.0);
                    data.nahidaShrineX = pos.x;
                    data.nahidaShrineY = pos.y;
                    data.nahidaShrineZ = pos.z;
                }
                if ("columbina".equals(ci.characterId)) {
                    // Authentic gcsim Columbina Lunar Domain (20s = 400 ticks):
                    // Boosts all Lunar Reaction DMG (+35%), +33% bonus Thundercloud & Moondrift strikes, bonus Dew on Lunar-Bloom!
                    data.columbinaDomainTicks = 400;
                    data.columbinaDomainX = pos.x;
                    data.columbinaDomainY = pos.y;
                    data.columbinaDomainZ = pos.z;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 3.0, pos.z,
                            "☽ LUNAR DOMAIN (20s)!", 0xFF9CE8FF, true, true);
                }
                if ("lauma".equals(ci.characterId)) {
                    // Authentic Lauma Burst (Runo: All Hearts Become the Beating Moon):
                    // Grants 18 Pale Hymn stacks (+6 per Moon Song stack from Hold-E, up to 36!) for 15s!
                    int hymnStacks = Math.min(36, 18 + data.laumaMoonSongStacks * 6);
                    data.laumaMoonSongStacks = 0;
                    data.laumaPaleHymnStacks = hymnStacks;
                    data.laumaPaleHymnTicks = 300;
                    data.laumaPaleHymnBonus = (1.6 + stats.em() * 0.0042) * talentFactor;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 3.0, pos.z,
                            "☽ PALE HYMN ×" + hymnStacks + "!", 0xFF72FFCE, true, true);
                }
                // Restore ALL missing periodic field damage, stances & team buffs for TEAM_BUFF_FIELD Bursts!
                if ("kokomi".equals(ci.characterId)) {
                    ci.infusionTicks = 200; // 10s Ceremonial Garment: HP-scaled Hydro attacks that heal entire party!
                }
                if ("mika".equals(ci.characterId)) {
                    data.mikaBurstHealTicks = 300; // 15s Skyfeather Song NA heal!
                }
                if ("diona".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_diona", "diona", Element.CRYO, pos.x, pos.y, pos.z,
                            false, 240, 40, scaling, 0.85 * talentFactor));
                } else if ("jean".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_jean", "jean", Element.ANEMO, pos.x, pos.y, pos.z,
                            false, 200, 24, scaling, 0.95 * talentFactor));
                } else if ("yaoyao".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_yaoyao", "yaoyao", Element.DENDRO, pos.x, pos.y, pos.z,
                            true, 160, 20, scaling, 0.90 * talentFactor));
                } else if ("sayu".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_sayu", "sayu", Element.ANEMO, pos.x, pos.y, pos.z,
                            false, 240, 30, scaling, 0.95 * talentFactor));
                } else if ("gorou".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_gorou", "gorou", Element.GEO, pos.x, pos.y, pos.z,
                            true, 180, 30, scaling, 1.05 * talentFactor));
                } else if ("faruzan".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_faruzan", "faruzan", Element.ANEMO, pos.x + look.x * 2.5, pos.y, pos.z + look.z * 2.5,
                            false, 360, 40, scaling, 1.10 * talentFactor));
                } else if ("dori".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_dori", "dori", Element.ELECTRO, pos.x, pos.y, pos.z,
                            true, 240, 32, scaling, 0.85 * talentFactor));
                } else if ("charlotte".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_charlotte", "charlotte", Element.CRYO, pos.x, pos.y, pos.z,
                            false, 120, 20, scaling, 0.92 * talentFactor));
                } else if ("mizuki".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_mizuki", "mizuki", Element.ANEMO, pos.x, pos.y, pos.z,
                            false, 240, 30, scaling, 1.05 * talentFactor));
                } else if ("vesna".equals(ci.characterId)) {
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("vesna_q_dmg", "vesna", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.22));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_vesna", "vesna", Element.ANEMO, pos.x, pos.y, pos.z,
                            false, 240, 32, scaling, 0.95 * talentFactor));
                } else if ("vodyanitsa".equals(ci.characterId)) {
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("vodya_q_dmg", "vodyanitsa", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.22));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_vodyanitsa", "vodyanitsa", Element.HYDRO, pos.x, pos.y, pos.z,
                            false, 240, 36, scaling, 0.85 * talentFactor));
                } else if ("nicole".equals(ci.characterId)) {
                    boolean hex = SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("nicole_q_buff", "nicole", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 260)
                            .dmgBonus(hex ? 0.35 : 0.24).em(100.0));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_nicole", "nicole", Element.PYRO, pos.x, pos.y, pos.z,
                            false, 260, 32, scaling, 1.05 * talentFactor));
                } else if ("dahlia".equals(ci.characterId)) {
                    GenshinAttachments.getAura(player).grantShield(Element.HYDRO, (float) (8.0 + stats.maxHp() * 0.34), 240, "dahlia");
                    AbilityVfxEngine.playShieldDome(world, player, Element.HYDRO, 2.4f);
                    data.dahliaBenisonStacks = 4; // 4 Benison stacks refresh shield on Freeze or every 4 NAs!
                    data.dahliaQNaHits = 0;
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("dahlia_q_na", "dahlia", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL, 240).dmgBonus(0.20));
                } else if ("valeriy".equals(ci.characterId)) {
                    data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("valeriy_q_buff", "valeriy", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 240).em(100.0).atkPct(0.18));
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_valeriy", "valeriy", Element.ELECTRO, pos.x, pos.y, pos.z,
                            false, 240, 36, scaling, 0.90 * talentFactor));
                } else if ("prune".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "zone_prune", "prune", Element.ANEMO, pos.x, pos.y, pos.z,
                            false, 200, 32, scaling, 0.85 * talentFactor));
                }
                if ("kazuha".equals(ci.characterId) && ci.constellation >= 6) {
                    ci.infusionTicks = Math.max(ci.infusionTicks, 100);
                }
                if ("xilonen".equals(ci.characterId)) {
                    long pechCount = data.getPartyElements().stream().filter(e ->
                            e == Element.PYRO || e == Element.HYDRO || e == Element.CRYO || e == Element.ELECTRO).count();
                    if (pechCount >= 2) {
                        // >=2 PECH allies: Healer Rhythm mode (continuous 12s DEF-scaled active HoT!)
                        data.xilonenBurstTicks = 240;
                        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                                "🎵 OCELOTLICUE POINT: HEAL RHYTHM (12s)!", Element.GEO.argbColor(), true, true);
                    } else {
                        // <2 PECH allies: Geo DPS Rhythm (2 extra heavy DEF-scaled Geo beats!)
                        spawnMultiHitBurst(data, "xilonen", Element.GEO, pos, true, 2, 10,
                                stats.totalDef(), def.burstMultiplier() * 0.72 * talentFactor);
                        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                                "🎵 OCELOTLICUE POINT: TRIPLE GEO BEATS!", Element.GEO.argbColor(), true, true);
                    }
                }
                if ("nahida".equals(ci.characterId)) {
                    long pyroCnt = data.getPartyElements().stream().filter(e -> e == Element.PYRO).count();
                    long elecCnt = data.getPartyElements().stream().filter(e -> e == Element.ELECTRO).count();
                    long hydroCnt = data.getPartyElements().stream().filter(e -> e == Element.HYDRO).count();
                    int shrineDur = 300 + (hydroCnt >= 2 ? 120 : (hydroCnt == 1 ? 67 : 0));
                    data.nahidaShrineTicks = shrineDur;
                    if (pyroCnt > 0) {
                        data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("nahida_shrine_pyro", "nahida", false, false, Element.DENDRO,
                                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL, shrineDur).dmgBonus(pyroCnt >= 2 ? 0.38 : 0.25));
                    }
                    if (elecCnt > 0) {
                        data.gcsim.setStatus("nahida_shrine_electro", "nahida", shrineDur);
                    }
                    // Immediately apply Nahida's E mark (Seed of Skandha) to every enemy inside the Shrine dome!
                    com.genshincraft.GenshinCraftMod.applyNahidaShrineMarks(player, data);
                }
                float burstHeal = (float) (4.5 + stats.maxHp() * 0.32 * talentFactor) * (float) (1.0 + stats.healingBonus());
                if (def.role() == CharacterRole.HEALER_SUPPORT || "bennett".equals(ci.characterId) || "xilonen".equals(ci.characterId)) {
                    PartyManager.healEntireParty(player, burstHeal, false);
                    boolean isBennett = "bennett".equals(ci.characterId);
                    int pulseInterval = isBennett ? 20 : 36; // Authentic 1s Bennett Burst ticks!
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "heal_pulse_" + ci.characterId, ci.characterId, el, pos.x, pos.y, pos.z,
                            !isBennett, 240, pulseInterval, stats.maxHp(), isBennett ? 0.12 : 0.09));
                    world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, 14, 1.4, 0.7, 1.4, 0.04);
                }
                List<LivingEntity> fieldTargets = "bennett".equals(ci.characterId)
                        ? world.getEntitiesOfClass(LivingEntity.class,
                                player.getBoundingBox().inflate(PlayerGenshinData.BENNETT_FIELD_RADIUS, 5.0, PlayerGenshinData.BENNETT_FIELD_RADIUS),
                                e -> ElementalCombatEngine.canAffectEntity(player, e))
                        : targets;
                for (LivingEntity mob : fieldTargets) {
                    if ("nahida".equals(ci.characterId)) {
                        GenshinAttachments.getAura(mob).applySeedOfSkandha(500);
                        AbilityVfxEngine.playCameraLockMark(world, mob, Element.DENDRO);
                    }
                    if ("qiqi".equals(ci.characterId)) {
                        // Authentic Qiqi Burst marks all hit enemies with 15s Fortune-Preserving Talisman!
                        GenshinAttachments.getAura(mob).applyQiqiTalisman(300);
                        AbilityVfxEngine.playCameraLockMark(world, mob, Element.CRYO);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.burstMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, false);
                }
            }
        }

        if ("kaveh".equals(ci.characterId)) {
            for (DendroCoreEntity core : world.getEntitiesOfClass(DendroCoreEntity.class,
                    player.getBoundingBox().inflate(11.0), DendroCoreEntity::isAlive)) {
                core.triggerKavehRupture(world, player, ci.level, stats.em());
            }
        }
        if ("nefer".equals(ci.characterId)) {
            consumeNeferSeeds(world, player, ci, stats, 5);
        }

        GenshinSounds.playCharacterBurst(world, pos, ci.characterId, el);
        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "★ " + def.burstName().toUpperCase() + " ★", el.argbColor(), true, true);
        PartyManager.syncToClient(player);
    }

    private static void consumeNeferSeeds(ServerLevel world, ServerPlayer player,
                                          CharacterInstance ci, ComputedStats stats, int maxSeeds) {
        PlayerGenshinData pData = GenshinAttachments.getPlayerData(player);
        int dewBoost = pData != null ? pData.consumeVerdantDew(1) : 0;
        double bonus = (stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60 : 0.0) + dewBoost * 0.40;
        int consumed = 0;
        for (DendroCoreEntity core : world.getEntitiesOfClass(DendroCoreEntity.class,
                player.getBoundingBox().inflate(10.0), DendroCoreEntity::isAlive)) {
            if (core.consumeSeedOfDeceit(world, player, ci.level, stats.em(), bonus)) {
                consumed++;
                if (consumed >= maxSeeds) break;
            }
        }
        if (consumed > 0) {
            float heal = (float) (consumed * (1.4 + stats.em() * 0.004));
            PartyManager.healCharacter(player, ci, heal, false);
        }
    }

    public static void tickDeployables(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.deployables.isEmpty()) return;
        ServerLevel world = player.level();

        Iterator<PlayerGenshinData.ActiveDeployable> it = data.deployables.iterator();
        while (it.hasNext()) {
            PlayerGenshinData.ActiveDeployable dep = it.next();
            if (!data.isInParty(dep.ownerCharId)) {
                it.remove();
                continue;
            }
            dep.remainingTicks--;
            if (dep.remainingTicks <= 0) {
                it.remove();
                continue;
            }
            if (dep.followsPlayer) {
                dep.x = player.getX();
                dep.y = player.getY();
                dep.z = player.getZ();
            }
            if ("coordinated".equals(dep.kind)) continue;

            if (dep.remainingTicks % 4 == 0) {
                AbilityVfxEngine.playDeployableAmbient(world, dep.kind, dep.x, dep.y, dep.z, dep.element, dep.remainingTicks);
            }

            dep.tickAccum++;
            if (dep.tickAccum < dep.intervalTicks) continue;
            dep.tickAccum = 0;

            CharacterInstance owner = data.roster.get(dep.ownerCharId);
            if (owner == null) continue;
            ComputedStats ownerStats = data.computeStats(owner);

            // Off-field Pyro/Electro deployables (Kuki ring, Raiden, Xiangling, Thoma, Fischl Oz, Yae Sakura, Ineffa Birgitta, Mavuika) trigger nearby Dendro Cores!
            if (dep.element == Element.PYRO || dep.element == Element.ELECTRO) {
                triggerCoresForPyroElectroAction(world, player, owner, ownerStats, dep.element,
                        new Vec3(dep.x, dep.y, dep.z), 5.6, 0.0);
            }

            if ("birgitta_ineffa".equals(dep.kind)) {
                // Authentic gcsim Ineffa Birgitta periodic AoE Electro discharge (every 2.0s) + A1 extra 65% ATK Direct Lunar-Charged!
                AABB bBox = AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 20.0, 8.0, 20.0);
                List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, bBox, e -> ElementalCombatEngine.canAffectEntity(player, e));
                LivingEntity primary = null;
                double bestD = Double.MAX_VALUE;
                for (LivingEntity m : mobs) {
                    double d = m.distanceToSqr(player);
                    if (d < bestD) { bestD = d; primary = m; }
                }
                if (primary != null) {
                    dep.x = primary.getX();
                    dep.y = primary.getY() + primary.getBbHeight() + 1.1;
                    dep.z = primary.getZ();
                    data.ineffaBirgittaX = dep.x;
                    data.ineffaBirgittaY = dep.y;
                    data.ineffaBirgittaZ = dep.z;
                    AbilityVfxEngine.playShockwave(world, primary.getX(), primary.getY() + 0.4, primary.getZ(), Element.ELECTRO, 4.2f, 0.38f);
                    for (LivingEntity m : world.getEntitiesOfClass(LivingEntity.class,
                            primary.getBoundingBox().inflate(4.0, 3.0, 4.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, m, owner, ownerStats,
                                Element.ELECTRO, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                                "birgitta_dot", true, false, false, false);
                        // Ineffa A1: if Thundercloud is active, deal extra 65% ATK Direct Lunar-Charged discharge!
                        if (owner.hasA1Passive() && data.thundercloudTicks > 0) {
                            ElementalCombatEngine.dealLunarDamage(world, player, data, owner, ownerStats, m,
                                    Element.ELECTRO, ownerStats.totalAtk() * 0.24, 0.0, 0xFFD2A6FF);
                        }
                    }
                    if (world.getRandom().nextFloat() < 0.66f) {
                        PartyManager.grantElementalParticles(player, Element.ELECTRO, 1);
                    }
                }
            } else if ("columbina_ripple".equals(dep.kind)) {
                // Authentic gcsim Columbina Gravity Ripple periodic AoE Hydro pulse around active character (every 2.0s)!
                double rad = data.hasAscendantGleam() ? 6.0 : 4.5;
                AbilityVfxEngine.playShockwave(world, dep.x, dep.y + 0.15, dep.z, Element.HYDRO, (float) rad, 0.36f);
                GenshinSounds.play(world, dep.x, dep.y + 0.7, dep.z, GenshinSounds.COMBAT_AURA_PULSE_HYDRO, SoundSource.PLAYERS, 0.34f, 1.08f);
                boolean hitAny = false;
                for (LivingEntity m : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), rad * 2.0, 4.5, rad * 2.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, m, owner, ownerStats,
                            Element.HYDRO, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            "columbina_ripple_dot", true, false, false, false);
                    hitAny = true;
                }
                if (hitAny) {
                    PartyManager.grantElementalParticles(player, Element.HYDRO, world.getRandom().nextFloat() < 0.67f ? 1 : 2);
                }
            } else if ("baizhu_seamless".equals(dep.kind)) {
                // Authentic Baizhu Seamless Shield refresh + active heal + Dendro Spiritvein attack!
                GenshinAttachments.getAura(player).grantShield(Element.DENDRO, (float) (2.8 + ownerStats.maxHp() * 0.16), 60, "baizhu");
                PartyManager.healCharacter(player, data.getActiveCharacter(),
                        (float) (1.5 + ownerStats.maxHp() * 0.12) * (float) (1.0 + ownerStats.healingBonus()), false);
                world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 3, 0.4, 0.3, 0.4, 0.02);
                AABB bBox = AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 16.0, 8.0, 16.0);
                List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, bBox, e -> ElementalCombatEngine.canAffectEntity(player, e));
                if (!mobs.isEmpty()) {
                    LivingEntity target = mobs.get(0);
                    ElementalCombatEngine.dealElementalHit(world, player, target, owner, ownerStats,
                            Element.DENDRO, owner.def().extractScalingValue(ownerStats, owner.level), 0.95, 1.0, 1.0f,
                            "baizhu_spiritvein", true, false, true, false);
                }
            } else if (dep.kind.startsWith("heal_pulse_")) {
                if ("heal_pulse_bennett".equals(dep.kind)) {
                    // Only heal/infuse when inside Bennett's doubled 12-block red Thumbs-Up circle!
                    // Authentic Genshin Bennett Q applies 1U self-Pyro every 1.0s pulse with ZERO ICD!
                    if (data.isInBennettField(player.getX(), player.getZ())) {
                        PartyManager.healCharacter(player, data.getActiveCharacter(),
                                (float) (1.4 + dep.powerStat * dep.multiplier) * (float) (1.0 + ownerStats.healingBonus()), false);
                        world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 4, 0.5, 0.3, 0.5, 0.02);
                        world.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.9, player.getZ(), 5, 0.35, 0.4, 0.35, 0.02);
                        ElementalCombatEngine.applySelfElement(world, player, Element.PYRO, 1.0f, null);
                    }
                } else {
                    PartyManager.healCharacter(player, data.getActiveCharacter(),
                            (float) (1.4 + dep.powerStat * dep.multiplier) * (float) (1.0 + ownerStats.healingBonus()), false);
                    world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 4, 0.5, 0.3, 0.5, 0.02);
                }
            } else if (dep.kind.startsWith("heal_ring_")) {
                PartyManager.healCharacter(player, data.getActiveCharacter(),
                        (float) (1.2 + ownerStats.maxHp() * 0.09) * (float) (1.0 + ownerStats.healingBonus()), false);
                world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 2, 0.4, 0.3, 0.4, 0.02);
                if ("heal_ring_barbara".equals(dep.kind)) {
                    // Authentic Barbara Melody Loop: self-applies Hydro for EXACTLY 1 tick on each heal tick!
                    ElementalCombatEngine.applyTransientSelfElement(world, player, Element.HYDRO, 1);
                    GenshinSounds.play(world, dep.x, dep.y + 0.9, dep.z, GenshinSounds.COMBAT_AURA_PULSE_HYDRO, SoundSource.PLAYERS, 0.36f, 1.15f);
                }
                AABB box = AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 7.5, 4.0, 7.5);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box, e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, true, false, false, false);
                }
                PartyManager.grantElementalParticles(player, dep.element, 1);
            } else if ("turret_escoffier".equals(dep.kind)) {
                // Escoffier's Cooking Mek flies right beside the active player and fires homing Cryo traces that small-burst on hit!
                float yRad = (float) Math.toRadians(-player.getYRot());
                double rightX = -Math.cos(yRad);
                double rightZ = Math.sin(yRad);
                Vec3 mekOrigin = new Vec3(
                        player.getX() + rightX * 0.92 - Math.sin(yRad) * 0.25,
                        player.getY() + 1.56,
                        player.getZ() + rightZ * 0.92 - Math.cos(yRad) * 0.25);
                if (com.genshincraft.world.HyperbloomMissileManager.spawnCryoHomingTrace(
                        world, player, mekOrigin, dep.powerStat, dep.multiplier)) {
                    if (world.getRandom().nextFloat() < 0.66f) {
                        PartyManager.grantElementalParticles(player, Element.CRYO, 1);
                    }
                }
            } else if (dep.kind.startsWith("turret_") || dep.kind.startsWith("sakura_")) {
                AABB box = AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 24.0, 10.0, 24.0);
                List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, box, e -> ElementalCombatEngine.canAffectEntity(player, e));
                LivingEntity nearest = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity m : mobs) {
                    double d = m.distanceToSqr(dep.x, dep.y, dep.z);
                    if (d < best) { best = d; nearest = m; }
                }
                if (nearest != null) {
                    // Authentic Furina Salon Solitaire: gently drains party HP above 50% to fuel Fanfare stacks!
                    if ("turret_furina".equals(dep.kind)) {
                        int drainedCount = 0;
                        for (int pi = 0; pi < 4; pi++) {
                            CharacterInstance ally = data.getPartyCharacter(pi);
                            if (ally.ko) continue;
                            ComputedStats aSt = data.computeStats(ally);
                            float halfHp = (float) (aSt.maxHp() * 0.50);
                            if (ally.currentHp > halfHp + 0.25f) {
                                float drain = (float) (aSt.maxHp() * 0.03);
                                ally.currentHp = Math.max(halfHp, ally.currentHp - drain);
                                if (pi == data.activePartyIndex && player.isAlive()) {
                                    player.setHealth(Math.max(0.5f, ally.currentHp));
                                }
                                drainedCount++;
                            }
                        }
                        if (drainedCount > 0 && data.furinaBurstTicks > 0) {
                            data.furinaFanfareStacks = Math.min(120, data.furinaFanfareStacks + drainedCount * 4);
                        }
                    }
                    Vec3 diff = nearest.position().add(0, nearest.getBbHeight() * 0.5, 0).subtract(dep.x, dep.y + 0.8, dep.z);
                    float bYaw = (float) Math.atan2(-diff.x, diff.z);
                    float bPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                            dep.x, dep.y + 0.8, dep.z, bYaw, bPitch,
                            (float) Math.max(1.5, diff.length()), 0.25f, dep.element.rgbColor(), 0);
                    ElementalCombatEngine.dealElementalHit(world, player, nearest, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, false, false, false, false);
                    PartyManager.grantElementalParticles(player, dep.element, 1);
                }
            } else if ("man_chai_gaming".equals(dep.kind)) {
                // Authentic Gaming Burst: Man Chai bounces back resetting Gaming's Skill CD & healing him!
                owner.skillCooldownTicks = 0;
                PartyManager.healCharacter(player, owner, (float) (dep.powerStat * dep.multiplier), false);
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.2, player.getZ(), Element.PYRO, 3.4f, 0.32f);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.0, player.getZ(),
                        "★ MAN CHAI: SKILL RESET!", Element.PYRO.argbColor(), false, true);
            } else if (dep.kind.startsWith("multihit_")) {
                // Staggered Multi-Hit Ultimate wave execution!
                Element waveEl = dep.element;
                if ("chasca".equals(dep.ownerCharId)) {
                    List<Element> pech = data.getPartyElements().stream()
                            .filter(e -> e == Element.PYRO || e == Element.HYDRO || e == Element.CRYO || e == Element.ELECTRO)
                            .toList();
                    if (!pech.isEmpty()) {
                        waveEl = pech.get((dep.remainingTicks / Math.max(1, dep.intervalTicks)) % pech.size());
                    }
                }
                AbilityVfxEngine.playShockwave(world, dep.x, dep.y + 0.4, dep.z, waveEl, 5.2f, 0.32f);
                AABB waveBox = AABB.ofSize(new Vec3(dep.x, dep.y + 0.8, dep.z), 14.0, 6.0, 14.0);
                List<LivingEntity> waveMobs = world.getEntitiesOfClass(LivingEntity.class, waveBox,
                        e -> ElementalCombatEngine.canAffectEntity(player, e));
                boolean singleHoming = "ningguang".equals(dep.ownerCharId) || "tighnari".equals(dep.ownerCharId) || "chasca".equals(dep.ownerCharId);
                for (LivingEntity mob : waveMobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, owner, ownerStats,
                            waveEl, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind + "_" + dep.remainingTicks, false, false, true, owner.def().weaponType().isBlunt());
                    if (singleHoming) break;
                }
            } else {
                if ("ring_nilou".equals(dep.kind)) {
                    GenshinSounds.play(world, dep.x, dep.y + 0.6, dep.z, GenshinSounds.COMBAT_AURA_PULSE_HYDRO, SoundSource.PLAYERS, 0.34f, 0.96f);
                } else if ("ring_lauma".equals(dep.kind)) {
                    GenshinSounds.play(world, dep.x, dep.y + 0.7, dep.z, GenshinSounds.COMBAT_AURA_PULSE_DENDRO, SoundSource.PLAYERS, 0.36f, 1.04f);
                } else if ("zone_jean".equals(dep.kind)) {
                    // Authentic Jean Sunfire Dandelion Breeze: pulses self-Anemo cleanse onto player!
                    ElementalCombatEngine.applyTransientSelfElement(world, player, Element.ANEMO, 1);
                } else if ("ring_dori".equals(dep.kind)) {
                    // Authentic Dori Jinni tether: restores Energy to active character each pulse!
                    data.getActiveCharacter().addEnergy(3.5f, 1.0);
                } else if ("ring_gorou".equals(dep.kind)) {
                    // Authentic Gorou Q: automatically pulls nearby Crystallize Shards right to the player!
                    for (var shard : world.getEntitiesOfClass(com.genshincraft.entity.CrystallizeShardEntity.class,
                            player.getBoundingBox().inflate(12.0), com.genshincraft.entity.CrystallizeShardEntity::isAlive)) {
                        shard.setPos(player.getX(), player.getY() + 0.5, player.getZ());
                    }
                }
                AABB box = AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 9.5, 4.5, 9.5);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box, e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if ("ring_lauma".equals(dep.kind)) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        ma.applyNamedResShred("lauma", Element.DENDRO, 0.25, 200);
                        ma.applyNamedResShred("lauma", Element.HYDRO, 0.25, 200);
                    } else if ("zone_faruzan".equals(dep.kind)) {
                        GenshinAttachments.getAura(mob).applyNamedResShred("faruzan", Element.ANEMO, 0.30, 120);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, "xiangling".equals(dep.ownerCharId) || "nilou".equals(dep.ownerCharId), false, true, false);
                }
            }
        }
    }

    public static void triggerCoresForPyroElectroAction(ServerLevel world, ServerPlayer player,
                                                         CharacterInstance ci, ComputedStats stats,
                                                         Element el, Vec3 center, double radius, double rayReach) {
        if (player != null) {
            String imbue = GenshinAttachments.getPlayerData(player).sandboxImbueElement;
            if (imbue != null && !imbue.isEmpty()) {
                Element imbueEl = Element.fromId(imbue);
                if (imbueEl == Element.PHOTO || imbueEl == Element.ABYSS) {
                    el = imbueEl;
                }
            }
        }
        if (el == Element.PHOTO) {
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerDiffraction(
                    world, player, center, Math.max(radius, 5.0), ci.level, stats.em(), 0.0);
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerGrowthOnNearbyBlooms(
                    world, center, Math.max(radius, 5.0), 1.0f);
            if (rayReach > 4.5) {
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                for (double d = 4.5; d <= Math.min(rayReach, 14.0); d += 3.5) {
                    Vec3 pt = eye.add(look.scale(d));
                    com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerDiffraction(
                            world, player, pt, 3.5, ci.level, stats.em(), 0.0);
                    com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerGrowthOnNearbyBlooms(
                            world, pt, 3.5, 1.0f);
                }
            }
            return;
        }
        if (el == Element.GEO) {
            double geoBonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60 : 0.0;
            ElementalCombatEngine.triggerSolidifyOnNearbyBlooms(world, player, center, Math.max(radius, 4.8), ci.level, stats.em(), geoBonus);
            if (rayReach > 4.5) {
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                for (double d = 4.5; d <= Math.min(rayReach, 14.0); d += 3.5) {
                    ElementalCombatEngine.triggerSolidifyOnNearbyBlooms(world, player, eye.add(look.scale(d)), 3.2, ci.level, stats.em(), geoBonus);
                }
            }
            return;
        }
        if (el == Element.ANEMO) {
            double anemoBonus = stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER) ? 0.60 : 0.0;
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerSandstorm(
                    world, player, center, Math.max(radius, 5.0), ci.level, stats.em(), anemoBonus);
            if (rayReach > 4.5) {
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                for (double d = 4.5; d <= Math.min(rayReach, 14.0); d += 3.5) {
                    com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerSandstorm(
                            world, player, eye.add(look.scale(d)), 3.5, ci.level, stats.em(), anemoBonus);
                }
            }
            return;
        }
        if (el != Element.PYRO && el != Element.ELECTRO) return;
        double bonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60
                : (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) && el == Element.PYRO ? 0.40
                : (stats.hasFourPiece(ArtifactSet.THUNDERING_FURY) && el == Element.ELECTRO ? 0.40 : 0.0));
        ElementalCombatEngine.triggerNearbyDendroCores(world, player, center, el, radius, ci.level, stats.em(), bonus);
        if (rayReach > 4.5) {
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            for (double d = 4.5; d <= Math.min(rayReach, 14.0); d += 3.5) {
                ElementalCombatEngine.triggerNearbyDendroCores(world, player, eye.add(look.scale(d)), el, 3.2, ci.level, stats.em(), bonus);
            }
        }
    }

    public static void replaceDeployablePublic(PlayerGenshinData data, PlayerGenshinData.ActiveDeployable fresh) {
        replaceDeployable(data, fresh);
    }

    private static void replaceDeployable(PlayerGenshinData data, PlayerGenshinData.ActiveDeployable fresh) {
        data.deployables.removeIf(d -> d.kind.equals(fresh.kind) && d.ownerCharId.equals(fresh.ownerCharId));
        data.deployables.add(fresh);
    }

    private static List<LivingEntity> findTargetsInFront(ServerLevel world, ServerPlayer player, double reach, boolean ranged) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 rayEnd = eye.add(look.scale(reach));
        AABB search = player.getBoundingBox().inflate(reach);
        double minDot = ranged ? 0.88 : 0.35;
        List<LivingEntity> list = world.getEntitiesOfClass(LivingEntity.class, search, mob -> {
            if (!ElementalCombatEngine.canAffectEntity(player, mob)) return false;
            Vec3 toMob = mob.position().add(0, mob.getBbHeight() * 0.5, 0).subtract(eye);
            double dist = toMob.length();
            if (dist > reach) return false;
            if (ranged && mob.getBoundingBox().inflate(0.28).clip(eye, rayEnd).isPresent()) return true;
            if (dist < 1.8) return true;
            return toMob.normalize().dot(look) >= minDot;
        });
        if (ranged && list.size() > 1) {
            list.sort((a, b) -> {
                boolean aHit = a.getBoundingBox().inflate(0.28).clip(eye, rayEnd).isPresent();
                boolean bHit = b.getBoundingBox().inflate(0.28).clip(eye, rayEnd).isPresent();
                if (aHit != bHit) return aHit ? -1 : 1;
                return Double.compare(a.distanceToSqr(player), b.distanceToSqr(player));
            });
        }
        return list;
    }

    // =========================================================================
    // GENSHIN DASH (SHIFT), UNIVERSAL PLUNGE ATTACKS, AND NOD-KRAI TICK ENGINE
    // =========================================================================

    /**
     * Authentic Genshin Impact Dash on Left Shift press:
     * 2 consecutive dash charges (0.9s recharge), 0.35s dodge i-frames, forward impulse burst,
     * stamina-to-hunger exhaustion, and smooth transition into Sprint while Shift stays held!
     */
    public static void handleGenshinDash(ServerPlayer player) {
        handleGenshinDash(player, 0.0f, 0.0f);
    }

    /**
     * Beidou / Yun Jin / Candace Hold-E counter stance: grants full damage immunity while holding [R]
     * whenever their Elemental Skill is available (off cooldown or has charges).
     */
    public static void handleCounterHoldGuardTick(ServerPlayer player) {
        if (isPlayerIncapacitated(player) || player.isSpectator()) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko || !SkillKitRules.isImmortalCounterHoldSkill(ci.characterId)) return;
        int maxChg = SkillKitRules.maxSkillCharges(ci.characterId, ci.constellation);
        if (maxChg > 1 ? ci.skillCharges <= 0 : ci.skillCooldownTicks > 0) return;

        boolean fresh = data.counterHoldImmortalTicks <= 0;
        data.counterHoldImmortalTicks = 6;
        CharacterKitSpecialExecutor.handleCounterHoldGuard(player.level(), player, data, ci, data.computeStats(ci));
        if (fresh) {
            AbilityVfxEngine.playShieldDome(player.level(), player, ci.def().element(), 1.9f);
        }
    }

    public static void handleGenshinDash(ServerPlayer player, float moveDirX, float moveDirZ) {
        if (isPlayerIncapacitated(player) || player.isSpectator() || player.isPassenger()) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        boolean mizukiFloating = ci != null && "mizuki".equals(ci.characterId) && data.mizukiFloatTicks > 0;
        // Dash is strictly disabled while airborne (allowed on ground, water-walking surface, underwater, OR during Mizuki Dreamdrifter float!)
        if (!player.onGround() && !player.isInWater() && !mizukiFloating) return;
        if (ci.ko || data.dashInternalCdTicks > 0 || data.dashCharges <= 0) return;

        data.dashCharges--;
        data.dashInternalCdTicks = 7;
        if (data.dashChargeCooldownTicks <= 0) {
            data.dashChargeCooldownTicks = 18; // 0.9s charge recharge
        }
        player.setInvulnerableTime(7); // 0.35s authentic dodge i-frames!
        player.causeFoodExhaustion(0.12f);

        ServerLevel world = player.level();
        // Use active WASD movement direction if provided; otherwise dash forward along look direction!
        Vec3 horiz;
        if (Float.isFinite(moveDirX) && Float.isFinite(moveDirZ)
                && (moveDirX * moveDirX + moveDirZ * moveDirZ) > 1e-4f) {
            horiz = new Vec3(moveDirX, 0.0, moveDirZ).normalize();
        } else {
            Vec3 look = player.getLookAngle();
            horiz = new Vec3(look.x, 0.0, look.z);
            if (horiz.lengthSqr() < 1e-4) horiz = new Vec3(0, 0, 1);
            else horiz = horiz.normalize();
        }

        // Halved dash distance (0.44 instead of 0.88), brisker horizontal dash during Mizuki Dreamdrifter float!
        double dashSpeed = mizukiFloating ? 0.96 : 0.44;
        double vy = mizukiFloating ? 0.0 : (player.onGround() ? 0.05 : Math.max(player.getDeltaMovement().y, 0.01));
        launchPlayer(player, horiz.x * dashSpeed, vy, horiz.z * dashSpeed);

        Element el = ci.def().element();
        Vec3 pos = player.position();
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                pos.x, pos.y + 0.15, pos.z, 0f, 0f, 1.9f, 0.28f, el.rgbColor(), 0);
        ElementalCombatEngine.spawnElementParticles(world, pos.x, pos.y + 0.7, pos.z, el, 10);
    }

    /**
     * Channeled Hold-E tick (called periodically while holding [R] on Anemo Traveler's Palm Vortex):
     * Continuously pulls & groups enemies into the palm vortex orb, deals periodic Anemo (+ absorbed elemental!)
     * cutting damage, and primes elemental absorption for the final release blast!
     */
    public static void handleSkillHoldTick(ServerPlayer player) {
        if (isPlayerIncapacitated(player) || player.isSpectator()) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko) return;
        int maxChg = SkillKitRules.maxSkillCharges(ci.characterId, ci.constellation);
        if (maxChg > 1 ? ci.skillCharges <= 0 : ci.skillCooldownTicks > 0) return;

        if (!"traveler_anemo".equals(ci.characterId)) {
            CharacterKitSpecialExecutor.handleCustomHoldSkillTick(player.level(), player, data, ci, ci.def(), data.computeStats(ci));
            return;
        }

        ServerLevel world = player.level();
        long nowTick = world.getGameTime();
        long lastTick = ANEMO_PALM_LAST_TICK.getOrDefault(player.getUUID(), -100L);
        if (nowTick - lastTick > 14L) {
            ANEMO_PALM_ABSORBED.remove(player.getUUID());
        }
        ANEMO_PALM_LAST_TICK.put(player.getUUID(), nowTick);

        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 vortexCenter = eye.add(look.scale(2.55));

        Element absorbed = ANEMO_PALM_ABSORBED.get(player.getUUID());
        if (absorbed == null) {
            absorbed = detectAnemoAbsorptionAt(world, vortexCenter, 4.2);
            if (absorbed != null) {
                ANEMO_PALM_ABSORBED.put(player.getUUID(), absorbed);
            }
        }
        int orbRgb = absorbed != null ? absorbed.rgbColor() : Element.ANEMO.rgbColor();

        // Broadcast glowing teal-cyan Palm Vortex orb + wind shells right in front of the player's palm!
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ANEMO_PALM_VORTEX,
                vortexCenter.x, vortexCenter.y, vortexCenter.z,
                (float) Math.toRadians(-player.getYRot()), (float) Math.toRadians(player.getXRot()),
                2.05f, 0.34f, orbRgb, 0);
        ElementalCombatEngine.spawnElementParticles(world, vortexCenter.x, vortexCenter.y, vortexCenter.z,
                absorbed != null ? absorbed : Element.ANEMO, 6);
        GenshinSounds.play(world, vortexCenter.x, vortexCenter.y, vortexCenter.z,
                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.38f, 1.35f);

        // Pull & group nearby enemies into the Palm Vortex and deal periodic cutting Anemo (+ absorbed!) DMG
        double pullRad = ci.constellation >= 1 ? 7.2 : 5.6; // C1 Raging Vortex expands pull range!
        AABB pullBox = AABB.ofSize(vortexCenter, pullRad * 2.0, 5.0, pullRad * 2.0);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, pullBox,
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            boolean pullable = !(mob instanceof com.genshincraft.entity.TrainingDummyEntity)
                    && !ElementalCombatEngine.isFreezeImmune(mob);
            Vec3 toCenter = vortexCenter.subtract(mob.position().add(0, mob.getBbHeight() * 0.45, 0));
            double dist = toCenter.length();
            if (pullable && dist > 0.45) {
                Vec3 pull = toCenter.normalize().scale(Math.min(0.46, 0.22 + dist * 0.05));
                mob.setDeltaMovement(
                        mob.getDeltaMovement().x * 0.35 + pull.x,
                        Math.min(0.26, mob.getDeltaMovement().y * 0.40 + Math.max(0.05, pull.y * 0.45)),
                        mob.getDeltaMovement().z * 0.35 + pull.z
                );
                mob.syncVelocity = true;
            }
            if (dist <= 4.4) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                        scaling, def.skillMultiplier() * 0.24, tf, 1.0f, "anemo_mc_palm_cut", false, false, false, false);
                if (absorbed != null) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, absorbed,
                            scaling, def.skillMultiplier() * 0.14, tf, 1.0f, "anemo_mc_palm_cut_abs", false, false, false, false);
                }
            }
        }
    }

    /**
     * Universal Genshin Plunge Attack triggered by airborne Left-Click for ANY character/weapon!
     * Requires at least {@link HoldAttackAndSprintRules#PLUNGE_MIN_HEIGHT_BLOCKS} (2.0 blocks) clearance above ground.
     */
    public static void performPlungeAttack(ServerPlayer player) {
        if (isPlayerIncapacitated(player) || player.isSpectator() || HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        // Disable Plunge Attack while in Genshin flight states (Chasca, Ifa, Wanderer, Sandrone, Vesna)!
        if (data.isInGenshinFlight()) return;
        if (!HoldAttackAndSprintRules.hasPlungeMinHeightClearance(player.level(), player)) return;
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko || data.plungingActive) return;

        data.plungingActive = true;
        data.plungeStartY = player.getY();
        data.plungeTicks = 0;

        Vec3 look = player.getLookAngle();
        launchPlayer(player, look.x * 0.18, -1.25, look.z * 0.18);

        ServerLevel world = player.level();
        Element el = resolvePlungeElement(data, ci);
        GenshinSounds.playCharacterAttack(world, player.position(), ci.characterId, ci.def().weaponType(), true, 3);
        ElementalCombatEngine.spawnElementParticles(world, player.getX(), player.getY() + 0.6, player.getZ(), el, 8);
    }

    private static Element resolvePlungeElement(PlayerGenshinData data, CharacterInstance ci) {
        Element resolved = resolveAttackElement(data, ci, false);
        if (resolved != Element.PHYSICAL) return resolved;
        if ("kazuha".equals(ci.characterId) || "xiao".equals(ci.characterId)
                || "xianyun".equals(ci.characterId) || "gaming".equals(ci.characterId)) {
            return ci.def().element();
        }
        return Element.PHYSICAL;
    }

    /**
     * Pure, unified Genshin Elemental Infusion resolver for Normal, Charged & Plunge attacks:
     * 1) Un-overridable self-infusions (Zibai, Raiden, Xiao, Hu Tao, Itto, Noelle, Cyno, Alhaitham, Ayato, Yoimiya,
     *    Arlecchino, Clorinde, Navia, Chiori, Kaveh, Mavuika, Skirk, Flins, Durin, Varka, Lohen, Danica, Odette,
     *    Pyro Traveler C6, Tartaglia, Nilou, Gaming, Sethos, Chasca, Mualani, Venti Hexerei Hurricane Arrows)
     * 2) Catalyst innate element & Bow charged/infused element
     * 3) Nod-Krai ("True Moon") Enhanced Elemental Charged Attack for ALL 7 Travelers
     * 4) Party-wide melee infusions (Sword/Claymore/Polearm): C6 Bennett Q Pyro > Candace Q Hydro > Chongyun E Cryo
     * 5) Overridable self-infusions (Keqing, Ayaka, Diluc, Chongyun, Lynette C6, Kazuha C6, Dori C6, Razor)
     */
    public static Element resolveAttackElement(PlayerGenshinData data, CharacterInstance ci, boolean charged) {
        if (ci == null) return Element.PHYSICAL;
        CharacterDef def = ci.def();
        String cid = ci.characterId;

        if ("zibai".equals(cid) && data != null && data.zibaiPhaseTicks > 0) return Element.GEO;
        if (def.weaponType() == WeaponType.CATALYST) return def.element();
        if (def.weaponType() == WeaponType.BOW) {
            return (charged || ci.infusionTicks > 0) ? def.element() : Element.PHYSICAL;
        }
        // Un-overridable self-infusions
        if (ci.infusionTicks > 0 && isUnoverridableInfusion(cid)) {
            return def.element();
        }
        // Nod-Krai True Moon Enhanced Elemental Charged Attack across ALL 7 Travelers!
        if (charged && SpecialQuestBuffs.isTraveler(cid)) {
            return def.element();
        }
        // Party-wide melee infusions (Sword / Claymore / Polearm): C6 Bennett > Candace > Chongyun!
        boolean melee = def.weaponType() == WeaponType.SWORD
                || def.weaponType() == WeaponType.CLAYMORE
                || def.weaponType() == WeaponType.POLEARM;
        if (melee && data != null) {
            if (data.bennettFieldTicks > 0 && "bennett".equals(data.bennettFieldOwnerCharId)
                    && data.isInParty("bennett") && data.roster.get("bennett") != null
                    && data.roster.get("bennett").constellation >= 6) {
                return Element.PYRO;
            }
            if (data.candaceInfusionTicks > 0 && data.isInParty("candace")) {
                return Element.HYDRO;
            }
            if (data.chongyunFieldTicks > 0 && data.isInParty("chongyun")) {
                return Element.CRYO;
            }
        }
        if (ci.infusionTicks > 0) {
            return def.element();
        }
        return Element.PHYSICAL;
    }

    private static boolean isUnoverridableInfusion(String cid) {
        return switch (cid) {
            case "raiden", "xiao", "hu_tao", "itto", "arataki_itto", "noelle", "cyno", "alhaitham",
                 "ayato", "yoimiya", "arlecchino", "clorinde", "navia", "chiori", "kaveh", "mavuika",
                 "skirk", "flins", "durin", "varka", "lohen", "danica", "odette", "traveler_pyro",
                 "tartaglia", "nilou", "gaming", "sethos", "chasca", "mualani", "zibai" -> true;
            default -> false;
        };
    }

    /** Number of extra staggered follow-up waves for Multi-Hit Elemental Bursts (beyond the initial cast impact). */
    public static int multiHitBurstExtraWaves(String charId, int constellation, boolean hasSpecialCondition) {
        if (charId == null) return 0;
        return switch (charId) {
            case "keqing" -> 9;                                       // 1 + 8 rapid slashes + 1 final = 10 hits!
            case "ningguang" -> hasSpecialCondition ? 11 : 5;         // 6 gems (12 with Jade Screen)!
            case "chongyun" -> constellation >= 6 ? 3 : 2;            // 3 Spirit Blades (4 at C6)!
            case "albedo" -> hasSpecialCondition ? 7 : 2;             // 1 + 7 Fatal Blossoms with Isotoma!
            case "tighnari" -> 11;                                    // 12 homing Tanglevine arrows!
            case "wanderer" -> 4;                                     // 5 Anemo compression stomps!
            case "wriothesley" -> 5;                                  // 5 icicle impacts + Surging Blade!
            case "clorinde" -> 4;                                     // 5 rapid Electro execution slashes!
            case "chasca" -> 6;                                       // 1 Anemo + 6 elemental Soul-Reaping Shells!
            case "dehya" -> 8;                                        // 8 fiery punches + Incineration Drive kick!
            case "neuvillette" -> 2;                                  // 1 tidal surge + 2 waterfalls!
            case "skirk" -> 5;                                        // 5 void slashes + void collapse!
            case "chevreuse" -> 6;                                    // 1 shell + 6 secondary bomblets!
            case "kujou_sara" -> 4;                                   // 1 Titanbreaker + 4 Stormclusters!
            case "kirara" -> 6;                                       // 1 parcel + 6 Cardamom mines!
            case "sigewinne" -> 5;                                    // 6 sweeping Hydro syringe pulses!
            case "traveler_geo" -> 3;                                 // 4 seismic Geo quake waves!
            case "diluc" -> 3;                                        // Phoenix multi-wave + explosion!
            case "chiori" -> 1;                                       // Twin Geo blade slashes!
            case "anastasya" -> 5;                                    // 6 imperial Cryo barrage strikes!
            case "lan_yan" -> 2;                                      // 3 Feathermoon ring hits!
            case "sandrone" -> 4;                                     // 1 lock + 4 Cryo orbital blasts!
            case "flins" -> 3;                                        // 1 spear + 3 Lunar-Charged waves!
            case "durin" -> 3;                                        // 4 cascading Dragonspine flame waves!
            case "varesa" -> 2;                                       // 3 seismic Electro shockwaves!
            case "xinyan" -> 5;                                       // 1 concert blast + 5 Pyro flame pulses!
            case "lyney" -> 3;                                        // 3 fiery passes + firework finale!
            case "nefer" -> 2;                                        // 3 expanding emerald nova rings!
            case "mualani" -> 2;                                      // Shark missile + 2 surging waves!
            default -> 0;
        };
    }

    private static int multiHitBurstIntervalTicks(String charId) {
        return switch (charId) {
            case "keqing", "tighnari", "ningguang", "albedo", "chevreuse" -> 3;
            case "dehya", "sigewinne", "xinyan" -> 7;
            case "neuvillette", "yae_miko", "diluc" -> 6;
            default -> 4;
        };
    }

    private static void spawnMultiHitBurst(PlayerGenshinData data, String ownerCharId, Element el,
                                           Vec3 center, boolean follows, int waves, int intervalTicks,
                                           double scaling, double waveMultiplier) {
        if (waves <= 0) return;
        int dur = waves * Math.max(1, intervalTicks) + 1;
        replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                "multihit_" + ownerCharId, ownerCharId, el, center.x, center.y, center.z,
                follows, dur, Math.max(1, intervalTicks), scaling, waveMultiplier));
    }

    // ==================== WANDERER E CREATIVE FLIGHT ENGINE ====================

    private static void startWandererFlight(ServerPlayer player, PlayerGenshinData data, CharacterInstance ci) {
        boolean hasHydro = data.getPartyElements().contains(Element.HYDRO);
        data.wandererFlyingActive = true;
        data.wandererFlightMaxPoints = hasHydro ? 120f : 100f;
        data.wandererFlightPoints = data.wandererFlightMaxPoints;
        data.wandererFlightBoost = false;
        data.wandererFlightAscend = false;
        ci.infusionTicks = Math.max(ci.infusionTicks, 240);

        launchPlayer(player, player.getLookAngle().x * 0.15, 0.52, player.getLookAngle().z * 0.15);
        if (!player.isSpectator()) {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.getAbilities().setFlyingSpeed(WorldSenseRules.WANDERER_NORMAL_FLY_SPEED);
            player.onUpdateAbilities();
        }
        player.sendOverlayMessage(Component.literal("✦ Windfavored Flight! [Shift]: 2× Speed (2× drain) · [Space]: Ascend (4× drain) · [R]: Land")
                .withStyle(s -> s.withColor(0x66EEFF)));
    }

    public static void handleWandererFlightInput(ServerPlayer player, boolean boost, boolean ascend) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (!data.wandererFlyingActive) return;
        data.wandererFlightBoost = boost;
        data.wandererFlightAscend = ascend;
        if (!player.isCreative() && !player.isSpectator()) {
            float targetSpeed = WorldSenseRules.computeWandererFlySpeed(boost);
            if (Math.abs(player.getAbilities().getFlyingSpeed() - targetSpeed) > 0.002f) {
                player.getAbilities().setFlyingSpeed(targetSpeed);
                player.onUpdateAbilities();
            }
        }
    }

    public static void tickWandererFlight(ServerPlayer player, PlayerGenshinData data) {
        if (!data.wandererFlyingActive) return;
        CharacterInstance active = data.getActiveCharacter();
        if (active == null || active.ko || !"wanderer".equals(active.characterId) || !player.isAlive()) {
            endWandererFlight(player, data, true);
            return;
        }
        if (!player.isCreative() && !player.isSpectator()) {
            boolean needUpdate = false;
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                needUpdate = true;
            }
            if (!player.getAbilities().flying) {
                player.getAbilities().flying = true;
                needUpdate = true;
            }
            float desiredSpeed = WorldSenseRules.computeWandererFlySpeed(data.wandererFlightBoost);
            if (Math.abs(player.getAbilities().getFlyingSpeed() - desiredSpeed) > 0.002f) {
                player.getAbilities().setFlyingSpeed(desiredSpeed);
                needUpdate = true;
            }
            if (needUpdate) player.onUpdateAbilities();
        }

        boolean ascending = data.wandererFlightAscend || player.getDeltaMovement().y > 0.08;
        float drain = WorldSenseRules.computeWandererFlightDrain(data.wandererFlightBoost, ascending);
        data.wandererFlightPoints = Math.max(0f, data.wandererFlightPoints - drain);
        active.infusionTicks = Math.max(active.infusionTicks, 25);
        player.fallDistance = 0f;

        if (player.level().getGameTime() % 4 == 0) {
            ElementalCombatEngine.spawnElementParticles(player.level(), player.getX(), player.getY() + 0.25, player.getZ(), Element.ANEMO, 4);
        }

        if (data.wandererFlightPoints <= 0f) {
            endWandererFlight(player, data, true);
            PartyManager.syncToClient(player);
        }
    }

    public static void endWandererFlight(ServerPlayer player, PlayerGenshinData data, boolean grantSafeFall) {
        if (data != null) {
            data.wandererFlyingActive = false;
            data.wandererFlightPoints = 0f;
            data.wandererFlightBoost = false;
            data.wandererFlightAscend = false;
        }
        if (player != null && !player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(WorldSenseRules.WANDERER_NORMAL_FLY_SPEED);
            player.onUpdateAbilities();
            if (grantSafeFall) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 50, 0, false, false));
            }
        }
    }

    /**
     * Authentic gcsim Zibai Spirit Steed's Stride (special [R] skill during 15s Lunar Phase Shift):
     * Consumes 70 Radiance (or all Radiance at C6 for elevation bonus!), surges forward with a spectral White Horse wave,
     * deals 2-hit DEF-scaled Geo + Direct Lunar-Crystallize damage, resets Lunar-Crystallize Radiance ICD,
     * and resonates nearby 3 Moondrift Statues!
     */
    public static void castZibaiSpiritSteedStride(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                  CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        // Manual Horse E unleash at >= 70/100 Radiance!
        if (data.zibaiRadiance < 70f) {
            player.sendOverlayMessage(Component.literal("Need 70 Phase Shift Radiance for Horse E ("
                    + (int) data.zibaiRadiance + "/100)!").withStyle(s -> s.withColor(0xFFCC66)));
            return;
        }
        double c6Elev = 0.0;
        if (ci.constellation >= 6) {
            c6Elev = Math.max(0.0, (data.zibaiRadiance - 70.0) * 0.016);
            data.zibaiRadiance = 0f;
        } else {
            data.zibaiRadiance = Math.max(0f, data.zibaiRadiance - 70f);
        }
        data.zibaiRadianceLcrIcdTicks = 0; // Exact gcsim: Spirit Steed resets Lunar-Crystallize Radiance 4s ICD!
        data.zibaiStridesUsed++;
        int maxStrides = ci.constellation >= 1 ? 5 : 4;

        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        if (horiz.lengthSqr() > 1e-4) horiz = horiz.normalize();
        // Spirit Steed's Stride unleashes the spectral white horse forward WITHOUT dashing/launching Zibai herself!

        float yaw = (float) Math.toRadians(-player.getYRot());
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ZIBAI_HORSE_CHARGE,
                pos.x + horiz.x * 2.2, pos.y + 0.5, pos.z + horiz.z * 2.2, yaw, 0f, 5.2f, 0.65f, 0xFFE899, 1);
        AbilityVfxEngine.playShockwave(world, pos.x + horiz.x * 2.5, pos.y + 0.1, pos.z + horiz.z * 2.5, Element.GEO, 5.8f, 0.48f);
        ElementalOreBreaker.breakOresAlongPath(world, player, pos.add(0, 0.5, 0), horiz, 7.0, 2.2, 2.0f);

        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        double scaling = def.extractScalingValue(stats, ci.level);
        double a1Bonus = 0.0;
        if (ci.hasA1Passive() && data.zibaiSelenicDescentTicks > 0) {
            double defRatio = (ci.constellation >= 2 && data.hasAscendantGleam()) ? 0.55 : 0.18;
            a1Bonus = stats.totalDef() * defRatio;
        }
        double c1Bonus = data.zibaiC1FirstStrideBonus ? 2.20 : 0.0;
        data.zibaiC1FirstStrideBonus = false;

        Vec3 hitCenter = pos.add(horiz.scale(2.5));
        List<LivingEntity> hits = world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(hitCenter, 8.5, 4.5, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e));
        for (LivingEntity mob : hits) {
            // Hit 1: DEF-scaled Geo Blunt strike (applies 2U Geo -> triggers Lunar-Crystallize!)
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                    scaling, def.skillMultiplier() * 1.20 * (1.0 + c6Elev), tf, 2.0f,
                    "zibai_stride_1", true, false, false, true);
            // Hit 2: Direct Lunar-Crystallize CRIT DEF-ignoring strike!
            double hit2Base = (stats.totalDef() * 0.36 * tf + a1Bonus) * (1.0 + c6Elev);
            ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob,
                    Element.GEO, hit2Base, c1Bonus, 0xFFFFEA88);
        }
        if (!hits.isEmpty() && ci.constellation >= 4) {
            data.zibaiC4ScattermoonReady = true;
        }
        // Resonate active 3 Moondrift Statues if present!
        if (data.moondriftTicks > 0 && !hits.isEmpty()) {
            ElementalCombatEngine.triggerMoondriftHarmony(world, player, data, ci, stats, hits.get(0));
        }

        if (data.zibaiStridesUsed >= maxStrides) {
            data.zibaiPhaseTicks = 0;
            data.zibaiRadiance = 0f;
            ci.infusionTicks = 0;
        }
        GenshinSounds.play(world, pos.x, pos.y + 0.9, pos.z, GenshinSounds.COMBAT_DASH, SoundSource.PLAYERS, 0.88f, 0.92f);
        finishSkillCast(world, player, Element.GEO, "★ SPIRIT STEED'S STRIDE (" + data.zibaiStridesUsed + "/" + maxStrides + ")! ★", 2);
    }

    /**
     * Authentic gcsim Columbina Kuuvahki / Gravity Interference burst triggered at 60 Gravity (or C1 on Skill)!
     * Fires Electro (Lunar-Charged), 5-hit Dendro (Lunar-Bloom), or Geo (Lunar-Crystallize) HP-scaled Lunar DMG,
     * grants A1 +5% CRIT Rate stack (up to 3 stacks = +15% CRIT Rate), and C1 Energy/Rainsea Hydro Shield!
     */
    public static void triggerColumbinaGravityInterference(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                           CharacterInstance columbina, ComputedStats stats, boolean clearGravity) {
        int dom = data.columbinaDominantLunar;
        if (data.columbinaGravLc > 0 || data.columbinaGravLb > 0 || data.columbinaGravLcr > 0) {
            if (data.columbinaGravLc >= data.columbinaGravLb && data.columbinaGravLc >= data.columbinaGravLcr) dom = 1;
            else if (data.columbinaGravLcr >= data.columbinaGravLb) dom = 2;
            else dom = 0;
        }
        if (clearGravity) {
            data.columbinaGravity = 0f;
            data.columbinaGravLc = 0f;
            data.columbinaGravLb = 0f;
            data.columbinaGravLcr = 0f;
        }
        // Columbina A1: +5% CRIT Rate stacking up to 3x for 10s!
        if (columbina.hasA1Passive()) {
            data.columbinaA1Stacks = Math.min(3, data.columbinaA1Stacks + 1);
            data.columbinaA1Ticks = 200;
        }
        // Columbina C1 perks on Gravity Interference!
        if (columbina.constellation >= 1) {
            if (dom == 1) {
                data.getActiveCharacter().addEnergy(6.0f, 1.0);
            } else if (dom == 2) {
                GenshinAttachments.getAura(player).grantShield(Element.HYDRO, (float) (4.5 + stats.maxHp() * 0.24), 160, "columbina");
                AbilityVfxEngine.playShieldDome(world, player, Element.HYDRO, 2.3f);
            }
        }

        Element el = dom == 1 ? Element.ELECTRO : (dom == 2 ? Element.GEO : Element.DENDRO);
        int argb = dom == 1 ? 0xFFD2A6FF : (dom == 2 ? 0xFFFFE688 : 0xFF8CFFCE);
        String label = dom == 1 ? "☽ KUUVAHKI: LUNAR-CHARGED!" : (dom == 2 ? "☽ KUUVAHKI: LUNAR-CRYSTALLIZE!" : "☽ KUUVAHKI: LUNAR-BLOOM!");

        Vec3 pos = player.position();
        double tf = CharacterDef.talentLevelFactor(columbina.effectiveSkillTalent());
        double baseVal = (stats.maxHp() * 0.34 + 1.8) * tf;

        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, el, 6.8f, 0.50f);
        GenshinSounds.playCharacterSkill(world, pos, "columbina", el, true);
        List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(7.5, 4.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e));
        for (LivingEntity mob : mobs) {
            if (dom == 0) {
                // 3-hit Dendro barrage (scaled cleanly for MC)
                for (int h = 0; h < 3; h++) {
                    ElementalCombatEngine.dealLunarDamage(world, player, data, columbina, stats, mob,
                            Element.DENDRO, baseVal * 0.42, 0.0, argb);
                }
            } else {
                ElementalCombatEngine.dealLunarDamage(world, player, data, columbina, stats, mob,
                        el, baseVal, 0.0, argb);
            }
        }
        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, label, argb, true, true);
        PartyManager.syncToClient(player);
    }

    /**
     * Per-tick server update for Universal Plunge landing, Lunar-Charged Thundercloud strikes,
     * and Columbina's 0..60 Gravity accumulation!
     */
    public static void tickPlungeAndNodKrai(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        ServerLevel world = player.level();
        com.genshincraft.gcsim.GcsimCombatBridge.tickServer(player, data);

        // 1. Universal Plunge Attack touchdown shockwave!
        if (data.plungingActive) {
            data.plungeTicks++;
            player.fallDistance = 0f; // Plunge attacks safely cancel fall damage!
            CharacterInstance ci = data.getActiveCharacter();
            Element el = resolvePlungeElement(data, ci);
            if (data.plungeTicks % 2 == 0) {
                ElementalCombatEngine.spawnElementParticles(world, player.getX(), player.getY() + 0.5, player.getZ(), el, 3);
            }
            if (player.onGround() || player.isInWater() || data.plungeTicks >= 55) {
                data.plungingActive = false;
                player.fallDistance = 0f;
                if (!ci.ko) {
                    CharacterDef def = ci.def();
                    ComputedStats stats = data.computeStats(ci);
                    double dropH = Math.max(0.0, data.plungeStartY - player.getY());
                    boolean highPlunge = dropH >= 3.2;
                    double rad = highPlunge ? 5.8 : 4.4;
                    double mv = (highPlunge ? 1.85 : 1.40) * def.normalMultiplier();
                    double scaling = def.extractScalingValue(stats, ci.level);
                    double tf = CharacterDef.talentLevelFactor(ci.normalTalent + CharacterSpecialPassives.bonusPartyNormalTalent(data));
                    Vec3 pos = player.position();

                    String popup = highPlunge ? "HIGH PLUNGE!" : "LOW PLUNGE!";
                    if ("kazuha".equals(ci.characterId) && ci.infusionTicks > 0) {
                        ci.infusionTicks = 0;
                        rad = 6.8;
                        mv = def.skillMultiplier() * 1.40;
                        AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 6.8f, 0.55f);
                        popup = "MIDARE RANZAN!";
                    } else if ("gaming".equals(ci.characterId) && ci.infusionTicks > 0) {
                        ci.infusionTicks = 0;
                        rad = 6.2;
                        mv = def.skillMultiplier() * 1.40;
                        popup = "CHARMED CLOUDSTRIDER!";
                    } else if ("varesa".equals(ci.characterId) && data.varesaEnhancedPlungeTicks > 0) {
                        data.varesaEnhancedPlungeTicks = 0;
                        rad = 6.8;
                        mv = def.skillMultiplier() * 1.65;
                        el = Element.ELECTRO;
                        AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 6.8f, false);
                        popup = "⚡ VOLCANIC ENHANCED PLUNGE!";
                    } else if ("xianyun".equals(ci.characterId) && ci.skillRecastStep > 0 && ci.skillRecastWindowTicks > 0) {
                        ci.skillRecastStep = 0;
                        ci.skillRecastWindowTicks = 0;
                        consumeSkillChargeOrStartCd(data, ci, def.skillCooldownTicks());
                        rad = 6.8;
                        mv = def.skillMultiplier() * 1.45;
                        AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 6.5f, 0.55f);
                        popup = "DRIFTCLOUD WAVE!";
                    }

                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.1, pos.z, el, (float) rad, 0.45f);
                    GenshinSounds.playHitImpact(world, pos, def.weaponType(), true);
                    if (el == Element.GEO) {
                        ElementalOreBreaker.breakOresInSphere(world, player, pos.add(0, 0.4, 0), rad * 0.65, highPlunge ? 2.0f : 1.0f);
                    }
                    List<LivingEntity> plungeHits = world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(rad, 3.2, rad), e -> ElementalCombatEngine.canAffectEntity(player, e));
                    for (LivingEntity mob : plungeHits) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                                scaling, mv, tf, el == Element.PHYSICAL ? 0f : (highPlunge ? 2.0f : 1.0f),
                                ci.characterId + "_plunge", true, false, false, true);
                    }
                    CharacterKitSpecialExecutor.onXiaoPlungeImpact(world, player, data, ci, plungeHits);
                    if ("razor".equals(ci.characterId) && data.razorWolfBurstTicks > 0 && !plungeHits.isEmpty()) {
                        CharacterKitSpecialExecutor.triggerRazorWolfOnHits(world, player, ci, stats, plungeHits);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.0, pos.z, popup, el.argbColor(), highPlunge, true);
                    PartyManager.syncToClient(player);
                }
            } else {
                Vec3 cur = player.getDeltaMovement();
                if (cur.y > -1.05) {
                    launchPlayer(player, cur.x, -1.25, cur.z);
                }
            }
        }

        // 1B. Character-specific per-tick mechanics (Fischl Q bird, Eula Lightfall Sword, Xiangling Pyronado, Qiqi E tick spin, Pyro MC ring, Mona sprint!)
        CharacterKitSpecialExecutor.tickPlayerSpecialEffects(world, player, data);

        // 2. Lunar-Charged Hovering Thundercloud periodic lightning strikes (every 2.0s = 40 ticks per gcsim!)
        if (data.thundercloudTicks > 0 && data.thundercloudStrikeCdTicks <= 0 && data.hasLunarChargedEnabler()) {
            Vec3 cPos = new Vec3(data.thundercloudX, data.thundercloudY - 2.4, data.thundercloudZ);
            List<LivingEntity> near = world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(cPos, 16.0, 8.0, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
            if (!near.isEmpty()) {
                data.thundercloudStrikeCdTicks = 40; // 2.0s strike interval!
                CharacterInstance actor = data.isInParty("ineffa") && data.roster.get("ineffa") != null
                        ? data.roster.get("ineffa")
                        : (data.isInParty("columbina") && data.roster.get("columbina") != null
                            ? data.roster.get("columbina") : data.getActiveCharacter());
                ComputedStats st = data.computeStats(actor);
                double baseVal = com.genshincraft.element.ReactionCalculator.levelMultiplier(actor.level) * 1.75;
                LivingEntity target = near.get(0);
                ElementalCombatEngine.fireLunarThundercloudBolt(world, player, data, actor, st, target, baseVal);
                // Authentic gcsim Columbina A4: inside Lunar Domain, 33% chance for a bonus Thundercloud strike!
                if (data.columbinaDomainTicks > 0 && data.isInParty("columbina") && world.getRandom().nextFloat() < 0.33f) {
                    ElementalCombatEngine.fireLunarThundercloudBolt(world, player, data, actor, st,
                            near.get(near.size() > 1 ? 1 : 0), baseVal);
                }
            }
        }

        // 3. Columbina Gravity (0..60) accumulation during 2.0s post-Lunar-reaction window -> Kuuvahki Interference!
        if (data.columbinaRippleTicks > 0 && data.columbinaGravityWindowTicks > 0 && data.isInParty("columbina")) {
            CharacterInstance col = data.roster.get("columbina");
            if (col != null) {
                float rate = 0.5f * (col.constellation >= 2 ? 1.34f : 1.0f); // 10 Gravity/s (13.4/s at C2) per gcsim!
                data.columbinaGravity = Math.min(60f, data.columbinaGravity + rate);
                if (data.columbinaDominantLunar == 1) data.columbinaGravLc += rate;
                else if (data.columbinaDominantLunar == 2) data.columbinaGravLcr += rate;
                else data.columbinaGravLb += rate;

                if (data.columbinaGravity >= 60f) {
                    triggerColumbinaGravityInterference(world, player, data, col, data.computeStats(col), true);
                }
            }
        }

        // 4. Anemo Traveler Gust Surge Moving Tornado (stays cleanly once it meets any obstacle!)
        tickAnemoTornado(world, player, data);

        // 5. Amber Fiery Rain static red arrow-rain zone (3.0s = 60 ticks!)
        tickAmberFieryRain(world, player, data);

        // 6. Kaeya Glacial Waltz orbiting Cryo icicles (3 icicles; 4 at C6 — each deals Cryo DMG on touch!)
        tickKaeyaGlacialWaltz(world, player, data);

        // 7. Wanderer E Creative Flight Kuugoryoku bar & speed/drain tick!
        tickWandererFlight(player, data);
    }

    /**
     * Shared obstacle detector for Anemo Traveler's Gust Surge Tornado (used on both Server and Client!).
     * Returns true if ANY solid block (>= 0.30 blocks above tornado base — including 1-block walls, fences,
     * ledges, tree trunks, or overheads) blocks the tornado's leading edge so it stops and stays in place!
     */
    public static boolean isAnemoTornadoObstacle(Level level, double cx, double cy, double cz, double dirX, double dirZ) {
        if (level == null) return false;
        double dLen = Math.hypot(dirX, dirZ);
        double ux = dLen > 1e-4 ? dirX / dLen : 0.0;
        double uz = dLen > 1e-4 ? dirZ / dLen : 0.0;
        double px = -uz;
        double pz = ux;

        double[][] horizSamples = {
                {cx, cz},
                {cx + ux * 0.48, cz + uz * 0.48},
                {cx + ux * 0.34 + px * 0.34, cz + uz * 0.34 + pz * 0.34},
                {cx + ux * 0.34 - px * 0.34, cz + uz * 0.34 - pz * 0.34}
        };
        double[] vertSamples = {0.20, 1.05, 1.90};
        for (double[] h : horizSamples) {
            for (double dy : vertSamples) {
                BlockPos bp = BlockPos.containing(h[0], cy + dy, h[1]);
                VoxelShape shape = level.getBlockState(bp).getCollisionShape(level, bp);
                if (!shape.isEmpty() && (bp.getY() + shape.max(Direction.Axis.Y)) > cy + 0.30) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void tickAnemoTornado(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        if (data.anemoTornadoTicks <= 0) return;
        if (!data.isInParty("traveler_anemo")) {
            data.anemoTornadoTicks = 0;
            data.anemoTornadoElement = Element.ANEMO;
            PartyManager.syncToClient(player);
            return;
        }
        CharacterInstance anemoMc = data.roster.get("traveler_anemo");
        if (anemoMc == null) {
            data.anemoTornadoTicks = 0;
            return;
        }

        data.anemoTornadoTicks--;
        double nx = data.anemoTornadoX + data.anemoTornadoDirX * PlayerGenshinData.ANEMO_TORNADO_SPEED;
        double nz = data.anemoTornadoZ + data.anemoTornadoDirZ * PlayerGenshinData.ANEMO_TORNADO_SPEED;
        double ny = data.anemoTornadoY;

        // Exact Genshin Gust Surge obstacle rule: once the tornado meets ANY obstacle (block, ledge, wall, tree,
        // overhang, or immovable boss/Training Dummy), it STOPS moving and stays right there spinning!
        if (Math.abs(data.anemoTornadoDirX) > 1e-4 || Math.abs(data.anemoTornadoDirZ) > 1e-4) {
            boolean blockHit = isAnemoTornadoObstacle(world, nx, ny, nz, data.anemoTornadoDirX, data.anemoTornadoDirZ);
            boolean heavyEntityHit = false;
            if (!blockHit) {
                AABB aheadBox = AABB.ofSize(new Vec3(nx + data.anemoTornadoDirX * 0.55, ny + 1.0, nz + data.anemoTornadoDirZ * 0.55),
                        1.1, 2.0, 1.1);
                heavyEntityHit = !world.getEntitiesOfClass(LivingEntity.class, aheadBox, e ->
                        e.isAlive() && e != player
                                && (e instanceof com.genshincraft.entity.TrainingDummyEntity
                                || ElementalCombatEngine.isFreezeImmune(e))).isEmpty();
            }
            if (blockHit || heavyEntityHit) {
                data.anemoTornadoDirX = 0.0;
                data.anemoTornadoDirZ = 0.0;
                PartyManager.syncToClient(player);
            } else {
                data.anemoTornadoX = nx;
                data.anemoTornadoZ = nz;
                BlockPos belowPos = BlockPos.containing(nx, ny - 0.55, nz);
                if (world.getBlockState(belowPos).getCollisionShape(world, belowPos).isEmpty()) {
                    BlockPos below2 = belowPos.below();
                    if (!world.getBlockState(below2).getCollisionShape(world, below2).isEmpty()) {
                        data.anemoTornadoY = below2.getY() + 1.0;
                    }
                }
            }
        }

        // Check Elemental Absorption (Cryo > Pyro > Hydro > Electro) once per tornado!
        if (data.anemoTornadoElement == Element.ANEMO) {
            tryAbsorbAnemoTornadoElement(world, player, data);
        }

        Vec3 tCenter = new Vec3(data.anemoTornadoX, data.anemoTornadoY + 1.25, data.anemoTornadoZ);
        // Continuous vortex sweep/pull on non-boss enemies (protects tamed dogs, Training Dummy & bosses!)
        AABB pullBox = AABB.ofSize(tCenter, 8.8, 6.2, 8.8);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, pullBox,
                e -> ElementalCombatEngine.canAffectEntity(player, e)
                        && !(e instanceof com.genshincraft.entity.TrainingDummyEntity)
                        && !ElementalCombatEngine.isFreezeImmune(e))) {
            Vec3 toCenter = tCenter.subtract(mob.position());
            double dist = toCenter.length();
            if (dist > 0.35) {
                Vec3 pull = toCenter.normalize().scale(Math.min(0.32, 0.14 + dist * 0.04));
                mob.setDeltaMovement(
                        mob.getDeltaMovement().x * 0.55 + pull.x + data.anemoTornadoDirX * PlayerGenshinData.ANEMO_TORNADO_SPEED * 0.65,
                        Math.min(0.28, mob.getDeltaMovement().y * 0.50 + Math.max(0.06, pull.y * 0.45)),
                        mob.getDeltaMovement().z * 0.55 + pull.z + data.anemoTornadoDirZ * PlayerGenshinData.ANEMO_TORNADO_SPEED * 0.65
                );
                mob.syncVelocity = true;
            }
        }

        // Periodic Gust Surge Damage + Infused Element Damage every 10 ticks (0.5s)
        if (data.anemoTornadoHitCd > 0) data.anemoTornadoHitCd--;
        if (data.anemoTornadoHitCd <= 0) {
            data.anemoTornadoHitCd = 10;
            tickAnemoTornadoDamage(world, player, data, anemoMc, data.computeStats(anemoMc));
        }

        // Swirling wind, dust & elemental particles around the funnel!
        if (data.anemoTornadoTicks % 2 == 0) {
            Element activeEl = data.anemoTornadoElement != null ? data.anemoTornadoElement : Element.ANEMO;
            ElementalCombatEngine.spawnElementParticles(world, data.anemoTornadoX, data.anemoTornadoY + 1.8, data.anemoTornadoZ, activeEl, 6);
            world.sendParticles(ParticleTypes.CLOUD, data.anemoTornadoX, data.anemoTornadoY + 0.35, data.anemoTornadoZ, 2, 1.0, 0.18, 1.0, 0.03);
        }

        // Periodic client position sync (every 8 ticks or on completion)
        if (data.anemoTornadoTicks == 0 || data.anemoTornadoTicks % 8 == 0) {
            if (data.anemoTornadoTicks == 0) {
                data.anemoTornadoElement = Element.ANEMO;
            }
            PartyManager.syncToClient(player);
        }
    }

    private static Element detectAnemoAbsorptionAt(ServerLevel world, Vec3 center, double radius) {
        boolean hasCryo = false, hasPyro = false, hasHydro = false, hasElectro = false;
        AABB scan = AABB.ofSize(center, radius * 2.0, 5.0, radius * 2.0);
        for (LivingEntity ent : world.getEntitiesOfClass(LivingEntity.class, scan, LivingEntity::isAlive)) {
            AuraState aura = GenshinAttachments.getAuraIfPresent(ent);
            if (aura != null) {
                if (aura.hasAura(Element.CRYO) || aura.isFrozen()) hasCryo = true;
                if (aura.hasAura(Element.PYRO)) hasPyro = true;
                if (aura.hasAura(Element.HYDRO)) hasHydro = true;
                if (aura.hasAura(Element.ELECTRO)) hasElectro = true;
            }
            if (ent.isOnFire()) hasPyro = true;
        }
        BlockPos base = BlockPos.containing(center.x, center.y, center.z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockState st = world.getBlockState(base.offset(dx, dy, dz));
                    if (st.is(Blocks.ICE) || st.is(Blocks.PACKED_ICE) || st.is(Blocks.BLUE_ICE)
                            || st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.POWDER_SNOW)) {
                        hasCryo = true;
                    } else if (st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE) || st.is(Blocks.CAMPFIRE)
                            || st.is(Blocks.SOUL_CAMPFIRE) || st.is(Blocks.LAVA) || st.is(Blocks.MAGMA_BLOCK)) {
                        hasPyro = true;
                    } else if (st.is(Blocks.WATER) || st.is(Blocks.BUBBLE_COLUMN)) {
                        hasHydro = true;
                    } else if (st.getBlock() instanceof net.minecraft.world.level.block.LightningRodBlock
                            || st.is(Blocks.REDSTONE_BLOCK) || st.is(Blocks.REDSTONE_TORCH)) {
                        hasElectro = true;
                    }
                }
            }
        }
        return PlayerGenshinData.resolveTornadoAbsorptionPriority(hasCryo, hasPyro, hasHydro, hasElectro);
    }

    /** Ticks Amber's Fiery Rain static red arrow-rain zone (20 rapid Pyro arrow waves across 3.0s = 60 ticks!). */
    private static void tickAmberFieryRain(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        if (data.amberRainTicks <= 0) return;
        if (!data.isInParty("amber")) {
            data.amberRainTicks = 0;
            PartyManager.syncToClient(player);
            return;
        }
        CharacterInstance amber = data.roster.get("amber");
        if (amber == null) {
            data.amberRainTicks = 0;
            return;
        }

        data.amberRainTicks--;
        double rad = data.amberRainRadius;
        Vec3 center = new Vec3(data.amberRainX, data.amberRainY, data.amberRainZ);

        // Dense blazing fire & spark impact particles across the static red circle every tick
        for (int p = 0; p < 5; p++) {
            double ang = world.getRandom().nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(world.getRandom().nextDouble()) * rad;
            double ax = center.x + Math.cos(ang) * dist;
            double az = center.z + Math.sin(ang) * dist;
            world.sendParticles(ParticleTypes.FLAME, ax, center.y + 0.35 + world.getRandom().nextDouble() * 3.2, az,
                    1, 0.04, 0.35, 0.04, 0.01);
            if (p == 0) {
                world.sendParticles(ParticleTypes.LAVA, ax, center.y + 0.25, az, 1, 0.1, 0.05, 0.1, 0.02);
            }
        }

        if (data.amberRainWaveCd > 0) data.amberRainWaveCd--;
        if (data.amberRainWaveCd <= 0) {
            data.amberRainWaveCd = PlayerGenshinData.AMBER_RAIN_WAVE_INTERVAL;
            ComputedStats stats = data.computeStats(amber);
            double scaling = amber.def().extractScalingValue(stats, amber.level);
            double tf = CharacterDef.talentLevelFactor(amber.effectiveBurstTalent());
            // 20 rapid fiery arrow strikes over 3.0s, calibrated directly to Amber's kit burstMultiplier!
            double arrowMv = amber.def().burstMultiplier() * 0.14;

            triggerCoresForPyroElectroAction(world, player, amber, stats, Element.PYRO, center, rad, 0.0);
            GenshinSounds.play(world, center.x, center.y + 1.5, center.z,
                    SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 0.45f, 1.10f + world.getRandom().nextFloat() * 0.28f);

            AABB rainBox = AABB.ofSize(center.add(0, 1.8, 0), rad * 2.0, 5.5, rad * 2.0);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, rainBox,
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                double dx = mob.getX() - center.x;
                double dz = mob.getZ() - center.z;
                if (dx * dx + dz * dz > (rad + 0.65) * (rad + 0.65)) continue;
                ElementalCombatEngine.dealElementalHit(world, player, mob, amber, stats, Element.PYRO,
                        scaling, arrowMv, tf, 1.0f, "amber_fiery_rain", false, false, true, false);
            }
        }

        if (data.amberRainTicks == 0) {
            PartyManager.syncToClient(player);
        }
    }

    /** Ticks Kaeya's Glacial Waltz spinning Cryo icicles (3 icicles, or 4 at C6), dealing Cryo DMG on touch! */
    private static void tickKaeyaGlacialWaltz(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        if (data.kaeyaBurstTicks <= 0) return;
        if (!data.isInParty("kaeya")) {
            data.kaeyaBurstTicks = 0;
            data.kaeyaBurstAgeTicks = 0;
            KAEYA_ICICLE_HIT_TICKS.remove(player.getUUID());
            PartyManager.syncToClient(player);
            return;
        }
        CharacterInstance kaeya = data.roster.get("kaeya");
        if (kaeya == null) {
            data.kaeyaBurstTicks = 0;
            return;
        }

        data.kaeyaBurstTicks--;
        data.kaeyaBurstAgeTicks++;
        int count = Math.max(3, Math.min(4, data.kaeyaIcicleCount));
        ComputedStats stats = data.computeStats(kaeya);
        double scaling = kaeya.def().extractScalingValue(stats, kaeya.level);
        double tf = CharacterDef.talentLevelFactor(kaeya.effectiveBurstTalent());
        double icicleMv = kaeya.def().burstMultiplier() * 0.46;

        long nowTick = world.getGameTime();
        Map<Long, Long> hitMap = KAEYA_ICICLE_HIT_TICKS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        if (data.kaeyaBurstAgeTicks % 40 == 0) {
            hitMap.entrySet().removeIf(e -> nowTick - e.getValue() > 20L);
        }

        Vec3 pPos = player.position();
        for (int i = 0; i < count; i++) {
            Vec3 off = PlayerGenshinData.kaeyaIcicleOffset(data.kaeyaBurstAgeTicks, i, count);
            Vec3 iciclePos = pPos.add(off);
            if (data.kaeyaBurstAgeTicks % 3 == 0) {
                world.sendParticles(ParticleTypes.SNOWFLAKE, iciclePos.x, iciclePos.y, iciclePos.z,
                        1, 0.12, 0.10, 0.12, 0.01);
            }
            AABB touchBox = AABB.ofSize(iciclePos, 1.55, 2.0, 1.55);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, touchBox,
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                long pairKey = (((long) mob.getId()) << 3) | (i & 7L);
                long lastHit = hitMap.getOrDefault(pairKey, -100L);
                if (nowTick - lastHit < 8L) continue;
                hitMap.put(pairKey, nowTick);
                ElementalCombatEngine.dealElementalHit(world, player, mob, kaeya, stats, Element.CRYO,
                        scaling, icicleMv, tf, 1.0f, "kaeya_glacial_waltz", false, false, true, false);
                world.sendParticles(ParticleTypes.SNOWFLAKE, mob.getX(), mob.getY() + mob.getBbHeight() * 0.55, mob.getZ(),
                        5, 0.25, 0.25, 0.25, 0.03);
            }
        }

        if (data.kaeyaBurstTicks == 0) {
            data.kaeyaBurstAgeTicks = 0;
            KAEYA_ICICLE_HIT_TICKS.remove(player.getUUID());
            PartyManager.syncToClient(player);
        }
    }

    private static void tryAbsorbAnemoTornadoElement(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        if (data.anemoTornadoElement != Element.ANEMO) return;
        boolean hasCryo = false, hasPyro = false, hasHydro = false, hasElectro = false;

        Vec3 center = new Vec3(data.anemoTornadoX, data.anemoTornadoY + 1.4, data.anemoTornadoZ);
        AABB scan = AABB.ofSize(center, 9.6, 6.0, 9.6);
        for (LivingEntity ent : world.getEntitiesOfClass(LivingEntity.class, scan, LivingEntity::isAlive)) {
            AuraState aura = GenshinAttachments.getAuraIfPresent(ent);
            if (aura == null) continue;
            if (aura.hasAura(Element.CRYO) || aura.isFrozen()) hasCryo = true;
            if (aura.hasAura(Element.PYRO)) hasPyro = true;
            if (aura.hasAura(Element.HYDRO)) hasHydro = true;
            if (aura.hasAura(Element.ELECTRO)) hasElectro = true;
            if (ent.isOnFire()) hasPyro = true;
        }
        // Environmental Minecraft blocks inside the tornado footprint also infuse it!
        BlockPos base = BlockPos.containing(data.anemoTornadoX, data.anemoTornadoY, data.anemoTornadoZ);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockState st = world.getBlockState(base.offset(dx, dy, dz));
                    if (st.is(Blocks.ICE) || st.is(Blocks.PACKED_ICE) || st.is(Blocks.BLUE_ICE)
                            || st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.POWDER_SNOW)) {
                        hasCryo = true;
                    } else if (st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE) || st.is(Blocks.CAMPFIRE)
                            || st.is(Blocks.SOUL_CAMPFIRE) || st.is(Blocks.LAVA) || st.is(Blocks.MAGMA_BLOCK)) {
                        hasPyro = true;
                    } else if (st.is(Blocks.WATER) || st.is(Blocks.BUBBLE_COLUMN)) {
                        hasHydro = true;
                    } else if (st.getBlock() instanceof net.minecraft.world.level.block.LightningRodBlock
                            || st.is(Blocks.REDSTONE_BLOCK) || st.is(Blocks.REDSTONE_TORCH)) {
                        hasElectro = true;
                    }
                }
            }
        }

        Element absorbed = PlayerGenshinData.resolveTornadoAbsorptionPriority(hasCryo, hasPyro, hasHydro, hasElectro);
        if (absorbed != null) {
            data.anemoTornadoElement = absorbed;
            AbilityVfxEngine.playShockwave(world, data.anemoTornadoX, data.anemoTornadoY + 1.2, data.anemoTornadoZ, absorbed, 5.2f, 0.45f);
            ElementalCombatEngine.spawnElementParticles(world, data.anemoTornadoX, data.anemoTornadoY + 2.0, data.anemoTornadoZ, absorbed, 22);
            GenshinNetworking.broadcastPopup(world, data.anemoTornadoX, data.anemoTornadoY + 3.6, data.anemoTornadoZ,
                    "✦ INFUSED: " + absorbed.displayName().toUpperCase() + " TORNADO!", absorbed.argbColor(), true, true);
            PartyManager.syncToClient(player);
        }
    }

    private static void tickAnemoTornadoDamage(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                               CharacterInstance anemoMc, ComputedStats stats) {
        Vec3 center = new Vec3(data.anemoTornadoX, data.anemoTornadoY + 1.4, data.anemoTornadoZ);
        double scaling = anemoMc.def().extractScalingValue(stats, anemoMc.level);
        double tf = CharacterDef.talentLevelFactor(anemoMc.effectiveBurstTalent());
        Element absorbed = data.anemoTornadoElement != null && data.anemoTornadoElement != Element.ANEMO
                ? data.anemoTornadoElement : null;

        if (absorbed == Element.PYRO || absorbed == Element.ELECTRO) {
            triggerCoresForPyroElectroAction(world, player, anemoMc, stats, absorbed, center, 5.4, 0.0);
        }

        AABB dmgBox = AABB.ofSize(center, 8.8, 6.2, 8.8);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, dmgBox,
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            // Anemo Traveler C6: Intertwined Winds shreds -20% Anemo RES & -20% Absorbed Element RES for 10s!
            if (anemoMc.constellation >= 6) {
                AuraState mAura = GenshinAttachments.getAura(mob);
                mAura.applyNamedResShred("anemo_mc_c6", Element.ANEMO, 0.20, 200);
                if (absorbed != null) {
                    mAura.applyNamedResShred("anemo_mc_c6_abs", absorbed, 0.20, 200);
                }
            }
            ElementalCombatEngine.dealElementalHit(world, player, mob, anemoMc, stats,
                    Element.ANEMO, scaling, 0.72, tf, 1.0f,
                    "anemo_mc_tornado", false, false, true, false);
            if (absorbed != null) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, anemoMc, stats,
                        absorbed, scaling, 0.34, tf, 1.0f,
                        "anemo_mc_tornado_abs", false, false, true, false);
            }
        }
    }
}
