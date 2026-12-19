package com.genshincraft.character;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Iterator;
import java.util.List;

/**
 * Composable Genshin Ability Engine supporting ALL 104 Playable Characters!
 * Dispatches Normal/Charged combos, all 10 SkillStyle archetypes, all 5 BurstStyle archetypes,
 * off-field turrets/rings/zones/coordinated attacks, shields, heals, RES shreds, and A1/A4 passives.
 */
public final class AbilityExecutor {
    private AbilityExecutor() {}

    public static void performNormalAttack(ServerPlayerEntity player, boolean charged) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.normalAttackCooldownTicks > 0) return;

        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);
        ServerWorld world = player.getServerWorld();

        data.normalComboStep = (data.normalComboStep + 1) % 4;
        data.comboResetTicks = 35;
        data.normalAttackCooldownTicks = charged ? 13 : switch (def.weaponType()) {
            case CLAYMORE -> 11;
            case SWORD, POLEARM -> 7;
            case BOW, CATALYST -> 8;
        };

        Element attackElement;
        if (def.weaponType() == WeaponType.CATALYST) {
            attackElement = def.element();
        } else if (def.weaponType() == WeaponType.BOW && (charged || ci.infusionTicks > 0)) {
            attackElement = def.element();
        } else if (ci.infusionTicks > 0) {
            attackElement = def.element();
        } else {
            attackElement = Element.PHYSICAL;
        }

        // Chasca A1: converts infused shots to teammates' Pyro/Hydro/Cryo/Electro elements!
        if ("chasca".equals(ci.characterId) && ci.infusionTicks > 0) {
            List<Element> pech = data.getPartyElements().stream()
                    .filter(e -> e == Element.PYRO || e == Element.HYDRO || e == Element.CRYO || e == Element.ELECTRO)
                    .toList();
            if (!pech.isEmpty()) {
                attackElement = pech.get(data.normalComboStep % pech.size());
            }
        }

        double scaling = def.extractScalingValue(stats);
        double mv = charged ? def.chargedMultiplier() : def.normalMultiplier() * (1.0 + data.normalComboStep * 0.08);
        double talentFactor = CharacterDef.talentLevelFactor(ci.normalTalent);
        List<LivingEntity> targets = findTargetsInFront(world, player, def.weaponType().attackReach(), def.weaponType().isRanged());

        if (def.weaponType().isRanged()) {
            spawnRangedBeam(world, player, targets.isEmpty() ? null : targets.get(0), attackElement);
        } else {
            Vec3d look = player.getRotationVec(1.0f);
            world.spawnParticles(ParticleTypes.SWEEP_ATTACK,
                    player.getX() + look.x * 1.8, player.getEyeY() - 0.3, player.getZ() + look.z * 1.8,
                    1, 0, 0, 0, 0);
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                def.weaponType().isRanged() ? SoundEvents.ENTITY_ARROW_SHOOT : SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
                SoundCategory.PLAYERS, 0.7f, 1.0f + data.normalComboStep * 0.08f);

        for (LivingEntity target : targets) {
            ElementalCombatEngine.dealElementalHit(
                    world, player, target, ci, stats,
                    attackElement, scaling, mv, talentFactor,
                    attackElement == Element.PHYSICAL ? 0f : 1.0f,
                    ci.characterId + "_na", false, true, false, def.weaponType().isBlunt()
            );

            // Signature Normal-Attack Passive/Stance Hooks
            if ("raiden".equals(ci.characterId) && ci.infusionTicks > 0) {
                for (int i = 0; i < 4; i++) data.getPartyCharacter(i).addEnergy(2.5f, 1.0);
            }
            if (("noelle".equals(ci.characterId) && GenshinAttachments.getAura(player).hasShield())
                    || "jean".equals(ci.characterId)
                    || ("kokomi".equals(ci.characterId) && ci.infusionTicks > 0)) {
                float healAmt = (float) (1.1 + scaling * 0.10) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, healAmt, false);
            }
            if ("traveler_anemo".equals(ci.characterId) && data.normalComboStep == 3 && ci.hasA1Passive()) {
                ElementalCombatEngine.dealElementalHit(world, player, target, ci, stats,
                        Element.ANEMO, scaling, 1.10, talentFactor, 1.0f,
                        "traveler_windblade", true, false, false, false);
            }

            // Generic Coordinated Off-Field Bursts (Xingqiu, Yelan, Beidou, Thoma, Yun Jin, Candace, Raiden Eye, Traveler Electro!)
            triggerCoordinatedNormalAttacks(world, player, data, target);

            if (def.weaponType() == WeaponType.BOW) break;
        }

        if (!targets.isEmpty()) {
            PartyManager.grantElementalParticles(player, Element.PHYSICAL, 1);
            PartyManager.syncToClient(player);
        }
    }

    private static void triggerCoordinatedNormalAttacks(ServerWorld world, ServerPlayerEntity player,
                                                        PlayerGenshinData data, LivingEntity target) {
        if (data.raidenEyeTicks > 0 && data.roster.containsKey("raiden")) {
            CharacterInstance r = data.roster.get("raiden");
            ComputedStats st = data.computeStats(r);
            ElementalCombatEngine.dealElementalHit(world, player, target, r, st,
                    Element.ELECTRO, r.def().extractScalingValue(st), 0.90,
                    CharacterDef.talentLevelFactor(r.effectiveSkillTalent()), 1.0f,
                    "raiden_eye", false, false, false, false);
        }
        // Any active coordinated-burst deployable (Xingqiu, Yelan, Beidou, Thoma, Yun Jin, Candace, Traveler Electro)
        for (PlayerGenshinData.ActiveDeployable dep : data.deployables) {
            if ("coordinated".equals(dep.kind)) {
                CharacterInstance owner = data.roster.get(dep.ownerCharId);
                if (owner == null) continue;
                ComputedStats st = data.computeStats(owner);
                ElementalCombatEngine.dealElementalHit(world, player, target, owner, st,
                        dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                        dep.ownerCharId + "_coord", false, false, true, false);
            }
        }
    }

    public static void castElementalSkill(ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();

        if (ci.skillCooldownTicks > 0) {
            player.sendMessage(Text.literal(def.skillName() + " on cooldown (" + String.format("%.1fs", ci.skillCooldownTicks / 20.0) + ")")
                    .styled(s -> s.withColor(0xFFAA66)), true);
            return;
        }

        ComputedStats stats = data.computeStats(ci);
        ServerWorld world = player.getServerWorld();
        double scaling = def.extractScalingValue(stats);
        double talentFactor = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
        Element el = def.element();
        Vec3d pos = player.getPos();
        Vec3d look = player.getRotationVec(1.0f);

        int cd = def.skillCooldownTicks();
        if (data.barbaraLoopTicks > 0) cd = (int) (cd * 0.85);
        if ("bennett".equals(ci.characterId)) {
            if (ci.hasA1Passive()) cd = (int) (cd * 0.80);
            if (ci.hasA4Passive() && data.bennettFieldTicks > 0) cd = (int) (cd * 0.50);
        }
        ci.skillCooldownTicks = Math.max(20, cd);

        List<LivingEntity> aoeTargets = world.getEntitiesByClass(LivingEntity.class,
                player.getBoundingBox().expand(6.5, 3.0, 6.5),
                e -> e.isAlive() && !(e instanceof ServerPlayerEntity));

        switch (def.skillStyle()) {
            case VORTEX_PULL -> {
                Vec3d center = pos.add(look.multiply(3.0));
                double radius = 7.5;
                List<LivingEntity> pulled = world.getEntitiesByClass(LivingEntity.class,
                        Box.of(center, radius * 2, 6.0, radius * 2),
                        e -> e.isAlive() && !(e instanceof ServerPlayerEntity));
                for (LivingEntity mob : pulled) {
                    Vec3d toCenter = center.subtract(mob.getPos()).multiply(0.42);
                    mob.addVelocity(toCenter.x, 0.28, toCenter.z);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, false);
                }
                if ("kazuha".equals(ci.characterId) || "venti".equals(ci.characterId)) {
                    player.addVelocity(0, 0.65, 0);
                    player.velocityModified = true;
                }
                ElementalCombatEngine.spawnElementParticles(world, center.x, center.y + 1.0, center.z, el, 24);
            }
            case DASH_STRIKE -> {
                player.addVelocity(look.x * 1.05, 0.18, look.z * 1.05);
                player.velocityModified = true;
                if ("keqing".equals(ci.characterId)) ci.infusionTicks = 160;
                Box path = player.getBoundingBox().expand(7.5, 3.5, 7.5);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, path,
                        e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    if ("xilonen".equals(ci.characterId)) {
                        AuraState mobAura = GenshinAttachments.getAura(mob);
                        for (Element pech : new Element[]{Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.GEO}) {
                            mobAura.applyResShred(pech, 0.24, 300);
                        }
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, def.skillGaugeUnits(),
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                }
            }
            case OFF_FIELD_TURRET -> {
                Vec3d turPos = pos.add(look.multiply(2.5)).add(0, 1.2, 0);
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "turret_" + ci.characterId, ci.characterId, el, turPos.x, turPos.y, turPos.z,
                        "furina".equals(ci.characterId), 280, 28, scaling, 1.25 * talentFactor));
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
                }
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        heals ? "heal_ring_" + ci.characterId : "ring_" + ci.characterId,
                        ci.characterId, el, pos.x, pos.y, pos.z,
                        true, 300, 36, scaling, (heals ? 0.85 : 1.45) * talentFactor));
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
                float shieldBase = (float) (6.5 + scaling * 0.85 * talentFactor);
                if ("zhongli".equals(ci.characterId)) {
                    shieldBase *= 1.35f;
                    // Zhongli Jade Shield shreds 20% ALL RES nearby!
                    for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class,
                            player.getBoundingBox().expand(9.0, 4.0, 9.0),
                            e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        for (Element allEl : Element.values()) ma.applyResShred(allEl, 0.20, 320);
                    }
                }
                GenshinAttachments.getAura(player).grantShield(el, shieldBase, 300);
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, true);
                }
            }
            case INFUSION_ENTER -> {
                ci.infusionTicks = 200; // 10s Elemental Infusion stance!
                if ("hu_tao".equals(ci.characterId) && player.getHealth() > 6f) {
                    player.setHealth(Math.max(4f, player.getHealth() * 0.78f));
                }
                List<LivingEntity> front = findTargetsInFront(world, player, 6.0, def.weaponType().isRanged());
                for (LivingEntity mob : front) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                }
            }
            case MARK_CHAIN -> {
                if ("raiden".equals(ci.characterId)) data.raidenEyeTicks = 500;
                Box wide = player.getBoundingBox().expand(10.0, 4.0, 10.0);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, wide,
                        e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    if ("nahida".equals(ci.characterId)) GenshinAttachments.getAura(mob).applySeedOfSkandha(400);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
            }
            case RANGED_SHOT -> {
                List<LivingEntity> line = findTargetsInFront(world, player, 16.0, true);
                spawnRangedBeam(world, player, line.isEmpty() ? null : line.get(0), el);
                for (LivingEntity mob : line) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
                if ("navia".equals(ci.characterId) && ci.hasA1Passive()) ci.infusionTicks = 100;
            }
            case TEAM_BUFF_HEAL -> {
                float healAmt = (float) (3.0 + stats.maxHp() * 0.14) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, healAmt, false);
                world.spawnParticles(ParticleTypes.HEART, pos.x, pos.y + 1.4, pos.z, 8, 0.8, 0.4, 0.8, 0.02);
                for (LivingEntity mob : aoeTargets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 1.5f,
                            ci.characterId + "_e", true, false, false, false);
                }
            }
            case CLEAVE -> {
                if ("ayaka".equals(ci.characterId) || "chongyun".equals(ci.characterId)) ci.infusionTicks = 160;
                // Kaveh instantly ruptures nearby Dendro Cores!
                if ("kaveh".equals(ci.characterId)) {
                    for (DendroCoreEntity core : world.getEntitiesByClass(DendroCoreEntity.class,
                            player.getBoundingBox().expand(10.0), DendroCoreEntity::isAlive)) {
                        core.triggerBurgeon(world, player, ci.level, stats.em(), 0.45);
                    }
                }
                List<LivingEntity> front = findTargetsInFront(world, player, 6.0, false);
                for (LivingEntity mob : front) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.skillMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_e", true, false, false, def.weaponType().isBlunt());
                    if ("kaeya".equals(ci.characterId) && ci.hasA1Passive()) {
                        PartyManager.healCharacter(player, ci, (float) (scaling * 0.18), false);
                    }
                }
            }
        }

        PartyManager.grantElementalParticles(player, el, def.skillParticles());
        ElementalCombatEngine.spawnElementParticles(world, pos.x, pos.y + 1.0, pos.z, el, 18);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_EVOKER_CAST_SPELL, SoundCategory.PLAYERS, 0.85f, 1.25f);
        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z, def.skillName(), el.argbColor(), false, true);
        PartyManager.syncToClient(player);
    }

    public static void castElementalBurst(ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci.ko) return;
        CharacterDef def = ci.def();

        if (ci.burstCooldownTicks > 0) {
            player.sendMessage(Text.literal(def.burstName() + " on cooldown (" + String.format("%.1fs", ci.burstCooldownTicks / 20.0) + ")")
                    .styled(s -> s.withColor(0xFFAA66)), true);
            return;
        }
        if (ci.currentEnergy < def.burstEnergyCost()) {
            player.sendMessage(Text.literal(def.burstName() + " needs Energy ("
                    + (int) ci.currentEnergy + "/" + def.burstEnergyCost() + ")")
                    .styled(s -> s.withColor(0xFFCC55)), true);
            return;
        }

        ci.currentEnergy = 0f;
        ci.burstCooldownTicks = def.burstCooldownTicks();
        ComputedStats stats = data.computeStats(ci);
        ServerWorld world = player.getServerWorld();
        double scaling = def.extractScalingValue(stats);
        double talentFactor = CharacterDef.talentLevelFactor(ci.effectiveBurstTalent());
        Element el = def.element();
        Vec3d pos = player.getPos();
        Vec3d look = player.getRotationVec(1.0f);

        // The Exile 4pc bonus: restores +6 Energy to all allies!
        if (stats.hasFourPiece(ArtifactSet.THE_EXILE)) {
            for (int i = 0; i < 4; i++) {
                CharacterInstance ally = data.getPartyCharacter(i);
                if (ally != ci) ally.addEnergy(6.0f, 1.0);
            }
        }

        Box burstBox = player.getBoundingBox().expand(9.0, 4.5, 9.0);
        List<LivingEntity> targets = world.getEntitiesByClass(LivingEntity.class, burstBox,
                e -> e.isAlive() && !(e instanceof ServerPlayerEntity));

        switch (def.burstStyle()) {
            case NUKE_AOE -> {
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.burstMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, def.weaponType().isBlunt());
                    if ("zhongli".equals(ci.characterId)) {
                        GenshinAttachments.getAura(mob).applyFrozen(2.5f); // Petrify lock!
                    }
                }
                if ("hu_tao".equals(ci.characterId) || "arlecchino".equals(ci.characterId)) {
                    PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * 0.35), false);
                }
                if ("fischl".equals(ci.characterId)) {
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_fischl", "fischl", Element.ELECTRO, pos.x + look.x * 2.5, pos.y + 1.5, pos.z + look.z * 2.5,
                            false, 240, 24, scaling, 1.35 * talentFactor));
                }
                world.spawnParticles(ParticleTypes.EXPLOSION, pos.x, pos.y + 1.0, pos.z, 3, 2.0, 0.8, 2.0, 0.05);
            }
            case INFUSION_STANCE -> {
                ci.infusionTicks = 240; // 12s Elemental Infusion stance!
                if ("mavuika".equals(ci.characterId)) data.mavuikaBuffTicks = 200;
                ComputedStats infused = data.computeStats(ci);
                double infScale = def.extractScalingValue(infused);
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, infused, el,
                            infScale, def.burstMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, def.weaponType().isBlunt());
                }
            }
            case COORDINATED_STRIKES -> {
                replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                        "coordinated", ci.characterId, el, pos.x, pos.y, pos.z,
                        true, 300, 9999, scaling, 1.25 * talentFactor));
                if ("beidou".equals(ci.characterId) || "thoma".equals(ci.characterId)) {
                    GenshinAttachments.getAura(player).grantShield(el, (float) (5.0 + stats.maxHp() * 0.22), 300);
                }
                for (LivingEntity mob : targets) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, 1.90, talentFactor, 1.0f,
                            ci.characterId + "_q_init", true, false, true, false);
                }
            }
            case ORBIT_PULSE_ZONE -> {
                boolean follows = "xiangling".equals(ci.characterId) || "kaeya".equals(ci.characterId);
                Vec3d center = follows ? pos : pos.add(look.multiply(3.5));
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
                if ("bennett".equals(ci.characterId) || "iansan".equals(ci.characterId)) {
                    data.bennettFieldTicks = 240;
                    data.bennettBaseAtkBuff = stats.baseAtk() * (ci.constellation >= 1 ? 0.45 : 0.35);
                }
                if ("furina".equals(ci.characterId)) {
                    data.furinaBurstTicks = 300;
                    data.furinaHasC1 = ci.constellation >= 1;
                }
                if ("nahida".equals(ci.characterId)) {
                    data.nahidaShrineTicks = 300;
                    data.nahidaEmShare = Math.min(200.0, stats.em() * 0.25 + 60.0);
                }
                // Full-party heal &/or HoT field for healers/supports
                float burstHeal = (float) (6.5 + stats.maxHp() * 0.30 * talentFactor) * (float) (1.0 + stats.healingBonus());
                if (def.role() == CharacterRole.HEALER_SUPPORT || "bennett".equals(ci.characterId) || "xilonen".equals(ci.characterId)) {
                    PartyManager.healEntireParty(player, burstHeal, false);
                    replaceDeployable(data, new PlayerGenshinData.ActiveDeployable(
                            "heal_pulse_" + ci.characterId, ci.characterId, el, pos.x, pos.y, pos.z,
                            true, 200, 40, stats.maxHp(), 0.08));
                    world.spawnParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, 14, 1.4, 0.7, 1.4, 0.04);
                }
                for (LivingEntity mob : targets) {
                    if ("nahida".equals(ci.characterId)) GenshinAttachments.getAura(mob).applySeedOfSkandha(400);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, def.burstMultiplier(), talentFactor, 2.0f,
                            ci.characterId + "_q", true, false, true, false);
                }
            }
        }

        ElementalCombatEngine.spawnElementParticles(world, pos.x, pos.y + 1.2, pos.z, el, 36);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.45f, 1.6f);
        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "★ " + def.burstName().toUpperCase() + " ★", el.argbColor(), true, true);
        PartyManager.syncToClient(player);
    }

    public static void tickDeployables(ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.deployables.isEmpty()) return;
        ServerWorld world = player.getServerWorld();

        Iterator<PlayerGenshinData.ActiveDeployable> it = data.deployables.iterator();
        while (it.hasNext()) {
            PlayerGenshinData.ActiveDeployable dep = it.next();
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

            if (dep.remainingTicks % 6 == 0) {
                ElementalCombatEngine.spawnElementParticles(world, dep.x, dep.y + 0.8, dep.z, dep.element, 4);
            }

            dep.tickAccum++;
            if (dep.tickAccum < dep.intervalTicks) continue;
            dep.tickAccum = 0;

            CharacterInstance owner = data.roster.get(dep.ownerCharId);
            if (owner == null) continue;
            ComputedStats ownerStats = data.computeStats(owner);

            if (dep.kind.startsWith("heal_pulse_")) {
                PartyManager.healCharacter(player, data.getActiveCharacter(),
                        (float) (2.0 + dep.powerStat * dep.multiplier), false);
                world.spawnParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.4, player.getZ(), 3, 0.4, 0.3, 0.4, 0.02);
            } else if (dep.kind.startsWith("heal_ring_")) {
                PartyManager.healCharacter(player, data.getActiveCharacter(),
                        (float) (1.6 + ownerStats.maxHp() * 0.06), false);
                Box box = Box.of(new Vec3d(dep.x, dep.y, dep.z), 7.5, 4.0, 7.5);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, true, false, false, false);
                }
                PartyManager.grantElementalParticles(player, dep.element, 1);
            } else if (dep.kind.startsWith("turret_")) {
                Box box = Box.of(new Vec3d(dep.x, dep.y, dep.z), 24.0, 10.0, 24.0);
                List<LivingEntity> mobs = world.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof ServerPlayerEntity));
                LivingEntity nearest = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity m : mobs) {
                    double d = m.squaredDistanceTo(dep.x, dep.y, dep.z);
                    if (d < best) { best = d; nearest = m; }
                }
                if (nearest != null) {
                    ElementalCombatEngine.dealElementalHit(world, player, nearest, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, false, false, false, false);
                    PartyManager.grantElementalParticles(player, dep.element, 1);
                }
            } else {
                // Orbiting ring or pulsing zone (Pyronado, Glacial Waltz, Wind's Grand Ode, Kazuha Slash, etc.)
                Box box = Box.of(new Vec3d(dep.x, dep.y, dep.z), 9.5, 4.5, 9.5);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, owner, ownerStats,
                            dep.element, dep.powerStat, dep.multiplier, 1.0, 1.0f,
                            dep.kind, "xiangling".equals(dep.ownerCharId), false, true, false);
                }
            }
        }
    }

    private static void replaceDeployable(PlayerGenshinData data, PlayerGenshinData.ActiveDeployable fresh) {
        data.deployables.removeIf(d -> d.kind.equals(fresh.kind) && d.ownerCharId.equals(fresh.ownerCharId));
        data.deployables.add(fresh);
    }

    private static List<LivingEntity> findTargetsInFront(ServerWorld world, ServerPlayerEntity player, double reach, boolean ranged) {
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0f);
        Box search = player.getBoundingBox().expand(reach);
        double minDot = ranged ? 0.88 : 0.35;
        return world.getEntitiesByClass(LivingEntity.class, search, mob -> {
            if (!mob.isAlive() || mob == player || mob instanceof ServerPlayerEntity) return false;
            Vec3d toMob = mob.getPos().add(0, mob.getHeight() * 0.5, 0).subtract(eye);
            double dist = toMob.length();
            if (dist > reach) return false;
            if (dist < 1.8) return true;
            return toMob.normalize().dotProduct(look) >= minDot;
        });
    }

    private static void spawnRangedBeam(ServerWorld world, ServerPlayerEntity player, LivingEntity target, Element el) {
        Vec3d start = player.getEyePos().subtract(0, 0.2, 0);
        Vec3d end = target != null
                ? target.getPos().add(0, target.getHeight() * 0.5, 0)
                : start.add(player.getRotationVec(1.0f).multiply(12.0));
        for (int i = 1; i <= 8; i++) {
            double t = i / 8.0;
            ElementalCombatEngine.spawnElementParticles(world,
                    start.x + (end.x - start.x) * t,
                    start.y + (end.y - start.y) * t,
                    start.z + (end.z - start.z) * t, el, 1);
        }
    }
}
