package com.genshincraft.client.screen;

import com.genshincraft.client.GenshinCraftClient;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.item.CraftableRecipeCatalog;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;

/**
 * In-game GenshinCraft Instructions & Visual Crafting Guide Screen:
 * - Tab 1 (Crafting Grid): Authentic 3x3 Minecraft Crafting Table Grids for ALL craftable GenshinCraft items
 *   with rendered ItemStack icons, Shaped/Shapeless badges, output arrows, and live hover tooltips!
 * - Tab 2 (Controls & Guide): Keybinds, Slot 1-4 rules, Progression Materials, Oculi & Fontaine/Kokomi/Vodyanitsa swimming.
 * - Tab 3 (Reactions): Complete reference including Sandstorm, Rimegrass (Rimequod/Rimeline/Galvanized), Root & Solidify, and Lunar reactions!
 */
public class InstructionsScreen extends Screen {
    private enum GuideTab {
        CRAFTING("Crafting Grid"),
        CONTROLS("Controls & Guide"),
        REACTIONS("Reactions");

        final String label;
        GuideTab(String label) { this.label = label; }
    }

    private static final int CARDS_PER_PAGE = 4; // 2x2 visual 3x3 crafting grid cards per page!

    private final Screen parent;
    private GuideTab activeTab = GuideTab.CRAFTING;
    private int page = 0;

    public InstructionsScreen(Screen parent) {
        super(Component.literal("GenshinCraft — Instructions & Crafting Guide"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        populateWidgets();
    }

    private int panelW() { return Math.max(320, Math.min(460, this.width - 14)); }
    private int panelH() { return Math.max(216, Math.min(266, this.height - 14)); }

    private int totalCraftPages() {
        int n = CraftableRecipeCatalog.allRecipes().size();
        return Math.max(1, (n + CARDS_PER_PAGE - 1) / CARDS_PER_PAGE);
    }

    private void populateWidgets() {
        clearWidgets();
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        // Top Tabs
        GuideTab[] tabs = GuideTab.values();
        int tabX = left + 10;
        int tabY = top + 20;
        int tabGap = 4;
        int tabW = (pw - 20 - tabGap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            GuideTab t = tabs[i];
            int bx = tabX + i * (tabW + tabGap);
            int bw = (i == tabs.length - 1) ? (left + pw - 10 - bx) : tabW;
            Button btn = Button.builder(Component.literal(t.label), b -> {
                activeTab = t;
                page = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                populateWidgets();
            }).bounds(bx, tabY, bw, 17).build();
            if (t == activeTab) btn.active = false;
            addRenderableWidget(btn);
        }

        int botY = top + ph - 23;
        if (activeTab == GuideTab.CRAFTING) {
            int pages = totalCraftPages();
            page = Math.max(0, Math.min(page, pages - 1));
            addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> {
                page = (page - 1 + pages) % pages;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                populateWidgets();
            }).bounds(left + 10, botY, 54, 17).build());
            addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
                page = (page + 1) % pages;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                populateWidgets();
            }).bounds(left + 68, botY, 54, 17).build());
        }

        addRenderableWidget(Button.builder(Component.literal(parent != null ? "Back" : "Close"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_CONFIRM);
            if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
        }).bounds(left + pw - 64, botY, 54, 17).build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (activeTab == GuideTab.CRAFTING && scrollY != 0) {
            int pages = totalCraftPages();
            page = (page + (scrollY < 0 ? 1 : -1) + pages) % pages;
            populateWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {}

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);
    }

    private int currentMouseX() {
        if (this.minecraft == null || this.minecraft.getWindow() == null) return -1000;
        return (int) Math.round(this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow()));
    }

    private int currentMouseY() {
        if (this.minecraft == null || this.minecraft.getWindow() == null) return -1000;
        return (int) Math.round(this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow()));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        g.fill(left, top, left + pw, top + ph, 0xF4141824);
        g.outline(left, top, pw, ph, 0xFFFFC857);

        g.text(font, "✦ GenshinCraft Instructions & Visual Crafting Guide", left + 10, top + 7, 0xFFFFD966, true);

        int bodyX = left + 10;
        int bodyY = top + 41;
        int bodyW = pw - 20;
        int bodyH = ph - 68;

        ItemStack hoveredStack = ItemStack.EMPTY;
        int mx = currentMouseX();
        int my = currentMouseY();

        switch (activeTab) {
            case CRAFTING -> hoveredStack = renderCraftingGridTab(g, bodyX, bodyY, bodyW, bodyH, mx, my);
            case CONTROLS -> renderControlsTab(g, bodyX, bodyY, bodyW, bodyH);
            case REACTIONS -> renderReactionsTab(g, bodyX, bodyY, bodyW, bodyH);
        }

        if (activeTab == GuideTab.CRAFTING) {
            String pg = "Page " + (page + 1) + "/" + totalCraftPages() + "  ·  Hover any grid slot for item details!";
            g.text(font, fit(pg, pw - 200), left + 128, top + ph - 18, 0xFFCCD6E8, false);
        } else {
            g.text(font, fit("Tip: Use /genshin guide anytime or click [Guide] in Character Menu [C]", pw - 86),
                    left + 10, top + ph - 18, 0xFFAAC2DF, false);
        }

        super.extractRenderState(g);

        // Render floating hover tooltip above widgets so hovered 3x3 items show full descriptions!
        if (!hoveredStack.isEmpty()) {
            renderItemHoverTooltip(g, hoveredStack, mx, my);
        }
    }

    private ItemStack renderCraftingGridTab(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
        List<CraftableRecipeCatalog.RecipeCard> all = CraftableRecipeCatalog.allRecipes();
        int start = page * CARDS_PER_PAGE;
        int colGap = 6;
        int rowGap = 5;
        int cardW = (w - colGap) / 2;
        int cardH = (h - rowGap) / 2;
        ItemStack hovered = ItemStack.EMPTY;

        for (int i = 0; i < CARDS_PER_PAGE && (start + i) < all.size(); i++) {
            CraftableRecipeCatalog.RecipeCard card = all.get(start + i);
            int col = i % 2;
            int row = i / 2;
            int cx = x + col * (cardW + colGap);
            int cy = y + row * (cardH + rowGap);

            g.fill(cx, cy, cx + cardW, cy + cardH, 0xCC1B2236);
            g.outline(cx, cy, cardW, cardH, card.accentArgb());

            // Title + Shaped/Shapeless badge
            String badge = card.shapeless() ? "Shapeless" : "3×3";
            int badgeW = font.width(badge) + 6;
            g.text(font, fit(card.title(), cardW - badgeW - 12), cx + 6, cy + 4, card.accentArgb(), true);
            int bx = cx + cardW - badgeW - 4;
            g.fill(bx, cy + 3, bx + badgeW, cy + 12, card.shapeless() ? 0xAA3A2B55 : 0xAA253852);
            g.text(font, badge, bx + 3, cy + 4, card.shapeless() ? 0xFFE0B8FF : 0xFF9CE4FF, false);

            // Authentic 3x3 Crafting Table Grid (18x18 recessed slots)
            int slotSz = 18;
            int gridX = cx + 6;
            int gridY = cy + 15;
            g.fill(gridX - 1, gridY - 1, gridX + slotSz * 3 + 1, gridY + slotSz * 3 + 1, 0xFF0E121C);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    int sx = gridX + c * slotSz;
                    int sy = gridY + r * slotSz;
                    Item ing = card.grid9()[r * 3 + c];
                    boolean isHov = mx >= sx && mx < sx + slotSz && my >= sy && my < sy + slotSz;
                    g.fill(sx, sy, sx + slotSz, sy + slotSz, isHov ? 0xFF334466 : 0xFF1D2433);
                    g.outline(sx, sy, slotSz, slotSz, isHov ? 0xFFFFE47A : 0xFF475570);
                    if (ing != null) {
                        ItemStack stack = new ItemStack(ing);
                        g.fakeItem(stack, sx + 1, sy + 1);
                        if (isHov) hovered = stack;
                    }
                }
            }

            // Crafting Arrow + Output Slot
            int arrowX = gridX + slotSz * 3 + 7;
            int arrowY = gridY + slotSz + 5;
            g.text(font, "➔", arrowX, arrowY, 0xFFFFD966, true);

            int outSz = 22;
            int outX = arrowX + 16;
            int outY = gridY + (slotSz * 3 - outSz) / 2;
            boolean outHov = mx >= outX && mx < outX + outSz && my >= outY && my < outY + outSz;
            g.fill(outX, outY, outX + outSz, outY + outSz, outHov ? 0xFF3C4C6E : 0xFF232B3E);
            g.outline(outX, outY, outSz, outSz, outHov ? 0xFFFFFFFF : card.accentArgb());
            ItemStack outStack = new ItemStack(card.output(), card.outputCount());
            g.fakeItem(outStack, outX + 3, outY + 3);
            if (outHov) hovered = outStack;

            // Right-of-output quick description lines (or below grid if narrow)
            int descX = outX + outSz + 6;
            int descW = (cx + cardW - 5) - descX;
            if (descW >= 54) {
                drawWrapped(g, card.description(), descX, gridY + 2, descW, 5, 0xFFCFD8EA);
            } else {
                drawWrapped(g, card.description(), cx + 6, gridY + slotSz * 3 + 3, cardW - 12, 2, 0xFFCFD8EA);
            }
        }
        return hovered;
    }

    private void renderControlsTab(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xCC161C2C);
        g.outline(x, y, w, h, 0x885577AA);

        String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        String menuKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_CHAR_MENU, "C");
        String wishKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_WISH_MENU, "J");

        String[][] rows = {
                {"Hotbar 1-4:", "Party Combat Slots (cannot break blocks on 1-4; use 5-9 to mine!)"},
                {"Combat:", "Tap LMB = Normal · Hold LMB = Charged / Bow Aim (Headshot = CRIT!) · Air LMB (2+ blocks) = Plunge"},
                {"Abilities:", "[" + skillKey + "] Elemental Skill (Tap/Hold) · [" + burstKey + "] Elemental Burst · [Shift] Dash/Sprint"},
                {"Menus:", "[" + menuKey + "] Character/Party/Gear · [" + wishKey + "] or Right-Click Intertwined Fate = Wish Menu"},
                {"Inventory:", "Tripled Bag (108 slots = 3×36) + Unlimited item stacks (durability items stay 1)!"},
                {"Oculi:", "Spawn ANYWHERE: caves, underwater, under/above lava, peaks, trees, villages & CHESTS!"},
                {"Water Passives:", "All Fontaine units + Kokomi + Vodyanitsa breathe underwater & High-Jump out of water!"},
                {"Progression:", "Gold = Mora · Quartz = 20k Char EXP · Redstone = 10k Art EXP · Amethyst = 10× Wpn/Art EXP"},
                {"Endgame:", "Glowstone = Wpn EXP · Nether Star = Lv.95/100 Break · Dragon Head = Lv.10 Talent Crown"}
        };

        int cy = y + 7;
        for (String[] r : rows) {
            if (cy + 15 > y + h) break;
            g.text(font, r[0], x + 8, cy, 0xFFFFD966, true);
            int lw = font.width(r[0]) + 14;
            int lines = drawWrapped(g, r[1], x + lw, cy, w - lw - 8, 2, 0xFFDCE6F5);
            cy += Math.max(14, lines * 10 + 5);
        }
    }

    private void renderReactionsTab(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xCC161C2C);
        g.outline(x, y, w, h, 0x8870E8C8);

        String[][] rx = {
                {"Photo Reactions (Light):", "0xFFFFF2A6",
                        "Hydro=Dispersion (6-el Swirl L->R) · Pyro=Infrared (3x 1s 3xBurn AoE) · Electro=Ultraviolet (UV glow +30%+0.03%EM el DMG) · Dendro=Photosynthesis (3s 10% DMG) / Bloom Growth (+50% vol/DMG) · Cryo=Luminescence (pacify; only Transformative DMG +50%) · Geo Crystal=Diffraction · Abyss=Purify (1.5x)!"},
                {"Abyss Reactions (Void):", "0xFF9C66FF",
                        "Pyro=Corrupt (purple scorch 3x Burn dur) · Electro=Absorb (2-mob chain <=2m + Overload collision) · Dendro=Wither (0.5x Burn, 2x dur, infectious) · Cryo=Disrupt (+60% taken, CC-immune, +100% Cryo dealt) · Hydro=Replica (purple Hydro clone) · Geo/Anemo=Crystallize/Swirl!"},
                {"Sandstorm (Anemo + Geo Crystal):", "0xFFE8B94A",
                        "Anemo near Geo Crystallize shards turns crystals into a static Geo tornado dealing periodical Geo DMG!"},
                {"Rimegrass (Dendro + Cryo):", "0xFF76F5DA",
                        "Rimequod (Dendro->Cryo): 6s frost-thorn snare (-30% RES) + bloom · Rimeline (Cryo->Dendro): 10s Sporefield + Electro Galvanized (x3)!"},
                {"Root & Solidify (Geo + Dendro):", "0xFFFFCC33",
                        "Root: 0.5x Burning Geo DMG + 2x Freeze Slow + earthy tan · Solidify (Geo->Bloom): Golden Mine (2x life/cap, 2x DMG, 0.5x radius)!"},
                {"Lunar & Classic Reactions:", "0xFFA8FFF4",
                        "Lunar-Bloom/Charged/Crystallize + Vaporize, Melt, Overloaded, Superconduct, Electro-Charged, Freeze, Swirl, Quicken."}
        };

        int cy = y + 5;
        for (String[] item : rx) {
            if (cy + 14 > y + h) break;
            int col = (int) Long.parseLong(item[1].substring(2), 16);
            g.text(font, item[0], x + 8, cy, col, true);
            int maxL = item[0].startsWith("Photo") || item[0].startsWith("Abyss") ? 3 : 2;
            int lines = drawWrapped(g, item[2], x + 12, cy + 9, w - 20, maxL, 0xFFDCE4F2);
            cy += 10 + lines * 9 + 3;
        }
    }

    private void renderItemHoverTooltip(GuiGraphicsExtractor g, ItemStack stack, int mx, int my) {
        if (this.minecraft == null) return;
        List<Component> lines = stack.getTooltipLines(
                Item.TooltipContext.of(this.minecraft.level),
                this.minecraft.player,
                TooltipFlag.NORMAL);
        if (lines.isEmpty()) return;

        int maxW = 0;
        List<String> rendered = new ArrayList<>(lines.size());
        for (Component c : lines) {
            String s = c.getString();
            rendered.add(s);
            maxW = Math.max(maxW, font.width(s));
        }
        int pad = 5;
        int boxW = Math.min(this.width - 12, maxW + pad * 2);
        int boxH = lines.size() * 10 + pad * 2;
        int tx = mx + 10;
        int ty = my - 8;
        if (tx + boxW > this.width - 4) tx = Math.max(4, mx - boxW - 10);
        if (ty + boxH > this.height - 4) ty = Math.max(4, this.height - boxH - 4);
        if (ty < 4) ty = 4;

        g.fill(tx, ty, tx + boxW, ty + boxH, 0xF5100C1E);
        g.outline(tx, ty, boxW, boxH, 0xCC9A6BFF);
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            int rgb = c.getStyle().getColor() != null ? (0xFF000000 | c.getStyle().getColor().getValue()) : (i == 0 ? 0xFFFFFFFF : 0xFFC0C8D8);
            g.text(font, fit(rendered.get(i), boxW - pad * 2), tx + pad, ty + pad + i * 10, rgb, i == 0);
        }
    }

    private int drawWrapped(GuiGraphicsExtractor g, String text, int x, int y, int maxW, int maxLines, int color) {
        if (text == null || text.isEmpty() || maxW <= 8) return 0;
        String[] words = text.split(" ");
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            String cand = cur.isEmpty() ? word : (cur + " " + word);
            if (font.width(cand) <= maxW) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                if (!cur.isEmpty()) lines.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
                if (lines.size() >= maxLines - 1) break;
            }
        }
        if (!cur.isEmpty() && lines.size() < maxLines) {
            lines.add(fit(cur.toString(), maxW));
        }
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), x, y + i * 9, color, false);
        }
        return lines.size();
    }

    private String fit(String s, int maxPx) {
        if (s == null || s.isEmpty() || maxPx <= 0) return "";
        if (this.font == null || this.font.width(s) <= maxPx) return s;
        String ell = "...";
        int ew = this.font.width(ell);
        if (maxPx <= ew) return this.font.plainSubstrByWidth(s, maxPx);
        return this.font.plainSubstrByWidth(s, maxPx - ew) + ell;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
