package com.genshincraft.block;

import com.genshincraft.GenshinCraftMod;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.ExperienceDroppingBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.intprovider.UniformIntProvider;

public final class ModBlocks {
    private ModBlocks() {}

    public static final Block RESIN_ORE = registerWithItem("resin_ore",
            new ExperienceDroppingBlock(UniformIntProvider.create(1, 3),
                    AbstractBlock.Settings.create()
                            .mapColor(MapColor.STONE_GRAY)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .requiresTool()
                            .strength(3.0f, 3.0f)
                            .luminance(s -> 4)));

    public static final Block DEEPSLATE_RESIN_ORE = registerWithItem("deepslate_resin_ore",
            new ExperienceDroppingBlock(UniformIntProvider.create(1, 3),
                    AbstractBlock.Settings.create()
                            .mapColor(MapColor.DEEPSLATE_GRAY)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .requiresTool()
                            .strength(4.5f, 3.0f)
                            .sounds(BlockSoundGroup.DEEPSLATE)
                            .luminance(s -> 5)));

    public static final Block LEY_LINE_BLOSSOM = registerWithItem("ley_line_blossom",
            new LeyLineBlossomBlock(AbstractBlock.Settings.create()
                    .mapColor(MapColor.DIAMOND_BLUE)
                    .strength(-1.0f, 3600000.0f)
                    .sounds(BlockSoundGroup.AMETHYST_BLOCK)
                    .luminance(s -> 14)
                    .nonOpaque()));

    public static final Block PETRIFIED_TREE_CORE = registerWithItem("petrified_tree_core",
            new PetrifiedTreeCoreBlock(AbstractBlock.Settings.create()
                    .mapColor(MapColor.GOLD)
                    .strength(-1.0f, 3600000.0f)
                    .sounds(BlockSoundGroup.AMETHYST_CLUSTER)
                    .luminance(s -> 14)));

    public static final Block PETRIFIED_LOG = registerWithItem("petrified_log",
            new Block(AbstractBlock.Settings.create()
                    .mapColor(MapColor.PALE_YELLOW)
                    .strength(-1.0f, 3600000.0f)
                    .sounds(BlockSoundGroup.WOOD)
                    .luminance(s -> 5)));

    public static final Block PETRIFIED_LEAVES = registerWithItem("petrified_leaves",
            new Block(AbstractBlock.Settings.create()
                    .mapColor(MapColor.LIGHT_BLUE)
                    .strength(-1.0f, 3600000.0f)
                    .sounds(BlockSoundGroup.GRASS)
                    .luminance(s -> 9)
                    .nonOpaque()));

    private static <T extends Block> T registerWithItem(String path, T block) {
        Identifier id = Identifier.of(GenshinCraftMod.MOD_ID, path);
        T reg = Registry.register(Registries.BLOCK, id, block);
        Registry.register(Registries.ITEM, id, new BlockItem(reg, new Item.Settings()));
        return reg;
    }

    public static void init() {}
}
