package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.entity.DendroCoreEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * Billboarded glowing crystal/seed renderer for DendroCoreEntity and CrystallizeShardEntity (Minecraft 26.4.1).
 */
public class SimpleOrbEntityRenderer<T extends Entity> extends EntityRenderer<T, SimpleOrbEntityRenderer.OrbRenderState> {
    private static final Identifier CORE_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core.png");
    private static final Identifier SHARD_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/crystallize_shard.png");

    private final boolean isDendroCore;

    public static class OrbRenderState extends EntityRenderState {
        public float ageWithTicks = 0f;
        public int rgbColor = 0xFFFFFF;
    }

    public SimpleOrbEntityRenderer(EntityRendererProvider.Context ctx, boolean isDendroCore) {
        super(ctx);
        this.isDendroCore = isDendroCore;
    }

    @Override
    public OrbRenderState createRenderState() {
        return new OrbRenderState();
    }

    @Override
    public void extractRenderState(T entity, OrbRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.ageWithTicks = entity.tickCount + partialTick;
        if (!isDendroCore && entity instanceof CrystallizeShardEntity shard) {
            state.rgbColor = shard.getShardElement().rgbColor();
        } else if (entity instanceof DendroCoreEntity) {
            state.rgbColor = Element.DENDRO.rgbColor();
        } else {
            state.rgbColor = 0xFFFFFF;
        }
    }

    @Override
    public void submit(OrbRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        float bob = (float) Math.sin(state.ageWithTicks * 0.15f) * 0.1f;
        poseStack.translate(0.0, 0.35 + bob, 0.0);
        poseStack.rotate(camera.orientation);
        poseStack.rotateDegrees(Axis.YP, 180.0f);
        float scale = isDendroCore ? 0.65f : 0.55f;
        poseStack.scale(scale, scale, scale);

        int r = (state.rgbColor >> 16) & 0xFF;
        int g = (state.rgbColor >> 8) & 0xFF;
        int b = state.rgbColor & 0xFF;
        Identifier tex = isDendroCore ? CORE_TEX : SHARD_TEX;

        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(tex), (pose, vc) -> {
            vc.addVertex(pose, -0.5f, -0.5f, 0f).setColor(r, g, b, 255).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, 0.5f, -0.5f, 0f).setColor(r, g, b, 255).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, 0.5f, 0.5f, 0f).setColor(r, g, b, 255).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -0.5f, 0.5f, 0f).setColor(r, g, b, 255).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
