package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Keeps clicking inside Bag II / Bag III wings on Creative Mode's Survival Inventory tab
 *    from dropping carried items (`hasClickedOutside`).
 * 2) Makes Creative catalog Shift-Click / Middle-Click / Hotbar-Swap / Ctrl+Q spawn clean stacks
 *    of 64 (or 1 for durability items), with repeated Shift-Clicks incrementing by +64, instead of
 *    spawning 999,999,999 in a single click!
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void genshincraft$creativeWingsCountAsInside(double mx, double my, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ExpandedClientBridges.ExpandedScreenBridge bridge) {
            ExpandedInventoryRules.WingLayout layout = bridge.genshincraft$getWingLayout();
            if (layout != null && layout.containsPoint(mx, my)) {
                cir.setReturnValue(false);
            }
        }
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 1)
    )
    private int genshincraft$creativeSwapPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 2)
    )
    private int genshincraft$creativeClonePickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 3)
    )
    private int genshincraft$creativeThrowPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 4)
    )
    private int genshincraft$creativeShiftClickIncrementCount(ItemStack carried) {
        int pick = StackLimitRules.getCreativePickCount(carried);
        if (pick <= 1) return 1;
        return Math.min(carried.getMaxStackSize(), carried.getCount() + pick);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 6)
    )
    private int genshincraft$creativeEmptyCursorShiftPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }
}
