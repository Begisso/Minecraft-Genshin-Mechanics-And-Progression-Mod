package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.model3d.Genshin3DWeaponData;
import com.genshincraft.model3d.SkillObjRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders baked 3D Genshin Impact SkillObj models (Guoba, Oz, Sesshou Sakura, Bake-Kurage Jellyfish,
 * Ushi, Cuilein-Anbar, Jumpy Dumpty, Yuegui, Exquisite Throw Dice, Boo Tao, Dawn Phoenix, Monoceros Whale,
 * Jade Screen, Solar Isotoma, Celestial Dreamsphere, etc.) cleanly in world space!
 */
public final class Genshin3DSkillObjRenderer {
    private static final float KEY_LX = 0.30f;
    private static final float KEY_LY = 0.78f;
    private static final float KEY_LZ = 0.55f;

    private Genshin3DSkillObjRenderer() {}

    /** Renders a timed Skill/Burst 3D SkillObj effect driven by {@code SkillVfxPayload.SKILL_OBJ_3D}. */
    public static void renderTimedEffect(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                         SkillObjRegistry.SkillObjDef def,
                                         double x, double y, double z,
                                         float yawRad, float radiusScale, float progress, float timeSec) {
        if (def == null) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get(def.id());
        if (loaded == null) return;

        // Smooth pop-in (first 12%) and fade-out (last 22%)
        float popIn = Math.min(1.0f, progress / 0.12f);
        float easeIn = 1.0f - (1.0f - popIn) * (1.0f - popIn);
        float fadeOut = progress > 0.78f ? Math.max(0.0f, (1.0f - progress) / 0.22f) : 1.0f;
        float scale = def.scaleMul() * Math.max(0.55f, radiusScale) * (0.25f + 0.75f * easeIn) * (0.65f + 0.35f * fadeOut);

        double rx = x;
        double ry = y + def.heightOffset();
        double rz = z;
        float rotY = -yawRad;
        float tiltX = 0.0f;

        switch (def.motion()) {
            case GROUNDED_STATIC -> {
                float pulse = 1.0f + (float) Math.sin(timeSec * 5.2f) * 0.04f;
                scale *= pulse;
            }
            case GROUNDED_SPIN -> rotY += timeSec * 1.15f;
            case FLOAT_BOB -> {
                ry += Math.sin(timeSec * 3.1f) * 0.16;
                rotY += (float) Math.sin(timeSec * 1.4f) * 0.25f;
            }
            case FLOAT_SPIN -> {
                ry += Math.sin(timeSec * 2.6f) * 0.14;
                rotY += timeSec * 1.85f;
            }
            case FORWARD_LUNGE -> {
                // Surges smoothly forward along attacker facing direction (Diluc Phoenix, Hu Tao Boo Tao, Tartaglia Whale!)
                double dist = progress * 7.5;
                rx += Math.sin(yawRad) * dist;
                rz += Math.cos(yawRad) * dist;
                ry += Math.sin(progress * Math.PI) * 0.75;
                tiltX = (float) (-Math.cos(progress * Math.PI) * 0.22);
            }
            case ORBIT_PLAYER -> {
                float orbitAng = timeSec * 2.6f + def.index() * 0.7f;
                rx += Math.cos(orbitAng) * 1.15;
                rz += Math.sin(orbitAng) * 1.15;
                ry += Math.sin(timeSec * 3.5f) * 0.12;
                rotY = -orbitAng;
            }
            case SKY_RISE -> {
                ry += easeIn * 0.65 + Math.sin(timeSec * 2.2f) * 0.12;
                rotY += (float) Math.sin(timeSec * 1.1f) * 0.18f;
            }
            case BEHIND_PLAYER -> {
                rx -= Math.sin(yawRad) * 0.68;
                rz -= Math.cos(yawRad) * 0.68;
                ry += Math.sin(timeSec * 2.4f) * 0.05;
                rotY = yawRad;
            }
            case FOLLOW_SHOULDER -> {
                double rightX = -Math.cos(yawRad);
                double rightZ = Math.sin(yawRad);
                rx += rightX * 0.92 - Math.sin(yawRad) * 0.25;
                rz += rightZ * 0.92 - Math.cos(yawRad) * 0.25;
                ry += Math.sin(timeSec * 3.1f) * 0.14;
                rotY = yawRad + (float) Math.sin(timeSec * 1.2f) * 0.25f;
            }
        }

        int alpha = def.translucentGlow()
                ? clampByte(fadeOut * easeIn * 215.0f)
                : clampByte(fadeOut * 255.0f);
        if (alpha <= 6) return;

        renderMeshAt(poseStack, collector, camPos, loaded, def, rx, ry, rz, rotY, tiltX, scale, alpha);
    }

    /** Renders a persistent world Deployable / Turret / Summon 3D SkillObj (Guoba, Oz, Yae Totem, Jellyfish, etc.). */
    public static void renderPersistentDeployable(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                  SkillObjRegistry.SkillObjDef def,
                                                  double x, double y, double z,
                                                  int remainingTicks, float timeSec) {
        if (def == null || remainingTicks <= 0) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get(def.id());
        if (loaded == null) return;

        float fade = Math.min(1.0f, remainingTicks / 16.0f);
        float scale = def.scaleMul() * (0.70f + 0.30f * fade);
        double rx = x;
        double ry = y + def.heightOffset();
        double rz = z;
        float rotY = 0.0f;

        switch (def.motion()) {
            case GROUNDED_STATIC -> {
                float breathe = 1.0f + (float) Math.sin(timeSec * 4.2f) * 0.035f;
                scale *= breathe;
                rotY = (float) Math.sin(timeSec * 0.9f) * 0.15f;
            }
            case GROUNDED_SPIN -> rotY = timeSec * 1.1f;
            case FLOAT_BOB -> {
                ry += Math.sin(timeSec * 3.0f) * 0.18;
                rotY = timeSec * 0.75f;
            }
            case FLOAT_SPIN -> {
                ry += Math.sin(timeSec * 2.4f) * 0.15;
                rotY = timeSec * 1.8f;
            }
            case ORBIT_PLAYER -> {
                float ang = timeSec * 2.4f;
                rx += Math.cos(ang) * 1.10;
                rz += Math.sin(ang) * 1.10;
                ry += Math.sin(timeSec * 3.2f) * 0.14;
                rotY = -ang;
            }
            default -> {
                ry += Math.sin(timeSec * 2.5f) * 0.12;
                rotY = timeSec * 0.9f;
            }
        }

        int alpha = def.translucentGlow()
                ? clampByte(fade * 210.0f)
                : clampByte(fade * 255.0f);
        if (alpha <= 6) return;

        renderMeshAt(poseStack, collector, camPos, loaded, def, rx, ry, rz, rotY, 0.0f, scale, alpha);
    }

    /**
     * Renders a player-attached 3D SkillObj using the live player position & facing yaw:
     * - {@code BEHIND_PLAYER}: stands directly behind the active character's upper back (Raiden's Chakra Desiderata!)
     * - {@code FOLLOW_SHOULDER}: hovers beside the active character's right shoulder (Escoffier's Cooking Mek!)
     */
    public static void renderAttachedToPlayer(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                              SkillObjRegistry.SkillObjDef def,
                                              double px, double py, double pz,
                                              float yawRad, int remainingTicks, float timeSec) {
        if (def == null || remainingTicks <= 0) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get(def.id());
        if (loaded == null) return;

        float fade = Math.min(1.0f, remainingTicks / 16.0f);
        float scale = def.scaleMul() * (0.72f + 0.28f * fade);
        double fwdX = Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rx = px;
        double ry = py + def.heightOffset();
        double rz = pz;
        float rotY = yawRad;

        if (def.motion() == SkillObjRegistry.MotionStyle.BEHIND_PLAYER) {
            // Directly behind the player's upper back, aligned flat to their shoulders!
            rx -= fwdX * 0.68;
            rz -= fwdZ * 0.68;
            ry += Math.sin(timeSec * 2.4f) * 0.045;
            rotY = yawRad;
        } else {
            // Hovering gracefully near the player's right/upper shoulder (Escoffier Cooking Mek!)
            double rightX = -Math.cos(yawRad);
            double rightZ = Math.sin(yawRad);
            rx += rightX * 0.92 - fwdX * 0.25;
            rz += rightZ * 0.92 - fwdZ * 0.25;
            ry += Math.sin(timeSec * 3.1f) * 0.13;
            rotY = yawRad + timeSec * 0.65f;
        }

        int alpha = def.translucentGlow()
                ? clampByte(fade * 210.0f)
                : clampByte(fade * 255.0f);
        if (alpha <= 6) return;

        renderMeshAt(poseStack, collector, camPos, loaded, def, rx, ry, rz, rotY, 0.0f, scale, alpha);
    }

    private static final Identifier TORNADO_ANEMO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado.png");
    private static final Identifier TORNADO_CRYO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_cryo.png");
    private static final Identifier TORNADO_PYRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_pyro.png");
    private static final Identifier TORNADO_HYDRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_hydro.png");
    private static final Identifier TORNADO_ELECTRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_electro.png");
    private static final Identifier TORNADO_GEO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_geo.png");
    private static final Identifier TORNADO_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/anemo_mc_tornado_abyss.png");
    private static final Identifier RIMEGRASS_THORN_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/rimegrass_thorn.png");
    private static final Identifier RIMEGRASS_THORN_ELECTRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/rimegrass_thorn_electro.png");

    /**
     * Renders Anemo Traveler's towering 3D Blender-sculpted Gust Surge Tornado funnel
     * using the exact elemental baked texture (Base Anemo, Cryo, Pyro, Hydro, or Electro)!
     */
    public static void renderAnemoTornado(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                          double x, double y, double z,
                                          Element absorbedEl, int remainingTicks, int maxTicks, float timeSec) {
        if (remainingTicks <= 0) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get("anemo_mc_tornado");
        if (loaded == null) return;

        float elapsed = Math.max(0.0f, maxTicks - remainingTicks);
        float growIn = Math.min(1.0f, elapsed / 7.0f);
        float easeIn = 1.0f - (1.0f - growIn) * (1.0f - growIn);
        float fadeOut = Math.min(1.0f, remainingTicks / 16.0f);
        float env = easeIn * fadeOut;
        if (env <= 0.02f) return;

        Identifier tex = switch (absorbedEl == null ? Element.ANEMO : absorbedEl) {
            case CRYO -> TORNADO_CRYO_TEX;
            case PYRO -> TORNADO_PYRO_TEX;
            case HYDRO -> TORNADO_HYDRO_TEX;
            case ELECTRO -> TORNADO_ELECTRO_TEX;
            case GEO -> TORNADO_GEO_TEX;
            case ABYSS -> TORNADO_ABYSS_TEX;
            default -> TORNADO_ANEMO_TEX;
        };

        float scaleXZ = (0.35f + 0.65f * easeIn) * (0.68f + 0.32f * fadeOut);
        float scaleY = (0.45f + 0.55f * easeIn) * (0.80f + 0.20f * fadeOut);
        float rotY = timeSec * 5.8f;
        int alpha = clampByte(env * 218.0f);

        Genshin3DWeaponData mesh = loaded.mesh();
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        Matrix4f rotMat = new Matrix4f().rotateY(rotY);
        poseStack.mulPose(rotMat);
        poseStack.scale(scaleXZ, scaleY, scaleXZ);

        RenderType rt = Genshin3DCharacterLayer.getGenshinVfxRenderType(tex);
        final float[] posArr = mesh.pos;
        final float[] normArr = mesh.norm;
        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;
        final int fullBright = 0x00F000F0;
        final int overlay = OverlayTexture.NO_OVERLAY;

        collector.submitCustomGeometry(poseStack, rt, (pose, consumer) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 1], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 1f, 1f, 1f, alpha, overlay, fullBright);
            }
        });
        poseStack.popPose();
    }

    /**
     * Renders our Blender-sculpted 3D Rimegrass curling frost-thorn vine cluster
     * (in Frost Cyan-Mint for Rimequod/Rimeline, or Electro-Violet when Galvanized!).
     */
    public static void renderRimegrassThornCluster(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                   double x, double y, double z,
                                                   float rotY, float scaleMul, boolean galvanized,
                                                   int remainingTicks, int maxTicks, float timeSec) {
        if (remainingTicks <= 0) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get("rimegrass_thorn");
        if (loaded == null) return;

        float elapsed = Math.max(0.0f, maxTicks - remainingTicks);
        float grow = Math.min(1.0f, elapsed / 8.0f);
        float ease = 1.0f - (1.0f - grow) * (1.0f - grow);
        float fade = Math.min(1.0f, remainingTicks / 16.0f);
        float env = ease * fade;
        if (env <= 0.02f) return;

        float pulse = 1.0f + (float) Math.sin(timeSec * 3.8f + rotY) * 0.045f;
        float scale = scaleMul * (0.35f + 0.65f * ease) * (0.72f + 0.28f * fade) * pulse;
        int alpha = clampByte(env * 242.0f);

        Identifier tex = galvanized ? RIMEGRASS_THORN_ELECTRO_TEX : RIMEGRASS_THORN_TEX;
        Genshin3DWeaponData mesh = loaded.mesh();

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        Matrix4f rotMat = new Matrix4f().rotateY(rotY);
        poseStack.mulPose(rotMat);
        poseStack.scale(scale, scale, scale);

        RenderType rt = Genshin3DCharacterLayer.getGenshinVfxRenderType(tex);
        final float[] posArr = mesh.pos;
        final float[] normArr = mesh.norm;
        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;
        final int fullBright = 0x00F000F0;
        final int overlay = OverlayTexture.NO_OVERLAY;

        collector.submitCustomGeometry(poseStack, rt, (pose, consumer) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 1], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 1f, 1f, 1f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 1f, 1f, 1f, alpha, overlay, fullBright);
            }
        });
        poseStack.popPose();
    }

    /**
     * Renders one of Kaeya's Blender-sculpted 3D Glacial Waltz Cryo kite icicles oriented cleanly along its orbit tangent!
     */
    public static void renderKaeyaIcicle(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                         double x, double y, double z,
                                         float orbitAngleRad, int remainingTicks, float timeSec) {
        if (remainingTicks <= 0) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get("kaeya_icicle");
        if (loaded == null) return;

        float fade = Math.min(1.0f, remainingTicks / 16.0f);
        float scale = 0.92f * (0.65f + 0.35f * fade);
        float bob = (float) Math.sin(timeSec * 5.2f + orbitAngleRad * 2.0f) * 0.06f;
        int alpha = clampByte(fade * 245.0f);
        if (alpha <= 6) return;

        Genshin3DWeaponData mesh = loaded.mesh();
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y + bob - camPos.y, z - camPos.z);
        // Align icicle leading tip tangentially forward along orbit direction with subtle crystalline bank tilt!
        Matrix4f rotMat = new Matrix4f()
                .rotateY(-orbitAngleRad)
                .rotateZ(0.16f * (float) Math.sin(timeSec * 4.0f + orbitAngleRad))
                .rotateX(0.10f);
        poseStack.mulPose(rotMat);
        poseStack.scale(scale, scale, scale);

        RenderType rt = alpha < 240
                ? Genshin3DCharacterLayer.getGenshinVfxRenderType(loaded.textureId())
                : Genshin3DCharacterLayer.getGenshinCelRenderType(loaded.textureId());

        final float[] posArr = mesh.pos;
        final float[] normArr = mesh.norm;
        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;
        final int fullBright = 0x00F000F0;
        final int overlay = OverlayTexture.NO_OVERLAY;

        collector.submitCustomGeometry(poseStack, rt, (pose, consumer) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb], 0.94f, 0.99f, 1.0f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 1], 0.94f, 0.99f, 1.0f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 0.94f, 0.99f, 1.0f, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, idxArr[tb + 2], 0.94f, 0.99f, 1.0f, alpha, overlay, fullBright);
            }
        });
        poseStack.popPose();
    }

    /** Renders any registered 3D SkillObj by ID at an explicit world position with rotation, tilt, scale, and alpha! */
    public static void renderNamedAt(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                     String objId, double x, double y, double z,
                                     float rotY, float tiltX, float scaleMul, int alpha) {
        SkillObjRegistry.SkillObjDef def = SkillObjRegistry.byId(objId);
        if (def == null) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get(objId);
        if (loaded == null) return;
        renderMeshAt(poseStack, collector, camPos, loaded, def, x, y, z, rotY, tiltX, def.scaleMul() * scaleMul, alpha);
    }

    /** Renders any registered 3D SkillObj by ID with explicit custom RGB tint (e.g., fully blue translucent Kokomi Medusa!). */
    public static void renderNamedTintedAt(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                           String objId, double x, double y, double z,
                                           float rotY, float tiltX, float scaleMul, int tintRgb, int alpha) {
        SkillObjRegistry.SkillObjDef def = SkillObjRegistry.byId(objId);
        if (def == null) return;
        Genshin3DSkillObjLoader.LoadedSkillObj loaded = Genshin3DSkillObjLoader.get(objId);
        if (loaded == null) return;
        SkillObjRegistry.SkillObjDef custom = new SkillObjRegistry.SkillObjDef(
                def.index(), def.id(), def.characterId(), def.motion(), alpha < 245,
                tintRgb, def.defaultDurationSec(), def.heightOffset(), def.scaleMul());
        renderMeshAt(poseStack, collector, camPos, loaded, custom, x, y, z, rotY, tiltX, def.scaleMul() * scaleMul, alpha);
    }

    private static void renderMeshAt(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                     Genshin3DSkillObjLoader.LoadedSkillObj loaded,
                                     SkillObjRegistry.SkillObjDef def,
                                     double x, double y, double z,
                                     float rotY, float tiltX, float scale, int alpha) {
        Genshin3DWeaponData mesh = loaded.mesh();
        int tint = def.tintRgb();
        float tintR = ((tint >> 16) & 0xFF) / 255.0f;
        float tintG = ((tint >> 8) & 0xFF) / 255.0f;
        float tintB = (tint & 0xFF) / 255.0f;

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        if (Math.abs(rotY) > 1e-4f || Math.abs(tiltX) > 1e-4f) {
            Matrix4f rotMat = new Matrix4f();
            if (Math.abs(rotY) > 1e-4f) rotMat.rotateY(rotY);
            if (Math.abs(tiltX) > 1e-4f) rotMat.rotateX(tiltX);
            poseStack.mulPose(rotMat);
        }
        if (Math.abs(scale - 1.0f) > 1e-4f) {
            poseStack.scale(scale, scale, scale);
        }

        RenderType rt = (def.translucentGlow() || alpha < 250)
                ? Genshin3DCharacterLayer.getGenshinVfxRenderType(loaded.textureId())
                : Genshin3DCharacterLayer.getGenshinCelRenderType(loaded.textureId());

        final float[] posArr = mesh.pos;
        final float[] normArr = mesh.norm;
        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;
        final int fullBright = 0x00F000F0;
        final int overlay = OverlayTexture.NO_OVERLAY;

        collector.submitCustomGeometry(poseStack, rt, (pose, consumer) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                int i0 = idxArr[tb];
                int i1 = idxArr[tb + 1];
                int i2 = idxArr[tb + 2];
                emit(consumer, pose, posArr, normArr, uvArr, i0, tintR, tintG, tintB, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, i1, tintR, tintG, tintB, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, i2, tintR, tintG, tintB, alpha, overlay, fullBright);
                emit(consumer, pose, posArr, normArr, uvArr, i2, tintR, tintG, tintB, alpha, overlay, fullBright);
            }
        });

        poseStack.popPose();
    }

    private static void emit(VertexConsumer vc, PoseStack.Pose pose,
                             float[] pos, float[] norm, float[] uv, int vi,
                             float tr, float tg, float tb, int alpha, int overlay, int packedLight) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        float nx = norm[p3];
        float ny = norm[p3 + 1];
        float nz = norm[p3 + 2];
        // Clean anime 2-tone cel shading matching character & weapon shaders
        float ndotl = nx * KEY_LX + ny * KEY_LY + nz * KEY_LZ;
        float s = smoothstep(-0.18f, 0.25f, ndotl);
        int cr = clampByte((0.86f + 0.14f * s) * tr * 255.0f);
        int cg = clampByte((0.86f + 0.14f * s) * tg * 255.0f);
        int cb = clampByte((0.90f + 0.10f * s) * tb * 255.0f);

        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(cr, cg, cb, alpha)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, nx, ny, nz);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - e0) / (e1 - e0)));
        return t * t * (3.0f - 2.0f * t);
    }

    private static int clampByte(float v) {
        int i = Math.round(v);
        return i < 0 ? 0 : Math.min(255, i);
    }
}
