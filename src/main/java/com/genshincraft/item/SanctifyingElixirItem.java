package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.StatType;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sanctifying Elixir — Rare Endgame Reward earned by conquering an Abyssal Domain (200 empowered enemies)!
 * - Shift + Right-Click: cycles target Artifact Slot (Flower -> Plume -> Sands -> Goblet -> Circlet).
 * - Right-Click: consumes 1 Elixir to transmute a custom 5★ Artifact matching your active character's
 *   equipped set (or optimal set) with guaranteed Double-CRIT (CRIT Rate + CRIT DMG) substats!
 */
public class SanctifyingElixirItem extends Item {
    private static final Random RNG = new Random();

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

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;

        ArtifactSlot[] slots = ArtifactSlot.values();
        if (player.isShiftKeyDown()) {
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            CompoundTag tag = cd != null ? cd.copyTag() : new CompoundTag();
            int next = (tag.getIntOr("slotIdx", 0) + 1) % slots.length;
            tag.putInt("slotIdx", next);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            ArtifactSlot chosen = slots[next];
            sp.sendOverlayMessage(Component.literal("✦ Sanctifying Elixir Slot: " + chosen.name() + " (Right-Click to transmute 5★ Double-CRIT!)")
                    .withStyle(s -> s.withColor(0xFFD966)));
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 1.3f);
            return InteractionResult.SUCCESS;
        }

        PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
        CharacterInstance active = data.getActiveCharacter();
        ArtifactSlot targetSlot = getSelectedSlot(stack);

        // Pick the active character's currently worn set if any, else a top 5★ set
        ArtifactSet chosenSet = ArtifactSet.EMBLEM_OF_SEVERED_FATE;
        if (active != null) {
            for (UUID aid : active.equippedArtifactUuids) {
                if (aid == null) continue;
                ArtifactInstance worn = data.artifacts.get(aid);
                if (worn != null) {
                    chosenSet = worn.set;
                    break;
                }
            }
        }

        StatType mainStat = switch (targetSlot) {
            case FLOWER -> StatType.HP_FLAT;
            case PLUME -> StatType.ATK_FLAT;
            case SANDS -> StatType.ATK_PCT;
            case GOBLET -> StatType.ATK_PCT;
            case CIRCLET -> StatType.CRIT_RATE;
        };
        Map<StatType, Double> subs = new LinkedHashMap<>();
        if (mainStat != StatType.CRIT_RATE) subs.put(StatType.CRIT_RATE, 0.039);
        if (mainStat != StatType.CRIT_DMG) subs.put(StatType.CRIT_DMG, 0.078);
        if (mainStat != StatType.ATK_PCT && subs.size() < 4) subs.put(StatType.ATK_PCT, 0.058);
        if (subs.size() < 4) subs.put(StatType.ER_PCT, 0.065);
        if (subs.size() < 4) subs.put(StatType.EM, 23.0);

        ArtifactInstance transmuted = new ArtifactInstance(
                UUID.randomUUID(), chosenSet, targetSlot, 5, 0, mainStat);
        transmuted.substats.putAll(subs);
        data.artifacts.put(transmuted.uuid, transmuted);
        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        PartyManager.syncToClient(sp);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.25f);
        sp.sendSystemMessage(Component.literal("★ SANCTIFYING ELIXIR TRANSMUTED: 5★ " + chosenSet.displayName()
                + " " + targetSlot.name() + " (" + mainStat.label() + " · Guaranteed CRIT Rate + CRIT DMG substats!)")
                .withStyle(s -> s.withColor(0xFFD740)));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        ArtifactSlot slot = getSelectedSlot(stack);
        tooltip.accept(Component.literal("Rare Abyssal Domain Reward · Artifact Transmuter")
                .withStyle(s -> s.withColor(0xCC88FF)));
        tooltip.accept(Component.literal("Selected Slot: " + slot.name() + " (Shift+Right-Click to cycle)")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Right-Click to forge a 5★ Double-CRIT Artifact for your active character!")
                .withStyle(s -> s.withColor(0x88FFCC)));
    }
}
