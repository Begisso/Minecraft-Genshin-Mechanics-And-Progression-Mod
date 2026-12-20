package com.genshincraft.client.render;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.model3d.Genshin3DModelData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * Renders the player as a real articulated 6-limb 3D Genshin Impact character mesh exported from
 * official GI-Assets FBX models + diffuse textures, animated directly by Minecraft's live
 * {@link PlayerModel} limb rotations (walking, sprinting, sneaking, swinging, swimming, looking)!
 */
public final class Genshin3DCharacterLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    /** Compensates AvatarRenderer's 0.9375f scale so baked heights (1.44 / 1.72 / 1.88) are exact 1:1 blocks! */
    private static final float AVATAR_SCALE_COMPENSATION = 1.0f / 0.9375f;
    private static final float FEET_Y = 1.50f;

    public Genshin3DCharacterLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    public static Genshin3DModelLoader.LoadedCharacterModel resolveActiveModelFor(AvatarRenderState state) {
        if (state == null || state.isSpectator || state.isInvisible) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || ClientGenshinState.playerData == null) return null;
        if (state.id != mc.player.getId()) return null;
        CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
        if (active == null) return null;
        boolean alt = active.useAlternateSkin && active.hasUnlockedAlternateSkin();
        return Genshin3DModelLoader.get(active.characterId, alt);
    }

    public static boolean hasActive3DModelFor(AvatarRenderState state) {
        return resolveActiveModelFor(state) != null;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float yRot, float xRot) {
        Genshin3DModelLoader.LoadedCharacterModel loaded = resolveActiveModelFor(state);
        if (loaded == null) return;

        Genshin3DModelData mesh = loaded.mesh();
        PlayerModel parent = this.getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0f);

        boolean frozen = (state instanceof FrozenRenderStateAccess f && f.genshincraft$isFrozen());
        int cr = frozen ? 102 : 255;
        int cg = frozen ? 216 : 255;
        int cb = 255;

        // Subtle crouch offsets matching vanilla PlayerModel sneaking posture
        float crouchY = state.isCrouching ? 0.14f : 0.0f;
        float crouchLegZ = state.isCrouching ? 0.16f : 0.0f;

        poseStack.pushPose();
        // Scale cleanly around feet (y = +1.50f) so feet stay planted flush on the ground!
        poseStack.translate(0.0f, FEET_Y, 0.0f);
        poseStack.scale(AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION);
        poseStack.translate(0.0f, -FEET_Y, 0.0f);

        // 1. BODY (torso, dress, coat, waist) — rotates around pelvis on sneak/swim/twist
        Genshin3DModelData.LimbMesh bodyMesh = mesh.limbs[Genshin3DModelData.LIMB_BODY];
        if (bodyMesh.triCount > 0) {
            float pelvisY = 0.78f;
            poseStack.pushPose();
            poseStack.translate(0.0f, pelvisY + crouchY, 0.0f);
            applyPartRotation(poseStack, parent.body);
            poseStack.translate(0.0f, -pelvisY, 0.0f);
            submitLimb(poseStack, collector, loaded.textureId(), bodyMesh, packedLight, overlay, cr, cg, cb);
            poseStack.popPose();
        }

        // 2. HEAD (face, anime eyes, hair, hats, horns, ears) — tracks player look pitch & yaw!
        renderArticulatedLimb(poseStack, collector, loaded.textureId(),
                mesh.limbs[Genshin3DModelData.LIMB_HEAD], parent.head,
                0.0f, crouchY, 0.0f, packedLight, overlay, cr, cg, cb);

        // 3. RIGHT ARM & LEFT ARM — swing smoothly on walk, sprint, mine, attack & bow aim!
        renderArticulatedLimb(poseStack, collector, loaded.textureId(),
                mesh.limbs[Genshin3DModelData.LIMB_RIGHT_ARM], parent.rightArm,
                0.0f, crouchY, 0.0f, packedLight, overlay, cr, cg, cb);
        renderArticulatedLimb(poseStack, collector, loaded.textureId(),
                mesh.limbs[Genshin3DModelData.LIMB_LEFT_ARM], parent.leftArm,
                0.0f, crouchY, 0.0f, packedLight, overlay, cr, cg, cb);

        // 4. RIGHT LEG & LEFT LEG — stride cleanly on walk, sprint, jump & riding!
        renderArticulatedLimb(poseStack, collector, loaded.textureId(),
                mesh.limbs[Genshin3DModelData.LIMB_RIGHT_LEG], parent.rightLeg,
                0.0f, 0.0f, crouchLegZ, packedLight, overlay, cr, cg, cb);
        renderArticulatedLimb(poseStack, collector, loaded.textureId(),
                mesh.limbs[Genshin3DModelData.LIMB_LEFT_LEG], parent.leftLeg,
                0.0f, 0.0f, crouchLegZ, packedLight, overlay, cr, cg, cb);

        poseStack.popPose();
    }

    private static void renderArticulatedLimb(PoseStack poseStack, SubmitNodeCollector collector,
                                              net.minecraft.resources.Identifier textureId,
                                              Genshin3DModelData.LimbMesh limb, ModelPart part,
                                              float dx, float dy, float dz,
                                              int packedLight, int overlay, int cr, int cg, int cb) {
        if (limb.triCount <= 0) return;
        poseStack.pushPose();
        poseStack.translate(limb.pivotX + dx, limb.pivotY + dy, limb.pivotZ + dz);
        applyPartRotation(poseStack, part);
        submitLimb(poseStack, collector, textureId, limb, packedLight, overlay, cr, cg, cb);
        poseStack.popPose();
    }

    private static void applyPartRotation(PoseStack poseStack, ModelPart part) {
        if (part.zRot != 0.0f) poseStack.rotate(Axis.ZP.rotation(part.zRot));
        if (part.yRot != 0.0f) poseStack.rotate(Axis.YP.rotation(part.yRot));
        if (part.xRot != 0.0f) poseStack.rotate(Axis.XP.rotation(part.xRot));
    }

    /**
     * Submits all triangles of a limb using Minecraft's standard double-sided {@code entityCutout}
     * QUADS pipeline (emitting each triangle as a zero-overhead degenerate quad {@code v0, v1, v2, v2}).
     */
    private static void submitLimb(PoseStack poseStack, SubmitNodeCollector collector,
                                   net.minecraft.resources.Identifier textureId,
                                   Genshin3DModelData.LimbMesh limb,
                                   int packedLight, int overlay, int cr, int cg, int cb) {
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(textureId), (pose, vc) -> {
            float[] pos = limb.pos;
            float[] norm = limb.norm;
            float[] uv = limb.uv;
            int tris = limb.triCount;
            for (int t = 0; t < tris; t++) {
                int vBase = t * 3;
                emitVertex(vc, pose, pos, norm, uv, vBase,     cr, cg, cb, overlay, packedLight);
                emitVertex(vc, pose, pos, norm, uv, vBase + 1, cr, cg, cb, overlay, packedLight);
                emitVertex(vc, pose, pos, norm, uv, vBase + 2, cr, cg, cb, overlay, packedLight);
                // Degenerate 4th vertex completes the QUADS primitive cleanly without altering geometry!
                emitVertex(vc, pose, pos, norm, uv, vBase + 2, cr, cg, cb, overlay, packedLight);
            }
        });
    }

    private static void emitVertex(VertexConsumer vc, PoseStack.Pose pose,
                                   float[] pos, float[] norm, float[] uv, int vIdx,
                                   int cr, int cg, int cb, int overlay, int packedLight) {
        int p3 = vIdx * 3;
        int u2 = vIdx * 2;
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(cr, cg, cb, 255)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, norm[p3], norm[p3 + 1], norm[p3 + 2]);
    }
}
