package com.genshincraft.inventory;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;

/**
 * Pure rules for unlimited item stack sizes and stacking of non-durability items:
 * - Removes item stack limits (effective cap = 999,999,999, safely below Integer.MAX_VALUE / 2
 *   so stack addition `a + b` can never overflow signed 32-bit int).
 * - Unstackable items of the same type (potions, enchanted books, buckets, stews, boats, minecarts,
 *   totems, saddles, horse armor, beds, cakes, music discs, ender pearls, etc.) all stack cleanly!
 * - Items that have durability (DataComponents.MAX_DAMAGE: tools, weapons, armor, shields, bows,
 *   elytra, etc.) and GenshinCraft's locked party character tokens stay max stack size 1.
 */
public final class StackLimitRules {
    private StackLimitRules() {}

    /** Safely below Integer.MAX_VALUE / 2 (1,073,741,823) to prevent any `a + b` integer overflow. */
    public static final int UNLIMITED_MAX_STACK_SIZE = 999_999_999;

    /** Standard single-click stack quantity given by Creative catalog shift/middle-click. */
    public static final int CREATIVE_PICK_STACK_SIZE = 64;

    /** Pure rule check: true when this item must stay max stack size 1 (has durability or is a locked party token). */
    public static boolean shouldStayUnstackable(boolean hasMaxDamage, boolean isCharacterSlotToken) {
        return hasMaxDamage || isCharacterSlotToken;
    }

    /** Pure effective max stack size computation. */
    public static int computeMaxStackSize(boolean hasMaxDamage, boolean isCharacterSlotToken) {
        return shouldStayUnstackable(hasMaxDamage, isCharacterSlotToken) ? 1 : UNLIMITED_MAX_STACK_SIZE;
    }

    /** Live Minecraft ItemInstance check (covers both ItemStack and ItemStackTemplate). */
    public static int getEffectiveMaxStackSize(ItemInstance instance) {
        if (instance == null) return 1;
        boolean hasDurability = instance.get(DataComponents.MAX_DAMAGE) != null;
        Item item = instance.typeHolder() != null ? instance.typeHolder().value() : null;
        boolean isCharToken = item instanceof CharacterSlotItem;
        return computeMaxStackSize(hasDurability, isCharToken);
    }

    /** Live ItemStack helper returning Creative pick/clone stack count (64 for stackables, 1 for unstackables). */
    public static int getCreativePickCount(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        return Math.min(stack.getMaxStackSize(), CREATIVE_PICK_STACK_SIZE);
    }

    /**
     * Compact human-readable stack count string that fits cleanly inside a 16x16 inventory slot:
     * - 0..999         -> exact integer ("2", "64", "999")
     * - 1,000..9,999   -> 1 decimal K ("1.0K", "9.9K")
     * - 10,000..999,999 -> whole K ("10K", "256K", "999K")
     * - 1,000,000..9,999,999 -> 1 decimal M ("1.0M", "9.9M")
     * - >= 10,000,000  -> whole M ("10M", "999M")
     */
    public static String formatStackCount(int count) {
        if (count < 1_000) {
            return String.valueOf(count);
        }
        if (count < 10_000) {
            int tenths = count / 100; // e.g., 1250 -> 12 -> "1.2K"
            return (tenths / 10) + "." + (tenths % 10) + "K";
        }
        if (count < 1_000_000) {
            return (count / 1_000) + "K";
        }
        if (count < 10_000_000) {
            int tenths = count / 100_000;
            return (tenths / 10) + "." + (tenths % 10) + "M";
        }
        return (count / 1_000_000) + "M";
    }
}
