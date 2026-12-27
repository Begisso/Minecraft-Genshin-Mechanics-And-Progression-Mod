package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.StatType;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sanctifying Elixir — Rare Endgame Reward (3× per Abyssal Domain victory)!
 * - Right-Click: opens the interactive Artifact Shaper UI where you can transmute a custom
 *   5★ Artifact choosing its exact Set, Slot, Main Stat, and 2 Guaranteed Substats —
 *   OR reshape/replace substats on any existing artifact you own!
 */
public class SanctifyingElixirItem extends Item {

    public SanctifyingElixirItem(Properties properties) {
        super(properties);
    }

    public static ArtifactSlot getSelectedSlot(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        int idx = 0;
        if (cd != null) {
            idx = cd.copyTag().getIntOr("slotIdx", 0);
        }
        ArtifactSlot[] all = ArtifactSlot.values();
        return all[Math.floorMod(idx, all.length)];
    }

    /**
     * Pure testable custom 5★ Artifact Transmuter: forges a 5★ +0 Artifact of the player's chosen
     * Set, Slot, Main Stat, and 2 Guaranteed Substats (+ 2 distinct valid filler substats).
     */
    public static ArtifactInstance transmuteCustomArtifact(ArtifactSet set, ArtifactSlot slot,
                                                           StatType mainStat, StatType sub1, StatType sub2, Random rng) {
        ArtifactSet chosenSet = set != null ? set : ArtifactSet.EMBLEM_OF_SEVERED_FATE;
        ArtifactSlot chosenSlot = slot != null ? slot : ArtifactSlot.FLOWER;
        StatType[] validMains = ArtifactGenerator.validMainStatsFor(chosenSlot);
        StatType chosenMain = validMains[0];
        if (mainStat != null) {
            for (StatType vm : validMains) {
                if (vm == mainStat) {
                    chosenMain = mainStat;
                    break;
                }
            }
        }

        Map<StatType, Double> subs = new LinkedHashMap<>();
        if (sub1 != null && sub1 != chosenMain && DustOfEnlightenmentItem.isValidSubstat(sub1)) {
            subs.put(sub1, DustOfEnlightenmentItem.baseSubstatRoll(sub1, 5) * (0.95 + rng.nextDouble() * 0.15));
        }
        if (sub2 != null && sub2 != chosenMain && sub2 != sub1 && DustOfEnlightenmentItem.isValidSubstat(sub2)) {
            subs.put(sub2, DustOfEnlightenmentItem.baseSubstatRoll(sub2, 5) * (0.95 + rng.nextDouble() * 0.15));
        }

        List<StatType> filler = new ArrayList<>();
        for (StatType cand : DustOfEnlightenmentItem.VALID_SUBSTATS) {
            if (cand != chosenMain && !subs.containsKey(cand)) {
                filler.add(cand);
            }
        }
        Collections.shuffle(filler, rng);
        for (StatType cand : filler) {
            if (subs.size() >= 4) break;
            subs.put(cand, DustOfEnlightenmentItem.baseSubstatRoll(cand, 5) * (0.85 + rng.nextDouble() * 0.25));
        }

        ArtifactInstance out = new ArtifactInstance(
                UUID.randomUUID(), chosenSet, chosenSlot, 5, 0, chosenMain);
        out.substats.putAll(subs);
        return out;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;

        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.55f, 1.25f);
        ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("artifact_shaper", "transmute"));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Rare Abyssal Domain Reward (3× per clear) · Artifact Shaper")
                .withStyle(s -> s.withColor(0xCC88FF)));
        tooltip.accept(Component.literal("Right-Click to open the Artifact Shaper UI!")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Forge custom 5★ Artifacts OR replace substats on existing ones!")
                .withStyle(s -> s.withColor(0x88FFCC)));
    }
}
