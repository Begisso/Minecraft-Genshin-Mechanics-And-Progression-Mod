package com.genshincraft.item;

import com.genshincraft.artifact.ArtifactInstance;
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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Dust of Enlightenment (Artifact Shaper Feather) — Dropped 1× by every Local Legend!
 * - Right-Click: opens the interactive Artifact Shaper UI where you can pick ANY artifact
 *   in your bag or equipped on any character, choose WHICH substat to replace and WHAT substat
 *   to turn it into, OR reroll its upgrade rolls targeting your 2 chosen substats!
 */
public class DustOfEnlightenmentItem extends Item {
    public static final StatType[] VALID_SUBSTATS = {
            StatType.CRIT_RATE,
            StatType.CRIT_DMG,
            StatType.ATK_PCT,
            StatType.HP_PCT,
            StatType.DEF_PCT,
            StatType.ER_PCT,
            StatType.EM,
            StatType.ATK_FLAT,
            StatType.HP_FLAT,
            StatType.DEF_FLAT
    };

    public DustOfEnlightenmentItem(Properties properties) {
        super(properties);
    }

    public static ArtifactSlot getSelectedSlot(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        int idx = cd != null ? cd.copyTag().getIntOr("slotIdx", 0) : 0;
        ArtifactSlot[] all = ArtifactSlot.values();
        return all[Math.floorMod(idx, all.length)];
    }

    public static boolean isValidSubstat(StatType st) {
        if (st == null) return false;
        for (StatType v : VALID_SUBSTATS) {
            if (v == st) return true;
        }
        return false;
    }

    /** Returns all valid substats that {@code oldSubstat} on {@code art} can be replaced with. */
    public static List<StatType> validReplacementSubstats(ArtifactInstance art, StatType oldSubstat) {
        List<StatType> out = new ArrayList<>();
        if (art == null) return out;
        for (StatType candidate : VALID_SUBSTATS) {
            if (candidate == art.mainStat) continue;
            if (candidate == oldSubstat) continue;
            if (art.substats != null && art.substats.containsKey(candidate)) continue;
            out.add(candidate);
        }
        return out;
    }

    /**
     * Pure testable substat-replacement algorithm: replaces {@code oldSubstat} on {@code original}
     * with the player's chosen {@code newSubstat}, preserving the slot's upgrade roll investment
     * and keeping all other substats, level, EXP, lock state, and UUID intact!
     * Returns {@code null} if the replacement is invalid.
     */
    public static ArtifactInstance replaceArtifactSubstat(ArtifactInstance original, StatType oldSubstat,
                                                          StatType newSubstat, Random rng) {
        if (original == null || original.substats == null || !original.substats.containsKey(oldSubstat)) return null;
        if (!isValidSubstat(newSubstat)) return null;
        if (newSubstat == original.mainStat || newSubstat == oldSubstat || original.substats.containsKey(newSubstat)) {
            return null;
        }

        double oldVal = original.substats.getOrDefault(oldSubstat, baseSubstatRoll(oldSubstat, original.rarity));
        double oldBase = Math.max(1e-6, baseSubstatRoll(oldSubstat, original.rarity));
        double equivalentRolls = Math.max(0.85, Math.min(6.5, oldVal / oldBase));
        double newVal = equivalentRolls * baseSubstatRoll(newSubstat, original.rarity) * (0.95 + rng.nextDouble() * 0.15);

        Map<StatType, Double> updated = new LinkedHashMap<>();
        for (Map.Entry<StatType, Double> e : original.substats.entrySet()) {
            if (e.getKey() == oldSubstat) {
                updated.put(newSubstat, newVal);
            } else {
                updated.put(e.getKey(), e.getValue());
            }
        }

        ArtifactInstance out = new ArtifactInstance(
                original.uuid, original.set, original.slot, original.rarity,
                original.level, original.mainStat);
        out.exp = original.exp;
        out.totalExpInvested = original.totalExpInvested;
        out.locked = original.locked;
        out.substats.putAll(updated);
        return out;
    }

    /**
     * Pure testable substat-reshaping algorithm targeting the player's chosen 1–2 priority substats,
     * guaranteeing at least 2 (or 3 for Lv.16+) upgrade rolls into the chosen substats!
     */
    public static ArtifactInstance reshapeArtifactWithTargetSubstats(ArtifactInstance original,
                                                                     StatType priority1, StatType priority2, Random rng) {
        if (original == null || original.substats == null || original.substats.isEmpty()) return original;
        int upgradeRolls = Math.max(2, original.level / 4);
        List<StatType> originalOrder = new ArrayList<>(original.substats.keySet());

        List<StatType> targets = new ArrayList<>();
        if (priority1 != null && original.substats.containsKey(priority1)) targets.add(priority1);
        if (priority2 != null && priority2 != priority1 && original.substats.containsKey(priority2)) targets.add(priority2);
        if (targets.isEmpty()) {
            List<StatType> sorted = new ArrayList<>(originalOrder);
            sorted.sort(Comparator.comparingInt(DustOfEnlightenmentItem::substatPriority));
            for (int i = 0; i < Math.min(2, sorted.size()); i++) targets.add(sorted.get(i));
        }

        Map<StatType, Double> reshaped = new LinkedHashMap<>();
        for (StatType st : originalOrder) {
            reshaped.put(st, baseSubstatRoll(st, original.rarity));
        }

        int guaranteed = Math.min(upgradeRolls, upgradeRolls >= 4 ? 3 : 2);
        for (int i = 0; i < guaranteed; i++) {
            StatType pick = targets.get(i % targets.size());
            double roll = baseSubstatRoll(pick, original.rarity) * (0.90 + rng.nextDouble() * 0.20);
            reshaped.put(pick, reshaped.getOrDefault(pick, 0.0) + roll);
        }
        for (int i = guaranteed; i < upgradeRolls; i++) {
            StatType pick = rng.nextDouble() < 0.65
                    ? targets.get(rng.nextInt(targets.size()))
                    : originalOrder.get(rng.nextInt(originalOrder.size()));
            double roll = baseSubstatRoll(pick, original.rarity) * (0.85 + rng.nextDouble() * 0.25);
            reshaped.put(pick, reshaped.getOrDefault(pick, 0.0) + roll);
        }

        ArtifactInstance out = new ArtifactInstance(
                original.uuid, original.set, original.slot, original.rarity,
                original.level, original.mainStat);
        out.exp = original.exp;
        out.totalExpInvested = original.totalExpInvested;
        out.locked = original.locked;
        out.substats.putAll(reshaped);
        return out;
    }

    /** Pure testable substat-reshaping algorithm guaranteeing priority rolls into CRIT/scaling substats! */
    public static ArtifactInstance reshapeArtifactSubstats(ArtifactInstance original, Random rng) {
        if (original == null || original.substats == null || original.substats.isEmpty()) return original;
        List<StatType> keys = new ArrayList<>(original.substats.keySet());
        keys.sort(Comparator.comparingInt(DustOfEnlightenmentItem::substatPriority));
        StatType p1 = keys.get(0);
        StatType p2 = keys.size() > 1 ? keys.get(1) : null;
        return reshapeArtifactWithTargetSubstats(original, p1, p2, rng);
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

    public static double baseSubstatRoll(StatType st, int rarity) {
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
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;

        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.55f, 1.25f);
        ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("artifact_shaper", "reshape"));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Local Legend Drop · Artifact Shaper Feather")
                .withStyle(s -> s.withColor(0x88EEFF)));
        tooltip.accept(Component.literal("Right-Click to open the Artifact Shaper UI!")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Choose ANY artifact and pick which substats to replace or reroll!")
                .withStyle(s -> s.withColor(0x88FFCC)));
    }
}
