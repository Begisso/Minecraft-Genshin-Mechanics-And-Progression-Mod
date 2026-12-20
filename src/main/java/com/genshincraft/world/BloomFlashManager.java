package com.genshincraft.world;

import com.genshincraft.network.GenshinNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Creates a brief real Minecraft dynamic light flash (using invisible LightBlock) + client green glow halo
 * whenever a Dendro Bloom Core detonates, smoothly dimming and restoring pure air in ~0.45s!
 */
public final class BloomFlashManager {
    private static final class ActiveLight {
        final ResourceKey<Level> dimension;
        final BlockPos pos;
        int ticksLeft;

        ActiveLight(ResourceKey<Level> dimension, BlockPos pos, int ticksLeft) {
            this.dimension = dimension;
            this.pos = pos;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final List<ActiveLight> ACTIVE_LIGHTS = new ArrayList<>();

    private BloomFlashManager() {}

    public static void triggerBloomFlash(ServerLevel world, double x, double y, double z, int rgbColor, float radius) {
        // 1. Broadcast client volumetric green light flash & ground glow pool
        GenshinNetworking.broadcastBloomFlash(world, x, y, z, rgbColor, radius);

        // 2. Place a temporary real LightBlock (only if the target block is pure Air!) to genuinely illuminate nearby terrain/mobs!
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!world.getBlockState(pos).isAir()) {
            pos = pos.above();
        }
        if (world.getBlockState(pos).isAir()) {
            BlockState lightState = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 14);
            world.setBlock(pos, lightState, 3);
            // Refresh existing entry at same pos if present
            for (ActiveLight al : ACTIVE_LIGHTS) {
                if (al.dimension.equals(world.dimension()) && al.pos.equals(pos)) {
                    al.ticksLeft = 9;
                    return;
                }
            }
            ACTIVE_LIGHTS.add(new ActiveLight(world.dimension(), pos, 9));
        }
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE_LIGHTS.isEmpty()) return;
        Iterator<ActiveLight> it = ACTIVE_LIGHTS.iterator();
        while (it.hasNext()) {
            ActiveLight al = it.next();
            al.ticksLeft--;
            ServerLevel sw = server.getLevel(al.dimension);
            if (sw == null) {
                it.remove();
                continue;
            }
            BlockState cur = sw.getBlockState(al.pos);
            if (!cur.is(Blocks.LIGHT)) {
                it.remove();
                continue;
            }
            if (al.ticksLeft <= 0) {
                sw.setBlock(al.pos, Blocks.AIR.defaultBlockState(), 3);
                it.remove();
            } else if (al.ticksLeft == 6 || al.ticksLeft == 3) {
                int lvl = al.ticksLeft == 6 ? 10 : 5;
                sw.setBlock(al.pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lvl), 3);
            }
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (ActiveLight al : ACTIVE_LIGHTS) {
            ServerLevel sw = server.getLevel(al.dimension);
            if (sw != null && sw.getBlockState(al.pos).is(Blocks.LIGHT)) {
                sw.setBlock(al.pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        ACTIVE_LIGHTS.clear();
    }
}
