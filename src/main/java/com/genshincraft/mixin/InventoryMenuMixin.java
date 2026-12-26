package com.genshincraft.mixin;

import com.genshincraft.inventory.ElytraEquipmentSlot;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.ExpandedMenuAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1) Upgrades InventoryMenu's default crafting grid from 2×2 to a full 3×3 Crafting Table grid
 *    WITHOUT shifting a single vanilla slot index (0=Result, 1..4=first 4 craft slots, 5..8=Armor,
 *    9..35=Main Inv, 36..44=Hotbar, 45=Offhand, 46..117=Bag II & Bag III wings, 118..122=remaining 5 craft slots!).
 * 2) Attaches the 72 expanded Bag II & Bag III wing slots cleanly on both Server and Client.
 */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractCraftingMenu {
    // 3×3 grid coordinates neatly fitting the right half of Survival Inventory (x=88,106,124; y=17,35,53)
    @Unique
    private static final int[][] CRAFT_3X3_XY = {
            {88, 17}, {106, 17}, {124, 17},
            {88, 35}, {106, 35}, {124, 35},
            {88, 53}, {106, 53}, {124, 53}
    };

    @Unique
    private int genshincraft$extraCraftSlotStart = -1;

    @Unique
    private int genshincraft$elytraMenuSlot = -1;

    protected InventoryMenuMixin() {
        super(null, 0, 3, 3);
    }

    @Redirect(
            method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;addResultSlot(Lnet/minecraft/world/entity/player/Player;II)Lnet/minecraft/world/inventory/Slot;")
    )
    private Slot genshincraft$place3x3ResultSlot(InventoryMenu instance, Player owner, int x, int y) {
        return this.addResultSlot(owner, 154, 35);
    }

    @Redirect(
            method = "<init>",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;addCraftingGridSlots(II)V")
    )
    private void genshincraft$addFirstFourSlotsOf3x3Grid(InventoryMenu instance, int x, int y) {
        // Keep exact vanilla slot indices 1..4 for craftSlots[0..3]!
        for (int i = 0; i < 4; i++) {
            this.addSlot(new Slot(this.craftSlots, i, CRAFT_3X3_XY[i][0], CRAFT_3X3_XY[i][1], Slot.Section.INPUT));
        }
    }

    @org.spongepowered.asm.mixin.injection.ModifyConstant(
            method = "<init>",
            constant = @org.spongepowered.asm.mixin.injection.Constant(intValue = 77)
    )
    private int genshincraft$shiftOffhandLeftFor3x3Grid(int originalX) {
        return 66;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$attachExpandedAndRemaining3x3Slots(Inventory playerInventory, boolean active,
                                                                 Player owner, CallbackInfo ci) {
        // Attach the 72 Bag II & Bag III wing slots at indices 46..117
        ((ExpandedMenuAccess) this).genshincraft$attachExpandedSlots(playerInventory);

        // Append the remaining 5 slots of the 3×3 crafting grid (craftSlots[4..8]) at indices 118..122!
        this.genshincraft$extraCraftSlotStart = this.slots.size();
        for (int i = 4; i < 9; i++) {
            this.addSlot(new Slot(this.craftSlots, i, CRAFT_3X3_XY[i][0], CRAFT_3X3_XY[i][1], Slot.Section.INPUT));
        }

        // Dedicated Elytra equipment slot at (66, 44) right beside the player preview & above Offhand (66, 62)!
        this.genshincraft$elytraMenuSlot = this.slots.size();
        this.addSlot(new ElytraEquipmentSlot(playerInventory, owner, ExpandedInventoryRules.ELYTRA_SLOT_INDEX, 66, 44));
    }

    @Inject(method = "getInputGridSlots", at = @At("HEAD"), cancellable = true)
    private void genshincraft$returnAll9CraftingGridSlots(CallbackInfoReturnable<List<Slot>> cir) {
        if (this.genshincraft$extraCraftSlotStart >= 0 && this.slots.size() >= this.genshincraft$extraCraftSlotStart + 5) {
            List<Slot> all9 = new ArrayList<>(9);
            for (int i = 1; i <= 4; i++) all9.add(this.slots.get(i));
            for (int i = 0; i < 5; i++) all9.add(this.slots.get(this.genshincraft$extraCraftSlotStart + i));
            cir.setReturnValue(all9);
        }
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$quickMoveExtra3x3AndElytraSlots(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
        // 1) Shift-clicking out of the dedicated Elytra slot -> move to Main Inv / Hotbar (spills to Bag II/III if full!)
        if (this.genshincraft$elytraMenuSlot >= 0 && index == this.genshincraft$elytraMenuSlot) {
            Slot slot = this.slots.get(index);
            if (!slot.hasItem()) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            ItemStack stack = slot.getItem();
            ItemStack copy = stack.copy();
            if (!this.moveItemStackTo(stack, 9, 45, false)) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY, copy);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == copy.getCount()) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            slot.onTake(player, stack);
            cir.setReturnValue(copy);
            return;
        }

        // 2) Shift-clicking an Elytra from Main Inv / Hotbar (9..44) -> equip directly into the dedicated Elytra slot!
        if (this.genshincraft$elytraMenuSlot >= 0 && index >= 9 && index < 45
                && !this.slots.get(this.genshincraft$elytraMenuSlot).hasItem()) {
            Slot slot = this.slots.get(index);
            if (slot.hasItem() && ExpandedInventoryRules.isElytraItem(slot.getItem())) {
                ItemStack stack = slot.getItem();
                ItemStack copy = stack.copy();
                if (this.moveItemStackTo(stack, this.genshincraft$elytraMenuSlot, this.genshincraft$elytraMenuSlot + 1, false)) {
                    if (stack.isEmpty()) {
                        slot.setByPlayer(ItemStack.EMPTY, copy);
                    } else {
                        slot.setChanged();
                    }
                    slot.onTake(player, stack);
                    cir.setReturnValue(copy);
                    return;
                }
            }
        }

        // 3) Shift-clicking out of the extra 5 slots of the 3×3 crafting grid
        if (this.genshincraft$extraCraftSlotStart >= 0
                && index >= this.genshincraft$extraCraftSlotStart
                && index < this.genshincraft$extraCraftSlotStart + 5) {
            Slot slot = this.slots.get(index);
            if (!slot.hasItem()) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            ItemStack stack = slot.getItem();
            ItemStack copy = stack.copy();
            if (!this.moveItemStackTo(stack, 9, 45, false)) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY, copy);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == copy.getCount()) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            slot.onTake(player, stack);
            cir.setReturnValue(copy);
        }
    }
}
