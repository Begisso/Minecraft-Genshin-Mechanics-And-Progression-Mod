package com.genshincraft.world;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.element.Element;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.OculusEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Naturally spawns floating Elemental Oculi (all 7 elements!) ANYWHERE around exploring players:
 * - Surface & Villages (rooftops, courtyards, plains)
 * - Treetops & Forest Canopies
 * - Underwater (oceans, rivers, underwater ruins, lakes)
 * - Underground Caves & Deep Deepslate Caverns
 * - Under Lava (submerged inside fire-immune lava pools & Nether lava lakes!)
 * - Above Lava (floating 2-5 blocks over lava lakes & underground magma pools)
 * - Mountain Peaks & High Cliffs
 * Plus chest loot across every Minecraft structure via {@link RollOculusLootFunction}!
 */
public final class OculusWorldManager {
    public enum SpawnHabitat {
        SURFACE,
        TREETOP,
        UNDERWATER,
        CAVE,
        UNDER_LAVA,
        ABOVE_LAVA,
        MOUNTAIN_PEAK
    }

    public record SpawnCandidate(BlockPos pos, SpawnHabitat habitat) {}

    private static final Random RNG = new Random();
    private static int tickCounter = 0;

    private OculusWorldManager() {}

    /** Pure check: Oculi are NEVER allowed to spawn inside pocket Domain arenas (Abyssal Domain & Stygian Domain). */
    public static boolean isOculusSpawningAllowed(ResourceKey<Level> dimension) {
        if (dimension == null) return false;
        return !AbyssalDomainManager.ABYSSAL_DOMAIN_KEY.equals(dimension)
                && !StygianDomainManager.STYGIAN_DOMAIN_KEY.equals(dimension);
    }

    /** Pure string-ID check: Oculi are NEVER allowed in pocket Domain dimensions. */
    public static boolean isOculusSpawningAllowedDimId(String dimensionId) {
        if (dimensionId == null || dimensionId.isEmpty()) return false;
        return !AbyssalDomainManager.ABYSSAL_DOMAIN_KEY.identifier().toString().equals(dimensionId)
                && !StygianDomainManager.STYGIAN_DOMAIN_KEY.identifier().toString().equals(dimensionId);
    }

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

            // Never allow Oculi inside Abyssal or Stygian Domain arenas — and purge any legacy domain Oculi!
            if (!isOculusSpawningAllowed(level.dimension())) {
                if (worldData.removeOculiInDimension(dimId)) {
                    GenshinAttachments.markWorldDataDirty(server);
                }
                AABB arenaBox = new AABB(-AbyssalDomainManager.ARENA_RADIUS - 24, AbyssalDomainManager.ARENA_FLOOR_Y - 16,
                        -AbyssalDomainManager.ARENA_RADIUS - 24,
                        AbyssalDomainManager.ARENA_RADIUS + 24, AbyssalDomainManager.ARENA_FLOOR_Y + 64,
                        AbyssalDomainManager.ARENA_RADIUS + 24);
                for (OculusEntity stale : level.getEntitiesOfClass(OculusEntity.class, arenaBox)) {
                    stale.discard();
                }
                continue;
            }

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

            // 2. Periodically spawn new discoverable multi-habitat Oculi around exploring players (cap 10 within 170 blocks)
            if (tickCounter % 180 == 0) {
                int nearbyCount = worldData.countOculiNear(dimId, player.getX(), player.getZ(), 170.0);
                if (nearbyCount < 10) {
                    trySpawnOculusNear(level, worldData, player, 32.0, 125.0);
                }
            }
        }
    }

    /**
     * Used by {@link com.genshincraft.item.OculiCompassItem}: finds the closest uncollected Oculus in
     * {@code player}'s current dimension regardless of distance! If the dimension has 0 tracked Oculi,
     * immediately spawns a real discoverable Oculus 55-135 blocks away so the Compass always succeeds.
     */
    public static GenshinWorldData.OculusRecord locateOrManifestClosestOculus(ServerPlayer player) {
        ServerLevel level = player.level();
        if (!isOculusSpawningAllowed(level.dimension())) return null;
        MinecraftServer server = level.getServer();
        if (server == null) return null;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        String dimId = level.dimension().identifier().toString();

        GenshinWorldData.OculusRecord closest = worldData.findClosestOculus(dimId, player.getX(), player.getY(), player.getZ());
        if (closest == null) {
            closest = trySpawnOculusNear(level, worldData, player, 55.0, 135.0);
        }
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
        if (level == null || !isOculusSpawningAllowed(level.dimension())) return null;
        String dimId = level.dimension().identifier().toString();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double dist = minDist + RNG.nextDouble() * (maxDist - minDist);
            int tx = (int) Math.round(player.getX() + Math.cos(angle) * dist);
            int tz = (int) Math.round(player.getZ() + Math.sin(angle) * dist);

            SpawnCandidate candidate = findMultiHabitatPos(level, dimId, tx, tz, (int) Math.round(player.getY()));
            if (candidate == null) continue;
            BlockPos spawnPos = candidate.pos();

            // Keep comfortable spacing (>= 22 blocks from any other Oculus)
            if (worldData.countOculiNear(dimId, spawnPos.getX(), spawnPos.getZ(), 22.0) > 0) continue;

            Element el = chooseElementForLocation(level, dimId, spawnPos, candidate.habitat());
            GenshinWorldData.OculusRecord rec = worldData.addOculus(dimId, spawnPos, el);
            if (level.isLoaded(spawnPos)) {
                spawnEntityForRecord(level, rec);
            }
            return rec;
        }
        return null;
    }

    private static SpawnCandidate findMultiHabitatPos(ServerLevel level, String dimId, int x, int z, int refY) {
        if ("minecraft:the_nether".equals(dimId)) {
            List<SpawnCandidate> netherSpots = new ArrayList<>();
            BlockPos probe = new BlockPos(x, 64, z);
            if (!level.isLoaded(probe)) {
                int y = Math.max(33, Math.min(110, refY + RNG.nextInt(15) - 7));
                return new SpawnCandidate(new BlockPos(x, y, z), SpawnHabitat.CAVE);
            }
            for (int y = 24; y <= 116; y += 2) {
                BlockPos p = new BlockPos(x, y, z);
                if (level.getFluidState(p).is(FluidTags.LAVA)) {
                    netherSpots.add(new SpawnCandidate(p, SpawnHabitat.UNDER_LAVA));
                    if (level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir()) {
                        netherSpots.add(new SpawnCandidate(p.above(2 + RNG.nextInt(3)), SpawnHabitat.ABOVE_LAVA));
                    }
                } else if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                        && !level.getBlockState(p.below(2)).isAir()) {
                    netherSpots.add(new SpawnCandidate(p.above(), SpawnHabitat.CAVE));
                }
            }
            if (!netherSpots.isEmpty()) {
                return netherSpots.get(RNG.nextInt(netherSpots.size()));
            }
            return new SpawnCandidate(new BlockPos(x, Math.max(36, Math.min(100, refY + 2)), z), SpawnHabitat.CAVE);
        }

        BlockPos check = new BlockPos(x, Math.max(64, refY), z);
        if (!level.isLoaded(check)) {
            int r = RNG.nextInt(3);
            if (r == 0) {
                int caveY = Math.max(level.getMinY() + 12, Math.min(54, refY - 18));
                return new SpawnCandidate(new BlockPos(x, caveY, z), SpawnHabitat.CAVE);
            }
            return new SpawnCandidate(new BlockPos(x, Math.max(65, Math.min(130, refY + 4)), z), SpawnHabitat.SURFACE);
        }

        int minY = level.getMinY();
        int maxY = level.getMaxY();
        int surfMotion = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int surfNoLeaves = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int oceanFloor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);

        if (surfNoLeaves < minY + 4) {
            if ("minecraft:the_end".equals(dimId)) return null; // avoid void gaps in The End
            surfNoLeaves = Math.max(64, refY);
        }

        List<SpawnCandidate> specialHabitats = new ArrayList<>();

        // 1. Treetop / Forest Canopy
        if (surfMotion > surfNoLeaves + 1 && surfMotion < maxY - 5) {
            BlockState topBlock = level.getBlockState(new BlockPos(x, surfMotion - 1, z));
            if (topBlock.is(BlockTags.LEAVES)) {
                specialHabitats.add(new SpawnCandidate(
                        new BlockPos(x, Math.min(maxY - 6, surfMotion + 1 + RNG.nextInt(3)), z),
                        SpawnHabitat.TREETOP));
            }
        }

        // 2. Underwater (Oceans, Rivers, Lakes, Flooded Ruins)
        if (oceanFloor < surfNoLeaves - 2) {
            BlockPos waterCheck = new BlockPos(x, oceanFloor + 1, z);
            if (level.getFluidState(waterCheck).is(FluidTags.WATER)) {
                int span = Math.max(1, surfNoLeaves - oceanFloor - 1);
                int uy = oceanFloor + 1 + RNG.nextInt(span);
                specialHabitats.add(new SpawnCandidate(new BlockPos(x, uy, z), SpawnHabitat.UNDERWATER));
            }
        }

        // 3. Surface Lava Lakes (Under Lava & Above Lava)
        BlockPos surfFluidPos = new BlockPos(x, Math.max(minY + 2, surfNoLeaves - 1), z);
        if (level.getFluidState(surfFluidPos).is(FluidTags.LAVA)) {
            specialHabitats.add(new SpawnCandidate(surfFluidPos, SpawnHabitat.UNDER_LAVA));
            specialHabitats.add(new SpawnCandidate(
                    new BlockPos(x, Math.min(maxY - 6, surfNoLeaves + 2 + RNG.nextInt(4)), z),
                    SpawnHabitat.ABOVE_LAVA));
        }

        // 4. Mountain Peaks & High Cliffs
        if (surfNoLeaves >= 102) {
            specialHabitats.add(new SpawnCandidate(
                    new BlockPos(x, Math.min(maxY - 6, surfNoLeaves + 2 + RNG.nextInt(5)), z),
                    SpawnHabitat.MOUNTAIN_PEAK));
        }

        // 5. Underground Caves, Flooded Caves, Deep Lava Pools (Under & Above Lava)
        List<SpawnCandidate> caveSpots = new ArrayList<>();
        List<SpawnCandidate> lavaSpots = new ArrayList<>();
        int scanTop = Math.min(maxY - 8, Math.min(surfNoLeaves - 8, 90));
        for (int y = minY + 6; y <= scanTop; y += 3) {
            BlockPos p = new BlockPos(x, y, z);
            if (level.getFluidState(p).is(FluidTags.LAVA)) {
                lavaSpots.add(new SpawnCandidate(p, SpawnHabitat.UNDER_LAVA));
                if (level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir()) {
                    lavaSpots.add(new SpawnCandidate(p.above(2 + RNG.nextInt(3)), SpawnHabitat.ABOVE_LAVA));
                }
            } else if (level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p.above()).is(FluidTags.WATER)) {
                caveSpots.add(new SpawnCandidate(p, SpawnHabitat.UNDERWATER));
            } else if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                    && !level.getBlockState(p.below(2)).isAir()) {
                caveSpots.add(new SpawnCandidate(p.above(), SpawnHabitat.CAVE));
            }
        }
        if (!caveSpots.isEmpty()) {
            specialHabitats.add(caveSpots.get(RNG.nextInt(caveSpots.size())));
        }
        if (!lavaSpots.isEmpty()) {
            specialHabitats.add(lavaSpots.get(RNG.nextInt(lavaSpots.size())));
        }

        // 75% chance to pick a special non-surface habitat (cave, underwater, under/above lava, treetop, peak) when available!
        if (!specialHabitats.isEmpty() && RNG.nextDouble() < 0.75) {
            return specialHabitats.get(RNG.nextInt(specialHabitats.size()));
        }

        // Fallback: Villages / Surface / Rooftops floating 2-7 blocks above ground
        int floatHeight = 2 + RNG.nextInt(6);
        return new SpawnCandidate(new BlockPos(x, Math.min(maxY - 6, surfNoLeaves + floatHeight), z), SpawnHabitat.SURFACE);
    }

    /** Pure habitat-to-element thematic suggestion (used for both world spawning & unit tests). */
    public static Element suggestedElementForHabitat(SpawnHabitat habitat, Random rng) {
        if (habitat == null) return Element.ANEMO;
        return switch (habitat) {
            case UNDERWATER -> Element.HYDRO;
            case UNDER_LAVA, ABOVE_LAVA -> Element.PYRO;
            case TREETOP -> Element.DENDRO;
            case CAVE -> (rng != null && rng.nextBoolean()) ? Element.GEO : Element.ELECTRO;
            case MOUNTAIN_PEAK -> {
                if (rng == null) yield Element.ANEMO;
                int r = rng.nextInt(3);
                yield r == 0 ? Element.ANEMO : (r == 1 ? Element.CRYO : Element.GEO);
            }
            case SURFACE -> Element.ANEMO;
        };
    }

    public static Element chooseElementForLocation(ServerLevel level, String dimId, BlockPos pos) {
        return chooseElementForLocation(level, dimId, pos, SpawnHabitat.SURFACE);
    }

    public static Element chooseElementForLocation(ServerLevel level, String dimId, BlockPos pos, SpawnHabitat habitat) {
        // 25% wildcard chance so ALL 7 Oculi remain discoverable even if a player stays in one region!
        Element[] seven = Element.sevenElements();
        if (RNG.nextDouble() < 0.25) {
            return seven[RNG.nextInt(seven.length)];
        }
        if (habitat != null && habitat != SpawnHabitat.SURFACE && RNG.nextDouble() < 0.72) {
            return suggestedElementForHabitat(habitat, RNG);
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
