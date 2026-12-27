package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.entity.PhantomArenaTetherAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps Artifact Tree challenge Phantoms fighting inside the tree arena instead of flying away
 * to BlockPos.ZERO or soaring 20–40 blocks above the canopy!
 */
@Mixin(Phantom.class)
public abstract class PhantomMixin implements PhantomArenaTetherAccess {
    @Shadow
    private BlockPos anchorPoint;

    @Shadow
    private Vec3 moveTargetPoint;

    @Unique
    private BlockPos genshincraft$tetherCenter = null;

    @Unique
    private double genshincraft$tetherMaxRadius = 14.0;

    @Unique
    private int genshincraft$tetherMaxAboveCore = 8;

    @Override
    public void genshincraft$setTreeArenaTether(BlockPos treeCorePos, double maxHorizRadius, int maxHeightAboveCore) {
        this.genshincraft$tetherCenter = treeCorePos == null ? null : treeCorePos.immutable();
        this.genshincraft$tetherMaxRadius = Math.max(6.0, maxHorizRadius);
        this.genshincraft$tetherMaxAboveCore = Math.max(4, maxHeightAboveCore);
        if (this.genshincraft$tetherCenter != null) {
            BlockPos lowAnchor = this.genshincraft$tetherCenter.above(4);
            this.anchorPoint = lowAnchor;
            this.moveTargetPoint = Vec3.atCenterOf(lowAnchor);
        }
    }

    @Override
    public void genshincraft$clearTreeArenaTether() {
        this.genshincraft$tetherCenter = null;
    }

    @Override
    public boolean genshincraft$hasTreeArenaTether() {
        return this.genshincraft$tetherCenter != null;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void genshincraft$enforceTreeArenaTether(CallbackInfo ci) {
        if (this.genshincraft$tetherCenter == null) return;
        Phantom self = (Phantom) (Object) this;
        if (self.level().isClientSide() || !self.isAlive()) return;
        var aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen()) return;

        LivingEntity target = self.getTarget();
        boolean trackTarget = target != null && target.isAlive()
                && target.distanceToSqr(this.genshincraft$tetherCenter.getX() + 0.5,
                        this.genshincraft$tetherCenter.getY() + 0.5,
                        this.genshincraft$tetherCenter.getZ() + 0.5) <= 48.0 * 48.0;

        double cx = trackTarget ? target.getX() : (this.genshincraft$tetherCenter.getX() + 0.5);
        double cz = trackTarget ? target.getZ() : (this.genshincraft$tetherCenter.getZ() + 0.5);
        double baseY = trackTarget ? target.getY() : this.genshincraft$tetherCenter.getY();
        double swoopMinY = baseY + 0.35;
        double maxY = baseY + this.genshincraft$tetherMaxAboveCore;

        // 1. Pin anchorPoint tightly above the target/clearing at low combat altitude (NEVER y+20..39 or 0,0,0!)
        Vec3 desiredAnchor = new Vec3(cx, baseY + 4.2, cz);
        Vec3 clampedAnchor = PhantomArenaTetherAccess.clampPointToArena(
                desiredAnchor, cx, cz, this.genshincraft$tetherMaxRadius * 0.65, baseY + 3.0, maxY - 1.0);
        this.anchorPoint = BlockPos.containing(clampedAnchor);

        // 2. Clamp the Phantom's current moveTargetPoint inside the arena volume while allowing low swoop bites!
        if (this.moveTargetPoint != null) {
            this.moveTargetPoint = PhantomArenaTetherAccess.clampPointToArena(
                    this.moveTargetPoint, cx, cz, this.genshincraft$tetherMaxRadius, swoopMinY, maxY);
        } else {
            this.moveTargetPoint = clampedAnchor;
        }

        // 3. If knockback or a swoop carried the Phantom outside the arena or too high, pull it right back into the fight!
        double dx = self.getX() - cx;
        double dz = self.getZ() - cz;
        double horizDist = Math.hypot(dx, dz);
        boolean tooFar = horizDist > (this.genshincraft$tetherMaxRadius + 2.0);
        boolean tooHigh = self.getY() > (maxY + 1.5);
        if (tooFar || tooHigh) {
            Vec3 pullGoal = new Vec3(cx, baseY + 2.8, cz);
            this.moveTargetPoint = pullGoal;
            Vec3 toGoal = pullGoal.subtract(self.position());
            double len = toGoal.length();
            if (len > 0.1) {
                double speed = horizDist > (this.genshincraft$tetherMaxRadius + 10.0) ? 0.65 : 0.40;
                Vec3 steer = toGoal.scale(speed / len);
                self.setDeltaMovement(self.getDeltaMovement().scale(0.45).add(steer.scale(0.55)));
                self.syncVelocity = true;
            }
        }
    }
}
