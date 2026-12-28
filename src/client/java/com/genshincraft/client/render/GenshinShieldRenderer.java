package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.element.ShieldVisualStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Renders authentic Genshin Impact 3D character shields & element-colored Crystallize shields
 * with true per-vertex view-angle Fresnel edge-glow (crystal clear interior, luminous silhouette rim)
 * and character-specific sculpted 3D geometry & orbiting ornaments!
 * Automatically softens alpha in 1st-person so player visibility is never obstructed.
 */
public final class GenshinShieldRenderer {
    private static final Identifier SOLID_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");
    private static final Identifier GLOW_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/bloom_glow.png");
    private static final int FULL_BRIGHT = 0x00F000F0;

    private GenshinShieldRenderer() {}

    public static void renderActiveShield(PoseStack poseStack, SubmitNodeCollector collector,
                                          CameraRenderState camera, Vec3 camPos,
                                          double px, double py, double pz,
                                          float playerYawRad, boolean firstPerson,
                                          String shieldOwnerCharId, Element shieldElement,
                                          float hpRatio, float timeSec) {
        if (hpRatio <= 0.005f) return;
        ShieldVisualStyle style = ShieldVisualStyle.forShield(shieldOwnerCharId, shieldElement);
        int rgb = ShieldVisualStyle.primaryRgbFor(shieldOwnerCharId, shieldElement);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        // Soften opacity in first-person so crosshair & world view remain clean and unobstructed
        float fpScale = firstPerson ? 0.26f : 1.0f;
        // Subtle warning flicker when shield HP drops below 20%
        float lowPulse = hpRatio < 0.20f ? (0.65f + 0.35f * (float) Math.sin(timeSec * 18.0f)) : 1.0f;
        float alphaMul = fpScale * lowPulse;

        double cy = py + 1.02;
        Vec3 viewToCenter = new Vec3(px - camPos.x, cy - camPos.y, pz - camPos.z);
        Vec3 viewDir = viewToCenter.lengthSqr() > 1e-6 ? viewToCenter.normalize().scale(-1.0) : new Vec3(0, 0, 1);

        switch (style) {
            case CRYSTALLIZE_SPHERE -> renderCrystallizeShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, r, g, b, alphaMul, timeSec);
            case ZHONGLI_JADE -> renderZhongliJadeShield(poseStack, collector, camPos, viewDir, px, py, pz, alphaMul, timeSec);
            case INEFFA_OPTICAL -> renderIneffaOpticalShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case CITLALI_OPAL -> renderCitlaliOpalShield(poseStack, collector, camera, camPos, viewDir, px, py, pz, playerYawRad, alphaMul, timeSec);
            case LAYLA_SLUMBER -> renderLaylaSlumberShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case DIONA_CAT -> renderDionaCatShield(poseStack, collector, camera, camPos, viewDir, px, py, pz, playerYawRad, alphaMul, timeSec, false);
            case KIRARA_NEKOMATA -> renderDionaCatShield(poseStack, collector, camera, camPos, viewDir, px, py, pz, playerYawRad, alphaMul, timeSec, true);
            case NOELLE_BREASTPLATE -> renderNoelleBreastplate(poseStack, collector, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case NICOLE_WINGS -> renderNicoleWingShield(poseStack, collector, camera, camPos, px, py, pz, playerYawRad, alphaMul, timeSec);
            case BEIDOU_SERPENT -> renderBeidouSerpentShield(poseStack, collector, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case YANFEI_DIAMOND -> renderYanfeiDiamondShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case THOMA_BLAZING -> renderThomaOrXinyanShield(poseStack, collector, camPos, viewDir, px, cy, pz, r, g, b, alphaMul, timeSec, true);
            case XINYAN_ROCK -> renderThomaOrXinyanShield(poseStack, collector, camPos, viewDir, px, cy, pz, r, g, b, alphaMul, timeSec, false);
            case BAIZHU_SEAMLESS -> renderBaizhuSeamlessShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case LANYAN_SWALLOW -> renderLanYanSwallowShield(poseStack, collector, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case DAHLIA_FAVONIUS -> renderDahliaShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case SIGEWINNE_BUBBLE -> renderSigewinneBubbleShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case COLUMBINA_LUNAR -> renderColumbinaLunarShield(poseStack, collector, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case VALERIY_RELAY -> renderValeriyRelayShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case DANICA_TEMPEST -> renderDanicaTempestShield(poseStack, collector, camera, camPos, viewDir, px, cy, pz, alphaMul, timeSec);
            case REGAL_ELEMENTAL -> renderRegalElementalShield(poseStack, collector, camPos, viewDir, px, cy, pz, r, g, b, alphaMul, timeSec);
        }
    }

    // =========================================================================
    // 1. CRYSTALLIZE ELEMENTAL SHIELD (Smooth Fresnel bubble tinted by Element!)
    // =========================================================================
    private static void renderCrystallizeShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                int r, int g, int b, float aMul, float t) {
        float pulse = 1.0f + 0.015f * (float) Math.sin(t * 3.2f);
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.16f * pulse, 20, 14,
                r, g, b, Math.min(255, r + 65), Math.min(255, g + 65), Math.min(255, b + 65),
                0.07f * aMul, 0.72f * aMul, 2.3f);
        // Drifting elemental sparkles rising inside the Crystallize bubble
        for (int i = 0; i < 10; i++) {
            float phase = (t * 0.55f + i * 0.27f) % 1.0f;
            double ang = i * 2.39996 + t * 0.85;
            double rr = 0.75 + 0.25 * Math.sin(i * 1.7);
            double sy = y - 0.85 + phase * 1.75;
            int sa = clampByte(Math.sin(phase * Math.PI) * 210.0 * aMul);
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(ang) * rr, sy, z + Math.sin(ang) * rr,
                    0.075f, Math.min(255, r + 80), Math.min(255, g + 80), Math.min(255, b + 80), sa);
        }
    }

    // =========================================================================
    // 2. ZHONGLI JADE SHIELD (Vertical golden cylinder aura + 8 orbiting Geo rune slabs!)
    // =========================================================================
    private static void renderZhongliJadeShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                double x, double py, double z, float aMul, float t) {
        // Translucent warm amber-gold vertical cylinder (smooth top/bottom fade + Fresnel rim)
        ps.pushPose();
        ps.translate(x - camPos.x, py + 0.06 - camPos.y, z - camPos.z);
        RenderType rt = Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX);
        col.submitCustomGeometry(ps, rt, (pose, vc) -> {
            int segs = 24;
            int rows = 6;
            float rad = 0.88f;
            float height = 1.98f;
            for (int rIdx = 0; rIdx < rows; rIdx++) {
                float v0 = (float) rIdx / rows;
                float v1 = (float) (rIdx + 1) / rows;
                float y0 = v0 * height;
                float y1 = v1 * height;
                float fade0 = (float) Math.sin(v0 * Math.PI);
                float fade1 = (float) Math.sin(v1 * Math.PI);
                for (int s = 0; s < segs; s++) {
                    double a0 = (Math.PI * 2.0 * s) / segs;
                    double a1 = (Math.PI * 2.0 * (s + 1)) / segs;
                    float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                    float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    float f0 = fresnelFactor(c0, 0f, s0, viewDir, 1.8f);
                    float f1 = fresnelFactor(c1, 0f, s1, viewDir, 1.8f);
                    int al0 = clampByte((0.12f + 0.42f * f0) * fade0 * aMul * 255f);
                    int al1 = clampByte((0.12f + 0.42f * f1) * fade0 * aMul * 255f);
                    int al2 = clampByte((0.12f + 0.42f * f1) * fade1 * aMul * 255f);
                    int al3 = clampByte((0.12f + 0.42f * f0) * fade1 * aMul * 255f);
                    emitFresnelQuad(vc, pose,
                            c0 * rad, y0, s0 * rad, 255, 212, 102, al0,
                            c1 * rad, y0, s1 * rad, 255, 212, 102, al1,
                            c1 * rad, y1, s1 * rad, 255, 224, 130, al2,
                            c0 * rad, y1, s0 * rad, 255, 224, 130, al3);
                }
            }
            // 8 Iconic Floating Bronze-Gold Liyue Geo Rune Slabs orbiting around cylinder!
            for (int i = 0; i < 8; i++) {
                boolean upper = (i % 2 == 0);
                double ang = (Math.PI * 2.0 * i) / 8.0 + t * 0.55;
                float slabR = 0.96f;
                float sy = (upper ? 1.48f : 0.62f) + (float) Math.sin(t * 2.4f + i) * 0.06f;
                float sx = (float) (Math.cos(ang) * slabR);
                float sz = (float) (Math.sin(ang) * slabR);
                float tx = (float) (-Math.sin(ang));
                float tz = (float) (Math.cos(ang));
                float hw = 0.14f, hh = 0.075f;
                int darkA = clampByte(225f * aMul);
                int goldA = clampByte(245f * aMul);
                // Dark bronze outer slab
                emitDoubleQuad(vc, pose,
                        sx - tx * hw, sy - hh, sz - tz * hw,
                        sx + tx * hw, sy - hh, sz + tz * hw,
                        sx + tx * hw, sy + hh, sz + tz * hw,
                        sx - tx * hw, sy + hh, sz - tz * hw,
                        88, 52, 18, darkA);
                // Luminous amber rune core inset
                float iw = hw * 0.68f, ih = hh * 0.56f;
                float ox = (float) Math.cos(ang) * 0.014f, oz = (float) Math.sin(ang) * 0.014f;
                emitDoubleQuad(vc, pose,
                        sx + ox - tx * iw, sy - ih, sz + oz - tz * iw,
                        sx + ox + tx * iw, sy - ih, sz + oz + tz * iw,
                        sx + ox + tx * iw, sy + ih, sz + oz + tz * iw,
                        sx + ox - tx * iw, sy + ih, sz + oz - tz * iw,
                        255, 212, 72, goldA);
            }
        });
        ps.popPose();
    }

    // =========================================================================
    // 3. INEFFA OPTICAL FLOW SHIELD (Violet sphere + rotating magenta-violet gyro rings!)
    // =========================================================================
    private static void renderIneffaOpticalShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                  Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                  float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f, 20, 14,
                148, 92, 245, 232, 165, 255, 0.05f * aMul, 0.56f * aMul, 2.4f);
        // Equatorial glowing neon-magenta holographic ring + 2 tilted gyro rings
        renderTiltedRing(ps, col, camPos, x, y, z, 1.21f, 0.032f, 32, 0.0f, 0.0f, t * 1.4f, 238, 130, 255, clampByte(225f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.022f, 32, 0.52f, t * 0.8f, t * 1.8f, 170, 155, 255, clampByte(165f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.022f, 32, -0.58f, -t * 0.7f, -t * 1.5f, 190, 135, 255, clampByte(150f * aMul));
        // Holographic circuit pips orbiting equator
        for (int i = 0; i < 6; i++) {
            double a = t * 1.5 + i * (Math.PI / 3.0);
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(a) * 1.22, y, z + Math.sin(a) * 1.22,
                    0.10f, 255, 165, 255, clampByte(235f * aMul));
        }
    }

    // =========================================================================
    // 4. CITLALI OPAL SHIELD (Sculpted cat/owl-eared scalloped shell + pastel 4-pt Night-Wind stars!)
    // =========================================================================
    private static void renderCitlaliOpalShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                Vec3 camPos, Vec3 viewDir, double x, double py, double z,
                                                float yawRad, float aMul, float t) {
        double cy = py + 1.04;
        // Sculpted owl/cat-eared scalloped dome shell (flares into 2 ears at top & scalloped wings at bottom!)
        renderDeformedEarShield(ps, col, camPos, viewDir, x, cy, z, yawRad, 1.18f, true,
                72, 165, 255, 165, 128, 255, 145, 240, 255, aMul);
        // Floating 4-point pastel pink & cyan Night-Wind stars around Citlali's Opal Shield!
        for (int i = 0; i < 8; i++) {
            double ang = t * 0.75 + i * (Math.PI * 2.0 / 8.0);
            double sy = cy - 0.35 + ((i % 4) * 0.28) + Math.sin(t * 2.8 + i) * 0.08;
            boolean pink = (i % 2 == 0);
            renderFourPointStar(ps, col, cam, camPos,
                    x + Math.cos(ang) * 1.08, sy, z + Math.sin(ang) * 1.08,
                    pink ? 0.14f : 0.10f,
                    pink ? 255 : 135, pink ? 165 : 235, 255, clampByte(235f * aMul));
        }
    }

    // =========================================================================
    // 5. LAYLA CURTAIN OF SLUMBER (Sapphire starry bubble + 4 glowing Night Stars + bottom clouds!)
    // =========================================================================
    private static void renderLaylaSlumberShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                 Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                 float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.20f, 22, 14,
                48, 108, 235, 175, 228, 255, 0.08f * aMul, 0.78f * aMul, 2.2f);
        // 4 Bright Glowing 4-Point Diamond Night Stars orbiting around Curtain of Slumber!
        for (int i = 0; i < 4; i++) {
            double ang = t * 1.15 + i * (Math.PI * 0.5);
            double sy = y + 0.18 + Math.sin(t * 2.2 + i * 1.5) * 0.32;
            renderFourPointStar(ps, col, cam, camPos,
                    x + Math.cos(ang) * 1.16, sy, z + Math.sin(ang) * 1.16,
                    0.20f, 215, 245, 255, clampByte(245f * aMul));
        }
        // Soft frosty crescent cloud ring cradling the bottom of the snowglobe!
        renderTiltedRing(ps, col, camPos, x, y - 0.72, z, 0.88f, 0.20f, 20, 0.0f, 0.0f, t * 0.45f,
                165, 215, 255, clampByte(135f * aMul));
        for (int i = 0; i < 12; i++) {
            double ang = i * 2.1 + t * 0.4;
            double rr = 0.55 + (i % 3) * 0.25;
            double sy = y - 0.78 + (i % 4) * 0.45 + Math.sin(t * 2.0 + i) * 0.06;
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(ang) * rr, sy, z + Math.sin(ang) * rr,
                    0.065f, 200, 238, 255, clampByte(190f * aMul));
        }
    }

    // =========================================================================
    // 6. DIONA ICY PAWS & KIRARA NEKOMATA (Cat-Head Silhouette with 2 pointed ears + paw prints!)
    // =========================================================================
    private static void renderDionaCatShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                             Vec3 camPos, Vec3 viewDir, double x, double py, double z,
                                             float yawRad, float aMul, float t, boolean kiraraGreen) {
        double cy = py + 1.00;
        if (kiraraGreen) {
            renderDeformedEarShield(ps, col, camPos, viewDir, x, cy, z, yawRad, 1.14f, false,
                    72, 225, 96, 118, 248, 128, 205, 255, 195, aMul);
        } else {
            renderDeformedEarShield(ps, col, camPos, viewDir, x, cy, z, yawRad, 1.14f, false,
                    148, 222, 255, 195, 240, 255, 238, 252, 255, aMul);
        }
        // 3 Orbiting Cat-Paw cluster orbs (1 main pad + 3 tiny toe beans!)
        for (int i = 0; i < 3; i++) {
            double ang = t * 1.1 + i * (Math.PI * 2.0 / 3.0);
            double px2 = x + Math.cos(ang) * 0.96;
            double py2 = cy - 0.28 + i * 0.28 + Math.sin(t * 2.5 + i) * 0.09;
            double pz2 = z + Math.sin(ang) * 0.96;
            int pr = kiraraGreen ? 155 : 225, pg = kiraraGreen ? 255 : 246, pb = kiraraGreen ? 165 : 255;
            renderSparkBillboard(ps, col, cam, camPos, px2, py2, pz2, 0.14f, pr, pg, pb, clampByte(225f * aMul));
            renderSparkBillboard(ps, col, cam, camPos, px2 + 0.06, py2 + 0.10, pz2, 0.055f, pr, pg, pb, clampByte(210f * aMul));
            renderSparkBillboard(ps, col, cam, camPos, px2 - 0.06, py2 + 0.10, pz2, 0.055f, pr, pg, pb, clampByte(210f * aMul));
            renderSparkBillboard(ps, col, cam, camPos, px2, py2 + 0.13, pz2, 0.055f, pr, pg, pb, clampByte(210f * aMul));
        }
    }

    // =========================================================================
    // 7. NOELLE BREASTPLATE (Golden faceted Geo polyhedron + crisp wireframe + floating triangles!)
    // =========================================================================
    private static void renderNoelleBreastplate(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                double x, double y, double z, float aMul, float t) {
        // Low-poly faceted golden crystal dome (8x5 faceted geodesic)
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f, 8, 5,
                245, 192, 68, 255, 240, 150, 0.06f * aMul, 0.54f * aMul, 1.9f);
        // Crisp glowing golden hexagonal wireframe bands + floating Geo triangle crystal plates!
        renderTiltedRing(ps, col, camPos, x, y, z, 1.21f, 0.026f, 6, 0.0f, 0.0f, t * 0.55f, 255, 232, 128, clampByte(230f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.21f, 0.024f, 6, 1.05f, t * 0.4f, -t * 0.45f, 255, 224, 110, clampByte(205f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.21f, 0.024f, 6, -1.05f, -t * 0.4f, t * 0.35f, 255, 224, 110, clampByte(205f * aMul));

        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            int triA = clampByte(215f * aMul);
            for (int i = 0; i < 6; i++) {
                double ang = t * 0.85 + i * (Math.PI / 3.0);
                float rr = 1.24f;
                float cyOff = (i % 2 == 0 ? 0.38f : -0.32f) + (float) Math.sin(t * 2.2f + i) * 0.08f;
                float cx = (float) (Math.cos(ang) * rr);
                float cz = (float) (Math.sin(ang) * rr);
                float tx = (float) (-Math.sin(ang)) * 0.22f;
                float tz = (float) (Math.cos(ang)) * 0.22f;
                emitDoubleQuad(vc, pose,
                        cx - tx, cyOff - 0.16f, cz - tz,
                        cx + tx, cyOff - 0.16f, cz + tz,
                        cx, cyOff + 0.22f, cz,
                        cx, cyOff + 0.22f, cz,
                        255, 222, 108, triA);
            }
        });
        ps.popPose();
    }

    // =========================================================================
    // 8. NICOLE HEXEREI FIERY WING SHIELD (Twin graceful glowing rose-gold/crimson flame wings!)
    // =========================================================================
    private static void renderNicoleWingShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                               Vec3 camPos, double x, double py, double z,
                                               float yawRad, float aMul, float t) {
        double cy = py + 1.02;
        double rightX = Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double fwdX = Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);

        ps.pushPose();
        ps.translate(x - camPos.x, cy - camPos.y, z - camPos.z);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            int segs = 14;
            for (int side : new int[]{-1, 1}) {
                float flap = 0.06f * (float) Math.sin(t * 3.0f + side);
                for (int i = 0; i < segs; i++) {
                    float u0 = (float) i / segs;
                    float u1 = (float) (i + 1) / segs;
                    double a0 = -1.25 + u0 * 2.50;
                    double a1 = -1.25 + u1 * 2.50;
                    float w0 = 0.22f * (float) Math.sin(u0 * Math.PI);
                    float w1 = 0.22f * (float) Math.sin(u1 * Math.PI);

                    float rOuter0 = 1.06f + 0.18f * (float) Math.cos(a0) + flap;
                    float rOuter1 = 1.06f + 0.18f * (float) Math.cos(a1) + flap;
                    float rInner0 = Math.max(0.55f, rOuter0 - w0);
                    float rInner1 = Math.max(0.55f, rOuter1 - w1);

                    float y0 = (float) Math.sin(a0) * 1.12f;
                    float y1 = (float) Math.sin(a1) * 1.12f;
                    float zCurve0 = -0.25f * (float) Math.cos(a0 * 1.2);
                    float zCurve1 = -0.25f * (float) Math.cos(a1 * 1.2);

                    float ox0 = (float) (rightX * side * rOuter0 + fwdX * zCurve0);
                    float oz0 = (float) (rightZ * side * rOuter0 + fwdZ * zCurve0);
                    float ix0 = (float) (rightX * side * rInner0 + fwdX * (zCurve0 + 0.08f));
                    float iz0 = (float) (rightZ * side * rInner0 + fwdZ * (zCurve0 + 0.08f));

                    float ox1 = (float) (rightX * side * rOuter1 + fwdX * zCurve1);
                    float oz1 = (float) (rightZ * side * rOuter1 + fwdZ * zCurve1);
                    float ix1 = (float) (rightX * side * rInner1 + fwdX * (zCurve1 + 0.08f));
                    float iz1 = (float) (rightZ * side * rInner1 + fwdZ * (zCurve1 + 0.08f));

                    int outA = clampByte(Math.sin(u0 * Math.PI) * 235f * aMul);
                    int inA = clampByte(Math.sin(u0 * Math.PI) * 115f * aMul);
                    emitFresnelQuad(vc, pose,
                            ix0, y0, iz0, 255, 118, 92, inA,
                            ox0, y0, oz0, 255, 224, 152, outA,
                            ox1, y1, oz1, 255, 224, 152, outA,
                            ix1, y1, iz1, 255, 118, 92, inA);
                }
            }
        });
        ps.popPose();
        // Rising fiery rose-gold embers
        for (int i = 0; i < 8; i++) {
            float phase = (t * 0.7f + i * 0.23f) % 1.0f;
            int side = (i % 2 == 0) ? 1 : -1;
            double sx = x + rightX * side * (0.95 + 0.2 * Math.sin(i * 1.9));
            double sz = z + rightZ * side * (0.95 + 0.2 * Math.sin(i * 1.9));
            double sy = py + 0.25 + phase * 1.85;
            renderFourPointStar(ps, col, cam, camPos, sx, sy, sz, 0.11f,
                    255, 210, 145, clampByte(Math.sin(phase * Math.PI) * 230f * aMul));
        }
    }

    // =========================================================================
    // 9. BEIDOU STORMBREAKER SHIELD (Crackling violet sphere + jagged lightning & coiling serpent!)
    // =========================================================================
    private static void renderBeidouSerpentShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                  double x, double y, double z, float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f, 18, 12,
                132, 62, 245, 226, 178, 255, 0.06f * aMul, 0.68f * aMul, 2.3f);
        // Two jagged Electro lightning rings + coiling spectral serpent ribbon!
        renderJaggedLightningRing(ps, col, camPos, x, y, z, 1.22f, 0.35f, t * 2.8f, 225, 165, 255, clampByte(235f * aMul));
        renderJaggedLightningRing(ps, col, camPos, x, y, z, 1.22f, -0.55f, -t * 2.3f + 1.5f, 175, 95, 255, clampByte(200f * aMul));
    }

    // =========================================================================
    // 10. YANFEI C4 BRILLIANCE DIAMOND SHIELD (Fiery octahedral diamond + orbiting Scarlet Seals!)
    // =========================================================================
    private static void renderYanfeiDiamondShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                  Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                  float aMul, float t) {
        // Crisp 4-sided octahedral diamond prism (exactly matching Yanfei's iconic diamond shield!)
        renderOctahedronShield(ps, col, camPos, viewDir, x, y, z, 1.32f, 1.38f, t * 0.32f,
                255, 88, 42, 255, 198, 108, aMul);
        // 3 Orbiting glowing Scarlet Seal diamonds!
        for (int i = 0; i < 3; i++) {
            double a = t * 1.3 + i * (Math.PI * 2.0 / 3.0);
            renderFourPointStar(ps, col, cam, camPos,
                    x + Math.cos(a) * 1.05, y + 0.15 + Math.sin(t * 2.5 + i) * 0.18, z + Math.sin(a) * 1.05,
                    0.18f, 255, 155, 62, clampByte(245f * aMul));
        }
    }

    // =========================================================================
    // 11. THOMA BLAZING BARRIER & XINYAN ROCK SHIELD
    // =========================================================================
    private static void renderThomaOrXinyanShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                  double x, double y, double z,
                                                  int r, int g, int b, float aMul, float t, boolean thoma) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.15f, 18, 12,
                r, g, b, 255, 200, 120, 0.06f * aMul, 0.64f * aMul, 2.2f);
        float tilt = thoma ? 0.62f : 0.35f;
        renderTiltedRing(ps, col, camPos, x, y, z, 1.20f, 0.055f, 24, tilt, t * 0.7f, t * 2.2f, 255, 130, 52, clampByte(220f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.20f, 0.055f, 24, -tilt, -t * 0.7f, -t * 2.0f, 255, 205, 88, clampByte(195f * aMul));
    }

    // =========================================================================
    // 12. BAIZHU SEAMLESS SHIELD (Jade Dendro sphere + twin intertwined jade healing spirit ribbons!)
    // =========================================================================
    private static void renderBaizhuSeamlessShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                   Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                   float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.14f, 18, 12,
                72, 235, 148, 188, 255, 218, 0.05f * aMul, 0.58f * aMul, 2.4f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.18f, 0.048f, 28, 0.45f, t * 0.9f, t * 1.9f, 135, 255, 185, clampByte(225f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.18f, 0.040f, 28, -0.45f, t * 0.9f, -t * 1.6f, 225, 255, 235, clampByte(185f * aMul));
        for (int i = 0; i < 4; i++) {
            double a = t * 1.2 + i * (Math.PI * 0.5);
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(a) * 1.14, y + Math.sin(t * 2.4 + i) * 0.35, z + Math.sin(a) * 1.14,
                    0.09f, 155, 255, 185, clampByte(220f * aMul));
        }
    }

    // =========================================================================
    // 13. LAN YAN SWALLOW-WISP ANEMO SHIELD
    // =========================================================================
    private static void renderLanYanSwallowShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                  double x, double y, double z, float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.16f, 20, 12,
                78, 235, 198, 200, 255, 240, 0.05f * aMul, 0.62f * aMul, 2.3f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.052f, 28, 0.38f, t * 1.0f, t * 2.5f, 155, 255, 225, clampByte(220f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.036f, 28, -0.48f, -t * 0.8f, -t * 2.1f, 230, 255, 248, clampByte(190f * aMul));
    }

    // =========================================================================
    // 14. DAHLIA FAVONIAN FAVOR SHIELD
    // =========================================================================
    private static void renderDahliaShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                           Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                           float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.16f, 20, 12,
                72, 188, 255, 215, 245, 255, 0.06f * aMul, 0.64f * aMul, 2.3f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.20f, 0.032f, 28, 0.18f, 0.0f, t * 1.1f, 255, 226, 138, clampByte(220f * aMul));
        renderFourPointStar(ps, col, cam, camPos, x, y + 1.22, z, 0.22f, 255, 236, 155, clampByte(235f * aMul));
    }

    // =========================================================================
    // 15. SIGEWINNE BOLSTERING BUBBLE SHIELD
    // =========================================================================
    private static void renderSigewinneBubbleShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                    Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                    float aMul, float t) {
        float wob = 1.0f + 0.025f * (float) Math.sin(t * 4.2f);
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f * wob, 22, 14,
                118, 225, 255, 255, 192, 232, 0.06f * aMul, 0.72f * aMul, 2.1f);
        for (int i = 0; i < 6; i++) {
            double a = t * 0.9 + i * (Math.PI / 3.0);
            renderSparkBillboard(ps, col, cam, camPos,
                    x + Math.cos(a) * 1.16, y - 0.35 + (i % 3) * 0.38 + Math.sin(t * 3.0 + i) * 0.08, z + Math.sin(a) * 1.16,
                    0.11f, 255, 205, 240, clampByte(220f * aMul));
        }
    }

    // =========================================================================
    // 16. COLUMBINA RAINSEA LUNAR SHIELD
    // =========================================================================
    private static void renderColumbinaLunarShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                   double x, double y, double z, float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f, 22, 14,
                122, 215, 255, 235, 248, 255, 0.05f * aMul, 0.68f * aMul, 2.4f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.24f, 0.030f, 32, 0.42f, t * 0.6f, t * 1.2f, 232, 248, 255, clampByte(225f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.24f, 0.022f, 32, -0.42f, -t * 0.6f, -t * 1.0f, 165, 235, 255, clampByte(180f * aMul));
    }

    // =========================================================================
    // 17. REGAL ELEMENTAL SHIELDS (Candace, Yun Jin, Kaeya C4, Hydro Traveler)
    // =========================================================================
    private static void renderRegalElementalShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                   double x, double y, double z,
                                                   int r, int g, int b, float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.16f, 20, 12,
                r, g, b, Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60),
                0.06f * aMul, 0.66f * aMul, 2.2f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.20f, 0.036f, 24, 0.30f, t * 0.5f, t * 1.5f, 255, 230, 138, clampByte(210f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.20f, 0.028f, 24, -0.30f, -t * 0.5f, -t * 1.3f, r, g, b, clampByte(185f * aMul));
    }

    // =========================================================================
    // SHARED FRESNEL & SCULPTED GEOMETRY PRIMITIVES
    // =========================================================================

    private static float fresnelFactor(float nx, float ny, float nz, Vec3 viewDir, float power) {
        double ndotv = Math.abs(nx * viewDir.x + ny * viewDir.y + nz * viewDir.z);
        double rim = Math.max(0.0, 1.0 - ndotv);
        return (float) Math.pow(rim, power);
    }

    private static void renderFresnelSphere(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                            double x, double y, double z, float radius, int segs, int rings,
                                            int coreR, int coreG, int coreB, int rimR, int rimG, int rimB,
                                            float baseAlpha, float edgeAlpha, float fresnelPow) {
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            for (int ri = 0; ri < rings; ri++) {
                double p0 = -Math.PI * 0.5 + (Math.PI * ri) / rings;
                double p1 = -Math.PI * 0.5 + (Math.PI * (ri + 1)) / rings;
                float cp0 = (float) Math.cos(p0), sp0 = (float) Math.sin(p0);
                float cp1 = (float) Math.cos(p1), sp1 = (float) Math.sin(p1);
                for (int si = 0; si < segs; si++) {
                    double a0 = (Math.PI * 2.0 * si) / segs;
                    double a1 = (Math.PI * 2.0 * (si + 1)) / segs;
                    float ca0 = (float) Math.cos(a0), sa0 = (float) Math.sin(a0);
                    float ca1 = (float) Math.cos(a1), sa1 = (float) Math.sin(a1);

                    float nx0 = cp0 * ca0, ny0 = sp0, nz0 = cp0 * sa0;
                    float nx1 = cp0 * ca1, ny1 = sp0, nz1 = cp0 * sa1;
                    float nx2 = cp1 * ca1, ny2 = sp1, nz2 = cp1 * sa1;
                    float nx3 = cp1 * ca0, ny3 = sp1, nz3 = cp1 * sa0;

                    float f0 = fresnelFactor(nx0, ny0, nz0, viewDir, fresnelPow);
                    float f1 = fresnelFactor(nx1, ny1, nz1, viewDir, fresnelPow);
                    float f2 = fresnelFactor(nx2, ny2, nz2, viewDir, fresnelPow);
                    float f3 = fresnelFactor(nx3, ny3, nz3, viewDir, fresnelPow);

                    emitFresnelQuad(vc, pose,
                            nx0 * radius, ny0 * radius, nz0 * radius,
                            lerpByte(coreR, rimR, f0), lerpByte(coreG, rimG, f0), lerpByte(coreB, rimB, f0),
                            clampByte((baseAlpha + edgeAlpha * f0) * 255f),
                            nx1 * radius, ny1 * radius, nz1 * radius,
                            lerpByte(coreR, rimR, f1), lerpByte(coreG, rimG, f1), lerpByte(coreB, rimB, f1),
                            clampByte((baseAlpha + edgeAlpha * f1) * 255f),
                            nx2 * radius, ny2 * radius, nz2 * radius,
                            lerpByte(coreR, rimR, f2), lerpByte(coreG, rimG, f2), lerpByte(coreB, rimB, f2),
                            clampByte((baseAlpha + edgeAlpha * f2) * 255f),
                            nx3 * radius, ny3 * radius, nz3 * radius,
                            lerpByte(coreR, rimR, f3), lerpByte(coreG, rimG, f3), lerpByte(coreB, rimB, f3),
                            clampByte((baseAlpha + edgeAlpha * f3) * 255f));
                }
            }
        });
        ps.popPose();
    }

    /**
     * Sculpted Fresnel dome with 2 pointed cat/owl ears at the upper left/right shoulders
     * (and optional scalloped wing-flares at the bottom for Citlali's Opal Shield!).
     */
    private static void renderDeformedEarShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                                double x, double y, double z, float yawRad, float baseRad,
                                                boolean citlaliScallops,
                                                int coreR, int coreG, int coreB,
                                                int midR, int midG, int midB,
                                                int rimR, int rimG, int rimB, float aMul) {
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            int segs = 28;
            int rings = 16;
            for (int ri = 0; ri < rings; ri++) {
                double p0 = -Math.PI * 0.44 + (Math.PI * 0.90 * ri) / rings;
                double p1 = -Math.PI * 0.44 + (Math.PI * 0.90 * (ri + 1)) / rings;
                for (int si = 0; si < segs; si++) {
                    double a0 = (Math.PI * 2.0 * si) / segs;
                    double a1 = (Math.PI * 2.0 * (si + 1)) / segs;

                    float[] v0 = evalEarPoint(a0, p0, yawRad, baseRad, citlaliScallops);
                    float[] v1 = evalEarPoint(a1, p0, yawRad, baseRad, citlaliScallops);
                    float[] v2 = evalEarPoint(a1, p1, yawRad, baseRad, citlaliScallops);
                    float[] v3 = evalEarPoint(a0, p1, yawRad, baseRad, citlaliScallops);

                    float f0 = fresnelFactor(v0[3], v0[4], v0[5], viewDir, 1.95f);
                    float f1 = fresnelFactor(v1[3], v1[4], v1[5], viewDir, 1.95f);
                    float f2 = fresnelFactor(v2[3], v2[4], v2[5], viewDir, 1.95f);
                    float f3 = fresnelFactor(v3[3], v3[4], v3[5], viewDir, 1.95f);

                    float hMix0 = (float) Math.max(0.0, Math.min(1.0, (p0 + 1.4) / 2.8));
                    float hMix1 = (float) Math.max(0.0, Math.min(1.0, (p1 + 1.4) / 2.8));

                    int cR0 = lerpByte(midR, coreR, hMix0), cG0 = lerpByte(midG, coreG, hMix0), cB0 = lerpByte(midB, coreB, hMix0);
                    int cR1 = lerpByte(midR, coreR, hMix1), cG1 = lerpByte(midG, coreG, hMix1), cB1 = lerpByte(midB, coreB, hMix1);

                    emitFresnelQuad(vc, pose,
                            v0[0], v0[1], v0[2],
                            lerpByte(cR0, rimR, f0), lerpByte(cG0, rimG, f0), lerpByte(cB0, rimB, f0),
                            clampByte((0.06f + 0.78f * f0) * aMul * 255f),
                            v1[0], v1[1], v1[2],
                            lerpByte(cR0, rimR, f1), lerpByte(cG0, rimG, f1), lerpByte(cB0, rimB, f1),
                            clampByte((0.06f + 0.78f * f1) * aMul * 255f),
                            v2[0], v2[1], v2[2],
                            lerpByte(cR1, rimR, f2), lerpByte(cG1, rimG, f2), lerpByte(cB1, rimB, f2),
                            clampByte((0.06f + 0.78f * f2) * aMul * 255f),
                            v3[0], v3[1], v3[2],
                            lerpByte(cR1, rimR, f3), lerpByte(cG1, rimG, f3), lerpByte(cB1, rimB, f3),
                            clampByte((0.06f + 0.78f * f3) * aMul * 255f));
                }
            }
        });
        ps.popPose();
    }

    private static float[] evalEarPoint(double azim, double elev, float yawRad, float baseRad, boolean citlaliScallops) {
        double localAz = azim - yawRad;
        // Two pointed cat/owl ears peaking at left/right sides (localAz = 0 & PI) near upper elev (+0.62 rad)
        double sideAlign = Math.abs(Math.cos(localAz));
        double earElevDist = (elev - 0.62) / 0.28;
        double earBump = Math.pow(sideAlign, 5.0) * Math.exp(-earElevDist * earElevDist) * (citlaliScallops ? 0.56 : 0.44);
        // Optional bottom scalloped wing-flares for Citlali Opal Shield!
        double botBump = 0.0;
        if (citlaliScallops) {
            double botDist = (elev + 0.75) / 0.26;
            botBump = Math.pow(sideAlign, 3.0) * Math.exp(-botDist * botDist) * 0.42;
        }
        float r = (float) (baseRad + earBump + botBump);
        float cp = (float) Math.cos(elev), sp = (float) Math.sin(elev);
        float ca = (float) Math.cos(azim), sa = (float) Math.sin(azim);
        float nx = cp * ca, ny = sp, nz = cp * sa;
        return new float[]{nx * r, ny * r, nz * r, nx, ny, nz};
    }

    private static void renderOctahedronShield(PoseStack ps, SubmitNodeCollector col, Vec3 camPos, Vec3 viewDir,
                                               double x, double y, double z, float radH, float radY, float rotY,
                                               int coreR, int coreG, int coreB, int rimR, int rimG, int rimB, float aMul) {
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            float[] ex = new float[4];
            float[] ez = new float[4];
            for (int i = 0; i < 4; i++) {
                double a = rotY + i * (Math.PI * 0.5);
                ex[i] = (float) (Math.cos(a) * radH);
                ez[i] = (float) (Math.sin(a) * radH);
            }
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                // Upper diamond facet
                double midA = rotY + (i + 0.5) * (Math.PI * 0.5);
                float nx = (float) (Math.cos(midA) * 0.707);
                float nz = (float) (Math.sin(midA) * 0.707);
                float fUp = fresnelFactor(nx, 0.707f, nz, viewDir, 1.6f);
                int aUp = clampByte((0.12f + 0.52f * fUp) * aMul * 255f);
                emitDoubleQuad(vc, pose, ex[i], 0f, ez[i], ex[j], 0f, ez[j], 0f, radY, 0f, 0f, radY, 0f,
                        lerpByte(coreR, rimR, fUp), lerpByte(coreG, rimG, fUp), lerpByte(coreB, rimB, fUp), aUp);
                // Lower diamond facet
                float fDn = fresnelFactor(nx, -0.707f, nz, viewDir, 1.6f);
                int aDn = clampByte((0.12f + 0.52f * fDn) * aMul * 255f);
                emitDoubleQuad(vc, pose, ex[j], 0f, ez[j], ex[i], 0f, ez[i], 0f, -radY, 0f, 0f, -radY, 0f,
                        lerpByte(coreR, rimR, fDn), lerpByte(coreG, rimG, fDn), lerpByte(coreB, rimB, fDn), aDn);
                // Crisp glowing edge ribs
                int edgeA = clampByte(235f * aMul);
                emitRibbonEdge(vc, pose, ex[i], 0f, ez[i], 0f, radY, 0f, 0.025f, rimR, rimG, rimB, edgeA);
                emitRibbonEdge(vc, pose, ex[i], 0f, ez[i], 0f, -radY, 0f, 0.025f, rimR, rimG, rimB, edgeA);
                emitRibbonEdge(vc, pose, ex[i], 0f, ez[i], ex[j], 0f, ez[j], 0.025f, rimR, rimG, rimB, edgeA);
            }
        });
        ps.popPose();
    }

    private static void renderTiltedRing(PoseStack ps, SubmitNodeCollector col, Vec3 camPos,
                                         double x, double y, double z,
                                         float rad, float width, int segs,
                                         float tiltX, float tiltZ, float spin,
                                         int r, int g, int b, int alpha) {
        if (alpha <= 4) return;
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        org.joml.Matrix4f m = new org.joml.Matrix4f().rotateX(tiltX).rotateZ(tiltZ).rotateY(spin);
        ps.mulPose(m);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            float inR = Math.max(0.1f, rad - width);
            for (int i = 0; i < segs; i++) {
                double a0 = (Math.PI * 2.0 * i) / segs;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                emitDoubleQuad(vc, pose,
                        c0 * inR, 0f, s0 * inR,
                        c0 * rad, 0f, s0 * rad,
                        c1 * rad, 0f, s1 * rad,
                        c1 * inR, 0f, s1 * inR,
                        r, g, b, alpha);
            }
        });
        ps.popPose();
    }

    private static void renderJaggedLightningRing(PoseStack ps, SubmitNodeCollector col, Vec3 camPos,
                                                  double x, double y, double z,
                                                  float rad, float tiltX, float spin,
                                                  int r, int g, int b, int alpha) {
        if (alpha <= 4) return;
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        ps.mulPose(new org.joml.Matrix4f().rotateX(tiltX).rotateY(spin));
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            int segs = 24;
            for (int i = 0; i < segs; i++) {
                double a0 = (Math.PI * 2.0 * i) / segs;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
                float jag0 = ((i % 2 == 0) ? 0.08f : -0.08f) * (float) Math.sin(spin * 3.0f + i * 2.1f);
                float jag1 = (((i + 1) % 2 == 0) ? 0.08f : -0.08f) * (float) Math.sin(spin * 3.0f + (i + 1) * 2.1f);
                float r0 = rad + jag0 * 0.4f;
                float r1 = rad + jag1 * 0.4f;
                float x0 = (float) Math.cos(a0) * r0, z0 = (float) Math.sin(a0) * r0;
                float x1 = (float) Math.cos(a1) * r1, z1 = (float) Math.sin(a1) * r1;
                emitRibbonEdge(vc, pose, x0, jag0, z0, x1, jag1, z1, 0.032f, r, g, b, alpha);
            }
        });
        ps.popPose();
    }

    private static void renderFourPointStar(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam, Vec3 camPos,
                                            double x, double y, double z, float size,
                                            int r, int g, int b, int alpha) {
        if (alpha <= 4) return;
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        ps.rotate(cam.orientation);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(SOLID_TEX), (pose, vc) -> {
            float thin = size * 0.24f;
            // Vertical diamond spike
            emitDoubleQuad(vc, pose, 0f, -size, 0f, thin, 0f, 0f, 0f, size, 0f, -thin, 0f, 0f, r, g, b, alpha);
            // Horizontal diamond spike
            emitDoubleQuad(vc, pose, -size, 0f, 0f, 0f, -thin, 0f, size, 0f, 0f, 0f, thin, 0f, r, g, b, alpha);
            // Pure white bright core
            float core = size * 0.36f;
            emitDoubleQuad(vc, pose, 0f, -core, 0.004f, core, 0f, 0.004f, 0f, core, 0.004f, -core, 0f, 0.004f, 255, 255, 255, alpha);
        });
        ps.popPose();
    }

    private static void renderValeriyRelayShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                 Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                 float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.18f, 18, 12,
                110, 145, 255, 195, 225, 255, 0.06f * aMul, 0.60f * aMul, 2.2f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.032f, 28, 0.42f, t * 1.1f, t * 1.6f, 130, 175, 255, clampByte(225f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.22f, 0.028f, 28, -0.42f, -t * 1.1f, -t * 1.6f, 195, 140, 255, clampByte(205f * aMul));
        for (int i = 0; i < 6; i++) {
            double a = t * 1.4 + i * (Math.PI / 3.0);
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(a) * 1.24, y + Math.sin(t * 2.5 + i) * 0.25, z + Math.sin(a) * 1.24,
                    0.10f, 175, 220, 255, clampByte(235f * aMul));
        }
    }

    private static void renderDanicaTempestShield(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam,
                                                  Vec3 camPos, Vec3 viewDir, double x, double y, double z,
                                                  float aMul, float t) {
        renderFresnelSphere(ps, col, camPos, viewDir, x, y, z, 1.20f, 18, 12,
                165, 82, 255, 255, 210, 135, 0.07f * aMul, 0.64f * aMul, 2.1f);
        renderTiltedRing(ps, col, camPos, x, y, z, 1.25f, 0.040f, 32, 0.28f, 0.0f, t * 2.2f, 210, 125, 255, clampByte(235f * aMul));
        renderTiltedRing(ps, col, camPos, x, y, z, 1.25f, 0.032f, 32, -0.58f, t * 1.4f, -t * 2.0f, 255, 215, 110, clampByte(210f * aMul));
        for (int i = 0; i < 4; i++) {
            double a = t * 1.8 + i * (Math.PI * 0.5);
            renderSparkBillboard(ps, col, cam, camPos, x + Math.cos(a) * 1.28, y + 0.12, z + Math.sin(a) * 1.28,
                    0.13f, 240, 190, 255, clampByte(245f * aMul));
        }
    }

    /**
     * Renders a crisp, size-scaled 3D Fresnel Elemental Shield / Nightsoul Void Ward dome around ANY shielded
     * mob or Local Legend so shields are unmistakably visible in-world!
     */
    public static void renderMobElementalShield(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                double px, double py, double pz,
                                                float bbWidth, float bbHeight,
                                                Element shieldElement, float hpRatio,
                                                boolean isVoidWard, float timeSec) {
        if (hpRatio <= 0.005f || shieldElement == null) return;
        int rgb = isVoidWard ? 0xB858FF : (shieldElement.rgbColor() & 0xFFFFFF);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        float lowPulse = hpRatio < 0.25f ? (0.55f + 0.45f * (float) Math.sin(timeSec * 20.0f)) : (0.94f + 0.06f * (float) Math.sin(timeSec * 4.0f));
        float rad = Math.max(0.95f, Math.max(bbWidth * 0.88f, bbHeight * 0.62f));
        double cy = py + bbHeight * 0.52;

        Vec3 viewToCenter = new Vec3(px - camPos.x, cy - camPos.y, pz - camPos.z);
        Vec3 viewDir = viewToCenter.lengthSqr() > 1e-6 ? viewToCenter.normalize().scale(-1.0) : new Vec3(0, 0, 1);

        // Luminous translucent Fresnel dome (faceted for Geo, smooth geodesic for all other elements!)
        int segs = shieldElement == Element.GEO ? 8 : 20;
        int rings = shieldElement == Element.GEO ? 6 : 12;
        renderFresnelSphere(poseStack, collector, camPos, viewDir, px, cy, pz, rad, segs, rings,
                r, g, b, Math.min(255, r + 78), Math.min(255, g + 78), Math.min(255, b + 78),
                0.10f * lowPulse, 0.78f * lowPulse, 2.0f);

        // Counter-rotating glowing barrier bands + Void Ward / Electro lightning crackles!
        int ringAlpha = clampByte(225f * lowPulse);
        renderTiltedRing(poseStack, collector, camPos, px, cy, pz, rad * 1.03f, 0.045f, 24,
                0.42f, timeSec * 0.6f, timeSec * 1.6f, Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60), ringAlpha);
        renderTiltedRing(poseStack, collector, camPos, px, cy, pz, rad * 1.03f, 0.036f, 24,
                -0.46f, -timeSec * 0.55f, -timeSec * 1.35f, r, g, b, clampByte(190f * lowPulse));

        if (isVoidWard || shieldElement == Element.ELECTRO || shieldElement == Element.ABYSS) {
            renderJaggedLightningRing(poseStack, collector, camPos, px, cy, pz, rad * 1.05f,
                    0.28f, timeSec * 2.8f, 232, 165, 255, ringAlpha);
        }
        // Floating elemental stars/motes orbiting the shield rim
        for (int i = 0; i < 6; i++) {
            double ang = timeSec * 1.25 + i * (Math.PI / 3.0);
            double sy = cy + Math.sin(timeSec * 2.6 + i * 1.3) * (rad * 0.45);
            renderSparkBillboard(poseStack, collector, camera, camPos,
                    px + Math.cos(ang) * (rad * 1.04), sy, pz + Math.sin(ang) * (rad * 1.04),
                    0.11f, Math.min(255, r + 85), Math.min(255, g + 85), Math.min(255, b + 85), ringAlpha);
        }
    }

    /** Renders the eerie silver-gray + violet Nod-Krai Wild Hunt Grief-Stricken recovery aura around a downed Wild Hunt boss! */
    public static void renderWildHuntGriefAura(PoseStack poseStack, SubmitNodeCollector collector,
                                               CameraRenderState camera, Vec3 camPos,
                                               double px, double py, double pz,
                                               float bbWidth, float bbHeight, float timeSec) {
        float rad = Math.max(1.15f, bbWidth * 1.05f);
        double cy = py + bbHeight * 0.52;
        Vec3 viewToCenter = new Vec3(px - camPos.x, cy - camPos.y, pz - camPos.z);
        Vec3 viewDir = viewToCenter.lengthSqr() > 1e-6 ? viewToCenter.normalize().scale(-1.0) : new Vec3(0, 0, 1);

        float pulse = 0.72f + 0.28f * (float) Math.sin(timeSec * 8.0f);
        renderFresnelSphere(poseStack, collector, camPos, viewDir, px, cy, pz, rad, 18, 10,
                156, 152, 174, 224, 212, 248, 0.08f * pulse, 0.62f * pulse, 2.2f);
        renderTiltedRing(poseStack, collector, camPos, px, py + 0.22, pz, rad * 1.25f, 0.10f, 24,
                0f, 0f, -timeSec * 2.2f, 204, 198, 224, clampByte(220f * pulse));
        renderTiltedRing(poseStack, collector, camPos, px, cy, pz, rad * 1.08f, 0.05f, 24,
                0.65f, timeSec * 1.1f, timeSec * 2.0f, 182, 132, 255, clampByte(205f * pulse));
        for (int i = 0; i < 8; i++) {
            float phase = (timeSec * 0.85f + i * 0.125f) % 1.0f;
            double ang = i * 1.9 + timeSec * 1.4;
            double rr = rad * (0.65 + 0.35 * (1.0 - phase));
            renderSparkBillboard(poseStack, collector, camera, camPos,
                    px + Math.cos(ang) * rr, py + 0.15 + phase * (bbHeight + 0.8), pz + Math.sin(ang) * rr,
                    0.12f, 222, 216, 240, clampByte(Math.sin(phase * Math.PI) * 235f));
        }
    }

    private static void renderSparkBillboard(PoseStack ps, SubmitNodeCollector col, CameraRenderState cam, Vec3 camPos,
                                             double x, double y, double z, float halfSize,
                                             int r, int g, int b, int alpha) {
        if (alpha <= 4) return;
        ps.pushPose();
        ps.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        ps.rotate(cam.orientation);
        col.submitCustomGeometry(ps, Genshin3DCharacterLayer.getGenshinVfxRenderType(GLOW_TEX), (pose, vc) -> {
            vc.addVertex(pose, -halfSize, -halfSize, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose,  halfSize, -halfSize, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose,  halfSize,  halfSize, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose, -halfSize,  halfSize, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 0f, 1f);
        });
        ps.popPose();
    }

    private static void emitRibbonEdge(VertexConsumer vc, PoseStack.Pose pose,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float hw, int r, int g, int b, int a) {
        emitDoubleQuad(vc, pose,
                x0, y0 - hw, z0, x1, y1 - hw, z1, x1, y1 + hw, z1, x0, y0 + hw, z0, r, g, b, a);
        emitDoubleQuad(vc, pose,
                x0 - hw, y0, z0, x1 - hw, y1, z1, x1 + hw, y1, z1, x0 + hw, y0, z0, r, g, b, a);
    }

    private static void emitDoubleQuad(VertexConsumer vc, PoseStack.Pose pose,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       int r, int g, int b, int a) {
        if (a <= 3) return;
        // Single-sided emission: GENSHIN_VFX_VARIANT is already unculled (hasBackFaceCulling = false),
        // avoiding coplanar Moment-OIT double-overdraw!
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
    }

    private static void emitFresnelQuad(VertexConsumer vc, PoseStack.Pose pose,
                                        float x0, float y0, float z0, int r0, int g0, int b0, int a0,
                                        float x1, float y1, float z1, int r1, int g1, int b1, int a1,
                                        float x2, float y2, float z2, int r2, int g2, int b2, int a2,
                                        float x3, float y3, float z3, int r3, int g3, int b3, int a3) {
        if (a0 <= 3 && a1 <= 3 && a2 <= 3 && a3 <= 3) return;
        // Single-sided emission: GENSHIN_VFX_VARIANT is already unculled (hasBackFaceCulling = false)!
        vc.addVertex(pose, x0, y0, z0).setColor(r0, g0, b0, a0).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x1, y1, z1).setColor(r1, g1, b1, a1).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x2, y2, z2).setColor(r2, g2, b2, a2).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x3, y3, z3).setColor(r3, g3, b3, a3).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f);
    }

    private static int lerpByte(int a, int b, float t) {
        float c = Math.max(0.0f, Math.min(1.0f, t));
        return clampByte(a + (b - a) * c);
    }

    private static int clampByte(double v) {
        int i = (int) Math.round(v);
        return i < 0 ? 0 : Math.min(255, i);
    }
}
