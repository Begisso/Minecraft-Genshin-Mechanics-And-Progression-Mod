package com.genshincraft.client.render;

import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.element.Element;
import com.genshincraft.entity.OculusEntity;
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

/**
 * Renders floating world Elemental Oculi (Anemoculus, Geoculus, Electroculus, Dendroculus,
 * Hydroculus, Pyroculus, Cryoculus) using their official transparent Genshin Wiki PNG icons
 * as radiant, gently bobbing, fullbright 3D billboards!
 */
public class OculusEntityRenderer extends EntityRenderer<OculusEntity, OculusEntityRenderer.OculusRenderState> {
    public static class OculusRenderState extends EntityRenderState {
        public float ageWithTicks = 0f;
        public Element element = Element.ANEMO;
    }

    public OculusEntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public OculusRenderState createRenderState() {
        return new OculusRenderState();
    }

    @Override
    public void extractRenderState(OculusEntity entity, OculusRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.ageWithTicks = entity.tickCount + partialTick;
        state.element = entity.getOculusElement();
    }

    @Override
    public void submit(OculusRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        float bob = (float) Math.sin(state.ageWithTicks * 0.10f) * 0.16f;
        float pulse = 0.92f + (float) Math.sin(state.ageWithTicks * 0.16f) * 0.07f;
        poseStack.translate(0.0, 0.55 + bob, 0.0);
        poseStack.rotate(camera.orientation);
        poseStack.rotateDegrees(Axis.YP, 180.0f);
        poseStack.scale(pulse, pulse, pulse);

        Identifier tex = CharacterSkinManager.getOculusIcon(state.element);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(tex), (pose, vc) -> {
            vc.addVertex(pose, -0.52f, -0.52f, 0f).setColor(255, 255, 255, 255).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  0.52f, -0.52f, 0f).setColor(255, 255, 255, 255).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose,  0.52f,  0.52f, 0f).setColor(255, 255, 255, 255).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(pose, -0.52f,  0.52f, 0f).setColor(255, 255, 255, 255).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
        });

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
