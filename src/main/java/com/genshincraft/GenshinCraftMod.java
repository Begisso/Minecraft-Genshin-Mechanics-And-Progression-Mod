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
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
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
                com.genshincraft.archive.ArchiveCatalog.syncAllPlayerDiscoveries(player, data);
                PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                PartyManager.enforceHotbarSlots(player);
                PartyManager.syncToClient(player);
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                        new GenshinNetworking.SyncStatuesPayload(
                                GenshinAttachments.getWorldData(server).toNbt(), "", false));
                NightEventManager.syncTreesToPlayer(player);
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

        // Death listener for Local Legends (2500 HP world bosses) & Abyssal Domain 200-mob arena instant respawn!
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity.level() instanceof ServerLevel sw) {
                ServerPlayer killer = null;
                if (damageSource != null && damageSource.getEntity() instanceof ServerPlayer sp) {
                    killer = sp;
                } else if (entity.getKillCredit() instanceof ServerPlayer sp) {
                    killer = sp;
                }
                com.genshincraft.world.LocalLegendManager.onLegendKilled(sw, entity, killer);
                com.genshincraft.world.AbyssalDomainManager.onMobKilled(sw, entity, killer);
            com.genshincraft.world.StygianDomainManager.onMobKilled(sw, entity, killer);
            }
        });

        // Restore or expire persisted Local Legend 1-week despawn timers & re-attach persisted Domain Arena entities on reload!
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            com.genshincraft.world.LocalLegendManager.onEntityLoaded(world, entity);
            com.genshincraft.world.AbyssalDomainManager.onEntityLoaded(world, entity);
            com.genshincraft.world.StygianDomainManager.onEntityLoaded(world, entity);
        });

        // Mob kills: random 1*-4* Artifacts, Elemental Gems & Talent Books (no leveling leylines needed!), guaranteed Boss Prototype Billets!
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killedEntity, damageSource) -> {
            if (entity instanceof ServerPlayer player && killedEntity instanceof LivingEntity mob) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                com.genshincraft.archive.ArchiveCatalog.recordEntityEncounter(player, mob, true);
                com.genshincraft.gcsim.GcsimCombatBridge.onEnemyKilled(data);
                // Kaeya C2 (Never-Ending Performance): defeating an enemy during Glacial Waltz extends duration +2.5s (max 15s total)!
                if (data.kaeyaBurstTicks > 0 && data.isInParty("kaeya")) {
                    CharacterInstance kaeyaCi = data.roster.get("kaeya");
                    if (kaeyaCi != null && kaeyaCi.constellation >= 2 && data.kaeyaC2ExtendedTicks < 140) {
                        int ext = Math.min(50, 140 - data.kaeyaC2ExtendedTicks);
                        data.kaeyaBurstTicks = Math.min(PlayerGenshinData.KAEYA_BURST_MAX_TICKS, data.kaeyaBurstTicks + ext);
                        data.kaeyaC2ExtendedTicks += ext;
                    }
                }
                // Authentic Tartaglia Riptide Burst: defeating a Riptide-marked enemy triggers Hydro AoE & spreads Riptide!
                var killedAura = GenshinAttachments.getAuraIfPresent(mob);
                if (killedAura != null && killedAura.hasRiptide() && data.isInParty("tartaglia")) {
                    CharacterInstance tart = data.roster.get("tartaglia");
                    if (tart != null) {
                        var tSt = data.computeStats(tart);
                        com.genshincraft.character.AbilityVfxEngine.playShockwave(world, mob.getX(), mob.getY() + 0.5, mob.getZ(), Element.HYDRO, 4.8f, 0.44f);
                        for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(4.6),
                                e -> e != mob && ElementalCombatEngine.canAffectEntity(player, e))) {
                            ElementalCombatEngine.dealElementalHit(world, player, near, tart, tSt, Element.HYDRO,
                                    tSt.totalAtk(), 1.25, 1.0, 1.0f, "tartaglia_riptide_burst", true, true, false, false);
                            var na = GenshinAttachments.getAura(near);
                            na.applyRiptide(360);
                            na.setTartagliaRiptideOwner(player.getUUID());
                            ElementalCombatEngine.syncEntityAura(world, near, na);
                        }
                        GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + 1.8, mob.getZ(),
                                "💧 RIPTIDE BURST!", Element.HYDRO.argbColor(), true, true);
                    }
                }
                // Authentic Yoimiya Aurous Blaze transfer to nearest alive enemy on death!
                if (killedAura != null && killedAura.hasYoimiyaBlaze()) {
                    LivingEntity nextTarget = world.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(12.0),
                            e -> e != mob && ElementalCombatEngine.canAffectEntity(player, e))
                            .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(mob))).orElse(null);
                    if (nextTarget != null) {
                        var na = GenshinAttachments.getAura(nextTarget);
                        na.applyYoimiyaBlaze(180, player.getUUID(), killedAura.getYoimiyaBlazeScaling(), killedAura.getYoimiyaBlazeTf());
                        ElementalCombatEngine.syncEntityAura(world, nextTarget, na);
                    }
                }
                // Authentic Noelle C6 (Must Be Spotless): defeating an enemy during Sweeping Time extends Q by +1s (up to +10s)!
                CharacterInstance activeKill = data.getActiveCharacter();
                if (activeKill != null && "noelle".equals(activeKill.characterId)
                        && activeKill.constellation >= 6 && activeKill.infusionTicks > 0) {
                    activeKill.infusionTicks = Math.min(500, activeKill.infusionTicks + 20);
                }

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

                com.genshincraft.weapon.WeaponInstance killWep = data.getEquippedWeapon(data.getActiveCharacter());
                int fortuneLv = killWep != null
                        ? killWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.TEYVAT_FORTUNE) : 0;
                if (fortuneLv > 0) {
                    int bonusXp = Math.max(1, (int) Math.round(Math.min(40.0, maxHp * 0.25) * 0.15 * fortuneLv));
                    player.giveExperiencePoints(bonusXp);
                }
                int reaperLv = killWep != null
                        ? killWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.PHANTOM_REAPER) : 0;
                if (reaperLv > 0 && activeKill != null && !activeKill.ko) {
                    ComputedStats kSt = data.computeStats(activeKill);
                    float healAmt = (float) (kSt.maxHp() * Math.min(0.45, 0.04 + 0.015 * reaperLv));
                    PartyManager.healCharacter(player, activeKill, healAmt, false);
                    activeKill.addEnergy(4.0f + 1.5f * reaperLv, 1.0);
                }
                double dropChance = Math.min(1.0, (maxHp >= 100f ? 1.0 : (maxHp >= 35f ? 0.65 : 0.38)) + 0.04 * fortuneLv);
                if (RNG.nextDouble() < dropChance) {
                    boolean abyssMoon = com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonActive(world)
                            || com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonMob(mob);
                    float baseTierHp = com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonMob(mob)
                            ? (maxHp * 0.5f) : maxHp;
                    int rarity = rollMobArtifactRarity(baseTierHp, RNG, abyssMoon);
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
                // 10% chance for Bosses (Ender Dragon, Wither, Warden, Elder Guardian, Stygian/modded bosses) to drop a random Genshin Gadget!
                // (Local Legends roll their own 10% chance strictly once per unified encounter inside LocalLegendManager!)
                if (ElementalCombatEngine.isBossEntity(mob)
                        && !(mob instanceof com.genshincraft.entity.TrainingDummyEntity)
                        && !com.genshincraft.world.LocalLegendManager.isLocalLegend(mob)) {
                    com.genshincraft.item.GadgetEffectManager.tryDropRandomGadget(
                            world, player, mob.getX(), mob.getY() + 0.5, mob.getZ(), mob.getDisplayName().getString(), RNG);
                }
                com.genshincraft.enchantment.GenshinCustomEnchantments.onPlayerKilledMob(world, player, mob);
                PartyManager.grantElementalParticles(player, Element.PHYSICAL, 2);
                PartyManager.syncToClient(player);
            }
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            com.genshincraft.world.AbyssalDomainManager.onServerStarted(server);
            com.genshincraft.world.StygianDomainManager.onServerStarted(server);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            BloomFlashManager.clearAll(server);
            com.genshincraft.world.ElementalConstructAndProjectileManager.clearAll(server);
            com.genshincraft.world.SandstormAndRimegrassManager.clearAll(server);
            com.genshincraft.world.WorldGenPlantTracker.clearAll();
            com.genshincraft.world.IllugaPathlightManager.clearAll(server);
            com.genshincraft.world.LocalLegendManager.clearAll(server);
            com.genshincraft.world.NightEventManager.clearAll(server);
            com.genshincraft.world.AbyssalDomainManager.clearAll(server);
            com.genshincraft.world.StygianDomainManager.clearAll(server);
            com.genshincraft.world.AbyssalMoonManager.clearAll(server);
            com.genshincraft.item.GadgetEffectManager.clearAll();
            com.genshincraft.enchantment.GenshinCustomEnchantments.clearAll();
            PartyManager.clearAllSyncTracking();
        });

        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            com.genshincraft.world.AbyssalMoonManager.syncToPlayer(handler.player);
            com.genshincraft.world.AbyssalDomainManager.onPlayerJoin(server, handler.player);
            com.genshincraft.world.StygianDomainManager.onPlayerJoin(server, handler.player);
            com.genshincraft.network.GenshinNetworking.syncInventoryPage(handler.player);
        });

        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            com.genshincraft.world.IllugaPathlightManager.clearLight(server, handler.player.getUUID());
            PartyManager.clearSyncTracking(handler.player.getUUID());
        });

        // While on Genshin Team hotbar slots 1-4 (indices 0..3), players CANNOT break blocks!
        // Also records unclaimed natural world-gen plant breaks so Baizhu's Herbal Nourishment triggers ONCE on item pickup!
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            // Abyssal & Stygian Domain arena blocks can NEVER be destroyed!
            if (com.genshincraft.world.AbyssalDomainManager.isPocketArenaDimension(world)) return false;
            int sel = player.getInventory().getSelectedSlot();
            if (sel >= 0 && sel < 4) return false;
            if (world instanceof ServerLevel sw) {
                com.genshincraft.world.WorldGenPlantTracker.recordWorldGenPlantHarvest(sw, pos, state);
                if (com.genshincraft.character.WorldSenseRules.isHighlightableChestBlock(state)) {
                    GenshinAttachments.getWorldData(sw.getServer())
                            .clearPlayerPlacedChest(sw.dimension().identifier().toString(), pos);
                }
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel sw && player instanceof ServerPlayer sp) {
                com.genshincraft.enchantment.GenshinCustomEnchantments.onPlayerBrokeBlock(sw, sp, pos, state);
            }
        });

        // Track right-click berry harvesting (Sweet Berry Bushes / Cave Vines) for Baizhu's once-per-world-gen-plant heal!
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClientSide() && world instanceof ServerLevel sw) {
                var pos = hitResult.getBlockPos();
                var state = sw.getBlockState(pos);
                if (state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                        || state.is(net.minecraft.world.level.block.Blocks.CAVE_VINES)
                        || state.is(net.minecraft.world.level.block.Blocks.CAVE_VINES_PLANT)) {
                    com.genshincraft.world.WorldGenPlantTracker.recordWorldGenPlantHarvest(sw, pos, state);
                }
            }
            return net.minecraft.world.InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BloomFlashManager.tick(server);
            com.genshincraft.enchantment.GenshinCustomEnchantments.tickServer(server);
            com.genshincraft.world.SandstormAndRimegrassManager.tick(server);
            com.genshincraft.world.HyperbloomMissileManager.tick(server);
            com.genshincraft.world.ReactionShowcaseDirector.tick(server);
            if (!com.genshincraft.world.ReactionShowcaseDirector.isRunning()) {
                DomainChallengeManager.tick(server);
                NightEventManager.tick(server);
                com.genshincraft.world.LocalLegendManager.tick(server);
                com.genshincraft.world.AbyssalDomainManager.tick(server);
                com.genshincraft.world.StygianDomainManager.tick(server);
                com.genshincraft.world.AbyssalMoonManager.tick(server);
                OculusWorldManager.tick(server);
            }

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
                    if (PartyManager.isBlockedByAnastasyaLock(data, selected)) {
                        // Snap hotbar back quietly so server tick NEVER spams swap-fail sounds!
                        player.getInventory().setSelectedSlot(data.activePartyIndex);
                        if (player.connection != null) {
                            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(data.activePartyIndex));
                        }
                    } else if (!data.getPartyCharacter(selected).ko && data.swapCooldownTicks == 0) {
                        PartyManager.switchActiveSlot(player, selected, false);
                    }
                }

                CharacterInstance active = data.getActiveCharacter();
                if (!active.ko && player.isAlive()) {
                    ComputedStats st = data.computeStats(active);
                    float effMax = Math.max((float) st.maxHp(), player.getMaxHealth());
                    active.currentHp = Math.min(effMax, player.getHealth());
                    // Fontaine characters + Kokomi + Vodyanitsa breathe underwater indefinitely!
                    if (com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater(active.characterId)
                            && (player.isInWater() || player.isUnderWater())) {
                        player.setAirSupply(player.getMaxAirSupply());
                    }
                }

                if (time % 5 == 0) {
                    PartyManager.enforceHotbarSlots(player);
                    if (data.nahidaShrineTicks > 0 && data.isInParty("nahida")) {
                        applyNahidaShrineMarks(player, data);
                    }
                }
                if (time % 20 == 0) {
                    com.genshincraft.character.CharacterSpecialPassives.tickPartyUtilityPassives(player, data);
                    com.genshincraft.enchantment.GenshinCustomEnchantments.tickPlayerArmorEnchantments(player, data, time);
                }
                if (time % 40 == 0) {
                    com.genshincraft.archive.ArchiveCatalog.scanInventoryDiscoveries(player, data);
                }
                if (time % 15 == 0) {
                    updateNicoleClosestWorldgenChest(player, data);
                }
                AbilityExecutor.tickDeployables(player);
                AbilityExecutor.tickPlungeAndNodKrai(player);
                com.genshincraft.item.GadgetEffectManager.tickPlayerGadgetBuffs(player, data, time);
                com.genshincraft.world.IllugaPathlightManager.tickPlayer(player, data, time);

                ServerLevel sw = player.level();
                ElementalCombatEngine.tickEntityAura(sw, player);
                // Zhongli Jade Shield continuous -20% ALL RES shred aura on nearby enemies!
                if (time % 10 == 0) {
                    var pAura = GenshinAttachments.getAura(player);
                    if (pAura.hasShield() && "zhongli".equals(pAura.getShieldOwnerCharId())) {
                        for (LivingEntity nearMob : sw.getEntitiesOfClass(LivingEntity.class,
                                player.getBoundingBox().inflate(6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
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
                    if (time % 40 == 0 && (mob instanceof EnderDragon || mob instanceof WitherBoss
                            || mob instanceof net.minecraft.world.entity.monster.warden.Warden
                            || mob instanceof net.minecraft.world.entity.monster.ElderGuardian)) {
                        com.genshincraft.archive.ArchiveCatalog.recordEntityEncounter(player, mob, true);
                    }
                }

                if (time % 10 == 0) {
                    PartyManager.syncPeriodicToClient(player);
                }
            }
        });
    }

    /**
     * Nahida Buff: While Shrine of Maya is active, every enemy inside the Shrine dome area
     * automatically receives and maintains Nahida's E mark (Seed of Skandha)!
     */
    public static void applyNahidaShrineMarks(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null || data.nahidaShrineTicks <= 0 || !data.isInParty("nahida")) return;
        ServerLevel sw = player.level();
        double r = PlayerGenshinData.NAHIDA_SHRINE_RADIUS;
        AABB shrineBox = new AABB(
                data.nahidaShrineX - r, data.nahidaShrineY - PlayerGenshinData.NAHIDA_SHRINE_Y_BELOW, data.nahidaShrineZ - r,
                data.nahidaShrineX + r, data.nahidaShrineY + PlayerGenshinData.NAHIDA_SHRINE_Y_ABOVE, data.nahidaShrineZ + r
        );
        int markDuration = Math.max(40, data.nahidaShrineTicks);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, shrineBox,
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            if (!data.isInsideNahidaShrine(mob.getX(), mob.getY(), mob.getZ())) continue;
            var mobAura = GenshinAttachments.getAura(mob);
            boolean newlyMarked = !mobAura.hasSeedOfSkandha();
            mobAura.applySeedOfSkandha(markDuration);
            if (newlyMarked) {
                com.genshincraft.character.AbilityVfxEngine.playCameraLockMark(sw, mob, Element.DENDRO);
                ElementalCombatEngine.syncEntityAura(sw, mob, mobAura);
            }
        }
    }

    /**
     * Nicole's Prophetic Vision: scans loaded chunks around the player for the single CLOSEST
     * world-generated chest (strictly excluding player-placed chests and emptied chests), with
     * spot distance scaling with Nicole's Ascension level (0..6: 20m -> 84m).
     */
    private static void updateNicoleClosestWorldgenChest(ServerPlayer player, PlayerGenshinData data) {
        if (!data.isInParty("nicole")) {
            data.nicoleChestActive = false;
            data.nicoleChestDim = "";
            return;
        }
        CharacterInstance nicole = data.roster.get("nicole");
        int asc = nicole != null ? nicole.ascension : 0;
        int radius = com.genshincraft.character.WorldSenseRules.nicoleChestScanRadius(asc);
        double rSq = (double) radius * radius;

        ServerLevel sw = player.level();
        String dimId = sw.dimension().identifier().toString();
        var worldData = GenshinAttachments.getWorldData(sw.getServer());
        net.minecraft.core.BlockPos origin = player.blockPosition();

        int minCx = (origin.getX() - radius) >> 4;
        int maxCx = (origin.getX() + radius) >> 4;
        int minCz = (origin.getZ() - radius) >> 4;
        int maxCz = (origin.getZ() + radius) >> 4;

        net.minecraft.core.BlockPos bestPos = null;
        double bestDistSq = Double.MAX_VALUE;

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                var chunk = sw.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    net.minecraft.core.BlockPos pos = entry.getKey();
                    double dSq = pos.distSqr(origin);
                    if (dSq > rSq || dSq >= bestDistSq) continue;

                    var be = entry.getValue();
                    if (be == null || !com.genshincraft.character.WorldSenseRules.isHighlightableChestBlock(be.getBlockState())) {
                        continue;
                    }
                    if (worldData.isPlayerPlacedChest(dimId, pos)) {
                        continue;
                    }
                    // Unopened world-gen loot chests keep a non-null LootTable (check BEFORE isEmpty() so we never unpack loot!);
                    // already-opened world-gen chests stay highlighted until completely looted or broken!
                    boolean hasLoot = false;
                    if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity rbe) {
                        hasLoot = (rbe.getLootTable() != null) || !rbe.isEmpty();
                    } else if (be instanceof net.minecraft.world.Container c) {
                        hasLoot = !c.isEmpty();
                    }
                    if (!hasLoot) continue;

                    bestDistSq = dSq;
                    bestPos = pos;
                }
            }
        }

        if (bestPos != null) {
            data.nicoleChestActive = true;
            data.nicoleChestX = bestPos.getX();
            data.nicoleChestY = bestPos.getY();
            data.nicoleChestZ = bestPos.getZ();
            data.nicoleChestDim = dimId;
        } else {
            data.nicoleChestActive = false;
            data.nicoleChestDim = "";
        }
    }

    public static int rollMobArtifactRarity(float mobMaxHp, Random rng) {
        return rollMobArtifactRarity(mobMaxHp, rng, false);
    }

    /**
     * Rolls mob Artifact drop rarity. During the Weekly Abyssal Moon, the chance of every higher
     * artifact tier is doubled (Boss 5★: 40%->80%, Elite 4★: 30%->60%, Standard 4★: 5%->10% & 3★: 18%->36%)!
     */
    public static int rollMobArtifactRarity(float mobMaxHp, Random rng, boolean abyssalMoon) {
        double r = rng.nextDouble();
        if (mobMaxHp >= 100f) {
            double fiveStarChance = abyssalMoon ? 0.80 : 0.40;
            return r < fiveStarChance ? 5 : 4;
        }
        if (mobMaxHp >= 35f) {
            if (abyssalMoon) {
                return r < 0.60 ? 4 : (r < 0.95 ? 3 : 2);
            }
            return r < 0.30 ? 4 : (r < 0.85 ? 3 : 2);
        }
        if (abyssalMoon) {
            if (r < 0.20) return 1;
            if (r < 0.54) return 2;
            if (r < 0.90) return 3; // 36% (2x of 18%)
            return 4;               // 10% (2x of 5%)
        }
        if (r < 0.45) return 1;
        if (r < 0.77) return 2;
        if (r < 0.95) return 3;
        return 4;
    }
}
