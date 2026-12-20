package com.genshincraft.client.hud;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.element.Element;
import com.mojang.blaze3d.vertex.PoseStack;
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

import java.util.Map;

/**
 * Renders 3D world-space Genshin combat indicators via Minecraft 26.4.1's SubmitNodeCollector:
 * - Floating Elemental Aura badges above affected mobs ([PYRO], [HYDRO], *FROZEN*, *QUICKEN*)
 * - Rising floating damage numbers & Elemental Reaction callouts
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

        for (Map.Entry<Integer, ClientGenshinState.EntityAuraSnapshot> entry : ClientGenshinState.ENTITY_AURAS.entrySet()) {
            Entity entity = client.level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity mob) || !mob.isAlive() || mob == client.player) continue;
            if (mob.distanceToSqr(client.player) > 36.0 * 36.0) continue;

            ClientGenshinState.EntityAuraSnapshot snap = entry.getValue();
            StringBuilder sb = new StringBuilder();
            int primaryColor = 0xFFFFFF;
            for (Element el : snap.auras()) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append("[").append(el.displayName().toUpperCase()).append("]");
                primaryColor = el.rgbColor();
            }
            if (snap.frozen()) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append("*FROZEN*");
                primaryColor = Element.CRYO.rgbColor();
            }
            if (snap.quickened()) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append("*QUICKEN*");
                primaryColor = Element.DENDRO.rgbColor();
            }
            if (sb.isEmpty()) continue;

            submitBillboardText(poseStack, collector, font, camera, camPos,
                    mob.getX(), mob.getY() + mob.getBbHeight() + 0.55, mob.getZ(),
                    sb.toString(), primaryColor, 0.024f);
        }

        long now = System.currentTimeMillis();
        // Short volumetric GREEN light flash + glowing ground aura around detonating Bloom cores!
        for (ClientGenshinState.BloomFlash flash : ClientGenshinState.BLOOM_FLASHES) {
            float progress = Math.min(1.0f, (now - flash.createdMs) / 450.0f);
            float fade = (1.0f - progress) * (1.0f - progress);
            float rad = flash.radius * (0.45f + progress * 0.85f);
            int r = (flash.rgbColor >> 16) & 0xFF;
            int gCol = (flash.rgbColor >> 8) & 0xFF;
            int b = flash.rgbColor & 0xFF;
            int alpha = Math.max(0, Math.min(255, (int) (fade * 195)));
            if (alpha <= 4) continue;

            // 1. Billboarded green radiant flash sphere
            poseStack.pushPose();
            poseStack.translate(flash.x - camPos.x, flash.y - camPos.y, flash.z - camPos.z);
            poseStack.rotate(camera.orientation);
            float half = rad * 0.72f;
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
                vc.addVertex(pose, -half, -half, 0f).setColor(r, gCol, b, alpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, half, -half, 0f).setColor(r, gCol, b, alpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, half, half, 0f).setColor(r, gCol, b, alpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, -half, half, 0f).setColor(r, gCol, b, alpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            });
            poseStack.popPose();

            // 2. Horizontal ground green light pool illuminating the ground right under the blast!
            poseStack.pushPose();
            poseStack.translate(flash.x - camPos.x, (flash.y - 0.32) - camPos.y, flash.z - camPos.z);
            float groundHalf = rad;
            int groundAlpha = Math.max(0, Math.min(255, (int) (fade * 155)));
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLOOM_GLOW_TEX), (pose, vc) -> {
                vc.addVertex(pose, -groundHalf, 0f, -groundHalf).setColor(r, gCol, b, groundAlpha).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, -groundHalf, 0f, groundHalf).setColor(r, gCol, b, groundAlpha).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, groundHalf, 0f, groundHalf).setColor(r, gCol, b, groundAlpha).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, groundHalf, 0f, -groundHalf).setColor(r, gCol, b, groundAlpha).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            });
            poseStack.popPose();
        }

        for (ClientGenshinState.FloatingPopup popup : ClientGenshinState.POPUPS) {
            float ageSec = (now - popup.createdMs) / 1000.0f;
            double riseY = popup.y + ageSec * 0.95;
            float scale = popup.reaction ? 0.032f : (popup.crit ? 0.034f : 0.025f);
            submitBillboardText(poseStack, collector, font, camera, camPos,
                    popup.x, riseY, popup.z,
                    popup.text, popup.argbColor & 0xFFFFFF, scale);
        }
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
