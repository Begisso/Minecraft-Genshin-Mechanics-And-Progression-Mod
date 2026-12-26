package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.gcsim.GcsimBuffEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.world.ElementalConstructAndProjectileManager;
import com.genshincraft.world.ElementalConstructAndProjectileManager.HomingProjectile;
import com.genshincraft.world.ElementalConstructAndProjectileManager.PersistentField;
import com.genshincraft.world.ElementalConstructAndProjectileManager.ProjectileKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Extended authentic character kit engine completing every remaining kit gap across all 130 characters:
 * - Batch A (Classic 5* & Classic 4*): Arlecchino Blood-Debt Directive/Due, Itto Ushi & Kesagiri Q,
 *   Tartaglia toggleable Bow/Melee proportional CD & Riptide, Wriothesley Chilling Penalty & 5-hit Q,
 *   Ayato Water Illusion, Mona Illusory Bubble stasis, Noelle Breastplate + C4, Yanfei E/Q + A4 Blazing Eye.
 * - Batch B (Fontaine & Natlan 5*): Skirk Tap/Hold E Void Rifts & Dual 0-Energy Burst, Chasca 6-Shell Q,
 *   Citlali Ice Storm + 3 Spiritvessel Skulls + Itzpapa, Navia 12s Cannon Salute Q & Hold-E Shard Vacuum,
 *   Kinich Grapple Loop Shots -> Scalespiker Cannon, Mavuika Off-Field Sunring + Flamestrider Donut CA,
 *   Clorinde Q (+120% BoL) & BoL-tiered Impale, Escoffier Q HoT, Chiori Q + Double-Tap Tailor Auto-Swap.
 * - Batch C (Key 4* Supports/DPS): Rosaria Backstab E + A1 CR, Heizou Hold-E Declension Charge + Conviction Punch,
 *   Faruzan E Manifest Gale + Moving Polyhedron Q + C6 Collapse, Freminet 2-Step Pers Lv.0..4 E,
 *   Lyney E Prop Consumption + Hat Detonation, Sethos Shadowpiercing CA & Dusk Bolt Q,
 *   Chevreuse Q 8 Secondary Shells + E HoT, Iansan E Swift Stormflight + Movement-Scaled Kinetic Q,
 *   Kachina Q Drill Field, Thoma Stackable Blazing Barrier, Lan Yan Q Pull Vortex, Xinyan 3-Tier Shield & C2 Q.
 * - Batch D (Travelers, Snezhnaya, Nod-Krai, Late-Mondstadt): Traveler Cryo E/Q, Traveler Pyro Tap/Hold E,
 *   Alyosha Q, Valeriy E Beacon, Danica Q, Mitya Q, Varka E/Q, Nicole E Sigil, Aino E Grapple,
 *   Illuga E/Q, Jahoda E/Q, Linnea Q Starstone Cascade, Prune E/Q, Lohen E/Q.
 */
public final class CharacterKitSpecialExecutorPart3 {
    private CharacterKitSpecialExecutorPart3() {}

    // ==================== 1. CUSTOM NORMAL & CHARGED ATTACKS ====================

    public static boolean tryCustomNormalOrCharged(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            Element attackElement, double scaling, double mv, double talentFactor,
            boolean charged, List<LivingEntity> targets) {
        String id = ci.characterId;
        LivingEntity primary = targets.isEmpty() ? null : targets.get(0);
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        // 1. ARLECCHINO CA: absorbs ALL nearby Blood-Debt Directives (65% BoL) / Blood-Debt Due (130% BoL) -> Masque Pyro Infusion!
        if ("arlecchino".equals(id) && charged) {
            int gainedBol = 0;
            int absorbedCount = 0;
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(11.0, 5.0, 11.0),
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                if (ma != null && ma.hasBloodDebt()) {
                    int b = ma.consumeBloodDebt(player.getUUID());
                    if (b > 0) {
                        gainedBol += b;
                        absorbedCount++;
                        world.sendParticles(new DustParticleOptions(0xFF1838, 1.8f),
                                mob.getX(), mob.getY() + 1.0, mob.getZ(), 14, 0.4, 0.4, 0.4, 0.05);
                    }
                }
            }
            if (gainedBol > 0) {
                int capGain = Math.min(145, gainedBol);
                data.gcsim.addBondOfLife("arlecchino", capGain);
                ci.infusionTicks = Math.max(ci.infusionTicks, 300);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "🩸 BLOOD-DEBT ABSORBED ×" + absorbedCount + " (+" + capGain + "% BoL)!", 0xFFFF3355, true, true);
                GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z, SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.7f, 1.35f);
            }
            return false; // Let crimson wing cleave / CA hit execute cleanly!
        }

        // 2. WRIOTHESLEY NA during Chilling Penalty E: drains 4.5% HP when >50% HP for huge +45% empowered Cryo punches!
        if ("wriothesley".equals(id) && !charged && ci.infusionTicks > 0) {
            if (player.getHealth() > player.getMaxHealth() * 0.50f) {
                float drain = Math.max(0.4f, player.getMaxHealth() * 0.045f);
                float nextHp = Math.max(player.getMaxHealth() * 0.48f, player.getHealth() - drain);
                player.setHealth(nextHp);
                ci.currentHp = nextHp;
                com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(data, ci);
            }
            Vec3 pPos = eye.add(look.scale(2.1)).add(0, -0.25, 0);
            AbilityVfxEngine.playShockwave(world, pPos.x, pPos.y, pPos.z, Element.CRYO, 3.2f, 0.28f);
            GenshinSounds.playCharacterAttack(world, pPos, id, WeaponType.CATALYST, false, data.normalComboStep);
            for (LivingEntity mob : targets) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, mv * 1.45, talentFactor, 1.0f, "wrio_chilling_na", false, true, false, true);
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, false);
            return true;
        }

        // 3. ITTO Q Raging Oni King CA: rapid zero-stamina Arataki Kesagiri combo chain consuming Superstrength stacks!
        if ("itto".equals(id) && charged && ci.infusionTicks > 0) {
            int ss = data.gcsim.getStacks("itto_superstrength");
            int slashes = ss >= 2 ? 2 : 1;
            boolean finalSlam = (ss == 1);
            Vec3 cPos = pos.add(flat.scale(2.6)).add(0, 1.0, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CLAYMORE_SLAM,
                    cPos.x, cPos.y, cPos.z, yaw, 0f, finalSlam ? 6.2f : 4.8f, 0.40f, Element.GEO.rgbColor(), data.normalComboStep);
            GenshinSounds.playCharacterAttack(world, cPos, id, WeaponType.CLAYMORE, true, finalSlam ? 3 : 1);
            List<LivingEntity> hitMobs = world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(cPos, finalSlam ? 11.5 : 9.2, 4.5, finalSlam ? 11.5 : 9.2),
                    e -> ElementalCombatEngine.canAffectEntity(player, e));
            if (hitMobs.isEmpty()) hitMobs = targets;
            for (int s = 0; s < slashes; s++) {
                double kMv = finalSlam ? (mv * 1.95) : (mv * 1.35);
                for (LivingEntity mob : hitMobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, kMv, talentFactor, 1.0f, "itto_kesagiri_" + s, true, true, false, true);
                }
            }
            if (finalSlam) {
                GenshinNetworking.broadcastPopup(world, cPos.x, cPos.y + 1.8, cPos.z,
                        "★ ARATAKI KESAGIRI FINAL SLASH!", Element.GEO.argbColor(), true, true);
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, hitMobs, true);
            return true;
        }

        // 4. FREMINET NA during Pers Timer: builds Pressure Level 0..4 + launches Cryo Frost Wave!
        if ("freminet".equals(id) && !charged && data.freminetPersTimerTicks > 0) {
            int add = data.freminetPersTicks > 0 ? 2 : 1; // During Q, Pers builds 2 levels per NA!
            data.freminetPersLevel = Math.min(4, data.freminetPersLevel + add);
            Vec3 fPos = pos.add(flat.scale(2.4)).add(0, 0.9, 0);
            AbilityVfxEngine.playShockwave(world, fPos.x, fPos.y, fPos.z, Element.CRYO, 3.6f, 0.28f);
            for (LivingEntity mob : targets) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, mv * 0.42, talentFactor, 1.0f, "freminet_frost_wave", false, true, false, false);
            }
            if (data.freminetPersLevel >= 4) {
                // Auto-unleash massive Lv.4 Shattering Pressure Physical smash!
                unleashFreminetShatteringPressure(world, player, data, ci, def, stats, scaling);
                return true;
            }
            return false; // Also execute standard claymore NA!
        }

        // 5. SETHOS: Hold Bow CA at >=20 Energy = Shadowpiercing Railgun Bolt; Q NA = Piercing EM-scaled Dusk Bolts!
        if ("sethos".equals(id)) {
            if (charged && ci.currentEnergy >= 20.0f) {
                ci.currentEnergy = Math.max(0f, ci.currentEnergy - 20.0f);
                Vec3 end = eye.add(look.scale(24.0));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        eye.x, eye.y - 0.12, eye.z, yaw, pitch, 24.0f, 0.42f, 0xFFCC44, 2);
                GenshinSounds.play(world, eye.x, eye.y, eye.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.85f, 1.35f);
                AABB rayBox = player.getBoundingBox().expandTowards(look.scale(24.0)).inflate(1.8);
                double emAdd = stats.em() * 0.045;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, rayBox,
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = mob.position().add(0, mob.getBbHeight() * 0.5, 0).subtract(eye);
                    double along = to.dot(look);
                    if (along >= 0 && along <= 24.0 && to.subtract(look.scale(along)).lengthSqr() <= 1.85 * 1.85) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling + emAdd, mv * 1.85, talentFactor, 2.0f, "sethos_shadowpiercing", true, true, false, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "⚡ SHADOWPIERCING SHOT! (-20E)", 0xFFFFD866, true, true);
                return true;
            }
            if (!charged && data.sethosDuskBoltTicks > 0) {
                // Piercing Dusk Bolts tagged as Charged Attack + EM scaling!
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        eye.x, eye.y - 0.12, eye.z, yaw, pitch, 18.0f, 0.28f, Element.ELECTRO.rgbColor(), 1);
                GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.BOW, false, data.normalComboStep);
                AABB rayBox = player.getBoundingBox().expandTowards(look.scale(18.0)).inflate(1.5);
                double emAdd = stats.em() * 0.032;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, rayBox,
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = mob.position().add(0, mob.getBbHeight() * 0.5, 0).subtract(eye);
                    double along = to.dot(look);
                    if (along >= 0 && along <= 18.0 && to.subtract(look.scale(along)).lengthSqr() <= 1.55 * 1.55) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling + emAdd, mv * 1.25, talentFactor, 1.0f, "sethos_dusk_bolt_ca", false, true, false, false);
                    }
                }
                CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
                return true;
            }
        }

        // 6. KINICH during Grapple-Orbit E: NAs fire rapid Dendro Loop Shots building up to 20 -> Scalespiker Cannon!
        if ("kinich".equals(id) && !charged && data.kinichGrappleTicks > 0) {
            LivingEntity foe = primary;
            if (foe == null && data.kinichTargetEntityId >= 0) {
                var ent = world.getEntity(data.kinichTargetEntityId);
                if (ent instanceof LivingEntity le && le.isAlive() && ElementalCombatEngine.canAffectEntity(player, le)) {
                    foe = le;
                }
            }
            if (foe == null) {
                foe = world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(14.0, 6.0, 14.0),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
            }
            if (foe != null) {
                data.kinichTargetEntityId = foe.getId();
                // Agile orbit strafe around grappled target!
                Vec3 toFoe = foe.position().subtract(pos);
                Vec3 tang = new Vec3(-toFoe.z, 0.0, toFoe.x);
                if (tang.lengthSqr() > 1e-4) tang = tang.normalize();
                AbilityExecutor.launchPlayer(player, tang.x * 0.58, 0.14, tang.z * 0.58);

                Vec3 tp = foe.position().add(0, foe.getBbHeight() * 0.55, 0);
                Vec3 diff = tp.subtract(eye);
                float bYaw = (float) Math.atan2(-diff.x, diff.z);
                float bPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        eye.x, eye.y - 0.1, eye.z, bYaw, bPitch, (float) Math.max(1.5, diff.length()), 0.24f, Element.DENDRO.rgbColor(), 1);
                ElementalCombatEngine.dealElementalHit(world, player, foe, ci, stats, Element.DENDRO,
                        scaling, mv * 0.92, talentFactor, 1.0f, "kinich_loop_shot", false, false, false, false);
                boolean burning = GenshinAttachments.getAura(foe).isBurning();
                data.kinichNightsoulCannonPts = Math.min(20, data.kinichNightsoulCannonPts + (burning ? 7 : 4));
                if (data.kinichNightsoulCannonPts >= 20) {
                    fireKinichScalespikerCannon(world, player, data, ci, def, stats, scaling, foe);
                }
                GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.BOW, false, data.normalComboStep);
                CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, List.of(foe), false);
                return true;
            }
        }

        // 7. MAVUIKA Flamestrider Bike Donut CA (spinning Pyro bike cyclone!)
        if ("mavuika".equals(id) && charged && data.mavuikaBikeTicks > 0) {
            AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.2, pos.z, Element.PYRO, 6.0f, 0.48f);
            AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.15, pos.z, Element.PYRO, 6.2f, 0.40f);
            GenshinSounds.playCharacterAttack(world, pos, id, WeaponType.CLAYMORE, true, 3);
            List<LivingEntity> donutHits = world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(6.2, 3.2, 6.2), e -> ElementalCombatEngine.canAffectEntity(player, e));
            for (LivingEntity mob : donutHits) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                        scaling, mv * 1.48, talentFactor, 1.0f, "mavuika_bike_donut", false, true, false, true);
            }
            GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z, "🔥 FLAMESTRIDER DONUT!", Element.PYRO.argbColor(), false, true);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, donutHits, true);
            return true;
        }

        // 8. LYNEY Prop Arrow CA HP drain (>60% HP drains 20% HP & grants +1 Prop Surplus stack!)
        if ("lyney".equals(id) && charged) {
            if (player.getHealth() > player.getMaxHealth() * 0.60f) {
                float nextHp = Math.max(player.getMaxHealth() * 0.58f, player.getHealth() - player.getMaxHealth() * 0.20f);
                player.setHealth(nextHp);
                ci.currentHp = nextHp;
                com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(data, ci);
                data.gcsim.addStacks("lyney_props", "lyney", 1, 5);
            }
            return false; // Continue to PROP_ARROW handler cleanly!
        }

        // 9. XILONEN Rollerblade 2-NA Sample Activation (2 NAs during Nightsoul maxes Nightsoul & activates -36% RES shred!)
        if ("xilonen".equals(id) && !charged && data.gcsim.getNightsoul("xilonen") > 0 && !targets.isEmpty()) {
            data.xilonenSampleHits++;
            if (data.xilonenSampleHits == 2) {
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.GEO, 7.5f, 0.90f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(9.5, 4.5, 9.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    for (Element pe : data.getPartyElements()) {
                        if (pe == Element.PYRO || pe == Element.HYDRO || pe == Element.CRYO
                                || pe == Element.ELECTRO || pe == Element.GEO) {
                            ma.applyNamedResShred("xilonen", pe, 0.36, 300);
                        }
                    }
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "✦ SOURCE SAMPLES ACTIVATED (-36% RES)!", Element.GEO.argbColor(), true, true);
            }
            return false;
        }

        // 10. IANSAN Swift Stormflight enhanced NA/CA right after E!
        if ("iansan".equals(id) && data.gcsim.hasStatus("iansan_stormflight")) {
            data.gcsim.clearStatus("iansan_stormflight");
            data.gcsim.addNightsoul("iansan", 25, 100);
            data.iansanKineticScore = Math.min(100f, data.iansanKineticScore + 28f);
            Vec3 sPos = pos.add(flat.scale(3.0));
            AbilityVfxEngine.playShockwave(world, sPos.x, pos.y + 0.2, sPos.z, Element.ELECTRO, 5.6f, 0.45f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(sPos.add(0, 0.8, 0), 10.5, 4.2, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                        scaling, mv * 1.55, talentFactor, 1.5f, "iansan_stormflight", true, true, false, true);
            }
            GenshinNetworking.broadcastPopup(world, sPos.x, pos.y + 2.1, sPos.z, "⚡ SWIFT STORMFLIGHT!", Element.ELECTRO.argbColor(), true, true);
            return true;
        }

        // 11. ODETTE A4 Frozen Finale: N4 combo hit triggers bonus Cryo Mirror Burst!
        if ("odette".equals(id) && !charged && data.normalComboStep == 3 && !targets.isEmpty()) {
            LivingEntity mt = targets.get(0);
            AbilityVfxEngine.playShockwave(world, mt.getX(), mt.getY() + 0.3, mt.getZ(), Element.CRYO, 4.2f, 0.36f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    mt.getBoundingBox().inflate(4.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, 0.95, talentFactor, 1.0f, "odette_a4_mirror", true, true, false, false);
            }
            return false;
        }

        return false;
    }

    // ==================== 2. CUSTOM ELEMENTAL SKILLS (PART 3) ====================

    public static boolean tryCustomSkill(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            boolean hold, float holdRatio) {
        String id = ci.characterId;
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        float yaw = (float) Math.toRadians(-player.getYRot());

        switch (id) {
            // === BATCH A: CLASSIC 5* & CLASSIC 4* ===
            case "arlecchino" -> {
                // Authentic All Is Ash: dashes forward + slashes Pyro applying Blood-Debt Directive (upgrades to Due in 5s!)
                AbilityExecutor.launchPlayer(player, flat.x * 1.15, 0.16, flat.z * 1.15);
                Vec3 center = pos.add(flat.scale(3.2));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.PYRO, 5.4f, false);
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.2, center.z, Element.PYRO, 6.2f, 0.45f);
                int marked = 0;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.9, 0), 12.5, 4.8, 12.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    GenshinAttachments.getAura(mob).applyBloodDebt(600, player.getUUID());
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "arlecchino_e", true, false, false, false);
                    marked++;
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.PYRO, false);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.3, center.z,
                        "🩸 BLOOD-DEBT DIRECTIVE (" + marked + ") — Hold [LMB] after 5s for 130% BoL!", 0xFFFF3355, true, true);
                PartyManager.grantElementalParticles(player, Element.PYRO, 4);
                return true;
            }
            case "itto" -> {
                // Authentic Masatsu Zetsugi: throws taunting 3D Ushi Geo Bull construct + Superstrength stacks!
                Vec3 uPos = pos.add(flat.scale(3.2));
                PersistentField ushi = new PersistentField(GenshinNetworking.ZONE_ITTO_USHI, player.getUUID(),
                        "itto", Element.GEO, uPos.x, pos.y, uPos.z, 5.4f, 120, 30, scaling, def.skillMultiplier() * 0.45, tf);
                ElementalConstructAndProjectileManager.addField(world, ushi, 1);
                data.gcsim.addStacks("itto_superstrength", "itto", 1, 5);
                AbilityVfxEngine.playShockwave(world, uPos.x, pos.y + 0.2, uPos.z, Element.GEO, 4.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(uPos.add(0, 0.8, 0), 9.2, 4.2, 9.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.skillMultiplier() * 1.35, tf, 2.0f, "itto_ushi_throw", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, uPos, id, Element.GEO, false);
                GenshinNetworking.broadcastPopup(world, uPos.x, pos.y + 2.2, uPos.z,
                        "🐂 USHI DEPLOYED (+1 Superstrength)!", Element.GEO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.GEO, 3);
                return true;
            }
            case "tartaglia" -> {
                // Authentic toggleable Bow <-> Melee Stance with proportional CD (6s + elapsed melee time, capped at 36s)!
                if (ci.infusionTicks > 0) {
                    int elapsed = Math.max(0, data.tartagliaMeleeTicks);
                    ci.infusionTicks = 0;
                    data.tartagliaMeleeTicks = 0;
                    int propCd = Math.min(720, 120 + elapsed); // 6s + elapsed (max 36s; 45s on timeout!)
                    if (ci.constellation >= 1) propCd = (int) Math.round(propCd * 0.80);
                    ci.skillCooldownTicks = propCd;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "🏹 BOW STANCE (CD: " + String.format("%.1fs", propCd / 20.0) + ")", Element.HYDRO.argbColor(), false, true);
                    return true;
                }
                ci.infusionTicks = 600; // Up to 30s Melee Stance!
                data.tartagliaMeleeTicks = 1;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.HYDRO, 5.2f, 0.44f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applyRiptide(360);
                    ma.setTartagliaRiptideOwner(player.getUUID());
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.skillMultiplier(), tf, 2.0f, "tartaglia_e_enter", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "⚔ FOUL LEGACY: MELEE STANCE! (Press [R] to Switch Back)", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "wriothesley" -> {
                // Icefang Rush: forward sprint dash + 10s Chilling Penalty empowered Cryo stance!
                AbilityExecutor.launchPlayer(player, flat.x * 0.95, 0.14, flat.z * 0.95);
                ci.infusionTicks = 200;
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.0, pos.y + 0.3, pos.z + flat.z * 2.0, Element.CRYO, 4.4f, 0.38f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "❄ CHILLING PENALTY ACTIVE!", Element.CRYO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "ayato" -> {
                // Kamisato Art: Kyouka: back/side dash leaving taunting Water Illusion decoy + 6s Shunsuiken Hydro slashes!
                Vec3 decPos = pos;
                AbilityExecutor.launchPlayer(player, -flat.x * 0.65, 0.14, -flat.z * 0.65);
                ci.infusionTicks = 130; // 6.5s Shunsuiken
                PersistentField decoy = new PersistentField(GenshinNetworking.ZONE_AYATO_ILLUSION, player.getUUID(),
                        "ayato", Element.HYDRO, decPos.x, decPos.y, decPos.z, 5.2f, 120, 20, scaling, def.skillMultiplier() * 1.20, tf);
                ElementalConstructAndProjectileManager.addField(world, decoy, 1);
                AbilityVfxEngine.playShockwave(world, decPos.x, decPos.y + 0.2, decPos.z, Element.HYDRO, 4.5f, 0.38f);
                GenshinSounds.playCharacterSkill(world, decPos, id, Element.HYDRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "💧 WATER ILLUSION + SHUNSUIKEN!", Element.HYDRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 4);
                return true;
            }
            case "noelle" -> {
                // Breastplate: heavy DEF-scaled Geo Shield + Geo AoE (triggers C4 400% ATK Geo blast on expiry/break!)
                float shd = (float) (9.5 + stats.totalDef() * 1.45 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.GEO, shd, 240, "noelle");
                AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.5f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.GEO, 5.2f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            stats.totalDef(), def.skillMultiplier() * 1.25, tf, 2.0f, "noelle_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, false);
                return true;
            }
            case "yanfei" -> {
                // Signed Edict: Pyro blast in front granting MAX Scarlet Seals (3; 4 at C6) on hit!
                Vec3 center = pos.add(flat.scale(5.2));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.PYRO, 4.8f, false);
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.2, center.z, Element.PYRO, 5.0f, 0.44f);
                boolean hitAny = false;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 9.6, 4.2, 9.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "yanfei_e", true, false, false, false);
                    hitAny = true;
                }
                int maxSeals = ci.constellation >= 6 ? 4 : 3;
                if (hitAny || true) {
                    data.yanfeiSealCount = maxSeals;
                    data.yanfeiSealTicks = 200;
                    data.gcsim.setStacks("yanfei_seals", "yanfei", maxSeals, maxSeals);
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.PYRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "🔥 MAX SCARLET SEALS (" + maxSeals + "/" + maxSeals + ")!", Element.PYRO.argbColor(), false, true);
                PartyManager.grantElementalParticles(player, Element.PYRO, 3);
                return true;
            }
            case "yoimiya" -> {
                // Niwabi Fire-Dance: 10s Pyro Arrow infusion + A1 stacking + C6 extra Kindling Arrows!
                ci.infusionTicks = 200;
                data.gcsim.setStacks("yoimiya_a1", "yoimiya", 0, 10);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.PYRO, 4.2f, 0.38f);
                world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 1.1, pos.z, 18, 0.6, 0.5, 0.6, 0.08);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "🎆 NIWABI FIRE-DANCE ACTIVE!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "thoma" -> {
                // Blazing Blessing: lunging Pyro kick + STACKABLE Blazing Barrier Pyro Shield!
                AbilityExecutor.launchPlayer(player, flat.x * 0.72, 0.16, flat.z * 0.72);
                float addShd = (float) (6.5 + stats.maxHp() * 0.28 * tf);
                float maxShd = (float) (14.0 + stats.maxHp() * 0.62 * tf);
                GenshinAttachments.getAura(player).stackShield(Element.PYRO, addShd, maxShd, 180, "thoma");
                AbilityVfxEngine.playShieldDome(world, player, Element.PYRO, 2.3f);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.0, pos.y + 0.25, pos.z + flat.z * 2.0, Element.PYRO, 4.8f, 0.40f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.2, 3.0, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "thoma_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, false);
                PartyManager.grantElementalParticles(player, Element.PYRO, 3);
                return true;
            }
            case "xinyan" -> {
                // Sweeping Fervor: 3-tier Shield Level based on enemies hit (A1 lowers Lv.3 threshold to 2 enemies!)
                List<LivingEntity> hitMobs = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.2, 3.0, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e));
                int lvl = hitMobs.size() >= (ci.hasA1Passive() ? 2 : 3) ? 3 : (hitMobs.size() >= 1 ? 2 : 1);
                float mult = lvl == 3 ? 1.45f : (lvl == 2 ? 1.15f : 0.85f);
                float shd = (float) ((5.5 + stats.totalDef() * 0.95 * tf) * mult);
                GenshinAttachments.getAura(player).grantShield(Element.PYRO, shd, 240, "xinyan");
                AbilityVfxEngine.playShieldDome(world, player, Element.PYRO, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.PYRO, 5.2f, 0.45f);
                for (LivingEntity mob : hitMobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "xinyan_e", true, false, false, true);
                }
                if (lvl >= 3) {
                    AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                            "ring_xinyan", "xinyan", Element.PYRO, pos.x, pos.y, pos.z,
                            true, 240, 40, scaling, 0.85 * tf));
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, lvl >= 3);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "🎸 RAVE SHIELD LV." + lvl + (lvl >= 3 ? " (PYRO PULSE!)" : ""), Element.PYRO.argbColor(), lvl >= 3, true);
                PartyManager.grantElementalParticles(player, Element.PYRO, 4);
                return true;
            }

            // === BATCH B: FONTAINE & NATLAN 5* ===
            case "skirk" -> {
                // Tap E: Seven-Phase Flash Cryo NA stance! Hold E: Abyssal Void-Rift vacuum glide (+8 Subtlety/rift)!
                if (hold) {
                    int rifts = data.skirkVoidRifts;
                    data.skirkVoidRifts = 0;
                    int gained = 45 + rifts * 8;
                    data.gcsim.addStacks("skirk_subtlety", "skirk", gained, 100);
                    AbilityExecutor.launchPlayer(player, flat.x * 1.35, 0.20, flat.z * 1.35);
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 4, true, false));
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.5, pos.z, Element.CRYO, 6.2f, 0.55f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "❄ ABYSSAL VACUUM (" + rifts + " Void Rifts → +" + gained + " Subtlety)!", 0xFF99CCFF, true, true);
                } else {
                    data.skirkStanceTicks = 240; // 12s Seven-Phase Flash stance!
                    ci.infusionTicks = 240;
                    data.gcsim.addStacks("skirk_subtlety", "skirk", 45, 100);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.CRYO, 5.4f, 0.45f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.skillMultiplier(), tf, 1.5f, "skirk_e", true, false, false, false);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "❄ SEVEN-PHASE FLASH STANCE! (Tap [G]: Extinction | Hold [G]: Ruin)", 0xFF99CCFF, true, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, hold);
                PartyManager.grantElementalParticles(player, Element.CRYO, 4);
                return true;
            }
            case "kinich" -> {
                // Canopy Hunter: 1st E grapples nearest foe & opens Loop-Shot Orbit; 2nd E fires Scalespiker Cannon!
                if (data.kinichGrappleTicks > 0 && data.kinichNightsoulCannonPts >= 10) {
                    LivingEntity foe = world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(16.0, 7.0, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                    fireKinichScalespikerCannon(world, player, data, ci, def, stats, scaling, foe);
                    return true;
                }
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(15.0, 6.0, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                data.kinichGrappleTicks = 200; // 10s grapple orbit!
                data.kinichNightsoulCannonPts = 10;
                data.gcsim.setNightsoul("kinich", 80, 100);
                if (target != null) {
                    data.kinichTargetEntityId = target.getId();
                    Vec3 diff = target.position().subtract(pos);
                    AbilityExecutor.launchPlayer(player, diff.x * 0.25, 0.42, diff.z * 0.25);
                    float kPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                            eye.x, eye.y - 0.1, eye.z, yaw, kPitch, (float) Math.max(2.0, diff.length()), 0.30f, Element.DENDRO.rgbColor(), 1);
                    ElementalCombatEngine.dealElementalHit(world, player, target, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier() * 0.85, tf, 1.0f, "kinich_grapple", true, false, false, false);
                } else {
                    AbilityExecutor.launchPlayer(player, flat.x * 1.15, 0.72, flat.z * 1.15);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "🌿 GRAPPLE LOCKED! [LMB] Loop Shots -> [R] SCALESPIKER CANNON!", Element.DENDRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 4);
                return true;
            }
            case "chiori" -> {
                // Double-Tap E Tailor Auto-Swap! Pressing E while Tailor Window active immediately swaps to next teammate!
                if (ci.skillRecastStep == 1 && data.chioriTailorWindowTicks > 0) {
                    ci.skillRecastStep = 0;
                    ci.skillRecastWindowTicks = 0;
                    data.chioriTailorWindowTicks = 0;
                    int nextSlot = (data.activePartyIndex + 1) % 4;
                    for (int k = 1; k <= 3; k++) {
                        int cand = (data.activePartyIndex + k) % 4;
                        if (data.getPartyCharacter(cand) != null && !data.getPartyCharacter(cand).ko) {
                            nextSlot = cand;
                            break;
                        }
                    }
                    PartyManager.switchActiveSlot(player, nextSlot, true);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "✦ TAILORING AUTO-SWAP!", Element.GEO.argbColor(), true, true);
                    return true;
                }
                // Step 1: Dash slash + summon Tamoto (2nd doll with Geo construct/ally or C1) + open Tailor auto-swap window!
                AbilityExecutor.launchPlayer(player, flat.x * 1.15, 0.35, flat.z * 1.15);
                Vec3 tPos = pos.add(flat.scale(2.4)).add(0, 1.0, 0);
                AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                        "turret_chiori", "chiori", Element.GEO, tPos.x, tPos.y, tPos.z,
                        false, 340, 32, scaling, 1.25 * tf));
                long geoCount = data.getPartyElements().stream().filter(e -> e == Element.GEO).count();
                if (ci.constellation >= 1 || geoCount >= 2) {
                    Vec3 t2 = pos.add(-flat.z * 2.2, 1.0, flat.x * 2.2);
                    AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                            "turret_chiori_2", "chiori", Element.GEO, t2.x, t2.y, t2.z,
                            false, 340, 32, scaling, 1.25 * tf));
                }
                ci.infusionTicks = Math.max(ci.infusionTicks, 100);
                ci.skillRecastStep = 1;
                ci.skillRecastWindowTicks = 60;
                data.chioriTailorWindowTicks = 60; // 3s window to tap E again for instant Tailor Auto-Swap!
                AbilityVfxEngine.playShockwave(world, tPos.x, pos.y + 0.2, tPos.z, Element.GEO, 5.2f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.5, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "chiori_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "✦ TAMOTO DEPLOYED! Tap [R] Again: Auto-Swap | [LMB]: Geo Infusion", Element.GEO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.GEO, 4);
                return true;
            }
            case "citlali" -> {
                // Dawnfrost Darkstar: Cryo Shield + 3D orbiting Itzpapa spirit + Cryo AoE ring!
                data.gcsim.setNightsoul("citlali", 60, 100);
                data.citlaliItzpapaTicks = 320;
                float shd = (float) (8.0 + stats.em() * 0.032 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.CRYO, shd, 360, "citlali");
                AbilityVfxEngine.playShieldDome(world, player, Element.CRYO, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.CRYO, 5.4f, 0.42f);
                double emAdd = stats.em() * 0.025; // A4 +90% EM MC-scaled onto Itzpapa!
                AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                        "ring_citlali", "citlali", Element.CRYO, pos.x, pos.y, pos.z,
                        true, 320, 32, scaling + emAdd, 1.25 * tf));
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling + emAdd, def.skillMultiplier(), tf, 1.5f, "citlali_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "❄ ITZPAPA SUMMONED!", Element.CRYO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 4);
                return true;
            }

            // === BATCH C: KEY 4* SUPPORTS & DPS ===
            case "rosaria" -> {
                // Ravaging Confession: teleports directly BEHIND nearest non-boss target + 2-hit Cryo stab + A1 +12% CRIT Rate!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(9.0, 4.0, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                boolean backstabbed = false;
                if (target != null) {
                    if (!ElementalCombatEngine.isBossEntity(target)) {
                        Vec3 toT = target.position().subtract(pos);
                        Vec3 dir = new Vec3(toT.x, 0.0, toT.z);
                        if (dir.lengthSqr() > 1e-4) dir = dir.normalize();
                        else dir = flat;
                        Vec3 behind = target.position().add(dir.scale(1.65));
                        if (world.getBlockState(BlockPos.containing(behind.x, behind.y, behind.z)).isAir()
                                && world.getBlockState(BlockPos.containing(behind.x, behind.y + 1.0, behind.z)).isAir()) {
                            player.teleportTo(behind.x, behind.y, behind.z);
                            backstabbed = true;
                        }
                    }
                    if (ci.hasA1Passive() && backstabbed) {
                        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("rosaria_a1_cr", "rosaria", false, false, null,
                                GcsimBuffEngine.AttackKind.ANY, 100).critRate(0.12));
                    }
                    if (ci.constellation >= 4) ci.addEnergy(5.0f, 1.0);
                    AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.CRYO, 4.2f, 0.36f);
                    for (int h = 0; h < 2; h++) {
                        ElementalCombatEngine.dealElementalHit(world, player, target, ci, stats, Element.CRYO,
                                scaling, def.skillMultiplier() * (h == 0 ? 0.45 : 0.95), tf, h == 0 ? 1.0f : 1.0f,
                                "rosaria_e_" + h, true, false, false, false);
                    }
                } else {
                    AbilityExecutor.launchPlayer(player, flat.x * 1.05, 0.16, flat.z * 1.05);
                }
                GenshinSounds.playCharacterSkill(world, player.position(), id, Element.CRYO, backstabbed);
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                        backstabbed ? "❄ BACKSTAB CONFESSION (+12% CR)!" : "❄ RAVAGING CONFESSION!", Element.CRYO.argbColor(), backstabbed, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "shikanoin_heizou" -> {
                // Heartstopper Strike: Hold E charges Declension stacks up to 4/4 -> unleashes massive Conviction Punch + A4 +80 party EM!
                if (hold) {
                    int add = Math.max(1, Math.min(4, Math.round(holdRatio * 4.0f)));
                    data.gcsim.addStacks("heizou_declension", "shikanoin_heizou", add, 4);
                }
                int stacks = data.gcsim.getStacks("heizou_declension");
                boolean fullConviction = stacks >= 4;
                Vec3 pPos = pos.add(flat.scale(2.4));
                AbilityVfxEngine.playVortex(world, pPos.x, pos.y + 0.4, pPos.z, Element.ANEMO, fullConviction ? 6.4f : 4.2f, 0.55f);
                AbilityVfxEngine.playShockwave(world, pPos.x, pos.y + 0.3, pPos.z, Element.ANEMO, fullConviction ? 6.6f : 4.4f, 0.48f);
                boolean hitAny = false;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pPos.add(0, 0.8, 0), fullConviction ? 12.0 : 8.2, 4.5, fullConviction ? 12.0 : 8.2),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * (1.0 + stacks * 0.25 + (fullConviction ? 0.55 : 0.0)),
                            tf, fullConviction ? 2.0f : 1.0f, "heizou_conviction", true, false, false, true);
                    hitAny = true;
                }
                if (hitAny && ci.hasA4Passive()) {
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("heizou_a4_em", "shikanoin_heizou", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).em(80.0));
                }
                data.gcsim.setStacks("heizou_declension", "shikanoin_heizou", 0, 4);
                GenshinSounds.playCharacterSkill(world, pPos, id, Element.ANEMO, fullConviction);
                GenshinNetworking.broadcastPopup(world, pPos.x, pos.y + 2.3, pPos.z,
                        fullConviction ? "★ 4-STACK CONVICTION PUNCH! (+80 EM)" : ("✦ HEARTSTOPPER STRIKE (" + stacks + "/4)"),
                        Element.ANEMO.argbColor(), fullConviction, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, fullConviction ? 3 : 2);
                return true;
            }
            case "faruzan" -> {
                // Wind Realm of Nasamjnin: Anemo vortex + grants Manifest Gale (-60% Bow charge for 2 Hurricane Arrows!)
                data.grantBowFastCharge("faruzan", 2, 240);
                Vec3 center = pos.add(flat.scale(3.0));
                AbilityVfxEngine.playVortex(world, center.x, pos.y + 0.2, center.z, Element.ANEMO, 5.4f, 0.52f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 10.5, 4.5, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "faruzan_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "✦ MANIFEST GALE: 2× FAST HURRICANE ARROWS!", Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 2);
                return true;
            }
            case "freminet" -> {
                // 2-Step Pressurized Floe: Step 1 starts 10s Pers Timer (NA builds Lv.0..4); Step 2 unleashes Shattering Pressure!
                if (data.freminetPersTimerTicks > 0 && ci.skillRecastStep == 1) {
                    unleashFreminetShatteringPressure(world, player, data, ci, def, stats, scaling);
                    return true;
                }
                data.freminetPersTimerTicks = 200; // 10s Pers Timer
                data.freminetPersLevel = 0;
                ci.skillRecastStep = 1;
                ci.skillRecastWindowTicks = 200;
                Vec3 cPos = pos.add(flat.scale(2.2));
                AbilityVfxEngine.playShockwave(world, cPos.x, pos.y + 0.25, cPos.z, Element.CRYO, 4.4f, 0.36f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(cPos.add(0, 0.8, 0), 8.2, 4.0, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier() * 0.85, tf, 1.0f, "freminet_e_upward", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, cPos, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "🐧 PERS TIMER STARTED! Build Lv.0→4 with [LMB], Press [R] to Shatter!", Element.CRYO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 2);
                return true;
            }
            case "lyney" -> {
                // Bewildering Lights: consumes Prop Surplus (0..5) for huge multiplied Pyro AoE + heals + detonates Grin-Malkin Hats!
                int props = data.gcsim.getStacks("lyney_props");
                data.gcsim.setStacks("lyney_props", "lyney", 0, 5);
                data.grantBowFastCharge("lyney", 2, 240);
                if (props > 0) {
                    float heal = (float) (stats.maxHp() * 0.20 * props);
                    PartyManager.healCharacter(player, ci, heal, false);
                }
                // Detonate all active Grin-Malkin Hat turrets!
                int hatsPopped = 0;
                var depIt = data.deployables.iterator();
                while (depIt.hasNext()) {
                    var dep = depIt.next();
                    if ("turret_lyney".equals(dep.kind)) {
                        hatsPopped++;
                        AbilityVfxEngine.playBurstPillar(world, dep.x, dep.y, dep.z, Element.PYRO, 5.2f, true);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(dep.x, dep.y, dep.z), 10.5, 5.0, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                    scaling, def.skillMultiplier() * 1.15, tf, 1.5f, "lyney_hat_pop", true, false, false, true);
                        }
                        depIt.remove();
                    }
                }
                Vec3 center = pos.add(flat.scale(3.6));
                double propMult = 1.0 + props * 0.42;
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.PYRO, 5.8f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 11.5, 4.8, 11.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier() * propMult, tf, 2.0f, "lyney_e_prop", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.PYRO, props > 0);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.3, center.z,
                        "🎩 BEWILDERING LIGHTS (" + props + " Props, " + hatsPopped + " Hats)!", Element.PYRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.PYRO, 4);
                return true;
            }
            case "iansan" -> {
                // Thunderbolt Rush: forward dash + primes Swift Stormflight NA/CA + Nightsoul + ATK buff!
                AbilityExecutor.launchPlayer(player, flat.x * 1.18, 0.22, flat.z * 1.18);
                data.gcsim.setNightsoul("iansan", 70, 100);
                data.gcsim.setStatus("iansan_stormflight", "iansan", 100);
                data.iansanKineticScore = Math.min(100f, data.iansanKineticScore + 25f);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.5, pos.y + 0.25, pos.z + flat.z * 2.5, Element.ELECTRO, 4.8f, 0.40f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.2, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "iansan_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "⚡ THUNDERBOLT RUSH! Press [LMB] for Swift Stormflight!", Element.ELECTRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 4);
                return true;
            }

            // === BATCH D: TRAVELERS, SNEZHNAYA, NOD-KRAI, LATE-MONDSTADT ===
            case "traveler_cryo" -> {
                // Frostbite Edge: sweeping Cryo cleave + 3 forward crystalline frost shards!
                Vec3 center = pos.add(flat.scale(2.6));
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.25, center.z, Element.CRYO, 5.0f, 0.42f);
                for (int k = -1; k <= 1; k++) {
                    double ang = yaw + k * 0.26;
                    double dx = -Math.sin(ang), dz = Math.cos(ang);
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                            pos.x + dx * 3.0, pos.y + 1.05, pos.z + dz * 3.0, (float) ang, 0f, 3.2f, 0.34f, Element.CRYO.rgbColor(), k + 2);
                }
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 10.0, 4.2, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "traveler_cryo_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z, "❄ FROSTBITE EDGE!", Element.CRYO.argbColor(), false, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "varka" -> {
                // Boreas Cyclone: Tap E pulls & infuses Anemo+PECH Dual-Wield; Hold E leaps high for Boreas Plunge!
                ci.infusionTicks = Math.max(ci.infusionTicks, 220);
                if (hold) {
                    AbilityExecutor.launchPlayer(player, flat.x * 0.72, 0.96, flat.z * 0.72);
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.3, pos.z, Element.ANEMO, 6.8f, 0.60f);
                } else {
                    AbilityExecutor.launchPlayer(player, flat.x * 0.85, 0.16, flat.z * 0.85);
                    AbilityVfxEngine.playVortex(world, pos.x + flat.x * 2.5, pos.y + 0.2, pos.z + flat.z * 2.5, Element.ANEMO, 6.2f, 0.52f);
                }
                Element dualEl = CharacterKitSpecialExecutorPart2.resolveVarkaDualElement(data);
                Vec3 center = pos.add(flat.scale(2.6));
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 12.5, 4.8, 12.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        Vec3 pull = center.subtract(mob.position()).scale(0.38);
                        mob.push(pull.x, 0.22, pull.z);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * 0.75, tf, 1.5f, "varka_e_anemo", true, false, false, true);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, dualEl,
                            scaling, def.skillMultiplier() * 0.65, tf, 1.0f, "varka_e_dual", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, hold);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        hold ? "✦ BOREAS SKY LEAP!" : ("✦ BOREAS DUAL-WIELD (" + dualEl.displayName() + "+Anemo)!"),
                        Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 4);
                return true;
            }
            case "nicole" -> {
                // Hexenzirkel Prophecy: Pyro Shield + deploys dedicated off-field glowing Pyro Sigil turret!
                Vec3 sPos = pos.add(flat.scale(2.8));
                PersistentField sigil = new PersistentField(GenshinNetworking.ZONE_NICOLE_SIGIL, player.getUUID(),
                        "nicole", Element.PYRO, sPos.x, pos.y, sPos.z, 12.0f, 300, 30, scaling, def.skillMultiplier() * 0.88, tf);
                ElementalConstructAndProjectileManager.addField(world, sigil, 1);
                AbilityVfxEngine.playFieldCircle(world, sPos.x, pos.y, sPos.z, Element.PYRO, 4.6f, 0.75f);
                GenshinSounds.playCharacterSkill(world, sPos, id, Element.PYRO, false);
                GenshinNetworking.broadcastPopup(world, sPos.x, pos.y + 2.3, sPos.z,
                        "✦ HEXENZIRKEL PROPHECY SIGIL!", 0xFFFF5566, true, true);
                PartyManager.grantElementalParticles(player, Element.PYRO, 3);
                return true;
            }
            case "aino" -> {
                // Musecatcher: Hydro grapple-pull dash launching forward & deploying Hydro gadget sprayer!
                AbilityExecutor.launchPlayer(player, flat.x * 1.12, 0.22, flat.z * 1.12);
                Vec3 gPos = pos.add(flat.scale(3.4));
                AbilityVfxEngine.playShockwave(world, gPos.x, pos.y + 0.25, gPos.z, Element.HYDRO, 5.2f, 0.44f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(gPos.add(0, 0.8, 0), 10.5, 4.5, 10.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        Vec3 pull = gPos.subtract(mob.position()).scale(0.40);
                        mob.push(pull.x, 0.20, pull.z);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.skillMultiplier(), tf, 1.5f, "aino_e_grapple", true, false, false, true);
                }
                AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                        "turret_aino", "aino", Element.HYDRO, gPos.x, pos.y + 1.0, gPos.z,
                        false, 240, 26, stats.maxHp(), 0.95 * tf));
                GenshinSounds.playCharacterSkill(world, gPos, id, Element.HYDRO, false);
                GenshinNetworking.broadcastPopup(world, gPos.x, pos.y + 2.2, gPos.z, "💧 MUSECATCHER GRAPPLE!", Element.HYDRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 3);
                return true;
            }
            case "illuga" -> {
                // Bastion Halberd: DEF-scaled Geo Shield + seismic halberd shockwave!
                float shd = (float) (8.5 + stats.totalDef() * 1.35 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.GEO, shd, 300, "illuga");
                AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.GEO, 5.8f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.5, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            stats.totalDef(), def.skillMultiplier(), tf, 2.0f, "illuga_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, false);
                PartyManager.grantElementalParticles(player, Element.GEO, 3);
                return true;
            }
            case "jahoda" -> {
                // Gale Snare: fires aimed Anemo vortex snare arrow pulling enemies together + A4 refunds 20% Burst Energy!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(18.0, 7.0, 18.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 dst = target != null ? target.position() : pos.add(flat.scale(8.5));
                AbilityVfxEngine.playVortex(world, dst.x, dst.y + 0.2, dst.z, Element.ANEMO, 6.4f, 0.58f);
                boolean hitAny = false;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(dst.add(0, 0.8, 0), 12.8, 5.0, 12.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        Vec3 pull = dst.subtract(mob.position()).scale(0.45);
                        mob.push(pull.x, 0.22, pull.z);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "jahoda_e", true, false, false, false);
                    hitAny = true;
                }
                if (hitAny && ci.hasA4Passive()) {
                    ci.addEnergy(def.burstEnergyCost() * 0.20f, 1.0); // A4 Tailwind Shot: refunds 20% Burst Energy!
                }
                GenshinSounds.playCharacterSkill(world, dst, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, dst.x, dst.y + 2.2, dst.z, "✦ GALE SNARE!", Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 3);
                return true;
            }
            case "prune" -> {
                // Zephyr Distillation: swirling Anemo flask pulling enemies & healing active ally!
                Vec3 center = pos.add(flat.scale(3.2));
                AbilityVfxEngine.playVortex(world, center.x, pos.y + 0.2, center.z, Element.ANEMO, 5.8f, 0.55f);
                float heal = (float) (2.4 + stats.totalAtk() * 0.22 * tf) * (float) (1.0 + stats.healingBonus());
                PartyManager.healCharacter(player, ci, heal, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 0.8, 0), 11.2, 4.5, 11.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        Vec3 pull = center.subtract(mob.position()).scale(0.42);
                        mob.push(pull.x, 0.20, pull.z);
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "prune_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, center, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.2, center.z, "✦ ZEPHYR DISTILLATION!", Element.ANEMO.argbColor(), false, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 3);
                return true;
            }
            case "lohen" -> {
                // Glacial Halberd: piercing Cryo polearm dash building A1 Cryo DMG stacks!
                AbilityExecutor.launchPlayer(player, flat.x * 1.25, 0.16, flat.z * 1.25);
                Vec3 mid = pos.add(flat.scale(3.0));
                AbilityVfxEngine.playShockwave(world, mid.x, pos.y + 0.25, mid.z, Element.CRYO, 5.0f, 0.42f);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        mid.x, pos.y + 1.0, mid.z, yaw, 0f, 4.0f, 0.36f, Element.CRYO.rgbColor(), 3);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.4, 3.2, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "lohen_e", true, false, false, false);
                }
                if (ci.hasA1Passive()) {
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("lohen_a1_cryo", "lohen", false, false, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.20));
                }
                GenshinSounds.playCharacterSkill(world, mid, id, Element.CRYO, false);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    // ==================== 3. CUSTOM ELEMENTAL BURSTS (PART 3) ====================

    public static boolean tryCustomBurst(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats, boolean holdBurst) {
        String id = ci.characterId;
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveBurstTalent());
        float yaw = (float) Math.toRadians(-player.getYRot());

        switch (id) {
            // === BATCH A ===
            case "itto" -> {
                // Royal Descent: Raging Oni King Geo Infusion + DEF->ATK + Speed + +2 Superstrength!
                ci.infusionTicks = 240;
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 240, 1, true, false));
                data.gcsim.addStacks("itto_superstrength", "itto", 2, 5);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.GEO, 7.2f, true);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.GEO, 7.6f, 0.55f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.2, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling + stats.totalDef() * 0.95, def.burstMultiplier() * 0.85, tf, 2.0f, "itto_q_cast", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                        "👹 RAGING ONI KING! Hold [LMB]: Rapid Kesagiri Slashes!", Element.GEO.argbColor(), true, true);
                return true;
            }
            case "wriothesley" -> {
                // Darkgold Wolfbite: 5-hit frontal Cryo uppercut flurry + Ousia Surging Blade!
                Vec3 center = pos.add(flat.scale(3.4));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.CRYO, 7.4f, true);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES,
                        center.x, pos.y + 1.1, center.z, yaw, 0f, 6.2f, 0.80f, Element.CRYO.rgbColor(), 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 12.5, 5.2, 12.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    for (int h = 0; h < 5; h++) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.burstMultiplier() * 0.26, tf, h == 0 ? 2.0f : 0f, "wrio_q_" + h, h == 0, false, true, true);
                    }
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z,
                        "❄ DARKGOLD WOLFBITE ×5!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "mona" -> {
                // Stellaris Phantasm: traps nearby enemies in Illusory Bubble stasis + applies Omen (+60% DMG taken)!
                Vec3 center = pos.add(flat.scale(4.5));
                AbilityVfxEngine.playFieldCircle(world, center.x, pos.y, center.z, Element.HYDRO, 8.2f, 1.35f);
                int omenTicks = SpecialQuestBuffs.isHexereiSecretRiteActive(data) ? 160 : 120;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 16.0, 6.0, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applyMark("mona_omen", omenTicks);
                    ma.applyMonaBubble(160, player.getUUID(), scaling, tf); // Pops on next hit for massive Hydro nuke!
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        mob.setDeltaMovement(0.0, 0.12, 0.0);
                        mob.syncVelocity = true;
                    }
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            scaling, def.burstMultiplier() * 0.35, tf, 1.0f, "mona_q_trap", true, false, true, false);
                }
                PersistentField bub = new PersistentField(GenshinNetworking.ZONE_MONA_BUBBLE, player.getUUID(),
                        "mona", Element.HYDRO, center.x, pos.y, center.z, 7.6f, 100, 20, scaling, def.burstMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, bub, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "★ ILLUSORY BUBBLE & OMEN (+60% DMG)!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "yanfei" -> {
                // Done Deal: Pyro blast granting 4 Scarlet Seals + 15s Brilliance (+50% CA DMG & regenerates 1 Seal/s)!
                int maxSeals = ci.constellation >= 6 ? 4 : 3;
                data.yanfeiSealCount = maxSeals;
                data.yanfeiSealTicks = 300;
                data.gcsim.setStacks("yanfei_seals", "yanfei", maxSeals, maxSeals);
                data.gcsim.setStatus("yanfei_brilliance", "yanfei", 300);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.PYRO, 7.2f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.2, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "yanfei_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "⚖ DONE DEAL: BRILLIANCE (Auto-Seals +50% CA)!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "lan_yan" -> {
                // Lustrous Moonrise: multi-hit Feathermoon Ring pull vortex grouping enemies!
                Vec3 center = pos.add(flat.scale(3.6));
                AbilityVfxEngine.playVortex(world, center.x, pos.y + 0.2, center.z, Element.ANEMO, 7.2f, 0.85f);
                double emBonus = ci.hasA4Passive() ? stats.em() * 0.045 : 0.0;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 14.0, 5.2, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    if (!ElementalCombatEngine.isBossEntity(mob)) {
                        Vec3 pull = center.subtract(mob.position()).scale(0.55);
                        mob.push(pull.x, 0.25, pull.z);
                    }
                    for (int h = 0; h < 3; h++) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling + emBonus, def.burstMultiplier() * 0.42, tf, h == 0 ? 2.0f : 1.0f,
                                "lan_yan_q_" + h, h == 0, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z,
                        "✦ LUSTROUS MOONRISE ×3!", Element.ANEMO.argbColor(), true, true);
                return true;
            }

            // === BATCH B ===
            case "skirk" -> {
                // Dual Burst:
                // - In E Stance (or Tap Q with Void Rifts) -> Havoc: Extinction (absorbs Void Rifts for massive NA DMG buff!)
                // - Hold Q / Outside Stance -> Havoc: Ruin (consumes all Subtlety for massive Abyssal-Cryo slashes!)
                if (!holdBurst && (data.skirkStanceTicks > 0 || data.skirkVoidRifts > 0)) {
                    int rifts = Math.max(1, data.skirkVoidRifts);
                    data.skirkVoidRifts = 0;
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("skirk_extinction_na", "skirk", false, false, Element.CRYO,
                            GcsimBuffEngine.AttackKind.NORMAL, 240).dmgBonus(0.25 + rifts * 0.15));
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.4, pos.z, Element.CRYO, 6.8f, 0.65f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                            "❄ HAVOC: EXTINCTION (+" + (25 + rifts * 15) + "% NA DMG)!", 0xFF99CCFF, true, true);
                    return true;
                }
                int sub = data.gcsim.getStacks("skirk_subtlety");
                data.gcsim.setStacks("skirk_subtlety", "skirk", 0, 100);
                double subMult = 1.0 + Math.min(0.80, sub * 0.012);
                Vec3 center = pos.add(flat.scale(3.6));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES,
                        center.x, pos.y + 1.2, center.z, yaw, 0f, 7.8f, 1.05f, Element.CRYO.rgbColor(), 0);
                for (int s = 0; s < 6; s++) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(center, 15.0, 5.5, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.burstMultiplier() * 0.25 * subMult, tf, s == 0 ? 2.0f : 0f, "skirk_q_" + s, s == 0, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "❄ HAVOC: RUIN (" + sub + " Subtlety)!", 0xFF99CCFF, true, true);
                return true;
            }
            case "chasca" -> {
                // Soul Reaper's Fatal Volley: fires Galesplitting Shell splitting into 6 homing PECH-converted Radiant Soul-Shells!
                List<Element> pech = new ArrayList<>();
                for (Element pe : data.getPartyElements()) {
                    if (pe == Element.PYRO || pe == Element.HYDRO || pe == Element.CRYO || pe == Element.ELECTRO) pech.add(pe);
                }
                Vec3 origin = pos.add(flat.scale(2.5)).add(0, 1.8, 0);
                AbilityVfxEngine.playVortex(world, origin.x, origin.y, origin.z, Element.ANEMO, 6.2f, 0.55f);
                for (int i = 0; i < 6; i++) {
                    Element shellEl = (!pech.isEmpty() && i < pech.size() * 2) ? pech.get(i % pech.size()) : Element.ANEMO;
                    double ang = yaw + (i - 2.5) * 0.28;
                    HomingProjectile sh = new HomingProjectile(
                            ProjectileKind.CHASCA_SOUL_SHELL, player.getUUID(), "chasca", shellEl,
                            origin.x, origin.y, origin.z,
                            -Math.sin(ang) * 0.55, 0.35 + (i % 2) * 0.12, Math.cos(ang) * 0.55,
                            scaling, def.burstMultiplier() * 0.36, tf, 1.0f, true, 65);
                    sh.riseTicks = 5 + i;
                    sh.speed = 1.08;
                    ElementalConstructAndProjectileManager.spawnProjectile(world, sh);
                }
                GenshinNetworking.broadcastPopup(world, origin.x, origin.y + 1.5, origin.z,
                        "✦ 6× RADIANT SOUL-SHELLS!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "citlali" -> {
                // Edict of Entwined Splendor: massive EM-scaled Cryo Ice Storm + 3 Spiritvessel Skulls exploding after 2s!
                data.gcsim.addNightsoul("citlali", 24, 100);
                data.citlaliItzpapaTicks = Math.max(data.citlaliItzpapaTicks, 320);
                Vec3 center = pos.add(flat.scale(3.6));
                double emBonus = stats.em() * 0.08; // Authentic massive EM scaling on Q!
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.CRYO, 7.8f, true);
                List<LivingEntity> foes = world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 15.0, 6.0, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
                for (LivingEntity mob : foes) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling + emBonus, def.burstMultiplier(), tf, 2.0f, "citlali_q_storm", true, false, true, false);
                }
                // Spawn 3 Spiritvessel Skulls exploding after 2.0s (40 ticks)!
                for (int k = 0; k < 3; k++) {
                    Vec3 sPos = !foes.isEmpty()
                            ? foes.get(k % foes.size()).position()
                            : center.add(Math.cos(k * 2.09) * 3.0, 0.0, Math.sin(k * 2.09) * 3.0);
                    PersistentField skull = new PersistentField(GenshinNetworking.ZONE_CITLALI_SKULL, player.getUUID(),
                            "citlali", Element.CRYO, sPos.x, sPos.y, sPos.z, 4.4f, 40, 40, scaling + emBonus * 0.5, def.burstMultiplier() * 0.45, tf);
                    ElementalConstructAndProjectileManager.addField(world, skull, 3);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "❄ ICE STORM + 3 SPIRITVESSEL SKULLS!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "navia" -> {
                // As the Sunlit Sky's Singing Salute: 12s Cannon Support Fire bombarding enemies & generating Crystal Shrapnel every 2.4s!
                Vec3 center = pos.add(flat.scale(4.2));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.GEO, 8.2f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 15.0, 6.0, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.burstMultiplier() * 0.72, tf, 2.0f, "navia_q_init", true, false, true, true);
                }
                PersistentField salute = new PersistentField(GenshinNetworking.ZONE_NAVIA_CANNON_SALUTE, player.getUUID(),
                        "navia", Element.GEO, center.x, pos.y, center.z, 8.2f, 240, 24, scaling, def.burstMultiplier() * 0.36, tf);
                ElementalConstructAndProjectileManager.addField(world, salute, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.7, center.z,
                        "💣 CANNON SUPPORT SALUTE (12s + Auto Shrapnel)!", Element.GEO.argbColor(), true, true);
                return true;
            }
            case "clorinde" -> {
                // Last Lightfall: grants +120% Bond of Life + 5 rapid Electro slash waves!
                data.gcsim.addBondOfLife("clorinde", 120);
                Vec3 center = pos.add(flat.scale(3.4));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES,
                        center.x, pos.y + 1.1, center.z, yaw, 0f, 7.2f, 0.85f, Element.ELECTRO.rgbColor(), 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 14.0, 5.2, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    for (int s = 0; s < 5; s++) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.burstMultiplier() * 0.28, tf, s == 0 ? 2.0f : 0f, "clorinde_q_" + s, s == 0, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚡ LAST LIGHTFALL ×5 (+120% BoL)!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "escoffier" -> {
                // Scoring Cuts: big Cryo AoE + immediate full-party ATK-scaled heal + A1 9s Rehab Diet HoT!
                data.escoffierHotTicks = 180; // 9s Rehab Diet active HoT!
                float heal = (float) (4.5 + stats.totalAtk() * 0.42 * tf) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, heal, false);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.CRYO, 7.6f, false);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, 16, 1.4, 0.7, 1.4, 0.04);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.8, 4.2, 7.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "escoffier_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "❄ SCORING CUTS + 9s REHAB DIET HEAL!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "chiori" -> {
                // Hiyoku: Twin Blades dual Geo cross-slash!
                Vec3 center = pos.add(flat.scale(3.0));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        center.x, pos.y + 1.2, center.z, yaw + 0.4f, 0f, 6.2f, 0.45f, Element.GEO.rgbColor(), 1);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        center.x, pos.y + 1.2, center.z, yaw - 0.4f, 0f, 6.2f, 0.45f, 0xFFE866, 2);
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.GEO, 7.4f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 14.5, 5.2, 14.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling + stats.totalDef() * 0.55, def.burstMultiplier() * 1.15, tf, 2.0f, "chiori_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚔ HIYOKU: TWIN BLADES!", Element.GEO.argbColor(), true, true);
                return true;
            }

            // === BATCH C ===
            case "faruzan" -> {
                // The Wind's Secret Ways: spawns moving triangular Dazzling Polyhedron pulsing -30% Anemo RES & +32% Anemo DMG!
                Vec3 center = pos.add(flat.scale(3.2));
                PersistentField poly = new PersistentField(GenshinNetworking.ZONE_FARUZAN_POLYHEDRON, player.getUUID(),
                        "faruzan", Element.ANEMO, center.x, pos.y, center.z, 8.2f, 360, 40, scaling, def.burstMultiplier() * 0.52, tf);
                ElementalConstructAndProjectileManager.addField(world, poly, 1);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("faruzan_q_anemo", "faruzan", true, false, Element.ANEMO,
                        GcsimBuffEngine.AttackKind.ANY, 360).dmgBonus(0.32).critDmg(ci.constellation >= 6 ? 0.40 : 0.0));
                AbilityVfxEngine.playVortex(world, center.x, pos.y + 0.3, center.z, Element.ANEMO, 7.8f, 0.85f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 15.0, 5.5, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    GenshinAttachments.getAura(mob).applyNamedResShred("faruzan", Element.ANEMO, 0.30, 160);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier() * 0.72, tf, 2.0f, "faruzan_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.7, center.z,
                        "✦ DAZZLING POLYHEDRON (-30% Anemo RES, +32% Anemo DMG)!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "sethos" -> {
                // Secret Rite: Twilight Shadowpiercer -> 8s piercing EM-scaled Dusk Bolts!
                data.sethosDuskBoltTicks = 160;
                ci.infusionTicks = 160;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.ELECTRO, 5.4f, 0.45f);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "⚡ TWILIGHT SHADOWPIERCER: DUSK BOLTS (8s)!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "chevreuse" -> {
                // Ring of Bursting Grenades: Explosive Pyro Grenade scattering 8 Secondary Explosive Shells!
                Vec3 center = pos.add(flat.scale(5.2));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.PYRO, 7.4f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 14.0, 5.2, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier() * 0.75, tf, 2.0f, "chevreuse_q_grenade", true, false, true, true);
                }
                PersistentField shells = new PersistentField(GenshinNetworking.ZONE_CHEVREUSE_SHELLS, player.getUUID(),
                        "chevreuse", Element.PYRO, center.x, pos.y, center.z, 6.2f, 24, 24, scaling, def.burstMultiplier() * 0.55, tf);
                ElementalConstructAndProjectileManager.addField(world, shells, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z,
                        "💥 RING OF BURSTING GRENADES (+8 Shells)!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "iansan" -> {
                // Three Principles of Power: Kinetic Energy Scale (ATK buff scales dynamically with player movement!)
                data.iansanBurstTicks = 240;
                data.iansanKineticScore = Math.max(data.iansanKineticScore, 65f);
                data.iansanLastX = pos.x;
                data.iansanLastZ = pos.z;
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 7.4f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.2, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "iansan_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                        "⚡ KINETIC ENERGY SCALE! Keep Moving to Max ATK Buff!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "kachina" -> {
                // Time to Get Serious!: deploys 12s Turbo Drill Field widening & accelerating Turbo Twirly!
                PersistentField drill = new PersistentField(GenshinNetworking.ZONE_KACHINA_DRILL_FIELD, player.getUUID(),
                        "kachina", Element.GEO, pos.x, pos.y, pos.z, 7.8f, 240, 28, stats.totalDef(), def.burstMultiplier() * 0.35, tf);
                ElementalConstructAndProjectileManager.addField(world, drill, 1);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.GEO, 7.6f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.8, 4.2, 7.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            stats.totalDef(), def.burstMultiplier() * 0.72, tf, 2.0f, "kachina_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "⛏ TURBO DRILL FIELD (Enhanced Twirly AoE)!", Element.GEO.argbColor(), true, true);
                return true;
            }

            // === BATCH D: TRAVELERS, SNEZHNAYA, NOD-KRAI, LATE-MONDSTADT ===
            case "traveler_cryo" -> {
                // Glacial Starfall: orbiting Cryo hailstorm pulsing Cryo AoE + Energy restore + +12% active CRIT Rate!
                PersistentField hail = new PersistentField(GenshinNetworking.ZONE_TRAVELER_CRYO_HAIL, player.getUUID(),
                        "traveler_cryo", Element.CRYO, pos.x, pos.y, pos.z, 6.8f, 240, 22, scaling, def.burstMultiplier() * 0.38, tf);
                ElementalConstructAndProjectileManager.addField(world, hail, 1);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("trav_cryo_q_cr", "traveler_cryo", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).critRate(0.12));
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.CRYO, 7.4f, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                        "❄ GLACIAL STARFALL (+12% CR + Orbiting Hail)!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "alyosha" -> {
                // Aurora Tempest: towering Electro storm pillar pulsing continuous Electro arcs!
                Vec3 center = pos.add(flat.scale(3.4));
                PersistentField pillar = new PersistentField(GenshinNetworking.ZONE_ALYOSHA_TEMPEST, player.getUUID(),
                        "alyosha", Element.ELECTRO, center.x, pos.y, center.z, 7.2f, 240, 22, scaling, def.burstMultiplier() * 0.42, tf);
                ElementalConstructAndProjectileManager.addField(world, pillar, 1);
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.ELECTRO, 7.4f, false);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚡ AURORA TEMPEST PILLAR!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "danica" -> {
                // Tempest Guillotine: massive Electro claymore shockwave (+30% DMG vs Electro foes via A4)!
                Vec3 center = pos.add(flat.scale(3.2));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.ELECTRO, 8.4f, true);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CLAYMORE_SLAM,
                        center.x, pos.y + 1.1, center.z, yaw, 0f, 8.2f, 0.65f, Element.ELECTRO.rgbColor(), 3);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center.add(0, 1.0, 0), 16.0, 5.5, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    double bonus = (ci.hasA4Passive() && GenshinAttachments.getAura(mob).hasAura(Element.ELECTRO)) ? 1.30 : 1.0;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.burstMultiplier() * bonus, tf, 2.0f, "danica_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚡ TEMPEST GUILLOTINE!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "mitya" -> {
                // Tesla Singularity: pulsing Electro sphere chaining arcs continuously!
                Vec3 center = pos.add(flat.scale(3.4));
                PersistentField sing = new PersistentField(GenshinNetworking.ZONE_MITYA_SINGULARITY, player.getUUID(),
                        "mitya", Element.ELECTRO, center.x, pos.y, center.z, 7.6f, 240, 20, scaling, def.burstMultiplier() * 0.40, tf);
                ElementalConstructAndProjectileManager.addField(world, sing, 1);
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.ELECTRO, 7.6f, false);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚡ TESLA SINGULARITY!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "varka" -> {
                // Grand Master's Tempest: 12s Anemo+PECH Dual-Wield + relentless gale shockwaves + +20% Anemo/Phys party buff!
                ci.infusionTicks = Math.max(ci.infusionTicks, 240) + 46;
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("varka_q_anemo", "varka", true, false, Element.ANEMO,
                        GcsimBuffEngine.AttackKind.ANY, 260).dmgBonus(0.20));
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("varka_q_phys", "varka", true, false, Element.PHYSICAL,
                        GcsimBuffEngine.AttackKind.ANY, 260).dmgBonus(0.20));
                Element dualEl = CharacterKitSpecialExecutorPart2.resolveVarkaDualElement(data);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.2, pos.z, Element.ANEMO, 8.6f, 0.90f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(8.8, 4.8, 8.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier() * 0.65, tf, 2.0f, "varka_q_anemo", true, false, true, true);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, dualEl,
                            scaling, def.burstMultiplier() * 0.55, tf, 1.5f, "varka_q_dual", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.7, pos.z,
                        "✦ GRAND MASTER'S TEMPEST!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "illuga" -> {
                // Ironhold Tremor: pulsing Geo zone + +20% DEF + spawns Crystallize Shards!
                PersistentField trem = new PersistentField(GenshinNetworking.ZONE_ILLUGA_TREMOR, player.getUUID(),
                        "illuga", Element.GEO, pos.x, pos.y, pos.z, 7.2f, 240, 26, stats.totalDef(), def.burstMultiplier() * 0.42, tf);
                ElementalConstructAndProjectileManager.addField(world, trem, 1);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("illuga_q_def", "illuga", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).defPct(0.20));
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.GEO, 7.6f, true);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "✦ IRONHOLD TREMOR (+20% DEF)!", Element.GEO.argbColor(), true, true);
                return true;
            }
            case "jahoda" -> {
                // Moonlit Zephyr: pulsing Anemo windfield continuously swirling elements!
                Vec3 center = pos.add(flat.scale(3.2));
                PersistentField zeph = new PersistentField(GenshinNetworking.ZONE_JAHODA_ZEPHYR, player.getUUID(),
                        "jahoda", Element.ANEMO, center.x, pos.y, center.z, 7.4f, 240, 22, scaling, def.burstMultiplier() * 0.38, tf);
                ElementalConstructAndProjectileManager.addField(world, zeph, 1);
                AbilityVfxEngine.playVortex(world, center.x, pos.y + 0.2, center.z, Element.ANEMO, 7.6f, 0.85f);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z,
                        "✦ MOONLIT ZEPHYR!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "linnea" -> {
                // Starstone Cascade: rains Geo crystal shafts across the battlefield for 12s!
                Vec3 center = pos.add(flat.scale(3.6));
                PersistentField casc = new PersistentField(GenshinNetworking.ZONE_LINNEA_STARSTONE, player.getUUID(),
                        "linnea", Element.GEO, center.x, pos.y, center.z, 8.2f, 240, 20, stats.totalDef(), def.burstMultiplier() * 0.40, tf);
                ElementalConstructAndProjectileManager.addField(world, casc, 1);
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.GEO, 8.2f, true);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "✦ STARSTONE CASCADE!", 0xFFFFEA88, true, true);
                return true;
            }
            case "prune" -> {
                // Breeze Apothecary: full-party heal + Anemo swirl burst + A4 +15% Move Speed!
                float heal = (float) (5.0 + stats.totalAtk() * 0.45 * tf) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, heal, false);
                if (ci.hasA4Passive()) {
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, 240, 1, true, false));
                }
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.2, pos.z, Element.ANEMO, 7.6f, 0.85f);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, 18, 1.5, 0.8, 1.5, 0.04);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.8, 4.5, 7.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "prune_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "✦ BREEZE APOTHECARY (FULL HEAL + SPEED)!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "lohen" -> {
                // Winter Knight's Oath: 12s Cryo Polearm Infusion + A4 +15% CR vs Cryo + empowering CA/Plunge!
                ci.infusionTicks = 240;
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("lohen_q_ca", "lohen", false, false, Element.CRYO,
                        GcsimBuffEngine.AttackKind.CHARGED, 240).dmgBonus(0.35));
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("lohen_q_pl", "lohen", false, false, Element.CRYO,
                        GcsimBuffEngine.AttackKind.PLUNGE, 240).dmgBonus(0.40));
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.CRYO, 7.5f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.6, 4.2, 7.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "lohen_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                        "❄ WINTER KNIGHT'S OATH (12s CRYO INFUSION)!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    // ==================== 4. HELPERS & PER-TICK PART 3 MECHANICS ====================

    private static void fireKinichScalespikerCannon(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                    CharacterInstance ci, CharacterDef def, ComputedStats stats,
                                                    double scaling, LivingEntity foe) {
        data.kinichNightsoulCannonPts = 0;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 dst = foe != null ? foe.position().add(0, foe.getBbHeight() * 0.5, 0) : eye.add(look.scale(10.0));
        Vec3 diff = dst.subtract(eye);
        float bYaw = (float) Math.atan2(-diff.x, diff.z);
        float bPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KINICH_AJAW_BREATH,
                eye.x, eye.y - 0.1, eye.z, bYaw, bPitch, (float) Math.max(3.0, diff.length()), 0.55f, Element.DENDRO.rgbColor(), 0);
        AbilityVfxEngine.playBurstPillar(world, dst.x, dst.y - 0.5, dst.z, Element.DENDRO, 5.4f, true);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
        double a4Add = ci.hasA4Passive() ? stats.totalAtk() * 0.85 : 0.0;
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(dst, 8.4, 4.5, 8.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                    scaling + a4Add, def.skillMultiplier() * 2.15, tf, 2.0f, "kinich_scalespiker", true, false, false, true);
        }
        GenshinSounds.play(world, dst.x, dst.y, dst.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85f, 1.25f);
        GenshinNetworking.broadcastPopup(world, dst.x, dst.y + 1.8, dst.z, "🌿 SCALESPIKER CANNON!", Element.DENDRO.argbColor(), true, true);
    }

    private static void unleashFreminetShatteringPressure(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                           CharacterInstance ci, CharacterDef def, ComputedStats stats,
                                                           double scaling) {
        int lv = data.freminetPersLevel;
        data.freminetPersLevel = 0;
        data.freminetPersTimerTicks = 0;
        ci.skillRecastStep = 0;
        ci.skillRecastWindowTicks = 0;
        if (ci.hasA1Passive() && lv < 4) {
            ci.skillCooldownTicks = Math.max(0, def.skillCooldownTicks() - 20);
        }
        Vec3 pos = player.position();
        Vec3 flat = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        Vec3 cPos = pos.add(flat.scale(2.6));
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
        double shatBonus = data.gcsim.hasStatus("freminet_a4_shatter") ? 1.40 : 1.0;
        AbilityVfxEngine.playBurstPillar(world, cPos.x, pos.y, cPos.z, lv >= 4 ? Element.PHYSICAL : Element.CRYO, 5.2f, lv >= 4);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(cPos.add(0, 0.8, 0), 9.6, 4.4, 9.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            if (lv == 0) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, def.skillMultiplier() * 1.10, tf, 1.5f, "freminet_shatter_0", true, false, false, true);
            } else if (lv < 4) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, def.skillMultiplier() * (0.95 - lv * 0.15), tf, 1.0f, "freminet_shatter_cryo", true, false, false, true);
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PHYSICAL,
                        scaling, def.skillMultiplier() * (0.45 + lv * 0.28) * shatBonus, tf, 0f, "freminet_shatter_phys", true, false, false, true);
            } else {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PHYSICAL,
                        scaling, def.skillMultiplier() * 2.25 * shatBonus, tf, 0f, "freminet_shatter_max", true, false, false, true);
            }
        }
        GenshinSounds.playCharacterSkill(world, cPos, "freminet", Element.CRYO, lv >= 4);
        GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.3, cPos.z,
                lv >= 4 ? "🐧 LV.4 SHATTERING PRESSURE SMASH!" : ("🐧 SHATTERING PRESSURE LV." + lv + "!"),
                lv >= 4 ? 0xFFFFFFFF : Element.CRYO.argbColor(), lv >= 4, true);
        PartyManager.grantElementalParticles(player, Element.CRYO, 2);
    }

    /** Called every server tick from CharacterKitSpecialExecutorPart2.tickServerCustomStates! */
    public static void tickServerCustomStatesPart3(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        CharacterInstance active = data.getActiveCharacter();
        String actId = active != null ? active.characterId : "";
        long time = world.getGameTime();
        Vec3 pos = player.position();

        // 1. Tartaglia Melee elapsed timer + forced 45s CD if full 30s stance expires!
        CharacterInstance tart = data.roster.get("tartaglia");
        if (tart != null && tart.infusionTicks > 0 && data.tartagliaMeleeTicks > 0) {
            data.tartagliaMeleeTicks++;
            if (tart.infusionTicks == 1) {
                int maxCd = tart.constellation >= 1 ? 720 : 900; // 45s timeout penalty (-20% C1)!
                tart.skillCooldownTicks = Math.max(tart.skillCooldownTicks, maxCd);
                data.tartagliaMeleeTicks = 0;
            }
        }

        // 2. Xiao Q Bane of All Evil continuous 2% HP/s drain (drives Vermillion / MH 4pc!)
        if ("xiao".equals(actId) && active != null && active.infusionTicks > 0 && player.getHealth() > 2.0f) {
            data.xiaoQDrainAccum++;
            if (data.xiaoQDrainAccum >= 20) {
                data.xiaoQDrainAccum = 0;
                float drain = Math.max(0.25f, player.getMaxHealth() * 0.02f);
                float nextHp = Math.max(1.5f, player.getHealth() - drain);
                player.setHealth(nextHp);
                active.currentHp = nextHp;
                com.genshincraft.gcsim.GcsimCombatBridge.onHpDecreased(data, active);
            }
        } else {
            data.xiaoQDrainAccum = 0;
        }

        // 3. Mavuika Off-Field Ring of Searing Radiance periodic Pyro strike every 2.0s (40 ticks)!
        if (data.mavuikaSunringTicks > 0 && data.mavuikaBikeTicks <= 0 && data.mavuikaSunringDotCd <= 0 && data.isInParty("mavuika")) {
            CharacterInstance mav = data.roster.get("mavuika");
            if (mav != null) {
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(10.0, 5.0, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                if (target != null) {
                    data.mavuikaSunringDotCd = 40;
                    ComputedStats mSt = data.computeStats(mav);
                    double tf = CharacterDef.talentLevelFactor(mav.effectiveSkillTalent());
                    AbilityVfxEngine.playBurstPillar(world, target.getX(), target.getY(), target.getZ(), Element.PYRO, 3.8f, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(3.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, mav, mSt, Element.PYRO,
                                mSt.totalAtk(), 1.15, tf, 1.0f, "mavuika_sunring_offfield", true, false, false, false);
                    }
                }
            }
        }

        // 4. Iansan Q Kinetic Energy Scale: scales party Flat ATK buff dynamically by player movement!
        if (data.iansanBurstTicks > 0 && data.isInParty("iansan")) {
            if (!Double.isNaN(data.iansanLastX)) {
                double moved = Math.hypot(pos.x - data.iansanLastX, pos.z - data.iansanLastZ);
                if (moved > 0.06) {
                    data.iansanKineticScore = Math.min(100f, data.iansanKineticScore + (float) (moved * 18.0));
                } else {
                    data.iansanKineticScore = Math.max(15f, data.iansanKineticScore - 0.85f);
                }
            }
            data.iansanLastX = pos.x;
            data.iansanLastZ = pos.z;
            if (time % 10 == 0) {
                CharacterInstance ian = data.roster.get("iansan");
                if (ian != null) {
                    ComputedStats iSt = data.computeStats(ian);
                    double scale = 0.25 + 0.75 * (data.iansanKineticScore / 100.0);
                    double flatAtk = Math.min(iSt.baseAtk() * 0.65, iSt.totalAtk() * 0.32) * scale;
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("iansan_q_kinetic_atk", "iansan", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 20).flatAtk(flatAtk));
                }
            }
        }

        // 5. Yanfei Q Brilliance: regenerates +1 Scarlet Seal every 1.0s (20 ticks)!
        if ("yanfei".equals(actId) && active != null && data.gcsim.hasStatus("yanfei_brilliance") && time % 20 == 0) {
            int maxSeals = active.constellation >= 6 ? 4 : 3;
            if (data.yanfeiSealCount < maxSeals) {
                data.yanfeiSealCount++;
                data.yanfeiSealTicks = 200;
                data.gcsim.setStacks("yanfei_seals", "yanfei", data.yanfeiSealCount, maxSeals);
            }
        }

        // 6. Dehya Redmane's Blood safe bleed + A4 Stalwart and True auto-heal when <40% HP!
        if (data.dehyaRedmanePool > 0.05f && time % 20 == 0 && data.isInParty("dehya")) {
            CharacterInstance deh = data.roster.get("dehya");
            if (deh != null && !deh.ko) {
                float bleed = Math.min(data.dehyaRedmanePool, Math.max(0.25f, data.dehyaRedmanePool * 0.15f));
                data.dehyaRedmanePool -= bleed;
                deh.currentHp = Math.max(1.0f, deh.currentHp - bleed);
                if (deh == active && player.isAlive()) {
                    player.setHealth(Math.max(1.0f, deh.currentHp));
                }
            }
        }
        if (data.dehyaA4CdTicks <= 0 && data.isInParty("dehya")) {
            CharacterInstance deh = data.roster.get("dehya");
            if (deh != null && !deh.ko && deh.hasA4Passive()) {
                ComputedStats dSt = data.computeStats(deh);
                if (deh.currentHp > 0.1f && deh.currentHp < dSt.maxHp() * 0.40) {
                    data.dehyaA4CdTicks = 400; // 20s CD
                    PartyManager.healCharacter(player, deh, (float) (dSt.maxHp() * 0.45), false);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "🔥 DEHYA A4: STALWART HEAL!", Element.PYRO.argbColor(), false, true);
                }
            }
        }

        // 7. Chevreuse E 12s HoT, Escoffier Q 9s Rehab Diet HoT, Gaming A1 post-plunge HoT!
        if (data.chevreuseHotTicks > 0 && time % 40 == 0 && data.isInParty("chevreuse")) {
            CharacterInstance chev = data.roster.get("chevreuse");
            if (chev != null) {
                ComputedStats cSt = data.computeStats(chev);
                PartyManager.healCharacter(player, active, (float) (1.2 + cSt.maxHp() * 0.075), false);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.4, pos.z, 2, 0.35, 0.25, 0.35, 0.02);
            }
        }
        if (data.escoffierHotTicks > 0 && time % 20 == 0 && data.isInParty("escoffier")) {
            CharacterInstance esc = data.roster.get("escoffier");
            if (esc != null) {
                ComputedStats eSt = data.computeStats(esc);
                PartyManager.healCharacter(player, active, (float) (0.9 + eSt.totalAtk() * 0.14), false);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.4, pos.z, 2, 0.35, 0.25, 0.35, 0.02);
            }
        }
        if (data.gamingA1HotTicks > 0 && time % 16 == 0 && data.isInParty("gaming")) {
            CharacterInstance gam = data.roster.get("gaming");
            if (gam != null) {
                ComputedStats gSt = data.computeStats(gam);
                PartyManager.healCharacter(player, gam, (float) (gSt.maxHp() * 0.06), false);
            }
        }
        if (data.xilonenBurstTicks > 0 && time % 30 == 0 && data.isInParty("xilonen")) {
            CharacterInstance xil = data.roster.get("xilonen");
            if (xil != null) {
                ComputedStats xSt = data.computeStats(xil);
                PartyManager.healCharacter(player, active, (float) (1.6 + xSt.totalDef() * 0.16 * (1.0 + xSt.healingBonus())), false);
                world.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.4, pos.z, 3, 0.35, 0.25, 0.35, 0.02);
            }
        }

        // 8. Navia Hold-E helper: vacuum nearby Crystallize Shards when casting Navia Hold-E!
        // (Handled directly via handleNaviaHoldVacuum called from Part2!)
    }

    /** Navia Hold-E shard vacuum: pulls Crystallize shards within 10 blocks straight into Navia for Crystal Shrapnel! */
    public static void handleNaviaHoldVacuum(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        int pulled = 0;
        for (CrystallizeShardEntity shard : world.getEntitiesOfClass(CrystallizeShardEntity.class,
                player.getBoundingBox().inflate(10.0), CrystallizeShardEntity::isAlive)) {
            shard.setPos(player.getX(), player.getY() + 0.5, player.getZ());
            data.gcsim.addStacks("navia_shrapnel", "navia", 1, 6);
            pulled++;
        }
        if (pulled > 0) {
            GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.3, player.getZ(),
                    "💎 VACUUMED +" + pulled + " SHRAPNEL!", Element.GEO.argbColor(), false, true);
        }
    }
}
