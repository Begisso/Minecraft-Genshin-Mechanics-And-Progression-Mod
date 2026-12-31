package com.genshincraft.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;

/** Mixin access bridge for GenshinCraft's Infinite Paged Player Inventory (72 slots/page) & dedicated Elytra slot. */
public interface ExpandedInventoryAccess {
    NonNullList<ItemStack> genshincraft$getExtraItems();
    ItemStack genshincraft$getElytraItem();
    void genshincraft$setElytraItem(ItemStack stack);

    List<NonNullList<ItemStack>> genshincraft$getAllPages();
    int genshincraft$getCurrentPage();
    int genshincraft$getHighestNonEmptyPage();
    int genshincraft$getTotalDisplayPages();
    int genshincraft$setCurrentPage(int requestedPage);
    boolean genshincraft$insertIntoBackgroundOrNewPages(ItemStack stack);
    long genshincraft$countBackgroundPageMora();
    int genshincraft$countBackgroundPageItem(Item item);
    void genshincraft$saveExtraPages(ValueOutput output);
    void genshincraft$loadExtraPages(ValueInput input);
}
