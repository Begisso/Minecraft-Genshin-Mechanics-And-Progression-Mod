package com.genshincraft.mixin.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.monster.slime.SlimeModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.SlimeOuterLayer;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Recolors Minecraft Slime's translucent outer gel layer cleanly to match all 9 Genshin Elemental Slime textures!
 */
@Mixin(SlimeOuterLayer.class)
public abstract class SlimeOuterLayerMixin {
    @Shadow
    @Final
    private SlimeModel model;

    @Unique
    private static final Map<String, Identifier> GENSHINCRAFT_OUTER_TEXTURES = new ConcurrentHashMap<>();

    @Unique
    private static Identifier genshincraft$outerTextureFor(String elId) {
        return GENSHINCRAFT_OUTER_TEXTURES.computeIfAbsent(elId,
                id -> Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/slime/slime_" + id + ".png"));
    }

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/SlimeRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void genshincraft$renderElementalOuterLayer(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                                      SlimeRenderState state, float yRot, float xRot, CallbackInfo ci) {
        if (!(state instanceof FrozenRenderStateAccess access)) return;
        String elId = access.genshincraft$getSlimeElementId();
        if (elId == null || elId.isEmpty()) return;

        boolean outlineOnly = state.appearsGlowing() && state.isInvisible;
        if (state.isInvisible && !outlineOnly) {
            ci.cancel();
            return;
        }
        Identifier tex = genshincraft$outerTextureFor(elId);
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0f);
        if (outlineOnly) {
            collector.order(1).submitModel(this.model, state, poseStack, RenderTypes.outline(tex), light, overlay, state.outlineColor);
        } else {
            collector.order(1).submitModel(this.model, state, poseStack, RenderTypes.entityTranslucent(tex), light, overlay, -1, null, state.outlineColor);
        }
        ci.cancel();
    }
}
