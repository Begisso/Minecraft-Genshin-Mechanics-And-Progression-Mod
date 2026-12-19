package com.genshincraft.block;

import com.genshincraft.world.NightEventManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Glowing Blue Ley Line Outcrop (Blossom of Revelation) that spawns randomly during night.
 * Right-click with 20 Resin Grains to start a Material Ley Line challenge (EXP, Gems, Talent Books, Weapon Ore — NO Mora!).
 */
public class LeyLineBlossomBlock extends Block {
    public LeyLineBlossomBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            NightEventManager.tryActivateLeyLine(sp, pos);
        }
        return ActionResult.SUCCESS;
    }
}
