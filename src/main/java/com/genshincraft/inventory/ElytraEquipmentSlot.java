package com.genshincraft.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Dedicated Elytra equipment slot positioned directly near the Armor / Offhand slots
 * in the Survival Inventory so players can wear a full Chestplate AND an Elytra simultaneously!
 */
public class ElytraEquipmentSlot extends Slot {
    private final Player owner;

    public ElytraEquipmentSlot(Container container, Player owner, int slot, int x, int y) {
        super(container, slot, x, y, Slot.Section.EQUIPMENT);
        this.owner = owner;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return ExpandedInventoryRules.isElytraItem(stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        ItemStack stack = this.getItem();
        if (!stack.isEmpty() && !player.isCreative()
                && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
            return false;
        }
        return super.mayPickup(player);
    }

    @Override
    public void setByPlayer(ItemStack newStack, ItemStack oldStack) {
        if (this.owner != null && !ItemStack.isSameItemSameComponents(newStack, oldStack) && !newStack.isEmpty()) {
            this.owner.onEquipItem(EquipmentSlot.CHEST, oldStack, newStack);
        }
        super.setByPlayer(newStack, oldStack);
    }
}
