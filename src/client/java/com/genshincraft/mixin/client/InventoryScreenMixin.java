package com.genshincraft.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Renders the upgraded 3×3 Survival Inventory Crafting Grid cleanly in the top-right panel
 * (with neatly recessed vanilla-style 18×18 slots, crafting arrow, output slot, shifted offhand slot,
 * and a single clean resized player preview with zero double-rendering or overlap!).
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends AbstractRecipeBookScreen<InventoryMenu> {
    protected InventoryScreenMixin(InventoryMenu menu, RecipeBookComponent<?> rb, Inventory inv, Component title) {
        super(menu, rb, inv, title);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$align3x3CraftingTitle(Player player, CallbackInfo ci) {
        this.titleLabelX = 88;
        this.titleLabelY = 6;
    }

    @Inject(method = "getRecipeBookButtonPosition", at = @At("HEAD"), cancellable = true)
    private void genshincraft$positionRecipeButtonBelowOutput(CallbackInfoReturnable<ScreenPosition> cir) {
        cir.setReturnValue(new ScreenPosition(this.leftPos + 152, this.topPos + 57));
    }

    @Redirect(
            method = "extractBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/social/EntityPortraitWidget;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFLnet/minecraft/world/entity/Entity;)V"
            )
    )
    private void genshincraft$draw3x3PanelAndCompactPortrait(GuiGraphicsExtractor g, int origX0, int origY0,
                                                             int origX1, int origY1, float origScale,
                                                             float yOffset, Entity entity) {
        int lx = this.leftPos;
        int ty = this.topPos;

        // Cleanly mask the vanilla top area (old player box right edge + old offhand + old 2×2 grid) with panel gray
        g.fill(lx + 25, ty + 7, lx + 173, ty + 81, 0xFFC6C6C6);

        // Compact recessed black player preview frame (x=26..63, y=8..78)
        g.fill(lx + 25, ty + 7, lx + 64, ty + 79, 0xFF373737);
        g.fill(lx + 26, ty + 8, lx + 63, ty + 78, 0xFF000000);

        // Recessed Dedicated Elytra slot at (65, 43) right above Offhand (65, 61)!
        genshincraft$drawSlotBox(g, lx + 65, ty + 43);
        if (entity instanceof Player p
                && p.getInventory().getItem(com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX).isEmpty()) {
            genshincraft$drawEmptyElytraHint(g, lx + 66, ty + 44);
        }

        // Recessed Offhand slot at (65, 61)
        genshincraft$drawSlotBox(g, lx + 65, ty + 61);

        // Recessed 3×3 Crafting Table Grid slots at x=87, 105, 123 and y=16, 34, 52
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                genshincraft$drawSlotBox(g, lx + 87 + col * 18, ty + 16 + row * 18);
            }
        }

        // Crisp vanilla-style crafting arrow between grid (141) and result slot (153)
        int ax = lx + 143;
        int ay = ty + 41;
        g.fill(ax, ay + 1, ax + 5, ay + 4, 0xFF6B6B6B);
        g.fill(ax + 5, ay - 1, ax + 6, ay + 6, 0xFF6B6B6B);
        g.fill(ax + 6, ay, ax + 7, ay + 5, 0xFF6B6B6B);
        g.fill(ax + 7, ay + 1, ax + 8, ay + 4, 0xFF6B6B6B);
        g.fill(ax + 8, ay + 2, ax + 9, ay + 3, 0xFF6B6B6B);

        // Recessed Result Output slot at (153, 34)
        genshincraft$drawSlotBox(g, lx + 153, ty + 34);

        // Draw ONLY ONE compact player preview cleanly inside the resized black frame!
        EntityPortraitWidget.extractEntityInInventoryFollowsMouse(
                g, lx + 26, ty + 8, lx + 63, ty + 78, 24.0f, yOffset, entity);
    }

    @Unique
    private static void genshincraft$drawSlotBox(GuiGraphicsExtractor g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    /** Crisp vanilla-style dark gray folded-Elytra silhouette inside the empty dedicated Elytra slot. */
    @Unique
    private static void genshincraft$drawEmptyElytraHint(GuiGraphicsExtractor g, int x, int y) {
        int col = 0xFF636363;
        int hi = 0xFF727272;
        // Center clasp
        g.fill(x + 7, y + 3, x + 9, y + 5, hi);
        // Left wing
        g.fill(x + 4, y + 3, x + 7, y + 5, col);
        g.fill(x + 3, y + 5, x + 7, y + 9, col);
        g.fill(x + 2, y + 9, x + 6, y + 12, col);
        g.fill(x + 3, y + 12, x + 5, y + 14, col);
        // Right wing
        g.fill(x + 9, y + 3, x + 12, y + 5, col);
        g.fill(x + 9, y + 5, x + 13, y + 9, col);
        g.fill(x + 10, y + 9, x + 14, y + 12, col);
        g.fill(x + 11, y + 12, x + 13, y + 14, col);
    }
}
