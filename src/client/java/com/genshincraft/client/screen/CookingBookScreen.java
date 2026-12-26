package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Full-featured Genshin Cooking Recipe Book accessible right from any Furnace/Smoker [★ Recipes] button!
 * - Shows BOTH Unlocked and (optional) All 120 Genshin dishes with search bar, category filter, mouse-wheel paging,
 *   live inventory-availability green/red ingredient borders, and rich hover tooltips showing exact item names & counts!
 */
public class CookingBookScreen extends Screen {
    private static final int PER_PAGE = 5;

    private final Screen parent;
    private int categoryIdx = 0; // 0 = ALL, 1..5 = FoodDef.Category
    private boolean showAllRecipes = true; // Show ALL 120 recipes by default (Unlocked sorted first!) so nothing looks missing!
    private String searchQuery = "";
    private EditBox searchBox;
    private int page = 0;
    private boolean playedOpenSound = false;

    public CookingBookScreen(Screen parent) {
        super(Component.literal("GenshinCraft — Cooking Recipe Book"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (!playedOpenSound) {
            playedOpenSound = true;
            GenshinClientSounds.playUi(GenshinSounds.UI_COOK_OPEN);
        }
        populateWidgets();
    }

    @Override
    public void onClose() {
        GenshinClientSounds.playUi(GenshinSounds.UI_COOK_CLOSE);
        super.onClose();
    }

    private int panelW() { return Math.max(280, Math.min(454, this.width - 12)); }
    private int panelH() { return Math.max(210, Math.min(256, this.height - 12)); }

    private boolean isUnlocked(FoodDef d) {
        if (d.starterUnlocked()) return true;
        PlayerGenshinData data = ClientGenshinState.playerData;
        return data != null && data.unlockedRecipes.contains(d.id());
    }

    private List<FoodDef> filteredRecipes() {
        FoodDef.Category wanted = categoryIdx <= 0 ? null : FoodDef.Category.values()[(categoryIdx - 1) % FoodDef.Category.values().length];
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);

        List<FoodDef> out = new ArrayList<>();
        for (FoodDef d : FoodRegistry.allBaseDishes()) {
            boolean unl = isUnlocked(d);
            if (!showAllRecipes && !unl) continue;
            if (wanted != null && d.category() != wanted) continue;
            if (!q.isEmpty()) {
                StringBuilder hay = new StringBuilder();
                hay.append(d.displayName()).append(' ').append(d.effectSummary()).append(' ');
                for (String ing : d.vanillaIngredients()) {
                    Item it = FoodRegistry.itemForIngredientKey(ing);
                    hay.append(ing).append(' ').append(new ItemStack(it).getHoverName().getString()).append(' ');
                }
                for (FoodDef sp : FoodRegistry.specialtiesForBase(d.id())) {
                    hay.append(sp.displayName()).append(' ').append(sp.specialtyCharId()).append(' ');
                }
                if (!hay.toString().toLowerCase(Locale.ROOT).contains(q)) continue;
            }
            out.add(d);
        }
        out.sort((a, b) -> {
            int unlCmp = Boolean.compare(isUnlocked(b), isUnlocked(a)); // Unlocked recipes always appear first!
            if (unlCmp != 0) return unlCmp;
            int cmp = Integer.compare(b.rarity(), a.rarity());
            return cmp != 0 ? cmp : a.displayName().compareToIgnoreCase(b.displayName());
        });
        return out;
    }

    private String filterLabel() {
        if (categoryIdx <= 0) return "Type: ALL";
        return FoodDef.Category.values()[(categoryIdx - 1) % FoodDef.Category.values().length].label;
    }

    private void populateWidgets() {
        boolean hadFocus = searchBox != null && searchBox.isFocused();
        clearWidgets();
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        List<FoodDef> list = filteredRecipes();
        int totalPages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, totalPages - 1));

        searchBox = new EditBox(this.font, left + 8, top + 20, Math.max(90, pw - 216), 15, Component.literal("Search"));
        searchBox.setMaxLength(32);
        searchBox.setHint(Component.literal("Search dish or ingredient..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(v -> {
            if (!v.equals(searchQuery)) {
                searchQuery = v;
                page = 0;
                populateWidgets();
            }
        });
        addRenderableWidget(searchBox);
        if (hadFocus) {
            setFocused(searchBox);
            searchBox.setFocused(true);
        }

        addRenderableWidget(Button.builder(Component.literal(showAllRecipes ? "View: ALL" : "View: Owned"), b -> {
            showAllRecipes = !showAllRecipes;
            page = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + pw - 202, top + 19, 86, 17).build());

        addRenderableWidget(Button.builder(Component.literal(fit(filterLabel(), 102)), b -> {
            categoryIdx = (categoryIdx + 1) % (FoodDef.Category.values().length + 1);
            page = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + pw - 112, top + 19, 104, 17).build());

        int botY = top + ph - 22;
        addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> {
            page = (page - 1 + totalPages) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + 8, botY, 50, 17).build());

        addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
            page = (page + 1) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + 62, botY, 50, 17).build());

        addRenderableWidget(Button.builder(Component.literal("Back"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_COOK_CLOSE);
            if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
        }).bounds(left + pw - 58, botY, 50, 17).build());
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {}

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        g.fill(left, top, left + pw, top + ph, 0xF2141824);
        g.outline(left, top, pw, ph, 0xFFFFC857);

        PlayerGenshinData data = ClientGenshinState.playerData;
        Set<String> unlSet = data != null ? data.unlockedRecipes : FoodRegistry.starterRecipeIds();
        int unlockedCount = 0;
        for (FoodDef d : FoodRegistry.allBaseDishes()) {
            if (d.starterUnlocked() || unlSet.contains(d.id())) unlockedCount++;
        }
        g.text(font, fit("★ Genshin Furnace Cooking Recipes (" + unlockedCount + "/" + FoodRegistry.baseCount() + " Unlocked)", pw - 20),
                left + 10, top + 7, 0xFFFFD966, true);

        List<FoodDef> list = filteredRecipes();
        int totalPages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        int start = page * PER_PAGE;
        int rowY = top + 40;
        int rowH = Math.max(32, (ph - 67) / PER_PAGE);

        int mx = (this.minecraft != null && this.minecraft.getWindow() != null)
                ? (int) Math.round(this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow())) : -1000;
        int my = (this.minecraft != null && this.minecraft.getWindow() != null)
                ? (int) Math.round(this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow())) : -1000;
        List<String> hoverLines = null;

        for (int i = 0; i < PER_PAGE && (start + i) < list.size(); i++) {
            FoodDef dish = list.get(start + i);
            boolean unl = isUnlocked(dish);
            int y = rowY + i * rowH;
            int cardW = pw - 16;

            g.fill(left + 8, y, left + 8 + cardW, y + rowH - 3, unl ? 0xCC1B2236 : 0xCC18151E);
            g.outline(left + 8, y, cardW, rowH - 3, unl ? dish.rarityArgb() : 0xFF665566);

            // Official dish icon
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getFoodIcon(dish.id()), left + 12, y + 4, 0f, 0f, 22, 22, 22, 22);

            // Dish name & effect (left half)
            int ingAreaW = 104;
            int textMaxW = Math.max(80, cardW - ingAreaW - 44);
            String prefix = unl ? "" : "[Locked] ";
            String title = prefix + dish.displayName() + " (" + dish.rarity() + "★)";
            g.text(font, fit(title, textMaxW), left + 38, y + 3, unl ? dish.rarityArgb() : 0xFFAAA0B8, true);
            g.text(font, fit(dish.effectSummary(), textMaxW), left + 38, y + 13, unl ? 0xFF99FFBB : 0xFF889999, false);

            List<FoodDef> specs = FoodRegistry.specialtiesForBase(dish.id());
            if (!specs.isEmpty()) {
                FoodDef sp = specs.get(0);
                String cName = CharacterRegistry.exists(sp.specialtyCharId())
                        ? CharacterRegistry.get(sp.specialtyCharId()).displayName()
                        : sp.specialtyCharId();
                g.text(font, fit("★ " + cName + ": " + sp.displayName(), textMaxW), left + 38, y + 22, 0xFFFFD740, false);
            }

            if (mx >= left + 10 && mx <= left + 36 && my >= y + 2 && my <= y + rowH - 4) {
                hoverLines = new ArrayList<>();
                hoverLines.add(dish.displayName() + " (" + dish.rarity() + "★) — " + (unl ? "Unlocked" : "Find Scroll in Chests / Butcher"));
                hoverLines.add(dish.effectSummary());
                hoverLines.add("Place all ingredients in the 4 Furnace/Smoker slots + Fuel!");
            }

            // Right side: crisp vanilla Minecraft ingredient item icons (2-4 slots!) with inventory check + hover name!
            List<String> ings = dish.vanillaIngredients();
            int ixStart = left + 8 + cardW - Math.min(4, ings.size()) * 23 - 6;
            for (int k = 0; k < Math.min(4, ings.size()); k++) {
                Item item = FoodRegistry.itemForIngredientKey(ings.get(k));
                ItemStack stack = new ItemStack(item);
                int owned = (this.minecraft != null && this.minecraft.player != null)
                        ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), item) : 0;
                int bx = ixStart + k * 23;
                int by = y + (rowH - 3 - 20) / 2;
                g.fill(bx, by, bx + 20, by + 20, owned > 0 ? 0xCC12261C : 0xCC14141E);
                g.outline(bx, by, 20, 20, owned > 0 ? 0xFF55DD88 : 0xAA886677);
                g.fakeItem(stack, bx + 2, by + 2);
                if (mx >= bx && mx <= bx + 20 && my >= by && my <= by + 20) {
                    hoverLines = List.of(
                            stack.getHoverName().getString(),
                            "In Inventory: " + owned + (owned > 0 ? " (Have)" : " (Need 1)")
                    );
                }
            }
        }

        if (list.isEmpty()) {
            g.text(font, "No recipes match your filter/search.", left + 20, rowY + 18, 0xFFFFAA88, true);
        }

        String pageTxt = "Page " + (page + 1) + "/" + totalPages + " (" + list.size() + " dishes) · Scroll/Hover icons for names!";
        g.text(font, fit(pageTxt, pw - 180), left + 118, top + ph - 17, 0xFFCCCCCC, false);

        super.extractRenderState(g);

        if (hoverLines != null && !hoverLines.isEmpty()) {
            int maxW = 0;
            for (String line : hoverLines) maxW = Math.max(maxW, font.width(line));
            int tw = maxW + 10;
            int th = hoverLines.size() * 10 + 8;
            int tx = Math.min(this.width - tw - 4, mx + 10);
            int ty = Math.max(4, my - th - 4);
            g.fill(tx, ty, tx + tw, ty + th, 0xF0101420);
            g.outline(tx, ty, tw, th, 0xFFFFD966);
            for (int i = 0; i < hoverLines.size(); i++) {
                g.text(font, hoverLines.get(i), tx + 5, ty + 4 + i * 10, i == 0 ? 0xFFFFE066 : 0xFFD8E8FF, i == 0);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0.0) {
            List<FoodDef> list = filteredRecipes();
            int totalPages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
            if (totalPages > 1) {
                int dir = scrollY > 0 ? -1 : 1;
                page = (page + dir + totalPages) % totalPages;
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox != null && searchBox.isFocused()) {
            if (event.key() == 256) {
                searchBox.setFocused(false);
                return true;
            }
            if (searchBox.keyPressed(event)) return true;
        }
        return super.keyPressed(event);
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
