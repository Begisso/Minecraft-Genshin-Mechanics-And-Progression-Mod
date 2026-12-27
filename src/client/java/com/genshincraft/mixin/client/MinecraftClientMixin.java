package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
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
        if (this.player != null && ClientGenshinState.isEntityFrozen(this.player.getId())) {
            ci.cancel();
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
