package com.genshincraft.mixin;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class ScreenHandlerMixin {
    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Shadow
    public abstract net.minecraft.world.item.ItemStack getCarried();

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$lockCharacterSlotsInScreens(int slotIndex, int button, ContainerInput input,
                                                          Player player, CallbackInfo ci) {
        if (input == ContainerInput.SWAP && button >= 0 && button < 4) {
            ci.cancel();
            return;
        }
        if (this.getCarried().getItem() instanceof CharacterSlotItem) {
            ci.cancel();
            return;
        }
        if (slotIndex >= 0 && slotIndex < this.slots.size()) {
            Slot slot = this.slots.get(slotIndex);
            if (slot != null && slot.getItem().getItem() instanceof CharacterSlotItem) {
                ci.cancel();
            }
        }
    }
}
