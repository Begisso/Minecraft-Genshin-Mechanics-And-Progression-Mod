package com.genshincraft.mixin;

import com.genshincraft.enchantment.EnchantingTableRules;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 1) Raises Enchanting Table bookshelf cap from 15 -> 30 in {@code EnchantmentHelper.getEnchantmentCost}
 *    (scaling maximum enchanting level smoothly from 30 -> 60).
 * 2) Prevents max-level enchantments (Protection IV, Power V, Flame, Infinity, Feather Falling IV,
 *    and GenshinCraft's Elemental Arrows) from falling out of the pool when enchanting power > 30!
 */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {

    @ModifyConstant(method = "getEnchantmentCost", constant = @Constant(intValue = 15))
    private static int genshincraft$raiseBookshelfCapTo30(int original) {
        return EnchantingTableRules.MAX_BOOKSHELVES;
    }

    @Inject(method = "getAvailableEnchantmentResults", at = @At("HEAD"), cancellable = true)
    private static void genshincraft$preserveMaxLevelEnchantmentsAbove30(
            int level, ItemStack stack, Stream<Holder<Enchantment>> possibleEnchantments,
            CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        if (level <= 30) {
            return;
        }
        List<EnchantmentInstance> out = new ArrayList<>();
        boolean isBook = stack.is(Items.BOOK);
        possibleEnchantments
                .filter(h -> isBook || h.value().isPrimaryItem(stack))
                .forEach(h -> {
                    int resolved = EnchantingTableRules.resolveEnchantmentLevelForPower(h.value(), level);
                    if (resolved > 0) {
                        out.add(new EnchantmentInstance(h, resolved));
                    }
                });
        cir.setReturnValue(out);
    }
}
