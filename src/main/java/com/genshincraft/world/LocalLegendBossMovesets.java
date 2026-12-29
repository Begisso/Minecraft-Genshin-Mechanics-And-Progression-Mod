package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.world.LocalLegendManager.LegendType;
import com.genshincraft.world.LocalLegendMovesetCatalog.AttackPattern;
import com.genshincraft.world.LocalLegendMovesetCatalog.BossMove;
import com.genshincraft.world.LocalLegendMovesetCatalog.MoveSpecial;

import java.util.List;
import java.util.Map;

/**
 * Complete 4-move authentic rotating combat movesets for ALL 57 Regular World Bosses
 * (including Hypostatic Symphony forms for all 7 Hypostases & Stygian Onslaught forms where available!)
 * AND ALL 13 Weekly Trounce Bosses (228 distinct named boss attacks!).
 */
final class LocalLegendBossMovesets {
    private LocalLegendBossMovesets() {}

    static void registerAll(Map<LegendType, List<BossMove>> out) {
        // ==================== 7 HYPOSTATIC SYMPHONY (PURE HYPOSTASES) ====================
        put(out, LegendType.PURE_ANEMO_HYPOSTASIS, List.of(
                mv("Symphony Gale Clap", AttackPattern.MELEE_COMBO, Element.ANEMO, 9.5f, 8.0f, 5.4f, 2, 48, 0, MoveSpecial.NONE,
                        "Crushes nearby foes between twin overclocked Anemo wind-walls."),
                mv("Hurricane Seed Tornadoes", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ANEMO, 10.0f, 15.0f, 7.2f, 2, 58, 0, MoveSpecial.UPDRAFT_LAUNCH,
                        "Summons pulling Symphony tornadoes lifting players into the air."),
                mv("Vacuum Butterfly Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.0f, 20.0f, 3.0f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 spiraling Anemo butterfly wind-bombs across the arena."),
                mv("Pure Anemo Implosion", AttackPattern.CONCENTRIC_RING_DANCE, Element.ANEMO, 12.5f, 16.0f, 8.0f, 2, 72, 24, MoveSpecial.UPDRAFT_LAUNCH,
                        "Overclocked Symphony shockwave — inner vacuum followed by expanding gale ring!")
        ));

        put(out, LegendType.PURE_ELECTRO_HYPOSTASIS, List.of(
                mv("Rock-Paper-Scissors Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 10.0f, 7.8f, 5.2f, 3, 48, 0, MoveSpecial.NONE,
                        "Iconic 3-hit Fist, Scissor-Snap & Palm-Slam Electro Symphony combo!"),
                mv("Homing Electro Drill", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 11.0f, 17.0f, 5.4f, 1, 56, 0, MoveSpecial.NONE,
                        "Transforms into a spinning violet drill rocketing straight at you."),
                mv("Symphony Laser Cage", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 19.0f, 3.6f, 3, 62, 25, MoveSpecial.NONE,
                        "Drops Electro cage prisms trapping the ground in erupting lightning zones."),
                mv("Rotating Prism Beams", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 11.5f, 20.0f, 3.4f, 3, 68, 16, MoveSpecial.NONE,
                        "Sweeps triple overclocked Symphony Electro lasers across the battlefield!")
        ));

        put(out, LegendType.PURE_GEO_HYPOSTASIS, List.of(
                mv("Golden Hammer Smash", AttackPattern.MELEE_COMBO, Element.GEO, 10.0f, 7.5f, 5.4f, 2, 50, 0, MoveSpecial.NONE,
                        "Manifests a colossal Geo warhammer slamming twice in succession."),
                mv("Basalt Pillar Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.GEO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 rapid crystalline Geo bolts from its levitating basalt cubes."),
                mv("Resonant Basalt Quakes", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 11.0f, 18.0f, 3.8f, 3, 62, 25, MoveSpecial.NONE,
                        "Triggers 3 delayed basalt shockwave craters around the player."),
                mv("Symphony Basalt Aegis", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 11.5f, 14.0f, 7.2f, 1, 78, 0, MoveSpecial.NONE,
                        "Fortifies its 360 HP Basalt Shield & radiates heavy Symphony tremor waves!")
        ));

        put(out, LegendType.PURE_CRYO_HYPOSTASIS, List.of(
                mv("Frost Wheel Rush", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 10.5f, 17.0f, 5.4f, 1, 52, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Morphs into a jagged spinning Cryo wheel bowling over targets & freezing water."),
                mv("Homing Icicle Volley", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 9.0f, 20.0f, 2.8f, 5, 56, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Launches 5 piercing Cryo icicle spears tracking your movement."),
                mv("Sheer Cold Frostfall", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.5f, 18.0f, 3.6f, 3, 62, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Calls down 3 delayed ice-spike rings freezing the surrounding ground."),
                mv("Symphony Frostfruit Shield", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 11.0f, 14.0f, 7.0f, 1, 78, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Encases itself in its 340 HP Cryo Frostfruit Shield — melt rapidly with Pyro!")
        ));

        put(out, LegendType.PURE_PYRO_HYPOSTASIS, List.of(
                mv("Blazing Fist & Snake", AttackPattern.MELEE_COMBO, Element.PYRO, 10.0f, 7.5f, 5.2f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit flaming serpent snap, bull ram & fiery fist slam."),
                mv("Ignited Bull Charge", AttackPattern.GAP_CLOSER_LEAP, Element.PYRO, 11.0f, 16.0f, 5.6f, 1, 56, 0, MoveSpecial.NONE,
                        "Transforms into a blazing Pyro bull charging straight through defenses."),
                mv("Symphony Fireball Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.0f, 19.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Rains 3 telegraphed blazing magma pillars across the arena."),
                mv("Ignited Pyro Armor", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 11.0f, 14.0f, 7.2f, 1, 80, 0, MoveSpecial.NONE,
                        "Re-ignites its 360 HP Pyro Armor Shield — extinguish rapidly with Hydro!")
        ));

        put(out, LegendType.PURE_HYDRO_HYPOSTASIS, List.of(
                mv("Dolphin Dive Slam", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 10.0f, 16.0f, 5.6f, 1, 52, 0, MoveSpecial.NONE,
                        "Arcs overhead as shimmering Hydro dolphins crashing down in a tidal splash."),
                mv("Droplet Rain Bombardment", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.0f, 19.0f, 3.5f, 3, 60, 24, MoveSpecial.NONE,
                        "Marks 3 pressurized water-droplet zones erupting in high-speed geysers."),
                mv("Hydro Bubble Cage", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 9.0f, 19.0f, 3.2f, 4, 56, 0, MoveSpecial.NONE,
                        "Releases 4 advancing Hydro bubbles & healing ripples."),
                mv("Symphony Tidal Wave", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 12.0f, 16.0f, 7.8f, 2, 72, 24, MoveSpecial.NONE,
                        "Triggers an inner whirlpool followed by an expanding ocean wave!")
        ));

        put(out, LegendType.PURE_DENDRO_HYPOSTASIS, List.of(
                mv("Whip-Vine 3-Hit Flurry", AttackPattern.MELEE_COMBO, Element.DENDRO, 9.5f, 7.8f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit sweeping bramble whip combo applying heavy Dendro."),
                mv("Plunging Thorn Sphere", AttackPattern.GAP_CLOSER_LEAP, Element.DENDRO, 10.5f, 16.0f, 5.6f, 1, 56, 0, MoveSpecial.NONE,
                        "Morphs into a spiked thorn boulder bouncing directly onto you."),
                mv("Bouncing Dendro Bombs", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.DENDRO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Scatters 3 glowing Dendro bomb zones that explode in spore shockwaves."),
                mv("Symphony Overgrowth Ring", AttackPattern.CONCENTRIC_RING_DANCE, Element.DENDRO, 12.0f, 16.0f, 7.8f, 2, 70, 24, MoveSpecial.NONE,
                        "Erupts inner & outer thorn rings — apply Electro Quicken to purify Pith!")
        ));

        // ==================== REGULAR WORLD BOSSES (STYGIAN FORM WHERE EXISTS!) : 37 ====================
        // Mondstadt (3)
        put(out, LegendType.CRYO_REGISVINE, List.of(
                mv("Frost Headbutt Slam", AttackPattern.MELEE_COMBO, Element.CRYO, 9.5f, 7.5f, 5.2f, 2, 50, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Crushing double Cryo corolla slam freezing nearby water."),
                mv("Sweeping Frost Laser", AttackPattern.SWEEPING_BEAM, Element.CRYO, 10.5f, 20.0f, 3.2f, 3, 60, 16, MoveSpecial.FREEZE_TERRAIN,
                        "Sweeps a triple-pulse piercing Cryo beam across the arena."),
                mv("Homing Frost Seeds", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 8.5f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Fires 4 crystalline Cryo icicle seeds."),
                mv("Cryo Corolla Shield", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 10.0f, 13.0f, 6.8f, 1, 78, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Regenerates its 320 HP Cryo Corolla Shield — melt rapidly with Pyro to topple!")
        ));

        put(out, LegendType.PYRO_REGISVINE, List.of(
                mv("Blazing Headbutt Slam", AttackPattern.MELEE_COMBO, Element.PYRO, 9.5f, 7.5f, 5.2f, 2, 50, 0, MoveSpecial.NONE,
                        "Heavy double blazing corolla slam sending out flame shockwaves."),
                mv("Spinning Flame Sweep", AttackPattern.SPIN_VORTEX_ASSAULT, Element.PYRO, 10.5f, 12.0f, 6.8f, 2, 58, 0, MoveSpecial.NONE,
                        "Spins its fiery stalks in a wide scorching whirlwind."),
                mv("Homing Fire Seeds", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Launches 4 scorching Pyro ember seeds."),
                mv("Blazing Corolla Shield", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 10.5f, 13.0f, 6.8f, 1, 78, 0, MoveSpecial.NONE,
                        "Ignites its 320 HP Pyro Corolla Shield — extinguish rapidly with Hydro to topple!")
        ));

        put(out, LegendType.WATCHER_FALLEN_VIGIL, List.of(
                mv("Vigilant Astral Flurry", AttackPattern.MELEE_COMBO, Element.PHOTO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "3-hit alternating Photo & Abyss sentinel blade strikes."),
                mv("Open-Eyed Gaze Beams", AttackPattern.SWEEPING_BEAM, Element.PHOTO, 11.0f, 21.0f, 3.2f, 3, 60, 16, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Sweeps piercing twin-polarity Photo/Abyss astral beams."),
                mv("Space-Rift Collapse", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.0f, 19.0f, 3.6f, 3, 62, 25, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Marks 3 alternating Photo/Abyss rift rings that collapse violently."),
                mv("Open-Eyed Astral Ward", AttackPattern.SHIELD_AND_PULSE, Element.PHOTO, 10.5f, 14.0f, 6.8f, 1, 76, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Flips between 360 HP Photo & Abyss Wards — counter with opposite polarity!")
        ));

        // Liyue (4)
        put(out, LegendType.OCEANID_RHODEIA, List.of(
                mv("Hydro Mimic Summon Wave", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 9.0f, 14.0f, 6.4f, 1, 76, 0, MoveSpecial.SUMMON_CLONE,
                        "Conjures Hydro Mimics linked to Rhodeia's encounter + tidal splash!"),
                mv("Submerging Water Bombs", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.5f, 19.0f, 3.6f, 3, 60, 26, MoveSpecial.NONE,
                        "Marks 3 boiling water-bomb zones that explode after 1.3s."),
                mv("Loch Torrent Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 8.5f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 spiraling Hydro spirit bolts."),
                mv("Raging Ocean Whirlpool", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 12.0f, 16.0f, 7.6f, 2, 70, 24, MoveSpecial.NONE,
                        "Inner geyser surge followed by an outer sweeping ocean ring!")
        ));

        put(out, LegendType.PRIMO_GEOVISHAP, List.of(
                mv("Ancient Claw & Tail Combo", AttackPattern.MELEE_COMBO, Element.GEO, 10.0f, 7.8f, 5.4f, 3, 48, 0, MoveSpecial.NONE,
                        "Heavy 3-hit Geovishap claw swipe & crushing tail spin."),
                mv("Subterranean Burrow Slam", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 11.0f, 16.0f, 5.8f, 1, 58, 0, MoveSpecial.NONE,
                        "Lunges through shattered stone into a booming Geo eruption."),
                mv("Elemental Spine Volley", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.0f, 19.0f, 3.0f, 4, 56, 0, MoveSpecial.MELT_DUAL,
                        "Hurls 4 infused elemental crystal spikes across the battlefield."),
                mv("Primordial Shower", AttackPattern.PARRY_COUNTER_STRIKE, Element.GEO, 14.5f, 18.0f, 7.8f, 1, 86, 36, MoveSpecial.NONE,
                        "Telegraphs Primordial Shower — Block with Minecraft/Genshin Shield to reflect -260 HP & Stun!")
        ));

        put(out, LegendType.RUIN_SERPENT, List.of(
                mv("Rolling Coil Crush", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 10.5f, 16.0f, 5.8f, 1, 54, 0, MoveSpecial.NONE,
                        "Coils into an armored wheel charging across the terrain."),
                mv("Chasm Sand Vortex", AttackPattern.SPIN_VORTEX_ASSAULT, Element.GEO, 10.0f, 13.0f, 7.0f, 2, 60, 0, MoveSpecial.NONE,
                        "Burrows in circles creating a pulling quicksand vortex!"),
                mv("Oozing Concretion Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.ABYSS, 9.0f, 20.0f, 3.0f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 dark Abyssal mud orbs from the Chasm."),
                mv("Dark Mud Energy Core", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ABYSS, 14.5f, 16.0f, 8.0f, 1, 90, 54, MoveSpecial.NONE,
                        "Draws Dark Mud energy to fire an Abyssal blast — interrupt w/ Geo/Heavy/Lumenstone for 4s Stun!")
        ));

        put(out, LegendType.SOLITARY_SUANNI, List.of(
                mv("Adeptal Beast Rush", AttackPattern.MELEE_COMBO, Element.ANEMO, 9.5f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "Agile 3-hit Chenyu Vale wind-and-water claw combo."),
                mv("Spirit-Water Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 9.0f, 19.0f, 3.0f, 4, 54, 0, MoveSpecial.NONE,
                        "Launches 4 shimmering adeptal Hydro orbs."),
                mv("Freezing Gale Cyclone", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ANEMO, 10.5f, 13.0f, 6.8f, 2, 60, 0, MoveSpecial.UPDRAFT_LAUNCH,
                        "Whips up an adeptal Anemo vortex pulling & launching targets."),
                mv("Adeptal Spirit Resonance", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 12.0f, 16.0f, 7.6f, 2, 72, 24, MoveSpecial.NONE,
                        "Channels Hydro/Anemo resonance — Freeze+Shatter or Pyro/Electro Swirl triggers Stun!")
        ));

        // Inazuma (5)
        put(out, LegendType.MAGUU_KENKI, List.of(
                mv("Iaijutsu Gale Combo", AttackPattern.MELEE_COMBO, Element.ANEMO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit samurai odachi combo unleashing cutting Anemo arcs."),
                mv("Phantom Blink-Step", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 10.5f, 17.0f, 5.4f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Blinks behind your back leaving a frost phantom slash!"),
                mv("Wind Blade Waves", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.5f, 20.0f, 3.0f, 4, 56, 0, MoveSpecial.NONE,
                        "Sends 4 rapid slicing emerald wind crescents."),
                mv("Twin Mask Convergence", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 12.5f, 16.0f, 7.8f, 2, 72, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Inner Frost Mask ring followed by outer Gale Mask detonation!")
        ));

        put(out, LegendType.PERPETUAL_MECHANICAL_ARRAY, List.of(
                mv("Ruin Blade Cleave", AttackPattern.MELEE_COMBO, Element.GEO, 10.0f, 7.5f, 5.2f, 2, 50, 0, MoveSpecial.NONE,
                        "Transforms into a giant mechanical greatsword for a double sweep."),
                mv("Orbital Rocket Crash", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 11.5f, 19.0f, 4.0f, 2, 62, 28, MoveSpecial.NONE,
                        "Launches skyward as a rocket before crashing into glowing ground markers."),
                mv("Sweeping Ruin Laser", AttackPattern.SWEEPING_BEAM, Element.PHOTO, 10.5f, 21.0f, 3.2f, 3, 60, 16, MoveSpecial.NONE,
                        "Sweeps golden Ruin laser beams across the battlefield."),
                mv("Defense Mode & Sentinels", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 10.0f, 14.0f, 6.8f, 1, 82, 0, MoveSpecial.SUMMON_CLONE,
                        "Projects its Defense Barrier & deploys linked Ruin Sentinels — destroy Sentinels to weaken!")
        ));

        put(out, LegendType.THUNDER_MANIFESTATION, List.of(
                mv("Electro Wing Spin", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ELECTRO, 10.0f, 12.0f, 6.4f, 2, 54, 0, MoveSpecial.NONE,
                        "Spins forward in a crackling violet vortex."),
                mv("Lightning Wall Cage", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 11.0f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Closes 3 glowing violet lightning cages directly onto your location."),
                mv("Electro Feather Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 9.0f, 20.0f, 2.8f, 5, 54, 0, MoveSpecial.NONE,
                        "Fires 5 speeding Electro wing needles."),
                mv("Fury Lock-On Storm", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 11.5f, 20.0f, 3.4f, 3, 66, 14, MoveSpecial.NONE,
                        "Locks onto you at full Fury with relentless tracking thunder blasts!")
        ));

        put(out, LegendType.BATHYSMAL_VISHAP_HERD, List.of(
                mv("Bolteater & Rimebiter Maul", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.5f, 5.0f, 2, 48, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Paired Electro & Cryo Vishaps chain Superconduct claw strikes."),
                mv("Cleansing Shower Bolts", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 9.0f, 19.0f, 3.0f, 4, 56, 0, MoveSpecial.ENERGY_DRAIN,
                        "Fires 4 energy-draining Cleansing Shower spines (-15 Energy on hit!)."),
                mv("Frost-Thunder Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.5f, 18.0f, 3.6f, 3, 60, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Marks 3 alternating Electro & Cryo eruption rings."),
                mv("Twin Vishap Laser Convergence", AttackPattern.SIGNATURE_PHASE_FINALE, Element.ELECTRO, 12.0f, 19.0f, 6.2f, 2, 70, 18, MoveSpecial.DUO_TWIN_BEAM,
                        "Both Bolteater & Rimebiter lock beams simultaneously across their tether!")
        ));

        put(out, LegendType.GOLDEN_WOLFLORD, List.of(
                mv("Corrosion Tail Sweep", AttackPattern.MELEE_COMBO, Element.ABYSS, 10.0f, 8.0f, 5.6f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping 2-hit golden rift-tail slash inflicting Abyssal corrosion."),
                mv("Abyssal Rift Laser", AttackPattern.SWEEPING_BEAM, Element.ABYSS, 11.0f, 21.0f, 3.4f, 3, 62, 16, MoveSpecial.NONE,
                        "Sweeps a golden-violet rift beam across the entire arena."),
                mv("Rifthound Tornado Dive", AttackPattern.SPIN_VORTEX_ASSAULT, Element.GEO, 10.5f, 14.0f, 6.8f, 2, 60, 0, MoveSpecial.NONE,
                        "Swoops down in a golden Geo-Abyss tornado vortex."),
                mv("Rifthound Skull Geo Shield", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 10.5f, 14.0f, 7.2f, 1, 82, 0, MoveSpecial.NONE,
                        "Raises its 360 HP Geo Skull Shield — shatter with Geo/Heavy to ground & stun!")
        ));

        // Sumeru (6)
        put(out, LegendType.JADEPLUME_TERRORSHROOM, List.of(
                mv("Terrorshroom Peck & Charge", AttackPattern.MELEE_COMBO, Element.DENDRO, 9.5f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit fungal beak peck & tail sweep."),
                mv("Homing Spore Bolts", AttackPattern.PROJECTILE_VOLLEY, Element.DENDRO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 tracking emerald Dendro spore missiles."),
                mv("Scorched Fungal Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.DENDRO, 10.5f, 18.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Scatters 3 delayed explosive spore rings on the ground."),
                mv("Activated Rampage Burst", AttackPattern.SIGNATURE_PHASE_FINALE, Element.DENDRO, 12.5f, 15.0f, 7.8f, 2, 72, 20, MoveSpecial.NONE,
                        "Unleashes Activated Fury shockwaves — push Fury with Electro to trigger Exhausted Stun!")
        ));

        put(out, LegendType.ELECTRO_REGISVINE, List.of(
                mv("Thunder Headbutt Slam", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.5f, 5.2f, 2, 50, 0, MoveSpecial.NONE,
                        "Heavy double Electro corolla slam cracking the earth."),
                mv("Sweeping Lightning Beam", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 10.5f, 20.0f, 3.2f, 3, 60, 16, MoveSpecial.NONE,
                        "Sweeps triple violet lightning lasers across the battlefield."),
                mv("Waxing/Waning Stamen Orbs", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 11.0f, 18.0f, 3.6f, 3, 62, 24, MoveSpecial.NONE,
                        "Drops Waxing & Waning stamen zones that collide in a huge Electro blast!"),
                mv("Electro Corolla Shield", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 10.5f, 13.0f, 6.8f, 1, 78, 0, MoveSpecial.NONE,
                        "Regenerates its 320 HP Electro Corolla Shield — break with Pyro / Cryo / Dendro!")
        ));

        put(out, LegendType.ASIMON, List.of(
                mv("Primal Matrix Sweep", AttackPattern.SWEEPING_BEAM, Element.PHOTO, 10.5f, 20.0f, 3.2f, 3, 58, 14, MoveSpecial.NONE,
                        "Fires sweeping golden-violet matrix lasers."),
                mv("Construct Saw Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Launches 4 spinning Primal Construct energy blades."),
                mv("Overclocked Matrix Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PHOTO, 11.0f, 19.0f, 3.8f, 3, 62, 25, MoveSpecial.NONE,
                        "Locks 3 glowing desert matrix rings onto your path."),
                mv("Stealth Matrix Cloak", AttackPattern.STEALTH_AMBUSH, Element.ELECTRO, 11.0f, 16.0f, 7.2f, 1, 76, 20, MoveSpecial.BLINK_BEHIND,
                        "Vanishes behind invisible Primal Constructs — trigger Quicken (Dendro+Electro) to stun!")
        ));

        put(out, LegendType.AEONBLIGHT_DRAKE, List.of(
                mv("Stygian Drake Wing Slam", AttackPattern.MELEE_COMBO, Element.GEO, 10.0f, 8.0f, 5.4f, 2, 48, 0, MoveSpecial.ADAPTED_ELEMENT,
                        "Crushing 2-hit wing & tail sweep imbued with its adapted Element."),
                mv("Stygian Missile Carpet", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 11.0f, 20.0f, 3.6f, 4, 60, 24, MoveSpecial.ADAPTED_ELEMENT,
                        "Stygian carpet-bombing salvo of 4 locked-on adaptive missiles!"),
                mv("Adaptive Energy Torrent", AttackPattern.SWEEPING_BEAM, Element.GEO, 11.5f, 21.0f, 3.4f, 3, 62, 16, MoveSpecial.ADAPTED_ELEMENT,
                        "Sweeps a 3-burst elemental laser matching its absorbed resistance!"),
                mv("Aeonblight Core Overload", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 12.5f, 16.0f, 7.8f, 2, 72, 20, MoveSpecial.ADAPTED_ELEMENT,
                        "Releases massive adapted shockwaves — watch Adaptation bar & swap Elements!")
        ));

        put(out, LegendType.INIQUITOUS_BAPTIST, List.of(
                mv("Tri-Elemental Bolt Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.ABYSS, 9.5f, 20.0f, 3.0f, 4, 52, 0, MoveSpecial.OVERLOAD_DUAL,
                        "Fires rapid multi-elemental Abyssal orbs across the arena."),
                mv("Elemental Ring Explosion", AttackPattern.CONCENTRIC_RING_DANCE, Element.PYRO, 11.5f, 17.0f, 7.6f, 2, 62, 24, MoveSpecial.MELT_DUAL,
                        "Summons glowing Elemental Rings that detonate in inner & outer waves!"),
                mv("Abyssal Sermon Beam", AttackPattern.SWEEPING_BEAM, Element.ABYSS, 11.0f, 20.0f, 3.4f, 3, 60, 14, MoveSpecial.NONE,
                        "Channels triple Abyssal convergence lasers."),
                mv("Stygian Rotating Shield", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 11.0f, 14.0f, 7.0f, 1, 74, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Rotates Pyro / Cryo / Hydro Abyssal Shields — shatter each shield to stun Baptist!")
        ));

        put(out, LegendType.SETEKH_WENUT, List.of(
                mv("Sand-Burrow Lunge", AttackPattern.GAP_CLOSER_LEAP, Element.ANEMO, 10.5f, 17.0f, 5.6f, 1, 52, 0, MoveSpecial.NONE,
                        "Erupts from beneath the sand in an explosive Anemo dive."),
                mv("Wind-Blade Breath", AttackPattern.SWEEPING_BEAM, Element.ANEMO, 10.5f, 20.0f, 3.4f, 3, 60, 14, MoveSpecial.NONE,
                        "Sweeps emerald desert wind-beams across the field."),
                mv("Desert Gale Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ANEMO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.UPDRAFT_LAUNCH,
                        "Triggers 3 delayed swirling sand-vortex eruptions."),
                mv("Windbite Bullet Charge", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ANEMO, 14.0f, 18.0f, 8.2f, 1, 88, 52, MoveSpecial.NONE,
                        "Hovering Windbite Bullet charge — Swirl with Pyro/Hydro/Cryo/Electro to crash-stun!")
        ));

        // Fontaine (6)
        put(out, LegendType.EMPEROR_OF_FIRE_AND_IRON, List.of(
                mv("Molten Claw Crush", AttackPattern.MELEE_COMBO, Element.PYRO, 10.5f, 7.8f, 5.2f, 2, 48, 0, MoveSpecial.NONE,
                        "Crushing 2-hit molten armored-crab pincer slam."),
                mv("Subterranean Magma Rush", AttackPattern.GAP_CLOSER_LEAP, Element.PYRO, 11.5f, 16.0f, 5.8f, 1, 56, 0, MoveSpecial.NONE,
                        "Charges across molten fissures in a fiery eruption."),
                mv("Stygian Searing Coronation", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.5f, 19.0f, 4.0f, 3, 62, 24, MoveSpecial.NONE,
                        "Erupts 3 massive molten magma craters around your position!"),
                mv("Molten Pyro Horns Shield", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 11.0f, 14.0f, 7.4f, 1, 78, 0, MoveSpecial.NONE,
                        "Ignites its 380 HP Molten Pyro Horns — extinguish with Hydro to shatter & stun!")
        ));

        put(out, LegendType.EXPERIMENTAL_FIELD_GENERATOR, List.of(
                mv("Stygian Repulsor Slam", AttackPattern.MELEE_COMBO, Element.GEO, 10.5f, 7.8f, 5.4f, 2, 50, 0, MoveSpecial.NONE,
                        "Heavy 2-hit prototype gravity smash."),
                mv("Gravity Bomb Salvo", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 11.0f, 19.0f, 3.8f, 3, 60, 24, MoveSpecial.NONE,
                        "Drops 3 high-gravity Geo bombs with visible impact rings."),
                mv("Stygian Ousia Geo Barrier", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 10.5f, 14.0f, 6.8f, 1, 78, 0, MoveSpecial.NONE,
                        "Reinforces its 380 HP Ousia Geo Barrier — jump & Plunge Attack to shatter!"),
                mv("Stygian Triple Quake Waves", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 13.0f, 15.0f, 11.0f, 2, 72, 20, MoveSpecial.LOW_GRAVITY_SHOCK,
                        "Unleashes sweeping ground-only Stygian quake waves — jump high in Anti-Gravity Field!")
        ));

        put(out, LegendType.MILLENNIAL_PEARL_SEAHORSE, List.of(
                mv("Thunder Hoof Blitz", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 10.5f, 16.0f, 5.2f, 1, 52, 0, MoveSpecial.NONE,
                        "Gallops skyward & crashes down in a crackling Electro shockwave."),
                mv("Resonant Coral Orbs", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Deploys 3 crackling Electro coral rings that erupt in lightning."),
                mv("Fontemer Lightning Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 arcing violet Electro bolts."),
                mv("Xenomare Electro Pearl", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 11.0f, 14.0f, 7.0f, 1, 78, 0, MoveSpecial.NONE,
                        "Protects itself with its 340 HP Electro Pearl Shield — break with Pyro/Cryo/Dendro!")
        ));

        put(out, LegendType.ICEWIND_SUITE, List.of(
                mv("Clockwork Waltz Slashes", AttackPattern.MELEE_COMBO, Element.ANEMO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Coppelia & Coppelius weave synchronized Anemo-Cryo waltz slashes."),
                mv("Whirlwind Gale Crescents", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.5f, 20.0f, 3.0f, 4, 54, 0, MoveSpecial.NONE,
                        "Coppelia flings 4 slicing Anemo wind-blades across the stage."),
                mv("Frost Climax Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 11.5f, 16.0f, 7.4f, 2, 66, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Stygian dual-stage frost & gale vortex finale!"),
                mv("Coppelius Cryo Shield", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 10.5f, 14.0f, 6.8f, 1, 76, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Coppelius projects a 320 HP Cryo Shield — shatter with Pyro / Heavy hits!")
        ));

        put(out, LegendType.HYDRO_TULPA, List.of(
                mv("Hydro Hammer & Sword", AttackPattern.MELEE_COMBO, Element.HYDRO, 10.5f, 7.8f, 5.4f, 3, 48, 0, MoveSpecial.NONE,
                        "Massive 3-hit watery greatsword & warhammer slam combo."),
                mv("Piercing Hydro Lance", AttackPattern.SWEEPING_BEAM, Element.HYDRO, 11.0f, 20.0f, 3.4f, 2, 58, 14, MoveSpecial.NONE,
                        "Hurls twin high-pressure watery lances across the field."),
                mv("Half-Tulpa Absorption Wave", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 11.0f, 15.0f, 7.2f, 1, 78, 0, MoveSpecial.SUMMON_CLONE,
                        "Stygian Hydro Dome Shield + spawns Half-Tulpa minions — kill Half-Tulpas fast!"),
                mv("Primordial Tsunami Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 12.5f, 16.0f, 8.0f, 2, 70, 24, MoveSpecial.NONE,
                        "Inner tidal eruption followed by a massive outer Stygian wave!")
        ));

        put(out, LegendType.LEGATUS_GOLEM, List.of(
                mv("Flaming Greatsword Combo", AttackPattern.MELEE_COMBO, Element.PYRO, 10.5f, 7.8f, 5.2f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit sweeping Remurian greatsword combo trailing magma sparks."),
                mv("Centaur Stampede Dash", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 11.0f, 16.0f, 5.6f, 1, 56, 0, MoveSpecial.NONE,
                        "Charges across the battlefield leaving molten Geo shockwaves."),
                mv("Resonator Magma Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.0f, 18.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Musical Resonators detonate 3 fiery Geo pillars beneath your feet."),
                mv("Marble & Brass Geo Armor", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 11.0f, 14.0f, 7.2f, 1, 80, 0, MoveSpecial.NONE,
                        "Restores its 380 HP Geo Armor Shield — shatter with Geo/Claymore/Overload!")
        ));

        // Natlan (7)
        put(out, LegendType.GOLDFLAME_QUCUSAUR_TYRANT, List.of(
                mv("Golden Talon Slash", AttackPattern.MELEE_COMBO, Element.PYRO, 10.0f, 7.5f, 5.0f, 2, 48, 0, MoveSpecial.NONE,
                        "Blazing 2-hit aerial talon & wing strike."),
                mv("Goldflame Feather Volley", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.5f, 20.0f, 2.8f, 5, 54, 0, MoveSpecial.NONE,
                        "Rains 5 blazing golden Pyro feathers from above."),
                mv("Golden Meteor Dive-Bomb", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.5f, 19.0f, 4.0f, 3, 62, 24, MoveSpecial.NONE,
                        "Marks 3 blazing meteor landing rings across the arena."),
                mv("Flame-Feather Pyro Shield", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 11.0f, 14.0f, 7.2f, 1, 78, 0, MoveSpecial.NONE,
                        "Activates its 340 HP Golden Flame Shield — extinguish with Hydro to ground & stun!")
        ));

        put(out, LegendType.GLUTTONOUS_YUMKASAUR, List.of(
                mv("Mountain King Tail Spin", AttackPattern.SPIN_VORTEX_ASSAULT, Element.DENDRO, 10.5f, 11.0f, 6.6f, 2, 54, 0, MoveSpecial.NONE,
                        "Massive spinning tail sweep knocking back nearby targets."),
                mv("Belly-Flop Crater Slam", AttackPattern.GAP_CLOSER_LEAP, Element.DENDRO, 11.5f, 15.0f, 6.0f, 1, 58, 0, MoveSpecial.NONE,
                        "Leaps high & crashes belly-first in a Dendro shockwave."),
                mv("Flamegranate Spit Barrage", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.0f, 19.0f, 3.8f, 3, 60, 24, MoveSpecial.NONE,
                        "Spits 3 volatile Flamegranates — ignite boss with Pyro to detonate inside (-300 HP & Stun)!"),
                mv("Gluttonous Frenzy Beam", AttackPattern.SWEEPING_BEAM, Element.PYRO, 12.0f, 19.0f, 3.6f, 2, 68, 16, MoveSpecial.NONE,
                        "Blasts twin superheated Flamegranate beams across the arena!")
        ));

        put(out, LegendType.SECRET_SOURCE_CONFIG, List.of(
                mv("Spinning Laser Saw", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ELECTRO, 10.5f, 12.0f, 6.6f, 2, 54, 0, MoveSpecial.NONE,
                        "Advances rapidly while spinning dual Phlogiston laser blades."),
                mv("Accretion Pillar Beams", AttackPattern.SWEEPING_BEAM, Element.GEO, 11.0f, 21.0f, 3.2f, 3, 60, 14, MoveSpecial.NONE,
                        "Fires triple golden Secret Source beams from Accretion Pillars."),
                mv("Phlogiston Mortar Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 11.0f, 19.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Drops 3 glowing golden-violet Phlogiston blast rings."),
                mv("Stygian Thermal Overdrive", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ELECTRO, 14.5f, 18.0f, 8.2f, 1, 88, 52, MoveSpecial.NONE,
                        "Charges a massive Stygian Overdrive laser — interrupt with Geo/Heavy/Nightsoul for 4s Stun!")
        ));

        put(out, LegendType.TENEBROUS_PAPILLA, List.of(
                mv("Mimicked Boss Cleaves", AttackPattern.MELEE_COMBO, Element.ABYSS, 10.5f, 8.0f, 5.4f, 3, 48, 0, MoveSpecial.NONE,
                        "Shapeshifts into mimic boss claws & swords for a 3-hit Abyssal flurry."),
                mv("Abyssal Vine Thorns", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.5f, 19.0f, 3.8f, 3, 60, 24, MoveSpecial.NONE,
                        "Erupts 3 dark violet Abyssal thorn rings beneath your feet."),
                mv("Stygian Mimic Beam", AttackPattern.SWEEPING_BEAM, Element.ABYSS, 11.5f, 21.0f, 3.4f, 3, 62, 14, MoveSpecial.NONE,
                        "Fires triple abyss-tainted mimic lasers across the arena."),
                mv("40-Hit Stygian Void Ward", AttackPattern.SHIELD_AND_PULSE, Element.ABYSS, 11.5f, 15.0f, 7.6f, 1, 86, 0, MoveSpecial.NONE,
                        "Projects its 40-Hit Stygian Void Ward — fast Elemental / Nightsoul (3×) hits shatter it!")
        ));

        put(out, LegendType.WAYWARD_HERMETIC_SPIRITSPEAKER, List.of(
                mv("Frost Brushstroke Slash", AttackPattern.MELEE_COMBO, Element.CRYO, 9.5f, 7.5f, 4.8f, 2, 48, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Sweeping 2-hit painted Cryo ink-slash."),
                mv("Painted Ink Beams", AttackPattern.SWEEPING_BEAM, Element.CRYO, 10.5f, 20.0f, 3.2f, 3, 58, 14, MoveSpecial.FREEZE_TERRAIN,
                        "Fires triple luminous frost-ink beams across the ground."),
                mv("Spirit Ink Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.5f, 18.0f, 3.6f, 3, 60, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Paints 3 freezing Cryo calligraphy rings that burst with frost."),
                mv("Illusion Reflections Veil", AttackPattern.STEALTH_AMBUSH, Element.CRYO, 10.5f, 15.0f, 6.8f, 1, 78, 18, MoveSpecial.SUMMON_CLONE,
                        "Vanishes behind Painted Cryo Clones — Pyro / Memento Lens breaks clones & stuns!")
        ));

        put(out, LegendType.LAVA_DRAGON_STATUE, List.of(
                mv("Geohuman Stone Smash", AttackPattern.MELEE_COMBO, Element.GEO, 10.5f, 7.8f, 5.4f, 3, 48, 0, MoveSpecial.NONE,
                        "Heavy 3-hit volcanic rock-fist combo."),
                mv("Molten Dragon Rush", AttackPattern.GAP_CLOSER_LEAP, Element.PYRO, 11.5f, 16.0f, 5.8f, 1, 56, 0, MoveSpecial.NONE,
                        "Lunges forward in blazing lava armor slamming the earth."),
                mv("Volcanic Magma Fissures", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 11.5f, 19.0f, 3.8f, 3, 60, 24, MoveSpecial.NONE,
                        "Splits the earth with 3 glowing lava vents erupting in magma!"),
                mv("Stygian Overburn Eruption", AttackPattern.CONCENTRIC_RING_DANCE, Element.PYRO, 12.5f, 16.0f, 8.0f, 2, 70, 24, MoveSpecial.NONE,
                        "Push its Overburn Gauge to 100% with continuous Pyro to shatter its shell (-360 HP & Stun)!")
        ));

        put(out, LegendType.SECRET_SOURCE_OVERSEER, List.of(
                mv("Cryo Sweeper Beam", AttackPattern.SWEEPING_BEAM, Element.CRYO, 11.0f, 21.0f, 3.4f, 3, 56, 14, MoveSpecial.FREEZE_TERRAIN,
                        "Sweeps rapid spinning cryo-thermal laser rays across the arena!"),
                mv("Thermal Spin Assault", AttackPattern.SPIN_VORTEX_ASSAULT, Element.CRYO, 10.5f, 13.0f, 6.8f, 2, 58, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Spins rapidly emitting freezing shockwaves — cool Sweeper Gauge with continuous Cryo!"),
                mv("Cryo Barrage Missiles", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 9.5f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Fires 4 locked-on frost-core missiles."),
                mv("Stygian Sweeper Overdrive", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 12.5f, 16.0f, 8.0f, 2, 70, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Twin freezing Sweeper rings — hit with rapid Cryo to cool to 0% & trigger Shutdown Stun!")
        ));

        // Nod-Krai (6)
        put(out, LegendType.RADIANT_MOONFLY, List.of(
                mv("Lunar Wing Sweep", AttackPattern.MELEE_COMBO, Element.DENDRO, 9.5f, 7.5f, 5.0f, 2, 48, 0, MoveSpecial.BOND_OF_LIFE,
                        "Luminous wing strikes inflicting Radiant Cocoon (Bond of Life drain)."),
                mv("Spore-Flame Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Scatters 3 glowing Pyro-Dendro moon-dust rings across the arena."),
                mv("Lightbearing Scale Volley", AttackPattern.PROJECTILE_VOLLEY, Element.DENDRO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.BOND_OF_LIFE,
                        "Fires 4 iridescent lunar scales applying Cocoon."),
                mv("Moonfly Radiant Dive", AttackPattern.SIGNATURE_PHASE_FINALE, Element.PYRO, 12.0f, 14.0f, 6.6f, 1, 72, 22, MoveSpecial.BOND_EXECUTE,
                        "Swoops down with a Radiant Cocoon Execute — heal off Cocoon first to counter safely!")
        ));

        put(out, LegendType.KNUCKLE_DUCKLE, List.of(
                mv("Stamping Piston Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "3-hit spring-loaded mechanical duck-fist slam combo."),
                mv("Clink-Clank Rocket Punch", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 11.0f, 16.0f, 5.4f, 1, 56, 0, MoveSpecial.NONE,
                        "Fires forward with jet-powered metal fists!"),
                mv("Stamping Duckling Mines", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Deploys 3 explosive Stamping Ducklings — Electro-Charged/Lunar-Charged short-circuits (-320 HP & Stun)!"),
                mv("Stygian Duck-Stamp Armor", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 11.0f, 14.0f, 7.0f, 1, 78, 0, MoveSpecial.SUMMON_CLONE,
                        "Raises its 360 HP Duck-Stamp Shield & summons Stamping Ducklings!")
        ));

        put(out, LegendType.FROSTNIGHT_HERRA, List.of(
                mv("Frostnight Scythe Flurry", AttackPattern.MELEE_COMBO, Element.CRYO, 10.0f, 7.8f, 5.2f, 3, 48, 0, MoveSpecial.ADAPTED_ELEMENT,
                        "3-hit chilling Cryo/infused crescent slashes."),
                mv("Gloom-Veil Frost Beams", AttackPattern.SWEEPING_BEAM, Element.CRYO, 11.0f, 20.0f, 3.4f, 3, 60, 14, MoveSpecial.ADAPTED_ELEMENT,
                        "Sweeps triple gloom-infused beams matching its absorbed element."),
                mv("Permafrost Rift Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.0f, 19.0f, 3.6f, 3, 62, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Marks 3 freezing Abyss-Cryo rings that shatter the ground."),
                mv("Stygian Gloom Veil", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 11.5f, 15.0f, 7.4f, 1, 80, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Projects its 340 HP Gloom Veil — Lunar DMG bypasses absorption & shatters Veil (-280 HP & Stun)!")
        ));

        put(out, LegendType.SUPER_HEAVY_LANDROVER, List.of(
                mv("Siege Tread Ram", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 11.0f, 16.0f, 5.8f, 1, 54, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Armored mechanized vehicle barrels straight through fortifications."),
                mv("Heavy Cryo Artillery", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 11.5f, 20.0f, 4.0f, 3, 62, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Bombards 3 target circles with freezing heavy cannon shells."),
                mv("Twin Turret Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.5f, 21.0f, 3.0f, 4, 54, 0, MoveSpecial.NONE,
                        "Unloads 4 rapid armor-piercing incendiary rounds."),
                mv("Cryo-Cooled Fortress Hull", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 11.0f, 14.0f, 7.2f, 1, 80, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Activates Cryo-cooled armor — continuous Pyro overheats core for Cooling Shutdown (-300 HP & Stun)!")
        ));

        put(out, LegendType.WHISPERER_OF_NIGHTMARES, List.of(
                mv("Abyssal Nightmare Tendrils", AttackPattern.MELEE_COMBO, Element.ABYSS, 10.5f, 8.0f, 5.4f, 3, 48, 0, MoveSpecial.NONE,
                        "Lashing 3-hit deep-dark abyssal horror strikes."),
                mv("Nightmare Blink-Rend", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 11.5f, 18.0f, 5.4f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Phases behind you through dark mist for a vicious rending slash."),
                mv("Deep-Dark Collapse Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.5f, 19.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Opens 3 abyssal nightmare rifts beneath your feet."),
                mv("Stygian Deep-Dark Shield", AttackPattern.SHIELD_AND_PULSE, Element.ABYSS, 11.5f, 15.0f, 7.6f, 1, 82, 0, MoveSpecial.SUMMON_CLONE,
                        "Projects its 380 HP Deep-Dark Shield & summons Abyssal Anglers (Wild Hunt Gray HP + Lunar 3× shred!)")
        ));

        put(out, LegendType.RADIANT_MOONGECKO, List.of(
                mv("Silver-Moon Tail Whip", AttackPattern.MELEE_COMBO, Element.GEO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.BOND_OF_LIFE,
                        "Agile 3-hit lunar crystal tail combo applying Radiant Cocoon."),
                mv("Moonlight Pounce", AttackPattern.GAP_CLOSER_LEAP, Element.PHOTO, 11.0f, 17.0f, 5.4f, 1, 54, 0, MoveSpecial.NONE,
                        "Leaps in a silver arc crashing down in radiant Geo shards."),
                mv("Lunar Crystal Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 11.0f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.NONE,
                        "Raises 3 glowing silver-moon crystal spires under your feet."),
                mv("Stygian Moon-Crystal Armor", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 11.0f, 14.0f, 7.0f, 1, 78, 0, MoveSpecial.NONE,
                        "Layers its 360 HP Moon-Crystal Shield — shatter with Geo / Lunar-Crystallize / Heavy!")
        ));

        // ==================== ALL 13 WEEKLY TROUNCE DOMAIN BOSSES (1.0 - 6.3) ====================
        put(out, LegendType.DVALIN_STORMTERROR, List.of(
                mv("Stormterror Dragon Bite", AttackPattern.MELEE_COMBO, Element.ANEMO, 10.5f, 8.5f, 5.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping dragon claw & gale bite across the platform."),
                mv("Anemo Breath Sweep", AttackPattern.SWEEPING_BEAM, Element.ANEMO, 11.5f, 22.0f, 3.8f, 3, 62, 16, MoveSpecial.NONE,
                        "Sweeps a roaring torrent of Anemo dragonfire across the arena."),
                mv("Caelestinum Finale Termini", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ANEMO, 12.5f, 20.0f, 4.2f, 3, 66, 26, MoveSpecial.UPDRAFT_LAUNCH,
                        "Cracks the ground in 3 massive Anemo rift zones — ride updrafts to evade!"),
                mv("Tainted Blood-Clot Shield", AttackPattern.SHIELD_AND_PULSE, Element.ANEMO, 11.0f, 15.0f, 7.6f, 1, 80, 0, MoveSpecial.NONE,
                        "Shields its dragon scales (360 HP) — break Shield to collapse Dvalin stunned!")
        ));

        put(out, LegendType.ANDRIUS_LUPUS_BOREAS, List.of(
                mv("Boreas Claw & Tail Sweep", AttackPattern.MELEE_COMBO, Element.CRYO, 10.5f, 8.2f, 5.6f, 3, 48, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Relentless 3-hit freezing wolf-claw & sweeping tail combo."),
                mv("Phantom Wolf Rush", AttackPattern.GAP_CLOSER_LEAP, Element.ANEMO, 11.5f, 18.0f, 5.8f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Blinks across the arena as a howling wolf spirit before pouncing!"),
                mv("Ice-Wind Blade Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.5f, 20.0f, 3.2f, 4, 54, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Sends 4 cutting Cryo-Anemo shockwave crescents."),
                mv("Howling Boreas Blizzard", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 13.0f, 17.0f, 8.4f, 2, 72, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Unleashes twin Frost & Gale tempest rings freezing all water!")
        ));

        put(out, LegendType.TARTAGLIA_FOUL_LEGACY, List.of(
                mv("Riptide Hydro Blade Flurry", AttackPattern.MELEE_COMBO, Element.HYDRO, 10.5f, 7.5f, 5.0f, 3, 46, 0, MoveSpecial.NONE,
                        "Blistering 3-hit dual Hydro-dagger & polearm combo."),
                mv("Foul Legacy Blink-Slash", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 11.5f, 18.0f, 5.2f, 1, 54, 0, MoveSpecial.BLINK_BEHIND,
                        "Teleports behind you in violet Delusion lightning for a devastating cleave!"),
                mv("Monoceros Caeli Whale Crash", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 13.0f, 20.0f, 4.8f, 2, 66, 28, MoveSpecial.NONE,
                        "Summons the colossal celestial Hydro Whale crashing onto glowing ground rings!"),
                mv("Foul Legacy Lightning Dive", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ELECTRO, 15.0f, 18.0f, 8.0f, 1, 88, 48, MoveSpecial.NONE,
                        "Charges a sky-splitting Electro-Hydro spear dive — interrupt w/ Geo/Heavy for 4s Stun!")
        ));

        put(out, LegendType.AZHDAHA, List.of(
                mv("Earth-Shaking Stomp Combo", AttackPattern.MELEE_COMBO, Element.GEO, 11.0f, 8.5f, 6.2f, 3, 50, 0, MoveSpecial.MELT_DUAL,
                        "Colossal 3-hit Vishap King stomp sending seismic shockwaves."),
                mv("Elemental Meteor Shower", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 12.0f, 20.0f, 4.2f, 4, 64, 26, MoveSpecial.MELT_DUAL,
                        "Rains 4 massive Pyro & Cryo infused meteors across the arena!"),
                mv("Geo-Elemental Breath Sweep", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 11.5f, 21.0f, 3.8f, 3, 62, 16, MoveSpecial.GEO_ELECTRO_DUAL,
                        "Sweeps infused draconic breath beams — keep a Shield up!"),
                mv("Lord of Vishaps Quake", AttackPattern.CONCENTRIC_RING_DANCE, Element.GEO, 13.5f, 18.0f, 9.0f, 2, 74, 24, MoveSpecial.NONE,
                        "Inner earth-shatter followed by a colossal outer tectonic ring!")
        ));

        put(out, LegendType.LA_SIGNORA, List.of(
                mv("Crimson Flame Whip", AttackPattern.MELEE_COMBO, Element.PYRO, 10.5f, 8.0f, 5.2f, 3, 48, 0, MoveSpecial.MELT_DUAL,
                        "3-hit lashing Crimson Witch fire-whip & ice-lance combo."),
                mv("Hellfire Moth Tornado", AttackPattern.SPIN_VORTEX_ASSAULT, Element.PYRO, 11.5f, 14.0f, 7.2f, 2, 60, 0, MoveSpecial.NONE,
                        "Transforms into a blazing crimson fire vortex sweeping the hall!"),
                mv("Frost & Ember Meteors", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 11.5f, 19.0f, 3.8f, 3, 62, 24, MoveSpecial.MELT_DUAL,
                        "Marks 3 alternating Sheer Cold & Blazing Heat eruption rings."),
                mv("Frost Cocoon Shield", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 11.5f, 15.0f, 7.4f, 1, 80, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Encases herself in her 360 HP Frost Cocoon — melt rapidly with Pyro!")
        ));

        put(out, LegendType.MAGATSU_RAIDEN, List.of(
                mv("Spatial Tachi Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 11.0f, 8.0f, 5.4f, 3, 46, 0, MoveSpecial.NONE,
                        "Lightning-fast 3-hit space-rending katana flurry."),
                mv("Electro Eye Storm Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.ELECTRO, 12.0f, 17.0f, 8.0f, 2, 64, 24, MoveSpecial.NONE,
                        "Deploys the Baleful Eye unleashing inner & outer lightning shockwaves!"),
                mv("Musou Spatial Slash Beams", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 12.0f, 22.0f, 3.6f, 3, 62, 14, MoveSpecial.NONE,
                        "Rends space itself with triple violet Electro crescent beams."),
                mv("Baleful Shadowlord Shield", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 12.0f, 15.0f, 7.6f, 1, 82, 0, MoveSpecial.NONE,
                        "Activates her 400 HP Baleful Shadowlord Armor — shatter with Cryo/Pyro/Dendro to stun!")
        ));

        put(out, LegendType.SHOUKI_NO_KAMI, List.of(
                mv("Arcane Multi-Elemental Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 10.0f, 21.0f, 3.2f, 5, 54, 0, MoveSpecial.OVERLOAD_DUAL,
                        "Fires 5 elemental arcane cannons (Pyro, Electro, Cryo, Hydro)."),
                mv("Nirvana Laser Sweep", AttackPattern.SWEEPING_BEAM, Element.ELECTRO, 12.0f, 22.0f, 3.8f, 3, 62, 16, MoveSpecial.NONE,
                        "Sweeps massive violet plasma beams from the Everlasting Lord's arms."),
                mv("Setsuna Shoumetsu Charge", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ELECTRO, 16.0f, 20.0f, 9.0f, 1, 92, 56, MoveSpecial.NONE,
                        "Channels the catastrophic Setsuna Shoumetsu spirit bomb — interrupt with Dendro/Cryo/Pyro/Heavy!"),
                mv("Nirvana Engine Shield", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 11.5f, 15.0f, 7.6f, 1, 82, 0, MoveSpecial.NONE,
                        "Projects its 380 HP Nirvana Electro Shield — shatter with Dendro/Cryo/Pyro!")
        ));

        put(out, LegendType.APEP_GUARDIAN, List.of(
                mv("Oasis Dendro Tail Sweep", AttackPattern.MELEE_COMBO, Element.DENDRO, 10.5f, 8.2f, 5.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping emerald Dendro dragon-tail strikes."),
                mv("Proliferating Spore Storm", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.DENDRO, 11.5f, 20.0f, 3.8f, 4, 62, 24, MoveSpecial.NONE,
                        "Rains 4 bursting Dendro spore rings across the Oasis."),
                mv("Oasis Spawn Surge", AttackPattern.SHIELD_AND_PULSE, Element.DENDRO, 10.5f, 15.0f, 7.0f, 1, 80, 0, MoveSpecial.SUMMON_CLONE,
                        "Summons Proliferating Organism spawns & unleashes an emerald wave!"),
                mv("Apocalypse Aftershock", AttackPattern.INTERRUPTIBLE_CHARGE, Element.DENDRO, 15.5f, 19.0f, 9.2f, 1, 92, 54, MoveSpecial.NONE,
                        "Channels lethal Apocalypse Aftershock — interrupt with Pyro/Electro/Heavy or shield up!")
        ));

        put(out, LegendType.ALL_DEVOURING_NARWHAL, List.of(
                mv("Starlit Sea Breach", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 11.5f, 18.0f, 6.2f, 1, 56, 0, MoveSpecial.NONE,
                        "Leaps through a cosmic Hydro portal crashing onto the battlefield!"),
                mv("Primordial Star Rain", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.5f, 20.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Rains 3 cosmic Abyss-Hydro starlight impact rings."),
                mv("Eye of the Maelstrom", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ABYSS, 11.5f, 15.0f, 7.6f, 2, 64, 0, MoveSpecial.NONE,
                        "Opens a pulling cosmic Void Rift swirling Hydro & Abyss waves."),
                mv("Dark Shadow Phantom Charge", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ABYSS, 15.0f, 18.0f, 8.2f, 1, 90, 52, MoveSpecial.NONE,
                        "Dark Shadow Knight charges a devastating slash — interrupt w/ Heavy/Geo/Lunar for massive Stun!")
        ));

        put(out, LegendType.THE_KNAVE_ARLECCHINO, List.of(
                mv("Crimson Scythe Flurry", AttackPattern.MELEE_COMBO, Element.PYRO, 11.0f, 7.8f, 5.2f, 3, 46, 0, MoveSpecial.BOND_OF_LIFE,
                        "3-hit Bloodfire scythe blitz inflicting heavy Bond of Life (+25%)."),
                mv("Balemoon Blink-Cleave", AttackPattern.GAP_CLOSER_LEAP, Element.PYRO, 11.5f, 18.0f, 5.4f, 1, 54, 0, MoveSpecial.BLINK_BEHIND,
                        "Vanishes into crimson embers & slices from behind!"),
                mv("Cinder Feather Beams", AttackPattern.SWEEPING_BEAM, Element.PYRO, 11.5f, 21.0f, 3.4f, 3, 60, 14, MoveSpecial.BOND_OF_LIFE,
                        "Sweeps triple blood-crimson Balemoon beams inflicting Bond of Life."),
                mv("Balemoon Bloodfire Dive", AttackPattern.SIGNATURE_PHASE_FINALE, Element.PYRO, 13.0f, 16.0f, 7.8f, 1, 74, 22, MoveSpecial.BOND_EXECUTE,
                        "Lethal Balemoon Execute — heal off Bond of Life & land a Charged/Heavy Counter-Stun (-240 HP)!")
        ));

        put(out, LegendType.LORD_OF_ERODED_PRIMAL_FIRE, List.of(
                mv("Obsidian Flame Cleaves", AttackPattern.MELEE_COMBO, Element.PYRO, 11.5f, 8.2f, 5.8f, 3, 48, 0, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Colossal 3-hit Eroded Pyro-Abyssal greatsword sweeps."),
                mv("Primal Starfall Cataclysm", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 12.5f, 20.0f, 4.2f, 4, 64, 25, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Calls down 4 devastating Eroded Pyro-Abyss meteors!"),
                mv("Abyssal Breath Torrent", AttackPattern.SWEEPING_BEAM, Element.ABYSS, 12.0f, 22.0f, 3.8f, 3, 62, 16, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Sweeps a blazing corrupted violet-crimson breath across the arena."),
                mv("32-Hit Eroded Void Ward", AttackPattern.SHIELD_AND_PULSE, Element.ABYSS, 12.0f, 16.0f, 8.0f, 1, 86, 0, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Activates its 32-Hit Eroded Void Ward — fast Elemental / Nightsoul (3×) hits shatter it!")
        ));

        put(out, LegendType.CHESS_GAME_GATE, List.of(
                mv("Royal Blade & Rook Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 10.5f, 7.8f, 5.2f, 3, 48, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Ascended King & Sublimated Queen chain twin Electro-Hydro sword & lance strikes."),
                mv("Illuminated Board Squares", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 11.5f, 19.0f, 3.8f, 3, 60, 24, MoveSpecial.NONE,
                        "Illuminates 3 deadly chessboard squares that erupt after 1.2s!"),
                mv("King Rook Shield Charge", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 11.0f, 15.0f, 7.0f, 1, 76, 0, MoveSpecial.DUO_TWIN_CHARGE,
                        "King raises his 340 HP Electro Shield & charges across the board!"),
                mv("Lethal Checkmate Finale", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 13.0f, 17.0f, 8.2f, 2, 72, 24, MoveSpecial.NONE,
                        "Queen & King execute Checkmate rings — trigger Freeze (Cryo+Hydro) to shut down (-260 HP & Stun)!")
        ));

        put(out, LegendType.HERETIC_FALSE_MOON, List.of(
                mv("Heresy Scalpel Flurry", AttackPattern.MELEE_COMBO, Element.ABYSS, 11.0f, 7.8f, 5.2f, 3, 48, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "3-hit alternating Photo & Abyssal false-moon blade strikes."),
                mv("Lunar Heresy Convergence", AttackPattern.SWEEPING_BEAM, Element.PHOTO, 12.0f, 22.0f, 3.6f, 3, 60, 14, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Sweeps inverted triple False Moon astral laser beams."),
                mv("Shadow Segment Clones", AttackPattern.STEALTH_AMBUSH, Element.ABYSS, 11.5f, 16.0f, 7.0f, 1, 78, 18, MoveSpecial.SUMMON_CLONE,
                        "Deploys Dottore Shadow Segment Clones — slay Clones or Memento Lens to expose!"),
                mv("False Moon Eclipse", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ABYSS, 16.0f, 20.0f, 9.2f, 1, 92, 54, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Channels the lethal False Moon Eclipse — interrupt w/ Lunar / Heavy / Geo or take cover behind Shields!")
        ));
    }

    private static BossMove mv(String name, AttackPattern pattern, Element el, float dmg, float range, float radius,
                               int count, int cd, int telegraph, MoveSpecial special, String desc) {
        return new BossMove(name, pattern, el, dmg, range, radius, count, cd, telegraph, special, desc);
    }

    private static void put(Map<LegendType, List<BossMove>> out, LegendType type, List<BossMove> moves) {
        out.put(type, List.copyOf(moves));
    }
}
