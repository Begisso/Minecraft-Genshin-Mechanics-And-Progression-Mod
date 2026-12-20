package com.genshincraft.character;

import com.genshincraft.element.Element;

/**
 * Immutable definition of a playable Genshin character, scaled to Minecraft
 * and balanced under the anti-powercreep standardized power budget.
 */
public record CharacterDef(
        String id,
        String displayName,
        String region,             // Mondstadt, Liyue, Inazuma, Sumeru, Fontaine, Natlan, Traveler
        int rarity,                // 4 or 5
        Element element,
        WeaponType weaponType,
        CharacterRole role,
        boolean slimModel,         // true = Alex 3px arms, false = Steve 4px arms
        ScalingStat scalingStat,   // ATK, HP, DEF, or EM (eliminates split-scaling traps!)
        SkillStyle skillStyle,
        BurstStyle burstStyle,
        // Minecraft-adapted base stats at Lv.1 and Lv.90
        double hpLv1,
        double hpLv90,
        double atkLv1,
        double atkLv90,
        double defLv1,
        double defLv90,
        StatType ascensionStat,
        double ascensionStatMax,
        // Combat kit parameters
        String skillName,
        String skillDesc,
        int skillCooldownTicks,
        double skillMultiplier,
        float skillGaugeUnits,
        int skillParticles,
        String burstName,
        String burstDesc,
        int burstCooldownTicks,
        int burstEnergyCost,
        double burstMultiplier,
        float burstGaugeUnits,
        double normalMultiplier,
        double chargedMultiplier,
        // Ascension Passives (A1 = Asc 1 / Lv.20+, A4 = Asc 4 / Lv.60+)
        String a1Name,
        String a1Desc,
        String a4Name,
        String a4Desc,
        // Constellations C1..C6
        String[] constellationNames,
        String[] constellationDescs
) {
    public enum ScalingStat {
        ATK, HP, DEF, EM
    }

    public enum SkillStyle {
        CLEAVE,
        DASH_STRIKE,
        VORTEX_PULL,
        OFF_FIELD_TURRET,
        ORBIT_RING,
        SHIELD_CAST,
        INFUSION_ENTER,
        MARK_CHAIN,
        RANGED_SHOT,
        TEAM_BUFF_HEAL
    }

    public enum BurstStyle {
        NUKE_AOE,
        INFUSION_STANCE,
        COORDINATED_STRIKES,
        ORBIT_PULSE_ZONE,
        TEAM_BUFF_FIELD
    }

    public double baseHpAt(int level, int ascension) {
        return interpolateStat(hpLv1, hpLv90, level, ascension, false);
    }

    public double baseAtkAt(int level, int ascension) {
        return interpolateStat(atkLv1, atkLv90, level, ascension, true);
    }

    public double baseDefAt(int level, int ascension) {
        return interpolateStat(defLv1, defLv90, level, ascension, true);
    }

    private static double interpolateStat(double lv1, double lv90, int level, int ascension, boolean genshinCurve) {
        int lv = Math.max(1, Math.min(100, level));
        int asc = Math.max(0, Math.min(6, ascension));
        double baseLv = Math.min(90, lv);
        double t = (baseLv - 1) / 89.0;
        double progress = genshinCurve ? (0.55 * t + 0.45 * t * t) : t;
        double stat = lv1 + (lv90 - lv1) * (0.82 * progress + 0.18 * (asc / 6.0));
        // Masterless Stella Fortuna (Nether Star) Level Break beyond Lv.90: +4% at Lv.95, +8% at Lv.100!
        if (lv > 90) {
            stat *= 1.0 + ((lv - 90) / 10.0) * 0.08;
        }
        return stat;
    }

    public double ascensionStatAt(int ascension) {
        return switch (Math.max(0, Math.min(6, ascension))) {
            case 0, 1 -> 0.0;
            case 2 -> ascensionStatMax * 0.25;
            case 3, 4 -> ascensionStatMax * 0.50;
            case 5 -> ascensionStatMax * 0.75;
            default -> ascensionStatMax;
        };
    }

    public double extractScalingValue(ComputedStats stats) {
        return extractScalingValue(stats, 90);
    }

    public double extractScalingValue(ComputedStats stats, int level) {
        double t = (Math.max(1, Math.min(90, level)) - 1) / 89.0;
        double curve = 0.45 * t + 0.55 * t * t;
        return switch (scalingStat) {
            // Keeps Lv.1 Minecraft HP hearts survival-safe (~20 HP) while matching Genshin's humble Lv.1->Lv.90 damage curve!
            case HP -> stats.maxHp() * (0.14 + 0.31 * curve);
            case DEF -> stats.totalDef();
            case EM -> stats.totalAtk() + stats.em() * (0.008 + 0.022 * curve);
            case ATK -> stats.totalAtk();
        };
    }

    public static double talentLevelFactor(int talentLevel) {
        int tl = Math.max(1, Math.min(15, talentLevel));
        return 1.0 + (tl - 1) * 0.08;
    }

    /**
     * Anti-powercreep C6 parity curve:
     * 4-star at C0 operates at 88% of a 5-star budget and reaches full 100% parity by C6!
     */
    public double constellationPowerFactor(int constellation) {
        int c = Math.max(0, Math.min(6, constellation));
        if (rarity == 4) {
            return 0.88 + c * 0.02;
        }
        return 1.00 + c * 0.03;
    }

    /**
     * Standardized Anti-Powercreep Factory: automatically assigns balanced Minecraft-scaled base stats
     * strictly by (rarity, role, scalingStat) so 1.0 Mondstadt legends match 5.x Natlan icons!
     */
    public static CharacterDef balanced(
            String id, String name, String region, int rarity, Element el, WeaponType weap,
            CharacterRole role, boolean slim, ScalingStat scale,
            SkillStyle skillStyle, BurstStyle burstStyle, StatType ascStat,
            String skillName, String skillDesc, int skillCdSec,
            String burstName, String burstDesc, int burstCost,
            String a1Name, String a1Desc, String a4Name, String a4Desc
    ) {
        boolean five = rarity >= 5;
        // Standardized Anti-Powercreep Stat Budgets!
        double hp1 = scale == ScalingStat.HP ? (five ? 21.0 : 20.0) : (five ? 19.0 : 18.0);
        double hp90 = scale == ScalingStat.HP ? (five ? 47.0 : 44.0) : (role == CharacterRole.HEALER_SUPPORT ? 43.0 : (five ? 41.0 : 38.0));
        // Authentic Genshin Base ATK/DEF Lv.1 -> Lv.90 (~9.5x growth), keeping Lv.90 endgame peak identical!
        double atk1 = role == CharacterRole.HYPERCARRY ? (five ? 2.0 : 1.85) : (five ? 1.85 : 1.70);
        double atk90 = role == CharacterRole.HYPERCARRY ? (five ? 18.6 : 16.8) : (five ? 16.8 : 15.5);
        double def1 = scale == ScalingStat.DEF ? 2.1 : 1.8;
        double def90 = scale == ScalingStat.DEF ? (five ? 19.6 : 19.0) : (five ? 15.5 : 14.8);

        double ascMax = switch (ascStat) {
            case CRIT_RATE -> five ? 0.192 : 0.144;
            case CRIT_DMG -> five ? 0.384 : 0.288;
            case EM -> five ? 115.0 : 96.0;
            case ER_PCT -> five ? 0.320 : 0.267;
            case DEF_PCT -> five ? 0.360 : 0.300;
            case HEALING_BONUS -> five ? 0.222 : 0.185;
            default -> five ? 0.288 : 0.240; // ATK%, HP%, Elemental DMG%
        };

        double skillMult = switch (skillStyle) {
            case OFF_FIELD_TURRET, ORBIT_RING -> 1.85;
            case SHIELD_CAST, TEAM_BUFF_HEAL -> 1.95;
            case INFUSION_ENTER -> 2.10;
            default -> 2.40;
        };
        double burstMult = switch (burstStyle) {
            case NUKE_AOE -> 4.55;
            case INFUSION_STANCE -> 3.65;
            case ORBIT_PULSE_ZONE, COORDINATED_STRIKES -> 3.80;
            case TEAM_BUFF_FIELD -> 2.95;
        };
        double naMult = role == CharacterRole.HYPERCARRY ? 1.10 : 0.94;
        double caMult = role == CharacterRole.HYPERCARRY ? 1.65 : 1.48;

        int sCdTicks = Math.max(80, Math.min(300, skillCdSec * 20));
        int bCdTicks = Math.max(220, Math.min(360, burstCost * 4));
        int particles = skillCdSec <= 7 ? 3 : 4;

        String[] cNames = {
                name + " C1: Awakening",
                name + " C2: Resonance",
                name + " C3: Skill Mastery",
                name + " C4: Synergy",
                name + " C5: Burst Mastery",
                name + " C6: Apex"
        };
        String[] cDescs = {
                "Enhances " + skillName + " utility and boosts base power.",
                "Improves team Elemental synergy and stat scaling.",
                skillName + " Talent Lv. +3.",
                "Grants bonus team DMG / Energy flow on ability cast.",
                burstName + " Talent Lv. +3.",
                "Unlocks full peak " + el.displayName() + " mastery (rebalanced parity!)."
        };

        return new CharacterDef(
                id, name, region, rarity, el, weap, role, slim, scale, skillStyle, burstStyle,
                hp1, hp90, atk1, atk90, def1, def90, ascStat, ascMax,
                skillName, skillDesc, sCdTicks, skillMult, 1.5f, particles,
                burstName, burstDesc, bCdTicks, burstCost, burstMult, 2.0f,
                naMult, caMult,
                a1Name, a1Desc, a4Name, a4Desc,
                cNames, cDescs
        );
    }
}
