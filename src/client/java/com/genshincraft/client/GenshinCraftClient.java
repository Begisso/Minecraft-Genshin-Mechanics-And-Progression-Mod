package com.genshincraft.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.SkillKitRules;
import com.genshincraft.client.hud.GenshinHudRenderer;
import com.genshincraft.client.hud.WorldOverlayRenderer;
import com.genshincraft.client.render.BaronBunnyRenderer;
import com.genshincraft.client.render.DendroCoreRenderer;
import com.genshincraft.client.render.OculusEntityRenderer;
import com.genshincraft.client.render.SimpleOrbEntityRenderer;
import com.genshincraft.client.render.TrainingDummyRenderer;
import com.genshincraft.client.screen.ArchiveScreen;
import com.genshincraft.client.screen.CharacterMenuScreen;
import com.genshincraft.client.screen.CookingBookScreen;
import com.genshincraft.client.screen.StatueOfSevenScreen;
import com.genshincraft.client.screen.WishScreen;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.client.ui.ClientRecipeGridTooltip;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.item.RecipeGridTooltipComponent;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

public class GenshinCraftClient implements ClientModInitializer {
    public static KeyMapping.Category KEY_CATEGORY;
    public static KeyMapping KEY_SKILL;
    public static KeyMapping KEY_BURST;
    public static KeyMapping KEY_CHAR_MENU;
    public static KeyMapping KEY_WISH_MENU;
    public static KeyMapping KEY_BAG_INVENTORY;

    private int attackHoldTicks = 0;
    private int lastSelectedHotbarSlot = -1;
    private boolean wasJumpDown = false;
    private boolean usedMidAirDoubleJump = false;
    private boolean wasShiftDashDown = false;
    private boolean wasTapSkillDown = false;
    private boolean wasTapBurstDown = false;
    private boolean plungedThisPress = false;
    private int waterLeapCooldownTicks = 0;
    private boolean autoShowcaseWorldCreated = false;
    private int autoShowcaseExitDelayTicks = -1;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> lastClientDimension = null;

    @Override
    public void onInitializeClient() {
        KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "genshincraft"));

        KEY_SKILL = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.genshincraft.skill", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, KEY_CATEGORY));
        KEY_BURST = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.genshincraft.burst", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, KEY_CATEGORY));
        KEY_CHAR_MENU = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.genshincraft.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_C, KEY_CATEGORY));
        KEY_WISH_MENU = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.genshincraft.wish", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, KEY_CATEGORY));
        KEY_BAG_INVENTORY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.genshincraft.bag", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KEY_CATEGORY));

        com.genshincraft.progression.WorldLevelProgression.clientWorldLevelResolver =
                player -> ClientGenshinState.playerData != null ? ClientGenshinState.playerData.getWorldLevel() : 0;

        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.DENDRO_CORE,
                DendroCoreRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.CRYSTALLIZE_SHARD,
                ctx -> new SimpleOrbEntityRenderer<>(ctx, false));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.OCULUS,
                OculusEntityRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.TRAINING_DUMMY,
                TrainingDummyRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.BARON_BUNNY,
                BaronBunnyRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.REPLICA,
                com.genshincraft.client.render.ReplicaRenderer::new);

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "genshin_hud"),
                GenshinHudRenderer::render
        );
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldOverlayRenderer::render);
        ClientTooltipComponentCallback.EVENT.register(comp ->
                comp instanceof RecipeGridTooltipComponent rg ? new ClientRecipeGridTooltip(rg.card()) : null);

        // Register shared client water-walk & frozen-entity predicates used by LiquidBlockMixin & LivingEntityMixin!
        HoldAttackAndSprintRules.clientWaterWalkPredicate = player -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player != player || ClientGenshinState.playerData == null) return false;
            boolean running = player.isSprinting() || ClientGenshinState.sprintHoldTicks > 0 || mc.options.keySprint.isDown();
            return HoldAttackAndSprintRules.canDataWalkOnWater(
                    ClientGenshinState.playerData, running, ClientGenshinState.activeHoldAttackChannel);
        };
        HoldAttackAndSprintRules.clientFrozenEntityPredicate = ClientGenshinState::isEntityFrozen;
        HoldAttackAndSprintRules.clientStunnedEntityPredicate = ClientGenshinState::isEntityStunned;
        HoldAttackAndSprintRules.clientBurstLockedPredicate = id -> false;
        HoldAttackAndSprintRules.clientInFlightPredicate = player ->
                ClientGenshinState.playerData != null && ClientGenshinState.playerData.isInGenshinFlight();
        com.genshincraft.character.CharacterSpecialPassives.clientDilucForgePassivePredicate = player ->
                ClientGenshinState.playerData != null
                        && com.genshincraft.character.CharacterSpecialPassives.hasDilucForgePassive(ClientGenshinState.playerData);

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            GitUpdateChecker.onWorldJoin();
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientGenshinState.reset();
            ClientGenshinState.ARTIFACT_TREES = java.util.List.of();
            ClientGenshinState.showcaseBanner = null;
            ClientGenshinState.abyssalMoonActive = false;
            lastClientDimension = null;
            com.genshincraft.client.hud.WorldSenseOverlay.clearCache();
            com.genshincraft.client.render.Genshin3DModelLoader.clearCache();
            com.genshincraft.client.render.Genshin3DWeaponLoader.clearCache();
            com.genshincraft.client.render.Genshin3DSkillObjLoader.clearCache();
            com.genshincraft.client.render.Genshin3DCharacterLayer.clearRenderTypeCache();
            GitUpdateChecker.onDisconnect();
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncPlayerDataPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                int prevActive = ClientGenshinState.playerData != null ? ClientGenshinState.playerData.activePartyIndex : -1;
                String prevCharId = ClientGenshinState.lastSyncedActiveCharId;
                float prevMaxHp = ClientGenshinState.lastSyncedMaxHp;
                ClientGenshinState.updatePlayer(payload.data(), payload.activeSlot(),
                        payload.shieldHp(), payload.shieldMaxHp(), payload.shieldEl(), payload.shieldOwner());
                if (ctx.client().player != null) {
                    // Instant client-side Max HP hearts & health mirror on BOTH character swaps AND team swaps (zero hurt shake!)
                    if (ClientGenshinState.playerData != null) {
                        var actCi = ClientGenshinState.playerData.getActiveCharacter();
                        if (actCi != null && !actCi.ko) {
                            float targetMaxHp = Math.max(6.0f, (float) ClientGenshinState.playerData.computeStats(actCi).maxHp());
                            boolean charOrTeamSwapped = payload.activeSlot() != prevActive
                                    || !actCi.characterId.equals(prevCharId)
                                    || (prevMaxHp > 0f && Math.abs(targetMaxHp - prevMaxHp) > 0.05f);
                            if (charOrTeamSwapped) {
                                ClientGenshinState.suppressHealthShake(500L);
                            }
                            var maxAttr = ctx.client().player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                            if (maxAttr != null && Math.abs(maxAttr.getBaseValue() - targetMaxHp) > 0.01) {
                                maxAttr.setBaseValue(targetMaxHp);
                            }
                            if (charOrTeamSwapped && actCi.currentHp > 0.1f) {
                                float nextHp = Math.min(targetMaxHp, actCi.currentHp);
                                ctx.client().player.setHealth(nextHp);
                                ctx.client().player.hurtTime = 0;
                                ctx.client().player.hurtDuration = 0;
                            }
                            ClientGenshinState.lastSyncedActiveCharId = actCi.characterId;
                            ClientGenshinState.lastSyncedMaxHp = targetMaxHp;
                        }
                    }
                    if (payload.activeSlot() != prevActive && payload.activeSlot() >= 0 && payload.activeSlot() < 4) {
                        int curSel = ctx.client().player.getInventory().getSelectedSlot();
                        if (curSel >= 0 && curSel < 4) {
                            ctx.client().player.getInventory().setSelectedSlot(payload.activeSlot());
                            lastSelectedHotbarSlot = payload.activeSlot();
                        }
                    }
                }
                if (ctx.client().gui.screen() instanceof CharacterMenuScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().gui.screen() instanceof WishScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().gui.screen() instanceof StatueOfSevenScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().gui.screen() instanceof ArchiveScreen screen) {
                    screen.refreshAfterSync();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncStatuesPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.worldStatues = com.genshincraft.data.GenshinWorldData.fromNbt(payload.worldDataTag());
                if (payload.openScreen()) {
                    ctx.client().gui.setScreen(new StatueOfSevenScreen(payload.activeStatueId()));
                } else if (ctx.client().gui.screen() instanceof StatueOfSevenScreen screen) {
                    screen.refreshAfterSync();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.OculusCompassTargetPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.setCompassTarget(
                    payload.active(), payload.elementId(), payload.x(), payload.y(), payload.z(), payload.dimId()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncEntityAuraPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.updateEntityAura(
                    payload.entityId(), payload.auras(), payload.frozen(), payload.quickened(), payload.burning(), payload.stunned(), payload.seedMarked(), payload.statusFlags(),
                    payload.shieldHp(), payload.shieldMaxHp(), payload.shieldEl()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncLegendStatusPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.NEARBY_LEGENDS = payload.legends() == null ? java.util.List.of() : java.util.List.copyOf(payload.legends()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncWorldZonesPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.updateWorldZones(payload.zones()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncArtifactTreesPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.ARTIFACT_TREES = payload.trees());
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.UiSoundPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> GenshinClientSounds.playByKey(payload.soundKey()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.DamagePopupPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.addPopup(
                    payload.x(), payload.y(), payload.z(), payload.text(),
                    payload.argbColor(), payload.crit(), payload.reaction()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.WishResultPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.lastWishResult = payload.resultTag();
                ClientGenshinState.lastWishResultTimeMs = System.currentTimeMillis();
                if (ctx.client().gui.screen() instanceof WishScreen screen) {
                    screen.refreshAfterSync();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.OpenScreenPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                if ("wish".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new WishScreen(payload.extraId()));
                } else if ("character".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new CharacterMenuScreen());
                } else if ("artifact_shaper".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(CharacterMenuScreen.openArtifactShaper(payload.extraId()));
                } else if ("cook".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new CookingBookScreen(null));
                } else if ("guide".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new com.genshincraft.client.screen.InstructionsScreen(null));
                } else if ("archive".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new com.genshincraft.client.screen.ArchiveScreen(null));
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.BloomFlashPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.addBloomFlash(
                    payload.x(), payload.y(), payload.z(), payload.rgbColor(), payload.radius()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SkillVfxPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                if (payload.kind() == GenshinNetworking.SkillVfxPayload.BARBARA_NA_SPLASH) {
                    ClientGenshinState.syncComboStepFromServer(payload.variant());
                }
                ClientGenshinState.addSkillVfx(
                        payload.kind(), payload.x(), payload.y(), payload.z(),
                        payload.yawRad(), payload.pitchRad(), payload.radius(),
                        payload.durationSec(), payload.rgbColor(), payload.variant());
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.ShowcaseBannerPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.showcaseBanner = payload.active() ? payload : null;
                if (payload.active()) {
                    ctx.client().options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.AbyssalMoonPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.abyssalMoonActive = payload.active());
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncInventoryPagePayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.inventoryCurrentPage = Math.max(0, payload.currentPage());
                ClientGenshinState.inventoryTotalPages = Math.max(1, payload.totalPages());
                ClientGenshinState.backgroundPageMora = Math.max(0L, payload.backgroundMora());
                ClientGenshinState.backgroundPageCopperIngots = Math.max(0, payload.backgroundCopperIngots());
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (com.genshincraft.world.ReactionShowcaseDirector.isAutoShowcaseEnabled()) {
                // Auto-create & join a fresh Superflat Creative world as soon as TitleScreen appears!
                if (!autoShowcaseWorldCreated && client.level == null
                        && client.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
                    autoShowcaseWorldCreated = true;
                    String worldDir = "ReactionShowcase_" + System.currentTimeMillis();
                    var levelSettings = new net.minecraft.world.level.LevelSettings(
                            "Reaction Showcase",
                            net.minecraft.world.level.GameType.CREATIVE,
                            new net.minecraft.world.level.LevelSettings.DifficultySettings(
                                    net.minecraft.world.Difficulty.NORMAL, false, false),
                            true,
                            net.minecraft.world.level.WorldDataConfiguration.DEFAULT
                    );
                    var worldOpts = new net.minecraft.world.level.levelgen.WorldOptions(123456L, false, false);
                    client.createWorldOpenFlows().createFreshLevel(
                            worldDir,
                            levelSettings,
                            worldOpts,
                            registries -> registries.lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                                    .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT)
                                    .value()
                                    .createWorldDimensions(),
                            null
                    );
                    return;
                }
                // Cleanly close client shortly after showcase_done.flag is written!
                if (autoShowcaseWorldCreated && java.nio.file.Files.exists(java.nio.file.Path.of("showcase_done.flag"))) {
                    if (autoShowcaseExitDelayTicks < 0) autoShowcaseExitDelayTicks = 25;
                    else if (--autoShowcaseExitDelayTicks == 0) {
                        client.stop();
                        return;
                    }
                }
            }
            if (client.player == null || client.getConnection() == null) return;
            if (client.level != null && !client.level.dimension().equals(lastClientDimension)) {
                lastClientDimension = client.level.dimension();
                ClientGenshinState.ABYSSAL_PORTALS.clear();
            }
            GitUpdateChecker.tickClient(client);

            // Smoothly decrement synced client-side persistent VFX & burst lock timers every tick
            if (ClientGenshinState.playerData != null) {
                var pd = ClientGenshinState.playerData;
                if (pd.burstAnimTicks > 0) pd.burstAnimTicks--;
                if (pd.barbaraLoopTicks > 0) pd.barbaraLoopTicks--;
                if (pd.nilouWaterRingTicks > 0) pd.nilouWaterRingTicks--;
                if (pd.laumaSanctuaryTicks > 0) pd.laumaSanctuaryTicks--;
                if (pd.nahidaShrineTicks > 0) pd.nahidaShrineTicks--;
                if (pd.laumaPaleHymnTicks > 0) {
                    pd.laumaPaleHymnTicks--;
                    if (pd.laumaPaleHymnTicks == 0) pd.laumaPaleHymnStacks = 0;
                }
                if (pd.zibaiPhaseTicks > 0) {
                    pd.zibaiPhaseTicks--;
                    pd.zibaiRadiance = Math.min(100f, pd.zibaiRadiance + 0.5f);
                    if (pd.zibaiPhaseTicks == 0) pd.zibaiRadiance = 0f;
                }
                if (pd.columbinaRippleTicks > 0) pd.columbinaRippleTicks--;
                if (pd.columbinaDomainTicks > 0) pd.columbinaDomainTicks--;
                if (pd.ineffaBirgittaTicks > 0) pd.ineffaBirgittaTicks--;
                if (pd.moondriftTicks > 0) pd.moondriftTicks--;
                if (pd.thundercloudTicks > 0) pd.thundercloudTicks--;
                if (pd.anemoTornadoTicks > 0) {
                    pd.anemoTornadoTicks--;
                    if (Math.abs(pd.anemoTornadoDirX) > 1e-4 || Math.abs(pd.anemoTornadoDirZ) > 1e-4) {
                        double nextX = pd.anemoTornadoX + pd.anemoTornadoDirX * com.genshincraft.data.PlayerGenshinData.ANEMO_TORNADO_SPEED;
                        double nextZ = pd.anemoTornadoZ + pd.anemoTornadoDirZ * com.genshincraft.data.PlayerGenshinData.ANEMO_TORNADO_SPEED;
                        if (client.level != null && com.genshincraft.character.AbilityExecutor.isAnemoTornadoObstacle(
                                client.level, nextX, pd.anemoTornadoY, nextZ, pd.anemoTornadoDirX, pd.anemoTornadoDirZ)) {
                            pd.anemoTornadoDirX = 0.0;
                            pd.anemoTornadoDirZ = 0.0;
                        } else {
                            pd.anemoTornadoX = nextX;
                            pd.anemoTornadoZ = nextZ;
                        }
                    }
                }
                if (pd.amberRainTicks > 0) pd.amberRainTicks--;
                if (pd.kaeyaBurstTicks > 0) {
                    pd.kaeyaBurstTicks--;
                    pd.kaeyaBurstAgeTicks++;
                }
                if (pd.dionaBurstTicks > 0) pd.dionaBurstTicks--;
                if (pd.polestarFieldTicks > 0) pd.polestarFieldTicks--;
                if (pd.chongyunFieldTicks > 0) pd.chongyunFieldTicks--;
                if (pd.candaceInfusionTicks > 0) pd.candaceInfusionTicks--;
                if (pd.electroMcBurstTicks > 0) pd.electroMcBurstTicks--;
                if (pd.pyroMcRingTicks > 0) pd.pyroMcRingTicks--;
                if (pd.fischlOzBirdTicks > 0) pd.fischlOzBirdTicks--;
                if (pd.noelleBurstTicks > 0) pd.noelleBurstTicks--;
                if (pd.noelleSpinTicks > 0) pd.noelleSpinTicks--;
                if (pd.razorWolfBurstTicks > 0) pd.razorWolfBurstTicks--;
                if (pd.eulaLightfallTicks > 0) pd.eulaLightfallTicks--;
                if (pd.xianglingPyronadoTicks > 0) pd.xianglingPyronadoTicks--;
                if (pd.xingqiuSkillSwordTicks > 0) pd.xingqiuSkillSwordTicks--;
                if (pd.xingqiuRaincutterTicks > 0) pd.xingqiuRaincutterTicks--;
                if (pd.yunjinFlagTicks > 0) pd.yunjinFlagTicks--;
                if (pd.yunjinHoldFlagTicks > 0) pd.yunjinHoldFlagTicks--;
                if (pd.qiqiHeraldTicks > 0) pd.qiqiHeraldTicks--;
                if (pd.qiqiHeraldSpinTicks > 0) pd.qiqiHeraldSpinTicks--;
                if (pd.lisaHoldAtmosphereTicks > 0) pd.lisaHoldAtmosphereTicks--;
                if (pd.keqingUltDarkSkyTicks > 0) pd.keqingUltDarkSkyTicks--;
                if (pd.beidouBurstTicks > 0) pd.beidouBurstTicks--;
                if (pd.ningguangPassThroughBuffTicks > 0) pd.ningguangPassThroughBuffTicks--;
                if (pd.yelanDiceTicks > 0) pd.yelanDiceTicks--;
                if (pd.yelanLifelineTicks > 0) pd.yelanLifelineTicks--;
                if (pd.sayuRollTicks > 0) pd.sayuRollTicks--;
                if (pd.saraWingsTicks > 0) pd.saraWingsTicks--;
                if (pd.gorouQMovingTicks > 0) pd.gorouQMovingTicks--;
                if (pd.kukiRingTicks > 0) pd.kukiRingTicks--;
                if (pd.kukiRingPulseTicks > 0) pd.kukiRingPulseTicks--;
                if (pd.kiraraCatboxTicks > 0) pd.kiraraCatboxTicks--;
                if (pd.ayakaSprintInvisTicks > 0) pd.ayakaSprintInvisTicks--;
                if (pd.monaSprintInvisTicks > 0) pd.monaSprintInvisTicks--;
                if (pd.mizukiFloatTicks > 0) pd.mizukiFloatTicks--;
                if (pd.candaceHoldShieldTicks > 0) pd.candaceHoldShieldTicks--;
                if (pd.cynoEndseerTicks > 0) pd.cynoEndseerTicks--;
                if (pd.dehyaFlurryTicks > 0) pd.dehyaFlurryTicks--;
                if (pd.lynetteShadowTicks > 0) pd.lynetteShadowTicks--;
                if (pd.freminetPersTicks > 0) pd.freminetPersTicks--;
                if (pd.lyneyHatCrawlTicks > 0) pd.lyneyHatCrawlTicks--;
                if (pd.neuvBeamTicks > 0) pd.neuvBeamTicks--;
                if (pd.kachinaMountedTicks > 0) pd.kachinaMountedTicks--;
                if (pd.mualaniSurfTicks > 0) pd.mualaniSurfTicks--;
                if (pd.chascaFlightTicks > 0) pd.chascaFlightTicks--;
                if (pd.ifaFlightTicks > 0) pd.ifaFlightTicks--;
                if (pd.mavuikaBikeTicks > 0) pd.mavuikaBikeTicks--;
                if (pd.mavuikaSunringTicks > 0) pd.mavuikaSunringTicks--;
                if (pd.varesaPlungeReadyTicks > 0) pd.varesaPlungeReadyTicks--;
                if (pd.varesaEnhancedPlungeTicks > 0) pd.varesaEnhancedPlungeTicks--;
                if (pd.flinsMiniBurstReadyTicks > 0) pd.flinsMiniBurstReadyTicks--;
                if (pd.anastasyaModeTicks > 0) pd.anastasyaModeTicks--;
                if (pd.sandroneMechTicks > 0) pd.sandroneMechTicks--;
                if (pd.vesnaFlightTicks > 0) pd.vesnaFlightTicks--;
                if (pd.columbinaHaloTicks > 0) pd.columbinaHaloTicks--;
                if (pd.durinFormWindowTicks > 0) pd.durinFormWindowTicks--;
                if (pd.bowFastChargeTicks > 0) {
                    pd.bowFastChargeTicks--;
                    if (pd.bowFastChargeTicks == 0) {
                        pd.bowFastChargeCharges = 0;
                        pd.bowFastChargeCharId = "";
                    }
                }
                // Wanderer E Creative Flight live Shift (speedup = 2x drain) & Space (ascend = 4x drain) sync!
                if (pd.wandererFlyingActive) {
                    boolean shiftBoost = client.gui.screen() == null && client.options.keySprint.isDown();
                    boolean spaceUp = client.gui.screen() == null && client.options.keyJump.isDown();
                    if (!client.player.isSpectator()) {
                        client.player.getAbilities().setFlyingSpeed(
                                com.genshincraft.character.WorldSenseRules.computeWandererFlySpeed(shiftBoost));
                    }
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                            GenshinNetworking.CastAbilityPayload.WANDERER_FLIGHT_INPUT,
                            shiftBoost ? 1.0f : 0.0f, spaceUp ? 1.0f : 0.0f));
                }
            }
            com.genshincraft.client.hud.WorldSenseOverlay.tickScan(client);

            int sel = client.player.getInventory().getSelectedSlot();
            if (sel != lastSelectedHotbarSlot) {
                lastSelectedHotbarSlot = sel;
                attackHoldTicks = 0;
                if (ClientGenshinState.activeHoldAttackChannel) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED_RELEASE));
                }
                if (ClientGenshinState.sprintHoldTicks >= 4) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SPRINT_RELEASE));
                }
                ClientGenshinState.clearHoldAndSprintState();
                if (sel >= 0 && sel < 4 && ClientGenshinState.playerData != null
                        && sel != ClientGenshinState.playerData.activePartyIndex) {
                    ClientGenshinState.suppressHealthShake(650L);
                    ClientPlayNetworking.send(new GenshinNetworking.SwitchPartyPayload(sel));
                }
            }

            if (client.gui.screen() == null) {
                boolean playerIncapacitated = ClientGenshinState.isEntityFrozen(client.player.getId())
                        || ClientGenshinState.isEntityStunned(client.player.getId());
                if (playerIncapacitated) {
                    while (KEY_SKILL.consumeClick()) {}
                    while (KEY_BURST.consumeClick()) {}
                    if (ClientGenshinState.skillHoldActive) ClientGenshinState.clearSkillHoldState();
                    if (ClientGenshinState.activeHoldAttackChannel) {
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED_RELEASE));
                        ClientGenshinState.activeHoldAttackChannel = false;
                    }
                    ClientGenshinState.bowChargeActive = false;
                    ClientGenshinState.bowChargeTicks = 0;
                    ClientGenshinState.bowChargeReadySoundPlayed = false;
                    attackHoldTicks = 0;
                    return;
                }
                CharacterInstance activeCi = ClientGenshinState.playerData != null
                        ? ClientGenshinState.playerData.getActiveCharacter() : null;
                String activeId = activeCi != null ? activeCi.characterId : "";
                boolean hasHold = SkillKitRules.hasDistinctHoldSkill(activeId);

                if (!hasHold) {
                    if (ClientGenshinState.skillHoldActive) ClientGenshinState.clearSkillHoldState();
                    boolean skillDownNow = KEY_SKILL.isDown();
                    boolean clicked = false;
                    while (KEY_SKILL.consumeClick()) clicked = true;
                    // Rising-edge guard prevents holding [R] from repeatedly firing tap-only skills (like Durin E!)
                    if ((clicked || skillDownNow) && !wasTapSkillDown) {
                        ClientGenshinState.triggerSkillAnim();
                        if ("yae_miko".equals(activeId)) {
                            // Yae Miko E dashes in live WASD movement direction!
                            float fwd = (client.options.keyUp.isDown() ? 1.0f : 0.0f) - (client.options.keyDown.isDown() ? 1.0f : 0.0f);
                            float left = (client.options.keyLeft.isDown() ? 1.0f : 0.0f) - (client.options.keyRight.isDown() ? 1.0f : 0.0f);
                            float dirX = 0.0f, dirZ = 0.0f;
                            if (fwd != 0.0f || left != 0.0f) {
                                double yawRad = Math.toRadians(client.player.getYRot());
                                double wx = left * Math.cos(yawRad) - fwd * Math.sin(yawRad);
                                double wz = fwd * Math.cos(yawRad) + left * Math.sin(yawRad);
                                double len = Math.hypot(wx, wz);
                                if (len > 1e-4) {
                                    dirX = (float) (wx / len);
                                    dirZ = (float) (wz / len);
                                }
                            }
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                    GenshinNetworking.CastAbilityPayload.YAE_DASH_SKILL, dirX, dirZ));
                        } else {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
                        }
                    }
                    wasTapSkillDown = skillDownNow;
                } else {
                    wasTapSkillDown = false;
                    while (KEY_SKILL.consumeClick()) {}
                    if (KEY_SKILL.isDown()) {
                        ClientGenshinState.skillHoldActive = true;
                        ClientGenshinState.skillHoldTicks++;
                        if (SkillKitRules.isImmortalCounterHoldSkill(activeId)
                                && (ClientGenshinState.skillHoldTicks == 1 || ClientGenshinState.skillHoldTicks % 2 == 0)) {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                    GenshinNetworking.CastAbilityPayload.SKILL_HOLD_GUARD));
                        }
                        if (SkillKitRules.isChanneledHoldSkill(activeId)
                                && ClientGenshinState.skillHoldTicks >= SkillKitRules.HOLD_THRESHOLD_TICKS) {
                            boolean skillOnCd = activeCi != null && (SkillKitRules.maxSkillCharges(activeId, activeCi.constellation) > 1
                                    ? activeCi.skillCharges <= 0 : activeCi.skillCooldownTicks > 0);
                            if (!skillOnCd) {
                                int heldAfter = ClientGenshinState.skillHoldTicks - SkillKitRules.HOLD_THRESHOLD_TICKS;
                                int tickStep = "traveler_hydro".equals(activeId)
                                        ? SkillKitRules.HYDRO_MC_DEWDROP_INTERVAL_TICKS : 5;
                                if (heldAfter % tickStep == 0) {
                                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                            GenshinNetworking.CastAbilityPayload.SKILL_HOLD_TICK));
                                }
                            }
                            if (ClientGenshinState.skillHoldTicks >= SkillKitRules.maxChanneledHoldTicks(activeId)) {
                                ClientGenshinState.triggerSkillAnim();
                                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                        GenshinNetworking.CastAbilityPayload.SKILL_HOLD, 1.0f, 0.0f));
                                ClientGenshinState.clearSkillHoldState();
                            }
                        }
                        if (SkillKitRules.isViewfinderHoldSkill(activeId)
                                && ClientGenshinState.skillHoldTicks >= SkillKitRules.HOLD_THRESHOLD_TICKS) {
                            ClientGenshinState.viewfinderActive = true;
                            ClientGenshinState.viewfinderCharId = activeId;
                            int maxLock = SkillKitRules.viewfinderMaxTargets(activeId);
                            double range = SkillKitRules.viewfinderRange(activeId);
                            if (client.level != null && ClientGenshinState.viewfinderLockedIds.size() < maxLock) {
                                Vec3 eye = client.player.getEyePosition();
                                Vec3 look = client.player.getLookAngle();
                                for (LivingEntity mob : client.level.getEntitiesOfClass(LivingEntity.class,
                                        client.player.getBoundingBox().inflate(range),
                                        e -> e.isAlive() && e != client.player && !e.isSpectator()
                                                && !com.genshincraft.element.ElementalCombatEngine.isProtectedTamedDog(e))) {
                                    if (ClientGenshinState.viewfinderLockedIds.size() >= maxLock) break;
                                    if (ClientGenshinState.viewfinderLockedIds.contains(mob.getId())) continue;
                                    Vec3 toMob = mob.position().add(0, mob.getBbHeight() * 0.55, 0).subtract(eye);
                                    double dist = toMob.length();
                                    if (dist <= range && (dist < 2.2 || toMob.normalize().dot(look) >= 0.80)) {
                                        ClientGenshinState.viewfinderLockedIds.add(mob.getId());
                                        GenshinClientSounds.playUi(GenshinSounds.COMBAT_VIEWFINDER_LOCK, 0.78f,
                                                1.0f + ClientGenshinState.viewfinderLockedIds.size() * 0.05f);
                                    }
                                }
                            }
                            if (ClientGenshinState.skillHoldTicks >= 100) {
                                ClientGenshinState.triggerSkillAnim();
                                ClientPlayNetworking.send(new GenshinNetworking.ViewfinderSkillPayload(
                                        new ArrayList<>(ClientGenshinState.viewfinderLockedIds)));
                                ClientGenshinState.clearSkillHoldState();
                            }
                        }
                    } else if (ClientGenshinState.skillHoldActive) {
                        int heldTicks = ClientGenshinState.skillHoldTicks;
                        ClientGenshinState.triggerSkillAnim();
                        if (heldTicks < SkillKitRules.HOLD_THRESHOLD_TICKS) {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
                        } else if (ClientGenshinState.viewfinderActive) {
                            ClientPlayNetworking.send(new GenshinNetworking.ViewfinderSkillPayload(
                                    new ArrayList<>(ClientGenshinState.viewfinderLockedIds)));
                        } else {
                            float holdRatio = SkillKitRules.isVariableHoldThrowSkill(activeId)
                                    ? SkillKitRules.computeHoldThrowRatio(heldTicks) : 1.0f;
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                    GenshinNetworking.CastAbilityPayload.SKILL_HOLD, holdRatio, 0.0f));
                        }
                        ClientGenshinState.clearSkillHoldState();
                    }
                }

                boolean hasHoldBurst = SkillKitRules.hasDistinctHoldBurst(activeId);
                boolean instantMiniBurst = activeCi != null && ClientGenshinState.playerData != null
                        && (("varesa".equals(activeId) && ClientGenshinState.playerData.varesaPlungeReadyTicks > 0)
                            || ("flins".equals(activeId) && ClientGenshinState.playerData.flinsMiniBurstReadyTicks > 0))
                        && activeCi.currentEnergy >= 30.0f
                        && activeCi.currentEnergy < activeCi.def().burstEnergyCost();
                if (!hasHoldBurst || instantMiniBurst) {
                    ClientGenshinState.burstHoldActive = false;
                    ClientGenshinState.burstHoldTicks = 0;
                    boolean burstDownNow = KEY_BURST.isDown();
                    boolean bClicked = false;
                    while (KEY_BURST.consumeClick()) bClicked = true;
                    if ((bClicked || burstDownNow) && !wasTapBurstDown) {
                        ClientGenshinState.triggerBurstAnim();
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
                    }
                    wasTapBurstDown = burstDownNow;
                } else {
                    wasTapBurstDown = false;
                    while (KEY_BURST.consumeClick()) {}
                    if (KEY_BURST.isDown()) {
                        ClientGenshinState.burstHoldActive = true;
                        ClientGenshinState.burstHoldTicks++;
                        if (ClientGenshinState.burstHoldTicks == 9) {
                            ClientGenshinState.triggerBurstAnim();
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST_HOLD));
                            ClientGenshinState.burstHoldActive = false;
                            ClientGenshinState.burstHoldTicks = 0;
                        }
                    } else if (ClientGenshinState.burstHoldActive) {
                        ClientGenshinState.triggerBurstAnim();
                        boolean heldB = ClientGenshinState.burstHoldTicks >= 8;
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                heldB ? GenshinNetworking.CastAbilityPayload.BURST_HOLD : GenshinNetworking.CastAbilityPayload.BURST));
                        ClientGenshinState.burstHoldActive = false;
                        ClientGenshinState.burstHoldTicks = 0;
                    }
                }
            } else if (ClientGenshinState.skillHoldActive || ClientGenshinState.burstHoldActive) {
                ClientGenshinState.clearSkillHoldState();
                ClientGenshinState.burstHoldActive = false;
                ClientGenshinState.burstHoldTicks = 0;
                wasTapSkillDown = false;
                wasTapBurstDown = false;
            } else {
                wasTapSkillDown = false;
                wasTapBurstDown = false;
            }
            while (KEY_CHAR_MENU.consumeClick()) {
                client.gui.setScreen(new CharacterMenuScreen());
            }
            while (KEY_WISH_MENU.consumeClick()) {
                client.gui.setScreen(new WishScreen(""));
            }
            while (KEY_BAG_INVENTORY.consumeClick()) {
                client.gui.setScreen(new InventoryScreen(client.player));
            }

            ItemStack held = client.player.getMainHandItem();
            boolean inCombatSlot = sel >= 0 && sel < 4 && held.getItem() instanceof CharacterSlotItem;
            boolean shieldItemBlocking = HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(client.player);
            boolean attackHeld = inCombatSlot && !shieldItemBlocking && client.gui.screen() == null && client.options.keyAttack.isDown();
            CharacterInstance curChar = ClientGenshinState.playerData != null
                    ? ClientGenshinState.playerData.getActiveCharacter() : null;
            String curCharId = curChar != null ? curChar.characterId : "";
            var curPd = ClientGenshinState.playerData;
            boolean isNeuvHold = "neuvillette".equals(curCharId);
            boolean isChascaAirHold = "chasca".equals(curCharId) && curPd != null && curPd.chascaFlightTicks > 0;
            boolean isKachinaMounted = "kachina".equals(curCharId) && curPd != null && curPd.kachinaMountedTicks > 0;
            boolean isAyatoAutoSlash = "ayato".equals(curCharId) && curChar != null && curChar.infusionTicks > 0;
            boolean continuousHoldAttack = HoldAttackAndSprintRules.isContinuousHoldAttack(curCharId) && !isNeuvHold;
            boolean usesBowCharge = HoldAttackAndSprintRules.usesBowHoldCharge(curChar) && !isChascaAirHold;
            boolean usesCatalystHold = curChar != null
                    && curChar.def().weaponType() == com.genshincraft.character.WeaponType.CATALYST
                    && !continuousHoldAttack && !isNeuvHold;

            if (attackHeld) {
                attackHoldTicks++;
                if (attackHoldTicks == 1) {
                    boolean inGenshinFlight = curPd != null && curPd.isInGenshinFlight();
                    boolean airbornePlunge = !inGenshinFlight
                            && HoldAttackAndSprintRules.hasPlungeMinHeightClearance(client.level, client.player);
                    if (airbornePlunge) {
                        plungedThisPress = true;
                        ClientGenshinState.bowChargeActive = false;
                        ClientGenshinState.bowChargeTicks = 0;
                        ClientGenshinState.triggerAttackAnim(true);
                        client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                        Vec3 curV = client.player.getDeltaMovement();
                        Vec3 lookV = client.player.getLookAngle();
                        client.player.setDeltaMovement(lookV.x * 0.18, Math.min(curV.y, -1.15), lookV.z * 0.18);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.PLUNGE));
                    } else if (usesBowCharge) {
                        // Vanilla-bow-style hold-to-charge: wait for release (quick tap = Normal shot; full hold = Charged shot!)
                        plungedThisPress = false;
                        var profile = HoldAttackAndSprintRules.computeBowChargeProfile(ClientGenshinState.playerData, curChar);
                        ClientGenshinState.bowChargeActive = true;
                        ClientGenshinState.bowChargeTicks = 1;
                        ClientGenshinState.bowChargeRequiredTicks = profile.chargeTicks();
                        ClientGenshinState.bowChargeSpeedupLabel = profile.speedupLabel();
                        ClientGenshinState.bowChargeReadySoundPlayed = false;
                        ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                    } else if (usesCatalystHold) {
                        // Authentic Genshin Catalyst Hold Attack: Hold -> delay (8 ticks) -> Charged Attack -> short CD (12 ticks) -> Charged Attack!
                        // Releasing early (< 8 ticks) fires a crisp Normal Attack on release!
                        plungedThisPress = false;
                        ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                    } else {
                        plungedThisPress = false;
                        ClientGenshinState.triggerAttackAnim(false);
                        client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NORMAL));
                    }
                } else if (!plungedThisPress && usesBowCharge) {
                    var profile = HoldAttackAndSprintRules.computeBowChargeProfile(ClientGenshinState.playerData, curChar);
                    ClientGenshinState.bowChargeActive = true;
                    ClientGenshinState.bowChargeTicks = attackHoldTicks;
                    ClientGenshinState.bowChargeRequiredTicks = profile.chargeTicks();
                    ClientGenshinState.bowChargeSpeedupLabel = profile.speedupLabel();
                    ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                    if (attackHoldTicks == 4) {
                        GenshinClientSounds.playUi(SoundEvents.CROSSBOW_LOADING_START.value(), 0.35f, 1.25f);
                    }
                    if (attackHoldTicks >= ClientGenshinState.bowChargeRequiredTicks && !ClientGenshinState.bowChargeReadySoundPlayed) {
                        ClientGenshinState.bowChargeReadySoundPlayed = true;
                        GenshinClientSounds.playUi(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.42f, 1.55f);
                    }
                } else if (!plungedThisPress && usesCatalystHold) {
                    ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                    int cDelay = HoldAttackAndSprintRules.CATALYST_HOLD_CHARGE_TICKS;
                    int cRepeat = HoldAttackAndSprintRules.CATALYST_HOLD_REPEAT_TICKS;
                    if (attackHoldTicks == cDelay || (attackHoldTicks > cDelay && (attackHoldTicks - cDelay) % cRepeat == 0)) {
                        ClientGenshinState.triggerAttackAnim(true);
                        client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED));
                    }
                } else if (!plungedThisPress && isNeuvHold) {
                    // Authentic Neuvillette 4.0s Charge Bar (absorbs Sourcewater Droplets for -1.0s each) -> 3.0s Thick Hydro Beam!
                    if (attackHoldTicks >= 4) {
                        ClientGenshinState.activeHoldAttackChannel = true;
                        ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                        if (attackHoldTicks == 4 || (attackHoldTicks - 4) % 4 == 0) {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NEUVILLETTE_CHARGE_TICK));
                        }
                    }
                } else if (!plungedThisPress && isChascaAirHold) {
                    // Authentic Chasca Shadow Hunt: progressively loads 6 team-element Shadowhunt Shells -> fires 3+3 on release!
                    if (attackHoldTicks >= 4) {
                        ClientGenshinState.activeHoldAttackChannel = true;
                        ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                        if (attackHoldTicks == 4 || (attackHoldTicks - 4) % 5 == 0) {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHASCA_CHARGE_TICK));
                        }
                    }
                } else if (!plungedThisPress && isKachinaMounted) {
                    // Kachina mounted on Turbo Twirly: periodic Geo bounce-plunge while holding LMB!
                    if (attackHoldTicks >= 4 && (attackHoldTicks == 4 || (attackHoldTicks - 4) % 12 == 0)) {
                        ClientGenshinState.triggerAttackAnim(true);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.KACHINA_BOUNCE_TICK));
                    }
                } else if (!plungedThisPress && isAyatoAutoSlash) {
                    // Ayato E: holding LMB automatically performs continuous Shunsuiken slashes!
                    if (attackHoldTicks >= 5 && (attackHoldTicks - 5) % 5 == 0) {
                        ClientGenshinState.triggerAttackAnim(false);
                        client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NORMAL));
                    }
                } else if (!plungedThisPress && continuousHoldAttack) {
                    // Snappy 5-tick (0.25s) hold threshold matching Genshin Charged Attack cadence!
                    if (attackHoldTicks >= 5) {
                        ClientGenshinState.activeHoldAttackChannel = true;
                        ClientGenshinState.lastWeaponDrawnMs = System.currentTimeMillis();
                        if (attackHoldTicks == 5 || (attackHoldTicks - 5) % 4 == 0) {
                            if (HoldAttackAndSprintRules.holdAttackStyle(curCharId) == HoldAttackAndSprintRules.HoldAttackStyle.CLAYMORE_SPIN) {
                                ClientGenshinState.triggerAttackAnim(true);
                                client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                            }
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED_HOLD_TICK));
                        }
                    }
                } else if (!plungedThisPress && (attackHoldTicks == 5 || (attackHoldTicks > 5 && (attackHoldTicks - 5) % 9 == 0))) {
                    ClientGenshinState.triggerAttackAnim(true);
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED));
                }
            } else {
                if (isChascaAirHold && !shieldItemBlocking && ClientGenshinState.activeHoldAttackChannel && curPd != null && curPd.chascaBulletsLoaded > 0) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHASCA_FIRE_VOLLEY));
                }
                if (usesCatalystHold && !shieldItemBlocking && !plungedThisPress && attackHoldTicks > 0
                        && attackHoldTicks < HoldAttackAndSprintRules.CATALYST_HOLD_CHARGE_TICKS
                        && inCombatSlot && client.gui.screen() == null) {
                    ClientGenshinState.triggerAttackAnim(false);
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NORMAL));
                }
                if (ClientGenshinState.bowChargeActive && !shieldItemBlocking && !plungedThisPress && inCombatSlot && client.gui.screen() == null) {
                    boolean fullyCharged = ClientGenshinState.bowChargeTicks >= ClientGenshinState.bowChargeRequiredTicks;
                    ClientGenshinState.triggerAttackAnim(fullyCharged);
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                            fullyCharged ? GenshinNetworking.CastAbilityPayload.CHARGED : GenshinNetworking.CastAbilityPayload.NORMAL));
                }
                ClientGenshinState.bowChargeActive = false;
                ClientGenshinState.bowChargeTicks = 0;
                ClientGenshinState.bowChargeSpeedupLabel = "";
                ClientGenshinState.bowChargeReadySoundPlayed = false;
                if (ClientGenshinState.activeHoldAttackChannel) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED_RELEASE));
                    ClientGenshinState.activeHoldAttackChannel = false;
                }
                attackHoldTicks = 0;
                plungedThisPress = false;
            }

            // Genshin Controls: Left Shift = instant Dash (rising edge) -> seamless Sprint while held (Left Ctrl = Crouch)!
            boolean shiftDashDown = client.gui.screen() == null
                    && client.options.keySprint.isDown()
                    && !client.player.isSpectator()
                    && !client.player.isPassenger();
            boolean canWalkOnWaterNow = HoldAttackAndSprintRules.canPlayerWalkOnWater(client.player);
            boolean canForceSprintNow = HoldAttackAndSprintRules.canClientForceSprint(
                    client.player.isCrouching(),
                    client.player.isUsingItem(),
                    client.options.keyUp.isDown(),
                    client.player.getFoodData().getFoodLevel() > 6 || client.player.getAbilities().mayfly,
                    client.player.isInWater(),
                    client.player.isUnderWater(),
                    client.player.isSwimming(),
                    canWalkOnWaterNow
            );
            boolean onWaterSurfaceNoWalk = client.player.isInWater()
                    && !client.player.isUnderWater()
                    && !client.player.isSwimming()
                    && !canWalkOnWaterNow;
            boolean mizukiCanFloatDash = curPd != null && "mizuki".equals(curCharId) && curPd.mizukiFloatTicks > 0;
            if (shiftDashDown && !wasShiftDashDown
                    && (client.player.onGround() || client.player.isInWater() || mizukiCanFloatDash)
                    && !ClientGenshinState.isEntityFrozen(client.player.getId())
                    && !ClientGenshinState.isEntityStunned(client.player.getId())) {
                // Authentic Genshin Dash: launches in active WASD movement direction (or forward if standing still!)
                float fwd = (client.options.keyUp.isDown() ? 1.0f : 0.0f) - (client.options.keyDown.isDown() ? 1.0f : 0.0f);
                float left = (client.options.keyLeft.isDown() ? 1.0f : 0.0f) - (client.options.keyRight.isDown() ? 1.0f : 0.0f);
                float dirX = 0.0f, dirZ = 0.0f;
                if (fwd != 0.0f || left != 0.0f) {
                    double yawRad = Math.toRadians(client.player.getYRot());
                    double sin = Math.sin(yawRad);
                    double cos = Math.cos(yawRad);
                    // Matches vanilla Entity.getInputVector: x = left*cos - fwd*sin, z = fwd*cos + left*sin
                    double wx = left * cos - fwd * sin;
                    double wz = fwd * cos + left * sin;
                    double len = Math.hypot(wx, wz);
                    if (len > 1e-4) {
                        dirX = (float) (wx / len);
                        dirZ = (float) (wz / len);
                    }
                }
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                        GenshinNetworking.CastAbilityPayload.DASH, dirX, dirZ));
                if (canForceSprintNow && (fwd > 0.0f || (fwd == 0.0f && left == 0.0f))) {
                    client.player.setSprinting(true);
                }
            }
            wasShiftDashDown = shiftDashDown;

            boolean runHeld = (shiftDashDown && !onWaterSurfaceNoWalk)
                    || (client.gui.screen() == null && client.player.isSprinting()
                        && !client.player.isSpectator() && !client.player.isPassenger());
            if (runHeld) {
                if (shiftDashDown && canForceSprintNow) {
                    client.player.setSprinting(true);
                }
                ClientGenshinState.sprintHoldTicks++;
                ClientGenshinState.activeAlternateSprint = HoldAttackAndSprintRules.hasAlternateSprint(curCharId);
                if (ClientGenshinState.sprintHoldTicks == 1 || ClientGenshinState.sprintHoldTicks % 4 == 0) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SPRINT_TICK));
                }
            } else if (ClientGenshinState.sprintHoldTicks > 0) {
                if (ClientGenshinState.sprintHoldTicks >= 4) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SPRINT_RELEASE));
                }
                ClientGenshinState.sprintHoldTicks = 0;
                ClientGenshinState.activeAlternateSprint = false;
            }

            // Vesna Shift short-duration Creative Flight sync!
            if ("vesna".equals(curCharId) && curPd != null && (shiftDashDown || curPd.vesnaFlightTicks > 0)) {
                boolean spaceUp = client.gui.screen() == null && client.options.keyJump.isDown();
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                        GenshinNetworking.CastAbilityPayload.VESNA_FLIGHT_INPUT,
                        shiftDashDown ? 1.0f : 0.0f, spaceUp ? 1.0f : 0.0f));
            }

            // Authentic 1x Mid-Air Double Jump (Lauma, Ororon, Citlali, Mavuika Flamestrider)
            // + Sayu Roll Jump-Cancel + Kirara Catbox Jump Meow + Mavuika Flamestrider Hold-Space Temp Flight
            // + Fontaine / Kokomi / Vodyanitsa Dolphin High Jump out of water!
            if (waterLeapCooldownTicks > 0) waterLeapCooldownTicks--;
            boolean jumpDown = client.gui.screen() == null && client.options.keyJump.isDown();
            if (jumpDown && !wasJumpDown && curPd != null) {
                if (curPd.sayuRollTicks > 0) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SAYU_CANCEL_ROLL));
                }
                if (curPd.kiraraCatboxTicks > 0) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.KIRARA_CATBOX_JUMP));
                }
            }
            if ("mavuika".equals(curCharId) && curPd != null && curPd.mavuikaBikeTicks > 0
                    && jumpDown && !client.player.onGround() && usedMidAirDoubleJump) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                        GenshinNetworking.CastAbilityPayload.MAVUIKA_BIKE_FLIGHT, 1.0f, 0.0f));
            }
            boolean inWater = client.player.isInWater() || client.player.isUnderWater();
            if (inWater && jumpDown && !client.player.isSpectator() && !client.player.isPassenger()
                    && waterLeapCooldownTicks == 0
                    && !ClientGenshinState.isEntityFrozen(client.player.getId())
                    && !ClientGenshinState.isEntityStunned(client.player.getId())
                    && com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater(curCharId)) {
                boolean nearSurface = !client.player.isUnderWater()
                        || (client.level != null && !client.level.getFluidState(client.player.blockPosition().above()).is(net.minecraft.tags.FluidTags.WATER));
                if (!wasJumpDown || nearSurface) {
                    waterLeapCooldownTicks = 16;
                    Vec3 look = client.player.getLookAngle();
                    Vec3 horiz = new Vec3(look.x, 0.0, look.z);
                    if (horiz.lengthSqr() > 1e-4) horiz = horiz.normalize();
                    client.player.setDeltaMovement(horiz.x * 0.36, 0.96, horiz.z * 0.36);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.WATER_LEAP));
                }
            }
            boolean canDoubleJumpNow = HoldAttackAndSprintRules.hasMidAirDoubleJump(curCharId)
                    && (!"mavuika".equals(curCharId) || (curPd != null && curPd.mavuikaBikeTicks > 0));
            if (client.player.onGround() || inWater) {
                usedMidAirDoubleJump = false;
            } else if (jumpDown && !wasJumpDown && !usedMidAirDoubleJump
                    && !client.player.isSpectator() && !client.player.isPassenger()
                    && canDoubleJumpNow) {
                usedMidAirDoubleJump = true;
                if (client.player.getAbilities().flying) {
                    // Cancel accidental Creative double-tap flight on this single Double-Jump press!
                    client.player.getAbilities().flying = false;
                    client.player.onUpdateAbilities();
                }
                Vec3 look = client.player.getLookAngle();
                Vec3 cur = client.player.getDeltaMovement();
                double vy = "lauma".equals(curCharId) ? 0.72 : 0.84;
                client.player.setDeltaMovement(cur.x + look.x * 0.24, vy, cur.z + look.z * 0.24);
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.DOUBLE_JUMP));
            }
            wasJumpDown = jumpDown;
        });
    }

    public static String getKeyLabel(KeyMapping mapping, String fallback) {
        if (mapping == null) return fallback;
        String raw = mapping.getTranslatedKeyMessage().getString();
        if (raw == null || raw.isBlank()) return fallback;
        return raw.length() <= 4 ? raw.toUpperCase() : raw.substring(0, 4).toUpperCase();
    }
}
