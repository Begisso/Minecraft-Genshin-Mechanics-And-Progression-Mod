package com.genshincraft.character;

import com.genshincraft.element.Element;

import java.util.function.Consumer;

import static com.genshincraft.character.CharacterDef.*;
import static com.genshincraft.character.CharacterRole.*;
import static com.genshincraft.character.StatType.*;
import static com.genshincraft.character.WeaponType.*;
import static com.genshincraft.element.Element.*;

/**
 * Full Roster Part A (64 Characters):
 * Travelers (all 6 elements), Mondstadt (19), Liyue (22), and Inazuma (17).
 * Every 1.0-2.x character is modernized to eliminate Genshin powercreep!
 */
final class CharacterCatalogA {
    private CharacterCatalogA() {}

    static void registerAll(Consumer<CharacterDef> reg) {
        // ==================== TRAVELERS (6 Elements — all viable 5*!) ====================
        reg.accept(balanced("traveler_anemo", "Traveler (Anemo)", "Traveler", 5, ANEMO, SWORD, DRIVER, false, ScalingStat.ATK,
                SkillStyle.VORTEX_PULL, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Palm Vortex", "Pulls mobs inward and blasts an Anemo Swirl vortex.", 6,
                "Gust Surge", "Summons a surging Anemo tornado shredding RES.", 60,
                "Slitting Wind", "4th Normal hit fires a Wind Blade and shreds 15% RES.",
                "Second Wind", "Swirling heals 4% HP and grants party +80 EM."));
        reg.accept(balanced("traveler_geo", "Traveler (Geo)", "Traveler", 5, GEO, SWORD, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.NUKE_AOE, ATK_PCT,
                "Starfell Sword", "Drops a heavy Geo meteorite shockwave.", 6,
                "Wake of Earth", "Geo quake ring granting +12% CRIT Rate to party.", 60,
                "Shattered Darkrock", "Reduces Starfell Sword CD by 2s.",
                "Frenzied Rockslide", "Final Normal hit triggers bonus Geo wave."));
        reg.accept(balanced("traveler_electro", "Traveler (Electro)", "Traveler", 5, ELECTRO, SWORD, SUPPORT_BUFFER, false, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.COORDINATED_STRIKES, ER_PCT,
                "Lightning Blade", "Three Electro arcs generating massive team Energy.", 9,
                "Bellowing Thunder", "Coordinated lightning strikes that recharge party Energy.", 70,
                "Thunderflash", "Collecting Energy lowers Lightning Blade CD.",
                "Resounding Roar", "Shares 15% of Traveler's ER with the entire party."));
        reg.accept(balanced("traveler_dendro", "Traveler (Dendro)", "Traveler", 5, DENDRO, SWORD, SUB_DPS, false, ScalingStat.EM,
                SkillStyle.CLEAVE, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Razorgrass Blade", "Wide fan of Dendro leaves applying strong Dendro aura.", 7,
                "Surgent Manifestation", "Summons Lea Lotus Lamp pulsing Dendro AoE off-field.", 60,
                "Verdant Overgrowth", "Lea Lotus Lamp grants active ally up to +90 EM.",
                "Verdant Luxury", "EM boosts Razorgrass & Lea Lotus DMG directly."));
        reg.accept(balanced("traveler_hydro", "Traveler (Hydro)", "Traveler", 5, HYDRO, SWORD, DRIVER, false, ScalingStat.HP,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, HP_PCT,
                "Aquacrest Saber", "Rapid Dewdrop water stream pulsing Hydro hits.", 8,
                "Rising Waters", "Moving Hydro vortex pulsing AoE Hydro (modernized!).", 60,
                "Spotless Waters", "Dewdrops heal Traveler and generate Hydro particles.",
                "Clear Waters", "HP boosts Aquacrest Saber and Rising Waters DMG."));
        reg.accept(balanced("traveler_pyro", "Traveler (Pyro)", "Traveler", 5, PYRO, SWORD, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.ORBIT_RING, BurstStyle.NUKE_AOE, ATK_PCT,
                "Flowfire Blade", "Ignites Blazing Threshold pulsing off-field Pyro strikes.", 12,
                "Plains Scorcher", "Fierce Pyro cleave restoring Energy and buffing party DMG.", 60,
                "True Flame of Incineration", "Pyro reactions restore Traveler Energy.",
                "Embers Unspent", "Grants active character +15% All DMG during Blazing Threshold."));

        // ==================== MONDSTADT (19 Characters) ====================
        reg.accept(balanced("amber", "Amber", "Mondstadt", 4, PYRO, BOW, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Explosive Puppet", "Deploys Baron Bunny pulsing Pyro taunts & blasts (rebalanced!).", 10,
                "Fiery Rain", "Rains high-speed Pyro arrows over a wide zone.", 40,
                "Every Arrow Finds Its Target", "Fiery Rain gains +20% CRIT Rate and wider AoE.",
                "Precise Shot", "Charged shots boost ATK by +20% for 10s."));
        reg.accept(balanced("kaeya", "Kaeya", "Mondstadt", 4, CRYO, SWORD, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.ORBIT_PULSE_ZONE, ER_PCT,
                "Frostgnaw", "Wide 2U Cryo cone generating crisp Cryo particles.", 6,
                "Glacial Waltz", "3 orbiting Cryo icicles persisting off-field.", 60,
                "Cold-Blooded Strike", "Frostgnaw heals Kaeya and grants +15% Cryo DMG.",
                "Glacial Heart", "Freeze grants bonus particles & +15% CRIT Rate vs Cryo."));
        reg.accept(balanced("lisa", "Lisa", "Mondstadt", 4, ELECTRO, CATALYST, SUB_DPS, true, ScalingStat.EM,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Violet Arc", "Conductive lightning orb blasting Electro AoE (fast cast!).", 8,
                "Lightning Rose", "Summons Electro rose zapping nearby foes and shredding 15% DEF.", 70,
                "Induced Aftershock", "Charged attacks apply Conductive instantly.",
                "Static Electricity Field", "Lightning Rose shreds enemy DEF by 15% for 10s."));
        reg.accept(balanced("barbara", "Barbara", "Mondstadt", 4, HYDRO, CATALYST, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.ORBIT_RING, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Let the Show Begin", "15s Melody Loop pulsing Hydro (generates particles, no self-freeze!) & healing.", 14,
                "Shining Miracle", "Massive full-party heal + Hydro wave.", 60,
                "Glorious Season", "Melody Loop reduces Skill CDs by 15%.",
                "Encore (Rebalanced)", "Melody Loop grants active ally +120 EM & +15% Hydro/Reaction DMG."));
        reg.accept(balanced("bennett", "Bennett", "Mondstadt", 4, PYRO, SWORD, SUPPORT_BUFFER, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.TEAM_BUFF_FIELD, ER_PCT,
                "Passion Overload", "Snappy 2U Pyro sword slash generating rich Pyro particles.", 5,
                "Fantastic Voyage", "Inspiration Field healing active ally & granting fair +35% Base ATK.", 60,
                "Rekindle", "Reduces Passion Overload CD by 20%.",
                "Fearnaught", "Inside Inspiration Field, Skill CD halved & +15% Pyro DMG."));
        reg.accept(balanced("fischl", "Fischl", "Mondstadt", 4, ELECTRO, BOW, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, ATK_PCT,
                "Nightrider", "Summons Oz to fire rapid off-field Electro lightning.", 13,
                "Midnight Phantasmagoria", "Electro lightning surge that blasts foes and refreshes Oz.", 60,
                "Stellar Predator", "Charged shots trigger AoE lightning around Oz.",
                "Undone Be Thy Sinful Hex", "Electro reactions while Oz is active smite enemies (no ICD!)."));
        reg.accept(balanced("noelle", "Noelle", "Mondstadt", 4, GEO, CLAYMORE, SHIELDER_SUPPORT, true, ScalingStat.DEF,
                SkillStyle.SHIELD_CAST, BurstStyle.INFUSION_STANCE, DEF_PCT,
                "Breastplate", "Heavy DEF-scaled Geo Shield + party heal on attacks.", 13,
                "Sweeping Time", "Giant Geo claymore infusion converting DEF directly into ATK.", 60,
                "Devotion", "Auto-shields active ally dropping below 30% HP.",
                "Nice and Clean", "Hits shorten Breastplate CD & generate Geo particles."));
        reg.accept(balanced("razor", "Razor", "Mondstadt", 4, ELECTRO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.INFUSION_STANCE, PHYSICAL_DMG,
                "Claw and Thunder", "Swift Electro claw slash generating Electro sigils.", 6,
                "Lightning Fang", "Summons Wolf Within for rapid Electro/Physical coordinated swings.", 70,
                "Awakening", "Reduces Claw and Thunder CD by 18%.",
                "Hunger", "Increases Energy Recharge by 30% below 50% Energy."));
        reg.accept(balanced("sucrose", "Sucrose", "Mondstadt", 4, ANEMO, CATALYST, SUPPORT_BUFFER, true, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.ORBIT_PULSE_ZONE, ANEMO_DMG,
                "Astable Anemohypostasis", "Pulls mobs inward with a wide Anemo Swirl blast.", 10,
                "Forbidden Creation - Isomer 75", "Large pulsing Anemo spirit swirling & sharing party EM.", 70,
                "Catalyst Conversion", "Swirling grants matching-element allies +60 EM.",
                "Mollis Favonius", "Skill/Burst hits share 20% of Sucrose's EM with party."));
        reg.accept(balanced("diona", "Diona", "Mondstadt", 4, CRYO, BOW, SHIELDER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.TEAM_BUFF_FIELD, CRYO_DMG,
                "Icy Paws", "Fires homing Cryo paws granting an HP-scaled Cryo Shield.", 11,
                "Signature Mix", "Cryo mist field pulsing Cryo DMG and healing active ally.", 70,
                "Cat's Tail Secret Menu", "Shielded allies gain +15% Move Speed & stamina efficiency.",
                "Drunkard's Farce", "Enemies inside Signature Mix deal 15% less DMG."));
        reg.accept(balanced("rosaria", "Rosaria", "Mondstadt", 4, CRYO, POLEARM, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Ravaging Confession", "Dashes swiftly to strike with Cryo lance.", 6,
                "Rites of Termination", "Plants an Ice Lance pulsing heavy Cryo AoE off-field.", 60,
                "Regina Probationum", "Ravaging Confession grants +12% CRIT Rate for 6s.",
                "Shadow Samaritan", "Burst shares up to +15% CRIT Rate with entire party."));
        reg.accept(balanced("mika", "Mika", "Mondstadt", 4, CRYO, POLEARM, HEALER_SUPPORT, false, ScalingStat.HP,
                SkillStyle.TEAM_BUFF_HEAL, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Starfrost Swirl", "Cryo crossbow volley granting +20% ATK Speed & Physical/Cryo DMG.", 11,
                "Skyfeather Song", "Heals entire party immediately and on Normal Attacks.", 60,
                "Suppressive Barrage", "Grants stacking +20% Physical/Cryo DMG to active ally.",
                "Topographical Mapping", "CRIT hits extend Skyfeather healing & DMG stacks."));
        reg.accept(balanced("diluc", "Diluc", "Mondstadt", 5, PYRO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.INFUSION_STANCE, CRIT_RATE,
                "Searing Onslaught", "Low-CD no-ICD Pyro cleave weaving seamlessly with normals.", 5,
                "Dawn", "Soaring flaming Phoenix wave + 12s Pyro Weapon Infusion.", 50,
                "Relentless (Rebalanced)", "Normal & Skill hits deal +20% bonus DMG. Forge Passive: +1 free Anvil repair, slower tool repair decay & -40% Billet craft cost.",
                "Blessing of Phoenix (Rebalanced)", "During Pyro Infusion: +25% Pyro DMG & +15% Melt/Vape CRIT DMG."));
        reg.accept(balanced("jean", "Jean", "Mondstadt", 5, ANEMO, SWORD, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.VORTEX_PULL, BurstStyle.TEAM_BUFF_FIELD, HEALING_BONUS,
                "Gale Blade", "Gathers mobs and blasts them with concentrated Anemo.", 6,
                "Dandelion Breeze", "Full-party burst heal + Sunfire Anemo cleansing field.", 70,
                "Wind Companion", "Normal attacks heal the entire party for 25% of ATK.",
                "Let the Wind Lead", "Casting Dandelion Breeze immediately refunds 20% Energy."));
        reg.accept(balanced("mona", "Mona", "Mondstadt", 5, HYDRO, CATALYST, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, ER_PCT,
                "Mirror Reflection of Doom", "Summons Hydro phantom pulsing AoE Hydro & taunting.", 10,
                "Stellaris Phantasm", "Applies Omen (+30% DMG taken) before popping for huge Hydro DMG!", 60,
                "Come 'n' Get Me, Hag!", "Dashing leaves a miniature Hydro phantom.",
                "Waterborne Destiny", "Grants Hydro DMG Bonus equal to 25% of Energy Recharge."));
        reg.accept(balanced("venti", "Venti", "Mondstadt", 5, ANEMO, BOW, SUB_DPS, true, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.ORBIT_PULSE_ZONE, ER_PCT,
                "Skyward Sonnet", "Updraft Anemo blast launching mobs and generating rich particles.", 6,
                "Wind's Grand Ode", "Massive Stormeye vortex pulling & swirling enemies rapidly.", 60,
                "Embrace of Winds", "Skyward Sonnet grants +20% Anemo DMG & wind current.",
                "Stormeye", "Refunds 15 Energy to Venti and swirled-element allies."));
        reg.accept(balanced("klee", "Klee", "Mondstadt", 5, PYRO, CATALYST, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, PYRO_DMG,
                "Jumpy Dumpty", "Bouncing Pyro bomb scattering explosive Pyro mines.", 10,
                "Sparks 'n' Splash", "Blazing lasers zapping nearby foes (now persists off-field too!).", 60,
                "Pounding Surprise", "Skills grant Explosive Spark boosting Charged ATK by +50%.",
                "Sparkling Burst", "CRIT Charged Attacks restore 3 Energy to entire party."));
        reg.accept(balanced("albedo", "Albedo", "Mondstadt", 5, GEO, SWORD, SUB_DPS, false, ScalingStat.DEF,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, GEO_DMG,
                "Abiogenesis: Solar Isotoma", "Deploys indestructible Geo turret triggering DEF-scaled Transient Blossoms.", 6,
                "Rite of Progeniture", "DEF-scaled Tectonic Tide Geo burst (no split scaling!) + +125 party EM.", 50,
                "Calcite Might", "Transient Blossoms deal +25% DMG to enemies below 50% HP.",
                "Homuncular Nature", "Casting Burst grants entire party +125 EM for 10s."));
        reg.accept(balanced("eula", "Eula", "Mondstadt", 5, CRYO, CLAYMORE, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Icetide Vortex", "Cryo cleave shredding Physical & Cryo RES by 25%.", 6,
                "Glacial Illumination", "Massive Lightfall Sword burst (modernized snappy detonation!).", 70,
                "Roiling Rime", "Icetide Vortex triggers an extra mini-Lightfall blast.",
                "Wellspring of War-Lust", "Burst resets Icetide Vortex CD & adds +20% CRIT Rate."));

        // ==================== LIYUE (22 Characters) ====================
        reg.accept(balanced("xiangling", "Xiangling", "Liyue", 4, PYRO, POLEARM, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Guoba Attack", "Deploys Guoba breathing 4 fiery Pyro blasts off-field.", 10,
                "Pyronado", "Orbiting flaming spear sweeping Pyro AoE off-field (no ICD!).", 70,
                "Crossfire", "Increases Guoba flame reach by 25%.",
                "Beware, It's Super Hot!", "Guoba leaves a chili granting +15% ATK to party."));
        reg.accept(balanced("xingqiu", "Xingqiu", "Liyue", 4, HYDRO, SWORD, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.COORDINATED_STRIKES, ATK_PCT,
                "Fatal Rainscreen", "Twin Hydro slashes + protective Rain Swords.", 12,
                "Guhua Sword: Raincutter", "Normal Attacks by ANY ally fire coordinated Hydro swords!", 70,
                "Hydropathic", "Rain Swords restore 6% Max HP upon expiry.",
                "Blades Amidst Raindrops", "Permanently grants +20% Hydro DMG Bonus."));
        reg.accept(balanced("ningguang", "Ningguang", "Liyue", 4, GEO, CATALYST, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, GEO_DMG,
                "Jade Screen", "Conjures Geo Jade Screen dealing heavy Geo AoE & +15% Geo DMG.", 9,
                "Starshatter", "Unleashes a volley of homing Geo gems.", 45,
                "Backup Plan", "Star Jades boost Charged Attacks with zero stamina cost.",
                "Strategic Reserve", "Passing through Jade Screen grants +15% Geo DMG."));
        reg.accept(balanced("beidou", "Beidou", "Liyue", 4, ELECTRO, CLAYMORE, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.SHIELD_CAST, BurstStyle.COORDINATED_STRIKES, ELECTRO_DMG,
                "Tidecaller", "Full-counter Electro cleave + temporary Electro Shield.", 7,
                "Stormbreaker", "15s Electro Shield & chain-lightning arcs on ally Normal Attacks!", 70,
                "Retribution", "Tidecaller unleashes maximum counter DMG reliably.",
                "Lightning Storm", "After Tidecaller, gains +20% Normal & Charged DMG."));
        reg.accept(balanced("chongyun", "Chongyun", "Liyue", 4, CRYO, CLAYMORE, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.NUKE_AOE, ATK_PCT,
                "Chonghua's Layered Frost", "Cryo slam infusing melee attacks with Cryo & +10% speed.", 11,
                "Cloud-Parting Star", "Drops 3 massive Spirit Blades for rapid Melt Cryo DMG.", 45,
                "Steady Breathing", "Layered Frost boosts party attack speed & CD reduction.",
                "Rimechaser Blade", "Field ends with a Cryo blade shredding 15% Cryo RES."));
        reg.accept(balanced("xinyan", "Xinyan", "Liyue", 4, PYRO, CLAYMORE, SHIELDER_SUPPORT, true, ScalingStat.DEF,
                SkillStyle.SHIELD_CAST, BurstStyle.NUKE_AOE, DEF_PCT,
                "Sweeping Fervor", "Unified DEF-scaled Pyro Shield pulsing fiery waves (fixed split scaling!).", 12,
                "Riff Revolution", "DEF-scaled Pyro & Physical concert shockwave (100% CRIT!).", 60,
                "The Show Goes On", "Always triggers Max-Level Pyro pulsing Shield.",
                "...Now That's Rock 'N' Roll!", "Shielded allies gain +20% Pyro & Physical DMG."));
        reg.accept(balanced("yanfei", "Yanfei", "Liyue", 4, PYRO, CATALYST, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.INFUSION_STANCE, PYRO_DMG,
                "Signed Edict", "Blazing Pyro seal dealing AoE Pyro & max Scarlet Seals.", 8,
                "Done Deal", "Pyro burst granting Brilliance (+35% Charged Attack DMG).", 70,
                "Proviso", "Each Scarlet Seal grants +10% Pyro DMG Bonus.",
                "Blazing Eye", "Charged Attack CRITs trigger an additional AoE Pyro strike."));
        reg.accept(balanced("yunjin", "Yun Jin", "Liyue", 4, GEO, POLEARM, SUPPORT_BUFFER, true, ScalingStat.DEF,
                SkillStyle.SHIELD_CAST, BurstStyle.COORDINATED_STRIKES, ER_PCT,
                "Opening Flourish", "DEF-scaled Geo parry slash + brief Geo Shield.", 7,
                "Cliffbreaker's Banner", "Flying Cloud Flag adds DEF-scaled bonus DMG to party Normals!", 60,
                "True to Oneself", "Opening Flourish always hits with maximum charge.",
                "Breaking Conventions", "More unique party elements amplify Flag bonus up to +20%."));
        reg.accept(balanced("yaoyao", "Yaoyao", "Liyue", 4, DENDRO, POLEARM, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Raphanus Sky Cluster", "Deploys Yuegui tossing healing & Dendro White Jade Radishes.", 11,
                "Moonjade Descent", "Spawns 3 Yueguis for massive party healing & Dendro blooms!", 60,
                "Starscatter", "Radishes toss faster and apply wider Dendro.",
                "In Others' Shoes", "Radish explosions heal allies over time."));
        reg.accept(balanced("gaming", "Gaming", "Liyue", 4, PYRO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, ATK_PCT,
                "Bestial Ascent", "Pounces into a blazing Pyro Charmed Cloudstrider plunge!", 6,
                "Suanni's Gilded Dance", "Pyro slam summoning Man Chai to repeatedly reset Skill CD!", 60,
                "Dance of Amity", "Bestial Ascent restores 8% Max HP after plunge.",
                "Air of Prosperity", "Gains +20% Pyro DMG above 50% HP and +20% Healing below."));
        reg.accept(balanced("lan_yan", "Lan Yan", "Liyue", 4, ANEMO, CATALYST, SHIELDER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.SHIELD_CAST, BurstStyle.NUKE_AOE, ATK_PCT,
                "Swallow-Wisp Pinion Dance", "Dashes forward erecting an ATK-scaled elemental-absorbing Anemo Shield!", 11,
                "Lustrous Moonrise", "Pulls enemies inward with rapid Anemo Feathermoon rings.", 60,
                "Four Sealing Divination", "Shield absorbs Pyro/Hydro/Cryo/Electro for 250% resistance.",
                "Skyfeather Evil-Subduing", "EM boosts Pinion Dance & Moonrise DMG directly."));
        reg.accept(balanced("qiqi", "Qiqi", "Liyue", 5, CRYO, SWORD, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.ORBIT_RING, BurstStyle.TEAM_BUFF_FIELD, HEALING_BONUS,
                "Adeptus Art: Herald of Frost", "Orbiting Cryo spirit that heals party AND generates Cryo particles (rebalanced!).", 14,
                "Preserver of Fortune", "Massive Cryo AoE marking foes with Talisman (+20% DMG taken & full-party heal!).", 60,
                "Life-Prolonging Methods", "Herald of Frost grants +20% Incoming Healing & +15% ATK.",
                "A Glimpse into Arcanum", "Normal attacks apply Fortune-Preserving Talisman automatically."));
        reg.accept(balanced("keqing", "Keqing", "Liyue", 5, ELECTRO, SWORD, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Stellar Restoration", "Lightning Stiletto blink slash granting Electro Weapon Infusion!", 6,
                "Starward Sword", "Blinding multi-slash Electro AoE tempest.", 40,
                "Thundering Penance", "Stellar Restoration grants 8s Electro Infusion & +20% Aggravate DMG.",
                "Aristocratic Dignity", "Starward Sword grants +15% CRIT Rate & +15% ER for 8s."));
        reg.accept(balanced("zhongli", "Zhongli", "Liyue", 5, GEO, POLEARM, SHIELDER_SUPPORT, false, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.NUKE_AOE, GEO_DMG,
                "Dominus Lapidis", "Unbreakable HP-scaled Jade Shield shredding 20% ALL Elemental/Phys RES!", 10,
                "Planet Befall", "Drops a colossal Geo Meteor dealing massive HP-scaled DMG & petrifying foes!", 50,
                "Resonant Waves", "Jade Shield fortifies up to +25% Shield Strength.",
                "Dominance of Earth", "Max HP directly amplifies Normal, Skill, and Meteor DMG."));
        reg.accept(balanced("tartaglia", "Tartaglia", "Snezhnaya", 5, HYDRO, BOW, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, HYDRO_DMG,
                "Foul Legacy: Raging Tide", "Dual Hydro daggers stance applying explosive Riptide AoE!", 8,
                "Havoc: Obliteration", "Titanic Hydro nuke detonating Riptide for huge Vaporize DMG!", 60,
                "Never Ending", "Extends Riptide mark duration & AoE splash.",
                "Sword of Torrents", "CRIT hits in melee stance automatically apply Riptide."));
        reg.accept(balanced("ganyu", "Ganyu", "Liyue", 5, CRYO, BOW, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Trail of the Qilin", "Ice Lotus decoy exploding with Cryo AoE.", 8,
                "Celestial Shower", "15s Cryo hailstorm raining icicles & granting +20% Cryo DMG.", 60,
                "Undivided Heart", "Frostflake Charged Arrows gain +20% CRIT Rate.",
                "Harmony Between Heaven & Earth", "Active allies in Celestial Shower gain +20% Cryo DMG."));
        reg.accept(balanced("xiao", "Xiao", "Liyue", 5, ANEMO, POLEARM, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, CRIT_RATE,
                "Lemniscatic Wind Cycling", "High-speed Anemo dash lance piercing enemies.", 6,
                "Bane of All Evil", "Yaksha Mask granting 15s Anemo Infusion & surging plunge/cleave DMG!", 65,
                "Conqueror of Evil", "During Bane of All Evil, DMG ramps up to +25%.",
                "Dissolution Eon", "Using Lemniscatic Wind Cycling stacks +15% Skill DMG."));
        reg.accept(balanced("hu_tao", "Hu Tao", "Liyue", 5, PYRO, POLEARM, HYPERCARRY, true, ScalingStat.HP,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Guide to Afterlife", "Paramita Papilio Pyro Infusion converting Max HP into fierce Pyro power!", 10,
                "Spirit Soother", "Blazing ghost sweep dealing huge HP-scaled Pyro AoE & healing Hu Tao!", 60,
                "Flutter By", "Grants party +12% CRIT Rate for 8s after Paramita Papilio.",
                "Sanguine Rouge", "Gains +28% Pyro DMG Bonus when battle-hardened."));
        reg.accept(balanced("shenhe", "Shenhe", "Liyue", 5, CRYO, POLEARM, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.MARK_CHAIN, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Spring Spirit Summoning", "Cryo dash granting party Icy Quill ATK-scaled Cryo bonus!", 10,
                "Divine Maiden's Deliverance", "Talisman Spirit field pulsing Cryo & shredding 15% Cryo/Phys RES.", 70,
                "Deific Embrace", "Allies in Burst field gain +15% Cryo DMG.",
                "Spirit Communion Seal", "Skill grants party +15% Skill, Burst & Normal DMG."));
        reg.accept(balanced("yelan", "Yelan", "Liyue", 5, HYDRO, BOW, SUB_DPS, true, ScalingStat.HP,
                SkillStyle.DASH_STRIKE, BurstStyle.COORDINATED_STRIKES, CRIT_RATE,
                "Lingering Lifeline", "High-speed Hydro sprint tangling & exploding marked enemies.", 8,
                "Depth-Clarion Dice", "15s Exquisite Throw firing HP-scaled Hydro barrages on ally attacks!", 65,
                "Turn Control", "More unique party elements boost Yelan's Max HP up to +30%.",
                "Adapt With Ease", "Active ally gains ramping All DMG Bonus up to +25% (rebalanced!)."));
        reg.accept(balanced("baizhu", "Baizhu", "Liyue", 5, DENDRO, CATALYST, HEALER_SUPPORT, false, ScalingStat.HP,
                SkillStyle.TEAM_BUFF_HEAL, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Universal Diagnosis", "Gossamer Sprite strikes Dendro 3 times then heals entire party!", 9,
                "Holistic Revivification", "Pulsing Seamless Dendro Shield + continuous active healing & Dendro waves.", 70,
                "Five Fortunes Forever", "Grants +20% Healing Bonus or +25% Dendro DMG by HP state.",
                "All Things Are of the Earth", "Healed allies gain huge Bloom, Hyperbloom & Quicken reaction bonus!"));
        reg.accept(balanced("xianyun", "Xianyun", "Liyue", 5, ANEMO, CATALYST, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.TEAM_BUFF_FIELD, ATK_PCT,
                "White Clouds at Dawn", "Graceful Skyladder Anemo leap slamming into a Swirl wave.", 9,
                "Stars Gather at Dusk", "Full-party heal + Starwicker pulsing Anemo & buffing Charged/Plunge DMG!", 65,
                "Galefeather Pursuit", "Swirl stacks up to +12% CRIT Rate for party.",
                "Consider, the Adeptus in Her Realm", "Starwicker adds ATK-scaled flat DMG bonus to active ally."));

        // ==================== INAZUMA (17 Characters) ====================
        reg.accept(balanced("sayu", "Sayu", "Inazuma", 4, ANEMO, CLAYMORE, HEALER_SUPPORT, true, ScalingStat.EM,
                SkillStyle.DASH_STRIKE, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Yoohoo Art: Fuuin Dash", "Fuufuu Windwheel rolling Anemo Swirl dash!", 8,
                "Yoohoo Art: Mujina Flurry", "Full-party heal + Daruma pulsing Anemo Swirl & healing!", 70,
                "Someone More Capable", "Swirling heals the entire party based on Sayu's EM.",
                "No Work Today!", "Daruma hits wider AoE and heals + attacks simultaneously."));
        reg.accept(balanced("kujou_sara", "Kujou Sara", "Inazuma", 4, ELECTRO, BOW, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, ATK_PCT,
                "Tengu Stormcall", "Swift Crowfeather blast granting +35% Base ATK to active ally!", 8,
                "Subjugation: Koukou Sendou", "Massive Electro Titanbreaker & Stormclusters lightning strike.", 70,
                "Immovable Will", "Charged shots charge 60% faster after Stormcall.",
                "Decorum", "Crowfeather hits restore Energy to entire party."));
        reg.accept(balanced("thoma", "Thoma", "Inazuma", 4, PYRO, POLEARM, SHIELDER_SUPPORT, false, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.COORDINATED_STRIKES, ATK_PCT,
                "Blazing Blessing", "Pyro kick deploying a stacking HP-scaled Blazing Pyro Shield!", 12,
                "Crimson Ooyoroi", "15s Fiery Collapse launching Pyro arcs on ally Normal Attacks (Burgeon king!).", 70,
                "Imbricated Armor", "Refreshing Shield stacks up to +25% Shield Strength.",
                "Flaming Assault", "Fiery Collapse gains bonus HP-scaled Pyro DMG."));
        reg.accept(balanced("gorou", "Gorou", "Inazuma", 4, GEO, BOW, SUPPORT_BUFFER, false, ScalingStat.DEF,
                SkillStyle.TEAM_BUFF_HEAL, BurstStyle.TEAM_BUFF_FIELD, GEO_DMG,
                "Inuzaka All-Round Defense", "War Banner granting party DEF%, Interruption RES & +15% Geo DMG!", 9,
                "Juuga: Forward Unto Victory", "Mobile Geo banner pulsing Geo AoE & auto-pulling Crystallize Shards!", 65,
                "Heedless of the Wind & Weather", "Burst grants entire party +25% DEF.",
                "A Favor Repaid", "DEF boosts War Banner & Burst Geo DMG directly."));
        reg.accept(balanced("kuki_shinobu", "Kuki Shinobu", "Inazuma", 4, ELECTRO, SWORD, HEALER_SUPPORT, true, ScalingStat.EM,
                SkillStyle.ORBIT_RING, BurstStyle.NUKE_AOE, HP_PCT,
                "Sanctifying Ring", "15s Electro pulse ring healing active ally & triggering Hyperblooms!", 12,
                "Gyoei Narukami Kariyama Rite", "Rapid multi-hit Electro AoE ritual field.", 60,
                "Breaking Free", "Gains +15% Healing Bonus below 50% HP.",
                "Heart's Repose", "EM directly boosts Sanctifying Ring healing and Electro DMG!"));
        reg.accept(balanced("shikanoin_heizou", "Shikanoin Heizou", "Inazuma", 4, ANEMO, CATALYST, DRIVER, false, ScalingStat.ATK,
                SkillStyle.VORTEX_PULL, BurstStyle.NUKE_AOE, ANEMO_DMG,
                "Heartstopper Strike", "Explosive martial-arts Anemo haymaker (Declension stack burst!).", 8,
                "Windmuster Kick", "Vacuum Anemo slugger pulling mobs & detonating Swirled Iris!", 40,
                "Paradoxical Practice", "Swirling grants Declension stacks boosting Heartstopper DMG.",
                "Penetrative Reasoning", "Heartstopper Strike grants party +80 EM for 10s."));
        reg.accept(balanced("kirara", "Kirara", "Inazuma", 4, DENDRO, SWORD, SHIELDER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.NUKE_AOE, HP_PCT,
                "Meow-teor Kick", "Urgent Neko Parcel dash granting a durable HP-scaled Dendro Shield!", 9,
                "Secret Art: Surprise Dispatch", "Giant Dendro parcel exploding into Cat Grass Cardamoms!", 60,
                "Bewitching, Betwitching Tails", "Shield strengthens on enemy impacts.",
                "Pupillary Variance", "Max HP amplifies Kirara's Dendro Skill & Burst DMG."));
        reg.accept(balanced("kazuha", "Kaedehara Kazuha", "Inazuma", 5, ANEMO, SWORD, SUPPORT_BUFFER, false, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Chihayaburu", "Leaps & pulls enemies tightly together before plunging Anemo Swirl!", 6,
                "Kazuha Slash", "Autumn Whirlwind dome pulsing absorbed-element & Anemo Swirls!", 60,
                "Soumon Swordsmanship", "Chihayaburu absorbs Pyro/Hydro/Cryo/Electro for extra Swirl DMG.",
                "Poetics of Fuubutsu", "Swirling grants party Elemental DMG Bonus from EM (capped fairly at +28%!)."));
        reg.accept(balanced("ayaka", "Kamisato Ayaka", "Inazuma", 5, CRYO, SWORD, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Kamisato Art: Hyouka", "Blooming Cryo AoE granting 8s Cryo Weapon Infusion!", 8,
                "Kamisato Art: Soumetsu", "Frostflake Seki no To blizzard vortex shredding Frozen foes!", 70,
                "Amatsumi Kunitsumi Sanctification", "Hyouka boosts Normal & Charged Attacks by +30%.",
                "Kanten Senmyou Blessing", "Cryo Infusion grants +18% Cryo DMG Bonus."));
        reg.accept(balanced("yoimiya", "Yoimiya", "Inazuma", 5, PYRO, BOW, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.ORBIT_PULSE_ZONE, CRIT_RATE,
                "Niwabi Fire-Dance", "10s Blazing Pyro Arrow infusion rapid-firing fiery volleys!", 11,
                "Ryuukin Saxifrage", "Firework explosion marking foes for off-field Pyro blasts + party ATK!", 60,
                "Tricks of the Trouble-Maker", "Pyro arrows stack up to +20% Pyro DMG.",
                "Summer Night's Dawn", "Burst grants party +20% ATK for 15s."));
        reg.accept(balanced("raiden", "Raiden Shogun", "Inazuma", 5, ELECTRO, POLEARM, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.MARK_CHAIN, BurstStyle.INFUSION_STANCE, ER_PCT,
                "Baleful Omen", "25s Eye of Stormy Judgment triggering coordinated Electro slashes + Burst buff!", 10,
                "Musou Shinsetsu", "Massive Electro slash + 7s Electro Infusion recharging ENTIRE party's Energy!", 80,
                "Wishes Unnumbered", "Party particles build Resolve boosting Burst DMG +25%.",
                "Enlightened One", "ER above 100% grants Electro DMG Bonus & stronger party Energy recharge."));
        reg.accept(balanced("kokomi", "Sangonomiya Kokomi", "Inazuma", 5, HYDRO, CATALYST, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, HYDRO_DMG,
                "Kurage's Oath", "Summons Bake-Kurage jellyfish pulsing Hydro AoE & healing active ally!", 14,
                "Nereid's Ascension", "Ceremonial Garment: huge HP-scaled Hydro attacks that heal entire party!", 65,
                "Tamanooya's Casket", "Burst refreshes Bake-Kurage duration automatically.",
                "Song of Pearls", "Healing Bonus converts into strong flat Hydro Attack DMG (no negative crit penalty!)."));
        reg.accept(balanced("itto", "Arataki Itto", "Inazuma", 5, GEO, CLAYMORE, HYPERCARRY, false, ScalingStat.DEF,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.INFUSION_STANCE, CRIT_RATE,
                "Masatsu Zetsugi: Akaushi Burst!", "Hurls Ushi the Geo bull dealing heavy DEF-scaled Geo impact!", 8,
                "Royal Descent: Behold, Itto the Evil!", "Raging Oni King: 12s Geo Infusion converting DEF directly into huge ATK!", 65,
                "Arataki Ichiban", "Kesagiri Charged slashes accelerate attack speed & stability.",
                "Bloodline of the Crimson Oni", "Charged Attacks deal +35% DEF as bonus Geo DMG."));
        reg.accept(balanced("yae_miko", "Yae Miko", "Inazuma", 5, ELECTRO, CATALYST, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Yakan Evocation: Sesshou Sakura", "Places lightning kitsune totems zapping enemies rapidly off-field!", 7,
                "Great Secret Art: Tenko Kenshin", "Calls down 4 thunderbolts of Tenko lightning!", 75,
                "The Shrine's Sacred Shade", "Casting Burst refreshes Sesshou Sakura charges.",
                "Enlightened Blessing", "Each point of EM boosts Sesshou Sakura DMG by +0.15%."));
        reg.accept(balanced("ayato", "Kamisato Ayato", "Inazuma", 5, HYDRO, SWORD, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Kamisato Art: Kyouka", "Rapid Shunsuiken Hydro blade slashes scaling with ATK & HP!", 9,
                "Kamisato Art: Suiyuu", "Garden of Purity raining Hydro blades & +20% Normal Attack DMG!", 70,
                "Kyouka: Mine Wo Matoishi Kiyotaki", "Starts Kyouka with max Namisen stacks.",
                "Michiyuku Hagetsu", "Regenerates Energy passively when off-field."));
        reg.accept(balanced("chiori", "Chiori", "Inazuma", 5, GEO, SWORD, SUB_DPS, true, ScalingStat.DEF,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Fluttering Hasode", "Dashes & deploys dual Tamoto Geo dolls slashing enemies off-field!", 12,
                "Hiyoku: Twin Blades", "Graceful DEF-scaled twin Geo slash AoE.", 50,
                "Tailor-Made", "Grants Geo Infusion or instant party swap follow-up slashes!",
                "The Finishing Touch", "Creating Geo effects grants Chiori +20% Geo DMG."));
        reg.accept(balanced("mizuki", "Yumemizuki Mizuki", "Inazuma", 5, ANEMO, CATALYST, DRIVER, true, ScalingStat.EM,
                SkillStyle.VORTEX_PULL, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Aisa Utamakura Pilgrimage", "Dreamdrifter state floating & pulsing rapid EM-scaled Anemo Swirls!", 11,
                "Anraku Secret Spring Therapy", "Pulls foes & spawns healing snacks + Swirl explosions!", 60,
                "Bright Moon's Restless Voice", "Triggering Swirl extends Dreamdrifter & boosts Swirl DMG.",
                "Thoughts by Day Bring Dreams by Night", "Elemental hits grant Mizuki +100 EM for 6s."));
    }
}
