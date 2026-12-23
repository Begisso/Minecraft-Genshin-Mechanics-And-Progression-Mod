package com.genshincraft.client.render;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.WeaponType;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.model3d.Genshin3DAnchorData;
import com.genshincraft.model3d.Genshin3DModelData;
import com.genshincraft.model3d.Genshin3DWeaponData;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Renders the active character's equipped 3D Genshin Impact weapon ({@code .gcweapon} + Ascended diffuse texture)
 * using the exact same cel-shaded {@link Genshin3DCharacterLayer#getGenshinCelRenderType} pipeline:
 * - Third-Person: Held cleanly in the exact 3D palm (Sword/Claymore/Polearm in Right Hand, Bow in Left Hand)
 *   during combat/attacks/skills with smooth 4-hit combo swings, gracefully sheathed diagonally behind the back
 *   when idle or holding vanilla tools, and Catalysts floating & orbiting beside the right shoulder!
 * - First-Person: Displays the active character's real 3D Genshin weapon instead of a flat 2D slot card!
 */
public final class Genshin3DWeaponRenderer {
    private static final float KEY_LX = 0.25f;
    private static final float KEY_LY = -0.78f;
    private static final float KEY_LZ = -0.57f;
    private static final float DEG2RAD = (float) (Math.PI / 180.0);
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    // Smooth dt-integrated catalyst spin angles (NEVER multiply elapsed wall-time by changing speed!)
    private static float tpCatalystSpin = 0.0f;
    private static long tpLastFrameNs = 0L;
    private static float fpCatalystSpin = 0.0f;
    private static long fpLastFrameNs = 0L;

    private Genshin3DWeaponRenderer() {}

    public static Genshin3DWeaponLoader.LoadedWeaponModel resolveActiveWeapon() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return null;
        CharacterInstance active = data.getActiveCharacter();
        if (active == null) return null;

        String weaponId = null;
        if (active.equippedWeaponUuid != null) {
            WeaponInstance inst = data.weapons.get(active.equippedWeaponUuid);
            if (inst != null && inst.weaponId != null && !inst.weaponId.isEmpty()) {
                weaponId = inst.weaponId;
            }
        }
        if (weaponId == null) {
            CharacterDef def = CharacterRegistry.get(active.characterId);
            weaponId = WeaponRegistry.defaultStarterFor(def.weaponType()).id();
        }
        return Genshin3DWeaponLoader.getWeapon(weaponId);
    }

    public static boolean isHoldingCombatSlotLocally() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        int slot = mc.player.getInventory().getSelectedSlot();
        ItemStack stack = mc.player.getInventory().getItem(slot);
        return slot >= 0 && slot < 4 && stack.getItem() instanceof CharacterSlotItem;
    }

    /**
     * Called inside {@link Genshin3DCharacterLayer#submit} while {@code poseStack} already has
     * {@code AVATAR_SCALE_COMPENSATION} applied around {@code FEET_Y}.
     */
    public static void submitThirdPersonWeapon(PoseStack poseStack, SubmitNodeCollector collector,
                                               int packedLight, int overlay, AvatarRenderState state,
                                               Genshin3DModelData charMesh,
                                               Genshin3DAnchorData.CharacterAnchor anchor,
                                               Matrix4f[] boneMats,
                                               float tintR, float tintG, float tintB) {
        Genshin3DWeaponLoader.LoadedWeaponModel loaded = resolveActiveWeapon();
        if (loaded == null) return;

        Genshin3DWeaponData weapon = loaded.mesh();
        int cat = weapon.category;

        // Check whether player is currently holding their Character Slot (1-4) vs vanilla Minecraft tools (5-9)
        boolean inCombatSlot = isHoldingCombatSlotLocally();
        boolean drawn = ClientGenshinState.isWeaponDrawn(inCombatSlot);

        // Scale weapon subtly to character body height (Loli 0.84x, Medium 0.96x, Tall 1.04x)
        float hScale = Math.max(0.82f, Math.min(1.06f, charMesh.height / 1.78f));
        float timeSec = state.ageInTicks * 0.05f;
        long now = System.currentTimeMillis();

        // Compute normalized combat swing progress [0..1] for snappy wrist/blade follow-through
        float swingDurMs = (cat == Genshin3DWeaponData.CAT_CLAYMORE) ? 460.0f : 320.0f;
        float swingElapsed = (now - ClientGenshinState.lastGenshinAttackMs) / swingDurMs;
        float swingT = (swingElapsed >= 0.0f && swingElapsed < 1.0f) ? swingElapsed : -1.0f;
        float skillElapsed = (now - ClientGenshinState.lastGenshinSkillMs) / 420.0f;
        float skillT = (skillElapsed >= 0.0f && skillElapsed < 1.0f) ? skillElapsed : -1.0f;
        float burstElapsed = (now - ClientGenshinState.lastGenshinBurstMs) / 560.0f;
        float burstT = (burstElapsed >= 0.0f && burstElapsed < 1.0f) ? burstElapsed : -1.0f;

        Matrix4f weaponMat = new Matrix4f();

        if (cat == Genshin3DWeaponData.CAT_CATALYST) {
            // Authentic Genshin Catalyst behavior (seen in Barbara Gameplay.mp4):
            // Materializes gracefully beside back-left shoulder during attacks/skills/bursts,
            // hovers calmly with gentle bob (zero manic spinning!), and fades out smoothly ~3s after stopping!
            long idleMs = now - ClientGenshinState.lastWeaponDrawnMs;
            boolean channeling = ClientGenshinState.activeHoldAttackChannel || ClientGenshinState.skillHoldActive;
            boolean inBurst = ClientGenshinState.isBurstCinematicActive();
            if (inBurst) return; // Hidden cleanly during Genshin Burst close-up cinematics!
            float visScale = 1.0f;
            if (!channeling) {
                if (idleMs > 3250L || !inCombatSlot) return;
                if (idleMs > 2800L) {
                    visScale = Math.max(0.0f, 1.0f - (idleMs - 2800L) / 450.0f);
                } else if (idleMs < 140L) {
                    visScale = Math.max(0.25f, idleMs / 140.0f);
                }
            }
            if (visScale <= 0.02f) return;

            float activeFlare = 0.0f;
            if (swingT >= 0.0f) activeFlare = Math.max(activeFlare, (float) Math.sin(swingT * Math.PI));
            if (skillT >= 0.0f) activeFlare = Math.max(activeFlare, (float) Math.sin(skillT * Math.PI));
            if (channeling) activeFlare = 1.0f;

            float bob = (float) Math.sin(timeSec * 2.1f) * 0.026f;
            // Floats beside back-left shoulder (+X in model space = character's left, matching Barbara Gameplay.mp4!)
            float orbitX = anchor.backX() + (0.36f + 0.06f * activeFlare);
            float orbitY = anchor.backY() - 0.10f + bob - 0.03f * activeFlare;
            float orbitZ = anchor.backZ() + 0.06f - 0.16f * activeFlare;

            // Calm gentle sway/float (never spinning wildly!)
            long nowNs = System.nanoTime();
            float dt = tpLastFrameNs == 0L ? 0.016f : Math.max(0.0f, Math.min(0.05f, (nowNs - tpLastFrameNs) * 1.0e-9f));
            tpLastFrameNs = nowNs;
            tpCatalystSpin = (tpCatalystSpin + dt * (0.32f + 0.42f * activeFlare)) % TWO_PI;

            float tiltX = (12.0f + 10.0f * activeFlare) * DEG2RAD;
            float tiltZ = (float) Math.sin(timeSec * 1.5f) * 0.07f;

            weaponMat.set(boneMats[Genshin3DModelData.LIMB_BODY])
                    .translate(orbitX, orbitY, orbitZ)
                    .rotateY(tpCatalystSpin)
                    .rotateX(tiltX)
                    .rotateZ(tiltZ)
                    .scale(hScale * visScale);
        } else if (!drawn) {
            // Authentic Genshin Impact back-sheath float behind upper back (diagonal, gentle hover bob!)
            float bob = (float) Math.sin(timeSec * 2.1f) * 0.022f;
            float backZOff = (cat == Genshin3DWeaponData.CAT_CLAYMORE) ? 0.045f
                    : (cat == Genshin3DWeaponData.CAT_BOW) ? 0.055f : 0.02f;

            weaponMat.set(boneMats[Genshin3DModelData.LIMB_BODY])
                    .translate(anchor.backX(), anchor.backY() + bob + 0.04f, anchor.backZ() + backZOff);

            if (cat == Genshin3DWeaponData.CAT_BOW) {
                // Bow stave flat against back, tilted gracefully diagonally
                weaponMat.rotateZ(-28.0f * DEG2RAD)
                        .rotateY(90.0f * DEG2RAD)
                        .scale(hScale * 0.94f);
            } else if (cat == Genshin3DWeaponData.CAT_POLEARM) {
                // Polearms float diagonally with the ornate spearhead / Crimson Moon Scythe rising proudly up-right!
                weaponMat.rotateZ(-32.0f * DEG2RAD)
                        .rotateY(90.0f * DEG2RAD)
                        .rotateX(-90.0f * DEG2RAD)
                        .translate(0.0f, 0.0f, 0.06f * hScale)
                        .scale(hScale * 0.96f);
            } else {
                // Sword / Claymore: hilt up-right, blade tip down-left, broadside flat against back!
                weaponMat.rotateZ(-34.0f * DEG2RAD)
                        .rotateY(90.0f * DEG2RAD)
                        .rotateX(90.0f * DEG2RAD)
                        .translate(0.0f, 0.0f, 0.34f * hScale)
                        .scale(hScale * 0.96f);
            }
        } else if (cat == Genshin3DWeaponData.CAT_BOW) {
            // Bow drawn in LEFT HAND palm (stave vertical, bow belly aiming forward along left forearm!)
            weaponMat.set(boneMats[Genshin3DModelData.LIMB_LEFT_ARM])
                    .translate(anchor.lHandX(), anchor.lHandY(), anchor.lHandZ())
                    .rotateX(90.0f * DEG2RAD)
                    .scale(hScale);
        } else {
            // Sword / Claymore / Polearm gripped firmly in RIGHT HAND palm!
            float wristPitch = (cat == Genshin3DWeaponData.CAT_CLAYMORE) ? 14.0f * DEG2RAD
                    : (cat == Genshin3DWeaponData.CAT_POLEARM) ? -8.0f * DEG2RAD : 6.0f * DEG2RAD;
            float wristYaw = 0.0f;
            float wristRoll = 0.0f;
            float thrustZ = 0.0f;

            if (swingT >= 0.0f) {
                float s = (float) Math.sin(swingT * Math.PI);
                int step = ClientGenshinState.genshinComboStep;
                if (cat == Genshin3DWeaponData.CAT_POLEARM) {
                    if (step == 0 || step == 2) {
                        // Fast forward spear thrust!
                        thrustZ = -0.32f * s;
                        wristPitch -= 16.0f * DEG2RAD * s;
                    } else {
                        // Sweeping halberd slash
                        wristYaw = (step == 1 ? 0.65f : -0.65f) * s;
                        wristRoll = (step == 1 ? -0.55f : 0.55f) * s;
                    }
                } else if (cat == Genshin3DWeaponData.CAT_CLAYMORE) {
                    float dir = (step % 2 == 0) ? 1.0f : -1.0f;
                    wristPitch += 28.0f * DEG2RAD * s;
                    wristRoll = dir * 0.72f * s;
                    wristYaw = dir * 0.35f * s;
                } else {
                    // Crisp 4-hit swordsmanship wrist flicks
                    switch (step) {
                        case 0 -> { wristRoll = -0.65f * s; wristPitch += 18.0f * DEG2RAD * s; }
                        case 1 -> { wristRoll = 0.65f * s;  wristPitch -= 12.0f * DEG2RAD * s; }
                        case 2 -> { thrustZ = -0.18f * s;   wristRoll = 0.25f * s; }
                        default -> { wristPitch += 34.0f * DEG2RAD * s; }
                    }
                }
            }

            // Compensate character's rest-pose arm outward splay so blade points straight forward!
            float restOutR = computeRestArmOutAngle(charMesh, anchor, true);
            weaponMat.set(boneMats[Genshin3DModelData.LIMB_RIGHT_ARM])
                    .translate(anchor.rHandX(), anchor.rHandY(), anchor.rHandZ())
                    .rotateZ(-restOutR * 0.85f)
                    .rotateY(wristYaw)
                    .rotateX(wristPitch)
                    .rotateZ(wristRoll)
                    .translate(0.0f, 0.0f, thrustZ)
                    .scale(hScale);
        }

        submitWeaponMesh(poseStack, collector, packedLight, overlay, loaded, weaponMat, tintR, tintG, tintB);
    }

    /**
     * Renders the active character's real 3D Genshin weapon in FIRST-PERSON view when holding slots 1-4!
     * Note: First-person camera space has +X right, +Y up, -Z forward (opposite Y from entity model space).
     */
    public static boolean submitFirstPersonWeapon(PoseStack poseStack, SubmitNodeCollector collector,
                                                  int packedLight, HumanoidArm arm,
                                                  float equipProgress, float swingProgress) {
        Genshin3DWeaponLoader.LoadedWeaponModel loaded = resolveActiveWeapon();
        if (loaded == null) return false;

        Genshin3DWeaponData weapon = loaded.mesh();
        int cat = weapon.category;
        int side = (arm == HumanoidArm.RIGHT) ? 1 : -1;

        long now = System.currentTimeMillis();
        float timeSec = (now % 600_000L) * 0.001f;
        float swingDurMs = (cat == Genshin3DWeaponData.CAT_CLAYMORE) ? 420.0f : 290.0f;
        float gSwing = (now - ClientGenshinState.lastGenshinAttackMs) / swingDurMs;
        float gSwingSin = (gSwing >= 0.0f && gSwing < 1.0f) ? (float) Math.sin(gSwing * Math.PI) : 0.0f;
        float combinedSwing = Math.max(gSwingSin, (float) Math.sin(Math.sqrt(Math.max(0.0f, swingProgress)) * Math.PI));

        float skillElapsed = (now - ClientGenshinState.lastGenshinSkillMs) / 380.0f;
        float skillSin = (skillElapsed >= 0.0f && skillElapsed < 1.0f) ? (float) Math.sin(skillElapsed * Math.PI) : 0.0f;
        float burstElapsed = (now - ClientGenshinState.lastGenshinBurstMs) / 500.0f;
        float burstSin = (burstElapsed >= 0.0f && burstElapsed < 1.0f) ? (float) Math.sin(burstElapsed * Math.PI) : 0.0f;
        float castPulse = Math.max(skillSin, burstSin);
        boolean holdingCharge = ClientGenshinState.activeHoldAttackChannel || ClientGenshinState.skillHoldActive;

        poseStack.pushPose();

        // Equip drop & subtle breathing sway
        float breathY = (float) Math.sin(timeSec * 2.3f) * 0.012f;
        float equipDrop = -0.45f * equipProgress;

        if (cat == Genshin3DWeaponData.CAT_CATALYST) {
            float flare = Math.max(combinedSwing, Math.max(castPulse, holdingCharge ? 0.9f : 0.0f));
            long nowNs = System.nanoTime();
            float dt = fpLastFrameNs == 0L ? 0.016f : Math.max(0.0f, Math.min(0.05f, (nowNs - fpLastFrameNs) * 1.0e-9f));
            fpLastFrameNs = nowNs;
            fpCatalystSpin = (fpCatalystSpin + dt * (0.55f + 1.30f * flare)) % TWO_PI;
            poseStack.translate(side * (0.48f - 0.14f * flare), -0.34f + breathY + equipDrop + 0.08f * flare, -0.82f - 0.16f * flare);
            poseStack.rotate(new Quaternionf()
                    .rotateY(fpCatalystSpin)
                    .rotateX(16.0f * DEG2RAD)
                    .rotateZ(180.0f * DEG2RAD)); // Flip entity -Y up -> camera +Y up!
            poseStack.scale(0.85f, 0.85f, 0.85f);
        } else if (cat == Genshin3DWeaponData.CAT_BOW) {
            float draw = Math.max(combinedSwing, holdingCharge ? 0.85f : 0.0f);
            poseStack.translate(side * (0.46f - 0.18f * draw), -0.28f + breathY + equipDrop + 0.05f * draw, -0.78f + 0.12f * draw);
            poseStack.rotate(new Quaternionf()
                    .rotateY(side * (-14.0f + 12.0f * draw) * DEG2RAD)
                    .rotateZ(side * (16.0f - 14.0f * draw) * DEG2RAD)
                    .rotateX(-6.0f * DEG2RAD)
                    .rotateZ(180.0f * DEG2RAD));
            poseStack.scale(0.62f, 0.62f, 0.62f);
        } else {
            // Sword / Claymore / Polearm in first-person right hand!
            int step = ClientGenshinState.genshinComboStep;
            float dir = (step % 2 == 0) ? 1.0f : -1.0f;
            float baseScale = (cat == Genshin3DWeaponData.CAT_POLEARM) ? 0.44f
                    : (cat == Genshin3DWeaponData.CAT_CLAYMORE) ? 0.46f : 0.58f;

            float tx = side * 0.54f - side * 0.36f * combinedSwing * (step % 2 == 0 ? 1.0f : 0.55f);
            float ty = -0.44f + breathY + equipDrop - 0.14f * combinedSwing + 0.16f * castPulse;
            float tz = -0.72f - (cat == Genshin3DWeaponData.CAT_POLEARM ? 0.38f : 0.22f) * combinedSwing;
            poseStack.translate(tx, ty, tz);

            // Base RPG viewmodel pose: blade angled nicely upward-forward-inward; flips entity -Y -> camera +Y via scale/rot
            float pitchDeg = 52.0f - 78.0f * combinedSwing + 18.0f * castPulse;
            float yawDeg = side * (16.0f + dir * 48.0f * combinedSwing);
            float rollDeg = side * (-14.0f - dir * 42.0f * combinedSwing);

            poseStack.rotate(new Quaternionf()
                    .rotateY(yawDeg * DEG2RAD)
                    .rotateX(pitchDeg * DEG2RAD)
                    .rotateZ(rollDeg * DEG2RAD)
                    .rotateZ(180.0f * DEG2RAD));
            poseStack.scale(baseScale, baseScale, baseScale);
        }

        Matrix4f identity = new Matrix4f();
        submitWeaponMesh(poseStack, collector, packedLight, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                loaded, identity, 1.0f, 1.0f, 1.0f);
        poseStack.popPose();
        return true;
    }

    public static float computeRestArmOutAngle(Genshin3DModelData mesh,
                                               Genshin3DAnchorData.CharacterAnchor anchor,
                                               boolean rightArm) {
        float shX = mesh.pivotX[rightArm ? Genshin3DModelData.LIMB_RIGHT_ARM : Genshin3DModelData.LIMB_LEFT_ARM];
        float shY = mesh.pivotY[rightArm ? Genshin3DModelData.LIMB_RIGHT_ARM : Genshin3DModelData.LIMB_LEFT_ARM];
        float hX = rightArm ? anchor.rHandX() : anchor.lHandX();
        float hY = rightArm ? anchor.rHandY() : anchor.lHandY();
        float dx = rightArm ? (shX - hX) : (hX - shX);
        float dy = Math.max(0.15f, hY - shY);
        float ang = (float) Math.atan2(dx, dy);
        return Math.max(0.0f, Math.min(0.55f, ang));
    }

    private static void submitWeaponMesh(PoseStack poseStack, SubmitNodeCollector collector,
                                         int packedLight, int overlay,
                                         Genshin3DWeaponLoader.LoadedWeaponModel loaded,
                                         Matrix4f localTransform,
                                         float tintR, float tintG, float tintB) {
        Genshin3DWeaponData mesh = loaded.mesh();
        int vc = mesh.vertCount;
        float[] outPos = new float[vc * 3];
        int[] outR = new int[vc];
        int[] outG = new int[vc];
        int[] outB = new int[vc];

        float[] srcPos = mesh.pos;
        float[] srcNorm = mesh.norm;

        for (int v = 0; v < vc; v++) {
            int p3 = v * 3;
            float px = srcPos[p3];
            float py = srcPos[p3 + 1];
            float pz = srcPos[p3 + 2];
            float nx = srcNorm[p3];
            float ny = srcNorm[p3 + 1];
            float nz = srcNorm[p3 + 2];

            outPos[p3]     = localTransform.m00() * px + localTransform.m10() * py + localTransform.m20() * pz + localTransform.m30();
            outPos[p3 + 1] = localTransform.m01() * px + localTransform.m11() * py + localTransform.m21() * pz + localTransform.m31();
            outPos[p3 + 2] = localTransform.m02() * px + localTransform.m12() * py + localTransform.m22() * pz + localTransform.m32();

            float tnx = localTransform.m00() * nx + localTransform.m10() * ny + localTransform.m20() * nz;
            float tny = localTransform.m01() * nx + localTransform.m11() * ny + localTransform.m21() * nz;
            float tnz = localTransform.m02() * nx + localTransform.m12() * ny + localTransform.m22() * nz;
            float nLen = (float) Math.sqrt(tnx * tnx + tny * tny + tnz * tnz);
            if (nLen > 1e-4f) {
                tnx /= nLen;
                tny /= nLen;
                tnz /= nLen;
            }
            // Crisp metallic-anime Genshin 2-tone cel lighting matching character shading!
            float ndotl = tnx * KEY_LX + tny * KEY_LY + tnz * KEY_LZ;
            float t = smoothstep(-0.18f, 0.25f, ndotl);
            float sr = 0.86f + 0.14f * t;
            float sg = 0.86f + 0.14f * t;
            float sb = 0.90f + 0.10f * t;

            outR[v] = clampByte(sr * tintR * 255.0f);
            outG[v] = clampByte(sg * tintG * 255.0f);
            outB[v] = clampByte(sb * tintB * 255.0f);
        }

        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;

        RenderType celType = Genshin3DCharacterLayer.getGenshinCelRenderType(loaded.textureId());
        collector.submitCustomGeometry(poseStack, celType, (pose, consumer) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                int i0 = idxArr[tb];
                int i1 = idxArr[tb + 1];
                int i2 = idxArr[tb + 2];
                emitVert(consumer, pose, outPos, uvArr, outR, outG, outB, i0, overlay, packedLight);
                emitVert(consumer, pose, outPos, uvArr, outR, outG, outB, i1, overlay, packedLight);
                emitVert(consumer, pose, outPos, uvArr, outR, outG, outB, i2, overlay, packedLight);
                emitVert(consumer, pose, outPos, uvArr, outR, outG, outB, i2, overlay, packedLight);
            }
        });
    }

    private static void emitVert(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose,
                                 float[] pos, float[] uv, int[] r, int[] g, int[] b,
                                 int vi, int overlay, int packedLight) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(r[vi], g[vi], b[vi], 255)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(overlay)
                .setLight(packedLight)
                .setNormal(pose, 0.0f, -1.0f, 0.0f);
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
