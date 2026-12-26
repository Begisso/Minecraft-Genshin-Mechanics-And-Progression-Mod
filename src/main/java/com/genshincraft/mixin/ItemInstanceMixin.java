package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.world.item.ItemInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Removes stack limits on all non-durability items (including normally unstackable items like
 * potions, enchanted books, buckets, stews, totems, boats, minecarts, saddles, beds, cakes, etc.)
 * while keeping items with durability (DataComponents.MAX_DAMAGE) and GenshinCraft's locked party
 * character slot tokens at max stack size 1.
 */
@Mixin(ItemInstance.class)
public interface ItemInstanceMixin {
    @Inject(method = "getMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void genshincraft$unlimitedStackSize(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(StackLimitRules.getEffectiveMaxStackSize((ItemInstance) this));
    }
}
