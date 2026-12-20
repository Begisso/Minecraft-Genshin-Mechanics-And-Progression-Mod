package com.genshincraft.mixin;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents soulbound Character Slot tokens (hotbar slots 1-4) from ever being swapped into the off-hand
 * when the player presses F (SWAP_ITEM_WITH_OFFHAND), keeping off-hand free for shields, totems, torches, etc.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void genshincraft$preventCharacterOffhandSwap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (packet.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) {
            return;
        }
        int sel = this.player.getInventory().getSelectedSlot();
        if ((sel >= 0 && sel < 4)
                || this.player.getMainHandItem().getItem() instanceof CharacterSlotItem
                || this.player.getOffhandItem().getItem() instanceof CharacterSlotItem) {
            ci.cancel();
            this.player.inventoryMenu.sendAllDataToRemote();
        }
    }
}
