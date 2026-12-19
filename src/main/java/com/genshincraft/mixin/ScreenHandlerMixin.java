package com.genshincraft.mixin;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents clicking, swapping (1-4 keys), throwing, or shift-clicking locked CharacterSlotItems
 * out of hotbar slots 1-4 in any inventory/chest screen.
 */
@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerMixin {
    @Shadow
    @Final
    public DefaultedList<Slot> slots;

    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void genshincraft$lockCharacterSlotsInScreens(int slotIndex, int button, SlotActionType actionType,
                                                          PlayerEntity player, CallbackInfo ci) {
        // Block hotbar-swap action targeting hotbar indices 0..3
        if (actionType == SlotActionType.SWAP && button >= 0 && button < 4) {
            ci.cancel();
            return;
        }
        if (slotIndex >= 0 && slotIndex < this.slots.size()) {
            Slot slot = this.slots.get(slotIndex);
            if (slot != null && slot.getStack().getItem() instanceof CharacterSlotItem) {
                ci.cancel();
            }
        }
    }
}
