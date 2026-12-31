package com.genshincraft.enchantment;

import com.genshincraft.progression.WorldLevelProgression;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 40 Custom Genshin Weapon Enchantments across 4 mutually exclusive build slots
 * (Core Offense · Combat Flow · Elemental & Reactions · Tactical — up to 4 enchantments per Genshin Weapon!).
 * Base max level is Lv.5, scaling smoothly up to {@code 5 + World Level} as the player progresses!
 */
public enum GenshinWeaponEnchantment {
    // =========================================================================
    // SLOT 1: CORE OFFENSE (10 Enchantments — pick 1 per weapon)
    // =========================================================================
    LEYLINE_EDGE(
            "leyline_edge", "Leyline Edge", Category.CORE_OFFENSE, 5, 0xFFE8B84A,
            "+5% Base ATK & +4% All DMG per level."
    ),
    CELESTIAL_CRIT(
            "celestial_crit", "Celestial Precision", Category.CORE_OFFENSE, 5, 0xFFFF7898,
            "+2.5% CRIT Rate & +6% CRIT DMG per level."
    ),
    VITAL_SURGE(
            "vital_surge", "Vital Surge", Category.CORE_OFFENSE, 5, 0xFF6CE67A,
            "+6% Max HP, +5% DEF & +4% Healing Bonus per level."
    ),
    IRONCLAD_BASTION(
            "ironclad_bastion", "Ironclad Bastion", Category.CORE_OFFENSE, 5, 0xFFE6C275,
            "+9% DEF & converts 8% Total DEF/lv into Flat ATK."
    ),
    BLOODSTONE_OATH(
            "bloodstone_oath", "Bloodstone Oath", Category.CORE_OFFENSE, 5, 0xFFFF6878,
            "+9% Max HP & converts 1.2% Max HP/lv into Flat ATK."
    ),
    SCARLET_CRESCENDO(
            "scarlet_crescendo", "Scarlet Crescendo", Category.CORE_OFFENSE, 5, 0xFFFF5A5A,
            "+10% CRIT DMG & +3% All DMG per level."
    ),
    KEEN_EYE(
            "keen_eye", "Hawk's Keen Eye", Category.CORE_OFFENSE, 5, 0xFFFFB266,
            "+4.5% CRIT Rate & +18 Flat ATK per level."
    ),
    SOVEREIGN_MIGHT(
            "sovereign_might", "Sovereign Might", Category.CORE_OFFENSE, 5, 0xFFFFD046,
            "+8% ATK% & +3.5% Elemental & Physical DMG per level."
    ),
    UNYIELDING_WRATH(
            "unyielding_wrath", "Unyielding Wrath", Category.CORE_OFFENSE, 5, 0xFFFF4D6A,
            "+3% All DMG/lv (+7%/lv total when below 70% HP)."
    ),
    RADIANT_ZENITH(
            "radiant_zenith", "Radiant Zenith", Category.CORE_OFFENSE, 5, 0xFFFFF28C,
            "+6% All DMG/lv & +2% CRIT Rate/lv when above 80% HP."
    ),

    // =========================================================================
    // SLOT 2: COMBAT FLOW (10 Enchantments — pick 1 per weapon)
    // =========================================================================
    FAVONIAN_FLOW(
            "favonian_flow", "Favonian Flow", Category.COMBAT_FLOW, 5, 0xFF84E8FF,
            "+7% ER/lv; CRITs (15%+5%/lv, 6s CD) spawn 2 Energy Particles."
    ),
    ARCHON_RESONANCE(
            "archon_resonance", "Archon's Resonance", Category.COMBAT_FLOW, 5, 0xFFC884FF,
            "+6% Burst DMG/lv; Burst restores 3+1/lv Energy to the party."
    ),
    HARMONIC_SKILL(
            "harmonic_skill", "Harmonic Tempo", Category.COMBAT_FLOW, 5, 0xFF7CC8FF,
            "+6% Skill DMG/lv; Skill hits (12%+4%/lv, 8s CD) refund 25% Skill CD."
    ),
    VANGUARD_STRIKE(
            "vanguard_strike", "Vanguard Strike", Category.COMBAT_FLOW, 5, 0xFFFFA858,
            "+6% Normal/Charged/Plunge DMG & +4% Move Speed per level."
    ),
    SACRIFICIAL_ECHO(
            "sacrificial_echo", "Sacrificial Echo", Category.COMBAT_FLOW, 5, 0xFF66B8FF,
            "+4% ER/lv; Skill hits (8%+4%/lv, 16s CD) reset Skill CD completely."
    ),
    QUICKSWAP_CADENCE(
            "quickswap_cadence", "Quickswap Cadence", Category.COMBAT_FLOW, 5, 0xFF9EE8FF,
            "Swapping in grants +7% All DMG/lv & +3% CRIT Rate/lv for 6s."
    ),
    OATHSWORN_CHARGE(
            "oathsworn_charge", "Oathsworn Charge", Category.COMBAT_FLOW, 5, 0xFFFFBA70,
            "+9% Charged Attack DMG/lv & -10% Charged Attack Hunger cost/lv."
    ),
    STARFALL_PLUNGE(
            "starfall_plunge", "Starfall Plunge", Category.COMBAT_FLOW, 5, 0xFF8AF5D8,
            "+14% Plunge DMG/lv & Plunge hits unleash 18%/lv ATK AoE tremor."
    ),
    CATACLYSMIC_FINALE(
            "cataclysmic_finale", "Cataclysmic Finale", Category.COMBAT_FLOW, 5, 0xFFE078FF,
            "+9% Burst DMG/lv & +3% Burst CRIT Rate/lv."
    ),
    ENDLESS_VOLLEY(
            "endless_volley", "Endless Volley", Category.COMBAT_FLOW, 5, 0xFF70E0FF,
            "+8% Normal Attack DMG/lv & NA hits (3s CD) restore 0.8+0.4/lv Energy."
    ),

    // =========================================================================
    // SLOT 3: ELEMENTAL & REACTIONS (10 Enchantments — pick 1 per weapon)
    // =========================================================================
    ASTRAL_MASTERY(
            "astral_mastery", "Astral Mastery", Category.ELEMENTAL_MASTERY, 5, 0xFF74F0C8,
            "+32 EM & +6% All Elemental Reaction DMG per level."
    ),
    VAPOR_OVERDRIVE(
            "vapor_overdrive", "Vapor & Melt Overdrive", Category.ELEMENTAL_MASTERY, 5, 0xFFFF9866,
            "+20 EM/lv & +8% Melt & Vaporize Amplifying DMG/lv."
    ),
    CATALYST_SPARK(
            "catalyst_spark", "Quicken & Hyper Spark", Category.ELEMENTAL_MASTERY, 5, 0xFFA4FF78,
            "+22 EM/lv & +9% Transformative & Quicken Reaction DMG/lv."
    ),
    ELEMENTAL_RESONATOR(
            "elemental_resonator", "Elemental Resonator", Category.ELEMENTAL_MASTERY, 5, 0xFF6CF0FF,
            "+6% Element DMG/lv (+2.5%/lv per matching-element ally)."
    ),
    RAINBOW_HARMONY(
            "rainbow_harmony", "Rainbow Harmony", Category.ELEMENTAL_MASTERY, 5, 0xFFFFB8F0,
            "+3.5% All DMG/lv & +14 EM/lv per unique Element in party."
    ),
    VIRIDESCENT_REND(
            "viridescent_rend", "Viridescent Rend", Category.ELEMENTAL_MASTERY, 5, 0xFF68F0B4,
            "Elemental hits shred -3%/lv target RES to hit Element (6s, cap 45%)."
    ),
    PRISMATIC_CONDUIT(
            "prismatic_conduit", "Prismatic Conduit", Category.ELEMENTAL_MASTERY, 5, 0xFFFFF08A,
            "Every 4s on hit, unleashes a 35%+15%/lv ATK Elemental AoE shockwave."
    ),
    LUNAR_CONVERGENCE(
            "lunar_convergence", "Lunar Convergence", Category.ELEMENTAL_MASTERY, 5, 0xFFCC9EFF,
            "+24 EM/lv & +10% Lunar, Photo & Abyss Reaction DMG/lv."
    ),
    OVERLOAD_DETONATOR(
            "overload_detonator", "Chain Detonator", Category.ELEMENTAL_MASTERY, 5, 0xFFFF884D,
            "Reactions (3.5s CD) blast nearby foes for 25%+12%/lv ATK AoE."
    ),
    CRYSTAL_AEGIS(
            "crystal_aegis", "Crystal Aegis", Category.ELEMENTAL_MASTERY, 5, 0xFFF2D268,
            "+7% Shield Strength/lv; reactions (6s CD) grant 5+2.5/lv HP shield."
    ),

    // =========================================================================
    // SLOT 4: TACTICAL & UTILITY (10 Enchantments — pick 1 per weapon)
    // =========================================================================
    SHATTERING_BREACH(
            "shattering_breach", "Shattering Breach", Category.TACTICAL, 5, 0xFFF2C85B,
            "Ignores 4% DEF/lv (cap 75%) & +12% Shield/Boss Ward DMG/lv."
    ),
    CRIMSON_SIPHON(
            "crimson_siphon", "Crimson Siphon", Category.TACTICAL, 5, 0xFFFF5E6E,
            "Hits heal 1%+0.5%/lv Max HP (2.5s CD) & +5% Shield Strength/lv."
    ),
    ABYSSAL_EXECUTION(
            "abyssal_execution", "Abyssal Execution", Category.TACTICAL, 5, 0xFFBC68FF,
            "+8% DMG/lv vs <50% HP targets & +5% DMG/lv vs Bosses & Legends."
    ),
    TEYVAT_FORTUNE(
            "teyvat_fortune", "Teyvat Fortune", Category.TACTICAL, 5, 0xFFFFD952,
            "+15% Mob XP & +4% Bonus Artifact Drop Chance per level."
    ),
    SKYWARD_MOMENTUM(
            "skyward_momentum", "Skyward Momentum", Category.TACTICAL, 5, 0xFF7AF2D0,
            "+5% Move Speed, -6% Hunger Drain & +10% Plunge DMG per level."
    ),
    TITAN_BANE(
            "titan_bane", "Titan Bane", Category.TACTICAL, 5, 0xFFFF7A52,
            "+9% DMG/lv vs Bosses, Local Legends & Abyssal/Stygian Elites."
    ),
    FIRST_STRIKE(
            "first_strike", "Ambush First Strike", Category.TACTICAL, 5, 0xFFFFE070,
            "+10% DMG/lv & +5% CRIT Rate/lv against foes above 80% HP."
    ),
    GUARDIAN_SANCTUARY(
            "guardian_sanctuary", "Guardian Sanctuary", Category.TACTICAL, 5, 0xFF88F59C,
            "+5% Healing Bonus/lv; Skill casts (6s CD) heal party 1.5+0.6/lv HP."
    ),
    PHANTOM_REAPER(
            "phantom_reaper", "Phantom Reaper", Category.TACTICAL, 5, 0xFFD47AFF,
            "Defeating a foe heals 4%+1.5%/lv Max HP & restores 4+1.5/lv Energy."
    ),
    CHRONO_HASTE(
            "chrono_haste", "Chrono Haste", Category.TACTICAL, 5, 0xFF80E5FF,
            "+5% Move Speed/lv & trims Skill & Burst CDs by 4%/lv on cast."
    );

    public enum Category {
        CORE_OFFENSE("Core", 0xFFFFD866),
        COMBAT_FLOW("Flow", 0xFF88D8FF),
        ELEMENTAL_MASTERY("Elem", 0xFF74F0C8),
        TACTICAL("Tact", 0xFFD488FF);

        public final String shortLabel;
        public final int argbColor;

        Category(String shortLabel, int argbColor) {
            this.shortLabel = shortLabel;
            this.argbColor = argbColor;
        }
    }

    public static final int MAX_ENCHANTS_PER_WEAPON = 4;

    public final String id;
    public final String displayName;
    public final Category category;
    public final int baseMaxLevel;
    public final int argbColor;
    public final String description;

    GenshinWeaponEnchantment(String id, String displayName, Category category, int baseMaxLevel, int argbColor, String description) {
        this.id = id;
        this.displayName = displayName;
        this.category = category;
        this.baseMaxLevel = baseMaxLevel;
        this.argbColor = argbColor;
        this.description = description;
    }

    public int maxLevelForWorldLevel(int worldLevel) {
        return WorldLevelProgression.effectiveGenshinWeaponEnchantMaxLevel(this.baseMaxLevel, worldLevel);
    }

    public static List<GenshinWeaponEnchantment> byCategory(Category category) {
        List<GenshinWeaponEnchantment> out = new ArrayList<>();
        for (GenshinWeaponEnchantment e : values()) {
            if (category == null || e.category == category) {
                out.add(e);
            }
        }
        return out;
    }

    public static GenshinWeaponEnchantment fromId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String k = raw.trim().toLowerCase(Locale.ROOT);
        for (GenshinWeaponEnchantment e : values()) {
            if (e.id.equals(k) || e.name().equalsIgnoreCase(k)) return e;
        }
        return null;
    }

    /** Flat Minecraft XP point cost to apply or upgrade to {@code nextLevel}. */
    public static int xpPointCostForNextLevel(int nextLevel) {
        int lv = Math.max(1, nextLevel);
        return 60 + lv * 35;
    }

    /** Lapis Lazuli cost to apply or upgrade to {@code nextLevel}. */
    public static int lapisCostForNextLevel(int nextLevel) {
        int lv = Math.max(1, nextLevel);
        return 1 + (lv + 1) / 2;
    }

    /** Mora cost to apply or upgrade to {@code nextLevel}. */
    public static long moraCostForNextLevel(int nextLevel) {
        int lv = Math.max(1, nextLevel);
        return 15_000L * lv;
    }

    public static String toRoman(int level) {
        if (level <= 0) return "";
        if (level > 30) return String.valueOf(level);
        int[] vals = {10, 9, 5, 4, 1};
        String[] syms = {"X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int rem = level;
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(syms[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    public String formatNameWithLevel(int level) {
        return this.displayName + " " + toRoman(level);
    }
}
