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
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.DrownedEntity;
import net.minecraft.entity.mob.MagmaCubeEntity;
import net.minecraft.entity.mob.StrayEntity;
import net.minecraft.entity.passive.SnowGolemEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Executes Genshin elemental combat, reactions, Dendro Core triggers, Crystallize shards,
 * Swirl spreads, Overloaded AoE, Electro-Charged chains, environmental auras, and floating popups.
 */
public final class ElementalCombatEngine {
    private static final Random RNG = new Random();

    private ElementalCombatEngine() {}

    /**
     * Deals a complete Genshin-calculated elemental hit from a player's character onto a target mob.
     */
    public static double dealElementalHit(
            ServerWorld world,
            ServerPlayerEntity attacker,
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
        if (target == null || !target.isAlive()) return 0.0;

        AuraState aura = GenshinAttachments.getAura(target);
        long nowTick = world.getTime();
        boolean passesIcd = aura.checkAndConsumeIcd(icdKey, nowTick, ignoreIcd);

        // Compute artifact 4pc reaction & situational bonuses across all 42 sets
        double reactionDmgBonus = 0.0;
        if (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH) && element == Element.PYRO) {
            reactionDmgBonus += 0.25;
        }
        if (stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER) && element == Element.ANEMO) {
            reactionDmgBonus += 0.60;
        }
        if (stats.hasFourPiece(ArtifactSet.THUNDERING_FURY) && element == Element.ELECTRO) {
            reactionDmgBonus += 0.35;
        }
        if (stats.hasFourPiece(ArtifactSet.FLOWER_OF_PARADISE_LOST)) {
            reactionDmgBonus += 0.60;
        }
        if (stats.hasFourPiece(ArtifactSet.DEEPWOOD_MEMORIES) && !isNormal) {
            aura.applyResShred(Element.DENDRO, 0.25, 160);
        }

        // Check nearby Dendro Cores for Burgeon (Pyro) or Hyperbloom (Electro)
        if (element == Element.PYRO || element == Element.ELECTRO) {
            triggerNearbyDendroCores(world, attacker, target.getPos(), element, charInst.level, stats.em(), reactionDmgBonus);
        }

        ReactionCalculator.ApplicationResult appResult = passesIcd
                ? ReactionCalculator.applyElement(aura, element, gaugeUnits, charInst.level, stats.em(), reactionDmgBonus, isBlunt)
                : new ReactionCalculator.ApplicationResult(false, List.of());

        // Compute final hit damage with Amplifying & Additive reactions!
        int targetLevel = estimateMobLevel(target);
        double defIgnore = ("raiden".equals(charInst.characterId) && isBurst && charInst.constellation >= 2) ? 0.25 : 0.0;
        double dmgBonus = stats.dmgBonusFor(element, isNormal, isBurst);
        double critRate = stats.critRate();
        double critDmg = stats.critDmg();

        // Blizzard Strayer, Thundersoother, Lavawalker, Unfinished Reverie 4pc situational bonuses
        if (stats.hasFourPiece(ArtifactSet.BLIZZARD_STRAYER)) {
            if (aura.isFrozen()) critRate += 0.30;
            else if (aura.hasAura(Element.CRYO)) critRate += 0.20;
        }
        if (stats.hasFourPiece(ArtifactSet.THUNDERSOOTHER) && aura.hasAura(Element.ELECTRO)) {
            dmgBonus += 0.30;
        }
        if (stats.hasFourPiece(ArtifactSet.LAVAWALKER) && aura.hasAura(Element.PYRO)) {
            dmgBonus += 0.30;
        }
        if (stats.hasFourPiece(ArtifactSet.UNFINISHED_REVERIE) && aura.isBurning()) {
            dmgBonus += 0.35;
        }

        // Kaeya A4 / C1 Cryo CRIT bonus
        if ("kaeya".equals(charInst.characterId) && (aura.hasAura(Element.CRYO) || aura.isFrozen())
                && (charInst.hasA4Passive() || charInst.constellation >= 1)) {
            critRate += 0.15;
        }
        // Diluc A4 Melt/Vape CRIT DMG bonus
        if ("diluc".equals(charInst.characterId) && charInst.hasA4Passive() && appResult.totalAmplifyingMultiplier() > 1.0) {
            critDmg += 0.15;
        }

        StatCalculator.DamageRoll roll = StatCalculator.calculateDamage(
                scalingStat,
                motionValue,
                talentLevelFactor,
                charInst.def().constellationPowerFactor(charInst.constellation),
                appResult.totalAdditiveBonus(),
                dmgBonus,
                critRate,
                critDmg,
                appResult.totalAmplifyingMultiplier(),
                charInst.level,
                targetLevel,
                defIgnore,
                0.10,
                aura.getTotalResShred(element),
                RNG
        );

        // Apply damage to target bypassing vanilla invulnerability frames so rapid multi-hit combos & reactions land!
        target.timeUntilRegen = 0;
        DamageSource source = attacker != null
                ? world.getDamageSources().playerAttack(attacker)
                : world.getDamageSources().magic();
        target.damage(source, (float) roll.finalDamage());

        spawnElementParticles(world, target.getX(), target.getY() + target.getHeight() * 0.5, target.getZ(), element, 8);
        String dmgLabel = String.format("%.1f%s", roll.finalDamage(), roll.isCrit() ? "!" : "");
        GenshinNetworking.broadcastPopup(world,
                target.getX() + (RNG.nextDouble() - 0.5) * 0.6,
                target.getY() + target.getHeight() + 0.35,
                target.getZ() + (RNG.nextDouble() - 0.5) * 0.6,
                dmgLabel, element.argbColor(), roll.isCrit(), false);

        // Process reaction side-effects
        if (!appResult.reactions().isEmpty()) {
            PlayerGenshinData pData = attacker != null ? GenshinAttachments.getPlayerData(attacker) : null;
            for (ReactionCalculator.ReactionOutcome r : appResult.reactions()) {
                handleReactionEffects(world, attacker, pData, charInst, stats, target, aura, r);
            }
            // Nahida Seed of Skandha Tri-Karma trigger on any reaction!
            if (aura.hasSeedOfSkandha() && attacker != null && pData != null && pData.roster.containsKey("nahida")) {
                CharacterInstance nahida = pData.roster.get("nahida");
                ComputedStats nStats = pData.computeStats(nahida);
                double triKarma = (nStats.totalAtk() * 1.50 + nStats.em() * 0.025) * 0.7;
                dealRawReactionDamage(world, attacker, target, triKarma, Element.DENDRO, ReactionType.SPREAD);
                spawnElementParticles(world, target.getX(), target.getY() + 1.0, target.getZ(), Element.DENDRO, 10);
            }
            // Mavuika A1: Pyro reaction grants ATK buff
            if (pData != null && element == Element.PYRO && pData.roster.containsKey("mavuika") && pData.roster.get("mavuika").hasA1Passive()) {
                pData.mavuikaBuffTicks = Math.max(pData.mavuikaBuffTicks, 200);
            }
        }

        syncEntityAura(world, target, aura);
        return roll.finalDamage();
    }

    public static void triggerNearbyDendroCores(ServerWorld world, ServerPlayerEntity attacker, Vec3d center,
                                                Element triggerElement, int level, double em, double reactionBonus) {
        Box box = Box.of(center, 7.0, 4.0, 7.0);
        List<DendroCoreEntity> cores = world.getEntitiesByClass(DendroCoreEntity.class, box, DendroCoreEntity::isAlive);
        for (DendroCoreEntity core : cores) {
            if (triggerElement == Element.PYRO) {
                core.triggerBurgeon(world, attacker, level, em, reactionBonus);
            } else if (triggerElement == Element.ELECTRO) {
                core.triggerHyperbloom(world, attacker, level, em, reactionBonus);
            }
        }
    }

    private static void handleReactionEffects(
            ServerWorld world,
            ServerPlayerEntity attacker,
            PlayerGenshinData pData,
            CharacterInstance charInst,
            ComputedStats stats,
            LivingEntity target,
            AuraState targetAura,
            ReactionCalculator.ReactionOutcome r
    ) {
        GenshinNetworking.broadcastPopup(world,
                target.getX(),
                target.getY() + target.getHeight() + 0.85,
                target.getZ(),
                r.type().displayName().toUpperCase(),
                r.type().argbColor(), false, true);

        switch (r.type()) {
            case OVERLOADED -> {
                Box aoe = target.getBoundingBox().expand(4.0);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, aoe, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), Element.PYRO, ReactionType.OVERLOADED);
                    Vec3d knock = mob.getPos().subtract(target.getPos()).normalize().multiply(0.55);
                    mob.addVelocity(knock.x, 0.32, knock.z);
                }
                world.spawnParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.6, target.getZ(), 2, 0.4, 0.3, 0.4, 0.02);
                world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 0.65f, 1.3f);
            }
            case SUPERCONDUCT -> {
                Box aoe = target.getBoundingBox().expand(4.0);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, aoe, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    GenshinAttachments.getAura(mob).applySuperconduct(240);
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), Element.CRYO, ReactionType.SUPERCONDUCT);
                }
                spawnElementParticles(world, target.getX(), target.getY() + 0.7, target.getZ(), Element.CRYO, 14);
            }
            case ELECTRO_CHARGED -> {
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                Box chain = target.getBoundingBox().expand(5.0);
                for (LivingEntity other : world.getEntitiesByClass(LivingEntity.class, chain,
                        e -> e != target && e.isAlive() && !(e instanceof ServerPlayerEntity) && GenshinAttachments.getAura(e).hasAura(Element.HYDRO))) {
                    dealRawReactionDamage(world, attacker, other, r.transformativeDamage() * 0.85, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                    spawnElementParticles(world, other.getX(), other.getY() + 0.8, other.getZ(), Element.ELECTRO, 6);
                }
            }
            case SWIRL -> {
                Element swirled = r.swirledOrShardElement();
                if (stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER)) {
                    targetAura.applyResShred(swirled, 0.30, 200);
                }
                if ("traveler_anemo".equals(charInst.characterId)) {
                    if (charInst.hasA1Passive()) targetAura.applyResShred(swirled, 0.15, 160);
                    if (charInst.hasA4Passive() && pData != null) {
                        pData.travelerEmBuffTicks = 160;
                        charInst.currentHp = Math.min((float) stats.maxHp(), charInst.currentHp + (float) (stats.maxHp() * 0.04));
                    }
                }
                Box spread = target.getBoundingBox().expand(5.0);
                for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, spread, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    dealRawReactionDamage(world, attacker, mob, r.transformativeDamage(), swirled, ReactionType.SWIRL);
                    if (mob != target) {
                        AuraState otherAura = GenshinAttachments.getAura(mob);
                        ReactionCalculator.applyElement(otherAura, swirled, 1.0f, charInst.level, stats.em(), 0.0, false);
                        syncEntityAura(world, mob, otherAura);
                    }
                }
                spawnElementParticles(world, target.getX(), target.getY() + 0.8, target.getZ(), swirled, 14);
            }
            case SHATTER, BURNING -> {
                dealRawReactionDamage(world, attacker, target, r.transformativeDamage(), r.type().defaultDamageElement(), r.type());
            }
            case BLOOM -> {
                // Enforce Genshin max 5 Dendro Cores nearby
                List<DendroCoreEntity> existing = world.getEntitiesByClass(DendroCoreEntity.class,
                        target.getBoundingBox().expand(16.0), DendroCoreEntity::isAlive);
                if (existing.size() >= 5) {
                    existing.get(0).discard();
                }
                DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, world);
                core.refreshPositionAndAngles(
                        target.getX() + (RNG.nextDouble() - 0.5) * 1.4,
                        target.getY() + 0.1,
                        target.getZ() + (RNG.nextDouble() - 0.5) * 1.4, 0, 0);
                core.configure(attacker != null ? attacker.getUuid() : null, charInst.level, stats.em());
                world.spawnEntity(core);
            }
            case CRYSTALLIZE -> {
                CrystallizeShardEntity shard = new CrystallizeShardEntity(ModEntities.CRYSTALLIZE_SHARD, world);
                shard.refreshPositionAndAngles(
                        target.getX() + (RNG.nextDouble() - 0.5) * 1.8,
                        target.getY() + 0.25,
                        target.getZ() + (RNG.nextDouble() - 0.5) * 1.8, 0, 0);
                shard.configure(r.swirledOrShardElement(), r.crystallizeShieldHp());
                world.spawnEntity(shard);
            }
            case FROZEN -> {
                spawnElementParticles(world, target.getX(), target.getY() + 0.8, target.getZ(), Element.CRYO, 16);
                world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.7f, 1.4f);
            }
            default -> {}
        }

        // Fischl A4: Electro reaction smite while Oz is active!
        if (pData != null && attacker != null && isElectroReaction(r.type()) && pData.roster.containsKey("fischl")) {
            CharacterInstance fischl = pData.roster.get("fischl");
            boolean ozActive = pData.deployables.stream().anyMatch(d -> "turret_fischl".equals(d.kind));
            if (ozActive && fischl.hasA4Passive()) {
                ComputedStats fStats = pData.computeStats(fischl);
                dealRawReactionDamage(world, attacker, target, fStats.totalAtk() * 1.10 * 0.65, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
                spawnElementParticles(world, target.getX(), target.getY() + 1.2, target.getZ(), Element.ELECTRO, 8);
            }
        }
    }

    private static boolean isElectroReaction(ReactionType type) {
        return type == ReactionType.OVERLOADED || type == ReactionType.ELECTRO_CHARGED
                || type == ReactionType.SUPERCONDUCT || type == ReactionType.QUICKEN
                || type == ReactionType.AGGRAVATE || type == ReactionType.HYPERBLOOM;
    }

    public static void dealRawReactionDamage(ServerWorld world, ServerPlayerEntity attacker, LivingEntity target,
                                             double rawDamage, Element element, ReactionType reactionType) {
        if (!target.isAlive() || rawDamage <= 0.05) return;
        AuraState aura = GenshinAttachments.getAura(target);
        double netRes = 0.10 - aura.getTotalResShred(element);
        double resMult = netRes < 0 ? (1.0 - netRes / 2.0) : (1.0 - Math.min(0.75, netRes));
        double finalDmg = Math.max(0.5, rawDamage * resMult);

        target.timeUntilRegen = 0;
        DamageSource source = attacker != null
                ? world.getDamageSources().playerAttack(attacker)
                : world.getDamageSources().magic();
        target.damage(source, (float) finalDmg);
        GenshinNetworking.broadcastPopup(world,
                target.getX() + (RNG.nextDouble() - 0.5) * 0.7,
                target.getY() + target.getHeight() + 0.5,
                target.getZ() + (RNG.nextDouble() - 0.5) * 0.7,
                String.format("%.1f", finalDmg),
                reactionType.argbColor(), false, false);
    }

    /**
     * Ticks environmental auras (water/rain -> Hydro, fire/lava -> Pyro, powder snow -> Cryo, innate mob auras)
     * and periodic DoTs (Electro-Charged, Burning) for nearby living entities.
     */
    public static void tickEntityAura(ServerWorld world, LivingEntity entity) {
        AuraState aura = GenshinAttachments.getAuraIfPresent(entity);
        boolean envChanged = false;

        // Environmental triggers every 10 ticks
        if ((world.getTime() + entity.getId()) % 10 == 0) {
            if (entity.isTouchingWaterOrRain() || entity instanceof DrownedEntity) {
                aura = GenshinAttachments.getAura(entity);
                aura.setAura(Element.HYDRO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                envChanged = true;
            }
            if (entity.isOnFire() || entity.isInLava() || entity instanceof BlazeEntity || entity instanceof MagmaCubeEntity) {
                aura = GenshinAttachments.getAura(entity);
                aura.setAura(Element.PYRO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                envChanged = true;
            }
            if (entity.inPowderSnow || entity.getBlockStateAtPos().isOf(Blocks.POWDER_SNOW)
                    || entity instanceof StrayEntity || entity instanceof SnowGolemEntity) {
                aura = GenshinAttachments.getAura(entity);
                aura.setAura(Element.CRYO, 0.8f, ReactionCalculator.decayRateForGauge(1f));
                envChanged = true;
            }
        }

        if (aura == null) return;

        AuraState.TickEvents events = aura.tick();
        if (events.triggerElectroCharged()) {
            double dmg = ReactionCalculator.computeTransformativeDamage(
                    ReactionType.ELECTRO_CHARGED, aura.getElectroChargedSourceLevel(), aura.getElectroChargedSourceEm(), 0.0);
            dealRawReactionDamage(world, null, entity, dmg, Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.8, entity.getZ(), Element.ELECTRO, 5);
        }
        if (events.triggerBurning()) {
            double dmg = ReactionCalculator.computeTransformativeDamage(
                    ReactionType.BURNING, aura.getBurningSourceLevel(), aura.getBurningSourceEm(), 0.0);
            dealRawReactionDamage(world, null, entity, dmg, Element.PYRO, ReactionType.BURNING);
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.8, entity.getZ(), Element.PYRO, 4);
        }
        if (aura.isFrozen() && world.getTime() % 5 == 0) {
            spawnElementParticles(world, entity.getX(), entity.getY() + 0.7, entity.getZ(), Element.CRYO, 3);
        }

        if (envChanged || world.getTime() % 10 == 0) {
            syncEntityAura(world, entity, aura);
        }
    }

    public static void syncEntityAura(ServerWorld world, LivingEntity entity, AuraState aura) {
        List<String> ids = new ArrayList<>();
        for (Element e : aura.getActiveAuraElements()) {
            ids.add(e.id());
        }
        GenshinNetworking.broadcastAura(world, entity.getId(), entity.getX(), entity.getY(), entity.getZ(),
                ids, aura.isFrozen(), aura.isQuickened(), aura.isBurning());
    }

    public static void spawnElementParticles(ServerWorld world, double x, double y, double z, Element element, int count) {
        ParticleEffect particle = switch (element) {
            case PYRO -> ParticleTypes.FLAME;
            case HYDRO -> ParticleTypes.SPLASH;
            case CRYO -> ParticleTypes.SNOWFLAKE;
            case ELECTRO -> ParticleTypes.ELECTRIC_SPARK;
            case ANEMO -> ParticleTypes.CLOUD;
            case GEO -> ParticleTypes.END_ROD;
            case DENDRO -> ParticleTypes.HAPPY_VILLAGER;
            case PHYSICAL -> ParticleTypes.CRIT;
        };
        world.spawnParticles(particle, x, y, z, count, 0.35, 0.35, 0.35, 0.05);
    }

    public static int estimateMobLevel(LivingEntity mob) {
        float maxHp = mob.getMaxHealth();
        if (maxHp >= 300f) return 90; // Warden / Wither
        if (maxHp >= 180f) return 80; // Ender Dragon
        if (maxHp >= 60f) return 60;  // Elder Guardian / Ravager
        if (maxHp >= 30f) return 40;  // Enderman / Piglin Brute
        return 20;                    // Standard overworld mobs
    }
}
