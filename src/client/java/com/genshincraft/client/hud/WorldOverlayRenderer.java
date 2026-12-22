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
            // Persistent glowing 4-leaf green Seed of Skandha clover emblem on every Nahida-marked enemy!
            if (snap.seedMarked()) {
                renderSeedOfSkandhaClover(poseStack, collector, camera, camPos,
                        mob.getX(), mob.getY() + mob.getBbHeight() * 0.56, mob.getZ(),
                        Math.max(0.55f, mob.getBbWidth() * 0.65f), (now % 4000L) / 4000.0f);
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

        // === 3B. PERSISTENT SIGNATURE GENSHIN AURAS, DOMES & MORPHS ===
        var pData = ClientGenshinState.playerData;
        if (pData != null) {
            float timeSec = (now % 60_000L) / 1000.0f;
            double px = client.player.getX();
            double py = client.player.getY();
            double pz = client.player.getZ();

            // 1. Nahida Shrine of Maya — persistent glowing arched emerald Sumeru palace dome!
            if (pData.nahidaShrineTicks > 0) {
                float fade = Math.min(1.0f, pData.nahidaShrineTicks / 25.0f);
                renderNahidaShrineDome(poseStack, collector, camPos,
                        pData.nahidaShrineX, pData.nahidaShrineY, pData.nahidaShrineZ,
                        10.2f, 8.2f, timeSec, fade);
            }
            // 2. Nilou Tranquility Aura — persistent wide rippling aqua lotus water pool!
            if (pData.nilouWaterRingTicks > 0) {
                float fade = Math.min(1.0f, pData.nilouWaterRingTicks / 20.0f);
                renderNilouWaterPool(poseStack, collector, camPos, px, py + 0.06, pz, 4.6f, timeSec, fade);
            }
            // 3. Barbara Melody Loop — continuous glowing aqua-lavender musical-staff ribbons & floating bubbles!
            if (pData.barbaraLoopTicks > 0) {
                float fade = Math.min(1.0f, pData.barbaraLoopTicks / 20.0f);
                renderBarbaraMelodyRibbon(poseStack, collector, camera, camPos, px, py + 0.95, pz, 1.48f, timeSec, fade);
            }
            // 4. Lauma Frostgrove Sanctuary — persistent glowing emerald-mint lunar ground ring!
            if (pData.laumaSanctuaryTicks > 0) {
                float fade = Math.min(1.0f, pData.laumaSanctuaryTicks / 20.0f);
                renderLaumaSanctuaryRing(poseStack, collector, camPos, px, py + 0.08, pz, 4.8f, timeSec, fade);
            }
            // 5. Lauma Spirit Envoy Morph — luminous translucent glowing white-cyan Stag silhouette, Moon-Antlers & flanking deer spirits!
            var activeCi = pData.getActiveCharacter();
            if (activeCi != null && "lauma".equals(activeCi.characterId)
                    && (ClientGenshinState.activeHoldAttackChannel || ClientGenshinState.activeAlternateSprint)) {
                renderLaumaStagMorph(poseStack, collector, camera, camPos,
                        px, py, pz, (float) Math.toRadians(-client.player.getYRot()), timeSec);
            }
            // 6. Lunar-Crystallize: 3 glowing Geo Moondrift Statues (Moondrift Harmony triangle!)
            if (pData.moondriftTicks > 0) {
                float fade = Math.min(1.0f, pData.moondriftTicks / 20.0f);
                renderThreeMoondriftStatues(poseStack, collector, camera, camPos,
                        pData.moondriftX, pData.moondriftY, pData.moondriftZ,
                        pData.moondriftTriggerCount, timeSec, fade);
            }
            // 7. Lunar-Charged: Hovering Silver-Violet Thundercloud!
            if (pData.thundercloudTicks > 0) {
                float fade = Math.min(1.0f, pData.thundercloudTicks / 18.0f);
                renderLunarThundercloud(poseStack, collector, camera, camPos,
                        pData.thundercloudX, pData.thundercloudY, pData.thundercloudZ, timeSec, fade);
            }
            // 8. Columbina Gravity Ripple (orbiting active player) & Lunar Domain (silver-aqua dome)!
            if (pData.columbinaRippleTicks > 0) {
                float fade = Math.min(1.0f, pData.columbinaRippleTicks / 20.0f);
                renderColumbinaGravityRipple(poseStack, collector, camera, camPos, px, py + 0.14, pz,
                        pData.columbinaGravity / 60.0f, pData.columbinaDominantLunar, timeSec, fade);
            }
            if (pData.columbinaDomainTicks > 0) {
                float fade = Math.min(1.0f, pData.columbinaDomainTicks / 25.0f);
                renderColumbinaLunarDomain(poseStack, collector, camPos,
                        pData.columbinaDomainX, pData.columbinaDomainY, pData.columbinaDomainZ,
                        10.5f, 8.6f, timeSec, fade);
            }
            // 9. Ineffa Birgitta Floating Electro Drone!
            if (pData.ineffaBirgittaTicks > 0) {
                float fade = Math.min(1.0f, pData.ineffaBirgittaTicks / 20.0f);
                renderIneffaBirgittaDrone(poseStack, collector, camera, camPos,
                        pData.ineffaBirgittaX, pData.ineffaBirgittaY, pData.ineffaBirgittaZ, timeSec, fade);
            }
            // 10. Zibai Lunar Phase Shift ambient golden-celadon adeptal ring!
            if (pData.zibaiPhaseTicks > 0 && activeCi != null && "zibai".equals(activeCi.characterId)) {
                float fade = Math.min(1.0f, pData.zibaiPhaseTicks / 20.0f);
                int zAlpha = (int) (fade * (pData.zibaiRadiance >= 70f ? 225 : 155));
                renderHorizontalRing(poseStack, collector, camPos, px, py + 0.08, pz, 1.85f, 0.28f, 20, timeSec * 2.2f, 255, 228, 130, zAlpha);
                if (pData.zibaiRadiance >= 70f) {
                    renderHorizontalRing(poseStack, collector, camPos, px, py + 0.16, pz, 2.35f, 0.22f, 24, -timeSec * 3.0f, 165, 255, 225, zAlpha);
                }
            }
            // 11. Persistent World 3D SkillObj Deployables (Guoba, Oz, Yae Sesshou Sakura, Kokomi Jellyfish, Albedo Flower, Layla Dreamsphere, Ushi, Jade Screen, Yuegui, etc.)!
            for (var dep : pData.deployables) {
                if (dep.remainingTicks <= 0) continue;
                var depObj = com.genshincraft.model3d.SkillObjRegistry.forDeployable(dep.ownerCharId, dep.kind);
                if (depObj == null) continue;
                double dx = dep.followsPlayer ? px : dep.x;
                double dy = dep.followsPlayer ? py : dep.y;
                double dz = dep.followsPlayer ? pz : dep.z;
                com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderPersistentDeployable(
                        poseStack, collector, camPos, depObj, dx, dy, dz, dep.remainingTicks, timeSec);
            }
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
            case SkillVfxPayload.BLOOM_STAR_BURST -> {
                // Dramatic 8-point neon lime-yellow radial star-flare blast matching real Genshin Bountiful/Bloom explosions!
                float rad = vfx.radius * (0.35f + easeOut * 0.85f);
                renderBloomStarBurst(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad, r, g, b, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.08, vfx.z, rad, 0.55f * fade + 0.14f, 20, t * 2.0f, r, g, b, alpha);
                renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, vfx.y + 0.25, vfx.z, rad * 0.52f, 235, 255, 130, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.MOON_ANTLER_BURST -> {
                // Towering luminous emerald-cyan Moon-Antler / Sacred Tree arch behind Lauma!
                renderLaumaMoonAntlerArch(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.radius, t, alpha);
            }
            case SkillVfxPayload.BARBARA_FOUNTAIN -> {
                // Tall splashing aqua water-column fountain (Barbara CA / star-spangled Burst pool!)
                float hCol = (vfx.variant >= 2 ? 4.8f : 3.6f) * (0.45f + easeOut * 0.65f);
                float rad = vfx.radius * (0.55f + easeOut * 0.55f);
                renderGroundGlowPool(poseStack, collector, camPos, vfx.x, vfx.y + 0.05, vfx.z, rad * 1.15f, r, g, b, (int) (alpha * 0.65f));
                renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad * 0.42f * (1.0f - 0.25f * t), hCol, 16, r, g, b, (int) (alpha * 0.82f));
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.15, vfx.z, rad, 0.45f, 20, t * 3.0f, 150, 235, 255, alpha);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + hCol * 0.65f, vfx.z, rad * 0.72f, 0.30f, 16, -t * 3.8f, 210, 248, 255, (int) (alpha * 0.90f));
                renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, vfx.y + hCol * 0.85f, vfx.z, rad * 0.48f, 185, 245, 255, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.NAHIDA_KEYCAP -> {
                // Iconic luminous lime square keycap rune stamped on the ground!
                float sz = vfx.radius * (0.75f + easeOut * 0.32f);
                renderSquareGroundFrame(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, sz, 0.20f, vfx.yawRad, r, g, b, alpha);
                renderSquareGroundFrame(poseStack, collector, camPos, vfx.x, vfx.y + 0.04, vfx.z, sz * 0.55f, 0.14f, vfx.yawRad, 215, 255, 165, (int) (alpha * 0.92f));
            }
            case SkillVfxPayload.NAHIDA_DRAG_BOX -> {
                // Iconic glowing green drag-select selection rectangle for Nahida Charged Attack!
                float sz = vfx.radius * (0.45f + easeOut * 0.65f);
                renderGroundGlowPool(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, sz * 0.85f, r, g, b, (int) (alpha * 0.40f));
                renderSquareGroundFrame(poseStack, collector, camPos, vfx.x, vfx.y + 0.06, vfx.z, sz, 0.28f, vfx.yawRad, r, g, b, alpha);
                renderSquareGroundFrame(poseStack, collector, camPos, vfx.x, vfx.y + 0.95f * (1.0f - t), vfx.z, sz * 0.95f, 0.16f, vfx.yawRad, 210, 255, 155, (int) (alpha * 0.80f));
            }
            case SkillVfxPayload.NILOU_CRESCENT -> {
                // Wide dazzling sweeping golden-or-aqua crescent ribbon for Nilou Sword Dance & Water Wheel!
                float rad = vfx.radius * (0.76f + easeOut * 0.36f);
                float sweep = (vfx.variant >= 4) ? (float) (Math.PI * 1.65) : (float) (Math.PI * 1.18);
                float tilt = (vfx.variant % 2 == 0) ? 0.18f : -0.22f;
                renderOrientedSlashRibbon(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, rad, 0.62f, tilt, sweep, t, r, g, b, alpha);
                renderOrientedSlashRibbon(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, rad * 1.05f, 0.26f, tilt, sweep, t,
                        Math.min(255, r + 95), Math.min(255, g + 95), Math.min(255, b + 95), (int) (alpha * 0.92f));
            }
            case SkillVfxPayload.ZIBAI_HORSE_CHARGE -> {
                // Spectral celadon-gold White Horse surging forward during Zibai's Spirit Steed's Stride!
                renderZibaiSpectralHorse(poseStack, collector, camera, camPos,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.radius, t, alpha);
            }
            case SkillVfxPayload.MOONDRIFT_BEAM -> {
                // Brilliant golden Geo Moondrift Harmony beam from statue to target!
                renderOrientedLanceBeam(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, vfx.radius, 0.32f * fade + 0.08f, 255, 230, 120, alpha);
                renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, 0.72f * fade, 255, 245, 190, alpha);
            }
            case SkillVfxPayload.THUNDERCLOUD_BOLT -> {
                // Silver-violet vertical Lunar-Charged lightning bolt striking down from Thundercloud!
                renderOrientedLanceBeam(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.yawRad, vfx.pitchRad, vfx.radius, 0.36f * fade + 0.07f, 205, 165, 255, alpha);
                renderBillboardGlow(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, 0.95f * fade, 235, 210, 255, alpha);
            }
            case SkillVfxPayload.SKILL_OBJ_3D -> {
                var def = com.genshincraft.model3d.SkillObjRegistry.byIndex(vfx.variant);
                if (def != null) {
                    float timeSec = (System.currentTimeMillis() % 60_000L) / 1000.0f;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderTimedEffect(
                            poseStack, collector, camPos, def, vfx.x, vfx.y, vfx.z,
                            vfx.yawRad, vfx.radius, t, timeSec);
                }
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

    // =========================================================================
    // PERSISTENT & SIGNATURE GENSHIN 3D VFX RENDERERS
    // =========================================================================

    /** Persistent Nahida Shrine of Maya: glowing arched emerald Sumeru palace dome with 8 pillars & lotus crown! */
    private static void renderNahidaShrineDome(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                               double cx, double cy, double cz, float radius, float height,
                                               float timeSec, float fade) {
        int aWall = Math.max(0, Math.min(255, (int) (fade * 125)));
        int aTrim = Math.max(0, Math.min(255, (int) (fade * 190)));
        if (aWall <= 4) return;
        // Glowing emerald floor circles
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.08, cz, radius, 0.45f, 32, timeSec * 0.25f, 110, 248, 120, aTrim);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.10, cz, radius * 0.55f, 0.26f, 24, -timeSec * 0.35f, 175, 255, 165, (int) (aTrim * 0.8f));

        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            int pillars = 8;
            float archBaseH = height * 0.58f;
            float apexH = height * 1.12f;
            for (int i = 0; i < pillars; i++) {
                double ang = (Math.PI * 2.0 * i) / pillars + timeSec * 0.06;
                double nextAng = (Math.PI * 2.0 * (i + 1)) / pillars + timeSec * 0.06;
                float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                float tx = -s * 0.34f, tz = c * 0.34f;
                float px = c * radius, pz = s * radius;
                // Tall glowing Sumeru temple pillar
                emitDoubleSidedQuad(vc, pose,
                        px - tx, 0f, pz - tz, px + tx, 0f, pz + tz,
                        px + tx, archBaseH, pz + tz, px - tx, archBaseH, pz - tz,
                        105, 238, 125, aWall);
                // Arched dome rib curving from pillar top to lotus apex
                float midR = radius * 0.58f;
                float midY = height * 0.96f;
                float mx = c * midR, mz = s * midR;
                emitDoubleSidedQuad(vc, pose,
                        px - tx * 0.7f, archBaseH, pz - tz * 0.7f,
                        px + tx * 0.7f, archBaseH, pz + tz * 0.7f,
                        mx + tx * 0.5f, midY, mz + tz * 0.5f,
                        mx - tx * 0.5f, midY, mz - tz * 0.5f,
                        145, 255, 145, aTrim);
                emitDoubleSidedQuad(vc, pose,
                        mx - tx * 0.5f, midY, mz - tz * 0.5f,
                        mx + tx * 0.5f, midY, mz + tz * 0.5f,
                        tx * 0.18f, apexH, tz * 0.18f,
                        -tx * 0.18f, apexH, -tz * 0.18f,
                        185, 255, 175, aTrim);
                // Luminous translucent arch-window frieze connecting neighboring pillars
                float nc = (float) Math.cos(nextAng), ns = (float) Math.sin(nextAng);
                float nx = nc * radius, nz = ns * radius;
                emitDoubleSidedQuad(vc, pose,
                        px, archBaseH - 0.85f, pz, nx, archBaseH - 0.85f, nz,
                        nx, archBaseH + 0.35f, nz, px, archBaseH + 0.35f, pz,
                        95, 225, 115, (int) (aWall * 0.72f));
            }
        });
        poseStack.popPose();
    }

    /** Persistent Nahida Seed of Skandha: rotating glowing 4-leaf green clover mark on marked enemies! */
    private static void renderSeedOfSkandhaClover(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double x, double y, double z, float size, float phase) {
        float pulse = 0.92f + 0.10f * (float) Math.sin(phase * Math.PI * 4.0);
        float rOuter = size * pulse;
        float wPetal = size * 0.28f;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            for (int k = 0; k < 4; k++) {
                double a = (Math.PI * 0.5 * k) + Math.PI * 0.25;
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                float px = -dy * wPetal, py = dx * wPetal;
                float mid = rOuter * 0.48f;
                emitDoubleSidedQuad(vc, pose,
                        0f, 0f, 0f,
                        dx * mid + px, dy * mid + py, 0f,
                        dx * rOuter, dy * rOuter, 0f,
                        dx * mid - px, dy * mid - py, 0f,
                        135, 255, 88, 220);
            }
            float c = size * 0.16f;
            emitDoubleSidedQuad(vc, pose, -c, -c, 0.01f, c, -c, 0.01f, c, c, 0.01f, -c, c, 0.01f, 235, 255, 175, 245);
        });
        poseStack.popPose();
    }

    /** Persistent Barbara Melody Loop: undulating aqua-lavender musical-staff ribbons & floating shimmering bubbles! */
    private static void renderBarbaraMelodyRibbon(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float radius,
                                                  float timeSec, float fade) {
        int alpha = Math.max(0, Math.min(255, (int) (fade * 205)));
        if (alpha <= 5) return;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            int segs = 28;
            for (int strand = 0; strand < 3; strand++) {
                float yBase = (strand - 1) * 0.16f;
                int cr = strand == 1 ? 195 : 105;
                int cg = strand == 1 ? 165 : 225;
                int cb = 255;
                float bandH = 0.07f;
                for (int i = 0; i < segs; i++) {
                    double a0 = timeSec * 1.9 + (Math.PI * 2.0 * i) / segs;
                    double a1 = timeSec * 1.9 + (Math.PI * 2.0 * (i + 1)) / segs;
                    float w0 = yBase + (float) Math.sin(a0 * 2.0 + strand * 1.2) * 0.20f;
                    float w1 = yBase + (float) Math.sin(a1 * 2.0 + strand * 1.2) * 0.20f;
                    float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
                    float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                    emitDoubleSidedQuad(vc, pose,
                            x0, w0 - bandH, z0, x1, w1 - bandH, z1,
                            x1, w1 + bandH, z1, x0, w0 + bandH, z0,
                            cr, cg, cb, alpha);
                }
            }
        });
        poseStack.popPose();
        // 5 orbiting shimmering water bubbles & pastel star sparkles
        for (int b = 0; b < 5; b++) {
            double ang = timeSec * 2.2 + b * (Math.PI * 2.0 / 5.0);
            double bx = cx + Math.cos(ang) * (radius + 0.18);
            double by = cy + Math.sin(timeSec * 3.1 + b * 1.4) * 0.38;
            double bz = cz + Math.sin(ang) * (radius + 0.18);
            int br = (b % 2 == 0) ? 140 : 255;
            int bg = (b % 2 == 0) ? 235 : 210;
            int bb = (b % 2 == 0) ? 255 : 245;
            renderBillboardGlow(poseStack, collector, camera, camPos, bx, by, bz, 0.24f, br, bg, bb, alpha);
        }
    }

    /** Persistent Nilou Tranquility Aura: wide rippling aqua lotus water pool on the ground! */
    private static void renderNilouWaterPool(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double cx, double cy, double cz, float radius, float timeSec, float fade) {
        int aPool = Math.max(0, Math.min(255, (int) (fade * 115)));
        int aRing = Math.max(0, Math.min(255, (int) (fade * 205)));
        if (aRing <= 5) return;
        renderGroundGlowPool(poseStack, collector, camPos, cx, cy, cz, radius * 0.98f, 70, 215, 255, aPool);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.03, cz, radius, 0.38f, 28, timeSec * 0.85f, 95, 235, 255, aRing);
        // 2 animated outward-expanding water ripple rings
        for (int rIdx = 0; rIdx < 2; rIdx++) {
            float cyc = (timeSec * 0.65f + rIdx * 0.5f) % 1.0f;
            float rRad = radius * (0.25f + cyc * 0.72f);
            int rAlpha = (int) (aRing * (1.0f - cyc) * 0.9f);
            renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.05, cz, rRad, 0.22f, 22, -timeSec * 0.6f, 175, 248, 255, rAlpha);
        }
    }

    /** Persistent Lauma Frostgrove Sanctuary: glowing emerald-mint moon ground ring with rotating lunar arcs! */
    private static void renderLaumaSanctuaryRing(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                 double cx, double cy, double cz, float radius, float timeSec, float fade) {
        int aPool = Math.max(0, Math.min(255, (int) (fade * 105)));
        int aRing = Math.max(0, Math.min(255, (int) (fade * 210)));
        if (aRing <= 5) return;
        renderGroundGlowPool(poseStack, collector, camPos, cx, cy, cz, radius * 0.96f, 65, 245, 185, aPool);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.03, cz, radius, 0.42f, 28, timeSec * 0.9f, 95, 255, 200, aRing);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.06, cz, radius * 0.64f, 0.24f, 20, -timeSec * 1.4f, 180, 255, 230, (int) (aRing * 0.85f));
    }

    /** Lauma Spirit Envoy Morph: glowing translucent white-cyan spectral Stag silhouette, branching Moon-Antlers & flanking spirit wisps! */
    private static void renderLaumaStagMorph(PoseStack poseStack, SubmitNodeCollector collector,
                                             CameraRenderState camera, Vec3 camPos,
                                             double cx, double cy, double cz, float yawRad, float timeSec) {
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        double rx = Math.cos(yawRad), rz = -Math.sin(yawRad);
        float bob = (float) Math.sin(timeSec * 7.5f) * 0.08f;

        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.08, cz, 1.55f, 0.28f, 18, timeSec * 2.5f, 115, 255, 225, 185);
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y + bob, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            // Luminous spectral Stag torso & arched chest/neck aligned with movement facing
            float bodyY0 = 0.68f, bodyY1 = 1.38f;
            float back = -0.82f, front = 0.78f;
            float hw = 0.34f;
            // Left & right glowing translucent stag body flanks
            for (float side : new float[]{-hw, hw}) {
                emitDoubleSidedQuad(vc, pose,
                        (float) (fx * back + rx * side), bodyY0, (float) (fz * back + rz * side),
                        (float) (fx * front + rx * side), bodyY0 + 0.10f, (float) (fz * front + rz * side),
                        (float) (fx * front + rx * side), bodyY1 + 0.14f, (float) (fz * front + rz * side),
                        (float) (fx * back + rx * side), bodyY1, (float) (fz * back + rz * side),
                        195, 255, 248, 175);
            }
            // Graceful luminous neck & glowing crown above Lauma
            emitDoubleSidedQuad(vc, pose,
                    (float) (fx * 0.42 - rx * 0.22), 1.25f, (float) (fz * 0.42 - rz * 0.22),
                    (float) (fx * 0.42 + rx * 0.22), 1.25f, (float) (fz * 0.42 + rz * 0.22),
                    (float) (fx * 0.78 + rx * 0.16), 2.08f, (float) (fz * 0.78 + rz * 0.16),
                    (float) (fx * 0.78 - rx * 0.16), 2.08f, (float) (fz * 0.78 - rz * 0.16),
                    220, 255, 252, 200);
            // Branching glowing Moon-Antlers sweeping out & up on both sides!
            for (float sgn : new float[]{-1f, 1f}) {
                float ax0 = (float) (fx * 0.15 + rx * sgn * 0.16), az0 = (float) (fz * 0.15 + rz * sgn * 0.16);
                float ax1 = (float) (fx * 0.05 + rx * sgn * 0.72), az1 = (float) (fz * 0.05 + rz * sgn * 0.72);
                float ax2 = (float) (fx * -0.05 + rx * sgn * 1.08), az2 = (float) (fz * -0.05 + rz * sgn * 1.08);
                emitDoubleSidedQuad(vc, pose, ax0, 1.98f, az0, ax1, 2.38f, az1, ax1, 2.52f, az1, ax0, 2.10f, az0, 165, 255, 238, 235);
                emitDoubleSidedQuad(vc, pose, ax1, 2.38f, az1, ax2, 2.95f, az2, ax2, 3.06f, az2, ax1, 2.50f, az1, 210, 255, 248, 245);
                // Inner antler tine
                float tx1 = (float) (fx * 0.18 + rx * sgn * 0.56), tz1 = (float) (fz * 0.18 + rz * sgn * 0.56);
                emitDoubleSidedQuad(vc, pose, ax1, 2.40f, az1, tx1, 2.88f, tz1, tx1, 2.98f, tz1, ax1, 2.50f, az1, 235, 255, 252, 230);
            }
            // 4 bounding translucent spectral stag legs
            float stride = (float) Math.sin(timeSec * 12.0f) * 0.28f;
            float[][] legs = {{-0.55f, -0.26f, stride}, {-0.55f, 0.26f, -stride}, {0.55f, -0.26f, -stride}, {0.55f, 0.26f, stride}};
            for (float[] leg : legs) {
                float lx0 = (float) (fx * leg[0] + rx * leg[1]), lz0 = (float) (fz * leg[0] + rz * leg[1]);
                float lx1 = (float) (fx * (leg[0] + leg[2]) + rx * leg[1]), lz1 = (float) (fz * (leg[0] + leg[2]) + rz * leg[1]);
                emitDoubleSidedQuad(vc, pose,
                        lx0 - 0.06f, 0.72f, lz0, lx0 + 0.06f, 0.72f, lz0,
                        lx1 + 0.05f, 0.04f, lz1, lx1 - 0.05f, 0.04f, lz1,
                        175, 255, 242, 185);
            }
        });
        poseStack.popPose();

        // 2 leaping ghostly emerald-cyan deer spirit wisps flanking Lauma!
        for (float side : new float[]{-1.85f, 1.85f}) {
            float leap = (float) Math.abs(Math.sin(timeSec * 3.8f + (side > 0 ? 1.5f : 0f))) * 0.65f;
            double sx = cx + rx * side - fx * 0.65;
            double sy = cy + 0.95 + leap;
            double sz = cz + rz * side - fz * 0.65;
            renderBillboardGlow(poseStack, collector, camera, camPos, sx, sy, sz, 0.68f, 130, 255, 220, 175);
        }
    }

    /** Towering glowing emerald-cyan Moon-Antler / Sacred Tree emblem behind Lauma during Burst! */
    private static void renderLaumaMoonAntlerArch(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float yawRad,
                                                  float radius, float t, int alpha) {
        float grow = Math.min(1.0f, t * 3.2f);
        float scale = 0.55f + grow * 0.55f;
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        double rx = Math.cos(yawRad), rz = -Math.sin(yawRad);
        double bx = cx - fx * 1.4, bz = cz - fz * 1.4;

        // Luminous silver-mint full moon halo at the crown of the Moon-Antler tree!
        renderBillboardGlow(poseStack, collector, camera, camPos, bx, cy + 5.2 * scale, bz, 1.85f * scale, 215, 255, 240, alpha);

        poseStack.pushPose();
        poseStack.translate(bx - camPos.x, cy - camPos.y, bz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            // Central luminous emerald trunk
            float tw = 0.36f * scale;
            emitDoubleSidedQuad(vc, pose,
                    (float) (-rx * tw), 0f, (float) (-rz * tw),
                    (float) (rx * tw), 0f, (float) (rz * tw),
                    (float) (rx * tw * 0.65f), 4.6f * scale, (float) (rz * tw * 0.65f),
                    (float) (-rx * tw * 0.65f), 4.6f * scale, (float) (-rz * tw * 0.65f),
                    90, 255, 195, alpha);
            // Sweeping left & right glowing Sacred Antler boughs!
            for (float sgn : new float[]{-1f, 1f}) {
                float x1 = (float) (rx * sgn * 1.8f * scale), z1 = (float) (rz * sgn * 1.8f * scale);
                float x2 = (float) (rx * sgn * 3.8f * scale), z2 = (float) (rz * sgn * 3.8f * scale);
                float x3 = (float) (rx * sgn * 4.8f * scale), z3 = (float) (rz * sgn * 4.8f * scale);
                emitDoubleSidedQuad(vc, pose, 0f, 3.2f * scale, 0f, x1, 4.4f * scale, z1, x1, 4.95f * scale, z1, 0f, 3.8f * scale, 0f, 110, 255, 200, alpha);
                emitDoubleSidedQuad(vc, pose, x1, 4.4f * scale, z1, x2, 6.2f * scale, z2, x2, 6.65f * scale, z2, x1, 4.9f * scale, z1, 155, 255, 225, alpha);
                emitDoubleSidedQuad(vc, pose, x2, 6.2f * scale, z2, x3, 7.6f * scale, z3, x3, 7.95f * scale, z3, x2, 6.6f * scale, z2, 215, 255, 245, alpha);
                // Vertical upper crescent tine
                float ux = (float) (rx * sgn * 2.5f * scale), uz = (float) (rz * sgn * 2.5f * scale);
                emitDoubleSidedQuad(vc, pose, x1, 4.7f * scale, z1, ux, 7.1f * scale, uz, ux, 7.45f * scale, uz, x1, 5.1f * scale, z1, 185, 255, 235, alpha);
            }
        });
        poseStack.popPose();
    }

    /** Dramatic 8-point neon lime-yellow radial star-flare explosion for Bloom / Bountiful detonations! */
    private static void renderBloomStarBurst(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double cx, double cy, double cz, float radius,
                                             int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            int rays = 8;
            for (int i = 0; i < rays; i++) {
                double ang = (Math.PI * 2.0 * i) / rays;
                float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                float tx = -s * 0.28f, tz = c * 0.28f;
                float tipH = (i % 2 == 0) ? 1.85f : 1.15f;
                // Diagonal ascending neon-lime star flare blade
                emitDoubleSidedQuad(vc, pose,
                        -tx, 0f, -tz, tx, 0f, tz,
                        c * radius + tx * 0.25f, tipH, s * radius + tz * 0.25f,
                        c * radius - tx * 0.25f, tipH, s * radius - tz * 0.25f,
                        Math.min(255, r + 45), Math.min(255, g + 35), b, alpha);
            }
        });
        poseStack.popPose();
    }

    /** Glowing square frame stamped horizontally (Nahida NA keycap runes & CA drag-select rectangle!). */
    private static void renderSquareGroundFrame(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                double cx, double cy, double cz, float halfSize, float border,
                                                float yawRad, int r, int g, int b, int alpha) {
        float c = (float) Math.cos(yawRad), s = (float) Math.sin(yawRad);
        float in = Math.max(0.08f, halfSize - border);
        float[][] outer = {{-halfSize, -halfSize}, {halfSize, -halfSize}, {halfSize, halfSize}, {-halfSize, halfSize}};
        float[][] inner = {{-in, -in}, {in, -in}, {in, in}, {-in, in}};
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                float ox0 = outer[i][0] * c - outer[i][1] * s, oz0 = outer[i][0] * s + outer[i][1] * c;
                float ox1 = outer[j][0] * c - outer[j][1] * s, oz1 = outer[j][0] * s + outer[j][1] * c;
                float ix0 = inner[i][0] * c - inner[i][1] * s, iz0 = inner[i][0] * s + inner[i][1] * c;
                float ix1 = inner[j][0] * c - inner[j][1] * s, iz1 = inner[j][0] * s + inner[j][1] * c;
                emitDoubleSidedQuad(vc, pose,
                        ix0, 0f, iz0, ox0, 0f, oz0, ox1, 0f, oz1, ix1, 0f, iz1,
                        r, g, b, alpha);
            }
        });
        poseStack.popPose();
    }

    /** 3 Glowing Geo Moondrift Statues (Lunar-Crystallize Moondrift Harmony triangle per gcsim!) */
    private static void renderThreeMoondriftStatues(PoseStack poseStack, SubmitNodeCollector collector,
                                                    CameraRenderState camera, Vec3 camPos,
                                                    double cx, double cy, double cz, int progressCount,
                                                    float timeSec, float fade) {
        int aBody = Math.max(0, Math.min(255, (int) (fade * 215)));
        int aGlow = Math.max(0, Math.min(255, (int) (fade * 240)));
        if (aBody <= 5) return;
        double[][] offs = com.genshincraft.element.ElementalCombatEngine.MOONDRIFT_OFFSETS;
        // Ground lunar triangle ring tying the 3 statues together
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.06, cz, 2.05f, 0.20f, 3, timeSec * 0.35f, 255, 224, 120, (int) (aBody * 0.72f));
        for (int i = 0; i < 3; i++) {
            double sx = cx + offs[i][0];
            double sz = cz + offs[i][1];
            float bob = (float) Math.sin(timeSec * 3.2f + i * 2.1f) * 0.12f;
            boolean charged = i < progressCount;
            int r = charged ? 255 : 245;
            int g = charged ? 242 : 210;
            int b = charged ? 165 : 105;

            renderHorizontalRing(poseStack, collector, camPos, sx, cy + 0.08, sz, 0.65f, 0.16f, 8, timeSec * 2.0f + i, r, g, b, aBody);
            poseStack.pushPose();
            poseStack.translate(sx - camPos.x, cy - camPos.y + 0.25 + bob, sz - camPos.z);
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
                // Tapered hexagonal/quad crystalline Geo Moondrift obelisk spire (1.65m tall)
                float baseW = 0.24f, midW = 0.34f, topW = 0.04f;
                float midY = 0.72f, topY = 1.65f;
                for (int s = 0; s < 4; s++) {
                    double a0 = timeSec * 0.9 + (Math.PI * 0.5 * s);
                    double a1 = timeSec * 0.9 + (Math.PI * 0.5 * (s + 1));
                    float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                    float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    emitDoubleSidedQuad(vc, pose,
                            c0 * baseW, 0f, s0 * baseW, c1 * baseW, 0f, s1 * baseW,
                            c1 * midW, midY, s1 * midW, c0 * midW, midY, s0 * midW,
                            r, g, b, aBody);
                    emitDoubleSidedQuad(vc, pose,
                            c0 * midW, midY, s0 * midW, c1 * midW, midY, s1 * midW,
                            c1 * topW, topY, s1 * topW, c0 * topW, topY, s0 * topW,
                            255, 248, 195, aGlow);
                }
            });
            poseStack.popPose();
            // Crown lunar gem glow above each Moondrift Statue
            renderBillboardGlow(poseStack, collector, camera, camPos, sx, cy + 2.02 + bob, sz, charged ? 0.52f : 0.38f, 255, 244, 175, aGlow);
        }
    }

    /** Hovering Lunar-Charged Silver-Violet Thundercloud! */
    private static void renderLunarThundercloud(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                double cx, double cy, double cz, float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 215)));
        if (a <= 5) return;
        renderHorizontalRing(poseStack, collector, camPos, cx, cy, cz, 2.25f, 0.65f, 18, timeSec * 1.8f, 155, 110, 235, a);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.35, cz, 1.55f, 0.55f, 14, -timeSec * 2.4f, 210, 185, 255, a);
        renderBillboardGlow(poseStack, collector, camera, camPos, cx, cy + 0.15, cz, 1.75f, 190, 150, 255, (int) (a * 0.85f));
    }

    /** Columbina Gravity Ripple: orbiting moonlit water ribbon colored by dominant Lunar reaction! */
    private static void renderColumbinaGravityRipple(PoseStack poseStack, SubmitNodeCollector collector,
                                                     CameraRenderState camera, Vec3 camPos,
                                                     double cx, double cy, double cz, float gravRatio, int domKind,
                                                     float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 195)));
        if (a <= 5) return;
        int r = domKind == 1 ? 190 : (domKind == 2 ? 255 : 120);
        int g = domKind == 1 ? 145 : (domKind == 2 ? 225 : 245);
        int b = domKind == 1 ? 255 : (domKind == 2 ? 140 : 255);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy, cz, 2.55f, 0.30f, 24, timeSec * 1.4f, 115, 225, 255, a);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.05, cz, 1.65f + gravRatio * 0.7f, 0.22f, 20, -timeSec * 2.2f, r, g, b, a);
        for (int k = 0; k < 3; k++) {
            double ang = timeSec * 2.5 + k * (Math.PI * 2.0 / 3.0);
            renderBillboardGlow(poseStack, collector, camera, camPos,
                    cx + Math.cos(ang) * 2.2, cy + 0.9 + Math.sin(timeSec * 3.0 + k) * 0.28, cz + Math.sin(ang) * 2.2,
                    0.34f + gravRatio * 0.16f, r, g, b, a);
        }
    }

    /** Columbina Lunar Domain: towering silver-aqua crescent moon sanctuary dome! */
    private static void renderColumbinaLunarDomain(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                   double cx, double cy, double cz, float radius, float height,
                                                   float timeSec, float fade) {
        int aWall = Math.max(0, Math.min(255, (int) (fade * 115)));
        int aTrim = Math.max(0, Math.min(255, (int) (fade * 190)));
        if (aWall <= 4) return;
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.08, cz, radius, 0.45f, 32, timeSec * 0.3f, 130, 225, 255, aTrim);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.12, cz, radius * 0.62f, 0.28f, 24, -timeSec * 0.45f, 215, 240, 255, aTrim);
        renderVerticalCylinderWall(poseStack, collector, camPos, cx, cy, cz, radius, height * 0.45f, 24, 110, 200, 255, (int) (aWall * 0.55f));
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + height * 0.85, cz, radius * 0.42f, 0.35f, 20, timeSec * 0.8f, 220, 245, 255, aTrim);
    }

    /** Ineffa Birgitta Floating Electro Drone! */
    private static void renderIneffaBirgittaDrone(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 225)));
        if (a <= 5) return;
        double by = cy + Math.sin(timeSec * 4.2) * 0.18;
        renderHorizontalRing(poseStack, collector, camPos, cx, by, cz, 0.85f, 0.18f, 12, timeSec * 3.4f, 195, 135, 255, a);
        renderHorizontalRing(poseStack, collector, camPos, cx, by + 0.25, cz, 0.55f, 0.14f, 10, -timeSec * 4.2f, 120, 235, 255, a);
        renderBillboardGlow(poseStack, collector, camera, camPos, cx, by + 0.1, cz, 0.55f, 215, 170, 255, a);
    }

    /** Zibai Spirit Steed's Stride: radiant golden-celadon spectral White Horse charge! */
    private static void renderZibaiSpectralHorse(PoseStack poseStack, SubmitNodeCollector collector,
                                                 CameraRenderState camera, Vec3 camPos,
                                                 double cx, double cy, double cz, float yawRad,
                                                 float radius, float t, int alpha) {
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        double rx = Math.cos(yawRad), rz = -Math.sin(yawRad);
        double advance = t * radius * 0.85;
        double hx = cx + fx * advance;
        double hz = cz + fz * advance;

        renderHorizontalRing(poseStack, collector, camPos, hx, cy + 0.08, hz, 2.2f * (0.6f + t * 0.5f), 0.34f, 18, t * 4.0f, 255, 230, 130, alpha);
        renderBillboardGlow(poseStack, collector, camera, camPos, hx + fx * 0.8, cy + 1.55, hz + fz * 0.8, 1.05f, 255, 248, 200, alpha);

        poseStack.pushPose();
        poseStack.translate(hx - camPos.x, cy - camPos.y, hz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
            // Glowing celadon-gold spectral charging steed body, arched neck & flowing mane!
            float hw = 0.42f;
            for (float side : new float[]{-hw, hw}) {
                emitDoubleSidedQuad(vc, pose,
                        (float) (-fx * 1.15 + rx * side), 0.72f, (float) (-fz * 1.15 + rz * side),
                        (float) (fx * 1.05 + rx * side), 0.82f, (float) (fz * 1.05 + rz * side),
                        (float) (fx * 1.05 + rx * side), 1.62f, (float) (fz * 1.05 + rz * side),
                        (float) (-fx * 1.15 + rx * side), 1.48f, (float) (-fz * 1.15 + rz * side),
                        255, 242, 185, alpha);
            }
            // Charging horse neck & radiant head crest
            emitDoubleSidedQuad(vc, pose,
                    (float) (fx * 0.65 - rx * 0.25), 1.40f, (float) (fz * 0.65 - rz * 0.25),
                    (float) (fx * 0.65 + rx * 0.25), 1.40f, (float) (fz * 0.65 + rz * 0.25),
                    (float) (fx * 1.38 + rx * 0.20), 2.38f, (float) (fz * 1.38 + rz * 0.20),
                    (float) (fx * 1.38 - rx * 0.20), 2.38f, (float) (fz * 1.38 - rz * 0.20),
                    195, 255, 232, alpha);
            // Sweeping celadon wind-mane ribbon trailing backward
            emitDoubleSidedQuad(vc, pose,
                    (float) (fx * 1.15), 2.15f, (float) (fz * 1.15),
                    (float) (-fx * 1.65), 1.65f, (float) (-fz * 1.65),
                    (float) (-fx * 1.65), 2.05f, (float) (-fz * 1.65),
                    (float) (fx * 1.15), 2.48f, (float) (fz * 1.15),
                    145, 255, 220, (int) (alpha * 0.88f));
        });
        poseStack.popPose();
    }
}
