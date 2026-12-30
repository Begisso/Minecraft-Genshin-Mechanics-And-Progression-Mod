package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.entity.PhantomArenaTetherAccess;
import com.genshincraft.world.AbyssalDomainManager;
import com.genshincraft.world.LocalLegendManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
 * Keeps Artifact Tree, Pocket Domain (Abyssal & Stygian), and Local Legend Phantoms fighting at
 * low combat altitude and actively diving onto players instead of flying away to BlockPos.ZERO,
 * losing aggro past vanilla's 16-block scan, or soaring 20–40 blocks skyward when damaged!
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
    private int genshincraft$tetherMaxAboveCore = 6;

    @Unique
    private int genshincraft$descentCycleTicks = 0;

    @Unique
    private int genshincraft$biteCooldownTicks = 0;

    @Override
    public void genshincraft$setTreeArenaTether(BlockPos treeCorePos, double maxHorizRadius, int maxHeightAboveCore) {
        this.genshincraft$tetherCenter = treeCorePos == null ? null : treeCorePos.immutable();
        this.genshincraft$tetherMaxRadius = Math.max(6.0, maxHorizRadius);
        this.genshincraft$tetherMaxAboveCore = Math.max(4, Math.min(6, maxHeightAboveCore));
        if (this.genshincraft$tetherCenter != null) {
            BlockPos lowAnchor = this.genshincraft$tetherCenter.above(3);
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
        Phantom self = (Phantom) (Object) this;
        if (self.level().isClientSide() || !self.isAlive()) return;
        if (!(self.level() instanceof ServerLevel sw)) return;

        boolean inPocketDomain = AbyssalDomainManager.isPocketArenaDimension(sw);
        boolean isLegend = LocalLegendManager.isLocalLegend(self);
        boolean hasExplicitTether = this.genshincraft$tetherCenter != null;
        if (!inPocketDomain && !isLegend && !hasExplicitTether) return;

        var aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen()) return;

        if (this.genshincraft$biteCooldownTicks > 0) {
            this.genshincraft$biteCooldownTicks--;
        }

        // 0. Re-acquire nearest survival player across the entire arena (fixes vanilla's tiny 16-block scan & post-swoop setTarget(null)!)
        LivingEntity target = self.getTarget();
        if (target == null || !target.isAlive()
                || (target instanceof ServerPlayer tp && (tp.isCreative() || tp.isSpectator()))) {
            if (self.tickCount % 8 == 0) {
                double maxScan = (inPocketDomain || isLegend) ? 68.0 : 48.0;
                double bestSq = maxScan * maxScan;
                ServerPlayer nearest = null;
                for (ServerPlayer sp : sw.players()) {
                    if (sp.isSpectator() || sp.isCreative() || !sp.isAlive()) continue;
                    double dSq = sp.distanceToSqr(self);
                    if (dSq < bestSq) {
                        bestSq = dSq;
                        nearest = sp;
                    }
                }
                if (nearest != null) {
                    self.setTarget(nearest);
                    target = nearest;
                }
            }
        }

        // Determine arena bounds and reference center
        double arenaCenterX;
        double arenaCenterZ;
        double arenaMaxRadius;
        double maxHeightAboveTarget;
        double fallbackBaseY;
        if (inPocketDomain) {
            arenaCenterX = 0.0;
            arenaCenterZ = 0.0;
            arenaMaxRadius = AbyssalDomainManager.ARENA_RADIUS - 3.0;
            maxHeightAboveTarget = 5.5;
            fallbackBaseY = AbyssalDomainManager.ARENA_FLOOR_Y;
        } else if (hasExplicitTether) {
            arenaCenterX = this.genshincraft$tetherCenter.getX() + 0.5;
            arenaCenterZ = this.genshincraft$tetherCenter.getZ() + 0.5;
            arenaMaxRadius = this.genshincraft$tetherMaxRadius;
            maxHeightAboveTarget = Math.min(6.0, this.genshincraft$tetherMaxAboveCore);
            fallbackBaseY = this.genshincraft$tetherCenter.getY();
        } else {
            // Overworld / Nether / End Phantom-model Local Legend
            arenaCenterX = target != null ? target.getX() : self.getX();
            arenaCenterZ = target != null ? target.getZ() : self.getZ();
            arenaMaxRadius = 24.0;
            maxHeightAboveTarget = 6.0;
            fallbackBaseY = target != null ? target.getY() : self.getY();
        }

        boolean trackTarget = target != null && target.isAlive()
                && !(target instanceof ServerPlayer tp && (tp.isCreative() || tp.isSpectator()))
                && (!hasExplicitTether || inPocketDomain
                || target.distanceToSqr(arenaCenterX, fallbackBaseY, arenaCenterZ) <= 48.0 * 48.0);

        double cx = trackTarget ? target.getX() : arenaCenterX;
        double cz = trackTarget ? target.getZ() : arenaCenterZ;
        double baseY = trackTarget ? target.getY() : fallbackBaseY;
        double swoopMinY = baseY + 0.35;
        double maxY = baseY + maxHeightAboveTarget;

        // 1. Pin anchorPoint tightly above the target/arena at low combat altitude (NEVER y+20..39 or 0,0,0!)
        Vec3 desiredAnchor = new Vec3(cx, baseY + 3.0, cz);
        Vec3 clampedAnchor = PhantomArenaTetherAccess.clampPointToArena(
                desiredAnchor, arenaCenterX, arenaCenterZ, arenaMaxRadius, baseY + 2.0, maxY);
        this.anchorPoint = BlockPos.containing(clampedAnchor);

        // 2. Active periodic swoop descent toward target (immune to off-field ticks setting wasHurtRecently()!)
        if (trackTarget) {
            this.genshincraft$descentCycleTicks++;
            Vec3 goalPt = PhantomArenaTetherAccess.computeDomainCombatPoint(
                    target.position(), arenaCenterX, arenaCenterZ, arenaMaxRadius, swoopMinY, maxY,
                    this.genshincraft$descentCycleTicks);
            boolean descending = PhantomArenaTetherAccess.isInActiveDescentPhase(this.genshincraft$descentCycleTicks);
            if (descending) {
                this.moveTargetPoint = goalPt;
                Vec3 toTarget = goalPt.subtract(self.position());
                double dist = toTarget.length();
                if (dist > 0.15) {
                    double diveSpeed = dist > 10.0 ? 0.54 : 0.42;
                    Vec3 desiredVel = toTarget.scale(diveSpeed / dist);
                    self.setDeltaMovement(self.getDeltaMovement().scale(0.50).add(desiredVel.scale(0.50)));
                    self.syncVelocity = true;
                    float yaw = (float) (Math.toDegrees(Math.atan2(toTarget.z, toTarget.x)) - 90.0);
                    self.setYRot(yaw);
                    self.yBodyRot = yaw;
                }
                if (this.genshincraft$biteCooldownTicks <= 0
                        && self.getBoundingBox().inflate(0.35).intersects(target.getBoundingBox())
                        && self.hasLineOfSight(target)) {
                    self.doHurtTarget(sw, target);
                    sw.playSound(null, self.getX(), self.getY(), self.getZ(),
                            SoundEvents.PHANTOM_BITE, SoundSource.HOSTILE, 0.9f, 1.0f);
                    this.genshincraft$biteCooldownTicks = 30;
                    // Briefly pull up to low combat orbit (still reachable!) before diving again
                    this.genshincraft$descentCycleTicks = 0;
                    self.setDeltaMovement(self.getDeltaMovement().x * 0.5, 0.24, self.getDeltaMovement().z * 0.5);
                    self.syncVelocity = true;
                }
            } else {
                // Brief low-orbit window: keep moveTargetPoint tightly clamped near low combat height!
                if (this.moveTargetPoint != null) {
                    this.moveTargetPoint = PhantomArenaTetherAccess.clampPointToArena(
                            this.moveTargetPoint, cx, cz, Math.min(12.0, arenaMaxRadius), baseY + 1.5, maxY);
                } else {
                    this.moveTargetPoint = clampedAnchor;
                }
            }
        } else if (this.moveTargetPoint != null) {
            this.moveTargetPoint = PhantomArenaTetherAccess.clampPointToArena(
                    this.moveTargetPoint, arenaCenterX, arenaCenterZ, arenaMaxRadius, swoopMinY, maxY);
        } else {
            this.moveTargetPoint = clampedAnchor;
        }

        // 3. Hard ceiling & arena-radius pullback so knockback or vanilla AI NEVER sends a domain Phantom skyward!
        double dxFromCenter = self.getX() - arenaCenterX;
        double dzFromCenter = self.getZ() - arenaCenterZ;
        double horizDistFromCenter = Math.hypot(dxFromCenter, dzFromCenter);
        boolean tooFar = horizDistFromCenter > (arenaMaxRadius + 1.5);
        boolean tooHigh = self.getY() > (maxY + 0.8);
        if (tooFar || tooHigh) {
            Vec3 pullGoal = new Vec3(cx, baseY + 2.4, cz);
            this.moveTargetPoint = pullGoal;
            Vec3 toGoal = pullGoal.subtract(self.position());
            double len = toGoal.length();
            if (len > 0.1) {
                double speed = (horizDistFromCenter > arenaMaxRadius + 8.0 || self.getY() > maxY + 6.0) ? 0.68 : 0.44;
                Vec3 steer = toGoal.scale(speed / len);
                self.setDeltaMovement(self.getDeltaMovement().scale(0.40).add(steer.scale(0.60)));
                self.syncVelocity = true;
            }
        }
    }
}
