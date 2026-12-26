package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.inventory.ExpandedInventoryRules;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Offsets active status effect badges to the right of Bag III whenever the Right Wing is visible
 * so status effects never overlap expanded inventory slots.
 */
@Mixin(EffectsInInventory.class)
public abstract class EffectsInInventoryMixin {
    @Redirect(
            method = {"canSeeEffects", "extractRenderState"},
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;imageWidth:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int genshincraft$shiftEffectsPastRightWing(AbstractContainerScreen<?> screen) {
        if (screen instanceof ExpandedClientBridges.ExpandedScreenBridge bridge) {
            int baseWidth = bridge.genshincraft$getImageWidth();
            ExpandedInventoryRules.WingLayout layout = bridge.genshincraft$getWingLayout();
            if (layout != null && layout.showRightPanel()) {
                return baseWidth + ExpandedInventoryRules.WING_GAP + ExpandedInventoryRules.WING_PANEL_WIDTH;
            }
            return baseWidth;
        }
        return 176;
    }
}
