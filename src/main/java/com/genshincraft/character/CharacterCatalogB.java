package com.genshincraft.character;

import java.util.function.Consumer;

import static com.genshincraft.character.CharacterDef.*;
import static com.genshincraft.character.CharacterRole.*;
import static com.genshincraft.character.StatType.*;
import static com.genshincraft.character.WeaponType.*;
import static com.genshincraft.element.Element.*;

/**
 * Full Roster Part B (40 Characters):
 * Sumeru (14), Fontaine (15), and Natlan (11).
 * Carefully balanced to the exact same 5* / 4* anti-powercreep power budgets as Mondstadt, Liyue & Inazuma!
 */
final class CharacterCatalogB {
    private CharacterCatalogB() {}

    static void registerAll(Consumer<CharacterDef> reg) {
        // ==================== SUMERU (14 Characters) ====================
        reg.accept(balanced("collei", "Collei", "Sumeru", 4, DENDRO, BOW, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Floral Brush", "Throws a Dendro boomerang hitting twice.", 9,
                "Trump-Card Kitty", "Cuilein-Anbar pulsing Dendro AoE zone.", 60,
                "Floral Sidewinder", "Spawns an off-field Dendro Sprout ring.",
                "The Languid Wood", "Dendro reactions extend zone & grant +80 EM."));
        reg.accept(balanced("dori", "Dori", "Sumeru", 4, ELECTRO, CLAYMORE, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.RANGED_SHOT, BurstStyle.TEAM_BUFF_FIELD, HP_PCT,
                "Spirit-Warding Lamp", "Fires Electro Troubleshooter & After-Sales rounds.", 8,
                "Alcazarzaray's Exactitude", "Jinni tether healing active ally & continuously restoring Energy!", 70,
                "An Eye for Gold", "Electro reactions reduce Spirit-Warding Lamp CD.",
                "Compound Interest", "Skill hits refund extra Energy based on ER."));
        reg.accept(balanced("candace", "Candace", "Sumeru", 4, HYDRO, POLEARM, SUPPORT_BUFFER, true, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.COORDINATED_STRIKES, HP_PCT,
                "Sacred Rite: Heron's Sanctum", "HP-scaled Hydro Shield + sweeping counter shockwave.", 8,
                "Sacred Rite: Wagtail's Tide", "Grants party Hydro Infusion + +25% Elemental Normal ATK DMG!", 60,
                "Aegis of Crossed Arrows", "Full-charge Hydro counter activates instantly.",
                "Celestial Dome of Sand", "Max HP scales party Elemental Normal DMG further."));
        reg.accept(balanced("layla", "Layla", "Sumeru", 4, CRYO, SWORD, SHIELDER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.SHIELD_CAST, BurstStyle.ORBIT_PULSE_ZONE, HP_PCT,
                "Nights of Formal Focus", "Thick HP-scaled Cryo Shield firing homing Shooting Stars!", 11,
                "Dream of the Star-Stream Shaker", "Celestial Dreamsphere raining continuous Cryo Starlight slugs.", 45,
                "Like Nascent Light", "Night Stars fortify Shield Strength up to +24%.",
                "Sweet Slumber Undisturbed", "Max HP directly empowers Shooting Star Cryo DMG."));
        reg.accept(balanced("faruzan", "Faruzan", "Sumeru", 4, ANEMO, BOW, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.VORTEX_PULL, BurstStyle.TEAM_BUFF_FIELD, ATK_PCT,
                "Wind Realm of Nasamjnin", "Pressurized Anemo vortex pulling foes & generating particles.", 6,
                "The Wind's Secret Ways", "Dazzling Polyhedron shredding 24% Anemo RES & +24% Anemo DMG!", 70,
                "Impetuous Flow", "Speeds Charged Hurricane Arrow by 60%.",
                "Lost Wisdom of the Seven Caverns", "Adds ATK-scaled flat Anemo DMG bonus to party hits."));
        reg.accept(balanced("kaveh", "Kaveh", "Sumeru", 4, DENDRO, CLAYMORE, DRIVER, false, ScalingStat.EM,
                SkillStyle.CLEAVE, BurstStyle.INFUSION_STANCE, EM,
                "Artistic Ingenuity", "Dendro scan instantly rupturing nearby Dendro Cores for huge Bloom DMG!", 6,
                "Painted Dome", "12s Dendro Infusion amplifying Bloom DMG by +45%!", 70,
                "An Architect's Undertaking", "Bloom explosions heal Kaveh based on EM.",
                "A Craftsman's Curious Conceptions", "Normal hits in Painted Dome stack +100 EM."));
        reg.accept(balanced("sethos", "Sethos", "Sumeru", 4, ELECTRO, BOW, HYPERCARRY, false, ScalingStat.EM,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, EM,
                "Ancient Rite: The Thundering Sands", "Electro burst regenerating Energy on Electro reactions.", 7,
                "Secret Rite: Twilight Shadowpiercer", "Dusk Bolts piercing enemies with EM-scaled Electro Aggravates!", 60,
                "Black Kite's Enigma", "Speeds Shadowpiercing Charged Arrows dramatically.",
                "The Sand King's Boon", "EM directly multiplies Shadowpiercing Electro DMG."));
        reg.accept(balanced("tighnari", "Tighnari", "Sumeru", 5, DENDRO, BOW, HYPERCARRY, false, ScalingStat.EM,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, DENDRO_DMG,
                "Vijnana-Phala Mine", "Dendro chaos field granting 3 instant Wreath Cluster Arrows!", 10,
                "Fashioner's Tanglevine Shaft", "12 homing Dendro arrows triggering rapid Spread blasts!", 40,
                "Keen Sight", "Wreath Arrows grant +50 EM for 4s.",
                "Scholarly Blade", "EM grants up to +45% Charged Attack & Burst Dendro DMG."));
        reg.accept(balanced("cyno", "Cyno", "Sumeru", 5, ELECTRO, POLEARM, HYPERCARRY, false, ScalingStat.EM,
                SkillStyle.DASH_STRIKE, BurstStyle.INFUSION_STANCE, CRIT_DMG,
                "Secret Rite: Chasmic Soulfarer", "High-speed Electro spear thrust.", 6,
                "Sacred Rite: Wolf's Swiftness", "Pactsworn Pathclearer: 14s Electro Claw Infusion & +100 EM!", 70,
                "Featherfall Judgment", "Duststalker Bolts rain extra Electro Aggravates!",
                "Authority Over the Nine Bows", "EM directly amplifies Electro Claws & Duststalker Bolts."));
        reg.accept(balanced("nilou", "Nilou", "Sumeru", 5, HYDRO, SWORD, DRIVER, true, ScalingStat.HP,
                SkillStyle.ORBIT_RING, BurstStyle.NUKE_AOE, HP_PCT,
                "Dance of Haftkarsvar", "Tranquility Aura pulsing Hydro & forging Bountiful Bloom Cores!", 14,
                "Dance of Abzendegi", "Wide twin HP-scaled Hydro lotus tidal waves.", 65,
                "Court of Dancing Petals", "Hydro+Dendro Blooms grant party +100 EM & instant Bountiful blasts!",
                "Dreamy Dance of Aeons", "High Max HP supercharges Bloom DMG up to +150%!"));
        reg.accept(balanced("nahida", "Nahida", "Sumeru", 5, DENDRO, CATALYST, SUB_DPS, true, ScalingStat.EM,
                SkillStyle.MARK_CHAIN, BurstStyle.TEAM_BUFF_FIELD, EM,
                "All Schemes to Know", "Marks enemies with Seed of Skandha: reactions trigger Tri-Karma Dendro blasts!", 5,
                "Illusory Heart", "Shrine of Maya sharing EM (+200 max) with active ally!", 50,
                "Compassion Illuminated", "Shares 25% of Nahida's EM inside Shrine of Maya.",
                "Awakening Elucidated", "EM above 200 grants Tri-Karma bonus DMG & CRIT Rate."));
        reg.accept(balanced("wanderer", "Wanderer", "Sumeru", 5, ANEMO, CATALYST, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Hanega: Song of the Wind", "Windfavored hover firing rapid wind blades!", 6,
                "Kyougen: Five Ceremonial Plays", "Compresses atmosphere into a crushing Anemo vortex stomp!", 60,
                "Jade-Claimed Flower", "Absorbs Pyro(+25% ATK)/Hydro/Cryo(+18% CR)/Electro for stance buffs.",
                "Gales of Reverie", "Wind arrows fire bonus homing Anemo Wind Arrows!"));
        reg.accept(balanced("alhaitham", "Alhaitham", "Sumeru", 5, DENDRO, SWORD, HYPERCARRY, false, ScalingStat.EM,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, DENDRO_DMG,
                "Universality: An Elaboration on Form", "Rush slash summoning Chisel-Light Mirrors for Dendro Infusion & rain!", 12,
                "Particular Field: Fetters of Phenomena", "Multi-hit Dendro prism field refreshing Mirror stacks!", 65,
                "Four-Causal Correction", "Charged Attacks generate extra Chisel-Light Mirrors.",
                "Mysteries Laid Bare", "EM boosts Mirror & Burst Dendro DMG up to +60%."));
        reg.accept(balanced("dehya", "Dehya", "Sumeru", 5, PYRO, CLAYMORE, SHIELDER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.INFUSION_STANCE, HP_PCT,
                "Molten Inferno", "Fiery Sanctum mitigating party DMG & triggering HP-scaled Pyro blasts (buffed!).", 14,
                "Leonine Bite", "Blazing Mane fiery fist flurry & Incineration Drive kick (rebalanced!).", 60,
                "Unstinting Succor", "Grants interruption RES & reduces incoming team damage by 35%.",
                "Stalwart and True", "Auto-regenerates 35% Max HP when dropping below 40% HP."));

        // ==================== FONTAINE (15 Characters) ====================
        reg.accept(balanced("lynette", "Lynette", "Fontaine", 4, ANEMO, SWORD, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.ORBIT_PULSE_ZONE, ANEMO_DMG,
                "Enigmatic Feint", "High-speed Anemo thrust healing Lynette & swirling foes.", 9,
                "Magic Trick: Astonishing Shift", "Bogglecat Box taunting mobs & firing absorbed-element blasts!", 65,
                "Sophisticated Synergy", "Burst grants party up to +20% ATK based on unique elements.",
                "Props Positively Prepped", "Bogglecat Box elemental absorption boosts Burst DMG +15%."));
        reg.accept(balanced("freminet", "Freminet", "Fontaine", 4, CRYO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.CLEAVE, BurstStyle.INFUSION_STANCE, ATK_PCT,
                "Pressurized Floe", "Cryo upward thrust priming Shattering Pressure slam!", 7,
                "Shadowhunter's Ambush", "Subnautical Hunter mode slashing Skill CD & unleashing Cryo/Phys waves.", 60,
                "Saturation Deep Dive", "Fast Shattering Pressure cycles.",
                "Parallel Condensers", "Triggering Shatter boosts Pressurized Floe DMG by +40%!"));
        reg.accept(balanced("charlotte", "Charlotte", "Fontaine", 4, CRYO, CATALYST, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.TEAM_BUFF_FIELD, ATK_PCT,
                "Framing: Freezing Point", "Snaps photos marking enemies for periodic Cryo hits!", 10,
                "Still Photo: Comprehensive Confirmation", "Instant full-party burst heal + Cryo Kamera field!", 70,
                "Moment of Impact", "Defeating marked foes lowers Framing CD.",
                "Diversified Investigation", "Gains extra Healing Bonus or Cryo DMG per party composition."));
        reg.accept(balanced("chevreuse", "Chevreuse", "Fontaine", 4, PYRO, POLEARM, SUPPORT_BUFFER, true, ScalingStat.HP,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, HP_PCT,
                "Short-Range Rapid Interdiction Fire", "Overcharged Pyro musket shot healing active ally!", 11,
                "Ring of Bursting Grenades", "Explosive Pyro shell splitting into secondary Pyro bomblets.", 60,
                "Vanguard's Coordinated Tactics", "Overloaded reactions shred 25% Pyro & Electro RES!",
                "Vertical Force Coordination", "Max HP grants party up to +32% ATK after Skill!"));
        reg.accept(balanced("lyney", "Lyney", "Fontaine", 5, PYRO, BOW, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Bewildering Lights", "Detonates Grin-Malkin Hats for huge Pyro AoE & self-heal!", 10,
                "Wondrous Trick: Miracle Parade", "Grin-Malkin Cat dash exploding in fiery fireworks!", 60,
                "Perilous Performance", "Prop Arrows summon explosive Grin-Malkin Pyro decoys.",
                "Conclusive Ovation", "Deals +35% bonus Pyro DMG vs Pyro-affected enemies."));
        reg.accept(balanced("neuvillette", "Neuvillette", "Fontaine", 5, HYDRO, CATALYST, HYPERCARRY, false, ScalingStat.HP,
                SkillStyle.RANGED_SHOT, BurstStyle.NUKE_AOE, CRIT_DMG,
                "O Tears, I Shall Repay", "HP-scaled Hydro waterfall + Equitable Judgment Hydro Beam (rebalanced!).", 9,
                "O Tides, I Have Returned", "Sweeping HP-scaled Hydro tidal surge spawning Sourcewater Droplets.", 65,
                "Heir to the Ancient Sea's Authority", "Hydro reactions ramp Hydro Beam DMG cleanly up to +35%.",
                "Discipline of the Supreme Arbitration", "High HP grants up to +25% Hydro DMG Bonus."));
        reg.accept(balanced("wriothesley", "Wriothesley", "Fontaine", 5, CRYO, CATALYST, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Icefang Rush", "Cryo boxing rush empowering Repelling Fists!", 10,
                "Darkgold Wolfbite", "5 consecutive Cryo Icicle Impact shockwaves.", 60,
                "There Shall Be a Plea for Justice", "Rebuke Uppercut deals +40% DMG & heals 30% Max HP!",
                "There Shall Be a Reckoning for Sin", "HP fluctuations stack up to +24% ATK."));
        reg.accept(balanced("furina", "Furina", "Fontaine", 5, HYDRO, SWORD, SUB_DPS, true, ScalingStat.HP,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, CRIT_RATE,
                "Salon Solitaire", "20s Salon Members firing continuous HP-scaled Hydro strikes off-field!", 14,
                "Let the People Rejoice", "Universal Revelry granting party +25% All DMG & +15% Healing!", 60,
                "Endless Waltz", "Overhealing active ally gently heals the whole party.",
                "Unheard Confession", "Max HP empowers Salon Members up to +28% Hydro DMG."));
        reg.accept(balanced("navia", "Navia", "Fontaine", 5, GEO, CLAYMORE, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Ceremonial Crystalshot", "Gunbrella Geo shotgun blast empowered by Crystallize Shrapnel!", 7,
                "As the Sunlit Sky's Singing Salute", "12s Rosula Cannonade raining Geo shells & generating Shards!", 60,
                "Undisclosed Distribution Channels", "Grants 5s Geo Infusion & +35% Geo Normal DMG after shotgun!",
                "Mutual Assistance Network", "Non-Geo party allies grant Navia up to +32% ATK."));
        reg.accept(balanced("arlecchino", "Arlecchino", "Snezhnaya", 5, PYRO, POLEARM, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "All Is Ash", "Crimson dash applying Blood-Debt & igniting 12s Pyro Scythe Infusion!", 10,
                "Balemoon Rising", "Massive Crimson Moon Pyro sweep resetting Skill & healing Arlecchino!", 60,
                "Agony Alone May Be Repaid", "Defeating enemies restores Bond & empowers Pyro scythe hits.",
                "Strength Alone Can Defend", "High ATK grants up to +20% All Elemental & Physical RES."));
        reg.accept(balanced("clorinde", "Clorinde", "Fontaine", 5, ELECTRO, SWORD, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Hunter's Vigil", "Rapid Electro pistol + Impale the Night lunging dash infusion!", 10,
                "Last Lightfall", "Blinding 5-hit Electro AoE execution wave.", 60,
                "Dark-Shattering Flame", "Electro reactions add flat Electro DMG bonus to Clorinde's strikes.",
                "Lawful Remuneration", "Bond surges grant up to +20% CRIT Rate."));
        reg.accept(balanced("sigewinne", "Sigewinne", "Fontaine", 5, HYDRO, BOW, HEALER_SUPPORT, true, ScalingStat.HP,
                SkillStyle.TEAM_BUFF_HEAL, BurstStyle.NUKE_AOE, HP_PCT,
                "Rebound Hydrotherapy", "Bouncing Bolstering Bubblebalm dealing Hydro & healing ALL allies!", 12,
                "Super Saturated Syringing", "HP-scaled Hydro syringe beam sweeping mobs in front!", 65,
                "Requires Appropriate Rest", "Buffs party off-field Elemental Skill DMG based on Max HP!",
                "Detailed Diagnosis, Thorough Treatment", "Increases party Healing Bonus up to +25%."));
        reg.accept(balanced("emilie", "Emilie", "Fontaine", 5, DENDRO, POLEARM, SUB_DPS, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Fragrance Extraction", "Deploys Lumidouce Case firing rapid Dendro Dewdrops off-field!", 12,
                "Aromatic Explication", "Upgrades Lumidouce Case to Lv.3 raining heavy Dendro scent beams!", 50,
                "Lingering Fragrance", "Burning enemies trigger huge AoE Cleardew Cologne Dendro blasts!",
                "Rectification", "Deals +32% bonus Dendro DMG vs Burning enemies."));
        reg.accept(balanced("escoffier", "Escoffier", "Fontaine", 5, CRYO, POLEARM, HEALER_SUPPORT, true, ScalingStat.ATK,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.TEAM_BUFF_FIELD, CRIT_RATE,
                "Low-Temperature Cooking", "Deploys Cooking Mek firing Frosty Parfait Cryo shots off-field!", 12,
                "Scoring Cuts", "Full-party ATK-scaled burst heal + Cryo AoE culinary wave!", 60,
                "Better to Salivate Than Medicate", "Continuous Rehab Diet heals active ally over time.",
                "Inspiration-Immersed Seasoning", "Hydro/Cryo teammates shred enemy Hydro & Cryo RES up to 24% (rebalanced!)."));
        reg.accept(balanced("skirk", "Skirk", "Fontaine", 5, CRYO, SWORD, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_DMG,
                "Havoc: Warp", "Seven-Phase Flash Cryo void blades infusion & rapid dashes!", 8,
                "Havoc: Ruin", "Abyssal Cryo void rift slashing all nearby enemies (rebalanced 5* cap!).", 60,
                "Reason Beyond Reason", "Cryo reactions spawn Void Rifts empowering Skirk's slashes.",
                "Return to Oblivion", "Hydro/Cryo allies grant Death's Crossing +25% Cryo DMG."));

        // ==================== NATLAN (11 Characters — ALL tuned to fair parity!) ====================
        reg.accept(balanced("kachina", "Kachina", "Natlan", 4, GEO, POLEARM, SUB_DPS, true, ScalingStat.DEF,
                SkillStyle.OFF_FIELD_TURRET, BurstStyle.ORBIT_PULSE_ZONE, GEO_DMG,
                "Go, Go Turbo Twirly!", "Deploys Turbo Twirly drilling DEF-scaled Geo shockwaves off-field!", 10,
                "Time to Get Serious!", "Super Drill Field expanding Turbo Twirly AoE & speed!", 60,
                "Mountain Echoes", "Crystallize grants +20% Geo DMG Bonus.",
                "The Weight of Stone", "Turbo Twirly gains +20% DEF as bonus Geo DMG."));
        reg.accept(balanced("ororon", "Ororon", "Natlan", 4, ELECTRO, BOW, SUB_DPS, false, ScalingStat.ATK,
                SkillStyle.RANGED_SHOT, BurstStyle.ORBIT_PULSE_ZONE, ATK_PCT,
                "Night's Sling", "Bouncing Electro Spirit Orb striking up to 3 enemies!", 10,
                "Dark Voices Echo", "Supersonic Oculus taunting mobs & pulsing Electro AoE!", 60,
                "Nightshade Synesthesia", "Electro-Charged triggers off-field Hypersense lightning blasts!",
                "Aspect Catalyst", "Spirit Orb hits restore Energy to active ally."));
        reg.accept(balanced("iansan", "Iansan", "Natlan", 4, ELECTRO, POLEARM, SUPPORT_BUFFER, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.TEAM_BUFF_FIELD, ATK_PCT,
                "Thunderbolt Rush", "High-speed Electro charge slamming the ground.", 9,
                "The Three Principles of Power", "Kinetic Scale granting active ally +35% Base ATK (fair Bennett peer!) & healing.", 65,
                "Enhanced Resistance Training", "Grants +20% ATK after Swift Stormflight.",
                "Kinetic Energy Gradient Test", "Movement restores active character HP steadily."));
        reg.accept(balanced("ifa", "Ifa", "Natlan", 4, ANEMO, CATALYST, HEALER_SUPPORT, false, ScalingStat.EM,
                SkillStyle.RANGED_SHOT, BurstStyle.TEAM_BUFF_FIELD, EM,
                "Airborne Disease Prevention", "Cacucu Tonicshots swirling enemies & healing entire party!", 8,
                "Compound Sedation Field", "Pulls enemies into a Swirl blast triggering Sedation Marks!", 60,
                "Field Medic's Vision", "Boosts party Swirl & Electro-Charged DMG via Rescue Essentials.",
                "Mutual Aid Agreement", "Team reactions grant Ifa +80 EM for 10s."));
        reg.accept(balanced("mualani", "Mualani", "Natlan", 5, HYDRO, CATALYST, HYPERCARRY, true, ScalingStat.HP,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Surfshark Wavebreaker", "Rides Sharky surfboard crashing into foes for huge HP-scaled Hydro bites!", 8,
                "Boomsharka-laka", "Fires Super Shark Missile exploding in a massive Vaporize wave!", 60,
                "Heat-Resistant Freshwater Floater", "Sharky Bites drop Puffer balls extending surf power.",
                "Natlan's Greatest Guide", "Triggers stack up to +30% Burst Hydro DMG (rebalanced!)."));
        reg.accept(balanced("kinich", "Kinich", "Natlan", 5, DENDRO, CLAYMORE, HYPERCARRY, false, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.ORBIT_PULSE_ZONE, CRIT_DMG,
                "Canopy Hunter: Riding High", "Grapple dash firing Scalespiker Dendro Cannons!", 7,
                "Hail to the Almighty Dragonlord", "Unleashes Ajaw firing huge Dendro dragon breath beams!", 65,
                "The Price of Desolation", "Burning/Burgeon foes build rapid Scalespiker shots.",
                "Flame Spirit Pact", "Empowers Scalespiker Cannon with +35% Dendro DMG."));
        reg.accept(balanced("xilonen", "Xilonen", "Natlan", 5, GEO, SWORD, SUPPORT_BUFFER, true, ScalingStat.DEF,
                SkillStyle.DASH_STRIKE, BurstStyle.TEAM_BUFF_FIELD, DEF_PCT,
                "Yohual's Scratch", "Nightsoul Geo dash activating Source Samples (-24% Elemental RES!).", 7,
                "Ocelotl's Tempo", "DEF-scaled Geo shockwave + active character healing pulses!", 60,
                "Netotiliztli's Echoes", "2+ PECH allies shred RES; otherwise +25% Geo DMG carry mode!",
                "Portable Armored Sheath", "Crystallize grants +20% DEF & +15% Shield Strength."));
        reg.accept(balanced("chasca", "Chasca", "Natlan", 5, ANEMO, BOW, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.INFUSION_ENTER, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Spirit Reins, Shadow Hunt", "Fires Shadowhunt Shells converted to party Pyro/Hydro/Cryo/Electro!", 8,
                "Soul Reaper's Fatal Round", "Splits into 6 swirling elemental Soul-Reaping Shells!", 60,
                "Bullet Trick", "Converts Shells to teammates' elements for automatic reactions!",
                "Intent to Cover", "Fires extra Burning Shadowhunt follow-up volleys."));
        reg.accept(balanced("citlali", "Citlali", "Natlan", 5, CRYO, CATALYST, SHIELDER_SUPPORT, true, ScalingStat.EM,
                SkillStyle.SHIELD_CAST, BurstStyle.ORBIT_PULSE_ZONE, EM,
                "Dawnfrost Darkstar", "EM-scaled Opal Cryo Shield + Itzpapa pulsing Cryo AoE off-field!", 12,
                "Edict of Entwined Splendor", "Summons Ice Storm & Spiritvessel Skulls exploding with Cryo!", 60,
                "Mamaloaco's Frigid Rain", "Freeze/Melt shreds enemy Pyro & Hydro RES by 20%!",
                "Itzpapalotl's Star Garments", "EM directly amplifies Dawnfrost & Ice Storm Cryo DMG."));
        reg.accept(balanced("mavuika", "Mavuika", "Natlan", 5, PYRO, CLAYMORE, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.ORBIT_RING, BurstStyle.INFUSION_STANCE, CRIT_DMG,
                "The Named Moment", "12s Ring of Searing Radiance pulsing off-field Pyro strikes!", 10,
                "Hour of Burning Skies", "Blazing Sun slam + 7s Pyro Infusion (tuned cleanly to 5* Carry budget!).", 60,
                "Gift of Flaming Flowers", "Pyro reactions grant +18% ATK for 10s.",
                "Kiongozi (Rebalanced)", "After Burst, active ally gains +20% All DMG for 10s."));
        reg.accept(balanced("varesa", "Varesa", "Natlan", 5, ELECTRO, CATALYST, HYPERCARRY, true, ScalingStat.ATK,
                SkillStyle.DASH_STRIKE, BurstStyle.NUKE_AOE, CRIT_RATE,
                "Riding the Night-Rainbow", "Fiery Passion Electro lunge into rapid plunging slams!", 7,
                "Guardian Vent!", "Flying Volcano Electro Kick unleashing shockwaves (rebalanced 5* cap!).", 55,
                "Tag-Team Triple Jump!", "Skill empowers plunge/charged Electro attacks by +35%.",
                "The Hero Twice-Returned!", "Party reactions stack up to +25% ATK for Varesa."));
    }
}
