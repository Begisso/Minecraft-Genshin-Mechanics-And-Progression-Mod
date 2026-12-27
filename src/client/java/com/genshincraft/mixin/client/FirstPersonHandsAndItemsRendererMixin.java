package com.genshincraft.mixin.client;

import com.genshincraft.client.render.Genshin3DWeaponRenderer;
import com.genshincraft.item.CharacterSlotItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the flat 2D {@link CharacterSlotItem} card in first-person view with the active
 * character's real 3D Genshin Impact weapon model ({@link Genshin3DWeaponRenderer}) with smooth
 * attack swings, charged holds, and skill/burst flourishes!
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsAndItemsRendererMixin {

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$render3DGenshinWeaponInFirstPerson(
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState handsState,
            float partialTick,
            float pitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equipProgress,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            CallbackInfo ci) {
        var showcaseBanner = com.genshincraft.client.ClientGenshinState.showcaseBanner;
        if (showcaseBanner != null && showcaseBanner.active()) {
            ci.cancel();
            return;
        }
        if (handsState.isScoping || stack == null || !(stack.getItem() instanceof CharacterSlotItem)) return;
        AvatarRenderState avatar = playerState.avatarRenderState;
        if (avatar == null) return;

        HumanoidArm arm = (hand == InteractionHand.MAIN_HAND)
                ? avatar.mainArm
                : avatar.mainArm.getOpposite();

        if (Genshin3DWeaponRenderer.submitFirstPersonWeapon(
                poseStack, collector, packedLight, arm, equipProgress, swingProgress)) {
            ci.cancel();
        }
    }
}
