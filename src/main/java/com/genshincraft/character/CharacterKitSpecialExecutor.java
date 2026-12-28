package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.gcsim.GcsimBuffEngine;
import com.genshincraft.gcsim.GcsimCombatBridge;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.world.ElementalConstructAndProjectileManager;
import com.genshincraft.world.ElementalConstructAndProjectileManager.HomingProjectile;
import com.genshincraft.world.ElementalConstructAndProjectileManager.PersistentField;
import com.genshincraft.world.ElementalConstructAndProjectileManager.PickupKind;
import com.genshincraft.world.ElementalConstructAndProjectileManager.ProjectileKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Implements authentic mechanical & visual kits for all 5 Travelers (Geo, Electro, Dendro, Hydro, Pyro),
 * all Mondstadt characters (Lisa, Fischl, Noelle, Razor, Sucrose, Diona, Rosaria, Mika, Diluc, Jean,
 * Mona, Venti, Klee, Albedo, Eula), and all Liyue characters (Xiangling, Xingqiu, Ningguang, Beidou,
 * Chongyun, Xinyan, Yanfei, Yun Jin, Yaoyao, Lan Yan, Qiqi, Keqing, Zhongli, Tartaglia, Ganyu, Xiao).
 */
public final class CharacterKitSpecialExecutor {
    private CharacterKitSpecialExecutor() {}

    // ==================== 1. CUSTOM NORMAL & CHARGED ATTACK HOOKS ====================

    /**
     * Handles character-specific projectile Normal/Charged attacks (Ningguang Star Jades, Yanfei Fireballs & Seal,
     * Mona Astrolabe CA, Neuvillette Sourcewater absorption, Chongyun 4th-hit triple strike, Noelle Q giant cleave).
     * Returns true if this method fully executed the attack.
     */
    public static boolean tryCustomNormalOrCharged(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            Element attackElement, double scaling, double mv, double talentFactor,
            boolean charged, List<LivingEntity> targets) {
        String id = ci.characterId;
        LivingEntity primary = targets.isEmpty() ? null : targets.get(0);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        // Ningguang: rising-then-homing golden Geo crystals (NA fires 2; CA fires 1 giant + all accumulated Star Jades!)
        if ("ningguang".equals(id)) {
            int count = charged ? (2 + Math.min(3, data.gcsim.getStacks("ning_jades"))) : 2;
            if (!charged) {
                data.gcsim.addStacks("ning_jades", "ningguang", 1, 3);
            } else {
                data.gcsim.setStacks("ning_jades", "ningguang", 0, 3);
            }
            for (int i = 0; i < count; i++) {
                double spread = (i - (count - 1) * 0.5) * 0.45;
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
                else right = right.normalize();
                Vec3 sp = eye.add(look.scale(0.8)).add(right.scale(spread)).add(0, 0.15, 0);
                HomingProjectile jade = new HomingProjectile(
                        ProjectileKind.NINGGUANG_JADE, player.getUUID(), "ningguang", Element.GEO,
                        sp.x, sp.y, sp.z,
                        look.x * 0.25 + right.x * spread * 0.22, 0.36 + (i % 2) * 0.08, look.z * 0.25 + right.z * spread * 0.22,
                        scaling, charged ? (mv * 0.58) : (mv * 0.55), talentFactor, 1.0f, false, 65);
                jade.riseTicks = 6 + (i % 3) * 2;
                jade.speed = 0.98;
                if (primary != null) jade.targetEntityId = primary.getId();
                ElementalConstructAndProjectileManager.spawnProjectile(world, jade);
            }
            GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.CATALYST, charged, data.normalComboStep);
            onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, charged);
            return true;
        }

        // Yanfei: Homing Pyro fireballs on NA (NOT hitscan!); sculpted blazing Legal Seal Stamp on CA!
        if ("yanfei".equals(id)) {
            if (!charged) {
                Vec3 sp = eye.add(look.scale(0.9)).add(0, -0.1, 0);
                HomingProjectile fb = new HomingProjectile(
                        ProjectileKind.YANFEI_FIREBALL, player.getUUID(), "yanfei", Element.PYRO,
                        sp.x, sp.y, sp.z, look.x * 0.85, look.y * 0.85 + 0.06, look.z * 0.85,
                        scaling, mv, talentFactor, 1.0f, false, 55);
                fb.speed = 0.92;
                if (primary != null) fb.targetEntityId = primary.getId();
                ElementalConstructAndProjectileManager.spawnProjectile(world, fb);
                GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.CATALYST, false, data.normalComboStep);
                onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, false);
                return true;
            } else {
                int seals = data.yanfeiSealCount;
                data.yanfeiSealCount = 0;
                data.yanfeiSealTicks = 0;
                Vec3 dropPos = primary != null ? primary.position() : eye.add(look.scale(6.5));
                float aoeR = 3.2f + seals * 0.45f;
                // Sculpted blazing Xiezhi/deer Legal Seal Stamp dropping onto target!
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.YANFEI_SEAL_STAMP,
                        dropPos.x, dropPos.y + 0.1, dropPos.z, (float) Math.toRadians(-player.getYRot()), 0f, aoeR, 0.65f, Element.PYRO.rgbColor(), seals);
                GenshinSounds.play(world, dropPos.x, dropPos.y, dropPos.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.35f);
                double sealMult = 1.0 + seals * 0.28;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(dropPos.add(0, 0.8, 0), aoeR * 2.0, 4.2, aoeR * 2.0),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, mv * sealMult, talentFactor, 1.0f, "yanfei_seal_ca", true, true, false, true);
                }
                onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
                return true;
            }
        }

        // Mona Charged Attack: floating glowing cyan Astrolabe Star + Crescent Moon constellation stack!
        if ("mona".equals(id) && charged) {
            Vec3 pos = primary != null ? primary.position() : eye.add(look.scale(6.5));
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.MONA_ASTROLABE_CA,
                    pos.x, pos.y + 0.15, pos.z, (float) Math.toRadians(-player.getYRot()), 0f, 3.6f, 0.72f, Element.HYDRO.rgbColor(), 0);
            GenshinSounds.playCharacterAttack(world, pos, id, WeaponType.CATALYST, true, 3);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(pos.add(0, 0.8, 0), 7.2, 4.0, 7.2),
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                        scaling, mv * 1.15, talentFactor, 1.0f, "mona_ca", true, true, false, false);
            }
            onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
            return true;
        }

        // Neuvillette Charged Attack: absorb up to 3 nearby Sourcewater Droplets for instant HP heal + boost!
        if ("neuvillette".equals(id) && charged) {
            int droplets = ElementalConstructAndProjectileManager.absorbNearbySourcewaterDroplets(world, player, 12.0, 3);
            if (droplets > 0) {
                float heal = player.getMaxHealth() * 0.16f * droplets;
                player.heal(heal);
                ci.currentHp = player.getHealth();
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("neuv_droplet_surge", "neuvillette", false, true,
                        Element.HYDRO, GcsimBuffEngine.AttackKind.CHARGED, 80).dmgBonus(0.25 * droplets));
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.0, player.getZ(),
                        "💧 Absorbed ×" + droplets + " Droplets!", Element.HYDRO.argbColor(), false, false);
            }
            return false; // Let standard Hydro Pump beam fire!
        }

        // Noelle during Sweeping Time Q: huge 6.2-block prolonged golden Geo claymore sweep!
        if ("noelle".equals(id) && data.noelleBurstTicks > 0 && !charged) {
            Vec3 center = player.position().add(look.scale(2.6)).add(0, 1.0, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CLAYMORE_SLAM,
                    center.x, center.y, center.z, (float) Math.toRadians(-player.getYRot()), 0f, 6.2f, 0.42f, Element.GEO.rgbColor(), data.normalComboStep);
            GenshinSounds.playCharacterAttack(world, center, id, WeaponType.CLAYMORE, true, data.normalComboStep);
            double defAdded = scaling + stats.totalDef() * (ci.constellation >= 6 ? 1.35 : 0.85);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(center, 12.0, 4.5, 12.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                        defAdded, mv * 1.15, talentFactor, 1.0f, "noelle_q_na", false, true, false, true);
            }
            onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, false);
            return true;
        }

        // Chongyun 4th NA finisher: authentic C1 Ice Unleashed triple Cryo blade wave!
        if ("chongyun".equals(id) && !charged && data.normalComboStep == 3) {
            ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 2);
            float baseYaw = (float) Math.toRadians(-player.getYRot());
            for (int k = -1; k <= 1; k++) {
                double ang = baseYaw + k * 0.24;
                double dx = -Math.sin(ang), dz = Math.cos(ang);
                Vec3 end = player.position().add(dx * 5.2, 1.0, dz * 5.2);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        end.x, end.y, end.z, (float) ang, 0f, 2.8f, 0.34f, Element.CRYO.rgbColor(), k + 2);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(end, 4.2, 3.2, 4.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, mv * 0.55, talentFactor, 1.0f, "chongyun_triple_" + k, true, true, false, true);
                }
            }
            // Fall through to also apply the main 4th claymore strike cleanly!
            return false;
        }

        // Tartaglia in Melee Stance: bolder dual-dagger Hydro slashes + Riptide Slash explosions!
        if ("tartaglia".equals(id) && ci.infusionTicks > 0) {
            Vec3 center = player.position().add(look.scale(2.2)).add(0, 1.05, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.TARTAGLIA_MELEE_SLASH,
                    center.x, center.y, center.z, (float) Math.toRadians(-player.getYRot()), 0f, charged ? 4.2f : 3.4f, 0.34f, Element.HYDRO.rgbColor(), data.normalComboStep);
            for (LivingEntity mob : targets) {
                AuraState a = GenshinAttachments.getAura(mob);
                if (a.tryConsumeRiptideSlashIcd()) {
                    AbilityVfxEngine.playShockwave(world, mob.getX(), mob.getY() + 0.6, mob.getZ(), Element.HYDRO, 3.6f, 0.36f);
                    for (LivingEntity splash : world.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(3.5),
                            e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, splash, ci, stats, Element.HYDRO,
                                scaling, 0.85, talentFactor, 1.0f, "tartaglia_riptide_slash", true, false, false, false);
                    }
                } else if (charged || world.getRandom().nextDouble() < Math.max(0.35, stats.critRate())) {
                    a.applyRiptide(360);
                    ElementalCombatEngine.syncEntityAura(world, mob, a);
                }
            }
            return false;
        }

        // Tartaglia Bow Charged Shot: applies glowing Riptide Mark + Riptide Flash 3-hit if already marked!
        if ("tartaglia".equals(id) && charged && ci.infusionTicks <= 0 && primary != null) {
            AuraState a = GenshinAttachments.getAura(primary);
            if (a.hasRiptide()) {
                for (int k = 0; k < 3; k++) {
                    ElementalCombatEngine.dealElementalHit(world, player, primary, ci, stats, Element.HYDRO,
                            scaling, 0.28, talentFactor, 1.0f, "tartaglia_riptide_flash_" + k, k == 0, true, false, false);
                }
            }
            a.applyRiptide(360);
            ElementalCombatEngine.syncEntityAura(world, primary, a);
            return false;
        }

        return CharacterKitSpecialExecutorPart2.tryCustomNormalOrCharged(
                world, player, data, ci, def, stats, attackElement, scaling, mv, talentFactor, charged, targets);
    }

    /**
     * Coordinated on-NA/CA triggers:
     * - Electro Traveler Q chain lightning from player to enemy
     * - Razor Q Wolf Within Electro hit scaling with Physical DMG% too
     * - Eula Q Lightfall Sword reconstruction stack (+1 per attack!)
     * - Xingqiu Q 3/5 homing Hydro rain swords from behind player
     * - Beidou Q bouncing chain lightning jumping between enemies
     * - Klee Q Sparks 'n' Splash behind-player laser flower + fire bolt
     * - Fischl C6 Oz homing bolt
     * - Yaoyao Q homing Dendro radish
     */
    public static void onAfterPlayerBasicAttack(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance activeCi, ComputedStats activeStats,
            List<LivingEntity> targets, boolean charged) {
        LivingEntity primary = targets.isEmpty() ? null : targets.get(0);

        // 1. Eula Q Lightfall Sword stack building!
        if (activeCi != null && "eula".equals(activeCi.characterId) && data.eulaLightfallTicks > 0 && primary != null) {
            data.eulaLightfallStacks = Math.min(14, data.eulaLightfallStacks + (charged ? 2 : 1));
            if (data.eulaLightfallStacks >= 14) {
                detonateEulaLightfallSword(world, player, data);
            }
        }

        if (primary == null) return;

        // 2. Electro Traveler Q: Chain Lightning from player -> enemy!
        if (data.electroMcBurstTicks > 0 && data.isInParty("traveler_electro") && !data.gcsim.hasStatus("emc_q_icd")) {
            data.gcsim.setStatus("emc_q_icd", "traveler_electro", 10); // 0.5s ICD
            CharacterInstance emc = data.roster.get("traveler_electro");
            if (emc != null) {
                ComputedStats st = data.computeStats(emc);
                Vec3 from = player.position().add(0, 1.25, 0);
                Vec3 to = primary.position().add(0, primary.getBbHeight() * 0.55, 0);
                broadcastChainLightning(world, from, to, Element.ELECTRO.rgbColor());
                ElementalCombatEngine.dealElementalHit(world, player, primary, emc, st, Element.ELECTRO,
                        emc.def().extractScalingValue(st, emc.level), 0.72,
                        CharacterDef.talentLevelFactor(emc.effectiveBurstTalent()), 1.0f, "emc_q_chain", false, false, true, false);
                if (activeCi != null) activeCi.addEnergy(1.5f, 1.0);
            }
        }

        // 3. Razor Q: Spectral Wolf behind Razor strikes EVERY target hit on EVERY Razor attack (scaling with Physical DMG% too)!
        if (activeCi != null && "razor".equals(activeCi.characterId) && data.razorWolfBurstTicks > 0) {
            triggerRazorWolfOnHits(world, player, activeCi, activeStats, targets);
        }

        // 4. Xingqiu Q: 3 (alternating 5!) homing Hydro Rain Swords spawning behind player!
        if (data.xingqiuRaincutterTicks > 0 && !charged && data.isInParty("xingqiu") && !data.gcsim.hasStatus("xq_q_icd")) {
            data.gcsim.setStatus("xq_q_icd", "xingqiu", 18);
            CharacterInstance xq = data.roster.get("xingqiu");
            if (xq != null) {
                ElementalConstructAndProjectileManager.fireXingqiuCoordinatedSwords(world, player, primary, xq, data.computeStats(xq), data);
            }
        }

        // 5. Beidou Q: Bouncing Chain Lightning jumping from enemy to enemy!
        if (data.beidouBurstTicks > 0 && data.isInParty("beidou") && !data.gcsim.hasStatus("beidou_q_icd")) {
            data.gcsim.setStatus("beidou_q_icd", "beidou", 18); // ~0.9s ICD
            CharacterInstance bd = data.roster.get("beidou");
            if (bd != null) {
                ComputedStats st = data.computeStats(bd);
                int maxJumps = bd.constellation >= 2 ? 5 : 3;
                Set<Integer> visited = new HashSet<>();
                LivingEntity cur = primary;
                Vec3 prevPos = player.position().add(0, 1.25, 0);
                for (int j = 0; j < maxJumps && cur != null; j++) {
                    visited.add(cur.getId());
                    Vec3 curPos = cur.position().add(0, cur.getBbHeight() * 0.55, 0);
                    broadcastChainLightning(world, prevPos, curPos, Element.ELECTRO.rgbColor());
                    ElementalCombatEngine.dealElementalHit(world, player, cur, bd, st, Element.ELECTRO,
                            bd.def().extractScalingValue(st, bd.level), 1.05,
                            CharacterDef.talentLevelFactor(bd.effectiveBurstTalent()), 1.0f, "beidou_chain_" + j, j == 0, false, true, false);
                    prevPos = curPos;
                    final LivingEntity fromEnt = cur;
                    cur = world.getEntitiesOfClass(LivingEntity.class, fromEnt.getBoundingBox().inflate(8.5),
                                    e -> !visited.contains(e.getId()) && ElementalCombatEngine.canAffectEntity(player, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(fromEnt))).orElse(null);
                }
            }
        }

        // 6. Klee Q: Behind-player Laser Flower faces enemy and fires homing fire bolt!
        if (activeCi != null && "klee".equals(activeCi.characterId) && data.gcsim.hasStatus("klee_q_active")
                && !data.gcsim.hasStatus("klee_q_icd")) {
            data.gcsim.setStatus("klee_q_icd", "klee", 16);
            Vec3 look = player.getLookAngle();
            Vec3 behind = player.position().add(-look.x * 1.1, 1.85, -look.z * 1.1);
            Vec3 to = primary.position().add(0, primary.getBbHeight() * 0.55, 0);
            Vec3 diff = to.subtract(behind);
            float yaw = (float) Math.atan2(-diff.x, diff.z);
            float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KLEE_LASER_FLOWER,
                    behind.x, behind.y, behind.z, yaw, pitch, 1.35f, 0.55f, Element.PYRO.rgbColor(), 0);
            Vec3 dir = diff.normalize();
            HomingProjectile bolt = new HomingProjectile(
                    ProjectileKind.KLEE_BOLT, player.getUUID(), "klee", Element.PYRO,
                    behind.x, behind.y, behind.z, dir.x * 1.15, dir.y * 1.15, dir.z * 1.15,
                    activeCi.def().extractScalingValue(activeStats, activeCi.level), 0.78,
                    CharacterDef.talentLevelFactor(activeCi.effectiveBurstTalent()), 1.0f, true, 45);
            bolt.targetEntityId = primary.getId();
            bolt.speed = 1.15;
            ElementalConstructAndProjectileManager.spawnProjectile(world, bolt);
        }

        // 7. Fischl C6 coordinated homing Oz electro bolt!
        if (data.isInParty("fischl") && !data.gcsim.hasStatus("fischl_c6_icd")) {
            CharacterInstance fischl = data.roster.get("fischl");
            if (fischl != null && fischl.constellation >= 6) {
                if (ElementalConstructAndProjectileManager.fireOzCoordinatedBolt(world, player, primary, fischl, data.computeStats(fischl), 0.45)) {
                    data.gcsim.setStatus("fischl_c6_icd", "fischl", 12);
                }
            }
        }

        // 8. Yaoyao Q Adeptal Legacy: Yaoyao herself also launches homing Dendro radishes!
        if (activeCi != null && "yaoyao".equals(activeCi.characterId) && data.gcsim.hasStatus("yaoyao_q_active")
                && !data.gcsim.hasStatus("yaoyao_q_bolt_icd")) {
            data.gcsim.setStatus("yaoyao_q_bolt_icd", "yaoyao", 12);
            HomingProjectile radish = new HomingProjectile(
                    ProjectileKind.YAOYAO_RADISH, player.getUUID(), "yaoyao", Element.DENDRO,
                    player.getX(), player.getY() + 1.5, player.getZ(), 0.0, 0.45, 0.0,
                    activeCi.def().extractScalingValue(activeStats, activeCi.level), 0.65,
                    CharacterDef.talentLevelFactor(activeCi.effectiveBurstTalent()), 1.0f, true, 55);
            radish.riseTicks = 6;
            radish.speed = 0.90;
            radish.targetEntityId = primary.getId();
            ElementalConstructAndProjectileManager.spawnProjectile(world, radish);
        }

        // 9. Part 2 coordinated attacks (Yelan Q 3-bolt Dice, Thoma Q Pyro wave, Kirara C4 Steed of Skanda, etc.)!
        CharacterKitSpecialExecutorPart2.onAfterPlayerBasicAttack(world, player, data, activeCi, activeStats, targets, charged);
    }

    // ==================== 2. CUSTOM ELEMENTAL SKILLS (TAP & HOLD) ====================

    public static boolean tryCustomSkill(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            boolean hold, float holdRatio) {
        String id = ci.characterId;
        double scaling = def.extractScalingValue(stats, ci.level);
        int effSkillLv = ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data);
        double tf = CharacterDef.talentLevelFactor(effSkillLv);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0, look.z);
        if (horiz.lengthSqr() < 1e-4) horiz = new Vec3(0, 0, 1);
        else horiz = horiz.normalize();

        switch (id) {
            case "traveler_geo" -> {
                // Raycast aim point (on Hold E up to 14 blocks; on Tap E nearest enemy or 3.5 blocks ahead)
                double range = hold ? 14.0 : 4.5;
                BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(look.scale(range)),
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                Direction facing = Direction.UP;
                BlockPos base;
                if (hit.getType() == HitResult.Type.BLOCK) {
                    facing = hit.getDirection(); // UP=0° floor, NORTH/SOUTH/EAST/WEST=90° wall, DOWN=180° ceiling!
                    BlockPos adj = hit.getBlockPos().relative(facing);
                    base = facing == Direction.DOWN ? adj.below() : adj;
                } else {
                    Vec3 pt = player.position().add(horiz.scale(3.5));
                    base = BlockPos.containing(pt.x - 0.5, pt.y, pt.z - 0.5);
                }
                ElementalConstructAndProjectileManager.spawnGeoTravelerConstruct(
                        world, player, base, facing, scaling, tf, ci.constellation >= 2);
                Vec3 center = new Vec3(base.getX() + 1.0, base.getY() + 1.0, base.getZ() + 1.0);
                AbilityVfxEngine.playShockwave(world, center.x, center.y, center.z, Element.GEO, 4.5f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 8.8, 5.0, 8.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, 2.48, tf, 2.0f, "geo_mc_e", true, false, false, true);
                }
                grantSkillParticles(data, ci, 3.5f);
                return true;
            }
            case "traveler_electro" -> {
                // Triple Electro fan strike + summons 3 Abundance Amulet sigils on the ground!
                float baseYaw = (float) Math.toRadians(-player.getYRot());
                for (int i = -1; i <= 1; i++) {
                    double ang = baseYaw + i * 0.36;
                    double dx = -Math.sin(ang), dz = Math.cos(ang);
                    Vec3 p = player.position().add(dx * 3.6, 0.35, dz * 3.6);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                            p.x, p.y + 0.7, p.z, (float) ang, 0f, 3.0f, 0.35f, Element.ELECTRO.rgbColor(), i + 1);
                    ElementalConstructAndProjectileManager.spawnPickup(
                            world, PickupKind.ELECTRO_SIGIL, player.getUUID(), p.x, p.y, p.z, 300);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(p.add(0, 0.8, 0), 4.2, 3.2, 4.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, 1.15, tf, 1.0f, "emc_e_" + i, i == 0, false, false, false);
                    }
                }
                GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                        SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.4f);
                grantSkillParticles(data, ci, 2.0f);
                return true;
            }
            case "traveler_dendro" -> {
                // One-time wide fan-shaped Dendro razor-leaf slash in front (like Kaeya's E fan!)
                float yaw = (float) Math.toRadians(-player.getYRot());
                Vec3 origin = player.position().add(0, 0.95, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.DENDRO_FAN_SLASH,
                        origin.x, origin.y, origin.z, yaw, 0f, 5.4f, 0.42f, Element.DENDRO.rgbColor(), 0);
                GenshinSounds.play(world, origin.x, origin.y, origin.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.95f, 1.25f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 2.8, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = mob.position().subtract(player.position());
                    Vec3 hTo = new Vec3(to.x, 0, to.z);
                    if (hTo.lengthSqr() <= 33.0 && (hTo.lengthSqr() < 1.8 || hTo.normalize().dot(horiz) >= 0.35)) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                                scaling, 2.30, tf, 1.0f, "dendro_mc_e", true, false, false, false);
                    }
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "traveler_hydro" -> {
                // Tap or Hold finish: Torrent Surge bouncing Dewdrop ball (cleanly capped bounces!) + Sourcewater Droplet!
                fireHydroMcDewdrop(world, player, ci, stats, scaling, hold ? 2.15 : 1.70, tf, 2);
                Vec3 dropPos = player.position().add(horiz.scale(2.6));
                ElementalConstructAndProjectileManager.spawnPickup(
                        world, PickupKind.SOURCEWATER_DROPLET, player.getUUID(), dropPos.x, dropPos.y + 0.2, dropPos.z, 300);
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "traveler_pyro" -> {
                // Tap E: Blazing Threshold orbiting Pyro ring; Hold E: Scorching Threshold coordinated off-field Pyro strikes!
                data.gcsim.setNightsoul("traveler_pyro", 60, 100);
                if (hold) {
                    data.travelerPyroHoldTicks = 240; // 12s coordinated off-field Pyro follow-ups!
                    data.pyroMcRingTicks = 0;
                    GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                            "🔥 SCORCHING THRESHOLD (HOLD E: OFF-FIELD COORD PYRO)!", Element.PYRO.argbColor(), true, true);
                } else {
                    data.pyroMcRingTicks = 240; // 12s Blazing Threshold Natlan spiked ring!
                    data.travelerPyroHoldTicks = 0;
                }
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NATLAN_SPIKED_BURST,
                        player.getX(), player.getY() + 0.15, player.getZ(), 0f, 0f, hold ? 5.6f : 4.6f, 0.55f, Element.PYRO.rgbColor(), hold ? 1 : 0);
                GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                        SoundEvents.BLAZE_SHOOT.value(), SoundSource.PLAYERS, 0.9f, 1.05f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(hold ? 5.8 : 4.8, 2.8, hold ? 5.8 : 4.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, hold ? 1.95 : 1.65, tf, 1.0f, "pyro_mc_e", true, false, false, false);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "lisa" -> {
                if (!hold) {
                    // Tap E: slow-homing lightning orb (NOT hitscan!) applying 1 Conductive stack!
                    Vec3 sp = eye.add(look.scale(1.0)).add(0, -0.1, 0);
                    HomingProjectile orb = new HomingProjectile(
                            ProjectileKind.LISA_ORB, player.getUUID(), "lisa", Element.ELECTRO,
                            sp.x, sp.y, sp.z, look.x * 0.42, look.y * 0.42, look.z * 0.42,
                            scaling, 0.95, tf, 1.0f, false, 70);
                    orb.speed = 0.46; // Slow homing!
                    ElementalConstructAndProjectileManager.spawnProjectile(world, orb);
                    GenshinSounds.play(world, sp.x, sp.y, sp.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.5f, 1.7f);
                    grantSkillParticles(data, ci, 1.5f);
                } else {
                    // Hold E Detonation: explodes ALL Conductive stacks in massive 9.5-block lightning AoE!
                    data.lisaHoldAtmosphereTicks = 12;
                    AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.ELECTRO, 9.5f, false);
                    GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.15f, 0.95f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(9.5, 4.5, 9.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        AuraState a = GenshinAttachments.getAura(mob);
                        int stacks = a.consumeLisaConductiveStacks();
                        ElementalCombatEngine.syncEntityAura(world, mob, a);
                        double mult = switch (stacks) {
                            case 3 -> 4.88;
                            case 2 -> 3.66;
                            case 1 -> 2.85;
                            default -> 2.15;
                        };
                        broadcastChainLightning(world, mob.position().add(0, 7.5, 0), mob.position().add(0, 0.5, 0), Element.ELECTRO.rgbColor());
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, mult, tf, 2.0f, "lisa_hold_e", true, false, false, false);
                    }
                    grantSkillParticles(data, ci, 5.0f);
                }
                return true;
            }
            case "fischl" -> {
                Vec3 pos;
                if (hold) {
                    BlockHitResult bhr = world.clip(new ClipContext(eye, eye.add(look.scale(14.0)),
                            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                    pos = bhr.getType() == HitResult.Type.BLOCK ? bhr.getLocation() : player.position().add(horiz.scale(6.5));
                } else {
                    pos = player.position().add(horiz.scale(3.2));
                }
                PersistentField oz = new PersistentField(GenshinNetworking.ZONE_FISCHL_OZ, player.getUUID(), "fischl",
                        Element.ELECTRO, pos.x, pos.y, pos.z, 1.2f, ci.constellation >= 6 ? 240 : 200, 20, scaling, 1.15, tf);
                oz.yawDeg = player.getYRot();
                oz.stateFlags = ((int) oz.yawDeg) & 0xFFFF;
                ElementalConstructAndProjectileManager.addField(world, oz, 1);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.ELECTRO, 4.0f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 0.8, 0), 7.5, 4.0, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, 1.35, tf, 1.0f, "fischl_oz_summon", true, false, false, false);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "sucrose" -> {
                Vec3 pos = player.position().add(horiz.scale(4.2));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SUCROSE_WIND_UP,
                        pos.x, pos.y + 0.15, pos.z, 0f, 0f, 5.5f, 0.65f, Element.ANEMO.rgbColor(), 1);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.3, pos.z, Element.ANEMO, 5.5f, 0.72f);
                GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.95f, 1.15f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 1.0, 0), 10.5, 4.8, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 pull = pos.subtract(mob.position());
                    mob.setDeltaMovement(pull.x * 0.14, 0.56, pull.z * 0.14); // Sends airborne once!
                    mob.syncVelocity = true;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, 2.10, tf, 1.0f, "sucrose_e", true, false, false, false);
                }
                grantSkillParticles(data, ci, 4.0f);
                return true;
            }
            case "mika" -> {
                // Hold E: aims crossbow & hitscans targeted enemy cleanly! Tap E: quick Flowfrost dart!
                double range = hold ? 24.0 : 14.0;
                LivingEntity target = findRayTarget(world, player, range);
                Vec3 end = target != null ? target.position().add(0, target.getBbHeight() * 0.55, 0) : eye.add(look.scale(range));
                Vec3 diff = end.subtract(eye);
                float yaw = (float) Math.atan2(-diff.x, diff.z);
                float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        eye.x, eye.y - 0.12, eye.z, yaw, pitch, (float) Math.max(2.0, diff.length()), 0.34f, Element.CRYO.rgbColor(), hold ? 1 : 0);
                GenshinSounds.play(world, eye.x, eye.y, eye.z, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.95f, 1.25f);
                int hitCount = 0;
                if (target != null) {
                    hitCount = 1;
                    ElementalCombatEngine.freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
                    ElementalCombatEngine.dealElementalHit(world, player, target, ci, stats, Element.CRYO,
                            scaling, hold ? 1.85 : 1.15, tf, 1.0f, "mika_e", true, false, false, false);
                    if (hold) {
                        // Rimestar Shard burst hits up to 3 nearby foes!
                        int extra = 0;
                        for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(5.0),
                                e -> e != target && ElementalCombatEngine.canAffectEntity(player, e))) {
                            if (extra++ >= 3) break;
                            hitCount++;
                            ElementalCombatEngine.dealElementalHit(world, player, near, ci, stats, Element.CRYO,
                                    scaling, 0.72, tf, 1.0f, "mika_shard_" + extra, true, false, false, false);
                        }
                    }
                }
                data.mikaSoulwindTicks = 240;
                int maxDet = ci.constellation >= 6 ? 4 : 3;
                data.mikaDetectorStacks = Math.min(maxDet, Math.max(ci.constellation >= 2 ? 1 : 0, hitCount));
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("mika_soulwind", "mika", true, true, Element.PHYSICAL,
                        GcsimBuffEngine.AttackKind.ANY, 240)
                        .dmgBonus(0.10 * data.mikaDetectorStacks)
                        .critDmg(ci.constellation >= 6 ? 0.60 : 0.0));
                grantSkillParticles(data, ci, 4.0f);
                return true;
            }
            case "jean" -> {
                // Release of Hold E (or Tap E): blasts lifted/front enemies soaring airborne in aim direction!
                Vec3 launch = look.normalize().scale(hold ? 1.45 : 0.95).add(0, hold ? 0.65 : 0.35, 0);
                boolean launchedHeld = false;
                if (data.jeanHoldTargetEntityId >= 0) {
                    Entity ent = world.getEntity(data.jeanHoldTargetEntityId);
                    data.jeanHoldTargetEntityId = -1;
                    if (ent instanceof LivingEntity le && le.isAlive() && ElementalCombatEngine.canAffectEntity(player, le)) {
                        le.setDeltaMovement(launch);
                        le.syncVelocity = true;
                        ElementalCombatEngine.dealElementalHit(world, player, le, ci, stats, Element.ANEMO,
                                scaling, 2.92, tf, 2.0f, "jean_e_throw", true, false, false, false);
                        launchedHeld = true;
                    }
                }
                Vec3 blastPos = player.position().add(look.scale(2.8)).add(0, 0.9, 0);
                AbilityVfxEngine.playShockwave(world, blastPos.x, blastPos.y, blastPos.z, Element.ANEMO, 4.5f, 0.42f);
                GenshinSounds.play(world, blastPos.x, blastPos.y, blastPos.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.0f, 1.1f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(blastPos, 7.2, 4.2, 7.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    mob.setDeltaMovement(launch);
                    mob.syncVelocity = true;
                    if (!launchedHeld) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, 2.45, tf, 2.0f, "jean_e", true, false, false, false);
                    }
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "mona" -> {
                Vec3 pos = player.position().add(horiz.scale(3.0));
                PersistentField phantom = new PersistentField(GenshinNetworking.ZONE_MONA_PHANTOM, player.getUUID(), "mona",
                        Element.HYDRO, pos.x, pos.y, pos.z, 4.4f, 100, 20, scaling, 0.72, tf);
                ElementalConstructAndProjectileManager.addField(world, phantom, 1);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.HYDRO, 4.0f, 0.42f);
                grantSkillParticles(data, ci, 3.5f);
                return true;
            }
            case "venti" -> {
                if (hold) {
                    // Long-staying 20s Anemo Updraft area (jump high & descend slowly!) + immediate upward launch!
                    PersistentField updraft = new PersistentField(GenshinNetworking.ZONE_VENTI_UPDRAFT, player.getUUID(), "venti",
                            Element.ANEMO, player.getX(), player.getY(), player.getZ(), 4.2f, 400, 20, scaling, 0.0, tf);
                    ElementalConstructAndProjectileManager.addField(world, updraft, 1);
                    player.setDeltaMovement(player.getDeltaMovement().x, 1.05, player.getDeltaMovement().z);
                    player.syncVelocity = true;
                    AbilityVfxEngine.playVortex(world, player.getX(), player.getY(), player.getZ(), Element.ANEMO, 5.2f, 0.8f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.8, 3.5, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        mob.setDeltaMovement(mob.getDeltaMovement().x, 0.75, mob.getDeltaMovement().z);
                        mob.syncVelocity = true;
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, 3.45, tf, 2.0f, "venti_hold_e", true, false, false, false);
                    }
                    grantSkillParticles(data, ci, 4.0f);
                } else {
                    Vec3 pos = player.position().add(horiz.scale(5.5));
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 4.2f, 0.55f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(pos.add(0, 1.0, 0), 8.2, 4.5, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        mob.setDeltaMovement(mob.getDeltaMovement().x, 0.65, mob.getDeltaMovement().z);
                        mob.syncVelocity = true;
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, 2.65, tf, 2.0f, "venti_tap_e", true, false, false, false);
                    }
                    grantSkillParticles(data, ci, 3.0f);
                }
                return true;
            }
            case "klee" -> {
                // Bounces Jumpy Dumpty & scatters 8 smaller glowing red Pyro mines around the target point!
                Vec3 center = player.position().add(horiz.scale(4.5));
                AbilityVfxEngine.playShockwave(world, center.x, center.y + 0.3, center.z, Element.PYRO, 4.2f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 8.0, 4.0, 8.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, 1.95, tf, 1.0f, "klee_dumpty", true, false, false, false);
                }
                for (int i = 0; i < 8; i++) {
                    double ang = (Math.PI * 2.0 * i) / 8.0 + world.getRandom().nextDouble() * 0.25;
                    double r = 1.6 + world.getRandom().nextDouble() * 2.2;
                    PersistentField mine = new PersistentField(GenshinNetworking.ZONE_KLEE_MINE, player.getUUID(), "klee",
                            Element.PYRO, center.x + Math.cos(ang) * r, center.y + 0.15, center.z + Math.sin(ang) * r,
                            0.38f, 300, 10, scaling, 0.72, tf);
                    ElementalConstructAndProjectileManager.addField(world, mine, 16);
                }
                grantSkillParticles(data, ci, 4.0f);
                return true;
            }
            case "albedo" -> {
                Vec3 pos = player.position().add(horiz.scale(3.2));
                PersistentField iso = new PersistentField(GenshinNetworking.ZONE_ALBEDO_ISOTOMA, player.getUUID(), "albedo",
                        Element.GEO, pos.x, pos.y, pos.z, 7.5f, 600, 40, scaling, 1.35, tf);
                ElementalConstructAndProjectileManager.addField(world, iso, 1);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ALBEDO_FLOWER_BOOM,
                        pos.x, pos.y + 0.2, pos.z, 0f, 0f, 4.5f, 0.55f, Element.GEO.rgbColor(), 0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 0.8, 0), 8.2, 4.0, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, 1.35, tf, 1.0f, "albedo_e_cast", true, false, false, false);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "xiangling" -> {
                Vec3 pos = player.position().add(horiz.scale(2.4));
                PersistentField guoba = new PersistentField(GenshinNetworking.ZONE_XIANGLING_GUOBA, player.getUUID(), "xiangling",
                        Element.PYRO, pos.x, pos.y, pos.z, 1.0f, 150, 32, scaling, 1.45, tf);
                guoba.yawDeg = player.getYRot();
                guoba.stateFlags = ((int) guoba.yawDeg) & 0xFFFF;
                ElementalConstructAndProjectileManager.addField(world, guoba, 1);
                grantSkillParticles(data, ci, 2.5f);
                return true;
            }
            case "xingqiu" -> {
                data.xingqiuSkillSwordTicks = 300; // 15s orbiting Hydro Rain Swords!
                Vec3 pos = player.position().add(horiz.scale(2.0)).add(0, 0.9, 0);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.HYDRO, 4.0f, 0.42f);
                for (int k = 0; k < 2; k++) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(pos, 7.0, 3.6, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                scaling, k == 0 ? 1.65 : 1.95, tf, 1.0f, "xingqiu_e_" + k, true, false, false, false);
                    }
                }
                grantSkillParticles(data, ci, 5.0f);
                return true;
            }
            case "ningguang" -> {
                // Huge vertical translucent golden Jade Screen (aimable on Hold E, always vertical!) blocking projectiles with its own HP!
                Vec3 pos;
                if (hold) {
                    BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(look.scale(10.0)),
                            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                    pos = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : player.position().add(horiz.scale(5.0));
                } else {
                    pos = player.position().add(horiz.scale(3.2));
                }
                PersistentField screen = new PersistentField(GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN, player.getUUID(), "ningguang",
                        Element.GEO, pos.x, pos.y, pos.z, 2.75f, 600, 20, scaling, 2.30, tf);
                screen.yawDeg = player.getYRot();
                screen.hp = (float) Math.max(12.0, stats.maxHp() * 0.68); // Authentic HP scaling from Ningguang's Max HP!
                ElementalConstructAndProjectileManager.addField(world, screen, 1);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.GEO, 4.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 1.2, 0), 8.5, 4.5, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, 2.30, tf, 1.0f, "ningguang_jade_screen", true, false, false, true);
                }
                grantSkillParticles(data, ci, 3.5f);
                return true;
            }
            case "beidou" -> {
                // Shield ONLY exists while holding E -> immediately clear Beidou hold shield upon release!
                AuraState pAura = GenshinAttachments.getAura(player);
                if ("beidou".equals(pAura.getShieldOwnerCharId())) pAura.clearShield();
                Vec3 pos = player.position().add(horiz.scale(2.5)).add(0, 0.9, 0);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.ELECTRO, hold ? 5.6f : 4.2f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos, hold ? 10.0 : 7.5, 4.0, hold ? 10.0 : 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, hold ? 3.85 : 1.85, tf, 2.0f, "beidou_tidecaller", true, false, false, true);
                }
                grantSkillParticles(data, ci, hold ? 4.0f : 2.5f);
                return true;
            }
            case "chongyun" -> {
                Vec3 pos = player.position().add(horiz.scale(2.2));
                ElementalCombatEngine.freezeWaterLayerAround(world, pos.x, pos.y, pos.z, 3);
                PersistentField frost = new PersistentField(GenshinNetworking.ZONE_CHONGYUN_FROST_FIELD, player.getUUID(), "chongyun",
                        Element.CRYO, pos.x, pos.y, pos.z, 6.5f, 200, 20, scaling, 1.72, tf);
                ElementalConstructAndProjectileManager.addField(world, frost, 1);
                data.chongyunFieldTicks = 200;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.CRYO, 6.5f, 0.55f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 0.8, 0), 10.5, 4.0, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 1.72, tf, 2.0f, "chongyun_e", true, false, false, true);
                }
                grantSkillParticles(data, ci, 4.0f);
                return true;
            }
            case "yunjin" -> {
                // Shield & hold flags ONLY exist while holding E -> clear temporary hold shield & hold flag timer on release!
                AuraState pAura = GenshinAttachments.getAura(player);
                if ("yunjin".equals(pAura.getShieldOwnerCharId())) pAura.clearShield();
                data.yunjinHoldFlagTicks = 0;
                Vec3 pos = player.position().add(0, 0.8, 0);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y, pos.z, Element.GEO, hold ? 5.2f : 3.8f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(hold ? 5.2 : 3.8, 2.8, hold ? 5.2 : 3.8),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            stats.totalDef(), hold ? 3.90 : 1.75, tf, 2.0f, "yunjin_e", true, false, false, true);
                }
                grantSkillParticles(data, ci, hold ? 3.5f : 2.0f);
                return true;
            }
            case "yaoyao" -> {
                Vec3 pos = player.position().add(horiz.scale(2.2));
                PersistentField yuegui = new PersistentField(GenshinNetworking.ZONE_YAOYAO_YUEGUI, player.getUUID(), "yaoyao",
                        Element.DENDRO, pos.x, pos.y, pos.z, 1.0f, 200, 20, scaling, 0.85, tf);
                ElementalConstructAndProjectileManager.addField(world, yuegui, 1);
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "lan_yan" -> {
                // Authentic Swallow-Wisp Shield Elemental Absorption: absorbs Pyro > Hydro > Electro > Cryo from nearby enemies/auras!
                Element absorbed = Element.ANEMO;
                Element[] priority = {Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO};
                List<LivingEntity> hitMobs = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e));
                outer:
                for (Element cand : priority) {
                    if (GenshinAttachments.getAura(player).hasAura(cand)) { absorbed = cand; break; }
                    for (LivingEntity mob : hitMobs) {
                        AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                        if (ma != null && (ma.hasAura(cand) || (cand == Element.CRYO && ma.isFrozen()))) {
                            absorbed = cand;
                            break outer;
                        }
                    }
                }
                float shieldHp = (float) Math.max(8.0, stats.totalAtk() * 1.45);
                GenshinAttachments.getAura(player).grantShield(absorbed, shieldHp, 250, "lan_yan");
                com.genshincraft.gcsim.GcsimWeaponHooks.onShieldGranted(data, ci);
                AbilityVfxEngine.playShieldDome(world, player, absorbed, 2.5f);
                // Authentic Lan Yan C1 ("As One Might Stride Betwixt the Clouds"): throws an extra Feathermoon Ring!
                int ringThrows = ci.constellation >= 1 ? 2 : 1;
                for (LivingEntity mob : hitMobs) {
                    for (int r = 0; r < ringThrows; r++) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, r == 0 ? 1.65 : 1.15, tf, 1.0f, "lanyan_e_anemo_" + r, true, false, false, false);
                        if (absorbed != Element.ANEMO) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, absorbed,
                                    scaling, r == 0 ? 0.85 : 0.65, tf, 1.0f, "lanyan_e_abs_" + r, true, false, false, false);
                        }
                    }
                }
                if (absorbed != Element.ANEMO) {
                    GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.1, player.getZ(),
                            "✦ Shield Absorbed: " + absorbed.displayName() + "!", absorbed.argbColor(), true, true);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "qiqi" -> {
                data.qiqiHeraldTicks = 300; // 15s static Cryo ball around Qiqi (spins fast ONLY on tick!)
                data.qiqiHeraldSpinTicks = 12;
                ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 2);
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.5, player.getZ(), Element.CRYO, 3.8f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(4.0, 2.5, 4.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 1.35, tf, 1.0f, "qiqi_e_cast", true, false, false, false);
                }
                grantSkillParticles(data, ci, 2.0f);
                return true;
            }
            case "zhongli" -> {
                // Tall 4.5-block golden Stone Stele lasting 30s (600 ticks); max 2 steles at C1+! Resonates with ALL Geo constructs!
                Vec3 pos = player.position().add(horiz.scale(3.0));
                int maxSteles = ci.constellation >= 1 ? 2 : 1;
                PersistentField stele = new PersistentField(GenshinNetworking.ZONE_ZHONGLI_STELE, player.getUUID(), "zhongli",
                        Element.GEO, pos.x, pos.y, pos.z, 5.2f, 600, 40, scaling + stats.maxHp() * 0.019, 0.55, tf);
                ElementalConstructAndProjectileManager.addField(world, stele, maxSteles);
                if (hold) {
                    float shieldHp = (float) Math.max(14.0, stats.maxHp() * 0.65 + 8.0);
                    GenshinAttachments.getAura(player).grantShield(Element.GEO, shieldHp, 400, "zhongli");
                    AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.8f);
                }
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.GEO, 5.4f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 1.0, 0), 9.5, 4.8, 9.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, hold ? 1.45 : 0.95, tf, 1.0f, "zhongli_e", true, false, false, true);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "ganyu" -> {
                // Ganyu dashes BACKWARDS while leaving an Ice Lotus Cryo explosion at her original spot!
                Vec3 lotusPos = player.position();
                ElementalCombatEngine.freezeWaterLayerAround(world, lotusPos.x, lotusPos.y, lotusPos.z, 2);
                player.setDeltaMovement(-horiz.x * 0.88, 0.26, -horiz.z * 0.88);
                player.syncVelocity = true;
                AbilityVfxEngine.playShockwave(world, lotusPos.x, lotusPos.y + 0.4, lotusPos.z, Element.CRYO, 4.4f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(lotusPos.add(0, 0.8, 0), 8.2, 4.0, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 1.95, tf, 1.0f, "ganyu_e", true, false, false, false);
                }
                if (ci.constellation >= 6) {
                    data.grantBowFastCharge("ganyu", 1, 600);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "xiao" -> {
                // High-speed Anemo dash; at C6 during Burst, hitting >= 2 enemies resets an E charge immediately!
                Vec3 start = player.position();
                player.setDeltaMovement(horiz.x * 1.45, Math.max(0.08, look.y * 0.45), horiz.z * 1.45);
                player.syncVelocity = true;
                Vec3 mid = start.add(horiz.scale(3.0));
                AbilityVfxEngine.playShockwave(world, mid.x, mid.y + 0.8, mid.z, Element.ANEMO, 4.0f, 0.35f);
                List<LivingEntity> hitMobs = world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(mid.add(0, 0.9, 0), 8.5, 4.0, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e));
                for (LivingEntity mob : hitMobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, 2.52, tf, 1.0f, "xiao_e", true, false, false, false);
                }
                if (ci.constellation >= 6 && ci.infusionTicks > 0 && hitMobs.size() >= 2) {
                    int maxChg = SkillKitRules.maxSkillCharges("xiao", ci.constellation);
                    ci.skillCharges = Math.min(maxChg, ci.skillCharges + 1);
                    ci.skillCooldownTicks = 0;
                    data.xiaoC6FreeSkillTicks = 25;
                    GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.1, player.getZ(),
                            "★ C6: E RESET!", Element.ANEMO.argbColor(), true, true);
                }
                grantSkillParticles(data, ci, 3.0f);
                return true;
            }
            case "neuvillette" -> {
                // Spawn 3 Sourcewater Droplets on ground alongside standard skill!
                for (int i = 0; i < 3; i++) {
                    double a = (Math.PI * 2.0 * i) / 3.0;
                    ElementalConstructAndProjectileManager.spawnPickup(world, PickupKind.SOURCEWATER_DROPLET,
                            player.getUUID(), player.getX() + Math.cos(a) * 2.5, player.getY() + 0.25, player.getZ() + Math.sin(a) * 2.5, 300);
                }
                return false;
            }
            default -> {
                return CharacterKitSpecialExecutorPart2.tryCustomSkill(world, player, data, ci, def, stats, hold, holdRatio);
            }
        }
    }

    /** Handles live ticks WHILE holding E for Hydro Traveler, Lisa, Jean, Beidou, and Yun Jin! */
    public static boolean handleCustomHoldSkillTick(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        String id = ci.characterId;
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());

        if ("traveler_hydro".equals(id)) {
            long nowTick = world.getGameTime();
            long lastTick = HYDRO_MC_LAST_DEWDROP_TICK.getOrDefault(player.getUUID(), -100L);
            if (nowTick - lastTick < SkillKitRules.HYDRO_MC_DEWDROP_INTERVAL_TICKS - 1) return true;
            HYDRO_MC_LAST_DEWDROP_TICK.put(player.getUUID(), nowTick);
            fireHydroMcDewdrop(world, player, ci, stats, scaling, 0.85, tf, 1);
            return true;
        }
        if ("lisa".equals(id)) {
            // Purple sky/atmosphere + 4 connected magic circles pulsing while holding Lisa E!
            data.lisaHoldAtmosphereTicks = 16;
            PersistentField circles = new PersistentField(GenshinNetworking.ZONE_LISA_HOLD_CIRCLES, player.getUUID(), "lisa",
                    Element.ELECTRO, player.getX(), player.getY(), player.getZ(), 7.5f, 10, 20, scaling, 0.0, tf);
            ElementalConstructAndProjectileManager.addField(world, circles, 1);
            world.sendParticles(new DustParticleOptions(0xB86BFF, 1.6f), player.getX(), player.getY() + 1.0, player.getZ(), 8, 2.2, 0.8, 2.2, 0.03);
            PartyManager.syncToClient(player);
            return true;
        }
        if ("jean".equals(id)) {
            // Lift & suspend nearest enemy right around Jean's sword in front of her!
            Vec3 holdPoint = player.getEyePosition().add(player.getLookAngle().scale(2.8)).add(0, -0.3, 0);
            LivingEntity target = null;
            if (data.jeanHoldTargetEntityId >= 0) {
                Entity e = world.getEntity(data.jeanHoldTargetEntityId);
                if (e instanceof LivingEntity le && le.isAlive() && le.distanceToSqr(player) <= 64.0) target = le;
            }
            if (target == null) {
                target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(holdPoint, 7.5, 4.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(holdPoint))).orElse(null);
                if (target != null) data.jeanHoldTargetEntityId = target.getId();
            }
            if (target != null) {
                Vec3 pull = holdPoint.subtract(target.position());
                target.setDeltaMovement(pull.scale(0.38));
                target.fallDistance = 0f;
                target.syncVelocity = true;
            }
            world.sendParticles(new DustParticleOptions(Element.ANEMO.rgbColor(), 1.3f),
                    holdPoint.x, holdPoint.y, holdPoint.z, 6, 0.55, 0.55, 0.55, 0.02);
            return true;
        }
        CharacterKitSpecialExecutorPart2.handleCustomHoldSkillTick(world, player, data, ci, def, stats);
        return false;
    }

    /** Called every 2 ticks while holding E on Beidou / Yun Jin / Candace (shields ONLY while holding E!). */
    public static void handleCounterHoldGuard(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                              CharacterInstance ci, ComputedStats stats) {
        if ("beidou".equals(ci.characterId)) {
            float hp = (float) Math.max(8.0, stats.maxHp() * 0.45);
            GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, hp, 8, "beidou");
        } else if ("yunjin".equals(ci.characterId)) {
            float hp = (float) Math.max(8.0, stats.maxHp() * 0.45);
            GenshinAttachments.getAura(player).grantShield(Element.GEO, hp, 8, "yunjin");
            data.yunjinHoldFlagTicks = 10; // 4 static opera flags appear behind Yun Jin while holding E!
            PartyManager.syncToClient(player);
        } else if ("candace".equals(ci.characterId)) {
            CharacterKitSpecialExecutorPart2.handleCandaceCounterGuard(world, player, data, ci, stats);
        }
    }

    // ==================== 3. CUSTOM ELEMENTAL BURSTS ====================

    public static boolean tryCustomBurst(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        return tryCustomBurst(world, player, data, ci, def, stats, false);
    }

    public static boolean tryCustomBurst(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats, boolean holdBurst) {
        String id = ci.characterId;
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveBurstTalent());
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0, look.z);
        if (horiz.lengthSqr() < 1e-4) horiz = new Vec3(0, 0, 1);
        else horiz = horiz.normalize();

        switch (id) {
            case "traveler_geo" -> {
                // Multi-hit AoE Geo shockwaves followed by circular Geo spikes with 3 gaps around!
                ElementalConstructAndProjectileManager.spawnGeoSpikeRing(world, player, player.position(), scaling, tf);
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.GEO, 6.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.4, 3.5, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, 1.48, tf, 2.0f, "geo_mc_q_init", true, false, true, true);
                }
                return false; // Also let multi-hit shockwaves fire!
            }
            case "traveler_electro" -> {
                // 3 orbiting violet sigils (off-field too! No pickup energy; coordinated chain lightning on NA!)
                data.electroMcBurstTicks = 240; // 12s
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.6, player.getZ(), Element.ELECTRO, 5.2f, 0.55f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, 1.65, tf, 1.0f, "emc_q_cast", true, false, true, false);
                }
                return true;
            }
            case "traveler_dendro" -> {
                // Lea Lotus Lamp: static AoE ring + Hydro/Electro/Pyro transfiguration!
                Vec3 pos = player.position().add(horiz.scale(3.0));
                int dur = ci.constellation >= 2 ? 300 : 240;
                PersistentField lamp = new PersistentField(GenshinNetworking.ZONE_DENDRO_MC_BURST, player.getUUID(), "traveler_dendro",
                        Element.DENDRO, pos.x, pos.y, pos.z, 5.5f, dur, 30, scaling, 1.25, tf);
                ElementalConstructAndProjectileManager.addField(world, lamp, 1);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.DENDRO, 5.5f, 0.55f);
                return true;
            }
            case "traveler_hydro" -> {
                // Giant spinning spiral Hydro vortex sphere grouping enemies & rapidly ticking Hydro!
                Vec3 start = player.position().add(horiz.scale(2.2));
                PersistentField vortex = new PersistentField(GenshinNetworking.ZONE_HYDRO_MC_VORTEX, player.getUUID(), "traveler_hydro",
                        Element.HYDRO, start.x, start.y, start.z, 4.2f, ci.constellation >= 2 ? 180 : 120, 10, scaling, 0.92, tf);
                vortex.vx = horiz.x * 0.11;
                vortex.vz = horiz.z * 0.11;
                ElementalConstructAndProjectileManager.addField(world, vortex, 1);
                return true;
            }
            case "traveler_pyro" -> {
                data.gcsim.setNightsoul("traveler_pyro", 100, 100);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NATLAN_SPIKED_BURST,
                        player.getX(), player.getY() + 0.2, player.getZ(), 0f, 0f, 7.2f, 0.72f, Element.PYRO.rgbColor(), 1);
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.PYRO, 7.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.0, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, 4.25, tf, 2.0f, "pyro_mc_q", true, false, true, false);
                }
                return true;
            }
            case "lisa" -> {
                Vec3 pos = player.position().add(horiz.scale(2.8));
                PersistentField lamp = new PersistentField(GenshinNetworking.ZONE_LISA_ULT_FIELD, player.getUUID(), "lisa",
                        Element.ELECTRO, pos.x, pos.y, pos.z, 6.2f, 300, 14, scaling, 0.78, tf);
                ElementalConstructAndProjectileManager.addField(world, lamp, 1);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.ELECTRO, 6.2f, 0.55f);
                return true;
            }
            case "fischl" -> {
                // Turns into Oz bird form moving 2x faster forced forward for 2.0s (40 ticks)!
                data.fischlOzBirdTicks = 40;
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.8, player.getZ(), Element.ELECTRO, 4.5f, 0.45f);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.0, player.getZ(),
                        "⚡ MIDNIGHT PHANTASMAGORIA!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "noelle" -> {
                data.noelleBurstTicks = 300;
                ci.infusionTicks = 300;
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.GEO, 6.5f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.5, 3.5, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling + stats.totalDef() * 0.85, 2.20, tf, 2.0f, "noelle_q_init", true, false, true, true);
                }
                return true;
            }
            case "razor" -> {
                // Resets Razor's E cooldown immediately + summons spectral Electro Wolf behind him!
                ci.skillCooldownTicks = 0;
                data.razorWolfBurstTicks = 300;
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.ELECTRO, 5.5f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.5, 3.2, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, 2.15, tf, 2.0f, "razor_q_init", true, false, true, false);
                }
                return true;
            }
            case "sucrose" -> {
                // Flapping Anemo Butterfly: BIGGER 9.5-block radius & doubled 40-tick (2.0s) hit interval + airborne knockup + pull!
                Vec3 pos = player.position().add(horiz.scale(4.5));
                PersistentField bfly = new PersistentField(GenshinNetworking.ZONE_SUCROSE_BUTTERFLY, player.getUUID(), "sucrose",
                        Element.ANEMO, pos.x, pos.y, pos.z, 9.5f, ci.constellation >= 2 ? 200 : 160, 40, scaling, 1.68, tf);
                ElementalConstructAndProjectileManager.addField(world, bfly, 1);
                return true;
            }
            case "diona" -> {
                // Throws parabolic Signature Mix cocktail bottle -> deploys Cryo DoT circle on contact!
                Vec3 sp = player.getEyePosition().add(look.scale(0.8));
                HomingProjectile bottle = new HomingProjectile(
                        ProjectileKind.DIONA_COCKTAIL, player.getUUID(), "diona", Element.CRYO,
                        sp.x, sp.y, sp.z, look.x * 0.72, Math.max(0.28, look.y * 0.65 + 0.25), look.z * 0.72,
                        scaling, 1.45, tf, 1.0f, true, 32);
                ElementalConstructAndProjectileManager.spawnProjectile(world, bottle);
                GenshinSounds.play(world, sp.x, sp.y, sp.z, SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.9f, 1.15f);
                return true;
            }
            case "rosaria" -> {
                // Drops giant Cryo Ice Lance stuck upright in ground + frost ground circle pulsing Cryo AoE!
                Vec3 pos = player.position().add(horiz.scale(3.0));
                ElementalCombatEngine.freezeWaterLayerAround(world, pos.x, pos.y, pos.z, 3);
                PersistentField spear = new PersistentField(GenshinNetworking.ZONE_ROSARIA_SPEAR_FIELD, player.getUUID(), "rosaria",
                        Element.CRYO, pos.x, pos.y, pos.z, 5.8f, ci.constellation >= 2 ? 240 : 160, 40, scaling, 1.55, tf);
                ElementalConstructAndProjectileManager.addField(world, spear, 1);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.CRYO, 5.8f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pos.add(0, 0.8, 0), 10.5, 4.2, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 2.35, tf, 2.0f, "rosaria_q_init", true, false, true, false);
                }
                return true;
            }
            case "diluc" -> {
                // Giant fiery Phoenix bird facing away from Diluc, gliding forward & knocking enemies on path with multi-hit Pyro!
                ci.infusionTicks = Math.max(ci.infusionTicks, 240);
                Vec3 sp = player.position().add(horiz.scale(1.6)).add(0, 0.6, 0);
                HomingProjectile bird = new HomingProjectile(
                        ProjectileKind.DILUC_PHOENIX, player.getUUID(), "diluc", Element.PYRO,
                        sp.x, sp.y, sp.z, horiz.x * 0.56, 0.0, horiz.z * 0.56,
                        scaling, 1.45, tf, 1.0f, true, 44);
                ElementalConstructAndProjectileManager.spawnProjectile(world, bird);
                GenshinSounds.play(world, sp.x, sp.y, sp.z, SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.0f, 1.25f);
                return true;
            }
            case "jean" -> {
                // Visible static Anemo Dandelion circle rapidly ticking Anemo + big burst heal!
                PersistentField field = new PersistentField(GenshinNetworking.ZONE_JEAN_DANDELION_FIELD, player.getUUID(), "jean",
                        Element.ANEMO, player.getX(), player.getY(), player.getZ(), 6.2f, 200, 18, scaling, 0.85, tf);
                ElementalConstructAndProjectileManager.addField(world, field, 1);
                player.heal((float) Math.max(6.0, stats.totalAtk() * 0.75 * (1.0 + stats.healingBonus())));
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.ANEMO, 6.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.4, 3.5, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, 3.65, tf, 2.0f, "jean_q_init", true, false, true, false);
                }
                return true;
            }
            case "venti" -> {
                // Dark teal-black Anemo Black Hole pulling enemies from huge 12-block radius!
                Vec3 pos = player.position().add(horiz.scale(6.8));
                PersistentField bh = new PersistentField(GenshinNetworking.ZONE_VENTI_BLACK_HOLE, player.getUUID(), "venti",
                        Element.ANEMO, pos.x, pos.y, pos.z, 5.2f, 160, 10, scaling, 0.62, tf);
                ElementalConstructAndProjectileManager.addField(world, bh, 1);
                return true;
            }
            case "klee" -> {
                data.gcsim.setStatus("klee_q_active", "klee", 200);
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 1.0, player.getZ(), Element.PYRO, 4.5f, 0.45f);
                return true;
            }
            case "eula" -> {
                // Cryo cast slash + summons reconstructing Lightfall Sword behind Eula (handle -> full blade -> massive Physical boom!)
                ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 2);
                data.eulaLightfallTicks = 140; // 7.0s
                data.eulaLightfallStacks = 1;
                data.eulaLightfallScaling = scaling;
                data.eulaLightfallTalent = tf;
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.5, player.getZ(), Element.CRYO, 5.2f, 0.5f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.2, 3.2, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 2.45, tf, 2.0f, "eula_q_cast", true, false, true, false);
                }
                return true;
            }
            case "xiangling" -> {
                // Spinning fiery Pyronado polearm disk around player (NO Guoba under her!)
                data.xianglingPyronadoTicks = ci.constellation >= 4 ? 280 : 200;
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.8, player.getZ(), Element.PYRO, 4.5f, 0.5f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(4.6, 3.0, 4.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, 1.95, tf, 1.0f, "xl_q_init", true, false, true, false);
                }
                return true;
            }
            case "xingqiu" -> {
                data.xingqiuRaincutterTicks = ci.constellation >= 2 ? 360 : 300;
                data.xingqiuSkillSwordTicks = Math.max(data.xingqiuSkillSwordTicks, data.xingqiuRaincutterTicks);
                data.xingqiuBurstWaveCount = 0;
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.8, player.getZ(), Element.HYDRO, 4.2f, 0.45f);
                return true;
            }
            case "ningguang" -> {
                // 6 rising-then-homing Star Jades + shatters active Jade Screen into 6 MORE Star Jades!
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0;
                    HomingProjectile jade = new HomingProjectile(
                            ProjectileKind.NINGGUANG_JADE, player.getUUID(), "ningguang", Element.GEO,
                            player.getX() + Math.cos(ang) * 1.1, player.getY() + 1.4, player.getZ() + Math.sin(ang) * 1.1,
                            Math.cos(ang) * 0.22, 0.44 + (i % 2) * 0.08, Math.sin(ang) * 0.22,
                            scaling, 1.15, tf, 1.0f, true, 70);
                    jade.riseTicks = 6 + (i % 3) * 2;
                    jade.speed = 1.02;
                    ElementalConstructAndProjectileManager.spawnProjectile(world, jade);
                }
                ElementalConstructAndProjectileManager.shatterNingguangJadeScreen(world, player, scaling, 1.15, tf);
                return true;
            }
            case "beidou" -> {
                data.beidouBurstTicks = 300; // 15s bouncing chain lightning!
                if (ci.constellation >= 1) {
                    GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, (float) (stats.maxHp() * 0.35), 300, "beidou");
                }
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.ELECTRO, 5.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.0, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, 1.85, tf, 4.0f, "beidou_q_init", true, false, true, false);
                }
                return true;
            }
            case "chongyun" -> {
                // Spawns 3 (4 at C6) giant Cryo claymores converging diagonally onto target point from different directions!
                LivingEntity target = findRayTarget(world, player, 14.0);
                Vec3 dst = target != null ? target.position() : player.position().add(horiz.scale(4.5));
                int swords = ci.constellation >= 6 ? 4 : 3;
                for (int i = 0; i < swords; i++) {
                    double ang = (Math.PI * 2.0 * i) / swords + 0.4;
                    double ox = Math.cos(ang) * 3.2;
                    double oz = Math.sin(ang) * 3.2;
                    double oy = 6.8 + i * 1.4;
                    int travel = 9 + i * 3;
                    HomingProjectile sw = new HomingProjectile(
                            ProjectileKind.CHONGYUN_SWORD, player.getUUID(), "chongyun", Element.CRYO,
                            dst.x + ox, dst.y + oy, dst.z + oz,
                            -ox / travel, -oy / travel, -oz / travel,
                            scaling, 1.85, tf, 1.0f, true, travel + 2);
                    sw.destX = dst.x; sw.destY = dst.y; sw.destZ = dst.z;
                    sw.hasFixedDest = true;
                    ElementalConstructAndProjectileManager.spawnProjectile(world, sw);
                }
                return true;
            }
            case "xinyan" -> {
                // Massive initial Physical shockwave (100% CRIT + Lv.3 Rave Shield at C2!) + 7 rock-concert fire pillars!
                if (ci.constellation >= 2) {
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("xinyan_c2_cr", "xinyan", false, false, Element.PHYSICAL,
                            GcsimBuffEngine.AttackKind.BURST, 4).critRate(1.0));
                    float lv3Shd = (float) Math.max(8.5, stats.totalDef() * 1.45 * tf);
                    GenshinAttachments.getAura(player).grantShield(Element.PYRO, lv3Shd, 240, "xinyan");
                    AbilityVfxEngine.playShieldDome(world, player, Element.PYRO, 2.4f);
                    AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_xinyan", "xinyan", Element.PYRO, player.getX(), player.getY(), player.getZ(),
                            true, 240, 40, scaling, 0.90 * tf));
                }
                ComputedStats qSt = ci.constellation >= 2 ? data.computeStats(ci) : stats;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.XINYAN_ROCK_FLAMES,
                        player.getX(), player.getY() + 0.1, player.getZ(), 0f, 0f, 5.8f, 1.85f, Element.PYRO.rgbColor(), 0);
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.PYRO, 5.8f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.6, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, qSt, Element.PHYSICAL,
                            scaling, 4.35, tf, 0f, "xinyan_q_phys", true, false, true, true);
                }
                return false; // Also let existing multi-hit Pyro waves execute cleanly!
            }
            case "yunjin" -> {
                // Static 4 opera flags behind Yun Jin during Q!
                data.yunjinFlagTicks = 240;
                data.yunjinFlagBonus = stats.totalDef() * 0.58 * tf;
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.GEO, 5.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, 2.45, tf, 2.0f, "yunjin_q", true, false, true, true);
                }
                return true;
            }
            case "yaoyao" -> {
                // Spawns 3 rapid-firing Yuegui rabbits around the area (NOT following her!) + Yaoyao fires homing Dendro bolts!
                data.gcsim.setStatus("yaoyao_q_active", "yaoyao", 120);
                for (int i = 0; i < 3; i++) {
                    double ang = (Math.PI * 2.0 * i) / 3.0;
                    PersistentField yue = new PersistentField(GenshinNetworking.ZONE_YAOYAO_YUEGUI, player.getUUID(), "yaoyao",
                            Element.DENDRO, player.getX() + Math.cos(ang) * 2.8, player.getY(), player.getZ() + Math.sin(ang) * 2.8,
                            1.0f, 120, 12, scaling, 0.92, tf);
                    ElementalConstructAndProjectileManager.addField(world, yue, 4);
                }
                AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.2, player.getZ(), Element.DENDRO, 5.0f, 0.5f);
                return true;
            }
            case "qiqi" -> {
                // Big visible Cryo Circle Explosion + Fortune-Preserving Talisman!
                ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 4);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.QIQI_ULT_CIRCLE,
                        player.getX(), player.getY() + 0.12, player.getZ(), 0f, 0f, 7.2f, 1.15f, Element.CRYO.rgbColor(), 0);
                AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.CRYO, 7.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.0, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, 3.65, tf, 2.0f, "qiqi_q", true, false, true, false);
                    GenshinAttachments.getAura(mob).applyQiqiTalisman(300);
                }
                return true;
            }
            case "keqing" -> {
                // Darkens atmosphere + BIGGER 10.5-block Electro ground circle + Keqing invisible & invulnerable + dense overlapping slashes!
                data.keqingUltDarkSkyTicks = 44;
                player.setInvulnerableTime(46);
                PersistentField arena = new PersistentField(GenshinNetworking.ZONE_KEQING_ULT_ARENA, player.getUUID(), "keqing",
                        Element.ELECTRO, player.getX(), player.getY(), player.getZ(), 10.5f, 39, 3, scaling, 0.58, tf);
                ElementalConstructAndProjectileManager.addField(world, arena, 1);
                return true;
            }
            case "zhongli" -> {
                // Pre-impact Geo warning circle + giant Meteor dropping from HIGH BEHIND Zhongli onto target -> massive Geo boom + Petrify!
                LivingEntity target = findRayTarget(world, player, 18.0);
                Vec3 dst = target != null ? target.position() : player.position().add(horiz.scale(6.5));
                Vec3 start = player.position().subtract(horiz.scale(5.5)).add(0, 14.5, 0);
                int fallTicks = 16;
                PersistentField warn = new PersistentField(GenshinNetworking.ZONE_ZHONGLI_METEOR_WARN, player.getUUID(), "zhongli",
                        Element.GEO, dst.x, dst.y, dst.z, 7.5f, fallTicks + 4, 20, scaling, 0.0, tf);
                ElementalConstructAndProjectileManager.addField(world, warn, 1);
                HomingProjectile meteor = new HomingProjectile(
                        ProjectileKind.ZHONGLI_METEOR, player.getUUID(), "zhongli", Element.GEO,
                        start.x, start.y, start.z,
                        (dst.x - start.x) / fallTicks, (dst.y - start.y) / fallTicks, (dst.z - start.z) / fallTicks,
                        scaling, 5.85, tf, 4.0f, true, fallTicks + 2);
                meteor.destX = dst.x; meteor.destY = dst.y; meteor.destZ = dst.z;
                meteor.hasFixedDest = true;
                ElementalConstructAndProjectileManager.spawnProjectile(world, meteor);
                return true;
            }
            case "tartaglia" -> {
                if (ci.infusionTicks > 0) {
                    // MELEE ULTIMATE: massive close Hydro slash detonation + consumes Riptide for bonus Riptide Blast!
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.TARTAGLIA_MELEE_SLASH,
                            player.getX(), player.getY() + 1.0, player.getZ(), (float) Math.toRadians(-player.getYRot()), 0f, 6.8f, 0.62f, Element.HYDRO.rgbColor(), 9);
                    AbilityVfxEngine.playBurstPillar(world, player.getX(), player.getY(), player.getZ(), Element.HYDRO, 6.8f, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.0, 4.0, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                scaling, 5.45, tf, 2.0f, "tartaglia_melee_q", true, false, true, false);
                        AuraState a = GenshinAttachments.getAura(mob);
                        if (a.consumeRiptide()) {
                            ElementalCombatEngine.syncEntityAura(world, mob, a);
                            AbilityVfxEngine.playShockwave(world, mob.getX(), mob.getY() + 0.6, mob.getZ(), Element.HYDRO, 4.5f, 0.45f);
                            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                    scaling, 2.15, tf, 1.0f, "tartaglia_riptide_blast", true, false, true, false);
                        }
                    }
                    if (ci.constellation >= 6) {
                        ci.skillCooldownTicks = 0;
                        data.tartagliaMeleeTicks = 0;
                        GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.4, player.getZ(),
                                "★ C6: MELEE STANCE CD RESET!", Element.HYDRO.argbColor(), true, true);
                    }
                } else {
                    // BOW ULTIMATE: ranged Hydro arrow exploding in huge Hydro AoE + applies Riptide + refunds 20 Energy!
                    Vec3 sp = player.getEyePosition().add(look.scale(0.9));
                    HomingProjectile arrow = new HomingProjectile(
                            ProjectileKind.TARTAGLIA_BOW_ULT, player.getUUID(), "tartaglia", Element.HYDRO,
                            sp.x, sp.y, sp.z, look.x * 1.35, look.y * 1.35, look.z * 1.35,
                            scaling, 4.25, tf, 2.0f, true, 36);
                    arrow.speed = 1.40;
                    LivingEntity target = findRayTarget(world, player, 24.0);
                    if (target != null) arrow.targetEntityId = target.getId();
                    ElementalConstructAndProjectileManager.spawnProjectile(world, arrow);
                }
                return true;
            }
            case "ganyu" -> {
                // Sends Sacred Cryo Pearl high overhead -> summons big 10-block Cryo circle dropping AoE Cryo icicle shards!
                Vec3 center = player.position().add(horiz.scale(3.0));
                ElementalCombatEngine.freezeWaterLayerAround(world, center.x, center.y, center.z, 4);
                PersistentField domain = new PersistentField(GenshinNetworking.ZONE_GANYU_CRYO_DOMAIN, player.getUUID(), "ganyu",
                        Element.CRYO, center.x, center.y, center.z, 10.0f, 300, 12, scaling, 1.05, tf);
                ElementalConstructAndProjectileManager.addField(world, domain, 1);
                return true;
            }
            case "neuvillette" -> {
                // Also spawns 6 Sourcewater Droplets on ground!
                for (int i = 0; i < 6; i++) {
                    double a = (Math.PI * 2.0 * i) / 6.0;
                    ElementalConstructAndProjectileManager.spawnPickup(world, PickupKind.SOURCEWATER_DROPLET,
                            player.getUUID(), player.getX() + Math.cos(a) * 3.8, player.getY() + 0.25, player.getZ() + Math.sin(a) * 3.8, 300);
                }
                return false;
            }
            default -> {
                return CharacterKitSpecialExecutorPart2.tryCustomBurst(world, player, data, ci, def, stats, holdBurst);
            }
        }
    }

    // ==================== 4. PER-TICK & PLUNGE SPECIAL EFFECTS ====================

    public static void tickPlayerSpecialEffects(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        // 1. Fischl Q Oz-Bird form: 2x speed forced forward + Electro contact damage -> summons Oz when done!
        if (data.fischlOzBirdTicks > 0) {
            Vec3 look = player.getLookAngle();
            Vec3 h = new Vec3(look.x, 0, look.z);
            if (h.lengthSqr() > 1e-4) h = h.normalize();
            player.setDeltaMovement(h.x * 0.72, player.getDeltaMovement().y, h.z * 0.72);
            player.syncVelocity = true;
            world.sendParticles(new DustParticleOptions(Element.ELECTRO.rgbColor(), 1.6f),
                    player.getX(), player.getY() + 1.0, player.getZ(), 5, 0.5, 0.5, 0.5, 0.04);
            CharacterInstance fischl = data.roster.get("fischl");
            if (fischl != null && data.fischlOzBirdTicks % 5 == 0) {
                ComputedStats st = data.computeStats(fischl);
                double sc = fischl.def().extractScalingValue(st, fischl.level);
                double tf = CharacterDef.talentLevelFactor(fischl.effectiveBurstTalent());
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(2.6),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, fischl, st, Element.ELECTRO,
                            sc, 1.95, tf, 2.0f, "fischl_bird_" + mob.getId(), false, false, true, false);
                }
            }
            if (data.fischlOzBirdTicks == 1 && fischl != null) {
                ComputedStats st = data.computeStats(fischl);
                PersistentField oz = new PersistentField(GenshinNetworking.ZONE_FISCHL_OZ, player.getUUID(), "fischl",
                        Element.ELECTRO, player.getX(), player.getY(), player.getZ(), 1.2f, 200, 20,
                        fischl.def().extractScalingValue(st, fischl.level), 1.15,
                        CharacterDef.talentLevelFactor(fischl.effectiveSkillTalent()));
                ElementalConstructAndProjectileManager.addField(world, oz, 1);
            }
        }

        // 2. Eula Q Lightfall Sword countdown -> massive Physical AoE detonation!
        if (data.eulaLightfallTicks > 0) {
            data.eulaLightfallTicks--;
            if (data.eulaLightfallTicks == 0) {
                detonateEulaLightfallSword(world, player, data);
            }
        }

        // 3. Xiangling Q Pyronado spinning Pyro polearm disk around player (NO Guoba under her!)
        if (data.xianglingPyronadoTicks > 0 && data.xianglingPyronadoTicks % 14 == 0 && data.isInParty("xiangling")) {
            CharacterInstance xl = data.roster.get("xiangling");
            if (xl != null) {
                ComputedStats st = data.computeStats(xl);
                double sc = xl.def().extractScalingValue(st, xl.level);
                double tf = CharacterDef.talentLevelFactor(xl.effectiveBurstTalent());
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.1, 2.2, 4.1),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, xl, st, Element.PYRO,
                            sc, 1.55, tf, 1.0f, "xl_pyronado_" + (data.xianglingPyronadoTicks / 14), true, false, true, false);
                }
            }
        }

        // 4. Qiqi E Herald of Frost: static Cryo orb spinning fast ONLY during each tick!
        if (data.qiqiHeraldTicks > 0 && data.qiqiHeraldTicks % 40 == 0 && data.isInParty("qiqi")) {
            data.qiqiHeraldSpinTicks = 12;
            CharacterInstance qiqi = data.roster.get("qiqi");
            if (qiqi != null) {
                ComputedStats st = data.computeStats(qiqi);
                double sc = qiqi.def().extractScalingValue(st, qiqi.level);
                double tf = CharacterDef.talentLevelFactor(qiqi.effectiveSkillTalent());
                ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 2);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.4, 2.2, 3.4),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, qiqi, st, Element.CRYO,
                            sc, 0.85, tf, 1.0f, "qiqi_e_tick", true, false, false, false);
                }
                float heal = (float) Math.max(1.5, st.totalAtk() * 0.24 * (1.0 + st.healingBonus()));
                player.heal(heal);
                if (data.getActiveCharacter() != null && !data.getActiveCharacter().ko) {
                    data.getActiveCharacter().currentHp = player.getHealth();
                }
                PartyManager.syncToClient(player);
            }
        }

        // 5. Pyro Traveler E off-field Natlan spiked ring periodic Pyro strikes!
        if (data.pyroMcRingTicks > 0 && data.pyroMcRingTicks % 32 == 0 && data.isInParty("traveler_pyro")) {
            CharacterInstance pmc = data.roster.get("traveler_pyro");
            if (pmc != null) {
                ComputedStats st = data.computeStats(pmc);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.4, 2.5, 4.4),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, pmc, st, Element.PYRO,
                            pmc.def().extractScalingValue(st, pmc.level), 0.95,
                            CharacterDef.talentLevelFactor(pmc.effectiveSkillTalent()), 1.0f, "pyro_mc_ring", true, false, false, false);
                }
            }
        }

        // 6. Mona Illusory Torrent sprint: applies Hydro (NO damage!) to nearby enemies WHILE sprinting + periodically summons 2s E phantom!
        CharacterInstance act = data.getActiveCharacter();
        if (act != null && "mona".equals(act.characterId) && data.activeSprintTicks > 0) {
            if (world.getGameTime() % 6 == 0) {
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.0, 2.0, 3.0),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    if (!ma.hasAura(Element.HYDRO)) {
                        ElementalCombatEngine.applyExternalElement(world, mob, player, Element.HYDRO, 1.0f, act.level, "mona_sprint_wet");
                    }
                }
            }
            if (data.monaSprintPhantomCdTicks <= 0) {
                data.monaSprintPhantomCdTicks = 45;
                ComputedStats st = data.computeStats(act);
                PersistentField mini = new PersistentField(GenshinNetworking.ZONE_MONA_PHANTOM, player.getUUID(), "mona",
                        Element.HYDRO, player.getX(), player.getY(), player.getZ(), 3.6f, 40, 20,
                        act.def().extractScalingValue(st, act.level), 0.55,
                        CharacterDef.talentLevelFactor(act.effectiveSkillTalent()));
                ElementalConstructAndProjectileManager.addField(world, mini, 1);
            }
        }

        // 7. Clear Beidou / Yun Jin / Candace hold-only shield immediately when no longer holding E!
        if (data.counterHoldImmortalTicks <= 0) {
            AuraState pa = GenshinAttachments.getAuraIfPresent(player);
            if (pa != null && pa.hasShield()
                    && ("beidou".equals(pa.getShieldOwnerCharId())
                    || "yunjin".equals(pa.getShieldOwnerCharId())
                    || "candace".equals(pa.getShieldOwnerCharId()))) {
                // Keep Beidou C1 burst shield intact if burst is active!
                if (!("beidou".equals(pa.getShieldOwnerCharId()) && data.beidouBurstTicks > 0)) {
                    pa.clearShield();
                    PartyManager.syncToClient(player);
                }
            }
        }

        // 8. Tick all Part 2 regional special states (Yelan, Sayu, Kirara, Mizuki, Cyno, Neuvillette, Dehya, Chasca, Mavuika, Sandrone, Vesna, etc.)!
        CharacterKitSpecialExecutorPart2.tickAll(world, player, data);
    }

    /** Xiao Plunge during Q: big teal Anemo circle + outward diagonally-pointing translucent Anemo polearms + C6 E reset! */
    public static void onXiaoPlungeImpact(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                          CharacterInstance ci, List<LivingEntity> hitMobs) {
        if (ci == null || !"xiao".equals(ci.characterId) || ci.infusionTicks <= 0) return;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.XIAO_PLUNGE_SPEARS,
                player.getX(), player.getY() + 0.1, player.getZ(), 0f, 0f, 5.8f, 1.05f, Element.ANEMO.rgbColor(), 0);
        if (ci.constellation >= 6 && hitMobs.size() >= 2) {
            int maxChg = SkillKitRules.maxSkillCharges("xiao", ci.constellation);
            ci.skillCharges = Math.min(maxChg, ci.skillCharges + 1);
            ci.skillCooldownTicks = 0;
            data.xiaoC6FreeSkillTicks = 25;
            GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                    "★ C6 CONQUEROR OF EVIL: E RESET!", Element.ANEMO.argbColor(), true, true);
        }
    }

    private static void detonateEulaLightfallSword(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        CharacterInstance eula = data.roster.get("eula");
        int stacks = data.eulaLightfallStacks;
        double sc = data.eulaLightfallScaling;
        double tf = data.eulaLightfallTalent;
        data.eulaLightfallTicks = 0;
        data.eulaLightfallStacks = 0;
        if (eula == null) return;
        ComputedStats st = data.computeStats(eula);
        double totalMv = 4.65 + stacks * 0.92;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.EULA_LIGHTFALL_BOOM,
                player.getX(), player.getY() + 0.15, player.getZ(), 0f, 0f, 8.2f, 0.85f, 0x99E8FF, stacks);
        GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 0.72f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(8.5, 4.5, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, eula, st, Element.PHYSICAL,
                    sc > 0 ? sc : eula.def().extractScalingValue(st, eula.level), totalMv, tf, 0f,
                    "eula_lightfall_boom", true, false, true, true);
        }
        GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.4, player.getZ(),
                "★ LIGHTFALL SWORD (" + stacks + " Stacks)!", 0xFFAAE8FF, true, true);
        PartyManager.syncToClient(player);
    }

    private static final java.util.Map<java.util.UUID, Long> HYDRO_MC_LAST_DEWDROP_TICK =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static void fireHydroMcDewdrop(ServerLevel world, ServerPlayer player, CharacterInstance ci,
                                           ComputedStats stats, double scaling, double mv, double tf, int maxBounces) {
        Vec3 sp = player.getEyePosition().add(player.getLookAngle().scale(0.9)).add(0, -0.1, 0);
        Vec3 dir = player.getLookAngle();
        HomingProjectile ball = new HomingProjectile(
                ProjectileKind.HYDRO_MC_DEWDROP, player.getUUID(), "traveler_hydro", Element.HYDRO,
                sp.x, sp.y, sp.z, dir.x * 1.15, dir.y * 1.15, dir.z * 1.15,
                scaling, mv, tf, 1.0f, false, 60);
        ball.bouncesLeft = Math.max(0, maxBounces);
        ball.speed = 1.15;
        LivingEntity aimTarget = findRayTarget(world, player, 18.0);
        if (aimTarget != null) ball.targetEntityId = aimTarget.getId();
        ElementalConstructAndProjectileManager.spawnProjectile(world, ball);
        GenshinSounds.play(world, sp.x, sp.y, sp.z, SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 0.45f, 1.65f);
    }

    /** Razor Q Wolf Within: fires an Electro wolf-claw cleave on EVERY hit target of EVERY Razor attack (NA/CA/Spin/Plunge/Skill)! */
    public static void triggerRazorWolfOnHits(ServerLevel world, ServerPlayer player,
                                              CharacterInstance razorCi, ComputedStats razorStats,
                                              List<LivingEntity> hitTargets) {
        if (razorCi == null || razorStats == null || hitTargets == null || hitTargets.isEmpty()) return;
        double physAmp = 1.0 + Math.max(0.0, razorStats.dmgBonusFor(Element.PHYSICAL, false, false));
        double wolfScaling = razorCi.def().extractScalingValue(razorStats, razorCi.level) * physAmp;
        double tf = CharacterDef.talentLevelFactor(razorCi.effectiveBurstTalent());
        Vec3 wolfOrigin = player.position().add(0, 1.55, 0);
        for (LivingEntity mob : hitTargets) {
            if (mob == null || !mob.isAlive()) continue;
            ElementalCombatEngine.dealElementalHit(world, player, mob, razorCi, razorStats, Element.ELECTRO,
                    wolfScaling, 0.58, tf, 1.0f, "razor_wolf_within_" + mob.getId(), true, false, true, false);
            broadcastChainLightning(world, wolfOrigin, mob.position().add(0, mob.getBbHeight() * 0.55, 0), Element.ELECTRO.rgbColor());
        }
    }

    public static void broadcastChainLightning(ServerLevel world, Vec3 from, Vec3 to, int rgb) {
        Vec3 diff = to.subtract(from);
        float yaw = (float) Math.atan2(-diff.x, diff.z);
        float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CHAIN_LIGHTNING_ARC,
                from.x, from.y, from.z, yaw, pitch, (float) Math.max(0.8, diff.length()), 0.28f, rgb, 0);
    }

    private static LivingEntity findRayTarget(ServerLevel world, ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        return world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))
                .stream()
                .filter(e -> {
                    Vec3 to = e.position().add(0, e.getBbHeight() * 0.55, 0).subtract(eye);
                    return to.length() <= range && (to.length() < 2.2 || to.normalize().dot(look) >= 0.84);
                })
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                .orElse(null);
    }

    private static void grantSkillParticles(PlayerGenshinData data, CharacterInstance caster, float energy) {
        if (data == null || caster == null) return;
        caster.addEnergy(energy * 2.4f, 1.0);
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && !m.ko && m != caster) {
                m.addEnergy(energy * (m.def().element() == caster.def().element() ? 1.5f : 0.85f), 1.0);
            }
        }
    }
}
