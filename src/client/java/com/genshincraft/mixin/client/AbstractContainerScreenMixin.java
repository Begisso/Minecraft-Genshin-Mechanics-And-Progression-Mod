package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.ExpandedMenuAccess;
import com.genshincraft.inventory.ExpandedWingSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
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

        // Header label ("Bag II" or "Bag III") + subtle filled-slot count
        int filled = genshincraft$countFilledInWing(bagIndex);
        String title = (bagIndex == 0 ? "Bag II" : "Bag III");
        g.text(this.font, title, px + 8, py + 6, 0xFF404040, false);

        if (singleMode) {
            // Compact clickable [II | III] toggle button in the top-right of the header
            int bx = px + w - 46;
            int by = py + 4;
            g.fill(bx, by, bx + 40, by + 12, 0xFF5A5A5A);
            g.fill(bx + 1, by + 1, bx + 39, by + 11, 0xFFA0A0A0);
            int hlX = bagIndex == 0 ? bx + 1 : bx + 20;
            g.fill(hlX, by + 1, hlX + 19, by + 11, 0xFFE6C86E);
            g.text(this.font, "II", bx + 6, by + 2, bagIndex == 0 ? 0xFF202020 : 0xFF404040, false);
            g.text(this.font, "III", bx + 23, by + 2, bagIndex == 1 ? 0xFF202020 : 0xFF404040, false);
        } else {
            String countStr = filled + "/36";
            int cw = this.font.width(countStr);
            g.text(this.font, countStr, px + w - 8 - cw, py + 6, 0xFF606060, false);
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

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$handleSingleWingToggleClick(MouseButtonEvent event, boolean doubleClick,
                                                          CallbackInfoReturnable<Boolean> cir) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout != null && event.isLeftMouse() && layout.isToggleButtonHit(event.x(), event.y())) {
            genshincraft$selectedSingleBag = (genshincraft$selectedSingleBag == 0) ? 1 : 0;
            this.updateScreenPositions();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void genshincraft$treatWingPanelsAsInside(double mx, double my, CallbackInfoReturnable<Boolean> cir) {
        ExpandedInventoryRules.WingLayout layout = this.genshincraft$wingLayout;
        if (layout != null && layout.containsPoint(mx, my)) {
            cir.setReturnValue(false);
        }
    }
}
