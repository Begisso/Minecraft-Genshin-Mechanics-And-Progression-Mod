package com.genshincraft.mixin;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Protects permanent party hotbar slots 1-4 (indices 0-3) from being dropped on Q or lost on death!
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow
    public int selectedSlot;

    @Shadow
    public abstract ItemStack getStack(int slot);

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$preventDroppingCharacterSlot(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        if (this.selectedSlot >= 0 && this.selectedSlot < 4) {
            ItemStack st = this.getStack(this.selectedSlot);
            if (st.getItem() instanceof CharacterSlotItem) {
                cir.setReturnValue(ItemStack.EMPTY);
            }
        }
    }

    @Inject(method = "dropAll", at = @At("HEAD"))
    private void genshincraft$preserveCharacterSlotsBeforeDropAll(CallbackInfo ci) {
        PlayerInventory self = (PlayerInventory) (Object) this;
        // Temporarily clear CharacterSlotItem tokens so they are never spawned as dropped entities on death
        // (PartyManager immediately restores them from soulbound PlayerGenshinData on respawn!)
        for (int i = 0; i < 4; i++) {
            if (self.main.get(i).getItem() instanceof CharacterSlotItem) {
                self.main.set(i, ItemStack.EMPTY);
            }
        }
    }
}
