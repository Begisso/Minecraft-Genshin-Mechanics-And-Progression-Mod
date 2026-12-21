package com.genshincraft.client.hud;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking.SkillVfxPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renders rich 3D world-space Genshin combat visuals & overlays via Minecraft 26.4.1's SubmitNodeCollector:
 * - Weapon-specific elemental slash arcs, spear thrusts, claymore slams, bow streaks & catalyst orbs/sigils
 * - Elemental Skill vortexes, shockwave rings, geodesic shield domes, magic field circles & camera lock diamonds
 * - Sky-piercing Elemental Burst pillars & meteor crash waves
 * - Volumetric Bloom detonation light flashes, Elemental Aura badges & floating damage numbers
 */
public final class WorldOverlayRenderer {
    private static final Identifier BLOOM_GLOW_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/bloom_glow.png");

    private WorldOverlayRenderer() {}

    public static void render(LevelSubmitContext ctx) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null) return;

        ClientGenshinState.pruneExpired();

        CameraRenderState camera = ctx.levelState().cameraRenderState;
        if (camera == null || camera.pos == null || camera.orientation == null) return;
        Vec3 camPos = camera.pos;
        PoseStack poseStack = ctx.poseStack();
        SubmitNodeCollector collector = ctx.submitNodeCollector();
        Font font = client.font;
        long now = System.currentTimeMillis();

        // === 1. FLOATING OFFICIAL GENSHIN ELEMENT AURA ICONS OVER ENTITIES (INCLUDING OTHER PLAYERS!) ===
        for (Map.Entry<Integer, ClientGenshinState.EntityAuraSnapshot> entry : ClientGenshinState.ENTITY_AURAS.entrySet()) {
            Entity entity = client.level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity mob) || !mob.isAlive()) continue;
            ClientGenshinState.EntityAuraSnapshot snap = entry.getValue();
            if (mob == client.player) {
                // Local player's active auras appear on HUD; in 3rd-person also show the Frozen ice block around them!
                if (snap.frozen() && !client.options.getCameraType().isFirstPerson()) {
                    renderFrozenIceCube(poseStack, collector, camPos, mob);
                }
                continue;
            }
            if (mob.distanceToSqr(client.player) > 36.0 * 36.0) continue;
            List<Element> icons = new ArrayList<>(4);
            for (Element el : snap.auras()) {
                if (el != Element.PHYSICAL && !icons.contains(el)) {
                    icons.add(el);
                }
            }
            if (snap.frozen()) {
                if (!icons.contains(Element.CRYO)) icons.add(Element.CRYO);
                renderFrozenIceCube(poseStack, collector, camPos, mob);
            }
            if (snap.quickened()) {
                if (!icons.contains(Element.DENDRO)) icons.add(Element.DENDRO);
            }
            if (icons.isEmpty()) continue;

            float iconHalf = 0.20f;
            float spacing = 0.44f;
            double baseY = mob.getY() + mob.getBbHeight() + 0.56;
            float startOffset = -((icons.size() - 1) * spacing) * 0.5f;
            for (int i = 0; i < icons.size(); i++) {
                Element el = icons.get(i);
                float offsetX = startOffset + i * spacing;
                renderBillboardElementIcon(poseStack, collector, camera, camPos,
                        mob.getX(), baseY, mob.getZ(), offsetX, iconHalf,
                        CharacterSkinManager.getElementIcon(el));
            }
        }

        // === 2. LIVE NAHIDA / CHARLOTTE CAMERA LOCK-ON 3D DIAMONDS WHILE AIMING ===
        if (ClientGenshinState.viewfinderActive && !ClientGenshinState.viewfinderLockedIds.isEmpty()) {
            int lockRgb = "nahida".equals(ClientGenshinState.viewfinderCharId) ? 0x80F868 : 0x70E8FF;
            for (int eid : ClientGenshinState.viewfinderLockedIds) {
                Entity entity = client.level.getEntity(eid);
                if (entity instanceof LivingEntity mob && mob.isAlive()) {
                    renderCameraDiamond(poseStack, collector, camera, camPos,
                            mob.getX(), mob.getY() + mob.getBbHeight() * 0.58, mob.getZ(),
                            Math.max(0.95f, mob.getBbWidth() * 1.15f), lockRgb, 230);
                }
            }
        }

        // === 3. 3D COMBAT ATTACK / SKILL / BURST VFX ===
        for (ClientGenshinState.ActiveSkillVfx vfx : ClientGenshinState.ACTIVE_VFX) {
            float progress = Math.min(1.0f, (now - vfx.createdMs) / (float) vfx.durationMs);
            renderSkillVfx(poseStack, collector, camera, camPos, vfx, progress);
        }

        // === 4. VOLUMETRIC GREEN BLOOM LIGHT FLASHES ===
        for (ClientGenshinState.BloomFlash flash : ClientGenshinState.BLOOM_FLASHES) {
            float progress = Math.min(1.0f, (now - flash.createdMs) / 450.0f);
            float fade = (1.0f - progress) * (1.0f - progress);
            float rad = flash.radius * (0.45f + progress * 0.85f);
            int r = (flash.rgbColor >> 16) & 0xFF;
            int gCol = (flash.rgbColor >> 8) & 0xFF;
            int b = flash.rgbColor & 0xFF;
            int alpha = Math.max(0, Math.min(255, (int) (fade * 195)));
            if (alpha <= 4) continue;

            renderBillboardGlow(poseStack, collector, camera, camPos, flash.x, flash.y, flash.z, rad * 0.72f, r, gCol, b, alpha);
            renderGroundGlowPool(poseStack, collector, camPos, flash.x, flash.y - 0.32, flash.z, rad, r, gCol, b, Math.max(0, Math.min(255, (int) (fade * 155))));
        }

        // === 5. FLOATING DAMAGE NUMBERS & REACTION CALLOUTS ===
        for (ClientGenshinState.FloatingPopup popup : ClientGenshinState.POPUPS) {
            float ageSec = (now - popup.createdMs) / 1000.0f;
            double riseY = popup.y + ageSec * 0.95;
            float scale = popup.reaction ? 0.032f : (popup.crit ? 0.034f : 0.025f);
            submitBillboardText(poseStack, collector, font, camera, camPos,
                    popup.x, riseY, popup.z,
                    popup.text, popup.argbColor & 0xFFFFFF, scale);
        }
    }

    private static void renderSkillVfx(PoseStack poseStack, SubmitNodeCollector collector,
                                       CameraRenderState camera, Vec3 camPos,
                                       ClientGenshinState.ActiveSkillVfx vfx, float t) {
        float fade = (1.0f - t);
        float easeOut = 1.0f - fade * fade;
        int r = (vfx.rgbColor >> 16) & 0xFF;
        int g = (vfx.rgbColor >> 8) & 0xFF;
        int b = vfx.rgbColor & 0xFF;
        int alpha = Math.max(0, Math.min(255, (int) (fade * (1.0f - 0.25f * t) * 235)));
        if (alpha <= 5) return;

        switch (vfx.kind) {
            case SkillVfxPayload.SLASH_ARC, SkillVfxPayload.CLAYMORE_SLAM -> {
                boolean heavy = (vfx.kind == SkillVfxPayload.CLAYMORE_SLAM);
                float rad = vfx.radius * (0.72f + easeOut * 0.38f);
                float thick = heavy ? 0.62f : 0.38f;
                float tilt = switch (vfx.variant % 5) {
                    case 0 -> 0.28f;
                    case 1 -> -0.32f;
                    case 2 -> 0.55f;
                    case 3 -> -0.15f;
                    default -> 0.05f;
                };
                float sweepAngle = (vfx.variant >= 4) ? (float) (Math.PI * 1.35) : (float) (Math.PI * 0.92);
                renderOrientedSlashRibbon(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, rad, thick, tilt, sweepAngle, t, r, g, b, alpha);
                // Bright white-hot leading edge highlight
                renderOrientedSlashRibbon(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, rad * 1.03f, thick * 0.38f, tilt, sweepAngle, t,
                        Math.min(255, r + 90), Math.min(255, g + 90), Math.min(255, b + 90), (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.THRUST_SPEAR, SkillVfxPayload.BEAM_SHOT -> {
                boolean beam = (vfx.kind == SkillVfxPayload.BEAM_SHOT);
                float len = vfx.radius * (beam ? 1.0f : (0.55f + easeOut * 0.55f));
                float width = beam ? (vfx.variant > 0 ? 0.36f : 0.20f) : (vfx.variant >= 4 ? 0.48f : 0.30f);
                renderOrientedLanceBeam(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, len, width * fade + 0.06f, r, g, b, alpha);
            }
            case SkillVfxPayload.CATALYST_ORB -> {
                float sz = vfx.radius * (0.65f + easeOut * 0.55f);
                renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, sz, r, g, b, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, sz * 0.9f, 0.24f, 12, t * 2.5f, r, g, b, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.SHOCKWAVE_RING -> {
                float rad = vfx.radius * (0.22f + easeOut * 0.88f);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.12, vfx.z, rad, 0.45f * fade + 0.14f, 20, t * 1.5f, r, g, b, alpha);
                renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad * 0.96f, 0.75f * fade + 0.15f, 18, r, g, b, (int) (alpha * 0.65f));
            }
            case SkillVfxPayload.VORTEX_SPIRAL -> {
                for (int layer = 0; layer < 4; layer++) {
                    float layerY = (float) vfx.y + 0.25f + layer * 0.95f + t * 0.9f;
                    float layerRad = vfx.radius * (0.28f + layer * 0.17f) * (1.0f - t * 0.25f);
                    renderHorizontalRing(poseStack, collector, camPos, vfx.x, layerY, vfx.z, layerRad, 0.36f, 16, t * 5.0f + layer * 0.9f, r, g, b, (int) (alpha * 0.85f));
                }
                renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, vfx.radius * 0.32f, 4.2f, 14, r, g, b, (int) (alpha * 0.45f));
            }
            case SkillVfxPayload.SHIELD_DOME -> {
                float rad = vfx.radius * (0.65f + easeOut * 0.38f);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y - 0.15, vfx.z, rad, 0.28f, 8, t * 1.8f, r, g, b, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.55, vfx.z, rad * 0.82f, 0.24f, 8, -t * 1.8f, r, g, b, (int) (alpha * 0.9f));
                renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y - 0.9, vfx.z, rad * 0.92f, 1.95f, 8, r, g, b, (int) (alpha * 0.45f));
            }
            case SkillVfxPayload.FIELD_CIRCLE -> {
                float rad = vfx.radius * (0.85f + easeOut * 0.18f);
                renderGroundGlowPool(poseStack, collector, camPos, vfx.x, vfx.y + 0.04, vfx.z, rad, r, g, b, (int) (alpha * 0.55f));
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.08, vfx.z, rad, 0.42f, 24, t * 1.2f, r, g, b, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.10, vfx.z, rad * 0.58f, 0.28f, 12, -t * 2.0f,
                        Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60), (int) (alpha * 0.9f));
            }
            case SkillVfxPayload.BURST_PILLAR, SkillVfxPayload.METEOR_IMPACT -> {
                boolean meteor = (vfx.kind == SkillVfxPayload.METEOR_IMPACT);
                float rad = vfx.radius * (0.35f + easeOut * 0.72f);
                renderGroundGlowPool(poseStack, collector, camPos, vfx.x, vfx.y + 0.08, vfx.z, rad, r, g, b, (int) (alpha * 0.78f));
                renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad * 0.35f * (1.0f - 0.3f * t), 9.5f, 16, r, g, b, (int) (alpha * 0.72f));
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.16, vfx.z, rad, 0.58f, 24, t * 2.2f, r, g, b, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 1.8f + t * 2.2f, vfx.z, rad * 0.65f, 0.36f, 20, -t * 3.0f,
                        Math.min(255, r + 70), Math.min(255, g + 70), Math.min(255, b + 70), (int) (alpha * 0.85f));
                if (meteor) {
                    double dropY = vfx.y + Math.max(0.6, (1.0 - Math.min(1.0, t * 2.8)) * 8.5);
                    renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, dropY, vfx.z, 2.8f * (1.0f - 0.4f * t), r, g, b, alpha);
                }
            }
            case SkillVfxPayload.CAMERA_MARK -> {
                renderCameraDiamond(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.radius * (1.15f - 0.25f * easeOut), vfx.rgbColor, alpha);
            }
            default -> {}
        }
    }

    private static void renderOrientedSlashRibbon(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                  double x, double y, double z,
                                                  float yawRad, float pitchRad,
                                                  float radius, float thickness, float tilt, float sweepAngle, float progress,
                                                  int r, int g, int b, int alpha) {
        // Basis vectors oriented along attacker's facing direction
        double fx = Math.sin(yawRad) * Math.cos(pitchRad);
        double fy = -Math.sin(pitchRad);
        double fz = Math.cos(yawRad) * Math.cos(pitchRad);
        double rx = Math.cos(yawRad);
        double rz = -Math.sin(yawRad);

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            int segs = 12;
            float innerR = Math.max(0.25f, radius - thickness);
            float startAng = -sweepAngle * 0.5f + (progress - 0.5f) * 0.35f;
            for (int i = 0; i < segs; i++) {
                float u0 = (float) i / segs;
                float u1 = (float) (i + 1) / segs;
                float a0 = startAng + u0 * sweepAngle;
                float a1 = startAng + u1 * sweepAngle;
                int segAlpha = (int) (alpha * Math.sin(Math.PI * ((u0 + u1) * 0.5)));
                if (segAlpha <= 4) continue;

                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float yTilt0 = (u0 - 0.5f) * radius * tilt;
                float yTilt1 = (u1 - 0.5f) * radius * tilt;

                float ox0 = (float) (rx * s0 * radius + fx * (c0 - 0.45) * radius * 0.72);
                float oy0 = (float) (fy * (c0 - 0.45) * radius * 0.72 + yTilt0);
                float oz0 = (float) (rz * s0 * radius + fz * (c0 - 0.45) * radius * 0.72);

                float ix0 = (float) (rx * s0 * innerR + fx * (c0 - 0.45) * innerR * 0.72);
                float iy0 = (float) (fy * (c0 - 0.45) * innerR * 0.72 + yTilt0 * 0.8f);
                float iz0 = (float) (rz * s0 * innerR + fz * (c0 - 0.45) * innerR * 0.72);

                float ox1 = (float) (rx * s1 * radius + fx * (c1 - 0.45) * radius * 0.72);
                float oy1 = (float) (fy * (c1 - 0.45) * radius * 0.72 + yTilt1);
                float oz1 = (float) (rz * s1 * radius + fz * (c1 - 0.45) * radius * 0.72);

                float ix1 = (float) (rx * s1 * innerR + fx * (c1 - 0.45) * innerR * 0.72);
                float iy1 = (float) (fy * (c1 - 0.45) * innerR * 0.72 + yTilt1 * 0.8f);
                float iz1 = (float) (rz * s1 * innerR + fz * (c1 - 0.45) * innerR * 0.72);

                emitDoubleSidedQuad(vc, pose,
                        ix0, iy0, iz0, ox0, oy0, oz0, ox1, oy1, oz1, ix1, iy1, iz1,
                        r, g, b, segAlpha);
            }
        });
        poseStack.popPose();
    }

    private static void renderOrientedLanceBeam(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                double x, double y, double z,
                                                float yawRad, float pitchRad, float length, float halfWidth,
                                                int r, int g, int b, int alpha) {
        double fx = Math.sin(yawRad) * Math.cos(pitchRad);
        double fy = -Math.sin(pitchRad);
        double fz = Math.cos(yawRad) * Math.cos(pitchRad);
        double rx = Math.cos(yawRad) * halfWidth;
        double rz = -Math.sin(yawRad) * halfWidth;
        float ex = (float) (fx * length), ey = (float) (fy * length), ez = (float) (fz * length);

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            // Horizontal blade plane
            emitDoubleSidedQuad(vc, pose,
                    (float) -rx, 0f, (float) -rz,
                    (float) rx, 0f, (float) rz,
                    ex + (float) (rx * 0.15), ey, ez + (float) (rz * 0.15),
                    ex - (float) (rx * 0.15), ey, ez - (float) (rz * 0.15),
                    r, g, b, alpha);
            // Vertical cross blade plane
            emitDoubleSidedQuad(vc, pose,
                    0f, -halfWidth, 0f,
                    0f, halfWidth, 0f,
                    ex, ey + halfWidth * 0.15f, ez,
                    ex, ey - halfWidth * 0.15f, ez,
                    Math.min(255, r + 55), Math.min(255, g + 55), Math.min(255, b + 55), alpha);
        });
        poseStack.popPose();
    }

    private static void renderHorizontalRing(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double x, double y, double z,
                                             float radius, float bandWidth, int segments, float rotOffset,
                                             int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            float inner = Math.max(0.08f, radius - bandWidth);
            for (int i = 0; i < segments; i++) {
                double a0 = rotOffset + (Math.PI * 2.0 * i) / segments;
                double a1 = rotOffset + (Math.PI * 2.0 * (i + 1)) / segments;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                emitDoubleSidedQuad(vc, pose,
                        c0 * inner, 0f, s0 * inner,
                        c0 * radius, 0f, s0 * radius,
                        c1 * radius, 0f, s1 * radius,
                        c1 * inner, 0f, s1 * inner,
                        r, g, b, alpha);
            }
        });
        poseStack.popPose();
    }

    private static void renderVerticalCylinderWall(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                   double x, double y, double z,
                                                   float radius, float height, int segments,
                                                   int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            for (int i = 0; i < segments; i++) {
                double a0 = (Math.PI * 2.0 * i) / segments;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
                float x0 = (float) (Math.cos(a0) * radius), z0 = (float) (Math.sin(a0) * radius);
                float x1 = (float) (Math.cos(a1) * radius), z1 = (float) (Math.sin(a1) * radius);
                emitDoubleSidedQuad(vc, pose,
                        x0, 0f, z0, x1, 0f, z1, x1, height, z1, x0, height, z0,
                        r, g, b, alpha);
            }
        });
        poseStack.popPose();
    }

    private static void renderCameraDiamond(PoseStack poseStack, SubmitNodeCollector collector,
                                            CameraRenderState camera, Vec3 camPos,
                                            double x, double y, double z, float size, int rgbColor, int alpha) {
        int r = (rgbColor >> 16) & 0xFF;
        int g = (rgbColor >> 8) & 0xFF;
        int b = rgbColor & 0xFF;
        float h = size * 0.72f;
        float thick = size * 0.14f;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            // 4 glowing diamond edges framing the locked enemy (authentic Nahida/Charlotte mark!)
            float[][] pts = {{0f, h}, {h, 0f}, {0f, -h}, {-h, 0f}};
            for (int i = 0; i < 4; i++) {
                float[] p0 = pts[i];
                float[] p1 = pts[(i + 1) % 4];
                float ix0 = p0[0] * (1f - thick / h), iy0 = p0[1] * (1f - thick / h);
                float ix1 = p1[0] * (1f - thick / h), iy1 = p1[1] * (1f - thick / h);
                emitDoubleSidedQuad(vc, pose,
                        ix0, iy0, 0f, p0[0], p0[1], 0f, p1[0], p1[1], 0f, ix1, iy1, 0f,
                        r, g, b, alpha);
            }
        });
        poseStack.popPose();
    }

    private static void renderBillboardElementIcon(PoseStack poseStack, SubmitNodeCollector collector,
                                                   CameraRenderState camera, Vec3 camPos,
                                                   double x, double y, double z,
                                                   float cameraRightOffset, float half, Identifier iconTex) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.translate(cameraRightOffset, 0.0f, 0.0f);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(iconTex), (pose, vc) -> {
            vc.addVertex(pose, -half, -half, 0f).setColor(255, 255, 255, 255).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  half, -half, 0f).setColor(255, 255, 255, 255).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  half,  half, 0f).setColor(255, 255, 255, 255).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -half,  half, 0f).setColor(255, 255, 255, 255).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });
        poseStack.popPose();
    }

    private static void renderBillboardGlow(PoseStack poseStack, SubmitNodeCollector collector,
                                            CameraRenderState camera, Vec3 camPos,
                                            double x, double y, double z, float half,
                                            int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            vc.addVertex(pose, -half, -half, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, half, -half, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, half, half, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -half, half, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });
        poseStack.popPose();
    }

    private static void renderGroundGlowPool(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double x, double y, double z, float half,
                                             int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            vc.addVertex(pose, -half, 0f, -half).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -half, 0f, half).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, half, 0f, half).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, half, 0f, -half).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });
        poseStack.popPose();
    }

    private static void emitDoubleSidedQuad(VertexConsumer vc, PoseStack.Pose pose,
                                            float x0, float y0, float z0,
                                            float x1, float y1, float z1,
                                            float x2, float y2, float z2,
                                            float x3, float y3, float z3,
                                            int r, int g, int b, int a) {
        // Front face (sampled from bright center region of bloom_glow.png for luminous softness)
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.32f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.68f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0.68f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.32f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        // Back face (visible from both sides!)
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.32f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0.68f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.68f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.32f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
    }

    private static void renderFrozenIceCube(PoseStack poseStack, SubmitNodeCollector collector,
                                            Vec3 camPos, LivingEntity mob) {
        float hw = Math.max(0.42f, mob.getBbWidth() * 0.62f);
        float h = Math.max(0.85f, mob.getBbHeight() + 0.14f);
        double x = mob.getX();
        double y = mob.getY();
        double z = mob.getZ();

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            int r = 125, g = 225, b = 255, a = 115;
            // 4 vertical crystal walls + top & bottom ice caps
            emitDoubleSidedQuad(vc, pose, -hw, 0f, -hw,  hw, 0f, -hw,  hw, h, -hw, -hw, h, -hw, r, g, b, a);
            emitDoubleSidedQuad(vc, pose, -hw, 0f,  hw,  hw, 0f,  hw,  hw, h,  hw, -hw, h,  hw, r, g, b, a);
            emitDoubleSidedQuad(vc, pose, -hw, 0f, -hw, -hw, 0f,  hw, -hw, h,  hw, -hw, h, -hw, r, g, b, a);
            emitDoubleSidedQuad(vc, pose,  hw, 0f, -hw,  hw, 0f,  hw,  hw, h,  hw,  hw, h, -hw, r, g, b, a);
            emitDoubleSidedQuad(vc, pose, -hw, h,  -hw,  hw, h,  -hw,  hw, h,  hw, -hw, h,  hw, 175, 242, 255, 130);
            emitDoubleSidedQuad(vc, pose, -hw, 0.03f, -hw, hw, 0.03f, -hw, hw, 0.03f, hw, -hw, 0.03f, hw, 150, 232, 255, 120);
        });
        poseStack.popPose();
    }

    private static void submitBillboardText(PoseStack poseStack, SubmitNodeCollector collector, Font font,
                                            CameraRenderState camera, Vec3 camPos,
                                            double x, double y, double z,
                                            String text, int rgbColor, float scale) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(scale, -scale, scale);

        float halfW = -font.width(text) / 2.0f;
        collector.submitText(poseStack, halfW, 0f, Component.literal(text).getVisualOrderText(),
                true, Font.DisplayMode.SEE_THROUGH, 0xF000F0, rgbColor | 0xFF000000, 0x55000000, 0);
        poseStack.popPose();
    }
}
