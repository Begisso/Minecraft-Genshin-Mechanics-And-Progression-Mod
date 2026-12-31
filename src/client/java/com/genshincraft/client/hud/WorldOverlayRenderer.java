package com.genshincraft.client.hud;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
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
    // Blender 5.2 3D Shader + Selective Bloom straight-alpha Genshin VFX textures (41 sprites total!)
    private static final Identifier BARBARA_STAR_SIGIL_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_star_sigil.png");
    private static final Identifier BARBARA_WATER_SPLASH_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_water_splash.png");
    private static final Identifier BARBARA_PASTEL_STAR_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_pastel_star.png");
    private static final Identifier BARBARA_BUBBLE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_bubble.png");
    private static final Identifier BARBARA_MELODY_STAFF_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_melody_staff.png");
    private static final Identifier BARBARA_WATER_CRESCENT_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_water_crescent.png");
    private static final Identifier BARBARA_MUSIC_NOTE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_music_note.png");
    private static final Identifier BARBARA_BURST_MANDALA_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_burst_mandala.png");
    private static final Identifier BARBARA_PUDDLE_RIPPLE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/barbara_puddle_ripple.png");
    private static final Identifier NILOU_WATER_POOL_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nilou_water_pool.png");
    private static final Identifier NILOU_SLASH_WAVE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nilou_slash_wave.png");
    private static final Identifier NILOU_LOTUS_BURST_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nilou_lotus_burst.png");
    private static final Identifier NAHIDA_KEYCAP_RUNE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nahida_keycap_rune.png");
    private static final Identifier NAHIDA_TRIKARMA_LOTUS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nahida_trikarma_lotus.png");
    private static final Identifier NAHIDA_SHRINE_ARCH_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nahida_shrine_arch.png");
    private static final Identifier NAHIDA_SHRINE_FLOOR_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nahida_shrine_floor.png");
    private static final Identifier LAUMA_MOON_ANTLER_ARCH_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/lauma_moon_antler_arch.png");
    private static final Identifier LAUMA_SANCTUARY_RING_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/lauma_sanctuary_ring.png");
    private static final Identifier LAUMA_SPECTRAL_STAG_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/lauma_spectral_stag.png");
    private static final Identifier LAUMA_LUNAR_CRESCENT_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/lauma_lunar_crescent.png");
    private static final Identifier DENDRO_BLOOM_BURST_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/dendro_bloom_burst.png");
    // 20 Roster-Wide Blender 5.2 VFX Sprites (All 8 Elemental Slashes, 7 Ground Mandalas, 7 Universal Impact/Sigil Sprites!)
    private static final Identifier SLASH_PYRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_pyro.png");
    private static final Identifier SLASH_ELECTRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_electro.png");
    private static final Identifier SLASH_CRYO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_cryo.png");
    private static final Identifier SLASH_ANEMO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_anemo.png");
    private static final Identifier SLASH_GEO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_geo.png");
    private static final Identifier SLASH_PHOTO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_photo.png");
    private static final Identifier SLASH_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_abyss.png");
    private static final Identifier SLASH_PHYSICAL_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/slash_physical.png");
    private static final Identifier FIELD_PYRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_pyro.png");
    private static final Identifier FIELD_HYDRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_hydro.png");
    private static final Identifier FIELD_CRYO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_cryo.png");
    private static final Identifier FIELD_ELECTRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_electro.png");
    private static final Identifier FIELD_ANEMO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_anemo.png");
    private static final Identifier FIELD_GEO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_geo.png");
    private static final Identifier FIELD_DENDRO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_dendro.png");
    private static final Identifier FIELD_PHOTO_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_photo.png");
    private static final Identifier FIELD_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_abyss.png");
    private static final Identifier VFX_CATALYST_ORB_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_catalyst_orb.png");
    private static final Identifier VFX_SPEAR_THRUST_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_spear_thrust.png");
    private static final Identifier VFX_CLAYMORE_CRACK_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_claymore_crack.png");
    private static final Identifier VFX_VORTEX_SPIRAL_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_vortex_spiral.png");
    private static final Identifier VFX_SHIELD_HEX_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_shield_hex.png");
    private static final Identifier VFX_LIGHTNING_STRIKE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_lightning_strike.png");
    private static final Identifier VFX_CRIMSON_MOON_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/vfx_crimson_moon.png");
    private static final Identifier ARLECCHINO_RED_WING_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/arlecchino_red_wing.png");
    private static final Identifier NAHIDA_DOME_CANOPY_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/nahida_dome_canopy.png");
    private static final Identifier HYPERBLOOM_HOMING_TRACE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/hyperbloom_homing_trace.png");
    private static final Identifier BENNETT_BURST_FIELD_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/bennett_burst_field.png");
    private static final Identifier CRYO_HOMING_TRACE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/cryo_homing_trace.png");
    private static final Identifier CRYO_SMALL_BURST_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/cryo_small_burst.png");
    private static final Identifier TORNADO_WIND_BLADE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/tornado_wind_blade.png");
    private static final Identifier FLINS_HALF_MOON_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/flins_half_moon.png");
    private static final Identifier OCEAN_CLAM_BUBBLE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/ocean_clam_bubble.png");
    private static final Identifier OCEAN_CLAM_POP_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/ocean_clam_pop.png");
    // Authentic Barbara Dark.mp4 vibrant 5-pt pastel confetti star palette (hot pink, sunny yellow, mint lime, sky cyan, soft lavender)
    private static final int[][] BARBARA_PASTELS = {
            {255, 130, 210},
            {255, 232, 110},
            {120, 255, 190},
            {105, 235, 255},
            {195, 165, 255}
    };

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
        float pt = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);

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
            Vec3 mobPos = mob.getPosition(pt);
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
                        mobPos.x, mobPos.y + mob.getBbHeight() * 0.56, mobPos.z,
                        Math.max(0.55f, mob.getBbWidth() * 0.65f), (now % 4000L) / 4000.0f);
            }
            // Photo & Abyss status visual halos around affected enemies (UV glow, Photosynthesis sun-ring, Disrupt icy-violet ring, Wither decay ring!)
            float eTime = (now % 60_000L) / 1000.0f;
            float ringR = Math.max(0.75f, mob.getBbWidth() * 0.85f);
            if (snap.infrared()) {
                renderHorizontalRing(poseStack, collector, camPos, mobPos.x, mobPos.y + 0.18, mobPos.z,
                        ringR * 1.18f, 0.24f, 20, eTime * 3.0f, 255, 88, 42, 220);
            }
            if (snap.ultraviolet()) {
                renderHorizontalRing(poseStack, collector, camPos, mobPos.x, mobPos.y + 0.14, mobPos.z,
                        ringR, 0.22f, 20, eTime * 2.4f, 198, 92, 255, 205);
            }
            if (snap.photosynthesis()) {
                renderHorizontalRing(poseStack, collector, camPos, mobPos.x, mobPos.y + 0.12, mobPos.z,
                        ringR * 1.15f, 0.20f, 20, -eTime * 1.6f, 204, 255, 102, 190);
            }
            if (snap.disrupted()) {
                renderHorizontalRing(poseStack, collector, camPos, mobPos.x, mobPos.y + 0.16, mobPos.z,
                        ringR * 1.2f, 0.26f, 20, eTime * 3.8f, 140, 218, 255, 215);
            }
            if (snap.withering()) {
                renderHorizontalRing(poseStack, collector, camPos, mobPos.x, mobPos.y + 0.10, mobPos.z,
                        ringR * 1.1f, 0.22f, 20, -eTime * 1.2f, 128, 72, 178, 195);
            }
            // Visible 3D Fresnel Elemental Shield / Nightsoul Void Ward dome on ANY shielded mob or Local Legend!
            if (snap.hasShield()) {
                var legSnap = ClientGenshinState.findLegendForEntity(mob.getId());
                boolean isVoidWard = legSnap != null && "tupus_lushness".equals(legSnap.legendId()) && legSnap.shieldHitsLeft() > 0;
                float shRatio = Math.max(0.02f, Math.min(1.0f, snap.shieldHp() / Math.max(1f, snap.shieldMaxHp())));
                com.genshincraft.client.render.GenshinShieldRenderer.renderMobElementalShield(
                        poseStack, collector, camera, camPos,
                        mobPos.x, mobPos.y, mobPos.z,
                        mob.getBbWidth(), mob.getBbHeight(),
                        snap.shieldElement(), shRatio, isVoidWard, eTime);
            }
            if (icons.isEmpty()) continue;

            float iconHalf = 0.20f;
            float spacing = 0.44f;
            double baseY = mobPos.y + mob.getBbHeight() + 0.56;
            float startOffset = -((icons.size() - 1) * spacing) * 0.5f;
            for (int i = 0; i < icons.size(); i++) {
                Element el = icons.get(i);
                float offsetX = startOffset + i * spacing;
                renderBillboardElementIcon(poseStack, collector, camera, camPos,
                        mobPos.x, baseY, mobPos.z, offsetX, iconHalf,
                        CharacterSkinManager.getElementIcon(el));
            }
        }

        // === 1B. LOCAL LEGEND 3D WORLD MECHANICS (WILD HUNT GRIEF AURA, STUN HALO, OVERHEAD MULTI-BAR!) ===
        if (!ClientGenshinState.NEARBY_LEGENDS.isEmpty()) {
            float legTime = (now % 60_000L) / 1000.0f;
            for (var leg : ClientGenshinState.NEARBY_LEGENDS) {
                Entity ent = client.level.getEntity(leg.leaderEntityId());
                if (!(ent instanceof LivingEntity boss) || !boss.isAlive()) continue;
                if (boss.distanceToSqr(client.player) > 72.0 * 72.0) continue;
                Vec3 bp = boss.getPosition(pt);
                if (leg.griefStrickenTicks() > 0) {
                    com.genshincraft.client.render.GenshinShieldRenderer.renderWildHuntGriefAura(
                            poseStack, collector, camera, camPos, bp.x, bp.y, bp.z,
                            boss.getBbWidth(), boss.getBbHeight(), legTime);
                }
                if (leg.stunnedTicks() > 0) {
                    renderHorizontalRing(poseStack, collector, camPos, bp.x, bp.y + boss.getBbHeight() + 0.45, bp.z,
                            Math.max(0.65f, boss.getBbWidth() * 0.72f), 0.14f, 18, legTime * 5.0f, 255, 232, 92, 235);
                }
                // Crisp in-world 3D overhead HP + Wild Hunt Gray HP + Shield/Ward bar over the Local Legend!
                renderOverheadLegendBars(poseStack, collector, camera, camPos,
                        bp.x, bp.y + boss.getBbHeight() + 0.95, bp.z, leg);
            }
        }

        // === 2. LIVE NAHIDA / CHARLOTTE CAMERA LOCK-ON 3D DIAMONDS WHILE AIMING ===
        if (ClientGenshinState.viewfinderActive && !ClientGenshinState.viewfinderLockedIds.isEmpty()) {
            int lockRgb = "nahida".equals(ClientGenshinState.viewfinderCharId) ? 0x80F868 : 0x70E8FF;
            for (int eid : ClientGenshinState.viewfinderLockedIds) {
                Entity entity = client.level.getEntity(eid);
                if (entity instanceof LivingEntity mob && mob.isAlive()) {
                    Vec3 mp = mob.getPosition(pt);
                    renderCameraDiamond(poseStack, collector, camera, camPos,
                            mp.x, mp.y + mob.getBbHeight() * 0.58, mp.z,
                            Math.max(0.95f, mob.getBbWidth() * 1.15f), lockRgb, 230);
                }
            }
        }

        // === 3. 3D COMBAT ATTACK / SKILL / BURST VFX ===
        for (ClientGenshinState.ActiveSkillVfx vfx : ClientGenshinState.ACTIVE_VFX) {
            float progress = Math.min(1.0f, (now - vfx.createdMs) / (float) vfx.durationMs);
            renderSkillVfx(poseStack, collector, camera, camPos, vfx, progress);
        }

        // === 3A. ABYSSAL MOON PURPLE MOB SPAWN PORTALS (OPEN -> MOB RISES UP -> DELAY -> CLOSE) ===
        for (ClientGenshinState.ActiveSkillVfx portal : ClientGenshinState.ABYSSAL_PORTALS) {
            if (camPos.distanceToSqr(portal.x, portal.y, portal.z) > 96.0 * 96.0) continue;
            float progress = Math.min(1.0f, (now - portal.createdMs) / (float) portal.durationMs);
            renderAbyssalSpawnPortal(poseStack, collector, camera, camPos, portal, progress);
        }

        // === 3B. PERSISTENT SIGNATURE GENSHIN AURAS, DOMES & MORPHS ===
        var pData = ClientGenshinState.playerData;
        if (pData != null) {
            float timeSec = (now % 60_000L) / 1000.0f;
            // Smooth frame-interpolated player coordinates & yaw -> ZERO movement flicker on all player-following objects!
            Vec3 interpPlayerPos = client.player.getPosition(pt);
            double px = interpPlayerPos.x;
            double py = interpPlayerPos.y;
            double pz = interpPlayerPos.z;
            float playerYawRad = (float) Math.toRadians(-client.player.getViewYRot(pt));

            // 1. Nahida Shrine of Maya — DOUBLED radius (20.4 blocks!) detailed covered Sumeru cathedral dome!
            if (pData.nahidaShrineTicks > 0) {
                float fade = Math.min(1.0f, pData.nahidaShrineTicks / 25.0f);
                renderNahidaShrineDome(poseStack, collector, camera, camPos,
                        pData.nahidaShrineX, pData.nahidaShrineY, pData.nahidaShrineZ,
                        20.4f, 15.0f, timeSec, fade);
            }
            // 2. Nilou Tranquility Aura — persistent wide rippling aqua lotus water pool!
            if (pData.nilouWaterRingTicks > 0) {
                float fade = Math.min(1.0f, pData.nilouWaterRingTicks / 20.0f);
                renderNilouWaterPool(poseStack, collector, camPos, px, py + 0.06, pz, 4.6f, timeSec, fade);
            }
            // 3. Barbara Melody Loop — blooms smoothly into 4-wave royal-blue 5-line 𝄞 2/4 staff + raindrops & floor ripples after E intro!
            if (pData.barbaraLoopTicks > 0) {
                float endFade = Math.min(1.0f, pData.barbaraLoopTicks / 20.0f);
                long introElapsedMs = now - ClientGenshinState.barbaraSkillCastStartMs;
                float introFade = (ClientGenshinState.barbaraSkillCastStartMs > 0L && introElapsedMs < 1650L)
                        ? Math.max(0.0f, Math.min(1.0f, (introElapsedMs - 1180.0f) / 380.0f))
                        : 1.0f;
                float fade = endFade * introFade;
                if (fade > 0.02f) {
                    renderBarbaraMelodyRibbon(poseStack, collector, camera, camPos, px, py + 0.95, pz, 1.48f, timeSec, fade);
                }
            }
            // 4. Lauma Frostgrove Sanctuary — persistent glowing emerald-mint lunar ground ring!
            if (pData.laumaSanctuaryTicks > 0) {
                float fade = Math.min(1.0f, pData.laumaSanctuaryTicks / 20.0f);
                renderLaumaSanctuaryRing(poseStack, collector, camPos, px, py + 0.08, pz, 4.8f, timeSec, fade);
            }
            // 5. Lauma Spirit Envoy Morph & Arlecchino Crimson Red Left Wing during Hold-Attack Special Sprint!
            var activeCi = pData.getActiveCharacter();
            if (activeCi != null && "lauma".equals(activeCi.characterId)
                    && (ClientGenshinState.activeHoldAttackChannel || ClientGenshinState.activeAlternateSprint)) {
                renderLaumaStagMorph(poseStack, collector, camera, camPos,
                        px, py, pz, playerYawRad, timeSec);
            }
            if (activeCi != null && "arlecchino".equals(activeCi.characterId)
                    && (ClientGenshinState.activeHoldAttackChannel || (ClientGenshinState.activeAlternateSprint && ClientGenshinState.sprintHoldTicks > 0))) {
                renderArlecchinoRedWing(poseStack, collector, camera, camPos,
                        px, py, pz, playerYawRad, timeSec);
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
            // 8. Columbina Lunar Domain (silver-aqua dome) & Single Non-Spinning Seraph Halo behind her!
            if (pData.columbinaDomainTicks > 0) {
                float fade = Math.min(1.0f, pData.columbinaDomainTicks / 25.0f);
                renderColumbinaLunarDomain(poseStack, collector, camPos,
                        pData.columbinaDomainX, pData.columbinaDomainY, pData.columbinaDomainZ,
                        10.5f, 8.6f, timeSec, fade);
            }
            // 9. Ineffa Birgitta: ONLY the single 3D SkillObj deployable (`ineffa_birgitta`) renders below (zero duplicate robot!)
            // 10. Zibai Lunar Phase Shift ambient golden-celadon adeptal ring!
            if (pData.zibaiPhaseTicks > 0 && activeCi != null && "zibai".equals(activeCi.characterId)) {
                float fade = Math.min(1.0f, pData.zibaiPhaseTicks / 20.0f);
                boolean horseReady = pData.zibaiRadiance >= 70f;
                int zAlpha = (int) (fade * (horseReady ? 225 : 155));
                renderHorizontalRing(poseStack, collector, camPos, px, py + 0.08, pz, 1.85f, 0.28f, 20, timeSec * 2.2f, 255, 228, 130, zAlpha);
                if (horseReady) {
                    renderHorizontalRing(poseStack, collector, camPos, px, py + 0.16, pz, 2.35f, 0.22f, 24, -timeSec * 3.0f, 165, 255, 225, zAlpha);
                }
            }
            // 11. Bennett Fantastic Voyage — DOUBLED radius (12.0 blocks!) fiery crimson ground circle with Thumbs-Up emblem integrated in texture!
            if (pData.bennettFieldTicks > 0 && "bennett".equals(pData.bennettFieldOwnerCharId)) {
                float fade = Math.min(1.0f, pData.bennettFieldTicks / 20.0f);
                float benR = (float) com.genshincraft.data.PlayerGenshinData.BENNETT_FIELD_RADIUS;
                int bAlpha = (int) (fade * 238.0f);
                renderTexturedGroundDisc(poseStack, collector, camPos, BENNETT_BURST_FIELD_TEX,
                        pData.bennettFieldX, pData.bennettFieldY + 0.08, pData.bennettFieldZ,
                        benR, 0.0f, 255, 250, 240, bAlpha);
                renderHorizontalRing(poseStack, collector, camPos,
                        pData.bennettFieldX, pData.bennettFieldY + 0.14, pData.bennettFieldZ,
                        benR * 0.98f, 0.36f, 40, timeSec * 0.85f, 255, 95, 45, (int) (fade * 175.0f));
            }
            // 12. Static Rear Player-Attached 3D SkillObjs (Raiden Chakra, Mavuika Sunring, Kujou Sara Wings, Columbina Seraph Halo — ZERO spin, ZERO movement flicker!)
            if (pData.raidenEyeTicks > 0) {
                var raidenObj = com.genshincraft.model3d.SkillObjRegistry.byId("raiden_chakra");
                if (raidenObj != null) {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAttachedToPlayer(
                            poseStack, collector, camPos, raidenObj, px, py, pz, playerYawRad, pData.raidenEyeTicks, timeSec);
                }
            }
            if (pData.mavuikaSunringTicks > 0) {
                var sunObj = com.genshincraft.model3d.SkillObjRegistry.byId("mavuika_sunring");
                if (sunObj != null) {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAttachedToPlayer(
                            poseStack, collector, camPos, sunObj, px, py, pz, playerYawRad, pData.mavuikaSunringTicks, timeSec);
                }
            }
            if (pData.saraWingsTicks > 0) {
                var saraObj = com.genshincraft.model3d.SkillObjRegistry.byId("sara_wings");
                if (saraObj != null) {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAttachedToPlayer(
                            poseStack, collector, camPos, saraObj, px, py, pz, playerYawRad, pData.saraWingsTicks, timeSec);
                }
            }
            if (pData.columbinaHaloTicks > 0 || pData.columbinaRippleTicks > 0) {
                var haloObj = com.genshincraft.model3d.SkillObjRegistry.byId("columbina_seraph_halo");
                if (haloObj != null) {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAttachedToPlayer(
                            poseStack, collector, camPos, haloObj, px, py, pz, playerYawRad,
                            Math.max(pData.columbinaHaloTicks, pData.columbinaRippleTicks), timeSec);
                }
            }
            if (pData.citlaliItzpapaTicks > 0) {
                // Orbiting 3D luminescent Itzpapa obsidian-frost spirit beside active character!
                double ang = timeSec * 2.2;
                double ix = (px + Math.cos(ang) * 1.35) - camPos.x;
                double iy = (py + 1.45 + Math.sin(timeSec * 3.8) * 0.16) - camPos.y;
                double iz = (pz + Math.sin(ang) * 1.35) - camPos.z;
                CharacterVisualsRenderer.drawFloatingDiamond(poseStack, collector, ix, iy, iz, 0.38f, 0.54f, 152, 224, 255, 245);
                CharacterVisualsRenderer.drawHorizontalRing(poseStack, collector, ix, iy, iz, 0.72f, 0.14f, 16, timeSec * 4.0f, 138, 178, 255, 225);
            }
            // 12B. Anemo Traveler Gust Surge — Towering moving 3D Tornado + Cryo/Pyro/Hydro/Electro Infused Variants!
            if (pData.anemoTornadoTicks > 0) {
                Element tornEl = pData.anemoTornadoElement != null ? pData.anemoTornadoElement : Element.ANEMO;
                int maxT = com.genshincraft.data.PlayerGenshinData.ANEMO_TORNADO_DURATION_TICKS;
                float fade = Math.min(1.0f, pData.anemoTornadoTicks / 16.0f);
                com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAnemoTornado(
                        poseStack, collector, camPos,
                        pData.anemoTornadoX, pData.anemoTornadoY, pData.anemoTornadoZ,
                        tornEl, pData.anemoTornadoTicks, maxT, timeSec);
                int tr = (tornEl.rgbColor() >> 16) & 0xFF;
                int tg = (tornEl.rgbColor() >> 8) & 0xFF;
                int tb = tornEl.rgbColor() & 0xFF;
                // 4 counter-spinning translucent Blender crescent wind-blade rings climbing up the funnel!
                for (int layer = 0; layer < 4; layer++) {
                    float ly = 0.85f + layer * 1.25f + (float) Math.sin(timeSec * 4.0f + layer * 1.3f) * 0.14f;
                    float lr = 1.85f + layer * 0.58f;
                    float spin = timeSec * (4.8f + layer * 1.1f) * (layer % 2 == 0 ? 1.0f : -1.0f);
                    renderTexturedGroundDisc(poseStack, collector, camPos, TORNADO_WIND_BLADE_TEX,
                            pData.anemoTornadoX, pData.anemoTornadoY + ly, pData.anemoTornadoZ,
                            lr, spin, Math.min(255, tr + 55), Math.min(255, tg + 55), Math.min(255, tb + 55),
                            (int) (fade * (205 - layer * 18)));
                }
                // Swirling ground vortex glow disc at the tornado base
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(tornEl),
                        pData.anemoTornadoX, pData.anemoTornadoY + 0.08, pData.anemoTornadoZ,
                        3.35f, timeSec * 3.8f, tr, tg, tb, (int) (fade * 190.0f));
            }
            // 12B-2. World Reaction Zones: Sandstorm Geo Tornadoes, Rimeline Sporefields (Frost / Galvanized Electro-Violet) & Rimequod Thornveils!
            var worldZones = ClientGenshinState.WORLD_ZONES;
            if (worldZones != null && !worldZones.isEmpty()) {
                for (var z : worldZones) {
                    if (z.remainingTicks() <= 0) continue;
                    float fade = Math.min(1.0f, z.remainingTicks() / 16.0f);
                    if (z.kind() == com.genshincraft.world.SandstormAndRimegrassManager.ZONE_SANDSTORM) {
                        // Static Anemo-MC-style golden-amber Geo Sandstorm Tornado!
                        com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAnemoTornado(
                                poseStack, collector, camPos, z.x(), z.y(), z.z(),
                                Element.GEO, z.remainingTicks(), Math.max(1, z.maxTicks()), timeSec);
                        for (int layer = 0; layer < 4; layer++) {
                            float ly = 0.80f + layer * 1.18f + (float) Math.sin(timeSec * 4.4f + layer * 1.2f) * 0.14f;
                            float lr = 1.75f + layer * 0.56f;
                            float spin = timeSec * (5.2f + layer * 1.1f) * (layer % 2 == 0 ? 1.0f : -1.0f);
                            renderTexturedGroundDisc(poseStack, collector, camPos, TORNADO_WIND_BLADE_TEX,
                                    z.x(), z.y() + ly, z.z(), lr, spin, 255, 206, 86, (int) (fade * (210 - layer * 18)));
                        }
                        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_GEO_TEX,
                                z.x(), z.y() + 0.08, z.z(), z.radius() * 0.85f, timeSec * 3.6f, 245, 190, 68, (int) (fade * 205.0f));
                    } else if (z.kind() == com.genshincraft.world.SandstormAndRimegrassManager.ZONE_RIMELINE_SPOREFIELD) {
                        boolean galv = (z.flags() & 1) != 0;
                        int gr = galv ? 186 : 118;
                        int gg = galv ? 116 : 246;
                        int gb = galv ? 255 : 226;
                        // Wide frosted-mint OR Galvanized Electro-Violet Rimeline Sporefield ground mandala + rings!
                        renderTexturedGroundDisc(poseStack, collector, camPos, galv ? FIELD_ELECTRO_TEX : FIELD_CRYO_TEX,
                                z.x(), z.y() + 0.07, z.z(), z.radius(), timeSec * (galv ? 0.65f : 0.35f),
                                gr, gg, gb, (int) (fade * 210.0f));
                        renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.12, z.z(),
                                z.radius(), 0.34f, 32, -timeSec * 0.9f, gr, gg, gb, (int) (fade * 195.0f));
                        if (galv) {
                            renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.18, z.z(),
                                    z.radius() * 0.66f, 0.24f, 24, timeSec * 1.8f, 224, 152, 255, (int) (fade * 185.0f));
                        }
                        // 4 erupting 3D Blender-sculpted curling Rimegrass thorns ringing the Sporefield!
                        for (int i = 0; i < 4; i++) {
                            float ang = i * (float) (Math.PI * 0.5) + 0.45f;
                            double tx = z.x() + Math.cos(ang) * (z.radius() * 0.56);
                            double tz = z.z() + Math.sin(ang) * (z.radius() * 0.56);
                            com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderRimegrassThornCluster(
                                    poseStack, collector, camPos, tx, z.y() + 0.02, tz,
                                    ang + 0.35f, 1.08f, galv, z.remainingTicks(), Math.max(1, z.maxTicks()), timeSec);
                        }
                    } else if (z.kind() == com.genshincraft.world.SandstormAndRimegrassManager.ZONE_RIMEQUOD_THORNVEIL) {
                        double rx = z.x(), ry = z.y(), rz = z.z();
                        Entity ent = client.level.getEntity(z.flags());
                        if (ent instanceof LivingEntity living && living.isAlive()) {
                            rx = living.getX();
                            ry = living.getY();
                            rz = living.getZ();
                        }
                        float thornScale = Math.max(0.85f, Math.min(1.65f, z.radius() * 1.05f));
                        com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderRimegrassThornCluster(
                                poseStack, collector, camPos, rx, ry + 0.02, rz,
                                timeSec * 0.35f, thornScale, false, z.remainingTicks(), Math.max(1, z.maxTicks()), timeSec);
                        renderHorizontalRing(poseStack, collector, camPos, rx, ry + 0.10, rz,
                                Math.max(1.05f, z.radius() * 1.15f), 0.22f, 20, -timeSec * 1.4f, 118, 246, 222, (int) (fade * 185.0f));
                    } else if (z.kind() == com.genshincraft.world.SandstormAndRimegrassManager.ZONE_CORRUPT_SCORCH) {
                        // Abyss + Pyro (Corrupt): static circular purple scorch area (3x Burning duration)!
                        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_ABYSS_TEX,
                                z.x(), z.y() + 0.08, z.z(), z.radius(), timeSec * 0.45f,
                                178, 72, 255, (int) (fade * 225.0f));
                        renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.13, z.z(),
                                z.radius(), 0.36f, 32, -timeSec * 1.1f, 225, 76, 172, (int) (fade * 205.0f));
                    } else if (z.kind() == com.genshincraft.world.SandstormAndRimegrassManager.ZONE_ABSORB_CHAIN) {
                        // Abyss + Electro (Absorb): crackling violet-electric 3D chain tether connecting two enemies!
                        Entity entA = client.level.getEntity(Math.round(z.radius()));
                        Entity entB = client.level.getEntity(z.flags());
                        if (entA != null && entB != null) {
                            Vec3 pa = entA.position().add(0, entA.getBbHeight() * 0.55, 0);
                            Vec3 pb = entB.position().add(0, entB.getBbHeight() * 0.55, 0);
                            Vec3 diff = pb.subtract(pa);
                            double len = diff.length();
                            if (len > 0.1) {
                                float yaw = (float) Math.atan2(diff.x, diff.z);
                                float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_LIGHTNING_STRIKE_TEX,
                                        pa.x, pa.y, pa.z, yaw, pitch, (float) len, 0.28f,
                                        184, 96, 255, (int) (fade * 240.0f));
                                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_LIGHTNING_STRIKE_TEX,
                                        pa.x, pa.y, pa.z, yaw, pitch, (float) len, 0.13f,
                                        238, 188, 255, (int) (fade * 245.0f));
                            }
                        }
                    } else if (z.kind() == GenshinNetworking.ZONE_LOCAL_LEGEND) {
                        // Highlighted 2,500 HP Local Legend: through-walls glowing beacon pillar + pulsing halo + HP/distance label!
                        int rgb = z.flags() & 0xFFFFFF;
                        int lr = (rgb >> 16) & 0xFF;
                        int lg = (rgb >> 8) & 0xFF;
                        int lb = rgb & 0xFF;
                        float mobH = Math.max(1.8f, z.radius());
                        renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.14, z.z(),
                                1.65f, 0.34f, 24, timeSec * 1.8f, lr, lg, lb, 230);
                        // See-through tall golden-elemental sky beacon so players spot Local Legends from afar!
                        poseStack.pushPose();
                        poseStack.translate(z.x() - camPos.x, z.y() - camPos.y, z.z() - camPos.z);
                        collector.submitCustomGeometry(poseStack, RenderTypes.textSeeThrough(BLOOM_GLOW_TEX), (pose, vc) -> {
                            float bw = 0.24f;
                            float bh = 28.0f;
                            vc.addVertex(pose, -bw, 0.2f, 0f).setColor(lr, lg, lb, 165).setUv(0f, 1f).setLight(0xF000F0);
                            vc.addVertex(pose,  bw, 0.2f, 0f).setColor(lr, lg, lb, 165).setUv(1f, 1f).setLight(0xF000F0);
                            vc.addVertex(pose,  bw * 0.45f, bh, 0f).setColor(255, 224, 96, 70).setUv(1f, 0f).setLight(0xF000F0);
                            vc.addVertex(pose, -bw * 0.45f, bh, 0f).setColor(255, 224, 96, 70).setUv(0f, 0f).setLight(0xF000F0);
                            vc.addVertex(pose, 0f, 0.2f, -bw).setColor(lr, lg, lb, 165).setUv(0f, 1f).setLight(0xF000F0);
                            vc.addVertex(pose, 0f, 0.2f,  bw).setColor(lr, lg, lb, 165).setUv(1f, 1f).setLight(0xF000F0);
                            vc.addVertex(pose, 0f, bh,  bw * 0.45f).setColor(255, 224, 96, 70).setUv(1f, 0f).setLight(0xF000F0);
                            vc.addVertex(pose, 0f, bh, -bw * 0.45f).setColor(255, 224, 96, 70).setUv(0f, 0f).setLight(0xF000F0);
                        });
                        poseStack.popPose();
                        double distM = Math.sqrt(client.player.distanceToSqr(z.x(), z.y(), z.z()));
                        String legTag = "★ LOCAL LEGEND · " + z.remainingTicks() + "/" + z.maxTicks() + " HP (" + Math.round(distM) + "m)";
                        poseStack.pushPose();
                        poseStack.translate(z.x() - camPos.x, z.y() + mobH + 1.35 - camPos.y, z.z() - camPos.z);
                        poseStack.rotate(camera.orientation);
                        poseStack.scale(0.028f, -0.028f, 0.028f);
                        float tx = -font.width(legTag) * 0.5f;
                        collector.submitText(poseStack, tx, 0f, Component.literal(legTag).getVisualOrderText(),
                                true, Font.DisplayMode.SEE_THROUGH, 0xF000F0, 0xFF000000 | rgb, 0x99000000, 0);
                        poseStack.popPose();
                    } else if (z.kind() == GenshinNetworking.ZONE_ABYSSAL_GATE) {
                        // 2-Block-Tall See-Through Abyssal Domain Gate showing a camera-parallax expanded cosmic arena inside!
                        renderAbyssalSeeThroughGate(poseStack, collector, camera, font, camPos,
                                z.x(), z.y(), z.z(), z.radius(), z.flags(), timeSec, false);
                    } else if (z.kind() == GenshinNetworking.ZONE_STYGIAN_GATE) {
                        // 2-Block-Tall See-Through Stygian Domain Gate showing a crimson-gold boss rush arena inside!
                        renderAbyssalSeeThroughGate(poseStack, collector, camera, font, camPos,
                                z.x(), z.y(), z.z(), z.radius(), z.flags(), timeSec, true);
                    } else if (z.kind() == GenshinNetworking.ZONE_LEGEND_TETHER) {
                        // Visible glowing 3D elemental tether beam connecting Duo Local Legends or Balachko + Clones!
                        Entity entA = client.level.getEntity(Math.round(z.radius()));
                        Entity entB = client.level.getEntity(z.remainingTicks());
                        if (entA != null && entB != null && entA.isAlive() && entB.isAlive()) {
                            Vec3 pa = entA.getPosition(pt).add(0, entA.getBbHeight() * 0.55, 0);
                            Vec3 pb = entB.getPosition(pt).add(0, entB.getBbHeight() * 0.55, 0);
                            Vec3 diff = pb.subtract(pa);
                            double len = diff.length();
                            if (len > 0.15) {
                                int tr = (z.flags() >> 16) & 0xFF;
                                int tg = (z.flags() >> 8) & 0xFF;
                                int tb = z.flags() & 0xFF;
                                float yaw = (float) Math.atan2(diff.x, diff.z);
                                float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_LIGHTNING_STRIKE_TEX,
                                        pa.x, pa.y, pa.z, yaw, pitch, (float) len, 0.30f, tr, tg, tb, 235);
                                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_LIGHTNING_STRIKE_TEX,
                                        pa.x, pa.y, pa.z, yaw, pitch, (float) len, 0.13f,
                                        Math.min(255, tr + 80), Math.min(255, tg + 80), Math.min(255, tb + 80), 245);
                            }
                        }
                    } else if (z.kind() == GenshinNetworking.ZONE_LEGEND_CHARGE_RING) {
                        // Visible glowing ground warning / field circle (Charge telegraph, Anti-Gravity Field, Sonar Ring, Parry Window, Grief-Stricken!)
                        int rr = (z.flags() >> 16) & 0xFF;
                        int rg = (z.flags() >> 8) & 0xFF;
                        int rb = z.flags() & 0xFF;
                        float prog = Math.max(0.08f, Math.min(1.0f, z.remainingTicks() / (float) Math.max(1, z.maxTicks())));
                        renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.14, z.z(),
                                z.radius(), 0.36f, 36, timeSec * 2.0f, rr, rg, rb, 235);
                        renderHorizontalRing(poseStack, collector, camPos, z.x(), z.y() + 0.17, z.z(),
                                Math.max(0.6f, z.radius() * prog), 0.24f, 28, -timeSec * 2.6f,
                                Math.min(255, rr + 65), Math.min(255, rg + 65), Math.min(255, rb + 65), 210);
                    } else if (z.kind() == GenshinNetworking.ZONE_LEGEND_ORBS) {
                        // Visible orbiting mechanic orbs (Crab Tsar Hermit Seeds, Chimalli Hydro Orbs, Chassanion Bubble Bombs, Mandragora Spore Pods!)
                        double ox = z.x(), oy = z.y(), oz = z.z();
                        Entity bossEnt = client.level.getEntity(z.remainingTicks());
                        if (bossEnt instanceof LivingEntity le && le.isAlive()) {
                            Vec3 bp = le.getPosition(pt);
                            ox = bp.x;
                            oy = bp.y + le.getBbHeight() * 0.58;
                            oz = bp.z;
                        }
                        int or2 = (z.flags() >> 16) & 0xFF;
                        int og2 = (z.flags() >> 8) & 0xFF;
                        int ob2 = z.flags() & 0xFF;
                        int orbCount = Math.max(3, Math.min(6, z.maxTicks()));
                        for (int oi = 0; oi < orbCount; oi++) {
                            double ang = timeSec * 1.9 + (Math.PI * 2.0 * oi) / orbCount;
                            double px2 = ox + Math.cos(ang) * z.radius();
                            double py2 = oy + Math.sin(timeSec * 3.0 + oi * 1.4) * 0.32;
                            double pz2 = oz + Math.sin(ang) * z.radius();
                            renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                                    px2, py2, pz2, 0.42f, or2, og2, ob2, 238);
                            renderBillboardSprite(poseStack, collector, camera, camPos, BLOOM_GLOW_TEX,
                                    px2, py2, pz2, 0.28f,
                                    Math.min(255, or2 + 70), Math.min(255, og2 + 70), Math.min(255, ob2 + 70), 215);
                        }
                    }
                }
            }
            // 12B. Illuga QoL Pathlight: warm golden floating lantern aura above player while emitting dynamic Light Lv.15!
            if (pData.illugaPathlightActive) {
                float bob = (float) Math.sin(timeSec * 3.2f) * 0.12f;
                double lx = px;
                double ly = py + 2.15 + bob;
                double lz = pz;
                renderHorizontalRing(poseStack, collector, camPos, lx, ly, lz,
                        0.42f, 0.14f, 16, timeSec * 2.2f, 255, 232, 138, 220);
                renderBillboardSprite(poseStack, collector, camera, camPos, BLOOM_GLOW_TEX,
                        lx, ly, lz, 0.36f, 255, 238, 168, 235);
            }
            // 12C. Amber Ultimate — Fiery Rain: Big static glowing crimson-red circle + dense deluge of falling blazing arrows!
            if (pData.amberRainTicks > 0) {
                float fade = Math.min(1.0f, pData.amberRainTicks / 12.0f);
                float rainR = pData.amberRainRadius;
                double rx = pData.amberRainX;
                double ry = pData.amberRainY;
                double rz = pData.amberRainZ;
                // Static glowing crimson-red ground circle + fiery rim ring!
                renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_PYRO_TEX,
                        rx, ry + 0.08, rz, rainR, 0.0f, 255, 68, 42, (int) (fade * 225.0f));
                renderHorizontalRing(poseStack, collector, camPos,
                        rx, ry + 0.13, rz, rainR, 0.42f, 36, 0.0f, 255, 58, 32, (int) (fade * 215.0f));
                renderHorizontalRing(poseStack, collector, camPos,
                        rx, ry + 0.14, rz, rainR * 0.58f, 0.20f, 28, 0.0f, 255, 130, 52, (int) (fade * 145.0f));
                // 44 dense blazing fiery arrows continuously streaking down from high above across the static circle!
                poseStack.pushPose();
                poseStack.translate(rx - camPos.x, ry - camPos.y, rz - camPos.z);
                collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
                    int arrowCount = 44;
                    int coreAlpha = Math.max(8, Math.min(255, (int) (fade * 245.0f)));
                    int trailAlpha = Math.max(8, Math.min(255, (int) (fade * 195.0f)));
                    for (int i = 0; i < arrowCount; i++) {
                        float speed = 3.2f + (i % 5) * 0.35f;
                        float phase = (timeSec * speed + i * 0.173f) % 1.0f;
                        double ang = i * 2.3999632 + Math.floor(timeSec * speed + i * 0.173f) * 0.7;
                        double dist = Math.sqrt(((i * 37 % 100) + 5) / 105.0) * (rainR * 0.94);
                        float ax = (float) (Math.cos(ang) * dist);
                        float az = (float) (Math.sin(ang) * dist);
                        float tipY = (1.0f - phase) * 11.5f;
                        float tailY = tipY + 1.95f;
                        float hw = 0.095f;
                        // Cross-plane blazing arrow shaft falling vertically from above
                        emitDoubleSidedQuad(vc, pose,
                                ax - hw, tipY, az, ax + hw, tipY, az,
                                ax + hw * 0.55f, tailY, az, ax - hw * 0.55f, tailY, az,
                                255, 115, 38, trailAlpha);
                        emitDoubleSidedQuad(vc, pose,
                                ax, tipY, az - hw, ax, tipY, az + hw,
                                ax, tailY, az + hw * 0.55f, ax, tailY, az - hw * 0.55f,
                                255, 228, 128, coreAlpha);
                    }
                });
                poseStack.popPose();
            }
            // 12D. Kaeya Burst — Glacial Waltz: 3 (or 4 at C6!) spinning 3D Cryo icicles + icy frost trail ribbon!
            if (pData.kaeyaBurstTicks > 0) {
                float fade = Math.min(1.0f, pData.kaeyaBurstTicks / 16.0f);
                int count = Math.max(3, Math.min(4, pData.kaeyaIcicleCount));
                float orbitR = (float) com.genshincraft.data.PlayerGenshinData.KAEYA_ORBIT_RADIUS;
                // Luminous frost wind ribbon trailing smoothly around the player at icicle orbit height!
                renderHorizontalRing(poseStack, collector, camPos, px, py + 1.04, pz,
                        orbitR + 0.12f, 0.34f, 32, -timeSec * 4.2f, 150, 232, 255, (int) (fade * 155.0f));
                renderHorizontalRing(poseStack, collector, camPos, px, py + 1.06, pz,
                        orbitR - 0.05f, 0.12f, 32, timeSec * 5.0f, 230, 250, 255, (int) (fade * 175.0f));
                for (int i = 0; i < count; i++) {
                    double angle = (pData.kaeyaBurstAgeTicks + pt) * com.genshincraft.data.PlayerGenshinData.KAEYA_ORBIT_OMEGA
                            + (Math.PI * 2.0 * i) / count;
                    double ix = px + Math.cos(angle) * orbitR;
                    double iy = py + 1.05;
                    double iz = pz + Math.sin(angle) * orbitR;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderKaeyaIcicle(
                            poseStack, collector, camPos, ix, iy, iz, (float) angle, pData.kaeyaBurstTicks, timeSec);
                }
            }
            // 12E. Active Character / Crystallize 3D Fresnel Shield Model!
            if (ClientGenshinState.shieldHp > 0.05f && ClientGenshinState.shieldMaxHp > 0.05f) {
                float hpRatio = Math.max(0.0f, Math.min(1.0f, ClientGenshinState.shieldHp / ClientGenshinState.shieldMaxHp));
                boolean firstPerson = client.options.getCameraType().isFirstPerson();
                com.genshincraft.client.render.GenshinShieldRenderer.renderActiveShield(
                        poseStack, collector, camera, camPos, px, py, pz, playerYawRad, firstPerson,
                        ClientGenshinState.shieldOwnerCharId, ClientGenshinState.shieldElement, hpRatio, timeSec);
            }
            // 12F. Witch's Revelation — Stellar-Conduct Polestar Field ground ring!
            if (pData.polestarFieldTicks > 0) {
                float fade = Math.min(1.0f, pData.polestarFieldTicks / 20.0f);
                renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_CRYO_TEX,
                        pData.polestarFieldX, pData.polestarFieldY + 0.07, pData.polestarFieldZ,
                        5.8f, timeSec * 0.55f, 175, 224, 255, (int) (fade * 215.0f));
                renderHorizontalRing(poseStack, collector, camPos,
                        pData.polestarFieldX, pData.polestarFieldY + 0.13, pData.polestarFieldZ,
                        5.8f, 0.34f, 32, -timeSec * 1.15f, 185, 145, 255, (int) (fade * 200.0f));
            }
            // 13. Persistent World 3D SkillObj Deployables (Escoffier Cooking Mek, Ineffa single Birgitta, Yae Sakura, etc.)!
            // Skip characters whose summons are rendered via dedicated WorldZone / static rear handlers to prevent duplicates!
            for (var dep : pData.deployables) {
                if (dep.remainingTicks <= 0) continue;
                String oc = dep.ownerCharId;
                if ("columbina".equals(oc) || "mavuika".equals(oc) || "kujou_sara".equals(oc)
                        || "sayu".equals(oc) || "kokomi".equals(oc) || "kuki_shinobu".equals(oc)
                        || "gorou".equals(oc) || "dori".equals(oc) || "collei".equals(oc)
                        || "emilie".equals(oc) || "furina".equals(oc) || "xiangling".equals(oc)) {
                    continue;
                }
                var depObj = com.genshincraft.model3d.SkillObjRegistry.forDeployable(oc, dep.kind);
                if (depObj == null) continue;
                if (depObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.FOLLOW_SHOULDER
                        || depObj.motion() == com.genshincraft.model3d.SkillObjRegistry.MotionStyle.BEHIND_PLAYER) {
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderAttachedToPlayer(
                            poseStack, collector, camPos, depObj, px, py, pz, playerYawRad, dep.remainingTicks, timeSec);
                } else {
                    double dx = dep.followsPlayer ? px : dep.x;
                    double dy = dep.followsPlayer ? py : dep.y;
                    double dz = dep.followsPlayer ? pz : dep.z;
                    com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderPersistentDeployable(
                            poseStack, collector, camPos, depObj, dx, dy, dz, dep.remainingTicks, timeSec);
                }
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

        // === 5. NINGGUANG ORE X-RAY, LOCAL SPECIALTY RADAR, OCEAN-HUED CLAM FLOATY BUBBLES & ARTIFACT TREE HIGHLIGHTS ===
        WorldSenseOverlay.render(poseStack, collector, camera, camPos, font, now);
        CharacterVisualsRenderer.renderAll(client, poseStack, collector, font, camera, camPos, now);
        renderFloatingOceanClamBubbles(client, poseStack, collector, camera, camPos, now, pt);

        // === 6. FLOATING DAMAGE NUMBERS & REACTION CALLOUTS ===
        for (ClientGenshinState.FloatingPopup popup : ClientGenshinState.POPUPS) {
            float ageSec = (now - popup.createdMs) / 1000.0f;
            double riseY = popup.y + ageSec * 0.95;
            float scale = popup.reaction ? 0.032f : (popup.crit ? 0.034f : 0.025f);
            boolean rainbow = (popup.argbColor == GenshinNetworking.RAINBOW_POPUP_ARGB)
                    || (popup.reaction && popup.text != null && popup.text.toUpperCase(java.util.Locale.ROOT).contains("DISPERSION"));
            if (rainbow) {
                submitRainbowBillboardText(poseStack, collector, font, camera, camPos,
                        popup.x, riseY, popup.z, popup.text, scale, ((now % 10000L) / 1000.0f) * 1.4f);
            } else {
                submitBillboardText(poseStack, collector, font, camera, camPos,
                        popup.x, riseY, popup.z,
                        popup.text, popup.argbColor & 0xFFFFFF, scale);
            }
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

        Element vfxEl = resolveElementFromRgb(vfx.rgbColor);
        switch (vfx.kind) {
            case SkillVfxPayload.SLASH_ARC, SkillVfxPayload.CLAYMORE_SLAM -> {
                boolean heavy = (vfx.kind == SkillVfxPayload.CLAYMORE_SLAM);
                float rad = vfx.radius * (0.76f + easeOut * 0.36f);
                float tilt = switch (vfx.variant % 5) {
                    case 0 -> 0.24f;
                    case 1 -> -0.28f;
                    case 2 -> 0.44f;
                    case 3 -> -0.14f;
                    default -> 0.06f;
                };
                // Full Blender 5.2 element-matched slash wave sprite across all 8 damage types!
                Identifier slashTex = slashTextureFor(vfxEl);
                renderTexturedSlashArc(poseStack, collector, camPos, slashTex,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad,
                        heavy ? rad * 1.15f : rad, tilt, t, 255, 255, 255, alpha);
                if (heavy) {
                    // Heavy Claymore Slam: stamp shattered-earth Blender impact fissure decal beneath strike!
                    renderTexturedGroundDisc(poseStack, collector, camPos, VFX_CLAYMORE_CRACK_TEX,
                            vfx.x, vfx.y - 0.65, vfx.z, rad * 0.88f, vfx.yawRad, r, g, b, (int) (alpha * 0.92f));
                }
            }
            case SkillVfxPayload.THRUST_SPEAR, SkillVfxPayload.BEAM_SHOT -> {
                boolean beam = (vfx.kind == SkillVfxPayload.BEAM_SHOT);
                float len = vfx.radius * (beam ? 1.0f : (0.58f + easeOut * 0.52f));
                float width = beam ? (vfx.variant > 0 ? 0.68f : 0.44f) : (vfx.variant >= 4 ? 0.82f : 0.56f);
                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_SPEAR_THRUST_TEX,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad, len, width * (0.55f + 0.45f * fade), r, g, b, alpha);
            }
            case SkillVfxPayload.CATALYST_ORB -> {
                float sz = vfx.radius * (0.68f + easeOut * 0.46f);
                renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                        vfx.x, vfx.y, vfx.z, sz * 0.72f, r, g, b, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y - 0.28, vfx.z, sz * 0.78f, t * 2.4f, 255, 255, 255, (int) (alpha * 0.78f));
            }
            case SkillVfxPayload.SHOCKWAVE_RING -> {
                float rad = vfx.radius * (0.28f + easeOut * 0.84f);
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y + 0.06, vfx.z, rad, t * 1.4f, 255, 255, 255, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, VFX_CLAYMORE_CRACK_TEX,
                        vfx.x, vfx.y + 0.04, vfx.z, rad * 0.92f, -t * 0.8f, r, g, b, (int) (alpha * 0.70f));
            }
            case SkillVfxPayload.VORTEX_SPIRAL -> {
                for (int layer = 0; layer < 4; layer++) {
                    float layerY = (float) vfx.y + 0.20f + layer * 0.95f + t * 0.85f;
                    float layerRad = vfx.radius * (0.36f + layer * 0.19f) * (1.0f - t * 0.18f);
                    renderTexturedGroundDisc(poseStack, collector, camPos, VFX_VORTEX_SPIRAL_TEX,
                            vfx.x, layerY, vfx.z, layerRad, t * 5.2f + layer * 1.15f, r, g, b, (int) (alpha * 0.88f));
                }
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y + 0.06, vfx.z, vfx.radius * 0.85f, -t * 1.8f, 255, 255, 255, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.SHIELD_DOME -> {
                float rad = vfx.radius * (0.72f + easeOut * 0.34f);
                renderHexShieldBarrier(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad, t * 1.4f, r, g, b, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y - 0.88, vfx.z, rad * 0.95f, -t * 1.2f, 255, 255, 255, (int) (alpha * 0.78f));
            }
            case SkillVfxPayload.FIELD_CIRCLE -> {
                float rad = vfx.radius * (0.86f + easeOut * 0.16f);
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y + 0.05, vfx.z, rad, t * 0.95f, 255, 255, 255, alpha);
            }
            case SkillVfxPayload.BURST_PILLAR, SkillVfxPayload.METEOR_IMPACT -> {
                boolean meteor = (vfx.kind == SkillVfxPayload.METEOR_IMPACT);
                float rad = vfx.radius * (0.40f + easeOut * 0.68f);
                // Ornate rotating Blender 5.2 elemental burst mandala floor!
                renderTexturedGroundDisc(poseStack, collector, camPos, fieldTextureFor(vfxEl),
                        vfx.x, vfx.y + 0.06, vfx.z, rad, t * 1.35f, 255, 255, 255, alpha);
                // Ascending spiral energy layers + ground crack shockwave!
                renderTexturedGroundDisc(poseStack, collector, camPos, VFX_VORTEX_SPIRAL_TEX,
                        vfx.x, vfx.y + 1.45f + t * 2.4f, vfx.z, rad * 0.68f, -t * 3.8f, r, g, b, (int) (alpha * 0.85f));
                if (vfxEl == Element.ELECTRO) {
                    renderVerticalLightningPillar(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, 2.2f, 9.6f, 220, 165, 255, alpha);
                } else {
                    renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad * 0.30f * (1.0f - 0.25f * t), 9.2f, 16, r, g, b, (int) (alpha * 0.58f));
                }
                if (meteor) {
                    renderTexturedGroundDisc(poseStack, collector, camPos, VFX_CLAYMORE_CRACK_TEX,
                            vfx.x, vfx.y + 0.09, vfx.z, rad * 0.96f, 0.25f, r, g, b, alpha);
                    double dropY = vfx.y + Math.max(0.8, (1.0 - Math.min(1.0, t * 2.6)) * 8.2);
                    Identifier orbTex = (vfxEl == Element.PYRO) ? VFX_CRIMSON_MOON_TEX : VFX_CATALYST_ORB_TEX;
                    renderBillboardSprite(poseStack, collector, camera, camPos, orbTex,
                            vfx.x, dropY, vfx.z, 2.6f * (1.0f - 0.35f * t),
                            vfxEl == Element.PYRO ? 255 : r, vfxEl == Element.PYRO ? 220 : g, vfxEl == Element.PYRO ? 180 : b, alpha);
                }
                if (vfx.variant == 99 || vfx.variant == 98) {
                    // Arlecchino Balemoon (99: crimson) or Mavuika Solar Eclipse (98: blazing gold) crest!
                    boolean sun = (vfx.variant == 98);
                    renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CRIMSON_MOON_TEX,
                            vfx.x, vfx.y + 3.4 + easeOut * 1.2, vfx.z, 3.2f * (0.65f + easeOut * 0.45f),
                            255, sun ? 225 : 255, sun ? 120 : 255, alpha);
                }
            }
            case SkillVfxPayload.CAMERA_MARK -> {
                renderCameraDiamond(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.radius * (1.15f - 0.25f * easeOut), vfx.rgbColor, alpha);
            }
            case SkillVfxPayload.RAINBOW_HALO -> {
                renderRainbowHalo(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z,
                        vfx.radius * (0.85f + easeOut * 0.35f), t, fade);
            }
            case SkillVfxPayload.OCEAN_CLAM_BUBBLE_POP -> {
                renderOceanClamBubblePop(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, vfx.radius, t, fade);
            }
            case SkillVfxPayload.BLOOM_STAR_BURST -> {
                // Nano Banana dazzling golden-lime & emerald Dendro Bloom / Bountiful Core starburst explosion!
                float rad = vfx.radius * (0.42f + easeOut * 0.82f);
                renderBillboardSprite(poseStack, collector, camera, camPos, DENDRO_BLOOM_BURST_TEX,
                        vfx.x, vfx.y + 0.55, vfx.z, rad * 0.72f, 255, 255, 245, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, DENDRO_BLOOM_BURST_TEX,
                        vfx.x, vfx.y + 0.06, vfx.z, rad * 0.95f, t * 1.3f, r, g, b, (int) (alpha * 0.92f));
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.10, vfx.z, rad, 0.45f * fade + 0.10f, 22, t * 2.2f, r, g, b, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.MOON_ANTLER_BURST -> {
                // Towering luminous emerald-cyan Moon-Antler / Sacred Tree arch behind Lauma!
                renderLaumaMoonAntlerArch(poseStack, collector, camera, camPos, vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.radius, t, alpha);
            }
            case SkillVfxPayload.BARBARA_FOUNTAIN -> {
                if (vfx.variant >= 2) {
                    // Authentic Barbara Burst (Shining Miracle ♪, 0:13.0 -> 0:15.0):
                    // Close-up musical staff ribbons + 4 hovering cyan megaphone crystals -> 14 Spotlight Beams + Ornate Water Mandala floor + giant pastel stars!
                    renderBarbaraBurstStage(poseStack, collector, camera, camPos, vfx, t);
                } else {
                    // Authentic Barbara Charged Attack (0:16.0 -> 0:17.5):
                    // HUGE 5-band Pastel Rainbow Arch overhead + surging Hydro water fountain + musical ground wave + pastel stars & bubbles!
                    renderBarbaraChargedRainbow(poseStack, collector, camera, camPos, vfx, t, easeOut, fade, alpha);
                }
            }
            case SkillVfxPayload.BARBARA_NA_SPLASH -> {
                renderBarbaraNaSplash(poseStack, collector, camera, camPos, vfx, t, easeOut, fade, alpha);
            }
            case SkillVfxPayload.BARBARA_SKILL_BURST -> {
                renderBarbaraSkillBurst(poseStack, collector, camera, camPos, vfx, t, easeOut, fade, alpha);
            }
            case SkillVfxPayload.NILOU_LOTUS_BURST -> {
                renderNilouLotusBurst(poseStack, collector, camera, camPos, vfx, t, easeOut, fade, alpha);
            }
            case SkillVfxPayload.NAHIDA_KEYCAP -> {
                // Blender 5.2 beveled neon-emerald Nahida keycap rune tile stamped cleanly on the ground!
                float sz = vfx.radius * (0.78f + easeOut * 0.34f);
                renderTexturedGroundDisc(poseStack, collector, camPos, NAHIDA_KEYCAP_RUNE_TEX,
                        vfx.x, vfx.y + 0.04, vfx.z, sz, vfx.yawRad, 245, 255, 235, alpha);
            }
            case SkillVfxPayload.NAHIDA_DRAG_BOX -> {
                // Iconic glowing green drag-select selection rectangle + keycap highlight for Nahida Charged Attack!
                float sz = vfx.radius * (0.48f + easeOut * 0.65f);
                renderTexturedGroundDisc(poseStack, collector, camPos, NAHIDA_KEYCAP_RUNE_TEX,
                        vfx.x, vfx.y + 0.04, vfx.z, sz * 1.02f, vfx.yawRad, 225, 255, 200, (int) (alpha * 0.82f));
                renderSquareGroundFrame(poseStack, collector, camPos, vfx.x, vfx.y + 0.95f * (1.0f - t), vfx.z, sz * 0.95f, 0.16f, vfx.yawRad, 210, 255, 155, (int) (alpha * 0.80f));
            }
            case SkillVfxPayload.NILOU_CRESCENT -> {
                // Blender 5.2 sweeping textured liquid Hydro wave (Nilou) or Lunar Crescent energy wave (Lauma variant >= 10)!
                boolean isLauma = vfx.variant >= 10;
                Identifier slashTex = isLauma ? LAUMA_LUNAR_CRESCENT_TEX : NILOU_SLASH_WAVE_TEX;
                float rad = vfx.radius * (0.78f + easeOut * 0.36f);
                float tilt = (vfx.variant % 2 == 0) ? 0.20f : -0.24f;
                int cr = isLauma ? 235 : (vfx.rgbColor == 0xFFE680 ? 255 : 225);
                int cg = isLauma ? 255 : (vfx.rgbColor == 0xFFE680 ? 234 : 248);
                int cb = isLauma ? 245 : (vfx.rgbColor == 0xFFE680 ? 155 : 255);
                renderTexturedSlashArc(poseStack, collector, camPos, slashTex,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad, rad, tilt, t, cr, cg, cb, alpha);
            }
            case SkillVfxPayload.ZIBAI_HORSE_CHARGE -> {
                // Spectral celadon-gold White Horse surging forward during Zibai's Spirit Steed's Stride!
                renderZibaiSpectralHorse(poseStack, collector, camera, camPos,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.radius, t, alpha);
            }
            case SkillVfxPayload.MOONDRIFT_BEAM -> {
                // Brilliant golden Geo Moondrift Harmony beam from statue to target (Blender spear thrust)!
                renderOrientedTexturedBeam(poseStack, collector, camPos, VFX_SPEAR_THRUST_TEX,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad, vfx.radius, 0.58f * fade + 0.14f, 255, 230, 120, alpha);
                renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                        vfx.x, vfx.y, vfx.z, 0.62f * fade, 255, 244, 180, alpha);
            }
            case SkillVfxPayload.THUNDERCLOUD_BOLT -> {
                // Blazing jagged vertical Blender 5.2 lightning strike + ground scorch!
                renderVerticalLightningPillar(poseStack, collector, camPos, vfx.x, vfx.y - vfx.radius, vfx.z, 1.45f, Math.max(3.5f, vfx.radius), 215, 175, 255, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, VFX_CLAYMORE_CRACK_TEX,
                        vfx.x, vfx.y - vfx.radius + 0.08, vfx.z, 1.65f * fade, 0f, 195, 145, 255, alpha);
            }
            case SkillVfxPayload.HYPERBLOOM_TRACE -> {
                // Vivid glowing green Blender 5.2 Hyperbloom homing Sprawling Shot tracer streak!
                renderOrientedTexturedBeam(poseStack, collector, camPos, HYPERBLOOM_HOMING_TRACE_TEX,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad, vfx.radius, 0.34f * (0.65f + 0.35f * fade), 245, 255, 235, alpha);
                renderBillboardSprite(poseStack, collector, camera, camPos, NAHIDA_TRIKARMA_LOTUS_TEX,
                        vfx.x, vfx.y, vfx.z, 0.24f * fade, 165, 255, 115, (int) (alpha * 0.85f));
            }
            case SkillVfxPayload.CRYO_HOMING_TRACE -> {
                // Escoffier Frosty Parfait crystalline icy-cyan homing Cryo trace streak!
                renderOrientedTexturedBeam(poseStack, collector, camPos, CRYO_HOMING_TRACE_TEX,
                        vfx.x, vfx.y, vfx.z, vfx.yawRad, vfx.pitchRad, vfx.radius, 0.32f * (0.68f + 0.32f * fade), 235, 252, 255, alpha);
            }
            case SkillVfxPayload.CRYO_SMALL_BURST -> {
                // Escoffier Frosty Parfait small Cryo snowflake burst on impact!
                float burstR = vfx.radius * (0.45f + 0.65f * easeOut);
                renderBillboardSprite(poseStack, collector, camera, camPos, CRYO_SMALL_BURST_TEX,
                        vfx.x, vfx.y, vfx.z, burstR * 0.68f, 235, 252, 255, alpha);
                renderTexturedGroundDisc(poseStack, collector, camPos, CRYO_SMALL_BURST_TEX,
                        vfx.x, vfx.y - 0.32, vfx.z, burstR * 0.82f, t * 1.4f, 195, 245, 255, (int) (alpha * 0.80f));
            }
            case SkillVfxPayload.KAEYA_FROSTGNAW_FAN -> {
                // Kaeya E (Frostgnaw): short-duration wide forward Cryo fan of billowing frost puffs & darting ice shards!
                double fx = Math.sin(vfx.yawRad);
                double fz = Math.cos(vfx.yawRad);
                double rx = Math.cos(vfx.yawRad);
                double rz = -Math.sin(vfx.yawRad);
                float fanR = vfx.radius * (0.35f + 0.72f * easeOut);
                // 5 billowing layered frost plumes fanned across a wide ~85-degree arc in front!
                for (int i = -2; i <= 2; i++) {
                    double ang = i * 0.34;
                    double dx = fx * Math.cos(ang) + rx * Math.sin(ang);
                    double dz = fz * Math.cos(ang) + rz * Math.sin(ang);
                    double dist = fanR * (0.62 + (2 - Math.abs(i)) * 0.14);
                    renderBillboardSprite(poseStack, collector, camera, camPos, CRYO_SMALL_BURST_TEX,
                            vfx.x + dx * dist, vfx.y + 0.08 * (i % 2), vfx.z + dz * dist,
                            (0.85f + 0.35f * easeOut) * (1.0f - Math.abs(i) * 0.08f),
                            210, 245, 255, (int) (alpha * 0.92f));
                }
                // 12 sharp white-cyan darting ice shards fanning rapidly outward!
                for (int s = 0; s < 12; s++) {
                    double ang = -0.78 + (1.56 * s) / 11.0;
                    float shardYaw = vfx.yawRad + (float) ang;
                    float startD = 0.35f + (s % 3) * 0.45f + easeOut * 1.4f;
                    double dx = Math.sin(shardYaw);
                    double dz = Math.cos(shardYaw);
                    renderOrientedLanceBeam(poseStack, collector, camPos,
                            vfx.x + dx * startD, vfx.y + ((s % 3) - 1) * 0.24, vfx.z + dz * startD,
                            shardYaw, ((s % 2 == 0) ? -0.06f : 0.06f),
                            1.45f + 0.55f * fade, 0.09f, 225, 250, 255, alpha);
                }
            }
            case SkillVfxPayload.ANEMO_PALM_VORTEX -> {
                // Anemo Traveler Hold-E (Palm Vortex): glowing white-teal energy orb wrapped in swirling wind shells!
                float orbR = vfx.radius * (vfx.variant == 1 ? (0.75f + 0.75f * easeOut) : (0.78f + 0.28f * easeOut));
                renderBillboardGlow(poseStack, collector, camera, camPos,
                        vfx.x, vfx.y, vfx.z, orbR * 0.52f, 220, 255, 248, alpha);
                renderBillboardSprite(poseStack, collector, camera, camPos, VFX_VORTEX_SPIRAL_TEX,
                        vfx.x, vfx.y, vfx.z, orbR * 0.85f, Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40), alpha);
                // Concentric spinning turquoise wind rings around the palm orb!
                float spinT = (System.currentTimeMillis() % 60_000L) / 1000.0f;
                renderTexturedGroundDisc(poseStack, collector, camPos, TORNADO_WIND_BLADE_TEX,
                        vfx.x, vfx.y, vfx.z, orbR * 0.95f, spinT * 9.5f,
                        Math.min(255, r + 55), Math.min(255, g + 55), Math.min(255, b + 55), (int) (alpha * 0.90f));
                renderHorizontalRing(poseStack, collector, camPos,
                        vfx.x, vfx.y, vfx.z, orbR * 1.05f, 0.22f, 24, -spinT * 8.0f, r, g, b, (int) (alpha * 0.80f));
            }
            case SkillVfxPayload.FLINS_LUNAR_PLUNGE -> {
                if (vfx.variant == 1) {
                    // Flins 2nd bigger Lunar-Charged plunge circle: BIG luminous silver-violet Half-Moon texture flat inside the circle!
                    float discR = vfx.radius * (0.48f + 0.56f * easeOut);
                    renderTexturedGroundDisc(poseStack, collector, camPos, FLINS_HALF_MOON_TEX,
                            vfx.x, vfx.y + 0.11, vfx.z, discR, vfx.yawRad, 232, 208, 255, Math.min(255, (int) (alpha * 1.08f)));
                    renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_ELECTRO_TEX,
                            vfx.x, vfx.y + 0.08, vfx.z, discR * 1.04f, -t * 0.8f, 185, 138, 255, (int) (alpha * 0.72f));
                }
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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

    /**
     * Renders the small 2-block-tall (1.4m × 2.0m) Abyssal Domain Gate with a deep see-through
     * camera-parallax vista of the expanded cosmic Abyssal Arena inside the doorway!
     * - flags == 0: Overworld open entry gate (see-through expanded arena vista)
     * - flags == 1: Arena open exit gate (glowing azure-violet return vista)
     * - flags == 2: Arena SEALED gate during the 200-mob lock (crimson-violet barrier bars)
     */
    private static void renderAbyssalSeeThroughGate(PoseStack poseStack, SubmitNodeCollector collector,
                                                    CameraRenderState camera, Font font, Vec3 camPos,
                                                    double gx, double gy, double gz, float yawDeg, int flags, float timeSec, boolean stygian) {
        boolean sealed = (flags == 2);
        boolean isExit = (flags == 1 || flags == 2);
        float halfW = 0.72f;
        float gateH = 2.05f;
        float frameT = 0.14f;

        // Compute view-angle parallax offset so looking through the 2-block doorway reveals depth into the expanded arena!
        double relX = camPos.x - gx;
        double relY = camPos.y - (gy + 1.0);
        double relZ = camPos.z - gz;
        float yawRad = (float) Math.toRadians(-yawDeg);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);
        float localCamX = (float) (relX * cosY - relZ * sinY);
        float localCamZ = (float) (relX * sinY + relZ * cosY);
        float depthSign = localCamZ >= 0f ? -1.0f : 1.0f;
        float parX = Math.max(-0.42f, Math.min(0.42f, -localCamX * 0.08f));
        float parY = Math.max(-0.28f, Math.min(0.28f, (float) (-relY * 0.06f)));

        poseStack.pushPose();
        poseStack.translate(gx - camPos.x, gy - camPos.y, gz - camPos.z);
        poseStack.rotate(new org.joml.Quaternionf().rotateY((float) Math.toRadians(-yawDeg)));

        // 1. Deep dark cosmic / Stygian portal backdrop + camera-parallax expanded arena interior vista (double-sided!)
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(stygian ? FIELD_PYRO_TEX : FIELD_ABYSS_TEX), (pose, vc) -> {
            int br = stygian ? (sealed ? 110 : (isExit ? 76 : 64)) : (sealed ? 88 : (isExit ? 38 : 28));
            int bg = stygian ? (sealed ? 14 : (isExit ? 44 : 18)) : (sealed ? 16 : (isExit ? 52 : 14));
            int bb = stygian ? (sealed ? 18 : (isExit ? 22 : 16)) : (sealed ? 48 : (isExit ? 120 : 62));
            emitDoubleSidedQuad(vc, pose,
                    -halfW, 0.04f, 0f, halfW, 0.04f, 0f, halfW, gateH, 0f, -halfW, gateH, 0f,
                    br + 16, bg + 8, bb + 18, 235);

            // Parallax expanded arena floor perspective trapezoid inside the doorway!
            float zInner = depthSign * 0.04f;
            float horizonY = Math.max(0.45f, Math.min(1.45f, 0.96f + parY));
            float vanishX = parX;
            int fr = stygian ? (sealed ? 245 : (isExit ? 255 : 230)) : (sealed ? 220 : (isExit ? 120 : 178));
            int fg = stygian ? (sealed ? 45 : (isExit ? 190 : 88)) : (sealed ? 58 : (isExit ? 218 : 96));
            int fb = stygian ? (sealed ? 45 : (isExit ? 80 : 42)) : (sealed ? 96 : 255);
            emitDoubleSidedQuad(vc, pose,
                    -halfW + 0.05f, 0.06f, zInner,
                     halfW - 0.05f, 0.06f, zInner,
                    Math.min(halfW - 0.06f, vanishX + 0.34f), horizonY, zInner,
                    Math.max(-halfW + 0.06f, vanishX - 0.34f), horizonY, zInner,
                    fr, fg, fb, 210);

            // Distant glowing pillars inside the expanded arena (shift smoothly with camera parallax!)
            int pr = stygian ? 255 : 210;
            int pg = stygian ? 182 : 145;
            int pb = stygian ? 88 : 255;
            for (int p = -2; p <= 2; p++) {
                if (p == 0) continue;
                float px = vanishX + p * 0.22f;
                if (px < -halfW + 0.08f || px > halfW - 0.08f) continue;
                float pw = 0.045f;
                float py0 = horizonY - 0.04f;
                float py1 = Math.min(gateH - 0.12f, horizonY + 0.62f);
                emitDoubleSidedQuad(vc, pose,
                        px - pw, py0, zInner * 1.4f,
                        px + pw, py0, zInner * 1.4f,
                        px + pw * 0.7f, py1, zInner * 1.4f,
                        px - pw * 0.7f, py1, zInner * 1.4f,
                        pr, pg, pb, 195);
            }
        });

        // 2. Crisp 2-block-tall glowing archway frame
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
            int r = stygian ? (sealed ? 255 : (isExit ? 255 : 245)) : (sealed ? 255 : (isExit ? 120 : 185));
            int g = stygian ? (sealed ? 48 : (isExit ? 205 : 102)) : (sealed ? 62 : (isExit ? 235 : 108));
            int b = stygian ? (sealed ? 48 : (isExit ? 92 : 52)) : (sealed ? 98 : 255);
            emitDoubleSidedQuad(vc, pose,
                    -halfW - frameT, 0f, 0.02f, -halfW, 0f, 0.02f,
                    -halfW, gateH + frameT, 0.02f, -halfW - frameT, gateH + frameT, 0.02f,
                    r, g, b, 240);
            emitDoubleSidedQuad(vc, pose,
                    halfW, 0f, 0.02f, halfW + frameT, 0f, 0.02f,
                    halfW + frameT, gateH + frameT, 0.02f, halfW, gateH + frameT, 0.02f,
                    r, g, b, 240);
            emitDoubleSidedQuad(vc, pose,
                    -halfW - frameT, gateH, 0.02f, halfW + frameT, gateH, 0.02f,
                    halfW + frameT, gateH + frameT, 0.02f, -halfW - frameT, gateH + frameT, 0.02f,
                    r, g, b, 245);
        });
        poseStack.popPose();

        // 3. Crisp floating label above the 2-block gate
        String label = stygian
                ? (sealed ? "✖ STYGIAN SEALED (Defeat 12 Bosses)" : (isExit ? "✦ EXIT STYGIAN DOMAIN" : "✦ STYGIAN DOMAIN (12 Bosses · 4 Active · 1× Abyss Core)"))
                : (sealed ? "✖ GATE SEALED (Defeat 200 Enemies)" : (isExit ? "✦ EXIT ABYSSAL DOMAIN" : "✦ ABYSSAL DOMAIN (3× Elixir · 1× Abyss Core)"));
        int col = stygian
                ? (sealed ? 0xFFFF4444 : (isExit ? 0xFFFFD966 : 0xFFFF8855))
                : (sealed ? 0xFFFF5566 : (isExit ? 0xFF88EEFF : 0xFFD088FF));
        poseStack.pushPose();
        poseStack.translate(gx - camPos.x, gy + gateH + 0.55 - camPos.y, gz - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(0.024f, -0.024f, 0.024f);
        float tx = -font.width(label) * 0.5f;
        collector.submitText(poseStack, tx, 0f, Component.literal(label).getVisualOrderText(),
                true, Font.DisplayMode.NORMAL, 0xF000F0, col, 0x88000000, 0);
        poseStack.popPose();
    }

    private static void renderHorizontalRing(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double x, double y, double z,
                                             float radius, float bandWidth, int segments, float rotOffset,
                                             int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(iconTex), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        // Single-sided emission: GENSHIN_VFX_VARIANT is already unculled (hasBackFaceCulling = false),
        // eliminating coplanar Moment-OIT double-overdraw and broken layer sorting!
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.32f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.68f, 0.32f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0.68f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.32f, 0.68f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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

    /**
     * Renders every active Ocean-Hued Clam (Sea-Dyed Foam) bubble floating buoyantly right beside its player's shoulder!
     * Gently bobs vertically, sways softly, swells across its 3.0s healing window, and shimmers excitedly right before popping.
     */
    private static void renderFloatingOceanClamBubbles(Minecraft client, PoseStack poseStack, SubmitNodeCollector collector,
                                                       CameraRenderState camera, Vec3 camPos, long now, float pt) {
        if (ClientGenshinState.CLAM_BUBBLES.isEmpty() || client.level == null) return;
        for (Map.Entry<Integer, ClientGenshinState.ClamBubbleState> entry : ClientGenshinState.CLAM_BUBBLES.entrySet()) {
            Entity ent = client.level.getEntity(entry.getKey());
            if (!(ent instanceof LivingEntity living) || !living.isAlive()) continue;
            ClientGenshinState.ClamBubbleState st = entry.getValue();
            long totalMs = Math.max(500L, st.expiryMs() - st.startMs());
            float ageSec = Math.max(0.0f, (now - st.startMs()) / 1000.0f);
            float progress = Math.max(0.0f, Math.min(1.0f, (now - st.startMs()) / (float) totalMs));
            float timeLeftSec = Math.max(0.0f, (st.expiryMs() - now) / 1000.0f);

            // Smooth frame-interpolated shoulder anchor beside the player + buoyant bobbing & figure-8 drift!
            Vec3 pPos = living.getPosition(pt);
            float yawRad = (float) Math.toRadians(living.getViewYRot(pt));
            double fwdX = -Math.sin(yawRad);
            double fwdZ = Math.cos(yawRad);
            double rightX = -fwdZ;
            double rightZ = fwdX;

            double swayRight = 0.92 + Math.cos(ageSec * 2.4) * 0.08;
            double swayFwd = -0.10 + Math.sin(ageSec * 1.9) * 0.07;
            double bobY = 1.28 + Math.sin(ageSec * 3.8) * 0.13;
            double bx = pPos.x + rightX * swayRight + fwdX * swayFwd;
            double by = pPos.y + bobY;
            double bz = pPos.z + rightZ * swayRight + fwdZ * swayFwd;

            // Elastic pop-in -> steady swell over 3s -> excited pulse right before bursting!
            float popIn = Math.min(1.0f, ageSec / 0.22f);
            float elasticIn = popIn < 1.0f ? (popIn * (1.22f - 0.22f * popIn)) : 1.0f;
            float prePopPulse = timeLeftSec < 0.45f ? (1.0f + 0.11f * (float) Math.sin(ageSec * 28.0f)) : 1.0f;
            float size = (0.58f + 0.28f * progress) * elasticIn * prePopPulse;
            int alpha = Math.max(40, Math.min(250, (int) (238.0f * Math.min(1.0f, ageSec / 0.14f))));

            // 1. Main pearlescent aqua-lavender Sea-Dyed Foam bubble orb
            renderBillboardSprite(poseStack, collector, camera, camPos, OCEAN_CLAM_BUBBLE_TEX,
                    bx, by, bz, size, 255, 255, 255, alpha);

            // 2. Soft iridescent aura shimmer halo right behind the bubble
            renderBillboardGlow(poseStack, collector, camera, camPos,
                    bx, by, bz, size * 0.92f, 155, 232, 255, (int) (alpha * 0.48f));

            // 3. Two tiny floaty companion micro-bubbles drifting lazily around the main Sea-Dyed Foam orb!
            for (int m = 0; m < 2; m++) {
                double mAng = ageSec * (1.8 + m * 0.7) + m * Math.PI;
                double mx = bx + Math.cos(mAng) * (size * 0.56);
                double my = by + Math.sin(ageSec * 3.1 + m * 2.1) * 0.16 + (m == 0 ? 0.18 : -0.15);
                double mz = bz + Math.sin(mAng) * (size * 0.56);
                renderBillboardSprite(poseStack, collector, camera, camPos, OCEAN_CLAM_BUBBLE_TEX,
                        mx, my, mz, size * (0.24f - m * 0.04f), 220, 248, 255, (int) (alpha * 0.85f));
            }
        }
    }

    /**
     * Renders the dramatic Sea-Dyed Foam bubble explosion when Ocean-Hued Clam pops:
     * radial white-aqua splash streaks, twinkling star flash, pearl mist burst, and expanding 5.5-block water shockwave!
     */
    private static void renderOceanClamBubblePop(PoseStack poseStack, SubmitNodeCollector collector,
                                                 CameraRenderState camera, Vec3 camPos,
                                                 double x, double y, double z, float radius, float t, float fade) {
        float easeOut = 1.0f - fade * fade;
        int mainAlpha = Math.max(0, Math.min(255, (int) (fade * 250.0f)));
        if (mainAlpha <= 4) return;

        // 1. Rapidly expanding radial white-aqua splash-streak burst billboard (matching Screenshot #1!)
        float burstSize = Math.min(4.8f, radius * (0.26f + easeOut * 0.68f));
        renderRotatedBillboardSprite(poseStack, collector, camera, camPos, OCEAN_CLAM_POP_TEX,
                x, y, z, burstSize, t * 0.45f, 255, 255, 255, mainAlpha);
        // Second slightly delayed counter-rotated streak layer for extra depth & crisp splash spikes
        renderRotatedBillboardSprite(poseStack, collector, camera, camPos, OCEAN_CLAM_POP_TEX,
                x, y, z, burstSize * 0.82f, -t * 0.65f + 0.52f, 205, 244, 255, (int) (mainAlpha * 0.82f));

        // 2. Brilliant pearl-white/lavender center flash in the first half of the pop
        float flashFade = Math.max(0.0f, 1.0f - t * 1.9f);
        if (flashFade > 0.02f) {
            renderBillboardGlow(poseStack, collector, camera, camPos,
                    x, y, z, 1.45f * (0.6f + easeOut * 0.7f), 225, 248, 255, (int) (flashFade * 245.0f));
        }

        // 3. Expanding 5.5-block horizontal pearlescent aqua-violet splash shockwave ring!
        float ringRad = radius * (0.22f + easeOut * 0.82f);
        renderHorizontalRing(poseStack, collector, camPos, x, y - 0.55, z,
                ringRad, 0.36f * fade + 0.08f, 28, t * 2.4f, 155, 236, 255, (int) (mainAlpha * 0.78f));
        renderHorizontalRing(poseStack, collector, camPos, x, y - 0.10, z,
                ringRad * 0.72f, 0.24f * fade + 0.06f, 24, -t * 3.1f, 210, 195, 255, (int) (mainAlpha * 0.65f));
    }

    private static void renderRotatedBillboardSprite(PoseStack poseStack, SubmitNodeCollector collector,
                                                     CameraRenderState camera, Vec3 camPos,
                                                     Identifier texId, double x, double y, double z,
                                                     float size, float spinRad, int r, int g, int b, int alpha) {
        if (alpha <= 4 || size <= 0.02f) return;
        float half = size * 0.5f;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.mulPose(new org.joml.Matrix4f().rotateZ(spinRad));
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(texId), (pose, vc) -> {
            vc.addVertex(pose, -half, -half, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  half, -half, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  half,  half, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -half,  half, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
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

    /** Renders animated per-letter rainbow text (Photo + Hydro Dispersion reaction callout!). */
    private static void submitRainbowBillboardText(PoseStack poseStack, SubmitNodeCollector collector, Font font,
                                                   CameraRenderState camera, Vec3 camPos,
                                                   double x, double y, double z,
                                                   String text, float scale, float huePhase) {
        if (text == null || text.isEmpty()) return;
        net.minecraft.network.chat.MutableComponent rainbowComp = Component.empty();
        int len = Math.max(1, text.length());
        for (int i = 0; i < text.length(); i++) {
            float hue = ((i / (float) len) - huePhase) % 1.0f;
            if (hue < 0f) hue += 1.0f;
            int rgb = hsvToRgb(hue, 0.85f, 1.0f);
            rainbowComp.append(Component.literal(String.valueOf(text.charAt(i)))
                    .withStyle(s -> s.withColor(rgb)));
        }
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(scale, -scale, scale);

        float halfW = -font.width(rainbowComp) / 2.0f;
        collector.submitText(poseStack, halfW, 0f, rainbowComp.getVisualOrderText(),
                true, Font.DisplayMode.SEE_THROUGH, 0xF000F0, 0xFFFFFFFF, 0x55000000, 0);
        poseStack.popPose();
    }

    /**
     * Renders a luminous semi-transparent 3D rainbow halo around the target when Photo + Hydro (Dispersion) happens:
     * a primary horizontal chromatic band + a softly tilted secondary prism halo cycling smoothly through the full spectrum!
     */
    private static void renderRainbowHalo(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                          double x, double y, double z, float radius, float progress, float fade) {
        int mainAlpha = Math.max(0, Math.min(160, (int) (fade * 145.0f)));
        int outerAlpha = Math.max(0, Math.min(125, (int) (fade * 105.0f)));
        if (mainAlpha <= 4) return;
        float rot = progress * 4.2f;
        float innerR = Math.max(0.45f, radius * 0.72f);
        float outerR = radius * 1.12f;

        // 1. Primary horizontal transparent rainbow halo encircling the target
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.mulPose(new org.joml.Matrix4f().rotateY(rot));
        emitTransparentRainbowRing(poseStack, collector, innerR, outerR, 0.16f, 28, progress * 1.5f, mainAlpha);
        poseStack.popPose();

        // 2. Gently tilted secondary prismatic halo for rich 3D visibility from every viewing angle
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.mulPose(new org.joml.Matrix4f().rotateY(-rot * 0.75f).rotateX(0.46f));
        emitTransparentRainbowRing(poseStack, collector, innerR * 0.92f, outerR * 1.06f, 0.11f, 28, progress * 1.5f + 0.5f, outerAlpha);
        poseStack.popPose();
    }

    private static void emitTransparentRainbowRing(PoseStack poseStack, SubmitNodeCollector collector,
                                                   float innerR, float outerR, float bandHalfH,
                                                   int segments, float hueShift, int alpha) {
        collector.submitCustomGeometry(poseStack,
                com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX),
                (pose, vc) -> {
                    for (int i = 0; i < segments; i++) {
                        float a0 = (float) (Math.PI * 2.0 * i / segments);
                        float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
                        float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                        float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

                        float h0 = ((i / (float) segments) + hueShift) % 1.0f;
                        float h1 = (((i + 1) / (float) segments) + hueShift) % 1.0f;
                        int rgb0 = hsvToRgb(h0, 0.88f, 1.0f);
                        int rgb1 = hsvToRgb(h1, 0.88f, 1.0f);
                        int r0 = (rgb0 >> 16) & 0xFF, g0 = (rgb0 >> 8) & 0xFF, b0 = rgb0 & 0xFF;
                        int r1 = (rgb1 >> 16) & 0xFF, g1 = (rgb1 >> 8) & 0xFF, b1 = rgb1 & 0xFF;

                        // Flat horizontal halo disc band
                        vc.addVertex(pose, c0 * innerR, 0f, s0 * innerR).setColor(r0, g0, b0, alpha).setUv(0.35f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, c1 * innerR, 0f, s1 * innerR).setColor(r1, g1, b1, alpha).setUv(0.65f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, c1 * outerR, 0f, s1 * outerR).setColor(r1, g1, b1, (int) (alpha * 0.55f)).setUv(0.65f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, c0 * outerR, 0f, s0 * outerR).setColor(r0, g0, b0, (int) (alpha * 0.55f)).setUv(0.35f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);

                        // Subtle vertical shimmering ribbon around mid-radius so the halo reads crisply at eye level
                        float midR = (innerR + outerR) * 0.5f;
                        int wallAlpha = (int) (alpha * 0.72f);
                        vc.addVertex(pose, c0 * midR, -bandHalfH, s0 * midR).setColor(r0, g0, b0, wallAlpha).setUv(0.35f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c0, 0f, s0);
                        vc.addVertex(pose, c1 * midR, -bandHalfH, s1 * midR).setColor(r1, g1, b1, wallAlpha).setUv(0.65f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c1, 0f, s1);
                        vc.addVertex(pose, c1 * midR,  bandHalfH, s1 * midR).setColor(r1, g1, b1, wallAlpha).setUv(0.65f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c1, 0f, s1);
                        vc.addVertex(pose, c0 * midR,  bandHalfH, s0 * midR).setColor(r0, g0, b0, wallAlpha).setUv(0.35f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c0, 0f, s0);
                    }
                });
    }

    public static int hsvToRgb(float h, float s, float v) {
        float hh = ((h % 1.0f) + 1.0f) % 1.0f * 6.0f;
        int sector = (int) Math.floor(hh);
        float f = hh - sector;
        float p = v * (1.0f - s);
        float q = v * (1.0f - f * s);
        float t = v * (1.0f - (1.0f - f) * s);
        float r, g, b;
        switch (sector % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        int ri = Math.max(0, Math.min(255, Math.round(r * 255.0f)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255.0f)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255.0f)));
        return (ri << 16) | (gi << 8) | bi;
    }

    // =========================================================================
    // PERSISTENT & SIGNATURE GENSHIN 3D VFX RENDERERS
    // =========================================================================

    /**
     * Persistent Nahida Shrine of Maya (DOUBLED 20.4-block radius!):
     * - 12 towering Blender 5.2 Sumeru stained-glass cathedral archways around the perimeter
     * - Fully enclosed COVERED TOP-HALF hemispherical Sumeru dome (4 latitude tiers × 12 bays = 48 curved stained-glass panels using nahida_dome_canopy.png!)
     * - 12 arched golden structural meridian ribs, 2 horizontal golden cornice galleries, sealed lotus oculus crown, and drifting Dendro leaf motes!
     */
    private static void renderNahidaShrineDome(PoseStack poseStack, SubmitNodeCollector collector,
                                               CameraRenderState camera, Vec3 camPos,
                                               double cx, double cy, double cz, float radius, float height,
                                               float timeSec, float fade) {
        int aWall = Math.max(0, Math.min(255, (int) (fade * 200)));
        int aCanopy = Math.max(0, Math.min(255, (int) (fade * 178)));
        int aTrim = Math.max(0, Math.min(255, (int) (fade * 190)));
        if (aWall <= 4) return;

        // Ornate Blender 5.2 golden-emerald Sumeru palace floor mandala spanning the full doubled radius!
        renderTexturedGroundDisc(poseStack, collector, camPos, NAHIDA_SHRINE_FLOOR_TEX,
                cx, cy + 0.06, cz, radius * 1.02f, -timeSec * 0.03f, 245, 255, 235, Math.min(255, (int) (fade * 225)));

        final int bays = 12;
        final float archH = height * 0.48f;     // ~7.2 blocks tall cathedral archway walls
        final float domeSpanY = height * 0.54f; // ~8.1 blocks dome vault rising smoothly to ~15.3 blocks apex
        final float rotBase = timeSec * 0.025f;

        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);

        // 1. 12 towering translucent Blender 5.2 Sumeru Cathedral Archways around the lower wall
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(NAHIDA_SHRINE_ARCH_TEX), (pose, vc) -> {
            for (int i = 0; i < bays; i++) {
                double a0 = (Math.PI * 2.0 * i) / bays + rotBase;
                double a1 = (Math.PI * 2.0 * (i + 1)) / bays + rotBase;
                float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
                float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                float nx = (float) Math.cos((a0 + a1) * 0.5), nz = (float) Math.sin((a0 + a1) * 0.5);
                // Outer face
                vc.addVertex(pose, x0, 0.04f, z0).setColor(240, 255, 235, aWall).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, x1, 0.04f, z1).setColor(240, 255, 235, aWall).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, x1, archH, z1).setColor(240, 255, 235, aWall).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, x0, archH, z0).setColor(240, 255, 235, aWall).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                // Inner face
                vc.addVertex(pose, x0, archH, z0).setColor(240, 255, 235, aWall).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, x1, archH, z1).setColor(240, 255, 235, aWall).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, x1, 0.04f, z1).setColor(240, 255, 235, aWall).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, x0, 0.04f, z0).setColor(240, 255, 235, aWall).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
            }
        });

        // 2. COVERED TOP-HALF HEMISPHERICAL STAINED-GLASS CATHEDRAL DOME (4 curved latitude tiers × 12 bays!)
        final int latTiers = 4;
        final float[] latRad = new float[latTiers + 1];
        final float[] latY = new float[latTiers + 1];
        for (int t = 0; t <= latTiers; t++) {
            // Smooth Sumeru pointed dome profile from rim (t=0) up to apex oculus (t=latTiers)
            double phi = (t / (double) latTiers) * (Math.PI * 0.485);
            latRad[t] = (float) (radius * Math.cos(phi));
            latY[t] = archH + (float) (domeSpanY * Math.pow(Math.sin(phi), 0.86));
        }

        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(NAHIDA_DOME_CANOPY_TEX), (pose, vc) -> {
            for (int t = 0; t < latTiers; t++) {
                float rBot = latRad[t], yBot = latY[t];
                float rTop = latRad[t + 1], yTop = latY[t + 1];
                int tierAlpha = Math.max(20, (int) (aCanopy * (0.96f - t * 0.05f)));
                for (int i = 0; i < bays; i++) {
                    double a0 = (Math.PI * 2.0 * i) / bays + rotBase;
                    double a1 = (Math.PI * 2.0 * (i + 1)) / bays + rotBase;
                    float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                    float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    float x0b = c0 * rBot, z0b = s0 * rBot;
                    float x1b = c1 * rBot, z1b = s1 * rBot;
                    float x1t = c1 * rTop, z1t = s1 * rTop;
                    float x0t = c0 * rTop, z0t = s0 * rTop;
                    // Outer dome face
                    vc.addVertex(pose, x0b, yBot, z0b).setColor(235, 255, 232, tierAlpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c0, 0.5f, s0);
                    vc.addVertex(pose, x1b, yBot, z1b).setColor(235, 255, 232, tierAlpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c1, 0.5f, s1);
                    vc.addVertex(pose, x1t, yTop, z1t).setColor(245, 255, 240, tierAlpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c1, 0.8f, s1);
                    vc.addVertex(pose, x0t, yTop, z0t).setColor(245, 255, 240, tierAlpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, c0, 0.8f, s0);
                    // Inner dome ceiling face (visible looking up inside the Shrine!)
                    vc.addVertex(pose, x0t, yTop, z0t).setColor(245, 255, 240, tierAlpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -c0, -0.8f, -s0);
                    vc.addVertex(pose, x1t, yTop, z1t).setColor(245, 255, 240, tierAlpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -c1, -0.8f, -s1);
                    vc.addVertex(pose, x1b, yBot, z1b).setColor(235, 255, 232, tierAlpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -c1, -0.5f, -s1);
                    vc.addVertex(pose, x0b, yBot, z0b).setColor(235, 255, 232, tierAlpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -c0, -0.5f, -s0);
                }
            }
        });

        // 3. 12 sculpted golden meridian structural ribs converging cleanly to the crown spire!
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
            for (int i = 0; i < bays; i++) {
                double ang = (Math.PI * 2.0 * i) / bays + rotBase;
                float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
                for (int t = 0; t < latTiers; t++) {
                    float w0 = 0.28f * (1.0f - t * 0.16f);
                    float w1 = 0.28f * (1.0f - (t + 1) * 0.16f);
                    float tx0 = -s * w0, tz0 = c * w0;
                    float tx1 = -s * w1, tz1 = c * w1;
                    float x0 = c * latRad[t], z0 = s * latRad[t], y0 = latY[t];
                    float x1 = c * latRad[t + 1], z1 = s * latRad[t + 1], y1 = latY[t + 1];
                    emitDoubleSidedQuad(vc, pose,
                            x0 - tx0, y0, z0 - tz0, x0 + tx0, y0, z0 + tz0,
                            x1 + tx1, y1, z1 + tz1, x1 - tx1, y1, z1 - tz1,
                            235, 255, 165, aTrim);
                }
            }
        });
        poseStack.popPose();

        // 4. Ornate golden horizontal cornice gallery rings + sealed stained-glass crown mandala cap & zenith lotus!
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + archH, cz, radius * 1.01f, 0.45f, 36, rotBase, 245, 255, 165, aTrim);
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + latY[2], cz, latRad[2] * 1.01f, 0.35f, 32, -rotBase * 1.5f, 225, 255, 155, aTrim);
        renderTexturedGroundDisc(poseStack, collector, camPos, NAHIDA_SHRINE_FLOOR_TEX,
                cx, cy + latY[latTiers] + 0.05, cz, Math.max(2.6f, latRad[latTiers - 1] * 0.55f), timeSec * 0.25f, 245, 255, 225, aWall);
        renderBillboardSprite(poseStack, collector, camera, camPos, NAHIDA_TRIKARMA_LOTUS_TEX,
                cx, cy + latY[latTiers] + 0.65, cz, 2.4f, 235, 255, 195, aWall);

        // 5. Gently rising glowing emerald-gold sanctuary leaf motes inside the grand temple!
        for (int m = 0; m < 10; m++) {
            double ang = m * (Math.PI * 2.0 / 10.0) + timeSec * 0.22;
            double rad = radius * (0.35 + (m % 3) * 0.22);
            double my = cy + 1.2 + ((timeSec * 0.9 + m * 1.35) % (archH + 2.5));
            renderBillboardSprite(poseStack, collector, camera, camPos, NAHIDA_TRIKARMA_LOTUS_TEX,
                    cx + Math.cos(ang) * rad, my, cz + Math.sin(ang) * rad, 0.34f, 195, 255, 155, (int) (aTrim * 0.78f));
        }
    }

    /**
     * Arlecchino Crimson Moon Single LEFT Wing during Hold-Attack Special Sprint!
     * Anchored directly at Arlecchino's left shoulder/back (+lx = player's true LEFT direction!),
     * sweeping 3.6 blocks outward-left, slightly backward, and soaring upward with gentle flutter!
     */
    private static void renderArlecchinoRedWing(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                double cx, double cy, double cz, float yawRad, float timeSec) {
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        // UP × FWD = (0,1,0) × (fx,0,fz) = (fz, 0, -fx) = (+cos(yaw), 0, -sin(yaw)) == player's TRUE LEFT!
        double lx = Math.cos(yawRad), lz = -Math.sin(yawRad);

        float flutter = (float) Math.sin(timeSec * 5.8f) * 0.14f;
        float wingSpan = 3.55f;
        float wingHalfH = 1.18f;

        // Subtle blazing scarlet back-shoulder aura behind Arlecchino
        double rootX = cx + lx * 0.16 - fx * 0.22;
        double rootY = cy + 1.22;
        double rootZ = cz + lz * 0.16 - fz * 0.22;
        renderBillboardGlow(poseStack, collector, camera, camPos,
                cx - fx * 0.28, cy + 1.15, cz - fz * 0.28, 0.92f, 255, 38, 46, 175);

        // Two-segment hinged curved 3D wing geometry (inner arch + sweeping outer tip!)
        // In arlecchino_red_wing.png: u=1 is shoulder root, u=0 is razor outer wingtip!
        poseStack.pushPose();
        poseStack.translate(rootX - camPos.x, rootY - camPos.y, rootZ - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(ARLECCHINO_RED_WING_TEX), (pose, vc) -> {
            // Segment 1 (Root u=1.0 -> Mid-Wing u=0.48)
            float mx = (float) (lx * (wingSpan * 0.50) - fx * 0.42);
            float my = 0.28f + flutter * 0.5f;
            float mz = (float) (lz * (wingSpan * 0.50) - fz * 0.42);
            // Segment 2 (Mid-Wing u=0.48 -> Wingtip u=0.0, swept further back & soaring upward!)
            float tx = (float) (lx * wingSpan - fx * (1.18 + flutter * 0.35));
            float ty = 0.72f + flutter;
            float tz = (float) (lz * wingSpan - fz * (1.18 + flutter * 0.35));

            float hRoot = wingHalfH * 0.78f;
            float hMid = wingHalfH * 1.05f;
            float hTip = wingHalfH * 1.18f;

            // Inner wing panel (single-sided: GENSHIN_VFX_VARIANT is already unculled!)
            vc.addVertex(pose, 0f, -hRoot, 0f).setColor(255, 250, 248, 245).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, mx, my - hMid, mz).setColor(255, 250, 248, 245).setUv(0.48f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, mx, my + hMid, mz).setColor(255, 250, 248, 245).setUv(0.48f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, 0f,  hRoot, 0f).setColor(255, 250, 248, 245).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);

            // Outer wing panel (single-sided: GENSHIN_VFX_VARIANT is already unculled!)
            vc.addVertex(pose, mx, my - hMid, mz).setColor(255, 250, 248, 245).setUv(0.48f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, tx, ty - hTip, tz).setColor(255, 250, 248, 245).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, tx, ty + hTip, tz).setColor(255, 250, 248, 245).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
            vc.addVertex(pose, mx, my + hMid, mz).setColor(255, 250, 248, 245).setUv(0.48f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0.2f, (float) -fz);
        });
        poseStack.popPose();
    }

    /** Persistent Nahida Seed of Skandha / Tri-Karma Purification: radiant Blender 5.2 4-petal emerald-gold lotus star! */
    private static void renderSeedOfSkandhaClover(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double x, double y, double z, float size, float phase) {
        float pulse = 0.92f + 0.12f * (float) Math.sin(phase * Math.PI * 4.0);
        renderBillboardSprite(poseStack, collector, camera, camPos, NAHIDA_TRIKARMA_LOTUS_TEX,
                x, y, z, size * pulse * 1.15f, 245, 255, 235, 240);
    }

    /**
     * Persistent Barbara Melody Loop (Barbara Dark.mp4 0:14.0-0:20.3):
     * - Nano Banana 5-line glowing royal-blue musical staff ribbon with Treble Clef (𝄞), 2/4, bar lines & notes!
     * - 4-crest smooth sinusoidal wave with travelling iridescent pink-cyan sheen & ZERO opaque backing sheet!
     * - Dripping aqua raindrops spawning expanding concentric Nano Banana floor puddle ripples (○) beneath Barbara!
     */
    private static void renderBarbaraMelodyRibbon(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float radius,
                                                  float timeSec, float fade) {
        int alpha = Math.max(0, Math.min(255, (int) (fade * 242)));
        if (alpha <= 5) return;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BARBARA_MELODY_STAFF_TEX), (pose, vc) -> {
            int repeats = 3;
            int subSegs = 16; // 48 segments total; strictly [0..1] UVs per repeat (immune to CLAMP_TO_EDGE!)
            int totalSegs = repeats * subSegs;
            float halfH = 0.34f;
            double rotOffset = timeSec * 1.15;
            for (int rep = 0; rep < repeats; rep++) {
                for (int sub = 0; sub < subSegs; sub++) {
                    int idx0 = rep * subSegs + sub;
                    int idx1 = idx0 + 1;
                    double a0 = rotOffset + (Math.PI * 2.0 * idx0) / totalSegs;
                    double a1 = rotOffset + (Math.PI * 2.0 * idx1) / totalSegs;
                    // Authentic 4-crest undulating wave seen in Barbara Dark.mp4 side & top-down views!
                    float w0 = (float) Math.sin(a0 * 4.0 - timeSec * 2.8) * 0.14f;
                    float w1 = (float) Math.sin(a1 * 4.0 - timeSec * 2.8) * 0.14f;
                    float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
                    float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
                    float u0 = sub / (float) subSegs;
                    float u1 = (sub + 1) / (float) subSegs;
                    // Subtle travelling iridescent pink-lavender -> electric cyan sheen along the wave crests!
                    double midA = (a0 + a1) * 0.5;
                    float sheen = (float) (0.5 + 0.5 * Math.sin(midA * 2.0 - timeSec * 3.4));
                    int cr = (int) (185 + sheen * 70);  // 185..255 (electric sky -> soft pink glint)
                    int cg = (int) (242 - sheen * 42);  // 242..200
                    int cb = 255;

                    // Outer face
                    vc.addVertex(pose, x0, w0 - halfH, z0).setColor(cr, cg, cb, alpha).setUv(u0, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, x0, 0f, z0);
                    vc.addVertex(pose, x1, w1 - halfH, z1).setColor(cr, cg, cb, alpha).setUv(u1, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, x1, 0f, z1);
                    vc.addVertex(pose, x1, w1 + halfH, z1).setColor(cr, cg, cb, alpha).setUv(u1, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, x1, 0f, z1);
                    vc.addVertex(pose, x0, w0 + halfH, z0).setColor(cr, cg, cb, alpha).setUv(u0, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, x0, 0f, z0);
                    // Inner face (double-sided)
                    vc.addVertex(pose, x0, w0 + halfH, z0).setColor(cr, cg, cb, alpha).setUv(u0, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -x0, 0f, -z0);
                    vc.addVertex(pose, x1, w1 + halfH, z1).setColor(cr, cg, cb, alpha).setUv(u1, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -x1, 0f, -z1);
                    vc.addVertex(pose, x1, w1 - halfH, z1).setColor(cr, cg, cb, alpha).setUv(u1, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -x1, 0f, -z1);
                    vc.addVertex(pose, x0, w0 - halfH, z0).setColor(cr, cg, cb, alpha).setUv(u0, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -x0, 0f, -z0);
                }
            }
        });
        poseStack.popPose();

        // Dripping aqua raindrops + expanding concentric floor puddle ripples (○) beneath Barbara (Barbara Dark.mp4 0:14.5-0:20.3)!
        double groundY = cy - 0.91;
        for (int d = 0; d < 6; d++) {
            float cycle = (timeSec * 0.82f + d * 0.167f) % 1.0f;
            double dropAng = d * (Math.PI * 2.0 / 6.0) + Math.floor(timeSec * 0.82f + d * 0.167f) * 1.15;
            double dr = radius * (0.76 + (d % 3) * 0.12);
            double dx = cx + Math.cos(dropAng) * dr;
            double dz = cz + Math.sin(dropAng) * dr;
            if (cycle < 0.42f) {
                // Falling glowing aqua raindrop teardrop from staff down to floor
                float fallT = cycle / 0.42f;
                double dy = (cy - 0.14) - fallT * 0.76;
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                        dx, dy, dz, 0.065f, 165, 240, 255, (int) (alpha * (0.65f + 0.35f * fallT)));
            } else {
                // Concentric glowing water puddle ripple expanding smoothly on the floor!
                float ripT = (cycle - 0.42f) / 0.58f;
                float ripRad = 0.08f + ripT * 0.34f;
                int ripA = Math.max(0, Math.min(255, (int) (alpha * (1.0f - ripT) * 0.92f)));
                renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_PUDDLE_RIPPLE_TEX,
                        dx, groundY, dz, ripRad, ripT * 0.6f, 175, 244, 255, ripA);
            }
        }

        // Delicate chubby 5-pt pastel stars & glossy water bubbles floating gently off the musical staff
        for (int s = 0; s < 4; s++) {
            double ang = timeSec * 1.15 + s * (Math.PI * 0.5) + 0.4;
            double sx = cx + Math.cos(ang) * (radius + 0.08);
            double sy = cy + 0.18 + ((timeSec * 0.55 + s * 0.25) % 0.62);
            double sz = cz + Math.sin(ang) * (radius + 0.08);
            int[] pc = BARBARA_PASTELS[(s + 1) % BARBARA_PASTELS.length];
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                    sx, sy, sz, 0.11f, pc[0], pc[1], pc[2], (int) (alpha * 0.85f));
        }
    }

    /**
     * Barbara Normal Attacks N1-N4 (Barbara Dark.mp4 0:00.6-0:04.8):
     * - Translucent water ripple orb + mini 5-pt pastel stars at Barbara's hand
     * - N1-N3: Spiky Nano Banana cobalt-aqua water-crown impact + chubby 5-pt pastel stars & bubbles
     * - N4: TWIN flying convex-rounded iridescent Nano Banana pentagrams -> huge water-crown detonation + 26 pastel 5-pt stars!
     */
    private static void renderBarbaraNaSplash(PoseStack poseStack, SubmitNodeCollector collector,
                                              CameraRenderState camera, Vec3 camPos,
                                              ClientGenshinState.ActiveSkillVfx vfx,
                                              float t, float easeOut, float fade, int alpha) {
        int step = vfx.variant & 3;
        double fx = Math.sin(vfx.yawRad), fz = Math.cos(vfx.yawRad);
        double hx = vfx.x - fx * (step == 3 ? 1.80 : 1.30);
        double hz = vfx.z - fz * (step == 3 ? 1.80 : 1.30);

        // 1. Hand-origin translucent water orb & mini 5-pt pastel star puff (Barbara Dark.mp4 0:01.000, 0:02.833)
        if (t < 0.56f) {
            float handEnv = 1.0f - (t / 0.56f);
            int ha = Math.max(0, Math.min(255, (int) (handEnv * 225)));
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                    hx, vfx.y + 0.08, hz, 0.28f + (1.0f - handEnv) * 0.14f, 185, 245, 255, ha);
            for (int hs = 0; hs < 3; hs++) {
                double ang = hs * 2.09 + step * 1.1 + t * 2.4;
                int[] pc = BARBARA_PASTELS[(hs + step) % BARBARA_PASTELS.length];
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                        hx + Math.cos(ang) * (0.22 + (1.0 - handEnv) * 0.28),
                        vfx.y + 0.05 + (hs - 1) * 0.14 + t * 0.25,
                        hz + Math.sin(ang) * (0.22 + (1.0 - handEnv) * 0.28),
                        0.11f * handEnv + 0.03f, pc[0], pc[1], pc[2], ha);
            }
        }

        if (step == 3) {
            // === N4: TWIN FLYING IRIDESCENT CURVED PENTAGRAMS -> WATER-CROWN & 26-STAR CONFETTI DETONATION! ===
            if (t < 0.52f) {
                float flyT = Math.min(1.0f, t / 0.44f);
                float flyEase = 1.0f - (1.0f - flyT) * (1.0f - flyT);
                int sigA = Math.max(0, Math.min(255, (int) ((t < 0.42f ? 1.0f : (0.52f - t) / 0.10f) * 255)));
                // Iridescent shift during flight: mint-aqua -> ice-cyan -> periwinkle-violet (0:01.833 -> 0:04.167!)
                int sr = (int) (165 + flyT * 65);
                int sg = (int) (255 - flyT * 45);
                int sb = 255;

                // Smaller pentagram hovering right at Barbara's hands
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_STAR_SIGIL_TEX,
                        hx + fx * 0.35, vfx.y + 0.06, hz + fz * 0.35,
                        0.48f + flyEase * 0.16f, 170, 252, 255, (int) (sigA * 0.85f));
                // Main larger pentagram flying forward to target!
                double px = hx + (vfx.x - hx) * (0.22 + flyEase * 0.78);
                double pz = hz + (vfx.z - hz) * (0.22 + flyEase * 0.78);
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_STAR_SIGIL_TEX,
                        px, vfx.y + 0.12, pz,
                        0.68f + flyEase * 0.52f, sr, sg, sb, sigA);
            }

            // Impact Detonation (t = 0.40 -> 1.00): huge spiky Nano Banana water-crown + 26 chubby 5-pt pastel stars!
            if (t >= 0.38f) {
                float bt = (t - 0.38f) / 0.62f;
                float bEase = 1.0f - (1.0f - bt) * (1.0f - bt);
                int ba = Math.max(0, Math.min(255, (int) ((1.0f - bt) * 255)));
                if (bt < 0.55f) {
                    float spA = 1.0f - (bt / 0.55f);
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_WATER_SPLASH_TEX,
                            vfx.x, vfx.y + 0.10, vfx.z, vfx.radius * (0.55f + (bt / 0.55f) * 0.55f),
                            235, 250, 255, (int) (spA * 255));
                }
                float spread = vfx.radius * (0.32f + bEase * 1.08f);
                for (int i = 0; i < 24; i++) {
                    double ang = (Math.PI * 2.0 * i) / 24.0 + (i % 3) * 0.35 + bt * 0.55;
                    double elev = ((i % 5) - 2) * 0.28 + Math.sin(i * 1.7) * 0.18;
                    double dist = spread * (0.35 + (i % 4) * 0.22);
                    int[] pc = BARBARA_PASTELS[i % BARBARA_PASTELS.length];
                    float szStar = (0.14f + (i % 3) * 0.045f) * (1.0f - bt * 0.38f);
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                            vfx.x + Math.cos(ang) * dist, vfx.y + elev * dist + bt * 0.42, vfx.z + Math.sin(ang) * dist,
                            szStar, pc[0], pc[1], pc[2], ba);
                }
                for (int b = 0; b < 7; b++) {
                    double ang = (Math.PI * 2.0 * b) / 7.0 + 0.4;
                    double dist = spread * (0.38 + (b % 2) * 0.34);
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                            vfx.x + Math.cos(ang) * dist, vfx.y + bt * 0.62 + (b % 3) * 0.18, vfx.z + Math.sin(ang) * dist,
                            0.18f + (b % 2) * 0.06f, 230, 250, 255, ba);
                }
            }
            return;
        }

        // === N1 / N2 / N3: SPIKY NANO BANANA WATER-CROWN BURST + CHUBBY 5-PT PASTEL STARS & BUBBLES ===
        float spread = vfx.radius * (0.32f + easeOut * 0.90f);
        if (t < 0.56f) {
            float spT = t / 0.56f;
            int spA = Math.max(0, Math.min(255, (int) ((1.0f - spT * spT) * 255)));
            float spSize = vfx.radius * (step == 2 ? 0.85f : 0.68f) * (0.58f + spT * 0.52f);
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_WATER_SPLASH_TEX,
                    vfx.x, vfx.y + 0.06, vfx.z, spSize, 240, 252, 255, spA);
        }
        if (step == 2) {
            // N3: Twin swirling crossed water-streak rings (Barbara Dark.mp4 0:01.000)
            renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, spread * 0.84f, 0.16f, 18, t * 5.2f, 115, 238, 255, alpha);
            renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.24, vfx.z, spread * 0.60f, 0.13f, 16, -t * 6.0f, 210, 250, 255, (int) (alpha * 0.90f));
        }

        int starCount = (step == 2) ? 14 : 10;
        for (int i = 0; i < starCount; i++) {
            double ang = (Math.PI * 2.0 * i) / starCount + step * 0.9 + t * 0.65;
            double elev = ((i % 3) - 1) * 0.42 + Math.sin(i * 2.3) * 0.22;
            double dist = spread * (0.40 + (i % 4) * 0.20);
            int[] pc = BARBARA_PASTELS[(i + step) % BARBARA_PASTELS.length];
            float szStar = (0.14f + (i % 2) * 0.04f) * (1.0f - t * 0.35f);
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                    vfx.x + Math.cos(ang) * dist, vfx.y + elev * dist + t * 0.34, vfx.z + Math.sin(ang) * dist,
                    szStar, pc[0], pc[1], pc[2], alpha);
        }
        for (int b = 0; b < 4; b++) {
            double ang = (Math.PI * 2.0 * b) / 4.0 + 0.55 + step * 1.3;
            double dist = spread * (0.42 + (b % 2) * 0.32);
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                    vfx.x + Math.cos(ang) * dist, vfx.y - 0.08 + t * 0.58 + (b % 2) * 0.18, vfx.z + Math.sin(ang) * dist,
                    0.15f * (0.85f + t * 0.30f), 225, 250, 255, alpha);
        }
    }

    /** Barbara Charged Attack (0:16.0-0:17.5): HUGE 5-Band Pastel Rainbow Arch + Water Fountain Geyser + Musical Circle + Pastel Stars & Bubbles! */
    private static void renderBarbaraChargedRainbow(PoseStack poseStack, SubmitNodeCollector collector,
                                                    CameraRenderState camera, Vec3 camPos,
                                                    ClientGenshinState.ActiveSkillVfx vfx,
                                                    float t, float easeOut, float fade, int alpha) {
        float rad = vfx.radius * (0.55f + easeOut * 0.55f);
        float hCol = 3.4f * (0.45f + easeOut * 0.65f);

        // 1. Ground aqua ripple & ornate circle wave
        renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_BURST_MANDALA_TEX,
                vfx.x, vfx.y + 0.04, vfx.z, rad * 0.92f, t * 1.4f, 145, 238, 255, (int) (alpha * 0.85f));
        renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.12, vfx.z, rad * 1.05f, 0.34f * fade + 0.10f, 22, t * 3.0f, 165, 244, 255, alpha);

        // 2. Surging vertical Hydro water fountain column + foamy splash crown
        renderVerticalCylinderWall(poseStack, collector, camPos, vfx.x, vfx.y, vfx.z, rad * 0.34f * (1.0f - 0.25f * t), hCol, 16, 120, 235, 255, (int) (alpha * 0.80f));
        renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + hCol * 0.58f, vfx.z, rad * 0.68f, 0.26f, 16, -t * 3.8f, 220, 252, 255, (int) (alpha * 0.88f));

        // 3. HUGE ICONIC PASTEL RAINBOW ARCH spanning right over the geyser (5 luminous curved bands!)
        double rx = Math.cos(vfx.yawRad);
        double rz = -Math.sin(vfx.yawRad);
        float archW = vfx.radius * (0.85f + easeOut * 0.42f);
        float archH = 2.65f * (0.55f + easeOut * 0.52f);
        int[][] rainbowCols = {
                {255, 145, 195}, // Pastel Rose-Pink (outer)
                {255, 228, 130}, // Warm Gold-Yellow
                {145, 255, 195}, // Mint Green
                {110, 232, 255}, // Aqua Cyan
                {185, 160, 255}  // Periwinkle Lavender (inner)
        };
        poseStack.pushPose();
        poseStack.translate(vfx.x - camPos.x, vfx.y - camPos.y + 0.20, vfx.z - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
            int segs = 22;
            for (int b = 0; b < rainbowCols.length; b++) {
                float rOuter = 1.0f - b * 0.085f;
                float rInner = rOuter - 0.092f;
                int cr = rainbowCols[b][0], cg = rainbowCols[b][1], cb = rainbowCols[b][2];
                for (int i = 0; i < segs; i++) {
                    float u0 = (float) i / segs;
                    float u1 = (float) (i + 1) / segs;
                    float a0 = u0 * (float) Math.PI;
                    float a1 = u1 * (float) Math.PI;
                    int segA = (int) (alpha * Math.sin(Math.PI * ((u0 + u1) * 0.5)) * 0.92f);
                    if (segA <= 5) continue;
                    float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                    float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                    emitDoubleSidedQuad(vc, pose,
                            (float) (rx * c0 * archW * rInner), s0 * archH * rInner, (float) (rz * c0 * archW * rInner),
                            (float) (rx * c0 * archW * rOuter), s0 * archH * rOuter, (float) (rz * c0 * archW * rOuter),
                            (float) (rx * c1 * archW * rOuter), s1 * archH * rOuter, (float) (rz * c1 * archW * rOuter),
                            (float) (rx * c1 * archW * rInner), s1 * archH * rInner, (float) (rz * c1 * archW * rInner),
                            cr, cg, cb, segA);
                }
            }
        });
        poseStack.popPose();

        // 4. Sparkling pastel stars & big glossy bubbles bursting upward around the rainbow!
        for (int i = 0; i < 12; i++) {
            double ang = (Math.PI * 2.0 * i) / 12.0 + t * 1.1;
            double dist = rad * (0.45 + (i % 3) * 0.25);
            double sx = vfx.x + Math.cos(ang) * dist;
            double sy = vfx.y + 0.4 + easeOut * (1.2 + (i % 4) * 0.55);
            double sz = vfx.z + Math.sin(ang) * dist;
            int[] pc = BARBARA_PASTELS[i % BARBARA_PASTELS.length];
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                    sx, sy, sz, 0.24f * (1.0f - t * 0.28f), pc[0], pc[1], pc[2], alpha);
        }
        for (int b = 0; b < 8; b++) {
            double ang = (Math.PI * 2.0 * b) / 8.0 + 0.35;
            double dist = rad * (0.35 + (b % 2) * 0.40);
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                    vfx.x + Math.cos(ang) * dist, vfx.y + 0.35 + easeOut * (1.6 + (b % 3) * 0.45), vfx.z + Math.sin(ang) * dist,
                    0.26f, 210, 248, 255, alpha);
        }
    }

    /**
     * Barbara Skill E Cast Intro (Barbara Dark.mp4 0:12.3-0:14.0):
     * - Phase 1 (t = 0.00..0.72): 3 sleek Nano Banana orbiting liquid Hydro crescents + popping glossy bubbles & mini ripples!
     * - Phase 2 (t = 0.65..1.00): Crescents fuse into a swirling continuous turquoise-white liquid ring before Melody Loop blooms!
     */
    private static void renderBarbaraSkillBurst(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                ClientGenshinState.ActiveSkillVfx vfx,
                                                float t, float easeOut, float fade, int alpha) {
        float orbR = vfx.radius * (0.72f + Math.min(1.0f, t / 0.25f) * 0.28f);

        // PHASE 1 (t = 0.00..0.74): 3 glossy Nano Banana liquid water crescents whipping 120° apart around Barbara!
        if (t < 0.76f) {
            float p1Fade = t > 0.62f ? Math.max(0.0f, (0.76f - t) / 0.14f) : Math.min(1.0f, t / 0.08f);
            int cA = Math.max(0, Math.min(255, (int) (p1Fade * 245)));
            if (cA > 5) {
                double baseSpin = t * 11.2;
                poseStack.pushPose();
                poseStack.translate(vfx.x - camPos.x, vfx.y - camPos.y, vfx.z - camPos.z);
                collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BARBARA_WATER_CRESCENT_TEX), (pose, vc) -> {
                    for (int i = 0; i < 3; i++) {
                        double ang = baseSpin + i * (Math.PI * 2.0 / 3.0);
                        // Tangential arc ribbon quad (2:1 aspect, tilted slightly outward for crisp side + top readability!)
                        double aTail = ang - 0.56;
                        double aHead = ang + 0.56;
                        float rIn = orbR - 0.24f, rOut = orbR + 0.24f;
                        float yLow = -0.14f + (float) Math.sin(ang * 2.0) * 0.08f;
                        float yHigh = 0.22f + (float) Math.sin(ang * 2.0) * 0.08f;
                        float xT0 = (float) Math.cos(aTail) * rIn, zT0 = (float) Math.sin(aTail) * rIn;
                        float xH0 = (float) Math.cos(aHead) * rIn, zH0 = (float) Math.sin(aHead) * rIn;
                        float xH1 = (float) Math.cos(aHead) * rOut, zH1 = (float) Math.sin(aHead) * rOut;
                        float xT1 = (float) Math.cos(aTail) * rOut, zT1 = (float) Math.sin(aTail) * rOut;
                        // Top face (u=0 tail -> u=1 plump leading head)
                        vc.addVertex(pose, xT0, yLow,  zT0).setColor(235, 250, 255, cA).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, xH0, yLow,  zH0).setColor(235, 250, 255, cA).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, xH1, yHigh, zH1).setColor(235, 250, 255, cA).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(pose, xT1, yHigh, zT1).setColor(235, 250, 255, cA).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                        // Underside (double-sided)
                        vc.addVertex(pose, xT1, yHigh, zT1).setColor(235, 250, 255, cA).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                        vc.addVertex(pose, xH1, yHigh, zH1).setColor(235, 250, 255, cA).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                        vc.addVertex(pose, xH0, yLow,  zH0).setColor(235, 250, 255, cA).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                        vc.addVertex(pose, xT0, yLow,  zT0).setColor(235, 250, 255, cA).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                    }
                });
                poseStack.popPose();
            }

            // Popping glossy bubbles + mini water-ring pops around the 3 arcs (Barbara Dark.mp4 0:12.500-0:12.667)
            if (t >= 0.08f && t <= 0.45f) {
                float popT = (t - 0.08f) / 0.37f;
                int popA = Math.max(0, Math.min(255, (int) ((1.0f - popT) * 235)));
                for (int b = 0; b < 6; b++) {
                    double ang = b * (Math.PI / 3.0) + t * 5.2;
                    double bx = vfx.x + Math.cos(ang) * (orbR * (0.92 + popT * 0.28));
                    double bz = vfx.z + Math.sin(ang) * (orbR * (0.92 + popT * 0.28));
                    double by = vfx.y + ((b % 3) - 1) * 0.25 + popT * 0.30;
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                            bx, by, bz, 0.26f * (0.75f + 0.35f * (1.0f - popT)), 230, 250, 255, popA);
                    if (b % 2 == 0) {
                        renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_PUDDLE_RIPPLE_TEX,
                                bx, by - 0.15, bz, 0.22f + popT * 0.38f, popT * 1.5f, 175, 245, 255, (int) (popA * 0.80f));
                    }
                }
            }
        }

        // PHASE 2 (t = 0.62..1.00): 3 crescents fuse into a continuous turbulent liquid water ring around her waist (0:13.667-0:13.833)!
        if (t >= 0.60f) {
            float p2 = (t - 0.60f) / 0.40f;
            float ringEnv = p2 < 0.35f ? (p2 / 0.35f) : Math.max(0.0f, (1.0f - p2) / 0.65f);
            int rA = Math.max(0, Math.min(255, (int) (ringEnv * 245)));
            if (rA > 5) {
                renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_PUDDLE_RIPPLE_TEX,
                        vfx.x, vfx.y + 0.04, vfx.z, orbR * (0.96f + p2 * 0.12f), t * 5.5f, 195, 248, 255, rA);
                renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.06, vfx.z,
                        orbR * 0.98f, 0.24f, 28, t * 7.5f, 130, 238, 255, (int) (rA * 0.85f));
                for (int b = 0; b < 8; b++) {
                    double ang = b * (Math.PI * 0.25) - t * 4.2;
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                            vfx.x + Math.cos(ang) * orbR, vfx.y + 0.08 + Math.sin(b * 2.1) * 0.22, vfx.z + Math.sin(ang) * orbR,
                            0.18f, 230, 250, 255, rA);
                }
            }
        }

        // Vibrant chubby 5-pt pastel confetti stars trailing throughout the spin!
        for (int s = 0; s < 14; s++) {
            double ang = (Math.PI * 2.0 * s) / 14.0 + t * 4.8;
            double dist = orbR * (0.85 + (s % 3) * 0.18);
            int[] pc = BARBARA_PASTELS[s % BARBARA_PASTELS.length];
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                    vfx.x + Math.cos(ang) * dist, vfx.y + Math.sin(s * 1.9 + t * 5.0) * 0.42 + easeOut * 0.25, vfx.z + Math.sin(ang) * dist,
                    0.15f + (s % 2) * 0.04f, pc[0], pc[1], pc[2], alpha);
        }
    }

    /** Nilou Burst — Dance of Abzendegi (Recorded With Enemy.mp4 0:24): Colossal Nano Banana blooming Hydro Lotus explosion! */
    private static void renderNilouLotusBurst(PoseStack poseStack, SubmitNodeCollector collector,
                                              CameraRenderState camera, Vec3 camPos,
                                              ClientGenshinState.ActiveSkillVfx vfx,
                                              float t, float easeOut, float fade, int alpha) {
        float rad = vfx.radius * (0.36f + easeOut * 0.72f);
        // 1. Massive blooming Nano Banana water lotus expanding across the floor!
        renderTexturedGroundDisc(poseStack, collector, camPos, NILOU_LOTUS_BURST_TEX,
                vfx.x, vfx.y + 0.05, vfx.z, rad, t * 0.75f, 240, 252, 255, alpha);
        // 2. Radiant upright blooming lotus centerpiece bursting outward!
        renderBillboardSprite(poseStack, collector, camera, camPos, NILOU_LOTUS_BURST_TEX,
                vfx.x, vfx.y + 1.35 + easeOut * 0.85, vfx.z, rad * 0.56f, 245, 253, 255, (int) (alpha * 0.92f));
        // 3. Expanding concentric water shockwave ripple + glossy Hydro droplets!
        renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_PUDDLE_RIPPLE_TEX,
                vfx.x, vfx.y + 0.09, vfx.z, rad * (0.85f + t * 0.35f), -t * 1.4f, 155, 242, 255, (int) (alpha * 0.88f));
        for (int b = 0; b < 10; b++) {
            double ang = (Math.PI * 2.0 * b) / 10.0 + t * 1.1;
            double dist = rad * (0.45 + (b % 3) * 0.20);
            renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                    vfx.x + Math.cos(ang) * dist, vfx.y + 0.5 + easeOut * (1.8 + (b % 3) * 0.55), vfx.z + Math.sin(ang) * dist,
                    0.24f, 215, 250, 255, alpha);
        }
    }

    /** Barbara Burst — Shining Miracle ♪ (0:13.0 -> 0:15.5): 4 Cyan Megaphone Crystals + Musical Ribbons -> 14 Spotlight Beams + Ornate Water Mandala + Giant Pastel Stars! */
    private static void renderBarbaraBurstStage(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                ClientGenshinState.ActiveSkillVfx vfx, float t) {
        float fadeOut = t > 0.72f ? Math.max(0.0f, (1.0f - t) / 0.28f) : 1.0f;
        float timeSec = t * 2.45f;

        // PHASE A (0:13.0-0:13.8): 4 glowing cyan floating note/megaphone crystals & sweeping musical ribbons flanking Barbara!
        if (t < 0.65f) {
            float phA = t < 0.48f ? Math.min(1.0f, t / 0.12f) : Math.max(0.0f, (0.65f - t) / 0.17f);
            int aA = Math.max(0, Math.min(255, (int) (phA * 235)));
            if (aA > 5) {
                for (int c = 0; c < 4; c++) {
                    double ang = vfx.yawRad + (c < 2 ? -1.15 : 1.15) + (c % 2 == 0 ? -0.35 : 0.35) + t * 0.8;
                    double rad = 1.65 + (c % 2) * 0.55;
                    double cy = vfx.y + 1.15 + (c % 2) * 0.52 + Math.sin(timeSec * 4.5 + c) * 0.14;
                    double cx = vfx.x + Math.cos(ang) * rad;
                    double cz = vfx.z + Math.sin(ang) * rad;
                    renderBillboardGlow(poseStack, collector, camera, camPos, cx, cy, cz, 0.52f, 125, 240, 255, aA);
                    renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_MUSIC_NOTE_TEX,
                            cx, cy, cz, 0.36f, 210, 252, 255, aA);
                }
            }
        }

        // PHASE B (0:13.8-0:15.5): Ornate rotating Water Mandala Stage Floor + 14 Golden-Cyan Spotlight Beams + Giant Pastel Star Explosion!
        float stageIn = Math.max(0.0f, Math.min(1.0f, (t - 0.18f) / 0.24f));
        float stageEase = 1.0f - (1.0f - stageIn) * (1.0f - stageIn);
        int stageAlpha = Math.max(0, Math.min(255, (int) (stageEase * fadeOut * 235)));
        if (stageAlpha > 5) {
            float stageRad = vfx.radius * (0.42f + stageEase * 0.62f);
            // Ornate glowing aqua-white Barbara water mandala floor!
            renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_BURST_MANDALA_TEX,
                    vfx.x, vfx.y + 0.05, vfx.z, stageRad, t * 0.85f, 185, 248, 255, stageAlpha);
            // Expanding bright outer shockwave ripple ring
            renderHorizontalRing(poseStack, collector, camPos, vfx.x, vfx.y + 0.10, vfx.z,
                    stageRad * (1.02f + t * 0.12f), 0.38f, 32, -t * 1.6f, 145, 240, 255, (int) (stageAlpha * 0.85f));
        }

        // 14 tall angled golden-cyan vertical spotlight rays raining down around the stage (0:14.0-0:14.8)!
        if (t >= 0.36f && t <= 0.92f) {
            float rayEnv = t < 0.52f ? (t - 0.36f) / 0.16f : Math.max(0.0f, (0.92f - t) / 0.40f);
            int rayAlpha = Math.max(0, Math.min(255, (int) (rayEnv * 195)));
            if (rayAlpha > 5) {
                poseStack.pushPose();
                poseStack.translate(vfx.x - camPos.x, vfx.y - camPos.y, vfx.z - camPos.z);
                collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
                    int beams = 14;
                    float ringR = vfx.radius * 0.72f;
                    for (int i = 0; i < beams; i++) {
                        double ang = (Math.PI * 2.0 * i) / beams + 0.2;
                        float bx = (float) Math.cos(ang) * ringR;
                        float bz = (float) Math.sin(ang) * ringR;
                        float tx = (float) Math.cos(ang) * (ringR * 1.18f);
                        float tz = (float) Math.sin(ang) * (ringR * 1.18f);
                        float px = (float) -Math.sin(ang) * 0.14f;
                        float pz = (float) Math.cos(ang) * 0.14f;
                        int rr = (i % 2 == 0) ? 255 : 155;
                        int rg = (i % 2 == 0) ? 250 : 245;
                        int rb = (i % 2 == 0) ? 200 : 255;
                        emitDoubleSidedQuad(vc, pose,
                                bx - px, 0.15f, bz - pz, bx + px, 0.15f, bz + pz,
                                tx + px * 1.6f, 6.8f, tz + pz * 1.6f, tx - px * 1.6f, 6.8f, tz - pz * 1.6f,
                                rr, rg, rb, rayAlpha);
                    }
                });
                poseStack.popPose();
            }
        }

        // Joyful explosion of 18 giant pastel stars (pink, yellow, mint, cyan, lavender) & glossy bubbles!
        float burstP = Math.max(0.0f, Math.min(1.0f, (t - 0.34f) / 0.66f));
        if (burstP > 0.01f) {
            int starA = Math.max(0, Math.min(255, (int) ((1.0f - burstP) * 245)));
            float sp = vfx.radius * (0.28f + burstP * 0.92f);
            for (int i = 0; i < 18; i++) {
                double ang = (Math.PI * 2.0 * i) / 18.0 + burstP * 0.65;
                double dist = sp * (0.42 + (i % 3) * 0.28);
                double sy = vfx.y + 0.45 + burstP * (1.8 + (i % 4) * 0.65);
                int[] pc = BARBARA_PASTELS[i % BARBARA_PASTELS.length];
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_PASTEL_STAR_TEX,
                        vfx.x + Math.cos(ang) * dist, sy, vfx.z + Math.sin(ang) * dist,
                        0.32f * (0.75f + 0.35f * (1.0f - burstP)), pc[0], pc[1], pc[2], starA);
            }
            for (int b = 0; b < 8; b++) {
                double ang = (Math.PI * 2.0 * b) / 8.0 - burstP * 0.8;
                double dist = sp * 0.72;
                renderBillboardSprite(poseStack, collector, camera, camPos, BARBARA_BUBBLE_TEX,
                        vfx.x + Math.cos(ang) * dist, vfx.y + 0.6 + burstP * 2.2, vfx.z + Math.sin(ang) * dist,
                        0.30f, 215, 248, 255, starA);
            }
        }
    }

    /** Renders a crisp full-UV camera-facing emissive sprite texture (pastel stars, bubbles, musical notes, Star Pentagram). */
    private static void renderBillboardSprite(PoseStack poseStack, SubmitNodeCollector collector,
                                              CameraRenderState camera, Vec3 camPos, Identifier texId,
                                              double x, double y, double z, float halfSize,
                                              int r, int g, int b, int alpha) {
        if (alpha <= 4 || halfSize <= 0.005f) return;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(texId), (pose, vc) -> {
            vc.addVertex(pose, -halfSize, -halfSize, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose,  halfSize, -halfSize, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose,  halfSize,  halfSize, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose, -halfSize,  halfSize, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
        });
        poseStack.popPose();
    }

    /** Renders a full-UV horizontal ground mandala/sigil disc rotating smoothly around Y. */
    private static void renderTexturedGroundDisc(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                 Identifier texId, double x, double y, double z,
                                                 float radius, float rotY, int r, int g, int b, int alpha) {
        if (alpha <= 4 || radius <= 0.05f) return;
        float c = (float) Math.cos(rotY), s = (float) Math.sin(rotY);
        float x0 = (-radius) * c - (-radius) * s, z0 = (-radius) * s + (-radius) * c;
        float x1 = ( radius) * c - (-radius) * s, z1 = ( radius) * s + (-radius) * c;
        float x2 = ( radius) * c - ( radius) * s, z2 = ( radius) * s + ( radius) * c;
        float x3 = (-radius) * c - ( radius) * s, z3 = (-radius) * s + ( radius) * c;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(texId), (pose, vc) -> {
            vc.addVertex(pose, x0, 0f, z0).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, x1, 0f, z1).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, x2, 0f, z2).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, x3, 0f, z3).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });
        poseStack.popPose();
    }

    /** Persistent Nilou Tranquility Aura: ornate Nano Banana cerulean-gold lotus water pool + expanding ripples! */
    private static void renderNilouWaterPool(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double cx, double cy, double cz, float radius, float timeSec, float fade) {
        int aPool = Math.max(0, Math.min(255, (int) (fade * 228)));
        if (aPool <= 5) return;
        renderTexturedGroundDisc(poseStack, collector, camPos, NILOU_WATER_POOL_TEX,
                cx, cy + 0.02, cz, radius * 1.08f, timeSec * 0.24f, 245, 253, 255, aPool);
        // 2 animated outward-expanding Nano Banana concentric water ripple rings
        for (int rIdx = 0; rIdx < 2; rIdx++) {
            float cyc = (timeSec * 0.58f + rIdx * 0.5f) % 1.0f;
            float rRad = radius * (0.28f + cyc * 0.68f);
            int rAlpha = (int) (aPool * (1.0f - cyc) * 0.72f);
            renderTexturedGroundDisc(poseStack, collector, camPos, BARBARA_PUDDLE_RIPPLE_TEX,
                    cx, cy + 0.05, cz, rRad, -timeSec * 0.45f, 185, 248, 255, rAlpha);
        }
    }

    /** Persistent Lauma Frostgrove Sanctuary: Blender 5.2 rotating jade-emerald & 8-silver-crescent-moon domain floor ring! */
    private static void renderLaumaSanctuaryRing(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                 double cx, double cy, double cz, float radius, float timeSec, float fade) {
        int aRing = Math.max(0, Math.min(255, (int) (fade * 232)));
        if (aRing <= 5) return;
        renderTexturedGroundDisc(poseStack, collector, camPos, LAUMA_SANCTUARY_RING_TEX,
                cx, cy + 0.04, cz, radius * 1.06f, timeSec * 0.22f, 235, 255, 248, aRing);
        // Subtle outer expanding lunar mist shimmer ring
        float cyc = (timeSec * 0.50f) % 1.0f;
        renderHorizontalRing(poseStack, collector, camPos, cx, cy + 0.07, cz,
                radius * (0.45f + cyc * 0.62f), 0.16f, 24, -timeSec * 0.7f, 155, 255, 222, (int) (aRing * (1.0f - cyc) * 0.65f));
    }

    /** Lauma Spirit Envoy Morph: Blender 5.2 glowing translucent leaping spectral Stag + flanking deer spirit wisps! */
    private static void renderLaumaStagMorph(PoseStack poseStack, SubmitNodeCollector collector,
                                             CameraRenderState camera, Vec3 camPos,
                                             double cx, double cy, double cz, float yawRad, float timeSec) {
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        double rx = Math.cos(yawRad), rz = -Math.sin(yawRad);
        float bob = (float) Math.sin(timeSec * 8.0f) * 0.10f;

        // Rotating mini lunar circle beneath bounding hooves
        renderTexturedGroundDisc(poseStack, collector, camPos, LAUMA_SANCTUARY_RING_TEX,
                cx, cy + 0.05, cz, 1.55f, timeSec * 1.6f, 215, 255, 242, 205);

        // Main bounding translucent Blender 5.2 Spectral Stag aligned cleanly along Lauma's facing direction!
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y + 1.38 + bob, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(LAUMA_SPECTRAL_STAG_TEX), (pose, vc) -> {
            float halfL = 1.48f;
            float halfH = 1.42f;
            float x0 = (float) (-fx * halfL), z0 = (float) (-fz * halfL);
            float x1 = (float) ( fx * halfL), z1 = (float) ( fz * halfL);
            // Crossed pair of vertical facing-aligned stag silhouettes (reads crisply from both side & 3/4 rear camera!)
            for (float offset : new float[]{-0.18f, 0.18f}) {
                float ox = (float) (rx * offset), oz = (float) (rz * offset);
                vc.addVertex(pose, x0 + ox, -halfH, z0 + oz).setColor(230, 255, 248, 225).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) rx, 0f, (float) rz);
                vc.addVertex(pose, x1 + ox, -halfH, z1 + oz).setColor(230, 255, 248, 225).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) rx, 0f, (float) rz);
                vc.addVertex(pose, x1 + ox,  halfH, z1 + oz).setColor(230, 255, 248, 225).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) rx, 0f, (float) rz);
                vc.addVertex(pose, x0 + ox,  halfH, z0 + oz).setColor(230, 255, 248, 225).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) rx, 0f, (float) rz);

                vc.addVertex(pose, x0 + ox,  halfH, z0 + oz).setColor(230, 255, 248, 225).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -rx, 0f, (float) -rz);
                vc.addVertex(pose, x1 + ox,  halfH, z1 + oz).setColor(230, 255, 248, 225).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -rx, 0f, (float) -rz);
                vc.addVertex(pose, x1 + ox, -halfH, z1 + oz).setColor(230, 255, 248, 225).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -rx, 0f, (float) -rz);
                vc.addVertex(pose, x0 + ox, -halfH, z0 + oz).setColor(230, 255, 248, 225).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -rx, 0f, (float) -rz);
            }
        });
        poseStack.popPose();

        // 2 leaping ethereal emerald-mint deer spirit wisps flanking Lauma (Reference.mp4 02:00-02:02)!
        for (float side : new float[]{-1.85f, 1.85f}) {
            float leap = (float) Math.abs(Math.sin(timeSec * 3.8f + (side > 0 ? 1.5f : 0f))) * 0.65f;
            double sx = cx + rx * side - fx * 0.65;
            double sy = cy + 1.15 + leap;
            double sz = cz + rz * side - fz * 0.65;
            renderBillboardSprite(poseStack, collector, camera, camPos, LAUMA_SPECTRAL_STAG_TEX,
                    sx, sy, sz, 0.92f, 210, 255, 240, 195);
        }
    }

    /** Towering Blender 5.2 Sacred Moon-Antler Archway + blazing Crescent Moon rising behind Lauma during Burst! */
    private static void renderLaumaMoonAntlerArch(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float yawRad,
                                                  float radius, float t, int alpha) {
        float grow = Math.min(1.0f, t * 3.4f);
        float ease = 1.0f - (1.0f - grow) * (1.0f - grow);
        float scale = 0.58f + ease * 0.52f;
        double fx = Math.sin(yawRad), fz = Math.cos(yawRad);
        double rx = Math.cos(yawRad), rz = -Math.sin(yawRad);
        double bx = cx - fx * 1.45, bz = cz - fz * 1.45;

        // Rotating Blender 5.2 lunar floor ring beneath Lauma!
        renderTexturedGroundDisc(poseStack, collector, camPos, LAUMA_SANCTUARY_RING_TEX,
                cx, cy + 0.06, cz, radius * (0.45f + ease * 0.55f), t * 0.8f, 235, 255, 246, alpha);

        // Colossal upright Sacred Stag Antler Archway cradling the Crescent Moon (8.6 blocks tall!)
        float halfW = 4.35f * scale;
        float fullH = 8.60f * scale;
        poseStack.pushPose();
        poseStack.translate(bx - camPos.x, cy - camPos.y, bz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(LAUMA_MOON_ANTLER_ARCH_TEX), (pose, vc) -> {
            float x0 = (float) (-rx * halfW), z0 = (float) (-rz * halfW);
            float x1 = (float) ( rx * halfW), z1 = (float) ( rz * halfW);
            vc.addVertex(pose, x0, 0.05f, z0).setColor(235, 255, 248, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) fx, 0f, (float) fz);
            vc.addVertex(pose, x1, 0.05f, z1).setColor(235, 255, 248, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) fx, 0f, (float) fz);
            vc.addVertex(pose, x1, fullH, z1).setColor(235, 255, 248, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) fx, 0f, (float) fz);
            vc.addVertex(pose, x0, fullH, z0).setColor(235, 255, 248, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) fx, 0f, (float) fz);

            vc.addVertex(pose, x0, fullH, z0).setColor(235, 255, 248, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0f, (float) -fz);
            vc.addVertex(pose, x1, fullH, z1).setColor(235, 255, 248, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0f, (float) -fz);
            vc.addVertex(pose, x1, 0.05f, z1).setColor(235, 255, 248, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0f, (float) -fz);
            vc.addVertex(pose, x0, 0.05f, z0).setColor(235, 255, 248, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, (float) -fx, 0f, (float) -fz);
        });
        poseStack.popPose();
    }

    /** Renders a textured sweeping Blender 5.2 curved crescent slash wave (Nilou Hydro waves & Lauma Lunar crescents!). */
    private static void renderTexturedSlashArc(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                               Identifier texId, double cx, double cy, double cz,
                                               float yawRad, float pitchRad, float radius, float tilt, float t,
                                               int r, int g, int b, int alpha) {
        if (alpha <= 4 || radius <= 0.1f) return;
        float sweepYaw = yawRad + (t - 0.5f) * 1.15f;
        double fx = Math.sin(sweepYaw), fz = Math.cos(sweepYaw);
        double rx = Math.cos(sweepYaw), rz = -Math.sin(sweepYaw);
        float halfW = radius * 0.92f;
        float depth = radius * 0.62f;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(texId), (pose, vc) -> {
            // Sweeping tilted horizontal crescent wave quad (2:1 aspect matching 512x256 texture!)
            float lx0 = (float) (-rx * halfW - fx * depth * 0.35f), lz0 = (float) (-rz * halfW - fz * depth * 0.35f);
            float rx0 = (float) ( rx * halfW - fx * depth * 0.35f), rz0 = (float) ( rz * halfW - fz * depth * 0.35f);
            float rx1 = (float) ( rx * halfW + fx * depth * 0.65f), rz1 = (float) ( rz * halfW + fz * depth * 0.65f);
            float lx1 = (float) (-rx * halfW + fx * depth * 0.65f), lz1 = (float) (-rz * halfW + fz * depth * 0.65f);
            float yL = -tilt * halfW, yR = tilt * halfW;
            // Top face
            vc.addVertex(pose, lx0, yL, lz0).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, rx0, yR, rz0).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, rx1, yR + 0.16f, rz1).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, lx1, yL + 0.16f, lz1).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            // Underside (double-sided)
            vc.addVertex(pose, lx1, yL + 0.16f, lz1).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, rx1, yR + 0.16f, rz1).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, rx0, yR, rz0).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, lx0, yL, lz0).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
        });
        poseStack.popPose();
    }

    /** Dramatic 8-point neon lime-yellow radial star-flare explosion for Bloom / Bountiful detonations! */
    private static void renderBloomStarBurst(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                             double cx, double cy, double cz, float radius,
                                             int r, int g, int b, int alpha) {
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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

    /** 3 Sculpted Blender 5.2 3D Geo Moondrift Obelisk Statues + Geo Mandala Triangle! */
    private static void renderThreeMoondriftStatues(PoseStack poseStack, SubmitNodeCollector collector,
                                                    CameraRenderState camera, Vec3 camPos,
                                                    double cx, double cy, double cz, int progressCount,
                                                    float timeSec, float fade) {
        int aBody = Math.max(0, Math.min(255, (int) (fade * 215)));
        int aGlow = Math.max(0, Math.min(255, (int) (fade * 240)));
        if (aBody <= 5) return;
        double[][] offs = com.genshincraft.element.ElementalCombatEngine.MOONDRIFT_OFFSETS;
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_GEO_TEX,
                cx, cy + 0.05, cz, 2.35f, timeSec * 0.25f, 255, 245, 210, (int) (aBody * 0.85f));
        var statueDef = com.genshincraft.model3d.SkillObjRegistry.byId("zibai_moondrift");
        int fakeTicks = Math.max(1, (int) (fade * 20.0f));
        for (int i = 0; i < 3; i++) {
            double sx = cx + offs[i][0];
            double sz = cz + offs[i][1];
            float bob = (float) Math.sin(timeSec * 3.2f + i * 2.1f) * 0.08f;
            boolean charged = i < progressCount;
            if (statueDef != null) {
                com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderPersistentDeployable(
                        poseStack, collector, camPos, statueDef, sx, cy + bob, sz, fakeTicks, timeSec + i * 1.1f);
            }
            renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                    sx, cy + 2.05 + bob, sz, charged ? 0.56f : 0.36f, 255, charged ? 245 : 225, charged ? 165 : 120, aGlow);
        }
    }

    /** Hovering Lunar-Charged Silver-Violet Thundercloud (with Blender spiral + lightning core)! */
    private static void renderLunarThundercloud(PoseStack poseStack, SubmitNodeCollector collector,
                                                CameraRenderState camera, Vec3 camPos,
                                                double cx, double cy, double cz, float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 220)));
        if (a <= 5) return;
        renderTexturedGroundDisc(poseStack, collector, camPos, VFX_VORTEX_SPIRAL_TEX,
                cx, cy, cz, 2.35f, timeSec * 2.2f, 175, 130, 255, a);
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_ELECTRO_TEX,
                cx, cy + 0.28, cz, 1.65f, -timeSec * 1.8f, 255, 255, 255, (int) (a * 0.85f));
        renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                cx, cy + 0.15, cz, 1.15f, 210, 175, 255, (int) (a * 0.85f));
    }

    /** Columbina Gravity Ripple: Blender 5.2 3D Seraph Halo + moonlit water mandala colored by dominant Lunar reaction! */
    private static void renderColumbinaGravityRipple(PoseStack poseStack, SubmitNodeCollector collector,
                                                     CameraRenderState camera, Vec3 camPos,
                                                     double cx, double cy, double cz, float gravRatio, int domKind,
                                                     float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 205)));
        if (a <= 5) return;
        int r = domKind == 1 ? 190 : (domKind == 2 ? 255 : 120);
        int g = domKind == 1 ? 145 : (domKind == 2 ? 225 : 245);
        int b = domKind == 1 ? 255 : (domKind == 2 ? 140 : 255);
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_HYDRO_TEX,
                cx, cy, cz, 2.55f, timeSec * 0.65f, 235, 248, 255, a);
        var haloDef = com.genshincraft.model3d.SkillObjRegistry.byId("columbina_seraph_halo");
        if (haloDef != null) {
            com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderPersistentDeployable(
                    poseStack, collector, camPos, haloDef, cx, cy + 0.35, cz, Math.max(1, (int) (fade * 20)), timeSec);
        }
        for (int k = 0; k < 3; k++) {
            double ang = timeSec * 2.5 + k * (Math.PI * 2.0 / 3.0);
            renderBillboardSprite(poseStack, collector, camera, camPos, VFX_CATALYST_ORB_TEX,
                    cx + Math.cos(ang) * 2.2, cy + 0.9 + Math.sin(timeSec * 3.0 + k) * 0.28, cz + Math.sin(ang) * 2.2,
                    0.34f + gravRatio * 0.16f, r, g, b, a);
        }
    }

    /** Columbina Lunar Domain: towering silver-aqua crescent moon sanctuary dome + Blender Hydro floor! */
    private static void renderColumbinaLunarDomain(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                   double cx, double cy, double cz, float radius, float height,
                                                   float timeSec, float fade) {
        int aWall = Math.max(0, Math.min(255, (int) (fade * 115)));
        int aTrim = Math.max(0, Math.min(255, (int) (fade * 205)));
        if (aWall <= 4) return;
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_HYDRO_TEX,
                cx, cy + 0.07, cz, radius, timeSec * 0.18f, 225, 245, 255, aTrim);
        renderVerticalCylinderWall(poseStack, collector, camPos, cx, cy, cz, radius, height * 0.45f, 24, 110, 200, 255, (int) (aWall * 0.55f));
        renderTexturedGroundDisc(poseStack, collector, camPos, VFX_VORTEX_SPIRAL_TEX,
                cx, cy + height * 0.85, cz, radius * 0.46f, timeSec * 0.7f, 215, 245, 255, aTrim);
    }

    /** Ineffa Birgitta Floating 3D Blender Electro Automaton Drone + Electro Mandala Halo! */
    private static void renderIneffaBirgittaDrone(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos,
                                                  double cx, double cy, double cz, float timeSec, float fade) {
        int a = Math.max(0, Math.min(255, (int) (fade * 225)));
        if (a <= 5) return;
        var droneDef = com.genshincraft.model3d.SkillObjRegistry.byId("ineffa_birgitta");
        if (droneDef != null) {
            com.genshincraft.client.render.Genshin3DSkillObjRenderer.renderPersistentDeployable(
                    poseStack, collector, camPos, droneDef, cx, cy - 1.15, cz, Math.max(1, (int) (fade * 20)), timeSec);
        }
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_ELECTRO_TEX,
                cx, cy - 0.15, cz, 0.95f, timeSec * 2.2f, 255, 255, 255, (int) (a * 0.85f));
    }

    private static Element resolveElementFromRgb(int rgb) {
        int c = rgb & 0xFFFFFF;
        for (Element el : Element.sevenElements()) {
            if ((el.rgbColor() & 0xFFFFFF) == c) return el;
        }
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        if (Math.abs(r - g) < 28 && Math.abs(g - b) < 28) return Element.PHYSICAL;
        if (r > 210 && g > 155 && b < 115) return Element.GEO;
        if (r > 195 && g < 150 && b < 110) return Element.PYRO;
        if (r > 150 && b > 195 && g < 165) return Element.ELECTRO;
        if (g > 185 && r > 130 && b < 120) return Element.DENDRO;
        if (g > 195 && b > 155 && r < 145) return Element.ANEMO;
        if (b > 210 && g > 205 && r > 130) return Element.CRYO;
        if (b > 195 && g > 140 && r < 120) return Element.HYDRO;
        return Element.PHYSICAL;
    }

    private static Identifier slashTextureFor(Element el) {
        return switch (el) {
            case PYRO -> SLASH_PYRO_TEX;
            case HYDRO -> NILOU_SLASH_WAVE_TEX;
            case ELECTRO -> SLASH_ELECTRO_TEX;
            case CRYO -> SLASH_CRYO_TEX;
            case ANEMO -> SLASH_ANEMO_TEX;
            case GEO -> SLASH_GEO_TEX;
            case DENDRO -> LAUMA_LUNAR_CRESCENT_TEX;
            case PHOTO -> SLASH_PHOTO_TEX;
            case ABYSS -> SLASH_ABYSS_TEX;
            case PHYSICAL -> SLASH_PHYSICAL_TEX;
        };
    }

    private static Identifier fieldTextureFor(Element el) {
        return switch (el) {
            case PYRO -> FIELD_PYRO_TEX;
            case HYDRO -> FIELD_HYDRO_TEX;
            case CRYO -> FIELD_CRYO_TEX;
            case ELECTRO -> FIELD_ELECTRO_TEX;
            case ANEMO -> FIELD_ANEMO_TEX;
            case GEO -> FIELD_GEO_TEX;
            case DENDRO -> FIELD_DENDRO_TEX;
            case PHOTO -> FIELD_PHOTO_TEX;
            case ABYSS -> FIELD_ABYSS_TEX;
            case PHYSICAL -> VFX_CLAYMORE_CRACK_TEX;
        };
    }

    /** Renders two orthogonal crossed Blender-textured beam/lance planes oriented along (yawRad, pitchRad). */
    private static void renderOrientedTexturedBeam(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                   Identifier texId, double x, double y, double z,
                                                   float yawRad, float pitchRad, float length, float halfWidth,
                                                   int r, int g, int b, int alpha) {
        if (alpha <= 4 || length <= 0.1f) return;
        double fx = Math.sin(yawRad) * Math.cos(pitchRad);
        double fy = -Math.sin(pitchRad);
        double fz = Math.cos(yawRad) * Math.cos(pitchRad);
        double rx = Math.cos(yawRad) * halfWidth;
        double rz = -Math.sin(yawRad) * halfWidth;
        float ex = (float) (fx * length), ey = (float) (fy * length), ez = (float) (fz * length);

        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(texId), (pose, vc) -> {
            // Horizontal blade plane (u=0 tail -> u=1 tip)
            float x0 = (float) -rx, z0 = (float) -rz, x1 = (float) rx, z1 = (float) rz;
            vc.addVertex(pose, x0, 0f, z0).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, ex + x0, ey, ez + z0).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, ex + x1, ey, ez + z1).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, x1, 0f, z1).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, x1, 0f, z1).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, ex + x1, ey, ez + z1).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, ex + x0, ey, ez + z0).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            vc.addVertex(pose, x0, 0f, z0).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            // Vertical cross plane
            vc.addVertex(pose, 0f, -halfWidth, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 1f, 0f, 0f);
            vc.addVertex(pose, ex, ey - halfWidth, ez).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 1f, 0f, 0f);
            vc.addVertex(pose, ex, ey + halfWidth, ez).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 1f, 0f, 0f);
            vc.addVertex(pose, 0f, halfWidth, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 1f, 0f, 0f);
            vc.addVertex(pose, 0f, halfWidth, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -1f, 0f, 0f);
            vc.addVertex(pose, ex, ey + halfWidth, ez).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -1f, 0f, 0f);
            vc.addVertex(pose, ex, ey - halfWidth, ez).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -1f, 0f, 0f);
            vc.addVertex(pose, 0f, -halfWidth, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -1f, 0f, 0f);
        });
        poseStack.popPose();
    }

    /** Renders a 6-panel translucent glowing Blender 5.2 hexagonal energy shield barrier around the caster. */
    private static void renderHexShieldBarrier(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                               double cx, double cy, double cz, float radius, float rotY,
                                               int r, int g, int b, int alpha) {
        if (alpha <= 4 || radius <= 0.2f) return;
        float halfW = radius * 0.56f;
        float halfH = 0.96f;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(VFX_SHIELD_HEX_TEX), (pose, vc) -> {
            for (int i = 0; i < 6; i++) {
                double ang = rotY + (Math.PI * 2.0 * i) / 6.0;
                float nx = (float) Math.cos(ang), nz = (float) Math.sin(ang);
                float tx = -nz * halfW, tz = nx * halfW;
                float mx = nx * radius, mz = nz * radius;
                vc.addVertex(pose, mx - tx, -halfH, mz - tz).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, mx + tx, -halfH, mz + tz).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, mx + tx,  halfH, mz + tz).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, mx - tx,  halfH, mz - tz).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0f, nz);
                vc.addVertex(pose, mx - tx,  halfH, mz - tz).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, mx + tx,  halfH, mz + tz).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, mx + tx, -halfH, mz + tz).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
                vc.addVertex(pose, mx - tx, -halfH, mz - tz).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, 0f, -nz);
            }
        });
        poseStack.popPose();
    }

    /** Renders two crossed vertical Blender 5.2 lightning strike thunderbolt planes from sky to ground. */
    private static void renderVerticalLightningPillar(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camPos,
                                                      double cx, double cy, double cz, float halfWidth, float height,
                                                      int r, int g, int b, int alpha) {
        if (alpha <= 4) return;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, cy - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(VFX_LIGHTNING_STRIKE_TEX), (pose, vc) -> {
            for (int p = 0; p < 2; p++) {
                float dx = (p == 0) ? halfWidth : 0f;
                float dz = (p == 0) ? 0f : halfWidth;
                vc.addVertex(pose, -dx, 0f, -dz).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose,  dx, 0f,  dz).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose,  dx, height,  dz).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, -dx, height, -dz).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, -dx, height, -dz).setColor(r, g, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                vc.addVertex(pose,  dx, height,  dz).setColor(r, g, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                vc.addVertex(pose,  dx, 0f,  dz).setColor(r, g, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
                vc.addVertex(pose, -dx, 0f, -dz).setColor(r, g, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, -1f, 0f);
            }
        });
        poseStack.popPose();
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
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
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

    /**
     * Abyssal Moon Hostile Spawn Portal:
     * Opens a swirling dark-void purple rift on the ground, projects a rising violet emergence column
     * while the spawned mob ascends up out of the portal, lingers briefly, and snaps shut!
     */
    private static void renderAbyssalSpawnPortal(PoseStack poseStack, SubmitNodeCollector collector,
                                                 CameraRenderState camera, Vec3 camPos,
                                                 ClientGenshinState.ActiveSkillVfx portal, float t) {
        float scale = com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(t);
        if (scale <= 0.015f) return;

        float r = portal.radius * scale;
        float alphaEnv = t < 0.08f
                ? Math.max(0.0f, t / 0.08f)
                : (t > 0.84f ? Math.max(0.0f, (1.0f - t) / 0.16f) : 1.0f);
        int baseAlpha = Math.max(0, Math.min(255, (int) (alphaEnv * 240.0f)));
        if (baseAlpha <= 4) return;

        double px = portal.x;
        double py = portal.y;
        double pz = portal.z;

        // 1. Deep void cosmic hole disc directly on the floor (creates dark rift cavity beneath rising mob!)
        poseStack.pushPose();
        poseStack.translate(px - camPos.x, py + 0.045 - camPos.y, pz - camPos.z);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
            int segs = 16;
            float holeR = r * 0.88f;
            int holeA = Math.min(242, (int) (alphaEnv * 238.0f));
            for (int i = 0; i < segs; i++) {
                double a0 = (Math.PI * 2.0 * i) / segs;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
                float x0 = (float) (Math.cos(a0) * holeR);
                float z0 = (float) (Math.sin(a0) * holeR);
                float x1 = (float) (Math.cos(a1) * holeR);
                float z1 = (float) (Math.sin(a1) * holeR);
                vc.addVertex(pose, 0f, 0f, 0f).setColor(16, 3, 30, holeA).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, x0, 0f, z0).setColor(44, 10, 78, holeA).setUv(0.35f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, x1, 0f, z1).setColor(44, 10, 78, holeA).setUv(0.65f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, 0f, 0f, 0f).setColor(16, 3, 30, holeA).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            }
        });
        poseStack.popPose();

        // 2. Rotating Abyssal purple rift mandala + counter-rotating electric-violet vortex spiral
        float spinBoost = t > 0.80f ? 1.0f + ((t - 0.80f) / 0.20f) * 2.2f : 1.0f;
        renderTexturedGroundDisc(poseStack, collector, camPos, FIELD_ABYSS_TEX,
                px, py + 0.068, pz, r * 1.14f, t * 5.6f * spinBoost, 206, 94, 255, baseAlpha);
        renderTexturedGroundDisc(poseStack, collector, camPos, VFX_VORTEX_SPIRAL_TEX,
                px, py + 0.092, pz, r * 0.92f, -t * 11.2f * spinBoost, 234, 146, 255, (int) (baseAlpha * 0.90f));

        // 3. Luminous purple outer portal ring + bright lavender inner energy rim
        renderHorizontalRing(poseStack, collector, camPos, px, py + 0.108, pz,
                r * 1.04f, Math.max(0.10f, r * 0.22f), 20, t * 4.2f, 180, 56, 255, baseAlpha);
        renderHorizontalRing(poseStack, collector, camPos, px, py + 0.118, pz,
                r * 0.78f, Math.max(0.06f, r * 0.10f), 20, -t * 6.4f, 240, 186, 255, (int) (baseAlpha * 0.92f));

        // 4. Vertical rising purple emergence energy column + 4 upward-swirling ribbons while mob rises out!
        float beamEnv = t < 0.12f
                ? Math.max(0.0f, (t - 0.03f) / 0.09f)
                : (t < 0.52f ? 1.0f : (t < 0.72f ? (0.72f - t) / 0.20f : 0.0f));
        if (beamEnv > 0.02f) {
            float colHeight = Math.max(1.65f, portal.radius * 1.80f) * (0.65f + 0.35f * beamEnv);
            float botR = r * 0.86f;
            float topR = r * 1.04f;
            int botA = Math.max(4, Math.min(180, (int) (beamEnv * alphaEnv * 148.0f)));
            poseStack.pushPose();
            poseStack.translate(px - camPos.x, py + 0.07 - camPos.y, pz - camPos.z);
            collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(BLOOM_GLOW_TEX), (pose, vc) -> {
                int segs = 12;
                float rot = t * 6.5f;
                for (int i = 0; i < segs; i++) {
                    double a0 = rot + (Math.PI * 2.0 * i) / segs;
                    double a1 = rot + (Math.PI * 2.0 * (i + 1)) / segs;
                    float bx0 = (float) (Math.cos(a0) * botR), bz0 = (float) (Math.sin(a0) * botR);
                    float bx1 = (float) (Math.cos(a1) * botR), bz1 = (float) (Math.sin(a1) * botR);
                    float tx0 = (float) (Math.cos(a0 + 0.35) * topR), tz0 = (float) (Math.sin(a0 + 0.35) * topR);
                    float tx1 = (float) (Math.cos(a1 + 0.35) * topR), tz1 = (float) (Math.sin(a1 + 0.35) * topR);
                    vc.addVertex(pose, bx0, 0f, bz0).setColor(178, 62, 255, botA).setUv(0.35f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, bx1, 0f, bz1).setColor(178, 62, 255, botA).setUv(0.65f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, tx1, colHeight, tz1).setColor(232, 165, 255, 0).setUv(0.65f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, tx0, colHeight, tz0).setColor(232, 165, 255, 0).setUv(0.35f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                }
                // 4 bright lavender energy tendrils spiraling upward out of the rift
                int streakA = Math.min(220, (int) (beamEnv * alphaEnv * 195.0f));
                for (int s = 0; s < 4; s++) {
                    float phase = (t * 4.2f + s * 0.25f) % 1.0f;
                    double ang = s * (Math.PI * 0.5) + t * 8.5;
                    float y0 = phase * colHeight * 0.55f;
                    float y1 = Math.min(colHeight, y0 + colHeight * 0.42f);
                    float rad = r * 0.76f;
                    float cx0 = (float) (Math.cos(ang) * rad), cz0 = (float) (Math.sin(ang) * rad);
                    float cx1 = (float) (Math.cos(ang + 0.55) * rad), cz1 = (float) (Math.sin(ang + 0.55) * rad);
                    float nx = (float) (-Math.sin(ang) * 0.08f), nz = (float) (Math.cos(ang) * 0.08f);
                    vc.addVertex(pose, cx0 - nx, y0, cz0 - nz).setColor(242, 188, 255, streakA).setUv(0.35f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, cx0 + nx, y0, cz0 + nz).setColor(242, 188, 255, streakA).setUv(0.65f, 0.35f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, cx1 + nx * 0.4f, y1, cz1 + nz * 0.4f).setColor(200, 110, 255, 0).setUv(0.65f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                    vc.addVertex(pose, cx1 - nx * 0.4f, y1, cz1 - nz * 0.4f).setColor(200, 110, 255, 0).setUv(0.35f, 0.65f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                }
            });
            poseStack.popPose();
        }

        // 5. Crisp purple-white core flash on portal tear-open and final snap-close!
        if (t < 0.16f) {
            float flashEnv = 1.0f - (t / 0.16f);
            renderBillboardGlow(poseStack, collector, camera, camPos, px, py + 0.28, pz,
                    portal.radius * (0.45f + 0.55f * (1.0f - flashEnv)), 235, 168, 255, (int) (flashEnv * 215.0f));
        } else if (t > 0.84f) {
            float closeFlash = (float) Math.sin(((t - 0.84f) / 0.16f) * Math.PI);
            renderBillboardGlow(poseStack, collector, camera, camPos, px, py + 0.22, pz,
                    portal.radius * 0.65f * Math.max(0.2f, scale), 240, 180, 255, (int) (closeFlash * 225.0f));
        }
    }

    /**
     * Renders crisp camera-facing in-world 3D bars directly over a Local Legend's head:
     * - Main HP bar + Silver-Gray Wild Hunt Max-HP bar (if Wild Hunt)
     * - Elemental Shield / Nightsoul Void Ward bar (if active)
     * - Special Mechanic / Charge / Grief-Stricken bar (if active)
     */
    private static void renderOverheadLegendBars(PoseStack poseStack, SubmitNodeCollector collector,
                                                 CameraRenderState camera, Vec3 camPos,
                                                 double x, double y, double z,
                                                 GenshinNetworking.LegendHudEntry leg) {
        Identifier solidTex = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, RenderTypes.textSeeThrough(solidTex), (pose, vc) -> {
            float halfW = 1.05f;
            float fullW = halfW * 2.0f;
            float hpH = 0.14f;
            float maxHp = Math.max(1f, leg.maxHp());
            boolean isWildHunt = leg.grayMaxHp() > 0.01f || leg.griefStrickenTicks() > 0;
            float remainRatio = isWildHunt ? Math.max(0f, Math.min(1f, leg.grayMaxHp() / maxHp)) : 1.0f;
            float hpRatio = Math.max(0f, Math.min(remainRatio, leg.hp() / maxHp));

            // 1. Main HP track (dark navy)
            emitUiQuad(vc, pose, -halfW - 0.03f, -0.03f, halfW + 0.03f, hpH + 0.03f, 0.0f, 14, 18, 30, 210);
            // 1B. Crimson current HP fill on LEFT (0 -> hpRatio)
            if (hpRatio > 0.001f) {
                emitUiQuad(vc, pose, -halfW, 0f, -halfW + fullW * hpRatio, hpH, 0.003f, 235, 62, 74, 245);
            }
            // 1C. Authentic Wild Hunt Silver-Gray locked Max-HP segment filling from RIGHT to LEFT!
            if (isWildHunt && remainRatio < 0.999f) {
                float grayX0 = -halfW + fullW * remainRatio;
                emitUiQuad(vc, pose, grayX0, 0f, halfW, hpH, 0.004f, 158, 154, 174, 245);
                emitUiQuad(vc, pose, grayX0 - 0.018f, -0.01f, grayX0 + 0.018f, hpH + 0.01f, 0.005f, 255, 255, 255, 255);
            }

            float stackY = hpH + 0.06f;

            // 2. Elemental Shield / Reflection Shell / Nightsoul Void Ward bar
            boolean hasShield = (leg.shieldHp() > 0.05f && leg.shieldMaxHp() > 0.05f) || leg.shieldHitsLeft() > 0;
            if (hasShield) {
                float shH = 0.11f;
                float shRatio = leg.shieldHitsMax() > 0
                        ? Math.max(0f, Math.min(1f, leg.shieldHitsLeft() / (float) leg.shieldHitsMax()))
                        : Math.max(0f, Math.min(1f, leg.shieldHp() / Math.max(1f, leg.shieldMaxHp())));
                Element shEl = (leg.shieldElement() != null && !leg.shieldElement().isEmpty())
                        ? Element.fromId(leg.shieldElement()) : Element.ABYSS;
                int sRgb = ("tupus_lushness".equals(leg.legendId()) && leg.shieldHitsLeft() > 0)
                        ? 0xB858FF : (shEl.rgbColor() & 0xFFFFFF);
                emitUiQuad(vc, pose, -halfW - 0.02f, stackY - 0.02f, halfW + 0.02f, stackY + shH + 0.02f, 0.0f, 14, 18, 30, 200);
                if (shRatio > 0.001f) {
                    emitUiQuad(vc, pose, -halfW, stackY, -halfW + fullW * shRatio, stackY + shH, 0.004f,
                            (sRgb >> 16) & 0xFF, (sRgb >> 8) & 0xFF, sRgb & 0xFF, 245);
                }
                stackY += shH + 0.05f;
            }

            // 3. Special Mechanic / Charge / Grief-Stricken / Stun bar
            if (leg.mechanicLabel() != null && !leg.mechanicLabel().isEmpty() && leg.mechanicProgress() > 0.005f) {
                float mH = 0.09f;
                int mRgb = leg.mechanicRgb() & 0xFFFFFF;
                emitUiQuad(vc, pose, -halfW - 0.02f, stackY - 0.02f, halfW + 0.02f, stackY + mH + 0.02f, 0.0f, 14, 18, 30, 195);
                emitUiQuad(vc, pose, -halfW, stackY, -halfW + fullW * Math.min(1f, leg.mechanicProgress()), stackY + mH, 0.004f,
                        (mRgb >> 16) & 0xFF, (mRgb >> 8) & 0xFF, mRgb & 0xFF, 240);
            }
        });
        poseStack.popPose();
    }

    private static void emitUiQuad(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float x1, float y1, float z,
                                   int r, int g, int b, int a) {
        vc.addVertex(pose, x0, y0, z).setColor(r, g, b, a).setUv(0f, 1f).setLight(0xF000F0);
        vc.addVertex(pose, x1, y0, z).setColor(r, g, b, a).setUv(1f, 1f).setLight(0xF000F0);
        vc.addVertex(pose, x1, y1, z).setColor(r, g, b, a).setUv(1f, 0f).setLight(0xF000F0);
        vc.addVertex(pose, x0, y1, z).setColor(r, g, b, a).setUv(0f, 0f).setLight(0xF000F0);
    }
}
