package com.genshincraft.element;

import com.genshincraft.block.ModBlocks;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Authentic Genshin Impact Geo & Overloaded AoE ore shattering (NO Silk Touch):
 * - 1U (gaugeUnits in [0.5, 1.5)) breaks ores harvestable by a Stone Pickaxe
 *   (Coal, Copper, Iron, Lapis, Nether Quartz, Nether Gold, etc.).
 * - 2U+ (gaugeUnits >= 1.5) breaks ores harvestable by an Iron Pickaxe
 *   (all Stone-tier ores PLUS Gold, Redstone, Diamond, Emerald, etc., excluding Diamond-tier Ancient Debris).
 * - Only breaks actual ore blocks along the attack path or reaction AoE; never touches non-ore blocks or Statues!
 */
public final class ElementalOreBreaker {
    public enum OreBreakTier {
        NONE,
        STONE_PICKAXE,
        IRON_PICKAXE
    }

    private ElementalOreBreaker() {}

    public static OreBreakTier tierForGauge(float gaugeUnits) {
        if (gaugeUnits >= 1.5f) return OreBreakTier.IRON_PICKAXE;
        if (gaugeUnits >= 0.5f) return OreBreakTier.STONE_PICKAXE;
        return OreBreakTier.NONE;
    }

    public static boolean isOreBlock(BlockState state) {
        if (state == null || state.isAir()) return false;
        if (state.is(ModBlocks.PETRIFIED_TREE_CORE) || state.is(ModBlocks.PETRIFIED_LOG) || state.is(ModBlocks.PETRIFIED_LEAVES)) {
            return false;
        }
        return state.is(BlockTags.ORES)
                || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.GOLD_ORES)
                || state.is(Blocks.COAL_ORE)
                || state.is(Blocks.DEEPSLATE_COAL_ORE)
                || state.is(Blocks.REDSTONE_ORE)
                || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || state.is(Blocks.LAPIS_ORE)
                || state.is(Blocks.DEEPSLATE_LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE)
                || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                || state.is(Blocks.EMERALD_ORE)
                || state.is(Blocks.DEEPSLATE_EMERALD_ORE)
                || state.is(Blocks.NETHER_QUARTZ_ORE)
                || state.is(Blocks.NETHER_GOLD_ORE);
    }

    public static boolean canBreakOreState(BlockState state, OreBreakTier tier) {
        if (tier == OreBreakTier.NONE || !isOreBlock(state)) return false;
        // Never break unbreakable blocks (Bedrock, Statue of the Seven, etc.)
        if (state.getBlock().defaultDestroyTime() < 0.0f) return false;
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return false;
        return switch (tier) {
            case STONE_PICKAXE -> !state.is(BlockTags.NEEDS_IRON_TOOL) && !state.is(BlockTags.INCORRECT_FOR_STONE_TOOL);
            case IRON_PICKAXE -> !state.is(BlockTags.INCORRECT_FOR_IRON_TOOL);
            case NONE -> false;
        };
    }

    /**
     * Breaks all qualifying ore blocks inside a spherical AoE (e.g., Overloaded blast, Geo Skill/Burst shockwave)
     * with normal unenchanted pickaxe drops (NO Silk Touch!).
     */
    public static int breakOresInSphere(ServerLevel world, ServerPlayer player, Vec3 center,
                                        double radius, float gaugeUnits) {
        OreBreakTier tier = tierForGauge(gaugeUnits);
        if (tier == OreBreakTier.NONE || world == null) return 0;

        double r = Math.max(0.75, Math.min(7.5, radius));
        int ir = (int) Math.ceil(r);
        double rSq = r * r;
        BlockPos origin = BlockPos.containing(center);
        ItemStack tool = (tier == OreBreakTier.IRON_PICKAXE)
                ? new ItemStack(Items.IRON_PICKAXE)
                : new ItemStack(Items.STONE_PICKAXE);

        int broken = 0;
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dy = -ir; dy <= ir; dy++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    double distSq = Vec3.atCenterOf(pos).distanceToSqr(center);
                    if (distSq > rSq) continue;
                    if (tryBreakOreAt(world, player, pos, tier, tool)) {
                        broken++;
                    }
                }
            }
        }
        if (broken > 0) {
            GenshinSounds.play(world, center.x, center.y, center.z,
                    GenshinSounds.COMBAT_ORE_BREAK, SoundSource.BLOCKS, 0.82f, tier == OreBreakTier.IRON_PICKAXE ? 1.0f : 1.15f);
        }
        return broken;
    }

    /**
     * Breaks all qualifying ore blocks directly along a directional attack path (sword/claymore sweep,
     * Ningguang jade gems, Navia shotgun, Geo Traveler boulder path) with normal drops (NO Silk Touch!).
     */
    public static int breakOresAlongPath(ServerLevel world, ServerPlayer player, Vec3 start, Vec3 direction,
                                         double length, double pathRadius, float gaugeUnits) {
        OreBreakTier tier = tierForGauge(gaugeUnits);
        if (tier == OreBreakTier.NONE || world == null || direction == null || direction.lengthSqr() < 1e-6) return 0;

        Vec3 dir = direction.normalize();
        double maxLen = Math.max(1.0, Math.min(16.0, length));
        double r = Math.max(0.65, Math.min(3.5, pathRadius));
        int ir = (int) Math.ceil(r);
        double rSq = r * r;
        ItemStack tool = (tier == OreBreakTier.IRON_PICKAXE)
                ? new ItemStack(Items.IRON_PICKAXE)
                : new ItemStack(Items.STONE_PICKAXE);

        Set<BlockPos> checked = new HashSet<>();
        int broken = 0;
        for (double dist = 0.75; dist <= maxLen; dist += 0.75) {
            Vec3 sample = start.add(dir.scale(dist));
            BlockPos cPos = BlockPos.containing(sample);
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dy = -ir; dy <= ir; dy++) {
                    for (int dz = -ir; dz <= ir; dz++) {
                        BlockPos pos = cPos.offset(dx, dy, dz);
                        if (!checked.add(pos)) continue;
                        if (Vec3.atCenterOf(pos).distanceToSqr(sample) > rSq) continue;
                        if (tryBreakOreAt(world, player, pos, tier, tool)) {
                            broken++;
                        }
                    }
                }
            }
        }
        if (broken > 0) {
            Vec3 mid = start.add(dir.scale(Math.min(3.0, maxLen * 0.5)));
            GenshinSounds.play(world, mid.x, mid.y, mid.z,
                    GenshinSounds.COMBAT_ORE_BREAK, SoundSource.BLOCKS, 0.82f, tier == OreBreakTier.IRON_PICKAXE ? 1.0f : 1.15f);
        }
        return broken;
    }

    private static boolean tryBreakOreAt(ServerLevel world, ServerPlayer player, BlockPos pos,
                                         OreBreakTier tier, ItemStack fakeUnenchantedPickaxe) {
        BlockState state = world.getBlockState(pos);
        if (!canBreakOreState(state, tier)) return false;

        // Drop normal unenchanted pickaxe loot (NO Silk Touch!) + normal ore XP orbs + native break shatter VFX!
        Block.dropResources(state, world, pos, world.getBlockEntity(pos), player, fakeUnenchantedPickaxe);
        state.spawnAfterBreak(world, pos, fakeUnenchantedPickaxe, true, player);
        world.levelEvent(2001, pos, Block.getId(state));
        world.destroyBlock(pos, false, player);
        world.sendParticles(ParticleTypes.CRIT,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                6, 0.3, 0.3, 0.3, 0.08);
        return true;
    }
}
