package com.genshincraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Tethers Artifact Tree challenge {@link net.minecraft.world.entity.monster.Phantom}s tightly to
 * the tree clearing so vanilla Phantom circling AI never flies away to (0,0,0) or climbs 30+ blocks skyward!
 */
public interface PhantomArenaTetherAccess {
    void genshincraft$setTreeArenaTether(BlockPos treeCorePos, double maxHorizRadius, int maxHeightAboveCore);

    void genshincraft$clearTreeArenaTether();

    boolean genshincraft$hasTreeArenaTether();

    /**
     * Pure helper: clamps a Phantom's anchor/flight target within {@code maxRadius} horizontally
     * and {@code [minY, maxY]} vertically around the Artifact Tree arena center.
     */
    static Vec3 clampPointToArena(Vec3 point, double centerX, double centerZ,
                                  double maxRadius, double minY, double maxY) {
        double dx = point.x - centerX;
        double dz = point.z - centerZ;
        double horiz = Math.hypot(dx, dz);
        double cx = point.x;
        double cz = point.z;
        if (horiz > maxRadius && horiz > 1e-4) {
            double scale = maxRadius / horiz;
            cx = centerX + dx * scale;
            cz = centerZ + dz * scale;
        }
        double cy = Math.max(minY, Math.min(maxY, point.y));
        return new Vec3(cx, cy, cz);
    }

    /** Combat descent cycle length (5.0 seconds = 100 ticks) for domain / Artifact Tree / Local Legend Phantoms. */
    int DOMAIN_DESCENT_CYCLE_TICKS = 100;
    /** Brief low-orbit window before actively diving onto the target (1.75 seconds = 35 ticks). */
    int DOMAIN_ORBIT_WINDOW_TICKS = 35;

    /** Pure helper: returns true during the active swoop-descent phase of the domain Phantom combat rhythm. */
    static boolean isInActiveDescentPhase(int cycleTick) {
        int phase = Math.floorMod(cycleTick, DOMAIN_DESCENT_CYCLE_TICKS);
        return phase >= DOMAIN_ORBIT_WINDOW_TICKS;
    }

    /**
     * Pure helper: computes the target flight point for a domain / Local Legend / Artifact Tree Phantom,
     * diving right down to melee/skill altitude during the descent phase and staying low (never 20-40 blocks high!)
     * during its brief orbit phase.
     */
    static Vec3 computeDomainCombatPoint(Vec3 targetPos, double arenaCenterX, double arenaCenterZ,
                                         double maxArenaRadius, double minY, double maxOrbitY, int cycleTick) {
        Vec3 raw = isInActiveDescentPhase(cycleTick)
                ? new Vec3(targetPos.x, targetPos.y + 0.85, targetPos.z)
                : new Vec3(targetPos.x, targetPos.y + 3.0, targetPos.z);
        return clampPointToArena(raw, arenaCenterX, arenaCenterZ, maxArenaRadius, minY, maxOrbitY);
    }
}
