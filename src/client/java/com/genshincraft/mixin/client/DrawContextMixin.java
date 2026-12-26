package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.inventory.StackLimitRules;
import com.genshincraft.item.CharacterBannerItem;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.item.GenshinFoodItem;
import com.genshincraft.item.WeaponBannerItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders:
 * 1) Each Party Character's official portrait icon directly inside Hotbar slots 1-4 & Inventory!
 * 2) Each individual Character Event Banner item's featured 5-star portrait with a golden frame!
 * 3) Compact scaled stack counts (e.g., 512, 1.2K, 45K, 12M) so unlimited stacks never overflow 16x16 slots!
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class DrawContextMixin {
    @Shadow
    @Final
    private Matrix3x2fStack pose;

    @Inject(
            method = "itemCount(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void genshincraft$renderCompactUnlimitedItemCount(Font font, ItemStack stack, int x, int y,
                                                              @Nullable String countOverride, CallbackInfo ci) {
        if (countOverride != null) return;
        int count = stack.getCount();
        if (count < 100) return; // Vanilla handles 2..99 perfectly at full scale!

        String text = StackLimitRules.formatStackCount(count);
        int textWidth = font.width(text);
        float scale = textWidth > 16 ? Math.max(0.62f, 16.0f / (float) textWidth) : 1.0f;

        GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
        this.pose.pushMatrix();
        if (scale < 1.0f) {
            float anchorX = x + 17.0f;
            float anchorY = y + 16.5f;
            this.pose.translate(anchorX, anchorY);
            this.pose.scale(scale, scale);
            g.text(font, text, -textWidth, -8, 0xFFFFFFFF, true);
        } else {
            g.text(font, text, x + 17 - textWidth, y + 9, 0xFFFFFFFF, true);
        }
        this.pose.popMatrix();
        ci.cancel();
    }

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
            return;
        }

        if (stack.getItem() instanceof com.genshincraft.item.OculusItem) {
            GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
            com.genshincraft.element.Element el = com.genshincraft.item.OculusItem.getElement(stack);
            Identifier icon = CharacterSkinManager.getOculusIcon(el);
            g.blit(GuiPipeline.TEXTURED, icon, x, y, 0f, 0f, 16, 16, 16, 16);
            ci.cancel();
        }
    }
}
