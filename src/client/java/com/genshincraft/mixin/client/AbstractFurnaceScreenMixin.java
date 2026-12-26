package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.inventory.ExpandedClientBridges;
import com.genshincraft.client.screen.CookingBookScreen;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enhances the vanilla Furnace / Smoker GUI cleanly:
 * - Draws recessed vanilla-style slot boxes for our 3 extra culinary ingredient slots (37,17), (18,17), (37,36)
 * - Moves vanilla Recipe Book button to (leftPos + 10, topPos + 52)
 * - Adds a prominent golden [★ Recipes] button (kept aligned with leftPos even when Recipe Book toggles!)
 *   AND a quick Genshin Cooking header button when the vanilla Recipe Book is open so Genshin Cooking recipes are
 *   always one click away and impossible to miss!
 * - Shows a live Genshin Dish match preview icon + name/effect when ingredients match a recipe!
 */
@Mixin(AbstractFurnaceScreen.class)
public abstract class AbstractFurnaceScreenMixin<T extends AbstractFurnaceMenu> extends AbstractRecipeBookScreen<T> {
    @Unique
    private Button genshincraft$cookButton;

    @Unique
    private Button genshincraft$recipeBookGenshinBtn;

    protected AbstractFurnaceScreenMixin(T menu, RecipeBookComponent<?> recipeBook, Inventory inv, Component title) {
        super(menu, recipeBook, inv, title);
    }

    @Inject(method = "getRecipeBookButtonPosition", at = @At("HEAD"), cancellable = true)
    private void genshincraft$moveRecipeBookButtonClearOfSlots(CallbackInfoReturnable<ScreenPosition> cir) {
        cir.setReturnValue(new ScreenPosition(this.leftPos + 10, this.topPos + 52));
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void genshincraft$addCookingBookButton(CallbackInfo ci) {
        this.genshincraft$cookButton = Button.builder(Component.literal("★ Recipes"), b -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new CookingBookScreen(this));
            }
        }).bounds(this.leftPos + 114, this.topPos + 56, 56, 17).build();
        this.addRenderableWidget(this.genshincraft$cookButton);

        this.genshincraft$recipeBookGenshinBtn = Button.builder(Component.literal("★ Genshin Cooking Recipes"), b -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new CookingBookScreen(this));
            }
        }).bounds(this.leftPos - 148, this.topPos - 20, 146, 18).build();
        this.genshincraft$recipeBookGenshinBtn.setVisible(false);
        this.addRenderableWidget(this.genshincraft$recipeBookGenshinBtn);
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void genshincraft$drawExtraFurnaceSlotsAndPreview(GuiGraphicsExtractor g, CallbackInfo ci) {
        // Keep buttons perfectly anchored to leftPos / topPos even when vanilla Recipe Book toggles!
        if (this.genshincraft$cookButton != null) {
            this.genshincraft$cookButton.setPosition(this.leftPos + 114, this.topPos + 56);
        }
        boolean rbOpen = (this instanceof ExpandedClientBridges.RecipeBookScreenBridge rb)
                && rb.genshincraft$isRecipeBookVisible();
        if (this.genshincraft$recipeBookGenshinBtn != null) {
            this.genshincraft$recipeBookGenshinBtn.setVisible(rbOpen);
            if (rbOpen) {
                this.genshincraft$recipeBookGenshinBtn.setPosition(Math.max(4, this.leftPos - 150), Math.max(4, this.topPos - 20));
            }
        }

        // Draw vanilla-style recessed 18x18 slot backgrounds for extra ingredient slots 3, 4, 5!
        drawRecessedSlot(g, this.leftPos + 36, this.topPos + 16);
        drawRecessedSlot(g, this.leftPos + 17, this.topPos + 16);
        drawRecessedSlot(g, this.leftPos + 36, this.topPos + 35);

        // Live Genshin Dish match preview in the upper-right empty space (146, 17)!
        if (this.menu.slots.size() >= 42) {
            ItemStack s0 = this.menu.slots.get(0).getItem();
            ItemStack s3 = this.menu.slots.get(39).getItem();
            ItemStack s4 = this.menu.slots.get(40).getItem();
            ItemStack s5 = this.menu.slots.get(41).getItem();
            if (!s3.isEmpty() || !s4.isEmpty() || !s5.isEmpty()) {
                FoodDef match = FoodRegistry.matchFurnaceSlots(s0, s3, s4, s5);
                if (match != null) {
                    PlayerGenshinData data = ClientGenshinState.playerData;
                    boolean unlocked = match.starterUnlocked()
                            || (data != null && data.unlockedRecipes.contains(match.id()));
                    int px = this.leftPos + 146;
                    int py = this.topPos + 17;
                    g.fill(px - 2, py - 2, px + 18, py + 18, unlocked ? 0xCC1B2820 : 0xCC2A1418);
                    g.outline(px - 2, py - 2, 20, 20, unlocked ? 0xFF70F088 : 0xFFFF5555);
                    g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getFoodIcon(match.id()), px, py, 0f, 0f, 16, 16, 16, 16);
                    String tag = unlocked ? "Ready" : "Lock";
                    g.text(this.font, tag, px - 4, py + 19, unlocked ? 0xFF70F088 : 0xFFFF6666, true);
                }
            }
        }
    }

    @Unique
    private static void drawRecessedSlot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }
}
