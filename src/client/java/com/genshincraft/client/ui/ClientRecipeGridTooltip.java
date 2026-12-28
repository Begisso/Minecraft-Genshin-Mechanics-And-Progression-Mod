package com.genshincraft.client.ui;

import com.genshincraft.item.CraftableRecipeCatalog;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Client-side visual 3x3 Crafting Grid renderer used BOTH:
 * 1) Inside item hover tooltips (via {@code ClientTooltipComponentCallback} on any craftable GenshinCraft item), AND
 * 2) Embedded inline as interactive crafting tips inside StatueOfSevenScreen, WishScreen, and CraftingScreenMixin!
 */
public final class ClientRecipeGridTooltip implements ClientTooltipComponent {
    private static final int SLOT_SZ = 18;
    private static final int HEADER_H = 11;
    private static final int OUT_SZ = 22;
    private static final int GRID_W = SLOT_SZ * 3; // 54px
    private static final int TOTAL_W = GRID_W + 24 + OUT_SZ + 6; // 106px
    private static final int TOTAL_H = HEADER_H + GRID_W + 4; // 69px

    private final CraftableRecipeCatalog.RecipeCard card;

    public ClientRecipeGridTooltip(CraftableRecipeCatalog.RecipeCard card) {
        this.card = card;
    }

    private String headerText() {
        return card.shapeless() ? "✦ Craft (Shapeless):" : "✦ Craft (3×3 Grid):";
    }

    @Override
    public int getWidth(Font font) {
        return Math.max(TOTAL_W, font.width(headerText()) + 4);
    }

    @Override
    public int getHeight(Font font) {
        return TOTAL_H;
    }

    @Override
    public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
        g.text(font, headerText(), x, y + 1, card.accentArgb(), true);
        g.text(font, "➔", x + GRID_W + 7, y + HEADER_H + SLOT_SZ + 5, 0xFFFFD966, true);
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
        drawGridSlotsOnly(g, font, card, x, y + HEADER_H, -1000, -1000);
    }

    /**
     * Draws a complete interactive 3x3 Crafting Grid tip (slots + real items + arrow + output slot)
     * at {@code (gridX, gridY)} and returns whichever {@link ItemStack} the cursor is hovering over (or EMPTY).
     */
    public static ItemStack drawInteractiveGrid(GuiGraphicsExtractor g, Font font,
                                                CraftableRecipeCatalog.RecipeCard card,
                                                int gridX, int gridY, int mx, int my) {
        ItemStack hovered = drawGridSlotsOnly(g, font, card, gridX, gridY, mx, my);
        g.text(font, "➔", gridX + GRID_W + 7, gridY + SLOT_SZ + 5, 0xFFFFD966, true);
        return hovered;
    }

    /** Exact pixel width of {@link #drawInteractiveGrid} (54px grid + arrow + 22px output = 98px). */
    public static int interactiveGridWidth() {
        return GRID_W + 22 + OUT_SZ; // 98px
    }

    /** Exact pixel height of {@link #drawInteractiveGrid} (54px). */
    public static int interactiveGridHeight() {
        return GRID_W; // 54px
    }

    private static ItemStack drawGridSlotsOnly(GuiGraphicsExtractor g, Font font,
                                               CraftableRecipeCatalog.RecipeCard card,
                                               int gridX, int gridY, int mx, int my) {
        ItemStack hovered = ItemStack.EMPTY;
        g.fill(gridX - 1, gridY - 1, gridX + GRID_W + 1, gridY + GRID_W + 1, 0xFF0E121C);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                int sx = gridX + c * SLOT_SZ;
                int sy = gridY + r * SLOT_SZ;
                Item ing = card.grid9()[r * 3 + c];
                boolean isHov = mx >= sx && mx < sx + SLOT_SZ && my >= sy && my < sy + SLOT_SZ;
                g.fill(sx, sy, sx + SLOT_SZ, sy + SLOT_SZ, isHov ? 0xFF334466 : 0xFF1D2433);
                g.outline(sx, sy, SLOT_SZ, SLOT_SZ, isHov ? 0xFFFFE47A : 0xFF475570);
                if (ing != null) {
                    ItemStack stack = new ItemStack(ing);
                    g.fakeItem(stack, sx + 1, sy + 1);
                    if (isHov) hovered = stack;
                }
            }
        }

        int outX = gridX + GRID_W + 22;
        int outY = gridY + (GRID_W - OUT_SZ) / 2;
        boolean outHov = mx >= outX && mx < outX + OUT_SZ && my >= outY && my < outY + OUT_SZ;
        g.fill(outX, outY, outX + OUT_SZ, outY + OUT_SZ, outHov ? 0xFF3C4C6E : 0xFF232B3E);
        g.outline(outX, outY, OUT_SZ, OUT_SZ, outHov ? 0xFFFFFFFF : card.accentArgb());
        ItemStack outStack = new ItemStack(card.output(), card.outputCount());
        g.fakeItem(outStack, outX + 3, outY + 3);
        if (outHov) hovered = outStack;

        return hovered;
    }

    /** Renders a crisp floating name tooltip box for an item hovered inside an embedded crafting grid. */
    public static void drawMiniItemTooltip(GuiGraphicsExtractor g, Font font, ItemStack stack,
                                           int mx, int my, int screenW, int screenH) {
        if (stack == null || stack.isEmpty()) return;
        String name = stack.getHoverName().getString();
        int tw = font.width(name) + 10;
        int th = 16;
        int tx = mx + 10;
        int ty = my - 10;
        if (tx + tw > screenW - 4) tx = Math.max(4, mx - tw - 10);
        if (ty + th > screenH - 4) ty = Math.max(4, screenH - th - 4);
        if (ty < 4) ty = 4;
        g.fill(tx, ty, tx + tw, ty + th, 0xF5100C1E);
        g.outline(tx, ty, tw, th, 0xFFFFD966);
        g.text(font, name, tx + 5, ty + 4, 0xFFFFFFFF, true);
    }
}
