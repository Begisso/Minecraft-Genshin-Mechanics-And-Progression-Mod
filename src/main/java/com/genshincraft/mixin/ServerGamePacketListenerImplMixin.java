package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1) Prevents soulbound Character Slot tokens (hotbar slots 1-4) from ever being swapped into the off-hand
 *    when the player presses F (SWAP_ITEM_WITH_OFFHAND), keeping off-hand free for shields, totems, torches, etc.
 * 2) Prevents Frozen players from performing ANY world/item/entity action (mining, placing, drinking/eating, attacking).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Unique
    private boolean genshincraft$isPlayerFrozen() {
        if (this.player == null || this.player.isDeadOrDying() || this.player.isSpectator()) return false;
        AuraState aura = GenshinAttachments.getAuraIfPresent(this.player);
        return aura != null && aura.isFrozen();
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void genshincraft$preventCharacterOffhandSwapOrFrozenAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (genshincraft$isPlayerFrozen()) {
            ci.cancel();
            return;
        }
        int sel = this.player.getInventory().getSelectedSlot();
        ServerboundPlayerActionPacket.Action action = packet.getAction();
        // While on Genshin Team hotbar slots 1-4 (indices 0..3), players CANNOT break blocks!
        if (sel >= 0 && sel < 4 && (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                || action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                || action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK)) {
            ci.cancel();
            return;
        }
        if (action != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) {
            return;
        }
        if ((sel >= 0 && sel < 4)
                || this.player.getMainHandItem().getItem() instanceof CharacterSlotItem
                || this.player.getOffhandItem().getItem() instanceof CharacterSlotItem) {
            ci.cancel();
            this.player.inventoryMenu.sendAllDataToRemote();
        }
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockUseItemWhileFrozen(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (genshincraft$isPlayerFrozen()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockUseItemOnWhileFrozen(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (genshincraft$isPlayerFrozen()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockInteractWhileFrozen(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (genshincraft$isPlayerFrozen()) {
            ci.cancel();
        }
    }

    /** Allow Creative Mode Survival Inventory tab to set all 108 inventory slots + extra 3×3 craft & Elytra slots (menu indices 1..123). */
    @ModifyConstant(method = "handleSetCreativeModeSlot", constant = @Constant(intValue = 45))
    private int genshincraft$expandCreativeMaxSlotIndex(int original) {
        return 45 + com.genshincraft.inventory.ExpandedInventoryRules.EXTRA_SLOTS_COUNT + 6;
    }
}
