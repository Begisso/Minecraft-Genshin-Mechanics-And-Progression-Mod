package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lifts Container.getMaxStackSize()'s vanilla default cap (99) so chests, player inventories,
 * barrels, hoppers, shulker boxes, furnaces, and ender chests all support unlimited item stacks!
 * Single-item slots that explicitly override getMaxStackSize() (like BrewingStand PotionSlot = 1)
 * keep their exact vanilla overrides.
 */
@Mixin(Container.class)
public interface ContainerMixin {
    @Inject(method = "getMaxStackSize()I", at = @At("HEAD"), cancellable = true)
    private void genshincraft$unlimitedContainerMaxStackSize(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(StackLimitRules.UNLIMITED_MAX_STACK_SIZE);
    }
}
