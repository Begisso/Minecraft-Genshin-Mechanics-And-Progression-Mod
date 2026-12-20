package com.genshincraft.character;

import java.util.function.Consumer;

import static com.genshincraft.character.CharacterDef.*;
import static com.genshincraft.character.CharacterRole.*;
import static com.genshincraft.character.StatType.*;
import static com.genshincraft.character.WeaponType.*;
import static com.genshincraft.element.Element.*;

/**
 * Full Roster Part C (26 Characters):
 * Cryo Traveler (1), Snezhnaya (9 + Tartaglia & Arlecchino = 11), Nod-Krai (9),
 * plus latest Mondstadt (6: Dahlia, Durin, Lohen, Prune, Varka, Nicole) & Liyue (1: Zibai)!
 * Total Roster = 130 Playable Genshin Characters under our Anti-Powercreep Budget!
 */
final class CharacterCatalogC {
    private CharacterCatalogC() {}

    static void registerAll(Consumer<CharacterDef> reg) {
        // ==================== TRAVELER (CRYO) ====================
        reg.accept(balanced("traveler_cryo", "Traveler (Cryo)", "Snezhnaya", 5, CRYO, SWORD, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Frostbite Edge", "Sweeping Cryo blade burst chilling enemies and spawning frost shards.", 7,
                "Glacial Starfall", "Summons an orbiting Cryo hailstorm pulsing Cryo AoE off-field!", 60,
                "Winter's Resolve", "Frozen/Melt reactions grant +15% Cryo DMG for 8s.",
                "Boreal Resonance", "Burst pulses restore Energy & grant +12% CRIT Rate to active ally."));

        // ==================== SNEZHNAYA (9 New + Tartaglia & Arlecchino) ====================
        reg.accept(balanced("alyosha", "Alyosha", "Snezhnaya", 4, ELECTRO, POLEARM, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Voltaic Pike", "Lunging Electro spear charge leaving a crackling discharge field.", 7,
                "Aurora Tempest", "Summons an Electro storm pillar pulsing continuous Electro arcs!", 60,
                "Arctic Conduit", "Electro reactions extend storm duration and grant +15% ER.",
                "Winter Guard", "Party Electro & Superconduct hits gain +20% bonus DMG."));
        reg.accept(balanced("valeriy", "Valeriy", "Snezhnaya", 4, ELECTRO, SWORD, SUPPORT_BUFFER, false, ScalingStat.EM,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Frostspark Relay", "Deploys an Electro beacon zapping foes off-field.", 9,
                "Tsaritsa's Decree", "Electro banner boosting team EM (+100) and ATK (+18%)!", 60,
                "Cold Precision", "Skill hits generate bonus Electro particles.",
                "Imperial Discipline", "Increases party Electro-Charged & Aggravate DMG by +25%."));
        reg.accept(balanced("anastasya", "Anastasya", "Snezhnaya", 5, CRYO, BOW, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Permafrost Arrow", "Fires piercing Cryo frostbolts that shatter into AoE ice splinters!", 7,
                "Sovereign of Winter", "Calls down an imperial Cryo barrage nuking a wide area!", 60,
                "Crystalline Aim", "Charged Shots against Cryo/Frozen foes gain +20% CRIT Rate.",
                "Eternal Frost Crown", "Burst shreds enemy Cryo RES by 20% for 10s."));
        reg.accept(balanced("danica", "Danica", "Snezhnaya", 5, ELECTRO, CLAYMORE, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Thunderforged Edge", "Imbues claymore with crackling Electro infusion & heavy sweeps!", 8,
                "Tempest Guillotine", "Massive Electro claymore shockwave cleaving all nearby foes!", 60,
                "Stormbreaker Stance", "Electro normal hits build +25% Electro DMG bonus.",
                "Overvoltage Impact", "Burst deals +30% bonus DMG against Electro-affected enemies."));
        reg.accept(balanced("mitya", "Mitya", "Snezhnaya", 5, ELECTRO, CATALYST, SUB_DPS, false, ScalingStat.EM,
                SkillStyle.MARK_CHAIN, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Arcane Galvanism", "Chains Electro seals across nearby enemies that arc on reactions!", 6,
                "Tesla Singularity", "Deploys a pulsing Electro sphere shredding foes continuously.", 60,
                "Conductive Lattice", "Each chained target grants +40 EM (up to +160 EM).",
                "Static Resonance", "Boosts party Electro reaction DMG by +25%."));
        reg.accept(balanced("odette", "Odette", "Snezhnaya", 5, CRYO, SWORD, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, CRIT_DMG,
                "Swan's Pirouette", "Graceful Cryo lunge slicing through foes with Cryo blades!", 6,
                "Ballad of Frozen Mirrors", "12s Cryo Sword Infusion with crystalline mirror follow-ups!", 60,
                "Silver Glissade", "Skill hits grant +15% Cryo DMG & +15% Attack Speed.",
                "Frozen Finale", "Final combo hits trigger bonus Cryo mirror bursts."));
        reg.accept(balanced("sandrone", "Sandrone", "Snezhnaya", 5, CRYO, CLAYMORE, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Formule Phenomenale: Differential Analysis", "Commands her Ruin Automaton to smash enemies with Cryo blows off-field!", 9,
                "Formule Phenomenale: Q.E.D.", "Automaton unleashes an overwhelming Cryo orbital cannon blast!", 65,
                "Eternal Speculation Engine", "Automaton attacks scale +25% DMG on Freeze/Melt triggers.",
                "A Lady's Code of Conduct", "Grants active ally +18% ATK while Automaton is deployed."));
        reg.accept(balanced("vesna", "Vesna", "Snezhnaya", 5, ANEMO, SWORD, SUPPORT_BUFFER, true, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Thaw Wind Waltz", "Pulls enemies in with a spring gale & triggers rapid Swirls!", 6,
                "Vernal Awakening", "Blooming Anemo field healing allies and boosting party Elemental DMG!", 60,
                "Breeze of Renewal", "Swirl reactions restore party HP & grant +80 EM.",
                "First Thaw", "Shreds Swirled Element RES by 20% for 10s."));
        reg.accept(balanced("vodyanitsa", "Vodyanitsa", "Snezhnaya", 5, HYDRO, CATALYST, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.ORBIT_RING, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Tidecaller's Ripple", "Orbiting Hydro ring pulsing Hydro onto enemies & healing active ally!", 10,
                "Deepwell Sanctuary", "Restores full party HP and grants +22% Elemental DMG Bonus!", 60,
                "Springwater Blessing", "Overhealing converts into extra Hydro application pulses.",
                "Undertow Harmony", "Max HP scales party Healing Bonus & Bloom/Vaporize DMG."));

        // ==================== NOD-KRAI (9 Characters) ====================
        reg.accept(balanced("aino", "Aino", "Nod-Krai", 4, HYDRO, CLAYMORE, SUB_DPS, true, ScalingStat.HP,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, HP_PCT,
                "Musecatcher", "Launches a mechanical Hydro grapple-gadget spraying water off-field!", 8,
                "Precision Hydronic Cooler", "Deploys a Cool Your Jets Ducky turret pulsing Hydro AoE!", 60,
                "Modular Efficiency Protocol", "Hydro reactions boost gadget pulse rate & Hydro DMG.",
                "Structured Power Booster", "Increases team EM by +80 while Cooler is active."));
        reg.accept(balanced("illuga", "Illuga", "Nod-Krai", 4, GEO, POLEARM, SHIELDER_SUPPORT, false, ScalingStat.DEF,
                SkillStyle.SHIELD_CAST, BurstStyle.ORBIT_PULSE_ZONE, DEF_PCT,
                "Bastion Halberd", "DEF-scaled Geo Shield + seismic shockwave.", 10,
                "Ironhold Tremor", "Pulsing Geo zone generating Crystallize Shards & +20% DEF!", 60,
                "Frostiron Plate", "Boosts Shield Strength by +20%.",
                "Steadfast Spear", "Crystallize pickups grant active ally +15% All DMG."));
        reg.accept(balanced("jahoda", "Jahoda", "Nod-Krai", 4, ANEMO, BOW, SUB_DPS, true, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Gale Snare", "Fires an Anemo vortex arrow pulling enemies together.", 7,
                "Moonlit Zephyr", "Pulsing Anemo windfield swirling elements continuously!", 60,
                "Hunter's Gust", "Swirls grant +60 EM to the party.",
                "Tailwind Shot", "Skill hits refund 20% Burst Energy."));
        reg.accept(balanced("columbina", "Columbina", "Nod-Krai", 5, HYDRO, CATALYST, SUPPORT_BUFFER, true, ScalingStat.HP,
                SkillStyle.ORBIT_RING, BurstStyle.TEAM_BUFF_FIELD, CRIT_RATE,
                "Lunar Tide Hymnal", "Summons moonlit Hydro ripples orbiting the active character & applying Hydro!", 10,
                "Moonlight Requiem", "Wide celestial Hydro dome boosting party DMG (+28%) & healing allies!", 60,
                "Lullaby of the Silver Moon", "Hydro reactions increase party CRIT Rate by +12%.",
                "Hymn of Still Waters", "Max HP scales team Elemental DMG and Lunar reaction power."));
        reg.accept(balanced("flins", "Flins", "Nod-Krai", 5, ELECTRO, POLEARM, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Ancient Rite: Arcane Light", "Enters Manifest Flame Electro spear stance with rapid charged arcs!", 8,
                "Ancient Ritual: Cometh the Night", "Thunderous Lunar-Charged Electro spear detonation!", 60,
                "Symphony of Winter", "Electro-Charged reactions boost Flins's Electro DMG by +25%.",
                "Whispering Flame", "Grants bonus EM scaled from ATK for amplified Electro reactions."));
        reg.accept(balanced("ineffa", "Ineffa", "Nod-Krai", 5, ELECTRO, POLEARM, SHIELDER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.SHIELD_CAST, BurstStyle.ORBIT_PULSE_ZONE, CRIT_RATE,
                "Cleaning Mode: Carrier Frequency", "Deploys Optical Flow Electro Shield + Birgitta off-field Electro drone!", 12,
                "Supreme Instruction: Cyclonic Exterminator", "Birgitta fires massive Rocket Punch Electro AoE strike!", 60,
                "Overclocking Circuit", "Electro-Charged hits trigger bonus Birgitta discharge strikes!",
                "Panoramic Permutation Protocol", "Burst shares +120 EM with the active character."));
        reg.accept(balanced("lauma", "Lauma", "Nod-Krai", 5, DENDRO, CATALYST, SUPPORT_BUFFER, true, ScalingStat.EM,
                SkillStyle.ORBIT_RING, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Runo: Dawnless Rest of Karsikko", "Frostgrove Sanctuary pulsing off-field Dendro & shredding Dendro/Hydro RES!", 10,
                "Runo: All Hearts Become the Beating Moon", "Empowers party Bloom/Hyperbloom/Burgeon DMG massively via Pale Hymn!", 60,
                "Light for the Frosty Night", "Allows Bloom cores to CRIT & boosts reaction DMG cleanly!",
                "Cleansing for the Spring", "High EM directly amplifies Dendro Skill & Pale Hymn buffs."));
        reg.accept(balanced("linnea", "Linnea", "Nod-Krai", 5, GEO, BOW, SUB_DPS, true, ScalingStat.DEF,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, CRIT_RATE,
                "Crystal Volley", "Fires piercing Geo crystal arrows shattering into Crystallize shards!", 7,
                "Starstone Cascade", "Rains continuous Geo crystal shafts across the battlefield!", 60,
                "Faceted Sight", "Crystallize reactions grant +20% Geo DMG.",
                "Resonant Quartz", "DEF scales Burst Geo DMG & team Shield Strength."));
        reg.accept(balanced("nefer", "Nefer", "Nod-Krai", 5, DENDRO, CATALYST, HYPERCARRY, true, ScalingStat.EM,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Verdant Mirage", "Unleashes agile Dendro catalyst strikes weaving Lunar-Bloom bursts!", 7,
                "Sanctum of Emerald Sands", "Massive EM-scaled Dendro nova blooming across all nearby foes!", 60,
                "Desert Dew", "Triggering Bloom grants +100 EM & +20% Dendro DMG.",
                "Gilded Lotus", "EM boosts Charged Attack & Burst CRIT DMG."));

        // ==================== NEW MONDSTADT & LIYUE (7 Characters) ====================
        reg.accept(balanced("dahlia", "Dahlia", "Mondstadt", 4, HYDRO, SWORD, SHIELDER_SUPPORT, false, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Immersive Sacrament", "HP-scaled Hydro Shield + bouncing sacramental splash!", 10,
                "Radiant Psalter", "Grants Shield of Sacred Favor + +20% party Normal Attack Speed!", 60,
                "The Wind's Gentle Grace", "Freeze/Vaporize refreshes Shield stacks.",
                "Prayer of Well-Wishes", "Max HP scales party Attack Speed & Shield absorption."));
        reg.accept(balanced("prune", "Prune", "Mondstadt", 4, ANEMO, CATALYST, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.VORTEX_PULL, BurstStyle.TEAM_BUFF_FIELD, ATK_PCT,
                "Zephyr Distillation", "Swirling Anemo flask pulling enemies & healing active ally!", 8,
                "Breeze Apothecary", "Restores full party HP and swirls nearby elements!", 60,
                "Herbal Gust", "Swirl reactions boost Healing Bonus by +20%.",
                "Lightfoot Remedy", "Grants +15% Movement & Attack Speed after Burst."));
        reg.accept(balanced("durin", "Durin", "Mondstadt", 5, PYRO, SWORD, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Dragonheart Ignition", "Enters blazing Pyro Dragonflame stance with sweeping Pyro arcs!", 8,
                "Crimson Starfall", "Unleashes Dragonspine's reborn flame in a colossal Pyro nova!", 60,
                "Ashen Rebirth", "Pyro reactions grant +20% Pyro DMG & restore Energy.",
                "Heart of Dragonspine", "Vaporize/Melt hits gain +20% CRIT DMG."));
        reg.accept(balanced("lohen", "Lohen", "Mondstadt", 5, CRYO, POLEARM, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, CRIT_RATE,
                "Glacial Halberd", "Crisp Cryo polearm dash piercing enemies cleanly.", 6,
                "Winter Knight's Oath", "12s Cryo Polearm Infusion empowering Charged & Plunge strikes!", 60,
                "Froststeel Edge", "Cryo hits build +20% Cryo DMG.",
                "Boreal Chivalry", "Burst grants +15% CRIT Rate against Cryo-affected enemies."));
        reg.accept(balanced("varka", "Varka", "Mondstadt", 5, ANEMO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.INFUSION_STANCE, CRIT_DMG,
                "Boreas Cyclone", "Grand Master's massive Anemo claymore slash pulling enemies in!", 7,
                "Grand Master's Tempest", "12s Anemo Infusion unleashing relentless gale shockwaves!", 60,
                "Knight of Boreas", "Swirls grant +25% ATK & +15% Attack Speed.",
                "Pride of Favonius", "Boosts party Anemo & Physical DMG by +20%."));
        reg.accept(balanced("nicole", "Nicole", "Mondstadt", 5, PYRO, CATALYST, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, CRIT_RATE,
                "Hexenzirkel Prophecy", "Summons an ethereal Pyro sigil firing off-field Pyro bolts!", 9,
                "Unwritten Fate", "Illuminating Pyro field granting +24% All DMG & +100 EM to party!", 60,
                "Whisper of Truth", "Off-field sigil hits trigger extra Pyro particles.",
                "Coven's Insight", "Elemental reactions inside Burst extend duration & grant CRIT DMG."));
        reg.accept(balanced("zibai", "Zibai", "Liyue", 5, GEO, SWORD, HYPERCARRY, true, ScalingStat.DEF,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "White Horse's Gallop", "Infuses sword with radiant Geo & swift adeptal dashes!", 7,
                "Celestial Steed Descent", "Summons golden adeptal Geo shockwaves crushing enemies!", 60,
                "Adeptal Radiance", "Crystallize shards grant +25% Geo DMG.",
                "Moonlit Hoofbeats", "DEF scales Normal & Burst Geo DMG cleanly."));
    }

    private static BurstStyle OFF_FIELD_TURRET_COMPAT() {
        return BurstStyle.ORBIT_PULSE_ZONE;
    }
}
