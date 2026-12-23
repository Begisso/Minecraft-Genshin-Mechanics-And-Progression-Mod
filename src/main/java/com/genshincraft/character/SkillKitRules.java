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

    private static final Set<String> DISTINCT_HOLD_SKILLS = Set.of(
            "nahida", "charlotte",
            "zhongli", "kazuha", "venti", "bennett", "diona", "razor", "lisa",
            "jean", "traveler_anemo", "traveler_geo", "traveler_hydro",
            "mavuika", "furina", "yelan", "sayu", "kirara", "mualani",
            "beidou", "yunjin", "candace", "shenhe", "eula", "navia",
            "alhaitham", "chiori", "kinich", "chasca", "lauma", "columbina"
    );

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
            case "xiao", "klee", "nefer", "varesa" -> 2;
            case "sucrose", "shenhe", "yelan", "xianyun", "kinich", "mualani" -> constellation >= 1 ? 2 : 1;
            case "ganyu", "navia", "arlecchino" -> constellation >= 2 ? 2 : 1;
            case "lynette" -> constellation >= 4 ? 2 : 1;
            default -> 1;
        };
    }

    public static int maxRecastSteps(String charId) {
        if (charId == null) return 1;
        return switch (charId) {
            case "nilou", "diluc", "xianyun" -> 3;
            case "keqing", "dehya", "clorinde" -> 2;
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
            default -> hasDistinctHoldSkill(charId) ? "Tap [R] · Hold [R] for Charged Skill" : "Tap [R]";
        };
    }
}
