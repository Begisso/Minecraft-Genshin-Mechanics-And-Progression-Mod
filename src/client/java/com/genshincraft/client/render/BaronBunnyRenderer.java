package com.genshincraft.client.render;

import com.genshincraft.entity.BaronBunnyEntity;
import com.genshincraft.model3d.Genshin3DWeaponData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Renders Amber's Blender 5.2 sculpted 3D Explosive Puppet (Baron Bunny) with cheerful rhythmic hopping,
 * playful sway, and an intensifying red-gold pre-detonation pulse during its final 1.5 seconds!
 */
public class BaronBunnyRenderer extends EntityRenderer<BaronBunnyEntity, BaronBunnyRenderer.BunnyRenderState> {
    private static final float KEY_LX = 0.30f;
    private static final float KEY_LY = 0.78f;
    private static final float KEY_LZ = 0.55f;

    public static class BunnyRenderState extends EntityRenderState {
        public float yRotDeg = 0f;
        public float hurtTime = 0f;
        public float ageTicks = 0f;
        public int fuseRemaining = BaronBunnyEntity.DEFAULT_FUSE_TICKS;
        public boolean onGround = true;
    }

    public BaronBunnyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.38f;
    }

    @Override
    public BunnyRenderState createRenderState() {
        return new BunnyRenderState();
    }

    @Override
    public void extractRenderState(BaronBunnyEntity entity, BunnyRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRotDeg = entity.getYRot();
        state.hurtTime = Math.max(0.0f, entity.hurtTime - partialTick);
        state.ageTicks = entity.tickCount + partialTick;
        state.fuseRemaining = entity.getFuseRemainingTicks();
        state.onGround = entity.onGround();
    }

    @Override
    public void submit(BunnyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get("amber_baron_bunny");
        if (loaded != null) {
            Genshin3DWeaponData mesh = loaded.mesh();
            poseStack.pushPose();

            float t = state.ageTicks * 0.05f;
            boolean criticalFuse = state.fuseRemaining <= 30;
            float hop = state.onGround ? Math.abs((float) Math.sin(t * (criticalFuse ? 12.0f : 6.2f))) * (criticalFuse ? 0.14f : 0.09f) : 0.0f;
            float sway = state.onGround ? (float) Math.sin(t * (criticalFuse ? 16.0f : 4.8f)) * (criticalFuse ? 0.18f : 0.10f) : 0.0f;
            float pulseScale = criticalFuse ? (1.0f + 0.14f * (0.5f + 0.5f * (float) Math.sin(t * 26.0f))) : 1.0f;

            Matrix4f mat = new Matrix4f();
            mat.translate(0.0f, hop, 0.0f);
            mat.rotateY((float) Math.toRadians(-state.yRotDeg));
            mat.rotateZ(sway);
            if (!state.onGround) {
                mat.rotateX(t * 5.2f);
            } else if (state.hurtTime > 0.05f) {
                float frac = state.hurtTime / 8.0f;
                mat.rotateX(-(float) Math.sin(frac * Math.PI * 3.0) * frac * 0.22f);
            }
            mat.scale(pulseScale, pulseScale, pulseScale);
            poseStack.mulPose(mat);

            float flash = criticalFuse ? (0.5f + 0.5f * (float) Math.sin(t * 28.0f)) : 0.0f;
            final float tintR = 1.0f;
            final float tintG = 1.0f - flash * 0.35f;
            final float tintB = 1.0f - flash * 0.55f;

            RenderType rt = Genshin3DCharacterLayer.getGenshinCelRenderType(loaded.textureId());
            final float[] posArr = mesh.pos;
            final float[] normArr = mesh.norm;
            final float[] uvArr = mesh.uv;
            final int[] idxArr = mesh.indices;
            final int triCount = mesh.triCount;
            final int light = state.lightCoords;
            final int overlay = state.hurtTime > 2.0f ? OverlayTexture.pack(0.0f, true) : OverlayTexture.NO_OVERLAY;

            collector.submitCustomGeometry(poseStack, rt, (pose, vc) -> {
                for (int i = 0; i < triCount; i++) {
                    int tb = i * 3;
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb], overlay, light, tintR, tintG, tintB);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 1], overlay, light, tintR, tintG, tintB);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 2], overlay, light, tintR, tintG, tintB);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 2], overlay, light, tintR, tintG, tintB);
                }
            });

            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }

    private static void emit(VertexConsumer vc, PoseStack.Pose pose,
                             float[] pos, float[] norm, float[] uv, int vi,
                             int overlay, int packedLight,
                             float tintR, float tintG, float tintB) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        float nx = norm[p3];
        float ny = norm[p3 + 1];
        float nz = norm[p3 + 2];
        float ndotl = nx * KEY_LX + ny * KEY_LY + nz * KEY_LZ;
        float t = Math.max(0.0f, Math.min(1.0f, (ndotl + 0.18f) / 0.43f));
        float s = t * t * (3.0f - 2.0f * t);
        float shade = 0.86f + 0.14f * s;
        int cr = Math.min(255, Math.round(shade * tintR * 255.0f));
        int cg = Math.min(255, Math.round(shade * tintG * 255.0f));
        int cb = Math.min(255, Math.round((0.90f + 0.10f * s) * tintB * 255.0f));
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(cr, cg, cb, 255)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, nx, ny, nz);
    }
}
