package com.genshincraft.mixin.client;

import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.StackLimitRules;
import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Keeps clicking inside Bag II / Bag III wings on Creative Mode's Survival Inventory tab
 *    from dropping carried items (`hasClickedOutside`).
 * 2) Removes the 5 extra 3×3 Crafting Grid slots (`118..122`) from Creative's Survival Inventory tab
 *    so vanilla's `i >= 36 -> y = 112` fallback NEVER stacks ghost slots on top of Hotbar slots 2..7!
 * 3) Renders the dedicated Elytra equipment slot cleanly at (127, 20) symmetrically opposite Offhand (35, 20)
 *    instead of letting vanilla stack it over Hotbar slot 7!
 * 4) Prevents Creative clicking from picking up Character Party tokens onto cursor or locking inventory.
 * 5) Makes Creative catalog Shift-Click / Middle-Click / Hotbar-Swap / Ctrl+Q spawn clean stacks of 64.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {

    @Shadow
    private static CreativeModeTab selectedTab;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    /**
     * Vanilla Creative Survival Inventory tab loops `for (int i = 5; i < inventoryMenu.slots.size(); i++)`,
     * accidentally wrapping our extra 5 3×3 crafting slots (118..122) and stacking them right on top of
     * Hotbar slots 2..6 (y=112)! Strip those crafting wrappers before SlotWidgets are created.
     */
    @Inject(
            method = "showTab",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;updateSlotWidgets()V")
    )
    private void genshincraft$stripGhostCraftWrappersInCreativeTab(CreativeModeTab tab, CallbackInfo ci) {
        if (this.menu == null || this.menu.slots == null) return;
        this.menu.slots.removeIf(ExpandedClientBridges::isCreativeWrappedCraftSlot);
    }

    /** Never let Creative clicks pick up Character Party tokens or leave a locked CharacterSlotItem on cursor! */
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$protectCharacterTokensInCreative(SlotWidget slotWidget, int slotId, int button,
                                                               ContainerInput input, CallbackInfo ci) {
        if (this.menu != null && this.menu.getCarried().getItem() instanceof CharacterSlotItem) {
            this.menu.setCarried(ItemStack.EMPTY);
            ci.cancel();
            return;
        }
        if (input == ContainerInput.SWAP && button >= 0 && button < 4) {
            ci.cancel();
            return;
        }
        if (slotWidget != null && slotWidget.slot() != null
                && slotWidget.slot().getItem().getItem() instanceof CharacterSlotItem) {
            ci.cancel();
        }
    }

    /** Draw the dedicated Elytra slot frame at (126, 19) on Creative's Survival Inventory tab! */
    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void genshincraft$drawCreativeElytraSlotFrame(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (selectedTab == null || selectedTab.getType() != CreativeModeTab.Type.INVENTORY) return;
        int sx = this.leftPos + 126;
        int sy = this.topPos + 19;
        // Recessed vanilla 18×18 slot box
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.getInventory().getItem(ExpandedInventoryRules.ELYTRA_SLOT_INDEX).isEmpty()) {
            genshincraft$drawCreativeElytraHint(g, sx + 1, sy + 1);
        }
    }

    @Unique
    private static void genshincraft$drawCreativeElytraHint(GuiGraphicsExtractor g, int x, int y) {
        int col = 0xFF636363;
        int hi = 0xFF727272;
        g.fill(x + 7, y + 3, x + 9, y + 5, hi);
        g.fill(x + 4, y + 3, x + 7, y + 5, col);
        g.fill(x + 3, y + 5, x + 7, y + 9, col);
        g.fill(x + 2, y + 9, x + 6, y + 12, col);
        g.fill(x + 3, y + 12, x + 5, y + 14, col);
        g.fill(x + 9, y + 3, x + 12, y + 5, col);
        g.fill(x + 9, y + 5, x + 13, y + 9, col);
        g.fill(x + 10, y + 9, x + 14, y + 12, col);
        g.fill(x + 11, y + 12, x + 13, y + 14, col);
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void genshincraft$creativeWingsCountAsInside(double mx, double my, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ExpandedClientBridges.ExpandedScreenBridge bridge) {
            ExpandedInventoryRules.WingLayout layout = bridge.genshincraft$getWingLayout();
            if (layout != null && layout.containsPoint(mx, my)) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$creativeWingPageClick(MouseButtonEvent event, boolean doubleClick,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (event.isLeftMouse() && this instanceof ExpandedClientBridges.ExpandedScreenBridge bridge
                && bridge.genshincraft$handleWingHeaderClick(event.x(), event.y(), event.modifiers())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void genshincraft$creativeWingPageScroll(double mx, double my, double scrollX, double scrollY,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ExpandedClientBridges.ExpandedScreenBridge bridge
                && bridge.genshincraft$handleWingHeaderScroll(mx, my, scrollY)) {
            cir.setReturnValue(true);
        }
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 1)
    )
    private int genshincraft$creativeSwapPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 2)
    )
    private int genshincraft$creativeClonePickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 3)
    )
    private int genshincraft$creativeThrowPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 4)
    )
    private int genshincraft$creativeShiftClickIncrementCount(ItemStack carried) {
        int pick = StackLimitRules.getCreativePickCount(carried);
        if (pick <= 1) return 1;
        return Math.min(carried.getMaxStackSize(), carried.getCount() + pick);
    }

    @Redirect(
            method = "slotClicked",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I", ordinal = 6)
    )
    private int genshincraft$creativeEmptyCursorShiftPickCount(ItemStack stack) {
        return StackLimitRules.getCreativePickCount(stack);
    }
}
