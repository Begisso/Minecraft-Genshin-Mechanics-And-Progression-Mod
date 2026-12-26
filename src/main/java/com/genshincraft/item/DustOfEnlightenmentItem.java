package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactInstance;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Dust of Enlightenment (Substat-Correcting Feather) — Dropped 1× by every Local Legend!
 * - Shift + Right-Click: cycles the Artifact Slot on your active character (Flower/Plume/Sands/Goblet/Circlet).
 * - Right-Click: consumes 1 feather to reshape/reroll the substat upgrade rolls of your active character's
 *   equipped 5★ Artifact in that slot, guaranteeing at least 2–3 upgrade rolls into its top-priority substats
 *   (CRIT Rate / CRIT DMG / ATK% / EM / ER)!
 */
public class DustOfEnlightenmentItem extends Item {
    private static final Random RNG = new Random();

    public DustOfEnlightenmentItem(Properties properties) {
        super(properties);
    }

    public static ArtifactSlot getSelectedSlot(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        int idx = cd != null ? cd.copyTag().getIntOr("slotIdx", 0) : 0;
        ArtifactSlot[] all = ArtifactSlot.values();
        return all[Math.floorMod(idx, all.length)];
    }

    /** Pure testable substat-reshaping algorithm guaranteeing priority rolls into CRIT/scaling substats! */
    public static ArtifactInstance reshapeArtifactSubstats(ArtifactInstance original, Random rng) {
        if (original == null || original.substats == null || original.substats.isEmpty()) return original;
        int upgradeRolls = Math.max(2, original.level / 4); // Lv.20 5★ = 5 upgrade rolls (min 2 rolls even if low level!)
        List<StatType> keys = new ArrayList<>(original.substats.keySet());
        // Sort priority: CRIT Rate & CRIT DMG first, then ATK%/HP%/DEF%/EM/ER, then flat stats last
        keys.sort(Comparator.comparingInt(DustOfEnlightenmentItem::substatPriority));

        Map<StatType, Double> reshaped = new LinkedHashMap<>();
        for (StatType st : keys) {
            reshaped.put(st, baseSubstatRoll(st, original.rarity));
        }

        // Guarantee at least 2 (or 3 for Lv.16+) rolls into the top 2 highest-priority substats!
        int guaranteed = Math.min(upgradeRolls, upgradeRolls >= 4 ? 3 : 2);
        int topPool = Math.min(2, keys.size());
        for (int i = 0; i < guaranteed; i++) {
            StatType pick = keys.get(i % topPool);
            double roll = baseSubstatRoll(pick, original.rarity) * (0.90 + rng.nextDouble() * 0.20);
            reshaped.put(pick, reshaped.getOrDefault(pick, 0.0) + roll);
        }
        // Distribute remaining upgrade rolls weighted toward top substats
        for (int i = guaranteed; i < upgradeRolls; i++) {
            int idx = rng.nextDouble() < 0.65 ? rng.nextInt(topPool) : rng.nextInt(keys.size());
            StatType pick = keys.get(idx);
            double roll = baseSubstatRoll(pick, original.rarity) * (0.85 + rng.nextDouble() * 0.25);
            reshaped.put(pick, reshaped.getOrDefault(pick, 0.0) + roll);
        }

        ArtifactInstance out = new ArtifactInstance(
                original.uuid, original.set, original.slot, original.rarity,
                original.level, original.mainStat);
        out.exp = original.exp;
        out.totalExpInvested = original.totalExpInvested;
        out.substats.putAll(reshaped);
        return out;
    }

    private static int substatPriority(StatType st) {
        return switch (st) {
            case CRIT_RATE -> 0;
            case CRIT_DMG -> 1;
            case ATK_PCT -> 2;
            case EM -> 3;
            case ER_PCT -> 4;
            case HP_PCT -> 5;
            case DEF_PCT -> 6;
            default -> 10;
        };
    }

    private static double baseSubstatRoll(StatType st, int rarity) {
        double scale = rarity >= 5 ? 1.0 : (rarity == 4 ? 0.80 : 0.60);
        return scale * switch (st) {
            case CRIT_RATE -> 0.035;
            case CRIT_DMG -> 0.070;
            case ATK_PCT, HP_PCT -> 0.053;
            case DEF_PCT -> 0.066;
            case ER_PCT -> 0.058;
            case EM -> 21.0;
            case HP_FLAT -> 269.0;
            case ATK_FLAT -> 18.0;
            case DEF_FLAT -> 21.0;
            default -> 0.045;
        };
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
            sp.sendOverlayMessage(Component.literal("✦ Dust of Enlightenment Target Slot: " + slots[next].name()
                    + " (Right-Click to reshape substats!)").withStyle(s -> s.withColor(0x88EEFF)));
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 1.35f);
            return InteractionResult.SUCCESS;
        }

        PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
        CharacterInstance active = data.getActiveCharacter();
        if (active == null) return InteractionResult.PASS;
        ArtifactSlot targetSlot = getSelectedSlot(stack);
        UUID equippedId = active.equippedArtifactUuids[targetSlot.index()];
        ArtifactInstance current = equippedId != null ? data.artifacts.get(equippedId) : null;
        if (current == null) {
            sp.sendOverlayMessage(Component.literal("No artifact equipped in " + active.def().displayName()
                    + "'s " + targetSlot.name() + " slot! (Shift+Right-Click to switch slot)")
                    .withStyle(s -> s.withColor(0xFFAA66)));
            return InteractionResult.PASS;
        }

        ArtifactInstance reshaped = reshapeArtifactSubstats(current, RNG);
        data.artifacts.put(reshaped.uuid, reshaped);
        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        PartyManager.applyActiveCharacterStatsToPlayer(sp, data, active);
        PartyManager.syncToClient(sp);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.3f);

        StringBuilder sb = new StringBuilder();
        for (var e : reshaped.substats.entrySet()) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append(e.getKey().formatValue(e.getValue())).append(" ").append(e.getKey().label());
        }
        sp.sendSystemMessage(Component.literal("✦ DUST OF ENLIGHTENMENT RESHAPED " + active.def().displayName()
                + "'s " + reshaped.set.displayName() + " " + reshaped.slot.name() + " (Lv." + reshaped.level + "): " + sb)
                .withStyle(s -> s.withColor(0x88EEFF)));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        ArtifactSlot slot = getSelectedSlot(stack);
        tooltip.accept(Component.literal("Local Legend Drop · Substat-Correcting Feather")
                .withStyle(s -> s.withColor(0x88EEFF)));
        tooltip.accept(Component.literal("Target Slot: " + slot.name() + " (Shift+Right-Click to cycle)")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Right-Click to reroll substat upgrades with guaranteed CRIT/priority rolls!")
                .withStyle(s -> s.withColor(0x88FFCC)));
    }
}
