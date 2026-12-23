package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Authentic Genshin Impact Third-Person Elemental Burst Close-Up Camera!
 * Activates ONLY when the player is in Third Person ({@code detached == true}) during an Ultimate animation:
 * smoothly swoops in front of the character's face at a dramatic slight low-angle orbit, holds the iconic
 * Genshin close-up, and glides smoothly back to the gameplay camera — 100% wall-clipped via {@link #getMaxZoom}.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow private boolean detached;
    @Shadow private Entity entity;
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void move(float forwards, float up, float left);
    @Shadow protected abstract float getMaxZoom(float desiredCameraDistance);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void genshincraft$thirdPersonBurstCamera(float partialTick, CallbackInfo ci) {
        if (!this.detached || this.entity == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || this.entity != mc.player) return;
        if (!ClientGenshinState.isBurstCinematicActive()) return;

        float p = ClientGenshinState.getBurstCinematicProgress(); // 0.0 -> 1.0 over ~1.40s
        float blend;
        if (p < 0.16f) {
            float t = p / 0.16f;
            float inv = 1.0f - t;
            blend = 1.0f - inv * inv * inv; // Snappy Genshin ease-out cut-in!
        } else if (p < 0.76f) {
            blend = 1.0f;
        } else {
            float t = (p - 0.76f) / 0.24f;
            blend = 1.0f - (t * t * (3.0f - 2.0f * t)); // Smooth glide back out
        }
        if (blend <= 0.001f) return;

        double ex = Mth.lerp(partialTick, this.entity.xo, this.entity.getX());
        double ey = Mth.lerp(partialTick, this.entity.yo, this.entity.getY())
                + Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight) - 0.16;
        double ez = Mth.lerp(partialTick, this.entity.zo, this.entity.getZ());

        // Dramatic Genshin front-face close-up with gentle sweeping orbit & slight heroic upward tilt
        float baseYaw = ClientGenshinState.burstCinematicYaw;
        float orbitYaw;
        float targetPitch;
        float desiredDist;
        float sideShift;
        if ("barbara".equals(ClientGenshinState.burstCinematicCharId)) {
            // Authentic Barbara Shining Miracle ♪ 3-beat camera (matched to Barbara Gameplay.mp4 0:13.0 -> 0:13.5 -> 0:14.0!):
            // 0.00-0.44: Snappy front-right face close-up framing Peace-Sign & smiling face!
            // 0.44-0.70: Gentle orbit across to left framing Heart-Clasp Twirl!
            // 0.70-1.00: Sweeping pull-back revealing Spotlight Beams & ornate Water Mandala stage!
            if (p < 0.44f) {
                float u = p / 0.44f;
                orbitYaw = Mth.lerp(u, 18.0f, 8.0f);
                targetPitch = Mth.lerp(u, -4.5f, -6.5f);
                desiredDist = Mth.lerp(blend, 4.0f, 1.42f);
                sideShift = blend * 0.10f;
            } else {
                float u = Math.min(1.0f, (p - 0.44f) / 0.56f);
                orbitYaw = Mth.lerp(u, 8.0f, -16.0f);
                targetPitch = Mth.lerp(u, -6.5f, 3.0f);
                desiredDist = Mth.lerp(blend, 4.2f, Mth.lerp(u, 1.42f, 2.35f));
                sideShift = blend * Mth.lerp(u, 0.10f, -0.06f);
            }
        } else {
            orbitYaw = -18.0f + p * 32.0f;
            targetPitch = -9.5f + p * 5.0f;
            desiredDist = Mth.lerp(blend, 4.0f, 1.85f - p * 0.30f);
            sideShift = blend * 0.18f;
        }
        float targetYaw = baseYaw + 180.0f + orbitYaw;

        float curYaw = Mth.rotLerp(blend, this.yRot, targetYaw);
        float curPitch = Mth.lerp(blend, this.xRot, targetPitch);

        this.setRotation(curYaw, curPitch);
        this.setPosition(ex, ey, ez);
        this.move(-this.getMaxZoom(desiredDist), 0.0f, sideShift);
    }
}
