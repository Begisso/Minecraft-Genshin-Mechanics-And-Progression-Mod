package com.genshincraft.artifact;

import com.genshincraft.character.StatType;

/**
 * All 42 iconic Genshin Impact Artifact Sets (Mondstadt 1.0 through Natlan 5.x + classic 4* sets),
 * with authentic 2-Piece and rebalanced anti-powercreep 4-Piece combat bonuses.
 */
public enum ArtifactSet {
    // === MONDSTADT & CLASSIC 5* SETS ===
    GLADIATORS_FINALE("gladiator", "Gladiator's Finale", 0xFFE8C26A,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +35% Normal Attack DMG"),
    WANDERERS_TROUPE("wanderers_troupe", "Wanderer's Troupe", 0xFF66B2FF,
            StatType.EM, 80.0, "2pc: +80 EM", "4pc: +35% Charged Attack DMG"),
    NOBLESSE_OBLIGE("noblesse_oblige", "Noblesse Oblige", 0xFF7FA6FF,
            StatType.ATK_PCT, 0.15, "2pc: +20% Burst DMG", "4pc: Burst grants party +20% ATK for 12s"),
    BLOODSTAINED_CHIVALRY("bloodstained", "Bloodstained Chivalry", 0xFFC84646,
            StatType.PHYSICAL_DMG, 0.25, "2pc: +25% Physical DMG", "4pc: +40% Charged Attack DMG"),
    MAIDEN_BELOVED("maiden_beloved", "Maiden Beloved", 0xFFFFB2D8,
            StatType.HEALING_BONUS, 0.15, "2pc: +15% Healing Bonus", "4pc: +20% Incoming Healing for party"),
    VIRIDESCENT_VENERER("viridescent_venerer", "Viridescent Venerer", 0xFF5CE0B3,
            StatType.ANEMO_DMG, 0.15, "2pc: +15% Anemo DMG", "4pc: +60% Swirl DMG & -30% Swirled RES"),
    ARCHAIC_PETRA("archaic_petra", "Archaic Petra", 0xFFF3BA44,
            StatType.GEO_DMG, 0.15, "2pc: +15% Geo DMG", "4pc: Crystallize Shards grant +25% Elemental DMG"),
    RETRACING_BOLIDE("retracing_bolide", "Retracing Bolide", 0xFFE8B068,
            StatType.DEF_PCT, 0.20, "2pc: +35% Shield Strength", "4pc: +40% Normal & Charged DMG while shielded"),
    THUNDERING_FURY("thundering_fury", "Thundering Fury", 0xFFC070FF,
            StatType.ELECTRO_DMG, 0.15, "2pc: +15% Electro DMG", "4pc: +40% Electro Reactions & +20% Aggravate"),
    THUNDERSOOTHER("thundersoother", "Thundersoother", 0xFFA468E0,
            StatType.ELECTRO_DMG, 0.15, "2pc: +15% Electro DMG/RES", "4pc: +30% DMG vs Electro-affected foes"),
    CRIMSON_WITCH("crimson_witch", "Crimson Witch of Flames", 0xFFFF6038,
            StatType.PYRO_DMG, 0.15, "2pc: +15% Pyro DMG", "4pc: +40% Overload/Burn/Burgeon, +15% Vape/Melt & +15% Pyro"),
    LAVAWALKER("lavawalker", "Lavawalker", 0xFFE85228,
            StatType.PYRO_DMG, 0.15, "2pc: +15% Pyro DMG/RES", "4pc: +30% DMG vs Pyro-affected foes"),
    BLIZZARD_STRAYER("blizzard_strayer", "Blizzard Strayer", 0xFF8BE5FF,
            StatType.CRYO_DMG, 0.15, "2pc: +15% Cryo DMG", "4pc: +20% CRIT Rate vs Cryo (+30% vs Frozen)"),
    HEART_OF_DEPTH("heart_of_depth", "Heart of Depth", 0xFF3CB5FF,
            StatType.HYDRO_DMG, 0.15, "2pc: +15% Hydro DMG", "4pc: +30% Normal & Charged Attack DMG"),

    // === LIYUE & INAZUMA SETS ===
    TENACITY_OF_THE_MILLELITH("tenacity", "Tenacity of the Millelith", 0xFFDCA84E,
            StatType.HP_PCT, 0.20, "2pc: +20% HP", "4pc: Skill hits grant party +20% ATK & +30% Shield"),
    PALE_FLAME("pale_flame", "Pale Flame", 0xFF88A4D8,
            StatType.PHYSICAL_DMG, 0.25, "2pc: +25% Physical DMG", "4pc: +18% ATK & +25% Physical DMG"),
    SHIMENAWAS_REMINISCENCE("shimenawa", "Shimenawa's Reminiscence", 0xFFFF6E6E,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +40% Normal & Charged Attack DMG"),
    EMBLEM_OF_SEVERED_FATE("emblem", "Emblem of Severed Fate", 0xFF9F6EFF,
            StatType.ER_PCT, 0.20, "2pc: +20% Energy Recharge", "4pc: Burst DMG +25% of ER (max +75%)"),
    HUSK_OF_OPULENT_DREAMS("husk", "Husk of Opulent Dreams", 0xFFD8B058,
            StatType.DEF_PCT, 0.30, "2pc: +30% DEF", "4pc: +24% DEF & +24% Geo DMG Bonus"),
    OCEAN_HUED_CLAM("ocean_hued_clam", "Ocean-Hued Clam", 0xFF9ED8FF,
            StatType.HEALING_BONUS, 0.15, "2pc: +15% Healing Bonus", "4pc: Healing pops Sea-Dyed Foam AoE DMG"),
    VERMILLION_HEREAFTER("vermillion", "Vermillion Hereafter", 0xFF66D8B8,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +40% ATK during Burst/Infusion"),
    ECHOES_OF_AN_OFFERING("echoes", "Echoes of an Offering", 0xFF70D6A0,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +35% Normal Attack DMG"),

    // === SUMERU SETS ===
    DEEPWOOD_MEMORIES("deepwood", "Deepwood Memories", 0xFF91D640,
            StatType.DENDRO_DMG, 0.15, "2pc: +15% Dendro DMG", "4pc: Skill/Burst shreds -25% Dendro RES"),
    GILDED_DREAMS("gilded_dreams", "Gilded Dreams", 0xFFE5B84B,
            StatType.EM, 80.0, "2pc: +80 EM", "4pc: +14% ATK per same element / +50 EM per different element"),
    DESERT_PAVILION("desert_pavilion", "Desert Pavilion Chronicle", 0xFF76E8C8,
            StatType.ANEMO_DMG, 0.15, "2pc: +15% Anemo DMG", "4pc: +35% Normal & Charged Attack DMG"),
    FLOWER_OF_PARADISE_LOST("paradise_lost", "Flower of Paradise Lost", 0xFF78E078,
            StatType.EM, 80.0, "2pc: +80 EM", "4pc: +60% Bloom, Hyperbloom & Burgeon DMG"),
    NYMPHS_DREAM("nymphs_dream", "Nymph's Dream", 0xFF42A8FF,
            StatType.HYDRO_DMG, 0.15, "2pc: +15% Hydro DMG", "4pc: +20% ATK & +15% Hydro DMG"),
    VOURUKASHAS_GLOW("vourukasha", "Vourukasha's Glow", 0xFFFF8866,
            StatType.HP_PCT, 0.20, "2pc: +20% HP", "4pc: +35% Skill & Burst DMG"),

    // === FONTAINE SETS ===
    MARECHAUSSEE_HUNTER("marechaussee", "Marechaussee Hunter", 0xFF567CE0,
            StatType.ATK_PCT, 0.15, "2pc: +15% NA/CA DMG", "4pc: +24% CRIT Rate (rebalanced)"),
    GOLDEN_TROUPE("golden_troupe", "Golden Troupe", 0xFFFFCC44,
            StatType.ATK_PCT, 0.15, "2pc: +20% Skill DMG", "4pc: +35% Elemental Skill DMG (rebalanced)"),
    SONG_OF_DAYS_PAST("song_of_days_past", "Song of Days Past", 0xFFE8D8FF,
            StatType.HEALING_BONUS, 0.15, "2pc: +15% Healing Bonus", "4pc: Healing boosts party All DMG by +18%"),
    NIGHTTIME_WHISPERS("nighttime_whispers", "Nighttime Whispers in Echoing Woods", 0xFFF2C85B,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +20% Geo DMG (+40% while Crystallize-shielded)"),
    FRAGMENT_OF_HARMONIC_WHIMSY("harmonic_whimsy", "Fragment of Harmonic Whimsy", 0xFFE84C5C,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +36% All DMG Bonus during Infusion/Bond"),
    UNFINISHED_REVERIE("unfinished_reverie", "Unfinished Reverie", 0xFFFF7A38,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK", "4pc: +35% DMG vs Burning enemies"),

    // === NATLAN & LATE-ERA SETS (REBALANCED!) ===
    SCROLL_OF_CINDER_CITY("cinder_city", "Scroll of the Hero of Cinder City", 0xFFFF9B3D,
            StatType.ER_PCT, 0.15, "2pc: +15% ER & Energy flow", "4pc: Reactions grant party +25% Elemental DMG (rebalanced)"),
    OBSIDIAN_CODEX("obsidian_codex", "Obsidian Codex", 0xFF4FD4C6,
            StatType.CRIT_DMG, 0.15, "2pc: +15% CRIT DMG / All DMG", "4pc: +24% CRIT Rate during combat (rebalanced)"),
    LONG_NIGHTS_OATH("long_nights_oath", "Long Night's Oath", 0xFF7D6CE8,
            StatType.ATK_PCT, 0.18, "2pc: +18% ATK & Plunge", "4pc: +40% Charged & Plunge DMG"),
    FINALE_OF_DEEP_GALLERIES("deep_galleries", "Finale of the Deep Galleries", 0xFF78C8FF,
            StatType.CRYO_DMG, 0.15, "2pc: +15% Cryo DMG", "4pc: +35% Normal & Burst DMG"),

    // === ICONIC 4* SUPPORT SETS ===
    INSTRUCTOR("instructor", "Instructor", 0xFFD9B650,
            StatType.EM, 80.0, "2pc: +80 EM", "4pc: Reactions grant entire party +120 EM"),
    THE_EXILE("the_exile", "The Exile", 0xFF8899B8,
            StatType.ER_PCT, 0.20, "2pc: +20% ER", "4pc: Burst restores +6 Energy to all party allies"),
    BERSERKER("berserker", "Berserker", 0xFFD84848,
            StatType.CRIT_RATE, 0.12, "2pc: +12% CRIT Rate", "4pc: +20% CRIT Rate when HP < 70%"),
    SCHOLAR("scholar", "Scholar", 0xFF5898D8,
            StatType.ER_PCT, 0.20, "2pc: +20% ER", "4pc: Energy particles grant +3 bonus Energy to ranged allies");

    private final String id;
    private final String displayName;
    private final int color;
    private final StatType twoPieceStat;
    private final double twoPieceValue;
    private final String twoPieceDesc;
    private final String fourPieceDesc;

    ArtifactSet(String id, String displayName, int color, StatType twoPieceStat, double twoPieceValue,
                String twoPieceDesc, String fourPieceDesc) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.twoPieceStat = twoPieceStat;
        this.twoPieceValue = twoPieceValue;
        this.twoPieceDesc = twoPieceDesc;
        this.fourPieceDesc = fourPieceDesc;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public int color() { return color; }
    public StatType twoPieceStat() { return twoPieceStat; }
    public double twoPieceValue() { return twoPieceValue; }
    public String twoPieceDesc() { return twoPieceDesc; }
    public String fourPieceDesc() { return fourPieceDesc; }

    public static ArtifactSet fromId(String id) {
        if (id == null) return GLADIATORS_FINALE;
        for (ArtifactSet s : values()) {
            if (s.id.equals(id)) return s;
        }
        return GLADIATORS_FINALE;
    }
}
