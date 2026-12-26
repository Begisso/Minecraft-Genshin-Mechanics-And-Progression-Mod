package com.genshincraft.character;

import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure gameplay rules for:
 * 1) Ningguang Ore X-Ray Passive (Trove Marvel): scan distance & visible ore tiers increase at EVERY ascension (0..6);
 *    at Asc 6 (final ascension), reveals Ancient Debris (Netherite) and ANY modded ores!
 * 2) Regional Local Specialty Radar characters: highlight their region's local specialty blocks far away (60 blocks)!
 * 3) Baizhu Herbal Nourishment: identifies harvestable world-gen plants (once per plant, world-gen only!).
 * 4) Wanderer E Creative Flight Kuugoryoku drain rates (1x base, 2x Shift speedup, 4x ascending!).
 */
public final class WorldSenseRules {
    private WorldSenseRules() {}

    public static final int SPECIALTY_RADAR_RADIUS = 60;
    public static final float WANDERER_BASE_DRAIN_PER_TICK = 0.50f;
    public static final float WANDERER_NORMAL_FLY_SPEED = 0.05f;
    public static final float WANDERER_BOOST_FLY_SPEED = 0.10f;

    // ==================== 1. NINGGUANG ORE X-RAY (ASCENSION 0..6) ====================

    /** Scan radius (in blocks) for Ningguang's Ore X-Ray passive, scaling cleanly with Ascension 0..6. */
    public static int ningguangOreScanRadius(int ascension) {
        int asc = Math.max(0, Math.min(6, ascension));
        return switch (asc) {
            case 0 -> 12;
            case 1 -> 16;
            case 2 -> 20;
            case 3 -> 24;
            case 4 -> 28;
            case 5 -> 32;
            default -> 38; // Asc 6 (final ascension!)
        };
    }

    /**
     * Returns the minimum Ningguang Ascension level (0..6) required to X-ray a block by registry ID,
     * or -1 if the block is NOT an ore.
     * - Asc 0: Coal, Copper
     * - Asc 1: Iron, Lapis
     * - Asc 2: Gold, Redstone, Nether Quartz, Nether Gold
     * - Asc 3: Emerald
     * - Asc 4: Diamond
     * - Asc 5: Amethyst Cluster / Budding Amethyst / Raw Ore Blocks
     * - Asc 6: Ancient Debris (Netherite) + ANY other modded ores!
     */
    public static int requiredAscensionForOreId(String namespace, String path) {
        if (path == null || path.isEmpty()) return -1;
        String ns = namespace == null ? "minecraft" : namespace.toLowerCase(Locale.ROOT);
        String p = path.toLowerCase(Locale.ROOT);

        if ("minecraft".equals(ns)) {
            if (p.equals("coal_ore") || p.equals("deepslate_coal_ore")
                    || p.equals("copper_ore") || p.equals("deepslate_copper_ore")) return 0;
            if (p.equals("iron_ore") || p.equals("deepslate_iron_ore")
                    || p.equals("lapis_ore") || p.equals("deepslate_lapis_ore")) return 1;
            if (p.equals("gold_ore") || p.equals("deepslate_gold_ore") || p.equals("nether_gold_ore")
                    || p.equals("redstone_ore") || p.equals("deepslate_redstone_ore")
                    || p.equals("nether_quartz_ore")) return 2;
            if (p.equals("emerald_ore") || p.equals("deepslate_emerald_ore")) return 3;
            if (p.equals("diamond_ore") || p.equals("deepslate_diamond_ore")) return 4;
            if (p.equals("budding_amethyst") || p.equals("amethyst_cluster")
                    || p.equals("raw_iron_block") || p.equals("raw_gold_block") || p.equals("raw_copper_block")) return 5;
            if (p.equals("ancient_debris") || p.equals("netherite_block")) return 6;
            return -1;
        }

        // Modded ores (ANY non-vanilla namespace!) — unlocked at Final Ascension (Asc 6)!
        if (p.contains("_ore") || p.startsWith("ore_") || p.endsWith("ore")
                || p.contains("ancient_debris") || p.contains("netherite")) {
            return 6;
        }
        return -1;
    }

    /** Returns true if Ningguang at {@code ascension} can X-ray this block state. */
    public static boolean canNingguangDetectOre(BlockState state, int ascension) {
        if (state == null || state.isAir()) return false;
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        int req = requiredAscensionForOreId(id.getNamespace(), id.getPath());
        if (req >= 0) return ascension >= req;
        // Fallback for modded ores tagged with any ore tag at Asc 6
        if (ascension >= 6 && state.typeHolder().tags().anyMatch(t -> {
            String tp = t.location().getPath().toLowerCase(Locale.ROOT);
            return tp.equals("ores") || tp.startsWith("ores/") || tp.endsWith("_ores");
        })) {
            return true;
        }
        return false;
    }

    /** Color-coded RGB highlight color for each detected ore type. */
    public static int oreHighlightColorRgb(BlockState state) {
        if (state == null) return 0xFFD966;
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String p = id.getPath().toLowerCase(Locale.ROOT);
        if (!"minecraft".equals(id.getNamespace())) return 0xFF66FF; // Modded ores: vivid iridescent magenta-violet
        if (p.contains("ancient_debris") || p.contains("netherite")) return 0xFF8833; // Netherite: blazing ember gold-orange
        if (p.contains("diamond")) return 0x44F2FF;
        if (p.contains("emerald")) return 0x33FF77;
        if (p.contains("gold")) return 0xFFD840;
        if (p.contains("redstone")) return 0xFF3848;
        if (p.contains("lapis")) return 0x3878FF;
        if (p.contains("iron")) return 0xE8D2B8;
        if (p.contains("copper")) return 0xEE8448;
        if (p.contains("quartz")) return 0xF5F0E6;
        if (p.contains("amethyst")) return 0xC678FF;
        if (p.contains("coal")) return 0x8A8E96;
        return 0xFFE070;
    }

    public static String ningguangOreTierLabel(int ascension) {
        int asc = Math.max(0, Math.min(6, ascension));
        int r = ningguangOreScanRadius(asc);
        return switch (asc) {
            case 0 -> "Asc 0 (" + r + "m): Coal, Copper";
            case 1 -> "Asc 1 (" + r + "m): + Iron, Lapis";
            case 2 -> "Asc 2 (" + r + "m): + Gold, Redstone, Quartz";
            case 3 -> "Asc 3 (" + r + "m): + Emerald";
            case 4 -> "Asc 4 (" + r + "m): + Diamond";
            case 5 -> "Asc 5 (" + r + "m): + Amethyst & Raw Ore Veins";
            default -> "Asc 6 MAX (" + r + "m): + Ancient Debris (Netherite) & ALL Modded Ores!";
        };
    }

    // ==================== 2. LOCAL SPECIALTY FAR-AWAY RADAR ====================

    /** Returns the Teyvat region whose Local Specialties this character highlights far away (or "" if not a radar character). */
    public static String localSpecialtyRadarRegion(String charId) {
        if (charId == null) return "";
        return switch (charId) {
            case "klee", "mika" -> "Mondstadt";
            case "qiqi", "yanfei" -> "Liyue";
            case "gorou" -> "Inazuma";
            case "tighnari", "sethos" -> "Sumeru";
            case "lyney", "clorinde" -> "Fontaine";
            case "kachina", "mualani", "kinich" -> "Natlan";
            case "lauma", "flins", "aino" -> "Nod-Krai";
            case "sandrone", "anastasya" -> "Snezhnaya";
            default -> "";
        };
    }

    public static Set<String> activeRadarRegions(PlayerGenshinData data) {
        Set<String> regions = new LinkedHashSet<>();
        if (data == null) return regions;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            String reg = localSpecialtyRadarRegion(m.characterId);
            if (!reg.isEmpty()) regions.add(reg);
        }
        return regions;
    }

    /** Returns the set of Minecraft Local Specialty items highlighted by radar characters in the current 4-slot party. */
    public static Set<Item> highlightedSpecialtyItems(PlayerGenshinData data) {
        Set<Item> items = new LinkedHashSet<>();
        Set<String> regions = activeRadarRegions(data);
        if (regions.isEmpty()) return items;
        for (CharacterDef def : CharacterRegistry.all()) {
            if (regions.contains(def.region())) {
                items.add(MinecraftProgressionMaterials.localSpecialtyFor(def.id()).item());
            }
        }
        return items;
    }

    /** Maps a world BlockState to its corresponding Local Specialty Item (or null if not a specialty block). */
    public static Item specialtyItemForBlock(BlockState state) {
        if (state == null || state.isAir()) return null;
        Block b = state.getBlock();
        if (b == Blocks.SWEET_BERRY_BUSH) return Items.SWEET_BERRIES;
        if (b == Blocks.CAVE_VINES || b == Blocks.CAVE_VINES_PLANT) return Items.GLOW_BERRIES;
        Item item = b.asItem();
        return item == Items.AIR ? null : item;
    }

    // ==================== 3. BAIZHU WORLD-GEN PLANT DETECTION ====================

    /** True if {@code state} is a collectible natural plant/flora eligible for Baizhu's once-per-plant world-gen heal. */
    public static boolean isBaizhuCollectiblePlant(BlockState state) {
        if (state == null || state.isAir()) return false;
        return state.is(BlockTags.FLOWERS)
                || state.is(Blocks.RED_MUSHROOM) || state.is(Blocks.BROWN_MUSHROOM)
                || state.is(Blocks.CRIMSON_FUNGUS) || state.is(Blocks.WARPED_FUNGUS)
                || state.is(Blocks.LILY_PAD) || state.is(Blocks.NETHER_SPROUTS)
                || state.is(Blocks.SPORE_BLOSSOM) || state.is(Blocks.PINK_PETALS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)
                || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.BAMBOO) || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT)
                || state.is(Blocks.SEA_PICKLE) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.GLOW_LICHEN) || state.is(Blocks.HANGING_ROOTS) || state.is(Blocks.MOSS_CARPET);
    }

    // ==================== 4. WANDERER E CREATIVE FLIGHT DRAIN ====================

    /**
     * Exact Wanderer Windfavored Kuugoryoku drain per tick:
     * - Normal hover / horizontal flight: 1× base (0.50/tick -> 10.0s)
     * - Shift speedup: 2× faster (1.00/tick)
     * - Flying upward: 4× faster (2.00/tick; 2.50/tick if also boosting!)
     */
    public static float computeWandererFlightDrain(boolean shiftSpeedBoost, boolean flyingUp) {
        if (flyingUp) {
            return shiftSpeedBoost ? (WANDERER_BASE_DRAIN_PER_TICK * 5.0f) : (WANDERER_BASE_DRAIN_PER_TICK * 4.0f);
        }
        if (shiftSpeedBoost) {
            return WANDERER_BASE_DRAIN_PER_TICK * 2.0f;
        }
        return WANDERER_BASE_DRAIN_PER_TICK;
    }

    public static float computeWandererFlySpeed(boolean shiftSpeedBoost) {
        return shiftSpeedBoost ? WANDERER_BOOST_FLY_SPEED : WANDERER_NORMAL_FLY_SPEED;
    }

    // ==================== 5. NICOLE WORLD-GEN CHEST SENSE (ASCENSION 0..6) ====================

    /**
     * Spot distance (in blocks) for Nicole's world-gen chest highlight passive,
     * strictly increasing at every Ascension level (0..6):
     * Asc 0: 20m -> Asc 1: 28m -> Asc 2: 36m -> Asc 3: 46m -> Asc 4: 56m -> Asc 5: 68m -> Asc 6: 84m.
     */
    public static int nicoleChestScanRadius(int ascension) {
        int asc = Math.max(0, Math.min(6, ascension));
        return switch (asc) {
            case 0 -> 20;
            case 1 -> 28;
            case 2 -> 36;
            case 3 -> 46;
            case 4 -> 56;
            case 5 -> 68;
            default -> 84; // Asc 6 (final ascension!)
        };
    }

    /**
     * True if {@code state} is a world-gen loot chest block eligible for Nicole's chest sense
     * (normal Chests and Trapped Chests; excludes Ender Chests and non-chest containers).
     */
    public static boolean isHighlightableChestBlock(BlockState state) {
        if (state == null || state.isAir()) return false;
        return state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock;
    }

    public static String nicoleChestTierLabel(int ascension) {
        int asc = Math.max(0, Math.min(6, ascension));
        return "Asc " + asc + " (" + nicoleChestScanRadius(asc) + "m): Closest world-gen chest";
    }
}
