package com.genshincraft.mixin.client;

import com.genshincraft.client.render.Genshin3DCharacterLayer;
import com.genshincraft.item.CharacterSlotItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.effects.SpearAnimations;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwingAnimationType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes vanilla held-item positioning (pickaxes, torches, blocks, food, shields, vanilla bows)
 * on real 3D Genshin Impact characters by attaching items directly to the character's live animated
 * 3D palm ({@code Bip001 R Hand} / {@code Bip001 L Hand}) instead of Steve's wide blocky shoulder!
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin<S extends ArmedEntityRenderState, M extends EntityModel<S> & ArmedModel<S>>
        extends RenderLayer<S, M> {

    protected ItemInHandLayerMixin(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$attachHeldItemTo3DGenshinPalm(S state, ItemStackRenderState itemState,
                                                            ItemStack stack, HumanoidArm arm,
                                                            PoseStack poseStack, SubmitNodeCollector collector,
                                                            int packedLight, CallbackInfo ci) {
        if (itemState == null || itemState.isEmpty()) return;
        if (!(state instanceof AvatarRenderState avatarState)) return;
        if (!Genshin3DCharacterLayer.hasActive3DModelFor(avatarState)) return;

        // Never render flat 2D CharacterSlotItem cards in hand (real 3D Genshin weapon handles slots 1-4!)
        if (stack != null && stack.getItem() instanceof CharacterSlotItem) {
            ci.cancel();
            return;
        }
        if (!(this.getParentModel() instanceof PlayerModel playerModel)) return;

        poseStack.pushPose();
        // Transform directly into the 3D Genshin character's live animated palm with zero frame lag!
        float handScale = Genshin3DCharacterLayer.transformPoseStackToHand(avatarState, playerModel, arm, poseStack);

        // Apply vanilla third-person item orientation around the real 3D palm origin!
        poseStack.rotateDegrees(Axis.XP, -90.0f);
        poseStack.rotateDegrees(Axis.YP, 180.0f);
        boolean isLeft = (arm == HumanoidArm.LEFT);
        boolean isShield = stack != null && stack.getItem() instanceof ShieldItem;
        if (isShield) {
            // Position shield cleanly outside the forearm (clear of wide dresses/skirts!) and rotate flat forward when blocking
            float outX = isLeft ? -0.075f : 0.075f;
            poseStack.translate(outX, 0.04f, -0.02f);
            poseStack.scale(handScale * 0.82f, handScale * 0.82f, handScale * 0.82f);
        } else {
            // Fine palm centering (replaces Steve's -10/16 shoulder-to-wrist offset since we are ALREADY at the palm!)
            poseStack.translate(isLeft ? -0.015f : 0.015f, 0.045f, -0.015f);
            poseStack.scale(handScale, handScale, handScale);
        }

        if (state.currentSwing != null
                && state.currentSwing.hand().asArm(state.mainArm) == arm
                && state.currentSwing.animation().type() == SwingAnimationType.STAB) {
            SpearAnimations.thirdPersonAttackItem(state, poseStack);
        }

        float ticksUsing = state.ticksUsingItem(arm);
        if (ticksUsing != 0.0f) {
            HumanoidModel.ArmPose armPose = (arm == HumanoidArm.RIGHT) ? state.rightArmPose : state.leftArmPose;
            if (armPose != null) {
                armPose.animateUseItem(state, poseStack, ticksUsing, arm, stack);
            }
        }

        itemState.submit(poseStack, collector, packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
        ci.cancel();
    }
}
