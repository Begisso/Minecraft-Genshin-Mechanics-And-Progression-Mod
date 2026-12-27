package com.genshincraft.enchantment;

/**
 * Mixin bridge on {@code EnchantmentMenu} exposing the expanded 30-bookshelf count,
 * the player's chosen 1st & 2nd enchantments (unlocked at 30 bookshelves),
 * and the 2nd enchantment clue synced via vanilla {@code DataSlot}s.
 */
public interface EnchantmentTableAccess {
    int genshincraft$getBookshelfCount();

    int genshincraft$getChosenEnchantment1();

    int genshincraft$getChosenEnchantment2();

    int genshincraft$getSecondEnchantClue(int slot);

    int genshincraft$getSecondLevelClue(int slot);

    void genshincraft$setChosenEnchantment(int choiceSlot, int enchantRegistryId);
}
