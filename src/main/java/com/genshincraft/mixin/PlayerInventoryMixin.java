package com.genshincraft.mixin;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow
    public abstract int getSelectedSlot();

    @Shadow
    public abstract ItemStack getItem(int slot);

    @Shadow
    public abstract void setItem(int slot, ItemStack stack);

    @Shadow
    public abstract int getContainerSize();

    @Inject(method = "removeFromSelected", at = @At("HEAD"), cancellable = true)
    private void genshincraft$preventDroppingCharacterSlot(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        int sel = this.getSelectedSlot();
        if (sel >= 0 && sel < 4) {
            ItemStack st = this.getItem(sel);
            if (st.getItem() instanceof CharacterSlotItem) {
                cir.setReturnValue(ItemStack.EMPTY);
            }
        }
    }

    @Inject(method = "dropAll", at = @At("HEAD"))
    private void genshincraft$preserveCharacterSlotsBeforeDropAll(CallbackInfo ci) {
        for (int i = 0; i < this.getContainerSize(); i++) {
            if (this.getItem(i).getItem() instanceof CharacterSlotItem) {
                this.setItem(i, ItemStack.EMPTY);
            }
        }
    }
}
