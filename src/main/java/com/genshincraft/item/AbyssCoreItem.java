package com.genshincraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * Abyss Core — Rare Endgame Talent Ascension Material replacing Weekly Boss materials past Talent Lv.6!
 * Exactly 1× Abyss Core drops upon conquering each Abyssal Domain or Stygian Domain challenge.
 */
public class AbyssCoreItem extends Item {
    public AbyssCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Endgame Domain Trophy · Talent Ascension Core")
                .withStyle(s -> s.withColor(0xC878FF)));
        tooltip.accept(Component.literal("Required to upgrade Character Talents past Lv.6 (Lv.7–10).")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Drops 1× from conquering an Abyssal Domain or Stygian Domain.")
                .withStyle(s -> s.withColor(0x88FFCC)));
    }
}
