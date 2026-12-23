package com.genshincraft.artifact;

import com.genshincraft.character.StatType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Generates authentic Genshin Artifacts with slot-specific main stat pools,
 * non-duplicate substats, and +4/+8/+12/+16/+20 substat roll tiers.
 */
public final class ArtifactGenerator {
    private static final StatType[] SUBSTAT_POOL = {
            StatType.HP_FLAT, StatType.ATK_FLAT, StatType.DEF_FLAT,
            StatType.HP_PCT, StatType.ATK_PCT, StatType.DEF_PCT,
            StatType.EM, StatType.ER_PCT, StatType.CRIT_RATE, StatType.CRIT_DMG
    };

    private ArtifactGenerator() {}

    public static ArtifactInstance generate(ArtifactSet set, ArtifactSlot slot, int rarity, Random rng) {
        StatType main = rollMainStat(slot, rng);
        ArtifactInstance inst = new ArtifactInstance(UUID.randomUUID(), set, slot, rarity, 0, main);
        int initialSubCount = switch (rarity) {
            case 1 -> 0;
            case 2 -> rng.nextDouble() < 0.3 ? 1 : 0;
            case 3 -> rng.nextDouble() < 0.2 ? 2 : 1;
            case 4 -> rng.nextDouble() < 0.2 ? 3 : 2;
            default -> rng.nextDouble() < 0.2 ? 4 : 3; // 5*: 80% 3-liner, 20% 4-liner (exact Genshin!)
        };
        for (int i = 0; i < initialSubCount; i++) {
            addNewSubstat(inst, rng);
        }
        return inst;
    }

    public static ArtifactInstance generateRandom(ArtifactSet set, int rarity, Random rng) {
        ArtifactSlot[] slots = ArtifactSlot.values();
        return generate(set, slots[rng.nextInt(slots.length)], rarity, rng);
    }

    /** Valid main stats selectable for each Artifact slot (matching authentic Genshin Impact pools). */
    public static StatType[] validMainStatsFor(ArtifactSlot slot) {
        return switch (slot) {
            case FLOWER -> new StatType[]{StatType.HP_FLAT};
            case PLUME -> new StatType[]{StatType.ATK_FLAT};
            case SANDS -> new StatType[]{
                    StatType.ATK_PCT, StatType.HP_PCT, StatType.DEF_PCT, StatType.ER_PCT, StatType.EM
            };
            case GOBLET -> new StatType[]{
                    StatType.PYRO_DMG, StatType.HYDRO_DMG, StatType.CRYO_DMG, StatType.ELECTRO_DMG,
                    StatType.ANEMO_DMG, StatType.GEO_DMG, StatType.DENDRO_DMG, StatType.PHYSICAL_DMG,
                    StatType.ATK_PCT, StatType.HP_PCT, StatType.DEF_PCT, StatType.EM
            };
            case CIRCLET -> new StatType[]{
                    StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.HEALING_BONUS,
                    StatType.ATK_PCT, StatType.HP_PCT, StatType.DEF_PCT, StatType.EM
            };
        };
    }

    /**
     * Creates a custom Artifact piece with an exact Set, Slot, Main Stat, Rarity, and Target Level
     * (used by Creative Mode's full Artifact Catalog picker), rolling authentic non-duplicate substats
     * and +4/+8/+12/+16/+20 substat upgrades.
     */
    public static ArtifactInstance createCustomArtifact(ArtifactSet set, ArtifactSlot slot, StatType requestedMain,
                                                        int rarity, int targetLevel, Random rng) {
        int clampedRarity = Math.max(1, Math.min(5, rarity));
        StatType[] valid = validMainStatsFor(slot);
        StatType chosenMain = valid[0];
        if (requestedMain != null) {
            for (StatType s : valid) {
                if (s == requestedMain) {
                    chosenMain = s;
                    break;
                }
            }
        }
        ArtifactInstance inst = new ArtifactInstance(UUID.randomUUID(), set, slot, clampedRarity, 0, chosenMain);
        int clampedLevel = Math.max(0, Math.min(inst.maxLevel(), targetLevel));
        int initialSubs = switch (clampedRarity) {
            case 1 -> 0;
            case 2 -> 1;
            case 3 -> 2;
            case 4 -> 3;
            default -> 4;
        };
        for (int i = 0; i < initialSubs; i++) {
            addNewSubstat(inst, rng);
        }
        int upgrades = clampedLevel / 4;
        for (int u = 0; u < upgrades; u++) {
            rollSubstatUpgrade(inst, rng);
        }
        inst.level = clampedLevel;
        inst.exp = 0;
        return inst;
    }

    public static StatType rollMainStat(ArtifactSlot slot, Random rng) {
        return switch (slot) {
            case FLOWER -> StatType.HP_FLAT;
            case PLUME -> StatType.ATK_FLAT;
            case SANDS -> weightedPick(rng,
                    new StatType[]{StatType.HP_PCT, StatType.ATK_PCT, StatType.DEF_PCT, StatType.ER_PCT, StatType.EM},
                    new double[]{26.68, 26.66, 26.66, 10.0, 10.0});
            case GOBLET -> weightedPick(rng,
                    new StatType[]{
                            StatType.HP_PCT, StatType.ATK_PCT, StatType.DEF_PCT, StatType.EM,
                            StatType.PYRO_DMG, StatType.HYDRO_DMG, StatType.CRYO_DMG,
                            StatType.ELECTRO_DMG, StatType.ANEMO_DMG, StatType.GEO_DMG,
                            StatType.DENDRO_DMG, StatType.PHYSICAL_DMG
                    },
                    new double[]{19.25, 19.25, 19.0, 2.5, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0});
            case CIRCLET -> weightedPick(rng,
                    new StatType[]{
                            StatType.HP_PCT, StatType.ATK_PCT, StatType.DEF_PCT,
                            StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.HEALING_BONUS, StatType.EM
                    },
                    new double[]{22.0, 22.0, 22.0, 10.0, 10.0, 10.0, 4.0});
        };
    }

    public static void rollSubstatUpgrade(ArtifactInstance artifact, Random rng) {
        if (artifact.substats.size() < 4) {
            addNewSubstat(artifact, rng);
            return;
        }
        List<StatType> keys = new ArrayList<>(artifact.substats.keySet());
        StatType chosen = keys.get(rng.nextInt(keys.size()));
        double roll = rollSubstatValue(chosen, artifact.rarity, rng);
        artifact.substats.merge(chosen, roll, Double::sum);
    }

    private static void addNewSubstat(ArtifactInstance artifact, Random rng) {
        List<StatType> candidates = new ArrayList<>();
        for (StatType s : SUBSTAT_POOL) {
            if (s != artifact.mainStat && !artifact.substats.containsKey(s)) {
                candidates.add(s);
            }
        }
        if (candidates.isEmpty()) return;
        StatType picked = candidates.get(rng.nextInt(candidates.size()));
        artifact.substats.put(picked, rollSubstatValue(picked, artifact.rarity, rng));
    }

    private static double rollSubstatValue(StatType stat, int rarity, Random rng) {
        // 4 authentic roll tiers (0.7, 0.8, 0.9, 1.0 of max 5* roll)
        double tier = (7 + rng.nextInt(4)) / 10.0;
        double rarityScale = switch (rarity) {
            case 1 -> 0.25;
            case 2 -> 0.40;
            case 3 -> 0.60;
            case 4 -> 0.80;
            default -> 1.00;
        };
        double maxRoll = switch (stat) {
            case HP_FLAT -> 0.70;
            case ATK_FLAT -> 0.35;
            case DEF_FLAT -> 0.42;
            case HP_PCT, ATK_PCT -> 0.0583;
            case DEF_PCT -> 0.0729;
            case EM -> 23.31;
            case ER_PCT -> 0.0648;
            case CRIT_RATE -> 0.0389;
            case CRIT_DMG -> 0.0777;
            default -> 0.04;
        };
        return maxRoll * tier * rarityScale;
    }

    private static StatType weightedPick(Random rng, StatType[] items, double[] weights) {
        double total = 0.0;
        for (double w : weights) total += w;
        double roll = rng.nextDouble() * total;
        double acc = 0.0;
        for (int i = 0; i < items.length; i++) {
            acc += weights[i];
            if (roll <= acc) return items[i];
        }
        return items[items.length - 1];
    }
}
