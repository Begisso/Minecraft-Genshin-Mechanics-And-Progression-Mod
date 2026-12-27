package com.genshincraft.mixin.client;

import com.genshincraft.enchantment.AnvilAndXpRules;
import net.minecraft.client.gui.components.inventory.EnchantmentOptionButton;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Displays flat XP point cost (`42xp`, `306xp`, `1.1K`) on each Enchanting Table option button
 * instead of the vanilla XP level number!
 */
@Mixin(EnchantmentOptionButton.class)
public abstract class EnchantmentOptionButtonMixin {

    @Shadow
    @Final
    private EnchantmentMenu menu;

    @Shadow
    @Final
    private int index;

    @ModifyVariable(method = "extractContents", at = @At("STORE"), ordinal = 0)
    private String genshincraft$displayEnchantXpPoints(String originalLevelText) {
        int powerCost = this.menu.costs[this.index];
        if (powerCost <= 0) {
            return originalLevelText;
        }
        int xpCost = AnvilAndXpRules.enchantmentXpCost(this.index, powerCost);
        return AnvilAndXpRules.formatCompactEnchantXp(xpCost);
    }
}
