package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.world.DomainChallengeManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * Repeatable Artifact & Material Domain Seal covering ALL 42 Genshin Artifact Sets!
 * - Shift + Right-Click: Cycle target Artifact Set (Crimson Witch, Emblem, Marechaussee, Obsidian Codex, etc.)
 * - Right-Click: Activate 3-wave elemental Domain arena dropping 3 rolled 4*-5* Artifacts from that set!
 */
public class DomainSealItem extends Item {
    public DomainSealItem(Settings settings) {
        super(settings);
    }

    public static ArtifactSet getSelectedSet(ItemStack stack) {
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return ArtifactSet.CRIMSON_WITCH;
        String id = comp.copyNbt().getString("artSet");
        return id.isEmpty() ? ArtifactSet.CRIMSON_WITCH : ArtifactSet.fromId(id);
    }

    public static void setSelectedSet(ItemStack stack, ArtifactSet set) {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("artSet", set.id());
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            ArtifactSet current = getSelectedSet(stack);
            if (user.isSneaking()) {
                ArtifactSet[] all = ArtifactSet.values();
                int nextIdx = (current.ordinal() + 1) % all.length;
                ArtifactSet next = all[nextIdx];
                setSelectedSet(stack, next);
                sp.sendMessage(Text.literal("Domain Target Set [" + (nextIdx + 1) + "/" + all.length + "]: " + next.displayName())
                        .styled(s -> s.withColor(next.color() & 0xFFFFFF)), true);
                return TypedActionResult.success(stack, false);
            }
            if (DomainChallengeManager.startChallenge(sp, current)) {
                if (!sp.isCreative()) {
                    stack.decrement(1);
                }
                return TypedActionResult.success(stack, false);
            }
        }
        return TypedActionResult.pass(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        ArtifactSet set = getSelectedSet(stack);
        tooltip.add(Text.literal("Target Set: " + set.displayName()).styled(s -> s.withColor(set.color() & 0xFFFFFF)));
        tooltip.add(Text.literal("Shift + Right-Click: Cycle across ALL 42 Artifact Sets").styled(s -> s.withColor(0x99E6FF)));
        tooltip.add(Text.literal("Right-Click: Start 3-Wave Domain (drops 3x 4★-5★ Artifacts!)").styled(s -> s.withColor(0xFFD966)));
    }
}
