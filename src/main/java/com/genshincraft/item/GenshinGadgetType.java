package com.genshincraft.item;

import java.util.Locale;
import java.util.Random;

/**
 * Complete catalog of ALL 32 iconic Genshin Impact Gadgets across every region
 * (Mondstadt, Dragonspine, Liyue, The Chasm, Inazuma, Tsurumi, Sumeru, Fontaine, Natlan, Nod-Krai, General),
 * thoughtfully adapted & reworked for Minecraft + GenshinCraft gameplay!
 *
 * Random gadget drops at a 10% chance from EVERY Local Legend and Boss!
 */
public enum GenshinGadgetType {
    NRE("gadget_nre", "NRE (Menu 30)", "Mondstadt", 160, 0xFF9966,
            "Instant Quick-Eat: consumes the best healing Genshin Dish or Minecraft food from your inventory with zero eat delay!",
            "Reworked for Minecraft: automatically picks your highest-value healing dish or food."),

    WIND_CATCHER("gadget_wind_catcher", "Wind Catcher", "Mondstadt", 240, 0x6EF2C8,
            "Releases an Anemo Wind Current launching you & nearby allies skyward (+Slow Falling 6s) for instant Elytra takeoff or Plunges!",
            "Adapted for Minecraft verticality & Plunge Attacks."),

    PORTABLE_WAYPOINT("gadget_portable_waypoint", "Portable Waypoint", "Mondstadt", 600, 0x5CC8FF,
            "Shift+Right-Click sets a personal Teleport Anchor (any dimension); Right-Click teleports straight back!",
            "Reworked as a reusable personal pocket anchor across dimensions."),

    PARAMETRIC_TRANSFORMER("gadget_parametric_transformer", "Parametric Transformer", "Liyue", 2400, 0xFFD858,
            "Transmutes 16 common drops/stone/dirt/mob loot in your inventory into Elemental Gems, Talent Books, Gold, Redstone & Amethyst!",
            "Reworked for Minecraft inventory transmutation."),

    ADEPTI_STOVE("gadget_adepti_stove", "Adepti Seeker's Stove", "Liyue", 400, 0xFF8844,
            "Opens the Genshin Cooking Book anywhere, restores 6 Hunger, and grants +15% ATK Warmth Blessing for 45s!",
            "Portable cooking bench + team warmth buff."),

    TREASURE_COMPASS("gadget_treasure_compass", "All-Realm Treasure Compass", "All Regions", 200, 0xFFE066,
            "Emits a radiant golden light trail pointing straight to the closest unopened world-gen Treasure Chest or Artifact Tree within 96m!",
            "Unified regional Treasure Compass adapted for Minecraft world-gen chests & Artifact Trees."),

    RED_FEATHER_FAN("gadget_red_feather_fan", "Red Feather Fan", "Inazuma", 700, 0xFF5C66,
            "Boosts Elytra gliding thrust (+40% air speed) & halves Elytra durability wear for 30s!",
            "Adapted from gliding to Minecraft Elytra flight boost."),

    OMNI_NET("gadget_omni_net", "Omni-Ubiquity Net", "Inazuma", 500, 0xFFD966,
            "Throws a golden spirit snare at the targeted mob (<=60 HP, non-boss): captures its Spawn Egg or converts hostiles into bonus drops + 6s Root!",
            "Adapted for Minecraft Spawn Egg capture & mob snaring."),

    SEED_DISPENSARY("gadget_seed_dispensary", "Seed Dispensary", "Inazuma", 200, 0x88E858,
            "Harvests & auto-replants mature crops in a 7m radius AND pulses Bone Meal growth across nearby farmland & flowers!",
            "Reworked for instant Minecraft crop farming & growth."),

    MEMENTO_LENS("gadget_memento_lens", "Memento Lens", "Inazuma", 360, 0xC89BFF,
            "Reveals hidden/invisible foes & cloaked Local Legends (Balachko/Dobharcu), highlights enemies within 32m, and shreds -15% ALL RES for 12s!",
            "Adapted to counter stealth mechanics and scout enemies through walls."),

    PECULIAR_PINION("gadget_peculiar_pinion", "Peculiar Pinion", "Inazuma", 500, 0xB878FF,
            "Thunderbird resonance clears storm/fog weather, cleanses negative effects (Blindness/Wither/Poison/Slow), and unleashes an Electro pulse!",
            "Adapted from Tsurumi fog-clearing to Minecraft weather + debuff cleanse."),

    LUMENSTONE_ADJUVANT("gadget_lumenstone_adjuvant", "Lumenstone Adjuvant", "Liyue (Chasm)", 400, 0xFFE680,
            "Radiates Chasm Starlight (Night Vision 60s + glowing illumination) and shatters Abyssal/Elemental enemy shields in an 8m radiant burst!",
            "Adapted to purify Abyssal corruption and strip enemy shields."),

    ELDER_TREE_BOON("gadget_elder_tree_boon", "The Boon of the Elder Tree", "Sumeru", 240, 0x8CE064,
            "Instantly harvests natural wood logs within 6 blocks straight into your inventory with an emerald pulse!",
            "Direct Minecraft adaptation of Sumeru's instant wood gatherer."),

    WINDSONG_LYRE("gadget_windsong_lyre", "Windsong Lyre", "Mondstadt", 400, 0x88F0D4,
            "Plays a resonant Genshin chord melody that heals all 4 party members (+15% Max HP), pacifies nearby non-boss mobs briefly, and grants Speed +15%!",
            "Reworked from instrument toy into bardic party heal & soothing pulse."),

    KUSAVA("gadget_kusava", "Kusava", "Sumeru", 500, 0x7CE852,
            "Aranara Dendro Fruit: heals 35% of missing HP, spawns 3 Dendro Cores around the nearest foe, and grants +100 EM for 15s!",
            "Adapted from Aranara puzzle fruit into Dendro Core & EM combat catalyst."),

    SORUSH("gadget_sorush", "Sorush", "Sumeru", 360, 0xFFAA68,
            "Summons Khvarena Bloom spirit Sorush for a radiant Photo+Dendro shockwave that cleanses debuffs, reveals foes within 32m, and lifts you briefly!",
            "Adapted from Vourukasha drone into Khvarena aerial scout & burst."),

    CRYSTALFLY_TRAP("gadget_crystalfly_trap", "Crystalfly Trap", "Fontaine", 1800, 0x78E8FF,
            "Condenses ambient elemental ley-line energy into +2 Elemental Shards, +4 Dust of Azoth, +2 Glowstone Dust & +120 XP!",
            "Adapted from Resin Crystal Core trap into GenshinCraft progression condenser."),

    WIND_GENERATOR("gadget_wind_generator", "Wind-Powered Wind Generator", "Fontaine", 440, 0x6EEAC8,
            "Deploys an 8-second persistent Anemo Updraft Field at your location for repeated Plunge Attacks while pulling nearby enemies inward!",
            "Direct portable Fontaine Plunge-enabling wind field."),

    KAMERA("gadget_kamera", "Special Analysis Zoom Lens", "Fontaine", 300, 0x70D8FF,
            "Snaps a radiant Photo flash: briefly stuns non-boss mobs (2.5s), inflicts Ultraviolet (+25% Elemental DMG taken, 10s), and prints enemy weakness/HP!",
            "Reworked from screenshot Kamera into combat weakness scanner & flash."),

    SERENITEA_POT("gadget_serenitea_pot", "Serenitea Pot", "Liyue", 1200, 0x72E4B4,
            "Portable Adeptal Sanctuary: heals all 4 party members +50% Max HP, fills Hunger to max, clears debuffs, and grants a 15s Geo Sanctuary Shield!",
            "Reworked from housing realm into portable party sanctuary rest."),

    WARMING_BOTTLE("gadget_warming_bottle", "Warming Bottle", "Dragonspine", 360, 0xFF7038,
            "Releases a soothing Pyro thermal wave: instantly thaws Frozen & Powder Snow, grants Fire Resistance + Frost Immunity (30s), and melts Cryo shields!",
            "Adapted from Sheer Cold relief into Freeze-cleanse & Cryo shield melter."),

    LAUNCH_TUBE("gadget_launch_tube", "Launch Tube", "Liyue", 200, 0xFF5848,
            "Fires a celebratory Pyro-Gold Firework Barrage toward your aim dealing AoE Pyro damage & lighting up the night sky!",
            "Reworked from Lantern Rite fireworks into Pyro AoE mortar."),

    XIAO_LANTERN("gadget_xiao_lantern", "Xiao Lantern", "Liyue", 600, 0xFFCE54,
            "Releases a radiant floating Wish Lantern granting Luck II and +20% CRIT Rate for 20s!",
            "Adapted from Lantern Rite wish charm into CRIT Rate + Luck blessing."),

    MINI_SEELIE("gadget_mini_seelie", "Mini Seelie", "General", 600, 0xFFE678,
            "Summons a radiant Mini Seelie companion aura for 60s: +15% Energy Recharge, +12% Speed, and a 6-block Loot Magnet!",
            "Reworked from cosmetic pet into treasure-magnet & ER companion."),

    CLOUD_RETAINER_DEVICE("gadget_cloud_retainer_device", "Cloud Retainer's Damasked Device", "Liyue", 320, 0x78E8D8,
            "Adeptal companion fires 5 homing elemental bolts matching your active character's Element + grants Jump Boost II (20s)!",
            "Reworked into active-element homing turret companion."),

    LILOUPAR("gadget_liloupar", "Jinni in the Magic Bottle — Liloupar", "Sumeru", 440, 0xE6B85C,
            "Calms storms/rain, spawns a Geo-Anemo Sandstorm Tornado in front of you, and grants +120 Elemental Mastery for 20s!",
            "Adapted from Desert sandstorm genie into Sandstorm reaction summoner."),

    NIGHTSOUL_TOTEM("gadget_nightsoul_totem", "Saurian Indwelling Totem", "Natlan", 500, 0xFF8C38,
            "Channels Natlan Phlogiston: restores +40 Nightsoul & +25 Burst Energy, empowers hits to shred Void Wards 3× faster, and grants Speed II + Jump II (15s)!",
            "Adapted from Natlan Saurian Indwelling into Nightsoul & Void Ward breaker."),

    PHLOGISTON_JET("gadget_phlogiston_jet", "Qucusaur Phlogiston Jet", "Natlan", 200, 0xFF6030,
            "Blazing Natlan propulsion dash! Rockets you forward & upward in a fiery arc with 5s fall-damage immunity — perfect for tall cliffs & dodging!",
            "Adapted from Natlan Phlogiston flight/sprint mechanics."),

    MOONWHEEL_RESONATOR("gadget_moonwheel_resonator", "Moonwheel Resonator", "Nod-Krai", 400, 0x98FFEE,
            "Unleashes a Nod-Krai Kuuvahki Lunar Wave that directly shreds Wild Hunt Gray Max-HP Bars (-650 Gray HP!) and empowers Lunar hits for 15s!",
            "Nod-Krai Lunar gadget empowering any team against Wild Hunt Local Legends."),

    KUUHENKI_LANTERN("gadget_kuuhenki_lantern", "Kuuhenki Moon-Moth Lantern", "Nod-Krai", 400, 0xC8A6FF,
            "Summons a spectral Moon-Moth beacon that reveals nearby Local Legends & Abyssal/Stygian Gates with coordinates + Slow Falling & Night Vision (45s)!",
            "Nod-Krai exploration scout for Local Legends and Endgame Domain Gates."),

    FISHING_STABILIZER("gadget_fishing_stabilizer", "Fishing Line Stabilizer", "General", 500, 0x4CC8FF,
            "Grants Water Breathing, Dolphin's Grace & Luck (60s) AND reels in an instant bonus aquatic treasure catch (Fish, Prismarine, Nautilus Shell, or Mora)!",
            "Reworked from fishing minigame boost into ocean explorer & instant catch."),

    CASKET_OF_TOMES("gadget_casket_of_tomes", "Casket of Tomes", "General", 400, 0xD498FF,
            "Opens the Artifact Shaper menu anywhere on the go AND grants +18% All Elemental DMG Tactical Insight for 20s!",
            "Reworked from TCG deck box into portable Artifact Shaper & tactical buff.");

    /** Exact 10% drop chance from Local Legends and Bosses. */
    public static final double BOSS_AND_LEGEND_DROP_CHANCE = 0.10;

    public final String itemId;
    public final String displayName;
    public final String region;
    public final int cooldownTicks;
    public final int accentRgb;
    public final String effectSummary;
    public final String adaptationNote;

    GenshinGadgetType(String itemId, String displayName, String region, int cooldownTicks, int accentRgb,
                      String effectSummary, String adaptationNote) {
        this.itemId = itemId;
        this.displayName = displayName;
        this.region = region;
        this.cooldownTicks = cooldownTicks;
        this.accentRgb = accentRgb;
        this.effectSummary = effectSummary;
        this.adaptationNote = adaptationNote;
    }

    public static GenshinGadgetType fromId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String k = raw.trim().toLowerCase(Locale.ROOT);
        for (GenshinGadgetType t : values()) {
            if (t.itemId.equals(k) || t.name().equalsIgnoreCase(k) || t.itemId.equals("gadget_" + k)) {
                return t;
            }
        }
        return null;
    }

    public static GenshinGadgetType random(Random rng) {
        GenshinGadgetType[] all = values();
        return all[rng.nextInt(all.length)];
    }
}
