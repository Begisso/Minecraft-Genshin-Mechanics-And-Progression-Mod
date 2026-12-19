package com.genshincraft;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.block.ModBlocks;
import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.command.GenshinCommands;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import com.genshincraft.world.DomainChallengeManager;
import com.genshincraft.world.ModLootTables;
import com.genshincraft.world.ModWorldGen;
import com.genshincraft.world.NightEventManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class GenshinCraftMod implements ModInitializer {
    public static final String MOD_ID = "genshincraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final Random RNG = new Random();

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing GenshinCraft — 104 Characters, 42 Artifact Sets, Resin Ore & Night Ley Lines!");

        GenshinAttachments.init();
        ModBlocks.init();
        ModItems.init();
        ModEntities.init();
        ModWorldGen.init();
        GenshinNetworking.registerPayloadTypes();
        GenshinServerHandler.registerReceivers();
        ModLootTables.init();
        GenshinCommands.init();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            server.execute(() -> {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                PartyManager.enforceHotbarSlots(player);
                PartyManager.syncToClient(player);
            });
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(newPlayer);
            data.healEntirePartyFull();
            PartyManager.applyActiveCharacterStatsToPlayer(newPlayer, data, data.getActiveCharacter());
            PartyManager.enforceHotbarSlots(newPlayer);
            PartyManager.syncToClient(newPlayer);
        });

        // Mob Kills: NO free Mora (mine Gold for Mora!) — mobs drop 1*, 2*, 3*, 4* Artifacts (and 5* on Bosses) + EXP/particles!
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killedEntity) -> {
            if (entity instanceof ServerPlayerEntity player && killedEntity instanceof LivingEntity mob) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                int mobLv = ElementalCombatEngine.estimateMobLevel(mob);
                data.characterExpPool += 60 + mobLv * 4;

                // Random 1*, 2*, 3*, 4* Artifact drops from mobs (higher-HP mobs & bosses drop higher rarities!)
                float maxHp = mob.getMaxHealth();
                double dropChance = maxHp >= 100f ? 1.0 : (maxHp >= 35f ? 0.65 : 0.38);
                if (RNG.nextDouble() < dropChance) {
                    int rarity = rollMobArtifactRarity(maxHp, RNG);
                    ArtifactSet[] sets = ArtifactSet.values();
                    ArtifactSet set = sets[RNG.nextInt(sets.length)];
                    ArtifactInstance dropped = ArtifactGenerator.generateRandom(set, rarity, RNG);
                    data.artifacts.put(dropped.uuid, dropped);
                    int col = switch (rarity) {
                        case 1 -> 0xFFB0B0B0;
                        case 2 -> 0xFF66D878;
                        case 3 -> 0xFF55BBFF;
                        case 4 -> 0xFFC878FF;
                        default -> 0xFFFFD740;
                    };
                    player.sendMessage(Text.literal("✦ Mob dropped " + rarity + "★ " + set.displayName() + " "
                            + dropped.slot.name() + " (" + dropped.mainStat.label() + ")")
                            .styled(s -> s.withColor(col)), true);
                }

                if (mob instanceof net.minecraft.entity.boss.WitherEntity || mob instanceof net.minecraft.entity.boss.dragon.EnderDragonEntity) {
                    // Guaranteed random Prototype Billet from Wither & Ender Dragon!
                    com.genshincraft.item.PrototypeBilletItem billet = ModItems.randomBillet(RNG);
                    net.minecraft.item.ItemStack billetStack = new net.minecraft.item.ItemStack(billet, 1);
                    if (!player.getInventory().insertStack(billetStack)) {
                        player.dropItem(billetStack, false);
                    }
                    player.sendMessage(Text.literal("★ BOSS DROP: Guaranteed Prototype "
                            + billet.getWeaponType().displayName() + " Billet! (Forge with 50 Iron Blocks + 50 Coal Blocks)")
                            .styled(s -> s.withColor(0xFFD740)), false);
                }

                if (maxHp >= 100f) {
                    // Boss Crown & EXP bonus (NO boss materials needed for Ascension/Talents!)
                    data.crowns += 1;
                    data.talentBooks += 4;
                    data.characterExpPool += 2000;
                }
                PartyManager.grantElementalParticles(player, Element.PHYSICAL, 2);
                PartyManager.syncToClient(player);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            DomainChallengeManager.tick(server);
            NightEventManager.tick(server);

            Set<LivingEntity> tickedMobs = new HashSet<>();
            long time = server.getOverworld().getTime();

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                data.tickTimers();

                int selected = player.getInventory().selectedSlot;
                if (selected >= 0 && selected < 4 && selected != data.activePartyIndex) {
                    if (!data.getPartyCharacter(selected).ko && data.swapCooldownTicks == 0) {
                        PartyManager.switchActiveSlot(player, selected, false);
                    }
                }

                CharacterInstance active = data.getActiveCharacter();
                if (!active.ko && player.isAlive()) {
                    ComputedStats st = data.computeStats(active);
                    active.currentHp = Math.min((float) st.maxHp(), player.getHealth());
                }

                if (time % 5 == 0) {
                    PartyManager.enforceHotbarSlots(player);
                }
                AbilityExecutor.tickDeployables(player);

                ServerWorld sw = player.getServerWorld();
                ElementalCombatEngine.tickEntityAura(sw, player);
                Box nearby = player.getBoundingBox().expand(28.0);
                for (LivingEntity mob : sw.getEntitiesByClass(LivingEntity.class, nearby,
                        e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
                    if (tickedMobs.add(mob)) {
                        ElementalCombatEngine.tickEntityAura(sw, mob);
                    }
                }

                if (time % 10 == 0) {
                    PartyManager.syncToClient(player);
                }
            }
        });
    }

    /**
     * Rolls authentic mob Artifact drop rarity:
     * - Standard mobs: 45% 1*, 32% 2*, 18% 3*, 5% 4*
     * - Elite mobs (35+ HP): 15% 2*, 55% 3*, 30% 4*
     * - Bosses (100+ HP): 60% 4*, 40% 5*
     */
    public static int rollMobArtifactRarity(float mobMaxHp, Random rng) {
        double r = rng.nextDouble();
        if (mobMaxHp >= 100f) return r < 0.40 ? 5 : 4;
        if (mobMaxHp >= 35f) return r < 0.30 ? 4 : (r < 0.85 ? 3 : 2);
        if (r < 0.45) return 1;
        if (r < 0.77) return 2;
        if (r < 0.95) return 3;
        return 4;
    }
}
