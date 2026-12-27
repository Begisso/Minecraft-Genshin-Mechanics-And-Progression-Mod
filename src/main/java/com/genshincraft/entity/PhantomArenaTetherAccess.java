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
}
