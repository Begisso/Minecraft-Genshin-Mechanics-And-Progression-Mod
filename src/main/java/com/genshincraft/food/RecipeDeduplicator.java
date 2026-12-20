package com.genshincraft.food;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.item.ModItems;
import com.genshincraft.item.RecipeScrollItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Guarantees that ALREADY-LEARNED cooking recipes NEVER linger in chests or traders:
 * - Newly generated chests only roll unlearned recipes (and stop spawning once all 120 are learned).
 * - Already-existing chests: when opened by a player, any Recipe Scroll whose recipe they already know
 *   is immediately replaced with an unlearned recipe (or removed once all 120 are learned!).
 * - Cook (Butcher) Villagers: when a player opens their trades, any Recipe Scroll trade whose recipe
 *   is blank or already learned is dynamically replaced with a distinct unlearned recipe (or filtered out
 *   once all 120 are learned!).
 */
public final class RecipeDeduplicator {
    private static final Random RNG = new Random();

    private RecipeDeduplicator() {}

    /** Scans a newly opened container menu (chests, barrels, etc.) and replaces any learned Recipe Scrolls! */
    public static void refreshContainerForPlayer(ServerPlayer player, AbstractContainerMenu menu) {
        if (player == null || menu == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        Set<String> learned = data.unlockedRecipes;
        Set<String> assignedHere = new HashSet<>();

        for (Slot slot : menu.slots) {
            // Only replace inside non-player containers (chests, barrels, shulkers, etc.)
            if (slot.container == player.getInventory()) continue;
            ItemStack st = slot.getItem();
            if (st.isEmpty() || !st.is(ModItems.RECIPE_SCROLL)) continue;

            String existingId = RecipeScrollItem.getRecipeId(st);
            boolean needsReplace = existingId.isEmpty()
                    || !FoodRegistry.exists(existingId)
                    || learned.contains(existingId)
                    || assignedHere.contains(existingId);

            if (needsReplace) {
                FoodDef fresh = FoodRegistry.pickRandomUnlearned(learned, assignedHere, 1, 5, RNG);
                if (fresh != null) {
                    RecipeScrollItem.setRecipeId(st, fresh.id());
                    assignedHere.add(fresh.id());
                    slot.setChanged();
                } else {
                    // Player has learned EVERY recipe in the game -> remove scroll cleanly!
                    slot.set(ItemStack.EMPTY);
                }
            } else {
                assignedHere.add(existingId);
            }
        }
    }

    /** Scans a Cook/Butcher Villager's MerchantOffers and replaces any learned/blank Recipe Scrolls! */
    public static MerchantOffers refreshMerchantOffersForPlayer(ServerPlayer player, MerchantOffers original) {
        if (player == null || original == null || original.isEmpty()) return original;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        Set<String> learned = data.unlockedRecipes;
        Set<String> offeredHere = new HashSet<>();
        MerchantOffers filtered = new MerchantOffers();

        for (MerchantOffer offer : original) {
            ItemStack result = offer.getResult();
            if (!result.isEmpty() && result.is(ModItems.RECIPE_SCROLL)) {
                String existingId = RecipeScrollItem.getRecipeId(result);
                boolean needsReplace = existingId.isEmpty()
                        || !FoodRegistry.exists(existingId)
                        || learned.contains(existingId)
                        || offeredHere.contains(existingId);

                if (needsReplace) {
                    FoodDef fresh = FoodRegistry.pickRandomUnlearned(learned, offeredHere, 1, 5, RNG);
                    if (fresh == null) {
                        // All 120 recipes learned -> stop offering recipe scrolls!
                        continue;
                    }
                    RecipeScrollItem.setRecipeId(result, fresh.id());
                    offeredHere.add(fresh.id());
                } else {
                    offeredHere.add(existingId);
                }
            }
            filtered.add(offer);
        }
        return filtered;
    }

    /** Convenience overload for direct Container scanning. */
    public static void refreshRawContainer(ServerPlayer player, Container container) {
        if (player == null || container == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        Set<String> learned = data.unlockedRecipes;
        Set<String> assignedHere = new HashSet<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack st = container.getItem(i);
            if (st.isEmpty() || !st.is(ModItems.RECIPE_SCROLL)) continue;
            String id = RecipeScrollItem.getRecipeId(st);
            if (id.isEmpty() || !FoodRegistry.exists(id) || learned.contains(id) || assignedHere.contains(id)) {
                FoodDef fresh = FoodRegistry.pickRandomUnlearned(learned, assignedHere, 1, 5, RNG);
                if (fresh != null) {
                    RecipeScrollItem.setRecipeId(st, fresh.id());
                    assignedHere.add(fresh.id());
                    container.setChanged();
                } else {
                    container.setItem(i, ItemStack.EMPTY);
                }
            } else {
                assignedHere.add(id);
            }
        }
    }
}
