package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.world.DomainChallengeManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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

public class DomainSealItem extends Item {
    public DomainSealItem(Properties properties) {
        super(properties);
    }

    public static ArtifactSet getSelectedSet(ItemStack stack) {
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return ArtifactSet.CRIMSON_WITCH;
        String id = comp.copyTag().getStringOr("artSet", "");
        return id.isEmpty() ? ArtifactSet.CRIMSON_WITCH : ArtifactSet.fromId(id);
    }

    public static void setSelectedSet(ItemStack stack, ArtifactSet set) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("artSet", set.id());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }

    public static ArtifactSet cycleSelectedSet(ItemStack stack) {
        ArtifactSet current = getSelectedSet(stack);
        ArtifactSet[] all = ArtifactSet.values();
        int nextIdx = (current.ordinal() + 1) % all.length;
        ArtifactSet next = all[nextIdx];
        setSelectedSet(stack, next);
        return next;
    }

    public static void cycleSetForPlayer(ServerPlayer sp, ItemStack stack) {
        ArtifactSet next = cycleSelectedSet(stack);
        ArtifactSet[] all = ArtifactSet.values();
        sp.inventoryMenu.broadcastChanges();
        sp.sendOverlayMessage(Component.literal("Domain Target Set [" + (next.ordinal() + 1) + "/" + all.length + "]: " + next.displayName())
                .withStyle(s -> s.withColor(next.color() & 0xFFFFFF)));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            ArtifactSet current = getSelectedSet(stack);
            if (user.isShiftKeyDown()) {
                cycleSetForPlayer(sp, stack);
                return InteractionResult.SUCCESS;
            }
            if (DomainChallengeManager.startChallenge(sp, current)) {
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        ArtifactSet set = getSelectedSet(stack);
        tooltip.accept(Component.literal("Target Set: " + set.displayName()).withStyle(s -> s.withColor(set.color() & 0xFFFFFF)));
        tooltip.accept(Component.literal("Shift / Ctrl + Right-Click: Cycle across ALL " + ArtifactSet.values().length + " Artifact Sets")
                .withStyle(s -> s.withColor(0x99E6FF)));
        tooltip.accept(Component.literal("Right-Click: Start 3-Wave Domain (drops 3x 4★-5★ Artifacts!)").withStyle(s -> s.withColor(0xFFD966)));
    }
}
