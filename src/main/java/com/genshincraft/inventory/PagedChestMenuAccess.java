package com.genshincraft.inventory;

import net.minecraft.world.item.ItemStack;

/**
 * Mixin bridge on {@code ChestMenu} exposing tripled Small Chest (81 slots / 3 pages)
 * and Double Chest (162 slots / 3 pages) pagination and multi-page Shift-Click insertion.
 */
public interface PagedChestMenuAccess {
    int genshincraft$getChestPage();

    int genshincraft$getTotalChestPages();

    int genshincraft$getChestOccupancyMask();

    int genshincraft$getChestTotalSlots();

    boolean genshincraft$setChestPage(int targetPage);

    boolean genshincraft$insertIntoOtherChestPages(ItemStack stack);
}
