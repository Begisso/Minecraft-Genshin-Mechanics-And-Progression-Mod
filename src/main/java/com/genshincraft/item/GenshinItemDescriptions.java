package com.genshincraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Provides concise, helpful GenshinCraft hover descriptions under vanilla Minecraft items
 * that play a progression or combat role in GenshinCraft (so every hovered item tells the player what it's for!).
 */
public final class GenshinItemDescriptions {
    private GenshinItemDescriptions() {}

    public static List<Component> extraLinesFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        return extraLinesForItem(stack.getItem());
    }

    public static List<Component> extraLinesForItem(Item item) {
        if (item == null) return List.of();

        if (item == Items.GOLD_NUGGET) {
            return List.of(Component.literal("✦ GenshinCraft: 10,000 Mora (currency for leveling & ascending)")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        if (item == Items.GOLD_INGOT) {
            return List.of(Component.literal("✦ GenshinCraft: 90,000 Mora (spent automatically in Character Menu [C])")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        if (item == Items.GOLD_BLOCK) {
            return List.of(Component.literal("✦ GenshinCraft: 810,000 Mora (spent automatically in Character Menu [C])")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        if (item == Items.QUARTZ) {
            return List.of(Component.literal("✦ GenshinCraft: Character EXP Book (+20,000 Character EXP in [C])")
                    .withStyle(s -> s.withColor(0x99FFCC)));
        }
        if (item == Items.REDSTONE) {
            return List.of(Component.literal("✦ GenshinCraft: +10,000 Artifact EXP per dust (also crafts Electro Shield)")
                    .withStyle(s -> s.withColor(0xFF7777)));
        }
        if (item == Items.AMETHYST_SHARD) {
            return List.of(Component.literal("✦ GenshinCraft: High-tier EXP for Artifacts (+10,000) & Weapons (10× EXP)")
                    .withStyle(s -> s.withColor(0xD499FF)));
        }
        if (item == Items.GLOWSTONE_DUST) {
            return List.of(Component.literal("✦ GenshinCraft: Weapon EXP Ore (levels Weapons in Character Menu [C])")
                    .withStyle(s -> s.withColor(0xFFE077)));
        }
        if (item == Items.LAPIS_BLOCK) {
            return List.of(Component.literal("✦ GenshinCraft: Character Ascension material (Ascension 2-6)")
                    .withStyle(s -> s.withColor(0x6699FF)));
        }
        if (item == Items.NETHER_STAR) {
            return List.of(Component.literal("✦ GenshinCraft: Masterless Stella Fortuna (Lv.90->95/100 Break & Statue craft)")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        if (item == Items.DRAGON_HEAD) {
            return List.of(Component.literal("✦ GenshinCraft: Crown of Insight (required for Lv.10 Talents)")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        if (item == Items.MILK_BUCKET) {
            return List.of(Component.literal("✦ GenshinCraft: Cleanses active elemental auras & Genshin food/debuffs")
                    .withStyle(s -> s.withColor(0xDDEEFF)));
        }
        if (item == Items.SHIELD) {
            return List.of(Component.literal("✦ GenshinCraft: Dendro Elemental Shield (weak to Pyro · strong vs Hydro/Electro)")
                    .withStyle(s -> s.withColor(0x9DF065)));
        }
        if (item == Items.DIAMOND) {
            return List.of(Component.literal("✦ GenshinCraft: Crafts Intertwined Fates, Oculi Compass & Statue of the Seven")
                    .withStyle(s -> s.withColor(0x70E0FF)));
        }
        return List.of();
    }
}
