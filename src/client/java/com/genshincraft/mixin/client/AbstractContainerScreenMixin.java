package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.client.ui.MenuTextRenderer;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.ExpandedMenuAccess;
import com.genshincraft.inventory.ExpandedWingSlot;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Renders and manages GenshinCraft's Tripled Inventory Wings (Bag II = 36 slots on Left,
 * Bag III = 36 slots on Right) across EVERY container screen in Minecraft:
 * - Survival Inventory, Creative Survival Tab, Chest, Double Chest, Crafting Table, Furnace/Smoker,
 *   Shulker Box, Anvil, Smithing, Enchanting, Brewing, Hopper, Dispenser, Crafter, Villager, Horse, etc.!
 * - Automatically adapts between Dual-Wing mode (all 108 slots visible at once) and Single-Wing
 *   toggleable [II | III] mode whenever the Recipe Book is open or the window is narrow.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin<T extends AbstractContainerMenu> extends Screen
        implements ExpandedClientBridges.ExpandedScreenBridge {

    @Shadow
    @Final
    protected T menu;

    @Shadow
    @Final
    protected int imageWidth;

    @Shadow
    @Final
    protected int imageHeight;

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Shadow
    @Final
    private List<SlotGroup> slotGroups;

    @Shadow
    public abstract void updateScreenPositions();

    @Unique
    private static int genshincraft$selectedSingleBag = 0;

    @Unique
    private ExpandedInventoryRules.WingLayout genshincraft$wingLayout = null;

    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Override
    public ExpandedInventoryRules.WingLayout genshincraft$getWingLayout() {
        return this.genshincraft$wingLayout;
    }

    @Override
    public int genshincraft$getImageWidth() {
        return this.imageWidth;
    }

    /** Attach the 72 extra Bag II & Bag III slots on client menu open before sync packets arrive. */
    @Inject(
            method = "<init>(Lnet/minecraft/world/inventory/AbstractContainerMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;II)V",
            at = @At("TAIL")
    )
    private void genshincraft$attachExpandedSlotsOnClient(T menu, Inventory playerInventory, Component title,
                                                          int imgW, int imgH, CallbackInfo ci) {
        if (menu instanceof ExpandedMenuAccess acc) {
            acc.genshincraft$attachExpandedSlots(playerInventory);
        }
    }

    @Unique
    private boolean genshincraft$menuCurrentlyShowsWingSlots() {
        if (this.menu == null) return false;
        for (Slot s : this.menu.slots) {
            if (ExpandedClientBridges.unwrapWingSlot(s) != null) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private void genshincraft$recomputeWingLayoutAndSlots() {
        if (!genshincraft$menuCurrentlyShowsWingSlots()) {
            this.genshincraft$wingLayout = null;
            return;
        }
        boolean recipeBookOpen = (this instanceof ExpandedClientBridges.RecipeBookScreenBridge rb)
                && rb.genshincraft$isRecipeBookVisible();
        ExpandedInventoryRules.WingLayout layout = ExpandedInventoryRules.computeLayout(
                this.width, this.height,
                this.leftPos, this.topPos,
                this.imageWidth, this.imageHeight,
                recipeBookOpen,
                genshincraft$selectedSingleBag
        );
        this.genshincraft$wingLayout = layout;

        for (Slot s : this.menu.slots) {
            ExpandedWingSlot wing = ExpandedClientBridges.unwrapWingSlot(s);
            if (wing != null) {
                int wIdx = wing.getWingIndex();
                boolean visible = layout.isWingVisible(wIdx);
                int sx = visible ? layout.slotX(wIdx, wing.getWingCol()) : this.leftPos;
                int sy = visible ? layout.slotY(wIdx, wing.getWingRow()) : this.topPos;
                wing.setUiState(visible, sx, sy);
            }
        }
    }

    @Inject(method = "setSlotWidgets", at = @At("HEAD"))
    private void genshincraft$positionWingSlotWidgetsBeforeGrouping(List<SlotWidget> widgets, CallbackInfo ci) {
        genshincraft$recomputeWingLayoutAndSlots();
        for (SlotWidget widget : widgets) {
            if (ExpandedClientBridges.isCreativeWrappedElytraSlot(widget.slot())) {
                // Place Creative Survival tab's dedicated Elytra slot at (127, 20), symmetric to Offhand (35, 20)!
                widget.setPosition(this.leftPos + 127 - 1, this.topPos + 20 - 1);
                continue;
            }
            if (this.genshincraft$wingLayout == null) continue;
            ExpandedWingSlot wing = ExpandedClientBridges.unwrapWingSlot(widget.slot());
            if (wing != null && wing.hasUiCoords()) {
                widget.setPosition(wing.getUiScreenX() - 1, wing.getUiScreenY() - 1);
            }
        }
    }

    @Inject(method = "updateScreenPositions", at = @At("HEAD"))
    private void genshincraft$updateWingsBeforeReposition(CallbackInfo ci) {
        genshincraft$recomputeWingLayoutAndSlots();
    }

    @Inject(
            method = "extractContents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V")
    )
    private void genshincraft$renderExpandedWingPanels(GuiGraphicsExtractor g, CallbackInfo ci) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout == null || !genshincraft$menuCurrentlyShowsWingSlots()) {
            return;
        }
        if (layout.showLeftPanel()) {
            int bagIdx = layout.singleWingMode() ? layout.singleWingBagIndex() : 0;
            genshincraft$drawWingPanel(g, layout.leftPanelX(), layout.leftPanelY(), bagIdx, layout.singleWingMode());
        }
        if (layout.showRightPanel()) {
            int bagIdx = layout.singleWingMode() ? layout.singleWingBagIndex() : 1;
            genshincraft$drawWingPanel(g, layout.rightPanelX(), layout.rightPanelY(), bagIdx, layout.singleWingMode());
        }
    }

    @Unique
    private void genshincraft$drawWingPanel(GuiGraphicsExtractor g, int px, int py, int bagIndex, boolean singleMode) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout == null) return;
        int w = ExpandedInventoryRules.WING_PANEL_WIDTH;
        int h = ExpandedInventoryRules.WING_PANEL_HEIGHT;

        // Crisp vanilla Minecraft 3D beveled container panel frame
        g.fill(px, py, px + w, py + h, 0xFFC6C6C6);
        // Outer dark border
        g.fill(px + 1, py, px + w - 1, py + 1, 0xFF000000);
        g.fill(px + 1, py + h - 1, px + w - 1, py + h, 0xFF000000);
        g.fill(px, py + 1, px + 1, py + h - 1, 0xFF000000);
        g.fill(px + w - 1, py + 1, px + w, py + h - 1, 0xFF000000);
        // Inner bright top-left bevel
        g.fill(px + 1, py + 1, px + w - 2, py + 3, 0xFFFFFFFF);
        g.fill(px + 1, py + 1, px + 3, py + h - 2, 0xFFFFFFFF);
        // Inner dark bottom-right bevel
        g.fill(px + 2, py + h - 3, px + w - 1, py + h - 1, 0xFF555555);
        g.fill(px + w - 3, py + 2, px + w - 1, py + h - 1, 0xFF555555);

        // Header with Infinite Page controls:
        // - Dual-Wing: Left shows "Pg X · L" + "filled/36"; Right shows "R" + "[<] X/Y [>]" (or golden [+] on last page!)
        // - Single-Wing: "[<] X/Y [>] [L|R]" cleanly fit in one compact header!
        int curPageNum = ClientGenshinState.inventoryCurrentPage + 1;
        int totalPages = Math.max(curPageNum, ClientGenshinState.inventoryTotalPages);
        boolean canGoPrev = ClientGenshinState.inventoryCurrentPage > 0;
        boolean nextCreatesNew = curPageNum >= totalPages;
        String pageFrac = curPageNum + "/" + totalPages;

        if (singleMode) {
            int prevX = layout.prevPageButtonX();
            int nextX = layout.nextPageButtonX();
            int btnY = layout.pageButtonY();
            int btnW = layout.pageButtonWidth();
            genshincraft$drawPageBtn(g, prevX, btnY, btnW, "<", canGoPrev, false);
            MenuTextRenderer.drawCenteredFit(g, this.font, pageFrac,
                    prevX + btnW + 1, btnY + 2, Math.max(10, nextX - (prevX + btnW) - 2), 0xFF303030, false);
            genshincraft$drawPageBtn(g, nextX, btnY, btnW, nextCreatesNew ? "+" : ">", true, nextCreatesNew);

            // Compact [L|R] toggle button on the right
            int bx = px + w - 36;
            int by = py + 3;
            g.fill(bx, by, bx + 31, by + 12, 0xFF5A5A5A);
            g.fill(bx + 1, by + 1, bx + 30, by + 11, 0xFFA0A0A0);
            int hlX = bagIndex == 0 ? bx + 1 : bx + 16;
            g.fill(hlX, by + 1, hlX + 14, by + 11, 0xFFE6C86E);
            g.text(this.font, "L", bx + 5, by + 2, bagIndex == 0 ? 0xFF202020 : 0xFF404040, false);
            g.text(this.font, "R", bx + 20, by + 2, bagIndex == 1 ? 0xFF202020 : 0xFF404040, false);
        } else if (bagIndex == 0) {
            int filled = genshincraft$countFilledInWing(0);
            String title = (curPageNum >= 100 ? "P" : "Pg ") + curPageNum + " · L";
            MenuTextRenderer.drawFit(g, this.font, title, px + 7, py + 5, 70, 0xFF404040, false);
            String countStr = filled + "/36";
            int cw = this.font.width(countStr);
            g.text(this.font, countStr, px + w - 7 - cw, py + 5, 0xFF606060, false);
        } else {
            g.text(this.font, "R", px + 7, py + 5, 0xFF404040, false);
            int prevX = layout.prevPageButtonX();
            int nextX = layout.nextPageButtonX();
            int btnY = layout.pageButtonY();
            int btnW = layout.pageButtonWidth();
            genshincraft$drawPageBtn(g, prevX, btnY, btnW, "<", canGoPrev, false);
            MenuTextRenderer.drawCenteredFit(g, this.font, pageFrac,
                    prevX + btnW + 1, btnY + 2, Math.max(12, nextX - (prevX + btnW) - 2), 0xFF303030, false);
            genshincraft$drawPageBtn(g, nextX, btnY, btnW, nextCreatesNew ? "+" : ">", true, nextCreatesNew);
        }

        // 6x6 recessed vanilla-style 18x18 slot frames
        int slotStartX = px + ExpandedInventoryRules.PANEL_PAD_X;
        int slotStartY = py + ExpandedInventoryRules.PANEL_HEADER_H;
        for (int row = 0; row < ExpandedInventoryRules.WING_ROWS; row++) {
            for (int col = 0; col < ExpandedInventoryRules.WING_COLS; col++) {
                int sx = slotStartX + col * ExpandedInventoryRules.SLOT_SIZE;
                int sy = slotStartY + row * ExpandedInventoryRules.SLOT_SIZE;
                g.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
                g.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
                g.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
                g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
                g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
            }
        }
    }

    @Unique
    private int genshincraft$countFilledInWing(int bagIndex) {
        int filled = 0;
        for (Slot s : this.menu.slots) {
            ExpandedWingSlot wing = ExpandedClientBridges.unwrapWingSlot(s);
            if (wing != null && wing.getWingIndex() == bagIndex && s.hasItem()) {
                filled++;
            }
        }
        return filled;
    }

    @Unique
    private void genshincraft$drawPageBtn(GuiGraphicsExtractor g, int x, int y, int w, String sym,
                                          boolean enabled, boolean accentNew) {
        int border = enabled ? 0xFF4A4A4A : 0xFF7A7A7A;
        int fill = !enabled ? 0xFFB0B0B0 : (accentNew ? 0xFFE6C86E : 0xFFA6A6A6);
        int txtCol = !enabled ? 0xFF787878 : 0xFF1F1F1F;
        g.fill(x, y, x + w, y + 12, border);
        g.fill(x + 1, y + 1, x + w - 1, y + 11, fill);
        if (enabled) {
            g.fill(x + 1, y + 1, x + w - 2, y + 2, accentNew ? 0xFFFFEBAA : 0xFFD4D4D4);
        }
        int tw = this.font.width(sym);
        g.text(this.font, sym, x + (w - tw) / 2, y + 2, txtCol, false);
    }

    @Unique
    private void genshincraft$requestInventoryPage(int targetPage) {
        int safe = Math.max(0, targetPage);
        if (safe == ClientGenshinState.inventoryCurrentPage) return;
        ClientPlayNetworking.send(new GenshinNetworking.SwitchInventoryPagePayload(safe));
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f));
        }
    }

    @Override
    public boolean genshincraft$handleWingHeaderClick(double mx, double my, int modifiers) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout == null || !genshincraft$menuCurrentlyShowsWingSlots()) return false;
        boolean shift = (modifiers & 1) != 0;
        int step = shift ? 5 : 1;
        if (layout.isPrevPageButtonHit(mx, my)) {
            if (ClientGenshinState.inventoryCurrentPage > 0) {
                genshincraft$requestInventoryPage(Math.max(0, ClientGenshinState.inventoryCurrentPage - step));
            }
            return true;
        }
        if (layout.isNextPageButtonHit(mx, my)) {
            genshincraft$requestInventoryPage(ClientGenshinState.inventoryCurrentPage + step);
            return true;
        }
        if (layout.isToggleButtonHit(mx, my)) {
            genshincraft$selectedSingleBag = (genshincraft$selectedSingleBag == 0) ? 1 : 0;
            this.updateScreenPositions();
            if (this.minecraft != null) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f));
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean genshincraft$handleWingHeaderScroll(double mx, double my, double scrollY) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout == null || !genshincraft$menuCurrentlyShowsWingSlots() || scrollY == 0.0) return false;
        if (layout.isHeaderHovered(mx, my)) {
            int delta = scrollY > 0 ? -1 : 1;
            int target = Math.max(0, ClientGenshinState.inventoryCurrentPage + delta);
            genshincraft$requestInventoryPage(target);
            return true;
        }
        return false;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$handleSingleWingToggleClick(MouseButtonEvent event, boolean doubleClick,
                                                          CallbackInfoReturnable<Boolean> cir) {
        if (event.isLeftMouse() && genshincraft$handleWingHeaderClick(event.x(), event.y(), event.modifiers())) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (genshincraft$handleWingHeaderScroll(mx, my, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void genshincraft$treatWingPanelsAsInside(double mx, double my, CallbackInfoReturnable<Boolean> cir) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout != null && layout.containsPoint(mx, my)) {
            cir.setReturnValue(false);
        }
    }
}
