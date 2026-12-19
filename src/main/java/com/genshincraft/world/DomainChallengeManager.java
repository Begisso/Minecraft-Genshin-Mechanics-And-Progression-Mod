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
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Runs repeatable 3-Wave Elemental Domain Challenges triggered by Domain Seal items.
 * Replaces Resin waiting gates with exciting Minecraft combat arenas that award
 * 4*-5* rolled Artifacts, Elemental Gems, Character EXP, and Talent Books!
 */
public final class DomainChallengeManager {
    private static final Random RNG = new Random();
    private static final Map<UUID, ActiveDomain> ACTIVE = new HashMap<>();

    private static final class ActiveDomain {
        final UUID playerUuid;
        final ArtifactSet rewardSet;
        int wave = 0;
        int ticksRemaining = 2400; // 2 minutes per domain
        final List<UUID> waveMobs = new ArrayList<>();

        ActiveDomain(UUID playerUuid, ArtifactSet rewardSet) {
            this.playerUuid = playerUuid;
            this.rewardSet = rewardSet;
        }
    }

    private DomainChallengeManager() {}

    public static boolean startChallenge(ServerPlayerEntity player, ArtifactSet rewardSet) {
        if (ACTIVE.containsKey(player.getUuid())) {
            player.sendMessage(Text.literal("You already have an active Artifact Domain challenge!")
                    .styled(s -> s.withColor(0xFF8866)), true);
            return false;
        }
        ActiveDomain domain = new ActiveDomain(player.getUuid(), rewardSet);
        ACTIVE.put(player.getUuid(), domain);
        player.sendMessage(Text.literal("✦ Artifact Domain Activated: " + rewardSet.displayName() + " (3 Waves)!")
                .styled(s -> s.withColor(rewardSet.color() & 0xFFFFFF)), false);
        spawnNextWave(player, domain);
        return true;
    }

    private static void spawnNextWave(ServerPlayerEntity player, ActiveDomain domain) {
        domain.wave++;
        domain.waveMobs.clear();
        ServerWorld world = player.getServerWorld();

        int count = 2 + domain.wave; // 3, 4, 5 mobs
        Element[] waveElements = {Element.PYRO, Element.HYDRO, Element.CRYO, Element.ELECTRO, Element.DENDRO};

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            double sx = player.getX() + Math.cos(angle) * 6.5;
            double sz = player.getZ() + Math.sin(angle) * 6.5;
            double sy = player.getY() + 0.5;

            HostileEntity mob = switch (domain.wave) {
                case 1 -> i % 2 == 0 ? EntityType.ZOMBIE.create(world) : EntityType.SKELETON.create(world);
                case 2 -> i % 2 == 0 ? EntityType.WITHER_SKELETON.create(world) : EntityType.PILLAGER.create(world);
                default -> i == 0 ? EntityType.VINDICATOR.create(world) : EntityType.BLAZE.create(world);
            };
            if (mob == null) continue;
            mob.refreshPositionAndAngles(sx, sy, sz, 0, 0);
            Element infused = waveElements[RNG.nextInt(waveElements.length)];
            mob.setCustomName(Text.literal("[" + infused.displayName() + " Domain] " + mob.getType().getName().getString())
                    .styled(s -> s.withColor(infused.rgbColor())));
            world.spawnEntity(mob);
            GenshinAttachments.getAura(mob).setAura(infused, 2.0f, ReactionCalculator.decayRateForGauge(2.0f));
            ElementalCombatEngine.spawnElementParticles(world, sx, sy + 1.0, sz, infused, 12);
            domain.waveMobs.add(mob.getUuid());
        }

        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.PLAYERS, 0.7f, 1.2f);
        player.sendMessage(Text.literal("Domain Wave " + domain.wave + "/3 started!")
                .styled(s -> s.withColor(0xFFD966)), true);
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        Iterator<Map.Entry<UUID, ActiveDomain>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveDomain domain = it.next().getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(domain.playerUuid);
            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }
            domain.ticksRemaining--;
            if (domain.ticksRemaining <= 0) {
                player.sendMessage(Text.literal("Artifact Domain timed out!").styled(s -> s.withColor(0xFF6666)), false);
                it.remove();
                continue;
            }

            if (domain.ticksRemaining % 15 != 0) continue;
            ServerWorld world = player.getServerWorld();
            domain.waveMobs.removeIf(id -> {
                var e = world.getEntity(id);
                return e == null || !e.isAlive() || !(e instanceof LivingEntity);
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

    private static void grantDomainRewards(ServerPlayerEntity player, ArtifactSet set) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        StringBuilder sb = new StringBuilder("★ Domain Cleared! Rewards: ");
        for (int i = 0; i < 3; i++) {
            int rarity = (i == 0 || RNG.nextDouble() < 0.65) ? 5 : 4;
            ArtifactInstance art = ArtifactGenerator.generateRandom(set, rarity, RNG);
            data.artifacts.put(art.uuid, art);
            sb.append(rarity).append("★ ").append(art.slot.name()).append(" (").append(art.mainStat.label()).append(")");
            if (i < 2) sb.append(", ");
        }
        // Plus 3x 2*-3* Artifact fodder pieces!
        for (int i = 0; i < 3; i++) {
            ArtifactInstance fodder = ArtifactGenerator.generateRandom(set, RNG.nextBoolean() ? 3 : 2, RNG);
            data.artifacts.put(fodder.uuid, fodder);
        }
        data.characterExpPool += 2500;
        data.talentBooks += 2;
        for (Element el : Element.sevenElements()) {
            if (RNG.nextDouble() < 0.45) data.elementalGems.merge(el, 1, Integer::sum);
        }

        player.getServerWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.1f);
        player.sendMessage(Text.literal(sb.toString()).styled(s -> s.withColor(0xFFD740)), false);
        player.sendMessage(Text.literal("+3 Fodder Artifacts · +2500 Char EXP · +2 Talent Books (Mine Gold for Mora!)")
                .styled(s -> s.withColor(0x99FFCC)), false);
        PartyManager.syncToClient(player);
    }
}
