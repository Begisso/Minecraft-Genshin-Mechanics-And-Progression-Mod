package com.genshincraft.mixin;

import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.enchantment.AnvilMenuAccess;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Complete Anvil Overhaul:
 * 1) Removes prior-work XP scaling penalty completely (`DataComponents.REPAIR_COST` stays 0).
 * 2) Removes the 40-level "Too Expensive!" cap completely.
 * 3) Costs flat XP POINTS instead of XP LEVELS (fair regardless of player level!).
 * 4) Every next material repair costs +1 extra material; every next same-tool repair reduces efficiency!
 * 5) Diluc passive (in party) grants +1 extra repair before cost increase AND halves efficiency fall-off!
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin extends ItemCombinerMenu implements AnvilMenuAccess {

    @Shadow
    private int repairItemCountCost;

    @Shadow
    @Nullable
    private String itemName;

    @Shadow
    @Final
    private DataSlot cost;

    @Shadow
    private boolean onlyRenaming;

    @Unique
    private final DataSlot genshincraft$repairMode = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$repairValue = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$dilucActive = DataSlot.standalone();

    protected AnvilMenuMixin(@Nullable MenuType<?> menuType, int containerId, Inventory inventory,
                             ContainerLevelAccess access, ItemCombinerMenuSlotDefinition slotDef) {
        super(menuType, containerId, inventory, access, slotDef);
    }

    @Inject(
            method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("TAIL")
    )
    private void genshincraft$registerAnvilRepairDataSlots(int containerId, Inventory inv, ContainerLevelAccess access, CallbackInfo ci) {
        this.genshincraft$repairMode.set(AnvilAndXpRules.ANVIL_MODE_NONE);
        this.genshincraft$repairValue.set(0);
        this.genshincraft$dilucActive.set(0);
        this.addDataSlot(this.genshincraft$repairMode);
        this.addDataSlot(this.genshincraft$repairValue);
        this.addDataSlot(this.genshincraft$dilucActive);
    }

    @Override
    public int genshincraft$getRepairMode() {
        return this.genshincraft$repairMode.get();
    }

    @Override
    public int genshincraft$getRepairValue() {
        return this.genshincraft$repairValue.get();
    }

    @Override
    public boolean genshincraft$isDilucActive() {
        return this.genshincraft$dilucActive.get() != 0;
    }

    /** Check flat XP points instead of XP levels! */
    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
    private void genshincraft$mayPickupWithXpPoints(Player player, boolean hasStack, CallbackInfoReturnable<Boolean> cir) {
        int xpCost = this.cost.get();
        boolean canAfford = player.hasInfiniteMaterials() || AnvilAndXpRules.getPlayerCurrentXp(player) >= xpCost;
        cir.setReturnValue(canAfford && xpCost > 0);
    }

    /** Spend flat XP points instead of XP levels when taking the crafted result! */
    @Redirect(
            method = "onTake",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V"
            )
    )
    private void genshincraft$spendAnvilXpPointsInsteadOfLevels(Player player, int negativeCost) {
        int xpCost = Math.abs(negativeCost);
        AnvilAndXpRules.consumePlayerXpPoints(player, xpCost);
    }

    /** Overhauled Anvil result builder: no prior-work XP scaling, no 40-level cap, material/+efficiency repair scaling + Diluc passive! */
    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void genshincraft$createOverhauledAnvilResult(CallbackInfo ci) {
        ItemStack left = this.inputSlots.getItem(0);
        this.onlyRenaming = false;
        this.cost.set(0);
        this.repairItemCountCost = 0;
        this.genshincraft$repairMode.set(AnvilAndXpRules.ANVIL_MODE_NONE);
        this.genshincraft$repairValue.set(0);

        boolean hasDiluc = CharacterSpecialPassives.hasDilucForgePassive(this.player);
        this.genshincraft$dilucActive.set(hasDiluc ? 1 : 0);

        if (left.isEmpty() || !EnchantmentHelper.canStoreEnchantments(left)) {
            this.resultSlots.setItem(0, ItemStack.EMPTY);
            this.cost.set(0);
            this.broadcastChanges();
            ci.cancel();
            return;
        }

        ItemStack out = left.copy();
        ItemStack right = this.inputSlots.getItem(1);
        ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(out));

        int leftRepairs = AnvilAndXpRules.getRepairCount(left);
        int rightRepairs = AnvilAndXpRules.getRepairCount(right);
        int nextRepairCount = leftRepairs;
        boolean durabilityRepaired = false;

        int opLevelCost = 0;
        int renameCost = 0;

        if (!right.isEmpty()) {
            boolean isBook = right.has(DataComponents.STORED_ENCHANTMENTS);

            if (out.isDamageableItem() && left.isValidRepairItem(right)) {
                // === CASE 1: MATERIAL REPAIR — every next repair costs +1 extra material (Diluc grants +1 free repair!) ===
                int stepHeal = Math.min(out.getDamageValue(), out.getMaxDamage() / 4);
                if (stepHeal <= 0) {
                    this.resultSlots.setItem(0, ItemStack.EMPTY);
                    this.cost.set(0);
                    this.broadcastChanges();
                    ci.cancel();
                    return;
                }

                int extraMats = AnvilAndXpRules.extraRepairMaterialsRequired(leftRepairs, hasDiluc);
                int available = right.getCount();
                if (available <= extraMats) {
                    // Not enough materials to cover repair surcharge + at least 1 repair step
                    this.genshincraft$repairMode.set(AnvilAndXpRules.ANVIL_MODE_INSUFFICIENT_MATERIALS);
                    this.genshincraft$repairValue.set(extraMats + 1);
                    this.resultSlots.setItem(0, ItemStack.EMPTY);
                    this.cost.set(0);
                    this.broadcastChanges();
                    ci.cancel();
                    return;
                }

                int usableSteps = available - extraMats;
                int stepsUsed = 0;
                while (stepHeal > 0 && stepsUsed < usableSteps) {
                    out.setDamageValue(out.getDamageValue() - stepHeal);
                    opLevelCost++;
                    stepsUsed++;
                    stepHeal = Math.min(out.getDamageValue(), out.getMaxDamage() / 4);
                }

                this.repairItemCountCost = stepsUsed + extraMats;
                durabilityRepaired = stepsUsed > 0;
                if (durabilityRepaired) {
                    nextRepairCount = leftRepairs + 1;
                    this.genshincraft$repairMode.set(AnvilAndXpRules.ANVIL_MODE_MATERIAL_REPAIR);
                    this.genshincraft$repairValue.set(extraMats);
                }
            } else {
                if (!isBook && (!out.is(right.getItem()) || !out.isDamageableItem())) {
                    this.resultSlots.setItem(0, ItemStack.EMPTY);
                    this.cost.set(0);
                    this.broadcastChanges();
                    ci.cancel();
                    return;
                }

                // === CASE 2: SAME-TOOL DURABILITY REPAIR — efficiency decreases per prior repair (Diluc slows decay + +1 free!) ===
                if (out.isDamageableItem() && !isBook) {
                    int leftRemain = left.getMaxDamage() - left.getDamageValue();
                    int rightRemain = right.getMaxDamage() - right.getDamageValue();
                    int baseAdded = rightRemain + (out.getMaxDamage() * 12 / 100);
                    int baseRepairCount = Math.max(leftRepairs, rightRepairs);
                    double eff = AnvilAndXpRules.sameToolRepairEfficiency(baseRepairCount, hasDiluc);
                    int effectiveAdded = Math.max(1, (int) Math.round(baseAdded * eff));
                    int newDamage = Math.max(0, out.getMaxDamage() - (leftRemain + effectiveAdded));

                    if (newDamage < out.getDamageValue()) {
                        out.setDamageValue(newDamage);
                        opLevelCost += 2;
                        durabilityRepaired = true;
                        nextRepairCount = baseRepairCount + 1;
                        this.genshincraft$repairMode.set(AnvilAndXpRules.ANVIL_MODE_SAME_TOOL_REPAIR);
                        this.genshincraft$repairValue.set((int) Math.round(eff * 100.0));
                    } else {
                        nextRepairCount = baseRepairCount;
                    }
                }

                // === ENCHANTMENT MERGING (Books or Same-Tool) — pure enchantment costs, ZERO prior-work scaling, World-Level Cap Scaling! ===
                int worldLevel = com.genshincraft.progression.WorldLevelProgression.getWorldLevel(this.player);
                ItemEnchantments rightEnchs = EnchantmentHelper.getEnchantmentsForCrafting(right);
                boolean anyApplied = false;
                boolean anyIncompatible = false;

                for (Object2IntMap.Entry<Holder<Enchantment>> entry : rightEnchs.entrySet()) {
                    Holder<Enchantment> enchHolder = entry.getKey();
                    int curLvl = enchantments.getLevel(enchHolder);
                    int addLvl = entry.getIntValue();
                    int finalLvl = (curLvl == addLvl) ? (addLvl + 1) : Math.max(addLvl, curLvl);
                    Enchantment ench = enchHolder.value();
                    int effectiveMaxLevel = com.genshincraft.progression.WorldLevelProgression
                            .effectiveVanillaEnchantMaxLevel(ench.getMaxLevel(), worldLevel);

                    boolean canApply = ench.canEnchant(left)
                            || this.player.hasInfiniteMaterials()
                            || left.is(Items.ENCHANTED_BOOK);

                    for (Holder<Enchantment> existing : enchantments.keySet()) {
                        if (!existing.equals(enchHolder) && !Enchantment.areCompatible(enchHolder, existing)) {
                            canApply = false;
                            opLevelCost++;
                        }
                    }

                    if (!canApply) {
                        anyIncompatible = true;
                        continue;
                    }

                    anyApplied = true;
                    if (finalLvl > effectiveMaxLevel) {
                        finalLvl = effectiveMaxLevel;
                    }
                    enchantments.set(enchHolder, finalLvl);

                    int anvilWeight = ench.getAnvilCost();
                    if (isBook) {
                        anvilWeight = Math.max(1, anvilWeight / 2);
                    }
                    opLevelCost += anvilWeight * finalLvl;
                    if (left.getCount() > 1) {
                        opLevelCost += 10;
                    }
                }

                if (anyIncompatible && !anyApplied && !durabilityRepaired) {
                    this.resultSlots.setItem(0, ItemStack.EMPTY);
                    this.cost.set(0);
                    this.broadcastChanges();
                    ci.cancel();
                    return;
                }
            }
        }

        // === RENAMING ===
        if (this.itemName == null || StringUtil.isBlank(this.itemName)) {
            if (left.has(DataComponents.CUSTOM_NAME)) {
                renameCost = 1;
                opLevelCost += renameCost;
                out.remove(DataComponents.CUSTOM_NAME);
            }
        } else if (!this.itemName.equals(left.getHoverName().getString())) {
            renameCost = 1;
            opLevelCost += renameCost;
            out.set(DataComponents.CUSTOM_NAME, Component.literal(this.itemName));
        }

        if (opLevelCost <= 0) {
            out = ItemStack.EMPTY;
            this.cost.set(0);
        } else {
            if (renameCost == opLevelCost && renameCost > 0) {
                this.onlyRenaming = true;
            }
            // Convert pure operation level-steps into flat XP POINTS (NO prior-work scaling, NO 40-level cap!)
            int xpPointCost = AnvilAndXpRules.anvilXpCostForOperationLevels(opLevelCost);
            this.cost.set(xpPointCost);

            // Clear legacy vanilla exponential REPAIR_COST and persist clean linear repair counter
            out.set(DataComponents.REPAIR_COST, 0);
            if (durabilityRepaired || nextRepairCount > 0) {
                AnvilAndXpRules.setRepairCount(out, nextRepairCount);
            }
            EnchantmentHelper.setEnchantments(out, enchantments.toImmutable());
        }

        this.resultSlots.setItem(0, out);
        this.broadcastChanges();
        ci.cancel();
    }
}
