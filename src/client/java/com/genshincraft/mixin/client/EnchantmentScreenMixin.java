package com.genshincraft.mixin.client;

import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.enchantment.EnchantingTableRules;
import com.genshincraft.enchantment.EnchantmentTableAccess;
import com.genshincraft.enchantment.GenshinWeaponEnchantment;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.progression.WorldLevelProgression;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.EnchantmentOptionButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Enhances the Enchanting Table UI for the raised 30-bookshelf cap + World Level cap scaling:
 * - Shows live bookshelf power (`Books: X/30` or `✦ 30/30 · WL X`) on the table header.
 * - At 30 bookshelves:
 *   * Fresh Enchanting: Choose 1st & 2nd enchantments via arrows, scroll wheel, or dropdown picker!
 *   * Already-Enchanted Gear / Books: Automatically switches to Tier Upgrade Mode so you can pick
 *     up to 2 existing enchantments to upgrade (+1/+2 tiers up to baseMax + World Level)!
 */
@Mixin(EnchantmentScreen.class)
public abstract class EnchantmentScreenMixin extends AbstractContainerScreen<EnchantmentMenu> {

    @Shadow
    @Final
    private EnchantmentOptionButton[] enchantmentOptions;

    @Unique
    private static final int GC_PANEL_HEIGHT = 44;

    @Unique
    private static final int GC_DROPDOWN_ROW_H = 13;

    @Unique
    private static final int GC_DROPDOWN_MAX_VISIBLE = 7;

    @Unique
    private int genshincraft$openDropdownSlot = -1; // -1 = closed, 0 = 1st choice, 1 = 2nd choice

    @Unique
    private int genshincraft$dropdownScroll = 0;

    protected EnchantmentScreenMixin(EnchantmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Unique
    private int genshincraft$panelX() {
        return this.leftPos;
    }

    @Unique
    private int genshincraft$panelY() {
        return Math.max(2, this.topPos - GC_PANEL_HEIGHT - 4);
    }

    @Unique
    private int genshincraft$rowY(int row) {
        return genshincraft$panelY() + 14 + row * 14;
    }

    @Unique
    private boolean genshincraft$isDualChoiceUnlocked() {
        return this.menu instanceof EnchantmentTableAccess acc
                && EnchantingTableRules.canChooseTwoEnchantments(acc.genshincraft$getBookshelfCount());
    }

    @Unique
    private int genshincraft$getWorldLevel() {
        if (this.menu instanceof EnchantmentTableAccess acc) {
            return acc.genshincraft$getWorldLevel();
        }
        return this.minecraft != null ? WorldLevelProgression.getWorldLevel(this.minecraft.player) : 0;
    }

    @Unique
    private boolean genshincraft$isUpgradeMode(ItemStack item) {
        if (this.menu instanceof EnchantmentTableAccess acc) {
            if (acc.genshincraft$isTierUpgradeMode()) return true;
            return EnchantingTableRules.isUpgradeableEnchantedGear(item, acc.genshincraft$getBookshelfCount(), acc.genshincraft$getWorldLevel());
        }
        return false;
    }

    @Unique
    private boolean genshincraft$isItemInteractive(ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        return item.isEnchantable() || genshincraft$isUpgradeMode(item);
    }

    @Unique
    private List<Integer> genshincraft$buildOptionIdsForSlot(int choiceSlot) {
        List<Integer> ids = new ArrayList<>();
        ids.add(-1); // Auto (Random)
        if (this.minecraft == null || this.minecraft.level == null) return ids;
        ItemStack item = this.menu.getSlot(0).getItem();
        if (!genshincraft$isItemInteractive(item)) return ids;

        var regAccess = this.minecraft.level.registryAccess();
        Registry<Enchantment> reg = regAccess.lookupOrThrow(Registries.ENCHANTMENT);
        IdMap<Holder<Enchantment>> idMap = reg.asHolderIdMap();

        int otherChosenId = -1;
        if (this.menu instanceof EnchantmentTableAccess acc) {
            otherChosenId = (choiceSlot == 0)
                    ? acc.genshincraft$getChosenEnchantment2()
                    : acc.genshincraft$getChosenEnchantment1();
        }
        Holder<Enchantment> otherHolder = otherChosenId >= 0 ? idMap.byId(otherChosenId) : null;

        if (genshincraft$isUpgradeMode(item)) {
            int wl = genshincraft$getWorldLevel();
            for (Holder<Enchantment> h : EnchantingTableRules.getUpgradeableExistingEnchantments(item, wl)) {
                if (otherHolder != null && otherHolder.equals(h)) continue;
                int id = idMap.getId(h);
                if (id >= 0) ids.add(id);
            }
            return ids;
        }

        for (Holder<Enchantment> h : EnchantingTableRules.getEligibleTableEnchantments(regAccess, item)) {
            if (otherHolder != null && (otherHolder.equals(h) || !Enchantment.areCompatible(otherHolder, h))) {
                continue;
            }
            int id = idMap.getId(h);
            if (id >= 0) {
                ids.add(id);
            }
        }
        return ids;
    }

    @Unique
    private String genshincraft$displayNameForId(int enchantId, ItemStack item, boolean upgradeMode) {
        if (enchantId < 0) return upgradeMode ? "Auto (Upgrade)" : "Auto (Random)";
        if (this.minecraft == null || this.minecraft.level == null) return "#" + enchantId;
        Registry<Enchantment> reg = this.minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Optional<Holder.Reference<Enchantment>> opt = reg.get(enchantId);
        if (opt.isEmpty()) return upgradeMode ? "Auto (Upgrade)" : "Auto (Random)";
        Holder<Enchantment> holder = opt.get();
        String base = holder.value().description().getString();
        if (upgradeMode && item != null && !item.isEmpty()) {
            ItemEnchantments curMap = EnchantmentHelper.getEnchantmentsForCrafting(item);
            int curLv = curMap.getLevel(holder);
            int nextLv = EnchantingTableRules.computeUpgradedTierLevel(curLv, holder.value().getMaxLevel(), genshincraft$getWorldLevel(), 1);
            if (curLv > 0 && nextLv > curLv) {
                return base + " " + GenshinWeaponEnchantment.toRoman(curLv) + " -> " + GenshinWeaponEnchantment.toRoman(nextLv);
            }
        }
        return base;
    }

    @Unique
    private void genshincraft$sendChoice(int choiceSlot, int enchantId) {
        ClientPlayNetworking.send(new GenshinNetworking.SelectTableEnchantmentPayload(
                this.menu.containerId, choiceSlot, enchantId));
    }

    @Unique
    private void genshincraft$cycleChoice(int choiceSlot, int delta) {
        List<Integer> opts = genshincraft$buildOptionIdsForSlot(choiceSlot);
        if (opts.size() <= 1) return;
        int cur = -1;
        if (this.menu instanceof EnchantmentTableAccess acc) {
            cur = (choiceSlot == 0) ? acc.genshincraft$getChosenEnchantment1() : acc.genshincraft$getChosenEnchantment2();
        }
        int idx = opts.indexOf(cur);
        if (idx < 0) idx = 0;
        int nextIdx = Math.floorMod(idx + delta, opts.size());
        genshincraft$sendChoice(choiceSlot, opts.get(nextIdx));
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void genshincraft$drawBookshelfBadge(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!(this.menu instanceof EnchantmentTableAccess acc)) return;
        int books = acc.genshincraft$getBookshelfCount();
        int wl = acc.genshincraft$getWorldLevel();
        boolean full = EnchantingTableRules.canChooseTwoEnchantments(books);
        String badge = full
                ? (wl > 0 ? ("✦ 30/30 · WL " + wl) : "✦ 30/30")
                : ("Books: " + books + "/30");
        int w = this.font.width(badge);
        int bx = this.leftPos + this.imageWidth - 7 - w;
        int by = this.topPos + 6;
        g.text(this.font, badge, bx, by, full ? 0xFF7B24D8 : 0xFF555555, false);
    }

    @Inject(method = "getClue", at = @At("RETURN"), cancellable = true)
    private void genshincraft$showDualEnchantmentCluesInTooltip(int slot, CallbackInfoReturnable<Component> cir) {
        if (!(this.menu instanceof EnchantmentTableAccess acc)) return;
        if (this.minecraft == null || this.minecraft.level == null) return;
        if (this.menu.costs[slot] <= 0) return;

        int id1 = this.menu.enchantClue[slot];
        int lvl1 = this.menu.levelClue[slot];
        if (id1 < 0 || lvl1 <= 0) return;

        Registry<Enchantment> reg = this.minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Optional<Holder.Reference<Enchantment>> opt1 = reg.get(id1);
        if (opt1.isEmpty()) return;

        if (!EnchantingTableRules.canChooseTwoEnchantments(acc.genshincraft$getBookshelfCount())) {
            Component d1 = com.genshincraft.enchantment.EnchantmentDescriptions.formatTooltipLine(opt1.get(), lvl1);
            if (d1 != null && cir.getReturnValue() != null) {
                cir.setReturnValue(CommonComponents.joinLines(cir.getReturnValue(), d1));
            }
            return;
        }

        int id2 = acc.genshincraft$getSecondEnchantClue(slot);
        int lvl2 = acc.genshincraft$getSecondLevelClue(slot);

        boolean upgradeMode = acc.genshincraft$isTierUpgradeMode();
        List<Component> lines = new ArrayList<>();
        if (upgradeMode) {
            lines.add(Component.literal("↑ ").withStyle(ChatFormatting.GOLD)
                    .append(Enchantment.getFullname(opt1.get(), lvl1).copy().withStyle(ChatFormatting.YELLOW)));
            Component d1 = com.genshincraft.enchantment.EnchantmentDescriptions.formatTooltipLine(opt1.get(), lvl1);
            if (d1 != null) lines.add(d1);

            if (id2 >= 0 && lvl2 > 0) {
                Optional<Holder.Reference<Enchantment>> opt2 = reg.get(id2);
                if (opt2.isPresent()) {
                    lines.add(Component.literal("↑ ").withStyle(ChatFormatting.AQUA)
                            .append(Enchantment.getFullname(opt2.get(), lvl2).copy().withStyle(ChatFormatting.AQUA)));
                    Component d2 = com.genshincraft.enchantment.EnchantmentDescriptions.formatTooltipLine(opt2.get(), lvl2);
                    if (d2 != null) lines.add(d2);
                    lines.add(slot >= 2
                            ? Component.literal("+3rd Tier Upgrade if available").withStyle(ChatFormatting.GRAY)
                            : Component.literal("Preserves all other enchants").withStyle(ChatFormatting.GRAY));
                    cir.setReturnValue(CommonComponents.joinLines(lines));
                    return;
                }
            }
            lines.add(Component.literal("Preserves all other enchants").withStyle(ChatFormatting.GRAY));
            cir.setReturnValue(CommonComponents.joinLines(lines));
            return;
        }

        lines.add(Component.literal("1. ").withStyle(ChatFormatting.GOLD)
                .append(Enchantment.getFullname(opt1.get(), lvl1).copy().withStyle(ChatFormatting.WHITE)));
        Component d1 = com.genshincraft.enchantment.EnchantmentDescriptions.formatTooltipLine(opt1.get(), lvl1);
        if (d1 != null) lines.add(d1);

        if (id2 >= 0 && lvl2 > 0) {
            Optional<Holder.Reference<Enchantment>> opt2 = reg.get(id2);
            if (opt2.isPresent()) {
                lines.add(Component.literal("2. ").withStyle(ChatFormatting.LIGHT_PURPLE)
                        .append(Enchantment.getFullname(opt2.get(), lvl2).copy().withStyle(ChatFormatting.AQUA)));
                Component d2 = com.genshincraft.enchantment.EnchantmentDescriptions.formatTooltipLine(opt2.get(), lvl2);
                if (d2 != null) lines.add(d2);
                lines.add(Component.literal("+ Bonus Enchants?").withStyle(ChatFormatting.GRAY));
                cir.setReturnValue(CommonComponents.joinLines(lines));
                return;
            }
        }
        lines.add(Component.literal("+ Bonus Enchants?").withStyle(ChatFormatting.GRAY));
        cir.setReturnValue(CommonComponents.joinLines(lines));
    }

    /** Enable Enchanting Table buttons using flat XP POINTS instead of XP levels! */
    @Inject(method = "tickTooltipAndActiveState", at = @At("TAIL"))
    private void genshincraft$updateEnchantButtonActiveWithXpPoints(CallbackInfo ci) {
        if (this.minecraft == null || this.minecraft.player == null) return;
        boolean creative = this.minecraft.player.hasInfiniteMaterials();
        int playerXp = AnvilAndXpRules.getPlayerCurrentXp(this.minecraft.player);
        int lapisCount = this.menu.getGoldCount();
        for (int i = 0; i < this.enchantmentOptions.length; i++) {
            int powerCost = this.menu.costs[i];
            int xpCost = AnvilAndXpRules.enchantmentXpCost(i, powerCost);
            this.enchantmentOptions[i].active = powerCost > 0
                    && (creative || (lapisCount >= i + 1 && playerXp >= xpCost));
        }
    }

    /** Show exact flat XP POINT cost in Enchanting Table tooltips instead of level requirement/levels! */
    @Inject(method = "getTooltip", at = @At("HEAD"), cancellable = true)
    private void genshincraft$buildXpPointTooltip(int slot, Component clue, CallbackInfoReturnable<Tooltip> cir) {
        if (this.minecraft == null || this.minecraft.player == null) return;
        if (this.minecraft.player.hasInfiniteMaterials()) {
            cir.setReturnValue(Tooltip.create(clue, null));
            return;
        }
        int lapisNeed = slot + 1;
        int lapisHave = this.menu.getGoldCount();
        int powerCost = this.menu.costs[slot];
        int xpCost = AnvilAndXpRules.enchantmentXpCost(slot, powerCost);
        int playerXp = AnvilAndXpRules.getPlayerCurrentXp(this.minecraft.player);

        List<Component> reqLines = new ArrayList<>();
        Component lapisLine = (lapisNeed == 1
                ? Component.translatable("container.enchant.lapis.one")
                : Component.translatable("container.enchant.lapis.many", lapisNeed))
                .withStyle(lapisHave >= lapisNeed ? ChatFormatting.GRAY : ChatFormatting.RED);
        reqLines.add(lapisLine);

        String xpText = AnvilAndXpRules.formatXp(xpCost)
                + (playerXp < xpCost ? (" (have " + AnvilAndXpRules.formatXp(playerXp) + ")") : "");
        reqLines.add(Component.literal(xpText)
                .withStyle(playerXp >= xpCost ? ChatFormatting.GRAY : ChatFormatting.RED));

        Component reqBlock = CommonComponents.joinLines(reqLines);
        Component full = CommonComponents.joinLines(clue, CommonComponents.EMPTY, reqBlock);
        cir.setReturnValue(Tooltip.create(full, reqBlock));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        if (!genshincraft$isDualChoiceUnlocked()) {
            this.genshincraft$openDropdownSlot = -1;
            return;
        }
        genshincraft$renderDualChooserPanel(g, g.mouseX(), g.mouseY());
    }

    @Unique
    private void genshincraft$renderDualChooserPanel(GuiGraphicsExtractor g, int mx, int my) {
        int px = genshincraft$panelX();
        int py = genshincraft$panelY();
        int pw = this.imageWidth;
        int ph = GC_PANEL_HEIGHT;

        // Crisp vanilla beveled container frame above the Enchanting Table
        g.fill(px, py, px + pw, py + ph, 0xFFC6C6C6);
        g.fill(px + 1, py, px + pw - 1, py + 1, 0xFF000000);
        g.fill(px + 1, py + ph - 1, px + pw - 1, py + ph, 0xFF000000);
        g.fill(px, py + 1, px + 1, py + ph - 1, 0xFF000000);
        g.fill(px + pw - 1, py + 1, px + pw, py + ph - 1, 0xFF000000);
        g.fill(px + 1, py + 1, px + pw - 2, py + 2, 0xFFFFFFFF);
        g.fill(px + 1, py + 1, px + 2, py + ph - 2, 0xFFFFFFFF);
        g.fill(px + 2, py + ph - 2, px + pw - 1, py + ph - 1, 0xFF555555);
        g.fill(px + pw - 2, py + 2, px + pw - 1, py + ph - 1, 0xFF555555);

        ItemStack item = this.menu.getSlot(0).getItem();
        boolean upgradeMode = genshincraft$isUpgradeMode(item);
        boolean hasItem = genshincraft$isItemInteractive(item);
        boolean alreadyMaxed = !hasItem && EnchantingTableRules.hasAnyExistingEnchantments(item);
        int wl = genshincraft$getWorldLevel();
        EnchantmentTableAccess acc = (EnchantmentTableAccess) this.menu;

        String headerText = upgradeMode
                ? ("✦ Upgrade Tiers (WL " + wl + " · +" + wl + " Cap)")
                : (alreadyMaxed ? ("✦ All Enchants Maxed (WL " + wl + ")") : "✦ Choose First 2 Enchantments");
        int headerCol = upgradeMode ? 0xFF0F6E52 : (alreadyMaxed ? 0xFF8C5200 : 0xFF6B1EC2);
        com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, this.font, headerText, px + 6, py + 4, pw - 12, headerCol, false);

        for (int row = 0; row < 2; row++) {
            int ry = genshincraft$rowY(row);
            int labelX = px + 6;
            int leftBtnX = px + 20;
            int pillX = px + 34;
            int pillW = pw - 54;
            int rightBtnX = pillX + pillW + 2;

            g.text(this.font, (row + 1) + ":", labelX, ry + 2, row == 0 ? 0xFF8C5A00 : 0xFF6B1EC2, false);

            boolean hoverL = hasItem && mx >= leftBtnX && mx < leftBtnX + 12 && my >= ry && my < ry + 12;
            boolean hoverR = hasItem && mx >= rightBtnX && mx < rightBtnX + 12 && my >= ry && my < ry + 12;
            boolean hoverPill = hasItem && mx >= pillX && mx < pillX + pillW && my >= ry && my < ry + 12;

            g.fill(leftBtnX, ry, leftBtnX + 12, ry + 12, hoverL ? 0xFF7B4AC8 : (hasItem ? 0xFF555555 : 0xFF888888));
            g.fill(leftBtnX + 1, ry + 1, leftBtnX + 11, ry + 11, hoverL ? 0xFFB084F5 : (hasItem ? 0xFFA4A4A4 : 0xFFB5B5B5));
            g.text(this.font, "<", leftBtnX + 3, ry + 2, hasItem ? 0xFF202020 : 0xFF777777, false);

            int chosenId = (row == 0) ? acc.genshincraft$getChosenEnchantment1() : acc.genshincraft$getChosenEnchantment2();
            boolean isOpen = this.genshincraft$openDropdownSlot == row;
            int borderCol = isOpen ? 0xFF7B24D8 : (hoverPill ? 0xFF6B42A8 : 0xFF373737);
            int fillCol = !hasItem ? 0xFFA5A5A5
                    : (upgradeMode ? (chosenId >= 0 ? 0xFF143B34 : 0xFF1B272B) : (chosenId >= 0 ? 0xFF2A1844 : 0xFF222228));
            g.fill(pillX, ry, pillX + pillW, ry + 12, borderCol);
            g.fill(pillX + 1, ry + 1, pillX + pillW - 1, ry + 11, fillCol);

            String text = !hasItem
                    ? (alreadyMaxed ? "Raise World Level for higher cap" : "Place gear or enchanted item")
                    : genshincraft$displayNameForId(chosenId, item, upgradeMode);
            int maxTextW = pillW - 14;
            int textCol = !hasItem ? 0xFF555555 : (chosenId >= 0 ? (row == 0 ? 0xFFFFE066 : 0xFF8AF5D8) : 0xFFCCCCCC);
            com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, this.font, text, pillX + 4, ry + 2, maxTextW, textCol, false);
            if (hasItem) {
                g.text(this.font, isOpen ? "▲" : "▼", pillX + pillW - 9, ry + 2, 0xFFBBBBCC, false);
            }

            g.fill(rightBtnX, ry, rightBtnX + 12, ry + 12, hoverR ? 0xFF7B4AC8 : (hasItem ? 0xFF555555 : 0xFF888888));
            g.fill(rightBtnX + 1, ry + 1, rightBtnX + 11, ry + 11, hoverR ? 0xFFB084F5 : (hasItem ? 0xFFA4A4A4 : 0xFFB5B5B5));
            g.text(this.font, ">", rightBtnX + 4, ry + 2, hasItem ? 0xFF202020 : 0xFF777777, false);
        }

        if (this.genshincraft$openDropdownSlot >= 0) {
            if (!hasItem) {
                this.genshincraft$openDropdownSlot = -1;
                return;
            }
            int slot = this.genshincraft$openDropdownSlot;
            List<Integer> opts = genshincraft$buildOptionIdsForSlot(slot);
            int visible = Math.min(GC_DROPDOWN_MAX_VISIBLE, opts.size());
            int maxScroll = Math.max(0, opts.size() - visible);
            this.genshincraft$dropdownScroll = Math.max(0, Math.min(maxScroll, this.genshincraft$dropdownScroll));

            int dx = px + 34;
            int dw = pw - 54;
            int dy = genshincraft$rowY(slot) + 13;
            int dh = visible * GC_DROPDOWN_ROW_H + 4;

            g.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, upgradeMode ? 0xFF42D6A4 : 0xFF9C52FF);
            g.fill(dx, dy, dx + dw, dy + dh, 0xF0181026);

            int curChosen = (slot == 0) ? acc.genshincraft$getChosenEnchantment1() : acc.genshincraft$getChosenEnchantment2();
            for (int i = 0; i < visible; i++) {
                int optIdx = this.genshincraft$dropdownScroll + i;
                int id = opts.get(optIdx);
                int oy = dy + 2 + i * GC_DROPDOWN_ROW_H;
                boolean hovered = mx >= dx && mx < dx + dw && my >= oy && my < oy + GC_DROPDOWN_ROW_H;
                boolean selected = (id == curChosen);
                if (hovered) {
                    g.fill(dx + 1, oy, dx + dw - 1, oy + GC_DROPDOWN_ROW_H, upgradeMode ? 0xFF1F6E58 : 0xFF562898);
                } else if (selected) {
                    g.fill(dx + 1, oy, dx + dw - 1, oy + GC_DROPDOWN_ROW_H, upgradeMode ? 0xFF14463A : 0xFF33185A);
                }
                String label = genshincraft$displayNameForId(id, item, upgradeMode);
                int maxW = dw - 12;
                int col = id < 0 ? 0xFFCCCCCC : (selected ? 0xFFFFE878 : 0xFFEEE4FF);
                com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, this.font, label, dx + 4, oy + 2, maxW, col, false);
            }
            if (maxScroll > 0) {
                int sbH = Math.max(10, (int) ((visible / (float) opts.size()) * (dh - 4)));
                int sbY = dy + 2 + (int) ((this.genshincraft$dropdownScroll / (float) maxScroll) * (dh - 4 - sbH));
                g.fill(dx + dw - 4, dy + 2, dx + dw - 2, dy + dh - 2, 0xFF2D1E45);
                g.fill(dx + dw - 4, sbY, dx + dw - 2, sbY + sbH, 0xFFB878FF);
            }
        }
    }

    @Unique
    private boolean genshincraft$isPointInDualChooserOrDropdown(double mx, double my) {
        if (!genshincraft$isDualChoiceUnlocked()) return false;
        int px = genshincraft$panelX();
        int py = genshincraft$panelY();
        if (mx >= px && mx < px + this.imageWidth && my >= py && my < py + GC_PANEL_HEIGHT) {
            return true;
        }
        if (this.genshincraft$openDropdownSlot >= 0) {
            int slot = this.genshincraft$openDropdownSlot;
            List<Integer> opts = genshincraft$buildOptionIdsForSlot(slot);
            int visible = Math.min(GC_DROPDOWN_MAX_VISIBLE, opts.size());
            int dx = px + 34;
            int dw = this.imageWidth - 54;
            int dy = genshincraft$rowY(slot) + 13;
            int dh = visible * GC_DROPDOWN_ROW_H + 4;
            return mx >= dx - 1 && mx < dx + dw + 1 && my >= dy - 1 && my < dy + dh + 1;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (genshincraft$isDualChoiceUnlocked() && event.isLeftMouse()) {
            double mx = event.x();
            double my = event.y();
            int px = genshincraft$panelX();
            int pw = this.imageWidth;

            if (this.genshincraft$openDropdownSlot >= 0) {
                int slot = this.genshincraft$openDropdownSlot;
                List<Integer> opts = genshincraft$buildOptionIdsForSlot(slot);
                int visible = Math.min(GC_DROPDOWN_MAX_VISIBLE, opts.size());
                int dx = px + 34;
                int dw = pw - 54;
                int dy = genshincraft$rowY(slot) + 13;
                int dh = visible * GC_DROPDOWN_ROW_H + 4;
                if (mx >= dx && mx < dx + dw && my >= dy && my < dy + dh) {
                    int rowIdx = (int) ((my - (dy + 2)) / GC_DROPDOWN_ROW_H);
                    int optIdx = this.genshincraft$dropdownScroll + rowIdx;
                    if (optIdx >= 0 && optIdx < opts.size()) {
                        genshincraft$sendChoice(slot, opts.get(optIdx));
                    }
                    this.genshincraft$openDropdownSlot = -1;
                    return true;
                }
            }

            int py = genshincraft$panelY();
            if (mx >= px && mx < px + pw && my >= py && my < py + GC_PANEL_HEIGHT) {
                ItemStack item = this.menu.getSlot(0).getItem();
                if (genshincraft$isItemInteractive(item)) {
                    int leftBtnX = px + 20;
                    int pillX = px + 34;
                    int pillW = pw - 54;
                    int rightBtnX = pillX + pillW + 2;
                    for (int row = 0; row < 2; row++) {
                        int ry = genshincraft$rowY(row);
                        if (my >= ry && my < ry + 12) {
                            if (mx >= leftBtnX && mx < leftBtnX + 12) {
                                this.genshincraft$openDropdownSlot = -1;
                                genshincraft$cycleChoice(row, -1);
                                return true;
                            }
                            if (mx >= rightBtnX && mx < rightBtnX + 12) {
                                this.genshincraft$openDropdownSlot = -1;
                                genshincraft$cycleChoice(row, 1);
                                return true;
                            }
                            if (mx >= pillX && mx < pillX + pillW) {
                                if (this.genshincraft$openDropdownSlot == row) {
                                    this.genshincraft$openDropdownSlot = -1;
                                } else {
                                    this.genshincraft$openDropdownSlot = row;
                                    this.genshincraft$dropdownScroll = 0;
                                }
                                return true;
                            }
                        }
                    }
                }
                this.genshincraft$openDropdownSlot = -1;
                return true;
            }

            if (this.genshincraft$openDropdownSlot >= 0) {
                this.genshincraft$openDropdownSlot = -1;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (genshincraft$isDualChoiceUnlocked()) {
            int px = genshincraft$panelX();
            int pw = this.imageWidth;
            if (this.genshincraft$openDropdownSlot >= 0) {
                int slot = this.genshincraft$openDropdownSlot;
                List<Integer> opts = genshincraft$buildOptionIdsForSlot(slot);
                int visible = Math.min(GC_DROPDOWN_MAX_VISIBLE, opts.size());
                int dx = px + 34;
                int dw = pw - 54;
                int dy = genshincraft$rowY(slot) + 13;
                int dh = visible * GC_DROPDOWN_ROW_H + 4;
                if (mx >= dx && mx < dx + dw && my >= dy && my < dy + dh) {
                    int maxScroll = Math.max(0, opts.size() - visible);
                    this.genshincraft$dropdownScroll = Math.max(0, Math.min(maxScroll,
                            this.genshincraft$dropdownScroll + (scrollY < 0 ? 1 : -1)));
                    return true;
                }
            }
            int py = genshincraft$panelY();
            if (mx >= px && mx < px + pw && my >= py && my < py + GC_PANEL_HEIGHT) {
                for (int row = 0; row < 2; row++) {
                    int ry = genshincraft$rowY(row);
                    if (my >= ry && my < ry + 12) {
                        genshincraft$cycleChoice(row, scrollY < 0 ? 1 : -1);
                        return true;
                    }
                }
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my) {
        if (genshincraft$isPointInDualChooserOrDropdown(mx, my)) {
            return false;
        }
        return super.hasClickedOutside(mx, my);
    }
}
