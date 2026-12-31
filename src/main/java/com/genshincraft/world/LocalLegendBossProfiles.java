package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.world.LocalLegendCatalog.LegendProfile;
import com.genshincraft.world.LocalLegendCatalog.SpecialBarKind;
import com.genshincraft.world.LocalLegendManager.LegendType;

import java.util.Map;

/**
 * Authoritative profiles for ALL 57 Regular World Bosses (with Hypostatic Symphony forms for all 7 Hypostases
 * and Stygian Onslaught forms where available!) AND ALL 13 Weekly Trounce Bosses (1.0 through 6.5).
 */
final class LocalLegendBossProfiles {
    private LocalLegendBossProfiles() {}

    static void registerAll(Map<LegendType, LegendProfile> out) {
        // ==================== 7 HYPOSTATIC SYMPHONY (PURE HYPOSTASES) ====================
        put(out, LegendType.PURE_ANEMO_HYPOSTASIS, "Hypostatic Symphony · Beth",
                "Pure overclocked Anemo core: tornado suction, gale claps & Hurricane Seed Orbs; enters Symphony Revival at low HP",
                "Anemo-immune · Smash Hurricane Orbs & burst Revival Shield quickly!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.PURE_ELECTRO_HYPOSTASIS, "Hypostatic Symphony · Aleph",
                "Pure overclocked Electro core: Rock-Paper-Scissors combo, Laser Cage & Symphony Revival Electro Prisms",
                "Electro-immune · Shatter Revival Electro Shield with Pyro / Cryo / Dendro!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.PURE_GEO_HYPOSTASIS, "Hypostatic Symphony · Gimel",
                "Pure overclocked Geo core: Basalt Pillar quakes, Golden Hammer & Symphony Revival Basalt Shield",
                "Geo-immune · Break Basalt Shield rapidly with Geo / Claymore / Overload!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 360f);
        put(out, LegendType.PURE_CRYO_HYPOSTASIS, "Hypostatic Symphony · Daleth",
                "Pure overclocked Cryo core: Ice Wheel rushes, Frostfall rings & Symphony Revival Cryo Frostfruit Shield",
                "Cryo-immune · Melt Cryo Shield with Pyro & Shield-parry Frostfruits!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.CRYO, 340f);
        put(out, LegendType.PURE_PYRO_HYPOSTASIS, "Hypostatic Symphony · Ayin",
                "Pure overclocked Pyro core: Ignited Pyro Armor Shield, blazing beast combos & Re-ignition Fire Tinders",
                "Pyro-immune · Extinguish Ignited Pyro Shield rapidly with Hydro!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 360f);
        put(out, LegendType.PURE_HYDRO_HYPOSTASIS, "Hypostatic Symphony · He",
                "Pure overclocked Hydro core: Dolphin Dives, Bubble Cages & Symphony Healing Water Slimes revival",
                "Hydro-immune · Vaporize / Dendro / Freeze destroys Healing Slimes!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.PURE_DENDRO_HYPOSTASIS, "Hypostatic Symphony · Zayin",
                "Pure overclocked Dendro core: Vine Whips, Thorn Sphere & Symphony Purification Pith phase",
                "Dendro-immune · Apply Dendro + Electro (Quicken) to purify Pith!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);

        // ==================== REGULAR WORLD BOSSES (STYGIAN FORM WHERE EXISTS!) : 37 ====================
        // Mondstadt (3)
        put(out, LegendType.CRYO_REGISVINE, "World Boss · Giant Frost Vine",
                "Protects its core with a Cryo Corolla Shield while sweeping ice lasers & frost seeds",
                "Melt Cryo Corolla Shield with Pyro to topple & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.CRYO, 320f);
        put(out, LegendType.PYRO_REGISVINE, "World Boss · Giant Flame Vine",
                "Protects its core with a Blazing Corolla Shield while slamming fiery shockwaves & homing fire seeds",
                "Extinguish Pyro Corolla Shield with Hydro to topple & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 320f);
        put(out, LegendType.WATCHER_FALLEN_VIGIL, "World Boss · The Open-Eyed",
                "Windrest Peak astral sentinel alternating Photo & Abyss wards with space-rift collapse rings",
                "Counter Photo Ward with Abyss & Abyss Ward with Photo (or Lumenstone)!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PHOTO, 360f);

        // Liyue (4)
        put(out, LegendType.OCEANID_RHODEIA, "World Boss · Rhodeia of Loch",
                "Permanent Hydro spirit summoning Hydro Mimics (all linked as 1 boss!) & erupting water bombs",
                "Hydro-immune · Freeze / Hyperbloom / Electro-Charged shred Mimics & boss!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.PRIMO_GEOVISHAP, "World Boss · Ancient Geovishap",
                "Channels Elemental Absorption & telegraphs a lethal Primordial Shower blast",
                "Block Primordial Shower with Minecraft/Genshin Shield to reflect -260 HP & Stun!",
                SpecialBarKind.PARRY_COUNTER, false, false, 0, Element.GEO, 280f);
        put(out, LegendType.RUIN_SERPENT, "World Boss · Chasm Excavation Mech",
                "Burrowing sand-vortex coils, Oozing Concretion orbs & interruptible Dark Mud Energy Core",
                "Interrupt Energy Core with Geo / Heavy / Lumenstone Adjuvant for 4s Stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(out, LegendType.SOLITARY_SUANNI, "World Boss · Chenyu Adeptal Beast",
                "Alternates Hydro & Anemo Adeptal Spirit Resonance phases with freezing gales & tidal orbs",
                "Freeze + Shatter/Melt during Hydro phase or Pyro/Electro Swirl during Anemo stuns!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);

        // Inazuma (5)
        put(out, LegendType.MAGUU_KENKI, "World Boss · Automaton Samurai",
                "Twin Mask Phantoms unleashing Anemo wind blades & Cryo frost rings with high-speed blinks",
                "Stay close to bypass ranged Mask Parry; dodge Twin Mask Convergence rings!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.PERPETUAL_MECHANICAL_ARRAY, "World Boss · Ruin Cube Array",
                "Shapeshifts into Sword/Laser/Rocket forms & deploys Defense Mode + Ruin Sentinel minions",
                "Defeat linked Ruin Sentinels to expose & collapse the core stunned!",
                SpecialBarKind.DUO_SYNC, false, false, 0, Element.GEO, 280f);
        put(out, LegendType.THUNDER_MANIFESTATION, "World Boss · Electro Oceanid",
                "Permanent Electro aura; builds Fury to lock-on with lightning cages & homing thunder chases",
                "Electro-immune · Overload / Aggravate / Pyro / Cryo shred through Fury!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.BATHYSMAL_VISHAP_HERD, "World Boss · Twin Vishaps (Duo)",
                "Bolteater (Electro) & Rimebiter (Cryo) tethered Duo firing energy-draining Cleansing Showers!",
                "Defeat both close together; watch Cleansing Shower (-15 Energy drain)!",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);
        put(out, LegendType.GOLDEN_WOLFLORD, "World Boss · Rift Sovereign",
                "Sweeping Abyssal Corrosion lasers & a heavy Geo Rifthound Skull Shield",
                "Shatter Geo Skull Shield with Geo / Heavy hits to ground & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 360f);

        // Sumeru (6)
        put(out, LegendType.JADEPLUME_TERRORSHROOM, "World Boss · Fungal Sovereign",
                "Electro fills Activated Fury (triggers Rampage then Exhausted Stun); Pyro Burning scorches & summons Fungi",
                "Fill Activated Fury with Electro to trigger Exhausted Stun, or Burn with Pyro!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.ELECTRO_REGISVINE, "World Boss · Giant Thunder Vine",
                "Alternates Waxing/Waning Electro Stamen surges with an Electro Corolla Shield",
                "Break Electro Corolla Shield with Pyro / Cryo / Dendro to topple & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 320f);
        put(out, LegendType.ASIMON, "World Boss · Primal Matrix Construct",
                "Turns Invisible behind Primal Construct parts while sweeping Photo-Electro laser beams",
                "Apply Quicken (Dendro + Electro) or Memento Lens during Stealth to stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(out, LegendType.AEONBLIGHT_DRAKE, "Stygian Onslaught · Adaptive Ruin Drake",
                "Stygian Form! Rapidly adapts after 4 hits of an Element & fires multi-elemental Stygian Missile Carpets",
                "Watch Adapted Element bar -> swap Elements (or hit weakspot with Bow) to disrupt!",
                SpecialBarKind.ADAPTATION, false, false, 0, null, 0f);
        put(out, LegendType.INIQUITOUS_BAPTIST, "Stygian Onslaught · Abyssal Lector",
                "Stygian Form! Rotates 3 Abyssal Elemental Shields (Pyro -> Cryo -> Hydro/Electro) with lethal Abyssal Rings",
                "Counter each rotating shield (Hydro -> Pyro -> Dendro/Cryo) for massive stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 340f);
        put(out, LegendType.SETEKH_WENUT, "World Boss · Desert Wind Worm",
                "Burrowing Anemo sweeps & airborne Windbite Bullet phase that charges a massive cyclone",
                "Swirl Pyro / Hydro / Cryo / Electro during Windbite Charge to crash-stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);

        // Fontaine (6)
        put(out, LegendType.EMPEROR_OF_FIRE_AND_IRON, "Stygian Onslaught · Molten Armored Crab",
                "Stygian Form! Heavy Molten Pyro Horns Shield + Searing Coronation magma rings & subterranean charges",
                "Extinguish Molten Pyro Horns with Hydro to shatter shield & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 380f);
        put(out, LegendType.EXPERIMENTAL_FIELD_GENERATOR, "Stygian Onslaught · Gravity Prototype",
                "Stygian Form! Amplified Anti-Gravity Field (+Jump Boost), 380 HP Ousia Geo Barrier & triple quake waves",
                "Jump over triple seismic shockwaves & use Plunge Attacks + Geo to break Barrier!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 380f);
        put(out, LegendType.MILLENNIAL_PEARL_SEAHORSE, "World Boss · Electro Fontemer Lord",
                "Protected by its Xenomare Electro Pearl Shield + Resonant Coral Orbs & Fontemer Hoof Storms",
                "Break Electro Pearl Shield rapidly with Pyro / Cryo / Dendro to stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 340f);
        put(out, LegendType.ICEWIND_SUITE, "Stygian Onslaught · Coppelia & Coppelius (Duo)",
                "Stygian Form! Paired Clockwork Dancers: Coppelia's Anemo wind blades + Coppelius's Cryo Pneuma/Ousia Shield!",
                "Shatter Coppelius's Cryo Shield with Pyro/Heavy & dodge overlapping vortex rings!",
                SpecialBarKind.DUO_SYNC, false, false, 0, Element.CRYO, 320f);
        put(out, LegendType.HYDRO_TULPA, "Stygian Onslaught · Primordial Water Titan",
                "Stygian Form! Permanent Hydro aura, spawns Half-Tulpa minions (absorbs them to heal/enrage!) & Stygian Hydro Shield",
                "Hydro-immune · Destroy Half-Tulpas with Cryo/Dendro/Pyro before absorption!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 360f);
        put(out, LegendType.LEGATUS_GOLEM, "World Boss · Statue of Marble & Brass",
                "Armored Remurian Geo-Pyro centaur with thick Geo Shield, musical resonators & flaming greatsword cleaves",
                "Shatter Geo Armor Shield with Geo / Claymore / Overload to topple & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 380f);

        // Natlan (7)
        put(out, LegendType.GOLDFLAME_QUCUSAUR_TYRANT, "World Boss · Golden Flame Sovereign",
                "Enters Golden Flame aerial state with a Flame-Feather Pyro Shield & meteor dive-bombs",
                "Extinguish Flame-Feather Pyro Shield with Hydro to crash-land & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 340f);
        put(out, LegendType.GLUTTONOUS_YUMKASAUR, "World Boss · Mountain King",
                "Voracious Dendro-Pyro Saurian that swallows Flamegranates to fire molten barrages",
                "Ignite swallowed Flamegranates with Pyro to detonate inside for -300 HP & Stun!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.SECRET_SOURCE_CONFIG, "Stygian Onslaught · Configuration Device",
                "Stygian Form! Tracks Nightsoul bursts into Thermal Overdrive & deploys Accretion Pillar beams",
                "Use Nightsoul / Geo / Heavy hits to interrupt Thermal Overdrive & stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, Element.GEO, 300f);
        put(out, LegendType.TENEBROUS_PAPILLA, "Stygian Onslaught · Abyssal Mimiflora",
                "Stygian Form! Projects a 40-Hit Stygian Void Ward & mimics lethal boss strikes across the arena",
                "Fast multi-hit Elemental / Nightsoul (3×) attacks shred 40-Hit Void Ward -> Stun!",
                SpecialBarKind.VOID_WARD, false, true, 40, Element.ABYSS, 400f);
        put(out, LegendType.WAYWARD_HERMETIC_SPIRITSPEAKER, "World Boss · Painted Cryo Mystic",
                "Conjures 4 Painted Cryo Reflections & frost-ink brushwork beams under an Illusion Veil",
                "Melt Reflections with Pyro (or expose with Memento Lens) to stun!",
                SpecialBarKind.DUO_SYNC, false, false, 0, Element.CRYO, 300f);
        put(out, LegendType.LAVA_DRAGON_STATUE, "Stygian Onslaught · Molten Geohuman",
                "Stygian Form! Armored rocky form — continuous Pyro pushes Overburn Gauge to 100% to shatter its shell!",
                "Apply rapid Pyro (Burning / Pyro spam) to Overburn -> -360 HP & Stun! Avoid Hydro/Cryo!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.SECRET_SOURCE_OVERSEER, "Stygian Onslaught · Overseer Sweeper",
                "Stygian Form! Sweeper Mode builds intense Thermal Gauge with spinning cryo-beams & high RES",
                "Apply continuous Cryo hits to cool Sweeper Gauge down to 0 -> Thermal Shutdown Stun!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);

        // Nod-Krai (6)
        put(out, LegendType.RADIANT_MOONFLY, "World Boss · Lightbearing Moth",
                "Mutated lunar insect inflicting Radiant Cocoon (Bond-like drain — heal off for huge CRIT/DMG boost!)",
                "Heal off Radiant Cocoon to cleanse drain & gain +40% DMG counter window!",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(out, LegendType.KNUCKLE_DUCKLE, "Stygian Onslaught · Clink-Clank Automaton",
                "Stygian Form! Deploys Stamping Ducklings & heavy Duck-Stamp Armor that resists raw physical strikes",
                "Trigger Electro-Charged / Lunar-Charged to short-circuit Ducklings (-320 HP & Stun)!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 360f);
        put(out, LegendType.FROSTNIGHT_HERRA, "Stygian Onslaught · Gloom-Veiled Sovereign",
                "Stygian Form! Gloom Veil absorbs the dominant non-Lunar element dealt to it & becomes resistant!",
                "Lunar DMG / Ascendant Gleam bypasses Gloom Veil & shatters it (-280 HP & Stun)!",
                SpecialBarKind.ADAPTATION, false, false, 0, Element.CRYO, 340f);
        put(out, LegendType.SUPER_HEAVY_LANDROVER, "World Boss · Mechanized Fortress",
                "Heavily armored Snezhnayan/Nod-Krai assault vehicle with Cryo cannons & siege treads",
                "Apply continuous Pyro to Overheat its core -> Cooling Shutdown (-300 HP & Stun)!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, Element.CRYO, 340f);
        put(out, LegendType.WHISPERER_OF_NIGHTMARES, "Stygian Onslaught · Hidden Depths Horror",
                "Stygian Form! Wild Hunt Gray Max-HP (right-to-left Grief-Stricken) + Deep-Dark Shield + Abyssal Anglers!",
                "Ascendant Gleam / Lunar inflicts Grief-Stricken directly (90% Max-HP shred); slay Anglers to chunk shield!",
                SpecialBarKind.WILD_HUNT_GRAY_HP, true, false, 0, Element.ABYSS, 380f);
        put(out, LegendType.RADIANT_MOONGECKO, "Stygian Onslaught · Silver-Moon Reptile",
                "Stygian Form! Moon-Crystal Geo Carapace + Radiant Cocoon lunar tail whips & silver leaps",
                "Shatter Moon-Crystal Shield with Geo / Lunar-Crystallize / Heavy attacks!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 360f);

        // ==================== ALL 13 WEEKLY TROUNCE DOMAIN BOSSES (1.0 - 6.3) ====================
        put(out, LegendType.DVALIN_STORMTERROR, "Weekly Boss · Dragon of the East",
                "Tainted Anemo dragon protected by a Blood-Clot Shield, sweeping wind breaths & Caelestinum Finale rifts",
                "Shatter Anemo Shield & interrupt Caelestinum Finale to expose Dvalin!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ANEMO, 360f);
        put(out, LegendType.ANDRIUS_LUPUS_BOREAS, "Weekly Boss · Dominator of Wolves",
                "Cryo & Anemo wolf spirit alternating sweeping frost claws, howling blizzards & phantom dashes",
                "Cryo/Anemo-immune · Use Pyro Melt / Electro / Geo & dodge frost ring novas!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.TARTAGLIA_FOUL_LEGACY, "Weekly Boss · 11th Fatui Harbinger",
                "Wields Riptide Hydro blades, summons the Monoceros Caeli Whale & unleashes Foul Legacy Electro-Hydro blitzes",
                "Dodge Riptide sweeps & interrupt Foul Legacy Lightning Dive with Geo/Heavy!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(out, LegendType.AZHDAHA, "Weekly Boss · Lord of Vishaps",
                "Colossal Geo dragon cycling Pyro/Hydro/Cryo/Electro infusions with Earth-Shattering Quakes & meteors",
                "Keep a Shield active to negate Azhdaha's Elemental Mark corrosion & tremors!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, Element.GEO, 380f);
        put(out, LegendType.LA_SIGNORA, "Weekly Boss · 8th Fatui Harbinger",
                "Switches from Frost Cocoon Cryo Shield into Crimson Witch of Embers flame whips & fire tornadoes",
                "Melt her Cryo Cocoon with Pyro, then extinguish Crimson Embers with Hydro/Cryo!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.CRYO, 360f);
        put(out, LegendType.MAGATSU_RAIDEN, "Weekly Boss · Narukami no Mikoto",
                "Enters Baleful Shadowlord Electro Armor Shield unleashing spatial slashes & Final Calamity Musou no Hitotachi",
                "Break Baleful Electro Shield with Cryo / Pyro / Dendro to trigger massive Stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 400f);
        put(out, LegendType.SHOUKI_NO_KAMI, "Weekly Boss · Everlasting Lord of Arcane Wisdom",
                "Deploys multi-elemental storms, Nirvana Engine Electro Shield & Setsuna Shoumetsu mega-charge",
                "Shatter Nirvana Electro Shield with Dendro / Cryo / Pyro to interrupt Setsuna Shoumetsu!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 380f);
        put(out, LegendType.APEP_GUARDIAN, "Weekly Boss · Oasis Dendro Dragon",
                "Summons Proliferating Organisms & charges lethal Apocalypse Aftershock Dendro waves",
                "Pyro Burning / Electro Quicken shred spawns; shield or interrupt Apocalypse Aftershock!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(out, LegendType.ALL_DEVOURING_NARWHAL, "Weekly Boss · Primordial Sea Leviathan",
                "Opens Eye of the Maelstrom Void Rifts, sweeps starlit Hydro waves & summons its Dark Shadow Phantom",
                "Interrupt Dark Shadow Phantom with Heavy/Geo/Lunar for huge recoil damage!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, Element.HYDRO, 360f);
        put(out, LegendType.THE_KNAVE_ARLECCHINO, "Weekly Boss · 4th Fatui Harbinger",
                "Bloodfire Scythe combos inflict heavy Bond of Life & Balemoon Bloodfire Execute dives",
                "Heal off Bond of Life & hit with Charged/Heavy attack for Crimson Counter-Stun (-240 HP)!",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(out, LegendType.LORD_OF_ERODED_PRIMAL_FIRE, "Weekly Boss · Abyssal Pyro Sovereign",
                "Activates a 32-Hit Eroded Void Ward & unleashes obsidian flame cleaves + Primal Starfall Cataclysm",
                "Fast Elemental / Nightsoul (3×) hits shatter 32-Hit Void Ward -> massive Stun!",
                SpecialBarKind.VOID_WARD, false, true, 32, Element.ABYSS, 400f);
        put(out, LegendType.CHESS_GAME_GATE, "Weekly Boss · Ascended King & Sublimated Queen (Duo)",
                "Unresolved Chess Game Duo! King (Electro Shield + Rook Charge) & Queen (Tracking Blades + Checkmate)",
                "Trigger Freeze (Cryo + Hydro) to shut down Lethal Checkmates (-260 HP & Stun)!",
                SpecialBarKind.DUO_SYNC, false, false, 0, Element.ELECTRO, 340f);
        put(out, LegendType.HERETIC_FALSE_MOON, "Weekly Boss · 2nd Fatui Harbinger (Il Dottore)",
                "Deploys Shadow Segment Clones, False Moon Eclipse wipe charge & Inverted Lunar Heresy beams",
                "Slay Shadow Clones & counter Abyss/Photo Eclipse with Lunar / Heavy interrupts!",
                SpecialBarKind.DUO_SYNC, false, false, 0, Element.ABYSS, 380f);
    }

    private static void put(Map<LegendType, LegendProfile> out, LegendType type, String archetype,
                            String mechanicSummary, String counterTip, SpecialBarKind barKind,
                            boolean wildHuntGrayHp, boolean hitCountWard, int wardHitCount,
                            Element initialShieldElement, float initialShieldHp) {
        out.put(type, new LegendProfile(archetype, mechanicSummary, counterTip, barKind,
                wildHuntGrayHp, hitCountWard, wardHitCount, initialShieldElement, initialShieldHp));
    }
}
