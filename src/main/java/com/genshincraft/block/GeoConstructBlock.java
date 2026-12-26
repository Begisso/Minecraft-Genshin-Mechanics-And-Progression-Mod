package com.genshincraft.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Geo Traveler's Starfell Sword 2×2×2 solid Geo Construct block:
 * - Oriented via FACING (UP = 0° floor, horizontal = 90° wall, DOWN = 180° ceiling!)
 * - Breakable with Iron Pickaxe or higher (matches Gold Ore hardness 3.0f & tier)
 * - Drops nothing when mined (zero loot table!)
 */
public class GeoConstructBlock extends Block {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public GeoConstructBlock(BlockBehaviour.Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}
