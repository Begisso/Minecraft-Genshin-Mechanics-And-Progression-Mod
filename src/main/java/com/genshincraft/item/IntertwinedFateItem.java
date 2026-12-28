package com.genshincraft.item;

import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Intertwined Fate: GenshinCraft Wish currency!
 * Right-clicking opens the Wish Menu directly without consuming the Fate.
 */
public class IntertwinedFateItem extends Item {
    public IntertwinedFateItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            PartyManager.syncToClient(sp);
            ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("wish", ""));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("✦ Right-Click to open the Wish Menu (or press [J])")
                .withStyle(s -> s.withColor(0x70D6FF)));
        tooltip.accept(Component.literal("Used to Wish on Standard, Character & Weapon Banners")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("✦ Craftable in a Crafting Table (see 3×3 grid below) or looted from chests")
                .withStyle(s -> s.withColor(0xB8C4D8)));
    }
}
