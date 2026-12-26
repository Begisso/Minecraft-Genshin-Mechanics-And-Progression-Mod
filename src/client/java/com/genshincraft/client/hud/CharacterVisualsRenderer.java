package com.genshincraft.client.hud;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.SkillKitRules;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Dedicated 60 FPS 3D geometric renderer for ALL Traveler, Mondstadt, and Liyue constructs,
 * homing projectiles, pickups, interactive fields, enemy marks (Lisa numerical Conductive stacks
 * & Tartaglia Riptide Mark), player-attached effects (Noelle Geo blade, Razor wolf, Eula Lightfall
 * Sword reconstruction, Xiangling Pyronado disk, Xingqiu swords, Yanfei rear seals, Yun Jin 4 static
 * rear flags, Qiqi static Cryo ball, Pyro MC spiked ring, Electro MC orbiting sigils), and one-shot VFX!
 */
public final class CharacterVisualsRenderer {
    private CharacterVisualsRenderer() {}

    public static void renderAll(Minecraft client, PoseStack poseStack, SubmitNodeCollector collector,
                                 Font font, CameraRenderState camera, Vec3 camPos, long now) {
        if (client == null || client.level == null || client.player == null) return;
        float t = (now % 120_000L) / 1000.0f;
        float pt = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        renderEntitySpecialMarks(client, poseStack, collector, font, camera, camPos, t, pt);
        renderPlayerAttachedVisuals(client, poseStack, collector, camPos, t, pt);
        renderHoldAimPreview(client, poseStack, collector, camPos, t);
        renderWorldConstructsAndProjectiles(poseStack, collector, camPos, t);
        renderOneShotSpecialVfx(poseStack, collector, camPos, now);
        CharacterVisualsRendererPart2.renderAll(client, poseStack, collector, font, camera, camPos, now, t, pt);
    }

    // ==================== 1. ENEMY MARKS: LISA STACK NUMBERS & TARTAGLIA RIPTIDE ====================

    private static void renderEntitySpecialMarks(Minecraft client, PoseStack poseStack, SubmitNodeCollector collector,
                                                 Font font, CameraRenderState camera, Vec3 camPos, float t, float pt) {
        for (Map.Entry<Integer, ClientGenshinState.EntityAuraSnapshot> e : ClientGenshinState.ENTITY_AURAS.entrySet()) {
            ClientGenshinState.EntityAuraSnapshot snap = e.getValue();
            int lisaStacks = snap.lisaStacks();
            boolean riptide = snap.riptide();
            if (lisaStacks <= 0 && !riptide) continue;

            Entity ent = client.level.getEntity(e.getKey());
            if (!(ent instanceof LivingEntity mob) || !mob.isAlive() || mob == client.player) continue;
            if (mob.distanceToSqr(client.player) > 40.0 * 40.0) continue;
            Vec3 mobPos = mob.getPosition(pt);

            // Lisa Conductive Stacks: BIG glowing violet numeral (1, 2, 3) right on top of enemy!
            if (lisaStacks > 0) {
                poseStack.pushPose();
                poseStack.translate(mobPos.x - camPos.x, mobPos.y + mob.getBbHeight() + 1.15 - camPos.y, mobPos.z - camPos.z);
                poseStack.rotate(camera.orientation);
                float sc = 0.062f;
                poseStack.scale(sc, -sc, sc);
                String num = String.valueOf(lisaStacks);
                float tx = -font.width(num) * 0.5f;
                int col = lisaStacks == 3 ? 0xFFFF77FF : (lisaStacks == 2 ? 0xFFD888FF : 0xFFBB88FF);
                collector.submitText(poseStack, tx, 0f, Component.literal(num).getVisualOrderText(),
                        true, Font.DisplayMode.SEE_THROUGH, 0xF000F0, col, 0x99180828, 0);
                poseStack.popPose();
            }

            // Tartaglia Riptide Mark: glowing 3-petal cyan water butterfly/trident emblem on enemy!
            if (riptide) {
                double rx = mobPos.x - camPos.x;
                double ry = mobPos.y + mob.getBbHeight() * 0.58 - camPos.y;
                double rz = mobPos.z - camPos.z;
                float pulse = 0.48f + 0.07f * (float) Math.sin(t * 6.0f);
                poseStack.pushPose();
                poseStack.translate(rx, ry, rz);
                poseStack.rotate(camera.orientation);
                collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
                    // 3 bright cyan petals (top-left, top-right, bottom) matching riptide mark reference!
                    float[] px = {-0.38f, 0.38f, 0.0f};
                    float[] py = {0.26f, 0.26f, -0.42f};
                    for (int i = 0; i < 3; i++) {
                        float cx = px[i] * pulse, cy = py[i] * pulse;
                        float s = 0.26f * pulse;
                        emitQuad(vc, pose, cx, cy + s, 0.02f, cx + s * 0.72f, cy, 0.02f,
                                cx, cy - s, 0.02f, cx - s * 0.72f, cy, 0.02f, 80, 215, 255, 225);
                        float s2 = s * 0.45f;
                        emitQuad(vc, pose, cx, cy + s2, 0.03f, cx + s2 * 0.72f, cy, 0.03f,
                                cx, cy - s2, 0.03f, cx - s2 * 0.72f, cy, 0.03f, 225, 250, 255, 240);
                    }
                    // Central diamond core
                    float c = 0.14f * pulse;
                    emitQuad(vc, pose, 0, c, 0.03f, c, 0, 0.03f, 0, -c, 0.03f, -c, 0, 0.03f, 195, 245, 255, 235);
                });
                poseStack.popPose();
            }
        }
    }

    // ==================== 2. PLAYER-ATTACHED 3D VISUALS ====================

    private static void renderPlayerAttachedVisuals(Minecraft client, PoseStack poseStack,
                                                    SubmitNodeCollector collector, Vec3 camPos, float t, float pt) {
        PlayerGenshinData pd = ClientGenshinState.playerData;
        if (pd == null) return;
        Player player = client.player;
        // Smooth frame-interpolated player coordinates & yaw -> ZERO movement flicker!
        Vec3 pPos = player.getPosition(pt);
        double wx = pPos.x, wy = pPos.y, wz = pPos.z;
        double px = wx - camPos.x;
        double py = wy - camPos.y;
        double pz = wz - camPos.z;
        float yawRad = (float) Math.toRadians(player.getViewYRot(pt));
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ, rightZ = fwdX;
        CharacterInstance act = pd.getActiveCharacter();
        String actId = act != null ? act.characterId : "";

        // A. Electro Traveler Q: 3 glowing violet sigils orbiting player (off-field too!)
        if (pd.electroMcBurstTicks > 0) {
            for (int i = 0; i < 3; i++) {
                double ang = t * 2.6 + i * (Math.PI * 2.0 / 3.0);
                drawFloatingDiamond(poseStack, collector, px + Math.cos(ang) * 1.35, py + 1.15 + Math.sin(t * 4 + i) * 0.12,
                        pz + Math.sin(ang) * 1.35, 0.24f, 0.42f, 195, 105, 255, 225);
            }
        }

        // B. Pyro Traveler E: Natlan-style spiked Pyro ring around player!
        if (pd.pyroMcRingTicks > 0) {
            drawSpikedRing(poseStack, collector, px, py + 0.18, pz, 1.85f, 12, t * 1.8f, 255, 110, 40, 210);
            drawHorizontalRing(poseStack, collector, px, py + 1.15, pz, 1.35f, 0.10f, 20, -t * 2.4f, 255, 165, 65, 185);
        }

        // C. Noelle Q: prolonged translucent golden Geo claymore + spinning Geo blade ring!
        if ("noelle".equals(actId) && pd.noelleBurstTicks > 0) {
            double bladeAng = pd.noelleSpinTicks > 0 ? (t * 14.0) : (yawRad + Math.PI * 0.15);
            double bx = -Math.sin(bladeAng), bz = Math.cos(bladeAng);
            drawGlowingBlade(poseStack, collector, px + bx * 0.7, py + 1.05, pz + bz * 0.7,
                    bx, 0.08, bz, 3.8f, 0.42f, 255, 212, 80, 195);
            if (pd.noelleSpinTicks > 0) {
                drawHorizontalRing(poseStack, collector, px, py + 1.0, pz, 4.4f, 0.55f, 28, t * 14.0f, 255, 215, 90, 175);
            }
        }

        // D. Razor Q: Real baked 3D translucent spectral Electro Wolf ("razor_wolf") looming behind Razor!
        if ("razor".equals(actId) && pd.razorWolfBurstTicks > 0) {
            double wolfX = wx - fwdX * 0.92;
            double wolfY = wy + 0.25 + Math.sin(t * 3.5) * 0.10;
            double wolfZ = wz - fwdZ * 0.92;
            com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                    poseStack, collector, camPos, "razor_wolf",
                    wolfX, wolfY, wolfZ, -yawRad, 0.0f, 1.48f, 0xC678FF, 195);
            drawHorizontalRing(poseStack, collector, px, py + 0.14, pz, 1.85f, 0.18f, 24, t * 2.8f, 188, 96, 255, 165);
        }

        // E. Eula Q: Cryo Lightfall Sword floating behind Eula — handle only at 0 stacks, reconstructing blade as stacks rise!
        if ("eula".equals(actId) && pd.eulaLightfallTicks > 0) {
            float progress = Math.max(0.0f, Math.min(1.0f, pd.eulaLightfallStacks / 14.0f));
            double ex = px - fwdX * 1.25;
            double ey = py + 1.65 + Math.sin(t * 3.0) * 0.08;
            double ez = pz - fwdZ * 1.25;
            // Pommel + Handle + Crossguard (always visible!)
            drawTranslucentBox(poseStack, collector, ex, ey - 0.35, ez, 0.10f, 0.45f, 0.10f, 150, 215, 255, 215);
            drawTranslucentBox(poseStack, collector, ex, ey, ez, 0.58f, 0.12f, 0.14f, 190, 238, 255, 235);
            // Reconstructing Cryo Blade (grows upward as Eula attacks!)
            if (progress > 0.05f) {
                float bladeLen = 2.4f * progress;
                drawTranslucentBox(poseStack, collector, ex, ey + bladeLen * 0.5f, ez,
                        0.26f, bladeLen, 0.08f, 130, 225, 255, (int) (145 + 95 * progress));
                if (progress > 0.75f) {
                    drawFloatingDiamond(poseStack, collector, ex, ey + bladeLen + 0.25, ez, 0.26f, 0.45f, 225, 250, 255, 240);
                }
            }
        }

        // F. Xiangling Q Pyronado: SMALL blazing Pyro disc orbiting around Xiangling (NOT a huge player-centered disk!)
        if (pd.xianglingPyronadoTicks > 0) {
            double ang = t * 6.2;
            double spX = px + Math.cos(ang) * 2.15;
            double spZ = pz + Math.sin(ang) * 2.15;
            // Compact blazing circular Pyro disc orbiting at radius 2.15 around Xiangling!
            drawHorizontalRing(poseStack, collector, spX, py + 1.02, spZ, 0.72f, 0.34f, 18, (float) (t * 14.0), 255, 88, 22, 235);
            drawHorizontalRing(poseStack, collector, spX, py + 1.05, spZ, 0.42f, 0.24f, 14, (float) (-t * 18.0), 255, 224, 96, 245);
            drawGlowingBlade(poseStack, collector, spX, py + 1.04, spZ, -Math.sin(ang), 0.0, Math.cos(ang),
                    1.15f, 0.18f, 255, 165, 45, 235);
            // Faint ember arc trail behind the orbiting disc
            for (int tr = 1; tr <= 3; tr++) {
                double ta = ang - tr * 0.26;
                drawFloatingDiamond(poseStack, collector, px + Math.cos(ta) * 2.15, py + 1.02, pz + Math.sin(ta) * 2.15,
                        0.26f - tr * 0.05f, 0.14f, 255, 125, 35, 195 - tr * 45);
            }
        }

        // G. Xingqiu E / Q: Orbiting Hydro Rain Swords (thicker & brighter during Q!)
        if (pd.xingqiuSkillSwordTicks > 0 || pd.xingqiuRaincutterTicks > 0) {
            boolean inQ = pd.xingqiuRaincutterTicks > 0;
            int cnt = inQ ? 4 : 3;
            float thick = inQ ? 0.16f : 0.10f;
            float len = inQ ? 1.05f : 0.75f;
            int alpha = inQ ? 240 : 185;
            for (int i = 0; i < cnt; i++) {
                double ang = t * (inQ ? 3.2 : 2.1) + i * (Math.PI * 2.0 / cnt);
                drawFloatingDiamond(poseStack, collector, px + Math.cos(ang) * 1.25, py + 1.05, pz + Math.sin(ang) * 1.25,
                        thick, len, inQ ? 130 : 75, inQ ? 235 : 195, 255, alpha);
            }
        }

        // H. Yanfei Scarlet Seals: floating BEHIND Yanfei (not circling around!)
        if ("yanfei".equals(actId) && pd.yanfeiSealCount > 0) {
            int n = Math.min(4, pd.yanfeiSealCount);
            for (int i = 0; i < n; i++) {
                double spread = (i - (n - 1) * 0.5) * 0.42;
                double sx = px - fwdX * 0.85 + rightX * spread;
                double sy = py + 1.28 + Math.sin(t * 4.0 + i) * 0.06;
                double sz = pz - fwdZ * 0.85 + rightZ * spread;
                drawFloatingDiamond(poseStack, collector, sx, sy, sz, 0.14f, 0.22f, 255, 115, 45, 235);
            }
        }

        // I. Yun Jin 4 Static Opera Flags: Real 3D "yunjin_flags" BEHIND her (NOT spinning!), ONLY while holding E or during Q!
        if ((pd.yunjinFlagTicks > 0) || ("yunjin".equals(actId) && pd.yunjinHoldFlagTicks > 0)) {
            double fx = wx - fwdX * 0.52;
            double fy = wy + 1.32;
            double fz = wz - fwdZ * 0.52;
            com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                    poseStack, collector, camPos, "yunjin_flags",
                    fx, fy, fz, -yawRad, 0.0f, 1.18f, 255);
        }

        // J. Qiqi E Herald of Frost: Cryo ice-blue ball (NOT green!) static around her, spinning fast ONLY on tick!
        if (pd.qiqiHeraldTicks > 0) {
            double ang = pd.qiqiHeraldSpinTicks > 0 ? (t * 15.0) : (yawRad + Math.PI * 0.65);
            double qx = px + Math.cos(ang) * 1.15;
            double qy = py + 1.25 + Math.sin(t * 2.5) * 0.08;
            double qz = pz + Math.sin(ang) * 1.15;
            drawTranslucentBox(poseStack, collector, qx, qy, qz, 0.28f, 0.28f, 0.28f, 130, 232, 255, 225);
            drawFloatingDiamond(poseStack, collector, qx, qy, qz, 0.34f, 0.34f, 210, 248, 255, 195);
        }

        // K. Fischl Q Oz Bird Aura while dashing!
        if (pd.fischlOzBirdTicks > 0) {
            drawWingPair(poseStack, collector, px, py + 1.1, pz, yawRad, 1.4f, (float) Math.sin(t * 22.0) * 0.45f, 155, 65, 255, 215);
        }
    }

    // ==================== 3. HOLD-E PLACEMENT AIM PREVIEW (GEO MC & NINGGUANG) ====================

    private static void renderHoldAimPreview(Minecraft client, PoseStack poseStack,
                                             SubmitNodeCollector collector, Vec3 camPos, float t) {
        if (!ClientGenshinState.skillHoldActive || ClientGenshinState.skillHoldTicks < SkillKitRules.HOLD_THRESHOLD_TICKS) return;
        PlayerGenshinData pd = ClientGenshinState.playerData;
        if (pd == null) return;
        CharacterInstance ci = pd.getActiveCharacter();
        if (ci == null) return;

        if ("traveler_geo".equals(ci.characterId)) {
            Vec3 eye = client.player.getEyePosition();
            Vec3 look = client.player.getLookAngle();
            BlockHitResult hit = client.level.clip(new ClipContext(eye, eye.add(look.scale(14.0)),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
            Vec3 target = hit.getType() == HitResult.Type.BLOCK
                    ? Vec3.atCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                    : eye.add(look.scale(6.0));
            drawTranslucentBox(poseStack, collector, target.x - camPos.x, target.y + 0.5 - camPos.y, target.z - camPos.z,
                    2.05f, 2.05f, 2.05f, 255, 212, 72, 95);
            drawHorizontalRing(poseStack, collector, target.x - camPos.x, target.y + 0.08 - camPos.y, target.z - camPos.z,
                    1.6f, 0.16f, 16, t * 2.0f, 255, 230, 110, 220);
        } else if ("ningguang".equals(ci.characterId)) {
            Vec3 eye = client.player.getEyePosition();
            Vec3 look = client.player.getLookAngle();
            BlockHitResult hit = client.level.clip(new ClipContext(eye, eye.add(look.scale(10.0)),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
            Vec3 target = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : eye.add(look.scale(5.0));
            drawJadeScreenModel(poseStack, collector, target.x - camPos.x, target.y - camPos.y, target.z - camPos.z,
                    client.player.getYRot(), 95);
        }
    }

    // ==================== 4. WORLD CONSTRUCTS, FIELDS, PICKUPS & HOMING PROJECTILES ====================

    private static void renderWorldConstructsAndProjectiles(PoseStack poseStack, SubmitNodeCollector collector,
                                                            Vec3 camPos, float t) {
        for (GenshinNetworking.WorldZoneSnapshot z : ClientGenshinState.WORLD_ZONES) {
            if (z.kind() < 10) continue; // 0..9 handled in WorldOverlayRenderer
            double rx = z.x() - camPos.x;
            double ry = z.y() - camPos.y;
            double rz = z.z() - camPos.z;
            if (rx * rx + ry * ry + rz * rz > 64.0 * 64.0) continue;

            switch (z.kind()) {
                case GenshinNetworking.ZONE_GEO_CONSTRUCT_RUNES -> {
                    // Glowing golden rune cage & crystal accents wrapping Geo Traveler's 2×2×2 solid block!
                    drawTranslucentBox(poseStack, collector, rx, ry, rz, 2.06f, 2.06f, 2.06f, 255, 198, 55, 58);
                    drawHorizontalRing(poseStack, collector, rx, ry - 0.92, rz, 1.48f, 0.14f, 12, t * 0.5f, 255, 215, 70, 200);
                    for (int k = 0; k < 4; k++) {
                        double a = k * (Math.PI * 0.5) + 0.785;
                        drawFloatingDiamond(poseStack, collector, rx + Math.cos(a) * 1.18, ry - 0.65, rz + Math.sin(a) * 1.18,
                                0.16f, 0.48f, 255, 224, 88, 220);
                    }
                }
                case GenshinNetworking.ZONE_GEO_MC_SPIKE_RING -> {
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.1, rz, z.radius(), 0.24f, 32, t * 0.4f, 255, 208, 70, 170);
                    if (z.flags() == 1) { // Raised spikes with 3 walkable gaps!
                        int total = 24;
                        for (int i = 0; i < total; i++) {
                            int mod = i % 8;
                            if (mod == 0 || mod == 1) continue; // 3 crisp walkable gaps evenly spaced around ring!
                            double a = (Math.PI * 2.0 * i) / total;
                            drawFloatingDiamond(poseStack, collector,
                                    rx + Math.cos(a) * z.radius(), ry + 1.15, rz + Math.sin(a) * z.radius(),
                                    0.42f, 2.35f, 255, 208, 65, 225);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ELECTRO_MC_SIGIL -> {
                    double bob = Math.sin(t * 4.5 + z.x()) * 0.14;
                    drawFloatingDiamond(poseStack, collector, rx, ry + 0.65 + bob, rz, 0.26f, 0.52f, 205, 115, 255, 235);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 0.62f, 0.10f, 14, t * 3.0f, 185, 85, 255, 185);
                }
                case GenshinNetworking.ZONE_DENDRO_MC_BURST -> {
                    int form = z.flags(); // 0=base, 1=Hydro big, 2=Electro fast, 3=Pyro explode
                    float spin = form == 2 ? t * 4.5f : t * 1.1f;
                    int tint = form == 3 ? 0xFF6E38 : (form == 2 ? 0xD284FF : (form == 1 ? 0x70ECFF : 0xD8FFA8));
                    int r = (tint >> 16) & 0xFF, g = (tint >> 8) & 0xFF, b = tint & 0xFF;
                    // Static AoE circular ground indicator + real 3D Lea Lotus Lamp!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.28f, 36, 0f, 145, 240, 68, 215);
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "traveler_dendro_lamp",
                            z.x(), z.y() + 0.06, z.z(), spin, 0.0f, form == 1 ? 1.48f : 1.15f, tint, 255);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.15, rz, form == 1 ? 1.35f : 0.90f, 0.16f, 16, -spin * 1.5f, r, g, b, 195);
                }
                case GenshinNetworking.ZONE_HYDRO_MC_VORTEX -> {
                    // Giant spinning spiral Hydro vortex sphere!
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.35, rz, 1.85f, 1.85f, 1.85f, 45, 185, 255, 155);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.35, rz, 2.75f, 0.42f, 24, t * 6.5f, 110, 230, 255, 210);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.65, rz, 2.15f, 0.28f, 20, -t * 5.2f, 55, 165, 255, 185);
                }
                case GenshinNetworking.ZONE_SOURCEWATER_DROPLET -> {
                    double bob = Math.sin(t * 3.8 + z.x()) * 0.08;
                    drawTranslucentBox(poseStack, collector, rx, ry + 0.45 + bob, rz, 0.56f, 0.56f, 0.56f, 35, 130, 255, 185);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 0.45 + bob, rz, 0.20f, 0.42f, 175, 245, 255, 245);
                }
                case GenshinNetworking.ZONE_LISA_ULT_FIELD -> {
                    // Purple rose circular ground indicator + floating purple Rose Lantern overhead!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 36, t * 0.8f, 185, 85, 255, 220);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius() * 0.55f, 0.16f, 24, -t * 1.2f, 225, 135, 255, 175);
                    double ly = ry + 2.6 + Math.sin(t * 3.2) * 0.12;
                    drawFloatingDiamond(poseStack, collector, rx, ly, rz, 0.42f, 0.72f, 195, 95, 255, 240);
                    drawHorizontalRing(poseStack, collector, rx, ly, rz, 0.78f, 0.12f, 12, t * 3.5f, 235, 185, 255, 215);
                }
                case GenshinNetworking.ZONE_LISA_HOLD_CIRCLES -> {
                    // 4 purple magic circles connected by lightning around Lisa while holding E!
                    double[][] pts = new double[4][2];
                    for (int i = 0; i < 4; i++) {
                        double a = t * 1.6 + i * (Math.PI * 0.5);
                        pts[i][0] = rx + Math.cos(a) * 3.6;
                        pts[i][1] = rz + Math.sin(a) * 3.6;
                        drawHorizontalRing(poseStack, collector, pts[i][0], ry + 0.15, pts[i][1], 1.45f, 0.22f, 18, t * 3.5f, 198, 95, 255, 225);
                    }
                    // Lightning connections linking the 4 circles!
                    for (int i = 0; i < 4; i++) {
                        int nxt = (i + 1) % 4;
                        drawLightningSegment(poseStack, collector,
                                pts[i][0], ry + 0.45, pts[i][1], pts[nxt][0], ry + 0.45, pts[nxt][1], 225, 145, 255, 230);
                    }
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.25f, 36, -t * 1.4f, 175, 75, 255, 190);
                }
                case GenshinNetworking.ZONE_FISCHL_OZ -> {
                    float yawR = -(float) Math.toRadians(z.flags() & 0xFFFF);
                    double bob = Math.sin(t * 4.5) * 0.14;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "fischl_oz",
                            z.x(), z.y() + 1.45 + bob, z.z(), yawR, 0.0f, 1.15f, 255);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.40 + bob, rz, 0.72f, 0.10f, 16, t * 3.5f, 185, 95, 255, 165);
                }
                case GenshinNetworking.ZONE_SUCROSE_BUTTERFLY -> {
                    // Real 3D Anemo Hypostasis Butterfly (pulses & surges larger on proc flap!) + expanded AoE ground ring!
                    boolean hardFlap = (z.flags() & 1) != 0;
                    float scalePulse = hardFlap ? (1.68f + (float) Math.sin(t * 22.0f) * 0.18f) : (1.38f + (float) Math.sin(t * 5.0f) * 0.07f);
                    double bob = Math.sin(t * 3.0) * 0.16;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "sucrose_hypostasis",
                            z.x(), z.y() + 1.45 + bob, z.z(), (float) Math.sin(t * 1.1) * 0.35f, 0.0f,
                            scalePulse, hardFlap ? 0xD8FFF5 : 0xAAFFE8, 225);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.30f, 40, t * 1.4f, 110, 245, 204, hardFlap ? 235 : 185);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.18, rz, z.radius() * 0.58f, 0.16f, 28, -t * 2.2f, 175, 255, 232, 165);
                }
                case GenshinNetworking.ZONE_DIONA_CRYO_FIELD -> {
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.30f, 36, t * 0.8f, 145, 232, 255, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius() * 0.48f, 0.16f, 20, -t * 1.2f, 220, 248, 255, 185);
                }
                case GenshinNetworking.ZONE_ROSARIA_SPEAR_FIELD -> {
                    // Giant glowing Cryo Spear embedded upright in ground + icy ground circle!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.32f, 36, -t * 0.9f, 130, 225, 255, 210);
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.8, rz, 0.18f, 3.6f, 0.18f, 180, 240, 255, 235);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 3.65, rz, 0.48f, 1.15f, 140, 232, 255, 240);
                }
                case GenshinNetworking.ZONE_JEAN_DANDELION_FIELD -> {
                    // Visible static glowing Anemo Dandelion circle!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 40, 0f, 115, 245, 205, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.72f, 0.14f, 28, t * 0.9f, 195, 255, 235, 175);
                }
                case GenshinNetworking.ZONE_MONA_PHANTOM -> {
                    // Static glowing cyan chibi witch hologram on astrolabe base (matching mona E.jpg!)
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.35, rz, 0.85f, 0.14f, 16, t * 2.2f, 255, 215, 105, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.38, rz, 0.58f, 0.10f, 14, -t * 3.0f, 95, 205, 255, 220);
                    // Glowing cyan chibi silhouette + wide witch hat!
                    drawTranslucentBox(poseStack, collector, rx, ry + 0.95, rz, 0.48f, 0.62f, 0.48f, 80, 195, 255, 195);
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.48, rz, 0.44f, 0.44f, 0.44f, 130, 225, 255, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.72, rz, 0.62f, 0.28f, 16, 0f, 95, 205, 255, 230);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 2.02, rz, 0.28f, 0.42f, 145, 232, 255, 225);
                }
                case GenshinNetworking.ZONE_VENTI_BLACK_HOLE -> {
                    // Real 3D Venti Stormeye + dark singularity core & swirling teal accretion rings!
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "venti_stormeye",
                            z.x(), z.y() + 1.65, z.z(), t * 4.5f, 0.0f, 1.45f, 0xA8FFE8, 220);
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.65, rz, 0.95f, 0.95f, 0.95f, 8, 18, 24, 240);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.65, rz, 2.55f, 0.42f, 28, t * 7.5f, 95, 248, 205, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 1.65, rz, 4.10f, 0.25f, 32, -t * 5.0f, 55, 215, 180, 155);
                }
                case GenshinNetworking.ZONE_VENTI_UPDRAFT -> {
                    // Tall swirling vertical wind-updraft rings rising 9 blocks!
                    for (int k = 0; k < 5; k++) {
                        float h = ((t * 3.5f + k * 1.8f) % 9.0f);
                        drawHorizontalRing(poseStack, collector, rx, ry + h, rz, z.radius() * (0.65f + 0.05f * h),
                                0.16f, 24, t * 4.0f + k, 155, 255, 228, 175);
                    }
                }
                case GenshinNetworking.ZONE_KLEE_MINE -> {
                    double bounce = Math.abs(Math.sin(t * 7.0 + z.x())) * 0.18;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "klee_jumpy",
                            z.x(), z.y() + 0.05 + bounce, z.z(), t * 2.4f, 0.0f, 0.55f, 255);
                }
                case GenshinNetworking.ZONE_ALBEDO_ISOTOMA -> {
                    // Visible golden Geo area range + real 3D Solar Isotoma elevator flower staying solid & lifted!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.28f, 40, t * 0.4f, 255, 212, 75, 195);
                    int liftedBlocks = (int) Math.round(((z.flags() & 0xFF) / 40.0) * 4.0);
                    double flowerY = liftedBlocks > 0 ? (Math.floor(z.y()) + liftedBlocks) : (z.y() + 0.05);
                    double relFlowerY = flowerY - camPos.y;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "albedo_flower",
                            z.x(), flowerY + 0.04, z.z(), t * 0.85f, 0.0f, 1.55f, 255);
                    drawHorizontalRing(poseStack, collector, rx, relFlowerY + 0.08, rz, 1.65f, 0.28f, 16, -t * 1.1f, 255, 224, 98, 225);
                }
                case GenshinNetworking.ZONE_XIANGLING_GUOBA -> {
                    // Authentic baked 3D Guoba model facing target direction!
                    float yawR = (float) Math.toRadians(-(z.flags() & 0xFFFF));
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "xiangling_guoba", z.x(), z.y() + 0.04, z.z(),
                            yawR, 0.0f, 1.05f, 255);
                }
                case GenshinNetworking.ZONE_GUOBA_CHILI -> {
                    double bob = Math.sin(t * 5.0) * 0.10;
                    drawFloatingDiamond(poseStack, collector, rx, ry + 0.38 + bob, rz, 0.18f, 0.42f, 255, 45, 25, 245);
                    drawTranslucentBox(poseStack, collector, rx, ry + 0.62 + bob, rz, 0.08f, 0.14f, 0.08f, 80, 225, 65, 240);
                }
                case GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN -> {
                    float yawR = -(float) Math.toRadians(z.flags() & 0xFFFF);
                    // Tall, grand, translucent golden Jade Screen (~6.7 wide × ~4.8 blocks tall!)
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "ningguang_screen",
                            z.x(), z.y() + 0.04, z.z(), yawR, 0.0f, 2.05f, 0xFFFFFF, 246);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, 2.85f, 0.24f, 24, t * 0.6f, 255, 222, 105, 175);
                }
                case GenshinNetworking.ZONE_CHONGYUN_FROST_FIELD -> {
                    // Ice-blue Frost Field circle + glowing geometric Cryo sigil right at center!
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 36, 0f, 130, 230, 255, 215);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.13, rz, 1.85f, 0.22f, 8, t * 0.8f, 195, 245, 255, 235);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 0.25, rz, 0.95f, 0.16f, 215, 250, 255, 225);
                }
                case GenshinNetworking.ZONE_YAOYAO_YUEGUI -> {
                    double hop = Math.abs(Math.sin(t * 6.0 + z.x())) * 0.16;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "yaoyao_yuegui",
                            z.x(), z.y() + 0.04 + hop, z.z(), (float) Math.sin(t * 2.0 + z.x()) * 0.4f, 0.0f, 0.95f, 255);
                }
                case GenshinNetworking.ZONE_KEQING_ULT_ARENA -> {
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.44f, 44, t * 2.6f, 195, 105, 255, 235);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.65f, 0.22f, 32, -t * 3.2f, 230, 170, 255, 205);
                }
                case GenshinNetworking.ZONE_ZHONGLI_STELE -> {
                    // Real 3D Zhongli Stone Stele + golden Geo resonance rings!
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "zhongli_stele",
                            z.x(), z.y() + 0.02, z.z(), 0.0f, 0.0f, 1.65f, 255);
                    for (int k = 0; k < 3; k++) {
                        drawHorizontalRing(poseStack, collector, rx, ry + 0.8 + k * 1.25, rz, 0.82f, 0.10f, 4, 0.785f, 255, 218, 85, 215);
                    }
                }
                case GenshinNetworking.ZONE_ZHONGLI_METEOR_WARN -> {
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.42f, 40, t * 3.0f, 255, 195, 52, 235);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.5f, 0.24f, 24, -t * 4.0f, 255, 235, 125, 215);
                }
                case GenshinNetworking.ZONE_ZHONGLI_METEOR_FALL -> {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedAt(
                            poseStack, collector, camPos, "zhongli_meteor",
                            z.x(), z.y(), z.z(), t * 1.8f, t * 0.9f, 2.35f, 255);
                    drawHorizontalRing(poseStack, collector, rx, ry, rz, 2.4f, 0.32f, 20, -t * 4.5f, 255, 205, 65, 195);
                }
                case GenshinNetworking.ZONE_GANYU_CRYO_DOMAIN -> {
                    // Sacred Cryo Pearl floating +5.5 blocks overhead + huge 10-block Cryo circle on ground!
                    double pyPearl = ry + 5.5 + Math.sin(t * 2.5) * 0.18;
                    drawTranslucentBox(poseStack, collector, rx, pyPearl, rz, 1.35f, 1.35f, 1.35f, 125, 228, 255, 225);
                    drawHorizontalRing(poseStack, collector, rx, pyPearl, rz, 1.85f, 0.20f, 20, t * 2.5f, 215, 248, 255, 225);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.36f, 44, t * 0.6f, 130, 230, 255, 215);
                }
                case GenshinNetworking.ZONE_DILUC_PHOENIX -> {
                    // Real 3D blazing Dawn Phoenix flying strictly OUTWARD away from Diluc!
                    float yawR = -(float) Math.toRadians(z.flags() & 0xFFFF);
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "diluc_phoenix",
                            z.x(), z.y() + 1.05, z.z(), yawR, 0.0f, 1.85f, 0xFF9C42, 240);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.25, rz, 2.45f, 0.35f, 20, t * 6.0f, 255, 118, 35, 175);
                }
                case GenshinNetworking.ZONE_CHONGYUN_GIANT_SWORD -> {
                    // Giant glowing translucent Cryo claymore falling diagonally!
                    drawTranslucentBox(poseStack, collector, rx, ry, rz, 0.58f, 3.4f, 0.22f, 145, 232, 255, 230);
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.35, rz, 1.35f, 0.28f, 0.30f, 205, 245, 255, 240);
                }
                case GenshinNetworking.ZONE_GANYU_ICICLE_DROP -> {
                    drawFloatingDiamond(poseStack, collector, rx, ry, rz, 0.45f, 2.2f, 155, 238, 255, 235);
                }
                case GenshinNetworking.ZONE_HOMING_PROJECTILE -> {
                    int elOrd = (z.flags() >>> 24) & 0xFF;
                    Element el = (elOrd >= 0 && elOrd < Element.values().length) ? Element.values()[elOrd] : Element.PYRO;
                    int rgb = el.rgbColor();
                    int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                    drawFloatingDiamond(poseStack, collector, rx, ry, rz, 0.28f, 0.52f, r, g, b, 240);
                    drawTranslucentBox(poseStack, collector, rx, ry, rz, 0.22f, 0.22f, 0.22f, 255, 255, 255, 220);
                }
                default -> {}
            }
        }
    }

    // ==================== 5. ONE-SHOT SPECIAL SKILL/BURST VFX (KINDS 30..46) ====================

    private static void renderOneShotSpecialVfx(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos, long now) {
        for (ClientGenshinState.ActiveSkillVfx vfx : ClientGenshinState.ACTIVE_VFX) {
            if (vfx.kind < 30) continue;
            long age = now - vfx.createdMs;
            if (age < 0 || age > vfx.durationMs) continue;
            float p = age / (float) Math.max(1L, vfx.durationMs);
            float fade = 1.0f - p;
            int r = (vfx.rgbColor >> 16) & 0xFF;
            int g = (vfx.rgbColor >> 8) & 0xFF;
            int b = vfx.rgbColor & 0xFF;
            int alpha = (int) (235 * fade);
            double rx = vfx.x - camPos.x;
            double ry = vfx.y - camPos.y;
            double rz = vfx.z - camPos.z;

            switch (vfx.kind) {
                case GenshinNetworking.SkillVfxPayload.CHAIN_LIGHTNING_ARC -> {
                    double dx = -Math.sin(vfx.yawRad) * Math.cos(vfx.pitchRad) * vfx.radius;
                    double dy = -Math.sin(vfx.pitchRad) * vfx.radius;
                    double dz = Math.cos(vfx.yawRad) * Math.cos(vfx.pitchRad) * vfx.radius;
                    drawLightningSegment(poseStack, collector, rx, ry, rz, rx + dx, ry + dy, rz + dz, r, g, b, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.DENDRO_FAN_SLASH -> {
                    // Wide bright lime-green fan of razor leaves (matching dendro traveller E.png!)
                    for (int i = -4; i <= 4; i++) {
                        double ang = vfx.yawRad + i * 0.14;
                        double dx = -Math.sin(ang), dz = Math.cos(ang);
                        drawGlowingBlade(poseStack, collector, rx, ry, rz, dx, 0.04 * (i % 2), dz,
                                vfx.radius * (0.75f + 0.35f * p), 0.38f, 155, 248, 65, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.DENDRO_LOTUS_BLOOM_HIT -> {
                    // Big opening green lotus burst on Hydro-transfigured Dendro MC Q hit!
                    float rad = vfx.radius * (0.35f + 0.75f * p);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, rad, 0.45f, 12, p * 1.4f, 130, 248, 85, alpha);
                    for (int i = 0; i < 6; i++) {
                        double a = (Math.PI * 2.0 * i) / 6.0 + p * 0.5;
                        drawFloatingDiamond(poseStack, collector, rx + Math.cos(a) * rad * 0.65, ry + 0.55 + p * 0.6,
                                rz + Math.sin(a) * rad * 0.65, 0.45f, 0.95f, 155, 255, 110, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.DENDRO_SKY_STRIKE -> {
                    // Straight instant Dendro beam striking down from sky (Electro-transfigured Dendro MC Q!)
                    drawTranslucentBox(poseStack, collector, rx, ry + 4.5, rz, 0.48f, 9.0f, 0.48f, 145, 255, 85, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, vfx.radius, 0.25f, 18, p * 3f, 185, 255, 125, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.NATLAN_SPIKED_BURST -> {
                    drawSpikedRing(poseStack, collector, rx, ry + 0.2, rz, vfx.radius * (0.4f + 0.7f * p), 14, p * 2.0f, 255, 105, 35, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.MONA_ASTROLABE_CA -> {
                    // Stacked glowing cyan 8-point star + crescent moon + constellation orb (matching mona charged attack.jpg!)
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, vfx.radius * (0.5f + 0.5f * p), 0.30f, 24, p * 2f, 75, 205, 255, alpha);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 1.0, rz, 0.42f, 0.42f, 125, 230, 255, alpha);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 1.85, rz, 0.52f, 0.52f, 165, 242, 255, alpha);
                    drawFloatingDiamond(poseStack, collector, rx, ry + 2.85, rz, 0.72f, 0.72f, 210, 250, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.KLEE_LASER_FLOWER -> {
                    // Real 3D Klee Sparks 'n' Splash floating laser flower behind player facing enemy!
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "klee_spark",
                            vfx.x, vfx.y, vfx.z, vfx.yawRad + p * 3.0f, 0.0f, 1.05f, 0xFFE6C8, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry, rz, 0.85f, 0.18f, 12, p * 4f, 255, 215, 85, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.ALBEDO_FLOWER_BOOM -> {
                    float rad = vfx.radius * (0.3f + 0.8f * p);
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderNamedTintedAt(
                            poseStack, collector, camPos, "albedo_blossom",
                            vfx.x, vfx.y + 0.12, vfx.z, p * 2.0f, 0.0f, 1.15f + p * 0.45f, 0xFFF4C4, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.2, rz, rad, 0.35f, 12, p * 1.5f, 255, 215, 72, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.XINYAN_ROCK_FLAMES -> {
                    // 7 rock-concert pyrotechnic fire jets erupting vertically in a ring around Xinyan (matching xinyan ult.jpg!)
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, vfx.radius, 0.38f, 32, p * 2f, 255, 88, 32, alpha);
                    for (int i = 0; i < 7; i++) {
                        double a = (Math.PI * 2.0 * i) / 7.0;
                        float h = 5.2f * (0.4f + 0.6f * (float) Math.sin(p * Math.PI));
                        drawTranslucentBox(poseStack, collector, rx + Math.cos(a) * (vfx.radius * 0.72), ry + h * 0.5,
                                rz + Math.sin(a) * (vfx.radius * 0.72), 0.62f, h, 0.62f, 255, 115, 28, alpha);
                        drawTranslucentBox(poseStack, collector, rx + Math.cos(a) * (vfx.radius * 0.72), ry + h * 0.5,
                                rz + Math.sin(a) * (vfx.radius * 0.72), 0.32f, h * 0.95f, 0.32f, 255, 238, 125, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.YANFEI_SEAL_STAMP -> {
                    // Sculpted blazing red-white trapezoid seal base + horned Xiezhi/deer figurine crest slamming down (matching yanfei.webp!)
                    float dropY = (1.0f - Math.min(1.0f, p * 3.5f)) * 2.8f;
                    drawTranslucentBox(poseStack, collector, rx, ry + 0.55 + dropY, rz, 1.75f, 1.1f, 1.75f, 255, 125, 65, alpha);
                    drawTranslucentBox(poseStack, collector, rx, ry + 0.55 + dropY, rz, 1.45f, 0.95f, 1.45f, 255, 225, 195, alpha);
                    // Horned Xiezhi/deer figurine atop the seal!
                    drawTranslucentBox(poseStack, collector, rx, ry + 1.42 + dropY, rz, 0.85f, 0.72f, 1.15f, 255, 195, 160, alpha);
                    drawFloatingDiamond(poseStack, collector, rx - 0.25, ry + 1.98 + dropY, rz, 0.10f, 0.38f, 255, 240, 210, alpha);
                    drawFloatingDiamond(poseStack, collector, rx + 0.25, ry + 1.98 + dropY, rz, 0.10f, 0.38f, 255, 240, 210, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, vfx.radius, 0.32f, 24, p * 2f, 255, 95, 35, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.KEQING_CLONE_SLASH -> {
                    // Rapid simultaneous criss-crossing Electro afterimage slashes across Keqing's wide Starward Sword arena!
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    double pTilt = (vfx.variant % 3 == 0 ? 0.26 : (vfx.variant % 3 == 1 ? -0.24 : 0.08));
                    drawGlowingBlade(poseStack, collector, rx - dx * (vfx.radius * 0.72), ry + 0.35, rz - dz * (vfx.radius * 0.72),
                            dx, pTilt, dz, vfx.radius * 1.65f, 0.34f, 210, 125, 255, alpha);
                    drawGlowingBlade(poseStack, collector, rx - dx * (vfx.radius * 0.65), ry + 0.35, rz - dz * (vfx.radius * 0.65),
                            dx, pTilt, dz, vfx.radius * 1.50f, 0.13f, 252, 235, 255, alpha);
                    // Secondary cross-cut flash so multiple slashes blaze visibly at the exact same instant!
                    double cYaw = vfx.yawRad + 0.85;
                    double cdx = -Math.sin(cYaw), cdz = Math.cos(cYaw);
                    drawGlowingBlade(poseStack, collector, rx - cdx * (vfx.radius * 0.55), ry + 0.55, rz - cdz * (vfx.radius * 0.55),
                            cdx, -pTilt, cdz, vfx.radius * 1.25f, 0.20f, 235, 165, 255, (int) (alpha * 0.85f));
                }
                case GenshinNetworking.SkillVfxPayload.KEQING_FINAL_SLASH -> {
                    // Massive final diagonal-horizontal Electro splash cut!
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    drawGlowingBlade(poseStack, collector, rx - dx * vfx.radius, ry, rz - dz * vfx.radius,
                            dx, 0.22, dz, vfx.radius * 2.1f, 0.85f, 235, 165, 255, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry - 0.5, rz, vfx.radius * 1.15f, 0.55f, 36, p * 2f, 195, 95, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.XIAO_PLUNGE_SPEARS -> {
                    // Big teal Anemo ground circle + ring of outward diagonally-pointing translucent Anemo polearms (matching xiao ult.webp!)
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, vfx.radius, 0.42f, 36, p * 1.2f, 55, 225, 185, alpha);
                    for (int i = 0; i < 8; i++) {
                        double a = (Math.PI * 2.0 * i) / 8.0 + 0.3;
                        double dx = Math.cos(a), dz = Math.sin(a);
                        drawGlowingBlade(poseStack, collector, rx + dx * 1.2, ry + 0.2, rz + dz * 1.2,
                                dx * 0.55, 0.85, dz * 0.55, 3.6f, 0.22f, 75, 235, 195, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.TARTAGLIA_MELEE_SLASH -> {
                    // Bold crossing dual-dagger Hydro slashes!
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    double rX = -dz, rZ = dx;
                    drawGlowingBlade(poseStack, collector, rx - rX * (vfx.radius * 0.6), ry + 0.2, rz - rZ * (vfx.radius * 0.6),
                            rX, 0.25, rZ, vfx.radius * 1.35f, 0.52f, 65, 195, 255, alpha);
                    drawGlowingBlade(poseStack, collector, rx + rX * (vfx.radius * 0.6), ry - 0.2, rz + rZ * (vfx.radius * 0.6),
                            -rX, 0.25, -rZ, vfx.radius * 1.35f, 0.45f, 155, 235, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.QIQI_ULT_CIRCLE -> {
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, vfx.radius * (0.4f + 0.65f * p), 0.45f, 36, p * 1.5f, 145, 235, 255, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, vfx.radius * 0.55f, 0.24f, 12, -p * 2.0f, 215, 248, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.EULA_LIGHTFALL_BOOM -> {
                    // Giant plunging Cryo Lightfall Sword + blazing white-cyan shockwave!
                    drawTranslucentBox(poseStack, collector, rx, ry + 2.8, rz, 0.85f, 5.6f, 0.28f, 175, 240, 255, alpha);
                    drawHorizontalRing(poseStack, collector, rx, ry + 0.2, rz, vfx.radius * (0.3f + 0.85f * p), 0.65f, 40, p * 2f, 215, 245, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.SUCROSE_WIND_UP -> {
                    for (int k = 0; k < 3; k++) {
                        drawHorizontalRing(poseStack, collector, rx, ry + 0.2 + p * 3.8 + k * 0.75, rz,
                                vfx.radius * (0.45f + 0.45f * p), 0.24f, 24, p * 6f + k, 120, 250, 210, alpha);
                    }
                }
                default -> {}
            }
        }
    }

    // ==================== 6. GEOMETRY PRIMITIVES ====================

    private static void drawJadeScreenModel(PoseStack poseStack, SubmitNodeCollector collector,
                                            double x, double y, double z, float yawDeg, int alpha) {
        double rad = Math.toRadians(yawDeg);
        // Right vector along screen width (always vertical, never tilted horizontally!)
        double rightX = Math.cos(rad);
        double rightZ = Math.sin(rad);
        float halfW = 3.35f;
        float h = 4.65f;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            float x0 = (float) (-rightX * halfW), z0 = (float) (-rightZ * halfW);
            float x1 = (float) (rightX * halfW), z1 = (float) (rightZ * halfW);
            // Main translucent pale-gold jade silk curtain (double-sided!)
            emitDoubleQuad(vc, pose, x0, 0.1f, z0, x1, 0.1f, z1, x1, h, z1, x0, h, z0, 255, 224, 132, alpha);
            // Ornate solid gold top bar + bottom trim + vertical divider ribs (matching Ningguang E.png!)
            emitDoubleQuad(vc, pose, x0, h - 0.18f, z0, x1, h - 0.18f, z1, x1, h + 0.16f, z1, x0, h + 0.16f, z0, 255, 198, 48, 240);
            emitDoubleQuad(vc, pose, x0, 0.05f, z0, x1, 0.05f, z1, x1, 0.22f, z1, x0, 0.22f, z0, 255, 228, 155, 220);
            // Glowing white-gold circular emblem at center of screen!
            float cx0 = (float) (-rightX * 0.85f), cz0 = (float) (-rightZ * 0.85f);
            float cx1 = (float) (rightX * 0.85f), cz1 = (float) (rightZ * 0.85f);
            emitDoubleQuad(vc, pose, cx0, 1.0f, cz0, cx1, 1.0f, cz1, cx1, 2.55f, cz1, cx0, 2.55f, cz0, 255, 248, 210, Math.min(240, alpha + 45));
        });
        poseStack.popPose();
    }

    private static void drawWingPair(PoseStack poseStack, SubmitNodeCollector collector,
                                     double x, double y, double z, float yawRad, float span, float flapRad,
                                     int r, int g, int b, int a) {
        double rx = Math.cos(yawRad), rz = Math.sin(yawRad);
        double fx = -Math.sin(yawRad), fz = Math.cos(yawRad);
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            float dy = (float) Math.sin(flapRad) * span * 0.75f;
            float dx = (float) Math.cos(flapRad) * span;
            // Right wing
            emitDoubleQuad(vc, pose,
                    0f, 0.15f, 0f,
                    (float) (rx * dx - fx * 0.25f), dy + 0.35f, (float) (rz * dx - fz * 0.25f),
                    (float) (rx * dx * 0.85f - fx * 0.75f), dy - 0.35f, (float) (rz * dx * 0.85f - fz * 0.75f),
                    (float) (-fx * 0.35f), -0.25f, (float) (-fz * 0.35f), r, g, b, a);
            // Left wing
            emitDoubleQuad(vc, pose,
                    0f, 0.15f, 0f,
                    (float) (-rx * dx - fx * 0.25f), dy + 0.35f, (float) (-rz * dx - fz * 0.25f),
                    (float) (-rx * dx * 0.85f - fx * 0.75f), dy - 0.35f, (float) (-rz * dx * 0.85f - fz * 0.75f),
                    (float) (-fx * 0.35f), -0.25f, (float) (-fz * 0.35f), r, g, b, a);
        });
        poseStack.popPose();
    }

    static void drawGlowingBlade(PoseStack poseStack, SubmitNodeCollector collector,
                                         double x, double y, double z, double dx, double dy, double dz,
                                         float len, float width, int r, int g, int b, int a) {
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-4) return;
        float ux = (float) (dx / l * len), uy = (float) (dy / l * len), uz = (float) (dz / l * len);
        float px = (float) (-dz / l * width * 0.5), pz = (float) (dx / l * width * 0.5);
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            emitDoubleQuad(vc, pose, -px, 0, -pz, px, 0, pz, ux + px * 0.35f, uy, uz + pz * 0.35f, ux - px * 0.35f, uy, uz - pz * 0.35f, r, g, b, a);
            emitDoubleQuad(vc, pose, 0, -width * 0.45f, 0, 0, width * 0.45f, 0, ux, uy + width * 0.2f, uz, ux, uy - width * 0.2f, uz,
                    Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40), a);
        });
        poseStack.popPose();
    }

    static void drawLightningSegment(PoseStack poseStack, SubmitNodeCollector collector,
                                             double x0, double y0, double z0, double x1, double y1, double z1,
                                             int r, int g, int b, int a) {
        poseStack.pushPose();
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            int segs = 5;
            double px = x0, py = y0, pz = z0;
            for (int i = 1; i <= segs; i++) {
                double f = i / (double) segs;
                double jit = (i == segs) ? 0.0 : ((i % 2 == 0 ? 1 : -1) * 0.22);
                double nx = x0 + (x1 - x0) * f + jit;
                double ny = y0 + (y1 - y0) * f + jit * 0.6;
                double nz = z0 + (z1 - z0) * f - jit;
                float w = 0.09f;
                emitDoubleQuad(vc, pose, (float) px, (float) (py - w), (float) pz, (float) px, (float) (py + w), (float) pz,
                        (float) nx, (float) (ny + w), (float) nz, (float) nx, (float) (ny - w), (float) nz, r, g, b, a);
                emitDoubleQuad(vc, pose, (float) (px - w), (float) py, (float) pz, (float) (px + w), (float) py, (float) pz,
                        (float) (nx + w), (float) ny, (float) nz, (float) (nx - w), (float) ny, (float) nz, 240, 225, 255, a);
                px = nx; py = ny; pz = nz;
            }
        });
        poseStack.popPose();
    }

    static void drawSpikedRing(PoseStack poseStack, SubmitNodeCollector collector,
                                       double x, double y, double z, float radius, int spikes, float rotRad,
                                       int r, int g, int b, int a) {
        drawHorizontalRing(poseStack, collector, x, y, z, radius, 0.24f, spikes * 2, rotRad, r, g, b, a);
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            for (int i = 0; i < spikes; i++) {
                double a0 = rotRad + (Math.PI * 2.0 * i) / spikes;
                double a1 = rotRad + (Math.PI * 2.0 * (i + 0.5)) / spikes;
                double a2 = rotRad + (Math.PI * 2.0 * (i + 1.0)) / spikes;
                float x0 = (float) (Math.cos(a0) * radius), z0 = (float) (Math.sin(a0) * radius);
                float xt = (float) (Math.cos(a1) * (radius + 0.65f)), zt = (float) (Math.sin(a1) * (radius + 0.65f));
                float x2 = (float) (Math.cos(a2) * radius), z2 = (float) (Math.sin(a2) * radius);
                emitDoubleQuad(vc, pose, x0, 0f, z0, x2, 0f, z2, xt, 0.14f, zt, xt, 0.14f, zt, 255, 210, 95, a);
            }
        });
        poseStack.popPose();
    }

    static void drawHorizontalRing(PoseStack poseStack, SubmitNodeCollector collector,
                                           double x, double y, double z, float radius, float bandW, int segs,
                                           float rotRad, int r, int g, int b, int a) {
        float inner = Math.max(0.05f, radius - bandW * 0.5f);
        float outer = radius + bandW * 0.5f;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            for (int i = 0; i < segs; i++) {
                double a0 = rotRad + (Math.PI * 2.0 * i) / segs;
                double a1 = rotRad + (Math.PI * 2.0 * (i + 1)) / segs;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                emitDoubleQuad(vc, pose,
                        c0 * inner, 0f, s0 * inner, c0 * outer, 0f, s0 * outer,
                        c1 * outer, 0f, s1 * outer, c1 * inner, 0f, s1 * inner, r, g, b, a);
            }
        });
        poseStack.popPose();
    }

    static void drawFloatingDiamond(PoseStack poseStack, SubmitNodeCollector collector,
                                            double x, double y, double z, float halfW, float halfH,
                                            int r, int g, int b, int a) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            emitDoubleQuad(vc, pose, 0, halfH, 0, halfW, 0, 0, 0, -halfH, 0, -halfW, 0, 0, r, g, b, a);
            emitDoubleQuad(vc, pose, 0, halfH, 0, 0, 0, halfW, 0, -halfH, 0, 0, 0, -halfW, r, g, b, a);
        });
        poseStack.popPose();
    }

    static void drawTranslucentBox(PoseStack poseStack, SubmitNodeCollector collector,
                                           double x, double y, double z, float sx, float sy, float sz,
                                           int r, int g, int b, int a) {
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
            emitDoubleQuad(vc, pose, -hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz, r, g, b, a);
            emitDoubleQuad(vc, pose, hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz, r, g, b, a);
            emitDoubleQuad(vc, pose, -hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz, r, g, b, a);
            emitDoubleQuad(vc, pose, hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz, r, g, b, a);
            emitDoubleQuad(vc, pose, -hx, hy, -hz, -hx, hy, hz, hx, hy, hz, hx, hy, -hz, r, g, b, a);
            emitDoubleQuad(vc, pose, -hx, -hy, hz, -hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, r, g, b, a);
        });
        poseStack.popPose();
    }

    static void emitQuad(VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 int r, int g, int b, int a) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a);
    }

    static void emitDoubleQuad(VertexConsumer vc, PoseStack.Pose pose,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float x2, float y2, float z2, float x3, float y3, float z3,
                                       int r, int g, int b, int a) {
        // RenderTypes.debugQuads() already sets withCull(false), so single-sided emission
        // eliminates coplanar Moment-OIT double-overdraw and layer sorting glitches!
        emitQuad(vc, pose, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, b, a);
    }
}
