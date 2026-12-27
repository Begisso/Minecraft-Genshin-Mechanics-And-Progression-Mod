package com.genshincraft.economy;

import com.genshincraft.character.WeaponType;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Vanilla-friendly Minecraft progression mapping:
 * - Nether Quartz = 1 Hero's Wit (Purple Book = 20,000 Character EXP!)
 * - Copper Nugget (vanilla 26.4.1!) = Resin (20 Copper Nuggets open a Nighttime Artifact Tree!)
 * - Gold = Mora (1 Gold Nugget = 10,000 Mora)
 * - Redstone Dust = 625 pure Artifact EXP (16 Redstone = 10,000 EXP!); Amethyst Shard = 2,500 Artifact EXP (4 = 10,000 EXP, 4x per item!)
 * - Glowstone Dust = Weapon EXP (8 -> +5 Lv); Amethyst Shard = 10x Weapon EXP (1 -> +6 Lv!)
 * - Monster drops by Element for Character Ascension & Talents (NO boss mats needed!)
 */
public final class MinecraftProgressionMaterials {
    public static final int QUARTZ_CHAR_EXP = 20_000;               // 1 Nether Quartz = 1 Purple Book (Hero's Wit)!
    public static final int ARTIFACT_TREE_COPPER_NUGGET_COST = 20;  // 20 vanilla Copper Nuggets to open Artifact Tree!
    public static final int REDSTONE_ARTIFACT_BATCH = 16;           // 16 Redstone Dust per click -> 10,000 Artifact EXP!
    public static final int REDSTONE_EXP_PER_DUST = 625;            // 16 * 625 = 10,000 pure Artifact EXP!
    public static final int REDSTONE_ARTIFACT_BATCH_EXP = REDSTONE_ARTIFACT_BATCH * REDSTONE_EXP_PER_DUST;
    public static final int AMETHYST_ARTIFACT_BATCH = 4;            // 4 Amethyst Shards per click -> 10,000 Artifact EXP!
    public static final int AMETHYST_ARTIFACT_EXP_PER_SHARD = 2500; // 4x pure Artifact EXP per item!
    public static final int GLOWSTONE_PER_WEAPON_UPGRADE = 8;       // 8 Glowstone -> +5 levels
    public static final int AMETHYST_WEAPON_LEVELS_PER_SHARD = 6;   // 1 Amethyst -> +6 levels (~10x Glowstone!)
    public static final int PROTOTYPE_IRON_BLOCKS = 50;
    public static final int PROTOTYPE_COAL_BLOCKS = 50;

    /** Exact vanilla Minecraft total XP required to reach Player Level 70 (12,895 XP). */
    public static final int MC_PLAYER_LEVEL_70_XP = mcTotalXpForLevel(70);

    /** Exact total GenshinCraft Character EXP required from Lv.1 to Lv.90 (8,359,930 EXP). */
    public static final int TOTAL_CHAR_EXP_LV1_TO_90 = computeTotalCharExpToLevel(90);

    private MinecraftProgressionMaterials() {}

    /** Exact vanilla Minecraft total XP points required to reach {@code mcLevel} from Level 0. */
    public static int mcTotalXpForLevel(int mcLevel) {
        if (mcLevel <= 0) return 0;
        if (mcLevel <= 16) return mcLevel * mcLevel + 6 * mcLevel;
        if (mcLevel <= 31) return (int) Math.round(2.5 * mcLevel * mcLevel - 40.5 * mcLevel + 360.0);
        return (int) Math.round(4.5 * mcLevel * mcLevel - 162.5 * mcLevel + 2220.0);
    }

    /** Exact total Character EXP required to level from Lv.1 up to {@code targetLevel} (max 90). */
    public static int computeTotalCharExpToLevel(int targetLevel) {
        int cap = Math.max(1, Math.min(90, targetLevel));
        int sum = 0;
        for (int lv = 1; lv < cap; lv++) {
            sum += charExpForNextLevel(lv);
        }
        return sum;
    }

    /**
     * Converts vanilla Minecraft XP points earned from any Minecraft XP source (mobs, ores, smelting,
     * breeding, fishing, trading, XP orbs, etc.) into Genshin Character EXP calibrated strictly so that
     * vanilla Level 70 total XP (12,895 pts) matches Lv.1->90 Genshin Character EXP (8,359,930 EXP),
     * keeping both the vanilla Minecraft XP curve and Genshin's Lv.1->90 curve completely intact & independent!
     */
    public static int charExpFromMinecraftXp(int mcXpPoints) {
        if (mcXpPoints <= 0) return 0;
        return (int) Math.round((double) mcXpPoints * TOTAL_CHAR_EXP_LV1_TO_90 / MC_PLAYER_LEVEL_70_XP);
    }

    /**
     * Authentic Genshin Impact Character EXP required to advance from {@code level} to {@code level + 1}.
     * Matches real Genshin purple-book (Hero's Wit = 20,000 EXP) counts closely:
     * - Lv.1->20  ~  6 Quartz (120k)
     * - Lv.20->40 ~ 29 Quartz (578k)
     * - Lv.40->50 ~ 29 Quartz (579k)
     * - Lv.50->60 ~ 43 Quartz (854k)
     * - Lv.60->70 ~ 60 Quartz (1.20M)
     * - Lv.70->80 ~ 81 Quartz (1.61M)
     * - Lv.80->90 ~171 Quartz (3.42M)
     * Total Lv.1->90 ~ 419 Quartz (exact Genshin Hero's Wit count!).
     */
    public static int charExpForNextLevel(int level) {
        if (level < 1) level = 1;
        if (level >= 90) return 0;
        if (level < 20) return 1_000 + (level - 1) * 580;           // ~120k over 19 levels (~6 Quartz)
        if (level < 40) return 14_500 + (level - 20) * 1_515;       // ~578k over 20 levels (~29 Quartz)
        if (level < 50) return 46_000 + (level - 40) * 2_645;       // ~579k over 10 levels (~29 Quartz)
        if (level < 60) return 71_000 + (level - 50) * 3_200;       // ~854k over 10 levels (~43 Quartz)
        if (level < 70) return 102_000 + (level - 60) * 3_910;      // ~1.196M over 10 levels (~60 Quartz)
        if (level < 80) return 138_000 + (level - 70) * 5_155;      // ~1.612M over 10 levels (~81 Quartz)
        return 205_000 + (level - 80) * 30_510;                     // ~3.423M over 10 levels (~171 Quartz)
    }

    /** Returns the Minecraft monster drop required for this element's Ascensions & Talents. */
    public static Item monsterDropFor(Element element) {
        return switch (element) {
            case PYRO -> Items.BLAZE_POWDER;
            case HYDRO -> Items.SLIME_BALL;
            case CRYO -> Items.BONE;
            case ELECTRO -> Items.GUNPOWDER;
            case ANEMO -> Items.STRING;
            case GEO -> Items.ROTTEN_FLESH;
            case DENDRO -> Items.SPIDER_EYE;
            case PHOTO -> Items.PHANTOM_MEMBRANE;
            case ABYSS -> Items.ENDER_PEARL;
            case PHYSICAL -> Items.ROTTEN_FLESH;
        };
    }

    public static String monsterDropNameFor(Element element) {
        return switch (element) {
            case PYRO -> "Blaze Powder";
            case HYDRO -> "Slimeball";
            case CRYO -> "Bone";
            case ELECTRO -> "Gunpowder";
            case ANEMO -> "String";
            case GEO -> "Rotten Flesh";
            case DENDRO -> "Spider Eye";
            case PHOTO -> "Phantom Membrane";
            case ABYSS -> "Ender Pearl";
            case PHYSICAL -> "Rotten Flesh";
        };
    }

    public static int ascensionMonsterDropCost(int currentAscension) {
        return 4 * (Math.max(0, currentAscension) + 1);
    }

    /**
     * Boss Ascension material replaced by vanilla Lapis Lazuli Blocks:
     * Asc 0->1: 0, Asc 1->2: 2, Asc 2->3: 4, Asc 3->4: 8, Asc 4->5: 12, Asc 5->6: 20
     * Total from Lv.1 to Lv.90 = 46 Lapis Lazuli Blocks (exact Genshin boss material schedule!).
     */
    public static int ascensionLapisBlockCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 0;
            case 1 -> 2;
            case 2 -> 4;
            case 3 -> 8;
            case 4 -> 12;
            case 5 -> 20;
            default -> 0;
        };
    }

    public record LocalSpecialty(java.util.function.Supplier<Item> itemSupplier, String name) {
        public Item item() {
            return itemSupplier.get();
        }
    }

    private static final LocalSpecialty[] LOCAL_SPECIALTIES = {
            new LocalSpecialty(() -> Items.DANDELION, "Dandelion"),
            new LocalSpecialty(() -> Items.POPPY, "Poppy"),
            new LocalSpecialty(() -> Items.BLUE_ORCHID, "Blue Orchid"),
            new LocalSpecialty(() -> Items.ALLIUM, "Allium"),
            new LocalSpecialty(() -> Items.AZURE_BLUET, "Azure Bluet"),
            new LocalSpecialty(() -> Items.RED_TULIP, "Red Tulip"),
            new LocalSpecialty(() -> Items.ORANGE_TULIP, "Orange Tulip"),
            new LocalSpecialty(() -> Items.WHITE_TULIP, "White Tulip"),
            new LocalSpecialty(() -> Items.PINK_TULIP, "Pink Tulip"),
            new LocalSpecialty(() -> Items.OXEYE_DAISY, "Oxeye Daisy"),
            new LocalSpecialty(() -> Items.CORNFLOWER, "Cornflower"),
            new LocalSpecialty(() -> Items.LILY_OF_THE_VALLEY, "Lily of the Valley"),
            new LocalSpecialty(() -> Items.SUNFLOWER, "Sunflower"),
            new LocalSpecialty(() -> Items.LILAC, "Lilac"),
            new LocalSpecialty(() -> Items.ROSE_BUSH, "Rose Bush"),
            new LocalSpecialty(() -> Items.PEONY, "Peony"),
            new LocalSpecialty(() -> Items.PINK_PETALS, "Pink Petals"),
            new LocalSpecialty(() -> Items.RED_MUSHROOM, "Red Mushroom"),
            new LocalSpecialty(() -> Items.BROWN_MUSHROOM, "Brown Mushroom"),
            new LocalSpecialty(() -> Items.LILY_PAD, "Lily Pad"),
            new LocalSpecialty(() -> Items.CRIMSON_FUNGUS, "Crimson Fungus"),
            new LocalSpecialty(() -> Items.WARPED_FUNGUS, "Warped Fungus"),
            new LocalSpecialty(() -> Items.NETHER_SPROUTS, "Nether Sprouts"),
            new LocalSpecialty(() -> Items.GLOW_BERRIES, "Glow Berries"),
            new LocalSpecialty(() -> Items.SWEET_BERRIES, "Sweet Berries"),
            new LocalSpecialty(() -> Items.SEA_PICKLE, "Sea Pickle")
    };

    /**
     * Deterministically assigns each character a random vanilla Minecraft collectible Local Specialty
     * (flowers, mushrooms, lily pads, crimson/warped fungi, nether sprouts, berries, etc.).
     */
    public static LocalSpecialty localSpecialtyFor(String characterId) {
        if ("barbara".equals(characterId)) {
            return new LocalSpecialty(() -> Items.BROWN_MUSHROOM, "Brown Mushroom");
        }
        int h = (characterId == null ? 0 : characterId.hashCode());
        // Mix bits for uniform distribution across all characters
        h ^= (h >>> 16);
        h *= 0x45d9f3b;
        h ^= (h >>> 16);
        return LOCAL_SPECIALTIES[Math.floorMod(h, LOCAL_SPECIALTIES.length)];
    }

    /**
     * Authentic Genshin Impact 168 Local Specialty Ascension Schedule:
     * Asc 0->1: 3, Asc 1->2: 10, Asc 2->3: 20, Asc 3->4: 30, Asc 4->5: 45, Asc 5->6: 60.
     * Total from Asc 0 to final Ascension = 168!
     */
    public static int ascensionSpecialtyCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 3;
            case 1 -> 10;
            case 2 -> 20;
            case 3 -> 30;
            case 4 -> 45;
            case 5 -> 60;
            default -> 0;
        };
    }

    public static int talentMonsterDropCost(int currentTalentLevel) {
        return 3 * Math.max(1, currentTalentLevel);
    }

    /**
     * Abyss Core cost replacing Weekly Boss materials for upgrading Talents past Lv.6:
     * Lv.1->6: 0 | Lv.6->7: 1 | Lv.7->8: 1 | Lv.8->9: 2 | Lv.9->10: 2 (Total 6 Abyss Cores to crown a Talent!).
     */
    public static int talentAbyssCoreCost(int currentTalentLevel) {
        return switch (currentTalentLevel) {
            case 6, 7 -> 1;
            case 8, 9 -> 2;
            default -> 0;
        };
    }

    // === 4-TIER ELEMENTAL ASCENSION GEMS (Grains -> Shards -> Stones -> Gems) & DUST OF AZOTH POWDER ===
    public static final int TIER_GRAIN = 0; // Sliver
    public static final int TIER_SHARD = 1; // Fragment
    public static final int TIER_STONE = 2; // Chunk
    public static final int TIER_GEM   = 3; // Gemstone
    public static final int GEM_TIER_COUNT = 4;

    public static String gemTierName(int tier) {
        return switch (tier) {
            case TIER_GRAIN -> "Grain";
            case TIER_SHARD -> "Shard";
            case TIER_STONE -> "Stone";
            case TIER_GEM -> "Gem";
            default -> "Grain";
        };
    }

    public static String gemTierPlural(int tier) {
        return switch (tier) {
            case TIER_GRAIN -> "Grains";
            case TIER_SHARD -> "Shards";
            case TIER_STONE -> "Stones";
            case TIER_GEM -> "Gems";
            default -> "Grains";
        };
    }

    public static String gemTierShort(int tier) {
        return switch (tier) {
            case TIER_GRAIN -> "Gr";
            case TIER_SHARD -> "Sh";
            case TIER_STONE -> "St";
            case TIER_GEM -> "Gm";
            default -> "Gr";
        };
    }

    /** Authentic Genshin Impact Ascension Gem Tier schedule (Asc 0->1 Grain, 1->3 Shard, 3->5 Stone, 5->6 Gem). */
    public static int ascensionGemTier(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> TIER_GRAIN;
            case 1, 2 -> TIER_SHARD;
            case 3, 4 -> TIER_STONE;
            default -> TIER_GEM;
        };
    }

    /** Authentic Genshin Impact Ascension Gem count schedule: 1 Grain -> 3 Shards -> 6 Shards -> 3 Stones -> 6 Stones -> 6 Gems. */
    public static int ascensionGemCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 1;
            case 1 -> 3;
            case 2 -> 6;
            case 3 -> 3;
            case 4 -> 6;
            case 5 -> 6;
            default -> 0;
        };
    }

    /** Authentic Genshin Dust of Azoth Powder cost per gem converted: 1 (Grain), 3 (Shard), 9 (Stone), 27 (Gem). */
    public static int powderCostForTier(int tier) {
        return switch (tier) {
            case TIER_GRAIN -> 1;
            case TIER_SHARD -> 3;
            case TIER_STONE -> 9;
            case TIER_GEM -> 27;
            default -> 1;
        };
    }

    /** Crafts 3 of {@code fromTier} into +1 of {@code fromTier + 1} for {@code element}. */
    public static boolean craftNextGemTier(PlayerGenshinData data, Element element, int fromTier) {
        if (data == null || element == null || element == Element.PHYSICAL) return false;
        if (fromTier < TIER_GRAIN || fromTier >= TIER_GEM) return false;
        if (data.getGemCount(element, fromTier) < 3) return false;
        data.consumeGems(element, fromTier, 3);
        data.addGems(element, fromTier + 1, 1);
        return true;
    }

    /**
     * Converts 1 Elemental Gem of {@code tier} from the player's highest-stock OTHER element into +1 of {@code target},
     * spending Dust of Azoth Powder (1 / 3 / 9 / 27 by tier). Returns the consumed donor Element, or null if impossible.
     */
    public static Element convertGemWithPowder(PlayerGenshinData data, Element target, int tier, boolean creative) {
        if (data == null || target == null || target == Element.PHYSICAL) return null;
        if (tier < TIER_GRAIN || tier > TIER_GEM) return null;
        int powderCost = powderCostForTier(tier);
        if (!creative && data.dustOfAzoth < powderCost) return null;
        Element donor = null;
        int bestCount = 0;
        for (Element el : Element.sevenElements()) {
            if (el == target) continue;
            int cnt = data.getGemCount(el, tier);
            if (cnt > bestCount) {
                bestCount = cnt;
                donor = el;
            }
        }
        if (donor == null || bestCount <= 0) return null;
        data.consumeGems(donor, tier, 1);
        data.addGems(target, tier, 1);
        if (!creative) {
            data.dustOfAzoth -= powderCost;
        }
        return donor;
    }

    // === WEAPON ASCENSION MATERIALS (Asc 0->1 through Asc 5->6, vanilla Minecraft materials!) ===
    public static Item weaponAscensionMetal(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> Items.COPPER_INGOT;
            case 1, 2 -> Items.IRON_INGOT;
            case 3 -> Items.GOLD_INGOT;
            default -> Items.DIAMOND;
        };
    }

    public static String weaponAscensionMetalName(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> "Copper Ingot";
            case 1, 2 -> "Iron Ingot";
            case 3 -> "Gold Ingot";
            default -> "Diamond";
        };
    }

    public static int weaponAscensionMetalCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 4;
            case 1 -> 6;
            case 2 -> 10;
            case 3 -> 8;
            case 4 -> 4;
            case 5 -> 8;
            default -> 0;
        };
    }

    public static Item weaponAscensionDrop(WeaponType type) {
        return switch (type) {
            case SWORD -> Items.BONE;
            case CLAYMORE -> Items.ROTTEN_FLESH;
            case POLEARM -> Items.STRING;
            case BOW -> Items.GUNPOWDER;
            case CATALYST -> Items.SPIDER_EYE;
        };
    }

    public static String weaponAscensionDropName(WeaponType type) {
        return switch (type) {
            case SWORD -> "Bone";
            case CLAYMORE -> "Rotten Flesh";
            case POLEARM -> "String";
            case BOW -> "Gunpowder";
            case CATALYST -> "Spider Eye";
        };
    }

    public static int weaponAscensionDropCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 3;
            case 1 -> 6;
            case 2 -> 9;
            case 3 -> 12;
            case 4 -> 16;
            case 5 -> 20;
            default -> 0;
        };
    }

    /** Emeralds required to ascend ALL weapons across every Ascension tier (Asc 0->1 through Asc 5->6). */
    public static int weaponAscensionEmeraldCost(int currentAscension) {
        return switch (currentAscension) {
            case 0 -> 2;
            case 1 -> 4;
            case 2 -> 6;
            case 3 -> 10;
            case 4 -> 14;
            case 5 -> 20;
            default -> 0;
        };
    }

    public static long weaponAscensionMoraCost(int currentAscension) {
        return (Math.max(0, currentAscension) + 1) * 10_000L;
    }
}
