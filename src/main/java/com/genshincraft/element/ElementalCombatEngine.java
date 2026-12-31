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
    private static final ThreadLocal<Integer> INTERNAL_GENSHIN_DAMAGE_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> INTERNAL_TRANSFORMATIVE_REACTION_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Element> CURRENT_INTERNAL_HIT_ELEMENT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> CURRENT_INTERNAL_HIT_LUNAR = ThreadLocal.withInitial(() -> false);

    private ElementalCombatEngine() {}

    /** True while ElementalCombatEngine is dispatching internal skill, burst, reaction, or Lunar damage. */
    public static boolean isInternalGenshinDamage() {
        return INTERNAL_GENSHIN_DAMAGE_DEPTH.get() > 0;
    }

    /** True while ElementalCombatEngine is dispatching Transformative Reaction damage (allowed & +50% on Luminescent targets!). */
    public static boolean isInternalTransformativeReactionDamage() {
        return INTERNAL_TRANSFORMATIVE_REACTION_DEPTH.get() > 0;
    }

    /** Returns the active Genshin Element during an internal Genshin hit, or null for vanilla damage. */
    public static Element getCurrentInternalHitElement() {
        return CURRENT_INTERNAL_HIT_ELEMENT.get();
    }

    /** True while dispatching a Lunar reaction hit (Lunar-Bloom, Lunar-Charged, Lunar-Crystallize) — shreds Wild Hunt Gray HP 3x! */
    public static boolean isCurrentInternalHitLunar() {
        return Boolean.TRUE.equals(CURRENT_INTERNAL_HIT_LUNAR.get());
    }

    private static boolean applyInternalGenshinHurt(ServerLevel world, LivingEntity target, DamageSource source, float amount,
                                                    Element element, boolean lunar) {
        Element prevEl = CURRENT_INTERNAL_HIT_ELEMENT.get();
        boolean prevLunar = Boolean.TRUE.equals(CURRENT_INTERNAL_HIT_LUNAR.get());
        INTERNAL_GENSHIN_DAMAGE_DEPTH.set(INTERNAL_GENSHIN_DAMAGE_DEPTH.get() + 1);
        CURRENT_INTERNAL_HIT_ELEMENT.set(element);
        CURRENT_INTERNAL_HIT_LUNAR.set(lunar);
        try {
            return target.hurtServer(world, source, amount);
        } finally {
            INTERNAL_GENSHIN_DAMAGE_DEPTH.set(Math.max(0, INTERNAL_GENSHIN_DAMAGE_DEPTH.get() - 1));
            CURRENT_INTERNAL_HIT_ELEMENT.set(prevEl);
            CURRENT_INTERNAL_HIT_LUNAR.set(prevLunar);
        }
    }

    private static boolean applyInternalTransformativeHurt(ServerLevel world, LivingEntity target, DamageSource source, float amount,
                                                           Element element, boolean lunar) {
        Element prevEl = CURRENT_INTERNAL_HIT_ELEMENT.get();
        boolean prevLunar = Boolean.TRUE.equals(CURRENT_INTERNAL_HIT_LUNAR.get());
        INTERNAL_GENSHIN_DAMAGE_DEPTH.set(INTERNAL_GENSHIN_DAMAGE_DEPTH.get() + 1);
        INTERNAL_TRANSFORMATIVE_REACTION_DEPTH.set(INTERNAL_TRANSFORMATIVE_REACTION_DEPTH.get() + 1);
        CURRENT_INTERNAL_HIT_ELEMENT.set(element);
        CURRENT_INTERNAL_HIT_LUNAR.set(lunar);
        try {
            return target.hurtServer(world, source, amount);
        } finally {
            INTERNAL_TRANSFORMATIVE_REACTION_DEPTH.set(Math.max(0, INTERNAL_TRANSFORMATIVE_REACTION_DEPTH.get() - 1));
            INTERNAL_GENSHIN_DAMAGE_DEPTH.set(Math.max(0, INTERNAL_GENSHIN_DAMAGE_DEPTH.get() - 1));
            CURRENT_INTERNAL_HIT_ELEMENT.set(prevEl);
            CURRENT_INTERNAL_HIT_LUNAR.set(prevLunar);
        }
    }

    /** True for Bosses (Ender Dragon, Wither, Warden, Elder Guardian, or >= 150 HP boss mobs) which are immune to Freeze! TrainingDummyEntity and Players are NOT freeze-immune so Freeze can be tested cleanly on Dummies! */
    public static boolean isFreezeImmune(LivingEntity mob) {
        if (mob == null) return true;
        if (mob instanceof Player || mob instanceof com.genshincraft.entity.TrainingDummyEntity) return false;
        return mob instanceof EnderDragon
                || mob instanceof WitherBoss
                || mob instanceof Warden
                || mob instanceof ElderGuardian
                || mob.getMaxHealth() >= 150.0f;
    }

    /** True if {@code mob} is a boss or immovable dummy that resists knockback effects (e.g., Ayaka Q). */
    public static boolean isBossEntity(LivingEntity mob) {
        if (mob == null) return false;
        if (mob instanceof Player) return false;
        return isFreezeImmune(mob)
                || mob instanceof com.genshincraft.entity.TrainingDummyEntity
                || mob.getMaxHealth() >= 100.0f;
    }

    /** True if {@code target} is a tamed dog (Wolf) that must never be affected by Genshin attacks or reactions. */
    public static boolean isProtectedTamedDog(LivingEntity target) {
        return target instanceof net.minecraft.world.entity.animal.wolf.Wolf wolf && wolf.isTame();
    }

    /**
     * Pure, testable PvP & Player Elemental/Physical RES bonus from active Artifact Sets & Party Resonances:
     * - Defender's Will 4pc: +30% Elemental RES for every unique element present in the defender's party!
     * - Lavawalker 2pc: +40% Pyro RES
     * - Thundersoother 2pc: +40% Electro RES
     * - Protective Canopy Resonance (4 unique party elements): +15% ALL Elemental & Physical RES
     */
    public static double computePlayerDefenseRes(PlayerGenshinData defData, CharacterInstance defChar, Element incomingEl) {
        if (defData == null || defChar == null || incomingEl == null) return 0.0;
        ComputedStats defStats = defData.computeStats(defChar);
        if (defStats == null) return 0.0;
        double res = 0.0;
        java.util.List<Element> partyEls = defData.getPartyElements();
        // Defender's Will 4pc: +30% Elemental RES per unique element in party!
        if (incomingEl != Element.PHYSICAL && defStats.hasFourPiece(ArtifactSet.DEFENDERS_WILL)
                && partyEls.contains(incomingEl)) {
            res += 0.30;
        }
        // Lavawalker 2pc: +40% Pyro RES
        if (incomingEl == Element.PYRO && defStats.activeTwoPieceSets().contains(ArtifactSet.LAVAWALKER)) {
            res += 0.40;
        }
        // Thundersoother 2pc: +40% Electro RES
        if (incomingEl == Element.ELECTRO && defStats.activeTwoPieceSets().contains(ArtifactSet.THUNDERSOOTHER)) {
            res += 0.40;
        }
        // Protective Canopy (4 unique elements in party): +15% ALL RES!
        if (partyEls.size() >= 4 && new java.util.HashSet<>(partyEls).size() >= 4) {
            res += 0.15;
        }
        return res;
    }

    public static double computePlayerDefenseRes(LivingEntity target, Element incomingEl) {
        if (!(target instanceof ServerPlayer sp) || incomingEl == null) return 0.0;
        PlayerGenshinData defData = GenshinAttachments.getPlayerData(sp);
        CharacterInstance defChar = defData.getActiveCharacter();
        return computePlayerDefenseRes(defData, defChar, incomingEl);
    }

    /**
     * Pure, testable Shield Strength bonus from Defender's active Artifact Sets, Weapons, & Resonances:
     * - Retracing Bolide 2pc: +35% Shield Strength
     * - Tenacity of the Millelith 4pc & Shield-Strength Weapon buffs (gcsim timed mods): +30%+
     * - Geo Resonance (2+ Geo in party): +15% Shield Strength
     * - Illuga A1 (in party): +20% Shield Strength
     */
    public static double computePlayerShieldStrength(PlayerGenshinData defData, CharacterInstance defChar) {
        if (defData == null || defChar == null) return 0.0;
        ComputedStats defStats = defData.computeStats(defChar);
        if (defStats == null) return 0.0;
        double str = 0.0;
        if (defStats.activeTwoPieceSets().contains(ArtifactSet.RETRACING_BOLIDE)) {
            str += 0.35;
        }
        str += Math.max(0.0, defData.gcsim.summarizeForCharacter(defChar.characterId, true).shieldStrength());
        long geoCount = defData.getPartyElements().stream().filter(e -> e == Element.GEO).count();
        if (geoCount >= 2) {
            str += 0.15;
        }
        if (defData.isInParty("illuga")) {
            str += 0.20;
        }
        com.genshincraft.weapon.WeaponInstance defWep = defData.getEquippedWeapon(defChar);
        if (defWep != null) {
            int siphLv = defWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CRIMSON_SIPHON);
            if (siphLv > 0) str += 0.05 * siphLv;
            int aegisWepLv = defWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CRYSTAL_AEGIS);
            if (aegisWepLv > 0) str += 0.07 * aegisWepLv;
        }
        return str;
    }

    public static double computePlayerShieldStrength(LivingEntity target) {
        if (!(target instanceof ServerPlayer sp)) return 0.0;
        PlayerGenshinData defData = GenshinAttachments.getPlayerData(sp);
        CharacterInstance defChar = defData.getActiveCharacter();
        return computePlayerShieldStrength(defData, defChar)
                + com.genshincraft.enchantment.GenshinCustomEnchantments.aegisWardShieldStrengthBonus(sp);
    }

    /**
     * Scales a defending player's effective target level in PvP based on bonus Artifact/Set/Food DEF%
     * (e.g. Defender's Will 2pc +30% DEF, Husk +30%/+54% DEF) so DEF-scaling sets visibly mitigate DEF-respecting hits!
     */
    public static int computeEffectiveTargetLevel(LivingEntity target, int baseTargetLevel) {
        if (!(target instanceof ServerPlayer sp)) return baseTargetLevel;
        PlayerGenshinData defData = GenshinAttachments.getPlayerData(sp);
        CharacterInstance defChar = defData.getActiveCharacter();
        if (defChar == null) return baseTargetLevel;
        ComputedStats defStats = defData.computeStats(defChar);
        if (defStats == null || defStats.baseDef() <= 0.01) return baseTargetLevel;
        double extraDefRatio = Math.max(0.0, (defStats.totalDef() / defStats.baseDef()) - 1.0);
        return baseTargetLevel + (int) Math.min(260, Math.round((baseTargetLevel + 100.0) * extraDefRatio * 0.50));
    }

    /** Authentic 3-branch Genshin RES multiplier (negative RES halved, >=75% RES hyperbolic diminishing returns). */
    public static double computeResMultiplier(double baseRes, double resShred) {
        double netRes = baseRes - resShred;
        if (netRes < 0.0) return 1.0 - (netRes / 2.0);
        if (netRes < 0.75) return 1.0 - netRes;
        return 1.0 / (4.0 * netRes + 1.0);
    }

    /** True if {@code attacker} is allowed to hit {@code target} (protects tamed dogs & friendly Baron Bunny; respects PvP rules; never self-hits). */
    public static boolean canAffectEntity(ServerPlayer attacker, LivingEntity target) {
        if (target == null || !target.isAlive()) return false;
        if (target == attacker) return false;
        if (isProtectedTamedDog(target)) return false;
        if (target instanceof com.genshincraft.entity.BaronBunnyEntity) return false;
        if (target instanceof ServerPlayer other) {
            return attacker != null && attacker.canHarmPlayer(other);
        }
        return true;
    }

    /**
     * Pure geometric weakspot / headshot test for Bow attacks: returns true when the attacker's aim ray
     * intersects the target's upper head bounding region (upper ~32% / around {@code eyeY}).
     */
    public static boolean isRayHittingHeadRegion(Vec3 rayOrigin, Vec3 rayDir, AABB entityBox, double eyeY) {
        if (rayOrigin == null || rayDir == null || entityBox == null) return false;
        double len = rayDir.length();
        if (len < 1.0e-5) return false;
        Vec3 dir = rayDir.scale(1.0 / len);
        double height = Math.max(0.25, entityBox.maxY - entityBox.minY);
        double headBottom = Math.min(eyeY - Math.max(0.16, height * 0.14), entityBox.maxY - Math.max(0.32, height * 0.32));
        headBottom = Math.max(entityBox.minY + height * 0.56, headBottom);
        AABB headBox = new AABB(
                entityBox.minX - 0.08, headBottom, entityBox.minZ - 0.08,
                entityBox.maxX + 0.08, entityBox.maxY + 0.12, entityBox.maxZ + 0.08
        );
        Vec3 rayEnd = rayOrigin.add(dir.scale(28.0));
        return headBox.contains(rayOrigin) || headBox.clip(rayOrigin, rayEnd).isPresent();
    }

    /** Returns true if a Bow character's shot from {@code attacker} hits {@code target}'s head (guaranteed CRIT!). */
    public static boolean isBowHeadshot(ServerPlayer attacker, LivingEntity target) {
        if (attacker == null || target == null) return false;
        return isRayHittingHeadRegion(attacker.getEyePosition(), attacker.getLookAngle(), target.getBoundingBox(), target.getEyeY());
    }

    private static boolean isDirectBowShotKey(String icdKey) {
        if (icdKey == null) return true;
        return !icdKey.contains("bloom")
                && !icdKey.contains("cluster")
                && !icdKey.contains("collapse")
                && !icdKey.contains("plunge")
                && !icdKey.contains("coord");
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
        if (attacker != null) {
            com.genshincraft.archive.ArchiveCatalog.recordEntityEncounter(attacker, target, true);
            if (!attacker.isCreative()) {
                GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
            }
        }

        // Photo + Cryo (Luminescence):
        // - Luminescent ATTACKER cannot deal damage.
        // - Luminescent TARGET still allows elemental applications & reactions, is immune to direct DMG,
        //   and takes ONLY Transformative reaction damage (+50% DMG)!
        AuraState aura = GenshinAttachments.getAura(target);
        if (attacker != null && GenshinAttachments.getAura(attacker).isLuminescent()) {
            GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.55, target.getZ(),
                    "✧ LUMINESCENT", ReactionType.LUMINESCENCE.argbColor(), false, true);
            return 0.0;
        }
        boolean targetLuminescent = aura.isLuminescent();
        // Optional OP sandbox imbue (/genshin imbue photo|abyss) for testing Photo & Abyss reactions directly
        if (attacker != null && element != Element.PHYSICAL) {
            String imbue = GenshinAttachments.getPlayerData(attacker).sandboxImbueElement;
            if (imbue != null && !imbue.isEmpty()) {
                Element imbueEl = Element.fromId(imbue);
                if (imbueEl == Element.PHOTO || imbueEl == Element.ABYSS) {
                    element = imbueEl;
                }
            }
        }
        long nowTick = world.getGameTime();
        boolean passesIcd = aura.checkAndConsumeIcd(icdKey, nowTick, ignoreIcd);

        double reactionDmgBonus = 0.0;
        if (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) && element == Element.PYRO) reactionDmgBonus += 0.40;
        if (stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER) && element == Element.ANEMO) reactionDmgBonus += 0.60;
        if (stats.hasFourPiece(ArtifactSet.THUNDERING_FURY) && element == Element.ELECTRO) reactionDmgBonus += 0.40;
        if (stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST)) reactionDmgBonus += 0.80;

        if (element == Element.PYRO || element == Element.ELECTRO) {
            triggerNearbyDendroCores(world, attacker, target.position(), element, charInst.level, stats.em(), reactionDmgBonus);
        } else if (element == Element.GEO) {
            triggerSolidifyOnNearbyBlooms(world, attacker, target.position(), 5.0, charInst.level, stats.em(), reactionDmgBonus);
        } else if (element == Element.ANEMO) {
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerSandstorm(
                    world, attacker, target.position(), 5.2, charInst.level, stats.em(), reactionDmgBonus);
        } else if (element == Element.CRYO) {
            freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
            if (attacker != null && attacker.distanceToSqr(target) <= 25.0) {
                freezeWaterLayerAround(world, attacker.getX(), attacker.getY(), attacker.getZ(), 1);
            }
        } else if (element == Element.PHOTO) {
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerDiffraction(
                    world, attacker, target.position(), 5.2, charInst.level, stats.em(), reactionDmgBonus);
            com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerGrowthOnNearbyBlooms(
                    world, target.position(), 5.2, gaugeUnits);
        }
        // Notify Dendro Traveler's Lea Lotus Lamp (Hydro/Electro/Pyro transfiguration!), Albedo Solar Isotoma Blossom, & Natlan Nightsoul Burst!
        if (element == Element.HYDRO || element == Element.ELECTRO || element == Element.PYRO) {
            com.genshincraft.world.ElementalConstructAndProjectileManager.notifyElementNearDendroLamp(world, target.position(), element);
        }
        if (attacker != null && !icdKey.startsWith("albedo_blossom")) {
            com.genshincraft.world.ElementalConstructAndProjectileManager.triggerAlbedoBlossomIfInRange(world, attacker, target);
        }
        if (attacker != null && element != Element.PHYSICAL) {
            PlayerGenshinData pdNs = GenshinAttachments.getPlayerData(attacker);
            if (pdNs.gcsim.tryTriggerNightsoulBurst(pdNs)) {
                GenshinNetworking.broadcastPopup(world, attacker.getX(), attacker.getY() + 2.2, attacker.getZ(),
                        "✦ NIGHTSOUL BURST!", element.argbColor(), true, true);
                com.genshincraft.character.AbilityVfxEngine.playShockwave(world, attacker.getX(), attacker.getY() + 0.3, attacker.getZ(), element, 4.5f, 0.42f);
            }
        }
        if (element == Element.ELECTRO) {
            com.genshincraft.world.SandstormAndRimegrassManager.onElectroHitInSporefield(world, attacker, target);
        }

        boolean hadInfraredBefore = aura.getInfraredCharges() > 0;
        boolean suppressReplica = target instanceof com.genshincraft.entity.ReplicaEntity;
        ReactionCalculator.ApplicationResult appResult = passesIcd
                ? ReactionCalculator.applyElement(aura, element, gaugeUnits, charInst.level, stats.em(), reactionDmgBonus, isBlunt, target instanceof Player, suppressReplica)
                : new ReactionCalculator.ApplicationResult(false, List.of());

        int targetLevel = computeEffectiveTargetLevel(target, estimateMobLevel(target));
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
        com.genshincraft.weapon.WeaponInstance eqWeapon = pDataBridge != null ? pDataBridge.getEquippedWeapon(charInst) : null;
        var gcsimKind = com.genshincraft.gcsim.GcsimCombatBridge.classifyAttack(icdKey, isNormal, isBurst);
        var gcsimHit = com.genshincraft.gcsim.GcsimCombatBridge.evaluateAllHitBonuses(
                attacker, pDataBridge, charInst, stats, target, aura, element, gcsimKind);

        // Genshin Weapon Enchantment live combat bonuses (all 40 enchants: DEF Ignore, Attack-type/Execute/Boss/First-Strike/Reaction DMG!)
        double wepEnchDefIgnore = 0.0;
        double wepEnchDmgBonus = 0.0;
        double wepEnchCritRate = 0.0;
        int breachLv = eqWeapon != null ? eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SHATTERING_BREACH) : 0;
        if (breachLv > 0) {
            wepEnchDefIgnore = Math.min(0.75, 0.04 * breachLv);
        }
        if (eqWeapon != null) {
            int harmLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.HARMONIC_SKILL);
            if (harmLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL) {
                wepEnchDmgBonus += 0.06 * harmLv;
            }
            int oathLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.OATHSWORN_CHARGE);
            if (oathLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.CHARGED) {
                wepEnchDmgBonus += 0.09 * oathLv;
            }
            int starfallLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.STARFALL_PLUNGE);
            if (starfallLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.PLUNGE) {
                wepEnchDmgBonus += 0.14 * starfallLv;
            }
            int catacLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CATACLYSMIC_FINALE);
            if (catacLv > 0 && isBurst) {
                wepEnchCritRate += 0.03 * catacLv;
            }
            int skyLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SKYWARD_MOMENTUM);
            if (skyLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.PLUNGE) {
                wepEnchDmgBonus += 0.10 * skyLv;
            }
            int execLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ABYSSAL_EXECUTION);
            if (execLv > 0) {
                if (target.getHealth() < target.getMaxHealth() * 0.50f) {
                    wepEnchDmgBonus += 0.08 * execLv;
                }
                if (isBossEntity(target) || com.genshincraft.world.LocalLegendManager.isLocalLegend(target)) {
                    wepEnchDmgBonus += 0.05 * execLv;
                }
            }
            int titanLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.TITAN_BANE);
            if (titanLv > 0 && (isBossEntity(target)
                    || com.genshincraft.world.LocalLegendManager.isLocalLegend(target)
                    || com.genshincraft.world.AbyssalDomainManager.isArenaMob(target))) {
                wepEnchDmgBonus += 0.09 * titanLv;
            }
            int firstLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.FIRST_STRIKE);
            if (firstLv > 0 && target.getHealth() >= target.getMaxHealth() * 0.80f) {
                wepEnchDmgBonus += 0.10 * firstLv;
                wepEnchCritRate += 0.05 * firstLv;
            }
            int masteryLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ASTRAL_MASTERY);
            if (masteryLv > 0) {
                reactionDmgBonus += 0.06 * masteryLv;
            }
            int vaporLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VAPOR_OVERDRIVE);
            if (vaporLv > 0 && appResult.totalAmplifyingMultiplier() > 1.0) {
                wepEnchDmgBonus += 0.08 * vaporLv;
            }
            int sparkLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CATALYST_SPARK);
            if (sparkLv > 0) {
                reactionDmgBonus += 0.09 * sparkLv;
                if (appResult.totalAdditiveBonus() > 0.0) {
                    wepEnchDmgBonus += 0.09 * sparkLv;
                }
            }
            int lunarLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.LUNAR_CONVERGENCE);
            if (lunarLv > 0 && (element == Element.PHOTO || element == Element.ABYSS
                    || appResult.reactions().stream().anyMatch(r -> r.type().name().startsWith("LUNAR_")))) {
                reactionDmgBonus += 0.10 * lunarLv;
                wepEnchDmgBonus += 0.10 * lunarLv;
            }
            int rendLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VIRIDESCENT_REND);
            if (rendLv > 0 && element != Element.PHYSICAL) {
                aura.applyNamedResShred("wep_viridescent_rend", element, Math.min(0.45, 0.03 * rendLv), 120);
            }
        }

        double targetDefShred = aura.getTotalDefShred();
        double effectiveDefReduction = Math.min(0.90, 1.0 - (1.0 - targetDefShred) * (1.0 - Math.min(0.85, defIgnore + gcsimHit.extraDefIgnore() + wepEnchDefIgnore)));

        double dmgBonus = stats.dmgBonusFor(element, isNormal, isBurst) + gcsimHit.extraDmgBonus() + wepEnchDmgBonus;
        double critRate = stats.critRate() + gcsimHit.extraCritRate() + wepEnchCritRate;
        double critDmg = stats.critDmg() + gcsimHit.extraCritDmg();

        // Authentic Genshin Bow Weakspot: hitting ANY enemy's head with a Bow shot guarantees a CRIT!
        boolean bowHeadshot = attacker != null
                && isNormal
                && !isBurst
                && charInst.def().weaponType() == com.genshincraft.character.WeaponType.BOW
                && !("tartaglia".equals(charInst.characterId) && charInst.infusionTicks > 0)
                && isDirectBowShotKey(icdKey)
                && isBowHeadshot(attacker, target);
        if (bowHeadshot) {
            critRate = 1.0;
        }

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
            // Authentic Shenhe C6 (Mystical Abandon): Normal & Charged Attacks do NOT consume Icy Quill charges!
            // Authentic Shenhe C4 (Insight): each Quill trigger grants a Skyfrost Mantra stack (up to 50 -> +5% E DMG/stack)!
            if (element == Element.CRYO && pDataPre.shenheQuillCharges > 0 && pDataPre.isInParty("shenhe")) {
                flatKitBonus += pDataPre.shenheQuillBonus;
                CharacterInstance shenheInst = pDataPre.roster.get("shenhe");
                boolean keepQuill = shenheInst != null && shenheInst.constellation >= 6
                        && (gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL
                        || gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.CHARGED);
                if (!keepQuill) {
                    pDataPre.shenheQuillCharges--;
                }
                if (shenheInst != null && shenheInst.constellation >= 4) {
                    pDataPre.gcsim.addStacks("shenhe_c4_mantra", "shenhe", 1, 50);
                }
            }
            // Yun Jin Flying Cloud Flag: boosts party Normal Attacks with flat DEF-scaled bonus!
            if (isNormal && pDataPre.yunjinFlagTicks > 0 && pDataPre.isInParty("yunjin")) {
                flatKitBonus += pDataPre.yunjinFlagBonus;
            }
        }

        double defenderBaseRes = 0.10 + computePlayerDefenseRes(target, element);
        StatCalculator.DamageRoll roll = StatCalculator.calculateDamage(
                scalingStat, motionValue, talentLevelFactor,
                charInst.def().constellationPowerFactor(charInst.constellation),
                appResult.totalAdditiveBonus() + flatKitBonus + gcsimHit.extraFlatDmg(), dmgBonus, critRate, critDmg,
                appResult.totalAmplifyingMultiplier(), charInst.level, targetLevel,
                effectiveDefReduction, defenderBaseRes, aura.getTotalResShred(element), RNG
        );

        double finalDmg = roll.finalDamage();
        // Apply Photo & Abyss vulnerability multipliers: Purify (1.5x Photo/Abyss), Ultraviolet (+30%+0.03%*EM elemental), Disrupt (+60% ALL DMG)!
        finalDmg *= aura.getPurifyDmgMultiplier(element);
        finalDmg *= aura.getUltravioletElementalDmgMultiplier(element);
        if (aura.isDisrupted()) {
            finalDmg *= 1.60;
        }
        // Mob holding ANY of the 7 Elemental Shields (including vanilla Dendro Shield!) blocks until broken by counter-elements!
        if (!(target instanceof ServerPlayer)) {
            EquipmentSlot shieldSlot = ElementalShieldItem.elementOf(target.getItemBySlot(EquipmentSlot.OFFHAND)) != null
                    ? EquipmentSlot.OFFHAND
                    : (ElementalShieldItem.elementOf(target.getItemBySlot(EquipmentSlot.MAINHAND)) != null ? EquipmentSlot.MAINHAND : null);
            if (shieldSlot != null) {
                ItemStack shieldStack = target.getItemBySlot(shieldSlot);
                Element shieldEl = ElementalShieldItem.elementOf(shieldStack);
                double breakMult = ElementalShieldItem.shieldBreakMultiplier(shieldEl, element, isBlunt)
                        * (1.0 + 0.12 * breachLv);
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

        if (!targetLuminescent) {
            target.setInvulnerableTime(0);
            DamageSource source = attacker != null
                    ? world.damageSources().playerAttack(attacker)
                    : world.damageSources().magic();
            applyInternalGenshinHurt(world, target, source, (float) finalDmg, element, false);
            if (com.genshincraft.world.LocalLegendManager.isLocalLegend(target)) {
                com.genshincraft.world.LocalLegendManager.onLegendDamaged(world, target, attacker, element, isBlunt);
            }
            // Photosynthesis records taken damage for its 3-second 10% Dendro burst!
            aura.recordPhotosynthesisDamage(finalDmg);
        }
        // Infrared: next 3 elemental DMG instances queue a 1-second delayed 1U Pyro + 3x Burn AoE flare!
        if (hadInfraredBefore && element != Element.PHYSICAL) {
            aura.consumeInfraredOnElementalHit();
        }
        // Absorb pair check whenever Abyss or Electro aura is present!
        if (element == Element.ABYSS || element == Element.ELECTRO) {
            com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                    world, attacker, target, charInst.level, stats.em(), reactionDmgBonus);
        }
        GenshinSounds.playHitImpact(world, target.position(), charInst.def().weaponType(), roll.isCrit() || isBurst);
        if (!targetLuminescent && pDataBridge != null) {
            com.genshincraft.gcsim.GcsimCombatBridge.onHitLanded(
                    world, attacker, pDataBridge, charInst, stats, target, aura, element, gcsimKind, roll.isCrit());

            // Genshin Weapon Enchantment on-hit active procs (Favonian, Harmonic, Sacrificial, Endless Volley, Starfall, Detonator, Crystal Aegis, Siphon, Prismatic!)
            if (attacker != null && eqWeapon != null) {
                long enchTick = world.getGameTime();
                int favLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.FAVONIAN_FLOW);
                if (favLv > 0 && roll.isCrit() && enchTick >= pDataBridge.favonianEnchantCdTick) {
                    if (RNG.nextDouble() < Math.min(0.95, 0.15 + 0.05 * favLv)) {
                        pDataBridge.favonianEnchantCdTick = enchTick + 120L;
                        com.genshincraft.party.PartyManager.grantElementalParticles(attacker, Element.PHYSICAL, 2);
                    }
                }
                int harmLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.HARMONIC_SKILL);
                if (harmLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL
                        && enchTick >= pDataBridge.harmonicEnchantCdTick && charInst.skillCooldownTicks > 20) {
                    if (RNG.nextDouble() < Math.min(0.90, 0.12 + 0.04 * harmLv)) {
                        pDataBridge.harmonicEnchantCdTick = enchTick + 160L;
                        charInst.skillCooldownTicks = (int) Math.max(0, Math.round(charInst.skillCooldownTicks * 0.75));
                    }
                }
                int sacLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SACRIFICIAL_ECHO);
                if (sacLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL
                        && enchTick >= pDataBridge.sacrificialEnchantCdTick && charInst.skillCooldownTicks > 20) {
                    if (RNG.nextDouble() < Math.min(0.85, 0.08 + 0.04 * sacLv)) {
                        pDataBridge.sacrificialEnchantCdTick = enchTick + 320L;
                        charInst.skillCooldownTicks = 0;
                        GenshinNetworking.broadcastPopup(world, attacker.getX(), attacker.getY() + 2.1, attacker.getZ(),
                                "✦ SACRIFICIAL RESET!", 0xFF66B8FF, false, true);
                    }
                }
                int volleyLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ENDLESS_VOLLEY);
                if (volleyLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL
                        && enchTick >= pDataBridge.volleyEnergyCdTick) {
                    pDataBridge.volleyEnergyCdTick = enchTick + 60L;
                    charInst.addEnergy((float) (0.8 + 0.4 * volleyLv), 1.0);
                }
                int starfallLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.STARFALL_PLUNGE);
                if (starfallLv > 0 && gcsimKind == com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.PLUNGE
                        && !"starfall_plunge".equals(icdKey)) {
                    double tremorDmg = stats.totalAtk() * (0.18 * starfallLv);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(
                            world, target.getX(), target.getY() + 0.25, target.getZ(), charInst.def().element(), 4.2f, 0.35f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(4.2, 2.5, 4.2), e -> canAffectEntity(attacker, e))) {
                        dealRawReactionDamage(world, attacker, near, tremorDmg, charInst.def().element(), null);
                    }
                }
                int detLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.OVERLOAD_DETONATOR);
                if (detLv > 0 && !appResult.reactions().isEmpty()
                        && enchTick >= pDataBridge.detonatorEnchantCdTick && !"chain_detonator".equals(icdKey)) {
                    pDataBridge.detonatorEnchantCdTick = enchTick + 70L;
                    double blastDmg = stats.totalAtk() * (0.25 + 0.12 * detLv);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(
                            world, target.getX(), target.getY() + 0.45, target.getZ(), element, 4.8f, 0.38f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(4.8, 2.6, 4.8), e -> canAffectEntity(attacker, e))) {
                        dealRawReactionDamage(world, attacker, near, blastDmg, element, null);
                    }
                }
                int crystalAegisLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CRYSTAL_AEGIS);
                if (crystalAegisLv > 0 && !appResult.reactions().isEmpty() && enchTick >= pDataBridge.crystalAegisCdTick) {
                    pDataBridge.crystalAegisCdTick = enchTick + 120L;
                    float shieldHp = 5.0f + 2.5f * crystalAegisLv;
                    GenshinAttachments.getAura(attacker).grantShield(charInst.def().element(), shieldHp, 200, charInst.characterId);
                }
                int siphLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CRIMSON_SIPHON);
                if (siphLv > 0 && enchTick >= pDataBridge.siphonEnchantCdTick) {
                    pDataBridge.siphonEnchantCdTick = enchTick + 50L;
                    float healAmt = (float) (stats.maxHp() * Math.min(0.25, 0.01 + 0.005 * siphLv));
                    com.genshincraft.party.PartyManager.healCharacter(attacker, charInst, healAmt, false);
                }
                int prisLv = eqWeapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.PRISMATIC_CONDUIT);
                if (prisLv > 0 && enchTick >= pDataBridge.prismaticEnchantCdTick && !"prismatic_conduit".equals(icdKey)) {
                    pDataBridge.prismaticEnchantCdTick = enchTick + 80L;
                    Element waveEl = charInst.def().element();
                    double waveDmg = stats.totalAtk() * (0.35 + 0.15 * prisLv);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(
                            world, target.getX(), target.getY() + 0.4, target.getZ(), waveEl, 4.5f, 0.35f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(4.5, 2.5, 4.5), e -> canAffectEntity(attacker, e))) {
                        dealRawReactionDamage(world, attacker, near, waveDmg, waveEl, null);
                    }
                }
                if (breachLv > 0 && aura.hasShield()) {
                    aura.absorbShieldDamage((float) (finalDmg * 0.12 * breachLv), element);
                }
            }
        }

        spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), element, 8);
        if (targetLuminescent) {
            if (appResult.reactions().isEmpty()) {
                GenshinNetworking.broadcastPopup(world,
                        target.getX(), target.getY() + target.getBbHeight() + 0.55, target.getZ(),
                        "✧ LUMINESCENT", ReactionType.LUMINESCENCE.argbColor(), false, true);
            }
        } else {
            if (bowHeadshot) {
                world.playSound(null, target.getX(), target.getEyeY(), target.getZ(),
                        net.minecraft.sounds.SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.55f, 1.45f);
            }
            String dmgLabel = String.format("%s%.1f%s", bowHeadshot ? "✦ " : "", finalDmg, roll.isCrit() ? "!" : "");
            GenshinNetworking.broadcastPopup(world,
                    target.getX() + (RNG.nextDouble() - 0.5) * 0.6,
                    target.getY() + target.getBbHeight() + 0.35,
                    target.getZ() + (RNG.nextDouble() - 0.5) * 0.6,
                    dmgLabel, element.argbColor(), roll.isCrit(), false);
        }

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
                            world, attacker, pData, charInst, stats, target, aura, r.type(), element, r.swirledOrShardElement(), isLunarRx);
                    handleReactionEffects(world, attacker, pData, charInst, stats, target, aura, r, gaugeUnits);

                    // Authentic Chevreuse A1 (Vanguard's Coordinated Tactics): in a pure Pyro+Electro team, Overload shreds -40% Pyro & Electro RES for 6s!
                    if (r.type() == ReactionType.OVERLOADED && pData.isInParty("chevreuse")) {
                        CharacterInstance chev = pData.roster.get("chevreuse");
                        if (chev != null && chev.hasA1Passive()) {
                            boolean hasPyro = false, hasElectro = false, onlyPyroElectro = true;
                            for (int pi = 0; pi < 4; pi++) {
                                Element pe = pData.getPartyCharacter(pi).def().element();
                                if (pe == Element.PYRO) hasPyro = true;
                                else if (pe == Element.ELECTRO) hasElectro = true;
                                else onlyPyroElectro = false;
                            }
                            if (onlyPyroElectro && hasPyro && hasElectro) {
                                aura.applyNamedResShred("chevreuse_a1", Element.PYRO, 0.40, 120);
                                aura.applyNamedResShred("chevreuse_a1", Element.ELECTRO, 0.40, 120);
                            }
                        }
                    }
                    // Authentic Skirk Void Rift generation (0..3) on Frozen / Superconduct / Cryo Swirl / Cryo Crystallize!
                    if (pData.isInParty("skirk") && (r.type() == ReactionType.FROZEN
                            || r.type() == ReactionType.SUPERCONDUCT
                            || ((r.type() == ReactionType.SWIRL || r.type() == ReactionType.CRYSTALLIZE)
                                && r.swirledOrShardElement() == Element.CRYO))) {
                        if (pData.skirkVoidRifts < 3) {
                            pData.skirkVoidRifts++;
                        }
                    }
                    // Authentic Dahlia Q Benison Stack refresh on Freeze!
                    if (r.type() == ReactionType.FROZEN && pData.dahliaBenisonStacks > 0 && pData.isInParty("dahlia")) {
                        pData.dahliaBenisonStacks--;
                        CharacterInstance dah = pData.roster.get("dahlia");
                        if (dah != null) {
                            ComputedStats dSt = pData.computeStats(dah);
                            GenshinAttachments.getAura(attacker).grantShield(Element.HYDRO, (float) (7.5 + dSt.maxHp() * 0.28), 240, "dahlia");
                        }
                    }
                }
            } else {
                for (ReactionCalculator.ReactionOutcome r : appResult.reactions()) {
                    handleReactionEffects(world, attacker, null, charInst, stats, target, aura, r, gaugeUnits);
                }
            }
            if (aura.hasSeedOfSkandha() && attacker != null && pData != null && pData.isInParty("nahida")
                    && pData.nahidaTriKarmaCooldownTicks <= 0) {
                // Authentic Nahida Q Shrine of Maya elemental bonuses: Pyro boosts Tri-Karma DMG, Electro shortens interval!
                int pyroAllies = 0, electroAllies = 0;
                if (pData.nahidaShrineTicks > 0) {
                    for (int pi = 0; pi < 4; pi++) {
                        Element pe = pData.getPartyCharacter(pi).def().element();
                        if (pe == Element.PYRO) pyroAllies++;
                        else if (pe == Element.ELECTRO) electroAllies++;
                    }
                }
                pData.nahidaTriKarmaCooldownTicks = electroAllies >= 2 ? 26 : (electroAllies == 1 ? 35 : 45);
                CharacterInstance nahida = pData.roster.get("nahida");
                ComputedStats nStats = pData.computeStats(nahida);
                double shrinePyroMult = pyroAllies >= 2 ? 1.45 : (pyroAllies == 1 ? 1.25 : 1.0);
                double triKarma = (nStats.totalAtk() * 1.40 + nStats.em() * 0.022) * 0.35 * shrinePyroMult;
                // Seed of Skandha links marked enemies (16 blocks normally, or full 22-block Shrine dome while Shrine is active!)
                double linkRad = pData.nahidaShrineTicks > 0 ? 22.0 : 16.0;
                AABB linkBox = target.getBoundingBox().inflate(linkRad, 8.0, linkRad);
                List<LivingEntity> linkedMobs = world.getEntitiesOfClass(LivingEntity.class, linkBox,
                        e -> canAffectEntity(attacker, e) && GenshinAttachments.getAura(e).hasSeedOfSkandha());
                int triKarmaHits = 0;
                for (LivingEntity linked : linkedMobs) {
                    if (triKarmaHits++ >= 16) break;
                    dealRawReactionDamage(world, attacker, linked, triKarma, Element.DENDRO, ReactionType.SPREAD);
                    spawnElementParticles(world, linked.getX(), linked.getY() + 1.0, linked.getZ(), Element.DENDRO, 8);
                    if (linked != target) {
                        Vec3 from = target.position().add(0, target.getBbHeight() * 0.55, 0);
                        Vec3 diff = linked.position().add(0, linked.getBbHeight() * 0.55, 0).subtract(from);
                        float tYaw = (float) Math.atan2(diff.x, diff.z);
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

        // Yoimiya Aurous Blaze: hitting a Blaze-marked enemy triggers a fiery Pyro AoE explosion (2.0s ICD)!
        if (attacker != null && aura.hasYoimiyaBlaze() && !"yoimiya_blaze_boom".equals(icdKey)
                && aura.tryConsumeYoimiyaBlazeProc()) {
            PlayerGenshinData yData = GenshinAttachments.getPlayerData(attacker);
            CharacterInstance yoi = yData.roster.get("yoimiya");
            if (yoi != null) {
                ComputedStats ySt = yData.computeStats(yoi);
                com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.5, target.getZ(), Element.PYRO, 4.4f, 0.42f);
                world.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 0.8, target.getZ(), 16, 0.8, 0.5, 0.8, 0.06);
                for (LivingEntity splash : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.2),
                        e -> canAffectEntity(attacker, e))) {
                    dealElementalHit(world, attacker, splash, yoi, ySt, Element.PYRO,
                            aura.getYoimiyaBlazeScaling(), 1.35, aura.getYoimiyaBlazeTf(), 1.0f,
                            "yoimiya_blaze_boom", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.95, target.getZ(),
                        "✿ AUROUS BLAZE!", Element.PYRO.argbColor(), true, true);
            }
        }

        // Kirara C4 (Steed of Skanda): while shielded by Kirara, ally hits trigger coordinated hitscan Dendro strikes (3.8s ICD)!
        if (attacker != null && !icdKey.startsWith("kirara_c4") && !isBurst) {
            AuraState playerAura = GenshinAttachments.getAuraIfPresent(attacker);
            PlayerGenshinData kData = GenshinAttachments.getPlayerData(attacker);
            if (playerAura != null && playerAura.hasShield() && "kirara".equals(playerAura.getShieldOwnerCharId())
                    && kData.isInParty("kirara") && !kData.gcsim.hasStatus("kirara_c4_icd")) {
                CharacterInstance kir = kData.roster.get("kirara");
                if (kir != null && kir.constellation >= 4) {
                    kData.gcsim.setStatus("kirara_c4_icd", "kirara", 76); // 3.8s ICD
                    ComputedStats kSt = kData.computeStats(kir);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.4, target.getZ(), Element.DENDRO, 3.6f, 0.34f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.2),
                            e -> canAffectEntity(attacker, e))) {
                        dealElementalHit(world, attacker, near, kir, kSt, Element.DENDRO,
                                kSt.totalAtk(), 1.85, com.genshincraft.character.CharacterDef.talentLevelFactor(kir.effectiveBurstTalent()), 1.0f,
                                "kirara_c4_steed", true, false, true, false);
                    }
                    GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.85, target.getZ(),
                            "✦ STEED OF SKANDA!", Element.DENDRO.argbColor(), false, true);
                }
            }
        }

        // Layla E Night Stars acceleration: ANY teammate's Elemental Skill hit adds +2 Night Stars (launching 4 homing Cryo bolts at 4!)
        if (attacker != null && icdKey != null && (icdKey.endsWith("_e") || icdKey.contains("_e_"))
                && !icdKey.startsWith("layla_star")) {
            com.genshincraft.character.CharacterKitSpecialExecutorPart2.onTeamSkillHitForLaylaStars(world, attacker);
        }

        // Authentic Mona Q Illusory Bubble pop on next hit!
        if (attacker != null && !"mona_bubble_pop".equals(icdKey) && aura.consumeMonaBubble()) {
            PlayerGenshinData mData = GenshinAttachments.getPlayerData(attacker);
            CharacterInstance mona = mData.roster.get("mona");
            if (mona != null) {
                ComputedStats mSt = mData.computeStats(mona);
                com.genshincraft.character.AbilityVfxEngine.playBurstPillar(world, target.getX(), target.getY(), target.getZ(), Element.HYDRO, 5.4f, true);
                dealElementalHit(world, attacker, target, mona, mSt, Element.HYDRO,
                        aura.getMonaBubbleScaling(), mona.def().burstMultiplier(), aura.getMonaBubbleTf(), 2.0f,
                        "mona_bubble_pop", true, false, true, false);
                GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 1.0, target.getZ(),
                        "✦ ILLUSORY BUBBLE POP!", Element.HYDRO.argbColor(), true, true);
            }
        }

        // Extended authentic hit hooks (Alhaitham Projections, Pyro MC Hold-E, Faruzan C6, Yanfei A4, Noelle A4, Yoimiya C6, Razor C6, Baizhu C2, Candace C6, Kaveh C6, Dahlia Benison!)
        if (attacker != null && pDataBridge != null) {
            // Alhaitham Chisel-Light Mirror Projection Attacks (1.6s ICD) + A1 CA grants 1 Mirror!
            if ("alhaitham".equals(charInst.characterId) && isNormal && !icdKey.startsWith("alhaitham_proj")) {
                if (icdKey.contains("charged") && charInst.hasA1Passive() && !pDataBridge.gcsim.hasMod("alhaitham_a1_icd")) {
                    pDataBridge.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("alhaitham_a1_icd", "alhaitham",
                            false, false, null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 240));
                    pDataBridge.gcsim.addStacks("alhaitham_mirrors", "alhaitham", 1, 3);
                }
                int mirrors = pDataBridge.gcsim.getStacks("alhaitham_mirrors");
                if (mirrors > 0 && pDataBridge.alhaithamProjIcdTicks <= 0) {
                    pDataBridge.alhaithamProjIcdTicks = 32; // 1.6s ICD
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.5, target.getZ(), Element.DENDRO, 3.8f + mirrors * 0.6f, 0.34f);
                    double projScale = stats.totalAtk() + stats.em() * 0.045;
                    double projMv = mirrors == 3 ? 1.55 : (mirrors == 2 ? 1.05 : 0.65);
                    for (LivingEntity splash : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.6),
                            e -> canAffectEntity(attacker, e))) {
                        dealElementalHit(world, attacker, splash, charInst, stats, Element.DENDRO,
                                projScale, projMv, com.genshincraft.character.CharacterDef.talentLevelFactor(charInst.effectiveSkillTalent()),
                                1.0f, "alhaitham_proj_" + mirrors, true, false, false, false);
                    }
                }
            }
            // Traveler (Pyro) Hold-E Scorching Threshold: coordinated Pyro AoE follow-up on ally hits (2.5s ICD)!
            if (pDataBridge.travelerPyroHoldTicks > 0 && pDataBridge.travelerPyroHoldIcd <= 0
                    && !icdKey.startsWith("pyro_mc_hold") && pDataBridge.isInParty("traveler_pyro")) {
                pDataBridge.travelerPyroHoldIcd = 50;
                CharacterInstance pmc = pDataBridge.roster.get("traveler_pyro");
                if (pmc != null) {
                    ComputedStats pSt = pDataBridge.computeStats(pmc);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.4, target.getZ(), Element.PYRO, 3.8f, 0.36f);
                    for (LivingEntity splash : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.5),
                            e -> canAffectEntity(attacker, e))) {
                        dealElementalHit(world, attacker, splash, pmc, pSt, Element.PYRO,
                                pSt.totalAtk(), 1.35, com.genshincraft.character.CharacterDef.talentLevelFactor(pmc.effectiveSkillTalent()),
                                1.0f, "pyro_mc_hold_coord", true, false, false, false);
                    }
                }
            }
            // Faruzan C6 (The Wondrous Path of Truth): automatic off-field Pressurized Collapse vortex every 3s while Q is active!
            if (pDataBridge.faruzanC6IcdTicks <= 0 && !icdKey.startsWith("faruzan_c6")
                    && pDataBridge.gcsim.hasMod("faruzan_q_anemo") && pDataBridge.isInParty("faruzan")) {
                CharacterInstance faru = pDataBridge.roster.get("faruzan");
                if (faru != null && faru.constellation >= 6) {
                    pDataBridge.faruzanC6IcdTicks = 60;
                    ComputedStats fSt = pDataBridge.computeStats(faru);
                    com.genshincraft.character.AbilityVfxEngine.playVortex(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.ANEMO, 4.6f, 0.42f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.4),
                            e -> canAffectEntity(attacker, e))) {
                        if (!isBossEntity(near) && !GenshinAttachments.getAura(near).isFrozen()) {
                            Vec3 pull = target.position().subtract(near.position()).scale(0.24);
                            near.push(pull.x, 0.08, pull.z);
                            near.syncVelocity = true;
                        }
                        dealElementalHit(world, attacker, near, faru, fSt, Element.ANEMO,
                                fSt.totalAtk(), 1.25, com.genshincraft.character.CharacterDef.talentLevelFactor(faru.effectiveSkillTalent()),
                                1.0f, "faruzan_c6_collapse", true, false, false, false);
                    }
                }
            }
            // Yanfei A4 (Blazing Eye): CA CRIT deals bonus 80% ATK Pyro AoE hit!
            if ("yanfei".equals(charInst.characterId) && roll.isCrit() && charInst.hasA4Passive()
                    && icdKey.contains("charged") && !"yanfei_a4_eye".equals(icdKey)) {
                com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.4, target.getZ(), Element.PYRO, 3.4f, 0.32f);
                dealElementalHit(world, attacker, target, charInst, stats, Element.PYRO,
                        stats.totalAtk(), 0.80, 1.0, 1.0f, "yanfei_a4_eye", true, true, false, false);
            }
            // Noelle A4 (Nice and Clean): every 4 NA/CA hits reduce Breastplate E CD by 1s!
            if ("noelle".equals(charInst.characterId) && isNormal && charInst.hasA4Passive()) {
                pDataBridge.noelleA4HitCount++;
                if (pDataBridge.noelleA4HitCount >= 4) {
                    pDataBridge.noelleA4HitCount = 0;
                    charInst.skillCooldownTicks = Math.max(0, charInst.skillCooldownTicks - 20);
                }
            }
            // Yoimiya C6 (Naganohara Meteor Swarm): 50% chance during E to fire an extra 60% DMG Kindling Arrow!
            if ("yoimiya".equals(charInst.characterId) && charInst.constellation >= 6 && isNormal
                    && charInst.infusionTicks > 0 && !"yoimiya_c6_arrow".equals(icdKey) && RNG.nextBoolean()) {
                dealElementalHit(world, attacker, target, charInst, stats, Element.PYRO,
                        scalingStat, motionValue * 0.60, talentLevelFactor, 0.0f, "yoimiya_c6_arrow", false, true, false, false);
            }
            // Razor C6 (Lupus Fulguris): every 10s NA strikes with 100% ATK Electro lightning!
            if ("razor".equals(charInst.characterId) && charInst.constellation >= 6 && isNormal
                    && pDataBridge.razorC6IcdTicks <= 0 && !"razor_c6_bolt".equals(icdKey)) {
                pDataBridge.razorC6IcdTicks = 200;
                dealElementalHit(world, attacker, target, charInst, stats, Element.ELECTRO,
                        stats.totalAtk(), 1.00, 1.0, 1.0f, "razor_c6_bolt", true, false, false, false);
            }
            // Baizhu C2 (Incisive Discernment): every 5s ally hits trigger off-field Gossamer Sprite + party heal!
            if (pDataBridge.baizhuC2IcdTicks <= 0 && !icdKey.startsWith("baizhu_c2") && pDataBridge.isInParty("baizhu")) {
                CharacterInstance bai = pDataBridge.roster.get("baizhu");
                if (bai != null && bai.constellation >= 2) {
                    pDataBridge.baizhuC2IcdTicks = 100;
                    ComputedStats bSt = pDataBridge.computeStats(bai);
                    dealElementalHit(world, attacker, target, bai, bSt, Element.DENDRO,
                            bSt.totalAtk(), 1.45, 1.0, 1.0f, "baizhu_c2_sprite", true, false, false, false);
                    com.genshincraft.party.PartyManager.healEntireParty(attacker, (float) Math.max(1.2, bSt.maxHp() * 0.06), false);
                }
            }
            // Candace C6 (The Overflow): every 2.3s active ally elemental NA triggers HP-scaled Hydro AoE wave!
            if (pDataBridge.candaceInfusionTicks > 0 && pDataBridge.candaceC6IcdTicks <= 0 && isNormal
                    && element != Element.PHYSICAL && !"candace".equals(charInst.characterId)
                    && !icdKey.startsWith("candace_c6") && pDataBridge.isInParty("candace")) {
                CharacterInstance cand = pDataBridge.roster.get("candace");
                if (cand != null && cand.constellation >= 6) {
                    pDataBridge.candaceC6IcdTicks = 46;
                    ComputedStats cSt = pDataBridge.computeStats(cand);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.HYDRO, 4.2f, 0.36f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.0),
                            e -> canAffectEntity(attacker, e))) {
                        dealElementalHit(world, attacker, near, cand, cSt, Element.HYDRO,
                                cSt.maxHp(), 1.15, 1.0, 1.0f, "candace_c6_wave", true, false, true, false);
                    }
                }
            }
            // Kaveh C6 (Pairidaeza's Dreams): every 3s NA during Q triggers extra Dendro AoE & ruptures nearby Cores!
            if ("kaveh".equals(charInst.characterId) && charInst.constellation >= 6 && charInst.infusionTicks > 0
                    && isNormal && pDataBridge.kavehC6IcdTicks <= 0 && !"kaveh_c6_aoe".equals(icdKey)) {
                pDataBridge.kavehC6IcdTicks = 60;
                com.genshincraft.character.AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.4, target.getZ(), Element.DENDRO, 4.4f, 0.38f);
                dealElementalHit(world, attacker, target, charInst, stats, Element.DENDRO,
                        stats.totalAtk(), 0.95, 1.0, 1.0f, "kaveh_c6_aoe", true, false, false, false);
                for (DendroCoreEntity core : world.getEntitiesOfClass(DendroCoreEntity.class, target.getBoundingBox().inflate(5.5), DendroCoreEntity::isAlive)) {
                    core.triggerKavehRupture(world, attacker, charInst.level, stats.em());
                }
            }
            // Dahlia Q Benison Stack refresh every 4 Normal Attacks!
            if (isNormal && pDataBridge.dahliaBenisonStacks > 0 && pDataBridge.isInParty("dahlia")) {
                pDataBridge.dahliaQNaHits++;
                if (pDataBridge.dahliaQNaHits >= 4) {
                    pDataBridge.dahliaQNaHits = 0;
                    pDataBridge.dahliaBenisonStacks--;
                    CharacterInstance dah = pDataBridge.roster.get("dahlia");
                    if (dah != null) {
                        ComputedStats dSt = pDataBridge.computeStats(dah);
                        GenshinAttachments.getAura(attacker).grantShield(Element.HYDRO, (float) (7.5 + dSt.maxHp() * 0.28), 240, "dahlia");
                    }
                }
            }
        }

        syncEntityAura(world, target, aura);
        return targetLuminescent ? 0.0 : roll.finalDamage();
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

    /** Triggers Solidify (Geo + Bloom Core -> Golden Mine) on eligible Bloom cores within {@code radius} blocks! */
    public static int triggerSolidifyOnNearbyBlooms(ServerLevel world, ServerPlayer attacker, Vec3 center,
                                                    double radius, int level, double em, double reactionBonus) {
        if (world == null || center == null) return 0;
        double r = Math.max(1.8, radius);
        AABB box = AABB.ofSize(center, r * 2.0, 5.0, r * 2.0);
        List<DendroCoreEntity> cores = world.getEntitiesOfClass(DendroCoreEntity.class, box,
                c -> c.isAlive() && c.getVariant() != DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE
                        && c.getVariant() != DendroCoreEntity.BloomVariant.SEED_OF_DECEIT);
        double rSq = r * r;
        int solidified = 0;
        for (DendroCoreEntity core : cores) {
            double dx = core.getX() - center.x;
            double dz = core.getZ() - center.z;
            if (dx * dx + dz * dz > rSq) continue;
            if (core.triggerSolidify(world, attacker, level, em, reactionBonus)) {
                solidified++;
            }
        }
        return solidified;
    }

    private static void handleReactionEffects(
            ServerLevel world, ServerPlayer attacker, PlayerGenshinData pData,
            CharacterInstance charInst, ComputedStats stats, LivingEntity target,
            AuraState targetAura, ReactionCalculator.ReactionOutcome r, float triggerGauge
    ) {
        if (!(r.type() == ReactionType.FROZEN && isFreezeImmune(target))) {
            int popupColor = (r.type() == ReactionType.DISPERSION)
                    ? GenshinNetworking.RAINBOW_POPUP_ARGB
                    : r.type().argbColor();
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 0.85, target.getZ(),
                    r.type().displayName().toUpperCase(), popupColor, false, true);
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
                boolean stellar = pData != null && com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(pData);
                double scBonus = 1.0;
                if (pData != null) {
                    if (pData.isInParty("qiqi")) scBonus += 0.50;
                    if (pData.isInParty("diona")) scBonus += 0.20;
                    if (pData.isInParty("alyosha")) scBonus += 0.20;
                    if (pData.isInParty("yae_miko")) {
                        scBonus += 0.25;
                        // Witch's Revelation — Yae Miko Kitsune Revelation (+120 EM & +35% Electro/Stellar DMG for 12s)!
                        pData.gcsim.setStatus("yae_stellar_revelation", "yae_miko", 240);
                        pData.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                                "yae_stellar_em", "yae_miko", false, false, null,
                                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 240).em(120.0));
                    }
                    if (com.genshincraft.character.SpecialQuestBuffs.hasSnezhnayaTravelerInParty(pData)) {
                        scBonus += com.genshincraft.character.SpecialQuestBuffs.computeSnezhnayaStellarBaseBonus(stats.totalAtk());
                    }
                }
                double baseDmg = r.transformativeDamage() * scBonus;
                if (stellar) {
                    // Radiance: Stellar-Conduct — CRIT-able Superconduct + 12s Polestar Field (-20% Cryo/Electro RES & +30% Cryo/Electro DMG)!
                    boolean crit = RNG.nextDouble() < Math.min(1.0, Math.max(0.0, stats.critRate()));
                    if (crit) baseDmg *= (1.0 + stats.critDmg());
                    baseDmg *= 1.45;
                    pData.polestarFieldTicks = 240; // 12s Polestar Field!
                    pData.polestarFieldX = target.getX();
                    pData.polestarFieldY = target.getY();
                    pData.polestarFieldZ = target.getZ();
                    pData.polestarOwnerCharId = charInst.characterId;
                    // Summon floating radiant 3D Polestar Star activating Stellar mechanics inside its area!
                    if (attacker != null) {
                        com.genshincraft.world.ElementalConstructAndProjectileManager.spawnStellarSuperconductStar(
                                world, attacker, target.position());
                        // Cryo Traveler: activating Stellar Superconduct grants Cryo Sword Infusion (10s = 200t)!
                        if (pData.isInParty("traveler_cryo")) {
                            CharacterInstance cryoMc = pData.roster.get("traveler_cryo");
                            if (cryoMc != null) {
                                cryoMc.infusionTicks = Math.max(cryoMc.infusionTicks, 200);
                            }
                        }
                        com.genshincraft.character.CharacterKitSpecialExecutorPart2.notifyStellarReaction(world, attacker, pData);
                    }
                    GenshinNetworking.broadcastPopup(world,
                            target.getX(), target.getY() + target.getBbHeight() + 1.20, target.getZ(),
                            crit ? "★ STELLAR-CONDUCT CRIT! ★" : "★ STELLAR-CONDUCT! ★",
                            0xFFB8E8FF, crit, true);
                    com.genshincraft.character.AbilityVfxEngine.playFieldCircle(world,
                            target.getX(), target.getY(), target.getZ(), Element.CRYO, 6.2f, 0.90f);
                }
                AABB aoe = target.getBoundingBox().inflate(stellar ? 5.2 : 4.0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                        e -> e.isAlive() && (e == target || canAffectEntity(attacker, e)))) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applySuperconduct(240);
                    if (stellar) {
                        ma.applyNamedResShred("polestar", Element.CRYO, 0.20, 240);
                        ma.applyNamedResShred("polestar", Element.ELECTRO, 0.20, 240);
                    }
                    dealRawReactionDamage(world, attacker, mob, baseDmg, Element.CRYO, ReactionType.SUPERCONDUCT);
                }
                spawnElementParticles(world, target.getX(), target.getY() + 0.7, target.getZ(), Element.CRYO, stellar ? 20 : 14);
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
                double swirlMult = 1.0;
                if ((swirled == Element.CRYO || "vesna".equals(charInst.characterId)) && pData != null
                        && (com.genshincraft.character.SpecialQuestBuffs.hasSnezhnayaTravelerInParty(pData)
                            || "vesna".equals(charInst.characterId)
                            || com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(pData))) {
                    // Snezhnaya Granted Passive / Vesna Stellar Swirl: scales with ATK & can CRIT!
                    swirlMult += com.genshincraft.character.SpecialQuestBuffs.computeSnezhnayaStellarBaseBonus(stats.totalAtk());
                    if (RNG.nextDouble() < Math.min(1.0, Math.max(0.0, stats.critRate()))) {
                        swirlMult *= (1.0 + stats.critDmg() * 0.5);
                    }
                    if (attacker != null) {
                        com.genshincraft.character.CharacterKitSpecialExecutorPart2.notifyStellarReaction(world, attacker, pData);
                    }
                    if (pData.isInParty("vesna")) {
                        pData.vesnaSpecialEReadyTicks = Math.max(pData.vesnaSpecialEReadyTicks, 140);
                    }
                    GenshinNetworking.broadcastPopup(world,
                            target.getX(), target.getY() + target.getBbHeight() + 1.15, target.getZ(),
                            "✦ STELLAR SWIRL!", 0xFFAEEBFF, false, true);
                } else if (pData != null && pData.isInParty("vesna")) {
                    pData.vesnaSpecialEReadyTicks = Math.max(pData.vesnaSpecialEReadyTicks, 140);
                }
                AABB spread = target.getBoundingBox().inflate(5.0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, spread,
                        e -> e.isAlive() && (e == target || canAffectEntity(attacker, e)))) {
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage() * swirlMult, swirled, ReactionType.SWIRL);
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
                        target.getBoundingBox().inflate(16.0),
                        c -> c.isAlive() && c.getVariant() != DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE);
                if (existing.size() >= DendroCoreEntity.BloomVariant.MAX_STANDARD_CORES) existing.get(0).discard();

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
                freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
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
            case ROOT -> {
                // Geo applied onto Dendro: 0.5x Burning DMG as Geo DMG + 2x Freeze duration Slowness + green-brown tan!
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.GEO, ReactionType.ROOT);
                int rootDur = Math.max(40, targetAura.getRootTicks());
                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SLOWNESS, rootDur, 2, false, true, true));
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x749844, 1.55f),
                        target.getX(), target.getY() + 0.7, target.getZ(), 12, 0.45, 0.45, 0.45, 0.03);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x8C6238, 1.55f),
                        target.getX(), target.getY() + 0.55, target.getZ(), 10, 0.45, 0.4, 0.45, 0.03);
            }
            case RIMEQUOD -> {
                // Dendro applied onto Cryo: 6s Thornveil snare (movable) / Thornstalk (boss), -30% Dendro/Cryo/Electro RES, blooms at end!
                boolean rootable = !isFreezeImmune(target);
                double rimeBonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60 : 0.0;
                targetAura.applyRimequod(120, rootable, attacker != null ? attacker.getUUID() : null,
                        charInst.level, stats.em(), rimeBonus);
                targetAura.applyNamedResShred("rimequod", Element.DENDRO, 0.30, 120);
                targetAura.applyNamedResShred("rimequod", Element.CRYO, 0.30, 120);
                targetAura.applyNamedResShred("rimequod", Element.ELECTRO, 0.30, 120);
                if (rootable) {
                    target.setDeltaMovement(0.0, Math.min(0.0, target.getDeltaMovement().y), 0.0);
                    target.syncVelocity = true;
                    if (target instanceof Mob mob) {
                        mob.getNavigation().stop();
                        mob.setJumping(false);
                    }
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.SLOWNESS, 120, 4, false, true, true));
                }
                com.genshincraft.world.SandstormAndRimegrassManager.registerRimequodThornveil(world, target, 120);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x76F5DA, 1.65f),
                        target.getX(), target.getY() + 0.75, target.getZ(), 16, 0.55, 0.55, 0.55, 0.04);
                world.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 0.85, target.getZ(), 12, 0.5, 0.5, 0.5, 0.03);
            }
            case RIMELINE -> {
                // Cryo applied onto Dendro/Quicken: initial Rimeline DMG + 10s Rimeline Sporefield (Galvanizable by Electro!)
                double rimeBonus = stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST) ? 0.60 : 0.0;
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.CRYO, ReactionType.RIMELINE);
                com.genshincraft.world.SandstormAndRimegrassManager.spawnRimelineSporefield(
                        world, attacker, target.position(), charInst.level, stats.em(), rimeBonus);
            }
            case DISPERSION -> {
                com.genshincraft.world.SandstormAndRimegrassManager.triggerDispersion(
                        world, attacker, target, r.transformativeDamage(), charInst.level, stats.em());
            }
            case INFRARED -> {
                double irBonus = stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) ? 0.40 : 0.0;
                targetAura.applyInfrared(3, attacker != null ? attacker.getUUID() : null, charInst.level, stats.em(), irBonus);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF4520, 1.7f),
                        target.getX(), target.getY() + 0.8, target.getZ(), 18, 0.5, 0.5, 0.5, 0.05);
            }
            case ULTRAVIOLET -> {
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.ELECTRO, ReactionType.ULTRAVIOLET);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xC255FF, 1.8f),
                        target.getX(), target.getY() + 0.85, target.getZ(), 20, 0.55, 0.6, 0.55, 0.06);
            }
            case PHOTOSYNTHESIS -> {
                targetAura.applyPhotosynthesis(240, attacker != null ? attacker.getUUID() : null, charInst.level, stats.em());
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xC8FF62, 1.7f),
                        target.getX(), target.getY() + 0.85, target.getZ(), 18, 0.55, 0.6, 0.55, 0.05);
            }
            case LUMINESCENCE -> {
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x9BE8FF, 1.7f),
                        target.getX(), target.getY() + 0.85, target.getZ(), 22, 0.55, 0.65, 0.55, 0.04);
            }
            case PURIFY -> {
                if (r.swirledOrShardElement() == Element.PHOTO) {
                    com.genshincraft.world.SandstormAndRimegrassManager.triggerPurifyAoe(world, target, stats.em());
                }
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(
                        r.swirledOrShardElement() == Element.PHOTO ? 0xFFF2A6 : 0x8C52FF, 1.85f),
                        target.getX(), target.getY() + 0.9, target.getZ(), 24, 0.65, 0.65, 0.65, 0.06);
            }
            case CORRUPT -> {
                double cBonus = stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) ? 0.40 : 0.0;
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.PYRO, ReactionType.CORRUPT);
                com.genshincraft.world.SandstormAndRimegrassManager.spawnCorruptScorch(
                        world, attacker, target.position(), charInst.level, stats.em(), cBonus);
            }
            case WITHER -> {
                targetAura.startWither(ReactionCalculator.WITHER_DURATION_TICKS, charInst.level, stats.em(),
                        attacker != null ? attacker.getUUID() : null);
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.ABYSS, ReactionType.WITHER);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x5E3878, 1.65f),
                        target.getX(), target.getY() + 0.8, target.getZ(), 18, 0.5, 0.5, 0.5, 0.04);
            }
            case DISRUPT -> {
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x88CCFF, 1.85f),
                        target.getX(), target.getY() + 0.9, target.getZ(), 22, 0.6, 0.65, 0.6, 0.06);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                        target.getX(), target.getY() + 0.2, target.getZ(), 0f, 0f, 3.6f, 0.36f, 0x8CD6FF, 0);
            }
            case REPLICA -> {
                com.genshincraft.world.SandstormAndRimegrassManager.spawnReplicaClone(world, attacker, target, stats.em());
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
        if (attacker != null && GenshinAttachments.getAura(attacker).isLuminescent()) return;
        AuraState aura = GenshinAttachments.getAura(target);
        boolean isTransformative = reactionType != null && reactionType.category() == ReactionType.Category.TRANSFORMATIVE;
        double lumMult = aura.getLuminescenceTransformativeMultiplier(reactionType);
        if (lumMult <= 0.0) return;
        if (attacker != null && !attacker.isCreative()) {
            GenshinAttachments.getPlayerData(attacker).triggerCombatSwapLock();
        }
        double resMult = computeResMultiplier(0.10 + computePlayerDefenseRes(target, element), aura.getTotalResShred(element));
        double finalDmg = Math.max(0.15, rawDamage * resMult);
        finalDmg *= aura.getPurifyDmgMultiplier(element);
        finalDmg *= aura.getUltravioletElementalDmgMultiplier(element);
        if (aura.isDisrupted()) finalDmg *= 1.60;
        finalDmg *= lumMult; // Luminescence: +50% DMG from Transformative reactions!

        if (element == Element.CRYO) {
            freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
        }
        target.setInvulnerableTime(0);
        DamageSource source = attacker != null
                ? world.damageSources().playerAttack(attacker)
                : world.damageSources().magic();
        if (isTransformative) {
            applyInternalTransformativeHurt(world, target, source, (float) finalDmg, element, false);
        } else {
            applyInternalGenshinHurt(world, target, source, (float) finalDmg, element, false);
        }
        aura.recordPhotosynthesisDamage(finalDmg);
        if (element != Element.PHYSICAL && reactionType != ReactionType.INFRARED && aura.getInfraredCharges() > 0) {
            aura.consumeInfraredOnElementalHit();
        }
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

    /** Rebalance factor for all Lunar-Charged reaction & Direct Lunar-Charged hits (fair parity with Vaporize/Melt/Hyperbloom). */
    public static final double LUNAR_CHARGED_DAMAGE_MULTIPLIER = 0.20;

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
        if (GenshinAttachments.getAura(target).isLuminescent()
                || (attacker != null && GenshinAttachments.getAura(attacker).isLuminescent())) {
            return 0.0;
        }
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
            boolean isLunarCharged = (element == Element.ELECTRO);
            if (pData.isInParty("columbina")) {
                CharacterInstance col = pData.roster.get("columbina");
                if (col != null) {
                    ComputedStats cSt = pData.computeStats(col);
                    lunarBaseBonus += Math.min(0.07, (cSt.maxHp() * 2.0) / 100.0 * 0.002);
                    if (pData.columbinaDomainTicks > 0) {
                        lunarReactBonus += isLunarCharged ? 0.18 : 0.35; // Moderated for Lunar-Charged team parity!
                        if (col.constellation >= 6) cd += isLunarCharged ? 0.40 : 0.80;
                    }
                    if (col.constellation >= 1) {
                        double[] elev = {0.0, 0.015, 0.085, 0.10, 0.115, 0.13, 0.20};
                        lunarBaseBonus += elev[Math.min(6, col.constellation)] * (isLunarCharged ? 0.60 : 1.0);
                    }
                }
            }
            if (isLunarCharged && pData.isInParty("ineffa")) {
                CharacterInstance inef = pData.roster.get("ineffa");
                if (inef != null) {
                    ComputedStats iSt = pData.computeStats(inef);
                    lunarBaseBonus += Math.min(0.10, iSt.totalAtk() * 0.005);
                    if (inef.constellation >= 1) lunarReactBonus += Math.min(0.25, iSt.totalAtk() * 0.012);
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
        double emScale = element == Element.ELECTRO ? 0.25 : 0.45;
        double emMult = 1.0 + ReactionCalculator.transformativeEmBonus(em) * emScale + lunarReactBonus;
        AuraState aura = GenshinAttachments.getAura(target);
        double resMult = computeResMultiplier(0.10 + computePlayerDefenseRes(target, element), aura.getTotalResShred(element));

        double finalDmg = Math.max(0.15, effectiveBase * (1.0 + lunarBaseBonus) * emMult * critMult * resMult);
        target.setInvulnerableTime(0);
        DamageSource source = attacker != null
                ? world.damageSources().playerAttack(attacker)
                : world.damageSources().magic();
        applyInternalGenshinHurt(world, target, source, (float) finalDmg, element, true);
        aura.recordPhotosynthesisDamage(finalDmg);
        if (element != Element.PHYSICAL && aura.getInfraredCharges() > 0) {
            aura.consumeInfraredOnElementalHit();
        }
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

        double base = ReactionCalculator.levelMultiplier(actor.level) * 1.45;
        // Authentic 2.0s (40-tick) Thundercloud strike ICD prevents rapid multi-hit Electro+Hydro spam from melting bosses!
        if (pData.thundercloudStrikeCdTicks <= 0) {
            pData.thundercloudStrikeCdTicks = 40;
            fireLunarThundercloudBolt(world, attacker, pData, actor, stats, target, base);
            applyElectroChargedMicrostun(world, target);
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 1.25, target.getZ(),
                    "⚡ LUNAR-CHARGED!", 0xFFD2A6FF, true, true);
        }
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

        if (element == Element.CRYO) {
            freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
        }
        if (target instanceof ServerPlayer spTarget && causer != null && com.genshincraft.world.LocalLegendManager.isLocalLegend(causer)) {
            com.genshincraft.world.LocalLegendManager.onLegendDealtDamageToPlayer(world, causer, spTarget);
        }
        boolean isPlayerTarget = target instanceof Player;
        boolean hadInfraredBefore = aura.getInfraredCharges() > 0;
        boolean suppressReplica = (target instanceof com.genshincraft.entity.ReplicaEntity)
                || (causer instanceof com.genshincraft.entity.ReplicaEntity);
        int effectiveLevel = Math.max(1, sourceLevel);
        ReactionCalculator.ApplicationResult res = ReactionCalculator.applyElement(
                aura, element, gaugeUnits, effectiveLevel, 0.0, 0.0, false, isPlayerTarget, suppressReplica);

        if (res.auraApplied() || !res.reactions().isEmpty()) {
            spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), element, 6);
        }

        for (ReactionCalculator.ReactionOutcome r : res.reactions()) {
            handleExternalReactionEffect(world, target, causer, aura, r, effectiveLevel, isPlayerTarget);
        }

        // Infrared: next 3 elemental DMG instances (including Aspect swords, Elemental Arrows & external hits)
        // queue a 1-second delayed 1U Pyro + 3x Burn AoE flare on this target!
        if (hadInfraredBefore && element != Element.PHYSICAL && (icdKey == null || !icdKey.startsWith("infrared_1u_"))) {
            if (aura.consumeInfraredOnElementalHit()) {
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF4520, 1.35f),
                        target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(), 8, 0.35, 0.35, 0.35, 0.03);
            }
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

    /**
     * Applies a transient self-elemental aura (e.g., Barbara E cast & each Melody Loop heal tick) that triggers
     * any cleansing/reaction immediately on that tick and expires cleanly after exactly {@code durationTicks} ticks!
     */
    public static void applyTransientSelfElement(ServerLevel world, ServerPlayer player, Element element, int durationTicks) {
        if (player == null || !player.isAlive() || element == null || element == Element.PHYSICAL) return;
        AuraState aura = GenshinAttachments.getAura(player);
        ReactionCalculator.ApplicationResult res = ReactionCalculator.applyElement(
                aura, element, 0.5f, 25, 0.0, 0.0, false, true);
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
                AABB aoe = player.getBoundingBox().inflate(3.5);
                for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, aoe, e -> e.isAlive() && e != player && !isProtectedTamedDog(e))) {
                    applyOverloadKnockback(world, near, player, player.position());
                }
                world.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.6, player.getZ(), 2, 0.35, 0.25, 0.35, 0.02);
            } else {
                int popupColor = (r.type() == ReactionType.DISPERSION)
                        ? GenshinNetworking.RAINBOW_POPUP_ARGB
                        : r.type().argbColor();
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + player.getBbHeight() + 0.85, player.getZ(),
                        r.type().displayName().toUpperCase(), popupColor, false, true);
            }
        }
        if (aura.hasAura(element)) {
            aura.setTransientAuraDurationTicks(element, Math.max(1, durationTicks));
        }
        syncEntityAura(world, player, aura);
    }

    private static void handleExternalReactionEffect(
            ServerLevel world, LivingEntity target, LivingEntity causer,
            AuraState targetAura, ReactionCalculator.ReactionOutcome r, int sourceLevel, boolean isPlayerTarget
    ) {
        if (!(r.type() == ReactionType.FROZEN && isFreezeImmune(target))) {
            int popupColor = (r.type() == ReactionType.DISPERSION)
                    ? GenshinNetworking.RAINBOW_POPUP_ARGB
                    : r.type().argbColor();
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 0.85, target.getZ(),
                    r.type().displayName().toUpperCase(), popupColor, false, true);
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
                freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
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
            case BLOOM -> {
                if (r.spawnsDendroCore()) {
                    DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, world);
                    double ox = (RNG.nextDouble() - 0.5) * 1.4;
                    double oz = (RNG.nextDouble() - 0.5) * 1.4;
                    core.setPos(target.getX() + ox, target.getY() + 0.25, target.getZ() + oz);
                    int srcLv = spCauser != null
                            ? GenshinAttachments.getPlayerData(spCauser).getActiveCharacter().level
                            : (causer != null ? estimateMobLevel(causer) : 40);
                    core.configure(spCauser != null ? spCauser.getUUID() : null, srcLv, 0.0,
                            DendroCoreEntity.BloomVariant.STANDARD, 0.0, 0.0, 1.0, false);
                    world.addFreshEntity(core);
                }
            }
            case CRYSTALLIZE -> {
                if (r.swirledOrShardElement() != null && r.crystallizeShieldHp() > 0f) {
                    CrystallizeShardEntity shard = new CrystallizeShardEntity(ModEntities.CRYSTALLIZE_SHARD, world);
                    double ox = (RNG.nextDouble() - 0.5) * 1.6;
                    double oz = (RNG.nextDouble() - 0.5) * 1.6;
                    shard.setPos(target.getX() + ox, target.getY() + 0.35, target.getZ() + oz);
                    shard.configure(r.swirledOrShardElement(), r.crystallizeShieldHp());
                    world.addFreshEntity(shard);
                }
            }
            case SANDSTORM -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.GEO, ReactionType.SANDSTORM);
                com.genshincraft.world.SandstormAndRimegrassManager.tryTriggerSandstorm(
                        world, spCauser, target.position(), 5.2, sourceLevel, 0.0, 0.0);
            }
            case SHATTER, BURNING, SWIRL -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, r.type().defaultDamageElement(), r.type());
            }
            case ROOT -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.GEO, ReactionType.ROOT);
                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SLOWNESS, Math.max(36, targetAura.getRootTicks()), 2, false, true, true));
            }
            case RIMEQUOD -> {
                boolean rootable = !isFreezeImmune(target);
                targetAura.applyRimequod(120, rootable, spCauser != null ? spCauser.getUUID() : null, sourceLevel, 0.0, 0.0);
                targetAura.applyNamedResShred("rimequod", Element.DENDRO, 0.30, 120);
                targetAura.applyNamedResShred("rimequod", Element.CRYO, 0.30, 120);
                targetAura.applyNamedResShred("rimequod", Element.ELECTRO, 0.30, 120);
                com.genshincraft.world.SandstormAndRimegrassManager.registerRimequodThornveil(world, target, 120);
            }
            case RIMELINE -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.CRYO, ReactionType.RIMELINE);
                com.genshincraft.world.SandstormAndRimegrassManager.spawnRimelineSporefield(
                        world, spCauser, target.position(), sourceLevel, 0.0, 0.0);
            }
            case DISPERSION -> com.genshincraft.world.SandstormAndRimegrassManager.triggerDispersion(
                    world, causer, target, rxDmg, sourceLevel, 0.0);
            case INFRARED -> {
                targetAura.applyInfrared(3, spCauser != null ? spCauser.getUUID() : null, sourceLevel, 0.0, 0.0);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF4520, 1.7f),
                        target.getX(), target.getY() + 0.8, target.getZ(), 18, 0.5, 0.5, 0.5, 0.05);
            }
            case ULTRAVIOLET -> dealRawReactionDamage(world, spCauser, target, rxDmg, Element.ELECTRO, ReactionType.ULTRAVIOLET);
            case PHOTOSYNTHESIS -> targetAura.applyPhotosynthesis(240, spCauser != null ? spCauser.getUUID() : null, sourceLevel, 0.0);
            case PURIFY -> {
                if (r.swirledOrShardElement() == Element.PHOTO) {
                    com.genshincraft.world.SandstormAndRimegrassManager.triggerPurifyAoe(world, target, 0.0);
                }
            }
            case CORRUPT -> {
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.PYRO, ReactionType.CORRUPT);
                com.genshincraft.world.SandstormAndRimegrassManager.spawnCorruptScorch(world, spCauser, target.position(), sourceLevel, 0.0, 0.0);
            }
            case WITHER -> {
                targetAura.startWither(ReactionCalculator.WITHER_DURATION_TICKS, sourceLevel, 0.0, spCauser != null ? spCauser.getUUID() : null);
                dealRawReactionDamage(world, spCauser, target, rxDmg, Element.ABYSS, ReactionType.WITHER);
            }
            case REPLICA -> {
                if (!(causer instanceof com.genshincraft.entity.ReplicaEntity)
                        && !(target instanceof com.genshincraft.entity.ReplicaEntity)) {
                    com.genshincraft.world.SandstormAndRimegrassManager.spawnReplicaClone(world, spCauser, target, 0.0);
                }
            }
            default -> {}
        }
    }

    public static void tickEntityAura(ServerLevel world, LivingEntity entity) {
        AuraState aura = GenshinAttachments.getAuraIfPresent(entity);
        boolean envChanged = false;

        if ((world.getGameTime() + entity.getId()) % 10 == 0) {
            net.minecraft.core.BlockPos ePos = entity.blockPosition();
            net.minecraft.world.level.biome.Biome.Precipitation precip =
                    (world.isRaining() && world.canSeeSky(ePos))
                            ? world.getBiome(ePos).value().getPrecipitationAt(ePos, world.getSeaLevel())
                            : net.minecraft.world.level.biome.Biome.Precipitation.NONE;
            boolean inSnowWeather = (precip == net.minecraft.world.level.biome.Biome.Precipitation.SNOW);
            boolean inRainWeather = (precip == net.minecraft.world.level.biome.Biome.Precipitation.RAIN);

            if (entity.isInWater() || inRainWeather || entity instanceof Drowned) {
                aura = GenshinAttachments.getAura(entity);
                if (aura.hasAura(Element.PYRO) || aura.hasAura(Element.CRYO) || aura.hasAura(Element.ELECTRO) || aura.hasAura(Element.DENDRO) || aura.hasAura(Element.PHOTO) || aura.hasAura(Element.ABYSS)) {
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
            if (inSnowWeather || entity.isInPowderSnow || entity.getInBlockState().is(Blocks.POWDER_SNOW)
                    || entity instanceof net.minecraft.world.entity.monster.zombie.Frostbite || entity instanceof SnowGolem) {
                aura = GenshinAttachments.getAura(entity);
                if (aura.hasAura(Element.HYDRO) || aura.hasAura(Element.PYRO) || aura.hasAura(Element.ELECTRO) || aura.hasAura(Element.DENDRO) || aura.hasAura(Element.PHOTO) || aura.hasAura(Element.ABYSS)) {
                    applyExternalElement(world, entity, null, Element.CRYO, 1.0f, 25, "env_cryo");
                } else {
                    aura.setAura(Element.CRYO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                }
                envChanged = true;
            }
            // Innate elemental mob auras (including Photo/Anemo/Geo enemies, Abyssal mobs, Infused Dummies & all 9 Elemental Slimes!)
            Element innate = MobElementalDamageRules.innateAuraOf(entity);
            if (innate != null && innate != Element.PHYSICAL) {
                aura = GenshinAttachments.getAura(entity);
                if (!aura.hasAura(innate)) {
                    if (innate == Element.PHOTO || innate == Element.ANEMO || innate == Element.GEO) {
                        aura.setInnateAura(innate, 0.8f, 0.04f);
                    } else if (innate.canPersistAsAura()) {
                        aura.setAura(innate, 0.8f, 0.04f);
                    }
                    envChanged = true;
                }
            }
        }

        if (aura == null) return;

        if (aura.isFrozen() && (isFreezeImmune(entity) || aura.isDisrupted())) {
            aura.clearFrozen();
            envChanged = true;
        }
        boolean hadVisibleClientState = aura.hasVisibleClientState();
        boolean wasFrozen = aura.isFrozen();
        boolean wasStunned = aura.isElectroStunned();
        boolean wasRooted = aura.isRooted();
        boolean wasRimequod = aura.isRimequodActive();
        boolean wasUv = aura.isUltraviolet();
        boolean wasInfrared = aura.getInfraredCharges() > 0;
        boolean wasLum = aura.isLuminescent();
        boolean wasDisrupt = aura.isDisrupted();
        boolean wasWither = aura.isWithering();
        boolean wasShielded = aura.hasShield();
        float prevShieldHp = aura.getShieldHp();

        AuraState.TickEvents events = aura.tick();
        boolean hasVisibleClientState = aura.hasVisibleClientState();
        if (hadVisibleClientState != hasVisibleClientState
                || wasFrozen != aura.isFrozen() || wasStunned != aura.isElectroStunned()
                || wasRooted != aura.isRooted() || wasRimequod != aura.isRimequodActive()
                || wasUv != aura.isUltraviolet() || wasInfrared != (aura.getInfraredCharges() > 0)
                || wasLum != aura.isLuminescent()
                || wasDisrupt != aura.isDisrupted() || wasWither != aura.isWithering()
                || wasShielded != aura.hasShield() || Math.abs(prevShieldHp - aura.getShieldHp()) > 0.5f) {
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
        if (events.triggerRimequodBloom()) {
            ServerPlayer owner = aura.getRimequodOwnerUuid() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getRimequodOwnerUuid());
            double bloomDmg = ReactionCalculator.computeTransformativeDamage(
                    ReactionType.RIMEQUOD, aura.getRimequodSourceLevel(), aura.getRimequodSourceEm(), aura.getRimequodSourceBonus());
            AABB aoe = entity.getBoundingBox().inflate(4.6);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                    e -> e.isAlive() && (e == entity || canAffectEntity(owner, e)))) {
                dealRawReactionDamage(world, owner, mob, bloomDmg, Element.DENDRO, ReactionType.RIMEQUOD);
            }
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x76F5DA, 1.9f),
                    entity.getX(), entity.getY() + 0.7, entity.getZ(), 28, 1.5, 0.7, 1.5, 0.06);
            world.sendParticles(ParticleTypes.SNOWFLAKE, entity.getX(), entity.getY() + 0.8, entity.getZ(), 18, 1.4, 0.6, 1.4, 0.05);
            GenshinSounds.playReaction(world, entity.position(), ReactionType.RIMEQUOD, Element.CRYO);
            GenshinNetworking.broadcastPopup(world, entity.getX(), entity.getY() + entity.getBbHeight() + 1.05, entity.getZ(),
                    "❄ RIMEQUOD BLOOM!", ReactionType.RIMEQUOD.argbColor(), true, true);
        }
        if (aura.isRimequodRooted() && !isFreezeImmune(entity)) {
            Vec3 cur = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
            entity.syncVelocity = true;
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setJumping(false);
            }
            if (world.getGameTime() % 6 == 0) {
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x76F5DA, 1.3f),
                        entity.getX(), entity.getY() + 0.65, entity.getZ(), 3, 0.35, 0.35, 0.35, 0.02);
            }
        }
        if (aura.isRooted() && world.getGameTime() % 8 == 0) {
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x749844, 1.25f),
                    entity.getX(), entity.getY() + 0.55, entity.getZ(), 2, 0.35, 0.35, 0.35, 0.01);
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x8C6238, 1.25f),
                    entity.getX(), entity.getY() + 0.45, entity.getZ(), 2, 0.35, 0.3, 0.35, 0.01);
        }
        if (events.triggerInfrared()) {
            // Photo + Pyro (Infrared): after 1s delay, apply extra 1U Pyro on THIS target + deal 3x Burning AoE DMG (NO Pyro on AoE!)
            int irIdx = 0;
            for (AuraState.DelayedInfrared ir : aura.drainReadyInfrareds()) {
                ServerPlayer owner = ir.ownerUuid == null ? null : world.getServer().getPlayerList().getPlayer(ir.ownerUuid);
                applyExternalElement(world, entity, owner, Element.PYRO, 1.0f, ir.level,
                        "infrared_1u_" + world.getGameTime() + "_" + (irIdx++));
                double irAoeDmg = 3.0 * ReactionCalculator.computeTransformativeDamage(
                        ReactionType.BURNING, ir.level, ir.em, ir.bonus);
                AABB aoe = entity.getBoundingBox().inflate(4.5);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                        e -> e.isAlive() && (e == entity || canAffectEntity(owner, e)))) {
                    dealRawReactionDamage(world, owner, mob, irAoeDmg, Element.PYRO, ReactionType.INFRARED);
                }
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF4218, 1.9f),
                        entity.getX(), entity.getY() + 0.7, entity.getZ(), 24, 1.6, 0.6, 1.6, 0.06);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                        entity.getX(), entity.getY() + 0.25, entity.getZ(), 0f, 0f, 4.5f, 0.36f, 0xFF4A22, 0);
                GenshinSounds.playReaction(world, entity.position(), ReactionType.INFRARED, Element.PYRO);
                GenshinNetworking.broadcastPopup(world, entity.getX(), entity.getY() + entity.getBbHeight() + 1.1, entity.getZ(),
                        "★ INFRARED FLARE!", ReactionType.INFRARED.argbColor(), true, true);
            }
        }
        if (events.triggerPhotosynthesis()) {
            // Photo + Dendro (Photosynthesis): every 3s deals 10% of taken DMG during that window as Dendro + applies 1U Dendro!
            ServerPlayer owner = aura.getPhotosynthesisOwnerUuid() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getPhotosynthesisOwnerUuid());
            if (events.photosynthesisBurstDmg() > 0.05) {
                dealRawReactionDamage(world, owner, entity, events.photosynthesisBurstDmg(), Element.DENDRO, ReactionType.PHOTOSYNTHESIS);
            }
            applyExternalElement(world, entity, owner, Element.DENDRO, 1.0f, aura.getPhotosynthesisSourceLevel(),
                    "photosynth_" + world.getGameTime());
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xC8FF62, 1.6f),
                    entity.getX(), entity.getY() + 0.8, entity.getZ(), 14, 0.55, 0.55, 0.55, 0.04);
            GenshinSounds.playReaction(world, entity.position(), ReactionType.PHOTOSYNTHESIS, Element.DENDRO);
            GenshinNetworking.broadcastPopup(world, entity.getX(), entity.getY() + entity.getBbHeight() + 1.0, entity.getZ(),
                    "✦ PHOTOSYNTHESIS", ReactionType.PHOTOSYNTHESIS.argbColor(), false, true);
        }
        if (events.triggerWither()) {
            // Abyss + Dendro (Wither): 1.0x Burning DMG every 10 ticks (halved tick rate, doubled tick DMG -> same DPS, half lag!) + INFECTIOUS!
            ServerPlayer owner = aura.getWitherOwnerUuid() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getWitherOwnerUuid());
            double rawDmg = ReactionCalculator.WITHER_TICK_BURNING_MULT * ReactionCalculator.computeTransformativeDamage(
                    ReactionType.BURNING, aura.getWitherSourceLevel(), aura.getWitherSourceEm(), 0.0);
            double dmg = (entity instanceof Player) ? Math.min(3.2, Math.max(0.5, rawDmg * 0.45)) : rawDmg;
            dealRawReactionDamage(world, owner, entity, dmg, Element.ABYSS, ReactionType.WITHER);
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x5A3278, 1.45f),
                    entity.getX(), entity.getY() + 0.75, entity.getZ(), 5, 0.45, 0.45, 0.45, 0.02);
            // Infectious spread: fires cleanly once every 20 ticks (1.0s) for every withered entity!
            if (aura.getWitherTicks() % 20 < AuraState.WITHER_TICK_INTERVAL_TICKS) {
                AABB spreadBox = entity.getBoundingBox().inflate(4.5);
                for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, spreadBox,
                        e -> e != entity && e.isAlive() && !isProtectedTamedDog(e))) {
                    AuraState na = GenshinAttachments.getAuraIfPresent(near);
                    if (na != null && !na.isWithering() && (na.hasAura(Element.DENDRO) || na.isQuickened())) {
                        na.startWither(ReactionCalculator.WITHER_DURATION_TICKS,
                                aura.getWitherSourceLevel(), aura.getWitherSourceEm(), aura.getWitherOwnerUuid());
                        Vec3 from = entity.position().add(0, entity.getBbHeight() * 0.55, 0);
                        Vec3 diff = near.position().add(0, near.getBbHeight() * 0.55, 0).subtract(from);
                        float wYaw = (float) Math.atan2(diff.x, diff.z);
                        float wPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                                from.x, from.y, from.z, wYaw, wPitch, (float) Math.max(0.8, diff.length()), 0.36f, 0x7A42B8, 0);
                        world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x7242A8, 1.65f),
                                near.getX(), near.getY() + 0.85, near.getZ(), 14, 0.45, 0.5, 0.45, 0.04);
                        GenshinNetworking.broadcastPopup(world, near.getX(), near.getY() + near.getBbHeight() + 0.9, near.getZ(),
                                "WITHER SPREAD!", ReactionType.WITHER.argbColor(), true, true);
                        syncEntityAura(world, near, na);
                    }
                }
            }
        }
        if (aura.isUltraviolet() && world.getGameTime() % 6 == 0) {
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xC255FF, 1.35f),
                    entity.getX(), entity.getY() + 0.85, entity.getZ(), 3, 0.4, 0.45, 0.4, 0.02);
        }
        if (aura.isLuminescent() && world.getGameTime() % 6 == 0) {
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x9BE8FF, 1.35f),
                    entity.getX(), entity.getY() + 0.85, entity.getZ(), 3, 0.4, 0.45, 0.4, 0.02);
        }
        if (aura.isDisrupted() && world.getGameTime() % 6 == 0) {
            world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x88CCFF, 1.4f),
                    entity.getX(), entity.getY() + 0.85, entity.getZ(), 3, 0.45, 0.45, 0.45, 0.03);
            world.sendParticles(ParticleTypes.SNOWFLAKE, entity.getX(), entity.getY() + 0.9, entity.getZ(), 2, 0.4, 0.4, 0.4, 0.02);
        }
        if (aura.isFrozen() && world.getGameTime() % 5 == 0) {
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.7, entity.getZ(), Element.CRYO, 3);
        }
        if (aura.isElectroStunned() && world.getGameTime() % 2 == 0) {
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.8, entity.getZ(), Element.ELECTRO, 3);
        }
        // Hu Tao Blood Blossom periodic 4s Pyro DoT tick!
        if (aura.pollHuTaoBloomTick()) {
            ServerPlayer htOwner = aura.getHuTaoBloomOwner() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getHuTaoBloomOwner());
            if (htOwner != null) {
                PlayerGenshinData htd = GenshinAttachments.getPlayerData(htOwner);
                CharacterInstance ht = htd.roster.get("hu_tao");
                if (ht != null) {
                    ComputedStats htSt = htd.computeStats(ht);
                    dealElementalHit(world, htOwner, entity, ht, htSt, Element.PYRO,
                            aura.getHuTaoBloomScaling(), 0.92, aura.getHuTaoBloomTf(), 1.0f,
                            "hu_tao_blood_blossom", true, false, false, false);
                    world.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(),
                            10, 0.35, 0.35, 0.35, 0.04);
                }
            }
        }
        // Charlotte E Snappy Silhouette / Focused Impression periodic 1.5s Cryo DoT tick!
        if (aura.pollCharlotteMarkTick()) {
            ServerPlayer chOwner = aura.getCharlotteMarkOwner() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getCharlotteMarkOwner());
            if (chOwner != null) {
                PlayerGenshinData chd = GenshinAttachments.getPlayerData(chOwner);
                CharacterInstance ch = chd.roster.get("charlotte");
                if (ch != null) {
                    ComputedStats chSt = chd.computeStats(ch);
                    dealElementalHit(world, chOwner, entity, ch, chSt, Element.CRYO,
                            aura.getCharlotteMarkScaling(), 0.58, aura.getCharlotteMarkTf(), 1.0f,
                            "charlotte_mark_dot", true, false, false, false);
                    world.sendParticles(ParticleTypes.SNOWFLAKE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(),
                            6, 0.3, 0.3, 0.3, 0.02);
                }
            }
        }
        // Tartaglia C4 (Abyssal Mayhem: Hydrospout): periodic off-field Riptide AoE every 4s!
        if (aura.pollTartagliaC4Tick()) {
            ServerPlayer tOwner = aura.getTartagliaRiptideOwner() == null
                    ? null : world.getServer().getPlayerList().getPlayer(aura.getTartagliaRiptideOwner());
            if (tOwner != null) {
                PlayerGenshinData td = GenshinAttachments.getPlayerData(tOwner);
                CharacterInstance tart = td.roster.get("tartaglia");
                if (tart != null && tart.constellation >= 4) {
                    ComputedStats tSt = td.computeStats(tart);
                    com.genshincraft.character.AbilityVfxEngine.playShockwave(world, entity.getX(), entity.getY() + 0.4, entity.getZ(), Element.HYDRO, 3.6f, 0.32f);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(3.4),
                            e -> canAffectEntity(tOwner, e))) {
                        dealElementalHit(world, tOwner, near, tart, tSt, Element.HYDRO,
                                tSt.totalAtk(), 0.95, 1.0, 1.0f, "tartaglia_c4_riptide", true, false, false, false);
                    }
                }
            }
        }

        // Only sync on state transitions, or staggered every 20 ticks while an aura/status is actually active!
        // Idle mobs with empty AuraState emit ZERO network packets.
        if (envChanged || (hasVisibleClientState && (world.getGameTime() + entity.getId()) % 20 == 0)) {
            syncEntityAura(world, entity, aura);
        }
    }

    public static void syncEntityAura(ServerLevel world, LivingEntity entity, AuraState aura) {
        List<String> ids = new ArrayList<>();
        for (Element e : aura.getActiveAuraElements()) ids.add(e.id());
        int flags = 0;
        if (aura.isRooted()) flags |= GenshinNetworking.AURA_FLAG_ROOTED;
        if (aura.isUltraviolet()) flags |= GenshinNetworking.AURA_FLAG_ULTRAVIOLET;
        if (aura.isLuminescent()) flags |= GenshinNetworking.AURA_FLAG_LUMINESCENT;
        if (aura.isDisrupted()) flags |= GenshinNetworking.AURA_FLAG_DISRUPTED;
        if (aura.isWithering()) flags |= GenshinNetworking.AURA_FLAG_WITHERING;
        if (aura.isPurifiedForPhoto() || aura.isPurifiedForAbyss()) flags |= GenshinNetworking.AURA_FLAG_PURIFIED;
        if (aura.getInfraredCharges() > 0) flags |= GenshinNetworking.AURA_FLAG_INFRARED;
        if (aura.isPhotosynthesisActive()) flags |= GenshinNetworking.AURA_FLAG_PHOTOSYNTHESIS;
        int lisaStacks = Math.max(0, Math.min(3, aura.getLisaConductiveStacks()));
        flags |= (lisaStacks << GenshinNetworking.AURA_FLAG_LISA_STACK_SHIFT);
        if (aura.hasRiptide()) flags |= GenshinNetworking.AURA_FLAG_RIPTIDE;
        if (aura.hasHuTaoBloom()) flags |= GenshinNetworking.AURA_FLAG_HU_TAO_BLOOM;
        if (aura.hasYoimiyaBlaze()) flags |= GenshinNetworking.AURA_FLAG_YOIMIYA_BLAZE;
        if (aura.isYelanMarked()) flags |= GenshinNetworking.AURA_FLAG_YELAN_MARKED;
        float shHp = aura.hasShield() ? aura.getShieldHp() : 0f;
        float shMax = aura.hasShield() ? aura.getShieldMaxHp() : 0f;
        String shEl = (aura.hasShield() && aura.getShieldElement() != null) ? aura.getShieldElement().id() : "";
        GenshinNetworking.broadcastAura(world, entity.getId(), entity.getX(), entity.getY(), entity.getZ(),
                ids, aura.isFrozen(), aura.isQuickened(), aura.isBurning(), aura.isElectroStunned(), aura.hasSeedOfSkandha(), flags,
                shHp, shMax, shEl);
    }

    /**
     * Freezes strictly the top 1 water layer (still water source blocks with non-water above)
     * under, around, and on contact with Cryo / Freeze attacks into Frosted Ice (authentic Genshin ice-bridging!).
     */
    public static int freezeWaterLayerAround(ServerLevel world, double x, double y, double z, int radius) {
        if (world == null || radius < 0) return 0;
        int r = Math.min(5, radius);
        net.minecraft.core.BlockPos center = net.minecraft.core.BlockPos.containing(x, y, z);
        int frozen = 0;
        net.minecraft.core.BlockPos.MutableBlockPos cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > (r * r + 1)) continue;
                // Check at contact height, 1 above, and up to 4 below so aerial Cryo slashes/arrows freeze water directly underneath!
                for (int dy = 1; dy >= -4; dy--) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    var st = world.getBlockState(cursor);
                    if (st.is(Blocks.WATER) && st.getFluidState().isSource()) {
                        var above = world.getBlockState(cursor.above());
                        if (!above.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
                            net.minecraft.core.BlockPos frozenPos = cursor.immutable();
                            world.setBlockAndUpdate(frozenPos, Blocks.FROSTED_ICE.defaultBlockState());
                            world.scheduleTick(frozenPos, Blocks.FROSTED_ICE, 90 + world.getRandom().nextInt(70));
                            frozen++;
                            break; // Strictly ONE water layer!
                        }
                    }
                }
            }
        }
        if (frozen > 0) {
            world.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.2, z, Math.min(18, frozen * 2), r * 0.55, 0.15, r * 0.55, 0.02);
        }
        return frozen;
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
            case PHOTO -> ParticleTypes.END_ROD;
            case ABYSS -> ParticleTypes.WITCH;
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
