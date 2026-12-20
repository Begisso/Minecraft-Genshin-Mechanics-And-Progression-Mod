package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.item.CharacterBannerItem;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.item.GenshinFoodItem;
import com.genshincraft.item.WeaponBannerItem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders:
 * 1) Each Party Character's official portrait icon directly inside Hotbar slots 1-4 & Inventory!
 * 2) Each individual Character Event Banner item's featured 5-star portrait with a golden frame!
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class DrawContextMixin {

    @Inject(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void genshincraft$renderCharacterPortraitInSlot(
            @Nullable LivingEntity entity,
            @Nullable Level level,
            ItemStack stack,
            int x,
            int y,
            int seed,
            CallbackInfo ci
    ) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        if (stack.getItem() instanceof CharacterSlotItem) {
            GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
            String charId = CharacterSlotItem.getCharacterId(stack);
            CharacterDef def = CharacterRegistry.get(charId);
            Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);

            g.blit(GuiPipeline.TEXTURED, portrait, x, y, 0f, 0f, 16, 16, 16, 16);
            g.fill(x, y + 15, x + 16, y + 16, def.element().argbColor());
            ci.cancel();
            return;
        }

        if (stack.getItem() instanceof CharacterBannerItem) {
            String charId = CharacterBannerItem.getFeaturedCharacterId(stack);
            if (!charId.isEmpty()) {
                GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
                CharacterDef def = CharacterRegistry.get(charId);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);

                g.fill(x, y, x + 16, y + 16, 0xFFFFD740);
                g.blit(GuiPipeline.TEXTURED, portrait, x + 1, y + 1, 0f, 0f, 14, 14, 14, 14);
                g.fill(x + 1, y + 14, x + 15, y + 15, def.element().argbColor());
                ci.cancel();
                return;
            }
        }

        if (stack.getItem() instanceof WeaponBannerItem) {
            String weapId = WeaponBannerItem.getFeaturedWeaponId(stack);
            if (!weapId.isEmpty()) {
                GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
                Identifier icon = CharacterSkinManager.getWeaponIcon(weapId);
                g.fill(x, y, x + 16, y + 16, 0xFFEAC85C);
                g.blit(GuiPipeline.TEXTURED, icon, x + 1, y + 1, 0f, 0f, 14, 14, 14, 14);
                g.fill(x + 1, y + 14, x + 15, y + 15, 0xFFFFD740);
                ci.cancel();
                return;
            }
        }

        if (stack.getItem() instanceof GenshinFoodItem) {
            GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
            String dishId = GenshinFoodItem.getDishId(stack);
            FoodDef def = FoodRegistry.get(dishId);
            Identifier icon = CharacterSkinManager.getFoodIcon(dishId);
            if (def != null && def.isSpecialty()) {
                g.fill(x, y, x + 16, y + 16, 0x55FFD740);
            }
            g.blit(GuiPipeline.TEXTURED, icon, x, y, 0f, 0f, 16, 16, 16, 16);
            if (def != null) {
                g.fill(x, y + 15, x + 16, y + 16, def.rarityArgb());
            }
            ci.cancel();
        }
    }
}
