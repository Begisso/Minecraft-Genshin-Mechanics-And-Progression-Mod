package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps Creative middle-click cloning (`Slot.safeClone`) at a comfortable 64 per click (or 1 for
 * durability items) instead of spawning 999,999,999 items in one click, while still allowing the
 * player to stack infinitely!
 */
@Mixin(Slot.class)
public abstract class SlotMixin {
    @Shadow
    public abstract ItemStack getItem();

    @Inject(method = "safeClone", at = @At("HEAD"), cancellable = true)
    private void genshincraft$cleanCreativeCloneCount(Player player, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack stack = this.getItem();
        if (!stack.isEmpty()) {
            cir.setReturnValue(stack.copyWithCount(StackLimitRules.getCreativePickCount(stack)));
        }
    }
}
