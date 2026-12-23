package com.genshincraft.client.render;

import com.genshincraft.entity.TrainingDummyEntity;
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
 * Renders the Blender 5.2 sculpted 3D Training DPS Dummy (2-Obsidian plinth/pillar + target cross-arms + glowing carved pumpkin)
 * with a crisp recoil wobble whenever struck!
 */
public class TrainingDummyRenderer extends EntityRenderer<TrainingDummyEntity, TrainingDummyRenderer.DummyRenderState> {
    private static final float KEY_LX = 0.30f;
    private static final float KEY_LY = 0.78f;
    private static final float KEY_LZ = 0.55f;

    public static class DummyRenderState extends EntityRenderState {
        public float yRotDeg = 0f;
        public float hurtTime = 0f;
    }

    public TrainingDummyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.52f;
    }

    @Override
    public DummyRenderState createRenderState() {
        return new DummyRenderState();
    }

    @Override
    public void extractRenderState(TrainingDummyEntity entity, DummyRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRotDeg = entity.getYRot();
        state.hurtTime = Math.max(0.0f, entity.hurtTime - partialTick);
    }

    @Override
    public void submit(DummyRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get("training_dummy");
        if (loaded != null) {
            Genshin3DWeaponData mesh = loaded.mesh();
            poseStack.pushPose();

            // Rotate to match dummy's placed facing direction + crisp hit wobble recoil!
            Matrix4f mat = new Matrix4f();
            mat.rotateY((float) Math.toRadians(-state.yRotDeg));
            if (state.hurtTime > 0.05f) {
                float frac = state.hurtTime / 8.0f;
                float wobble = (float) Math.sin(frac * Math.PI * 3.0) * frac * 0.24f;
                mat.rotateX(-wobble);
                mat.rotateZ(wobble * 0.45f);
            }
            poseStack.mulPose(mat);

            RenderType rt = Genshin3DCharacterLayer.getGenshinCelRenderType(loaded.textureId());
            final float[] posArr = mesh.pos;
            final float[] normArr = mesh.norm;
            final float[] uvArr = mesh.uv;
            final int[] idxArr = mesh.indices;
            final int triCount = mesh.triCount;
            final int light = state.lightCoords;
            final int overlay = state.hurtTime > 2.0f ? OverlayTexture.pack(0.0f, true) : OverlayTexture.NO_OVERLAY;

            collector.submitCustomGeometry(poseStack, rt, (pose, vc) -> {
                for (int t = 0; t < triCount; t++) {
                    int tb = t * 3;
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb], overlay, light);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 1], overlay, light);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 2], overlay, light);
                    emit(vc, pose, posArr, normArr, uvArr, idxArr[tb + 2], overlay, light);
                }
            });

            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }

    private static void emit(VertexConsumer vc, PoseStack.Pose pose,
                             float[] pos, float[] norm, float[] uv, int vi,
                             int overlay, int packedLight) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        float nx = norm[p3];
        float ny = norm[p3 + 1];
        float nz = norm[p3 + 2];
        float ndotl = nx * KEY_LX + ny * KEY_LY + nz * KEY_LZ;
        float t = Math.max(0.0f, Math.min(1.0f, (ndotl + 0.18f) / 0.43f));
        float s = t * t * (3.0f - 2.0f * t);
        int c = Math.min(255, Math.round((0.86f + 0.14f * s) * 255.0f));
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(c, c, Math.min(255, Math.round((0.90f + 0.10f * s) * 255.0f)), 255)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, nx, ny, nz);
    }
}
