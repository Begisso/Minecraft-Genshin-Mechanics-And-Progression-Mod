package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterModelProfile;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.render.Genshin3DCharacterLayer;
import com.genshincraft.item.CharacterSlotItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the local player's blocky avatar with real articulated 3D Genshin Impact character
 * meshes exported from GI-Assets FBX models ({@link Genshin3DCharacterLayer}), with graceful
 * fallback to proportioned HD Minecraft skins for unreleased/Nod-Krai characters without FBX files.
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin<AvatarlikeEntity extends Avatar & ClientAvatarEntity>
        extends LivingEntityRenderer<AvatarlikeEntity, AvatarRenderState, PlayerModel> {

    protected AvatarRendererMixin(EntityRendererProvider.Context ctx, PlayerModel model, float shadowRadius) {
        super(ctx, model, shadowRadius);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$addCharacter3DLayer(EntityRendererProvider.Context ctx, boolean slim, CallbackInfo ci) {
        this.addLayer(new Genshin3DCharacterLayer(this));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void genshincraft$prepareGenshinAvatarState(AvatarlikeEntity entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (state instanceof com.genshincraft.client.FrozenRenderStateAccess access) {
            ItemStack dedicatedElytra = ItemStack.EMPTY;
            if (entity instanceof net.minecraft.world.entity.player.Player p) {
                dedicatedElytra = p.getInventory().getItem(com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
            }
            access.genshincraft$setDedicatedElytra(dedicatedElytra);
        }
        if (mc != null && mc.player == entity && ClientGenshinState.playerData != null) {
            state.showHat = true;
            state.showJacket = true;
            state.showLeftSleeve = true;
            state.showRightSleeve = true;
            state.showLeftPants = true;
            state.showRightPants = true;
            // Keqing Elemental Burst: completely invisible while flashing across Starward Sword arena!
            if (ClientGenshinState.playerData.keqingUltDarkSkyTicks > 0) {
                state.isInvisible = true;
                state.rightHandItemState.clear();
                state.leftHandItemState.clear();
                state.headEquipment = ItemStack.EMPTY;
                state.chestEquipment = ItemStack.EMPTY;
                state.legsEquipment = ItemStack.EMPTY;
                state.feetEquipment = ItemStack.EMPTY;
                state.showCape = false;
                return;
            }
            // Hide blocky vanilla armor boxes & cape on the render snapshot when rendering a real 3D Genshin FBX model
            // (keep Elytra visible when worn, and never touch actual server armor protection!)
            if (Genshin3DCharacterLayer.hasActive3DModelFor(state)) {
                state.headEquipment = ItemStack.EMPTY;
                if (!state.chestEquipment.is(Items.ELYTRA)) {
                    state.chestEquipment = ItemStack.EMPTY;
                }
                state.legsEquipment = ItemStack.EMPTY;
                state.feetEquipment = ItemStack.EMPTY;
                state.showCape = false;
                // Hide flat 2D CharacterSlotItem portrait cards from the player's hands so the real 3D Genshin weapon shines!
                boolean aimingBow = ClientGenshinState.bowChargeActive && ClientGenshinState.bowChargeTicks >= 3;
                if (state.rightHandItemStack != null && state.rightHandItemStack.getItem() instanceof CharacterSlotItem) {
                    state.rightHandItemState.clear();
                    state.rightArmPose = aimingBow ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
                }
                if (state.leftHandItemStack != null && state.leftHandItemStack.getItem() instanceof CharacterSlotItem) {
                    state.leftHandItemState.clear();
                    state.leftArmPose = aimingBow ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
                }
                if (aimingBow && state.leftArmPose == HumanoidModel.ArmPose.EMPTY) {
                    state.leftArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
                }
            }
        }
    }

    @Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void genshincraft$applyFallbackBodyProportions(AvatarRenderState state, PoseStack poseStack, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || ClientGenshinState.playerData == null) return;
        if (state.id != mc.player.getId()) return;
        // 3D FBX models already bake exact Genshin body heights (1.44 / 1.72 / 1.88) — only scale skin-fallback chars!
        if (Genshin3DCharacterLayer.hasActive3DModelFor(state)) return;
        CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
        if (active == null) return;
        CharacterModelProfile.BodyScale scale = CharacterModelProfile.bodyScaleFor(active.characterId);
        poseStack.scale(scale.widthScale, scale.heightScale, scale.widthScale);
    }
}
