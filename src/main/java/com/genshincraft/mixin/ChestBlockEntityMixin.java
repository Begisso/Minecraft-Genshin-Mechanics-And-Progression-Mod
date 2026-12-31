package com.genshincraft.mixin;

import com.genshincraft.inventory.TripleChestRules;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Triples every Small Chest's real backing inventory from 27 -> 81 slots!
 * Because Double Chests use vanilla {@code CompoundContainer(first, second)},
 * Double Chests automatically become 81 + 81 = 162 slots (double of a Small Chest!),
 * with 100% native Hopper, Comparator, Drop-on-Break, and NBT persistence support!
 */
@Mixin(ChestBlockEntity.class)
public abstract class ChestBlockEntityMixin {

    @Shadow
    private NonNullList<ItemStack> items;

    @ModifyConstant(
            method = "<init>(Lnet/minecraft/world/level/block/entity/BlockEntityType;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            constant = @Constant(intValue = 27)
    )
    private int genshincraft$tripleSmallChestItemsSize(int original) {
        return TripleChestRules.SMALL_CHEST_SLOTS;
    }

    @Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
    private void genshincraft$returnTripledChestSize(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(TripleChestRules.SMALL_CHEST_SLOTS);
    }

    @Inject(method = "setItems", at = @At("HEAD"), cancellable = true)
    private void genshincraft$ensurePadded81SlotItems(NonNullList<ItemStack> newItems, CallbackInfo ci) {
        if (newItems != null && newItems.size() < TripleChestRules.SMALL_CHEST_SLOTS) {
            NonNullList<ItemStack> padded = NonNullList.withSize(TripleChestRules.SMALL_CHEST_SLOTS, ItemStack.EMPTY);
            for (int i = 0; i < newItems.size(); i++) {
                padded.set(i, newItems.get(i));
            }
            this.items = padded;
            ci.cancel();
        }
    }
}
