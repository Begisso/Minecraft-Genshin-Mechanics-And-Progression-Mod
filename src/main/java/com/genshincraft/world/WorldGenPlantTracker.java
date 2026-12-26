package com.genshincraft.world;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.WorldSenseRules;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Guarantees Baizhu's Herbal Nourishment passive heals the active character:
 * - ONLY when picking up an item dropped by a natural WORLD-GEN plant (never player-placed blocks, never player-dropped items!)
 * - STRICTLY ONCE per plant (even if a berry bush or multi-drop plant spawns several items or regrows berries!)
 */
public final class WorldGenPlantTracker {
    public interface WorldGenPlantItemAccess {
        String genshincraft$getWorldGenPlantKey();
        void genshincraft$setWorldGenPlantKey(String key);
    }

    private record PendingDrop(String dimId, BlockPos pos, String plantKey, long expireTick) {}

    private static final List<PendingDrop> PENDING_DROPS = new ArrayList<>();

    private WorldGenPlantTracker() {}

    /** Normalizes 2-block-tall flowers/ferns to their lower base block so both halves count as ONE plant. */
    public static BlockPos normalizePlantPos(Level level, BlockPos pos, BlockState state) {
        if (state != null && state.hasProperty(DoublePlantBlock.HALF)
                && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }
        return pos;
    }

    /** Records an unclaimed world-gen plant break/berry-harvest so its freshly spawned ItemEntity receives the plant token. */
    public static void recordWorldGenPlantHarvest(ServerLevel world, BlockPos rawPos, BlockState state) {
        if (world == null || rawPos == null || !WorldSenseRules.isBaizhuCollectiblePlant(state)) return;
        BlockPos norm = normalizePlantPos(world, rawPos, state);
        String dimId = world.dimension().identifier().toString();
        GenshinWorldData worldData = GenshinAttachments.getWorldData(world.getServer());
        if (worldData.isPlayerPlacedPlant(dimId, norm) || worldData.isPlayerPlacedPlant(dimId, rawPos)) {
            return; // Placed by a player — NEVER eligible!
        }
        String key = GenshinWorldData.plantKey(dimId, norm);
        if (worldData.isWorldGenPlantClaimed(key)) {
            return; // Already healed once from this plant — NEVER heals a second time!
        }
        long now = world.getGameTime();
        PENDING_DROPS.removeIf(p -> p.expireTick < now);
        PENDING_DROPS.add(new PendingDrop(dimId, rawPos.immutable(), key, now + 8L));
    }

    /** Called when any ItemEntity spawns in a ServerLevel; tags drops originating from a tracked world-gen plant. */
    public static void tagSpawnedItemIfFromWorldGenPlant(ServerLevel world, ItemEntity itemEntity) {
        if (world == null || itemEntity == null || PENDING_DROPS.isEmpty()) return;
        if (itemEntity.getOwner() != null) return; // Player-thrown/dropped item -> NEVER world-gen!
        long now = world.getGameTime();
        String dimId = world.dimension().identifier().toString();
        double ix = itemEntity.getX(), iy = itemEntity.getY(), iz = itemEntity.getZ();

        Iterator<PendingDrop> it = PENDING_DROPS.iterator();
        while (it.hasNext()) {
            PendingDrop pd = it.next();
            if (pd.expireTick < now) {
                it.remove();
                continue;
            }
            if (!pd.dimId.equals(dimId)) continue;
            double dx = (pd.pos.getX() + 0.5) - ix;
            double dy = (pd.pos.getY() + 0.5) - iy;
            double dz = (pd.pos.getZ() + 0.5) - iz;
            if (dx * dx + dy * dy + dz * dz <= 2.5 * 2.5) {
                if (itemEntity instanceof WorldGenPlantItemAccess acc) {
                    acc.genshincraft$setWorldGenPlantKey(pd.plantKey);
                }
                return;
            }
        }
    }

    /**
     * Called when a player picks up an ItemEntity. If the item came from an unclaimed world-gen plant
     * AND Baizhu is in the active 4-slot party, atomically claims the plant ONCE and heals the active character!
     */
    public static boolean tryHealOnWorldGenPlantPickup(ServerPlayer player, String plantKey) {
        if (player == null || plantKey == null || plantKey.isEmpty()) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (!data.isInParty("baizhu")) return false;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(player.level().getServer());
        if (!worldData.claimWorldGenPlant(plantKey)) {
            return false; // Already claimed or player-placed -> ZERO heal!
        }
        CharacterInstance baizhu = data.roster.get("baizhu");
        float healAmt = 2.0f;
        if (baizhu != null) {
            ComputedStats bSt = data.computeStats(baizhu);
            healAmt = Math.max(1.5f, (float) (bSt.maxHp() * 0.025 * (1.0 + bSt.healingBonus())));
        }
        PartyManager.healCharacter(player, data.getActiveCharacter(), healAmt, false);
        player.level().sendParticles(ParticleTypes.HEART,
                player.getX(), player.getY() + 1.5, player.getZ(), 4, 0.4, 0.3, 0.4, 0.02);
        PartyManager.syncToClient(player);
        return true;
    }

    public static void clearAll() {
        PENDING_DROPS.clear();
    }
}
