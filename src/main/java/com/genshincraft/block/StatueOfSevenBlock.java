package com.genshincraft.block;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Unbreakable Statue of the Seven!
 * - Craftable: Nether Star top, Diamond Block middle, Stone on 4/6/8, Diamonds on 7 & 9.
 * - Permanently UNBREAKABLE once deployed (strength -1, blast-proof, unpushable by pistons).
 * - Right-click opens the Statue of the Seven UI for stored party healing (out of combat),
 *   Oculi/Traveler Mastery overview, and cross-dimension teleportation!
 */
public class StatueOfSevenBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(1.0, 0.0, 1.0, 15.0, 4.0, 15.0),
            Block.box(3.0, 4.0, 3.0, 13.0, 16.0, 13.0),
            Block.box(4.0, 16.0, 4.0, 12.0, 28.0, 12.0)
    );

    public StatueOfSevenBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp && level instanceof ServerLevel sw) {
            MinecraftServer server = sw.getServer();
            if (server != null) {
                GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
                String dimId = sw.dimension().identifier().toString();
                GenshinWorldData.StatueRecord rec = worldData.findStatueAt(dimId, pos);
                if (rec == null) {
                    // Self-register in case placed via /setblock or structure
                    rec = worldData.addStatue("", dimId, pos, sp.getUUID(), sp.getName().getString());
                }
                GenshinSounds.play(sw, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        GenshinSounds.UI_STATUE_OPEN, SoundSource.BLOCKS, 0.9f, 1.0f);
                ServerPlayNetworking.send(sp, new GenshinNetworking.SyncStatuesPayload(
                        worldData.toNbt(), rec.id().toString(), true));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.9;
            double y = pos.getY() + 0.7 + random.nextDouble() * 1.4;
            double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.9;
            level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.025, 0.0);
        }
        if (random.nextInt(5) == 0) {
            double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.6;
            double y = pos.getY() + 1.85 + random.nextDouble() * 0.35;
            double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.6;
            level.addParticle(ParticleTypes.GLOW, x, y, z, 0.0, 0.02, 0.0);
        }
    }
}
