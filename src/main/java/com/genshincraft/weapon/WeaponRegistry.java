package com.genshincraft.weapon;

import com.genshincraft.character.StatType;
import com.genshincraft.character.WeaponType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Full Genshin Impact Weapon Arsenal (60 iconic 3*, 4*, and 5* weapons across Sword, Claymore, Polearm, Bow, Catalyst),
 * adapted cleanly to Minecraft's ATK curve with tight anti-powercreep 4* vs 5* parity.
 */
public final class WeaponRegistry {
    private static final Map<String, WeaponDef> REGISTRY = new LinkedHashMap<>();

    static {
        registerDefaults();
    }

    private WeaponRegistry() {}

    public static void register(WeaponDef def) {
        REGISTRY.put(def.id(), def);
    }

    public static WeaponDef get(String id) {
        return REGISTRY.getOrDefault(id, REGISTRY.get("harbinger_of_dawn"));
    }

    public static boolean exists(String id) {
        return id != null && REGISTRY.containsKey(id);
    }

    public static Collection<WeaponDef> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static List<String> byRarity(int rarity) {
        List<String> ids = new ArrayList<>();
        for (WeaponDef w : REGISTRY.values()) {
            if (w.rarity() == rarity) ids.add(w.id());
        }
        return ids;
    }

    /**
     * Returns all gacha-pullable weapons of the given rarity, strictly excluding Billet-craftable
     * Prototype weapons so Prototypes are exclusively forged with Boss Billets + Iron/Coal Blocks!
     */
    public static List<String> pullableByRarity(int rarity) {
        List<String> ids = new ArrayList<>();
        for (WeaponDef w : REGISTRY.values()) {
            if (w.rarity() == rarity && !w.craftableWithBillet()) {
                ids.add(w.id());
            }
        }
        return ids;
    }

    public static WeaponDef defaultStarterFor(WeaponType type) {
        return switch (type) {
            case SWORD -> get("harbinger_of_dawn");
            case CLAYMORE -> get("debate_club");
            case POLEARM -> get("white_tassel");
            case BOW -> get("slingshot");
            case CATALYST -> get("thrilling_tales");
        };
    }

    public static WeaponDef craftableFor(WeaponType type) {
        return switch (type) {
            case SWORD -> get("iron_sting");
            case CLAYMORE -> get("prototype_archaic");
            case POLEARM -> get("the_catch");
            case BOW -> get("favonius_warbow");
            case CATALYST -> get("prototype_amber");
        };
    }

    private static void w(String id, String name, int r, WeaponType t, double a1, double a90,
                          StatType sec, double s1, double s90, String pName, String pDesc,
                          StatType pStat, double p1, double p5, boolean craft) {
        register(new WeaponDef(id, name, r, t, a1, a90, sec, s1, s90, pName, pDesc, pStat, p1, p5, craft));
    }

    private static void registerDefaults() {
        // ==================== 3-STAR WEAPONS (10) ====================
        w("harbinger_of_dawn", "Harbinger of Dawn", 3, WeaponType.SWORD, 1.5, 5.1, StatType.CRIT_DMG, 0.102, 0.469,
                "Vigorous", "CRIT Rate +14%-28% while healthy.", StatType.CRIT_RATE, 0.14, 0.28, false);
        w("cool_steel", "Cool Steel", 3, WeaponType.SWORD, 1.5, 5.0, StatType.ATK_PCT, 0.077, 0.352,
                "Bane of Water and Ice", "ATK% +12%-24% vs Hydro/Cryo.", StatType.ATK_PCT, 0.12, 0.24, false);
        w("debate_club", "Debate Club", 3, WeaponType.CLAYMORE, 1.6, 5.2, StatType.ATK_PCT, 0.077, 0.352,
                "Blunt Conclusion", "Skill hits boost ATK +12%-24%.", StatType.ATK_PCT, 0.12, 0.24, false);
        w("bloodtainted_greatsword", "Bloodtainted Greatsword", 3, WeaponType.CLAYMORE, 1.5, 4.9, StatType.EM, 41.0, 187.0,
                "Bane of Fire and Thunder", "Bonus EM +24-60.", StatType.EM, 24.0, 60.0, false);
        w("white_tassel", "White Tassel", 3, WeaponType.POLEARM, 1.5, 5.1, StatType.CRIT_RATE, 0.051, 0.234,
                "Sharp", "Normal Attack & ATK +16%-32%.", StatType.ATK_PCT, 0.16, 0.32, false);
        w("black_tassel", "Black Tassel", 3, WeaponType.POLEARM, 1.4, 4.8, StatType.HP_PCT, 0.102, 0.469,
                "Bane of the Soft", "HP% +12%-24% for shielders.", StatType.HP_PCT, 0.12, 0.24, false);
        w("slingshot", "Slingshot", 3, WeaponType.BOW, 1.4, 4.9, StatType.CRIT_RATE, 0.068, 0.312,
                "Slingshot", "Close-range ATK +16%-32%.", StatType.ATK_PCT, 0.16, 0.32, false);
        w("raven_bow", "Raven Bow", 3, WeaponType.BOW, 1.5, 5.1, StatType.EM, 20.0, 94.0,
                "Bane of Flame and Water", "Bonus EM +24-60.", StatType.EM, 24.0, 60.0, false);
        w("thrilling_tales", "Thrilling Tales of Dragon Slayers", 3, WeaponType.CATALYST, 1.4, 4.9, StatType.HP_PCT, 0.077, 0.352,
                "Heritage", "Bolsters party HP/ATK +16%-32%.", StatType.HP_PCT, 0.16, 0.32, false);
        w("magic_guide", "Magic Guide", 3, WeaponType.CATALYST, 1.4, 4.8, StatType.EM, 41.0, 187.0,
                "Bane of Storm and Tide", "Bonus EM +24-60.", StatType.EM, 24.0, 60.0, false);

        // ==================== 4-STAR WEAPONS (25) ====================
        // Swords (5)
        w("iron_sting", "Iron Sting", 4, WeaponType.SWORD, 2.0, 6.7, StatType.EM, 36.0, 165.0,
                "Infusion Stinger", "Elemental hits grant +12%-24% ATK.", StatType.ATK_PCT, 0.12, 0.24, true);
        w("sacrificial_sword", "Sacrificial Sword", 4, WeaponType.SWORD, 1.9, 6.4, StatType.ER_PCT, 0.133, 0.613,
                "Composed", "Boosts ER +12%-28% for fast rotations.", StatType.ER_PCT, 0.12, 0.28, false);
        w("favonius_sword", "Favonius Sword", 4, WeaponType.SWORD, 1.9, 6.4, StatType.ER_PCT, 0.133, 0.613,
                "Windfall", "CRIT hits accelerate Energy (+10%-24% ER).", StatType.ER_PCT, 0.10, 0.24, false);
        w("amenoma_kageuchi", "Amenoma Kageuchi", 4, WeaponType.SWORD, 1.9, 6.4, StatType.ATK_PCT, 0.120, 0.551,
                "Iwakura Succession", "Skill casts boost ER +12%-28%.", StatType.ER_PCT, 0.12, 0.28, true);
        w("the_black_sword", "The Black Sword", 4, WeaponType.SWORD, 2.0, 6.7, StatType.CRIT_RATE, 0.060, 0.276,
                "Justice", "Normal/Charged ATK +16%-32%.", StatType.ATK_PCT, 0.16, 0.32, false);

        // Claymores (5)
        w("prototype_archaic", "Prototype Archaic", 4, WeaponType.CLAYMORE, 2.1, 7.0, StatType.ATK_PCT, 0.060, 0.276,
                "Crush", "Heavy strikes boost ATK +16%-32%.", StatType.ATK_PCT, 0.16, 0.32, true);
        w("serpent_spine", "Serpent Spine", 4, WeaponType.CLAYMORE, 2.0, 6.7, StatType.CRIT_RATE, 0.060, 0.276,
                "Wavesplitter", "Increases ATK/DMG output +18%-34%.", StatType.ATK_PCT, 0.18, 0.34, false);
        w("whiteblind", "Whiteblind", 4, WeaponType.CLAYMORE, 2.0, 6.7, StatType.DEF_PCT, 0.113, 0.517,
                "Infusion Blade", "Stacks DEF% +18%-36% for Geo carries.", StatType.DEF_PCT, 0.18, 0.36, true);
        w("sacrificial_greatsword", "Sacrificial Greatsword", 4, WeaponType.CLAYMORE, 2.1, 7.0, StatType.ER_PCT, 0.067, 0.306,
                "Composed", "Boosts ER +14%-28%.", StatType.ER_PCT, 0.14, 0.28, false);
        w("tidal_shadow", "Tidal Shadow", 4, WeaponType.CLAYMORE, 2.0, 6.7, StatType.ATK_PCT, 0.090, 0.413,
                "White Sailing Wave", "Receiving healing grants +20%-40% ATK.", StatType.ATK_PCT, 0.20, 0.40, true);

        // Polearms (5)
        w("the_catch", "The Catch", 4, WeaponType.POLEARM, 2.0, 6.7, StatType.ER_PCT, 0.100, 0.459,
                "Shanty", "Burst CRIT Rate +6%-12%.", StatType.CRIT_RATE, 0.06, 0.12, true);
        w("dragons_bane", "Dragon's Bane", 4, WeaponType.POLEARM, 1.9, 6.4, StatType.EM, 48.0, 221.0,
                "Bane of Flame and Water", "Boosts ATK/Reaction +16%-32%.", StatType.ATK_PCT, 0.16, 0.32, false);
        w("deathmatch", "Deathmatch", 4, WeaponType.POLEARM, 1.9, 6.4, StatType.CRIT_RATE, 0.080, 0.368,
                "Gladiator", "Grants +16%-32% ATK.", StatType.ATK_PCT, 0.16, 0.32, false);
        w("favonius_lance", "Favonius Lance", 4, WeaponType.POLEARM, 2.1, 7.0, StatType.ER_PCT, 0.067, 0.306,
                "Windfall", "Boosts ER +12%-26%.", StatType.ER_PCT, 0.12, 0.26, false);
        w("kitain_cross_spear", "Kitain Cross Spear", 4, WeaponType.POLEARM, 2.1, 7.0, StatType.EM, 24.0, 110.0,
                "Samurai Conduct", "Grants +40-80 EM.", StatType.EM, 40.0, 80.0, true);

        // Bows (5)
        w("favonius_warbow", "Favonius Warbow", 4, WeaponType.BOW, 1.9, 6.4, StatType.ER_PCT, 0.133, 0.613,
                "Windfall", "Boosts ER +12%-24%.", StatType.ER_PCT, 0.12, 0.24, true);
        w("the_stringless", "The Stringless", 4, WeaponType.BOW, 2.0, 6.7, StatType.EM, 36.0, 165.0,
                "Arrowless Song", "Skill & Burst power +18%-36% ATK.", StatType.ATK_PCT, 0.18, 0.36, false);
        w("rust", "Rust", 4, WeaponType.BOW, 2.0, 6.7, StatType.ATK_PCT, 0.090, 0.413,
                "Rapid Firing", "Normal Attack ATK +20%-40%.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("prototype_crescent", "Prototype Crescent", 4, WeaponType.BOW, 2.0, 6.7, StatType.ATK_PCT, 0.090, 0.413,
                "Unreturning", "Charged shots boost ATK +20%-40%.", StatType.ATK_PCT, 0.20, 0.40, true);
        w("song_of_stillness", "Song of Stillness", 4, WeaponType.BOW, 2.0, 6.7, StatType.ATK_PCT, 0.090, 0.413,
                "Benthic Pulse", "After healing, gains +16%-32% CRIT DMG.", StatType.CRIT_DMG, 0.16, 0.32, true);

        // Catalysts (5)
        w("prototype_amber", "Prototype Amber", 4, WeaponType.CATALYST, 2.0, 6.6, StatType.HP_PCT, 0.090, 0.413,
                "Gilding", "Burst restores Energy & +12%-24% Healing Bonus.", StatType.HEALING_BONUS, 0.12, 0.24, true);
        w("the_widsith", "The Widsith", 4, WeaponType.CATALYST, 2.0, 6.7, StatType.CRIT_DMG, 0.120, 0.551,
                "Debut", "Grants +60-140 EM burst.", StatType.EM, 60.0, 140.0, false);
        w("sacrificial_fragments", "Sacrificial Fragments", 4, WeaponType.CATALYST, 1.9, 6.4, StatType.EM, 48.0, 221.0,
                "Composed", "Grants +36-72 extra EM.", StatType.EM, 36.0, 72.0, false);
        w("solar_pearl", "Solar Pearl", 4, WeaponType.CATALYST, 2.0, 6.7, StatType.CRIT_RATE, 0.060, 0.276,
                "Solar Shine", "Normal & Skill weave +18%-34% ATK.", StatType.ATK_PCT, 0.18, 0.34, false);
        w("flowing_purity", "Flowing Purity", 4, WeaponType.CATALYST, 2.1, 7.0, StatType.ATK_PCT, 0.060, 0.276,
                "Unfinished Masterpiece", "Skill boosts CRIT DMG +16%-32%.", StatType.CRIT_DMG, 0.16, 0.32, true);

        // ==================== 5-STAR SIGNATURE WEAPONS (25) ====================
        // Swords (5)
        w("mistsplitter_reforged", "Mistsplitter Reforged", 5, WeaponType.SWORD, 2.5, 8.3, StatType.CRIT_DMG, 0.096, 0.441,
                "Mistsplitter's Edge", "Boosts Elemental CRIT DMG +20%-40%.", StatType.CRIT_DMG, 0.20, 0.40, false);
        w("primordial_jade_cutter", "Primordial Jade Cutter", 5, WeaponType.SWORD, 2.3, 7.8, StatType.CRIT_RATE, 0.096, 0.441,
                "Protector's Virtue", "HP% +20%-40% and converts HP to ATK.", StatType.HP_PCT, 0.20, 0.40, false);
        w("freedom_sworn", "Freedom-Sworn", 5, WeaponType.SWORD, 2.4, 8.0, StatType.EM, 43.0, 198.0,
                "Revolutionary Chorale", "Grants party +18%-36% ATK.", StatType.ATK_PCT, 0.18, 0.36, false);
        w("splendor_tranquil_waters", "Splendor of Tranquil Waters", 5, WeaponType.SWORD, 2.3, 7.8, StatType.CRIT_DMG, 0.192, 0.882,
                "Dawn and Dusk", "HP% +16%-32% & Skill DMG.", StatType.HP_PCT, 0.16, 0.32, false);
        w("peak_patrol_song", "Peak Patrol Song", 5, WeaponType.SWORD, 2.3, 7.8, StatType.DEF_PCT, 0.180, 0.827,
                "Halcyon Wind's Lullaby", "DEF% +16%-32% & Elemental buff.", StatType.DEF_PCT, 0.16, 0.32, false);

        // Claymores (5)
        w("wolfs_gravestone", "Wolf's Gravestone", 5, WeaponType.CLAYMORE, 2.5, 8.2, StatType.ATK_PCT, 0.108, 0.496,
                "Wolfish Tracker", "ATK% +20%-40%.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("thousand_blazing_suns", "A Thousand Blazing Suns", 5, WeaponType.CLAYMORE, 2.5, 8.3, StatType.CRIT_RATE, 0.055, 0.221,
                "Sunset Reignites Dawn", "CRIT DMG +20%-40%.", StatType.CRIT_DMG, 0.20, 0.40, false);
        w("redhorn_stonethresher", "Redhorn Stonethresher", 5, WeaponType.CLAYMORE, 2.3, 7.8, StatType.CRIT_DMG, 0.192, 0.882,
                "Gokadaiou Otogibanashi", "DEF% +24%-48% for Geo carries.", StatType.DEF_PCT, 0.24, 0.48, false);
        w("verdict", "Verdict", 5, WeaponType.CLAYMORE, 2.5, 8.3, StatType.CRIT_RATE, 0.055, 0.221,
                "Many Oaths of Dawn", "ATK% +20%-40% on Crystallize.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("beacon_reed_sea", "Beacon of the Reed Sea", 5, WeaponType.CLAYMORE, 2.4, 8.0, StatType.CRIT_RATE, 0.072, 0.331,
                "Desert Watch", "ATK% +20%-40% on Skill hits.", StatType.ATK_PCT, 0.20, 0.40, false);

        // Polearms (5)
        w("staff_of_homa", "Staff of Homa", 5, WeaponType.POLEARM, 2.4, 8.1, StatType.CRIT_DMG, 0.144, 0.662,
                "Reckless Cinnabar", "HP% +20%-40% & ATK scaling.", StatType.HP_PCT, 0.20, 0.40, false);
        w("engulfing_lightning", "Engulfing Lightning", 5, WeaponType.POLEARM, 2.4, 8.1, StatType.ER_PCT, 0.120, 0.551,
                "Timeless Dream", "Converts ER into +22%-42% ATK%.", StatType.ATK_PCT, 0.22, 0.42, false);
        w("primordial_jade_spear", "Primordial Jade Winged-Spear", 5, WeaponType.POLEARM, 2.5, 8.3, StatType.CRIT_RATE, 0.055, 0.221,
                "Eagle Spear of Justice", "On-hit stacking +20%-40% ATK.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("crimson_moons_semblance", "Crimson Moon's Semblance", 5, WeaponType.POLEARM, 2.5, 8.3, StatType.CRIT_RATE, 0.055, 0.221,
                "Ashen Sun's Shadow", "Boosts CRIT DMG +20%-40%.", StatType.CRIT_DMG, 0.20, 0.40, false);
        w("staff_scarlet_sands", "Staff of the Scarlet Sands", 5, WeaponType.POLEARM, 2.3, 7.8, StatType.CRIT_RATE, 0.096, 0.441,
                "Heat Haze at Horizon's End", "Boosts EM +80-160.", StatType.EM, 80.0, 160.0, false);

        // Bows (5)
        w("aqua_simulacra", "Aqua Simulacra", 5, WeaponType.BOW, 2.3, 7.8, StatType.CRIT_DMG, 0.192, 0.882,
                "The Cleansing Form", "HP% +16%-32% & nearby DMG boost.", StatType.HP_PCT, 0.16, 0.32, false);
        w("polar_star", "Polar Star", 5, WeaponType.BOW, 2.4, 8.1, StatType.CRIT_RATE, 0.072, 0.331,
                "Daylight's Augury", "Stacks ATK% +22%-42%.", StatType.ATK_PCT, 0.22, 0.42, false);
        w("thundering_pulse", "Thundering Pulse", 5, WeaponType.BOW, 2.4, 8.1, StatType.CRIT_DMG, 0.144, 0.662,
                "Rule by Thunder", "ATK% +20%-40% & Normal DMG.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("skyward_harp", "Skyward Harp", 5, WeaponType.BOW, 2.5, 8.3, StatType.CRIT_RATE, 0.055, 0.221,
                "Echoing Ballad", "CRIT DMG +20%-40%.", StatType.CRIT_DMG, 0.20, 0.40, false);
        w("astral_vulture_plumage", "Astral Vulture's Crimson Plumage", 5, WeaponType.BOW, 2.4, 8.1, StatType.CRIT_DMG, 0.144, 0.662,
                "Moonlit Eyes", "Swirl/Reaction grants +22%-42% ATK.", StatType.ATK_PCT, 0.22, 0.42, false);

        // Catalysts (5)
        w("thousand_floating_dreams", "A Thousand Floating Dreams", 5, WeaponType.CATALYST, 2.3, 7.8, StatType.EM, 58.0, 265.0,
                "Thousand Nights' Dawnsong", "Grants +64-128 EM.", StatType.EM, 64.0, 128.0, false);
        w("tome_eternal_flow", "Tome of the Eternal Flow", 5, WeaponType.CATALYST, 2.3, 7.8, StatType.CRIT_DMG, 0.192, 0.882,
                "Aeon Wave", "HP% +16%-32% & Charged ATK DMG.", StatType.HP_PCT, 0.16, 0.32, false);
        w("kaguras_verity", "Kagura's Verity", 5, WeaponType.CATALYST, 2.4, 8.1, StatType.CRIT_DMG, 0.144, 0.662,
                "Kagura Dance", "Skill stacks +20%-40% ATK/DMG.", StatType.ATK_PCT, 0.20, 0.40, false);
        w("lost_prayer", "Lost Prayer to the Sacred Winds", 5, WeaponType.CATALYST, 2.4, 8.1, StatType.CRIT_RATE, 0.072, 0.331,
                "Boundless Blessing", "On-field +18%-36% CRIT DMG.", StatType.CRIT_DMG, 0.18, 0.36, false);
        w("starcallers_watch", "Starcaller's Watch", 5, WeaponType.CATALYST, 2.3, 7.8, StatType.EM, 58.0, 265.0,
                "Offerings of the Night", "Shields grant +64-128 EM.", StatType.EM, 64.0, 128.0, false);
    }
}
