package com.genshincraft.mixin;

import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents mutating shared BUNDLE_CONTENTS when multiple identical Bundles are stacked together
 * (count > 1), eliminating any possibility of item duplication while still allowing Bundles to stack!
 */
@Mixin(BundleItem.class)
public abstract class BundleItemMixin {
    @Inject(method = "overrideStackedOnOther", at = @At("HEAD"), cancellable = true)
    private void genshincraft$guardStackedBundleInsert(ItemStack bundleStack, Slot slot, ClickAction action,
                                                       Player player, CallbackInfoReturnable<Boolean> cir) {
        if (bundleStack.getCount() > 1) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "overrideOtherStackedOnMe", at = @At("HEAD"), cancellable = true)
    private void genshincraft$guardStackedBundleReceive(ItemStack bundleStack, ItemStack other, Slot slot,
                                                        ClickAction action, Player player, SlotAccess access,
                                                        CallbackInfoReturnable<Boolean> cir) {
        if (bundleStack.getCount() > 1) {
            cir.setReturnValue(false);
        }
    }
}
