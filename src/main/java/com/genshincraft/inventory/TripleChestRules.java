package com.genshincraft.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Pure rules & layout math for GenshinCraft's Tripled Chest Capacity:
 * - Small Chest: 27 × 3 = 81 slots (3 pages × 27 visible slots)
 * - Double Chest: 81 × 2 = 162 slots (3 pages × 54 visible slots)
 * - All 81 / 162 slots live natively inside {@code ChestBlockEntity} / {@code CompoundContainer},
 *   so Hoppers, Comparators, Shift-Click overflow, Breaking Drops, and NBT World Saves work natively!
 */
public final class TripleChestRules {
    private TripleChestRules() {}

    public static final int VANILLA_SMALL_CHEST_SLOTS = 27;
    public static final int CHEST_CAPACITY_MULTIPLIER = 3;
    public static final int SMALL_CHEST_SLOTS = VANILLA_SMALL_CHEST_SLOTS * CHEST_CAPACITY_MULTIPLIER; // 81
    public static final int DOUBLE_CHEST_SLOTS = SMALL_CHEST_SLOTS * 2; // 162

    // Menu button IDs sent via vanilla ServerboundContainerButtonClickPacket -> AbstractContainerMenu.clickMenuButton
    public static final int BTN_PREV_PAGE = 9001;
    public static final int BTN_NEXT_PAGE = 9002;
    public static final int BTN_JUMP_PAGE_BASE = 9010; // 9010 -> page 0, 9011 -> page 1, 9012 -> page 2

    public static final int TAB_WIDTH = 15;
    public static final int TAB_HEIGHT = 11;
    public static final int TAB_GAP = 2;

    /** Computes how many pages of {@code slotsPerPage} are needed to cover {@code containerSize}. */
    public static int computeTotalPages(int containerSize, int slotsPerPage) {
        if (containerSize <= 0 || slotsPerPage <= 0) return 1;
        return Math.max(1, (containerSize + slotsPerPage - 1) / slotsPerPage);
    }

    /** Clamps a requested page index cleanly to {@code [0, totalPages - 1]}. */
    public static int clampPage(int page, int totalPages) {
        int safeTotal = Math.max(1, totalPages);
        return Math.max(0, Math.min(safeTotal - 1, page));
    }

    /** Maps a visible page-local slot index (0..26 or 0..53) to the backing container's real slot index (0..80 or 0..161). */
    public static int mapSlotIndex(int localSlot, int page, int slotsPerPage, int containerSize) {
        if (containerSize <= 0 || slotsPerPage <= 0) return Math.max(0, localSlot);
        int totalPages = computeTotalPages(containerSize, slotsPerPage);
        if (totalPages <= 1) {
            return Math.max(0, Math.min(containerSize - 1, localSlot));
        }
        int safePage = clampPage(page, totalPages);
        int idx = safePage * slotsPerPage + Math.max(0, localSlot);
        return Math.max(0, Math.min(containerSize - 1, idx));
    }

    /** Computes a bitmask where bit {@code p} is 1 iff page {@code p} currently contains at least one non-empty ItemStack. */
    public static int computePageOccupancyMask(Container container, int slotsPerPage, int totalPages) {
        if (container == null || slotsPerPage <= 0 || totalPages <= 1) return 0;
        int size = container.getContainerSize();
        int mask = 0;
        int cappedPages = Math.min(totalPages, 16);
        for (int p = 0; p < cappedPages; p++) {
            int start = p * slotsPerPage;
            int end = Math.min(size, start + slotsPerPage);
            for (int i = start; i < end; i++) {
                if (!container.getItem(i).isEmpty()) {
                    mask |= (1 << p);
                    break;
                }
            }
        }
        return mask;
    }

    public static boolean isPageOccupied(int occupancyMask, int pageIndex) {
        if (pageIndex < 0 || pageIndex >= 31) return false;
        return (occupancyMask & (1 << pageIndex)) != 0;
    }

    /**
     * Inserts {@code stack} across ALL slots of {@code container} (consolidating matching partial stacks first,
     * then placing into empty slots). Mutates {@code stack} in place and returns true if any items moved.
     */
    public static boolean insertIntoAllPages(Container container, ItemStack stack) {
        if (container == null || stack == null || stack.isEmpty()) return false;
        int size = container.getContainerSize();
        boolean movedAny = false;

        // Pass 1: Merge into existing matching stacks
        if (stack.isStackable()) {
            for (int i = 0; i < size && !stack.isEmpty(); i++) {
                ItemStack existing = container.getItem(i);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
                    int maxStack = Math.min(container.getMaxStackSize(existing), existing.getMaxStackSize());
                    int space = maxStack - existing.getCount();
                    if (space > 0) {
                        int move = Math.min(space, stack.getCount());
                        existing.grow(move);
                        stack.shrink(move);
                        movedAny = true;
                    }
                }
            }
        }

        // Pass 2: Place remainder into empty slots
        for (int i = 0; i < size && !stack.isEmpty(); i++) {
            if (container.getItem(i).isEmpty() && container.canPlaceItem(i, stack)) {
                int maxStack = Math.min(container.getMaxStackSize(stack), stack.getMaxStackSize());
                int move = Math.min(maxStack, stack.getCount());
                container.setItem(i, stack.split(move));
                movedAny = true;
            }
        }

        if (movedAny) {
            container.setChanged();
        }
        return movedAny;
    }

    /** X position of page tab {@code pageIdx} (0..totalPages-1) tucked cleanly on the right of the Chest title bar. */
    public static int pageTabX(int leftPos, int imageWidth, int totalPages, int pageIdx) {
        int totalW = totalPages * TAB_WIDTH + Math.max(0, totalPages - 1) * TAB_GAP;
        int startX = leftPos + imageWidth - 7 - totalW;
        return startX + pageIdx * (TAB_WIDTH + TAB_GAP);
    }

    /** Y position of the page tabs on the Chest title bar. */
    public static int pageTabY(int topPos) {
        return topPos + 4;
    }

    /** Returns the clicked page index (0..totalPages-1), or -1 if no tab was hit. */
    public static int hitPageTab(double mx, double my, int leftPos, int topPos, int imageWidth, int totalPages) {
        if (totalPages <= 1) return -1;
        int ty = pageTabY(topPos);
        if (my < ty || my >= ty + TAB_HEIGHT) return -1;
        for (int p = 0; p < totalPages; p++) {
            int tx = pageTabX(leftPos, imageWidth, totalPages, p);
            if (mx >= tx && mx < tx + TAB_WIDTH) {
                return p;
            }
        }
        return -1;
    }

    /** True when the mouse hovers the Chest title bar (for scroll-wheel page flipping!). */
    public static boolean isChestHeaderHovered(double mx, double my, int leftPos, int topPos, int imageWidth) {
        return mx >= leftPos && mx < leftPos + imageWidth && my >= topPos && my < topPos + 17;
    }
}
