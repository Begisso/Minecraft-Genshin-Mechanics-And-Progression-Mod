package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.item.DomainSealItem;
import com.genshincraft.item.PrototypeBilletItem;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Suppresses vanilla block-breaking / swing while on Party Character slots 1-4 (indices 0..3)
 *    so Left-Click (tap = Normal Attack, hold = Charged Attack) drives Genshin combat cleanly
 *    and NEVER breaks blocks while on slot 1-4!
 * 2) Prevents Frozen players from attacking, mining, or using items on the client.
 * 3) Supports physical Shift (Left/Right Shift) AND Crouch (Ctrl) + Right-Click for switching
 *    Prototype Billet & Domain Seal recipes, since GenshinCraft remaps Shift to Dash/Sprint!
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;

    @Shadow
    @Nullable
    public MultiPlayerGameMode gameMode;

    @Shadow
    @Final
    public Gui gui;

    @Shadow
    private int rightClickDelay;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$overrideVanillaSwingOnCharacterSlot(CallbackInfoReturnable<Boolean> cir) {
        if (this.player == null || this.gui.screen() != null) return;
        if (ClientGenshinState.isEntityFrozen(this.player.getId())) {
            cir.setReturnValue(false);
            return;
        }
        int slot = this.player.getInventory().getSelectedSlot();
        if (slot >= 0 && slot < 4) {
            if (this.gameMode != null) this.gameMode.stopDestroyBlock();
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockContinueAttackWhileFrozenOrTeamSlot(boolean leftClick, CallbackInfo ci) {
        if (this.player == null) return;
        int slot = this.player.getInventory().getSelectedSlot();
        if (ClientGenshinState.isEntityFrozen(this.player.getId()) || (slot >= 0 && slot < 4)) {
            if (this.gameMode != null) this.gameMode.stopDestroyBlock();
            ci.cancel();
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockStartUseItemWhileFrozen(CallbackInfo ci) {
        if (this.player == null) return;
        if (ClientGenshinState.isEntityFrozen(this.player.getId())) {
            ci.cancel();
            return;
        }
        boolean physicalShift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        boolean crouchOrShift = physicalShift || this.player.isShiftKeyDown();
        if (!crouchOrShift) return;

        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = this.player.getItemInHand(hand);
            if (held.getItem() instanceof PrototypeBilletItem) {
                this.rightClickDelay = 4;
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload(
                        "CYCLE_BILLET_RECIPE", hand == InteractionHand.OFF_HAND ? "OFF" : "MAIN", "", 0));
                ci.cancel();
                return;
            }
            if (held.getItem() instanceof DomainSealItem) {
                this.rightClickDelay = 4;
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload(
                        "CYCLE_DOMAIN_SEAL", hand == InteractionHand.OFF_HAND ? "OFF" : "MAIN", "", 0));
                ci.cancel();
                return;
            }
        }
    }

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void genshincraft$highlightUltravioletTargets(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity != null
                && (ClientGenshinState.getEntityStatusFlags(entity.getId()) & GenshinNetworking.AURA_FLAG_ULTRAVIOLET) != 0) {
            cir.setReturnValue(true);
        }
    }
}
