package com.genshincraft.character;

import java.util.Set;

/**
 * Pure metadata & kit rules for character-specific Elemental Skill input modes:
 * - Instant Tap vs. Hold-Charge Skills (R tap vs. R hold)
 * - Viewfinder Aiming Hold Skills (Nahida: up to 8 targets / 24 blocks + flora harvest; Charlotte: 5 targets / 22 blocks)
 * - Multi-Step Combo / Recast Skills (Nilou 3-step Pirouette -> Sword Dance / Whirling Steps, Diluc 3-step, Keqing 2-step Stiletto, Xianyun 3-step Skyladder, Dehya 2-step, Clorinde 2-step)
 * - Multi-Charge Skills (Yae Miko 3x Sakura, Xiao 2x, Klee 2x, Varesa 2x, Nefer 2x, C1/C2 constellation bonus charges)
 */
public final class SkillKitRules {
    private SkillKitRules() {}

    public static final int HOLD_THRESHOLD_TICKS = 6; // 0.30s hold differentiates Tap vs. Hold Skill
    public static final int AMBER_MAX_HOLD_TICKS = 30; // 1.50s hold reaches maximum Baron Bunny throw distance
    public static final double BARON_BUNNY_AGGRO_RADIUS = 5.0; // 5-block aggro taunt radius
    public static final int ANEMO_MC_HOLD_MAX_TICKS = 42; // ~2.1s max Palm Vortex continuous hold-pull duration
    public static final int HYDRO_MC_HOLD_MAX_TICKS = 60; // ~3.0s crisp Dewdrop volley (no ball spam!)
    public static final int HYDRO_MC_DEWDROP_INTERVAL_TICKS = 10; // 0.50s between channeled Hydro MC Dewdrops
    public static final int LISA_TAP_SKILL_CD_TICKS = 20;  // Authentic 1.0s Violet Arc Tap E cooldown
    public static final int LISA_HOLD_SKILL_CD_TICKS = 320; // Authentic 16.0s Violet Arc Hold E cooldown
    public static final int LISA_HOLD_MAX_TICKS = 38; // ~1.9s hold channel for purple sky + 4 magic circles detonation
    public static final int JEAN_HOLD_MAX_TICKS = 80; // ~4.0s hold lift enemy around sword

    /** Pure rule helper: Baron Bunny has exactly double Amber's Max HP. */
    public static double computeBaronBunnyMaxHp(double amberMaxHp) {
        return Math.max(2.0, amberMaxHp * 2.0);
    }

    public static boolean isChanneledHoldSkill(String charId) {
        return "traveler_anemo".equals(charId)
                || "traveler_hydro".equals(charId)
                || "jean".equals(charId)
                || "lisa".equals(charId)
                || "yelan".equals(charId)
                || "kirara".equals(charId)
                || "lynette".equals(charId)
                || "shikanoin_heizou".equals(charId);
    }

    public static int maxChanneledHoldTicks(String charId) {
        if ("traveler_hydro".equals(charId)) return HYDRO_MC_HOLD_MAX_TICKS;
        if ("lisa".equals(charId)) return LISA_HOLD_MAX_TICKS;
        if ("jean".equals(charId)) return JEAN_HOLD_MAX_TICKS;
        if ("yelan".equals(charId)) return 66; // 3.3s Lifeline dash
        if ("kirara".equals(charId)) return 200; // 10s Catbox parcel form!
        if ("lynette".equals(charId)) return 56; // 2.8s Pilfering Shadow sprint!
        if ("shikanoin_heizou".equals(charId)) return 36; // 1.8s Declension charge up to 4/4 stacks!
        return ANEMO_MC_HOLD_MAX_TICKS;
    }

    public static boolean isAimedHoldPlacementSkill(String charId) {
        return "traveler_geo".equals(charId) || "ningguang".equals(charId)
                || "mika".equals(charId) || "chevreuse".equals(charId);
    }

    /** True for characters with distinct Tap [G] vs Hold [G] Burst mechanics (Varesa/Flins 30-Energy Tap vs Full Hold, Anastasya Off-Field Tap vs On-Field Hold, Skirk Extinction vs Ruin!). */
    public static boolean hasDistinctHoldBurst(String charId) {
        return "varesa".equals(charId) || "flins".equals(charId) || "anastasya".equals(charId) || "skirk".equals(charId);
    }

    private static final Set<String> DISTINCT_HOLD_SKILLS = Set.of(
            "nahida", "charlotte", "amber", "ningguang", "mika", "chevreuse",
            "zhongli", "kazuha", "venti", "bennett", "diona", "razor", "lisa",
            "jean", "traveler_anemo", "traveler_geo", "traveler_hydro", "traveler_pyro",
            "mavuika", "furina", "yelan", "sayu", "kirara", "mualani", "lynette",
            "beidou", "yunjin", "candace", "shenhe", "eula", "navia",
            "alhaitham", "chiori", "kinich", "chasca", "lauma", "columbina",
            "anastasya", "linnea", "shikanoin_heizou", "skirk", "varka", "fischl",
            "sigewinne", "escoffier", "illuga"
    );

    public static boolean isVariableHoldThrowSkill(String charId) {
        return "amber".equals(charId);
    }

    /** Normalized [0.0..1.0] throw strength ratio for variable-hold throw skills (Amber Baron Bunny). */
    public static float computeHoldThrowRatio(int holdTicks) {
        if (holdTicks <= HOLD_THRESHOLD_TICKS) return 0.0f;
        return Math.min(1.0f, (holdTicks - HOLD_THRESHOLD_TICKS) / (float) (AMBER_MAX_HOLD_TICKS - HOLD_THRESHOLD_TICKS));
    }

    /** Horizontal launch speed (blocks/tick) for Baron Bunny: short lob on tap -> capped long arc on full hold. */
    public static double computeAmberThrowSpeed(float holdRatio) {
        float r = Math.max(0.0f, Math.min(1.0f, holdRatio));
        return 0.42 + r * 0.86; // 0.42 (~3 blocks) up to 1.28 (~15 blocks cap)
    }

    /** Upward arc speed (blocks/tick) for Baron Bunny throw. */
    public static double computeAmberThrowUpward(float holdRatio) {
        float r = Math.max(0.0f, Math.min(1.0f, holdRatio));
        return 0.28 + r * 0.24;
    }

    public static boolean hasDistinctHoldSkill(String charId) {
        return charId != null && DISTINCT_HOLD_SKILLS.contains(charId);
    }

    public static boolean isViewfinderHoldSkill(String charId) {
        return "nahida".equals(charId) || "charlotte".equals(charId);
    }

    /** True for counter-stance characters (Beidou, Yun Jin, Candace) who become immortal while holding E! */
    public static boolean isImmortalCounterHoldSkill(String charId) {
        return "beidou".equals(charId) || "yunjin".equals(charId) || "candace".equals(charId);
    }

    public static int viewfinderMaxTargets(String charId) {
        if ("nahida".equals(charId)) return 8;
        if ("charlotte".equals(charId)) return 5;
        return 0;
    }

    public static double viewfinderRange(String charId) {
        if ("nahida".equals(charId)) return 24.0;
        if ("charlotte".equals(charId)) return 22.0;
        return 0.0;
    }

    public static int maxSkillCharges(String charId, int constellation) {
        if (charId == null) return 1;
        return switch (charId) {
            case "yae_miko" -> 3;
            case "xiao" -> constellation >= 1 ? 3 : 2;
            case "klee", "nefer", "varesa" -> 2;
            case "zhongli", "sucrose", "shenhe", "yelan", "xianyun", "kinich", "mualani", "baizhu" -> constellation >= 1 ? 2 : 1;
            case "ganyu", "navia", "arlecchino" -> constellation >= 2 ? 2 : 1;
            case "lynette", "amber" -> constellation >= 4 ? 2 : 1;
            case "lan_yan" -> constellation >= 6 ? 2 : 1;
            default -> 1;
        };
    }

    public static int maxRecastSteps(String charId) {
        if (charId == null) return 1;
        return switch (charId) {
            case "nilou", "diluc", "xianyun" -> 3;
            case "keqing", "dehya", "clorinde", "odette", "freminet", "chiori" -> 2;
            default -> 1;
        };
    }

    public static boolean isMultiStepSkill(String charId) {
        return maxRecastSteps(charId) > 1;
    }

    public static String skillInputHint(String charId) {
        if (charId == null) return "Tap [R]";
        return switch (charId) {
            case "nahida" -> "Tap: AoE Mark · Hold [R]: Camera Scan (8 targets + Harvest!)";
            case "amber" -> "Tap: Toss Baron Bunny · Hold [R]: Aim & Throw Further (2× HP Taunt + Pyro Boom!)";
            case "charlotte" -> "Tap: Snap · Hold [R]: Kamera Viewfinder (5 targets)";
            case "nilou" -> "3-Step Dance: Mix [R]/[LMB] -> 3rd [R]=Hydro Ring, [LMB]=Hydro Waves!";
            case "diluc" -> "3-Step Pyro Combo: Press [R] up to 3x within 4s!";
            case "keqing" -> "2-Step Stiletto: [R] Throw -> [R] Blink+Infuse (or Hold LMB Detonate)";
            case "yae_miko" -> "3 Charges: Place up to 3 linked Sesshou Sakura totems!";
            case "xianyun" -> "3-Step Skyladder: Press [R] up to 3x mid-air -> LMB Dive Slam!";
            case "zhongli" -> "Tap: Stone Stele · Hold [R]: Jade Shield + 20% All-RES Shred";
            case "kazuha" -> "Tap: Quick Pull+Leap · Hold [R]: Wide Vortex + High Leap";
            case "venti" -> "Tap: Ranged Launch · Hold [R]: High Updraft Wind Current";
            case "bennett" -> "Tap: Fast Slash · Hold [R]: Charged Pyro Explosion";
            case "diona" -> "Tap: 2 Icy Paws · Hold [R]: 5 Paws + Heavy Cryo Shield";
            case "furina" -> "Tap: Salon Solitaire (DPS) · Hold [R]: Toggle Ousia/Pneuma Heal";
            case "mavuika" -> "Tap: Off-Field Pyro Ring · Hold [R]: Flamestrider Infusion";
            case "lisa" -> "Tap: Conductive Orb · Hold [R]: Massive Sky Lightning Strike";
            case "razor" -> "Tap: Electro Claw · Hold [R]: AoE Lightning + Energy Refund";
            case "clorinde" -> "Press [R]: Night Vigil Pistols · Press [R] again: Impale Lunge+Heal";
            case "dehya" -> "Press [R]: Fiery Sanctum · Press [R] again: Reposition Slam";
            case "ineffa" -> "Press [R]: Optical Flow Shield + 20s Birgitta Electro Drone · Enables Lunar-Charged!";
            case "columbina" -> "Press [R]: 25s Orbiting Gravity Ripple + 60-Gravity Interference · Enables ALL Lunar Reactions!";
            case "zibai" -> "Press [R]: 15s Lunar Phase Shift (Geo Infusion) · At >=70 Radiance press [R]: Spirit Steed Horse Charge!";
            case "odette" -> "2-Step Mirror Dance: [R] Summon Cryo Clone -> [R] Mirror Lunge Finale + Cryo Infusion!";
            case "vesna" -> "Press [R]: 4-Wave Staggered Swirl + Anemo/Stellar Infusion -> Press [R] again for Special E Stellar Gale Waltz!";
            default -> hasDistinctHoldSkill(charId) ? "Tap [R] · Hold [R] for Charged Skill" : "Tap [R]";
        };
    }
}
