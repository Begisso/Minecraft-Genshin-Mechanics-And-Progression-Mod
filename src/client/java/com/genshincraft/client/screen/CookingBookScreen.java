package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Razor-sharp Genshin Cooking Recipe Book accessible right from any Furnace/Smoker [Cook] button!
 * Displays all unlocked Genshin dishes, their official icons, exact 2-4 vanilla Minecraft ingredient icons,
 * combat/recovery effects, and matching Character Specialty Dishes!
 */
public class CookingBookScreen extends Screen {
    private static final int PER_PAGE = 5;

    private final Screen parent;
    private int categoryIdx = 0; // 0 = ALL, 1..5 = FoodDef.Category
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

    private int panelW() { return Math.max(260, Math.min(440, this.width - 14)); }
    private int panelH() { return Math.max(200, Math.min(252, this.height - 14)); }

    private List<FoodDef> filteredUnlocked() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        Set<String> unlocked = data != null ? data.unlockedRecipes : FoodRegistry.starterRecipeIds();
        FoodDef.Category wanted = categoryIdx <= 0 ? null : FoodDef.Category.values()[(categoryIdx - 1) % FoodDef.Category.values().length];

        List<FoodDef> out = new ArrayList<>();
        for (FoodDef d : FoodRegistry.allBaseDishes()) {
            if (!unlocked.contains(d.id()) && !d.starterUnlocked()) continue;
            if (wanted != null && d.category() != wanted) continue;
            out.add(d);
        }
        out.sort((a, b) -> {
            int cmp = Integer.compare(b.rarity(), a.rarity());
            return cmp != 0 ? cmp : a.displayName().compareToIgnoreCase(b.displayName());
        });
        return out;
    }

    private String filterLabel() {
        if (categoryIdx <= 0) return "Filter: ALL";
        return FoodDef.Category.values()[(categoryIdx - 1) % FoodDef.Category.values().length].label;
    }

    private void populateWidgets() {
        clearWidgets();
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        List<FoodDef> list = filteredUnlocked();
        int totalPages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, totalPages - 1));

        addRenderableWidget(Button.builder(Component.literal(fit(filterLabel(), 102)), b -> {
            categoryIdx = (categoryIdx + 1) % (FoodDef.Category.values().length + 1);
            page = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + pw - 116, top + 6, 110, 17).build());

        int botY = top + ph - 23;
        addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> {
            page = (page - 1 + totalPages) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + 8, botY, 54, 17).build());

        addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
            page = (page + 1) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(left + 66, botY, 54, 17).build());

        addRenderableWidget(Button.builder(Component.literal("Back"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_COOK_CLOSE);
            if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
        }).bounds(left + pw - 62, botY, 54, 17).build());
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
        int unlockedCount = data != null ? data.unlockedRecipes.size() : FoodRegistry.starterRecipeIds().size();
        g.text(font, fit("Genshin Cooking Recipes (" + unlockedCount + "/" + FoodRegistry.baseCount() + ")", pw - 130),
                left + 10, top + 9, 0xFFFFD966, true);
        g.text(font, fit("Place vanilla ingredients into the 4 Furnace/Smoker slots! Cook with matching character for 25% Specialty Dish.", pw - 20),
                left + 10, top + 25, 0xFFB8D8F0, false);

        List<FoodDef> list = filteredUnlocked();
        int totalPages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        int start = page * PER_PAGE;
        int rowY = top + 39;
        int rowH = Math.max(30, (ph - 68) / PER_PAGE);

        for (int i = 0; i < PER_PAGE && (start + i) < list.size(); i++) {
            FoodDef dish = list.get(start + i);
            int y = rowY + i * rowH;
            int cardW = pw - 16;

            g.fill(left + 8, y, left + 8 + cardW, y + rowH - 3, 0xCC1B2236);
            g.outline(left + 8, y, cardW, rowH - 3, dish.rarityArgb());

            // Official dish icon
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getFoodIcon(dish.id()), left + 12, y + 4, 0f, 0f, 22, 22, 22, 22);

            // Dish name & effect (left half)
            int ingAreaW = 114;
            int textMaxW = Math.max(80, cardW - ingAreaW - 44);
            String title = dish.displayName() + " (" + dish.rarity() + "★)";
            g.text(font, fit(title, textMaxW), left + 38, y + 3, dish.rarityArgb(), true);
            g.text(font, fit(dish.effectSummary(), textMaxW), left + 38, y + 13, 0xFF99FFBB, false);

            List<FoodDef> specs = FoodRegistry.specialtiesForBase(dish.id());
            if (!specs.isEmpty()) {
                FoodDef sp = specs.get(0);
                String cName = CharacterRegistry.exists(sp.specialtyCharId())
                        ? CharacterRegistry.get(sp.specialtyCharId()).displayName()
                        : sp.specialtyCharId();
                g.text(font, fit("★ " + cName + ": " + sp.displayName(), textMaxW), left + 38, y + 22, 0xFFFFD740, false);
            }

            // Right side: crisp vanilla Minecraft ingredient item icons (2-4 slots!)
            List<String> ings = dish.vanillaIngredients();
            int ixStart = left + 8 + cardW - Math.min(4, ings.size()) * 24 - 6;
            for (int k = 0; k < Math.min(4, ings.size()); k++) {
                Item item = FoodRegistry.itemForIngredientKey(ings.get(k));
                int bx = ixStart + k * 24;
                int by = y + (rowH - 3 - 20) / 2;
                g.fill(bx, by, bx + 20, by + 20, 0xCC101420);
                g.outline(bx, by, 20, 20, 0x887788AA);
                g.fakeItem(new ItemStack(item), bx + 2, by + 2);
            }
        }

        String pageTxt = "Page " + (page + 1) + "/" + totalPages + "  |  Find Recipe Scrolls in Chests & Cook (Butcher) Villagers!";
        g.text(font, fit(pageTxt, pw - 196), left + 126, top + ph - 18, 0xFFCCCCCC, false);

        super.extractRenderState(g);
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
