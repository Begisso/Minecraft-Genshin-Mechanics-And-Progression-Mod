package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.world.LocalLegendManager.LegendType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Complete 4-move authentic rotating combat moveset catalog for ALL 50 Genshin Impact Local Legends
 * (200 distinct named boss attacks across Fontaine, Liyue, Natlan, Nod-Krai, Mondstadt & Temple of Space!).
 *
 * Every Local Legend rotates intelligently across its 4 moves based on distance, cooldowns, and phase state
 * (close-range combo, gap-closer / ranged volley, delayed ground-telegraph AoE hazard, and signature ultimate/mechanic)
 * instead of repeating a single attack!
 */
public final class LocalLegendMovesetCatalog {

    public enum AttackPattern {
        /** Multi-hit close-range elemental slash / slam combo (2-3 staggered strikes). */
        MELEE_COMBO,
        /** High-speed leap / blink gap-closer into heavy impact shockwave. */
        GAP_CLOSER_LEAP,
        /** Spawns 1-3 visible ground telegraph rings that fill up (~1.2s) and erupt! */
        GROUND_TELEGRAPH_ERUPTION,
        /** Delayed two-stage concentric ring dance (inner ring -> outer ring eruption!). */
        CONCENTRIC_RING_DANCE,
        /** Sweeping / multi-burst directional elemental beam volley. */
        SWEEPING_BEAM,
        /** Staggered 3-5 projectile fan / flask / bubble / bullet volley. */
        PROJECTILE_VOLLEY,
        /** Advancing elemental whirlwind / pull vortex shred. */
        SPIN_VORTEX_ASSAULT,
        /** Golden Parry Counter window — blocking with Shield deflects for huge DMG & Stun! */
        PARRY_COUNTER_STRIKE,
        /** Interruptible ~2.5s charge telegraph — hit with Geo / Heavy / Overload to stun 4s! */
        INTERRUPTIBLE_CHARGE,
        /** Stealth cloak / sonar ring / shadow clone ambush & rear blink strike. */
        STEALTH_AMBUSH,
        /** Raises / refreshes Elemental Shield, Hit-Count Shell, Void Ward, or Orbiting Orbs + radial pulse. */
        SHIELD_AND_PULSE,
        /** Boss's signature enraged / trial / duo / Wild Hunt phase mechanic attack! */
        SIGNATURE_PHASE_FINALE
    }

    /** Optional special rider flags applied by specific authentic boss attacks. */
    public enum MoveSpecial {
        NONE,
        BOND_OF_LIFE,        // Yseut / Deianeira Bond of Life infliction (+25..35%)
        BOND_EXECUTE,        // Yseut / Deianeira Hunt-Down Execute (bonus lethal DMG if player has Bond of Life!)
        ENERGY_DRAIN,        // Cineas Cleansing Shower (-15 Burst Energy; refunded on shield break!)
        FREEZE_TERRAIN,      // Cryo terrain/water freeze (Sidorenko, Sappho, Rilai, Hiljetta, Churldric, Chizhang)
        LOW_GRAVITY_SHOCK,   // Field Generator ground shockwave (dodgeable by jumping in Anti-Gravity field!)
        UPDRAFT_LAUNCH,      // Tupayo / Churldric Anemo updraft levitation launch
        OVERLOAD_DUAL,       // Liam Pyro + Electro dual flask Overload blast
        MELT_DUAL,           // Rilai / Chizhang Pyro + Cryo dual Melt strike
        ABYSS_PYRO_DUAL,     // Tenochtzitoc Mare Jivari Pyro + Abyss strike
        GEO_ELECTRO_DUAL,    // Infinitesimal Geo + Electro seismic tremor
        WAYOB_CURSE_STACK,   // Ichcahuipilli +1 Curse stack (drains HP, +25% player DMG/stack up to +150%!)
        SOLIDARITY_TRIAL,    // Potapo healing solidarity check (stay >=70% HP -> +45% DMG & Spirit Smite!)
        DUO_TWIN_CHARGE,     // Battlegoat & Ironclaw simultaneous collision-bait charge
        DUO_TWIN_BEAM,       // Fairy Knight Twins / Swords of the Gorge simultaneous twin beams/slashes
        SUMMON_CLONE,        // Balachko Shadow Clone / Sigurd Mourning Echo / Crab Tsar Mirror Crab
        ADAPTED_ELEMENT,     // Bronzelock uses its currently adapted element
        ALTERNATE_PHOTO_ABYSS, // Maha Vasudevayaputra flips between Photo & Abyss
        BLINK_BEHIND,        // Shadow/Abyss blink behind target before striking (Balachko, Sigurd, Homesick Wolf, Raskolnikov)
        MOURNING_BELL        // Sigurd acoustic bell shockwave + Mourning Echo summon
    }

    public record BossMove(
            String name,
            AttackPattern pattern,
            Element element,
            float damage,
            float range,
            float radius,
            int hitsOrCount,
            int cooldownTicks,
            int telegraphTicks,
            MoveSpecial special,
            String shortDesc
    ) {}

    private static final Map<LegendType, List<BossMove>> MOVESETS = new EnumMap<>(LegendType.class);

    static {
        // ==================== FONTAINE (4.0 - 4.6) : 17 LOCAL LEGENDS ====================

        put(LegendType.VIVIANNE, List.of(
                mv("Tidal Whip Combo", AttackPattern.MELEE_COMBO, Element.HYDRO, 8.5f, 7.5f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping 2-hit Hydro water-whip cleave that knocks back close targets."),
                mv("Surging Water Geysers", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.0f, 18.0f, 3.4f, 3, 62, 26, MoveSpecial.NONE,
                        "Marks 3 glowing Hydro geyser rings under your feet that erupt after 1.3s."),
                mv("Hydro Cannon Sweep", AttackPattern.SWEEPING_BEAM, Element.HYDRO, 9.5f, 19.0f, 3.0f, 3, 64, 14, MoveSpecial.NONE,
                        "Fires a 3-pulse sweeping high-pressure Hydro beam across the arena."),
                mv("Hydro Rage Torrent", AttackPattern.SIGNATURE_PHASE_FINALE, Element.HYDRO, 13.0f, 16.0f, 8.2f, 2, 74, 24, MoveSpecial.NONE,
                        "Charges Hydro Rage into a massive tidal vortex slam & radial torrent shockwave.")
        ));

        put(LegendType.NINIANNE, List.of(
                mv("Lashing Wave Slashes", AttackPattern.MELEE_COMBO, Element.HYDRO, 8.5f, 7.5f, 4.6f, 2, 50, 0, MoveSpecial.NONE,
                        "Rapid double water-blade sweeps from Ninianne and active Hydro copies."),
                mv("Boiling Lake Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 9.5f, 18.0f, 3.2f, 3, 60, 26, MoveSpecial.NONE,
                        "Summons 3 erupting lake-water pillars around the player with clear ground rings."),
                mv("Aqua Barrage Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 8.0f, 20.0f, 2.8f, 4, 58, 0, MoveSpecial.NONE,
                        "Launches a 4-orb Hydro burst volley chasing kiting targets."),
                mv("Abyssal Lake Whirlpool", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 12.0f, 16.0f, 6.8f, 2, 72, 24, MoveSpecial.NONE,
                        "Triggers an inner lake eruption followed by an expanding outer tidal ring.")
        ));

        put(LegendType.IRON_VISCOUNT, List.of(
                mv("Armored Pincer Crush", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 6.5f, 4.4f, 2, 52, 0, MoveSpecial.NONE,
                        "Heavy 2-hit armored crab pincer slam with Geo impact waves."),
                mv("Carapace Bull Rush", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 10.5f, 15.0f, 5.2f, 1, 62, 0, MoveSpecial.NONE,
                        "Tucks into its iron shell and rockets across the arena with a Geo shockwave."),
                mv("Geo Carapace Aegis", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 9.0f, 11.0f, 5.8f, 1, 74, 0, MoveSpecial.NONE,
                        "Refreshes its 280 HP Geo Carapace Shield with a radial seismic pulse."),
                mv("Deflectable Shell Blast", AttackPattern.PARRY_COUNTER_STRIKE, Element.GEO, 12.0f, 17.0f, 4.2f, 1, 76, 26, MoveSpecial.NONE,
                        "Telegraphs a golden Shell Cannon shot — block with Shield to reflect -220 HP & Stun!")
        ));

        put(LegendType.OCEAN_CIRCUIT_JUDGE, List.of(
                mv("Tidal Pincer Cleave", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.0f, 6.8f, 4.6f, 2, 52, 0, MoveSpecial.NONE,
                        "Double Hydro-infused pincer slashes sending splash ripples outward."),
                mv("Abyssal Bubble Mortar", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 9.5f, 18.0f, 3.6f, 2, 60, 26, MoveSpecial.NONE,
                        "Lobs 2 heavy pressurized water bombs with glowing ground impact zones."),
                mv("Hydro Jet Rush", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 10.0f, 15.0f, 5.4f, 1, 62, 0, MoveSpecial.NONE,
                        "Propels forward on hydro jets into a crushing tide slam."),
                mv("Sternshield Hydro Aegis", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 10.5f, 13.0f, 6.6f, 1, 76, 0, MoveSpecial.NONE,
                        "Projects its 280 HP Hydro Aegis dome & unleashes an expanding ocean shockwave.")
        ));

        put(LegendType.DOBHARCU, List.of(
                mv("Acoustic Tail Whip", AttackPattern.MELEE_COMBO, Element.HYDRO, 8.5f, 7.0f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Fast 2-hit aquatic lunge and tail slam."),
                mv("Resonant Sonar Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 9.5f, 15.0f, 7.2f, 2, 64, 24, MoveSpecial.NONE,
                        "Emits pulsing inner then outer acoustic Hydro shockwave rings."),
                mv("Sonic Water Bolts", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 8.0f, 19.0f, 2.8f, 4, 58, 0, MoveSpecial.NONE,
                        "Fires 4 rapid sonic water pulses tracking the player."),
                mv("Sonar Stealth Ambush", AttackPattern.STEALTH_AMBUSH, Element.HYDRO, 10.5f, 15.0f, 7.8f, 1, 74, 20, MoveSpecial.BLINK_BEHIND,
                        "Enters invisible Sonar Stealth while pulsing acoustic waves — hit with Reactions to expose!")
        ));

        put(LegendType.FADING_VETERAN, List.of(
                mv("Deep-Sea Body Slam", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 9.5f, 14.0f, 5.4f, 1, 56, 0, MoveSpecial.NONE,
                        "Surging leap slam splashing Hydro aura across nearby ground."),
                mv("Echoing Sonar Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 9.5f, 18.0f, 3.5f, 3, 62, 26, MoveSpecial.NONE,
                        "Marks 3 acoustic eruption spots on the ground that detonate in Hydro waves."),
                mv("Acoustic Beam Pulse", AttackPattern.SWEEPING_BEAM, Element.HYDRO, 9.0f, 18.0f, 3.0f, 2, 60, 12, MoveSpecial.NONE,
                        "Fires paired piercing acoustic water beams."),
                mv("Phantom Sonar Cloak", AttackPattern.STEALTH_AMBUSH, Element.HYDRO, 10.5f, 14.0f, 8.2f, 1, 74, 20, MoveSpecial.BLINK_BEHIND,
                        "Vanishes into deep-sea acoustic cloak and ambushes unless shattered by Reactions/Memento Lens.")
        ));

        put(LegendType.FAIRY_KNIGHT_TWINS, List.of(
                mv("Radiant Wing Slash", AttackPattern.MELEE_COMBO, Element.PHOTO, 8.5f, 7.5f, 4.8f, 2, 48, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Both Angelica & Medoro execute synchronized Photo wing slashes."),
                mv("Prismatic Ray Volley", AttackPattern.PROJECTILE_VOLLEY, Element.PHOTO, 8.5f, 20.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 dazzling Photo-Hydro light bolts in a sweeping arc."),
                mv("Starlight Pillar Dance", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PHOTO, 10.0f, 18.0f, 3.4f, 3, 62, 26, MoveSpecial.NONE,
                        "Calls down 3 telegraphed radiant Photo pillars across the arena."),
                mv("Twin Convergence Beam", AttackPattern.SIGNATURE_PHASE_FINALE, Element.PHOTO, 11.5f, 19.0f, 5.8f, 2, 70, 20, MoveSpecial.DUO_TWIN_BEAM,
                        "Tethered twins fire converging Photo-Hydro beams — trigger Reactions during convergence to stun!")
        ));

        put(LegendType.SWORDS_OF_THE_GORGE, List.of(
                mv("Cross-Tide Blade Combo", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.0f, 7.5f, 4.8f, 3, 50, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Cortana & Murgleis perform a rapid 3-hit Hydro cross-slash."),
                mv("Razor Water Crescents", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 8.5f, 20.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Launches 4 piercing crescent water blades along the ground."),
                mv("Vortex Gorge Dash", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 10.0f, 16.0f, 5.2f, 1, 58, 0, MoveSpecial.DUO_TWIN_BEAM,
                        "Both twins surge through the player along their glowing Hydro tether."),
                mv("Twin Blade Convergence", AttackPattern.SIGNATURE_PHASE_FINALE, Element.HYDRO, 11.5f, 17.0f, 6.0f, 2, 70, 20, MoveSpecial.DUO_TWIN_BEAM,
                        "Synchronized twin water-blade convergence — break with Cryo / Dendro / Electro!")
        ));

        put(LegendType.LUACHRA, List.of(
                mv("Plasma Tail Whip", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.0f, 7.5f, 4.6f, 2, 48, 0, MoveSpecial.NONE,
                        "High-voltage 2-hit plasma whip slashes."),
                mv("Violet Lightning Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.0f, 19.0f, 3.4f, 3, 60, 25, MoveSpecial.NONE,
                        "Calls down 3 telegraphed violet lightning strikes around the player."),
                mv("Arcing Plasma Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 8.5f, 20.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 speeding violet plasma orbs that apply Electro."),
                mv("Brilliant Surge Charge", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ELECTRO, 14.0f, 16.0f, 7.4f, 1, 95, 50, MoveSpecial.NONE,
                        "Charges a lethal violet plasma surge dome — interrupt with Geo / Heavy / Overload for 4s Stun!")
        ));

        put(LegendType.YSEUT, List.of(
                mv("Frost Rapier Flurry", AttackPattern.MELEE_COMBO, Element.CRYO, 8.5f, 7.0f, 4.4f, 3, 48, 0, MoveSpecial.BOND_OF_LIFE,
                        "3-hit Cryo Operative rapier blitz inflicting Bond of Life (+25%)."),
                mv("Glacial Phantom Dash", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 9.5f, 15.0f, 4.8f, 1, 56, 0, MoveSpecial.BOND_OF_LIFE,
                        "Blink-rushes forward in a trail of frost spikes inflicting Bond of Life."),
                mv("Hoarfrost Execution Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.0f, 17.0f, 3.4f, 3, 62, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Summons 3 freezing Cryo spike rings that chill terrain & water."),
                mv("Crimson Hunt-Down Execute", AttackPattern.SIGNATURE_PHASE_FINALE, Element.CRYO, 11.5f, 12.0f, 6.0f, 1, 74, 22, MoveSpecial.BOND_EXECUTE,
                        "Lethal Operative Execute cleave — deals massive bonus DMG if Bond of Life is not healed off!")
        ));

        put(LegendType.FIELD_GENERATOR, List.of(
                mv("Ousia Repulsor Smash", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 7.5f, 5.2f, 2, 54, 0, MoveSpecial.NONE,
                        "Heavy 2-hit mechanical gravity slam sending Geo shockwaves."),
                mv("Gravity Mortar Salvo", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.5f, 19.0f, 3.8f, 3, 62, 26, MoveSpecial.NONE,
                        "Bombards 3 glowing Geo target zones with falling gravity shells."),
                mv("Ousia Geo Barrier", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 9.5f, 12.0f, 6.2f, 1, 78, 0, MoveSpecial.NONE,
                        "Projects its thick 360 HP Ousia Geo Barrier — use Anti-Gravity Plunge Attacks to shatter!"),
                mv("Anti-Gravity Quake Waves", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 12.5f, 14.0f, 10.5f, 2, 74, 22, MoveSpecial.LOW_GRAVITY_SHOCK,
                        "Unleashes twin ground-hugging Geo quake waves — jump high in the Anti-Gravity Field to dodge!")
        ));

        put(LegendType.ROCKY_AVILDSEN, List.of(
                mv("Pugilist Jab-Cross-Uppercut", AttackPattern.MELEE_COMBO, Element.GEO, 9.0f, 6.8f, 4.4f, 3, 46, 0, MoveSpecial.NONE,
                        "Relentless 3-hit boxing combo launching enemies on the final uppercut."),
                mv("Dirt & Boulder Hurl", AttackPattern.PROJECTILE_VOLLEY, Element.GEO, 8.5f, 18.0f, 2.8f, 3, 54, 0, MoveSpecial.NONE,
                        "Hurls 3 rapid high-velocity Geo boulders at mid-range targets."),
                mv("Leaping Elbow Drop", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 10.5f, 15.0f, 5.4f, 1, 58, 0, MoveSpecial.NONE,
                        "Vaults skyward and crashes down with a heavy Geo crater impact."),
                mv("Pugilist Fury Seismic Combo", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 13.5f, 10.0f, 7.6f, 2, 72, 22, MoveSpecial.NONE,
                        "Unleashes full Pugilist Fury into an explosive double Geo seismic dash & ground pound!")
        ));

        put(LegendType.LIAM, List.of(
                mv("Incendiary Pyro Flask", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 8.5f, 19.0f, 3.2f, 3, 48, 0, MoveSpecial.NONE,
                        "Hurls 3 rapid flaming Pyro chemical flasks igniting the area."),
                mv("Voltaic Electro Flask", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 8.5f, 19.0f, 3.2f, 3, 50, 0, MoveSpecial.NONE,
                        "Hurls 3 crackling Electro chemical flasks setting up Overload."),
                mv("Ballistic Carpet Bomb", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.0f, 20.0f, 3.6f, 3, 60, 24, MoveSpecial.OVERLOAD_DUAL,
                        "Drops 3 crimson/violet chemical zones that erupt in simultaneous Overload blasts!"),
                mv("Overloaded Barrage Finale", AttackPattern.SIGNATURE_PHASE_FINALE, Element.PYRO, 11.5f, 18.0f, 5.6f, 2, 66, 18, MoveSpecial.OVERLOAD_DUAL,
                        "Unleashes twin Pyro + Electro mega-flasks triggering massive Overload knockback.")
        ));

        put(LegendType.DEIANEIRA, List.of(
                mv("Gale Operative Slash", AttackPattern.MELEE_COMBO, Element.ANEMO, 8.5f, 7.0f, 4.6f, 3, 48, 0, MoveSpecial.BOND_OF_LIFE,
                        "3-hit Anemo blade blitz inflicting Bond of Life (+25%)."),
                mv("Cyclone Vacuum Pull", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ANEMO, 9.0f, 11.0f, 6.4f, 2, 58, 0, MoveSpecial.NONE,
                        "Spins into a pulling Anemo vortex dragging targets inward."),
                mv("Wind Blade Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 8.5f, 19.0f, 2.8f, 4, 56, 0, MoveSpecial.BOND_OF_LIFE,
                        "Fires 4 slicing Anemo wind crescents at range."),
                mv("Snezhevna Wind Execute", AttackPattern.SIGNATURE_PHASE_FINALE, Element.ANEMO, 11.5f, 12.0f, 6.2f, 1, 74, 22, MoveSpecial.BOND_EXECUTE,
                        "Lethal Anemo Execute dash — deals massive bonus DMG if Bond of Life remains uncleansed!")
        ));

        put(LegendType.CHASSANION, List.of(
                mv("Tidal Tentacle Lash", AttackPattern.MELEE_COMBO, Element.HYDRO, 8.5f, 7.2f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping 2-hit Hydro tentacle whip."),
                mv("Orbiting Bubble Volley", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 9.0f, 19.0f, 3.2f, 4, 56, 0, MoveSpecial.NONE,
                        "Launches 4 drifting Hydro Bubble Bombs — pop with Electro/Cryo/Dendro for bonus burst!"),
                mv("Abyssal Bubble Minefield", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.0f, 17.0f, 3.5f, 3, 62, 26, MoveSpecial.NONE,
                        "Places 3 pressurized bubble rings that detonate in crushing Hydro waves."),
                mv("Crushing Tidal Pulse", AttackPattern.CONCENTRIC_RING_DANCE, Element.HYDRO, 11.5f, 15.0f, 7.0f, 2, 70, 24, MoveSpecial.NONE,
                        "Sends out an inner bubble burst followed by a wide outer tidal ring.")
        ));

        put(LegendType.MAGEBLADE_CORROUGE, List.of(
                mv("Duelist 3-Slash Combo", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.5f, 7.0f, 4.5f, 3, 46, 0, MoveSpecial.NONE,
                        "Relentless 3-hit Hydro saber flurry."),
                mv("Phantom Hydro Lunge", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 10.5f, 16.0f, 4.8f, 1, 54, 0, MoveSpecial.NONE,
                        "Hyper-fast water-blade dash cutting across the battlefield."),
                mv("Whirling Blade Vortex", AttackPattern.SPIN_VORTEX_ASSAULT, Element.HYDRO, 10.0f, 10.0f, 5.8f, 2, 60, 0, MoveSpecial.NONE,
                        "Advancing spinning Hydro blade cyclone shredding close foes."),
                mv("Hydro Ward Counter-Stance", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 10.0f, 11.0f, 5.8f, 1, 74, 0, MoveSpecial.NONE,
                        "Raises its 260 HP Hydro Ward barrier & counters with a surging wave — break with Cryo/Dendro!")
        ));

        put(LegendType.CINEAS, List.of(
                mv("Vishap Tail Slam", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.5f, 7.5f, 5.0f, 2, 50, 0, MoveSpecial.NONE,
                        "Heavy 2-hit Bathysmal Vishap claw & tail sweep."),
                mv("Hydro Spine Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 8.5f, 19.0f, 2.8f, 4, 56, 0, MoveSpecial.ENERGY_DRAIN,
                        "Fires 4 energy-sapping Hydro coral spines."),
                mv("Coral Aegis Roar", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 9.5f, 12.0f, 6.2f, 1, 76, 0, MoveSpecial.NONE,
                        "Projects its 320 HP Hydro Coral Shield — shatter it to stun & refund +30 Energy!"),
                mv("Cleansing Shower Beam", AttackPattern.SWEEPING_BEAM, Element.HYDRO, 11.0f, 18.0f, 3.6f, 3, 70, 18, MoveSpecial.ENERGY_DRAIN,
                        "Sweeping Cleansing Shower beam that drains Burst Energy on hit!")
        ));

        // ==================== LIYUE / CHENYU VALE (4.4) : 1 DUO LEGEND ====================

        put(LegendType.CHIZHANG_RULERS, List.of(
                mv("Vishap Claw & Roll Combo", AttackPattern.MELEE_COMBO, Element.PYRO, 9.0f, 7.5f, 4.8f, 2, 50, 0, MoveSpecial.MELT_DUAL,
                        "Yiji (Pyro) & Tianyu (Cryo) chain twin melee slams applying Pyro & Cryo."),
                mv("Pyro-Cryo Spine Volley", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 8.5f, 19.0f, 3.0f, 4, 56, 0, MoveSpecial.MELT_DUAL,
                        "Fires alternating searing Pyro & freezing Cryo spines across the field."),
                mv("Dual Elemental Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.0f, 18.0f, 3.6f, 3, 62, 26, MoveSpecial.MELT_DUAL,
                        "Marks 3 alternating Pyro & Cryo ground eruption rings triggering Melt."),
                mv("Sovereign Melt Convergence", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 11.5f, 14.0f, 6.8f, 2, 70, 20, MoveSpecial.MELT_DUAL,
                        "Synchronized Pyro+Cryo shockwave burst — defeat both close together or interrupt Twin Revival!")
        ));

        // ==================== NATLAN 5.0 (DUELIST: SERIES I) : 12 LOCAL LEGENDS ====================

        put(LegendType.VASILY, List.of(
                mv("Pyroslinger Triple Shot", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.0f, 20.0f, 2.8f, 3, 50, 0, MoveSpecial.NONE,
                        "Fires 3 high-caliber flaming Pyro rifle rounds in rapid succession."),
                mv("Incendiary Mortar Shells", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.0f, 20.0f, 3.5f, 3, 62, 24, MoveSpecial.NONE,
                        "Marks 3 blazing Pyro mortar zones that detonate after a short delay."),
                mv("Scorching Sniper Beam", AttackPattern.SWEEPING_BEAM, Element.PYRO, 11.0f, 22.0f, 2.6f, 2, 64, 16, MoveSpecial.NONE,
                        "Locks on and blasts a piercing superheated Pyro sniper beam."),
                mv("Pyro Armor Ignition", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 9.5f, 11.0f, 5.8f, 1, 78, 0, MoveSpecial.NONE,
                        "Ignites his 300 HP Pyro Armor Shield — break rapidly with Hydro!")
        ));

        put(LegendType.SIDORENKO, List.of(
                mv("Cryo Spray Sweep", AttackPattern.SWEEPING_BEAM, Element.CRYO, 9.0f, 15.0f, 3.6f, 3, 54, 12, MoveSpecial.FREEZE_TERRAIN,
                        "Sweeping Cryogunner frost stream that freezes terrain & water."),
                mv("Permafrost Bombs", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.0f, 18.0f, 3.6f, 3, 62, 25, MoveSpecial.FREEZE_TERRAIN,
                        "Drops 3 freezing Cryo canisters with visible frost eruption rings."),
                mv("Glacial Charge Bash", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 10.0f, 13.0f, 5.2f, 1, 58, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Heavy legionnaire lunge slamming frozen ground in front of him."),
                mv("Cryo Armor Fortress", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 9.5f, 11.0f, 6.2f, 1, 78, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Projects his 300 HP Cryo Armor Shield & freezing shockwave — melt rapidly with Pyro!")
        ));

        put(LegendType.NOMOKONOV, List.of(
                mv("Electrohammer 3-Hit Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.2f, 5.0f, 3, 48, 0, MoveSpecial.NONE,
                        "Heavy 3-swing sweeping Electrohammer combo."),
                mv("Thunder Leap Smash", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 11.0f, 16.0f, 5.8f, 1, 56, 0, MoveSpecial.NONE,
                        "Leaps across the arena and crashes down in a crackling lightning crater."),
                mv("Lightning Fissure Strikes", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.0f, 17.0f, 3.5f, 3, 62, 24, MoveSpecial.NONE,
                        "Slams the ground to trigger 3 delayed lightning eruptions toward you."),
                mv("Electro Armor Overcharge", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 10.0f, 11.0f, 6.0f, 1, 78, 0, MoveSpecial.NONE,
                        "Charges his 300 HP Electro Armor Shield — shatter rapidly with Cryo / Pyro / Dendro!")
        ));

        put(LegendType.COCIJO, List.of(
                mv("Thunderhide Bite & Tail", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.2f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Ferocious horned lunge and electrified tail slam."),
                mv("Spinning Thunder Shell", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ELECTRO, 10.5f, 14.0f, 6.2f, 2, 58, 0, MoveSpecial.NONE,
                        "Retracts into its shell and spins rapidly toward you in an Electro whirlwind!"),
                mv("Sky-Fall Lightning Bolts", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 19.0f, 3.4f, 3, 62, 24, MoveSpecial.NONE,
                        "Calls down 3 tracking purple lightning bolts with ground warning rings."),
                mv("34-Hit Reflection Shell", AttackPattern.SHIELD_AND_PULSE, Element.ELECTRO, 9.5f, 10.0f, 6.5f, 1, 95, 0, MoveSpecial.NONE,
                        "Raises its 34-Hit Electro Reflection Shell that zaps attackers on every hit — break with rapid Cryo/Pyro/Dendro!")
        ));

        put(LegendType.SAPPHO, List.of(
                mv("Frost Chord Wave", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 8.5f, 19.0f, 3.0f, 4, 50, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Strums 4 razor-sharp Cryo musical notes flying across the arena."),
                mv("Crescendo Frost Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 10.0f, 15.0f, 7.2f, 2, 62, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Weaves an inner then outer freezing Cryo melody ring over land & water."),
                mv("Rime Glissando Dash", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 9.5f, 14.0f, 5.2f, 1, 56, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Glides across a sheet of frost into a sweeping Cryo cleave."),
                mv("Symphony of Frozen Waves", AttackPattern.SIGNATURE_PHASE_FINALE, Element.CRYO, 12.5f, 14.0f, 9.0f, 2, 72, 24, MoveSpecial.FREEZE_TERRAIN,
                        "Unleashes 100% Frost Crescendo in a massive freezing wave — Pyro/Melt resets Crescendo!")
        ));

        put(LegendType.BALACHKO, List.of(
                mv("Pyro Dagger Flurry", AttackPattern.MELEE_COMBO, Element.PYRO, 9.5f, 7.0f, 4.4f, 3, 46, 0, MoveSpecial.NONE,
                        "Blistering 3-hit Pyro Shadowblade dagger combo."),
                mv("Throwing Flame Knives", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.0f, 19.0f, 2.6f, 5, 54, 0, MoveSpecial.NONE,
                        "Fans 5 flaming throwing daggers across a wide arc."),
                mv("Blazing Blink-Strike", AttackPattern.GAP_CLOSER_LEAP, Element.PYRO, 10.5f, 16.0f, 4.8f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Blinks behind your back in a swirl of embers for a fiery backstab cleave!"),
                mv("Shadow Cloak & Clones", AttackPattern.STEALTH_AMBUSH, Element.PYRO, 10.0f, 14.0f, 5.6f, 1, 82, 18, MoveSpecial.SUMMON_CLONE,
                        "Vanishes into Shadow Cloak & spawns tethered Shadow Clones — slay Clones or use Memento Lens to stun!")
        ));

        put(LegendType.HE_NEVER_DIES, List.of(
                mv("Iron-Head Gore Combo", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 6.8f, 4.6f, 2, 48, 0, MoveSpecial.NONE,
                        "Stubborn 2-hit headbutt and stomp slam."),
                mv("Tumbling Boulder Roll", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 10.5f, 15.0f, 5.4f, 1, 56, 0, MoveSpecial.NONE,
                        "High-speed rolling tackle bowling through targets."),
                mv("Seismic Stomp Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.5f, 16.0f, 3.6f, 3, 62, 24, MoveSpecial.NONE,
                        "Stomps 3 delayed Geo rock-spike rings under the player."),
                mv("Invincible Mega-Tackle", AttackPattern.INTERRUPTIBLE_CHARGE, Element.GEO, 15.0f, 18.0f, 7.4f, 1, 95, 60, MoveSpecial.NONE,
                        "Telegraphs a lethal Mega-Tackle across the arena — interrupt with Geo / Heavy / Overload / Plunge for 4s Stun!")
        ));

        put(LegendType.CIHUACOATL, List.of(
                mv("Chimeric Vine Slashes", AttackPattern.MELEE_COMBO, Element.DENDRO, 9.0f, 7.2f, 4.6f, 2, 48, 0, MoveSpecial.NONE,
                        "Whip-fast 2-hit Dendro bone-blade combo."),
                mv("Toxic Spore Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.DENDRO, 10.0f, 18.0f, 3.6f, 3, 60, 25, MoveSpecial.NONE,
                        "Drops 3 poisonous Dendro spore zones that burst in toxic clouds."),
                mv("Yumkasaur Grapple Leap", AttackPattern.GAP_CLOSER_LEAP, Element.DENDRO, 10.0f, 17.0f, 5.4f, 1, 56, 0, MoveSpecial.NONE,
                        "Grapple-swings overhead and slams down with a Dendro burst."),
                mv("Suspended Grapple Barrage", AttackPattern.INTERRUPTIBLE_CHARGE, Element.DENDRO, 13.0f, 16.0f, 6.8f, 1, 86, 42, MoveSpecial.NONE,
                        "Suspends herself on Dendro tethers to rain spore blasts — Burn with Pyro to ground & stun!")
        ));

        put(LegendType.TLATZACUILOTL, List.of(
                mv("Obsidian Cleaver Combo", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 7.0f, 4.8f, 3, 48, 0, MoveSpecial.NONE,
                        "Heavy 3-hit Nightsoul obsidian axe slashes."),
                mv("Resonant Dash-Cut", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 11.0f, 16.0f, 5.2f, 1, 56, 0, MoveSpecial.NONE,
                        "High-speed Nightsoul dash cleave leaving glowing golden fissures."),
                mv("Obsidian Spire Eruption", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.5f, 17.0f, 3.5f, 3, 62, 24, MoveSpecial.NONE,
                        "Raises 3 telegraphed obsidian Geo spires beneath the player."),
                mv("Obsidian Geo Shield", AttackPattern.SHIELD_AND_PULSE, Element.GEO, 10.0f, 12.0f, 6.2f, 1, 80, 0, MoveSpecial.NONE,
                        "Layers a 340 HP Obsidian Geo Shield with a resonant quake — smash with Geo/Blunt!")
        ));

        put(LegendType.ICHCAHUIPILLI, List.of(
                mv("Abyssal Wayob Lash", AttackPattern.MELEE_COMBO, Element.ABYSS, 9.0f, 7.5f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping 2-hit Abyssal spirit wave."),
                mv("Night-Realm Void Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.ABYSS, 8.5f, 19.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 dark violet Wayob orbs applying Abyss aura."),
                mv("Cursed Totem Eruptions", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 10.0f, 18.0f, 3.5f, 3, 62, 25, MoveSpecial.NONE,
                        "Summons 3 glowing Abyssal ground runes that erupt after 1.25s."),
                mv("Trial of Wayob Curse", AttackPattern.SIGNATURE_PHASE_FINALE, Element.ABYSS, 4.0f, 16.0f, 8.0f, 1, 78, 18, MoveSpecial.WAYOB_CURSE_STACK,
                        "Inflicts Wayob Curse stacks: drains HP while boosting YOUR DMG +25%/stack (up to +150%)!")
        ));

        put(LegendType.CHIMALLI, List.of(
                mv("Flowing Tide Swipe", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.0f, 7.2f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Graceful 2-hit flowing Hydro strike."),
                mv("Surging Hydro Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.HYDRO, 9.0f, 19.0f, 3.2f, 4, 56, 0, MoveSpecial.NONE,
                        "Launches 4 Hydro Absorb Orbs — Freeze/Cryo hits shatter orbs for -120 bonus DMG!"),
                mv("Tidal Wave Geysers", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.0f, 18.0f, 3.5f, 3, 62, 25, MoveSpecial.NONE,
                        "Erupts 3 delayed water columns beneath your feet."),
                mv("Hydro Ward & Orb Surge", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 9.5f, 13.0f, 6.2f, 1, 76, 0, MoveSpecial.NONE,
                        "Projects its 300 HP Hydro Ward & orbiting Hydro Orbs with a tidal shockwave.")
        ));

        put(LegendType.ATLATL, List.of(
                mv("Stonefist Combo", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 7.0f, 4.6f, 2, 48, 0, MoveSpecial.NONE,
                        "2-hit seismic Wayob fist combo."),
                mv("Tectonic Shockwave Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.5f, 18.0f, 3.6f, 3, 60, 25, MoveSpecial.NONE,
                        "Triggers 3 delayed golden earth-pillar eruptions."),
                mv("Wayob Seismic Dash", AttackPattern.GAP_CLOSER_LEAP, Element.GEO, 10.5f, 15.0f, 5.4f, 1, 58, 0, MoveSpecial.NONE,
                        "Lunges through the earth into a golden shockwave slam."),
                mv("Parry-Trial Earth Slam", AttackPattern.PARRY_COUNTER_STRIKE, Element.GEO, 13.5f, 14.0f, 7.2f, 1, 84, 42, MoveSpecial.NONE,
                        "Telegraphs a golden Parry Window Earth Slam — Block with Shield or interrupt w/ Geo/Heavy for huge Parry Counter!")
        ));

        // ==================== NATLAN 5.2 (DUELIST: SERIES II) : 6 LOCAL LEGENDS ====================

        put(LegendType.RILAI, List.of(
                mv("Frost-Flame Pirouette", AttackPattern.MELEE_COMBO, Element.CRYO, 9.0f, 7.5f, 4.8f, 2, 48, 0, MoveSpecial.MELT_DUAL,
                        "Spinning Cryo + Pyro blade dance applying both elements."),
                mv("Fusion Star Meteors", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.5f, 19.0f, 3.5f, 3, 58, 24, MoveSpecial.MELT_DUAL,
                        "Calls down 3 delayed Cryo+Pyro star rings triggering Melt!"),
                mv("Starlight Ribbon Volley", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 8.5f, 19.0f, 2.8f, 4, 54, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Fires 4 shimmering Cryo-Pyro dance orbs across the arena."),
                mv("Fusion Nova Concentric Dance", AttackPattern.CONCENTRIC_RING_DANCE, Element.CRYO, 12.5f, 16.0f, 7.4f, 2, 70, 24, MoveSpecial.MELT_DUAL,
                        "Weaves an inner Cryo ring followed by a scorching outer Pyro Melt explosion!")
        ));

        put(LegendType.FALLEN_DAWNSTAR, List.of(
                mv("Obsidian Wing Swipe", AttackPattern.MELEE_COMBO, Element.ABYSS, 9.0f, 7.5f, 5.0f, 2, 48, 0, MoveSpecial.NONE,
                        "Swooping 2-hit night-wing cleave."),
                mv("Night-Storm Feather Barrage", AttackPattern.PROJECTILE_VOLLEY, Element.CRYO, 9.0f, 20.0f, 2.8f, 5, 56, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Fires a 5-projectile fan of freezing Abyssal frost plumes."),
                mv("Diving Eclipse Strike", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 11.0f, 17.0f, 5.8f, 1, 60, 0, MoveSpecial.NONE,
                        "Swoops from above into a dark Abyssal-Cryo crater blast."),
                mv("Abyssal Cryo-Storm Shield", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 10.0f, 13.0f, 6.4f, 1, 78, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Projects its 320 HP Abyssal Frost Shield — melt rapidly with Pyro to ground & stun!")
        ));

        put(LegendType.POTAPO, List.of(
                mv("Spirit Ripple Combo", AttackPattern.MELEE_COMBO, Element.HYDRO, 8.5f, 7.2f, 4.6f, 2, 50, 0, MoveSpecial.NONE,
                        "Sweeping 2-hit Hydro spirit strike."),
                mv("Cleansing Tide Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 9.5f, 18.0f, 3.5f, 3, 60, 25, MoveSpecial.NONE,
                        "Marks 3 hydro spirit rings that erupt in towering water columns."),
                mv("Spirit Wave Beams", AttackPattern.SWEEPING_BEAM, Element.HYDRO, 9.0f, 18.0f, 3.0f, 2, 60, 14, MoveSpecial.NONE,
                        "Sweeps paired luminous Hydro spirit beams."),
                mv("Trial of Solidarity", AttackPattern.SIGNATURE_PHASE_FINALE, Element.HYDRO, 4.5f, 16.0f, 7.5f, 1, 76, 18, MoveSpecial.SOLIDARITY_TRIAL,
                        "Drains HP while charging Solidarity if you stay >=70% HP -> +45% DMG & 450 HP Spirit Smite!")
        ));

        put(LegendType.TUPAYO, List.of(
                mv("Sky-Gale Slash Combo", AttackPattern.MELEE_COMBO, Element.ANEMO, 8.5f, 7.2f, 4.8f, 2, 48, 0, MoveSpecial.NONE,
                        "Swift 2-hit wind-blade slashes."),
                mv("Soaring Wind Lances", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.0f, 20.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Hurls 4 piercing emerald wind spears at range."),
                mv("Tempest Vortex Pull", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ANEMO, 9.5f, 12.0f, 6.8f, 2, 62, 0, MoveSpecial.UPDRAFT_LAUNCH,
                        "Swirls an Anemo cyclone lifting you into the air for Plunge Attacks!"),
                mv("Sky-Gale Updraft Barrier", AttackPattern.SHIELD_AND_PULSE, Element.ANEMO, 9.5f, 13.0f, 7.4f, 1, 76, 0, MoveSpecial.UPDRAFT_LAUNCH,
                        "Raises its 240 HP Wind Barrier & updrafts — ride Levitation into a Plunge Attack to shatter!")
        ));

        put(LegendType.IRONBEARD, List.of(
                mv("Forge Hammer Combo", AttackPattern.MELEE_COMBO, Element.PYRO, 9.5f, 7.0f, 4.8f, 3, 48, 0, MoveSpecial.NONE,
                        "Crushing 3-hit blazing forge-hammer swings."),
                mv("Magma Slag Toss", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 9.0f, 18.0f, 3.0f, 3, 54, 0, MoveSpecial.NONE,
                        "Hurls 3 molten slag globs exploding in Pyro splash."),
                mv("Volcanic Fissure Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.5f, 17.0f, 3.6f, 3, 62, 25, MoveSpecial.NONE,
                        "Cracks the earth with 3 glowing molten vents that erupt violently."),
                mv("Superheated Molten Crater", AttackPattern.INTERRUPTIBLE_CHARGE, Element.PYRO, 14.5f, 14.0f, 7.6f, 1, 92, 52, MoveSpecial.NONE,
                        "Channels a superheated Molten Crater slam — interrupt with Geo / Overload / Heavy for 4s Stun!")
        ));

        put(LegendType.BRONZELOCK, List.of(
                mv("Ruin Drake Tail Whip", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 7.5f, 5.2f, 2, 50, 0, MoveSpecial.ADAPTED_ELEMENT,
                        "Heavy 2-hit drake tail & wing slam imbued with its adapted element."),
                mv("Adaptive Elemental Laser", AttackPattern.SWEEPING_BEAM, Element.GEO, 10.5f, 20.0f, 3.2f, 3, 62, 16, MoveSpecial.ADAPTED_ELEMENT,
                        "Fires a 3-burst adaptive elemental beam matching its absorbed element!"),
                mv("Drake Carpet Missiles", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.0f, 19.0f, 3.5f, 3, 62, 25, MoveSpecial.ADAPTED_ELEMENT,
                        "Rains 3 homing Ruin Drake missiles with glowing ground lock-on rings."),
                mv("Adaptive Core Surge", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 11.5f, 15.0f, 7.0f, 2, 72, 20, MoveSpecial.ADAPTED_ELEMENT,
                        "Releases a surge of its adapted element — watch the Adaptation bar & swap Elements!")
        ));

        // ==================== NATLAN 5.5 (DUELIST: SERIES III) : 5 LOCAL LEGENDS ====================

        put(LegendType.THE_PEAK, List.of(
                mv("Tatankasaur Horn Rush", AttackPattern.MELEE_COMBO, Element.ELECTRO, 10.0f, 7.5f, 5.0f, 2, 48, 0, MoveSpecial.NONE,
                        "Thunderous 2-hit horned ramming cleave."),
                mv("Electro-Seismic Leap", AttackPattern.GAP_CLOSER_LEAP, Element.ELECTRO, 11.0f, 16.0f, 6.0f, 1, 58, 0, MoveSpecial.NONE,
                        "Vaults forward into an earth-cracking Electro shockwave."),
                mv("Thunder Stampede Fissures", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 18.0f, 3.6f, 3, 62, 25, MoveSpecial.NONE,
                        "Creates 3 staggered electro-seismic craters racing toward you."),
                mv("Titan Saurian Stomp", AttackPattern.INTERRUPTIBLE_CHARGE, Element.ELECTRO, 15.0f, 16.0f, 7.8f, 1, 95, 60, MoveSpecial.NONE,
                        "Charges an earth-shattering Saurian Stomp — interrupt with Geo / Overload / Plunge to topple & stun!")
        ));

        put(LegendType.BATTLEGOAT_IRONCLAW, List.of(
                mv("Horn & Fang Maul", AttackPattern.MELEE_COMBO, Element.GEO, 9.5f, 7.0f, 4.6f, 2, 48, 0, MoveSpecial.NONE,
                        "Coordinated ram butt and scorching fang slash."),
                mv("Scorching Quarry Toss", AttackPattern.PROJECTILE_VOLLEY, Element.PYRO, 8.5f, 18.0f, 2.8f, 3, 54, 0, MoveSpecial.NONE,
                        "Ironclaw & Battlegoat fling 3 fiery boulders across the field."),
                mv("Crater Stomp Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.0f, 16.0f, 3.6f, 2, 60, 24, MoveSpecial.NONE,
                        "Both beasts slam the ground creating twin delayed shockwave rings."),
                mv("Twin Ram Collision Charge", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 11.0f, 16.0f, 5.4f, 1, 66, 16, MoveSpecial.DUO_TWIN_CHARGE,
                        "Both lock on & ram-charge simultaneously — bait them to collide into each other for -360 HP & Stun!")
        ));

        put(LegendType.INFINITESIMAL, List.of(
                mv("Seismic Pulse Strike", AttackPattern.MELEE_COMBO, Element.GEO, 9.0f, 7.2f, 5.0f, 2, 46, 0, MoveSpecial.GEO_ELECTRO_DUAL,
                        "Rhythmic Geo + Electro dual shock strikes."),
                mv("Cadence Tremor Rings", AttackPattern.CONCENTRIC_RING_DANCE, Element.ELECTRO, 10.0f, 15.0f, 7.4f, 2, 58, 22, MoveSpecial.GEO_ELECTRO_DUAL,
                        "Fires rapid inner Geo then outer Electro tremor rings."),
                mv("Arcing Core Bolts", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 8.5f, 19.0f, 2.8f, 4, 52, 0, MoveSpecial.GEO_ELECTRO_DUAL,
                        "Launches 4 crackling golden-violet seismic orbs."),
                mv("Seismic Overdrive Surge", AttackPattern.SIGNATURE_PHASE_FINALE, Element.GEO, 12.5f, 12.0f, 8.6f, 2, 66, 20, MoveSpecial.GEO_ELECTRO_DUAL,
                        "Triggers full Core Overdrive with massive overlapping Geo & Electro shockwaves!")
        ));

        put(LegendType.REJI, List.of(
                mv("Pistol Whip & Backflip", AttackPattern.MELEE_COMBO, Element.GEO, 8.5f, 6.5f, 4.4f, 2, 46, 0, MoveSpecial.NONE,
                        "Agile close-range Geo kick & point-blank shot."),
                mv("Crystal Scatter Shot", AttackPattern.PROJECTILE_VOLLEY, Element.GEO, 9.0f, 20.0f, 2.6f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires a quick 4-shot fan of Geo crystal rounds."),
                mv("Laser-Targeted Mines", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.GEO, 10.0f, 19.0f, 3.4f, 3, 60, 24, MoveSpecial.NONE,
                        "Plants 3 glowing crystal laser traps beneath your feet."),
                mv("Deflectable Crystal Bullet", AttackPattern.PARRY_COUNTER_STRIKE, Element.GEO, 11.5f, 20.0f, 3.4f, 1, 68, 24, MoveSpecial.NONE,
                        "Locks laser sight with a golden Parry Window — Block with Shield to deflect for -240 HP & Stun!")
        ));

        put(LegendType.TUPUS_LUSHNESS, List.of(
                mv("Nightsoul Lightning Slash", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.2f, 4.8f, 2, 48, 0, MoveSpecial.NONE,
                        "Crackling 2-hit Electro Wayob blade sweep."),
                mv("Abyssal Arc Bolts", AttackPattern.PROJECTILE_VOLLEY, Element.ELECTRO, 9.0f, 19.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 speeding violet lightning arcs."),
                mv("Thunder Totem Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 10.5f, 18.0f, 3.6f, 3, 62, 24, MoveSpecial.NONE,
                        "Marks 3 Nightsoul lightning rings that erupt in blinding arcs."),
                mv("28-Hit Nightsoul Void Ward", AttackPattern.SHIELD_AND_PULSE, Element.ABYSS, 10.0f, 13.0f, 6.4f, 1, 86, 0, MoveSpecial.NONE,
                        "Activates its 28-Hit Void Ward blocking HP DMG — shred with fast Elemental/Nightsoul hits!")
        ));

        // ==================== NATLAN 5.8 (MARE JIVARI) : 1 LOCAL LEGEND ====================

        put(LegendType.TENOCHTZITOC, List.of(
                mv("Cinder Blade Combo", AttackPattern.MELEE_COMBO, Element.PYRO, 9.5f, 7.2f, 4.8f, 3, 48, 0, MoveSpecial.ABYSS_PYRO_DUAL,
                        "3-hit flaming Abyssal saber rush."),
                mv("Mare Jivari Ash Flares", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.PYRO, 10.5f, 19.0f, 3.6f, 3, 60, 24, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Drops 3 searing Pyro-Abyss ash rings that erupt violently."),
                mv("Trickster Shadow Dash", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 10.5f, 16.0f, 5.2f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Blinks behind you in a burst of black fire and cleaves."),
                mv("Trick-Hat Pyro-Abyss Shield", AttackPattern.SHIELD_AND_PULSE, Element.PYRO, 11.0f, 13.0f, 7.2f, 1, 78, 0, MoveSpecial.ABYSS_PYRO_DUAL,
                        "Raises its 340 HP Trick-Hat Shield — trigger Electro-Charged/Lunar-Charged to shatter (-220 HP & Stun)!")
        ));

        // ==================== NOD-KRAI (6.0 - 6.3) : 6 LOCAL LEGENDS ====================

        put(LegendType.SIGURD, List.of(
                mv("Wild Hunt Greatsword Cleave", AttackPattern.MELEE_COMBO, Element.ELECTRO, 10.0f, 7.5f, 5.2f, 3, 48, 0, MoveSpecial.NONE,
                        "Brutal 3-hit Abyssal-Electro claymore sweeping combo."),
                mv("Shadow-Step Blink Strike", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 11.0f, 17.0f, 5.0f, 1, 56, 0, MoveSpecial.BLINK_BEHIND,
                        "Teleports directly behind you in spectral mist for a lightning greatsword slash!"),
                mv("Demon-Bane Lightning Dive", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ELECTRO, 11.5f, 18.0f, 3.8f, 3, 62, 24, MoveSpecial.NONE,
                        "Marks 3 crackling spectral zones that detonate with Demon-Bane lightning strikes."),
                mv("Bell of Mourning Echoes", AttackPattern.SIGNATURE_PHASE_FINALE, Element.ELECTRO, 10.5f, 14.0f, 8.2f, 1, 74, 18, MoveSpecial.MOURNING_BELL,
                        "Tolls the Mourning Bell shockwave & summons Mourning Echoes (Wild Hunt Gray HP recovers if not Lunar-shredded!)")
        ));

        put(LegendType.CRAB_TSAR, List.of(
                mv("Sovereign Claw Crush", AttackPattern.MELEE_COMBO, Element.HYDRO, 9.5f, 7.2f, 4.8f, 2, 50, 0, MoveSpecial.NONE,
                        "Crushing 2-hit armored mirror-crab claw slam."),
                mv("Hermit Seed Bombardment", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.HYDRO, 10.0f, 18.0f, 3.5f, 3, 60, 25, MoveSpecial.NONE,
                        "Launches 3 explosive Hermit Seed rings — hit boss with Dendro/Bloom to detonate Seeds for -260 HP!"),
                mv("Mirror Surge Charge", AttackPattern.GAP_CLOSER_LEAP, Element.HYDRO, 10.5f, 15.0f, 5.6f, 1, 58, 0, MoveSpecial.NONE,
                        "Slides forward behind its mirror carapace into a tidal shockwave."),
                mv("Hydro Mirror Shield & Swarm", AttackPattern.SHIELD_AND_PULSE, Element.HYDRO, 10.0f, 13.0f, 6.8f, 1, 80, 0, MoveSpecial.SUMMON_CLONE,
                        "Projects its 360 HP Hydro Mirror Shield, orbiting Hermit Seeds, and Mirror Crab minions!")
        ));

        put(LegendType.RASKOLNIKOV, List.of(
                mv("Oprichniki Blitz Combo", AttackPattern.MELEE_COMBO, Element.ELECTRO, 9.5f, 7.2f, 4.6f, 3, 46, 0, MoveSpecial.NONE,
                        "High-speed 3-hit Electro-Abyssal vanguard strikes."),
                mv("Lightning Blink Ambush", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 11.0f, 17.0f, 5.2f, 1, 54, 0, MoveSpecial.BLINK_BEHIND,
                        "Phase-blinks behind you in dark lightning for a heavy Abyssal slam."),
                mv("Experimental Arc Mines", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 10.5f, 18.0f, 3.5f, 3, 60, 24, MoveSpecial.NONE,
                        "Deploys 3 Abyssal-Electro coil rings that detonate after 1.2s."),
                mv("Abyssal Experiment Barrier", AttackPattern.SHIELD_AND_PULSE, Element.ABYSS, 10.0f, 12.0f, 6.0f, 1, 78, 0, MoveSpecial.NONE,
                        "Projects its 340 HP Electro-Abyss Barrier — overload with Electro-Charged / Lunar-Charged for -220 HP & Stun!")
        ));

        put(LegendType.MANDRAGORA, List.of(
                mv("Root-Tendril Whip", AttackPattern.MELEE_COMBO, Element.DENDRO, 9.0f, 7.5f, 5.0f, 2, 50, 0, MoveSpecial.NONE,
                        "Lashing 2-hit Dendro root sweep."),
                mv("Hexadecatonic Spore Pods", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.DENDRO, 10.0f, 18.0f, 3.6f, 3, 60, 25, MoveSpecial.NONE,
                        "Lobs 3 bursting Dendro Spore Pods — use Pyro Burning / Electro Quicken to strip RES!"),
                mv("Venom Seed Volley", AttackPattern.PROJECTILE_VOLLEY, Element.DENDRO, 8.5f, 19.0f, 2.8f, 4, 56, 0, MoveSpecial.NONE,
                        "Fires 4 toxic Dendro seed bolts across the battlefield."),
                mv("Sporebloom Overgrowth Pulse", AttackPattern.CONCENTRIC_RING_DANCE, Element.DENDRO, 11.5f, 15.0f, 7.8f, 2, 70, 24, MoveSpecial.NONE,
                        "Erupts inner & outer toxic Sporebloom rings (135% Dendro RES — heals if hit by Dendro!).")
        ));

        put(LegendType.HILJETTA, List.of(
                mv("Frostnight Blade Flurry", AttackPattern.MELEE_COMBO, Element.CRYO, 9.5f, 7.0f, 4.6f, 3, 46, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Fast 3-hit Cryo saber slashes freezing nearby water."),
                mv("Wavechaser Ice Rush", AttackPattern.GAP_CLOSER_LEAP, Element.CRYO, 10.5f, 16.0f, 5.4f, 1, 56, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Surges forward on an icy wave crest into a freezing cleave."),
                mv("Glacial Tide Pillars", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.CRYO, 10.0f, 18.0f, 3.5f, 3, 60, 25, MoveSpecial.FREEZE_TERRAIN,
                        "Summons 3 freezing Frostnight geyser rings under your feet."),
                mv("Frost-Gale Tidal Armor", AttackPattern.SHIELD_AND_PULSE, Element.CRYO, 11.0f, 13.0f, 6.8f, 1, 76, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Raises her 260 HP Cryo Armor & unleashes a freezing tidal wave — Pyro/Melt shatters it!")
        ));

        put(LegendType.HOMESICK_WOLF, List.of(
                mv("Night-Realm Claw Combo", AttackPattern.MELEE_COMBO, Element.ABYSS, 10.0f, 7.2f, 4.8f, 3, 46, 0, MoveSpecial.NONE,
                        "Feral 3-hit Abyssal wolf-claw rending flurry."),
                mv("Abyssal Blink-Pounce", AttackPattern.GAP_CLOSER_LEAP, Element.ABYSS, 11.5f, 18.0f, 5.4f, 1, 54, 0, MoveSpecial.BLINK_BEHIND,
                        "Vanishes into dark mist and pounces from behind with a fierce Abyssal slash!"),
                mv("Rift-Howl Corrosion Orbs", AttackPattern.PROJECTILE_VOLLEY, Element.ABYSS, 9.5f, 19.0f, 3.0f, 4, 56, 0, MoveSpecial.NONE,
                        "Howls 4 homing Abyssal corrosion rift blades."),
                mv("Wild Hunt Lunar Howl", AttackPattern.CONCENTRIC_RING_DANCE, Element.ABYSS, 12.0f, 15.0f, 7.2f, 2, 70, 22, MoveSpecial.NONE,
                        "Unleashes twin Abyssal rift shockwaves (Wild Hunt Gray Max-HP recovers unless Lunar-shredded!)")
        ));

        // ==================== MONDSTADT / TEMPLE OF SPACE (6.5) : 2 LOCAL LEGENDS ====================

        put(LegendType.CHURLDRIC, List.of(
                mv("Dornman Gale-Frost Cleave", AttackPattern.MELEE_COMBO, Element.ANEMO, 9.5f, 7.2f, 4.8f, 3, 48, 0, MoveSpecial.FREEZE_TERRAIN,
                        "3-hit swirling Anemo-Cryo challenger combo."),
                mv("Freezing Cyclone Rush", AttackPattern.SPIN_VORTEX_ASSAULT, Element.ANEMO, 10.0f, 13.0f, 6.6f, 2, 58, 0, MoveSpecial.FREEZE_TERRAIN,
                        "Spins into a Frost-Swirl tornado freezing terrain & pulling foes inward."),
                mv("Wind-Shear Blade Volley", AttackPattern.PROJECTILE_VOLLEY, Element.ANEMO, 9.0f, 19.0f, 2.8f, 4, 54, 0, MoveSpecial.NONE,
                        "Fires 4 crescent gale blades cutting across the arena."),
                mv("Dornman Tempest Finale", AttackPattern.CONCENTRIC_RING_DANCE, Element.ANEMO, 11.5f, 15.0f, 7.6f, 2, 70, 24, MoveSpecial.UPDRAFT_LAUNCH,
                        "Unleashes inner then outer Anemo-Cryo cyclone rings — Pyro/Electro Swirl drains Gale gauge!")
        ));

        put(LegendType.MAHA_VASUDEVAYAPUTRA, List.of(
                mv("Astral Glaive Combo", AttackPattern.MELEE_COMBO, Element.PHOTO, 10.0f, 7.5f, 5.0f, 3, 48, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "3-hit alternating Photo & Abyss cosmic glaive slashes."),
                mv("Cosmic Convergence Beam", AttackPattern.SWEEPING_BEAM, Element.PHOTO, 11.0f, 21.0f, 3.4f, 3, 60, 16, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Sweeps triple alternating Photo/Abyss astral laser beams."),
                mv("Celestial Collapse Rings", AttackPattern.GROUND_TELEGRAPH_ERUPTION, Element.ABYSS, 11.0f, 19.0f, 3.8f, 3, 62, 25, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Marks 3 alternating radiant Photo & dark Abyss collapse zones on the ground."),
                mv("Dual Astral Ward Shift", AttackPattern.SHIELD_AND_PULSE, Element.PHOTO, 11.0f, 14.0f, 7.0f, 1, 76, 0, MoveSpecial.ALTERNATE_PHOTO_ABYSS,
                        "Rotates between 380 HP Photo Ward & Abyss Ward — counter Photo w/ Abyss & Abyss w/ Photo (or Lumenstone)!")
        ));

        // Register ALL 57 Regular World Bosses (Symphony Hypostases + Stygian Forms) & Weekly Trounce Bosses!
        LocalLegendBossMovesets.registerAll(MOVESETS);
    }

    private static BossMove mv(String name, AttackPattern pattern, Element el, float dmg, float range, float radius,
                               int count, int cd, int telegraph, MoveSpecial special, String desc) {
        return new BossMove(name, pattern, el, dmg, range, radius, count, cd, telegraph, special, desc);
    }

    private static void put(LegendType type, List<BossMove> moves) {
        MOVESETS.put(type, List.copyOf(moves));
    }

    private LocalLegendMovesetCatalog() {}

    public static List<BossMove> movesFor(LegendType type) {
        if (type == null) return MOVESETS.get(LegendType.ROCKY_AVILDSEN);
        return MOVESETS.getOrDefault(type, MOVESETS.get(LegendType.ROCKY_AVILDSEN));
    }

    public static int movesetCount() {
        return MOVESETS.size();
    }

    public static int totalMoveCount() {
        int sum = 0;
        for (List<BossMove> list : MOVESETS.values()) sum += list.size();
        return sum;
    }
}
