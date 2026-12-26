package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$SlotWrapper")
public abstract class SlotWrapperMixin implements ExpandedClientBridges.SlotWrapperBridge {
    @Shadow
    @Final
    private Slot target;

    @Override
    public Slot genshincraft$getTargetSlot() {
        return this.target;
    }
}
