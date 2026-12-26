package com.genshincraft.block;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.item.StatueOfSevenBlockItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Function;

/**
 * Registers the Petrified Artifact Tree blocks (nighttime Artifact Ley Line) and
 * the craftable, permanently unbreakable Statue of the Seven!
 */
public final class ModBlocks {
    private ModBlocks() {}

    public static final Block STATUE_OF_THE_SEVEN = registerStatueOfSeven();

    public static final Block PETRIFIED_TREE_CORE = registerWithItem("petrified_tree_core",
            PetrifiedTreeCoreBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(BlockSoundSets.AMETHYST_CLUSTER)
                    .lightLevel(s -> 14));

    public static final Block PETRIFIED_LOG = registerWithItem("petrified_log",
            Block::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND)
                    .strength(-1.0f, 3600000.0f)
                    .sound(BlockSoundSets.WOOD)
                    .lightLevel(s -> 5));

    public static final Block PETRIFIED_LEAVES = registerWithItem("petrified_leaves",
            Block::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(BlockSoundSets.GRASS)
                    .lightLevel(s -> 9)
                    .noOcclusion());

    public static final Block GEO_CONSTRUCT = registerBlockOnly("geo_construct",
            GeoConstructBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .strength(3.0f, 3.0f)
                    .requiresCorrectToolForDrops()
                    .sound(BlockSoundSets.STONE)
                    .lightLevel(s -> 10));

    private static Block registerStatueOfSeven() {
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "statue_of_the_seven");
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Block block = new StatueOfSevenBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.QUARTZ)
                .strength(-1.0f, 3600000.0f)
                .pushReaction(PushReaction.IMMOVEABLE)
                .sound(BlockSoundSets.AMETHYST_BLOCK)
                .lightLevel(s -> 14)
                .noOcclusion()
                .setId(blockKey));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        Registry.register(BuiltInRegistries.ITEM, itemKey,
                new StatueOfSevenBlockItem(block, new Item.Properties()
                        .setId(itemKey)
                        .useBlockDescriptionPrefix()
                        .stacksTo(1)
                        .rarity(Rarity.EPIC)
                        .fireResistant()));
        return block;
    }

    private static <T extends Block> T registerWithItem(String path, Function<BlockBehaviour.Properties, T> factory,
                                                        BlockBehaviour.Properties props) {
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, path);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        T block = factory.apply(props.setId(blockKey));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
        return block;
    }

    private static <T extends Block> T registerBlockOnly(String path, Function<BlockBehaviour.Properties, T> factory,
                                                       BlockBehaviour.Properties props) {
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, path);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        T block = factory.apply(props.setId(blockKey));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
        return block;
    }

    public static void init() {}
}
