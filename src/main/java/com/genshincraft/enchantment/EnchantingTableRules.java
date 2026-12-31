package com.genshincraft.enchantment;

import com.genshincraft.progression.WorldLevelProgression;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantingTableBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Pure & live rules for GenshinCraft's expanded Enchanting Table:
 * - Bookshelf cap raised from 15 -> 30 (scaling max table level smoothly up to 60!).
 * - High enchanting levels (> 30) keep max-level enchantments eligible even above their vanilla maxCost.
 * - At 30 bookshelves, players unlock TWO major abilities:
 *   1) Fresh Enchanting: Choose the first 2 enchantments directly on the Enchanting Table, with vanilla bonuses rolling on top!
 *   2) Tier Upgrading on Already-Enchanted Gear (and Enchanted Books!): Place already-enchanted items in the table at 30 books
 *      to upgrade existing enchantment tiers up to {@code baseMaxLevel + World Level}, with full 1st & 2nd chooser targeting!
 */
public final class EnchantingTableRules {
    private EnchantingTableRules() {}

    /** Raised from vanilla's 15 bookshelves to 30 bookshelves (max level 60). */
    public static final int MAX_BOOKSHELVES = 30;

    /** Number of bookshelves required to unlock choosing the first 2 enchantments & tier upgrading. */
    public static final int DUAL_CHOICE_REQUIRED_BOOKSHELVES = 30;

    /** Pure cap helper for unit tests and live EnchantmentHelper/Menu logic. */
    public static int clampBookshelfCount(int rawBookshelves) {
        return Math.max(0, Math.min(MAX_BOOKSHELVES, rawBookshelves));
    }

    /** Pure check: true when the player has unlocked choosing the first 2 enchantments. */
    public static boolean canChooseTwoEnchantments(int bookshelfCount) {
        return bookshelfCount >= DUAL_CHOICE_REQUIRED_BOOKSHELVES;
    }

    /** Pure check: true when the player has unlocked 30-bookshelf tier upgrading on already-enchanted gear. */
    public static boolean canUpgradeEnchantedGear(int bookshelfCount) {
        return bookshelfCount >= DUAL_CHOICE_REQUIRED_BOOKSHELVES;
    }

    /**
     * Pure expected max cost for enchanting slot 2 (bottom slot) given bookshelf count.
     * Matches vanilla's `Math.max(base, bookshelfCount * 2)` with cap lifted from 15 -> 30 (max 60!).
     */
    public static int maxSlot2LevelForBookshelves(int bookshelfCount) {
        return clampBookshelfCount(bookshelfCount) * 2;
    }

    /** Pure tier-upgrade next level calculation clamped to {@code effectiveVanillaEnchantMaxLevel(baseMax, worldLevel)}. */
    public static int computeUpgradedTierLevel(int currentLevel, int baseMaxLevel, int worldLevel, int tierGain) {
        int cap = WorldLevelProgression.effectiveVanillaEnchantMaxLevel(baseMaxLevel, worldLevel);
        if (currentLevel >= cap) return currentLevel;
        return Math.min(cap, Math.max(1, currentLevel) + Math.max(1, tierGain));
    }

    /** Pure enchanting power cost for tier-upgrade slot 0 (1 enchant +1), slot 1 (up to 2 enchants +1), slot 2 (2-3 enchants or +2 burst). */
    public static int computeTierUpgradePowerCost(int slot, int averageCurrentLevel) {
        int lv = Math.max(1, averageCurrentLevel);
        return switch (slot) {
            case 0 -> Math.min(60, 12 + lv * 3);
            case 1 -> Math.min(60, 24 + lv * 4);
            default -> Math.min(60, 38 + lv * 5);
        };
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
     * Returns true when {@code stack} already has enchantments (gear or Enchanted Book),
     * the table has 30 bookshelves, and at least one existing enchantment is below its World-Level cap!
     */
    public static boolean isUpgradeableEnchantedGear(ItemStack stack, int bookshelfCount, int worldLevel) {
        if (!canUpgradeEnchantedGear(bookshelfCount) || stack == null || stack.isEmpty()) return false;
        return !getUpgradeableExistingEnchantments(stack, worldLevel).isEmpty();
    }

    /** Returns true when {@code stack} already carries at least 1 enchantment (even if maxed out). */
    public static boolean hasAnyExistingEnchantments(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        return existing != null && !existing.isEmpty();
    }

    /** Lists all existing enchantments on {@code stack} whose current tier is below {@code baseMax + worldLevel}, sorted by name. */
    public static List<Holder<Enchantment>> getUpgradeableExistingEnchantments(ItemStack stack, int worldLevel) {
        List<Holder<Enchantment>> out = new ArrayList<>();
        if (stack == null || stack.isEmpty()) return out;
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (existing == null || existing.isEmpty()) return out;
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : existing.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            int cur = entry.getIntValue();
            int cap = WorldLevelProgression.effectiveVanillaEnchantMaxLevel(holder.value().getMaxLevel(), worldLevel);
            if (cur > 0 && cur < cap) {
                out.add(holder);
            }
        }
        out.sort(Comparator.comparing(h -> h.value().description().getString(), String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Validates that {@code registryId} corresponds to an existing upgradeable enchantment on {@code stack}. */
    public static Holder<Enchantment> resolveValidUpgradeChosenHolder(HolderGetter.Provider registries, ItemStack stack,
                                                                      int worldLevel, int registryId) {
        if (registryId < 0 || registries == null || stack == null || stack.isEmpty()) return null;
        if (!(registries instanceof RegistryAccess ra)) return null;
        Registry<Enchantment> reg = ra.lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> holder = reg.asHolderIdMap().byId(registryId);
        if (holder == null) return null;
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        int cur = existing.getLevel(holder);
        int cap = WorldLevelProgression.effectiveVanillaEnchantMaxLevel(holder.value().getMaxLevel(), worldLevel);
        return (cur > 0 && cur < cap) ? holder : null;
    }

    /**
     * Builds the deterministic list of upgraded {@link EnchantmentInstance} targets for slot 0/1/2 on already-enchanted gear:
     * - Slot 0 (1 Lapis): upgrades 1 enchantment by +1 tier (Chosen #1 if set).
     * - Slot 1 (2 Lapis): upgrades up to 2 enchantments by +1 tier (Chosen #1 & #2 if set).
     * - Slot 2 (3 Lapis): upgrades up to 3 enchantments by +1 tier (or if only 1 upgradeable exists and cap allows, +2 tiers!).
     */
    public static List<EnchantmentInstance> buildTierUpgradeResults(
            HolderGetter.Provider registries,
            ItemStack stack,
            int slot,
            int worldLevel,
            int chosenId1,
            int chosenId2,
            RandomSource rng) {
        List<Holder<Enchantment>> upgradeable = getUpgradeableExistingEnchantments(stack, worldLevel);
        if (upgradeable.isEmpty()) return List.of();

        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        int targetCount = (slot == 0) ? 1 : (slot == 1 ? 2 : 3);
        Set<Holder<Enchantment>> ordered = new LinkedHashSet<>();

        Holder<Enchantment> h1 = resolveValidUpgradeChosenHolder(registries, stack, worldLevel, chosenId1);
        Holder<Enchantment> h2 = resolveValidUpgradeChosenHolder(registries, stack, worldLevel, chosenId2);
        if (h1 != null) ordered.add(h1);
        if (slot >= 1 && h2 != null && !h2.equals(h1)) ordered.add(h2);

        List<Holder<Enchantment>> pool = new ArrayList<>();
        for (Holder<Enchantment> h : upgradeable) {
            if (!ordered.contains(h)) pool.add(h);
        }
        while (ordered.size() < targetCount && !pool.isEmpty()) {
            int pickIdx = rng != null ? rng.nextInt(pool.size()) : 0;
            ordered.add(pool.remove(pickIdx));
        }

        List<EnchantmentInstance> results = new ArrayList<>();
        boolean singleSlot2DoubleJump = (slot >= 2 && ordered.size() == 1);
        for (Holder<Enchantment> h : ordered) {
            int cur = existing.getLevel(h);
            int gain = singleSlot2DoubleJump ? 2 : 1;
            int nextLv = computeUpgradedTierLevel(cur, h.value().getMaxLevel(), worldLevel, gain);
            if (nextLv > cur) {
                results.add(new EnchantmentInstance(h, nextLv));
            }
        }
        return results;
    }

    /** Safely upgrades the specified enchantments on {@code stack} while preserving ALL other existing enchantments! */
    public static void applyTierUpgrades(ItemStack stack, List<EnchantmentInstance> upgrades) {
        if (stack == null || stack.isEmpty() || upgrades == null || upgrades.isEmpty()) return;
        ItemEnchantments.Mutable mut = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(stack));
        for (EnchantmentInstance inst : upgrades) {
            int cur = mut.getLevel(inst.enchantment());
            mut.set(inst.enchantment(), Math.max(cur, inst.level()));
        }
        EnchantmentHelper.setEnchantments(stack, mut.toImmutable());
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
