package com.genshincraft.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.hud.GenshinHudRenderer;
import com.genshincraft.client.hud.WorldOverlayRenderer;
import com.genshincraft.client.render.DendroCoreRenderer;
import com.genshincraft.client.render.SimpleOrbEntityRenderer;
import com.genshincraft.client.screen.CharacterMenuScreen;
import com.genshincraft.client.screen.CookingBookScreen;
import com.genshincraft.client.screen.WishScreen;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

public class GenshinCraftClient implements ClientModInitializer {
    public static KeyMapping.Category KEY_CATEGORY;
    public static KeyMapping KEY_SKILL;
    public static KeyMapping KEY_BURST;
    public static KeyMapping KEY_CHAR_MENU;
    public static KeyMapping KEY_WISH_MENU;
    public static KeyMapping KEY_BAG_INVENTORY;

    private int attackHoldTicks = 0;
    private int lastSelectedHotbarSlot = -1;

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

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "genshin_hud"),
                GenshinHudRenderer::render
        );
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldOverlayRenderer::render);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGenshinState.reset());

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncPlayerDataPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                int prevActive = ClientGenshinState.playerData != null ? ClientGenshinState.playerData.activePartyIndex : -1;
                ClientGenshinState.updatePlayer(payload.data(), payload.activeSlot(),
                        payload.shieldHp(), payload.shieldMaxHp(), payload.shieldEl());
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
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncEntityAuraPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.updateEntityAura(
                    payload.entityId(), payload.auras(), payload.frozen(), payload.quickened(), payload.burning()));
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

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getConnection() == null) return;

            int sel = client.player.getInventory().getSelectedSlot();
            if (sel != lastSelectedHotbarSlot) {
                if (sel >= 0 && sel < 4 && ClientGenshinState.playerData != null
                        && sel != ClientGenshinState.playerData.activePartyIndex) {
                    if (ClientGenshinState.playerData.combatSwapLockTicks > 0) {
                        // Snap back to active character slot immediately while 20s combat swap lock is active!
                        int lockedSlot = ClientGenshinState.playerData.activePartyIndex;
                        client.player.getInventory().setSelectedSlot(lockedSlot);
                        lastSelectedHotbarSlot = lockedSlot;
                        client.player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(
                                "⚔ In combat! Cannot swap units for "
                                        + String.format("%.1fs", ClientGenshinState.playerData.combatSwapLockTicks / 20.0))
                                .withStyle(s -> s.withColor(0xFF7755)));
                    } else {
                        lastSelectedHotbarSlot = sel;
                        attackHoldTicks = 0;
                        ClientPlayNetworking.send(new GenshinNetworking.SwitchPartyPayload(sel));
                    }
                } else {
                    lastSelectedHotbarSlot = sel;
                    attackHoldTicks = 0;
                }
            }

            if (client.gui.screen() == null) {
                while (KEY_SKILL.consumeClick()) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
                }
                while (KEY_BURST.consumeClick()) {
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
                }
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

            if (attackHeld) {
                attackHoldTicks++;
                if (attackHoldTicks == 1) {
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NORMAL));
                } else if (attackHoldTicks == 8 || (attackHoldTicks > 8 && (attackHoldTicks - 8) % 14 == 0)) {
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED));
                }
            } else {
                attackHoldTicks = 0;
            }
        });
    }

    public static String getKeyLabel(KeyMapping mapping, String fallback) {
        if (mapping == null) return fallback;
        String raw = mapping.getTranslatedKeyMessage().getString();
        if (raw == null || raw.isBlank()) return fallback;
        return raw.length() <= 4 ? raw.toUpperCase() : raw.substring(0, 4).toUpperCase();
    }
}
