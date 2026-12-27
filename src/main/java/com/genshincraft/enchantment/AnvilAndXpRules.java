package com.genshincraft.enchantment;

import com.genshincraft.economy.MinecraftProgressionMaterials;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Pure & live rules for GenshinCraft's Anvil Overhaul, XP-Point Costs (Anvil & Enchanting Table),
 * and Diluc's Forge Mastery Passive:
 * - Removes Anvil prior-work XP scaling penalty & removes the 40-level "Too Expensive!" cap.
 * - Both Anvil & Enchanting Table cost flat XP points instead of XP levels (fair at any player level!).
 * - Each subsequent Anvil material repair costs +1 extra material (1st: +0, 2nd: +1, 3rd: +2...).
 * - Each subsequent Anvil same-tool repair reduces durability transfer efficiency (-15% per step, floor 20%).
 * - Diluc Passive (in party):
 *     1) Allows +1 extra repair before material cost increases or efficiency drops.
 *     2) Cuts same-tool repair efficiency fall-off in half (-7.5% per step, higher 35% floor).
 *     3) Reduces Prototype Billet forge cost by 40% (50 -> 30 Iron & Coal Blocks).
 */
public final class AnvilAndXpRules {
    private AnvilAndXpRules() {}

    public static final String REPAIR_COUNT_NBT_KEY = "gc_anvil_repairs";

    /** Safe ceiling fitting signed 16-bit DataSlot while effectively removing the vanilla 40-level cap. */
    public static final int MAX_SYNCED_XP_COST = 32_000;

    public static final double BASE_SAME_TOOL_DECAY_PER_REPAIR = 0.15;
    public static final double BASE_SAME_TOOL_MIN_EFFICIENCY = 0.20;
    public static final double DILUC_SAME_TOOL_DECAY_PER_REPAIR = 0.075;
    public static final double DILUC_SAME_TOOL_MIN_EFFICIENCY = 0.35;
    public static final double DILUC_BILLET_COST_MULTIPLIER = 0.60; // 50 -> 30 Iron & Coal Blocks (-40%!)

    // Synced Anvil repair UI modes for AnvilScreenMixin
    public static final int ANVIL_MODE_NONE = 0;
    public static final int ANVIL_MODE_MATERIAL_REPAIR = 1;
    public static final int ANVIL_MODE_SAME_TOOL_REPAIR = 2;
    public static final int ANVIL_MODE_INSUFFICIENT_MATERIALS = 3;

    /** Exact vanilla XP points needed to advance from {@code level} to {@code level + 1}. */
    public static int xpNeededForNextLevel(int level) {
        if (level < 0) return 7;
        if (level >= 30) return 112 + (level - 30) * 9;
        if (level >= 15) return 37 + (level - 15) * 5;
        return 7 + level * 2;
    }

    /** Exact vanilla total XP points required to reach {@code level} from Level 0. */
    public static int totalXpForLevel(int level) {
        return MinecraftProgressionMaterials.mcTotalXpForLevel(Math.max(0, level));
    }

    /** Exact integer level corresponding to {@code totalXp} points. */
    public static int levelForTotalXp(int totalXp) {
        if (totalXp <= 0) return 0;
        int lvl = 0;
        int rem = totalXp;
        while (true) {
            int need = xpNeededForNextLevel(lvl);
            if (rem < need) {
                return lvl;
            }
            rem -= need;
            lvl++;
        }
    }

    /** Exact live XP points currently held on {@code player}'s XP bar (works on both client & server!). */
    public static int getPlayerCurrentXp(Player player) {
        if (player == null) return 0;
        int base = totalXpForLevel(player.experienceLevel);
        int needed = Math.max(1, xpNeededForNextLevel(player.experienceLevel));
        int partial = Math.round(Math.max(0.0f, Math.min(1.0f, player.experienceProgress)) * needed);
        return Math.max(0, base + partial);
    }

    /** Deducts an exact flat number of XP points from {@code player} with zero floating-point drift & instant client sync. */
    public static void consumePlayerXpPoints(Player player, int xpCost) {
        if (player == null || xpCost <= 0 || player.hasInfiniteMaterials()) return;
        int current = getPlayerCurrentXp(player);
        int remaining = Math.max(0, current - xpCost);
        int newLevel = levelForTotalXp(remaining);
        int remainderInLevel = Math.max(0, remaining - totalXpForLevel(newLevel));
        int needed = Math.max(1, xpNeededForNextLevel(newLevel));
        float newProgress = Math.max(0.0f, Math.min(0.9999f, remainderInLevel / (float) needed));

        player.experienceLevel = newLevel;
        player.experienceProgress = newProgress;
        player.totalExperience = remaining;

        if (player instanceof ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new ClientboundSetExperiencePacket(
                    sp.experienceProgress, sp.totalExperience, sp.experienceLevel));
        }
    }

    /**
     * Flat XP point cost for an Anvil operation whose pure (no prior-work-penalty!) operation level cost is {@code opLevels}.
     * Matches vanilla Lv.0 -> Lv.opLevels XP (e.g., 1 -> 7 XP, 2 -> 16 XP, 4 -> 40 XP, 10 -> 160 XP, 30 -> 1,395 XP).
     */
    public static int anvilXpCostForOperationLevels(int opLevels) {
        if (opLevels <= 0) return 0;
        return Math.min(MAX_SYNCED_XP_COST, Math.max(7, totalXpForLevel(opLevels)));
    }

    /**
     * Flat XP point cost for an Enchanting Table option at {@code slotIndex} (0, 1, 2 -> 1, 2, 3 Lapis)
     * and enchanting power {@code requiredPowerLevel} (1..60):
     * Equals the exact XP points of spending {@code slotIndex + 1} levels at {@code requiredPowerLevel}
     * (e.g. Slot 1 @ 10 = 25 XP, Slot 2 @ 20 = 109 XP, Slot 3 @ 30 = 306 XP, Slot 3 @ 60 = 1,116 XP),
     * so high-level players pay the exact same fair XP points as lower-level players!
     */
    public static int enchantmentXpCost(int slotIndex, int requiredPowerLevel) {
        if (requiredPowerLevel <= 0) return 0;
        int levelSpend = Math.max(1, slotIndex + 1);
        int floorLvl = Math.max(0, requiredPowerLevel - levelSpend);
        int diff = totalXpForLevel(requiredPowerLevel) - totalXpForLevel(floorLvl);
        return Math.max(7, diff);
    }

    /** Effective repair penalty tier: Diluc grants +1 free extra repair before any cost increase or efficiency drop! */
    public static int effectiveRepairPenaltyTier(int priorRepairCount, boolean hasDiluc) {
        int clamped = Math.max(0, priorRepairCount);
        return hasDiluc ? Math.max(0, clamped - 1) : clamped;
    }

    /** Extra material surcharge for the next material repair (+0, +1, +2... without Diluc; +0, +0, +1... with Diluc). */
    public static int extraRepairMaterialsRequired(int priorRepairCount, boolean hasDiluc) {
        return effectiveRepairPenaltyTier(priorRepairCount, hasDiluc);
    }

    /**
     * Durability transfer efficiency when repairing an item using another copy of the same tool/item:
     * - Without Diluc: 100%, 85%, 70%, 55%, 40%, 25%, floor 20% (-15% per repair after 1st).
     * - With Diluc: 100%, 100% (+1 free repair!), 92.5%, 85%, 77.5%..., floor 35% (-7.5% per step).
     */
    public static double sameToolRepairEfficiency(int priorRepairCount, boolean hasDiluc) {
        int step = effectiveRepairPenaltyTier(priorRepairCount, hasDiluc);
        if (step <= 0) return 1.0;
        double decay = hasDiluc ? DILUC_SAME_TOOL_DECAY_PER_REPAIR : BASE_SAME_TOOL_DECAY_PER_REPAIR;
        double minEff = hasDiluc ? DILUC_SAME_TOOL_MIN_EFFICIENCY : BASE_SAME_TOOL_MIN_EFFICIENCY;
        return Math.max(minEff, 1.0 - step * decay);
    }

    /** Reduced Prototype Billet forge block count when Diluc is in the player's party (50 -> 30 Iron & Coal Blocks). */
    public static int billetForgeBlockCost(int baseBlocks, boolean hasDiluc) {
        if (!hasDiluc) return baseBlocks;
        return Math.max(1, (int) Math.round(baseBlocks * DILUC_BILLET_COST_MULTIPLIER));
    }

    /** Reads linear Anvil repair count (`0, 1, 2, ...`) from an ItemStack's CustomData. */
    public static int getRepairCount(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return 0;
        return Math.max(0, cd.copyTag().getIntOr(REPAIR_COUNT_NBT_KEY, 0));
    }

    /** Stores linear Anvil repair count (`0, 1, 2, ...`) on an ItemStack without disturbing other CustomData keys. */
    public static void setRepairCount(ItemStack stack, int repairCount) {
        if (stack == null || stack.isEmpty()) return;
        int clamped = Math.max(0, repairCount);
        CustomData existing = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = existing != null ? existing.copyTag() : new CompoundTag();
        if (clamped == 0) {
            if (tag.contains(REPAIR_COUNT_NBT_KEY)) {
                tag.remove(REPAIR_COUNT_NBT_KEY);
                if (tag.isEmpty()) {
                    stack.remove(DataComponents.CUSTOM_DATA);
                } else {
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                }
            }
        } else {
            tag.putInt(REPAIR_COUNT_NBT_KEY, clamped);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static String formatXp(int xp) {
        return NumberFormat.getIntegerInstance(Locale.US).format(Math.max(0, xp)) + " XP";
    }

    /** Compact XP label that fits cleanly on the right edge of a 108px EnchantmentOptionButton. */
    public static String formatCompactEnchantXp(int xp) {
        if (xp < 1_000) {
            return xp + "xp";
        }
        int tenths = xp / 100;
        return (tenths / 10) + "." + (tenths % 10) + "K";
    }
}
