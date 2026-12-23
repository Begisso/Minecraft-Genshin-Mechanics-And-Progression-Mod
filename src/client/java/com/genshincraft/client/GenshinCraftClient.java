package com.genshincraft.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.SkillKitRules;
import com.genshincraft.client.hud.GenshinHudRenderer;
import com.genshincraft.client.hud.WorldOverlayRenderer;
import com.genshincraft.client.render.DendroCoreRenderer;
import com.genshincraft.client.render.OculusEntityRenderer;
import com.genshincraft.client.render.SimpleOrbEntityRenderer;
import com.genshincraft.client.render.TrainingDummyRenderer;
import com.genshincraft.client.screen.CharacterMenuScreen;
import com.genshincraft.client.screen.CookingBookScreen;
import com.genshincraft.client.screen.StatueOfSevenScreen;
import com.genshincraft.client.screen.WishScreen;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
    private boolean plungedThisPress = false;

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

        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.DENDRO_CORE,
                DendroCoreRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.CRYSTALLIZE_SHARD,
                ctx -> new SimpleOrbEntityRenderer<>(ctx, false));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.OCULUS,
                OculusEntityRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.TRAINING_DUMMY,
                TrainingDummyRenderer::new);

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "genshin_hud"),
                GenshinHudRenderer::render
        );
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldOverlayRenderer::render);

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
        HoldAttackAndSprintRules.clientBurstLockedPredicate = id -> {
            Minecraft mc = Minecraft.getInstance();
            return mc != null && mc.player != null && mc.player.getId() == id && ClientGenshinState.isLocalPlayerBurstLocked();
        };

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGenshinState.reset());

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncPlayerDataPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                int prevActive = ClientGenshinState.playerData != null ? ClientGenshinState.playerData.activePartyIndex : -1;
                int prevBurstAnim = ClientGenshinState.playerData != null ? ClientGenshinState.playerData.burstAnimTicks : 0;
                ClientGenshinState.updatePlayer(payload.data(), payload.activeSlot(),
                        payload.shieldHp(), payload.shieldMaxHp(), payload.shieldEl());
                if (ctx.client().player != null && ClientGenshinState.playerData != null
                        && ClientGenshinState.playerData.burstAnimTicks > prevBurstAnim
                        && ClientGenshinState.playerData.burstAnimTicks >= 20) {
                    CharacterInstance act = ClientGenshinState.playerData.getActiveCharacter();
                    ClientGenshinState.triggerBurstCinematic(
                            ctx.client().player.getYRot(),
                            act != null ? act.characterId : "",
                            act != null ? act.def().element().rgbColor() : 0xFFFFFF,
                            ClientGenshinState.playerData.burstAnimTicks);
                }
                if (ctx.client().player != null && payload.activeSlot() != prevActive
                        && payload.activeSlot() >= 0 && payload.activeSlot() < 4) {
                    int curSel = ctx.client().player.getInventory().getSelectedSlot();
                    if (curSel >= 0 && curSel < 4) {
                        ctx.client().player.getInventory().setSelectedSlot(payload.activeSlot());
                        lastSelectedHotbarSlot = payload.activeSlot();
                    }
                }
                if (ctx.client().gui.screen() instanceof CharacterMenuScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().gui.screen() instanceof WishScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().gui.screen() instanceof StatueOfSevenScreen screen) {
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
                    payload.entityId(), payload.auras(), payload.frozen(), payload.quickened(), payload.burning(), payload.stunned(), payload.seedMarked()));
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
                } else if ("cook".equals(payload.screenName())) {
                    ctx.client().gui.setScreen(new CookingBookScreen(null));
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

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getConnection() == null) return;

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
            }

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
                    ClientPlayNetworking.send(new GenshinNetworking.SwitchPartyPayload(sel));
                }
            }

            if (client.gui.screen() == null) {
                boolean playerIncapacitated = ClientGenshinState.isLocalPlayerBurstLocked()
                        || ClientGenshinState.isEntityFrozen(client.player.getId())
                        || ClientGenshinState.isEntityStunned(client.player.getId());
                if (playerIncapacitated) {
                    while (KEY_SKILL.consumeClick()) {}
                    while (KEY_BURST.consumeClick()) {}
                    if (ClientGenshinState.skillHoldActive) ClientGenshinState.clearSkillHoldState();
                    if (ClientGenshinState.activeHoldAttackChannel) {
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED_RELEASE));
                        ClientGenshinState.activeHoldAttackChannel = false;
                    }
                    attackHoldTicks = 0;
                    return;
                }
                CharacterInstance activeCi = ClientGenshinState.playerData != null
                        ? ClientGenshinState.playerData.getActiveCharacter() : null;
                String activeId = activeCi != null ? activeCi.characterId : "";
                boolean hasHold = SkillKitRules.hasDistinctHoldSkill(activeId);

                if (!hasHold) {
                    if (ClientGenshinState.skillHoldActive) ClientGenshinState.clearSkillHoldState();
                    while (KEY_SKILL.consumeClick()) {
                        ClientGenshinState.triggerSkillAnim();
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
                    }
                } else {
                    while (KEY_SKILL.consumeClick()) {}
                    if (KEY_SKILL.isDown()) {
                        ClientGenshinState.skillHoldActive = true;
                        ClientGenshinState.skillHoldTicks++;
                        if (SkillKitRules.isImmortalCounterHoldSkill(activeId)
                                && (ClientGenshinState.skillHoldTicks == 1 || ClientGenshinState.skillHoldTicks % 2 == 0)) {
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(
                                    GenshinNetworking.CastAbilityPayload.SKILL_HOLD_GUARD));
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
                                        e -> e.isAlive() && e != client.player && !e.isSpectator())) {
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
                            ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL_HOLD));
                        }
                        ClientGenshinState.clearSkillHoldState();
                    }
                }

                while (KEY_BURST.consumeClick()) {
                    ClientGenshinState.triggerBurstAnim();
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
                }
            } else if (ClientGenshinState.skillHoldActive) {
                ClientGenshinState.clearSkillHoldState();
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
            boolean attackHeld = inCombatSlot && client.gui.screen() == null && client.options.keyAttack.isDown();
            CharacterInstance curChar = ClientGenshinState.playerData != null
                    ? ClientGenshinState.playerData.getActiveCharacter() : null;
            String curCharId = curChar != null ? curChar.characterId : "";
            boolean continuousHoldAttack = HoldAttackAndSprintRules.isContinuousHoldAttack(curCharId);
            boolean oneBurstCatalyst = curChar != null
                    && HoldAttackAndSprintRules.isOneBurstCatalystCharged(curCharId, curChar.def().weaponType());
            int chargedRepeatTicks = oneBurstCatalyst ? 40 : 12;

            if (attackHeld) {
                attackHoldTicks++;
                if (attackHoldTicks == 1) {
                    net.minecraft.core.BlockPos plungeCheckPos = net.minecraft.core.BlockPos.containing(
                            client.player.getX(), client.player.getY() - 0.85, client.player.getZ());
                    boolean airbornePlunge = !client.player.onGround()
                            && !client.player.isInWater()
                            && !client.player.isInLava()
                            && !client.player.isFallFlying()
                            && !client.player.getAbilities().flying
                            && !client.player.isPassenger()
                            && !client.player.onClimbable()
                            && client.level != null
                            && client.level.getBlockState(plungeCheckPos).getCollisionShape(client.level, plungeCheckPos).isEmpty();
                    if (airbornePlunge) {
                        plungedThisPress = true;
                        ClientGenshinState.triggerAttackAnim(true);
                        client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                        Vec3 curV = client.player.getDeltaMovement();
                        Vec3 lookV = client.player.getLookAngle();
                        client.player.setDeltaMovement(lookV.x * 0.18, Math.min(curV.y, -1.15), lookV.z * 0.18);
                        ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.PLUNGE));
                    } else {
                        plungedThisPress = false;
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
                } else if (!plungedThisPress && (attackHoldTicks == 5 || (attackHoldTicks > 5 && (attackHoldTicks - 5) % chargedRepeatTicks == 0))) {
                    ClientGenshinState.triggerAttackAnim(true);
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED));
                }
            } else {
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
            if (shiftDashDown && !wasShiftDashDown
                    && (client.player.onGround() || client.player.isInWater())
                    && !ClientGenshinState.isLocalPlayerBurstLocked()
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
                if (fwd > 0.0f || (fwd == 0.0f && left == 0.0f)) {
                    client.player.setSprinting(true);
                }
            }
            wasShiftDashDown = shiftDashDown;

            boolean runHeld = shiftDashDown
                    || (client.gui.screen() == null && client.player.isSprinting()
                        && !client.player.isSpectator() && !client.player.isPassenger());
            if (runHeld) {
                if (shiftDashDown && !client.player.isCrouching()) {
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

            // Authentic 1x Mid-Air Double Jump (Lauma Spirit Envoy Stag, Ororon/Citlali Night-Wind Leap)!
            // Never turns into infinite flight — even in Creative mode, the 2nd Space press performs the Double Jump cleanly!
            boolean jumpDown = client.gui.screen() == null && client.options.keyJump.isDown();
            if (client.player.onGround() || client.player.isInWater()) {
                usedMidAirDoubleJump = false;
            } else if (jumpDown && !wasJumpDown && !usedMidAirDoubleJump
                    && !client.player.isSpectator() && !client.player.isPassenger()
                    && HoldAttackAndSprintRules.hasMidAirDoubleJump(curCharId)) {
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
