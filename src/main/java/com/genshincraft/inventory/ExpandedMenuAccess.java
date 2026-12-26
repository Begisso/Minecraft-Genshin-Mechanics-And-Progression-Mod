package com.genshincraft.inventory;

import net.minecraft.world.entity.player.Inventory;

/** Mixin access bridge on AbstractContainerMenu to attach & query the 72 expanded Bag II & Bag III slots. */
public interface ExpandedMenuAccess {
    boolean genshincraft$hasExpandedSlots();
    int genshincraft$getExtraSlotStart();
    int genshincraft$getFirstPlayerInvMenuSlot();
    void genshincraft$attachExpandedSlots(Inventory playerInventory);
}
