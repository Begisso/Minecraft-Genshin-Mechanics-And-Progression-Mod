package com.genshincraft.mixin.client;

import com.genshincraft.inventory.PagedChestMenuAccess;
import com.genshincraft.inventory.TripleChestRules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders crisp [1] [2] [3] page tabs (with golden occupancy indicators & hover tooltip) on the title bar
 * of tripled Small Chests (81 slots) and Double Chests (162 slots), plus click & scroll-wheel flipping!
 */
@Mixin(ContainerScreen.class)
public abstract class ContainerScreenMixin extends AbstractContainerScreen<ChestMenu> {

    protected ContainerScreenMixin(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Unique
    private void genshincraft$requestChestPage(int targetPage) {
        if (this.minecraft == null || this.minecraft.gameMode == null) return;
        if (!(this.menu instanceof PagedChestMenuAccess acc)) return;
        int clamped = TripleChestRules.clampPage(targetPage, acc.genshincraft$getTotalChestPages());
        if (clamped == acc.genshincraft$getChestPage()) return;
        this.minecraft.gameMode.handleInventoryButtonClick(
                this.menu.containerId, TripleChestRules.BTN_JUMP_PAGE_BASE + clamped);
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f));
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void genshincraft$renderChestPageTabs(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!(this.menu instanceof PagedChestMenuAccess acc)) return;
        int totalPages = acc.genshincraft$getTotalChestPages();
        if (totalPages <= 1) return;

        int curPage = acc.genshincraft$getChestPage();
        int mask = acc.genshincraft$getChestOccupancyMask();
        int mx = g.mouseX();
        int my = g.mouseY();
        int ty = TripleChestRules.pageTabY(this.topPos);

        for (int p = 0; p < totalPages; p++) {
            int tx = TripleChestRules.pageTabX(this.leftPos, this.imageWidth, totalPages, p);
            boolean active = (p == curPage);
            boolean occupied = TripleChestRules.isPageOccupied(mask, p);
            boolean hovered = mx >= tx && mx < tx + TripleChestRules.TAB_WIDTH
                    && my >= ty && my < ty + TripleChestRules.TAB_HEIGHT;

            int border = active ? 0xFFFFD866 : (hovered ? 0xFFB084F5 : (occupied ? 0xFF9C7A2E : 0xFF555555));
            int fill = active ? 0xFF3E2270 : (hovered ? 0xFF4B3378 : (occupied ? 0xFF2B2418 : 0xFF8B8B8B));
            g.fill(tx, ty, tx + TripleChestRules.TAB_WIDTH, ty + TripleChestRules.TAB_HEIGHT, border);
            g.fill(tx + 1, ty + 1, tx + TripleChestRules.TAB_WIDTH - 1, ty + TripleChestRules.TAB_HEIGHT - 1, fill);

            String num = String.valueOf(p + 1);
            int textCol = active ? 0xFFFFF099 : (occupied ? 0xFFFFD878 : 0xFF2A2A2A);
            int numX = tx + (TripleChestRules.TAB_WIDTH - this.font.width(num)) / 2;
            g.text(this.font, num, numX, ty + 2, textCol, active);

            // Crisp golden indicator pixel in top-right corner when a background page has items!
            if (occupied && !active) {
                g.fill(tx + TripleChestRules.TAB_WIDTH - 3, ty + 1, tx + TripleChestRules.TAB_WIDTH - 1, ty + 3, 0xFFFFD866);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.isLeftMouse() && this.menu instanceof PagedChestMenuAccess acc) {
            int totalPages = acc.genshincraft$getTotalChestPages();
            if (totalPages > 1) {
                int hit = TripleChestRules.hitPageTab(
                        event.x(), event.y(), this.leftPos, this.topPos, this.imageWidth, totalPages);
                if (hit >= 0) {
                    genshincraft$requestChestPage(hit);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (this.menu instanceof PagedChestMenuAccess acc && acc.genshincraft$getTotalChestPages() > 1) {
            if (TripleChestRules.isChestHeaderHovered(mx, my, this.leftPos, this.topPos, this.imageWidth)) {
                int delta = scrollY < 0 ? 1 : -1;
                int next = Math.floorMod(acc.genshincraft$getChestPage() + delta, acc.genshincraft$getTotalChestPages());
                genshincraft$requestChestPage(next);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }
}
