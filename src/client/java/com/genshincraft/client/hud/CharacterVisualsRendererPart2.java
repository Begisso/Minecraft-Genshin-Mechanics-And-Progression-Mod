package com.genshincraft.client.hud;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.render.Genshin3DSkillObjRenderer;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * 60 FPS 3D Renderer Part 2: renders ALL Liyue/Inazuma/Sumeru/Fontaine/Natlan/Snezhnaya/Nod-Krai
 * enemy marks (Hu Tao Blood Blossom, Yoimiya Aurous Blaze, Yelan Hydro Thread Tether),
 * player-attached visuals (Yelan self-spinning Dice, Sayu rolling ball, Gorou moving circle,
 * Kuki expanding 7-knife chain, Kirara wall-crawling 3D Catbox, Candace static front shield,
 * Layla 0..4 stars, Alhaitham 1..3 emerald mirrors, Freminet Pers penguin, Lyney hat crawl,
 * Kachina mounted Turbo Twirly, Mualani Sharky Surfboard, Sandrone Maid Automaton),
 * all world zones (42..78), and all one-shot VFX (47..65)!
 */
public final class CharacterVisualsRendererPart2 {
    /** Smooth frame-rate position cache for moving/player-following WorldZones so they NEVER jitter at 20 TPS! */
    private static final Map<Integer, Vec3> SMOOTH_ZONE_POS = new java.util.HashMap<>();

    private CharacterVisualsRendererPart2() {}

    public static void renderAll(Minecraft client, PoseStack poseStack, SubmitNodeCollector collector,
                                 Font font, CameraRenderState camera, Vec3 camPos, long now, float t, float pt) {
        renderEnemyMarksPart2(client, poseStack, collector, camera, camPos, t, pt);
        renderPlayerAttachedPart2(client, poseStack, collector, camPos, t, pt);
        renderWorldZonesPart2(client, poseStack, collector, camPos, t, pt);
        renderOneShotVfxPart2(poseStack, collector, camPos, now);
    }

    private static Vec3 smoothMovingZonePos(int key, double tx, double ty, double tz) {
        Vec3 target = new Vec3(tx, ty, tz);
        Vec3 prev = SMOOTH_ZONE_POS.get(key);
        if (prev == null || prev.distanceToSqr(target) > 144.0) {
            SMOOTH_ZONE_POS.put(key, target);
            return target;
        }
        Vec3 next = prev.lerp(target, 0.35);
        SMOOTH_ZONE_POS.put(key, next);
        return next;
    }

    // ==================== 1. ENEMY MARKS (HU TAO FLOWER, YOIMIYA FIRE FLOWER, YELAN SELF-THREAD) ====================

    private static void renderEnemyMarksPart2(Minecraft client, PoseStack poseStack, SubmitNodeCollector collector,
                                              CameraRenderState camera, Vec3 camPos, float t, float pt) {
        Player player = client.player;

        for (Map.Entry<Integer, ClientGenshinState.EntityAuraSnapshot> e : ClientGenshinState.ENTITY_AURAS.entrySet()) {
            ClientGenshinState.EntityAuraSnapshot snap = e.getValue();
            boolean huTao = snap.huTaoBloom();
            boolean yoimiya = snap.yoimiyaBlaze();
            boolean yelan = snap.yelanMarked();
            if (!huTao && !yoimiya && !yelan) continue;

            Entity ent = client.level.getEntity(e.getKey());
            if (!(ent instanceof LivingEntity mob) || !mob.isAlive() || mob == player) continue;
            if (mob.distanceToSqr(player) > 48.0 * 48.0) continue;

            Vec3 mp = mob.getPosition(pt);
            double mx = mp.x - camPos.x;
            double my = mp.y + mob.getBbHeight() * 0.62 - camPos.y;
            double mz = mp.z - camPos.z;

            // Hu Tao Blood Blossom: glowing crimson-scarlet 5-petal plum blossom rotating on affected enemy!
            if (huTao) {
                poseStack.pushPose();
                poseStack.translate(mx, my + 0.15, mz);
                poseStack.rotate(camera.orientation);
                collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
                    float spin = t * 2.2f;
                    for (int p = 0; p < 5; p++) {
                        double a = spin + p * (Math.PI * 2.0 / 5.0);
                        float cx = (float) Math.cos(a) * 0.24f;
                        float cy = (float) Math.sin(a) * 0.24f;
                        float s = 0.17f;
                        CharacterVisualsRenderer.emitQuad(vc, pose, cx, cy + s, 0.04f, cx + s, cy, 0.04f,
                                cx, cy - s, 0.04f, cx - s, cy, 0.04f, 255, 58, 72, 235);
                    }
                    CharacterVisualsRenderer.emitQuad(vc, pose, 0, 0.12f, 0.05f, 0.12f, 0, 0.05f,
                            0, -0.12f, 0.05f, -0.12f, 0, 0.05f, 255, 224, 128, 245);
                });
                poseStack.popPose();
            }

            // Yoimiya Aurous Blaze: spinning fiery orange-gold 6-petal firework flower on enemy!
            if (yoimiya) {
                poseStack.pushPose();
                poseStack.translate(mx, my + 0.22, mz);
                poseStack.rotate(camera.orientation);
                collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
                    float spin = -t * 3.8f;
                    for (int p = 0; p < 6; p++) {
                        double a = spin + p * (Math.PI * 2.0 / 6.0);
                        float cx = (float) Math.cos(a) * 0.28f;
                        float cy = (float) Math.sin(a) * 0.28f;
                        float s = 0.16f;
                        CharacterVisualsRenderer.emitQuad(vc, pose, cx, cy + s, 0.04f, cx + s * 0.7f, cy, 0.04f,
                                cx, cy - s, 0.04f, cx - s * 0.7f, cy, 0.04f, 255, 148, 32, 240);
                    }
                    CharacterVisualsRenderer.emitQuad(vc, pose, 0, 0.14f, 0.05f, 0.14f, 0, 0.05f,
                            0, -0.14f, 0.05f, -0.14f, 0, 0.05f, 255, 245, 150, 250);
                });
                poseStack.popPose();
            }

            // Yelan Lifeline Mark: enemies are SELF-THREADED in glowing coiled cyan Hydro silk (NO tether line to player!)
            if (yelan) {
                float rWrap = Math.max(0.55f, mob.getBbWidth() * 0.78f);
                // 3 coiled Hydro Lifeline threads binding tightly around the marked enemy's own body!
                CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, mx, my - 0.18, mz, rWrap, 0.10f, 18, t * 4.5f, 48, 205, 255, 240);
                CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, mx, my + 0.08, mz, rWrap * 1.06f, 0.12f, 18, -t * 5.2f, 92, 232, 255, 245);
                CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, mx, my + 0.34, mz, rWrap * 0.94f, 0.10f, 18, t * 3.8f, 145, 244, 255, 235);
                // Criss-crossing diagonal Hydro silk wraps around the enemy's torso
                double a1 = t * 2.2;
                double a2 = a1 + Math.PI * 0.5;
                CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                        mx - Math.cos(a1) * rWrap, my - 0.32, mz - Math.sin(a1) * rWrap,
                        Math.cos(a1), 0.68, Math.sin(a1), rWrap * 2.15f, 0.10f, 75, 224, 255, 235);
                CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                        mx - Math.cos(a2) * rWrap, my + 0.32, mz - Math.sin(a2) * rWrap,
                        Math.cos(a2), -0.68, Math.sin(a2), rWrap * 2.15f, 0.10f, 128, 240, 255, 235);
                // Bright Hydro knot diamond above the bound enemy!
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, mx, my + mob.getBbHeight() * 0.42, mz, 0.18f, 0.34f, 175, 248, 255, 250);
            }
        }
    }

    // ==================== 2. PLAYER-ATTACHED VISUALS PART 2 ====================

    private static void renderPlayerAttachedPart2(Minecraft client, PoseStack poseStack,
                                                  SubmitNodeCollector collector, Vec3 camPos, float t, float pt) {
        PlayerGenshinData pd = ClientGenshinState.playerData;
        if (pd == null) return;
        Player player = client.player;
        // Smooth frame-interpolated player coordinates & yaw -> ZERO movement flicker!
        Vec3 pPos = player.getPosition(pt);
        double wx = pPos.x, wy = pPos.y, wz = pPos.z;
        double px = wx - camPos.x, py = wy - camPos.y, pz = wz - camPos.z;
        float yawRad = (float) Math.toRadians(player.getViewYRot(pt));
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ, rightZ = fwdX;
        CharacterInstance act = pd.getActiveCharacter();
        String actId = act != null ? act.characterId : "";

        // A. Yelan Q Exquisite Throw Dice: floats BEHIND player and SPINS AROUND ITS OWN AXIS + 3 coordinated orb points!
        if (pd.yelanDiceTicks > 0) {
            double dx = wx - fwdX * 0.95 + rightX * 0.45;
            double dy = wy + 1.85 + Math.sin(t * 3.0) * 0.10;
            double dz = wz - fwdZ * 0.95 + rightZ * 0.45;
            Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "yelan_dice",
                    dx, dy, dz, t * 4.2f, (float) Math.sin(t * 2.1) * 0.25f, 0.85f, 235);
            // 3 luminous coordinated throw points hovering around the dice!
            for (int i = 0; i < 3; i++) {
                double a = t * 2.4 + i * (Math.PI * 2.0 / 3.0);
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                        (dx - camPos.x) + Math.cos(a) * 0.58, (dy - camPos.y) + Math.sin(t * 5 + i) * 0.08,
                        (dz - camPos.z) + Math.sin(a) * 0.58, 0.10f, 0.18f, 110, 232, 255, 240);
            }
        }

        // B. Sayu Hold-E Spinning Anemo Rolling Ball!
        if (pd.sayuRollTicks > 0) {
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, px, py + 0.72, pz, 1.18f, 1.18f, 1.18f, 88, 235, 192, 185);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.72, pz, 1.25f, 0.28f, 20, t * 14.0f, 145, 255, 224, 225);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.42, pz, 1.05f, 0.18f, 18, -t * 12.0f, 70, 215, 175, 195);
        }

        // C. Gorou Q Moving Geo Buff Circle centered on player!
        if (pd.gorouQMovingTicks > 0) {
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.12, pz, 6.2f, 0.36f, 36, t * 1.4f, 255, 208, 65, 215);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.15, pz, 4.2f, 0.18f, 24, -t * 2.0f, 255, 235, 125, 175);
        }

        // D. Kuki Shinobu E: Chain of 7 bright neon-magenta/violet kunai knives spinning around waist,
        // pointing outward, expanding radially on tick (kukiRingPulseTicks) then snapping back (matches kuki skill.jpeg!)
        if (pd.kukiRingTicks > 0) {
            float expand = pd.kukiRingPulseTicks > 0 ? (float) Math.sin((pd.kukiRingPulseTicks / 10.0) * Math.PI) : 0.0f;
            float ringR = 1.42f + expand * 1.95f;
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.96, pz, ringR, 0.16f + expand * 0.14f, 28, t * 4.5f, 218, 95, 255, 210);
            int knives = 7;
            for (int i = 0; i < knives; i++) {
                double a = t * 4.2 + i * (Math.PI * 2.0 / knives);
                double ox = Math.cos(a), oz = Math.sin(a);
                CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                        px + ox * (ringR - 0.12f), py + 0.96, pz + oz * (ringR - 0.12f),
                        ox, 0.0, oz, 0.72f + expand * 0.28f, 0.18f, 245, 145, 255, 245);
            }
        }

        // E. Kirara Hold-E 3D Catbox (rotates 90° upward when climbing walls!)
        if (pd.kiraraCatboxTicks > 0) {
            boolean wallClimb = player.horizontalCollision && !player.onGround();
            float tiltX = wallClimb ? -1.48f : 0.0f;
            Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "kirara_box",
                    wx, wy + (wallClimb ? 0.65 : 0.06), wz, -yawRad, tiltX, 1.15f, 255);
        }

        // F. Candace Hold-E Static Shield IN FRONT of her!
        if ("candace".equals(actId) && pd.candaceHoldShieldTicks > 0) {
            double sx = wx + fwdX * 0.95;
            double sy = wy + 1.05;
            double sz = wz + fwdZ * 0.95;
            Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "candace_shield",
                    sx, sy, sz, -yawRad, 0.0f, 1.15f, 245);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, sx - camPos.x, sy - camPos.y, sz - camPos.z,
                    0.95f, 0.16f, 16, 0f, 88, 205, 255, 210);
        }

        // G. Layla E Progressive 0..4 Glowing Night Stars floating around her shield!
        if (pd.laylaStarCount > 0) {
            int stars = Math.min(4, pd.laylaStarCount);
            for (int i = 0; i < stars; i++) {
                double a = t * 1.9 + i * (Math.PI * 0.5);
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                        px + Math.cos(a) * 1.15, py + 1.38 + Math.sin(t * 4 + i) * 0.12, pz + Math.sin(a) * 1.15,
                        0.18f, 0.28f, 165, 232, 255, 245);
            }
        }

        // H. Alhaitham 1..3 Glowing Emerald Chisel-Light Mirrors floating behind/beside shoulder (matches al haitham dendro mirrors.webp!)
        if ("alhaitham".equals(actId) && pd.alhaithamMirrorCount > 0) {
            int mirrors = Math.min(3, pd.alhaithamMirrorCount);
            double[] spread = {-0.55, 0.0, 0.55};
            double[] height = {1.52, 1.82, 1.52};
            for (int i = 0; i < mirrors; i++) {
                double mx = px - fwdX * 0.82 + rightX * spread[i];
                double my = py + height[i] + Math.sin(t * 3.6 + i * 1.2) * 0.08;
                double mz = pz - fwdZ * 0.82 + rightZ * spread[i];
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, mx, my, mz, 0.18f, 0.34f, 65, 255, 138, 240);
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, mx, my, mz, 0.10f, 0.20f, 215, 255, 225, 250);
            }
        }

        // I. Freminet Q Pers Clockwork Penguin hovering beside him!
        if (pd.freminetPersTicks > 0) {
            double fx = px + rightX * 0.95 - fwdX * 0.25;
            double fy = py + 1.18 + Math.sin(t * 3.8) * 0.12;
            double fz = pz + rightZ * 0.95 - fwdZ * 0.25;
            // Cute clockwork blue-white-gold Pers penguin body, belly, gold beak & flipper wings!
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, fx, fy, fz, 0.36f, 0.48f, 0.32f, 55, 145, 225, 245);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, fx + fwdX * 0.12, fy - 0.02, fz + fwdZ * 0.12, 0.24f, 0.34f, 0.14f, 235, 248, 255, 250);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, fx + fwdX * 0.22, fy + 0.14, fz + fwdZ * 0.22, 0.07f, 0.08f, 255, 205, 68, 250);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, fx, fy + 0.32, fz, 0.12f, 0.12f, 255, 218, 92, 240);
        }

        // J. Lyney Q Grin-Malkin Cat Hat crawling low on ground!
        if (pd.lyneyHatCrawlTicks > 0) {
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.12, pz, 2.4f, 0.24f, 24, t * 5.0f, 255, 82, 38, 210);
            // Hat brim + tall crimson/charcoal crown + cute pyro cat ears!
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.32, pz, 0.72f, 0.36f, 16, 0f, 35, 24, 32, 245);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, px, py + 0.68, pz, 0.78f, 0.68f, 0.78f, 195, 38, 52, 245);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, px, py + 0.46, pz, 0.82f, 0.14f, 0.82f, 255, 195, 65, 245);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, px + rightX * 0.28, py + 1.12, pz + rightZ * 0.28, 0.14f, 0.22f, 255, 95, 45, 245);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, px - rightX * 0.28, py + 1.12, pz - rightZ * 0.28, 0.14f, 0.22f, 255, 95, 45, 245);
        }

        // K. Kachina E Mounted Turbo Twirly right beneath her!
        if ("kachina".equals(actId) && pd.kachinaMountedTicks > 0) {
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, px, py + 0.22, pz, 0.92f, 0.42f, 0.92f, 225, 175, 48, 245);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, px, py - 0.08, pz, 0.45f, 0.34f, 255, 215, 85, 245);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.14, pz, 0.88f, 0.20f, 16, t * 12.0f, 255, 224, 98, 220);
        }

        // L. Mualani E Vibrant Sharky Surfboard right under her feet!
        if ("mualani".equals(actId) && pd.mualaniSurfTicks > 0) {
            // Turquoise surfboard deck + crisp snow-white belly + coral-red dorsal fin + splashing water wake!
            CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, px - fwdX * 0.95, py + 0.10, pz - fwdZ * 0.95,
                    fwdX, 0.0, fwdZ, 2.25f, 0.78f, 38, 215, 232, 245);
            CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, px - fwdX * 0.72, py + 0.14, pz - fwdZ * 0.72,
                    fwdX, 0.0, fwdZ, 1.65f, 0.44f, 242, 252, 255, 245);
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, px - fwdX * 0.45, py + 0.34, pz - fwdZ * 0.45,
                    0.12f, 0.28f, 255, 98, 92, 245);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, px, py + 0.06, pz, 1.45f, 0.22f, 20, t * 6.0f, 95, 232, 255, 195);
        }

        // M. Sandrone E Tall Maid Automaton Robot hovering right NEXT to her (on her right side, never blocking camera)!
        if (pd.sandroneMechTicks > 0) {
            double rx = px + rightX * 1.45 - fwdX * 0.12;
            double ry = py + 1.38 + Math.sin(t * 2.8) * 0.08;
            double rz = pz + rightZ * 1.45 - fwdZ * 0.12;
            // Tall ivory-slate-iceblue Maid Automaton torso, pauldrons, headdress & glowing Cryo visor facing forward beside Sandrone!
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry, rz, 0.88f, 1.35f, 0.56f, 215, 228, 242, 235);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.88, rz, 0.52f, 0.52f, 0.52f, 232, 240, 250, 245);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx + fwdX * 0.24, ry + 0.90, rz + fwdZ * 0.24, 0.36f, 0.14f, 0.10f, 110, 238, 255, 250);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx + rightX * 0.62, ry + 0.25, rz + rightZ * 0.62, 0.30f, 0.95f, 0.30f, 145, 185, 215, 235);
            CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx - rightX * 0.62, ry + 0.25, rz - rightZ * 0.62, 0.30f, 0.95f, 0.30f, 145, 185, 215, 235);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.25, rz, 0.45f, 0.10f, 16, t * 2.5f, 145, 240, 255, 225);
        }

        // N. Neuvillette Live Continuous 3.0s Hydro Pump Beam: tracks crosshair & moves smoothly with Neuvillette every frame!
        if ("neuvillette".equals(actId) && pd.neuvBeamTicks > 0) {
            Vec3 look = player.getViewVector(pt);
            double eyeH = player.getEyeHeight() - 0.18;
            double bx = px + look.x * 0.85;
            double by = py + eyeH + look.y * 0.85;
            double bz = pz + look.z * 0.85;
            float beamLen = 19.0f;
            float fade = Math.min(1.0f, pd.neuvBeamTicks / 8.0f);
            float pulse = 0.92f + 0.08f * (float) Math.sin(t * 28.0f);
            int outerA = (int) (188 * fade);
            int coreA = (int) (242 * fade);
            // Outer roaring hydro pump stream + brilliant white-cyan pressured core aligned strictly to look vector!
            CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, bx, by, bz,
                    look.x, look.y, look.z, beamLen, 1.08f * pulse, 42, 198, 255, outerA);
            CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, bx, by, bz,
                    look.x, look.y, look.z, beamLen, 0.48f * pulse, 220, 250, 255, coreA);
            // Pressure origin halo in front of Neuvillette's cane/hands + splash impact ring at beam tip!
            CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, bx, by, bz, 0.46f * pulse, 0.46f * pulse, 155, 242, 255, coreA);
            CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector,
                    bx + look.x * (beamLen * 0.94), by + look.y * (beamLen * 0.94), bz + look.z * (beamLen * 0.94),
                    2.35f * pulse, 0.34f, 20, t * 8.0f, 82, 225, 255, outerA);
        }
    }

    // ==================== 3. WORLD ZONES PART 2 (42..78) ====================

    private static void renderWorldZonesPart2(Minecraft client, PoseStack poseStack,
                                              SubmitNodeCollector collector, Vec3 camPos, float t, float pt) {
        Player player = client.player;
        Vec3 pPos = player.getPosition(pt);
        double px = pPos.x - camPos.x;
        double py = pPos.y + 1.15 - camPos.y;
        double pz = pPos.z - camPos.z;

        for (GenshinNetworking.WorldZoneSnapshot z : ClientGenshinState.WORLD_ZONES) {
            if (z.kind() < 42) continue;
            double rx = z.x() - camPos.x;
            double ry = z.y() - camPos.y;
            double rz = z.z() - camPos.z;
            if (rx * rx + ry * ry + rz * rz > 72.0 * 72.0) continue;

            switch (z.kind()) {
                case GenshinNetworking.ZONE_SHENHE_BURST -> {
                    // Big icy Cryo magic circle AoE indicator + real 3D Shenhe Talisman Spirit ("shenhe_spirit")!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.42f, 40, t * 0.55f, 140, 232, 255, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.13, rz, z.radius() * 0.72f, 0.20f, 24, -t * 0.9f, 205, 246, 255, 195);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, z.radius() * 0.38f, 0.16f, 8, t * 1.2f, 165, 240, 255, 215);
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "shenhe_spirit",
                            z.x(), z.y() + 0.22 + Math.sin(t * 2.5) * 0.12, z.z(), t * 0.45f, 0.0f, 1.38f, 0xC8F4FF, 195);
                }
                case GenshinNetworking.ZONE_SAYU_DARUMA -> {
                    // SINGLE static baked 3D Sayu Muji-Muji Daruma doll!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "sayu_daruma",
                            z.x(), z.y() + 0.04, z.z(), 0.0f, 0.0f, 1.10f, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.24f, 32, t * 0.7f, 112, 245, 198, 175);
                }
                case GenshinNetworking.ZONE_SARA_FEATHER_ORB -> {
                    double bob = Math.sin(t * 5.0) * 0.08;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.55 + bob, rz, 0.62f, 0.62f, 0.62f, 168, 72, 255, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 1.35f, 0.16f, 16, t * 4.5f, 215, 138, 255, 230);
                }
                case GenshinNetworking.ZONE_GOROU_BANNER -> {
                    // 3D Gorou Banner flag + bright Geo buff area circle indicator!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "gorou_banner",
                            z.x(), z.y() + 0.04, z.z(), 0.0f, 0.0f, 1.15f, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 36, t * 0.6f, 255, 208, 65, 215);
                }
                case GenshinNetworking.ZONE_KUKI_ULT_KNIVES -> {
                    // Kuki Q: glowing violet circle + 16 neon knives erupting UPWARD from ground at slightly randomized angles!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 32, t * 2.2f, 205, 85, 255, 215);
                    for (int i = 0; i < 16; i++) {
                        float phase = (t * 2.6f + i * 0.19f) % 1.0f;
                        double ang = i * 2.39996 + Math.floor(t * 2.6f + i * 0.19f) * 0.6;
                        double dist = Math.sqrt(((i * 29 % 100) + 8) / 108.0) * (z.radius() * 0.9);
                        double kx = rx + Math.cos(ang) * dist;
                        double kz = rz + Math.sin(ang) * dist;
                        double driftX = Math.sin(i * 1.7) * 0.32;
                        double driftZ = Math.cos(i * 2.3) * 0.32;
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                kx + driftX * phase * 2.0, ry + phase * 4.8, kz + driftZ * phase * 2.0,
                                driftX, 1.0, driftZ, 0.92f, 0.16f, 235, 130, 255, (int) (240 * (1.0f - phase * 0.55f)));
                    }
                }
                case GenshinNetworking.ZONE_KIRARA_MINE -> {
                    double bob = Math.abs(Math.sin(t * 5.0 + z.x())) * 0.12;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.26 + bob, rz, 0.42f, 0.42f, 0.42f, 118, 245, 92, 235);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 0.54 + bob, rz, 0.16f, 0.22f, 195, 255, 145, 240);
                }
                case GenshinNetworking.ZONE_KAZUHA_ULT_WALL -> {
                    // Cylindrical perimeter wall of translucent swirling teal/gold mist + flying colorful maple leaves (matches kazuha ult.jpg!)
                    float rad = z.radius();
                    int segs = 32;
                    float wallH = 3.8f;
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, rad, 0.36f, segs, t * 0.8f, 95, 235, 195, 200);
                    poseStack.pushPose();
                    poseStack.translate(rx, ry, rz);
                    collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
                        for (int i = 0; i < segs; i++) {
                            double a0 = (Math.PI * 2.0 * i) / segs + t * 0.18;
                            double a1 = (Math.PI * 2.0 * (i + 1)) / segs + t * 0.18;
                            float x0 = (float) (Math.cos(a0) * rad), z0 = (float) (Math.sin(a0) * rad);
                            float x1 = (float) (Math.cos(a1) * rad), z1 = (float) (Math.sin(a1) * rad);
                            int rC = (i % 3 == 0) ? 235 : 95;
                            int gC = (i % 3 == 0) ? 185 : 232;
                            int bC = (i % 3 == 0) ? 95 : 198;
                            CharacterVisualsRenderer.emitDoubleQuad(vc, pose,
                                    x0, 0.08f, z0, x1, 0.08f, z1, x1, wallH, z1, x0, wallH, z0, rC, gC, bC, 72);
                        }
                    });
                    poseStack.popPose();
                    // 32 drifting glowing maple leaves swirling along the perimeter wall!
                    for (int i = 0; i < 32; i++) {
                        double a = t * 0.75 + i * (Math.PI * 2.0 / 32.0);
                        double ly = 0.45 + ((t * 0.85 + i * 0.41) % 3.2);
                        double lr = rad - 0.25 + Math.sin(t * 2.0 + i) * 0.35;
                        int lrC = (i % 3 == 0) ? 255 : (i % 3 == 1 ? 255 : 105);
                        int lgC = (i % 3 == 0) ? 88 : (i % 3 == 1 ? 202 : 245);
                        int lbC = (i % 3 == 0) ? 48 : (i % 3 == 1 ? 65 : 205);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * lr, ry + ly, rz + Math.sin(a) * lr, 0.18f, 0.14f, lrC, lgC, lbC, 225);
                    }
                }
                case GenshinNetworking.ZONE_KOKOMI_MEDUSA -> {
                    // Fully BLUE and TRANSLUCENT Kokomi Bake-Kurage Jellyfish + wide area ripple indicator!
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "kokomi_jellyfish",
                            z.x(), z.y() + 1.15 + Math.sin(t * 2.8) * 0.15, z.z(),
                            t * 0.9f, 0.0f, 1.25f, 0x3CC8FF, 150);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.32f, 36, -t * 0.9f, 58, 198, 255, 195);
                }
                case GenshinNetworking.ZONE_AYATO_BURST -> {
                    // Big Hydro circle AoE indication for Ayato Q + falling cerulean water droplets!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.42f, 44, t * 0.5f, 65, 185, 255, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.62f, 0.20f, 32, -t * 0.8f, 145, 225, 255, 185);
                    for (int i = 0; i < 12; i++) {
                        float ph = (t * 2.2f + i * 0.23f) % 1.0f;
                        double a = i * 2.399;
                        double d = ((i * 37 % 80) + 10) / 100.0 * z.radius();
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * d, ry + (1.0f - ph) * 6.5, rz + Math.sin(a) * d, 0.14f, 0.34f, 115, 220, 255, 210);
                    }
                }
                case GenshinNetworking.ZONE_MIZUKI_CLOUD -> {
                    double cy = ry + 2.35 + Math.sin(t * 2.4) * 0.18;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, cy, rz, 1.85f, 0.72f, 1.25f, 175, 245, 232, 205);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx + 0.65, cy + 0.18, rz, 1.05f, 0.62f, 0.95f, 215, 255, 245, 215);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx - 0.62, cy + 0.12, rz, 1.02f, 0.56f, 0.92f, 195, 250, 238, 210);
                }
                case GenshinNetworking.ZONE_COLLEI_BURST -> {
                    // Green Dendro circle + Cuilein-Anbar popping from ground at random position each tick!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.32f, 32, t * 1.1f, 115, 242, 68, 215);
                    int f = z.flags();
                    double ox = ((byte) (f & 0xFF)) / 10.0;
                    double oz = ((byte) ((f >>> 8) & 0xFF)) / 10.0;
                    double pop = Math.abs(Math.sin(t * 8.0)) * 0.32;
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "collei_cat",
                            z.x() + ox, z.y() + 0.04 + pop, z.z() + oz, t * 2.2f, 0.0f, 1.05f, 255);
                }
                case GenshinNetworking.ZONE_DORI_TEAPOT -> {
                    // 3D Jinni Teapot + continuous crackling Electro chain lightning tether connecting teapot -> player!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "dori_jinni",
                            z.x(), z.y() + 1.15 + Math.sin(t * 3.0) * 0.12, z.z(), t * 1.4f, 0.0f, 1.15f, 255);
                    CharacterVisualsRenderer.drawLightningSegment(poseStack, collector,
                            rx, ry + 1.15, rz, px, py, pz, 208, 110, 255, 245);
                }
                case GenshinNetworking.ZONE_LAYLA_BURST -> {
                    // Cryo circle area indicator + hovering 3D Celestial Dreamsphere star!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 36, t * 0.65f, 128, 215, 255, 215);
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "layla_star",
                            z.x(), z.y() + 2.6 + Math.sin(t * 2.2) * 0.14, z.z(), t * 1.8f, 0.0f, 1.20f, 240);
                }
                case GenshinNetworking.ZONE_TIGHNARI_CHAOS -> {
                    // Big emerald Dendro circle filled with floating shimmering spore particles!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.32f, 36, t * 0.7f, 108, 238, 65, 210);
                    for (int i = 0; i < 18; i++) {
                        double a = t * 0.9 + i * 2.399;
                        double d = ((i * 23 % 90) + 5) / 100.0 * z.radius();
                        double hy = 0.55 + Math.sin(t * 2.8 + i) * 0.45 + (i % 3) * 0.65;
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * d, ry + hy, rz + Math.sin(a) * d, 0.14f, 0.18f, 145, 255, 95, 215);
                    }
                }
                case GenshinNetworking.ZONE_ALHAITHAM_OCTAGON -> {
                    // Glowing emerald OCTAGONAL CYLINDER/PRISM + 8 corner crystal pillars + 8-pt top star + diagonal laser slashes
                    // (Matches al haitham ult from top.jpg & Alhaitham_ult.png!)
                    float rad = z.radius();
                    float h = 5.4f;
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, rad, 0.34f, 8, 0.392f, 48, 255, 138, 235);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + h, rz, rad, 0.30f, 8, 0.392f, 95, 255, 168, 230);
                    poseStack.pushPose();
                    poseStack.translate(rx, ry, rz);
                    collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) -> {
                        for (int i = 0; i < 8; i++) {
                            double a0 = 0.392 + i * (Math.PI * 0.25);
                            double a1 = 0.392 + (i + 1) * (Math.PI * 0.25);
                            float x0 = (float) (Math.cos(a0) * rad), z0 = (float) (Math.sin(a0) * rad);
                            float x1 = (float) (Math.cos(a1) * rad), z1 = (float) (Math.sin(a1) * rad);
                            // Translucent emerald octagonal glass walls!
                            CharacterVisualsRenderer.emitDoubleQuad(vc, pose,
                                    x0, 0.1f, z0, x1, 0.1f, z1, x1, h, z1, x0, h, z0, 42, 235, 128, 72);
                        }
                    });
                    poseStack.popPose();
                    // 8 glowing emerald corner pillars + diagonal top star rays!
                    for (int i = 0; i < 8; i++) {
                        double a = 0.392 + i * (Math.PI * 0.25);
                        double cx = rx + Math.cos(a) * rad, cz = rz + Math.sin(a) * rad;
                        CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, cx, ry + h * 0.5, cz, 0.28f, h, 0.28f, 115, 255, 172, 225);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry + h, rz,
                                Math.cos(a), 0.0, Math.sin(a), rad, 0.18f, 145, 255, 190, 215);
                    }
                    // Flickering diagonal emerald laser slashes crisscrossing inside the octagonal chamber!
                    for (int k = 0; k < 5; k++) {
                        double a = t * 5.0 + k * 1.25;
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                rx - Math.cos(a) * (rad * 0.75), ry + 0.7 + k * 0.8, rz - Math.sin(a) * (rad * 0.75),
                                Math.cos(a), (k % 2 == 0 ? 0.35 : -0.35), Math.sin(a), rad * 1.45f, 0.16f, 175, 255, 198, 240);
                    }
                }
                case GenshinNetworking.ZONE_DEHYA_SANCTUM -> {
                    // Towering molten bronze-gold & flame Fiery Sanctum blade-pillar + glowing fiery AoE hit circle!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.36f, 36, t * 0.9f, 255, 92, 28, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.55f, 0.18f, 20, -t * 1.3f, 255, 185, 55, 195);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.55, rz, 0.42f, 3.1f, 0.18f, 185, 78, 24, 240);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 3.25, rz, 0.52f, 0.75f, 255, 148, 35, 245);
                }
                case GenshinNetworking.ZONE_LYNETTE_HAT -> {
                    // Giant Bogglecat Box Hat model with glowing Anemo cat ears & bow!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, 1.35f, 0.38f, 16, t * 0.6f, 45, 55, 68, 240);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.95, rz, 1.35f, 1.45f, 1.35f, 52, 72, 92, 240);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.58, rz, 1.42f, 0.24f, 1.42f, 92, 245, 205, 240);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx - 0.45, ry + 1.88, rz, 0.24f, 0.36f, 105, 250, 215, 245);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx + 0.45, ry + 1.88, rz, 0.24f, 0.36f, 105, 250, 215, 245);
                }
                case GenshinNetworking.ZONE_CHARLOTTE_BURST -> {
                    // Cryo circle area + 6 hovering Kameras flashing crisp shutter bursts!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.34f, 36, t * 0.7f, 132, 228, 255, 220);
                    for (int i = 0; i < 6; i++) {
                        double a = t * 1.4 + i * (Math.PI / 3.0);
                        double kx = rx + Math.cos(a) * (z.radius() * 0.72);
                        double ky = ry + 1.85 + Math.sin(t * 3.0 + i) * 0.18;
                        double kz = rz + Math.sin(a) * (z.radius() * 0.72);
                        boolean flash = ((int) (t * 8.0f + i)) % 4 == 0;
                        CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, kx, ky, kz, 0.46f, 0.34f, 0.38f, 225, 68, 82, 240);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, kx, ky, kz,
                                flash ? 0.55f : 0.18f, flash ? 0.55f : 0.18f, 215, 248, 255, flash ? 250 : 210);
                    }
                }
                case GenshinNetworking.ZONE_FURINA_SALON -> {
                    // 3 smoothly interpolated 3D Hydro Salon Members ("furina_salon") — zero movement flicker!
                    int idx = z.flags() & 3;
                    Vec3 sm = smoothMovingZonePos((z.kind() << 8) | idx, z.x(), z.y(), z.z());
                    double bob = Math.sin(t * 4.0 + idx * 2.1) * 0.16;
                    int tint = idx == 0 ? 0x70D2FF : (idx == 1 ? 0xA8ECFF : 0x58BFFF);
                    float sc = idx == 2 ? 1.12f : (idx == 1 ? 0.92f : 1.02f);
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "furina_salon",
                            sm.x, sm.y + bob, sm.z, t * 1.1f + idx * 2.1f, 0.0f, sc, tint, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector,
                            sm.x - camPos.x, sm.y - 0.18 + bob - camPos.y, sm.z - camPos.z,
                            0.55f, 0.10f, 14, t * 3.0f, 130, 232, 255, 195);
                }
                case GenshinNetworking.ZONE_EMILIE_CASE -> {
                    // SINGLE 3D Lumidouce Case fragrance lamp!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "emilie_lumidouce",
                            z.x(), z.y() + 0.05, z.z(), t * 0.8f, 0.0f, 1.15f, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 1.85f, 0.18f, 20, -t * 1.4f, 128, 248, 95, 195);
                }
                case GenshinNetworking.ZONE_KACHINA_TURRET -> {
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.55, rz, 0.82f, 0.92f, 0.82f, 232, 182, 52, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.28f, 28, t * 4.5f, 255, 212, 72, 200);
                }
                case GenshinNetworking.ZONE_ORORON_ULT -> {
                    // Black obsidian orb bristling with cobalt-violet spikes + glowing eye + 3 SPINNING LIGHTNING CONES
                    // (Matches Ororon ult.jpg!)
                    double oy = ry + 1.85 + Math.sin(t * 3.2) * 0.14;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, oy, rz, 1.18f, 1.18f, 1.18f, 14, 10, 26, 250);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, oy, rz, 0.45f, 0.45f, 175, 125, 255, 245);
                    // 8 bristling obsidian-violet spikes radiating out from the orb!
                    for (int s = 0; s < 8; s++) {
                        double sa = t * 1.5 + s * (Math.PI * 0.25);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, oy, rz,
                                Math.cos(sa), (s % 2 == 0 ? 0.45 : -0.45), Math.sin(sa), 1.35f, 0.22f, 115, 78, 255, 235);
                    }
                    // 3 WIDE SPINNING ELECTRO LIGHTNING CONES sweeping the entire AoE!
                    for (int c = 0; c < 3; c++) {
                        double ca = t * 2.8 + c * (Math.PI * 2.0 / 3.0);
                        double dx = Math.cos(ca), dz = Math.sin(ca);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, oy - 0.15, rz,
                                dx, -0.22, dz, z.radius(), 1.35f, 125, 110, 255, 175);
                        CharacterVisualsRenderer.drawLightningSegment(poseStack, collector, rx, oy, rz,
                                rx + dx * z.radius(), ry + 0.35, rz + dz * z.radius(), 175, 165, 255, 245);
                    }
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.28f, 32, t * 2.8f, 138, 95, 255, 200);
                }
                case GenshinNetworking.ZONE_KINICH_AJAW -> {
                    // Smoothly interpolated 8-bit PIXEL DRAGON AJAW hovering above!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double ax = sm.x - camPos.x;
                    double ay = sm.y - camPos.y + Math.sin(t * 4.5) * 0.20;
                    double az = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax, ay, az, 1.05f, 0.82f, 1.35f, 92, 248, 58, 245);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax, ay + 0.56, az, 0.36f, 0.32f, 1.12f, 245, 255, 78, 245);
                    // Pixel wings flapping crisply!
                    double flap = Math.sin(t * 14.0) * 0.28;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax + 0.88, ay + 0.18 + flap, az, 0.72f, 0.18f, 0.58f, 135, 255, 88, 240);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax - 0.88, ay + 0.18 + flap, az, 0.72f, 0.18f, 0.58f, 135, 255, 88, 240);
                    // Pixel snout + bright orange pixel eyes
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax, ay + 0.10, az + 0.82, 0.62f, 0.48f, 0.52f, 72, 232, 48, 245);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax + 0.22, ay + 0.24, az + 0.98, 0.16f, 0.16f, 0.14f, 255, 165, 35, 255);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax - 0.22, ay + 0.24, az + 0.98, 0.16f, 0.16f, 0.14f, 255, 165, 35, 255);
                }
                case GenshinNetworking.ZONE_STELLAR_STAR -> {
                    // Luminous floating 8-point crystalline blue-violet Stellar Superconduct Polestar Star + resonance ring!
                    double sy = ry + 3.2 + Math.sin(t * 2.6) * 0.22;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, sy, rz, 0.75f, 1.45f, 165, 225, 255, 245);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, sy, rz, 1.45f, 0.75f, 195, 145, 255, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, sy, rz, 1.65f, 0.18f, 16, t * 2.5f, 225, 245, 255, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.36f, 40, -t * 0.9f, 168, 212, 255, 215);
                }
                case GenshinNetworking.ZONE_ANASTASYA_SPIRE -> {
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.8, rz, 0.42f, 3.6f, 0.42f, 165, 235, 255, 225);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 3.8, rz, 0.55f, 0.85f, 195, 155, 255, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.34f, 36, t * 1.1f, 155, 228, 255, 215);
                }
                case GenshinNetworking.ZONE_MITYA_CUBE -> {
                    // Smoothly interpolated rotating 3D Electro Tesseract Cube following Mitya!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double mx = sm.x - camPos.x;
                    double my = sm.y - camPos.y;
                    double mz = sm.z - camPos.z;
                    double cy = my + 1.65 + Math.sin(t * 3.0) * 0.16;
                    poseStack.pushPose();
                    poseStack.translate(mx, cy, mz);
                    poseStack.mulPose(new org.joml.Matrix4f().rotateY(t * 2.4f).rotateX(t * 1.5f));
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, 0, 0, 0, 1.25f, 1.25f, 1.25f, 155, 72, 255, 165);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, 0, 0, 0, 0.68f, 0.68f, 0.68f, 235, 185, 255, 240);
                    poseStack.popPose();
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, mx, my + 0.12, mz, z.radius(), 0.24f, 32, -t * 1.6f, 185, 95, 255, 185);
                }
                case GenshinNetworking.ZONE_ODETTE_CLONE -> {
                    // Graceful translucent pale-cyan Cryo phantom clone silhouette!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.92, rz, 0.52f, 1.38f, 0.36f, 145, 235, 255, 155);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.82, rz, 0.42f, 0.42f, 0.42f, 195, 245, 255, 175);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.26f, 28, t * 2.2f, 155, 238, 255, 200);
                }
                case GenshinNetworking.ZONE_VODYANITSA_INSTRUMENT -> {
                    // Glowing Hydro harp/balalaika musical instrument hovering with aquatic ripples!
                    double iy = ry + 1.35 + Math.sin(t * 3.6) * 0.14;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, iy, rz, 0.55f, 0.95f, 75, 205, 255, 230);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, iy, rz, 0.14f, 1.25f, 0.55f, 185, 242, 255, 240);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.28f, 28, -t * 1.8f, 82, 215, 255, 205);
                }
                case GenshinNetworking.ZONE_AINO_BURST -> {
                    // Big deep-aqua Hydro DoT area circle!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, z.radius(), 0.38f, 40, t * 0.9f, 52, 188, 255, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 0.58f, 0.20f, 28, -t * 1.3f, 138, 232, 255, 195);
                }
                case GenshinNetworking.ZONE_LINNEA_LUMI -> {
                    // Smoothly interpolated floating golden-cream crystalline Geo sprite companion Lumi!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double lx = sm.x - camPos.x;
                    double ly = sm.y - camPos.y + Math.sin(t * 4.2) * 0.16;
                    double lz = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, lx, ly, lz, 0.52f, 0.52f, 0.52f, 255, 222, 115, 245);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, lx, ly + 0.42, lz, 0.26f, 0.24f, 255, 248, 195, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, lx, ly, lz, 0.65f, 0.12f, 14, t * 3.5f, 255, 205, 65, 215);
                }
                case GenshinNetworking.ZONE_DAHLIA_PLATFORM -> {
                    // Buoyant glowing Hydro trampoline pad!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.16, rz, z.radius(), 0.55f, 24, t * 2.2f, 75, 218, 255, 225);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.14, rz, z.radius() * 1.45f, 0.14f, z.radius() * 1.45f, 125, 235, 255, 165);
                }
                case GenshinNetworking.ZONE_BAIZHU_SNAKE -> {
                    // Gliding emerald-white Changsheng Dendro spirit serpent!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry, rz, 0.36f, 0.32f, 0.85f, 235, 255, 225, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry, rz, 0.52f, 0.14f, 12, t * 8.0f, 115, 248, 82, 235);
                }
                case GenshinNetworking.ZONE_THOMA_WAVE -> {
                    // Moving-away blazing Pyro fan flame breath sweeping along ground!
                    float yawR = (float) Math.toRadians(z.flags() & 0xFFFF);
                    for (int k = -2; k <= 2; k++) {
                        double ang = yawR + k * 0.24;
                        double dx = -Math.sin(ang), dz = Math.cos(ang);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry + 0.25, rz,
                                dx, 0.12, dz, 2.35f, 0.55f, 255, 110, 28, 235);
                    }
                }
                case GenshinNetworking.ZONE_COLLEI_BOOMERANG -> {
                    // Fast-spinning curved green Dendro Floral Ring boomerang!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry, rz, 0.95f, 0.32f, 14, t * 18.0f, 115, 248, 65, 240);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry, rz, 0.42f, 0.14f, 210, 255, 145, 245);
                }
                case GenshinNetworking.ZONE_SIGEWINNE_BUBBLE -> {
                    // Glossy translucent pastel-aqua/pink bouncing Hydro bubble!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry, rz, 1.05f, 1.05f, 1.05f, 115, 218, 255, 155);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry, rz, 0.35f, 0.35f, 255, 168, 215, 225);
                }
                case GenshinNetworking.ZONE_MUALANI_SHARK -> {
                    // Authentic 3D extracted & cleanly textured Natlan Sharky Missile (ONLY appears during Q / Overhead Shark Missiles!)
                    Vec3 sm = smoothMovingZonePos((z.kind() << 12) ^ ((z.flags() >>> 16) & 0xFFF), z.x(), z.y(), z.z());
                    float yawR = (float) Math.toRadians(z.flags() & 0xFFFF);
                    boolean overheadDive = ((z.flags() >>> 16) & 1) != 0;
                    float tiltX = overheadDive ? 1.32f : (float) Math.sin(t * 7.0f) * 0.14f;
                    float scale = overheadDive ? 0.72f : 1.08f;
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "mualani_shark",
                            sm.x, sm.y, sm.z, -yawR, tiltX, scale, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector,
                            sm.x - camPos.x, sm.y - camPos.y, sm.z - camPos.z,
                            overheadDive ? 0.85f : 1.35f, 0.20f, 16, t * 10.0f, 58, 228, 255, 195);
                }
                case GenshinNetworking.ZONE_HEIZOU_VACUUM -> {
                    // Massive spinning jade-teal Windmuster Vacuum Anemo ball!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry, rz, 1.35f, 1.35f, 1.35f, 68, 238, 195, 205);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry, rz, 1.85f, 0.34f, 20, t * 14.0f, 145, 255, 225, 235);
                }
                case GenshinNetworking.ZONE_AYAKA_SOUMETSU -> {
                    // Authentic Ayaka Q (Frostflake Seki no To): HUGE rapidly spinning Cryo spiral swirl vortex!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double ax = sm.x - camPos.x;
                    double ay = sm.y - camPos.y;
                    double az = sm.z - camPos.z;
                    float fade = Math.min(1.0f, z.remainingTicks() / 12.0f);
                    float spin = t * 11.5f;
                    int aMain = (int) (228 * fade);
                    int aSoft = (int) (185 * fade);
                    int aCore = (int) (245 * fade);

                    // 1. Towering luminous snow-white & pale-cyan spinning Cryo vortex core
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, ax, ay + 2.25, az,
                            0.95f, 3.85f, 218, 248, 255, aCore);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, ax, ay + 2.15, az,
                            1.35f, 3.45f, 1.35f, 118, 226, 255, (int) (135 * fade));

                    // 2. Stacked expanding helical blizzard rings creating a massive Cryo funnel silhouette
                    for (int tier = 0; tier < 7; tier++) {
                        float frac = tier / 6.0f;
                        float tierY = 0.25f + frac * 4.10f;
                        float tierR = 1.45f + frac * 1.65f + 0.18f * (float) Math.sin(t * 9.0f + tier);
                        float dir = (tier % 2 == 0) ? 1.0f : -1.0f;
                        int rCol = (tier % 2 == 0) ? 148 : 208;
                        int gCol = (tier % 2 == 0) ? 236 : 248;
                        CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector,
                                ax, ay + tierY, az, tierR, 0.42f + frac * 0.16f, 26,
                                spin * dir + tier * 0.9f, rCol, gCol, 255, aSoft);
                    }

                    // 3. Six dramatic ascending Cryo spiral ribbons twisting upward around the swirl!
                    for (int arm = 0; arm < 6; arm++) {
                        double baseAng = spin + arm * (Math.PI / 3.0);
                        for (int seg = 0; seg < 6; seg++) {
                            float f0 = seg / 6.0f;
                            float f1 = (seg + 1) / 6.0f;
                            double a0 = baseAng + f0 * 3.8;
                            double a1 = baseAng + f1 * 3.8;
                            double r0 = 1.10 + f0 * 1.85;
                            double r1 = 1.10 + f1 * 1.85;
                            double x0 = ax + Math.cos(a0) * r0;
                            double y0 = ay + 0.20 + f0 * 4.25;
                            double z0 = az + Math.sin(a0) * r0;
                            double dx = (ax + Math.cos(a1) * r1) - x0;
                            double dy = (ay + 0.20 + f1 * 4.25) - y0;
                            double dz = (az + Math.sin(a1) * r1) - z0;
                            float segLen = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                            boolean brightArm = (arm % 2 == 0);
                            CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, x0, y0, z0,
                                    dx, dy, dz, segLen * 1.25f, brightArm ? 0.56f : 0.36f,
                                    brightArm ? 168 : 232, brightArm ? 242 : 252, 255, aMain);
                        }
                    }

                    // 4. Razor Cryo frost crystal petals orbiting the outer swirl
                    for (int k = 0; k < 8; k++) {
                        double ang = -spin * 0.85 + k * (Math.PI * 0.25);
                        double pr = 2.45 + Math.sin(t * 7.0 + k) * 0.35;
                        double pyPetal = ay + 0.65 + ((k * 0.55 + t * 2.2) % 3.6);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                ax + Math.cos(ang) * pr, pyPetal, az + Math.sin(ang) * pr,
                                0.32f, 0.72f, 224, 248, 255, aMain);
                    }
                }
                case GenshinNetworking.ZONE_DURIN_ULT_LIGHT -> {
                    // Radiant golden-flame off-field Light Dragon companion hovering beside the active character (AoE Pyro)!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double dx = sm.x - camPos.x;
                    double dy = sm.y - camPos.y + Math.sin(t * 3.8) * 0.14;
                    double dz = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, dx, dy, dz, 0.42f, 0.68f, 255, 224, 108, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, dx, dy, dz, 0.78f, 0.16f, 18, t * 4.5f, 255, 165, 58, 220);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, dx, dy + 0.18, dz, 0.52f, 0.10f, 14, -t * 5.2f, 255, 240, 170, 235);
                }
                case GenshinNetworking.ZONE_DURIN_ULT_DARK -> {
                    // Crimson-obsidian off-field Dark Abyssal Dragon companion hovering beside the active character (Single-Target Pyro)!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double dx = sm.x - camPos.x;
                    double dy = sm.y - camPos.y + Math.sin(t * 4.2) * 0.14;
                    double dz = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, dx, dy, dz, 0.44f, 0.74f, 255, 52, 88, 245);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, dx, dy, dz, 0.32f, 0.32f, 0.32f, 48, 12, 32, 235);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, dx, dy, dz, 0.82f, 0.18f, 18, -t * 5.6f, 255, 42, 78, 225);
                }
                case GenshinNetworking.ZONE_VESNA_STORM -> {
                    // Swirling Anemo + Stellar Swirl crystalline tempest vortex pulsing through staggered back-to-back waves!
                    float rad = z.radius();
                    boolean stellar = z.flags() >= 1;
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, rad, 0.38f, 36, t * 7.5f, 92, 245, 212, 225);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.95, rz, rad * 0.78f, 0.28f, 28, -t * 9.0f, stellar ? 158 : 118, 242, 255, 210);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.85, rz, rad * 0.56f, 0.22f, 24, t * 10.5f, 210, 250, 255, 200);
                    for (int k = 0; k < 6; k++) {
                        double a = t * 6.5 + k * (Math.PI / 3.0);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * (rad * 0.65), ry + 0.8 + Math.sin(t * 8 + k) * 0.5, rz + Math.sin(a) * (rad * 0.65),
                                0.24f, 0.48f, 165, 245, 255, 235);
                    }
                }
                case GenshinNetworking.ZONE_ITTO_USHI -> {
                    // 3D Ushi Geo Bull construct + golden Geo taunt circle!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "itto_ushi",
                            z.x(), z.y() + 0.05, z.z(), (float) Math.sin(t * 2.4) * 0.15f, 0.0f, 1.15f, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 2.4f, 0.22f, 24, t * 1.6f, 255, 198, 62, 210);
                }
                case GenshinNetworking.ZONE_NAVIA_CANNON_SALUTE -> {
                    // Rosula Golden Salute Cannon barrage!
                    Genshin3DSkillObjRenderer.renderNamedAt(poseStack, collector, camPos, "navia_cannon",
                            z.x(), z.y() + 0.05, z.z(), t * 0.25f, 0.0f, 1.25f, 255);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.34f, 36, t * 1.1f, 255, 212, 82, 200);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.35, rz, z.radius() * 0.65f, 0.20f, 24, -t * 2.2f, 255, 236, 145, 185);
                }
                case GenshinNetworking.ZONE_FARUZAN_POLYHEDRON -> {
                    // Moving Dazzling Polyhedron floating geometric prism + Whirlwind Pulse ring!
                    Vec3 sm = smoothMovingZonePos(z.kind() << 8, z.x(), z.y(), z.z());
                    double fx = sm.x - camPos.x, fy = sm.y - camPos.y, fz = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, fx, fy + 1.85 + Math.sin(t * 3.0) * 0.18, fz, 0.62f, 1.10f, 92, 248, 224, 240);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, fx, fy + 1.85, fz, 1.35f, 0.18f, 3, t * 2.6f, 155, 255, 236, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, fx, fy + 0.14, fz, z.radius(), 0.30f, 32, -t * 1.4f, 88, 235, 208, 190);
                }
                case GenshinNetworking.ZONE_CITLALI_SKULL -> {
                    // Hovering luminescent Cryo Spiritvessel Skull latching onto enemies!
                    Vec3 sm = smoothMovingZonePos((z.kind() << 8) ^ (z.flags() & 0xFF), z.x(), z.y(), z.z());
                    double cx = sm.x - camPos.x, cy = sm.y - camPos.y + Math.sin(t * 4.5) * 0.14, cz = sm.z - camPos.z;
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, cx, cy, cz, 0.42f, 0.56f, 165, 232, 255, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, cx, cy, cz, 0.85f, 0.14f, 16, t * 4.2f, 138, 185, 255, 220);
                }
                case GenshinNetworking.ZONE_CHEVREUSE_SHELLS -> {
                    // 8 radiant crimson-gold Secondary Explosive Shells primed to detonate!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.28f, 28, t * 3.5f, 255, 92, 54, 215);
                    for (int s = 0; s < 8; s++) {
                        double a = (Math.PI * 2.0 * s) / 8.0 + t * 1.2;
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * 2.6, ry + 0.55 + Math.sin(t * 6 + s) * 0.18, rz + Math.sin(a) * 2.6,
                                0.24f, 0.40f, 255, 132, 62, 240);
                    }
                }
                case GenshinNetworking.ZONE_TRAVELER_CRYO_HAIL -> {
                    // Glacial Starfall orbiting Cryo hailstorm!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.16, rz, z.radius(), 0.30f, 32, t * 2.4f, 132, 232, 255, 205);
                    for (int k = 0; k < 6; k++) {
                        double a = t * 3.2 + k * (Math.PI / 3.0);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * (z.radius() * 0.72), ry + 1.35 + Math.sin(t * 5 + k) * 0.38, rz + Math.sin(a) * (z.radius() * 0.72),
                                0.24f, 0.58f, 195, 245, 255, 235);
                    }
                }
                case GenshinNetworking.ZONE_ALYOSHA_TEMPEST -> {
                    // Towering Electro Aurora Tempest storm pillar!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 3.2, rz, 0.85f, 6.4f, 0.85f, 165, 118, 255, 145);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.16, rz, z.radius(), 0.34f, 32, t * 3.2f, 178, 108, 255, 215);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 2.4, rz, z.radius() * 0.6f, 0.22f, 24, -t * 4.5f, 138, 215, 255, 205);
                }
                case GenshinNetworking.ZONE_MITYA_SINGULARITY -> {
                    // Tesla Singularity hovering sphere + dual electric rings!
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 1.85, rz, 0.65f, 0.95f, 185, 115, 255, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.85, rz, 2.2f, 0.18f, 24, t * 5.2f, 128, 228, 255, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.30f, 32, -t * 2.2f, 188, 95, 255, 200);
                }
                case GenshinNetworking.ZONE_LINNEA_STARSTONE -> {
                    // Starstone Cascade golden-lunar Geo battlefield!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.36f, 36, t * 1.4f, 255, 226, 118, 215);
                    for (int k = 0; k < 6; k++) {
                        double a = t * 1.8 + k * (Math.PI / 3.0);
                        double fallY = 4.2 - ((t * 3.8 + k * 0.7) % 4.0);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * (z.radius() * 0.58), ry + fallY, rz + Math.sin(a) * (z.radius() * 0.58),
                                0.26f, 0.72f, 255, 234, 136, 235);
                    }
                }
                case GenshinNetworking.ZONE_KACHINA_DRILL_FIELD -> {
                    // Turbo Drill Field Geo arena!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, z.radius(), 0.36f, 32, t * 2.8f, 255, 198, 68, 215);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.24, rz, z.radius() * 0.55f, 0.22f, 24, -t * 3.6f, 255, 226, 122, 195);
                }
                case GenshinNetworking.ZONE_AYATO_ILLUSION -> {
                    // Translucent 3D Water Illusion decoy + shimmering Hydro rings!
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "ayato_illusion",
                            z.x(), z.y() + 0.05, z.z(), 0.0f, 0.0f, 1.05f, 0x66CCFF, 185);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 2.2f, 0.22f, 24, t * 2.0f, 76, 198, 255, 215);
                }
                case GenshinNetworking.ZONE_MONA_BUBBLE -> {
                    // Starry Illusory Bubble dome + floating Planetarium!
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "mona_planetarium",
                            z.x(), z.y() + 1.85, z.z(), t * 1.4f, 0.0f, 1.35f, 0x88CCFF, 210);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.36f, 36, t * 1.2f, 92, 168, 255, 215);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.4, rz, z.radius() * 0.72f, 0.24f, 28, -t * 1.8f, 165, 195, 255, 190);
                }
                case GenshinNetworking.ZONE_VALERIY_BEACON -> {
                    // Frostspark Relay Electro Beacon spire!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.15, rz, 0.38f, 2.3f, 0.38f, 168, 108, 255, 220);
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 2.55, rz, 0.36f, 0.58f, 215, 165, 255, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.26f, 28, t * 2.2f, 178, 105, 255, 195);
                }
                case GenshinNetworking.ZONE_ILLUGA_TREMOR -> {
                    // Ironhold Tremor seismic Geo rings!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.36f, 32, t * 1.5f, 245, 192, 68, 215);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.28, rz, z.radius() * 0.58f, 0.24f, 24, -t * 2.5f, 255, 224, 128, 195);
                }
                case GenshinNetworking.ZONE_JAHODA_ZEPHYR -> {
                    // Moonlit Zephyr Anemo snare vortex!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.34f, 32, t * 3.8f, 112, 248, 215, 215);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.35, rz, z.radius() * 0.65f, 0.22f, 24, -t * 4.6f, 185, 255, 240, 200);
                }
                case GenshinNetworking.ZONE_NICOLE_SIGIL -> {
                    // Hexenzirkel Prophecy hovering crimson-gold Pyro sigil!
                    CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, rx, ry + 1.65 + Math.sin(t * 3.2) * 0.15, rz, 0.45f, 0.72f, 255, 92, 68, 245);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 1.65, rz, 1.45f, 0.16f, 6, t * 2.4f, 255, 188, 72, 230);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, z.radius(), 0.26f, 28, -t * 1.6f, 255, 82, 58, 190);
                }
                default -> {}
            }
        }
    }

    // ==================== 4. ONE-SHOT VFX PART 2 (47..65) ====================

    private static void renderOneShotVfxPart2(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos, long now) {
        for (ClientGenshinState.ActiveSkillVfx vfx : ClientGenshinState.ACTIVE_VFX) {
            if (vfx.kind < 47) continue;
            long age = now - vfx.createdMs;
            if (age < 0 || age > vfx.durationMs) continue;
            float p = age / (float) Math.max(1L, vfx.durationMs);
            float fade = 1.0f - p;
            int r = (vfx.rgbColor >> 16) & 0xFF;
            int g = (vfx.rgbColor >> 8) & 0xFF;
            int b = vfx.rgbColor & 0xFF;
            int alpha = (int) (240 * fade);
            double rx = vfx.x - camPos.x;
            double ry = vfx.y - camPos.y;
            double rz = vfx.z - camPos.z;

            switch (vfx.kind) {
                case GenshinNetworking.SkillVfxPayload.YELAN_ULT_THREADS -> {
                    // Big Hydro AoE circle below + 10 big diagonal Hydro threads shooting UP in different directions!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, vfx.radius * (0.4f + 0.65f * p), 0.42f, 36, p * 2f, 52, 195, 255, alpha);
                    for (int i = 0; i < 10; i++) {
                        double a = (Math.PI * 2.0 * i) / 10.0 + 0.25;
                        double dx = Math.cos(a) * 0.72, dz = Math.sin(a) * 0.72;
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                rx + dx * 0.6, ry + 0.2, rz + dz * 0.6,
                                dx, 1.15, dz, vfx.radius * (0.65f + 0.85f * p), 0.22f, 95, 228, 255, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR -> {
                    // Towering crackling Tengu Electro lightning strike pillar + ground burst!
                    CharacterVisualsRenderer.drawLightningSegment(poseStack, collector, rx, ry + 11.5, rz, rx, ry + 0.1, rz, 198, 108, 255, alpha);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 5.5, rz, 0.58f * fade, 11.0f, 0.58f * fade, 232, 175, 255, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, vfx.radius * (0.4f + 0.65f * p), 0.36f, 24, p * 3f, 195, 98, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.AYAKA_CRYO_E_SIGIL -> {
                    // Big ornate Cryo snowflake emblem etched right onto Ayaka's E ground circle!
                    float rad = vfx.radius * (0.55f + 0.45f * p);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.10, rz, rad, 0.40f, 36, p * 0.8f, 138, 235, 255, alpha);
                    for (int i = 0; i < 6; i++) {
                        double a = (Math.PI * i) / 3.0;
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry + 0.14, rz,
                                Math.cos(a), 0.0, Math.sin(a), rad * 0.92f, 0.28f, 215, 248, 255, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.AYAKA_CA_SLASHES -> {
                    // 5 crisp straight Cryo judgment slashes intersecting at the hit area!
                    for (int i = 0; i < 5; i++) {
                        double a = vfx.yawRad + (i - 2) * 0.55;
                        double dx = -Math.sin(a), dz = Math.cos(a);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                rx - dx * (vfx.radius * 0.5), ry + (i - 2) * 0.22, rz - dz * (vfx.radius * 0.5),
                                dx, (i % 2 == 0 ? 0.32 : -0.32), dz, vfx.radius * 1.15f, 0.24f, 185, 244, 255, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.RAIDEN_Q_SLASHES -> {
                    // 6 crisp random violet-white Electro dimension slashes flashing rapidly!
                    for (int i = 0; i < 6; i++) {
                        double a = vfx.yawRad + i * 1.05;
                        double dx = -Math.sin(a), dz = Math.cos(a);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                rx - dx * 2.4, ry + ((i % 3) - 1) * 0.45, rz - dz * 2.4,
                                dx, (i % 2 == 0 ? 0.42 : -0.38), dz, vfx.radius * 1.35f, 0.26f, 225, 145, 255, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.KOKOMI_RIPPLE -> {
                    // Expanding translucent blue water ripple spanning Kokomi Medusa's entire hit radius!
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz,
                            vfx.radius * (0.25f + 0.80f * p), 0.45f, 36, 0f, 75, 212, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.AYATO_LOTUS_HIT -> {
                    // Blooming multi-petal Hydro Lotus bursting directly on enemy hit!
                    float rad = vfx.radius * (0.35f + 0.72f * p);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.15, rz, rad, 0.34f, 12, p * 2f, 88, 208, 255, alpha);
                    for (int i = 0; i < 6; i++) {
                        double a = (Math.PI * 2.0 * i) / 6.0;
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * rad * 0.6, ry + 0.45 + p * 0.5, rz + Math.sin(a) * rad * 0.6,
                                0.36f, 0.68f, 138, 228, 255, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.AYATO_HYDRO_SLASH -> {
                    // Huge sweeping expressive elemental crescent slash (Ayato & infused DPS!)
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    double rX = -dz, rZ = dx;
                    float tilt = (vfx.variant % 2 == 0) ? 0.24f : -0.24f;
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx - rX * (vfx.radius * 0.65), ry - tilt, rz - rZ * (vfx.radius * 0.65),
                            rX, tilt, rZ, vfx.radius * 1.45f, 0.72f, r, g, b, alpha);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx - rX * (vfx.radius * 0.55), ry - tilt + 0.08, rz - rZ * (vfx.radius * 0.55),
                            rX, tilt, rZ, vfx.radius * 1.25f, 0.30f, 255, 255, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.NEUVILLETTE_HYDRO_BEAM,
                     GenshinNetworking.SkillVfxPayload.SANDRONE_CRYO_LASER -> {
                    boolean isHydro = vfx.kind == GenshinNetworking.SkillVfxPayload.NEUVILLETTE_HYDRO_BEAM;
                    // For the local Neuvillette player, the live interpolated player-attached Hydro Pump renders every frame
                    // in renderPlayerAttachedPart2 so it never trails behind when moving or turning!
                    if (isHydro && ClientGenshinState.playerData != null && ClientGenshinState.playerData.neuvBeamTicks > 0) {
                        var actCi = ClientGenshinState.playerData.getActiveCharacter();
                        if (actCi != null && "neuvillette".equals(actCi.characterId)) break;
                    }
                    double dx = -Math.sin(vfx.yawRad) * Math.cos(vfx.pitchRad);
                    double dy = -Math.sin(vfx.pitchRad);
                    double dz = Math.cos(vfx.yawRad) * Math.cos(vfx.pitchRad);
                    float wOuter = isHydro ? 1.05f : 0.65f;
                    float wInner = isHydro ? 0.48f : 0.28f;
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry, rz,
                            dx, dy, dz, vfx.radius, wOuter, isHydro ? 48 : 138, isHydro ? 202 : 235, 255, alpha);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry, rz,
                            dx, dy, dz, vfx.radius, wInner, 225, 250, 255, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector,
                            rx + dx * vfx.radius * 0.9, ry + dy * vfx.radius * 0.9, rz + dz * vfx.radius * 0.9,
                            isHydro ? 2.4f : 1.5f, 0.30f, 18, p * 4f, isHydro ? 72 : 165, 228, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.ALHAITHAM_LASER_SLASH -> {
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx - dx * 3.5, ry + 1.8, rz - dz * 3.5,
                            dx, -0.45, dz, vfx.radius * 1.6f, 0.26f, 125, 255, 175, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.NAVIA_GEO_FAN -> {
                    // Wide golden Geo shotgun fan (like Kaeya's fan, in blazing Geo gold!)
                    for (int i = -4; i <= 4; i++) {
                        double a = vfx.yawRad + i * 0.14;
                        double dx = -Math.sin(a), dz = Math.cos(a);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx, ry, rz,
                                dx, 0.03 * (i % 2), dz, vfx.radius * (0.75f + 0.32f * p), 0.36f, 255, 210, 68, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.SIGEWINNE_HEART_RINGS -> {
                    // Growing pastel-aqua & rosy-pink Hydro Heart Ring!
                    float rad = 0.85f + vfx.radius * p;
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.35, rz, rad, 0.38f, 24, p * 1.5f, 115, 222, 255, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.40, rz, rad * 0.78f, 0.22f, 18, -p * 2.0f, 255, 155, 205, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.EMILIE_SKY_STRIKE -> {
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 5.5, rz, 0.72f * fade, 11.0f, 0.72f * fade, 125, 252, 95, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, vfx.radius * (0.35f + 0.70f * p), 0.38f, 28, p * 2.2f, 165, 255, 118, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES -> {
                    // Rapid criss-crossing luminous Cryo / Void-Cryo slashes (Skirk & Odette!)
                    for (int i = 0; i < 6; i++) {
                        double a = vfx.yawRad + i * 1.04;
                        double dx = -Math.sin(a), dz = Math.cos(a);
                        CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                                rx - dx * 2.8, ry + ((i % 3) - 1) * 0.55, rz - dz * 2.8,
                                dx, (i % 2 == 0 ? 0.36 : -0.36), dz, vfx.radius * 1.45f, 0.34f, r, g, b, alpha);
                    }
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry - 0.5, rz, vfx.radius, 0.38f, 32, p * 3f, r, g, b, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.KINICH_AJAW_BREATH -> {
                    // Thick glowing 8-bit green Dendro dragon laser beam blasting ground!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.8, rz, 0.72f, 3.8f, 0.72f, 95, 255, 65, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, vfx.radius * (0.4f + 0.65f * p), 0.42f, 24, p * 3f, 145, 255, 85, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.FLINS_LUNAR_PLUNGE -> {
                    // Circular silver-violet Lunar-Electro ground plunge shockwave (variant 1 = 2nd bigger circle with big Half-Moon texture in WorldOverlayRenderer!)
                    float outerR = vfx.radius * (0.34f + 0.74f * p);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.16, rz, outerR, vfx.variant == 1 ? 0.68f : 0.48f, 40, p * 2.5f, 210, 165, 255, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.24, rz, vfx.radius * (vfx.variant == 1 ? 0.82f : 0.55f), 0.26f, 32, -p * 3.5f, 245, 232, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.KAZUHA_MAPLE_PULSE -> {
                    // Kazuha Q tick pulse: full-radius expanding Anemo wind slash + swirling autumn maple leaf storm + 3D maple crest!
                    float pulseR = vfx.radius * (0.28f + 0.78f * p);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.22, rz, pulseR, 0.62f, 40, p * 3.2f, 88, 242, 198, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.55 + p * 0.9, rz, pulseR * 0.84f, 0.34f, 32, -p * 4.0f, 255, 128, 58, (int) (alpha * 0.92f));
                    Genshin3DSkillObjRenderer.renderNamedTintedAt(poseStack, collector, camPos, "kazuha_maple",
                            vfx.x, vfx.y + 1.15 + p * 1.4, vfx.z, p * 4.5f, 0.0f, 1.35f + p * 0.45f, 0xFFAA68, (int) (alpha * 0.90f));
                    for (int i = 0; i < 18; i++) {
                        double a = p * 3.8 + i * (Math.PI * 2.0 / 18.0);
                        double dist = pulseR * (0.45 + 0.55 * ((i % 3) / 2.0));
                        double ly = 0.4 + ((i * 0.37 + p * 2.8) % 2.8);
                        int lr = (i % 3 == 0) ? 255 : (i % 3 == 1 ? 255 : 92);
                        int lg = (i % 3 == 0) ? 84 : (i % 3 == 1 ? 196 : 245);
                        int lb = (i % 3 == 0) ? 45 : (i % 3 == 1 ? 56 : 198);
                        CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector,
                                rx + Math.cos(a) * dist, ry + ly, rz + Math.sin(a) * dist, 0.24f, 0.18f, lr, lg, lb, alpha);
                    }
                }
                case GenshinNetworking.SkillVfxPayload.VARKA_DUAL_SLASH -> {
                    // Varka dual-wield simultaneous Anemo + Infused Party-Element crossing greatsword slashes!
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    double rX = -dz, rZ = dx;
                    // Blade 1: Bright Anemo Gale Greatsword Arc
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx - rX * (vfx.radius * 0.65), ry - 0.18, rz - rZ * (vfx.radius * 0.65),
                            rX, 0.28, rZ, vfx.radius * 1.48f, 0.64f, 82, 255, 206, alpha);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx - rX * (vfx.radius * 0.55), ry - 0.15, rz - rZ * (vfx.radius * 0.55),
                            rX, 0.28, rZ, vfx.radius * 1.30f, 0.24f, 232, 255, 248, alpha);
                    // Blade 2: Simultaneously infused Party PECH Elemental Greatsword Arc crossing cleanly!
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx + rX * (vfx.radius * 0.65), ry + 0.18, rz + rZ * (vfx.radius * 0.65),
                            -rX, -0.28, -rZ, vfx.radius * 1.48f, 0.64f, r, g, b, alpha);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector,
                            rx + rX * (vfx.radius * 0.55), ry + 0.15, rz + rZ * (vfx.radius * 0.55),
                            -rX, -0.28, -rZ, vfx.radius * 1.30f, 0.24f, 255, 255, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.FLINS_HOLD_LIGHTNING -> {
                    // Multi-hit towering Lunar-Electro lightning strike from sky!
                    CharacterVisualsRenderer.drawLightningSegment(poseStack, collector, rx, ry + 12.0, rz, rx, ry + 0.1, rz, 215, 165, 255, alpha);
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 6.0, rz, 0.62f * fade, 12.0f, 0.62f * fade, 240, 215, 255, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.14, rz, vfx.radius, 0.34f, 24, p * 3f, 198, 142, 255, alpha);
                }
                case GenshinNetworking.SkillVfxPayload.NICOLE_HEX_PHANTOM -> {
                    // Glowing RED TRANSPARENT Hexerei party member phantom striking at enemy hit position!
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 0.92, rz, 0.55f, 1.45f, 0.38f, 255, 58, 72, (int) (alpha * 0.72f));
                    CharacterVisualsRenderer.drawTranslucentBox(poseStack, collector, rx, ry + 1.88, rz, 0.44f, 0.44f, 0.44f, 255, 95, 105, (int) (alpha * 0.78f));
                    double dx = -Math.sin(vfx.yawRad), dz = Math.cos(vfx.yawRad);
                    CharacterVisualsRenderer.drawGlowingBlade(poseStack, collector, rx - dx * 1.4, ry + 1.0, rz - dz * 1.4,
                            dx, 0.18, dz, 3.2f, 0.38f, 255, 72, 88, alpha);
                    CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, rx, ry + 0.12, rz, 2.2f, 0.24f, 20, p * 3f, 255, 65, 82, alpha);
                }
                default -> {}
            }
        }
    }
}
