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
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.ModItems;
import com.genshincraft.item.PrototypeBilletItem;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import com.genshincraft.world.BloomFlashManager;
import com.genshincraft.world.DomainChallengeManager;
import com.genshincraft.world.ModLootTables;
import com.genshincraft.world.NightEventManager;
import com.genshincraft.world.OculusWorldManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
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
        LOGGER.info("Initializing GenshinCraft 26.4.1 — Vanilla-Friendly Genshin Mechanics!");

        GenshinAttachments.init();
        com.genshincraft.sound.GenshinSounds.init();
        ModBlocks.init();
        ModItems.init();
        ModEntities.init();
        GenshinNetworking.registerPayloadTypes();
        GenshinServerHandler.registerReceivers();
        ModLootTables.init();
        GenshinCommands.init();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            server.execute(() -> {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                PartyManager.enforceHotbarSlots(player);
                PartyManager.syncToClient(player);
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                        new GenshinNetworking.SyncStatuesPayload(
                                GenshinAttachments.getWorldData(server).toNbt(), "", false));
            });
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(newPlayer);
            data.healEntirePartyFull();
            data.combatSwapLockTicks = 0;
            data.barbaraC6CooldownTicks = 0;
            PartyManager.applyActiveCharacterStatsToPlayer(newPlayer, data, data.getActiveCharacter());
            PartyManager.enforceHotbarSlots(newPlayer);
            PartyManager.syncToClient(newPlayer);
        });

        // Mob kills: random 1*-4* Artifacts, Elemental Gems & Talent Books (no leveling leylines needed!), guaranteed Boss Prototype Billets!
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killedEntity, damageSource) -> {
            if (entity instanceof ServerPlayer player && killedEntity instanceof LivingEntity mob) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                com.genshincraft.gcsim.GcsimCombatBridge.onEnemyKilled(data);

                // Tiered Elemental Ascension Gems (Grains / Shards) + Dust of Azoth Powder + Talent Books from mobs!
                float maxHp = mob.getMaxHealth();
                if (RNG.nextDouble() < 0.28) {
                    Element el = Element.sevenElements()[RNG.nextInt(7)];
                    int tier = (maxHp >= 35f && RNG.nextDouble() < 0.30)
                            ? MinecraftProgressionMaterials.TIER_SHARD
                            : MinecraftProgressionMaterials.TIER_GRAIN;
                    data.addGems(el, tier, 1);
                }
                if (RNG.nextDouble() < 0.14) {
                    data.dustOfAzoth += (maxHp >= 35f ? 2 : 1);
                }
                if (RNG.nextDouble() < 0.16) {
                    data.talentBooks += 1;
                }

                double dropChance = maxHp >= 100f ? 1.0 : (maxHp >= 35f ? 0.65 : 0.38);
                if (RNG.nextDouble() < dropChance) {
                    int rarity = rollMobArtifactRarity(maxHp, RNG);
                    ArtifactSet[] sets = ArtifactSet.values();
                    ArtifactSet set = sets[RNG.nextInt(sets.length)];
                    ArtifactInstance dropped = ArtifactGenerator.generateRandom(set, rarity, RNG);
                    data.artifacts.put(dropped.uuid, dropped);
                    int col = switch (rarity) {
                        case 1 -> 0xB0B0B0;
                        case 2 -> 0x66D878;
                        case 3 -> 0x55BBFF;
                        case 4 -> 0xC878FF;
                        default -> 0xFFD740;
                    };
                    player.sendOverlayMessage(Component.literal("✦ Mob dropped " + rarity + "★ " + set.displayName() + " "
                            + dropped.slot.name() + " (" + dropped.mainStat.label() + ")")
                            .withStyle(s -> s.withColor(col)));
                }

                if (mob instanceof WitherBoss || mob instanceof EnderDragon) {
                    PrototypeBilletItem billet = ModItems.randomBillet(RNG);
                    ItemStack billetStack = new ItemStack(billet, 1);
                    if (!player.getInventory().add(billetStack)) {
                        player.drop(billetStack, false, Prediction.SERVER_ONLY);
                    }
                    player.sendSystemMessage(Component.literal("★ BOSS DROP: Guaranteed Prototype "
                            + billet.getWeaponType().displayName() + " Billet! (Forge with 50 Iron Blocks + 50 Coal Blocks)")
                            .withStyle(s -> s.withColor(0xFFD740)));
                }

                if (maxHp >= 100f) {
                    data.crowns += 1;
                    data.talentBooks += 4;
                    data.dustOfAzoth += 9;
                    for (Element el : Element.sevenElements()) {
                        data.addGems(el, MinecraftProgressionMaterials.TIER_GRAIN, 2);
                        data.addGems(el, MinecraftProgressionMaterials.TIER_SHARD, 2);
                        data.addGems(el, MinecraftProgressionMaterials.TIER_STONE, 1);
                    }
                    Element activeEl = data.getActiveCharacter() != null ? data.getActiveCharacter().def().element() : Element.ANEMO;
                    if (activeEl != Element.PHYSICAL) {
                        data.addGems(activeEl, MinecraftProgressionMaterials.TIER_GEM, 1);
                    }
                }
                PartyManager.grantElementalParticles(player, Element.PHYSICAL, 2);
                PartyManager.syncToClient(player);
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(BloomFlashManager::clearAll);

        // Baizhu Special Passive (Herbal Nourishment): collecting flowers/herbs heals active character!
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer sp && world instanceof ServerLevel sw) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
                if (AbilityExecutor.isNahidaHarvestable(state) && data.isInParty("baizhu")) {
                    PartyManager.healCharacter(sp, data.getActiveCharacter(), 2.5f, false);
                    sw.sendParticles(ParticleTypes.HEART, sp.getX(), sp.getY() + 1.5, sp.getZ(), 4, 0.4, 0.3, 0.4, 0.02);
                    PartyManager.syncToClient(sp);
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            DomainChallengeManager.tick(server);
            NightEventManager.tick(server);
            BloomFlashManager.tick(server);
            com.genshincraft.world.HyperbloomMissileManager.tick(server);
            OculusWorldManager.tick(server);

            Set<LivingEntity> tickedMobs = new HashSet<>();
            long time = server.overworld().getGameTime();

            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                data.tickTimers();
                if (player.isCreative() && data.combatSwapLockTicks > 0) {
                    data.combatSwapLockTicks = 0;
                }

                int selected = player.getInventory().getSelectedSlot();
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
                if (time % 20 == 0) {
                    com.genshincraft.character.CharacterSpecialPassives.tickPartyUtilityPassives(player, data);
                }
                AbilityExecutor.tickDeployables(player);
                AbilityExecutor.tickPlungeAndNodKrai(player);

                ServerLevel sw = player.level();
                ElementalCombatEngine.tickEntityAura(sw, player);
                // Zhongli Jade Shield continuous -20% ALL RES shred aura on nearby enemies!
                if (time % 10 == 0) {
                    var pAura = GenshinAttachments.getAura(player);
                    if (pAura.hasShield() && "zhongli".equals(pAura.getShieldOwnerCharId())) {
                        for (LivingEntity nearMob : sw.getEntitiesOfClass(LivingEntity.class,
                                player.getBoundingBox().inflate(6.5), e -> e.isAlive() && !(e instanceof ServerPlayer))) {
                            var mAura = GenshinAttachments.getAura(nearMob);
                            for (Element eType : Element.values()) {
                                mAura.applyResShred(eType, 0.20, 25);
                            }
                        }
                    }
                }
                AABB nearby = player.getBoundingBox().inflate(28.0);
                for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, nearby,
                        e -> e.isAlive() && !(e instanceof ServerPlayer))) {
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
