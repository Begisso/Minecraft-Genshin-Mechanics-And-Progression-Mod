package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import com.genshincraft.item.CraftableRecipeCatalog;
import com.genshincraft.item.RecipeGridTooltipComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 1) Lifts ItemStack.MAP_CODEC's hardcoded `ExtraCodecs.intRange(1, 99)` count ceiling to 999,999,999
 *    so unlimited stacks save/load cleanly in player inventories, chests, shulker boxes, and network validation!
 * 2) Appends the exact full stack count (e.g., "Stack: 12,450") to item tooltips when count >= 1,000
 *    so players can inspect exact quantities behind compact K/M slot badges.
 * 3) Attaches a visual 3x3 Crafting Grid tooltip component to every craftable GenshinCraft item
 *    (Statue of the Seven, Intertwined Fate, Oculi Compass, Training Dummy, Domain Seal, Elemental Shields, etc.)!
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Shadow
    public abstract int getCount();

    @Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
    private void genshincraft$attachVisualRecipeGridTooltip(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty()) return;
        CraftableRecipeCatalog.RecipeCard card = CraftableRecipeCatalog.findByOutputItem(self.getItem());
        if (card != null) {
            cir.setReturnValue(Optional.of(new RecipeGridTooltipComponent(card)));
        }
    }

    @ModifyConstant(
            method = "lambda$static$1(Lcom/mojang/serialization/codecs/RecordCodecBuilder$Instance;)Lcom/mojang/datafixers/kinds/App;",
            constant = @Constant(intValue = 99)
    )
    private static int genshincraft$liftItemStackCodecCountLimit(int original) {
        return StackLimitRules.UNLIMITED_MAX_STACK_SIZE;
    }

    @Inject(method = "getTooltipLines", at = @At("RETURN"))
    private void genshincraft$appendExactLargeCountTooltip(Item.TooltipContext context, @Nullable Player player,
                                                           TooltipFlag flag, CallbackInfoReturnable<List<Component>> cir) {
        List<Component> lines = cir.getReturnValue();
        if (lines == null || lines.isEmpty()) return;
        int count = this.getCount();
        if (count >= 1_000) {
            String formatted = NumberFormat.getIntegerInstance(Locale.US).format(count);
            lines.add(1, Component.literal("Count: " + formatted).withStyle(ChatFormatting.GRAY));
        }
        List<Component> extra = com.genshincraft.item.GenshinItemDescriptions.extraLinesFor((ItemStack) (Object) this);
        if (!extra.isEmpty()) {
            lines.addAll(extra);
        }
        ItemStack self = (ItemStack) (Object) this;
        int repairs = com.genshincraft.enchantment.AnvilAndXpRules.getRepairCount(self);
        if (repairs > 0) {
            boolean hasDiluc = com.genshincraft.character.CharacterSpecialPassives.hasDilucForgePassive(player);
            int nextMat = com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(repairs, hasDiluc);
            int effPct = (int) Math.round(com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(repairs, hasDiluc) * 100.0);
            String matStr = nextMat == 0 ? "+0 mat" : ("+" + nextMat + " mat");
            String tag = hasDiluc ? " (Diluc)" : "";
            lines.add(Component.literal("Anvil Repairs: " + repairs + " · Next: " + matStr + " / " + effPct + "% tool eff." + tag)
                    .withStyle(hasDiluc ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        }
    }
}
