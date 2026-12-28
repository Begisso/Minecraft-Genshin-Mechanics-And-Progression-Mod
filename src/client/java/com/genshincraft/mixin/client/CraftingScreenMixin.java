package com.genshincraft.mixin.client;

import com.genshincraft.client.screen.InstructionsScreen;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.client.ui.ClientRecipeGridTooltip;
import com.genshincraft.item.CraftableRecipeCatalog;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Adds a live visual 3x3 GenshinCraft Recipe Grid tip bar right above the Minecraft Crafting Table
 * (anchored cleanly to {@code leftPos}/{@code topPos} so it NEVER overlaps Bag II/III wings or vanilla Recipe Book!)
 * plus a one-click [All Grids] button opening {@link InstructionsScreen} directly on the Crafting Grid tab.
 */
@Mixin(CraftingScreen.class)
public abstract class CraftingScreenMixin extends AbstractRecipeBookScreen<CraftingMenu> {
    @Unique
    private static boolean genshincraft$tipOpen = false;

    @Unique
    private static int genshincraft$recipeIdx = 1; // Defaults directly to Statue of the Seven!

    @Unique
    private Button genshincraft$toggleTipBtn;

    @Unique
    private Button genshincraft$allGridsBtn;

    @Unique
    private Button genshincraft$prevBtn;

    @Unique
    private Button genshincraft$nextBtn;

    protected CraftingScreenMixin(CraftingMenu menu, RecipeBookComponent<?> recipeBook, Inventory inv, Component title) {
        super(menu, recipeBook, inv, title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void genshincraft$addCraftingTipControls(CallbackInfo ci) {
        int bx = this.leftPos;
        int by = Math.max(4, this.topPos - 19);

        this.genshincraft$toggleTipBtn = Button.builder(Component.literal("★ Genshin Grid"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            // If window is too short to show the 76px strip above the Crafting Table, open full InstructionsScreen!
            if (this.topPos < 86) {
                if (this.minecraft != null) this.minecraft.gui.setScreen(new InstructionsScreen(this));
            } else {
                genshincraft$tipOpen = !genshincraft$tipOpen;
            }
        }).bounds(bx, by, 100, 17).build();
        this.addRenderableWidget(this.genshincraft$toggleTipBtn);

        this.genshincraft$allGridsBtn = Button.builder(Component.literal("All Grids"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            if (this.minecraft != null) this.minecraft.gui.setScreen(new InstructionsScreen(this));
        }).bounds(bx + 104, by, 72, 17).build();
        this.addRenderableWidget(this.genshincraft$allGridsBtn);

        this.genshincraft$prevBtn = Button.builder(Component.literal("<"), b -> {
            List<CraftableRecipeCatalog.RecipeCard> all = CraftableRecipeCatalog.allRecipes();
            if (!all.isEmpty()) {
                genshincraft$recipeIdx = (genshincraft$recipeIdx - 1 + all.size()) % all.size();
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            }
        }).bounds(bx + 4, Math.max(4, this.topPos - 80), 16, 15).build();
        this.addRenderableWidget(this.genshincraft$prevBtn);

        this.genshincraft$nextBtn = Button.builder(Component.literal(">"), b -> {
            List<CraftableRecipeCatalog.RecipeCard> all = CraftableRecipeCatalog.allRecipes();
            if (!all.isEmpty()) {
                genshincraft$recipeIdx = (genshincraft$recipeIdx + 1) % all.size();
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            }
        }).bounds(bx + this.imageWidth - 20, Math.max(4, this.topPos - 80), 16, 15).build();
        this.addRenderableWidget(this.genshincraft$nextBtn);

        genshincraft$syncTipButtonPositions();
    }

    @Unique
    private void genshincraft$syncTipButtonPositions() {
        boolean showInline = genshincraft$tipOpen && this.topPos >= 86;
        int panelTop = Math.max(4, this.topPos - 84);
        int barY = showInline ? Math.max(2, panelTop - 19) : Math.max(4, this.topPos - 19);

        if (this.genshincraft$toggleTipBtn != null) {
            this.genshincraft$toggleTipBtn.setPosition(this.leftPos, barY);
            this.genshincraft$toggleTipBtn.setMessage(Component.literal(showInline ? "★ Hide Grid" : "★ Genshin Grid"));
        }
        if (this.genshincraft$allGridsBtn != null) {
            this.genshincraft$allGridsBtn.setPosition(this.leftPos + 104, barY);
        }
        if (this.genshincraft$prevBtn != null) {
            this.genshincraft$prevBtn.setVisible(showInline);
            this.genshincraft$prevBtn.setPosition(this.leftPos + 4, panelTop + 3);
        }
        if (this.genshincraft$nextBtn != null) {
            this.genshincraft$nextBtn.setVisible(showInline);
            this.genshincraft$nextBtn.setPosition(this.leftPos + this.imageWidth - 20, panelTop + 3);
        }
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void genshincraft$drawInlineCraftingGridTip(GuiGraphicsExtractor g, CallbackInfo ci) {
        genshincraft$syncTipButtonPositions();
        boolean showInline = genshincraft$tipOpen && this.topPos >= 86;
        if (!showInline) return;

        List<CraftableRecipeCatalog.RecipeCard> all = CraftableRecipeCatalog.allRecipes();
        if (all.isEmpty()) return;
        int idx = Math.floorMod(genshincraft$recipeIdx, all.size());
        CraftableRecipeCatalog.RecipeCard card = all.get(idx);

        int px = this.leftPos;
        int pw = this.imageWidth;
        int ph = 80;
        int py = Math.max(4, this.topPos - ph - 4);

        g.fill(px, py, px + pw, py + ph, 0xEE141824);
        g.outline(px, py, pw, ph, card.accentArgb());

        String title = card.title() + " (" + (idx + 1) + "/" + all.size() + ")";
        int maxTitleW = pw - 48;
        if (this.font.width(title) > maxTitleW) {
            title = this.font.plainSubstrByWidth(title, Math.max(10, maxTitleW - 8)) + "..";
        }
        int tx = px + (pw - this.font.width(title)) / 2;
        g.text(this.font, title, tx, py + 7, card.accentArgb(), true);

        int mx = (this.minecraft != null && this.minecraft.getWindow() != null)
                ? (int) Math.round(this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow())) : -1000;
        int my = (this.minecraft != null && this.minecraft.getWindow() != null)
                ? (int) Math.round(this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow())) : -1000;

        int gridX = px + (pw - ClientRecipeGridTooltip.interactiveGridWidth()) / 2;
        int gridY = py + 21;
        ItemStack hovered = ClientRecipeGridTooltip.drawInteractiveGrid(g, this.font, card, gridX, gridY, mx, my);
        if (!hovered.isEmpty()) {
            ClientRecipeGridTooltip.drawMiniItemTooltip(g, this.font, hovered, mx, my, this.width, this.height);
        }
    }
}
