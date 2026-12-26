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
}
