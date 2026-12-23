package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Tracks live Hyperbloom Sprawling Shot homing projectiles spawned when Electro hits near a Dendro Core!
 * Authentic Genshin Impact flight arc:
 * 1. Launches slightly UPWARD (+Y arc) out of the popped bloom core (first ~5 ticks)
 * 2. Smoothly curves & accelerates directly toward the closest living enemy target (re-acquiring if target dies)
 * 3. Leaves a glowing neon-green Blender 5.2 homing tracer + emerald-lime particle ribbon
 * 4. Deals EM-scaled Hyperbloom Dendro damage + green burst flash on impact!
 */
public final class HyperbloomMissileManager {
    private static final DustParticleOptions TRACE_GREEN = new DustParticleOptions(0x52FF48, 1.55f);
    private static final DustParticleOptions TRACE_LIME = new DustParticleOptions(0xD4FF66, 1.20f);

    private static final class ActiveMissile {
        final ResourceKey<Level> dimension;
        final UUID ownerUuid;
        final double damage;
        final boolean crit;
        int targetEntityId;
        Vec3 pos;
        Vec3 vel;
        int ageTicks = 0;
        final int maxTicks = 42;

        ActiveMissile(ResourceKey<Level> dimension, UUID ownerUuid, double damage, boolean crit,
                      int targetEntityId, Vec3 pos, Vec3 initialVel) {
            this.dimension = dimension;
            this.ownerUuid = ownerUuid;
            this.damage = damage;
            this.crit = crit;
            this.targetEntityId = targetEntityId;
            this.pos = pos;
            this.vel = initialVel;
        }
    }

    private static final List<ActiveMissile> ACTIVE = new ArrayList<>();

    private HyperbloomMissileManager() {}

    /** Pure helper computing the upward-then-homing steering velocity step (also unit-tested!). */
    public static Vec3 computeNextVelocity(Vec3 currentPos, Vec3 currentVel, Vec3 targetPos, int ageTicks) {
        if (ageTicks < 5) {
            // Phase 1: Lift slightly UPWARD first out of the bloom core while curving toward target
            Vec3 horizToTarget = targetPos != null
                    ? new Vec3(targetPos.x - currentPos.x, 0.0, targetPos.z - currentPos.z)
                    : new Vec3(currentVel.x, 0.0, currentVel.z);
            Vec3 hDir = horizToTarget.lengthSqr() > 1e-4 ? horizToTarget.normalize() : new Vec3(0.0, 0.0, 1.0);
            double liftY = 0.44 - ageTicks * 0.05; // arcs cleanly up ~1.8-2.0 blocks
            Vec3 desired = new Vec3(hDir.x * 0.36, liftY, hDir.z * 0.36);
            return currentVel.scale(0.35).add(desired.scale(0.65));
        }
        // Phase 2: Lock tightly onto the target & rocket straight in!
        if (targetPos == null) {
            return currentVel.scale(0.95).add(0.0, -0.06, 0.0);
        }
        Vec3 toTarget = targetPos.subtract(currentPos);
        double dist = toTarget.length();
        if (dist < 1e-4) return currentVel;
        double speed = Math.min(1.42, 0.82 + (ageTicks - 5) * 0.06);
        Vec3 desired = toTarget.scale(speed / dist);
        double turnBlend = Math.min(0.88, 0.42 + (ageTicks - 5) * 0.07);
        Vec3 blended = currentVel.scale(1.0 - turnBlend).add(desired.scale(turnBlend));
        double bLen = blended.length();
        return bLen > 1e-4 ? blended.scale(speed / bLen) : desired;
    }

    public static void spawnHomingMissile(ServerLevel sw, ServerPlayer owner, Vec3 origin,
                                          double damage, boolean crit) {
        LivingEntity initialTarget = findClosestEnemy(sw, owner, origin, 18.0);
        // Subtle random lateral spread so simultaneous Hyperblooms fan into separate graceful green arcs!
        double spreadAng = sw.getRandom().nextDouble() * Math.PI * 2.0;
        Vec3 initVel = new Vec3(Math.cos(spreadAng) * 0.24, 0.48, Math.sin(spreadAng) * 0.24);
        int tid = initialTarget != null ? initialTarget.getId() : -1;
        ACTIVE.add(new ActiveMissile(sw.dimension(), owner != null ? owner.getUUID() : null,
                damage, crit, tid, origin, initVel));

        // Initial launch pop flash
        sw.sendParticles(TRACE_GREEN, origin.x, origin.y, origin.z, 8, 0.22, 0.18, 0.22, 0.04);
        sw.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 5, 0.2, 0.2, 0.2, 0.05);
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        Iterator<ActiveMissile> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ActiveMissile m = it.next();
            ServerLevel sw = server.getLevel(m.dimension);
            if (sw == null) {
                it.remove();
                continue;
            }
            ServerPlayer owner = m.ownerUuid != null ? server.getPlayerList().getPlayer(m.ownerUuid) : null;
            LivingEntity target = resolveAliveTarget(sw, owner, m);
            Vec3 targetPos = target != null
                    ? target.position().add(0.0, target.getBbHeight() * 0.55, 0.0)
                    : null;

            Vec3 prev = m.pos;
            m.vel = computeNextVelocity(m.pos, m.vel, targetPos, m.ageTicks);
            m.pos = prev.add(m.vel);
            m.ageTicks++;

            // Dense vivid green homing trace ribbon particles along flight step
            for (int s = 0; s < 4; s++) {
                double f = s / 4.0;
                Vec3 p = prev.lerp(m.pos, f);
                sw.sendParticles(TRACE_GREEN, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.0);
                if (s % 2 == 0) {
                    sw.sendParticles(TRACE_LIME, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
                }
            }
            if (m.ageTicks % 2 == 0) {
                sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, m.pos.x, m.pos.y, m.pos.z, 1, 0.08, 0.08, 0.08, 0.01);
            }

            // Broadcast oriented Blender 5.2 green homing trace VFX segment every tick!
            Vec3 stepVec = m.pos.subtract(prev);
            double stepLen = Math.max(0.35, stepVec.length());
            float yaw = (float) Math.atan2(stepVec.x, stepVec.z);
            float pitch = (float) Math.atan2(-stepVec.y, Math.hypot(stepVec.x, stepVec.z));
            GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.HYPERBLOOM_TRACE,
                    prev.x, prev.y, prev.z, yaw, pitch, (float) Math.max(1.35, stepLen * 1.9), 0.24f, 0x62FF48, 0);

            boolean hitTarget = target != null && targetPos != null
                    && (m.pos.distanceToSqr(targetPos) <= 1.35 * 1.35
                    || prev.distanceToSqr(targetPos) <= 1.35 * 1.35);

            if (hitTarget) {
                detonateOnTarget(sw, owner, target, m);
                it.remove();
            } else if (m.ageTicks >= m.maxTicks || (m.ageTicks > 8 && target == null)) {
                // Dissipate cleanly with green leaf burst
                sw.sendParticles(TRACE_GREEN, m.pos.x, m.pos.y, m.pos.z, 10, 0.3, 0.3, 0.3, 0.05);
                it.remove();
            }
        }
    }

    private static void detonateOnTarget(ServerLevel sw, ServerPlayer owner, LivingEntity target, ActiveMissile m) {
        double tx = target.getX();
        double ty = target.getY() + target.getBbHeight() * 0.55;
        double tz = target.getZ();
        ElementalCombatEngine.dealRawReactionDamage(sw, owner, target, m.damage, Element.DENDRO, ReactionType.HYPERBLOOM);
        sw.sendParticles(TRACE_GREEN, tx, ty, tz, 14, 0.45, 0.45, 0.45, 0.08);
        sw.sendParticles(TRACE_LIME, tx, ty, tz, 10, 0.35, 0.35, 0.35, 0.06);
        sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, tx, ty, tz, 8, 0.4, 0.4, 0.4, 0.05);
        GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                tx, ty, tz, 0f, 0f, m.crit ? 2.8f : 2.1f, 0.36f, m.crit ? 0xD8FF52 : 0x58FF48, m.crit ? 1 : 0);
        BloomFlashManager.triggerBloomFlash(sw, tx, ty, tz, 0x52FF48, 2.4f);
        GenshinSounds.play(sw, tx, ty, tz, GenshinSounds.REACTION_HYPERBLOOM, SoundSource.PLAYERS, 0.85f, 1.18f);
        if (m.crit) {
            GenshinNetworking.broadcastPopup(sw, tx, target.getY() + target.getBbHeight() + 0.6, tz,
                    "★ HYPERBLOOM CRIT! ★", 0xFFCCFF66, true, true);
        }
    }

    private static LivingEntity resolveAliveTarget(ServerLevel sw, ServerPlayer owner, ActiveMissile m) {
        if (m.targetEntityId >= 0) {
            var ent = sw.getEntity(m.targetEntityId);
            if (ent instanceof LivingEntity le && le.isAlive() && ElementalCombatEngine.canAffectEntity(owner, le)) {
                return le;
            }
        }
        LivingEntity next = findClosestEnemy(sw, owner, m.pos, 18.0);
        m.targetEntityId = next != null ? next.getId() : -1;
        return next;
    }

    private static LivingEntity findClosestEnemy(ServerLevel sw, ServerPlayer owner, Vec3 origin, double radius) {
        AABB search = AABB.ofSize(origin, radius * 2.0, radius * 1.4, radius * 2.0);
        List<LivingEntity> candidates = sw.getEntitiesOfClass(LivingEntity.class, search,
                e -> e.isAlive() && !(e instanceof ServerPlayer) && ElementalCombatEngine.canAffectEntity(owner, e));
        LivingEntity bestHostile = null;
        double bestHostileD = Double.MAX_VALUE;
        LivingEntity bestAny = null;
        double bestAnyD = Double.MAX_VALUE;
        for (LivingEntity c : candidates) {
            double d = c.position().distanceToSqr(origin);
            if (c instanceof Monster && d < bestHostileD) {
                bestHostileD = d;
                bestHostile = c;
            }
            if (d < bestAnyD) {
                bestAnyD = d;
                bestAny = c;
            }
        }
        return bestHostile != null ? bestHostile : bestAny;
    }

    public static void clearAll() {
        ACTIVE.clear();
    }
}
