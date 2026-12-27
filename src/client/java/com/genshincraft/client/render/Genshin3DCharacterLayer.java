package com.genshincraft.client.render;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.model3d.Genshin3DAnchorData;
import com.genshincraft.model3d.Genshin3DModelData;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders the local player as a full-detail, smooth 2-bone Linear Blend Skinned 3D Genshin Impact
 * character mesh + equipped 3D Genshin Impact weapon using a dedicated native Minecraft 26.4.1
 * Genshin Cel-Shader pipeline:
 * - {@link EntityRenderPipelineVariant.Lighting#NONE} (disables harsh blocky dark directional shadows!)
 * - {@code hasBackFaceCulling = false} (ZERO missing faces from any camera angle!)
 * - Full Minecraft sky/block Lightmap (day/night/torches/caves) + red hurt Overlay!
 * - Smooth hierarchical 2-bone skinning with full responsive arm holding/aiming/blocking/eating/combat
 *   poses and per-character rest-pose arm compensation so gloves/sleeves NEVER detach and both 3D Genshin
 *   weapons AND vanilla Minecraft items attach squarely inside the character's real 3D palm!
 */
public final class Genshin3DCharacterLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    /** Compensates AvatarRenderer's 0.9375f scale so baked heights (1.44 / 1.72 / 1.88) are exact 1:1 blocks! */
    public static final float AVATAR_SCALE_COMPENSATION = 1.0f / 0.9375f;
    public static final float FEET_Y = 1.50f;

    // Soft upper-front-left anime key light in Minecraft PlayerModel space (-Y = up, -Z = forward)
    private static final float KEY_LX = 0.25f;
    private static final float KEY_LY = -0.78f;
    private static final float KEY_LZ = -0.57f;

    private static final EntityRenderPipelineVariant GENSHIN_CEL_VARIANT = new EntityRenderPipelineVariant(
            "genshin_cel",
            ColorTargetState.DEFAULT,
            DepthStencilState.DEFAULT,
            EntityRenderPipelineVariant.Lighting.NONE,
            false, // supportsOit
            true,  // hasOverlay (damage flash)
            false, // hasAlphaCutout (opaque solid diffuse atlas)
            false, // hasBackFaceCulling (double-sided -> zero missing faces!)
            false, // hasGlint
            false, // isEmissive (uses world Lightmap!)
            false, // applyTextureMatrix
            false, // dissolve
            false  // additive
    );

    private static final EntityRenderPipelineVariant GENSHIN_VFX_VARIANT = new EntityRenderPipelineVariant(
            "genshin_vfx",
            new ColorTargetState(BlendFunction.TRANSLUCENT),
            new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false),
            EntityRenderPipelineVariant.Lighting.NONE,
            true,  // supportsOit (proper MC 26.4.1 Moment-OIT depth ordering with water/glass/particles/shields!)
            false, // hasOverlay
            false, // hasAlphaCutout (ZERO harsh 10% alpha cutout edges!)
            false, // hasBackFaceCulling (naturally double-sided -> emit single-sided quads only!)
            false, // hasGlint
            true,  // isEmissive (clean fullbright VFX independent of face normal!)
            false, // applyTextureMatrix
            false, // dissolve
            false  // additive
    );

    private static final Map<Identifier, RenderType> CEL_RENDER_TYPES = new ConcurrentHashMap<>();
    private static final Map<Identifier, RenderType> VFX_RENDER_TYPES = new ConcurrentHashMap<>();

    // Reusable per-frame scratch buffers (single render thread -> zero GC allocations!)
    private final Matrix4f[] boneMats = new Matrix4f[Genshin3DModelData.LIMB_COUNT];
    private float[] skinnedPos = new float[0];
    private int[] skinnedR = new int[0];
    private int[] skinnedG = new int[0];
    private int[] skinnedB = new int[0];

    public Genshin3DCharacterLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
        for (int i = 0; i < boneMats.length; i++) {
            boneMats[i] = new Matrix4f();
        }
    }

    public static RenderType getGenshinCelRenderType(Identifier textureId) {
        return CEL_RENDER_TYPES.computeIfAbsent(textureId, id -> {
            RenderPipeline pipe = RenderPipelines.entity(new RenderPipelines.EntityParameters(GENSHIN_CEL_VARIANT, null));
            return RenderType.create("genshin_cel_" + id.getPath(),
                    RenderSetup.nonOitBuilder(pipe)
                            .withTexture("Sampler0", id)
                            .useLightmap()
                            .useOverlay()
                            .createRenderSetup());
        });
    }

    public static void evictCelRenderType(Identifier textureId) {
        if (textureId != null) {
            CEL_RENDER_TYPES.remove(textureId);
        }
    }

    public static void clearRenderTypeCache() {
        CEL_RENDER_TYPES.clear();
    }

    /**
     * Clean native MC 26.4.1 translucent VFX RenderType:
     * - Proper Reverse-Z depth test ({@code GREATER_THAN_OR_EQUAL}, {@code writeDepth = false}) so blocks, mobs,
     *   and 3D characters occlude VFX behind them while translucent layers never cut holes in each other.
     * - Full Moment-OIT support + back-to-front {@code sortOnUpload()} fallback.
     * - Zero {@code ALPHA_CUTOUT} clipping, zero {@code PER_FACE} normal darkening, zero outline leakage.
     * - Unculled ({@code hasBackFaceCulling = false}) so callers emit single-sided quads with zero OIT double-overdraw!
     */
    public static RenderType getGenshinVfxRenderType(Identifier textureId) {
        return VFX_RENDER_TYPES.computeIfAbsent(textureId, id -> RenderType.create("genshin_vfx_" + id.getPath(),
                RenderSetup.builder(oitStage -> RenderPipelines.entity(
                                new RenderPipelines.EntityParameters(GENSHIN_VFX_VARIANT, oitStage)))
                        .withTexture("Sampler0", id)
                        .sortOnUpload()
                        .createRenderSetup()));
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

    /**
     * Deterministic, zero-lag 6-bone skinning pose computation shared identically between
     * {@link Genshin3DCharacterLayer} (3D character + 3D Genshin weapon) and {@code ItemInHandLayerMixin}
     * (vanilla Minecraft tools, blocks, torches, shields & food held in the 3D palm!).
     */
    public static void computeBoneMatrices(AvatarRenderState state, PlayerModel parent,
                                           Genshin3DModelData mesh,
                                           Genshin3DAnchorData.CharacterAnchor anchor,
                                           Matrix4f[] outBoneMats) {
        Matrix4f tmp = new Matrix4f();

        float crouchY = state.isCrouching ? 0.14f : 0.0f;
        float crouchLegZ = state.isCrouching ? 0.14f : 0.0f;
        float bodyX = parent.body.xRot;
        float bodyY = parent.body.yRot;
        float bodyZ = parent.body.zRot;

        // 1. BODY (pelvis root — pure vanilla Minecraft PlayerModel pose)
        buildPivotMatrix(outBoneMats[Genshin3DModelData.LIMB_BODY],
                mesh.pivotX[Genshin3DModelData.LIMB_BODY],
                mesh.pivotY[Genshin3DModelData.LIMB_BODY],
                mesh.pivotZ[Genshin3DModelData.LIMB_BODY],
                0.0f, crouchY, 0.0f,
                bodyX, bodyY, bodyZ);

        // 2. HEAD (inherits BODY position so neck stays 100% welded during crouch/swim, tracking player aim)
        float finalHeadX = parent.head.xRot - bodyX * 0.85f;
        float finalHeadY = parent.head.yRot - bodyY;
        float finalHeadZ = parent.head.zRot - bodyZ;
        buildPivotMatrix(tmp,
                mesh.pivotX[Genshin3DModelData.LIMB_HEAD],
                mesh.pivotY[Genshin3DModelData.LIMB_HEAD],
                mesh.pivotZ[Genshin3DModelData.LIMB_HEAD],
                0.0f, 0.0f, 0.0f,
                finalHeadX, finalHeadY, finalHeadZ);
        outBoneMats[Genshin3DModelData.LIMB_BODY].mul(tmp, outBoneMats[Genshin3DModelData.LIMB_HEAD]);

        // 3. RIGHT ARM & LEFT ARM — Clean vanilla Minecraft PlayerModel movement & item holding
        float restOutR = Genshin3DWeaponRenderer.computeRestArmOutAngle(mesh, anchor, true);
        float restOutL = Genshin3DWeaponRenderer.computeRestArmOutAngle(mesh, anchor, false);

        boolean rHasVanillaPose = isActiveArmPose(state.rightArmPose)
                || (state.isUsingItem && state.useItemHand == net.minecraft.world.InteractionHand.MAIN_HAND && state.mainArm == HumanoidArm.RIGHT)
                || (state.isUsingItem && state.useItemHand == net.minecraft.world.InteractionHand.OFF_HAND && state.mainArm == HumanoidArm.LEFT)
                || state.swingAnimation > 0.001f;
        boolean lHasVanillaPose = isActiveArmPose(state.leftArmPose)
                || (state.isUsingItem && state.useItemHand == net.minecraft.world.InteractionHand.OFF_HAND && state.mainArm == HumanoidArm.RIGHT)
                || (state.isUsingItem && state.useItemHand == net.minecraft.world.InteractionHand.MAIN_HAND && state.mainArm == HumanoidArm.LEFT);

        // Full 1.0x tracking whenever holding/using/blocking/aiming/swinging, soft 0.78x stride damping when empty & walking
        float rDamp = rHasVanillaPose ? 1.0f : 0.78f;
        float lDamp = lHasVanillaPose ? 1.0f : 0.78f;
        float rArmX = (parent.rightArm.xRot - bodyX * (rHasVanillaPose ? 0.25f : 0.45f)) * rDamp;
        float rArmY = parent.rightArm.yRot * (rHasVanillaPose ? 1.0f : 0.75f);
        float rArmZ = parent.rightArm.zRot;

        float lArmX = (parent.leftArm.xRot - bodyX * (lHasVanillaPose ? 0.25f : 0.45f)) * lDamp;
        float lArmY = parent.leftArm.yRot * (lHasVanillaPose ? 1.0f : 0.75f);
        float lArmZ = parent.leftArm.zRot;

        // If holding a vanilla item (tools, blocks, food, shield) slightly lift forearm clear of skirts
        if (rHasVanillaPose && state.rightArmPose == HumanoidModel.ArmPose.ITEM && state.swingAnimation <= 0.001f && !state.isUsingItem) {
            rArmX = Math.min(rArmX, -0.38f);
        }
        if (lHasVanillaPose && state.leftArmPose == HumanoidModel.ArmPose.ITEM && !state.isUsingItem) {
            lArmX = Math.min(lArmX, -0.38f);
        }

        // Skirt-safe forward-aim alignment so lowered arms stay outside wide dresses
        float rFwdRaise = clamp01((-rArmX - 0.50f) / 0.80f);
        float lFwdRaise = clamp01((-lArmX - 0.50f) / 0.80f);

        rArmY -= restOutR * rFwdRaise * 0.72f;
        lArmY += restOutL * lFwdRaise * 0.72f;

        if (rFwdRaise < 0.35f) {
            rArmZ += (0.06f + Math.abs(rArmX) * 0.06f) * (1.0f - rFwdRaise);
        }
        if (lFwdRaise < 0.35f) {
            lArmZ -= (0.06f + Math.abs(lArmX) * 0.06f) * (1.0f - lFwdRaise);
        }

        buildPivotMatrix(tmp,
                mesh.pivotX[Genshin3DModelData.LIMB_RIGHT_ARM],
                mesh.pivotY[Genshin3DModelData.LIMB_RIGHT_ARM],
                mesh.pivotZ[Genshin3DModelData.LIMB_RIGHT_ARM],
                0.0f, 0.0f, 0.0f,
                rArmX, rArmY, rArmZ);
        outBoneMats[Genshin3DModelData.LIMB_BODY].mul(tmp, outBoneMats[Genshin3DModelData.LIMB_RIGHT_ARM]);

        buildPivotMatrix(tmp,
                mesh.pivotX[Genshin3DModelData.LIMB_LEFT_ARM],
                mesh.pivotY[Genshin3DModelData.LIMB_LEFT_ARM],
                mesh.pivotZ[Genshin3DModelData.LIMB_LEFT_ARM],
                0.0f, 0.0f, 0.0f,
                lArmX, lArmY, lArmZ);
        outBoneMats[Genshin3DModelData.LIMB_BODY].mul(tmp, outBoneMats[Genshin3DModelData.LIMB_LEFT_ARM]);

        // 4. RIGHT LEG & LEFT LEG — Clean vanilla Minecraft stride with smooth 0.76x damping
        float rLegX = parent.rightLeg.xRot * 0.76f;
        float rLegY = parent.rightLeg.yRot * 0.76f;
        float rLegZ = parent.rightLeg.zRot * 0.76f;
        float lLegX = parent.leftLeg.xRot * 0.76f;
        float lLegY = parent.leftLeg.yRot * 0.76f;
        float lLegZ = parent.leftLeg.zRot * 0.76f;

        buildPivotMatrix(outBoneMats[Genshin3DModelData.LIMB_RIGHT_LEG],
                mesh.pivotX[Genshin3DModelData.LIMB_RIGHT_LEG],
                mesh.pivotY[Genshin3DModelData.LIMB_RIGHT_LEG],
                mesh.pivotZ[Genshin3DModelData.LIMB_RIGHT_LEG],
                0.0f, 0.0f, crouchLegZ,
                rLegX, rLegY, rLegZ);

        buildPivotMatrix(outBoneMats[Genshin3DModelData.LIMB_LEFT_LEG],
                mesh.pivotX[Genshin3DModelData.LIMB_LEFT_LEG],
                mesh.pivotY[Genshin3DModelData.LIMB_LEFT_LEG],
                mesh.pivotZ[Genshin3DModelData.LIMB_LEFT_LEG],
                0.0f, 0.0f, crouchLegZ,
                lLegX, lLegY, lLegZ);
    }

    /**
     * Transforms a {@link PoseStack} directly onto the active 3D Genshin character's real animated palm
     * ({@code Bip001 R Hand} / {@code Bip001 L Hand}) so vanilla Minecraft tools, blocks, torches, food,
     * and shields sit squarely inside the character's 3D hand with ZERO detachment and ZERO 1-frame lag!
     */
    public static float transformPoseStackToHand(AvatarRenderState state, PlayerModel parentModel,
                                                 HumanoidArm arm, PoseStack poseStack) {
        Genshin3DModelLoader.LoadedCharacterModel loaded = resolveActiveModelFor(state);
        if (loaded == null) return 1.0f;

        Genshin3DModelData mesh = loaded.mesh();
        Genshin3DAnchorData.CharacterAnchor anchor = Genshin3DWeaponLoader.getAnchor(loaded.key(), mesh);

        Matrix4f[] mats = new Matrix4f[Genshin3DModelData.LIMB_COUNT];
        for (int i = 0; i < mats.length; i++) mats[i] = new Matrix4f();
        computeBoneMatrices(state, parentModel, mesh, anchor, mats);

        boolean isRight = (arm == HumanoidArm.RIGHT);
        Matrix4f armMat = mats[isRight ? Genshin3DModelData.LIMB_RIGHT_ARM : Genshin3DModelData.LIMB_LEFT_ARM];
        float hx = isRight ? anchor.rHandX() : anchor.lHandX();
        float hy = isRight ? anchor.rHandY() : anchor.lHandY();
        float hz = isRight ? anchor.rHandZ() : anchor.lHandZ();
        float restOut = Genshin3DWeaponRenderer.computeRestArmOutAngle(mesh, anchor, isRight);

        // Apply the exact same AVATAR_SCALE_COMPENSATION around FEET_Y as the 3D character mesh!
        poseStack.translate(0.0f, FEET_Y, 0.0f);
        poseStack.scale(AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION);
        poseStack.translate(0.0f, -FEET_Y, 0.0f);

        // Concatenate live animated arm matrix -> translate directly to palm (follow natural forearm axis cleanly!)
        Matrix4f palmLocal = new Matrix4f(armMat)
                .translate(hx, hy, hz)
                .rotateZ(isRight ? -restOut * 0.35f : restOut * 0.35f);
        poseStack.mulPose(palmLocal);

        // Return proportional item scale matching anime hand size (Loli ~0.68x, Medium ~0.78x, Tall ~0.85x)
        return Math.max(0.66f, Math.min(0.88f, (mesh.height / 1.78f) * 0.80f));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float yRot, float xRot) {
        Genshin3DModelLoader.LoadedCharacterModel loaded = resolveActiveModelFor(state);
        if (loaded == null) return;

        // Hide character mesh cleanly when transformed/invisible (Ayaka/Mona sprint, Sayu ball, Kirara Catbox, Lyney Hat crawl, Keqing Ult!)
        com.genshincraft.data.PlayerGenshinData pd = ClientGenshinState.playerData;
        if (pd != null && (pd.ayakaSprintInvisTicks > 0 || pd.monaSprintInvisTicks > 0
                || pd.sayuRollTicks > 0 || pd.kiraraCatboxTicks > 0 || pd.lyneyHatCrawlTicks > 0
                || pd.keqingUltDarkSkyTicks > 0)) {
            return;
        }
        boolean yelanTranslucent = pd != null && pd.yelanLifelineTicks > 0;

        Genshin3DModelData mesh = loaded.mesh();
        Genshin3DAnchorData.CharacterAnchor anchor = Genshin3DWeaponLoader.getAnchor(loaded.key(), mesh);
        PlayerModel parent = this.getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0f);

        boolean frozen = (state instanceof FrozenRenderStateAccess f && f.genshincraft$isFrozen());
        float tintR = yelanTranslucent ? 0.25f : (frozen ? 0.42f : 1.0f);
        float tintG = yelanTranslucent ? 0.78f : (frozen ? 0.85f : 1.0f);
        float tintB = 1.0f;
        final int charAlpha = yelanTranslucent ? 128 : 255;

        // Compute hierarchical 6-bone skinning matrices (shared identically with held item attachment!)
        computeBoneMatrices(state, parent, mesh, anchor, boneMats);

        // Smooth 2-Bone Linear Blend Skinning + Genshin Anime Cel-Shading across all unique vertices!
        int vcCount = mesh.vertCount;
        ensureScratchCapacity(vcCount);
        float[] srcPos = mesh.pos;
        float[] srcNorm = mesh.norm;
        byte[] l0Arr = mesh.limb0;
        byte[] l1Arr = mesh.limb1;
        float[] w0Arr = mesh.w0;
        boolean[] faceArr = mesh.isFace;

        for (int v = 0; v < vcCount; v++) {
            int p3 = v * 3;
            float px = srcPos[p3];
            float py = srcPos[p3 + 1];
            float pz = srcPos[p3 + 2];
            float nx = srcNorm[p3];
            float ny = srcNorm[p3 + 1];
            float nz = srcNorm[p3 + 2];

            int l0 = l0Arr[v];
            Matrix4f m0 = boneMats[l0];
            float x0 = m0.m00() * px + m0.m10() * py + m0.m20() * pz + m0.m30();
            float y0 = m0.m01() * px + m0.m11() * py + m0.m21() * pz + m0.m31();
            float z0 = m0.m02() * px + m0.m12() * py + m0.m22() * pz + m0.m32();
            float nx0 = m0.m00() * nx + m0.m10() * ny + m0.m20() * nz;
            float ny0 = m0.m01() * nx + m0.m11() * ny + m0.m21() * nz;
            float nz0 = m0.m02() * nx + m0.m12() * ny + m0.m22() * nz;

            float w0 = w0Arr[v];
            if (w0 < 0.996f) {
                int l1 = l1Arr[v];
                Matrix4f m1 = boneMats[l1];
                float w1 = 1.0f - w0;
                float x1 = m1.m00() * px + m1.m10() * py + m1.m20() * pz + m1.m30();
                float y1 = m1.m01() * px + m1.m11() * py + m1.m21() * pz + m1.m31();
                float z1 = m1.m02() * px + m1.m12() * py + m1.m22() * pz + m1.m32();
                float nx1 = m1.m00() * nx + m1.m10() * ny + m1.m20() * nz;
                float ny1 = m1.m01() * nx + m1.m11() * ny + m1.m21() * nz;
                float nz1 = m1.m02() * nx + m1.m12() * ny + m1.m22() * nz;

                x0 = x0 * w0 + x1 * w1;
                y0 = y0 * w0 + y1 * w1;
                z0 = z0 * w0 + z1 * w1;
                nx0 = nx0 * w0 + nx1 * w1;
                ny0 = ny0 * w0 + ny1 * w1;
                nz0 = nz0 * w0 + nz1 * w1;
            }

            skinnedPos[p3]     = x0;
            skinnedPos[p3 + 1] = y0;
            skinnedPos[p3 + 2] = z0;

            float nLen = (float) Math.sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0);
            if (nLen > 1e-4f) {
                nx0 /= nLen;
                ny0 /= nLen;
                nz0 /= nLen;
            }
            // Authentic Genshin Impact luminous anime cel-shading!
            float ndotl = nx0 * KEY_LX + ny0 * KEY_LY + nz0 * KEY_LZ;
            float sr, sg, sb;
            if (faceArr[v]) {
                // Smooth luminous SDF-like face lighting (zero muddy grey cheek/nose shadows!)
                float f = 0.96f + 0.04f * clamp01(ndotl * 0.5f + 0.5f);
                sr = f;
                sg = 0.945f + 0.055f * f;
                sb = 0.955f + 0.045f * f;
            } else {
                // Crisp 2-tone anime shadow ramp (soft cool-warm cel shadow -> clean bright highlight)
                float t = smoothstep(-0.12f, 0.22f, ndotl);
                sr = 0.85f + 0.15f * t;
                sg = 0.84f + 0.16f * t;
                sb = 0.90f + 0.10f * t;
            }
            skinnedR[v] = clampByte(sr * tintR * 255.0f);
            skinnedG[v] = clampByte(sg * tintG * 255.0f);
            skinnedB[v] = clampByte(sb * tintB * 255.0f);
        }

        // Snapshot arrays for deferred RenderType geometry submission
        final float[] posSnap = skinnedPos.clone();
        final int[] rSnap = skinnedR.clone();
        final int[] gSnap = skinnedG.clone();
        final int[] bSnap = skinnedB.clone();
        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;

        poseStack.pushPose();
        // Scale cleanly around feet (y = +1.50f) so feet stay planted flush on the ground!
        poseStack.translate(0.0f, FEET_Y, 0.0f);
        poseStack.scale(AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION, AVATAR_SCALE_COMPENSATION);
        poseStack.translate(0.0f, -FEET_Y, 0.0f);

        RenderType celType = yelanTranslucent
                ? getGenshinVfxRenderType(loaded.textureId())
                : getGenshinCelRenderType(loaded.textureId());
        collector.submitCustomGeometry(poseStack, celType, (pose, vc) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                int i0 = idxArr[tb];
                int i1 = idxArr[tb + 1];
                int i2 = idxArr[tb + 2];
                emitVert(vc, pose, posSnap, uvArr, rSnap, gSnap, bSnap, i0, charAlpha, overlay, packedLight);
                emitVert(vc, pose, posSnap, uvArr, rSnap, gSnap, bSnap, i1, charAlpha, overlay, packedLight);
                emitVert(vc, pose, posSnap, uvArr, rSnap, gSnap, bSnap, i2, charAlpha, overlay, packedLight);
                // Degenerate 4th vertex completes QUADS cleanly!
                emitVert(vc, pose, posSnap, uvArr, rSnap, gSnap, bSnap, i2, charAlpha, overlay, packedLight);
            }
        });

        // Submit the character's real 3D Genshin Impact weapon in the EXACT same compensated coordinate space!
        if (!yelanTranslucent) {
            Genshin3DWeaponRenderer.submitThirdPersonWeapon(
                    poseStack, collector, packedLight, overlay, state, mesh, anchor, boneMats, tintR, tintG, tintB);
        }

        poseStack.popPose();
    }

    private static boolean isActiveArmPose(HumanoidModel.ArmPose pose) {
        return pose != null && pose != HumanoidModel.ArmPose.EMPTY;
    }

    private static void emitVert(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose,
                                 float[] pos, float[] uv, int[] r, int[] g, int[] b,
                                 int vi, int alpha, int overlay, int packedLight) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(r[vi], g[vi], b[vi], alpha)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, 0.0f, -1.0f, 0.0f);
    }

    private static void buildPivotMatrix(Matrix4f out, float pivX, float pivY, float pivZ,
                                         float tx, float ty, float tz,
                                         float rx, float ry, float rz) {
        out.identity();
        out.translate(pivX + tx, pivY + ty, pivZ + tz);
        if (rz != 0.0f) out.rotateZ(rz);
        if (ry != 0.0f) out.rotateY(ry);
        if (rx != 0.0f) out.rotateX(rx);
        out.translate(-pivX, -pivY, -pivZ);
    }

    private void ensureScratchCapacity(int vertCount) {
        if (skinnedR.length < vertCount) {
            skinnedPos = new float[vertCount * 3];
            skinnedR = new int[vertCount];
            skinnedG = new int[vertCount];
            skinnedB = new int[vertCount];
        }
    }

    private static float clamp01(float x) {
        return x < 0.0f ? 0.0f : (Math.min(1.0f, x));
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0f - 2.0f * t);
    }

    private static int clampByte(float v) {
        int i = Math.round(v);
        return i < 0 ? 0 : (Math.min(255, i));
    }
}
