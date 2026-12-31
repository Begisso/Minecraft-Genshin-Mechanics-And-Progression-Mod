package com.genshincraft.mixin.client;

import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.enchantment.AnvilMenuAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Updates Anvil GUI labels to match GenshinCraft's overhauled Anvil:
 * - Never displays "Too Expensive!" (40-level cap removed!).
 * - Displays flat XP point cost (`Cost: 40 XP`) colored green if affordable or red if short of XP.
 * - Shows live repair surcharge (`+1 Mat`), same-tool efficiency (`85% Eff`), insufficient-material hint,
 *   and a golden `✦ Diluc` indicator when Diluc's forge passive is active!
 */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin extends ItemCombinerScreen<AnvilMenu> {

    @Shadow
    @Final
    private Player player;

    protected AnvilScreenMixin(AnvilMenu menu, Inventory inventory, Component title, Identifier background) {
        super(menu, inventory, title, background);
    }

    @Inject(
            method = "extractLabels",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/inventory/AnvilMenu;getCost()I"
            ),
            cancellable = true
    )
    private void genshincraft$renderXpCostAndRepairStatus(GuiGraphicsExtractor g, CallbackInfo ci) {
        int xpCost = this.menu.getCost();
        boolean hasResult = this.menu.getSlot(2).hasItem();

        if (xpCost > 0 && hasResult) {
            boolean canTake = this.menu.getSlot(2).mayPickup(this.player);
            int color = canTake ? 0xFF80FF20 : 0xFFFF6060;
            Component label = Component.literal("Cost: " + AnvilAndXpRules.formatXp(xpCost));
            int tx = this.imageWidth - 8 - this.font.width(label) - 2;
            g.fill(tx - 2, 67, this.imageWidth - 8, 79, 0x4F000000);
            g.text(this.font, label, tx, 69, color);
        }

        if (this.menu instanceof AnvilMenuAccess acc) {
            int mode = acc.genshincraft$getRepairMode();
            int val = acc.genshincraft$getRepairValue();
            boolean diluc = acc.genshincraft$isDilucActive();

            String status = null;
            int col = diluc ? 0xFFFFB84D : 0xFFE0D0FF;
            if (mode == AnvilAndXpRules.ANVIL_MODE_MATERIAL_REPAIR) {
                status = (diluc ? "✦ " : "") + (val == 0 ? "Base Mat" : ("+" + val + " Mat"));
            } else if (mode == AnvilAndXpRules.ANVIL_MODE_SAME_TOOL_REPAIR) {
                status = (diluc ? "✦ " : "") + val + "% Eff";
            } else if (mode == AnvilAndXpRules.ANVIL_MODE_INSUFFICIENT_MATERIALS) {
                status = "Need " + val + "+ Mats";
                col = 0xFFFF6060;
            }
            if (status != null) {
                int sw = this.font.width(status);
                g.fill(6, 67, 10 + sw, 79, 0x4F000000);
                g.text(this.font, status, 8, 69, col, false);
            }
        }

        int wl = com.genshincraft.progression.WorldLevelProgression.getWorldLevel(this.player);
        if (wl > 0) {
            String wlBadge = "WL " + wl + " (+" + wl + " Cap)";
            int bw = this.font.width(wlBadge);
            g.text(this.font, wlBadge, this.imageWidth - 8 - bw, 6, 0xFF7B24D8, false);
        }

        ci.cancel();
    }
}
