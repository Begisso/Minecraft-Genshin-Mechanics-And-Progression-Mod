package com.genshincraft.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Upgrades the default player InventoryMenu crafting grid from 2×2 to a full 3×3 crafting table grid!
 */
@Mixin(AbstractCraftingMenu.class)
public abstract class AbstractCraftingMenuMixin {
    @Mutable @Shadow @Final private int width;
    @Mutable @Shadow @Final private int height;
    @Mutable @Shadow @Final protected CraftingContainer craftSlots;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$upgradeInventoryCraftingGridTo3x3(net.minecraft.world.inventory.MenuType<?> menuType,
                                                               int containerId, int w, int h, CallbackInfo ci) {
        if ((Object) this instanceof InventoryMenu) {
            this.width = 3;
            this.height = 3;
            this.craftSlots = new TransientCraftingContainer((AbstractContainerMenu) (Object) this, 3, 3);
        }
    }
}
