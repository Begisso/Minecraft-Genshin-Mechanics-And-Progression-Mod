package com.genshincraft.client.inventory;

import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.ExpandedWingSlot;
import net.minecraft.world.inventory.Slot;

/** Client-side bridge helpers shared across container screen, slot widget, creative tab, and effects mixins. */
public final class ExpandedClientBridges {
    private ExpandedClientBridges() {}

    public interface SlotWrapperBridge {
        Slot genshincraft$getTargetSlot();
    }

    public interface RecipeBookScreenBridge {
        boolean genshincraft$isRecipeBookVisible();
    }

    public interface ExpandedScreenBridge {
        ExpandedInventoryRules.WingLayout genshincraft$getWingLayout();
        int genshincraft$getImageWidth();
        boolean genshincraft$handleWingHeaderClick(double mx, double my, int modifiers);
        boolean genshincraft$handleWingHeaderScroll(double mx, double my, double scrollY);
    }

    public static ExpandedWingSlot unwrapWingSlot(Slot slot) {
        if (slot instanceof ExpandedWingSlot wing) {
            return wing;
        }
        if (slot instanceof SlotWrapperBridge bridge && bridge.genshincraft$getTargetSlot() instanceof ExpandedWingSlot wing) {
            return wing;
        }
        return null;
    }

    public static Slot unwrapTargetSlot(Slot slot) {
        if (slot instanceof SlotWrapperBridge bridge && bridge.genshincraft$getTargetSlot() != null) {
            return bridge.genshincraft$getTargetSlot();
        }
        return slot;
    }

    public static boolean isCreativeWrappedElytraSlot(Slot slot) {
        return slot instanceof SlotWrapperBridge bridge
                && bridge.genshincraft$getTargetSlot() instanceof com.genshincraft.inventory.ElytraEquipmentSlot;
    }

    public static boolean isCreativeWrappedCraftSlot(Slot slot) {
        return slot instanceof SlotWrapperBridge bridge
                && bridge.genshincraft$getTargetSlot() != null
                && bridge.genshincraft$getTargetSlot().container instanceof net.minecraft.world.inventory.CraftingContainer;
    }
}
