package com.genshincraft.block;

import com.genshincraft.GenshinCraftMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

/**
 * Registers the Petrified Artifact Tree blocks (nighttime Artifact Ley Line).
 * Resin Ore & Character Leveling Ley Lines have been removed for a cleaner vanilla-friendly experience!
 */
public final class ModBlocks {
    private ModBlocks() {}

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

    public static void init() {}
}
