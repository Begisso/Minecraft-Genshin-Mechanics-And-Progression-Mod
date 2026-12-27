package com.genshincraft.client.hud;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.WorldSenseRules;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * High-performance client-side 3D world-sense scanner & through-walls X-ray renderer for:
 * 1) Ningguang Ore X-Ray Passive (Trove Marvel): distance & visible ore tiers scale at every Ascension (0..6),
 *    revealing Ancient Debris (Netherite) & ALL modded ores at final Ascension 6!
 * 2) Regional Local Specialty Radar characters: highlights matching Local Specialties far away (up to 60 blocks)!
 * 3) Petrified Artifact Trees: floats the exact Artifact Set icon & name above every tree, and highlights
 *    trees with an ACTIVE challenge using a bright pulsing X-ray cage + sky beacon visible through terrain!
 * 4) Witch's Revelation Polestar Field (Stellar-Conduct ground aura)!
 */
public final class WorldSenseOverlay {
    private static final Identifier GLOW_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/bloom_glow.png");

    public record HighlightedBlock(BlockPos pos, int rgb, boolean major) {}

    private static List<HighlightedBlock> cachedOres = List.of();
    private static List<HighlightedBlock> cachedSpecialties = List.of();
    private static int scanTickCounter = 0;

    private WorldSenseOverlay() {}

    public static void clearCache() {
        cachedOres = List.of();
        cachedSpecialties = List.of();
    }

    /** Throttled client-side scanner (runs cleanly every 10 ticks = 0.5s with zero FPS hitch!). */
    public static void tickScan(Minecraft client) {
        if (client == null || client.level == null || client.player == null || ClientGenshinState.playerData == null) {
            clearCache();
            return;
        }
        scanTickCounter++;
        if (scanTickCounter % 10 != 0) return;

        PlayerGenshinData data = ClientGenshinState.playerData;
        Level level = client.level;
        BlockPos origin = client.player.blockPosition();

        // 1. Ningguang Ore X-Ray Scan
        if (data.isInParty("ningguang")) {
            CharacterInstance ning = data.roster.get("ningguang");
            int asc = ning != null ? ning.ascension : 0;
            int radius = WorldSenseRules.ningguangOreScanRadius(asc);
            int yRad = Math.min(20, radius);
            List<HighlightedBlock> found = new ArrayList<>();
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            int ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
            int minY = Math.max(level.getMinY(), oy - yRad);
            int maxY = Math.min(level.getMaxY() - 1, oy + yRad);
            int rSq = radius * radius;

            for (int dx = -radius; dx <= radius; dx++) {
                int x = ox + dx;
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > rSq) continue;
                    int z = oz + dz;
                    if (!level.hasChunk(x >> 4, z >> 4)) continue;
                    for (int y = minY; y <= maxY; y++) {
                        mpos.set(x, y, z);
                        BlockState st = level.getBlockState(mpos);
                        if (st.isAir()) continue;
                        if (WorldSenseRules.canNingguangDetectOre(st, asc)) {
                            int rgb = WorldSenseRules.oreHighlightColorRgb(st);
                            boolean major = rgb == 0xFF8833 || rgb == 0xFF66FF || rgb == 0x44F2FF || rgb == 0x33FF77;
                            found.add(new HighlightedBlock(mpos.immutable(), rgb, major));
                        }
                    }
                }
            }
            if (found.size() > 140) {
                found.sort(Comparator.comparingDouble(b -> b.pos().distSqr(origin)));
                found = new ArrayList<>(found.subList(0, 140));
            }
            cachedOres = found;
        } else if (!cachedOres.isEmpty()) {
            cachedOres = List.of();
        }

        // 2. Local Specialty Far-Away Radar Scan (up to 60 blocks away!)
        Set<Item> radarItems = WorldSenseRules.highlightedSpecialtyItems(data);
        if (!radarItems.isEmpty()) {
            int rad = WorldSenseRules.SPECIALTY_RADAR_RADIUS;
            int yRad = 22;
            List<HighlightedBlock> found = new ArrayList<>();
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            int ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
            int minY = Math.max(level.getMinY(), oy - yRad);
            int maxY = Math.min(level.getMaxY() - 1, oy + yRad);
            int rSq = rad * rad;

            // Scan every 2nd tick-window smoothly; checks non-air vegetation across the 60-block radius
            if (scanTickCounter % 20 == 0 || cachedSpecialties.isEmpty()) {
                for (int dx = -rad; dx <= rad; dx++) {
                    int x = ox + dx;
                    for (int dz = -rad; dz <= rad; dz++) {
                        if (dx * dx + dz * dz > rSq) continue;
                        int z = oz + dz;
                        if (!level.hasChunk(x >> 4, z >> 4)) continue;
                        for (int y = minY; y <= maxY; y++) {
                            mpos.set(x, y, z);
                            BlockState st = level.getBlockState(mpos);
                            if (st.isAir()) continue;
                            Item specItem = WorldSenseRules.specialtyItemForBlock(st);
                            if (specItem != null && radarItems.contains(specItem)) {
                                found.add(new HighlightedBlock(mpos.immutable(), 0x55FFCC, true));
                                if (found.size() >= 220) break;
                            }
                        }
                        if (found.size() >= 220) break;
                    }
                    if (found.size() >= 220) break;
                }
                if (found.size() > 64) {
                    found.sort(Comparator.comparingDouble(b -> b.pos().distSqr(origin)));
                    found = new ArrayList<>(found.subList(0, 64));
                }
                cachedSpecialties = found;
            }
        } else if (!cachedSpecialties.isEmpty()) {
            cachedSpecialties = List.of();
        }
    }

    public static void render(PoseStack poseStack, SubmitNodeCollector collector,
                              CameraRenderState camera, Vec3 camPos, Font font, long now) {
        float timeSec = (now % 60_000L) / 1000.0f;
        float pulse = 0.72f + 0.28f * (float) Math.sin(timeSec * 4.2f);

        // 1. Ningguang Ore X-Ray boxes (see-through walls!)
        if (!cachedOres.isEmpty()) {
            renderSeeThroughBoxes(poseStack, collector, camPos, cachedOres, pulse, false);
        }

        // 2. Local Specialty Far-Away Radar highlights + vertical sky-glint pillars (see-through!)
        if (!cachedSpecialties.isEmpty()) {
            renderSeeThroughBoxes(poseStack, collector, camPos, cachedSpecialties, pulse, true);
        }

        // 2b. Nicole World-Gen Chest Sense: highlights the single CLOSEST world-gen chest through walls!
        PlayerGenshinData pd = ClientGenshinState.playerData;
        Minecraft mc = Minecraft.getInstance();
        if (pd != null && pd.nicoleChestActive && mc != null && mc.level != null && mc.player != null
                && pd.nicoleChestDim != null
                && pd.nicoleChestDim.equals(mc.level.dimension().identifier().toString())) {
            BlockPos chestPos = new BlockPos(pd.nicoleChestX, pd.nicoleChestY, pd.nicoleChestZ);
            boolean stillChest = !mc.level.hasChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4)
                    || WorldSenseRules.isHighlightableChestBlock(mc.level.getBlockState(chestPos));
            if (stillChest) {
                renderSeeThroughBoxes(poseStack, collector, camPos,
                        List.of(new HighlightedBlock(chestPos, 0xFFCC44, true)), pulse, true);
                double dist = Math.sqrt(mc.player.distanceToSqr(
                        chestPos.getX() + 0.5, chestPos.getY() + 0.5, chestPos.getZ() + 0.5));
                String chestLabel = "✦ Chest · " + Math.round(dist) + "m";
                renderSeeThroughText(poseStack, collector, font, camera, camPos,
                        chestPos.getX() + 0.5, chestPos.getY() + 1.55, chestPos.getZ() + 0.5,
                        chestLabel, 0xFFE27A, 0.024f);
            }
        }

        // 3. Petrified Artifact Trees: show dropped Artifact Set icon + label, and highlight ACTIVE challenge trees!
        List<GenshinNetworking.ArtifactTreeSnapshot> trees = ClientGenshinState.ARTIFACT_TREES;
        if (trees != null && !trees.isEmpty()) {
            for (GenshinNetworking.ArtifactTreeSnapshot tree : trees) {
                ArtifactSet set = ArtifactSet.fromId(tree.setId());
                if (set == null) continue;
                int setRgb = set.color() & 0xFFFFFF;
                double cx = tree.x() + 0.5;
                double cy = tree.y() + 0.5;
                double cz = tree.z() + 0.5;

                // Always show what Artifact Set this tree drops — BOTH before the challenge begins AND during it!
                // - Before challenge: float a large Artifact icon + name right ABOVE the canopy (dy = +17, visible from afar!)
                //   AND a crisp mini floating Artifact icon + name inside the open hollow altar right above the Core (cy + 0.9, unobstructed by trunk!).
                // - During active challenge: bright see-through X-ray icon, wave counter & sky beacon!
                Identifier artTex = CharacterSkinManager.getArtifactIcon(set, ArtifactSlot.FLOWER);
                float bob = (float) Math.sin(timeSec * 2.6f) * 0.12f;
                if (tree.activated()) {
                    renderSeeThroughBillboard(poseStack, collector, camera, camPos, artTex, cx, cy + 3.25 + bob, cz, 0.58f, 255, 255, 255, 245);
                    renderSeeThroughText(poseStack, collector, font, camera, camPos,
                            cx, cy + 2.45, cz, "✦ " + set.displayName() + " ✦", setRgb, 0.028f);
                    String statusLine = "⚔ ACTIVE · Wave " + tree.wave() + "/3 (" + tree.mobsLeft() + " left)";
                    renderSeeThroughText(poseStack, collector, font, camera, camPos,
                            cx, cy + 2.05, cz, statusLine, 0xFFD966, 0.022f);
                    renderActiveTreeHighlight(poseStack, collector, camPos, cx, tree.y(), cz, setRgb, pulse);
                } else {
                    // 1. Inside open hollow altar chamber right above the Core (never occluded by the dy=3..9 trunk!)
                    renderDepthTestedBillboard(poseStack, collector, camera, camPos, artTex, cx, cy + 0.92 + bob * 0.5f, cz, 0.34f, 255, 255, 255, 250);
                    renderDepthTestedText(poseStack, collector, font, camera, camPos,
                            cx, cy + 1.42, cz, "✦ " + set.displayName() + " ✦", setRgb, 0.020f);
                    // 2. High above the canopy (dy = +17) so players spot the exact Artifact Set from afar before approaching!
                    renderDepthTestedBillboard(poseStack, collector, camera, camPos, artTex, cx, tree.y() + 17.5 + bob, cz, 1.15f, 255, 255, 255, 250);
                    renderDepthTestedText(poseStack, collector, font, camera, camPos,
                            cx, tree.y() + 16.0, cz, "✦ " + set.displayName() + " ✦", setRgb, 0.042f);
                    renderDepthTestedText(poseStack, collector, font, camera, camPos,
                            cx, tree.y() + 15.3, cz, "Right-click Core (20 Copper Nuggets)", 0xCCDDFF, 0.028f);
                }
            }
        }
    }

    private static void renderSeeThroughBoxes(PoseStack poseStack, SubmitNodeCollector collector,
                                              Vec3 camPos, List<HighlightedBlock> blocks, float pulse, boolean withPillar) {
        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.textSeeThrough(GLOW_TEX), (pose, vc) -> {
            for (HighlightedBlock hb : blocks) {
                int r = (hb.rgb() >> 16) & 0xFF;
                int g = (hb.rgb() >> 8) & 0xFF;
                int b = hb.rgb() & 0xFF;
                int faceA = (int) ((hb.major() ? 95 : 68) * pulse);
                int edgeA = (int) ((hb.major() ? 225 : 185) * pulse);
                float x0 = hb.pos().getX() + 0.03f;
                float y0 = hb.pos().getY() + 0.03f;
                float z0 = hb.pos().getZ() + 0.03f;
                float x1 = hb.pos().getX() + 0.97f;
                float y1 = hb.pos().getY() + 0.97f;
                float z1 = hb.pos().getZ() + 0.97f;

                emitTranslucentCube(vc, pose, x0, y0, z0, x1, y1, z1, r, g, b, faceA);
                emitWireframeCube(vc, pose, x0, y0, z0, x1, y1, z1, 0.045f,
                        Math.min(255, r + 40), Math.min(255, g + 40), Math.min(255, b + 40), edgeA);

                if (withPillar) {
                    // Tall slender glowing beam so Local Specialties are spotted from 60 blocks away!
                    float cx = hb.pos().getX() + 0.5f;
                    float cz = hb.pos().getZ() + 0.5f;
                    float pw = 0.10f;
                    float py0 = hb.pos().getY() + 0.5f;
                    float py1 = py0 + 7.5f;
                    emitDoubleQuad(vc, pose, cx - pw, py0, cz, cx + pw, py0, cz, cx + pw * 0.4f, py1, cz, cx - pw * 0.4f, py1, cz, r, g, b, (int) (145 * pulse));
                    emitDoubleQuad(vc, pose, cx, py0, cz - pw, cx, py0, cz + pw, cx, py1, cz + pw * 0.4f, cx, py1, cz - pw * 0.4f, r, g, b, (int) (145 * pulse));
                }
            }
        });
        poseStack.popPose();
    }

    private static void renderActiveTreeHighlight(PoseStack poseStack, SubmitNodeCollector collector,
                                                  Vec3 camPos, double cx, int coreY, double cz, int setRgb, float pulse) {
        int r = (setRgb >> 16) & 0xFF;
        int g = (setRgb >> 8) & 0xFF;
        int b = setRgb & 0xFF;
        poseStack.pushPose();
        poseStack.translate(cx - camPos.x, coreY - camPos.y, cz - camPos.z);
        collector.submitCustomGeometry(poseStack, RenderTypes.textSeeThrough(GLOW_TEX), (pose, vc) -> {
            // Glowing X-ray frame around the Petrified Tree Core & Altar
            emitWireframeCube(vc, pose, -0.65f, -0.05f, -0.65f, 0.65f, 1.15f, 0.65f, 0.08f, 255, 224, 96, (int) (245 * pulse));
            emitWireframeCube(vc, pose, -3.5f, -1.0f, -3.5f, 3.5f, 14.5f, 3.5f, 0.14f, r, g, b, (int) (185 * pulse));
            // Towering translucent sky beacon visible through terrain!
            float bw = 0.45f;
            float h = 42.0f;
            emitDoubleQuad(vc, pose, -bw, 0f, 0f, bw, 0f, 0f, bw * 0.65f, h, 0f, -bw * 0.65f, h, 0f, 255, 225, 110, (int) (135 * pulse));
            emitDoubleQuad(vc, pose, 0f, 0f, -bw, 0f, 0f, bw, 0f, h, bw * 0.65f, 0f, h, -bw * 0.65f, r, g, b, (int) (135 * pulse));
        });
        poseStack.popPose();
    }

    private static void renderDepthTestedBillboard(PoseStack poseStack, SubmitNodeCollector collector,
                                                   CameraRenderState camera, Vec3 camPos, Identifier tex,
                                                   double x, double y, double z, float halfSize,
                                                   int r, int g, int b, int a) {
        if (tex == null) return;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, com.genshincraft.client.render.Genshin3DCharacterLayer.getGenshinVfxRenderType(tex), (pose, vc) -> {
            vc.addVertex(pose, -halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose, halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose, halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
            vc.addVertex(pose, -halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 0f, 1f);
        });
        poseStack.popPose();
    }

    private static void renderDepthTestedText(PoseStack poseStack, SubmitNodeCollector collector, Font font,
                                              CameraRenderState camera, Vec3 camPos,
                                              double x, double y, double z, String text, int rgb, float scale) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(scale, -scale, scale);
        float tx = -font.width(text) * 0.5f;
        collector.submitText(poseStack, tx, 0f, Component.literal(text).getVisualOrderText(),
                true, Font.DisplayMode.NORMAL, 0xF000F0, 0xFF000000 | (rgb & 0xFFFFFF), 0x88000000, 0);
        poseStack.popPose();
    }

    private static void renderSeeThroughBillboard(PoseStack poseStack, SubmitNodeCollector collector,
                                                  CameraRenderState camera, Vec3 camPos, Identifier tex,
                                                  double x, double y, double z, float halfSize,
                                                  int r, int g, int b, int a) {
        if (tex == null) return;
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        collector.submitCustomGeometry(poseStack, RenderTypes.textSeeThrough(tex), (pose, vc) -> {
            vc.addVertex(pose, -halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(0f, 1f).setLight(0xF000F0);
            vc.addVertex(pose, halfSize, -halfSize, 0f).setColor(r, g, b, a).setUv(1f, 1f).setLight(0xF000F0);
            vc.addVertex(pose, halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(1f, 0f).setLight(0xF000F0);
            vc.addVertex(pose, -halfSize, halfSize, 0f).setColor(r, g, b, a).setUv(0f, 0f).setLight(0xF000F0);
        });
        poseStack.popPose();
    }

    private static void renderSeeThroughText(PoseStack poseStack, SubmitNodeCollector collector, Font font,
                                             CameraRenderState camera, Vec3 camPos,
                                             double x, double y, double z, String text, int rgb, float scale) {
        poseStack.pushPose();
        poseStack.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(scale, -scale, scale);
        float tx = -font.width(text) * 0.5f;
        collector.submitText(poseStack, tx, 0f, Component.literal(text).getVisualOrderText(),
                true, Font.DisplayMode.SEE_THROUGH, 0xF000F0, 0xFF000000 | (rgb & 0xFFFFFF), 0x88000000, 0);
        poseStack.popPose();
    }

    private static void emitTranslucentCube(VertexConsumer vc, PoseStack.Pose pose,
                                            float x0, float y0, float z0, float x1, float y1, float z1,
                                            int r, int g, int b, int a) {
        emitDoubleQuad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        emitDoubleQuad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a);
        emitDoubleQuad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        emitDoubleQuad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a);
        emitDoubleQuad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        emitDoubleQuad(vc, pose, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, r, g, b, a);
    }

    private static void emitWireframeCube(VertexConsumer vc, PoseStack.Pose pose,
                                          float x0, float y0, float z0, float x1, float y1, float z1,
                                          float t, int r, int g, int b, int a) {
        // 4 vertical edges
        emitEdgeBar(vc, pose, x0, y0, z0, x0 + t, y1, z0 + t, r, g, b, a);
        emitEdgeBar(vc, pose, x1 - t, y0, z0, x1, y1, z0 + t, r, g, b, a);
        emitEdgeBar(vc, pose, x0, y0, z1 - t, x0 + t, y1, z1, r, g, b, a);
        emitEdgeBar(vc, pose, x1 - t, y0, z1 - t, x1, y1, z1, r, g, b, a);
        // 4 top edges
        emitEdgeBar(vc, pose, x0, y1 - t, z0, x1, y1, z0 + t, r, g, b, a);
        emitEdgeBar(vc, pose, x0, y1 - t, z1 - t, x1, y1, z1, r, g, b, a);
        emitEdgeBar(vc, pose, x0, y1 - t, z0, x0 + t, y1, z1, r, g, b, a);
        emitEdgeBar(vc, pose, x1 - t, y1 - t, z0, x1, y1, z1, r, g, b, a);
        // 4 bottom edges
        emitEdgeBar(vc, pose, x0, y0, z0, x1, y0 + t, z0 + t, r, g, b, a);
        emitEdgeBar(vc, pose, x0, y0, z1 - t, x1, y0 + t, z1, r, g, b, a);
        emitEdgeBar(vc, pose, x0, y0, z0, x0 + t, y0 + t, z1, r, g, b, a);
        emitEdgeBar(vc, pose, x1 - t, y0, z0, x1, y0 + t, z1, r, g, b, a);
    }

    private static void emitEdgeBar(VertexConsumer vc, PoseStack.Pose pose,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    int r, int g, int b, int a) {
        emitDoubleQuad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        emitDoubleQuad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
    }

    private static void emitDoubleQuad(VertexConsumer vc, PoseStack.Pose pose,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float x2, float y2, float z2, float x3, float y3, float z3,
                                       int r, int g, int b, int a) {
        // Sample bright center texel (0.5, 0.5) of BLOOM_GLOW_TEX for uniform luminous X-ray alpha!
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);

        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.5f, 0.5f).setLight(0xF000F0);
    }
}
