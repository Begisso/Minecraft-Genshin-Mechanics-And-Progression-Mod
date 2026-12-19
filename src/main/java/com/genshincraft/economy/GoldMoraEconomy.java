package com.genshincraft.economy;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Gold-as-Mora economy:
 * - 1 Gold Nugget = 10,000 Mora
 * - 1 Gold Ingot  = 90,000 Mora (auto-breaks into nuggets with exact change!)
 * - 1 Gold Block  = 810,000 Mora (auto-breaks into ingots & nuggets with exact change!)
 * No Mora Ley Lines — mine Gold in Minecraft instead!
 */
public final class GoldMoraEconomy {
    public static final long MORA_PER_NUGGET = 10_000L;
    public static final long MORA_PER_INGOT = 90_000L;
    public static final long MORA_PER_BLOCK = 810_000L;

    private GoldMoraEconomy() {}

    /** Pure calculation helper for testing & HUD display. */
    public static long computeMoraFromGold(int nuggets, int ingots, int blocks) {
        return nuggets * MORA_PER_NUGGET + ingots * MORA_PER_INGOT + blocks * MORA_PER_BLOCK;
    }

    public static long getTotalMora(PlayerInventory inv) {
        int nuggets = count(inv, Items.GOLD_NUGGET);
        int ingots = count(inv, Items.GOLD_INGOT);
        int blocks = count(inv, Items.GOLD_BLOCK);
        return computeMoraFromGold(nuggets, ingots, blocks);
    }

    public static int nuggetsRequiredFor(long moraCost) {
        if (moraCost <= 0) return 0;
        return (int) ((moraCost + MORA_PER_NUGGET - 1) / MORA_PER_NUGGET);
    }

    /**
     * Attempts to spend {@code moraCost} from the player's Minecraft Gold (Nuggets -> Ingots -> Blocks),
     * giving exact change back in Gold Nuggets / Ingots.
     *
     * @return true if player had enough Gold (or is in Creative mode).
     */
    public static boolean spendMora(ServerPlayerEntity player, long moraCost) {
        if (moraCost <= 0 || player.isCreative()) return true;
        PlayerInventory inv = player.getInventory();
        int neededNuggets = nuggetsRequiredFor(moraCost);
        int availNuggets = count(inv, Items.GOLD_NUGGET);
        int availIngots = count(inv, Items.GOLD_INGOT);
        int availBlocks = count(inv, Items.GOLD_BLOCK);
        long totalNuggets = availNuggets + (long) availIngots * 9L + (long) availBlocks * 81L;
        if (totalNuggets < neededNuggets) return false;

        int remaining = neededNuggets;

        // 1. Spend Gold Nuggets directly
        int takeNuggets = Math.min(remaining, availNuggets);
        if (takeNuggets > 0) {
            remove(inv, Items.GOLD_NUGGET, takeNuggets);
            remaining -= takeNuggets;
        }

        // 2. Break Gold Ingots as needed (9 nuggets each)
        if (remaining > 0) {
            int ingotsNeeded = (remaining + 8) / 9;
            int takeIngots = Math.min(ingotsNeeded, availIngots);
            if (takeIngots > 0) {
                remove(inv, Items.GOLD_INGOT, takeIngots);
                int supplied = takeIngots * 9;
                if (supplied >= remaining) {
                    int change = supplied - remaining;
                    giveChange(player, change);
                    remaining = 0;
                } else {
                    remaining -= supplied;
                }
            }
        }

        // 3. Break Gold Blocks as needed (81 nuggets each)
        if (remaining > 0) {
            int blocksNeeded = (remaining + 80) / 81;
            int takeBlocks = Math.min(blocksNeeded, availBlocks);
            remove(inv, Items.GOLD_BLOCK, takeBlocks);
            int supplied = takeBlocks * 81;
            int change = supplied - remaining;
            giveChange(player, change);
        }

        return true;
    }

    private static void giveChange(ServerPlayerEntity player, int changeNuggets) {
        if (changeNuggets <= 0) return;
        int ingots = changeNuggets / 9;
        int nuggets = changeNuggets % 9;
        if (ingots > 0) {
            ItemStack st = new ItemStack(Items.GOLD_INGOT, ingots);
            if (!player.getInventory().insertStack(st)) player.dropItem(st, false);
        }
        if (nuggets > 0) {
            ItemStack st = new ItemStack(Items.GOLD_NUGGET, nuggets);
            if (!player.getInventory().insertStack(st)) player.dropItem(st, false);
        }
    }

    public static String formatMora(long mora) {
        if (mora >= 1_000_000) return String.format("%.2fM", mora / 1_000_000.0);
        if (mora >= 1_000) return String.format("%.0fk", mora / 1_000.0);
        return String.valueOf(mora);
    }

    private static int count(PlayerInventory inv, Item item) {
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            if (st.isOf(item)) total += st.getCount();
        }
        return total;
    }

    private static void remove(PlayerInventory inv, Item item, int amount) {
        int rem = amount;
        for (int i = 0; i < inv.size() && rem > 0; i++) {
            ItemStack st = inv.getStack(i);
            if (st.isOf(item)) {
                int take = Math.min(rem, st.getCount());
                st.decrement(take);
                rem -= take;
            }
        }
    }
}
