package com.genshincraft.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** Mixin access bridge for accessing the 72 extra inventory slots stored inside Player Inventory. */
public interface ExpandedInventoryAccess {
    NonNullList<ItemStack> genshincraft$getExtraItems();
}
