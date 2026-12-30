package com.genshincraft.archive;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.entity.ReplicaEntity;
import com.genshincraft.entity.TrainingDummyEntity;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.item.GenshinGadgetItem;
import com.genshincraft.item.GenshinGadgetType;
import com.genshincraft.item.ModItems;
import com.genshincraft.world.LocalLegendManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Authoritative shared Archive encyclopedia for:
 * - Minecraft & GenshinCraft Mobs (with exact elemental damage, innate auras & drops)
 * - Vanilla & Endgame Domain Bosses (Ender Dragon, Wither, Warden, Elder Guardian, Artifact Tree, Abyssal & Stygian Domains)
 * - All 9 Elemental Shields (Vanilla Dendro Shield + 8 crafted Elemental Shields)
 *
 * Also centralizes server-side discovery recording so encountering, fighting, defeating,
 * crafting, looting, or activating any entry automatically unlocks it in the player's Archive!
 */
public final class ArchiveCatalog {

    public record MobEntry(
            String id,
            String displayName,
            Element element,
            String attackType,
            String innateAura,
            String mechanics,
            String drops,
            int accentRgb
    ) {}

    public record BossEntry(
            String id,
            String displayName,
            String category,
            String hpLabel,
            Element element,
            String mechanics,
            String counterTip,
            String rewards,
            int accentRgb
    ) {}

    public record ShieldEntry(
            String id,
            String displayName,
            Element element,
            String craftMaterial,
            String recipeHint,
            String mechanics,
            int accentRgb
    ) {}

    private static final Map<String, MobEntry> MOBS = new LinkedHashMap<>();
    private static final Map<String, BossEntry> BOSSES = new LinkedHashMap<>();
    private static final Map<String, ShieldEntry> SHIELDS = new LinkedHashMap<>();

    static {
        // ==================== ELEMENTAL & SPECIAL MOBS (30) ====================
        mob("enderman", "Enderman", Element.ABYSS, "Abyssal Melee", "Permanent Abyss Aura",
                "Carries a permanent innate Abyss aura and deals Abyssal damage. Triggers Purify (+50% DMG) with Photo, Wither with Dendro, and Abyssal Electro grouping!",
                "Ender Pearls (used to craft Abyssal Shield), Elemental Gems, Artifacts", 0xA858FF);
        mob("blaze", "Blaze", Element.PYRO, "Pyro Fireballs & Melee", "Innate Pyro",
                "Fires rapid Pyro fireballs that apply Pyro aura. Weak to Hydro (Vaporize) and Cryo (Melt).",
                "Blaze Rods (used to craft Pyro Shield), Artifacts, Elemental Gems", 0xFF6A38);
        mob("magma_cube", "Magma Cube", Element.PYRO, "Pyro Slam", "Innate Pyro",
                "Splits on death and deals Pyro slam damage. Triggers Vaporize & Melt rapidly when hit by Hydro or Cryo.",
                "Magma Cream, Artifacts, Elemental Gems", 0xFF5628);
        mob("ghast", "Ghast", Element.PYRO, "Pyro Explosive Fireball", "None",
                "Launches explosive Pyro fireballs from the air. Bow Charged Shots and Plunge/Anemo skills counter it easily.",
                "Ghast Tears, Gunpowder, Artifacts", 0xFF8C55);
        mob("stray", "Stray", Element.PHOTO, "Photo Slowness Arrows", "Innate Photo",
                "Fires radiant Photo-infused arrows that inflict Slowness and apply Photo aura (triggers Luminescence with Cryo, Ultraviolet with Electro, Purify with Abyss).",
                "Bones, Tipped Arrows, Artifacts", 0xFFF098);
        mob("shulker", "Shulker", Element.PHOTO, "Photo Levitation Bullets", "Innate Photo",
                "Fires homing Photo bullets that inflict Levitation (great setup for Plunge Attacks!). High armor while shell is closed.",
                "Shulker Shells, Artifacts, Gems", 0xFFE688);
        mob("phantom", "Phantom", Element.PHOTO, "Photo Swoop Dive", "None",
                "Nocturnal aerial hunter that dives with Photo damage (no passive Photo aura). Actively swoops down during domain and Artifact Tree challenges.",
                "Phantom Membranes (Elytra repair), Artifacts", 0xDCE8FF);
        mob("guardian", "Guardian", Element.PHOTO, "Photo Beam / Hydro Spikes", "Innate Photo",
                "Charges a piercing Photo laser beam at range while its defensive spikes retaliate with Hydro thorns damage.",
                "Prismarine Shards & Crystals, Raw Cod, Artifacts", 0x6EE8FF);
        mob("drowned", "Drowned", Element.HYDRO, "Hydro Melee & Trident", "None",
                "Aquatic undead dealing Hydro damage with melee and thrown tridents. Easily Frozen by Cryo or Electro-Charged!",
                "Copper Ingots, Nautilus Shells, Tridents, Artifacts", 0x3EC4FF);
        mob("frostbite", "Frostbite", Element.CRYO, "Cryo Freezing Strikes", "Innate Cryo",
                "Freezing undead dealing Cryo damage that applies Cryo aura and chills targets. Vulnerable to Pyro Melt.",
                "Rotten Flesh, Snowballs, Artifacts", 0x8EEBFF);
        mob("snow_golem", "Snow Golem", Element.CRYO, "Cryo Snowballs", "Innate Cryo",
                "Throws Cryo snowballs that apply Cryo aura to enemies. Melts in hot biomes or rain.",
                "Snowballs", 0xA8F2FF);
        mob("breeze", "Breeze", Element.ANEMO, "Anemo Wind Charges", "Innate Anemo",
                "Agile wind elemental firing Anemo Wind Charges that knock targets back and Swirl active auras. Deflects arrows!",
                "Breeze Rods, Artifacts, Gems", 0x6EF2C8);
        mob("creaking", "Creaking", Element.DENDRO, "Dendro Bark Strikes", "Innate Dendro",
                "Pale Garden Dendro sentinel that freezes when watched and stalks when unseen. Reacts violently with Pyro Burning or Electro Quicken!",
                "Resin Clumps (via Creaking Heart), Artifacts", 0x8CE854);
        mob("husk", "Husk", Element.GEO, "Geo Desert Strikes", "None",
                "Sun-baked desert undead dealing Geo damage and inflicting Hunger. Triggers Sandstorm with Anemo!",
                "Rotten Flesh, Artifacts", 0xE6B84C);
        mob("parched", "Parched", Element.GEO, "Geo Desert Arrows", "None",
                "Arid desert skeleton firing Geo-infused arrows that trigger Crystallize and Sandstorm interactions.",
                "Bones, Arrows, Artifacts", 0xDFAA48);
        mob("wither_skeleton", "Wither Skeleton", Element.ABYSS, "Direct Wither Reaction", "Abyssal Decay",
                "Strikes trigger the Wither reaction (Abyss + Dendro) directly, inflicting ticking Wither decay damage!",
                "Coal, Bones, Wither Skeleton Skulls, Artifacts", 0x8E54CC);
        mob("creeper", "Creeper", Element.PYRO, "Direct Overload Reaction", "Volatile",
                "Detonations trigger a direct Pyro+Electro Overload reaction blast with heavy knockback! Genshin Shields and Elemental Shields absorb the blast.",
                "Gunpowder, Artifacts", 0xFF7040);
        mob("evoker", "Evoker", Element.ABYSS, "Abyssal Fangs & Vexes", "None",
                "Summons snapping Abyssal Fangs from the ground and spawns flying Vexes. High-priority target in raids and Artifact Trees!",
                "Totem of Undying (also prevents active Genshin character KO in hand!), Emeralds, Artifacts", 0xA060FF);
        mob("witch", "Witch", Element.ABYSS, "Abyssal Potions", "None",
                "Hurls Abyssal Harming/Poison/Slowness potions and drinks healing potions when wounded. Interrupt with Freeze, Electro-Charged, or Overload.",
                "Redstone, Glowstone Dust, Sugar, Glass Bottles, Artifacts", 0xB86BFF);
        mob("endermite", "Endermite", Element.ABYSS, "Abyssal Bite", "None",
                "Tiny void parasite dealing Abyssal damage. Frequently spawns when using Ender Pearls.",
                "XP, Artifacts", 0x9C54FF);
        mob("slime", "Elemental Slime (All 9 Elements)", Element.DENDRO, "Elemental Slam", "Permanent Matching Element",
                "Spawns infused with one of ALL 9 Elements (Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro, Photo, Abyss)! Immune to its own element and splits on death.",
                "Slimeballs, Elemental Gems, Artifacts", 0x7AE868);
        mob("replica", "Abyssal Replica Clone", Element.HYDRO, "Hydro Replica Strikes", "Abyssal Echo",
                "Purple translucent echo conjured by the Abyss + Hydro (Replica) reaction! Replicates the target mob's exact model, fights for you briefly, and cannot chain-spawn another Replica.",
                "Summoned reaction echo (no drops)", 0x9E64FF);
        mob("bogged", "Bogged", Element.PHYSICAL, "Physical Poison Arrows", "None",
                "Swamp skeleton firing poisoned Physical arrows. Vulnerable to all elemental reactions.",
                "Bones, Poison Arrows, Mushrooms, Artifacts", 0x7EB868);
        mob("ravager", "Ravager", Element.PHYSICAL, "Heavy Physical Charge & Roar", "None",
                "Armored raid beast with high HP, knockback charge, and shockwave roar. Also appears as the Ancient Tree Warden in Wave 3 of Artifact Trees!",
                "Saddle, High-tier Artifacts, Elemental Shards", 0xB8A494);
        mob("piglin_brute", "Piglin Brute", Element.PHYSICAL, "Heavy Physical Axe", "None",
                "Aggressive golden-axe Nether elite that ignores gold armor and hits extremely hard. Crowd-control with Freeze or Overload.",
                "Golden Axe, Artifacts, Gems", 0xE8B848);
        mob("skeleton", "Skeleton", Element.PHYSICAL, "Physical Bow", "None",
                "Classic ranged archer firing Physical arrows. Can spawn wielding Elemental Shields or geared up during Abyssal Moon!",
                "Bones, Arrows, Artifacts", 0xD0D8E4);
        mob("zombie", "Zombie", Element.PHYSICAL, "Physical Melee", "None",
                "Classic melee undead. During Abyssal Moon nights, spawns from purple portals at 2× rate with 4× HP, 2× DMG, and heavy gear!",
                "Rotten Flesh, Iron Ingots, Artifacts", 0x72A868);
        mob("vindicator", "Vindicator", Element.PHYSICAL, "Physical Iron Axe", "None",
                "Fast axe-wielding illager capable of disabling shields with heavy cleaves.",
                "Emeralds (used for weapon ascension!), Iron Axe, Artifacts", 0x8CA0B8);
        mob("pillager", "Pillager", Element.PHYSICAL, "Physical Crossbow", "None",
                "Crossbow-wielding patrol illager. Often guards outposts and Artifact Tree waves.",
                "Arrows, Crossbow, Emeralds, Artifacts", 0x988CA8);
        mob("hoglin", "Hoglin", Element.PHYSICAL, "Physical Tusk Launch", "None",
                "Crimson Forest beast that launches targets skyward with heavy tusk uppercuts.",
                "Raw Porkchop, Leather, Artifacts", 0xD48068);

        // ==================== BOSSES & ENDGAME DOMAINS (7) ====================
        boss("ender_dragon", "Ender Dragon", "End Dimension Boss", "200+ HP", Element.ABYSS,
                "Carries a PERMANENT Abyss Aura at all times! Sweeps with Abyssal Dragon Breath clouds and aerial charges. Immune to Freeze & knockback.",
                "Use Photo attacks for Purify (+50% DMG), Dendro for Wither, or Cryo/Pyro/Hydro reactions off its permanent Abyss aura!",
                "100% Guaranteed Prototype Billet · 10% Random Genshin Gadget · Crown of Insight · Elemental Gems · 4★-5★ Artifacts",
                0xB458FF);
        boss("wither", "The Wither", "Summoned Boss", "300 HP", Element.ABYSS,
                "Fires explosive skulls that trigger the Wither reaction (Abyss + Dendro) directly! Gains Wither Armor below 50% HP (immune to arrows).",
                "Switch to melee/Elemental Skills & Bursts below 50% HP; shields & healers cleanse Wither decay safely.",
                "100% Guaranteed Prototype Billet · Nether Star (Lv.95/100 Level Break!) · 10% Random Genshin Gadget · Crown of Insight · Gems",
                0x7850A8);
        boss("warden", "The Warden", "Deep Dark Boss", "500 HP", Element.ABYSS,
                "Blind Deep Dark titan tracking vibrations and firing wall-piercing Abyssal Sonic Booms! Immune to Freeze & standard knockback.",
                "Stack thick Genshin Shields (Zhongli/Layla/Lan Yan) + high DEF/Armor; Photo triggers Purify (+50% DMG) on Abyss!",
                "Sculk Catalyst · 10% Random Genshin Gadget · Crown of Insight · Elemental Gems · High-tier Artifacts",
                0x36B4C8);
        boss("elder_guardian", "Elder Guardian", "Ocean Monument Boss", "80 HP", Element.PHOTO,
                "Inflicts Mining Fatigue, fires piercing Photo laser beams, and punishes melee strikes with Hydro spike thorns.",
                "Use Hydro/Cryo/Dendro reactions or Abyss for Purify (+50% DMG) against its innate Photo aura!",
                "Wet Sponge · Prismarine · 10% Random Genshin Gadget · Crown of Insight · Artifacts",
                0x8CE8FF);
        boss("artifact_tree", "Monumental Artifact Tree", "Nighttime Ley Line Challenge", "3 Waves (30 Mobs · 60 on Abyssal Moon)", Element.GEO,
                "Towering 17-block Petrified Irminsul Tree displaying its featured Artifact Set hologram before activation. Costs 20 Copper Ingots to awaken 3 escalating waves of elemental guardians & an Ancient Ravager Warden!",
                "Activate during an Abyssal Moon for 2× guardians (4× HP, 2× DMG) to earn 5× drops & 2× higher-tier artifact odds!",
                "Featured 5★ & 4★ Artifacts · Talent Books · Elemental Gems · 5× Loot Multiplier during Abyssal Moon",
                0xFFD966);
        boss("abyssal_domain", "Abyssal Domain", "Endgame Pocket Arena (3-Night CD)", "200 Mobs (10× HP & DMG · 20 Active)", Element.ABYSS,
                "Rare 2-block-tall see-through Overworld gate opening seamlessly into a huge sealed arena! You get 10 seconds to walk out before the gate seals until all 200 empowered vanilla + modded enemies fall (death deletes dropped items!).",
                "Bring strong AoE Crowd Control (Anemo/Freeze/Electro-Charged), healers, and shields — next mob spawns far away instantly on kill!",
                "3× Sanctifying Elixirs · 1× Abyss Core (Talents Lv.7+) · Random Treasure Bundles · All regular mob drops",
                0xC864FF);
        boss("stygian_domain", "Stygian Domain", "Endgame Boss Rush Arena (3-Night CD)", "12 Bosses (Max 4 Active Simultaneously)", Element.PYRO,
                "Rare crimson-abyssal 2-block gate leading into an expanded Boss Rush arena! After the 10-second warning timer, face 12 random Local Legends (and modded bosses if installed), up to 4 active simultaneously!",
                "Match each Local Legend's counterplay bar (Moonwheel for Wild Hunt Gray HP, Geo/Heavy interrupts, Shields for Parries, Pyro/Hydro/Dendro shield breakers)!",
                "1× Abyss Core (Talents Lv.7+) · Random Treasure Bundles · Full Local Legend & Boss loot (5★ Artifacts, Dust of Enlightenment, 10% Gadgets!)",
                0xFF5A42);

        // ==================== ELEMENTAL SHIELDS (9) ====================
        shield("dendro_shield", "Wooden Shield (Dendro)", Element.DENDRO, "Wood Planks + Iron Ingot",
                "Vanilla Minecraft Shield recipe (6 Planks + 1 Iron Ingot)",
                "Counts as the Dendro Elemental Shield! Grants 250% absorption resistance vs Dendro hits and reflects 1U Dendro aura onto melee attackers.",
                0x8AE854);
        shield("cryo_shield", "Cryo Shield", Element.CRYO, "Blocks of Ice + Iron Ingot",
                "Shield pattern using 6 Blocks of Ice + 1 Iron Ingot",
                "250% resistance against Cryo damage & reflects 1U Cryo aura onto melee attackers. Countered rapidly by Pyro.",
                0x8EEBFF);
        shield("pyro_shield", "Pyro Shield", Element.PYRO, "Blaze Rods + Iron Ingot",
                "Shield pattern using 6 Blaze Rods + 1 Iron Ingot",
                "250% resistance against Pyro damage & reflects 1U Pyro aura onto melee attackers. Countered rapidly by Hydro.",
                0xFF6A38);
        shield("hydro_shield", "Hydro Shield", Element.HYDRO, "Water Buckets + Iron Ingot",
                "Shield pattern using 6 Water Buckets + 1 Iron Ingot",
                "250% resistance against Hydro damage & reflects 1U Hydro aura onto melee attackers. Countered rapidly by Dendro & Cryo.",
                0x3CC4FF);
        shield("geo_shield", "Geo Shield", Element.GEO, "Cobblestone / Deepslate + Iron Ingot",
                "Shield pattern using 6 Cobblestone or Cobbled Deepslate + 1 Iron Ingot",
                "250% resistance against Geo damage & reflects 1U Geo aura onto melee attackers. Countered by Geo & Heavy/Blunt hits.",
                0xF0C248);
        shield("electro_shield", "Electro Shield", Element.ELECTRO, "Redstone + Iron Ingot",
                "Shield pattern using 6 Redstone Dust + 1 Iron Ingot",
                "250% resistance against Electro damage & reflects 1U Electro aura onto melee attackers. Countered by Cryo & Pyro.",
                0xC878FF);
        shield("anemo_shield", "Anemo Shield", Element.ANEMO, "Feathers + Iron Ingot",
                "Shield pattern using 6 Feathers + 1 Iron Ingot",
                "250% resistance against Anemo damage & reflects 1U Anemo aura onto melee attackers.",
                0x6EF2C8);
        shield("abyssal_shield", "Abyssal Shield", Element.ABYSS, "Ender Pearls + Iron Ingot",
                "Shield pattern using 6 Ender Pearls + 1 Iron Ingot",
                "250% resistance against Abyssal damage & reflects 1U Abyss aura onto melee attackers. Countered rapidly by Photo.",
                0xA858FF);
        shield("photo_shield", "Photo Shield", Element.PHOTO, "Glowstone + Iron Ingot",
                "Shield pattern using 6 Glowstone + 1 Iron Ingot",
                "250% resistance against Photo damage & reflects 1U Photo aura onto melee attackers. Countered rapidly by Abyss.",
                0xFFF098);
    }

    private static void mob(String id, String name, Element el, String atk, String aura, String mech, String drops, int rgb) {
        MOBS.put(id, new MobEntry(id, name, el, atk, aura, mech, drops, rgb));
    }

    private static void boss(String id, String name, String cat, String hp, Element el, String mech, String counter, String rewards, int rgb) {
        BOSSES.put(id, new BossEntry(id, name, cat, hp, el, mech, counter, rewards, rgb));
    }

    private static void shield(String id, String name, Element el, String mat, String recipe, String mech, int rgb) {
        SHIELDS.put(id, new ShieldEntry(id, name, el, mat, recipe, mech, rgb));
    }

    private ArchiveCatalog() {}

    public static List<MobEntry> allMobs() {
        return Collections.unmodifiableList(List.copyOf(MOBS.values()));
    }

    public static List<BossEntry> allBosses() {
        return Collections.unmodifiableList(List.copyOf(BOSSES.values()));
    }

    public static List<ShieldEntry> allShields() {
        return Collections.unmodifiableList(List.copyOf(SHIELDS.values()));
    }

    public static MobEntry getMob(String id) {
        return id == null ? null : MOBS.get(id.toLowerCase(Locale.ROOT));
    }

    public static BossEntry getBoss(String id) {
        return id == null ? null : BOSSES.get(id.toLowerCase(Locale.ROOT));
    }

    public static ShieldEntry getShield(String id) {
        return id == null ? null : SHIELDS.get(id.toLowerCase(Locale.ROOT));
    }

    public static Item shieldItemFor(String shieldId) {
        if (shieldId == null) return Items.SHIELD;
        return switch (shieldId) {
            case "cryo_shield" -> ModItems.CRYO_SHIELD;
            case "pyro_shield" -> ModItems.PYRO_SHIELD;
            case "hydro_shield" -> ModItems.HYDRO_SHIELD;
            case "geo_shield" -> ModItems.GEO_SHIELD;
            case "electro_shield" -> ModItems.ELECTRO_SHIELD;
            case "anemo_shield" -> ModItems.ANEMO_SHIELD;
            case "abyssal_shield" -> ModItems.ABYSSAL_SHIELD;
            case "photo_shield" -> ModItems.PHOTO_SHIELD;
            default -> Items.SHIELD;
        };
    }

    public static String shieldIdForItem(Item item) {
        if (item == null) return null;
        if (item == Items.SHIELD) return "dendro_shield";
        if (item == ModItems.CRYO_SHIELD) return "cryo_shield";
        if (item == ModItems.PYRO_SHIELD) return "pyro_shield";
        if (item == ModItems.HYDRO_SHIELD) return "hydro_shield";
        if (item == ModItems.GEO_SHIELD) return "geo_shield";
        if (item == ModItems.ELECTRO_SHIELD) return "electro_shield";
        if (item == ModItems.ANEMO_SHIELD) return "anemo_shield";
        if (item == ModItems.ABYSSAL_SHIELD) return "abyssal_shield";
        if (item == ModItems.PHOTO_SHIELD) return "photo_shield";
        return null;
    }

    /** Records an encountered/attacked/defeated entity into the player's Archive (Local Legend, Boss, or Mob). */
    public static boolean recordEntityEncounter(ServerPlayer player, LivingEntity entity, boolean announce) {
        if (player == null || entity == null || entity instanceof Player || entity instanceof TrainingDummyEntity) {
            return false;
        }
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);

        // 1. Local Legends take highest precedence!
        if (LocalLegendManager.isLocalLegend(entity)) {
            LocalLegendManager.LegendType type = LocalLegendManager.parseTypeTag(entity.entityTags());
            if (type != null) {
                return recordLocalLegendDiscovery(player, data, type.id, type.displayName, announce);
            }
        }

        // 2. Vanilla Bosses
        if (entity instanceof EnderDragon) return recordBossDiscovery(player, "ender_dragon", announce);
        if (entity instanceof WitherBoss) return recordBossDiscovery(player, "wither", announce);
        if (entity instanceof Warden) return recordBossDiscovery(player, "warden", announce);
        if (entity instanceof ElderGuardian) return recordBossDiscovery(player, "elder_guardian", announce);

        // 3. Special GenshinCraft / Minecraft Mobs
        String mobId = resolveMobId(entity);
        if (mobId != null && MOBS.containsKey(mobId)) {
            if (data.discoverMob(mobId)) {
                if (announce) {
                    MobEntry me = MOBS.get(mobId);
                    player.sendOverlayMessage(Component.literal("✦ Archive Unlocked [Mob]: " + me.displayName())
                            .withStyle(s -> s.withColor(me.accentRgb())));
                }
                return true;
            }
        }
        return false;
    }

    public static String resolveMobId(LivingEntity entity) {
        if (entity == null) return null;
        if (entity instanceof ReplicaEntity) return "replica";
        if (entity instanceof Slime || entity instanceof ElementalSlimeAccess) return "slime";
        Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (key == null) return null;
        String path = key.getPath().toLowerCase(Locale.ROOT);
        if (MOBS.containsKey(path)) return path;
        if ("zombie_villager".equals(path) || "zombified_piglin".equals(path)) return "zombie";
        if ("piglin".equals(path)) return "piglin_brute";
        return null;
    }

    public static boolean recordBossDiscovery(ServerPlayer player, String bossId) {
        return recordBossDiscovery(player, bossId, true);
    }

    public static boolean recordBossDiscovery(ServerPlayer player, String bossId, boolean announce) {
        if (player == null || bossId == null || !BOSSES.containsKey(bossId)) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.discoverBoss(bossId)) {
            if (announce) {
                BossEntry be = BOSSES.get(bossId);
                player.sendSystemMessage(Component.literal("✦ Archive Unlocked [Boss]: " + be.displayName() + "!")
                        .withStyle(s -> s.withColor(be.accentRgb())));
            }
            return true;
        }
        return false;
    }

    public static boolean recordLocalLegendDiscovery(ServerPlayer player, PlayerGenshinData data,
                                                     String legendId, String displayName, boolean announce) {
        if (player == null || data == null || legendId == null || legendId.isBlank()) return false;
        if (data.discoverLocalLegend(legendId)) {
            if (announce) {
                player.sendSystemMessage(Component.literal("✦ Archive Unlocked [Local Legend]: " + displayName + "!")
                        .withStyle(s -> s.withColor(0xFFD966)));
            }
            return true;
        }
        return false;
    }

    public static boolean recordGadgetDiscovery(ServerPlayer player, GenshinGadgetType type, boolean announce) {
        if (player == null || type == null) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.discoverGadget(type.itemId)) {
            if (announce) {
                player.sendSystemMessage(Component.literal("✦ Archive Unlocked [Gadget]: " + type.displayName + "!")
                        .withStyle(s -> s.withColor(type.accentRgb)));
            }
            return true;
        }
        return false;
    }

    /** Scans the player's inventory + owned Genshin weapons & artifacts to unlock all possessed Gear & Gadgets cleanly. */
    public static boolean syncAllPlayerDiscoveries(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null) return false;
        boolean changed = data.syncOwnedCollectionDiscoveries();
        if (scanInventoryDiscoveries(player, data)) {
            changed = true;
        }
        return changed;
    }

    public static boolean scanInventoryDiscoveries(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null) return false;
        boolean changed = false;
        Inventory inv = player.getInventory();
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            Item item = st.getItem();
            if (item instanceof GenshinGadgetItem gi) {
                if (data.discoverGadget(gi.getGadgetType().itemId)) {
                    changed = true;
                }
            } else {
                String shieldId = shieldIdForItem(item);
                if (shieldId != null && data.discoverShield(shieldId)) {
                    changed = true;
                }
            }
        }
        return changed;
    }
}
