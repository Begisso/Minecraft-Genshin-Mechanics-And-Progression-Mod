package com.genshincraft.item;

import com.genshincraft.block.ModBlocks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Authoritative catalog of every craftable GenshinCraft item recipe (exact 3x3 Crafting Table grids
 * matching {@code data/genshincraft/recipe/*.json}) for the in-game visual Instructions / Crafting Guide!
 */
public final class CraftableRecipeCatalog {
    public record RecipeCard(
            String id,
            String title,
            boolean shapeless,
            Item output,
            int outputCount,
            Item[] grid9, // 9 slots row-major (0..8), null = empty slot
            String description,
            int accentArgb
    ) {
        public RecipeCard {
            if (grid9 == null || grid9.length != 9) {
                throw new IllegalArgumentException("grid9 must have exactly 9 entries");
            }
        }
    }

    private CraftableRecipeCatalog() {}

    private static Item[] shaped(Item r0c0, Item r0c1, Item r0c2,
                                 Item r1c0, Item r1c1, Item r1c2,
                                 Item r2c0, Item r2c1, Item r2c2) {
        return new Item[]{r0c0, r0c1, r0c2, r1c0, r1c1, r1c2, r2c0, r2c1, r2c2};
    }

    private static Item[] shieldGrid(Item mat) {
        return shaped(
                mat, Items.IRON_INGOT, mat,
                mat, mat, mat,
                null, mat, null
        );
    }

    /** Pure metadata recipe definition (safe to inspect in headless unit tests without loading ModItems!). */
    public record RecipeMeta(String id, String title, boolean shapeless, String outputId, String[] grid9Ids) {}

    public static List<RecipeMeta> allRecipeMeta() {
        return List.of(
                new RecipeMeta("intertwined_fate", "Intertwined Fate", false, "genshincraft:intertwined_fate",
                        new String[]{null, "minecraft:diamond", null, "minecraft:diamond", "minecraft:diamond", "minecraft:diamond", null, "minecraft:diamond", null}),
                new RecipeMeta("statue_of_the_seven", "Statue of the Seven", false, "genshincraft:statue_of_the_seven",
                        new String[]{null, "minecraft:nether_star", null, "minecraft:stone", "minecraft:diamond_block", "minecraft:stone", "minecraft:diamond", "minecraft:stone", "minecraft:diamond"}),
                new RecipeMeta("oculi_compass", "Oculi Compass", false, "genshincraft:oculi_compass",
                        new String[]{"minecraft:diamond", "minecraft:diamond", "minecraft:diamond", "minecraft:diamond", "minecraft:compass", "minecraft:diamond", "minecraft:diamond", "minecraft:diamond", "minecraft:diamond"}),
                new RecipeMeta("training_dummy", "Training DPS Dummy", false, "genshincraft:training_dummy",
                        new String[]{null, "minecraft:carved_pumpkin", null, null, "minecraft:obsidian", null, null, "minecraft:obsidian", null}),
                new RecipeMeta("domain_seal", "Artifact Domain Seal", false, "genshincraft:domain_seal",
                        new String[]{null, "minecraft:amethyst_shard", null, "minecraft:amethyst_shard", "minecraft:ender_pearl", "minecraft:amethyst_shard", null, "minecraft:amethyst_shard", null}),
                new RecipeMeta("artifact_essence", "Sanctifying Unction", true, "genshincraft:artifact_essence",
                        new String[]{"minecraft:amethyst_shard", "minecraft:lapis_lazuli", "minecraft:redstone", null, null, null, null, null, null}),
                new RecipeMeta("weapon_ore", "Mystic Enhancement Ore", true, "genshincraft:weapon_ore",
                        new String[]{"minecraft:iron_ingot", "minecraft:copper_ingot", "minecraft:amethyst_shard", null, null, null, null, null, null}),
                new RecipeMeta("pyro_shield", "Pyro Shield", false, "genshincraft:pyro_shield",
                        new String[]{"minecraft:blaze_rod", "minecraft:iron_ingot", "minecraft:blaze_rod", "minecraft:blaze_rod", "minecraft:blaze_rod", "minecraft:blaze_rod", null, "minecraft:blaze_rod", null}),
                new RecipeMeta("hydro_shield", "Hydro Shield", false, "genshincraft:hydro_shield",
                        new String[]{"minecraft:water_bucket", "minecraft:iron_ingot", "minecraft:water_bucket", "minecraft:water_bucket", "minecraft:water_bucket", "minecraft:water_bucket", null, "minecraft:water_bucket", null}),
                new RecipeMeta("cryo_shield", "Cryo Shield", false, "genshincraft:cryo_shield",
                        new String[]{"minecraft:ice", "minecraft:iron_ingot", "minecraft:ice", "minecraft:ice", "minecraft:ice", "minecraft:ice", null, "minecraft:ice", null}),
                new RecipeMeta("geo_shield", "Geo Shield", false, "genshincraft:geo_shield",
                        new String[]{"minecraft:cobblestone", "minecraft:iron_ingot", "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone", "minecraft:cobblestone", null, "minecraft:cobblestone", null}),
                new RecipeMeta("electro_shield", "Electro Shield", false, "genshincraft:electro_shield",
                        new String[]{"minecraft:redstone", "minecraft:iron_ingot", "minecraft:redstone", "minecraft:redstone", "minecraft:redstone", "minecraft:redstone", null, "minecraft:redstone", null}),
                new RecipeMeta("anemo_shield", "Anemo Shield", false, "genshincraft:anemo_shield",
                        new String[]{"minecraft:feather", "minecraft:iron_ingot", "minecraft:feather", "minecraft:feather", "minecraft:feather", "minecraft:feather", null, "minecraft:feather", null}),
                new RecipeMeta("abyssal_shield", "Abyssal Shield", false, "genshincraft:abyssal_shield",
                        new String[]{"minecraft:ender_pearl", "minecraft:iron_ingot", "minecraft:ender_pearl", "minecraft:ender_pearl", "minecraft:ender_pearl", "minecraft:ender_pearl", null, "minecraft:ender_pearl", null}),
                new RecipeMeta("photo_shield", "Photo Shield", false, "genshincraft:photo_shield",
                        new String[]{"minecraft:glowstone", "minecraft:iron_ingot", "minecraft:glowstone", "minecraft:glowstone", "minecraft:glowstone", "minecraft:glowstone", null, "minecraft:glowstone", null})
        );
    }

    public static RecipeCard findById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (RecipeCard card : allRecipes()) {
            if (id.equals(card.id())) return card;
        }
        return null;
    }

    public static RecipeCard findByOutputItem(Item item) {
        if (item == null) return null;
        for (RecipeCard card : allRecipes()) {
            if (card.output() == item) return card;
        }
        return null;
    }

    public static RecipeMeta findMetaById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (RecipeMeta meta : allRecipeMeta()) {
            if (id.equals(meta.id())) return meta;
        }
        return null;
    }

    public static List<RecipeCard> allRecipes() {
        return List.of(
                new RecipeCard(
                        "intertwined_fate", "Intertwined Fate", false,
                        ModItems.INTERTWINED_FATE, 1,
                        shaped(
                                null, Items.DIAMOND, null,
                                Items.DIAMOND, Items.DIAMOND, Items.DIAMOND,
                                null, Items.DIAMOND, null
                        ),
                        "Right-Click to open Wish Menu [J] & pull characters/weapons!",
                        0xFF70D6FF
                ),
                new RecipeCard(
                        "statue_of_the_seven", "Statue of the Seven", false,
                        ModBlocks.STATUE_OF_THE_SEVEN.asItem(), 1,
                        shaped(
                                null, Items.NETHER_STAR, null,
                                Items.STONE, Items.DIAMOND_BLOCK, Items.STONE,
                                Items.DIAMOND, Items.STONE, Items.DIAMOND
                        ),
                        "Heals party, teleports across worlds & grants KeepInventory ward!",
                        0xFFFFD740
                ),
                new RecipeCard(
                        "oculi_compass", "Oculi Compass", false,
                        ModItems.OCULI_COMPASS, 1,
                        shaped(
                                Items.DIAMOND, Items.DIAMOND, Items.DIAMOND,
                                Items.DIAMOND, Items.COMPASS, Items.DIAMOND,
                                Items.DIAMOND, Items.DIAMOND, Items.DIAMOND
                        ),
                        "Locates nearest Oculus anywhere (caves, water, lava, peaks, trees)!",
                        0xFF68F0C4
                ),
                new RecipeCard(
                        "training_dummy", "Training DPS Dummy", false,
                        ModItems.TRAINING_DUMMY, 1,
                        shaped(
                                null, Items.CARVED_PUMPKIN, null,
                                null, Items.OBSIDIAN, null,
                                null, Items.OBSIDIAN, null
                        ),
                        "Immortal DPS dummy (Carved or normal Pumpkin + 2 Obsidian)!",
                        0xFFFFB85C
                ),
                new RecipeCard(
                        "domain_seal", "Artifact Domain Seal", false,
                        ModItems.DOMAIN_SEAL, 1,
                        shaped(
                                null, Items.AMETHYST_SHARD, null,
                                Items.AMETHYST_SHARD, Items.ENDER_PEARL, Items.AMETHYST_SHARD,
                                null, Items.AMETHYST_SHARD, null
                        ),
                        "Shift+RClick cycles 55 Sets · RClick starts 3-Wave Artifact Domain!",
                        0xFFD499FF
                ),
                new RecipeCard(
                        "artifact_essence", "Sanctifying Unction", true,
                        ModItems.ARTIFACT_ESSENCE, 1,
                        shaped(
                                Items.AMETHYST_SHARD, Items.LAPIS_LAZULI, Items.REDSTONE,
                                null, null, null,
                                null, null, null
                        ),
                        "Right-Click to add Artifact Essence (or infuse Redstone = 10k EXP)!",
                        0xFFCC88FF
                ),
                new RecipeCard(
                        "weapon_ore", "Mystic Enhancement Ore", true,
                        ModItems.WEAPON_ORE, 1,
                        shaped(
                                Items.IRON_INGOT, Items.COPPER_INGOT, Items.AMETHYST_SHARD,
                                null, null, null,
                                null, null, null
                        ),
                        "Right-Click to store Weapon Ore for leveling weapons in [C]!",
                        0xFF88CCFF
                ),
                new RecipeCard(
                        "pyro_shield", "Pyro Shield", false,
                        ModItems.PYRO_SHIELD, 1,
                        shieldGrid(Items.BLAZE_ROD),
                        "Pyro Elemental Shield · Strong vs Cryo/Dendro · Weak vs Hydro",
                        0xFFFF7A48
                ),
                new RecipeCard(
                        "hydro_shield", "Hydro Shield", false,
                        ModItems.HYDRO_SHIELD, 1,
                        shieldGrid(Items.WATER_BUCKET),
                        "Hydro Elemental Shield · Strong vs Pyro · Weak vs Dendro/Cryo",
                        0xFF4CC8FF
                ),
                new RecipeCard(
                        "cryo_shield", "Cryo Shield", false,
                        ModItems.CRYO_SHIELD, 1,
                        shieldGrid(Items.ICE),
                        "Cryo Elemental Shield · Strong vs Hydro · Weak vs Pyro",
                        0xFF9BEFFF
                ),
                new RecipeCard(
                        "geo_shield", "Geo Shield", false,
                        ModItems.GEO_SHIELD, 1,
                        shieldGrid(Items.COBBLESTONE),
                        "Geo Shield (Cobblestone/Deepslate/Stone) · Weak vs Geo / Claymore / Overload",
                        0xFFF2C85B
                ),
                new RecipeCard(
                        "electro_shield", "Electro Shield", false,
                        ModItems.ELECTRO_SHIELD, 1,
                        shieldGrid(Items.REDSTONE),
                        "Electro Elemental Shield · Weak vs Cryo / Pyro / Dendro",
                        0xFFC878FF
                ),
                new RecipeCard(
                        "anemo_shield", "Anemo Shield", false,
                        ModItems.ANEMO_SHIELD, 1,
                        shieldGrid(Items.FEATHER),
                        "Anemo Elemental Shield · Swirls incoming elemental attacks",
                        0xFF70F0C2
                ),
                new RecipeCard(
                        "abyssal_shield", "Abyssal Shield", false,
                        ModItems.ABYSSAL_SHIELD, 1,
                        shieldGrid(Items.ENDER_PEARL),
                        "Abyssal Elemental Shield (Ender Pearls) · Strong vs Abyss · Weak vs Photo",
                        0xFF9C5AFF
                ),
                new RecipeCard(
                        "photo_shield", "Photo Shield", false,
                        ModItems.PHOTO_SHIELD, 1,
                        shieldGrid(Items.GLOWSTONE),
                        "Photo Elemental Shield (Glowstone) · Strong vs Photo · Weak vs Abyss",
                        0xFFFFF2A0
                )
        );
    }
}
