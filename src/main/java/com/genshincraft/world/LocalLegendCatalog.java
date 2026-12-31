package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.world.LocalLegendManager.LegendType;

import java.util.EnumMap;
import java.util.Map;

/**
 * Authoritative encyclopedia of ALL 50 Genshin Impact Local Legends:
 * - Exact lore/combat identity ("what they are")
 * - Signature combat mechanics & phases ("what they do", adapted faithfully for GenshinCraft)
 * - Explicit counterplay tips displayed on the live Boss HUD
 * - Special Bar configuration (Wild Hunt Gray Max-HP bar, Hit-Count Shields/Void Wards, Elemental Shields, Interruptible Charges, Adaptation, Parry Windows, Trials!)
 */
public final class LocalLegendCatalog {

    public enum SpecialBarKind {
        NONE,
        ELEMENTAL_SHIELD,
        HIT_SHIELD,
        VOID_WARD,
        WILD_HUNT_GRAY_HP,
        CHARGE_INTERRUPT,
        PARRY_COUNTER,
        ADAPTATION,
        STACK_METER,
        DUO_SYNC,
        RAGE_GAUGE
    }

    public record LegendProfile(
            String archetype,
            String mechanicSummary,
            String counterTip,
            SpecialBarKind barKind,
            boolean wildHuntGrayHp,
            boolean hitCountWard,
            int wardHitCount,
            Element initialShieldElement,
            float initialShieldHp
    ) {}

    private static final Map<LegendType, LegendProfile> PROFILES = new EnumMap<>(LegendType.class);

    static {
        // === FONTAINE (4.0 - 4.6) : 17 Legends ===
        put(LegendType.VIVIANNE, "Tainted Hydro Phantasm",
                "Permanent Hydro aura; builds Hydro Rage for sweeping torrent beams & shockwaves",
                "Hydro-immune · Use Vaporize / Hyperbloom / Freeze to drain Rage",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.NINIANNE, "Tainted Hydro Phantasm (Splitting)",
                "Permanent Hydro aura; splits into Hydro copies & channels surging water blasts",
                "Hydro-immune · Defeat all copies; Vaporize / Dendro shred Rage",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.IRON_VISCOUNT, "Armored Crab Sovereign (Adapted)",
                "Hardened Geo Carapace shield + telegraphed Shell Blast cannon",
                "Block Shell Blast with Shield/Genshin Shield to deflect & stun!",
                SpecialBarKind.PARRY_COUNTER, false, false, 0, Element.GEO, 280f);
        put(LegendType.OCEAN_CIRCUIT_JUDGE, "Sternshield Crab (Adapted)",
                "Projects a heavy Hydro Aegis dome & radial ocean shockwaves",
                "Break Hydro Shield with Dendro / Cryo / Electro to expose & stun",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 280f);
        put(LegendType.DOBHARCU, "Hidden Blubberbeast (Adapted)",
                "Enters Sonar Stealth cloak while firing wide Hydro acoustic pulses",
                "Trigger Elemental Reactions during Sonar Ring to break stealth",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.FADING_VETERAN, "Veteran Blubberbeast (Adapted)",
                "Acoustic stealth ambush & pulsing deep-sea sonar waves",
                "Hit during Sonar Stealth with Reactions to reveal & stun",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.FAIRY_KNIGHT_TWINS, "Paired Fontemer Rays (Duo)",
                "Tethered twins fire synchronized Photo-Hydro twin convergence beams",
                "Tethered Duo · Reactions during Twin Convergence stun both",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);
        put(LegendType.SWORDS_OF_THE_GORGE, "Paired Hunter's Rays (Duo)",
                "Synchronized twin water-blade cross-slashes along a Hydro tether",
                "Tethered Duo · Break convergence with Cryo / Dendro / Electro",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);
        put(LegendType.LUACHRA, "Brilliant Electro Ray (Adapted)",
                "Charges a lethal violet plasma surge dome before hyper-dashing",
                "Interrupt Surge Charge with Geo / Heavy / Overload for 4s Stun",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.YSEUT, "Fatui Frost Operative",
                "High-speed Cryo blitzes inflicting Bond of Life & Execute cleaves",
                "Heal off Bond of Life to prevent lethal Cryo Execute damage",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(LegendType.FIELD_GENERATOR, "Experimental Gravity Mech",
                "Anti-Gravity Geo Field (+Jump Boost) + thick Ousia Geo Barrier",
                "Use high Jump Boost -> Plunge Attacks & Geo to shatter Barrier!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 360f);
        put(LegendType.ROCKY_AVILDSEN, "Treasure Hoarder Pugilist",
                "Builds Pugilist Combo Fury into explosive Geo seismic dashes",
                "Block / dodge Fury combo to break his stance & open stun window",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.LIAM, "Ballistic Overloaded Bomber",
                "Alternates Pyro & Electro chemical flasks causing Overloaded blasts",
                "Dodge crimson/violet ground rings · Shield prevents Overload stun",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(LegendType.DEIANEIRA, "Fatui Wind Operative",
                "Anemo cyclone slashes inflicting Bond of Life & gale pull",
                "Heal to cleanse Bond of Life before her Anemo Execute strike",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(LegendType.CHASSANION, "Abyssal Hat Jellyfish (Adapted)",
                "Launches orbiting Hydro Bubble Bombs & crushing tidal pulses",
                "Pop orbiting Hydro Bubbles with Electro / Cryo / Dendro for burst!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.MAGEBLADE_CORROUGE, "Hydro Duelist Phantom",
                "Relentless Hydro blade rush with Hydro Ward counter-stance",
                "Shatter Hydro Ward with Cryo / Dendro to cancel rush combos",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 260f);
        put(LegendType.CINEAS, "Primordial Bathysmal Vishap",
                "Hydro Coral Shield + Cleansing Shower beam that drains Burst Energy",
                "Break Hydro Shield (Dendro/Cryo) to stun & refund drained Energy",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 320f);

        // === LIYUE / CHENYU VALE (4.4) : 1 Duo Legend ===
        put(LegendType.CHIZHANG_RULERS, "Paired Pyro & Cryo Geovishaps (Duo)",
                "Yiji (Pyro) & Tianyu (Cryo) unleash Melt volleys; survivor revives fallen twin",
                "Defeat both close together or interrupt Twin Revival with Geo/Heavy!",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);

        // === NATLAN 5.0 (Duelist: Series I) : 12 Legends ===
        put(LegendType.VASILY, "Fatui Pyroslinger Bracer",
                "Ignites heavy Pyro Armor Shield & fires high-caliber Pyro volleys",
                "Break Pyro Shield rapidly with Hydro · Beware fiery death blast",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 300f);
        put(LegendType.SIDORENKO, "Fatui Cryogunner Legionnaire",
                "Projects Cryo Armor Shield & freezing frost clouds over water/land",
                "Break Cryo Shield rapidly with Pyro · Thaw with Warming Bottle",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.CRYO, 300f);
        put(LegendType.NOMOKONOV, "Fatui Electrohammer Vanguard",
                "Charges Electro Armor Shield & leaps with sweeping hammer slams",
                "Break Electro Shield rapidly with Cryo / Pyro / Dendro",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ELECTRO, 300f);
        put(LegendType.COCIJO, "Ancient Electro Thunderhide",
                "Raises 34-Hit Electro Reflection Shell that zaps attackers on every hit",
                "Shield/ranged rapid Cryo/Pyro/Dendro hits break 34-hit Shell -> Stun!",
                SpecialBarKind.HIT_SHIELD, false, true, 34, Element.ELECTRO, 320f);
        put(LegendType.SAPPHO, "Cryo Wave-Crescendo Musician",
                "Builds Frost-Crescendo rings that freeze terrain & burst with Cryo",
                "Use Pyro / Melt to reset Crescendo & shatter her Cryo harmony",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.BALACHKO, "Fatui Pyro Shadowblade",
                "Enters Shadow Cloak & spawns 2 tethered Shadow Clones",
                "Slay Shadow Clones (or use Memento Lens) to expose & stun Balachko!",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);
        put(LegendType.HE_NEVER_DIES, "Invincible Charging Capybara",
                "Telegraphs a lethal Mega-Tackle charge across the arena",
                "Interrupt Charge Bar with Geo / Overload / Plunge / Heavy for Stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.CIHUACOATL, "Yumkasaurus Grapple Warrior",
                "Grapple-leaps across terrain dropping toxic Dendro spore rings",
                "Burn her Dendro grapple with Pyro (Burning) to ground & stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.TLATZACUILOTL, "Nightsoul Obsidian Warrior",
                "Layers an Obsidian Geo Shield; timed dashes empower Resonant Strikes",
                "Dash/dodge right before impact or smash Obsidian Shield with Geo!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.GEO, 340f);
        put(LegendType.ICHCAHUIPILLI, "Abyssal Wayob Manifestation",
                "Applies Wayob Curse stacks: drains HP while boosting YOUR DMG +25%/stack",
                "Heal through Curse stacks to nuke boss with up to +150% DMG!",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(LegendType.CHIMALLI, "Flowing Water Wayob",
                "Summons Hydro Absorb Orbs + Hydro Ward; absorbs orbs to heal/blast",
                "Freeze / Cryo hits shatter Hydro Orbs for massive bonus DMG!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 300f);
        put(LegendType.ATLATL, "Geo Parry-Trial Wayob",
                "Telegraphs seismic Earth Slams with a golden Parry Counter window",
                "Block with Shield or interrupt with Geo/Heavy for huge Parry Counter!",
                SpecialBarKind.PARRY_COUNTER, false, false, 0, null, 0f);

        // === NATLAN 5.2 (Duelist: Series II) : 6 Legends ===
        put(LegendType.RILAI, "Fusion-Star Cryo/Pyro Dancer",
                "Weaves concentric Cryo & Pyro Fusion Nova dance rings causing Melt",
                "Step out of glowing dance rings; Reactions interrupt her finale",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.FALLEN_DAWNSTAR, "Obsidian Storm-Bat Sovereign",
                "Summons an Abyssal Cryo-Storm Shield & swooping night barrages",
                "Melt Abyssal Frost Shield rapidly with Pyro to ground & stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.CRYO, 320f);
        put(LegendType.POTAPO, "Solidarity Healing Spirit",
                "Drains party HP while empowering healed allies with Spirit Smite",
                "Stay >=70% HP / heal repeatedly to charge +45% DMG & Spirit Smite!",
                SpecialBarKind.STACK_METER, false, false, 0, null, 0f);
        put(LegendType.TUPAYO, "Sky-Gale Anemo Wayob",
                "Creates swirling Anemo updrafts granting Levitation & wind lances",
                "Ride Updrafts -> Plunge Attack to shatter Tupayo's Wind Barrier!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, Element.ANEMO, 240f);
        put(LegendType.IRONBEARD, "Molten Hammer Breaker",
                "Channels a superheated Molten Crater slam with massive blast radius",
                "Interrupt Molten Charge with Geo / Overload / Heavy for 4s Stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.BRONZELOCK, "Adaptive Ruin Drake",
                "Adapts after 4 hits of the same Element, resisting & healing against it",
                "Watch Adapted Element bar -> swap to a DIFFERENT Element to break!",
                SpecialBarKind.ADAPTATION, false, false, 0, null, 0f);

        // === NATLAN 5.5 (Duelist: Series III) : 5 Legends ===
        put(LegendType.THE_PEAK, "Electro Tatankasaurus Titan",
                "Charges earth-shattering Saurian Stomps with electro-seismic shockwaves",
                "Interrupt Charge with Geo / Overload / Plunge to topple & stun!",
                SpecialBarKind.CHARGE_INTERRUPT, false, false, 0, null, 0f);
        put(LegendType.BATTLEGOAT_IRONCLAW, "Charging Ram & Fang Duo",
                "Tethered duo locks on and ram-charges simultaneously across the field",
                "Bait Battlegoat & Ironclaw to collide into each other (-360 HP & Stun)!",
                SpecialBarKind.DUO_SYNC, false, false, 0, null, 0f);
        put(LegendType.INFINITESIMAL, "Seismic Geo-Electro Core",
                "Rapid pulsing Geo + Electro tremor cadences & overdrive surges",
                "Geo / Overload hits destabilize its Seismic Core during Overdrive",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.REJI, "Crystal Marksman Duelist",
                "Locks laser sight & fires high-velocity deflectable Geo Crystal Bullets",
                "Block with Minecraft Shield or Genshin Shield to deflect (-240 HP & Stun)!",
                SpecialBarKind.PARRY_COUNTER, false, false, 0, null, 0f);
        put(LegendType.TUPUS_LUSHNESS, "Nightsoul Electro Wayob (Void Ward)",
                "Activates a 28-Hit Nightsoul Void Ward barrier blocking HP damage",
                "Fast multi-hit Elemental / Nightsoul attacks shred Void Ward -> Stun!",
                SpecialBarKind.VOID_WARD, false, true, 28, Element.ABYSS, 340f);

        // === NATLAN 5.8 (Mare Jivari) : 1 Legend ===
        put(LegendType.TENOCHTZITOC, "Mare Jivari Flame-Abyss Trickster",
                "Raises Trick-Hat Pyro-Abyss Shield & unleashes Mare Jivari Ash Flares",
                "Trigger Electro-Charged / Lunar-Charged to shatter hats (-220 HP & Stun)!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PYRO, 340f);

        // === NOD-KRAI (6.0 - 6.3) : 6 Legends ===
        put(LegendType.SIGURD, "Wild Hunt Wraith · Bell of Mourning",
                "Wild Hunt Gray Max-HP Bar! Enters Grief-Stricken at 0 HP (gray fills right-to-left) + summons Echoes",
                "Reduce Max HP during Grief-Stricken (65% base, 90% w/ Ascendant Gleam / Lunar)!",
                SpecialBarKind.WILD_HUNT_GRAY_HP, true, false, 0, null, 0f);
        put(LegendType.CRAB_TSAR, "Mirror Sovereign Armored Crab",
                "Projects Hydro Mirror Shield & orbits explosive Hermit Seeds",
                "Hit with Dendro / Bloom / Lunar-Bloom to detonate Seeds (-260 HP & Break)!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.HYDRO, 360f);
        put(LegendType.RASKOLNIKOV, "Fatui Oprichniki Abyssal Vanguard",
                "Multi-layer Electro-Abyssal Experiment Barrier + lightning dash blitz",
                "Electro-Charged / Lunar-Charged overloads Barrier -> massive Stun!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.ABYSS, 340f);
        put(LegendType.MANDRAGORA, "Ancient Dendro Sovereign",
                "135% Dendro RES (heals on Dendro) + launches Spore Pod bursts",
                "Use Pyro (Burning) / Electro (Quicken) to burn Spore Pods & strip RES!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.HILJETTA, "Frostnight Cryo Wavechaser",
                "Builds Frost-Gale Charge for freezing Cryo tidal waves & armor",
                "Pyro / Melt resets Frost-Gale bar & shatters her Cryo armor!",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, Element.CRYO, 260f);
        put(LegendType.HOMESICK_WOLF, "Wild Hunt Night-Realm Lupus",
                "Wild Hunt Gray Max-HP Bar! Enters Grief-Stricken at 0 HP (gray fills right-to-left) & revives to remaining Max HP",
                "Reduce Max HP during Grief-Stricken (65% base, 90% w/ Ascendant Gleam / Lunar)!",
                SpecialBarKind.WILD_HUNT_GRAY_HP, true, false, 0, null, 0f);

        // === MONDSTADT / TEMPLE OF SPACE (6.5) : 2 Legends ===
        put(LegendType.CHURLDRIC, "Dornman Gale-Frost Challenger",
                "Swirls Anemo-Cryo cyclones freezing ground & chaining gale dashes",
                "Pyro / Electro Swirl disrupts his Cyclone charge & opens stun window",
                SpecialBarKind.RAGE_GAUGE, false, false, 0, null, 0f);
        put(LegendType.MAHA_VASUDEVAYAPUTRA, "Temple of Space Astral Warden",
                "Alternates Photo & Abyss Astral Ward + cosmic convergence beams",
                "Counter Photo Ward w/ Abyss & Abyss Ward w/ Photo (or Lumenstone)!",
                SpecialBarKind.ELEMENTAL_SHIELD, false, false, 0, Element.PHOTO, 380f);

        // Register ALL 57 Regular World Bosses (Symphony Hypostases + Stygian Forms) & Weekly Trounce Bosses!
        LocalLegendBossProfiles.registerAll(PROFILES);
    }

    private static void put(LegendType type, String archetype, String mechanicSummary, String counterTip,
                            SpecialBarKind barKind, boolean wildHuntGrayHp, boolean hitCountWard, int wardHitCount,
                            Element initialShieldElement, float initialShieldHp) {
        PROFILES.put(type, new LegendProfile(archetype, mechanicSummary, counterTip, barKind,
                wildHuntGrayHp, hitCountWard, wardHitCount, initialShieldElement, initialShieldHp));
    }

    private LocalLegendCatalog() {}

    public static LegendProfile profileFor(LegendType type) {
        if (type == null) return PROFILES.get(LegendType.ROCKY_AVILDSEN);
        return PROFILES.getOrDefault(type, PROFILES.get(LegendType.ROCKY_AVILDSEN));
    }

    public static boolean isWildHuntLegend(LegendType type) {
        return profileFor(type).wildHuntGrayHp();
    }

    public static boolean isHitCountWardLegend(LegendType type) {
        return profileFor(type).hitCountWard();
    }

    public static int profileCount() {
        return PROFILES.size();
    }
}
