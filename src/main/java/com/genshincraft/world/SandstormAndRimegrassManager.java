package com.genshincraft.world;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.element.ReactionType;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.ReplicaEntity;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages persistent world-space elemental reaction zones & pair tethers:
 * 0) Sandstorm (Anemo + Geo Crystal -> static Anemo-MC-style Geo tornado dealing periodical Geo DMG)
 * 1) Rimeline Sporefield (Cryo on Dendro -> 10s frosty thorn field flaring periodically + Galvanized Electro synergy)
 * 2) Rimequod Thornveil (Dendro on Cryo -> 6s 3D curling frost-thorn snare visual)
 * 3) Corrupt Scorch (Abyss + Pyro -> static circular purple scorch area, 3x Burning duration, Burning DMG, applies Pyro+Abyss)
 * 4) Absorb Chain (Abyss + Electro -> chains two nearby enemies within 2 blocks for 6+0.01*EM s; collision deals Overload DMG once)
 * Plus instant Photo/Abyss reaction helpers: Dispersion, Diffraction, Growth, Purify AoE, and Replica summoning!
 */
public final class SandstormAndRimegrassManager {
    public static final int ZONE_SANDSTORM = 0;
    public static final int ZONE_RIMELINE_SPOREFIELD = 1;
    public static final int ZONE_RIMEQUOD_THORNVEIL = 2;
    public static final int ZONE_CORRUPT_SCORCH = 3;
    public static final int ZONE_ABSORB_CHAIN = 4;

    public static final int SANDSTORM_DURATION_TICKS = 120; // 6.0s
    public static final double SANDSTORM_RADIUS = 4.4;
    public static final int MAX_SANDSTORMS_PER_WORLD = 6;

    public static final int RIMELINE_DURATION_TICKS = 200; // 10.0s
    public static final double RIMELINE_RADIUS = 4.8;
    public static final int RIMELINE_FLARE_INTERVAL = 40; // every 2.0s
    public static final int MAX_SPOREFIELDS_PER_WORLD = 4;

    public static final double CORRUPT_SCORCH_RADIUS = 4.5;
    public static final int CORRUPT_SCORCH_TICK_INTERVAL = 20; // 1.0s (halved frequency, doubled DMG -> same DPS, half lag!)
    public static final int MAX_SCORCHES_PER_WORLD = 6;
    public static final int MAX_REPLICAS_NEAR_TARGET = 2;
    public static final int MAX_REPLICAS_PER_WORLD = 4;
    public static final long REPLICA_PER_TARGET_COOLDOWN_TICKS = 40L; // 2.0s cooldown prevents rapid crowd respawn churn!
    private static final Map<UUID, Long> REPLICA_SPAWN_COOLDOWNS = new ConcurrentHashMap<>();

    public static final double ABSORB_MAX_TETHER_DIST = 2.0;

    private static final class SandstormTornado {
        final double x, y, z;
        int remainingTicks;
        final int maxTicks;
        final UUID ownerUuid;
        final int level;
        final double em;
        final double reactionBonus;

        SandstormTornado(double x, double y, double z, int duration, UUID ownerUuid, int level, double em, double reactionBonus) {
            this.x = x; this.y = y; this.z = z;
            this.remainingTicks = duration; this.maxTicks = duration;
            this.ownerUuid = ownerUuid;
            this.level = Math.max(1, level); this.em = Math.max(0.0, em); this.reactionBonus = Math.max(0.0, reactionBonus);
        }
    }

    private static final class RimelineSporefield {
        final double x, y, z;
        int remainingTicks;
        final int maxTicks;
        int flareTimer;
        int galvanizedVisualTicks;
        final UUID ownerUuid;
        final int level;
        final double em;
        final double reactionBonus;

        RimelineSporefield(double x, double y, double z, int duration, UUID ownerUuid, int level, double em, double reactionBonus) {
            this.x = x; this.y = y; this.z = z;
            this.remainingTicks = duration; this.maxTicks = duration;
            this.flareTimer = RIMELINE_FLARE_INTERVAL;
            this.galvanizedVisualTicks = 0;
            this.ownerUuid = ownerUuid;
            this.level = Math.max(1, level); this.em = Math.max(0.0, em); this.reactionBonus = Math.max(0.0, reactionBonus);
        }
    }

    private static final class RimequodVisual {
        final int entityId;
        double x, y, z;
        float width;
        int remainingTicks;
        final int maxTicks;

        RimequodVisual(int entityId, double x, double y, double z, float width, int duration) {
            this.entityId = entityId;
            this.x = x; this.y = y; this.z = z;
            this.width = Math.max(0.65f, width);
            this.remainingTicks = duration;
            this.maxTicks = Math.max(1, duration);
        }
    }

    private static final class CorruptScorchZone {
        final double x, y, z;
        int remainingTicks;
        final int maxTicks;
        int tickAccum = 0;
        final UUID ownerUuid;
        final int level;
        final double em;
        final double reactionBonus;

        CorruptScorchZone(double x, double y, double z, int duration, UUID ownerUuid, int level, double em, double reactionBonus) {
            this.x = x; this.y = y; this.z = z;
            this.remainingTicks = duration; this.maxTicks = duration;
            this.ownerUuid = ownerUuid;
            this.level = Math.max(1, level); this.em = Math.max(0.0, em); this.reactionBonus = Math.max(0.0, reactionBonus);
        }
    }

    private static final class AbsorbChain {
        final int entityAId;
        final int entityBId;
        int remainingTicks;
        final int maxTicks;
        boolean collidedOnce = false;
        final UUID ownerUuid;
        final UUID causerUuid;
        final int level;
        final double em;
        final double reactionBonus;

        AbsorbChain(int a, int b, int duration, UUID ownerUuid, UUID causerUuid, int level, double em, double reactionBonus) {
            this.entityAId = a; this.entityBId = b;
            this.remainingTicks = duration; this.maxTicks = Math.max(1, duration);
            this.ownerUuid = ownerUuid;
            this.causerUuid = causerUuid;
            this.level = Math.max(1, level); this.em = Math.max(0.0, em); this.reactionBonus = Math.max(0.0, reactionBonus);
        }
    }

    private static final Map<String, List<SandstormTornado>> SANDSTORMS = new ConcurrentHashMap<>();
    private static final Map<String, List<RimelineSporefield>> SPOREFIELDS = new ConcurrentHashMap<>();
    private static final Map<String, List<RimequodVisual>> RIMEQUODS = new ConcurrentHashMap<>();
    private static final Map<String, List<CorruptScorchZone>> CORRUPT_SCORCHES = new ConcurrentHashMap<>();
    private static final Map<String, List<AbsorbChain>> ABSORB_CHAINS = new ConcurrentHashMap<>();

    private SandstormAndRimegrassManager() {}

    private static String dimKey(ServerLevel world) {
        return world.dimension().identifier().toString();
    }

    /** Sandstorm: Anemo near Geo Crystallize shards -> static golden Geo tornado dealing periodical Geo DMG. */
    public static int tryTriggerSandstorm(ServerLevel world, ServerPlayer attacker, Vec3 origin,
                                          double searchRadius, int level, double em, double reactionBonus) {
        if (world == null || origin == null) return 0;
        double r = Math.max(4.8, searchRadius);
        AABB box = AABB.ofSize(origin, r * 2.0, 5.5, r * 2.0);
        List<CrystallizeShardEntity> shards = world.getEntitiesOfClass(CrystallizeShardEntity.class, box, Entity::isAlive);
        if (shards.isEmpty()) return 0;

        String key = dimKey(world);
        List<SandstormTornado> list = SANDSTORMS.computeIfAbsent(key, k -> new ArrayList<>());
        int spawned = 0;
        double rSq = r * r;
        UUID ownerUuid = attacker != null ? attacker.getUUID() : null;

        for (CrystallizeShardEntity shard : shards) {
            double dx = shard.getX() - origin.x;
            double dz = shard.getZ() - origin.z;
            if (dx * dx + dz * dz > rSq) continue;

            double sx = shard.getX(), sy = shard.getY(), sz = shard.getZ();
            shard.discard();

            if (list.size() >= MAX_SANDSTORMS_PER_WORLD) list.remove(0);
            list.add(new SandstormTornado(sx, sy, sz, SANDSTORM_DURATION_TICKS, ownerUuid, level, em, reactionBonus));
            spawned++;

            world.sendParticles(new DustParticleOptions(0xE8B94A, 1.85f), sx, sy + 0.8, sz, 24, 0.9, 1.1, 0.9, 0.08);
            world.sendParticles(ParticleTypes.CLOUD, sx, sy + 0.6, sz, 10, 0.65, 0.85, 0.65, 0.06);
            GenshinSounds.playReaction(world, new Vec3(sx, sy, sz), ReactionType.SANDSTORM, Element.GEO);
            GenshinNetworking.broadcastPopup(world, sx, sy + 1.85, sz, "★ SANDSTORM!", ReactionType.SANDSTORM.argbColor(), true, true);
        }
        if (spawned > 0) syncWorldZones(world);
        return spawned;
    }

    /** Directly spawns a Geo Sandstorm Tornado at the given coordinates (used by Jinni in the Magic Bottle — Liloupar gadget!). */
    public static void spawnSandstormTornado(ServerLevel world, ServerPlayer owner, double sx, double sy, double sz,
                                             int level, double em, double reactionBonus) {
        if (world == null) return;
        String key = dimKey(world);
        List<SandstormTornado> list = SANDSTORMS.computeIfAbsent(key, k -> new ArrayList<>());
        if (list.size() >= MAX_SANDSTORMS_PER_WORLD) list.remove(0);
        list.add(new SandstormTornado(sx, sy, sz, SANDSTORM_DURATION_TICKS,
                owner != null ? owner.getUUID() : null, level, em, reactionBonus));
        world.sendParticles(new DustParticleOptions(0xE8B94A, 1.85f), sx, sy + 0.8, sz, 24, 0.9, 1.1, 0.9, 0.08);
        world.sendParticles(ParticleTypes.CLOUD, sx, sy + 0.6, sz, 10, 0.65, 0.85, 0.65, 0.06);
        syncWorldZones(world);
    }

    /**
     * Photo + Geo Crystals (Diffraction): nearby Crystallize shards explode, sparking 1U Photo in AoE
     * and dealing Photo DMG equal to the crystal's shield HP!
     */
    public static int tryTriggerDiffraction(ServerLevel world, ServerPlayer attacker, Vec3 origin,
                                            double searchRadius, int level, double em, double reactionBonus) {
        if (world == null || origin == null) return 0;
        double r = Math.max(4.8, searchRadius);
        AABB box = AABB.ofSize(origin, r * 2.0, 5.5, r * 2.0);
        List<CrystallizeShardEntity> shards = world.getEntitiesOfClass(CrystallizeShardEntity.class, box, Entity::isAlive);
        if (shards.isEmpty()) return 0;

        int triggered = 0;
        double rSq = r * r;
        for (CrystallizeShardEntity shard : shards) {
            double dx = shard.getX() - origin.x;
            double dz = shard.getZ() - origin.z;
            if (dx * dx + dz * dz > rSq) continue;

            double sx = shard.getX(), sy = shard.getY(), sz = shard.getZ();
            double crystalDmg = Math.max(1.0, shard.getShieldHp());
            shard.discard();
            triggered++;

            Vec3 center = new Vec3(sx, sy, sz);
            world.sendParticles(new DustParticleOptions(0xFFF4A8, 1.9f), sx, sy + 0.5, sz, 26, 1.6, 0.7, 1.6, 0.08);
            world.sendParticles(ParticleTypes.END_ROD, sx, sy + 0.6, sz, 16, 1.4, 0.6, 1.4, 0.08);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                    sx, sy + 0.25, sz, 0f, 0f, 4.8f, 0.42f, 0xFFF2A6, 0);
            GenshinSounds.playReaction(world, center, ReactionType.DIFFRACTION, Element.PHOTO);
            GenshinNetworking.broadcastPopup(world, sx, sy + 1.45, sz, "✦ DIFFRACTION!", ReactionType.DIFFRACTION.argbColor(), true, true);

            // Deal Photo DMG equal to crystal shield + spark 1U Photo in 4.8-block AoE!
            AABB aoe = AABB.ofSize(center, 9.6, 5.0, 9.6);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe,
                    e -> e.isAlive() && (attacker == null || ElementalCombatEngine.canAffectEntity(attacker, e)))) {
                if (mob.distanceToSqr(center) > 4.8 * 4.8) continue;
                ElementalCombatEngine.dealRawReactionDamage(world, attacker, mob, crystalDmg, Element.PHOTO, ReactionType.DIFFRACTION);
                ElementalCombatEngine.applyExternalElement(world, mob, attacker, Element.PHOTO, 1.0f, level, "diffraction_" + shard.getId());
            }
        }
        return triggered;
    }

    /** Photo + Bloom Core (Growth): every 1U Photo applied onto existing Blooms increases volume & base DMG by +50%! */
    public static int tryTriggerGrowthOnNearbyBlooms(ServerLevel world, Vec3 origin, double searchRadius, float photoGaugeUnits) {
        if (world == null || origin == null || photoGaugeUnits <= 0.05f) return 0;
        double r = Math.max(4.5, searchRadius);
        AABB box = AABB.ofSize(origin, r * 2.0, 5.0, r * 2.0);
        List<DendroCoreEntity> cores = world.getEntitiesOfClass(DendroCoreEntity.class, box, DendroCoreEntity::isAlive);
        int grown = 0;
        double rSq = r * r;
        for (DendroCoreEntity core : cores) {
            double dx = core.getX() - origin.x;
            double dz = core.getZ() - origin.z;
            if (dx * dx + dz * dz > rSq) continue;
            if (core.applyPhotoGrowth(world, photoGaugeUnits)) {
                grown++;
            }
        }
        return grown;
    }

    /**
     * Photo + Hydro (Dispersion): clears Hydro aura from primaryTarget, finds up to 6 other targets around it
     * sorted left-to-right relative to the causer, NEVER affecting the causer or primaryTarget,
     * and applies Pyro/Geo/Dendro/Anemo/Cryo/Electro (using exact subset rules for <6 targets),
     * dealing Swirl-equal DMG of each respective element!
     */
    public static void triggerDispersion(ServerLevel world, LivingEntity causer, LivingEntity primaryTarget,
                                         double swirlBaseDmg, int level, double em) {
        if (world == null || primaryTarget == null) return;
        ServerPlayer spAttacker = causer instanceof ServerPlayer sp ? sp : null;
        Vec3 center = primaryTarget.position();
        // Always spawn a transparent 3D rainbow halo around the primary target when Photo + Hydro (Dispersion) happens!
        float haloRadius = Math.max(1.05f, primaryTarget.getBbWidth() * 0.95f + 0.45f);
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.RAINBOW_HALO,
                center.x, center.y + primaryTarget.getBbHeight() * 0.55, center.z,
                0f, 0f, haloRadius, 1.15f, 0xFFFFFF, 0);
        AABB search = primaryTarget.getBoundingBox().inflate(9.5, 4.5, 9.5);
        List<LivingEntity> candidates = new ArrayList<>(world.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != primaryTarget && e != causer && e.isAlive()
                        && (spAttacker != null
                                ? ElementalCombatEngine.canAffectEntity(spAttacker, e)
                                : !ElementalCombatEngine.isProtectedTamedDog(e))));
        if (candidates.isEmpty()) return;

        // Sort candidates strictly left-to-right based on causer's facing direction (right = look x UP)
        Vec3 forward;
        if (causer != null) {
            Vec3 look = causer.getLookAngle();
            forward = new Vec3(look.x, 0.0, look.z);
        } else {
            forward = new Vec3(0.0, 0.0, 1.0);
        }
        if (forward.lengthSqr() < 1e-4) forward = new Vec3(0.0, 0.0, 1.0);
        forward = forward.normalize();
        // Minecraft right vector: forward x (0,1,0) -> (-forward.z, 0, forward.x)
        final Vec3 rightVec = new Vec3(-forward.z, 0.0, forward.x);

        // First prefer closest 6 targets if > 6 exist, then sort those 6 left-to-right!
        if (candidates.size() > 6) {
            candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(center)));
            candidates = new ArrayList<>(candidates.subList(0, 6));
        }
        candidates.sort(Comparator.comparingDouble(e -> e.position().subtract(center).dot(rightVec)));

        List<Element> assigned = ReactionCalculator.dispersionElementsForCount(candidates.size());
        Vec3 from = center.add(0, primaryTarget.getBbHeight() * 0.55, 0);
        for (int i = 0; i < Math.min(candidates.size(), assigned.size()); i++) {
            LivingEntity mob = candidates.get(i);
            Element el = assigned.get(i);
            Vec3 to = mob.position().add(0, mob.getBbHeight() * 0.55, 0);
            Vec3 diff = to.subtract(from);
            float yaw = (float) Math.atan2(diff.x, diff.z);
            float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
            // Prismatic colored beam from primaryTarget -> dispersed enemy!
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                    from.x, from.y, from.z, yaw, pitch, (float) Math.max(1.0, diff.length()), 0.44f, el.rgbColor(), 1);
            ElementalCombatEngine.dealRawReactionDamage(world, spAttacker, mob, swirlBaseDmg, el, ReactionType.DISPERSION);
            ElementalCombatEngine.applyExternalElement(world, mob, causer, el, 1.0f, level, "dispersion_" + primaryTarget.getId() + "_" + i);
            ElementalCombatEngine.spawnElementParticles(world, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(), el, 10);
        }
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                center.x, center.y + 0.35, center.z, 0f, 0f, 5.5f, 0.42f, 0xFFF4B0, 0);
    }

    /** Photo -> Abyss AoE Purify: strips Abyss aura from all enemies within 5 blocks and applies 1.5x Photo vulnerability! */
    public static void triggerPurifyAoe(ServerLevel world, LivingEntity primaryTarget, double em) {
        if (world == null || primaryTarget == null) return;
        int dur = ReactionCalculator.computePurifyDurationTicks(em);
        AABB aoe = primaryTarget.getBoundingBox().inflate(5.0, 3.0, 5.0);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, aoe, LivingEntity::isAlive)) {
            if (mob == primaryTarget) continue;
            AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
            if (ma != null && ma.hasAura(Element.ABYSS)) {
                ma.clearAura(Element.ABYSS);
                ma.applyPurifyPhoto(dur);
                world.sendParticles(new DustParticleOptions(0xFFF4A8, 1.6f), mob.getX(), mob.getY() + 0.8, mob.getZ(), 14, 0.45, 0.5, 0.45, 0.05);
                GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + mob.getBbHeight() + 0.9, mob.getZ(),
                        "✦ PURIFIED!", ReactionType.PURIFY.argbColor(), false, true);
                ElementalCombatEngine.syncEntityAura(world, mob, ma);
            }
        }
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                primaryTarget.getX(), primaryTarget.getY() + 0.25, primaryTarget.getZ(), 0f, 0f, 5.0f, 0.44f, 0xFFF2A6, 0);
    }

    /** Abyss + Pyro (Corrupt): spawns a static circular purple scorch area (3x Burning duration, Burning DMG, Pyro+Abyss inside!). */
    public static void spawnCorruptScorch(ServerLevel world, ServerPlayer attacker, Vec3 pos,
                                          int level, double em, double reactionBonus) {
        if (world == null || pos == null) return;
        String key = dimKey(world);
        List<CorruptScorchZone> list = CORRUPT_SCORCHES.computeIfAbsent(key, k -> new ArrayList<>());
        for (CorruptScorchZone z : list) {
            double dx = z.x - pos.x, dz = z.z - pos.z;
            if (dx * dx + dz * dz <= 3.0 * 3.0) {
                z.remainingTicks = ReactionCalculator.CORRUPT_SCORCH_DURATION_TICKS;
                syncWorldZones(world);
                return;
            }
        }
        if (list.size() >= MAX_SCORCHES_PER_WORLD) list.remove(0);
        list.add(new CorruptScorchZone(pos.x, pos.y, pos.z, ReactionCalculator.CORRUPT_SCORCH_DURATION_TICKS,
                attacker != null ? attacker.getUUID() : null, level, em, reactionBonus));
        world.sendParticles(new DustParticleOptions(0x9A42FF, 1.85f), pos.x, pos.y + 0.35, pos.z, 24, 1.8, 0.4, 1.8, 0.05);
        world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.3, pos.z, 14, 1.6, 0.35, 1.6, 0.04);
        syncWorldZones(world);
    }

    /** Pure eligibility helper for Absorb (Abyss + Electro) chaining & pulling. */
    public static boolean canEntitiesFormAbsorbChain(boolean srcHasAbyss, boolean srcHasElectro,
                                                     boolean candHasAbyss, boolean candHasElectro,
                                                     boolean srcIsCauser, boolean candIsCauser) {
        if (srcIsCauser || candIsCauser) return false;
        return srcHasAbyss && srcHasElectro && candHasAbyss && candHasElectro;
    }

    public static boolean hasBothAbyssAndElectro(AuraState aura) {
        return aura != null && !aura.isDisrupted()
                && aura.hasAura(Element.ABYSS)
                && aura.hasAura(Element.ELECTRO);
    }

    /** Convenience overload for player-triggered Absorb checks. */
    public static void tryPairAbsorbEntities(ServerLevel world, ServerPlayer attacker, LivingEntity source,
                                             int level, double em, double reactionBonus) {
        tryPairAbsorbEntities(world, (LivingEntity) attacker, source, level, em, reactionBonus);
    }

    /**
     * Abyss + Electro (Absorb):
     * - ONLY pulls & chains enemies that EACH carry BOTH Abyss AND Electro auras!
     * - NEVER pulls the entity/player who caused the reaction ({@code causer})!
     * Chains the eligible pair for 6 + 0.01*EM seconds, pulling them within 2 blocks & dealing Overload DMG once on collision.
     */
    public static void tryPairAbsorbEntities(ServerLevel world, LivingEntity causer, LivingEntity source,
                                             int level, double em, double reactionBonus) {
        if (world == null || source == null || !source.isAlive()) return;
        if (causer != null && source == causer) return;
        AuraState srcAura = GenshinAttachments.getAuraIfPresent(source);
        if (!hasBothAbyssAndElectro(srcAura)) return;

        ServerPlayer spAttacker = causer instanceof ServerPlayer sp ? sp : null;
        String key = dimKey(world);
        List<AbsorbChain> chains = ABSORB_CHAINS.computeIfAbsent(key, k -> new ArrayList<>());
        if (chains.size() >= 6) return; // Cap active Absorb chains per dimension to prevent crowd-scan lag spikes!
        // Skip if source is already chained
        for (AbsorbChain c : chains) {
            if (c.entityAId == source.getId() || c.entityBId == source.getId()) return;
        }

        AABB search = source.getBoundingBox().inflate(10.0, 4.5, 10.0);
        List<LivingEntity> candidates = world.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != source && e != causer && e.isAlive() && !ElementalCombatEngine.isProtectedTamedDog(e)
                        && !(e instanceof ServerPlayer && spAttacker != null && !spAttacker.canHarmPlayer((ServerPlayer) e)));
        LivingEntity bestPartner = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity cand : candidates) {
            AuraState ca = GenshinAttachments.getAuraIfPresent(cand);
            if (!canEntitiesFormAbsorbChain(
                    true, true,
                    ca != null && !ca.isDisrupted() && ca.hasAura(Element.ABYSS),
                    ca != null && !ca.isDisrupted() && ca.hasAura(Element.ELECTRO),
                    false,
                    causer != null && cand == causer)) {
                continue;
            }
            boolean alreadyChained = false;
            for (AbsorbChain c : chains) {
                if (c.entityAId == cand.getId() || c.entityBId == cand.getId()) { alreadyChained = true; break; }
            }
            if (alreadyChained) continue;
            double dSq = cand.distanceToSqr(source);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                bestPartner = cand;
            }
        }
        if (bestPartner == null) return;

        int dur = ReactionCalculator.computeAbsorbDurationTicks(em);
        chains.add(new AbsorbChain(source.getId(), bestPartner.getId(), dur,
                spAttacker != null ? spAttacker.getUUID() : null,
                causer != null ? causer.getUUID() : null,
                level, em, reactionBonus));
        GenshinSounds.playReaction(world, source.position(), ReactionType.ABSORB, Element.ELECTRO);
        GenshinNetworking.broadcastPopup(world, source.getX(), source.getY() + source.getBbHeight() + 1.0, source.getZ(),
                "⚡ ABSORB CHAIN!", ReactionType.ABSORB.argbColor(), true, true);
        GenshinNetworking.broadcastPopup(world, bestPartner.getX(), bestPartner.getY() + bestPartner.getBbHeight() + 1.0, bestPartner.getZ(),
                "⚡ ABSORB CHAIN!", ReactionType.ABSORB.argbColor(), true, true);
        syncWorldZones(world);
    }

    /** Abyss + Hydro (Replica): spawns a purple Hydro-elemental clone of the affected target (throttled & capped for zero lag)! */
    public static void spawnReplicaClone(ServerLevel world, ServerPlayer creator, LivingEntity original, double em) {
        if (world == null || original == null || !original.isAlive()) return;
        if (original instanceof ReplicaEntity) return; // Replicas don't clone themselves infinitely!
        long now = world.getGameTime();
        Long lastSpawn = REPLICA_SPAWN_COOLDOWNS.get(original.getUUID());
        if (lastSpawn != null && (now - lastSpawn) < REPLICA_PER_TARGET_COOLDOWN_TICKS) {
            return;
        }
        if (REPLICA_SPAWN_COOLDOWNS.size() > 256) {
            REPLICA_SPAWN_COOLDOWNS.entrySet().removeIf(e -> (now - e.getValue()) > 400L);
        }
        REPLICA_SPAWN_COOLDOWNS.put(original.getUUID(), now);

        // Cap active Replicas per local area (max 2) AND globally per dimension (max 4) to eliminate crowd/entity lag!
        List<ReplicaEntity> existingNear = world.getEntitiesOfClass(ReplicaEntity.class,
                original.getBoundingBox().inflate(18.0), Entity::isAlive);
        if (existingNear.size() >= MAX_REPLICAS_NEAR_TARGET) {
            existingNear.get(0).discard();
        } else {
            List<ReplicaEntity> existingWide = world.getEntitiesOfClass(ReplicaEntity.class,
                    original.getBoundingBox().inflate(72.0), Entity::isAlive);
            if (existingWide.size() >= MAX_REPLICAS_PER_WORLD) {
                existingWide.get(0).discard();
            }
        }

        ReplicaEntity replica = new ReplicaEntity(ModEntities.REPLICA, world);
        double ang = world.getRandom().nextDouble() * Math.PI * 2.0;
        boolean isDragon = original instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;
        double spawnDist = isDragon ? 7.0 : 1.8;
        double spawnYOffset = isDragon ? 1.5 : 0.1;
        replica.snapTo(original.getX() + Math.cos(ang) * spawnDist, original.getY() + spawnYOffset, original.getZ() + Math.sin(ang) * spawnDist,
                original.getYRot(), 0f);
        replica.configureFromTarget(original, creator, em);
        world.addFreshEntity(replica);

        world.sendParticles(new DustParticleOptions(0xA45AFF, 1.5f), replica.getX(), replica.getY() + 0.9, replica.getZ(), 10, 0.45, 0.6, 0.45, 0.04);
    }

    /** Spawns or refreshes a 10s Rimeline Sporefield (Cryo applied onto Dendro/Quicken). */
    public static void spawnRimelineSporefield(ServerLevel world, ServerPlayer attacker, Vec3 pos,
                                               int level, double em, double reactionBonus) {
        if (world == null || pos == null) return;
        String key = dimKey(world);
        List<RimelineSporefield> list = SPOREFIELDS.computeIfAbsent(key, k -> new ArrayList<>());
        for (RimelineSporefield f : list) {
            double dx = f.x - pos.x, dz = f.z - pos.z;
            if (dx * dx + dz * dz <= 3.5 * 3.5) {
                f.remainingTicks = RIMELINE_DURATION_TICKS;
                syncWorldZones(world);
                return;
            }
        }
        if (list.size() >= MAX_SPOREFIELDS_PER_WORLD) list.remove(0);
        list.add(new RimelineSporefield(pos.x, pos.y, pos.z, RIMELINE_DURATION_TICKS,
                attacker != null ? attacker.getUUID() : null, level, em, reactionBonus));
        world.sendParticles(new DustParticleOptions(0x78F2D8, 1.6f), pos.x, pos.y + 0.5, pos.z, 22, 1.6, 0.45, 1.6, 0.04);
        world.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 0.6, pos.z, 14, 1.5, 0.5, 1.5, 0.04);
        syncWorldZones(world);
    }

    public static void onElectroHitInSporefield(ServerLevel world, ServerPlayer attacker, LivingEntity target) {
        if (world == null || target == null || !target.isAlive()) return;
        List<RimelineSporefield> list = SPOREFIELDS.get(dimKey(world));
        if (list == null || list.isEmpty()) return;

        boolean inside = false;
        for (RimelineSporefield f : list) {
            double dx = target.getX() - f.x, dz = target.getZ() - f.z;
            if (dx * dx + dz * dz <= (RIMELINE_RADIUS + 0.8) * (RIMELINE_RADIUS + 0.8) && Math.abs(target.getY() - f.y) <= 4.5) {
                f.galvanizedVisualTicks = Math.max(f.galvanizedVisualTicks, 90);
                inside = true;
            }
        }
        if (!inside) return;

        AuraState aura = GenshinAttachments.getAura(target);
        int stacks = aura.addGalvanizedStack(attacker != null ? attacker.getUUID() : null, 80, 0.0);
        world.sendParticles(new DustParticleOptions(0xB870FF, 1.5f), target.getX(), target.getY() + 0.9, target.getZ(), 10, 0.45, 0.45, 0.45, 0.04);
        world.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.4, 0.5, 0.4, 0.06);
        GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 1.15, target.getZ(),
                "⚡ GALVANIZED ×" + stacks, 0xFFC888FF, false, true);
        syncWorldZones(world);
    }

    public static void registerRimequodThornveil(ServerLevel world, LivingEntity target, int durationTicks) {
        if (world == null || target == null) return;
        List<RimequodVisual> list = RIMEQUODS.computeIfAbsent(dimKey(world), k -> new ArrayList<>());
        for (RimequodVisual v : list) {
            if (v.entityId == target.getId()) {
                v.x = target.getX(); v.y = target.getY(); v.z = target.getZ();
                v.remainingTicks = Math.max(v.remainingTicks, durationTicks);
                syncWorldZones(world);
                return;
            }
        }
        list.add(new RimequodVisual(target.getId(), target.getX(), target.getY(), target.getZ(),
                target.getBbWidth(), durationTicks));
        syncWorldZones(world);
    }

    public static void tick(MinecraftServer server) {
        if (server == null) return;
        long time = server.overworld().getGameTime();
        for (ServerLevel world : server.getAllLevels()) {
            String key = dimKey(world);
            boolean hadAny = false;
            boolean changed = false;

            // 1. Tick Sandstorm Geo Tornadoes
            List<SandstormTornado> storms = SANDSTORMS.get(key);
            if (storms != null && !storms.isEmpty()) {
                hadAny = true;
                Iterator<SandstormTornado> it = storms.iterator();
                while (it.hasNext()) {
                    SandstormTornado st = it.next();
                    st.remainingTicks--;
                    if (st.remainingTicks % 4 == 0) {
                        world.sendParticles(new DustParticleOptions(0xE8B94A, 1.45f), st.x, st.y + 1.5, st.z, 6, 1.35, 1.75, 1.35, 0.04);
                        world.sendParticles(ParticleTypes.CLOUD, st.x, st.y + 2.2, st.z, 2, 1.1, 1.4, 1.1, 0.03);
                    }
                    if (st.remainingTicks % 10 == 0) {
                        ServerPlayer owner = st.ownerUuid == null ? null : server.getPlayerList().getPlayer(st.ownerUuid);
                        double geoDmg = ReactionCalculator.computeTransformativeDamage(
                                ReactionType.SANDSTORM, st.level, st.em, st.reactionBonus);
                        Vec3 center = new Vec3(st.x, st.y + 1.2, st.z);
                        AABB box = AABB.ofSize(center, SANDSTORM_RADIUS * 2.0, 6.5, SANDSTORM_RADIUS * 2.0);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box,
                                e -> e.isAlive() && ElementalCombatEngine.canAffectEntity(owner, e))) {
                            double dx = st.x - mob.getX(), dz = st.z - mob.getZ();
                            if (dx * dx + dz * dz > SANDSTORM_RADIUS * SANDSTORM_RADIUS) continue;
                            ElementalCombatEngine.dealRawReactionDamage(world, owner, mob, geoDmg, Element.GEO, ReactionType.SANDSTORM);
                            AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                            if (!ElementalCombatEngine.isFreezeImmune(mob) && (ma == null || !ma.isDisrupted())) {
                                double len = Math.hypot(dx, dz);
                                if (len > 0.45) {
                                    Vec3 cur = mob.getDeltaMovement();
                                    mob.setDeltaMovement(cur.x * 0.5 + (dx / len) * 0.22, cur.y, cur.z * 0.5 + (dz / len) * 0.22);
                                    mob.syncVelocity = true;
                                }
                            }
                        }
                    }
                    if (st.remainingTicks <= 0) { it.remove(); changed = true; }
                }
            }

            // 2. Tick Rimeline Sporefields
            List<RimelineSporefield> fields = SPOREFIELDS.get(key);
            if (fields != null && !fields.isEmpty()) {
                hadAny = true;
                Iterator<RimelineSporefield> it = fields.iterator();
                while (it.hasNext()) {
                    RimelineSporefield f = it.next();
                    f.remainingTicks--;
                    if (f.galvanizedVisualTicks > 0) f.galvanizedVisualTicks--;
                    f.flareTimer--;

                    if (f.remainingTicks % 6 == 0) {
                        int dustColor = f.galvanizedVisualTicks > 0 ? 0xB870FF : 0x72F0D0;
                        world.sendParticles(new DustParticleOptions(dustColor, 1.35f), f.x, f.y + 0.35, f.z, 5, 2.2, 0.3, 2.2, 0.02);
                        world.sendParticles(f.galvanizedVisualTicks > 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SNOWFLAKE,
                                f.x, f.y + 0.55, f.z, 3, 2.0, 0.4, 2.0, 0.03);
                    }

                    if (f.flareTimer <= 0) {
                        f.flareTimer = RIMELINE_FLARE_INTERVAL;
                        ServerPlayer owner = f.ownerUuid == null ? null : server.getPlayerList().getPlayer(f.ownerUuid);
                        double flareDmg = ReactionCalculator.computeTransformativeDamage(
                                ReactionType.RIMELINE, f.level, f.em, f.reactionBonus);
                        AABB box = AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), RIMELINE_RADIUS * 2.0, 5.0, RIMELINE_RADIUS * 2.0);
                        List<LivingEntity> victims = world.getEntitiesOfClass(LivingEntity.class, box,
                                e -> e.isAlive() && ElementalCombatEngine.canAffectEntity(owner, e));
                        int totalGalvanized = 0;
                        for (LivingEntity mob : victims) {
                            double dx = mob.getX() - f.x, dz = mob.getZ() - f.z;
                            if (dx * dx + dz * dz > RIMELINE_RADIUS * RIMELINE_RADIUS) continue;
                            ElementalCombatEngine.dealRawReactionDamage(world, owner, mob, flareDmg, Element.CRYO, ReactionType.RIMELINE);
                            AuraState ma = GenshinAttachments.getAura(mob);
                            int galv = ma.consumeGalvanizedStacks();
                            if (galv > 0) {
                                totalGalvanized += galv;
                                f.galvanizedVisualTicks = Math.max(f.galvanizedVisualTicks, 55);
                                double bonusElectroDmg = flareDmg * 0.72 * galv;
                                ElementalCombatEngine.dealRawReactionDamage(world, owner, mob, bonusElectroDmg, Element.ELECTRO, ReactionType.RIMELINE);
                                world.sendParticles(new DustParticleOptions(0xC278FF, 1.75f), mob.getX(), mob.getY() + 0.9, mob.getZ(), 14, 0.6, 0.6, 0.6, 0.06);
                                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + 1.0, mob.getZ(), 12, 0.5, 0.6, 0.5, 0.08);
                                GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + mob.getBbHeight() + 1.25, mob.getZ(),
                                        "⚡ GALVANIZED FLARE ×" + galv + "!", 0xFFD08CFF, true, true);
                            }
                        }
                        if (!victims.isEmpty()) {
                            GenshinSounds.playReaction(world, new Vec3(f.x, f.y, f.z),
                                    totalGalvanized > 0 ? ReactionType.ELECTRO_CHARGED : ReactionType.RIMELINE,
                                    totalGalvanized > 0 ? Element.ELECTRO : Element.CRYO);
                            changed = true;
                        }
                    }
                    if (f.remainingTicks <= 0) { it.remove(); changed = true; }
                }
            }

            // 3. Tick Rimequod Thornveil visuals
            List<RimequodVisual> rimequods = RIMEQUODS.get(key);
            if (rimequods != null && !rimequods.isEmpty()) {
                hadAny = true;
                Iterator<RimequodVisual> it = rimequods.iterator();
                while (it.hasNext()) {
                    RimequodVisual v = it.next();
                    v.remainingTicks--;
                    Entity ent = world.getEntity(v.entityId);
                    if (ent instanceof LivingEntity living && living.isAlive()
                            && GenshinAttachments.getAura(living).isRimequodActive()) {
                        v.x = living.getX(); v.y = living.getY(); v.z = living.getZ();
                        v.width = Math.max(0.65f, living.getBbWidth());
                    } else {
                        it.remove(); changed = true; continue;
                    }
                    if (v.remainingTicks <= 0) { it.remove(); changed = true; }
                }
            }

            // 4. Tick Corrupt Scorch Zones (Abyss + Pyro -> 3x Burning duration, Burning DMG, applies Pyro+Abyss inside!)
            List<CorruptScorchZone> scorches = CORRUPT_SCORCHES.get(key);
            if (scorches != null && !scorches.isEmpty()) {
                hadAny = true;
                Iterator<CorruptScorchZone> it = scorches.iterator();
                while (it.hasNext()) {
                    CorruptScorchZone z = it.next();
                    z.remainingTicks--;
                    z.tickAccum++;
                    if (z.remainingTicks % 6 == 0) {
                        world.sendParticles(new DustParticleOptions(0x9838FF, 1.55f), z.x, z.y + 0.25, z.z, 4, 2.2, 0.25, 2.2, 0.02);
                        world.sendParticles(ParticleTypes.WITCH, z.x, z.y + 0.35, z.z, 2, 2.0, 0.3, 2.0, 0.02);
                        world.sendParticles(ParticleTypes.FLAME, z.x, z.y + 0.2, z.z, 2, 1.9, 0.2, 1.9, 0.01);
                    }
                    if (z.tickAccum >= CORRUPT_SCORCH_TICK_INTERVAL) {
                        z.tickAccum = 0;
                        ServerPlayer owner = z.ownerUuid == null ? null : server.getPlayerList().getPlayer(z.ownerUuid);
                        double scorchDmg = ReactionCalculator.CORRUPT_SCORCH_BURNING_MULT
                                * ReactionCalculator.computeTransformativeDamage(
                                        ReactionType.BURNING, z.level, z.em, z.reactionBonus);
                        AABB box = AABB.ofSize(new Vec3(z.x, z.y + 0.8, z.z), CORRUPT_SCORCH_RADIUS * 2.0, 4.0, CORRUPT_SCORCH_RADIUS * 2.0);
                        int hitCount = 0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box,
                                e -> e.isAlive() && (owner == null ? true : ElementalCombatEngine.canAffectEntity(owner, e)))) {
                            if (hitCount >= 12) break;
                            double dx = mob.getX() - z.x, dz = mob.getZ() - z.z;
                            if (dx * dx + dz * dz > CORRUPT_SCORCH_RADIUS * CORRUPT_SCORCH_RADIUS) continue;
                            hitCount++;
                            // Continuously apply Pyro + Abyss auras while standing inside Corrupt Scorch!
                            AuraState ma = GenshinAttachments.getAura(mob);
                            ma.setAura(Element.PYRO, Math.max(ma.getGauge(Element.PYRO), 0.8f), 0.12f);
                            ma.setAura(Element.ABYSS, Math.max(ma.getGauge(Element.ABYSS), 0.8f), 0.12f);
                            double dmg = (mob instanceof ServerPlayer) ? Math.min(4.4, Math.max(0.6, scorchDmg * 0.45)) : scorchDmg;
                            ElementalCombatEngine.dealRawReactionDamage(world, owner, mob, dmg, Element.PYRO, ReactionType.CORRUPT);
                        }
                    }
                    if (z.remainingTicks <= 0) { it.remove(); changed = true; }
                }
            }

            // 5. Tick Absorb Chains (Abyss + Electro -> pulls 2 enemies together, max 2-block leash, Overload DMG once on collision!)
            List<AbsorbChain> chains = ABSORB_CHAINS.get(key);
            if (chains != null && !chains.isEmpty()) {
                hadAny = true;
                Iterator<AbsorbChain> it = chains.iterator();
                while (it.hasNext()) {
                    AbsorbChain c = it.next();
                    c.remainingTicks--;
                    Entity ea = world.getEntity(c.entityAId);
                    Entity eb = world.getEntity(c.entityBId);
                    if (!(ea instanceof LivingEntity a) || !(eb instanceof LivingEntity b) || !a.isAlive() || !b.isAlive()) {
                        it.remove(); changed = true; continue;
                    }
                    AuraState aa = GenshinAttachments.getAuraIfPresent(a);
                    AuraState ba = GenshinAttachments.getAuraIfPresent(b);
                    if (!hasBothAbyssAndElectro(aa) || !hasBothAbyssAndElectro(ba)
                            || (c.causerUuid != null && (c.causerUuid.equals(a.getUUID()) || c.causerUuid.equals(b.getUUID())))) {
                        it.remove(); changed = true; continue;
                    }
                    Vec3 diff = b.position().subtract(a.position());
                    double dist = diff.length();
                    if (dist > 0.05) {
                        Vec3 dir = diff.scale(1.0 / dist);
                        // Pull them continuously toward each other & prevent moving further than 2 blocks apart!
                        if (dist > ABSORB_MAX_TETHER_DIST) {
                            double pullStrength = Math.min(0.45, (dist - ABSORB_MAX_TETHER_DIST) * 0.18 + 0.16);
                            if (!ElementalCombatEngine.isFreezeImmune(a)) {
                                Vec3 va = a.getDeltaMovement();
                                a.setDeltaMovement(va.x * 0.35 + dir.x * pullStrength, va.y, va.z * 0.35 + dir.z * pullStrength);
                                a.syncVelocity = true;
                            }
                            if (!ElementalCombatEngine.isFreezeImmune(b)) {
                                Vec3 vb = b.getDeltaMovement();
                                b.setDeltaMovement(vb.x * 0.35 - dir.x * pullStrength, vb.y, vb.z * 0.35 - dir.z * pullStrength);
                                b.syncVelocity = true;
                            }
                        } else if (!c.collidedOnce && dist > 1.3) {
                            // Gentle draw inward until first collision
                            if (!ElementalCombatEngine.isFreezeImmune(a)) {
                                a.setDeltaMovement(a.getDeltaMovement().add(dir.x * 0.12, 0, dir.z * 0.12));
                                a.syncVelocity = true;
                            }
                            if (!ElementalCombatEngine.isFreezeImmune(b)) {
                                b.setDeltaMovement(b.getDeltaMovement().add(-dir.x * 0.12, 0, -dir.z * 0.12));
                                b.syncVelocity = true;
                            }
                        }
                    }

                    // On collision (<= 1.65 blocks): BOTH take Overload-scaled DMG once!
                    if (!c.collidedOnce && dist <= 1.65) {
                        c.collidedOnce = true;
                        ServerPlayer owner = c.ownerUuid == null ? null : server.getPlayerList().getPlayer(c.ownerUuid);
                        double overloadDmg = ReactionCalculator.computeTransformativeDamage(
                                ReactionType.OVERLOADED, c.level, c.em, c.reactionBonus);
                        ElementalCombatEngine.dealRawReactionDamage(world, owner, a, overloadDmg, Element.ELECTRO, ReactionType.ABSORB);
                        ElementalCombatEngine.dealRawReactionDamage(world, owner, b, overloadDmg, Element.ABYSS, ReactionType.ABSORB);
                        Vec3 mid = a.position().add(b.position()).scale(0.5);
                        world.sendParticles(ParticleTypes.EXPLOSION, mid.x, mid.y + 0.8, mid.z, 2, 0.3, 0.3, 0.3, 0.02);
                        world.sendParticles(new DustParticleOptions(0xB466FF, 1.85f), mid.x, mid.y + 0.8, mid.z, 22, 0.7, 0.6, 0.7, 0.08);
                        GenshinSounds.playReaction(world, mid, ReactionType.OVERLOADED, Element.ELECTRO);
                        GenshinNetworking.broadcastPopup(world, mid.x, mid.y + 1.6, mid.z,
                                "⚡ ABSORB COLLISION!", ReactionType.ABSORB.argbColor(), true, true);
                    }

                    if (c.remainingTicks % 4 == 0) {
                        Vec3 mid = a.position().add(b.position()).scale(0.5);
                        world.sendParticles(ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y + 0.8, mid.z, 3, 0.35, 0.25, 0.35, 0.04);
                    }
                    if (c.remainingTicks <= 0) { it.remove(); changed = true; }
                }
            }

            boolean hadConstructsBefore = ElementalConstructAndProjectileManager.hasAnyActive(world);
            ElementalConstructAndProjectileManager.tickWorld(world);
            boolean hasConstructsNow = ElementalConstructAndProjectileManager.hasAnyActive(world);
            if (changed || hadConstructsBefore != hasConstructsNow || (hasConstructsNow && time % 2 == 0) || (hadAny && time % 4 == 0) || time % 10 == 0) {
                syncWorldZones(world);
            }
        }
    }

    public static void syncWorldZones(ServerLevel world) {
        if (world == null) return;
        String key = dimKey(world);
        List<GenshinNetworking.WorldZoneSnapshot> snaps = new ArrayList<>();

        List<SandstormTornado> storms = SANDSTORMS.get(key);
        if (storms != null) {
            for (SandstormTornado st : storms) {
                snaps.add(new GenshinNetworking.WorldZoneSnapshot(
                        ZONE_SANDSTORM, st.x, st.y, st.z, (float) SANDSTORM_RADIUS,
                        st.remainingTicks, st.maxTicks, 0));
            }
        }
        List<RimelineSporefield> fields = SPOREFIELDS.get(key);
        if (fields != null) {
            for (RimelineSporefield f : fields) {
                snaps.add(new GenshinNetworking.WorldZoneSnapshot(
                        ZONE_RIMELINE_SPOREFIELD, f.x, f.y, f.z, (float) RIMELINE_RADIUS,
                        f.remainingTicks, f.maxTicks, f.galvanizedVisualTicks > 0 ? 1 : 0));
            }
        }
        List<RimequodVisual> rimequods = RIMEQUODS.get(key);
        if (rimequods != null) {
            for (RimequodVisual v : rimequods) {
                snaps.add(new GenshinNetworking.WorldZoneSnapshot(
                        ZONE_RIMEQUOD_THORNVEIL, v.x, v.y, v.z, v.width,
                        v.remainingTicks, v.maxTicks, v.entityId));
            }
        }
        List<CorruptScorchZone> scorches = CORRUPT_SCORCHES.get(key);
        if (scorches != null) {
            for (CorruptScorchZone z : scorches) {
                snaps.add(new GenshinNetworking.WorldZoneSnapshot(
                        ZONE_CORRUPT_SCORCH, z.x, z.y, z.z, (float) CORRUPT_SCORCH_RADIUS,
                        z.remainingTicks, z.maxTicks, 0));
            }
        }
        List<AbsorbChain> chains = ABSORB_CHAINS.get(key);
        if (chains != null) {
            for (AbsorbChain c : chains) {
                Entity ea = world.getEntity(c.entityAId);
                Entity eb = world.getEntity(c.entityBId);
                if (ea != null && eb != null) {
                    // Store entityA position in (x,y,z), entityB id in flags, entityA id in maxTicks (or pack cleanly!)
                    snaps.add(new GenshinNetworking.WorldZoneSnapshot(
                            ZONE_ABSORB_CHAIN, ea.getX(), ea.getY() + ea.getBbHeight() * 0.55, ea.getZ(),
                            (float) c.entityAId, c.remainingTicks, c.maxTicks, c.entityBId));
                }
            }
        }

        ElementalConstructAndProjectileManager.appendZoneSnapshots(world, snaps);
        LocalLegendManager.appendZoneSnapshots(world, snaps);
        AbyssalDomainManager.appendZoneSnapshots(world, snaps);
        StygianDomainManager.appendZoneSnapshots(world, snaps);

        GenshinNetworking.SyncWorldZonesPayload payload = new GenshinNetworking.SyncWorldZonesPayload(snaps);
        for (ServerPlayer player : world.players()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public static void clearAll(MinecraftServer server) {
        SANDSTORMS.clear();
        SPOREFIELDS.clear();
        RIMEQUODS.clear();
        CORRUPT_SCORCHES.clear();
        ABSORB_CHAINS.clear();
    }
}
