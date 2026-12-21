package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class DomainChallengeManager {
    private static final Random RNG = new Random();
    private static final Map<UUID, ActiveDomain> ACTIVE = new HashMap<>();

    private static final class ActiveDomain {
        final UUID playerUuid;
        final ArtifactSet rewardSet;
        final double originX, originY, originZ;
        int wave = 0;
        int ticksRemaining = 2400;
        final List<UUID> waveMobs = new ArrayList<>();

        ActiveDomain(UUID playerUuid, ArtifactSet rewardSet, double originX, double originY, double originZ) {
            this.playerUuid = playerUuid;
            this.rewardSet = rewardSet;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
        }
    }

    private DomainChallengeManager() {}

    public static boolean startChallenge(ServerPlayer player, ArtifactSet rewardSet) {
        if (ACTIVE.containsKey(player.getUUID())) {
            player.sendOverlayMessage(Component.literal("You already have an active Artifact Domain challenge!")
                    .withStyle(s -> s.withColor(0xFF8866)));
            return false;
        }
        ActiveDomain domain = new ActiveDomain(player.getUUID(), rewardSet, player.getX(), player.getY(), player.getZ());
        ACTIVE.put(player.getUUID(), domain);
        player.sendSystemMessage(Component.literal("✦ Artifact Domain Activated: " + rewardSet.displayName() + " (3 Waves)!")
                .withStyle(s -> s.withColor(rewardSet.color() & 0xFFFFFF)));
        spawnNextWave(player, domain);
        return true;
    }

    private static void spawnNextWave(ServerPlayer player, ActiveDomain domain) {
        domain.wave++;
        domain.waveMobs.clear();
        ServerLevel world = player.level();

        int count = 2 + domain.wave;
        Element[] waveElements = {Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.DENDRO};

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            double sx = player.getX() + Math.cos(angle) * 6.5;
            double sz = player.getZ() + Math.sin(angle) * 6.5;
            double sy = player.getY() + 0.5;

            Monster mob = switch (domain.wave) {
                case 1 -> i % 2 == 0 ? EntityTypes.ZOMBIE.create(world, EntitySpawnReason.EVENT) : EntityTypes.SKELETON.create(world, EntitySpawnReason.EVENT);
                case 2 -> i % 2 == 0 ? EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT) : EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
                default -> i == 0 ? EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT) : EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
            };
            if (mob == null) continue;
            mob.snapTo(sx, sy, sz, 0, 0);
            Element infused = waveElements[RNG.nextInt(waveElements.length)];
            mob.setCustomName(Component.literal("[" + infused.displayName() + " Domain] " + mob.getType().getDescription().getString())
                    .withStyle(s -> s.withColor(infused.rgbColor())));
            mob.setCustomNameVisible(true);
            NightEventManager.highlightGuardian(world, mob, infused, domain.wave == 3 && i == 0);
            world.addFreshEntity(mob);
            NightEventManager.enforceGuardianAggro(mob, player);
            GenshinAttachments.getAura(mob).setAura(infused, 2.0f, ReactionCalculator.decayRateForGauge(2.0f));
            ElementalCombatEngine.spawnElementParticles(world, sx, sy + 1.0, sz, infused, 12);
            domain.waveMobs.add(mob.getUUID());
        }

        GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.WORLD_DOMAIN_START, SoundSource.PLAYERS, 0.9f, 1.0f);
        player.sendOverlayMessage(Component.literal("Domain Wave " + domain.wave + "/3 started!")
                .withStyle(s -> s.withColor(0xFFD966)));
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        Iterator<Map.Entry<UUID, ActiveDomain>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveDomain domain = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(domain.playerUuid);
            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }
            domain.ticksRemaining--;
            if (domain.ticksRemaining <= 0) {
                player.sendSystemMessage(Component.literal("Artifact Domain timed out!").withStyle(s -> s.withColor(0xFF6666)));
                it.remove();
                continue;
            }

            if (domain.ticksRemaining % 15 != 0) continue;
            ServerLevel world = player.level();
            double maxDistSq = NightEventManager.GUARDIAN_AGGRO_RANGE * NightEventManager.GUARDIAN_AGGRO_RANGE;
            boolean playerNear = player.distanceToSqr(domain.originX, domain.originY, domain.originZ) <= maxDistSq;
            domain.waveMobs.removeIf(id -> {
                var e = world.getEntity(id);
                if (e == null || !e.isAlive() || !(e instanceof LivingEntity)) return true;
                if (e instanceof net.minecraft.world.entity.Mob guardian) {
                    guardian.setGlowingTag(true);
                    if (playerNear && guardian.distanceToSqr(domain.originX, domain.originY, domain.originZ) <= maxDistSq) {
                        NightEventManager.enforceGuardianAggro(guardian, player);
                    }
                }
                return false;
            });

            if (domain.waveMobs.isEmpty()) {
                if (domain.wave < 3) {
                    spawnNextWave(player, domain);
                } else {
                    grantDomainRewards(player, domain.rewardSet);
                    it.remove();
                }
            }
        }
    }

    private static void grantDomainRewards(ServerPlayer player, ArtifactSet set) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        StringBuilder sb = new StringBuilder("★ Domain Cleared! Rewards: ");
        for (int i = 0; i < 3; i++) {
            int rarity = (i == 0 || RNG.nextDouble() < 0.65) ? 5 : 4;
            ArtifactInstance art = ArtifactGenerator.generateRandom(set, rarity, RNG);
            data.artifacts.put(art.uuid, art);
            sb.append(rarity).append("★ ").append(art.slot.name()).append(" (").append(art.mainStat.label()).append(")");
            if (i < 2) sb.append(", ");
        }
        for (int i = 0; i < 3; i++) {
            ArtifactInstance fodder = ArtifactGenerator.generateRandom(set, RNG.nextBoolean() ? 3 : 2, RNG);
            data.artifacts.put(fodder.uuid, fodder);
        }
        data.talentBooks += 2;
        data.dustOfAzoth += 4;
        for (Element el : Element.sevenElements()) {
            if (RNG.nextDouble() < 0.50) data.addGems(el, com.genshincraft.economy.MinecraftProgressionMaterials.TIER_GRAIN, 1);
            if (RNG.nextDouble() < 0.25) data.addGems(el, com.genshincraft.economy.MinecraftProgressionMaterials.TIER_SHARD, 1);
        }

        GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.WORLD_DOMAIN_CLEAR, SoundSource.PLAYERS, 0.95f, 1.0f);
        player.sendSystemMessage(Component.literal(sb.toString()).withStyle(s -> s.withColor(0xFFD740)));
        player.sendSystemMessage(Component.literal("+3 Fodder Artifacts · +2 Talent Books · Elemental Grains/Shards & +4 Dust of Azoth Powder!")
                .withStyle(s -> s.withColor(0x99FFCC)));
        PartyManager.syncToClient(player);
    }
}
