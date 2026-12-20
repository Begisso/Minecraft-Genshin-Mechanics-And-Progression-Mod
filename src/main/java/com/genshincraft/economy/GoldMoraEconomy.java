package com.genshincraft.economy;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Gold-as-Mora economy:
 * - 1 Gold Nugget = 10,000 Mora
 * - 1 Gold Ingot  = 90,000 Mora (auto-breaks into nuggets with exact change!)
 * - 1 Gold Block  = 810,000 Mora (auto-breaks into ingots & nuggets with exact change!)
 */
public final class GoldMoraEconomy {
    public static final long MORA_PER_NUGGET = 10_000L;
    public static final long MORA_PER_INGOT = 90_000L;
    public static final long MORA_PER_BLOCK = 810_000L;

    private GoldMoraEconomy() {}

    public static long computeMoraFromGold(int nuggets, int ingots, int blocks) {
        return nuggets * MORA_PER_NUGGET + ingots * MORA_PER_INGOT + blocks * MORA_PER_BLOCK;
    }

    public static long getTotalMora(Inventory inv) {
        int nuggets = count(inv, Items.GOLD_NUGGET);
        int ingots = count(inv, Items.GOLD_INGOT);
        int blocks = count(inv, Items.GOLD_BLOCK);
        return computeMoraFromGold(nuggets, ingots, blocks);
    }

    public static int nuggetsRequiredFor(long moraCost) {
        if (moraCost <= 0) return 0;
        return (int) ((moraCost + MORA_PER_NUGGET - 1) / MORA_PER_NUGGET);
    }

    public static boolean spendMora(ServerPlayer player, long moraCost) {
        if (moraCost <= 0 || player.isCreative()) return true;
        Inventory inv = player.getInventory();
        int neededNuggets = nuggetsRequiredFor(moraCost);
        int availNuggets = count(inv, Items.GOLD_NUGGET);
        int availIngots = count(inv, Items.GOLD_INGOT);
        int availBlocks = count(inv, Items.GOLD_BLOCK);
        long totalNuggets = availNuggets + (long) availIngots * 9L + (long) availBlocks * 81L;
        if (totalNuggets < neededNuggets) return false;

        int remaining = neededNuggets;

        int takeNuggets = Math.min(remaining, availNuggets);
        if (takeNuggets > 0) {
            remove(inv, Items.GOLD_NUGGET, takeNuggets);
            remaining -= takeNuggets;
        }

        if (remaining > 0) {
            int ingotsNeeded = (remaining + 8) / 9;
            int takeIngots = Math.min(ingotsNeeded, availIngots);
            if (takeIngots > 0) {
                remove(inv, Items.GOLD_INGOT, takeIngots);
                int supplied = takeIngots * 9;
                if (supplied >= remaining) {
                    giveChange(player, supplied - remaining);
                    remaining = 0;
                } else {
                    remaining -= supplied;
                }
            }
        }

        if (remaining > 0) {
            int blocksNeeded = (remaining + 80) / 81;
            int takeBlocks = Math.min(blocksNeeded, availBlocks);
            remove(inv, Items.GOLD_BLOCK, takeBlocks);
            int supplied = takeBlocks * 81;
            giveChange(player, supplied - remaining);
        }

        return true;
    }

    private static void giveChange(ServerPlayer player, int changeNuggets) {
        if (changeNuggets <= 0) return;
        int ingots = changeNuggets / 9;
        int nuggets = changeNuggets % 9;
        if (ingots > 0) {
            ItemStack st = new ItemStack(Items.GOLD_INGOT, ingots);
            if (!player.getInventory().add(st)) player.drop(st, false, Prediction.SERVER_ONLY);
        }
        if (nuggets > 0) {
            ItemStack st = new ItemStack(Items.GOLD_NUGGET, nuggets);
            if (!player.getInventory().add(st)) player.drop(st, false, Prediction.SERVER_ONLY);
        }
    }

    public static String formatMora(long mora) {
        if (mora >= 1_000_000) return String.format("%.2fM", mora / 1_000_000.0);
        if (mora >= 1_000) return String.format("%.0fk", mora / 1_000.0);
        return String.valueOf(mora);
    }

    private static int count(Inventory inv, Item item) {
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) total += st.getCount();
        }
        return total;
    }

    private static void remove(Inventory inv, Item item, int amount) {
        int rem = amount;
        for (int i = 0; i < inv.getContainerSize() && rem > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) {
                int take = Math.min(rem, st.getCount());
                st.shrink(take);
                rem -= take;
            }
        }
    }
}
