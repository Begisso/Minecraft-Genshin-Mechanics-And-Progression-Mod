package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterModelProfile;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.render.GenshinCharacterFeatureLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adapts the Minecraft player avatar renderer to Genshin character proportions & 3D silhouettes:
 * 1) Attaches {@link GenshinCharacterFeatureLayer} for 3D hats, horns, antlers, ears, capes, braids, tails & Vision.
 * 2) Applies authentic GI-Assets body proportions (Petite Loli / Medium Girl-Boy / Tall Lady-Male) purely visually.
 * 3) Ensures all 3D outer HD skin layers (hair, jacket, sleeves, pants/boots) are always enabled for Genshin characters.
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin<AvatarlikeEntity extends Avatar & ClientAvatarEntity>
        extends LivingEntityRenderer<AvatarlikeEntity, AvatarRenderState, PlayerModel> {

    protected AvatarRendererMixin(EntityRendererProvider.Context ctx, PlayerModel model, float shadowRadius) {
        super(ctx, model, shadowRadius);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$addCharacter3DLayer(EntityRendererProvider.Context ctx, boolean slim, CallbackInfo ci) {
        this.addLayer(new GenshinCharacterFeatureLayer(this));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void genshincraft$forceOuterHdLayers(AvatarlikeEntity entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player == entity && ClientGenshinState.playerData != null) {
            state.showHat = true;
            state.showJacket = true;
            state.showLeftSleeve = true;
            state.showRightSleeve = true;
            state.showLeftPants = true;
            state.showRightPants = true;
        }
    }

    @Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void genshincraft$applyGenshinBodyProportions(AvatarRenderState state, PoseStack poseStack, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || ClientGenshinState.playerData == null) return;
        if (state.id != mc.player.getId()) return;
        CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
        if (active == null) return;
        CharacterModelProfile.BodyScale scale = CharacterModelProfile.bodyScaleFor(active.characterId);
        poseStack.scale(scale.widthScale, scale.heightScale, scale.widthScale);
    }
}
