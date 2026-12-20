package com.genshincraft.mixin;

import com.genshincraft.character.HoldAttackAndSprintRules;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Provides true client+server solid water-surface collision (zero sinking, zero rubber-banding, zero block griefing!)
 * for Furina (Skill active or running), Kokomi (Burst or running), Ayaka (Senho), Mona (Illusory Torrent),
 * Lauma (Spirit Envoy), Arlecchino (Wing Glide), Mavuika (Flamestrider), and Mualani (Sharky Surf).
 * Works across both still ocean/lake water AND flowing river water; hold Crouch anytime to dive!
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    @Unique
    private static final VoxelShape[] GENSHINCRAFT_WATER_SURFACE_SHAPES = {
            Block.box(0.0, 0.0, 0.0, 16.0, 14.4, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 12.6, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 10.8, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 9.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 7.2, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 5.4, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 3.6, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0)
    };

    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void genshincraft$waterSurfaceCollision(BlockState state, BlockGetter level, BlockPos pos,
                                                    CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        // Check EntityCollisionContext & Player FIRST! During Blocks.<clinit> bootstrap, CollisionContext.empty()
        // is passed before fluid tags are bound, so FluidTags must NEVER be queried unless a live Player is colliding.
        if (!(context instanceof EntityCollisionContext ecc)) return;
        if (!(ecc.getEntity() instanceof Player player)) return;
        if (player.level() == null || !state.getFluidState().is(FluidTags.WATER)) return;
        if (!HoldAttackAndSprintRules.canPlayerWalkOnWater(player)) return;

        int fluidLevel = Math.max(0, Math.min(7, state.getValue(LiquidBlock.LEVEL)));
        VoxelShape surface = GENSHINCRAFT_WATER_SURFACE_SHAPES[fluidLevel];
        if (context.isAbove(surface, pos, true) && !level.getFluidState(pos.above()).is(FluidTags.WATER)) {
            cir.setReturnValue(surface);
        }
    }
}
