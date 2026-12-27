package com.genshincraft.mixin.client;

import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * Fixes Expanded Inventory Wings (Bag II on Left, Bag III on Right) blocking clicks in container screens!
 * Because ExpandedWingSlot shares {@code Slot.Section.INVENTORY} with the main inventory, the
 * {@code SlotGroup}'s rectangular bounding box spans across the entire screen from Bag II to Bag III,
 * covering central screen widgets (Enchanting Table option buttons, Anvil text box, Beacon buttons,
 * Villager trade buttons, Stonecutter recipes, Loom patterns).
 * Overriding {@code isMouseOver} to test actual active {@code SlotWidget} children ensures clicks and
 * scrolls in the gap between the wings pass straight through to the underlying screen buttons!
 */
@Mixin(SlotGroup.class)
public abstract class SlotGroupMixin extends AbstractContainerWidget {
    @Shadow
    @Final
    private List<SlotWidget> slots;

    protected SlotGroupMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        if (!super.isMouseOver(mx, my)) {
            return false;
        }
        for (SlotWidget sw : this.slots) {
            if (sw.slot().isActive() && sw.isMouseOver(mx, my)) {
                return true;
            }
        }
        return false;
    }
}
