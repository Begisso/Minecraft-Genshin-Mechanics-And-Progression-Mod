package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.entity.DendroCoreEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/**
 * Billboarded glowing crystal/seed renderer for DendroCoreEntity (Bloom) and CrystallizeShardEntity (Geo Shield shard).
 */
public class SimpleOrbEntityRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final Identifier CORE_TEX = Identifier.of(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core.png");
    private static final Identifier SHARD_TEX = Identifier.of(GenshinCraftMod.MOD_ID, "textures/entity/crystallize_shard.png");

    private final boolean isDendroCore;

    public SimpleOrbEntityRenderer(EntityRendererFactory.Context ctx, boolean isDendroCore) {
        super(ctx);
        this.isDendroCore = isDendroCore;
    }

    @Override
    public void render(T entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();
        float bob = (float) Math.sin((entity.age + tickDelta) * 0.15f) * 0.1f;
        matrices.translate(0.0, 0.35 + bob, 0.0);
        matrices.multiply(this.dispatcher.getRotation());
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f));
        float scale = isDendroCore ? 0.65f : 0.55f;
        matrices.scale(scale, scale, scale);

        int rgb = 0xFFFFFF;
        if (!isDendroCore && entity instanceof CrystallizeShardEntity shard) {
            Element el = shard.getShardElement();
            rgb = el.rgbColor();
        } else if (entity instanceof DendroCoreEntity) {
            rgb = Element.DENDRO.rgbColor();
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        MatrixStack.Entry entry = matrices.peek();
        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(entity)));
        vc.vertex(entry, -0.5f, -0.5f, 0f).color(r, g, b, 255).texture(0f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0f, 1f, 0f);
        vc.vertex(entry, 0.5f, -0.5f, 0f).color(r, g, b, 255).texture(1f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0f, 1f, 0f);
        vc.vertex(entry, 0.5f, 0.5f, 0f).color(r, g, b, 255).texture(1f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0f, 1f, 0f);
        vc.vertex(entry, -0.5f, 0.5f, 0f).color(r, g, b, 255).texture(0f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0f, 1f, 0f);

        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(T entity) {
        return isDendroCore ? CORE_TEX : SHARD_TEX;
    }
}
