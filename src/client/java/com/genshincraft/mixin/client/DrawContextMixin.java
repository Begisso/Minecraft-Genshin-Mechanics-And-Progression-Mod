package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.item.CharacterBannerItem;
import com.genshincraft.item.CharacterSlotItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders:
 * 1) Each Party Character's official portrait icon directly inside Hotbar slots 1-4 & Inventory
 *    (replacing the generic CharacterSlotItem icon).
 * 2) Each individual Character Event Banner item's featured 5-star character portrait with a golden frame
 *    so discovered banners in chests & inventory immediately show which character they feature!
 */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin {

    @Inject(
            method = "drawItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;IIII)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void genshincraft$renderCharacterPortraitInSlot(
            @Nullable LivingEntity entity,
            @Nullable World world,
            ItemStack stack,
            int x,
            int y,
            int seed,
            int z,
            CallbackInfo ci
    ) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        if (stack.getItem() instanceof CharacterSlotItem) {
            DrawContext ctx = (DrawContext) (Object) this;
            String charId = CharacterSlotItem.getCharacterId(stack);
            CharacterDef def = CharacterRegistry.get(charId);
            Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);

            ctx.getMatrices().push();
            ctx.getMatrices().translate(0.0f, 0.0f, 150.0f);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            // Crisp 16x16 official character portrait + 1px elemental accent strip at bottom
            ctx.drawTexture(portrait, x, y, 0, 0, 16, 16, 16, 16);
            ctx.fill(x, y + 15, x + 16, y + 16, def.element().argbColor());
            ctx.getMatrices().pop();

            ci.cancel();
            return;
        }

        if (stack.getItem() instanceof CharacterBannerItem) {
            String charId = CharacterBannerItem.getFeaturedCharacterId(stack);
            if (!charId.isEmpty()) {
                DrawContext ctx = (DrawContext) (Object) this;
                CharacterDef def = CharacterRegistry.get(charId);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);

                ctx.getMatrices().push();
                ctx.getMatrices().translate(0.0f, 0.0f, 150.0f);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                // Golden 5* Event Wish Banner frame around the featured character's portrait!
                ctx.fill(x, y, x + 16, y + 16, 0xFFFFD740);
                ctx.drawTexture(portrait, x + 1, y + 1, 0, 0, 14, 14, 14, 14);
                ctx.fill(x + 1, y + 14, x + 15, y + 15, def.element().argbColor());
                ctx.getMatrices().pop();

                ci.cancel();
            }
        }
    }
}
