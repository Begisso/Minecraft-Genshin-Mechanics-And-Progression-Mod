package com.genshincraft.artifact;

import com.genshincraft.character.StatType;
import net.minecraft.nbt.CompoundTag;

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
    public final int rarity;
    public int level;
    public int exp;
    public int totalExpInvested;
    public boolean locked = false;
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

    public int expRequiredForNextLevel() {
        if (level >= maxLevel()) return 0;
        double rarityMult = switch (rarity) {
            case 1 -> 0.25;
            case 2 -> 0.40;
            case 3 -> 0.60;
            case 4 -> 0.80;
            default -> 1.00;
        };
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

    public FeedResult feedArtifact(ArtifactInstance fodder, Random rng) {
        if (fodder == null || fodder == this || fodder.locked || level >= maxLevel()) {
            return new FeedResult(0, 1, 0, 0);
        }
        int baseGain = fodder.fodderExpValue();
        double roll = rng.nextDouble();
        int mult = roll < 0.01 ? 5 : (roll < 0.10 ? 2 : 1);
        return addExp(baseGain * mult, mult, rng);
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

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("uuid", uuid.toString());
        nbt.putString("set", set.id());
        nbt.putInt("slot", slot.index());
        nbt.putInt("rarity", rarity);
        nbt.putInt("lv", level);
        nbt.putInt("exp", exp);
        nbt.putInt("totExp", totalExpInvested);
        if (locked) {
            nbt.putBoolean("locked", true);
        }
        nbt.putString("main", mainStat.name());
        CompoundTag subs = new CompoundTag();
        for (Map.Entry<StatType, Double> e : substats.entrySet()) {
            subs.putDouble(e.getKey().name(), e.getValue());
        }
        nbt.put("subs", subs);
        return nbt;
    }

    public static ArtifactInstance fromNbt(CompoundTag nbt) {
        UUID id;
        try {
            String s = nbt.getStringOr("uuid", "");
            id = s.isEmpty() ? UUID.randomUUID() : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            id = UUID.randomUUID();
        }
        ArtifactSet set = ArtifactSet.fromId(nbt.getStringOr("set", "gladiators_finale"));
        ArtifactSlot slot = ArtifactSlot.byIndex(nbt.getIntOr("slot", 0));
        int rarity = Math.max(1, nbt.getIntOr("rarity", 3));
        int lv = nbt.getIntOr("lv", 0);
        StatType main = StatType.HP_FLAT;
        try {
            main = StatType.valueOf(nbt.getStringOr("main", "HP_FLAT"));
        } catch (IllegalArgumentException ignored) {}
        ArtifactInstance inst = new ArtifactInstance(id, set, slot, rarity, lv, main);
        inst.exp = nbt.getIntOr("exp", 0);
        inst.totalExpInvested = nbt.getIntOr("totExp", 0);
        inst.locked = nbt.getBooleanOr("locked", false);
        CompoundTag subs = nbt.getCompoundOrEmpty("subs");
        for (String key : subs.keySet()) {
            try {
                StatType st = StatType.valueOf(key);
                inst.substats.put(st, sanitizeSubstatValue(st, subs.getDoubleOr(key, 0.0)));
            } catch (IllegalArgumentException ignored) {}
        }
        return inst;
    }

    /**
     * Auto-migrates legacy artifacts shaped/transmuted when DustOfEnlightenmentItem mistakenly used
     * raw unscaled Genshin flat substat rolls (HP_FLAT=269, ATK_FLAT=18, DEF_FLAT=21 instead of
     * Minecraft-scaled 0.60 / 0.30 / 0.36), preserving the exact roll count cleanly!
     */
    public static double sanitizeSubstatValue(StatType stat, double value) {
        if (stat == null || !Double.isFinite(value) || value <= 0.0) return Math.max(0.0, Double.isFinite(value) ? value : 0.0);
        return switch (stat) {
            case HP_FLAT -> value > 10.0 ? Math.max(0.30, Math.min(4.50, value * (0.60 / 269.0))) : value;
            case ATK_FLAT -> value > 5.0 ? Math.max(0.15, Math.min(2.30, value * (0.30 / 18.0))) : value;
            case DEF_FLAT -> value > 6.0 ? Math.max(0.18, Math.min(2.80, value * (0.36 / 21.0))) : value;
            default -> value;
        };
    }
}
