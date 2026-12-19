package com.genshincraft.artifact;

import com.genshincraft.character.StatType;
import net.minecraft.nbt.NbtCompound;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Owned Genshin Artifact piece supporting ALL 5 rarities (1*-5*),
 * real Artifact EXP curves, 80% EXP carryover when fed as fodder,
 * authentic Genshin 2x/5x enhancement procs, and +4/+8/+12/+16/+20 substat rolls!
 */
public class ArtifactInstance {
    public final UUID uuid;
    public final ArtifactSet set;
    public final ArtifactSlot slot;
    public final int rarity; // 1, 2, 3, 4, or 5
    public int level;        // 1*-2* max 4, 3* max 12, 4* max 16, 5* max 20
    public int exp;          // EXP toward next level
    public int totalExpInvested; // Tracked for authentic 80% EXP carryover when fed!
    public final StatType mainStat;
    public final EnumMap<StatType, Double> substats = new EnumMap<>(StatType.class);

    public record FeedResult(int expGained, int bonusMultiplier, int levelsGained, int substatRolls) {}

    public ArtifactInstance(UUID uuid, ArtifactSet set, ArtifactSlot slot, int rarity, int level, StatType mainStat) {
        this.uuid = uuid;
        this.set = set;
        this.slot = slot;
        this.rarity = Math.max(1, Math.min(5, rarity));
        this.level = Math.max(0, Math.min(maxLevel(), level));
        this.exp = 0;
        this.totalExpInvested = 0;
        this.mainStat = mainStat;
    }

    public int maxLevel() {
        return switch (rarity) {
            case 1, 2 -> 4;
            case 3 -> 12;
            case 4 -> 16;
            default -> 20;
        };
    }

    /** Authentic Genshin base fodder EXP per rarity + 80% of invested EXP. */
    public int fodderExpValue() {
        int base = switch (rarity) {
            case 1 -> 420;
            case 2 -> 840;
            case 3 -> 1260;
            case 4 -> 2520;
            default -> 3780;
        };
        return base + (int) (totalExpInvested * 0.80);
    }

    /** EXP needed to advance from {@code level} to {@code level + 1}. */
    public int expRequiredForNextLevel() {
        if (level >= maxLevel()) return 0;
        double rarityMult = switch (rarity) {
            case 1 -> 0.25;
            case 2 -> 0.40;
            case 3 -> 0.60;
            case 4 -> 0.80;
            default -> 1.00;
        };
        // Smooth Genshin-proportioned curve: +0->+1 ~ 1,200 (5*), scaling cleanly up to +19->+20 ~ 12,000
        return (int) Math.max(300, (1200 + level * 520) * rarityMult);
    }

    public double mainStatValue() {
        double max5Star = switch (mainStat) {
            case HP_FLAT -> 7.2;
            case ATK_FLAT -> 3.8;
            case HP_PCT, ATK_PCT, PYRO_DMG, HYDRO_DMG, CRYO_DMG, ELECTRO_DMG, ANEMO_DMG, GEO_DMG, DENDRO_DMG -> 0.466;
            case DEF_PCT, PHYSICAL_DMG -> 0.583;
            case EM -> 186.5;
            case ER_PCT -> 0.518;
            case CRIT_RATE -> 0.311;
            case CRIT_DMG -> 0.622;
            case HEALING_BONUS -> 0.359;
            default -> 0.30;
        };
        double rarityScale = switch (rarity) {
            case 1 -> 0.25;
            case 2 -> 0.40;
            case 3 -> 0.58;
            case 4 -> 0.78;
            default -> 1.00;
        };
        double scaledMax = max5Star * rarityScale;
        double start = scaledMax * 0.15;
        double t = level / (double) Math.max(1, maxLevel());
        return start + (scaledMax - start) * t;
    }

    /**
     * Feeds another artifact into this artifact (just like Genshin Impact!).
     * Applies 80% EXP carryover, authentic 2x (9%) / 5x (1%) bonus proc, and rolls substats every +4 levels.
     */
    public FeedResult feedArtifact(ArtifactInstance fodder, Random rng) {
        if (fodder == null || fodder == this || level >= maxLevel()) {
            return new FeedResult(0, 1, 0, 0);
        }
        int baseGain = fodder.fodderExpValue();
        double roll = rng.nextDouble();
        int mult = roll < 0.01 ? 5 : (roll < 0.10 ? 2 : 1);
        int gained = baseGain * mult;
        return addExp(gained, mult, rng);
    }

    public FeedResult addExp(int gained, int mult, Random rng) {
        if (gained <= 0 || level >= maxLevel()) return new FeedResult(0, mult, 0, 0);
        int startLv = level;
        int prevTier = level / 4;
        exp += gained;
        totalExpInvested += gained;

        while (level < maxLevel()) {
            int req = expRequiredForNextLevel();
            if (exp >= req) {
                exp -= req;
                level++;
            } else {
                break;
            }
        }
        if (level >= maxLevel()) {
            exp = 0;
        }
        int nextTier = level / 4;
        int subRolls = Math.max(0, nextTier - prevTier);
        for (int i = 0; i < subRolls; i++) {
            ArtifactGenerator.rollSubstatUpgrade(this, rng);
        }
        return new FeedResult(gained, mult, level - startLv, subRolls);
    }

    /** Direct +4 tier upgrade helper (used by tests / creative shortcuts). */
    public boolean upgradeTier(Random rng) {
        int cap = maxLevel();
        if (level >= cap) return false;
        int prevTier = level / 4;
        level = Math.min(cap, level + 4);
        int nextTier = level / 4;
        for (int i = prevTier; i < nextTier; i++) {
            ArtifactGenerator.rollSubstatUpgrade(this, rng);
        }
        return true;
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putUuid("uuid", uuid);
        nbt.putString("set", set.id());
        nbt.putInt("slot", slot.index());
        nbt.putInt("rarity", rarity);
        nbt.putInt("lv", level);
        nbt.putInt("exp", exp);
        nbt.putInt("totExp", totalExpInvested);
        nbt.putString("main", mainStat.name());
        NbtCompound subs = new NbtCompound();
        for (Map.Entry<StatType, Double> e : substats.entrySet()) {
            subs.putDouble(e.getKey().name(), e.getValue());
        }
        nbt.put("subs", subs);
        return nbt;
    }

    public static ArtifactInstance fromNbt(NbtCompound nbt) {
        UUID id = nbt.containsUuid("uuid") ? nbt.getUuid("uuid") : UUID.randomUUID();
        ArtifactSet set = ArtifactSet.fromId(nbt.getString("set"));
        ArtifactSlot slot = ArtifactSlot.byIndex(nbt.getInt("slot"));
        int rarity = Math.max(1, nbt.getInt("rarity"));
        int lv = nbt.getInt("lv");
        StatType main = StatType.HP_FLAT;
        try {
            main = StatType.valueOf(nbt.getString("main"));
        } catch (IllegalArgumentException ignored) {}
        ArtifactInstance inst = new ArtifactInstance(id, set, slot, rarity, lv, main);
        inst.exp = nbt.getInt("exp");
        inst.totalExpInvested = nbt.getInt("totExp");
        if (nbt.contains("subs")) {
            NbtCompound subs = nbt.getCompound("subs");
            for (String key : subs.getKeys()) {
                try {
                    inst.substats.put(StatType.valueOf(key), subs.getDouble(key));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return inst;
    }
}
