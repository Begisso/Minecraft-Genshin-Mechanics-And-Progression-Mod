package com.genshincraft.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Paged view slot for Small Chests (81 slots = 3×27) & Double Chests (162 slots = 3×54).
 * Keeps menu slot indices strictly within vanilla's 0..26 / 0..53 range while reading/writing
 * the backing {@code ChestBlockEntity} / {@code CompoundContainer} at {@code localSlot + activePage * slotsPerPage}!
 */
public class PagedChestSlot extends Slot {
    private final PagedChestMenuAccess menuAccess;
    private final int localSlotIndex;
    private final int slotsPerPage;

    public PagedChestSlot(Container container, int localSlotIndex, int x, int y,
                          PagedChestMenuAccess menuAccess, int slotsPerPage) {
        super(container, localSlotIndex, x, y, Slot.Section.CONTAINER);
        this.menuAccess = menuAccess;
        this.localSlotIndex = localSlotIndex;
        this.slotsPerPage = slotsPerPage;
    }

    private int mappedIndex() {
        return TripleChestRules.mapSlotIndex(
                this.localSlotIndex,
                this.menuAccess.genshincraft$getChestPage(),
                this.slotsPerPage,
                this.container.getContainerSize());
    }

    @Override
    public ItemStack getItem() {
        return this.container.getItem(mappedIndex());
    }

    @Override
    public boolean hasItem() {
        return !this.getItem().isEmpty();
    }

    @Override
    public void setByPlayer(ItemStack stack) {
        this.set(stack);
    }

    @Override
    public void setByPlayer(ItemStack stack, ItemStack previous) {
        this.set(stack);
    }

    @Override
    public void set(ItemStack stack) {
        this.container.setItem(mappedIndex(), stack);
        this.setChanged();
    }

    @Override
    public ItemStack remove(int amount) {
        return this.container.removeItem(mappedIndex(), amount);
    }

    @Override
    public int getContainerSlot() {
        return mappedIndex();
    }
}
