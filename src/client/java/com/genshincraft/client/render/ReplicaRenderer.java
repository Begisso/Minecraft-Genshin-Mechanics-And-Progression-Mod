package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.entity.ReplicaEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * Renders Abyss + Hydro (Replica) clones as glowing translucent cosmic-purple figures
 * with animated walking limbs and a shimmering Hydro-Abyss ground aura ring!
 */
public class ReplicaRenderer extends EntityRenderer<ReplicaEntity, ReplicaRenderer.ReplicaRenderState> {
    private static final Identifier SOLID_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");
    private static final Identifier FIELD_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_abyss.png");

    public static class ReplicaRenderState extends EntityRenderState {
        public float yRotDeg = 0f;
        public float ageTicks = 0f;
        public float walkSpeed = 0f;
        public float walkPos = 0f;
        public float cloneScale = 1.0f;
        public boolean playerReplica = false;
        public String characterId = "";
    }

    public ReplicaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.45f;
    }

    @Override
    public ReplicaRenderState createRenderState() {
        return new ReplicaRenderState();
    }

    @Override
    public void extractRenderState(ReplicaEntity entity, ReplicaRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRotDeg = entity.getYRot();
        state.ageTicks = entity.tickCount + partialTick;
        state.walkSpeed = entity.walkAnimation.speed(partialTick);
        state.walkPos = entity.walkAnimation.position(partialTick);
        state.cloneScale = entity.getCloneScale();
        state.playerReplica = entity.isPlayerReplica();
        state.characterId = entity.getCharacterId();
    }

    @Override
    public void submit(ReplicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        float sc = state.cloneScale;
        float t = state.ageTicks;
        float swing = (float) Math.sin(state.walkPos * 0.6662f) * Math.min(1.0f, state.walkSpeed) * 0.65f;

        Identifier bodyTex = SOLID_TEX;
        if (state.playerReplica && state.characterId != null && !state.characterId.isEmpty()) {
            var skin = CharacterSkinManager.getSkinForCharacter(state.characterId, false);
            if (skin != null && skin.body() != null) {
                bodyTex = skin.body().texturePath();
            }
        }

        // Translucent purple swirling Hydro-Abyss ground ring under Replica
        poseStack.pushPose();
        Matrix4f ringMat = new Matrix4f().rotateY(t * 0.08f);
        poseStack.mulPose(ringMat);
        float ringR = 0.72f * sc;
        collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(FIELD_ABYSS_TEX), (pose, vc) -> {
            vc.addVertex(pose, -ringR, 0.05f, -ringR).setColor(175, 108, 255, 190).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  ringR, 0.05f, -ringR).setColor(175, 108, 255, 190).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  ringR, 0.05f,  ringR).setColor(175, 108, 255, 190).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -ringR, 0.05f,  ringR).setColor(175, 108, 255, 190).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });
        poseStack.popPose();

        // Glowing translucent purple humanoid Replica clone (scaled to match cloned entity!)
        poseStack.pushPose();
        poseStack.scale(sc, sc, sc);
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.yRotDeg)));

        final int r = 178, g = 104, b = 255, a = 205;
        collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(bodyTex), (pose, vc) -> {
            // Head
            drawBox(pose, vc, -0.22f, 1.38f, -0.22f, 0.22f, 1.82f, 0.22f, r, g, b, a);
            // Torso
            drawBox(pose, vc, -0.24f, 0.72f, -0.13f, 0.24f, 1.38f, 0.13f, r - 18, g - 16, b, a);
            // Left & right arms with animated swing
            float armZ = swing * 0.22f;
            drawBox(pose, vc, -0.40f, 0.72f, -0.10f + armZ, -0.24f, 1.36f, 0.10f + armZ, r - 10, g - 10, b, a);
            drawBox(pose, vc,  0.24f, 0.72f, -0.10f - armZ,  0.40f, 1.36f, 0.10f - armZ, r - 10, g - 10, b, a);
            // Left & right legs with opposite swing
            float legZ = -swing * 0.24f;
            drawBox(pose, vc, -0.22f, 0.02f, -0.11f + legZ, -0.02f, 0.72f, 0.11f + legZ, r - 24, g - 22, b, a);
            drawBox(pose, vc,  0.02f, 0.02f, -0.11f - legZ,  0.22f, 0.72f, 0.11f - legZ, r - 24, g - 22, b, a);
        });

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static void drawBox(PoseStack.Pose pose, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b, int a) {
        // Front (+Z)
        quad(pose, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0f, 0f, 1f);
        // Back (-Z)
        quad(pose, vc, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0f, 0f, -1f);
        // Left (-X)
        quad(pose, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1f, 0f, 0f);
        // Right (+X)
        quad(pose, vc, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1f, 0f, 0f);
        // Top (+Y)
        quad(pose, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, 0f, 1f, 0f);
        // Bottom (-Y)
        quad(pose, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, 0f, -1f, 0f);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a, float nx, float ny, float nz) {
        int ov = OverlayTexture.NO_OVERLAY;
        int lt = 0x00F000F0;
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
    }
}
