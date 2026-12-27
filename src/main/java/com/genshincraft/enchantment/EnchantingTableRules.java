package com.genshincraft.enchantment;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantingTableBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Pure & live rules for GenshinCraft's expanded Enchanting Table:
 * - Bookshelf cap raised from 15 -> 30 (scaling max table level smoothly up to 60!).
 * - High enchanting levels (> 30) keep max-level enchantments eligible even above their vanilla maxCost
 *   (so Protection IV, Power V, Flame, Infinity, Feather Falling IV & all 8 Elemental Arrows stay rollable!).
 * - At 30 bookshelves, players unlock choosing the first 2 enchantments directly on the Enchanting Table,
 *   with automatic compatibility validation and vanilla bonus enchantments still rolling on top!
 */
public final class EnchantingTableRules {
    private EnchantingTableRules() {}

    /** Raised from vanilla's 15 bookshelves to 30 bookshelves (max level 60). */
    public static final int MAX_BOOKSHELVES = 30;

    /** Number of bookshelves required to unlock choosing the first 2 enchantments. */
    public static final int DUAL_CHOICE_REQUIRED_BOOKSHELVES = 30;

    /** Pure cap helper for unit tests and live EnchantmentHelper/Menu logic. */
    public static int clampBookshelfCount(int rawBookshelves) {
        return Math.max(0, Math.min(MAX_BOOKSHELVES, rawBookshelves));
    }

    /** Pure check: true when the player has unlocked choosing the first 2 enchantments. */
    public static boolean canChooseTwoEnchantments(int bookshelfCount) {
        return bookshelfCount >= DUAL_CHOICE_REQUIRED_BOOKSHELVES;
    }

    /**
     * Pure expected max cost for enchanting slot 2 (bottom slot) given bookshelf count.
     * Matches vanilla's `Math.max(base, bookshelfCount * 2)` with cap lifted from 15 -> 30 (max 60!).
     */
    public static int maxSlot2LevelForBookshelves(int bookshelfCount) {
        return clampBookshelfCount(bookshelfCount) * 2;
    }

    /**
     * Pure enchantment level resolver used when enchanting power exceeds vanilla's 15-bookshelf range:
     * keeps the enchantment's max level eligible whenever {@code modifiedLevel >= minCost(maxLevel)},
     * so top-tier enchantments never drop out at 16..30 bookshelves!
     */
    public static int resolveLevelForHighPower(int minLevel, int maxLevel, int modifiedLevel,
                                               java.util.function.IntUnaryOperator minCostFn,
                                               java.util.function.IntUnaryOperator maxCostFn) {
        for (int lvl = maxLevel; lvl >= minLevel; lvl--) {
            int minC = minCostFn.applyAsInt(lvl);
            int maxC = maxCostFn.applyAsInt(lvl);
            if (modifiedLevel >= minC && (lvl == maxLevel || modifiedLevel <= maxC)) {
                return lvl;
            }
        }
        return 0;
    }

    /** Live wrapper around {@link #resolveLevelForHighPower} for MC {@link Enchantment}. */
    public static int resolveEnchantmentLevelForPower(Enchantment ench, int modifiedLevel) {
        return resolveLevelForHighPower(
                ench.getMinLevel(), ench.getMaxLevel(), modifiedLevel,
                ench::getMinCost, ench::getMaxCost);
    }

    /**
     * Pure deterministic level chosen for a player-selected enchantment at a given enchanting slot cost
     * and item enchantability (scales smoothly from minLevel on cheap slots up to maxLevel at Lv.60!).
     */
    public static int computeChosenLevelForSlot(int minLevel, int maxLevel, int slotCost, int enchantabilityValue,
                                                java.util.function.IntUnaryOperator minCostFn) {
        int effectivePower = Math.max(1, slotCost + 1 + (Math.max(0, enchantabilityValue) / 4));
        for (int lvl = maxLevel; lvl >= minLevel; lvl--) {
            if (effectivePower >= minCostFn.applyAsInt(lvl)) {
                return lvl;
            }
        }
        return minLevel;
    }

    /** Live wrapper for determining the level of a player-chosen enchantment on {@code stack} at {@code slotCost}. */
    public static int resolveChosenLevelForSlot(Enchantment ench, int slotCost, ItemStack stack) {
        Enchantable enchantable = stack.get(DataComponents.ENCHANTABLE);
        int enchVal = enchantable != null ? enchantable.value() : 10;
        return computeChosenLevelForSlot(ench.getMinLevel(), ench.getMaxLevel(), slotCost, enchVal, ench::getMinCost);
    }

    /** Counts valid bookshelves around an Enchanting Table across all BOOKSHELF_OFFSETS, capped at 30. */
    public static int countValidBookshelves(Level level, BlockPos tablePos) {
        if (level == null || tablePos == null) return 0;
        int count = 0;
        for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
            if (EnchantingTableBlock.isValidBookShelf(level, tablePos, offset)) {
                count++;
                if (count >= MAX_BOOKSHELVES) {
                    return MAX_BOOKSHELVES;
                }
            }
        }
        return count;
    }

    /** Returns true if {@code holder} is eligible in an Enchanting Table for {@code stack}. */
    public static boolean isEligibleForItem(Holder<Enchantment> holder, ItemStack stack) {
        if (holder == null || stack == null || stack.isEmpty()) return false;
        if (stack.is(Items.BOOK)) return true;
        return holder.value().isPrimaryItem(stack);
    }

    /**
     * Collects all Enchanting Table enchantments ({@code #minecraft:in_enchanting_table}) eligible
     * for {@code stack}, sorted alphabetically by localized display name for crisp UI selection.
     */
    public static List<Holder<Enchantment>> getEligibleTableEnchantments(RegistryAccess registryAccess, ItemStack stack) {
        List<Holder<Enchantment>> out = new ArrayList<>();
        if (registryAccess == null || stack == null || stack.isEmpty() || !stack.isEnchantable()) {
            return out;
        }
        Optional<HolderSet.Named<Enchantment>> tableTag = registryAccess
                .lookupOrThrow(Registries.ENCHANTMENT)
                .get(EnchantmentTags.IN_ENCHANTING_TABLE);
        if (tableTag.isEmpty()) return out;

        for (Holder<Enchantment> holder : tableTag.get()) {
            if (isEligibleForItem(holder, stack)) {
                out.add(holder);
            }
        }
        out.sort(Comparator.comparing(h -> h.value().description().getString(), String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Resolves a registry int ID to an eligible enchanting-table Holder for {@code stack}, or null if invalid. */
    public static Holder<Enchantment> resolveValidChosenHolder(HolderGetter.Provider registries, ItemStack stack, int registryId) {
        if (registryId < 0 || registries == null || stack == null || stack.isEmpty()) return null;
        if (!(registries instanceof RegistryAccess ra)) return null;
        Registry<Enchantment> reg = ra.lookupOrThrow(Registries.ENCHANTMENT);
        Optional<HolderSet.Named<Enchantment>> tableTag = reg.get(EnchantmentTags.IN_ENCHANTING_TABLE);
        if (tableTag.isEmpty()) return null;
        IdMap<Holder<Enchantment>> idMap = reg.asHolderIdMap();
        Holder<Enchantment> holder = idMap.byId(registryId);
        if (holder == null || !tableTag.get().contains(holder)) return null;
        return isEligibleForItem(holder, stack) ? holder : null;
    }

    /**
     * Builds the final enchantment list when at 30 bookshelves with 1 or 2 player-chosen enchantments:
     * - Places valid chosen #1 first (at slot-appropriate level)
     * - Places valid chosen #2 second if compatible with #1 (at slot-appropriate level)
     * - Appends compatible bonus enchantments from the vanilla roll behind them
     * - Never strips explicitly chosen enchantments when enchanting a Book!
     */
    public static List<EnchantmentInstance> applyChosenEnchantments(
            List<EnchantmentInstance> vanillaRolled,
            HolderGetter.Provider registries,
            ItemStack stack,
            int slotCost,
            int chosenId1,
            int chosenId2) {
        Holder<Enchantment> h1 = resolveValidChosenHolder(registries, stack, chosenId1);
        Holder<Enchantment> h2 = resolveValidChosenHolder(registries, stack, chosenId2);
        if (h1 != null && h2 != null && !Enchantment.areCompatible(h1, h2)) {
            h2 = null;
        }
        if (h1 == null && h2 == null) {
            return vanillaRolled;
        }

        List<EnchantmentInstance> result = new ArrayList<>();
        if (h1 != null) {
            int lvl1 = resolveChosenLevelForSlot(h1.value(), slotCost, stack);
            result.add(new EnchantmentInstance(h1, lvl1));
        }
        if (h2 != null) {
            int lvl2 = resolveChosenLevelForSlot(h2.value(), slotCost, stack);
            result.add(new EnchantmentInstance(h2, lvl2));
        }

        if (vanillaRolled != null) {
            for (EnchantmentInstance candidate : vanillaRolled) {
                boolean compatible = true;
                for (EnchantmentInstance chosen : result) {
                    if (chosen.enchantment().equals(candidate.enchantment())
                            || !Enchantment.areCompatible(chosen.enchantment(), candidate.enchantment())) {
                        compatible = false;
                        break;
                    }
                }
                if (compatible) {
                    result.add(candidate);
                }
            }
        }
        return result;
    }
}
