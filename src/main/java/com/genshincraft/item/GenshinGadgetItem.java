package com.genshincraft.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Playable Genshin Impact Gadget item (all 32 gadgets across every region!).
 * Right-click activates its GenshinCraft-adapted effect; 10% drop chance from Local Legends & Bosses.
 */
public class GenshinGadgetItem extends Item {
    private final GenshinGadgetType gadgetType;

    public GenshinGadgetItem(GenshinGadgetType gadgetType, Properties properties) {
        super(properties);
        this.gadgetType = gadgetType;
    }

    public GenshinGadgetType getGadgetType() {
        return gadgetType;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("✦ " + gadgetType.displayName)
                .withStyle(s -> s.withColor(gadgetType.accentRgb));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && level instanceof ServerLevel sw && player instanceof ServerPlayer sp) {
            boolean ok = GadgetEffectManager.activateGadget(sw, sp, stack, gadgetType);
            if (ok && !sp.isCreative()) {
                sp.getCooldowns().addCooldown(stack, gadgetType.cooldownTicks);
            }
            return ok ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Genshin Gadget · " + gadgetType.region
                + " · CD " + String.format("%.0fs", gadgetType.cooldownTicks / 20.0))
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal(gadgetType.effectSummary)
                .withStyle(s -> s.withColor(0xD8EEFF)));
        if (gadgetType == GenshinGadgetType.PORTABLE_WAYPOINT) {
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if (cd != null) {
                CompoundTag tag = cd.copyTag();
                if (tag.contains("wp_dim")) {
                    String dim = tag.getStringOr("wp_dim", "");
                    int wx = tag.getIntOr("wp_x", 0);
                    int wy = tag.getIntOr("wp_y", 64);
                    int wz = tag.getIntOr("wp_z", 0);
                    tooltip.accept(Component.literal("Saved Anchor: [" + wx + ", " + wy + ", " + wz + "] (" + dim + ")")
                            .withStyle(s -> s.withColor(0x88FFCC)));
                }
            }
        }
        tooltip.accept(Component.literal("10% Drop from Local Legends & Bosses")
                .withStyle(s -> s.withColor(0xA0B0C8)));
    }
}
