package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.block.ModBlocks;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Manages nighttime world encounters in Minecraft:
 * 1. Blue Ley Line Outcrops (Leveling Materials ONLY — NO Mora! Mine Gold for Mora!)
 *    - Randomly spawn near players during night; require 20 Resin Grains to open.
 * 2. Petrified Artifact Trees (Artifact Farming!)
 *    - Randomly sprout during night; require 20 Resin Grains to awaken guardians & claim 4*-5* Artifacts + 1*-3* fodder.
 * Unclaimed sites cleanly dissolve at sunrise without damaging any player builds.
 */
public final class NightEventManager {
    public static final int RESIN_GRAIN_COST = 20;
    private static final Random RNG = new Random();

    public enum SiteType { LEY_LINE, PETRIFIED_TREE }

    private static final class NightSite {
        final SiteType type;
        final BlockPos corePos;
        final List<BlockPos> placedBlocks = new ArrayList<>();
        final ArtifactSet treeSet;
        boolean activated = false;
        UUID activePlayerUuid;
        int wave = 0;
        int timeoutTicks = 2400;
        final List<UUID> waveMobs = new ArrayList<>();

        NightSite(SiteType type, BlockPos corePos, ArtifactSet treeSet) {
            this.type = type;
            this.corePos = corePos;
            this.treeSet = treeSet;
        }
    }

    private static final List<NightSite> SITES = new ArrayList<>();
    private static int spawnTicker = 0;

    private NightEventManager() {}

    public static void tick(MinecraftServer server) {
        ServerWorld overworld = server.getOverworld();
        if (overworld == null) return;
        boolean isNight = overworld.isNight();

        // 1. Spawn random Ley Lines & Petrified Artifact Trees during night (~every 35s)
        if (isNight && !overworld.getPlayers().isEmpty()) {
            spawnTicker++;
            if (spawnTicker >= 700) {
                spawnTicker = 0;
                for (ServerPlayerEntity player : overworld.getPlayers()) {
                    long nearbyCount = SITES.stream()
                            .filter(s -> s.corePos.isWithinDistance(player.getBlockPos(), 90.0))
                            .count();
                    if (nearbyCount < 4) {
                        SiteType pick = RNG.nextDouble() < 0.55 ? SiteType.LEY_LINE : SiteType.PETRIFIED_TREE;
                        trySpawnRandomNear(overworld, player, pick);
                    }
                }
            }
        } else {
            spawnTicker = 0;
        }

        // 2. Tick existing sites (particles, daytime despawn, active combat wave checks)
        Iterator<NightSite> it = SITES.iterator();
        while (it.hasNext()) {
            NightSite site = it.next();

            // Despawn unactivated sites cleanly at dawn!
            if (!site.activated && !isNight) {
                clearPlacedBlocks(overworld, site);
                it.remove();
                continue;
            }

            // Ambient glowing beacon particles so players can spot night Ley Lines & Trees from afar!
            if (overworld.getTime() % 8 == 0) {
                if (site.type == SiteType.LEY_LINE) {
                    overworld.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            site.corePos.getX() + 0.5, site.corePos.getY() + 1.2, site.corePos.getZ() + 0.5,
                            4, 0.35, 1.5, 0.35, 0.02);
                    overworld.spawnParticles(ParticleTypes.END_ROD,
                            site.corePos.getX() + 0.5, site.corePos.getY() + 3.0, site.corePos.getZ() + 0.5,
                            2, 0.2, 2.5, 0.2, 0.01);
                } else {
                    overworld.spawnParticles(ParticleTypes.END_ROD,
                            site.corePos.getX() + 0.5, site.corePos.getY() + 3.5, site.corePos.getZ() + 0.5,
                            5, 1.4, 2.2, 1.4, 0.01);
                    overworld.spawnParticles(ParticleTypes.ENCHANT,
                            site.corePos.getX() + 0.5, site.corePos.getY() + 2.0, site.corePos.getZ() + 0.5,
                            6, 1.2, 1.5, 1.2, 0.05);
                }
            }

            if (!site.activated) continue;

            site.timeoutTicks--;
            ServerPlayerEntity owner = site.activePlayerUuid == null ? null : server.getPlayerManager().getPlayer(site.activePlayerUuid);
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
                int maxWaves = site.type == SiteType.LEY_LINE ? 2 : 1;
                if (site.wave < maxWaves) {
                    spawnWave(overworld, site, owner);
                } else {
                    grantSiteRewards(overworld, site, owner);
                    clearPlacedBlocks(overworld, site);
                    it.remove();
                }
            }
        }
    }

    private static void trySpawnRandomNear(ServerWorld world, ServerPlayerEntity player, SiteType type) {
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double dist = 18.0 + RNG.nextDouble() * 28.0;
            int x = (int) Math.round(player.getX() + Math.cos(angle) * dist);
            int z = (int) Math.round(player.getZ() + Math.sin(angle) * dist);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState below = world.getBlockState(pos.down());
            if (!below.isSolidBlock(world, pos.down()) || !world.getBlockState(pos).isAir()) continue;
            if (below.isOf(Blocks.WATER) || below.isOf(Blocks.LAVA)) continue;

            spawnSiteAt(world, pos, type, player);
            return;
        }
    }

    public static boolean spawnSiteAt(ServerWorld world, BlockPos pos, SiteType type, ServerPlayerEntity notifyPlayer) {
        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet set = sets[RNG.nextInt(sets.length)];
        NightSite site = new NightSite(type, pos, set);

        if (type == SiteType.LEY_LINE) {
            placeIfAir(world, pos, ModBlocks.LEY_LINE_BLOSSOM.getDefaultState(), site);
            if (notifyPlayer != null) {
                notifyPlayer.sendMessage(Text.literal("✦ A Night Ley Line Outcrop appeared at ["
                        + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                        + "]! (Right-click with 20 Resin Grains for Leveling Materials)")
                        .styled(s -> s.withColor(0x5CE0FF)), false);
            }
        } else {
            // Build glowing Petrified Artifact Tree strictly into air blocks (never overwrites builds!)
            placeIfAir(world, pos, ModBlocks.PETRIFIED_TREE_CORE.getDefaultState(), site);
            for (int dy = 1; dy <= 4; dy++) {
                placeIfAir(world, pos.up(dy), ModBlocks.PETRIFIED_LOG.getDefaultState(), site);
            }
            // Root accents
            placeIfAir(world, pos.east(), ModBlocks.PETRIFIED_LOG.getDefaultState(), site);
            placeIfAir(world, pos.west(), ModBlocks.PETRIFIED_LOG.getDefaultState(), site);
            // Glowing starlight canopy
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= 3) {
                        placeIfAir(world, pos.add(dx, 4, dz), ModBlocks.PETRIFIED_LEAVES.getDefaultState(), site);
                    }
                    if (Math.abs(dx) + Math.abs(dz) <= 2) {
                        placeIfAir(world, pos.add(dx, 5, dz), ModBlocks.PETRIFIED_LEAVES.getDefaultState(), site);
                    }
                }
            }
            placeIfAir(world, pos.up(6), ModBlocks.PETRIFIED_LEAVES.getDefaultState(), site);
            if (notifyPlayer != null) {
                notifyPlayer.sendMessage(Text.literal("✦ A Petrified Artifact Tree (" + set.displayName() + ") sprouted at ["
                        + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                        + "]! (Right-click Core with 20 Resin Grains)")
                        .styled(s -> s.withColor(0xFFD740)), false);
            }
        }

        SITES.add(site);
        return true;
    }

    private static void placeIfAir(ServerWorld world, BlockPos pos, BlockState state, NightSite site) {
        if (world.getBlockState(pos).isAir()) {
            world.setBlockState(pos, state);
            site.placedBlocks.add(pos.toImmutable());
        }
    }

    public static void tryActivateLeyLine(ServerPlayerEntity player, BlockPos pos) {
        NightSite site = findSite(pos, SiteType.LEY_LINE);
        if (site == null) {
            // Manually placed block fallback -> create site on the spot!
            site = new NightSite(SiteType.LEY_LINE, pos, ArtifactSet.GLADIATORS_FINALE);
            site.placedBlocks.add(pos.toImmutable());
            SITES.add(site);
        }
        activateSite(player, site);
    }

    public static void tryActivatePetrifiedTree(ServerPlayerEntity player, BlockPos pos) {
        NightSite site = findSite(pos, SiteType.PETRIFIED_TREE);
        if (site == null) {
            ArtifactSet[] sets = ArtifactSet.values();
            site = new NightSite(SiteType.PETRIFIED_TREE, pos, sets[RNG.nextInt(sets.length)]);
            site.placedBlocks.add(pos.toImmutable());
            SITES.add(site);
        }
        activateSite(player, site);
    }

    private static NightSite findSite(BlockPos pos, SiteType type) {
        for (NightSite s : SITES) {
            if (s.type == type && s.corePos.equals(pos)) return s;
        }
        return null;
    }

    private static void activateSite(ServerPlayerEntity player, NightSite site) {
        if (site.activated) {
            player.sendMessage(Text.literal("Challenge already active! Defeat the remaining enemies!")
                    .styled(s -> s.withColor(0xFFCC66)), true);
            return;
        }

        // Require 20 Resin Grains (melted from Resin Ore!)
        if (!player.isCreative()) {
            int grains = GenshinServerHandler.countItem(player.getInventory(), ModItems.RESIN_GRAIN);
            if (grains < RESIN_GRAIN_COST) {
                player.sendMessage(Text.literal("Need " + RESIN_GRAIN_COST + " Resin Grains to open (have "
                        + grains + ")! Mine & smelt Resin Ore!").styled(s -> s.withColor(0xFF7766)), true);
                return;
            }
            GenshinServerHandler.consumeItem(player.getInventory(), ModItems.RESIN_GRAIN, RESIN_GRAIN_COST);
        }

        site.activated = true;
        site.activePlayerUuid = player.getUuid();
        site.timeoutTicks = 2400;

        ServerWorld world = player.getServerWorld();
        if (site.type == SiteType.LEY_LINE) {
            player.sendMessage(Text.literal("✦ Ley Line Blossom Opened (-20 Resin Grains)! Defeat 2 waves for Leveling Materials!")
                    .styled(s -> s.withColor(0x5CE0FF)), false);
        } else {
            player.sendMessage(Text.literal("✦ Petrified Tree Awakened (-20 Resin Grains)! Defeat guardians for "
                    + site.treeSet.displayName() + " Artifacts!").styled(s -> s.withColor(0xFFD740)), false);
        }
        spawnWave(world, site, player);
    }

    private static void spawnWave(ServerWorld world, NightSite site, ServerPlayerEntity player) {
        site.wave++;
        site.waveMobs.clear();
        Element[] elems = {Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.DENDRO};
        int count = site.type == SiteType.LEY_LINE ? (3 + site.wave) : 5;

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            double sx = site.corePos.getX() + 0.5 + Math.cos(angle) * 5.5;
            double sz = site.corePos.getZ() + 0.5 + Math.sin(angle) * 5.5;
            double sy = site.corePos.getY() + 0.5;

            HostileEntity mob;
            if (site.type == SiteType.PETRIFIED_TREE) {
                mob = switch (i % 3) {
                    case 0 -> EntityType.WITHER_SKELETON.create(world);
                    case 1 -> EntityType.VINDICATOR.create(world);
                    default -> EntityType.BLAZE.create(world);
                };
            } else {
                mob = switch (i % 3) {
                    case 0 -> EntityType.ZOMBIE.create(world);
                    case 1 -> EntityType.SKELETON.create(world);
                    default -> EntityType.PILLAGER.create(world);
                };
            }
            if (mob == null) continue;
            mob.refreshPositionAndAngles(sx, sy, sz, 0, 0);
            Element el = elems[RNG.nextInt(elems.length)];
            String tag = site.type == SiteType.LEY_LINE ? "[Ley Line " : "[Petrified ";
            mob.setCustomName(Text.literal(tag + el.displayName() + "] " + mob.getType().getName().getString())
                    .styled(s -> s.withColor(el.rgbColor())));
            world.spawnEntity(mob);
            GenshinAttachments.getAura(mob).setAura(el, 2.0f, ReactionCalculator.decayRateForGauge(2.0f));
            ElementalCombatEngine.spawnElementParticles(world, sx, sy + 1.0, sz, el, 10);
            site.waveMobs.add(mob.getUuid());
        }

        world.playSound(null, site.corePos, SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.PLAYERS, 0.75f, 1.25f);
        player.sendMessage(Text.literal((site.type == SiteType.LEY_LINE ? "Ley Line Wave " + site.wave + "/2!" : "Petrified Tree Guardians Awakened!"))
                .styled(s -> s.withColor(0xFFD966)), true);
    }

    private static void grantSiteRewards(ServerWorld world, NightSite site, ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);

        if (site.type == SiteType.LEY_LINE) {
            // Leveling materials ONLY — NO Mora (mine Gold for Mora!)
            data.characterExpPool += 3500;
            data.talentBooks += 4;
            data.weaponOre += 8;
            for (int i = 0; i < 6; i++) {
                Element el = Element.sevenElements()[RNG.nextInt(7)];
                data.elementalGems.merge(el, 1, Integer::sum);
            }
            String bonus = "";
            if (RNG.nextDouble() < 0.12) {
                player.getInventory().insertStack(new ItemStack(ModItems.NORTHLANDER_BILLET, 1));
                bonus = " + 1x Northlander Billet!";
            } else if (RNG.nextDouble() < 0.08) {
                data.crowns += 1;
                bonus = " + 1x Crown of Insight!";
            }
            player.sendMessage(Text.literal("★ Ley Line Cleared! +3500 Char EXP · +6 Gems · +4 Talent Books · +8 Weapon Ore" + bonus)
                    .styled(s -> s.withColor(0x66EEFF)), false);
        } else {
            // Petrified Artifact Tree rewards: 2x 5* + 2x 4* + 3x 3* Fodder Artifacts!
            StringBuilder sb = new StringBuilder("★ Petrified Tree Claimed (" + site.treeSet.displayName() + "): ");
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
            player.sendMessage(Text.literal(sb.toString()).styled(s -> s.withColor(0xFFD740)), false);
        }

        world.playSound(null, site.corePos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.15f);
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING,
                site.corePos.getX() + 0.5, site.corePos.getY() + 1.5, site.corePos.getZ() + 0.5,
                28, 1.2, 1.2, 1.2, 0.15);
        PartyManager.syncToClient(player);
    }

    private static void clearPlacedBlocks(ServerWorld world, NightSite site) {
        for (BlockPos bp : site.placedBlocks) {
            BlockState st = world.getBlockState(bp);
            if (st.isOf(ModBlocks.LEY_LINE_BLOSSOM) || st.isOf(ModBlocks.PETRIFIED_TREE_CORE)
                    || st.isOf(ModBlocks.PETRIFIED_LOG) || st.isOf(ModBlocks.PETRIFIED_LEAVES)) {
                world.setBlockState(bp, Blocks.AIR.getDefaultState());
            }
        }
    }
}
