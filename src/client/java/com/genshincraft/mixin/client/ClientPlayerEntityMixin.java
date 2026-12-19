package com.genshincraft.mixin.client;

import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Since hotbar slots 1-4 are soulbound character tokens and cannot be dropped,
 * pressing Q while holding a character slot casts your Elemental Burst (Ultimate)!
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$qCastsBurstOnCharacterSlot(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        int slot = self.getInventory().selectedSlot;
        ItemStack held = self.getInventory().getStack(slot);
        if (slot >= 0 && slot < 4 && held.getItem() instanceof CharacterSlotItem) {
            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
            cir.setReturnValue(false);
        }
    }
}
