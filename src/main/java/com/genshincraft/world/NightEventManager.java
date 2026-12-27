package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.block.ModBlocks;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Manages nighttime Artifact Ley Lines (Monumental Petrified Irminsul Artifact Trees):
 * - Randomly sprout near players during night; require 20 vanilla Copper Nuggets to awaken!
 * - Towering 17-block-tall, ~15-block-wide sacred shrine tree with octagonal deepslate dais,
 *   8 sprawling gnarled roots, hollow-heart cathedral trunk, 10 sweeping boughs & luminous weeping canopy.
 * - Spawns 3 escalating waves (8 -> 10 -> 12 = 30 total vanilla-HP elemental guardians, including
 *   Elemental Shield bearers, Breezes, Blazes, Evokers, Phantoms & an Ancient Tree Warden Ravager!).
 * Unclaimed trees cleanly dissolve at sunrise without damaging any player builds.
 */
public final class NightEventManager {
    public static final int COPPER_NUGGET_COST = MinecraftProgressionMaterials.ARTIFACT_TREE_COPPER_NUGGET_COST;
    public static final int TOTAL_WAVES = 3;
    public static final int[] WAVE_MOB_COUNTS = {8, 10, 12};
    public static final double GUARDIAN_AGGRO_RANGE = 128.0;
    private static final int WAVE_TIMEOUT_TICKS = 4800; // 4 minutes per wave
    private static final Random RNG = new Random();

    public enum TreePart {
        CORE,
        LOG,
        LEAVES,
        ALTAR_BRICK,
        ALTAR_CHISELED,
        ALTAR_SLAB,
        ALTAR_PILLAR,
        VEIN_CALCITE
    }

    public record BlockOffset(int dx, int dy, int dz) {}

    private static final class ArtifactTreeSite {
        final BlockPos basePos;
        final BlockPos corePos;
        final Map<BlockPos, Block> placedBlocks = new LinkedHashMap<>();
        final ArtifactSet treeSet;
        boolean activated = false;
        boolean allowDaytime = false;
        boolean abyssalMoonEmpowered = false;
        UUID activePlayerUuid;
        int wave = 0;
        int timeoutTicks = WAVE_TIMEOUT_TICKS;
        final List<UUID> waveMobs = new ArrayList<>();

        ArtifactTreeSite(BlockPos basePos, BlockPos corePos, ArtifactSet treeSet) {
            this.basePos = basePos;
            this.corePos = corePos;
            this.treeSet = treeSet;
        }
    }

    /** Pure rule: an unactivated natural-night tree dissolves at sunrise; command/reattached trees stay intact. */
    public static boolean shouldDissolveUnactivatedSite(boolean activated, boolean isNight, boolean allowDaytime) {
        return !activated && !isNight && !allowDaytime;
    }

    private static final List<ArtifactTreeSite> SITES = new ArrayList<>();
    private static int spawnTicker = 0;

    private NightEventManager() {}

    /**
     * Pure-geometry generator for the Monumental Petrified Irminsul Artifact Tree.
     * Coordinates are relative to {@code basePos}:
     * - Altar sits at dy = 0
     * - Interactive Petrified Tree Core sits at (0, 1, 0) inside a hollow cathedral heart
     *   with clear 2-block-tall cardinal walkways (N/S/E/W) so players can always right-click it!
     * - Sprawling roots reach radius ~6, sweeping boughs reach radius ~7, luminous weeping canopy reaches dy = 16!
     */
    public static Map<BlockOffset, TreePart> generateTreeLayout(Random rng) {
        Map<BlockOffset, TreePart> map = new LinkedHashMap<>();

        // 1. Octagonal Ancient Deepslate Shrine Dais (dy = 0) + 4 Corner Lantern Pillars
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > 4.65) continue;
                if (dx == 0 && dz == 0) {
                    map.put(new BlockOffset(0, 0, 0), TreePart.ALTAR_CHISELED);
                } else if (dist <= 3.35) {
                    boolean cardinalInlay = (dx == 0 && Math.abs(dz) <= 3) || (dz == 0 && Math.abs(dx) <= 3);
                    map.put(new BlockOffset(dx, 0, dz), cardinalInlay ? TreePart.VEIN_CALCITE : TreePart.ALTAR_BRICK);
                } else {
                    map.put(new BlockOffset(dx, 0, dz), TreePart.ALTAR_SLAB);
                }
            }
        }
        // 4 Diagonal Shrine Pillars topped with glowing Petrified Leaf orbs
        int[][] shrinePillars = {{4, 4}, {4, -4}, {-4, 4}, {-4, -4}};
        for (int[] p : shrinePillars) {
            map.put(new BlockOffset(p[0], 0, p[1]), TreePart.ALTAR_CHISELED);
            map.put(new BlockOffset(p[0], 1, p[1]), TreePart.ALTAR_PILLAR);
            map.put(new BlockOffset(p[0], 2, p[1]), TreePart.ALTAR_PILLAR);
            map.put(new BlockOffset(p[0], 3, p[1]), TreePart.LEAVES);
        }

        // 2. Hollow-Heart Cathedral Lower Trunk (dy = 1..3) framing the Core at (0, 1, 0)
        int[][] cornerCols = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] c : cornerCols) {
            for (int dy = 1; dy <= 4; dy++) {
                map.put(new BlockOffset(c[0], dy, c[1]), TreePart.LOG);
            }
        }
        // Overhead arch keystones at dy = 3 above the 4 cardinal entryways (leaving dy = 1..2 open!)
        int[][] cardinalDirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : cardinalDirs) {
            map.put(new BlockOffset(d[0], 3, d[1]), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 2, 3, d[1] * 2), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 3, 2, d[1] * 3), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 4, 1, d[1] * 4), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 5, 0, d[1] * 5), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 6, 0, d[1] * 6), TreePart.LOG);
            // Glowing moss/blossom accent perched on outer arch knee
            map.put(new BlockOffset(d[0] * 3, 3, d[1] * 3), TreePart.LEAVES);
        }
        // Glowing heart keystone right above the hollow chamber
        map.put(new BlockOffset(0, 3, 0), TreePart.LEAVES);

        // 3. 4 Diagonal Sprawling Gnarled Buttress Roots (reaching radius 5-6)
        int[][] diagDirs = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] d : diagDirs) {
            map.put(new BlockOffset(d[0] * 2, 3, d[1] * 2), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 2, 2, d[1] * 2), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 3, 1, d[1] * 3), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 3, 0, d[1] * 3), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 4, 0, d[1] * 3), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 3, 0, d[1] * 4), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 5, 0, d[1] * 4), TreePart.LOG);
            // Side tendril roots curling outward
            map.put(new BlockOffset(d[0] * 2, 1, d[1] * 1), TreePart.LOG);
            map.put(new BlockOffset(d[0] * 1, 1, d[1] * 2), TreePart.LOG);
        }

        // 4. Thick Spiraling Cathedral Mid-Trunk (dy = 4..9) with Calcite Ley-Line Veins
        for (int dy = 4; dy <= 9; dy++) {
            double spiralAngle = dy * 0.65;
            double radius = dy <= 6 ? 1.65 : (dy <= 8 ? 1.40 : 1.15);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double dist = Math.hypot(dx, dz);
                    if (dist <= radius) {
                        boolean centerVein = (dx == 0 && dz == 0);
                        map.put(new BlockOffset(dx, dy, dz), centerVein ? TreePart.VEIN_CALCITE : TreePart.LOG);
                    }
                }
            }
            // Twin helical bark ribs spiraling up the exterior of the trunk
            for (int rib = 0; rib < 2; rib++) {
                double a = spiralAngle + rib * Math.PI;
                int rx = (int) Math.round(Math.cos(a) * 1.9);
                int rz = (int) Math.round(Math.sin(a) * 1.9);
                map.put(new BlockOffset(rx, dy, rz), TreePart.LOG);
            }
        }

        // 5. 6 Wide Sweeping Primary Boughs (dy = 8..13, horizontal reach 5.5..6.8)
        List<BlockOffset> canopyCenters = new ArrayList<>();
        double baseAngleOffset = rng.nextDouble() * Math.PI * 2.0;
        for (int b = 0; b < 6; b++) {
            double angle = baseAngleOffset + (Math.PI * 2.0 * b) / 6.0 + (rng.nextDouble() - 0.5) * 0.22;
            double reach = 5.4 + rng.nextDouble() * 1.4;
            int startY = (b % 2 == 0) ? 8 : 9;
            int endY = 12 + (b % 2);
            BlockOffset tip = carveCurvedBranch(map, 0, startY, 0, angle, reach, endY - startY, true);
            canopyCenters.add(tip);

            // Mid-branch fork curling sideways for silhouette richness
            double forkAngle = angle + ((b % 2 == 0) ? 0.55 : -0.55);
            int midX = (int) Math.round(Math.cos(angle) * reach * 0.45);
            int midZ = (int) Math.round(Math.sin(angle) * reach * 0.45);
            int midY = startY + 2;
            BlockOffset forkTip = carveCurvedBranch(map, midX, midY, midZ, forkAngle, 3.0, 2.5, false);
            canopyCenters.add(forkTip);
        }

        // 6. 4 Lofty Secondary Crown Branches arching toward the apex (dy = 9..15)
        for (int u = 0; u < 4; u++) {
            double angle = baseAngleOffset + 0.40 + (Math.PI * 0.5 * u) + (rng.nextDouble() - 0.5) * 0.20;
            BlockOffset highTip = carveCurvedBranch(map, 0, 9, 0, angle, 3.3, 4.8, false);
            canopyCenters.add(highTip);
        }
        // Central sacred apex spire
        for (int dy = 10; dy <= 14; dy++) {
            map.put(new BlockOffset(0, dy, 0), dy == 14 ? TreePart.LEAVES : TreePart.LOG);
        }
        canopyCenters.add(new BlockOffset(0, 15, 0));

        // 7. Lush Multi-Tiered Luminous Canopy Clusters + Hanging Weeping Irminsul Vines
        for (int idx = 0; idx < canopyCenters.size(); idx++) {
            BlockOffset center = canopyCenters.get(idx);
            boolean isApex = (idx == canopyCenters.size() - 1);
            double rx = isApex ? 3.8 : 2.9;
            double ry = isApex ? 2.1 : 1.75;
            addCanopyCluster(map, center.dx(), center.dy(), center.dz(), rx, ry, rng);
        }

        // Hanging luminous willow-like tendrils along the outer canopy underside (always dy >= 6 for headroom!)
        List<BlockOffset> leafPositions = new ArrayList<>();
        for (Map.Entry<BlockOffset, TreePart> e : map.entrySet()) {
            if (e.getValue() == TreePart.LEAVES && e.getKey().dy() >= 9) {
                double horiz = Math.hypot(e.getKey().dx(), e.getKey().dz());
                if (horiz >= 3.2) {
                    leafPositions.add(e.getKey());
                }
            }
        }
        for (BlockOffset lp : leafPositions) {
            BlockOffset below = new BlockOffset(lp.dx(), lp.dy() - 1, lp.dz());
            if (!map.containsKey(below) && rng.nextDouble() < 0.24) {
                int len = 1 + rng.nextInt(3); // 1..3 blocks hanging down
                for (int k = 1; k <= len; k++) {
                    int ny = lp.dy() - k;
                    if (ny < 6) break;
                    map.putIfAbsent(new BlockOffset(lp.dx(), ny, lp.dz()), TreePart.LEAVES);
                }
            }
        }

        // 8. Guarantee open 2-block-tall cardinal walkways AND the radiant Core at (0, 1, 0)!
        for (int[] d : cardinalDirs) {
            for (int step = 1; step <= 3; step++) {
                map.remove(new BlockOffset(d[0] * step, 1, d[1] * step));
                map.remove(new BlockOffset(d[0] * step, 2, d[1] * step));
            }
        }
        map.remove(new BlockOffset(0, 2, 0));
        map.put(new BlockOffset(0, 1, 0), TreePart.CORE);

        return map;
    }

    private static BlockOffset carveCurvedBranch(Map<BlockOffset, TreePart> map,
                                                 int sx, int sy, int sz,
                                                 double angle, double reach, double rise,
                                                 boolean thickBase) {
        int steps = Math.max(5, (int) Math.ceil(reach * 2.0));
        int lastX = sx, lastY = sy, lastZ = sz;
        for (int s = 1; s <= steps; s++) {
            double t = (double) s / steps;
            // Arch outward fast, then sweep gracefully upward toward the tip (classic Irminsul curve!)
            double horiz = reach * Math.pow(t, 0.88);
            double vert = rise * (0.35 * t + 0.65 * t * t);
            int bx = sx + (int) Math.round(Math.cos(angle) * horiz);
            int by = sy + (int) Math.round(vert);
            int bz = sz + (int) Math.round(Math.sin(angle) * horiz);
            map.put(new BlockOffset(bx, by, bz), TreePart.LOG);
            if (thickBase && t < 0.45) {
                map.put(new BlockOffset(bx, by - 1, bz), TreePart.LOG);
            }
            lastX = bx;
            lastY = by;
            lastZ = bz;
        }
        return new BlockOffset(lastX, lastY, lastZ);
    }

    private static void addCanopyCluster(Map<BlockOffset, TreePart> map,
                                         int cx, int cy, int cz,
                                         double rx, double ry, Random rng) {
        int irx = (int) Math.ceil(rx);
        int iry = (int) Math.ceil(ry);
        for (int dx = -irx; dx <= irx; dx++) {
            for (int dy = -iry + 1; dy <= iry; dy++) {
                for (int dz = -irx; dz <= irx; dz++) {
                    double norm = (dx * dx) / (rx * rx) + (dy * dy) / (ry * ry) + (dz * dz) / (rx * rx);
                    if (norm > 1.05) continue;
                    if (norm > 0.78 && rng.nextDouble() < 0.35) continue; // organic dappled canopy edges
                    BlockOffset off = new BlockOffset(cx + dx, cy + dy, cz + dz);
                    map.putIfAbsent(off, TreePart.LEAVES);
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld == null) return;
        boolean isNight = overworld.isDarkOutside();

        // 1. Spawn random Petrified Artifact Trees during night (~every 35s)
        if (isNight && !overworld.players().isEmpty()) {
            spawnTicker++;
            if (spawnTicker >= 700) {
                spawnTicker = 0;
                for (ServerPlayer player : overworld.players()) {
                    long nearbyCount = SITES.stream()
                            .filter(s -> s.corePos.closerThan(player.blockPosition(), 95.0))
                            .count();
                    if (nearbyCount < 3) {
                        trySpawnRandomNear(overworld, player);
                    }
                }
            }
        } else {
            spawnTicker = 0;
        }

        // 2. Tick existing trees (rich ambient particles, daytime despawn, 3-wave combat progression)
        boolean treesChanged = false;
        Iterator<ArtifactTreeSite> it = SITES.iterator();
        while (it.hasNext()) {
            ArtifactTreeSite site = it.next();

            if (shouldDissolveUnactivatedSite(site.activated, isNight, site.allowDaytime)) {
                clearPlacedBlocks(overworld, site);
                it.remove();
                treesChanged = true;
                continue;
            }

            if (overworld.getGameTime() % 6 == 0) {
                // Radiant Ley Line motes swirling around the altar & core
                overworld.sendParticles(ParticleTypes.ENCHANT,
                        site.corePos.getX() + 0.5, site.corePos.getY() + 1.2, site.corePos.getZ() + 0.5,
                        10, 2.6, 1.8, 2.6, 0.06);
                // Rising glowing sparkles along the monumental trunk & high canopy
                overworld.sendParticles(ParticleTypes.END_ROD,
                        site.corePos.getX() + 0.5, site.corePos.getY() + 10.5, site.corePos.getZ() + 0.5,
                        10, 5.2, 3.6, 5.2, 0.015);
                // Drifting luminous Irminsul petals falling from the canopy
                overworld.sendParticles(ParticleTypes.SNOWFLAKE,
                        site.corePos.getX() + 0.5, site.corePos.getY() + 11.5, site.corePos.getZ() + 0.5,
                        6, 5.0, 2.5, 5.0, 0.01);
            }

            if (!site.activated) continue;

            site.timeoutTicks--;
            ServerPlayer owner = site.activePlayerUuid == null ? null : server.getPlayerList().getPlayer(site.activePlayerUuid);
            if (site.timeoutTicks <= 0 || owner == null || !owner.isAlive()) {
                discardRemainingWaveMobs(overworld, site);
                clearPlacedBlocks(overworld, site);
                it.remove();
                treesChanged = true;
                continue;
            }

            if (site.timeoutTicks % 10 != 0) continue;
            double treeX = site.corePos.getX() + 0.5;
            double treeY = site.corePos.getY() + 0.5;
            double treeZ = site.corePos.getZ() + 0.5;
            double maxDistSq = GUARDIAN_AGGRO_RANGE * GUARDIAN_AGGRO_RANGE;
            boolean playerWithinRange = owner.distanceToSqr(treeX, treeY, treeZ) <= maxDistSq;
            int beforeMobs = site.waveMobs.size();

            site.waveMobs.removeIf(id -> {
                var e = overworld.getEntity(id);
                if (e == null || !e.isAlive() || !(e instanceof LivingEntity)) return true;
                if (e instanceof Mob guardian) {
                    guardian.setGlowingTag(true);
                    if (guardian instanceof com.genshincraft.entity.PhantomArenaTetherAccess tether && !tether.genshincraft$hasTreeArenaTether()) {
                        tether.genshincraft$setTreeArenaTether(site.corePos, 14.0, 8);
                    }
                    if (playerWithinRange && guardian.distanceToSqr(treeX, treeY, treeZ) <= maxDistSq) {
                        enforceGuardianAggro(guardian, owner);
                    }
                }
                return false;
            });
            if (site.waveMobs.size() != beforeMobs) treesChanged = true;

            if (site.waveMobs.isEmpty()) {
                if (site.wave < TOTAL_WAVES) {
                    site.timeoutTicks = WAVE_TIMEOUT_TICKS;
                    spawnWave(overworld, site, owner);
                    treesChanged = true;
                } else {
                    grantTreeRewards(overworld, site, owner);
                    clearPlacedBlocks(overworld, site);
                    it.remove();
                    treesChanged = true;
                }
            }
        }
        if (treesChanged || overworld.getGameTime() % 40 == 0) {
            broadcastTrees(overworld);
        }
    }

    public static List<com.genshincraft.network.GenshinNetworking.ArtifactTreeSnapshot> buildTreeSnapshots() {
        List<com.genshincraft.network.GenshinNetworking.ArtifactTreeSnapshot> out = new ArrayList<>(SITES.size());
        for (ArtifactTreeSite s : SITES) {
            out.add(new com.genshincraft.network.GenshinNetworking.ArtifactTreeSnapshot(
                    s.corePos.getX(), s.corePos.getY(), s.corePos.getZ(),
                    s.treeSet.id(), s.activated, s.wave, s.waveMobs.size()
            ));
        }
        return out;
    }

    public static void syncTreesToPlayer(ServerPlayer player) {
        if (player == null) return;
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                new com.genshincraft.network.GenshinNetworking.SyncArtifactTreesPayload(buildTreeSnapshots()));
    }

    public static void broadcastTrees(ServerLevel world) {
        if (world == null || world.players().isEmpty()) return;
        var payload = new com.genshincraft.network.GenshinNetworking.SyncArtifactTreesPayload(buildTreeSnapshots());
        for (ServerPlayer p : world.players()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, payload);
        }
    }

    private static void trySpawnRandomNear(ServerLevel world, ServerPlayer player) {
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double dist = 24.0 + RNG.nextDouble() * 26.0;
            int x = (int) Math.round(player.getX() + Math.cos(angle) * dist);
            int z = (int) Math.round(player.getZ() + Math.sin(angle) * dist);
            if (!world.hasChunk(x >> 4, z >> 4)) continue;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState below = world.getBlockState(pos.below());
            if (!below.isSolidRender() || !world.getBlockState(pos).isAir()) continue;
            if (below.is(Blocks.WATER) || below.is(Blocks.LAVA)) continue;

            spawnArtifactTreeAt(world, pos, player, false);
            return;
        }
    }

    public static boolean spawnArtifactTreeAt(ServerLevel world, BlockPos basePos, ServerPlayer notifyPlayer) {
        return spawnArtifactTreeAt(world, basePos, notifyPlayer, true);
    }

    public static boolean spawnArtifactTreeAt(ServerLevel world, BlockPos basePos, ServerPlayer notifyPlayer, boolean allowDaytime) {
        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet set = sets[RNG.nextInt(sets.length)];
        BlockPos corePos = basePos.above(1);
        ArtifactTreeSite site = new ArtifactTreeSite(basePos.immutable(), corePos.immutable(), set);
        site.allowDaytime = allowDaytime;

        Map<BlockOffset, TreePart> layout = generateTreeLayout(RNG);
        for (Map.Entry<BlockOffset, TreePart> e : layout.entrySet()) {
            BlockOffset off = e.getKey();
            BlockPos target = basePos.offset(off.dx(), off.dy(), off.dz());
            BlockState state = blockStateFor(e.getValue());
            placeIfReplaceable(world, target, state, site, e.getValue() == TreePart.CORE);

            // Ground altar rim & outer root tips into slopes (up to 2 air blocks below dy = 0) so the tree never floats!
            if (off.dy() == 0 && (e.getValue() == TreePart.LOG || e.getValue() == TreePart.ALTAR_BRICK
                    || e.getValue() == TreePart.ALTAR_CHISELED || e.getValue() == TreePart.ALTAR_SLAB)) {
                BlockState foundation = (e.getValue() == TreePart.LOG)
                        ? ModBlocks.PETRIFIED_LOG.defaultBlockState()
                        : Blocks.DEEPSLATE_BRICKS.defaultBlockState();
                for (int down = 1; down <= 2; down++) {
                    BlockPos below = target.below(down);
                    if (world.getBlockState(below).isAir() || world.getBlockState(below).canBeReplaced()) {
                        placeIfReplaceable(world, below, foundation, site, false);
                    } else {
                        break;
                    }
                }
            }
        }

        if (notifyPlayer != null) {
            // Leading spaces reserve clean room for the inline Artifact Set icon rendered directly in chat!
            notifyPlayer.sendSystemMessage(Component.literal("   ✦ Artifact Tree (" + set.displayName()
                    + ") sprouted at [" + corePos.getX() + ", " + corePos.getY() + ", " + corePos.getZ()
                    + "]! (Right-click Core with " + COPPER_NUGGET_COST + " Copper Nuggets — 3 Waves / 30 Guardians!)")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }

        SITES.add(site);
        broadcastTrees(world);
        return true;
    }

    private static BlockState blockStateFor(TreePart part) {
        return switch (part) {
            case CORE -> ModBlocks.PETRIFIED_TREE_CORE.defaultBlockState();
            case LOG -> ModBlocks.PETRIFIED_LOG.defaultBlockState();
            case LEAVES -> ModBlocks.PETRIFIED_LEAVES.defaultBlockState();
            case ALTAR_BRICK -> Blocks.DEEPSLATE_BRICKS.defaultBlockState();
            case ALTAR_CHISELED -> Blocks.CHISELED_DEEPSLATE.defaultBlockState();
            case ALTAR_SLAB -> Blocks.DEEPSLATE_BRICK_SLAB.defaultBlockState();
            case ALTAR_PILLAR -> Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState();
            case VEIN_CALCITE -> Blocks.CALCITE.defaultBlockState();
        };
    }

    private static void placeIfReplaceable(ServerLevel world, BlockPos pos, BlockState state,
                                           ArtifactTreeSite site, boolean forceCore) {
        BlockState existing = world.getBlockState(pos);
        if (forceCore || existing.isAir() || existing.canBeReplaced()) {
            world.setBlockAndUpdate(pos, state);
            site.placedBlocks.put(pos.immutable(), state.getBlock());
        }
    }

    public static void tryActivatePetrifiedTree(ServerPlayer player, BlockPos pos) {
        ArtifactTreeSite site = null;
        for (ArtifactTreeSite s : SITES) {
            if (s.corePos.equals(pos)) {
                site = s;
                break;
            }
        }
        if (site == null) {
            ArtifactSet[] sets = ArtifactSet.values();
            site = new ArtifactTreeSite(pos.below(), pos.immutable(), sets[RNG.nextInt(sets.length)]);
            // Never auto-dissolve an orphaned/reattached tree on the next tick when a challenge is rejected!
            site.allowDaytime = true;
            scanSurroundingTreeBlocks(player.level(), pos, site);
            SITES.add(site);
            broadcastTrees(player.level());
        }
        activateSite(player, site);
    }

    /**
     * Scans the Monumental Irminsul Tree bounding volume around an untracked {@code PETRIFIED_TREE_CORE}
     * so clearing the site always removes the ENTIRE tree (logs, leaves, core, and altar dais if logs/leaves
     * confirm it is a generated tree — never damaging player builds around a standalone Creative core!).
     */
    private static void scanSurroundingTreeBlocks(ServerLevel world, BlockPos corePos, ArtifactTreeSite site) {
        site.placedBlocks.put(corePos.immutable(), ModBlocks.PETRIFIED_TREE_CORE);
        BlockPos base = corePos.below();
        boolean foundPetrifiedStructure = false;

        for (int dx = -8; dx <= 8; dx++) {
            for (int dy = -2; dy <= 17; dy++) {
                for (int dz = -8; dz <= 8; dz++) {
                    BlockPos bp = base.offset(dx, dy, dz);
                    Block b = world.getBlockState(bp).getBlock();
                    if (b == ModBlocks.PETRIFIED_TREE_CORE || b == ModBlocks.PETRIFIED_LOG || b == ModBlocks.PETRIFIED_LEAVES) {
                        site.placedBlocks.put(bp.immutable(), b);
                        if (b == ModBlocks.PETRIFIED_LOG || b == ModBlocks.PETRIFIED_LEAVES) {
                            foundPetrifiedStructure = true;
                        }
                    }
                }
            }
        }

        if (foundPetrifiedStructure) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dy = -2; dy <= 3; dy++) {
                    for (int dz = -5; dz <= 5; dz++) {
                        if (Math.hypot(dx, dz) > 5.8) continue;
                        BlockPos bp = base.offset(dx, dy, dz);
                        Block b = world.getBlockState(bp).getBlock();
                        if (b == Blocks.DEEPSLATE_BRICKS || b == Blocks.CHISELED_DEEPSLATE
                                || b == Blocks.DEEPSLATE_BRICK_SLAB || b == Blocks.DEEPSLATE_BRICK_WALL
                                || b == Blocks.CALCITE) {
                            site.placedBlocks.putIfAbsent(bp.immutable(), b);
                        }
                    }
                }
            }
        }
    }

    private static void activateSite(ServerPlayer player, ArtifactTreeSite site) {
        if (site.activated) {
            player.sendOverlayMessage(Component.literal("Artifact Tree (" + site.treeSet.displayName() + ") active — Wave " + site.wave + "/"
                    + TOTAL_WAVES + ", " + site.waveMobs.size() + " guardians left!")
                    .withStyle(s -> s.withColor(0xFFCC66)));
            return;
        }

        if (!player.isCreative()) {
            int nuggets = GenshinServerHandler.countItem(player.getInventory(), Items.COPPER_NUGGET);
            if (nuggets < COPPER_NUGGET_COST) {
                player.sendOverlayMessage(Component.literal("Artifact Tree (" + site.treeSet.displayName()
                        + "): Need " + COPPER_NUGGET_COST + " Copper Nuggets to open (have " + nuggets + ")!")
                        .withStyle(s -> s.withColor(0xFF7766)));
                return;
            }
            GenshinServerHandler.consumeItem(player.getInventory(), Items.COPPER_NUGGET, COPPER_NUGGET_COST);
        }

        site.activated = true;
        site.abyssalMoonEmpowered = AbyssalMoonManager.isAbyssalMoonActive(player.level());
        site.activePlayerUuid = player.getUUID();
        site.timeoutTicks = WAVE_TIMEOUT_TICKS;

        if (site.abyssalMoonEmpowered) {
            player.sendSystemMessage(Component.literal("   ☾ ABYSSAL MOON ARTIFACT TREE AWAKENED (-" + COPPER_NUGGET_COST
                    + " Copper Nuggets)! Guardians empowered (2× HP/DMG & gear) — Reward: 5× Drops & 2× Higher-Tier "
                    + site.treeSet.displayName() + " Artifacts!").withStyle(s -> s.withColor(0xD478FF)));
        } else {
            player.sendSystemMessage(Component.literal("   ✦ Artifact Tree Awakened (-" + COPPER_NUGGET_COST
                    + " Copper Nuggets)! Survive " + TOTAL_WAVES + " escalating waves for "
                    + site.treeSet.displayName() + " Artifacts!").withStyle(s -> s.withColor(0xFFD740)));
        }
        spawnWave(player.level(), site, player);
        broadcastTrees(player.level());
    }

    private static void spawnWave(ServerLevel world, ArtifactTreeSite site, ServerPlayer player) {
        site.wave++;
        site.waveMobs.clear();
        boolean abyssMoonWave = site.abyssalMoonEmpowered || AbyssalMoonManager.isAbyssalMoonActive(world);
        if (abyssMoonWave) {
            site.abyssalMoonEmpowered = true;
        }
        Element[] elems = Element.sevenElements();
        int waveIdx = Math.max(0, Math.min(WAVE_MOB_COUNTS.length - 1, site.wave - 1));
        int count = WAVE_MOB_COUNTS[waveIdx];

        for (int i = 0; i < count; i++) {
            double ringRadius = (i % 2 == 0) ? 7.5 : 10.5;
            double angle = (Math.PI * 2.0 * i) / count + RNG.nextDouble() * 0.25;
            double sx = site.corePos.getX() + 0.5 + Math.cos(angle) * ringRadius;
            double sz = site.corePos.getZ() + 0.5 + Math.sin(angle) * ringRadius;
            int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(sx), (int) Math.floor(sz));
            double sy = Math.max(site.basePos.getY(), surfaceY) + 0.2;

            Mob mob = createWaveGuardian(world, site.wave, i);
            if (mob == null) continue;

            boolean aerial = (mob.getType() == EntityTypes.PHANTOM || mob.getType() == EntityTypes.BLAZE || mob.getType() == EntityTypes.BREEZE);
            if (aerial) {
                sy = site.corePos.getY() + (mob.getType() == EntityTypes.PHANTOM ? 4.5 : 3.0);
            }

            mob.snapTo(sx, sy, sz, RNG.nextFloat() * 360f, 0);
            if (mob instanceof com.genshincraft.entity.PhantomArenaTetherAccess tether) {
                tether.genshincraft$setTreeArenaTether(site.corePos, 14.0, 8);
            }
            Element el = elems[RNG.nextInt(elems.length)];
            boolean isWarden = (mob.getType() == EntityTypes.RAVAGER || mob.getType() == EntityTypes.EVOKER);
            String title = abyssMoonWave
                    ? (isWarden ? "[☾ Abyssal Warden · " + el.displayName() + "] " : "[☾ Abyssal " + el.displayName() + "] ")
                    : (isWarden ? "[Tree Warden · " + el.displayName() + "] " : "[Ley Line " + el.displayName() + "] ");
            mob.setCustomName(Component.literal(title + mob.getType().getDescription().getString())
                    .withStyle(s -> s.withColor(abyssMoonWave ? 0xD478FF : el.rgbColor())));
            mob.setCustomNameVisible(true);
            highlightGuardian(world, mob, el, isWarden);

            // Equip ~35% (or ~55% during Abyssal Moon!) of eligible bipedal guardians with a matching Elemental Shield!
            double shieldChance = abyssMoonWave ? 0.55 : 0.35;
            if (canCarryElementalShield(mob) && RNG.nextDouble() < shieldChance && mob.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
                mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ElementalShieldItem.itemForElement(el)));
            }

            // Apply full Weekly Abyssal Moon mob buffs (2× HP, 2× Melee/Ranged DMG, heavy enchanted gear & shields) to every Tree guardian!
            if (abyssMoonWave) {
                AbyssalMoonManager.empowerMobForAbyssalMoon(world, mob);
            }

            world.addFreshEntity(mob);
            enforceGuardianAggro(mob, player);
            GenshinAttachments.getAura(mob).setAura(el, 2.0f, ReactionCalculator.decayRateForGauge(2.0f));
            ElementalCombatEngine.spawnElementParticles(world, sx, sy + 1.0, sz, el, 10);
            site.waveMobs.add(mob.getUUID());
        }

        GenshinSounds.play(world, site.corePos.getX() + 0.5, site.corePos.getY() + 1.5, site.corePos.getZ() + 0.5,
                GenshinSounds.WORLD_DOMAIN_START, SoundSource.PLAYERS, 0.95f, 1.0f + (site.wave - 1) * 0.05f);
        if (abyssMoonWave) {
            player.sendOverlayMessage(Component.literal("☾ Abyssal Wave " + site.wave + "/" + TOTAL_WAVES
                    + " — " + site.waveMobs.size() + " Empowered Guardians (2× HP/DMG · 5× Loot)!")
                    .withStyle(s -> s.withColor(0xD888FF)));
        } else {
            player.sendOverlayMessage(Component.literal("⚔ Wave " + site.wave + "/" + TOTAL_WAVES
                    + " — " + site.waveMobs.size() + " Elemental Guardians Awakened!")
                    .withStyle(s -> s.withColor(0xFFD966)));
        }
    }

    private static Mob createWaveGuardian(ServerLevel world, int wave, int idx) {
        if (wave == 1) {
            return switch (idx % 6) {
                case 0 -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
                case 1 -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
                case 2 -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
                case 3 -> EntityTypes.BOGGED.create(world, EntitySpawnReason.EVENT);
                case 4 -> EntityTypes.HUSK.create(world, EntitySpawnReason.EVENT);
                default -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            };
        } else if (wave == 2) {
            return switch (idx % 7) {
                case 0 -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
                case 1 -> EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
                case 2 -> EntityTypes.BREEZE.create(world, EntitySpawnReason.EVENT);
                case 3 -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
                case 4 -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
                case 5 -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
                default -> EntityTypes.BOGGED.create(world, EntitySpawnReason.EVENT);
            };
        } else {
            // Wave 3: Ancient Tree Warden Ravager + 2 Evokers + elite elemental swarm!
            if (idx == 0) return EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            if (idx == 1 || idx == 6) return EntityTypes.EVOKER.create(world, EntitySpawnReason.EVENT);
            return switch (idx % 6) {
                case 0 -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
                case 1 -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
                case 2 -> EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
                case 3 -> EntityTypes.BREEZE.create(world, EntitySpawnReason.EVENT);
                case 4 -> EntityTypes.PHANTOM.create(world, EntitySpawnReason.EVENT);
                default -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            };
        }
    }

    private static boolean canCarryElementalShield(Mob mob) {
        var type = mob.getType();
        return type == EntityTypes.WITHER_SKELETON
                || type == EntityTypes.VINDICATOR
                || type == EntityTypes.HUSK
                || type == EntityTypes.STRAY
                || type == EntityTypes.BOGGED;
    }

    /**
     * Highlights an Artifact Tree Guardian with an element-colored glowing outline visible through
     * trees, hills, and darkness so players can always spot remaining wave guardians!
     */
    public static void highlightGuardian(ServerLevel world, LivingEntity mob, Element element, boolean bossWarden) {
        mob.setGlowingTag(true);
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 12000, 0, false, false));
        TeamColor color = bossWarden ? TeamColor.GOLD : switch (element) {
            case PYRO -> TeamColor.RED;
            case HYDRO -> TeamColor.BLUE;
            case CRYO -> TeamColor.AQUA;
            case ELECTRO -> TeamColor.LIGHT_PURPLE;
            case DENDRO -> TeamColor.GREEN;
            case GEO -> TeamColor.GOLD;
            case ANEMO -> TeamColor.DARK_AQUA;
            case PHOTO -> TeamColor.YELLOW;
            case ABYSS -> TeamColor.DARK_PURPLE;
            case PHYSICAL -> TeamColor.WHITE;
        };
        String teamName = "gc_glow_" + (bossWarden ? "warden" : element.id());
        Scoreboard scoreboard = world.getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            team = scoreboard.addPlayerTeam(teamName);
            team.setColor(Optional.of(color));
        }
        scoreboard.addPlayerToTeam(mob.getStringUUID(), team);
    }

    /**
     * Permanently locks a guardian onto the challenging player anywhere within 128 blocks —
     * WORKING THROUGH WALLS, TERRAIN, AND BEHIND THE ARTIFACT TREE TRUNK!
     * - Sets Follow Range to 128 blocks, Target, Revenge (lastHurtByMob -> bypasses LoS target decay!),
     *   and Brain memories (ATTACK_TARGET / HURT_BY_ENTITY -> unlocks Breezes & Brain-based mobs!).
     * - Actively pushes navigation & flanking steering around solid obstacles whenever line-of-sight is blocked,
     *   while respecting Frozen immobilization.
     */
    public static void enforceGuardianAggro(Mob mob, ServerPlayer player) {
        if (mob == null || player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) return;
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null && follow.getBaseValue() < GUARDIAN_AGGRO_RANGE) {
            follow.setBaseValue(GUARDIAN_AGGRO_RANGE);
        }
        mob.setPersistenceRequired();
        mob.setAggressive(true);
        mob.setTarget(player);
        // Revenge-memory lock: prevents vanilla TargetGoal / NearestAttackableTargetGoal from dropping target behind walls!
        mob.setLastHurtByMob(player);
        // Brain-based mobs (Breeze, Piglin, etc.): force ATTACK_TARGET & HURT_BY_ENTITY memories directly!
        mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        mob.getBrain().setMemory(MemoryModuleType.HURT_BY_ENTITY, player);
        mob.getBrain().setMemoryWithExpiry(MemoryModuleType.ANGRY_AT, player.getUUID(), 200L);

        // Frozen mobs stay completely locked in place!
        if (GenshinAttachments.getAura(mob).isFrozen()) return;

        double distSq = mob.distanceToSqr(player);
        boolean hasLos = mob.getSensing().hasLineOfSight(player);

        // Force movement through/around tree trunks and walls whenever LoS is blocked or pathfinding went idle!
        if ((!hasLos && distSq > 6.0) || (mob.getNavigation().isDone() && distSq > 16.0)) {
            mob.getLookControl().setLookAt(player, 30.0f, 30.0f);
            boolean pathed = mob.getNavigation().moveTo(player, 1.24);
            boolean aerial = (mob.getType() == EntityTypes.BLAZE
                    || mob.getType() == EntityTypes.PHANTOM
                    || mob.getType() == EntityTypes.BREEZE);
            if (aerial && !hasLos) {
                // Aerial guardians rise & swoop over the tree/wall directly toward the player!
                mob.getMoveControl().setWantedPosition(player.getX(), Math.max(player.getY() + 2.8, mob.getY() + 1.2), player.getZ(), 1.28);
            } else if (!pathed || (!hasLos && mob.getDeltaMovement().horizontalDistanceSqr() < 0.002)) {
                // Flank cleanly around the giant tree trunk or wall (alternate left/right by mob UUID parity)
                double dx = player.getX() - mob.getX();
                double dz = player.getZ() - mob.getZ();
                double len = Math.max(0.001, Math.hypot(dx, dz));
                double side = (mob.getUUID().getLeastSignificantBits() & 1L) == 0 ? 1.0 : -1.0;
                double flankX = mob.getX() + (dx / len) * 5.0 + (-dz / len) * 4.5 * side;
                double flankZ = mob.getZ() + (dz / len) * 5.0 + (dx / len) * 4.5 * side;
                if (!mob.getNavigation().moveTo(flankX, player.getY(), flankZ, 1.24)) {
                    mob.getMoveControl().setWantedPosition(flankX, player.getY(), flankZ, 1.24);
                }
            }
        }
    }

    /**
     * Generates Artifact drop rarities for a cleared Artifact Ley Line Tree.
     * - Normal night: 11 artifacts (3× 5★ [27.3%], 3× 4★ [27.3%], 5× 3★ [45.5%]).
     * - Weekly Abyssal Moon: 5× drop amount (55 artifacts!) AND doubled higher-tier chance
     *   (6/11 ≈ 54.5% 5★ [2×!], 4/11 ≈ 36.4% 4★, 1/11 ≈ 9.1% 3★)!
     */
    public static int[] rollTreeArtifactRarities(boolean abyssalMoon, Random rng) {
        if (!abyssalMoon) {
            return new int[]{5, 5, 5, 4, 4, 4, 3, 3, 3, 3, 3};
        }
        int total = 11 * AbyssalMoonManager.TREE_DROP_AMOUNT_MULTIPLIER; // 55 artifacts!
        int[] out = new int[total];
        for (int i = 0; i < total; i++) {
            double r = rng.nextDouble();
            if (r < (6.0 / 11.0)) {
                out[i] = 5; // Exact 2x of normal 3/11 5★ chance!
            } else if (r < (10.0 / 11.0)) {
                out[i] = 4;
            } else {
                out[i] = 3;
            }
        }
        java.util.Arrays.sort(out);
        // Descending order so 5★ summary appears first
        for (int i = 0, j = out.length - 1; i < j; i++, j--) {
            int tmp = out[i]; out[i] = out[j]; out[j] = tmp;
        }
        return out;
    }

    private static void grantTreeRewards(ServerLevel world, ArtifactTreeSite site, ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        boolean abyssMoon = site.abyssalMoonEmpowered || AbyssalMoonManager.isAbyssalMoonActive(world);
        int mult = abyssMoon ? AbyssalMoonManager.TREE_DROP_AMOUNT_MULTIPLIER : 1;

        int[] rarities = rollTreeArtifactRarities(abyssMoon, RNG);
        int c5 = 0, c4 = 0, c3 = 0;
        StringBuilder preview = new StringBuilder();
        for (int i = 0; i < rarities.length; i++) {
            int rar = rarities[i];
            if (rar == 5) c5++;
            else if (rar == 4) c4++;
            else c3++;
            ArtifactInstance art = ArtifactGenerator.generateRandom(site.treeSet, rar, RNG);
            data.artifacts.put(art.uuid, art);
            if (i < 5) {
                preview.append(rar).append("★ ").append(art.slot.name().substring(0, 3))
                        .append("(").append(art.mainStat.label()).append(") ");
            }
        }
        // Guaranteed tiered Elemental Ascension Gems + Dust of Azoth Powder + Talent Books (5x during Abyssal Moon!)
        Element activeEl = data.getActiveCharacter() != null ? data.getActiveCharacter().def().element() : Element.ANEMO;
        if (activeEl == Element.PHYSICAL) activeEl = Element.ANEMO;
        data.addGems(activeEl, MinecraftProgressionMaterials.TIER_SHARD, 2 * mult);
        data.addGems(activeEl, MinecraftProgressionMaterials.TIER_STONE, 1 * mult);
        Element[] seven = Element.sevenElements();
        Element bonusEl1 = seven[RNG.nextInt(seven.length)];
        Element bonusEl2 = seven[RNG.nextInt(seven.length)];
        data.addGems(bonusEl1, MinecraftProgressionMaterials.TIER_GRAIN, 2 * mult);
        data.addGems(bonusEl2, MinecraftProgressionMaterials.TIER_SHARD, 1 * mult);
        data.dustOfAzoth += 6 * mult;
        data.talentBooks += 2 * mult;

        String header = abyssMoon
                ? ("☾ ABYSSAL MOON ARTIFACT TREE CLAIMED (5× LOOT · " + site.treeSet.displayName() + "): "
                        + rarities.length + " Artifacts [" + c5 + "×5★, " + c4 + "×4★, " + c3 + "×3★] ")
                : ("★ Monumental Artifact Tree Claimed (" + site.treeSet.displayName() + "): " + preview);
        String tail = "+ " + activeEl.displayName() + " " + (2 * mult) + " Shards & " + mult + " Stones, +"
                + (6 * mult) + " Dust of Azoth Powder & +" + (2 * mult) + " Talent Books!";
        player.sendSystemMessage(Component.literal(header + tail)
                .withStyle(s -> s.withColor(abyssMoon ? 0xE088FF : 0xFFD740)));

        GenshinSounds.play(world, site.corePos.getX() + 0.5, site.corePos.getY() + 1.5, site.corePos.getZ() + 0.5,
                GenshinSounds.WORLD_DOMAIN_CLEAR, SoundSource.PLAYERS, 1.0f, 1.0f);
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                site.corePos.getX() + 0.5, site.corePos.getY() + 2.5, site.corePos.getZ() + 0.5,
                abyssMoon ? 80 : 48, 2.2, 2.4, 2.2, 0.18);
        PartyManager.syncToClient(player);
    }

    private static void discardRemainingWaveMobs(ServerLevel world, ArtifactTreeSite site) {
        for (UUID id : site.waveMobs) {
            var e = world.getEntity(id);
            if (e != null && e.isAlive()) {
                e.discard();
            }
        }
        site.waveMobs.clear();
    }

    private static void clearPlacedBlocks(ServerLevel world, ArtifactTreeSite site) {
        for (Map.Entry<BlockPos, Block> entry : site.placedBlocks.entrySet()) {
            BlockPos bp = entry.getKey();
            if (world.getBlockState(bp).is(entry.getValue())) {
                world.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Cleanly dissolves all tracked temporary Artifact Trees on server stop so no orphaned trees remain across sessions! */
    public static void clearAll(MinecraftServer server) {
        if (server != null) {
            ServerLevel overworld = server.overworld();
            if (overworld != null) {
                for (ArtifactTreeSite site : SITES) {
                    discardRemainingWaveMobs(overworld, site);
                    clearPlacedBlocks(overworld, site);
                }
            }
        }
        SITES.clear();
        spawnTicker = 0;
    }
}
