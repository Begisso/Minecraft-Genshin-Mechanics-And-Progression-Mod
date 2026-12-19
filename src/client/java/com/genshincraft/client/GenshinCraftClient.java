package com.genshincraft.client;

import com.genshincraft.client.hud.GenshinHudRenderer;
import com.genshincraft.client.hud.WorldOverlayRenderer;
import com.genshincraft.client.render.SimpleOrbEntityRenderer;
import com.genshincraft.client.screen.CharacterMenuScreen;
import com.genshincraft.client.screen.WishScreen;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * Authentic Genshin Impact controls inside Minecraft:
 * - 1-4: Swap active Party Character & live skin!
 * - E (holding slot 1-4) or R: Elemental Skill
 * - Q (holding slot 1-4) or G: Elemental Burst (Ultimate)
 * - Left-Click (tap): Normal Attack combo
 * - Hold Left-Click (>= 0.35s): Charged Attack!
 * - C (or K): Character & Party Menu
 * - B: Open Minecraft Inventory (Bag) anytime even while holding slot 1-4
 * - J: Open Wish Screen
 */
public class GenshinCraftClient implements ClientModInitializer {
    public static KeyBinding KEY_SKILL;
    public static KeyBinding KEY_BURST;
    public static KeyBinding KEY_CHAR_MENU;
    public static KeyBinding KEY_WISH_MENU;
    public static KeyBinding KEY_BAG_INVENTORY;

    private int attackHoldTicks = 0;
    private int lastSelectedHotbarSlot = -1;

    @Override
    public void onInitializeClient() {
        KEY_SKILL = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.genshincraft.skill", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.genshincraft"));
        KEY_BURST = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.genshincraft.burst", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.genshincraft"));
        KEY_CHAR_MENU = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.genshincraft.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, "category.genshincraft"));
        KEY_WISH_MENU = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.genshincraft.wish", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.genshincraft"));
        KEY_BAG_INVENTORY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.genshincraft.bag", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.genshincraft"));

        EntityRendererRegistry.register(ModEntities.DENDRO_CORE, ctx -> new SimpleOrbEntityRenderer<>(ctx, true));
        EntityRendererRegistry.register(ModEntities.CRYSTALLIZE_SHARD, ctx -> new SimpleOrbEntityRenderer<>(ctx, false));

        HudRenderCallback.EVENT.register(GenshinHudRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WorldOverlayRenderer::render);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGenshinState.reset());

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncPlayerDataPayload.ID, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.updatePlayer(payload.data(), payload.activeSlot(),
                        payload.shieldHp(), payload.shieldMaxHp(), payload.shieldEl());
                if (ctx.client().currentScreen instanceof CharacterMenuScreen screen) {
                    screen.refreshAfterSync();
                } else if (ctx.client().currentScreen instanceof WishScreen screen) {
                    screen.refreshAfterSync();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.SyncEntityAuraPayload.ID, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.updateEntityAura(
                    payload.entityId(), payload.auras(), payload.frozen(), payload.quickened(), payload.burning()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.DamagePopupPayload.ID, (payload, ctx) -> {
            ctx.client().execute(() -> ClientGenshinState.addPopup(
                    payload.x(), payload.y(), payload.z(), payload.text(),
                    payload.argbColor(), payload.crit(), payload.reaction()));
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.WishResultPayload.ID, (payload, ctx) -> {
            ctx.client().execute(() -> {
                ClientGenshinState.lastWishResult = payload.resultTag();
                ClientGenshinState.lastWishResultTimeMs = System.currentTimeMillis();
                if (ctx.client().currentScreen instanceof WishScreen screen) {
                    screen.refreshAfterSync();
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GenshinNetworking.OpenScreenPayload.ID, (payload, ctx) -> {
            ctx.client().execute(() -> {
                if ("wish".equals(payload.screenName())) {
                    ctx.client().setScreen(new WishScreen(payload.extraId()));
                } else if ("character".equals(payload.screenName())) {
                    ctx.client().setScreen(new CharacterMenuScreen());
                }
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.getNetworkHandler() == null) return;

            int sel = client.player.getInventory().selectedSlot;
            if (sel != lastSelectedHotbarSlot) {
                lastSelectedHotbarSlot = sel;
                attackHoldTicks = 0;
                if (sel >= 0 && sel < 4 && ClientGenshinState.playerData != null
                        && sel != ClientGenshinState.playerData.activePartyIndex) {
                    ClientPlayNetworking.send(new GenshinNetworking.SwitchPartyPayload(sel));
                }
            }

            while (KEY_SKILL.wasPressed()) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
            }
            while (KEY_BURST.wasPressed()) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
            }
            while (KEY_CHAR_MENU.wasPressed()) {
                client.setScreen(new CharacterMenuScreen());
            }
            while (KEY_WISH_MENU.wasPressed()) {
                client.setScreen(new WishScreen(""));
            }
            while (KEY_BAG_INVENTORY.wasPressed()) {
                client.setScreen(new InventoryScreen(client.player));
            }

            // Authentic Genshin Left-Click Attack: Tap = Basic Attack, Hold Left-Click (>= 7 ticks / 0.35s) = Charged Attack!
            ItemStack held = client.player.getMainHandStack();
            boolean inCombatSlot = sel >= 0 && sel < 4 && held.getItem() instanceof CharacterSlotItem;
            boolean attackHeld = inCombatSlot && client.currentScreen == null && client.options.attackKey.isPressed();

            if (attackHeld) {
                attackHoldTicks++;
                if (attackHoldTicks == 1) {
                    // Immediate responsive Normal Attack on initial press
                    client.player.swingHand(Hand.MAIN_HAND);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.NORMAL));
                } else if (attackHoldTicks == 8 || (attackHoldTicks > 8 && (attackHoldTicks - 8) % 14 == 0)) {
                    // Sustained Hold Left-Click unleashes Charged Attack!
                    client.player.swingHand(Hand.MAIN_HAND);
                    ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.CHARGED));
                }
            } else {
                attackHoldTicks = 0;
            }
        });
    }
}
