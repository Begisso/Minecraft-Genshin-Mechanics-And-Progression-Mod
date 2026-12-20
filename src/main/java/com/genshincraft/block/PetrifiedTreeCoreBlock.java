package com.genshincraft.block;

import com.genshincraft.world.NightEventManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Glowing Core at the base of a nighttime Petrified Artifact Tree (Artifact Ley Line).
 * Right-click with 20 vanilla Copper Nuggets to awaken the tree's guardians and farm 4*-5* Artifacts + 3* fodder!
 */
public class PetrifiedTreeCoreBlock extends Block {
    public PetrifiedTreeCoreBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            NightEventManager.tryActivatePetrifiedTree(sp, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
