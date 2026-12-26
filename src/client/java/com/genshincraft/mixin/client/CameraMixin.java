package com.genshincraft.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Raises the third-person camera pivot slightly above vanilla eye height (with ceiling collision safety)
 * so Genshin character models, hats, and accessories stay framed cleanly below the crosshair.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Unique
    private static final double GENSHINCRAFT_THIRD_PERSON_LIFT_Y = 0.65;

    @Shadow private Level level;
    @Shadow private Entity entity;
    @Shadow private Vec3 position;
    @Shadow private boolean detached;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F", shift = At.Shift.BEFORE))
    private void genshincraft$raiseThirdPersonCamera(float partialTick, CallbackInfo ci) {
        if (!this.detached || !(this.entity instanceof Player) || this.level == null || this.position == null) {
            return;
        }
        double liftY = GENSHINCRAFT_THIRD_PERSON_LIFT_Y;
        Vec3 start = this.position;
        Vec3 probe = new Vec3(start.x, start.y + liftY + 0.15, start.z);
        BlockHitResult hit = this.level.clip(new ClipContext(
                start, probe, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this.entity));
        if (hit.getType() != HitResult.Type.MISS) {
            double clearance = hit.getLocation().y - start.y - 0.15;
            liftY = Math.max(0.0, Math.min(liftY, clearance));
        }
        if (liftY > 1e-4) {
            this.setPosition(start.x, start.y + liftY, start.z);
        }
    }
}
