package com.genshincraft.world;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.element.Element;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.OculusEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Random;

/**
 * Naturally spawns floating Elemental Oculi (all 7 elements!) around exploring players across
 * Overworld, Nether, End, and modded dimensions, keeps persistent {@link GenshinWorldData} records
 * synchronized with loaded {@link OculusEntity} instances, and locates the closest Oculus at ANY
 * distance for the Oculi Compass!
 */
public final class OculusWorldManager {
    private static final Random RNG = new Random();
    private static int tickCounter = 0;

    private OculusWorldManager() {}

    public static void tick(MinecraftServer server) {
        tickCounter++;
        // Run every 3 seconds (60 ticks) for near-zero server overhead
        if (tickCounter % 60 != 0) return;

        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;

        for (ServerPlayer player : players) {
            if (player.isSpectator()) continue;
            ServerLevel level = player.level();
            String dimId = level.dimension().identifier().toString();

            // 1. Ensure any persisted OculusRecord whose chunk is now loaded near this player has a live entity!
            for (GenshinWorldData.OculusRecord rec : worldData.getOculi()) {
                if (!rec.dimensionId().equals(dimId)) continue;
                double dx = rec.x() - player.getX();
                double dz = rec.z() - player.getZ();
                if (dx * dx + dz * dz > 96.0 * 96.0) continue;
                BlockPos bp = rec.blockPos();
                if (!level.isLoaded(bp)) continue;

                List<OculusEntity> existing = level.getEntitiesOfClass(OculusEntity.class,
                        new AABB(bp).inflate(2.5), e -> rec.id().equals(e.getRecordId()));
                if (existing.isEmpty()) {
                    spawnEntityForRecord(level, rec);
                }
            }

            // 2. Periodically spawn new discoverable Oculi around exploring players (cap 6 within 170 blocks)
            if (tickCounter % 240 == 0) {
                int nearbyCount = worldData.countOculiNear(dimId, player.getX(), player.getZ(), 170.0);
                if (nearbyCount < 6) {
                    trySpawnOculusNear(level, worldData, player, 38.0, 120.0);
                }
            }
        }
    }

    /**
     * Used by {@link com.genshincraft.item.OculiCompassItem}: finds the closest uncollected Oculus in
     * {@code player}'s current dimension regardless of distance! If the dimension has 0 tracked Oculi,
     * immediately spawns a real discoverable Oculus 70-150 blocks away so the Compass always succeeds.
     */
    public static GenshinWorldData.OculusRecord locateOrManifestClosestOculus(ServerPlayer player) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        if (server == null) return null;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        String dimId = level.dimension().identifier().toString();

        GenshinWorldData.OculusRecord closest = worldData.findClosestOculus(dimId, player.getX(), player.getY(), player.getZ());
        if (closest == null) {
            closest = trySpawnOculusNear(level, worldData, player, 65.0, 145.0);
        }
        // Materialize immediately if its chunk is already loaded
        if (closest != null && level.isLoaded(closest.blockPos())) {
            final GenshinWorldData.OculusRecord found = closest;
            BlockPos bp = found.blockPos();
            List<OculusEntity> existing = level.getEntitiesOfClass(OculusEntity.class,
                    new AABB(bp).inflate(2.5), e -> found.id().equals(e.getRecordId()));
            if (existing.isEmpty()) {
                spawnEntityForRecord(level, found);
            }
        }
        return closest;
    }

    public static GenshinWorldData.OculusRecord trySpawnOculusNear(ServerLevel level, GenshinWorldData worldData,
                                                                   ServerPlayer player, double minDist, double maxDist) {
        String dimId = level.dimension().identifier().toString();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double dist = minDist + RNG.nextDouble() * (maxDist - minDist);
            int tx = (int) Math.round(player.getX() + Math.cos(angle) * dist);
            int tz = (int) Math.round(player.getZ() + Math.sin(angle) * dist);

            BlockPos spawnPos = findSafeFloatingPos(level, dimId, tx, tz, (int) Math.round(player.getY()));
            if (spawnPos == null) continue;

            // Keep nice spacing (>= 28 blocks from any other Oculus)
            if (worldData.countOculiNear(dimId, spawnPos.getX(), spawnPos.getZ(), 28.0) > 0) continue;

            Element el = chooseElementForLocation(level, dimId, spawnPos);
            GenshinWorldData.OculusRecord rec = worldData.addOculus(dimId, spawnPos, el);
            if (level.isLoaded(spawnPos)) {
                spawnEntityForRecord(level, rec);
            }
            return rec;
        }
        return null;
    }

    private static BlockPos findSafeFloatingPos(ServerLevel level, String dimId, int x, int z, int refY) {
        if ("minecraft:the_nether".equals(dimId)) {
            int baseY = Math.max(34, Math.min(110, refY));
            for (int dy = 0; dy <= 18; dy++) {
                int y = baseY + (dy % 2 == 0 ? dy / 2 : -(dy / 2));
                if (y < 32 || y > 118) continue;
                BlockPos p = new BlockPos(x, y, z);
                if (!level.isLoaded(p)) return new BlockPos(x, baseY + 3, z);
                if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                        && !level.getBlockState(p.below(2)).isAir()) {
                    return p.above();
                }
            }
            return new BlockPos(x, Math.max(40, Math.min(100, refY + 2)), z);
        }

        BlockPos check = new BlockPos(x, Math.max(64, refY), z);
        if (!level.isLoaded(check)) {
            // Unloaded chunk: pick gentle surface elevation near player height; materialized safely when approached
            return new BlockPos(x, Math.max(65, Math.min(130, refY + 4)), z);
        }
        int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (surfY < level.getMinY() + 4) {
            if ("minecraft:the_end".equals(dimId)) return null; // avoid void gaps in The End
            surfY = Math.max(64, refY);
        }
        int floatHeight = 2 + RNG.nextInt(5); // 2-6 blocks above terrain/trees for classic Genshin glide/climb discovery!
        return new BlockPos(x, Math.min(level.getMaxY() - 8, surfY + floatHeight), z);
    }

    public static Element chooseElementForLocation(ServerLevel level, String dimId, BlockPos pos) {
        // 28% wildcard chance so ALL 7 Oculi remain discoverable even if a player stays in one region!
        Element[] seven = Element.sevenElements();
        if (RNG.nextDouble() < 0.28) {
            return seven[RNG.nextInt(seven.length)];
        }
        if ("minecraft:the_nether".equals(dimId)) {
            return RNG.nextDouble() < 0.72 ? Element.PYRO : Element.GEO;
        }
        if ("minecraft:the_end".equals(dimId)) {
            return RNG.nextDouble() < 0.70 ? Element.ELECTRO : Element.ANEMO;
        }
        if (level.isLoaded(pos)) {
            Holder<Biome> holder = level.getBiome(pos);
            String biomeName = holder.unwrapKey().map(k -> k.identifier().getPath()).orElse("").toLowerCase();
            if (biomeName.contains("snow") || biomeName.contains("ice") || biomeName.contains("frozen") || biomeName.contains("grove")) {
                return Element.CRYO;
            }
            if (biomeName.contains("desert") || biomeName.contains("badlands") || biomeName.contains("savanna") || biomeName.contains("volcan")) {
                return RNG.nextDouble() < 0.65 ? Element.PYRO : Element.GEO;
            }
            if (biomeName.contains("ocean") || biomeName.contains("river") || biomeName.contains("beach") || biomeName.contains("swamp")) {
                return Element.HYDRO;
            }
            if (biomeName.contains("jungle") || biomeName.contains("forest") || biomeName.contains("lush") || biomeName.contains("mangrove") || biomeName.contains("taiga")) {
                return Element.DENDRO;
            }
            if (biomeName.contains("peak") || biomeName.contains("stony") || biomeName.contains("hill") || biomeName.contains("dripstone") || biomeName.contains("mountain")) {
                return RNG.nextDouble() < 0.60 ? Element.GEO : Element.ANEMO;
            }
            if (biomeName.contains("cherry") || biomeName.contains("dark_forest") || biomeName.contains("mushroom")) {
                return Element.ELECTRO;
            }
            if (biomeName.contains("plains") || biomeName.contains("meadow") || biomeName.contains("windswept")) {
                return Element.ANEMO;
            }
        }
        return seven[RNG.nextInt(seven.length)];
    }

    private static void spawnEntityForRecord(ServerLevel level, GenshinWorldData.OculusRecord rec) {
        OculusEntity ent = new OculusEntity(ModEntities.OCULUS, level);
        ent.configure(rec.element(), rec.id());
        ent.setPos(rec.x() + 0.5, rec.y() + 0.25, rec.z() + 0.5);
        level.addFreshEntity(ent);
    }
}
