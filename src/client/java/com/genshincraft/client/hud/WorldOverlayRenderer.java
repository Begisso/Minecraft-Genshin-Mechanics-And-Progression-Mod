package com.genshincraft.client.hud;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.element.Element;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

import java.util.Map;

/**
 * Renders 3D world-space Genshin combat indicators:
 * - Floating Elemental Aura badges above affected mobs ([Pyro], [Hydro], [FROZEN], [QUICKEN])
 * - Animated rising floating damage numbers & Elemental Reaction callouts (Vaporize, Melt, Hyperbloom...)
 */
public final class WorldOverlayRenderer {
    private WorldOverlayRenderer() {}

    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.world == null || client.player == null) return;

        ClientGenshinState.pruneExpired();

        Camera camera = ctx.camera();
        Vec3d camPos = camera.getPos();
        MatrixStack matrices = ctx.matrixStack();
        VertexConsumerProvider consumers = ctx.consumers();
        if (matrices == null || consumers == null) return;
        TextRenderer tr = client.textRenderer;

        // 1. Render active Elemental Auras above mobs
        for (Map.Entry<Integer, ClientGenshinState.EntityAuraSnapshot> entry : ClientGenshinState.ENTITY_AURAS.entrySet()) {
            Entity entity = client.world.getEntityById(entry.getKey());
            if (!(entity instanceof LivingEntity mob) || !mob.isAlive() || mob == client.player) continue;
            if (mob.squaredDistanceTo(client.player) > 36.0 * 36.0) continue;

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

            renderBillboardText(matrices, consumers, tr, camera, camPos,
                    mob.getX(), mob.getY() + mob.getHeight() + 0.55, mob.getZ(),
                    sb.toString(), primaryColor, 0.024f);
        }

        // 2. Render rising floating damage numbers & reaction text
        long now = System.currentTimeMillis();
        for (ClientGenshinState.FloatingPopup popup : ClientGenshinState.POPUPS) {
            float ageSec = (now - popup.createdMs) / 1000.0f;
            double riseY = popup.y + ageSec * 0.95;
            float scale = popup.reaction ? 0.032f : (popup.crit ? 0.034f : 0.025f);
            renderBillboardText(matrices, consumers, tr, camera, camPos,
                    popup.x, riseY, popup.z,
                    popup.text, popup.argbColor & 0xFFFFFF, scale);
        }
    }

    private static void renderBillboardText(MatrixStack matrices, VertexConsumerProvider consumers, TextRenderer tr,
                                            Camera camera, Vec3d camPos,
                                            double x, double y, double z,
                                            String text, int rgbColor, float scale) {
        matrices.push();
        matrices.translate(x - camPos.x, y - camPos.y, z - camPos.z);
        matrices.multiply(camera.getRotation());
        matrices.scale(scale, -scale, scale);

        float halfW = -tr.getWidth(text) / 2.0f;
        tr.draw(text, halfW, 0, rgbColor | 0xFF000000, true,
                matrices.peek().getPositionMatrix(), consumers,
                TextRenderer.TextLayerType.SEE_THROUGH, 0x55000000, 0xF000F0);
        matrices.pop();
    }
}
