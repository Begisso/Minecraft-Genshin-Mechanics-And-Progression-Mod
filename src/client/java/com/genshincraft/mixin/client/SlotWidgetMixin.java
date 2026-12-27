package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.inventory.ExpandedWingSlot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps ExpandedWingSlot SlotWidgets synchronized to their dynamically computed wing screen coordinates
 * whenever AbstractContainerScreen.updateScreenPositions() invokes SlotGroup.updateX(leftPos).
 */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin extends AbstractWidget {
    @Shadow
    @Final
    private Slot slot;

    protected SlotWidgetMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "updateX", at = @At("HEAD"), cancellable = true)
    private void genshincraft$applyDynamicWingCoords(int leftPos, CallbackInfo ci) {
        if (ExpandedClientBridges.isCreativeWrappedElytraSlot(this.slot)) {
            this.setX(leftPos + 127 - 1);
            ci.cancel();
            return;
        }
        ExpandedWingSlot wing = ExpandedClientBridges.unwrapWingSlot(this.slot);
        if (wing != null && wing.hasUiCoords()) {
            this.setPosition(wing.getUiScreenX() - 1, wing.getUiScreenY() - 1);
            ci.cancel();
        }
    }
}
