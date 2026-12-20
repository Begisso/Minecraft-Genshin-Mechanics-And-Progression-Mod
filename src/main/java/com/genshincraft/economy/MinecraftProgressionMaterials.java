package com.genshincraft.economy;

import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * Vanilla-friendly Minecraft progression mapping:
 * - Nether Quartz = 1 Hero's Wit (Purple Book = 20,000 Character EXP!)
 * - Copper Nugget (vanilla 26.4.1!) = Resin (20 Copper Nuggets open a Nighttime Artifact Tree!)
 * - Gold = Mora (1 Gold Nugget = 10,000 Mora)
 * - Redstone Dust = 250 pure Artifact EXP; Amethyst Shard = 2,500 Artifact EXP (10x!)
 * - Glowstone Dust = Weapon EXP (8 -> +5 Lv); Amethyst Shard = 10x Weapon EXP (1 -> +6 Lv!)
 * - Monster drops by Element for Character Ascension & Talents (NO boss mats needed!)
 */
public final class MinecraftProgressionMaterials {
    public static final int QUARTZ_CHAR_EXP = 20_000;               // 1 Nether Quartz = 1 Purple Book (Hero's Wit)!
    public static final int ARTIFACT_TREE_COPPER_NUGGET_COST = 20;  // 20 vanilla Copper Nuggets to open Artifact Tree!
    public static final int REDSTONE_EXP_PER_DUST = 250;
    public static final int AMETHYST_ARTIFACT_EXP_PER_SHARD = 2500; // 10x pure EXP!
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
     * Rolls an Elemental Ascension Stone (Gem) drop when mining natural vanilla Minecraft ores (non-Silk-Touch!).
     * Every element has accessible early- and mid-game natural ore sources.
     */
    public static Element rollOreGemDrop(BlockState state, Random rng) {
        if (state == null || rng == null) return null;
        if (state.is(Blocks.ANCIENT_DEBRIS)) return Element.PYRO;
        if (state.is(Blocks.NETHER_GOLD_ORE)) return rng.nextDouble() < 0.25 ? Element.PYRO : null;
        if (state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE)) {
            return rng.nextDouble() < 0.10 ? Element.PYRO : null;
        }
        if (state.is(Blocks.LAPIS_ORE) || state.is(Blocks.DEEPSLATE_LAPIS_ORE)) {
            return rng.nextDouble() < 0.35 ? Element.HYDRO : null;
        }
        if (state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)) {
            return rng.nextDouble() < 0.22 ? Element.ELECTRO : null;
        }
        if (state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE)) {
            return rng.nextDouble() < 0.12 ? Element.GEO : null;
        }
        if (state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE)) {
            return rng.nextDouble() < 0.25 ? Element.GEO : null;
        }
        if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)) {
            return rng.nextDouble() < 0.55 ? Element.CRYO : null;
        }
        if (state.is(Blocks.AMETHYST_CLUSTER)) {
            return rng.nextDouble() < 0.28 ? Element.CRYO : null;
        }
        if (state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE)) {
            return rng.nextDouble() < 0.65 ? Element.DENDRO : null;
        }
        if (state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)) {
            double r = rng.nextDouble();
            if (r < 0.10) return Element.ANEMO;
            if (r < 0.18) return Element.DENDRO;
            return null;
        }
        if (state.is(Blocks.NETHER_QUARTZ_ORE)) {
            double r = rng.nextDouble();
            if (r < 0.10) return Element.ANEMO;
            if (r < 0.18) return Element.CRYO;
            return null;
        }
        return null;
    }

    public static String gemOreHintFor(Element el) {
        return switch (el) {
            case PYRO -> "Coal / Nether Gold Ore";
            case HYDRO -> "Lapis Lazuli Ore";
            case CRYO -> "Diamond Ore / Amethyst Cluster";
            case ELECTRO -> "Redstone Ore";
            case ANEMO -> "Copper / Quartz Ore";
            case GEO -> "Iron / Gold Ore";
            case DENDRO -> "Emerald / Copper Ore";
            default -> "Ores";
        };
    }

    /**
     * Dust of Azoth–style Elemental Gem Transmutation: converts 1 Gem from the player's highest-stock
     * OTHER element into +1 Gem of {@code target}. Returns the consumed source Element, or null if none available.
     */
    public static Element transmuteGem(PlayerGenshinData data, Element target) {
        if (data == null || target == null || target == Element.PHYSICAL) return null;
        Element donor = null;
        int bestCount = 0;
        for (Element el : Element.sevenElements()) {
            if (el == target) continue;
            int cnt = data.elementalGems.getOrDefault(el, 0);
            if (cnt > bestCount) {
                bestCount = cnt;
                donor = el;
            }
        }
        if (donor == null || bestCount <= 0) return null;
        data.elementalGems.put(donor, bestCount - 1);
        data.elementalGems.merge(target, 1, Integer::sum);
        return donor;
    }
}
