package com.genshincraft.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;

/**
 * Real container Slot backed by Player Inventory indices 43..114 (Bag II = wing 0, Bag III = wing 1).
 * Tracks client-side screen coordinates and active visibility dynamically so wings work cleanly
 * across ALL container screens (Inventory, Chest, Crafting, Furnace, Merchant, Creative, etc.)
 * and automatically adapt when the Recipe Book opens or the screen is narrow.
 */
public class ExpandedWingSlot extends Slot {
    private final int wingIndex; // 0 = Bag II (Left), 1 = Bag III (Right)
    private final int wingCol;   // 0..5
    private final int wingRow;   // 0..5

    private boolean uiActive = true;
    private int uiScreenX;
    private int uiScreenY;
    private boolean hasUiCoords = false;

    public ExpandedWingSlot(Container container, int containerSlot, int defaultX, int defaultY,
                            int wingIndex, int wingCol, int wingRow) {
        super(container, containerSlot, defaultX, defaultY, Slot.Section.INVENTORY);
        this.wingIndex = wingIndex;
        this.wingCol = wingCol;
        this.wingRow = wingRow;
    }

    public int getWingIndex() {
        return wingIndex;
    }

    public int getWingCol() {
        return wingCol;
    }

    public int getWingRow() {
        return wingRow;
    }

    public void setUiState(boolean active, int screenX, int screenY) {
        this.uiActive = active;
        this.uiScreenX = screenX;
        this.uiScreenY = screenY;
        this.hasUiCoords = true;
    }

    public boolean hasUiCoords() {
        return hasUiCoords;
    }

    public int getUiScreenX() {
        return uiScreenX;
    }

    public int getUiScreenY() {
        return uiScreenY;
    }

    @Override
    public boolean isActive() {
        return uiActive;
    }
}
