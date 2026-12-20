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
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Manages nighttime Artifact Ley Lines (Petrified Artifact Trees):
 * - Randomly sprout near players during night; require 20 vanilla Copper Nuggets to awaken!
 * - Character Leveling Ley Lines & Resin have been removed for a cleaner vanilla-friendly loop
 *   (use Nether Quartz for Character EXP and Gold for Mora!).
 * Unclaimed trees cleanly dissolve at sunrise without damaging any player builds.
 */
public final class NightEventManager {
    public static final int COPPER_NUGGET_COST = MinecraftProgressionMaterials.ARTIFACT_TREE_COPPER_NUGGET_COST;
    private static final Random RNG = new Random();

    private static final class ArtifactTreeSite {
        final BlockPos corePos;
        final List<BlockPos> placedBlocks = new ArrayList<>();
        final ArtifactSet treeSet;
        boolean activated = false;
        UUID activePlayerUuid;
        int wave = 0;
        int timeoutTicks = 2400;
        final List<UUID> waveMobs = new ArrayList<>();

        ArtifactTreeSite(BlockPos corePos, ArtifactSet treeSet) {
            this.corePos = corePos;
            this.treeSet = treeSet;
        }
    }

    private static final List<ArtifactTreeSite> SITES = new ArrayList<>();
    private static int spawnTicker = 0;

    private NightEventManager() {}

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
                            .filter(s -> s.corePos.closerThan(player.blockPosition(), 90.0))
                            .count();
                    if (nearbyCount < 3) {
                        trySpawnRandomNear(overworld, player);
                    }
                }
            }
        } else {
            spawnTicker = 0;
        }

        // 2. Tick existing trees (particles, daytime despawn, active combat check)
        Iterator<ArtifactTreeSite> it = SITES.iterator();
        while (it.hasNext()) {
            ArtifactTreeSite site = it.next();

            if (!site.activated && !isNight) {
                clearPlacedBlocks(overworld, site);
                it.remove();
                continue;
            }

            if (overworld.getGameTime() % 8 == 0) {
                overworld.sendParticles(ParticleTypes.END_ROD,
                        site.corePos.getX() + 0.5, site.corePos.getY() + 3.5, site.corePos.getZ() + 0.5,
                        5, 1.4, 2.2, 1.4, 0.01);
                overworld.sendParticles(ParticleTypes.ENCHANT,
                        site.corePos.getX() + 0.5, site.corePos.getY() + 2.0, site.corePos.getZ() + 0.5,
                        6, 1.2, 1.5, 1.2, 0.05);
            }

            if (!site.activated) continue;

            site.timeoutTicks--;
            ServerPlayer owner = site.activePlayerUuid == null ? null : server.getPlayerList().getPlayer(site.activePlayerUuid);
            if (site.timeoutTicks <= 0 || owner == null || !owner.isAlive()) {
                clearPlacedBlocks(overworld, site);
                it.remove();
                continue;
            }

            if (site.timeoutTicks % 15 != 0) continue;
            site.waveMobs.removeIf(id -> {
                var e = overworld.getEntity(id);
                return e == null || !e.isAlive() || !(e instanceof LivingEntity);
            });

            if (site.waveMobs.isEmpty()) {
                if (site.wave < 1) {
                    spawnWave(overworld, site, owner);
                } else {
                    grantTreeRewards(overworld, site, owner);
                    clearPlacedBlocks(overworld, site);
                    it.remove();
                }
            }
        }
    }

    private static void trySpawnRandomNear(ServerLevel world, ServerPlayer player) {
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double dist = 18.0 + RNG.nextDouble() * 28.0;
            int x = (int) Math.round(player.getX() + Math.cos(angle) * dist);
            int z = (int) Math.round(player.getZ() + Math.sin(angle) * dist);
            if (!world.hasChunk(x >> 4, z >> 4)) continue;
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState below = world.getBlockState(pos.below());
            if (!below.isSolidRender() || !world.getBlockState(pos).isAir()) continue;
            if (below.is(Blocks.WATER) || below.is(Blocks.LAVA)) continue;

            spawnArtifactTreeAt(world, pos, player);
            return;
        }
    }

    public static boolean spawnArtifactTreeAt(ServerLevel world, BlockPos pos, ServerPlayer notifyPlayer) {
        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet set = sets[RNG.nextInt(sets.length)];
        ArtifactTreeSite site = new ArtifactTreeSite(pos, set);

        placeIfAir(world, pos, ModBlocks.PETRIFIED_TREE_CORE.defaultBlockState(), site);
        for (int dy = 1; dy <= 4; dy++) {
            placeIfAir(world, pos.above(dy), ModBlocks.PETRIFIED_LOG.defaultBlockState(), site);
        }
        placeIfAir(world, pos.east(), ModBlocks.PETRIFIED_LOG.defaultBlockState(), site);
        placeIfAir(world, pos.west(), ModBlocks.PETRIFIED_LOG.defaultBlockState(), site);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 3) {
                    placeIfAir(world, pos.offset(dx, 4, dz), ModBlocks.PETRIFIED_LEAVES.defaultBlockState(), site);
                }
                if (Math.abs(dx) + Math.abs(dz) <= 2) {
                    placeIfAir(world, pos.offset(dx, 5, dz), ModBlocks.PETRIFIED_LEAVES.defaultBlockState(), site);
                }
            }
        }
        placeIfAir(world, pos.above(6), ModBlocks.PETRIFIED_LEAVES.defaultBlockState(), site);

        if (notifyPlayer != null) {
            notifyPlayer.sendSystemMessage(Component.literal("✦ An Artifact Ley Line Tree (" + set.displayName() + ") sprouted at ["
                    + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                    + "]! (Right-click Core with " + COPPER_NUGGET_COST + " Copper Nuggets)")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }

        SITES.add(site);
        return true;
    }

    private static void placeIfAir(ServerLevel world, BlockPos pos, BlockState state, ArtifactTreeSite site) {
        if (world.getBlockState(pos).isAir()) {
            world.setBlockAndUpdate(pos, state);
            site.placedBlocks.add(pos.immutable());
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
            site = new ArtifactTreeSite(pos, sets[RNG.nextInt(sets.length)]);
            site.placedBlocks.add(pos.immutable());
            SITES.add(site);
        }
        activateSite(player, site);
    }

    private static void activateSite(ServerPlayer player, ArtifactTreeSite site) {
        if (site.activated) {
            player.sendOverlayMessage(Component.literal("Artifact Tree challenge already active! Defeat the remaining guardians!")
                    .withStyle(s -> s.withColor(0xFFCC66)));
            return;
        }

        if (!player.isCreative()) {
            int nuggets = GenshinServerHandler.countItem(player.getInventory(), Items.COPPER_NUGGET);
            if (nuggets < COPPER_NUGGET_COST) {
                player.sendOverlayMessage(Component.literal("Need " + COPPER_NUGGET_COST + " Copper Nuggets to open (have "
                        + nuggets + ")!").withStyle(s -> s.withColor(0xFF7766)));
                return;
            }
            GenshinServerHandler.consumeItem(player.getInventory(), Items.COPPER_NUGGET, COPPER_NUGGET_COST);
        }

        site.activated = true;
        site.activePlayerUuid = player.getUUID();
        site.timeoutTicks = 2400;

        player.sendSystemMessage(Component.literal("✦ Artifact Tree Awakened (-" + COPPER_NUGGET_COST + " Copper Nuggets)! Defeat guardians for "
                + site.treeSet.displayName() + " Artifacts!").withStyle(s -> s.withColor(0xFFD740)));
        spawnWave(player.level(), site, player);
    }

    private static void spawnWave(ServerLevel world, ArtifactTreeSite site, ServerPlayer player) {
        site.wave++;
        site.waveMobs.clear();
        Element[] elems = {Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.DENDRO};
        int count = 5;

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            double sx = site.corePos.getX() + 0.5 + Math.cos(angle) * 5.5;
            double sz = site.corePos.getZ() + 0.5 + Math.sin(angle) * 5.5;
            double sy = site.corePos.getY() + 0.5;

            Monster mob = switch (i % 3) {
                case 0 -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
                case 1 -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
                default -> EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
            };
            if (mob == null) continue;
            mob.snapTo(sx, sy, sz, 0, 0);
            Element el = elems[RNG.nextInt(elems.length)];
            mob.setCustomName(Component.literal("[Artifact " + el.displayName() + "] " + mob.getType().getDescription().getString())
                    .withStyle(s -> s.withColor(el.rgbColor())));
            world.addFreshEntity(mob);
            GenshinAttachments.getAura(mob).setAura(el, 2.0f, ReactionCalculator.decayRateForGauge(2.0f));
            ElementalCombatEngine.spawnElementParticles(world, sx, sy + 1.0, sz, el, 10);
            site.waveMobs.add(mob.getUUID());
        }

        world.playSound(null, site.corePos, SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 0.75f, 1.25f);
        player.sendOverlayMessage(Component.literal("Artifact Tree Guardians Awakened!").withStyle(s -> s.withColor(0xFFD966)));
    }

    private static void grantTreeRewards(ServerLevel world, ArtifactTreeSite site, ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        StringBuilder sb = new StringBuilder("★ Artifact Tree Claimed (" + site.treeSet.displayName() + "): ");
        int[] rarities = {5, 5, 4, 4, 3, 3, 3};
        for (int i = 0; i < rarities.length; i++) {
            ArtifactInstance art = ArtifactGenerator.generateRandom(site.treeSet, rarities[i], RNG);
            data.artifacts.put(art.uuid, art);
            if (i < 4) {
                sb.append(rarities[i]).append("★ ").append(art.slot.name().substring(0, 3))
                        .append("(").append(art.mainStat.label()).append(") ");
            }
        }
        sb.append("+ 3x 3★ Fodder!");
        player.sendSystemMessage(Component.literal(sb.toString()).withStyle(s -> s.withColor(0xFFD740)));

        world.playSound(null, site.corePos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.15f);
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                site.corePos.getX() + 0.5, site.corePos.getY() + 1.5, site.corePos.getZ() + 0.5,
                28, 1.2, 1.2, 1.2, 0.15);
        PartyManager.syncToClient(player);
    }

    private static void clearPlacedBlocks(ServerLevel world, ArtifactTreeSite site) {
        for (BlockPos bp : site.placedBlocks) {
            BlockState st = world.getBlockState(bp);
            if (st.is(ModBlocks.PETRIFIED_TREE_CORE) || st.is(ModBlocks.PETRIFIED_LOG) || st.is(ModBlocks.PETRIFIED_LEAVES)) {
                world.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
            }
        }
    }
}
