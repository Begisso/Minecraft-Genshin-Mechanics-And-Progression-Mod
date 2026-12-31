package com.genshincraft.mixin;

import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.inventory.ExpandedMenuAccess;
import com.genshincraft.inventory.ExpandedWingSlot;
import com.genshincraft.inventory.StackLimitRules;
import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class ScreenHandlerMixin implements ExpandedMenuAccess {
    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Shadow
    public abstract ItemStack getCarried();

    @Shadow
    public abstract void setCarried(ItemStack stack);

    @Shadow
    protected abstract Slot addSlot(Slot slot);

    @Shadow
    protected abstract boolean moveItemStackTo(ItemStack stack, int startIndex, int endIndex, boolean reverseDirection);

    @Unique
    private int genshincraft$extraSlotStart = -1;

    @Unique
    private int genshincraft$firstPlayerInvMenuSlot = -1;

    @Unique
    private boolean genshincraft$inWingOverflow = false;

    @Override
    public boolean genshincraft$hasExpandedSlots() {
        return this.genshincraft$extraSlotStart >= 0;
    }

    @Override
    public int genshincraft$getExtraSlotStart() {
        return this.genshincraft$extraSlotStart;
    }

    @Override
    public int genshincraft$getFirstPlayerInvMenuSlot() {
        return this.genshincraft$firstPlayerInvMenuSlot;
    }

    @Override
    public void genshincraft$attachExpandedSlots(Inventory playerInventory) {
        if (this.genshincraft$extraSlotStart >= 0 || playerInventory == null) {
            return;
        }
        // Only attach to menus that actually show the player's main 27-slot inventory (indices 9..35).
        // Automatically includes Inventory, Chest, Crafting, Furnace, Shulker, Villager, Anvil, Mount, etc.,
        // and automatically skips Lectern and CreativeModeInventoryScreen$ItemPickerMenu!
        int firstPlayerSlot = -1;
        for (int i = 0; i < this.slots.size(); i++) {
            Slot s = this.slots.get(i);
            if (s.container == playerInventory && s.getContainerSlot() >= 9 && s.getContainerSlot() < 36) {
                firstPlayerSlot = i;
                break;
            }
        }
        if (firstPlayerSlot < 0) {
            return;
        }

        this.genshincraft$firstPlayerInvMenuSlot = firstPlayerSlot;
        this.genshincraft$extraSlotStart = this.slots.size();

        for (int offset = 0; offset < ExpandedInventoryRules.EXTRA_SLOTS_COUNT; offset++) {
            int containerSlot = ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + offset;
            int wing = ExpandedInventoryRules.wingForExtraOffset(offset);
            int col = ExpandedInventoryRules.colForExtraOffset(offset);
            int row = ExpandedInventoryRules.rowForExtraOffset(offset);
            // Default relative coords for standard 176x166 screens (dynamically refined by AbstractContainerScreenMixin)
            int defaultX = (wing == 0)
                    ? (-ExpandedInventoryRules.WING_GAP - ExpandedInventoryRules.WING_PANEL_WIDTH + ExpandedInventoryRules.PANEL_PAD_X + col * ExpandedInventoryRules.SLOT_SIZE + 1)
                    : (176 + ExpandedInventoryRules.WING_GAP + ExpandedInventoryRules.PANEL_PAD_X + col * ExpandedInventoryRules.SLOT_SIZE + 1);
            int defaultY = 16 + ExpandedInventoryRules.PANEL_HEADER_H + row * ExpandedInventoryRules.SLOT_SIZE + 1;
            this.addSlot(new ExpandedWingSlot(playerInventory, containerSlot, defaultX, defaultY, wing, col, row));
        }
    }

    /** Lock Character Party tokens in hotbar slots 0..3 from being moved or swapped in any screen. */
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void genshincraft$lockCharacterSlotsInScreens(int slotIndex, int button, ContainerInput input,
                                                          Player player, CallbackInfo ci) {
        if (input == ContainerInput.SWAP && button >= 0 && button < 4) {
            ci.cancel();
            return;
        }
        if (this.getCarried().getItem() instanceof CharacterSlotItem) {
            // Self-heal immediately instead of permanently locking clicks if a token ever reached the cursor!
            this.setCarried(ItemStack.EMPTY);
            ci.cancel();
            return;
        }
        if (slotIndex >= 0 && slotIndex < this.slots.size()) {
            Slot slot = this.slots.get(slotIndex);
            if (slot != null && slot.getItem().getItem() instanceof CharacterSlotItem) {
                ci.cancel();
            }
        }
    }

    /**
     * Handles Shift-Click (`QUICK_MOVE`) directly when clicking one of the 72 expanded Bag II / Bag III slots,
     * moving items cleanly into the open container (or Armor/Offhand/Hotbar/Main in InventoryMenu).
     */
    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void genshincraft$quickMoveFromExpandedWing(int slotIndex, int button, ContainerInput input,
                                                        Player player, CallbackInfo ci) {
        if (input != ContainerInput.QUICK_MOVE || !this.genshincraft$hasExpandedSlots()) {
            return;
        }
        if (slotIndex < this.genshincraft$extraSlotStart
                || slotIndex >= this.genshincraft$extraSlotStart + ExpandedInventoryRules.EXTRA_SLOTS_COUNT
                || slotIndex >= this.slots.size()) {
            return;
        }
        Slot slot = this.slots.get(slotIndex);
        if (!slot.mayPickup(player) || !slot.hasItem()) {
            ci.cancel();
            return;
        }
        ItemStack stack = slot.getItem();
        if (stack.getItem() instanceof CharacterSlotItem) {
            ci.cancel();
            return;
        }

        boolean moved = false;
        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
        int firstInv = this.genshincraft$firstPlayerInvMenuSlot;
        int invMainEnd = Math.min(firstInv + 27, this.genshincraft$extraSlotStart);
        int hotbarEnd = Math.min(firstInv + 36, this.genshincraft$extraSlotStart);

        this.genshincraft$inWingOverflow = true;
        try {
            if (self instanceof InventoryMenu) {
                // 0) Try dedicated Elytra slot first if item is an Elytra!
                if (ExpandedInventoryRules.isElytraItem(stack)) {
                    for (int i = 0; i < this.slots.size(); i++) {
                        Slot s = this.slots.get(i);
                        if (s instanceof com.genshincraft.inventory.ElytraEquipmentSlot && !s.hasItem()) {
                            moved = this.moveItemStackTo(stack, i, i + 1, false);
                            break;
                        }
                    }
                }
                // 1) Try armor slot if equippable
                EquipmentSlot eq = player.getEquipmentSlotForItem(stack);
                if (!moved && eq.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                    int armorMenuSlot = 8 - eq.getIndex();
                    if (armorMenuSlot >= 5 && armorMenuSlot <= 8 && !this.slots.get(armorMenuSlot).hasItem()) {
                        moved = this.moveItemStackTo(stack, armorMenuSlot, armorMenuSlot + 1, false);
                    }
                }
                // 2) Try offhand if offhand item (e.g., shield)
                if (!moved && eq == EquipmentSlot.OFFHAND && this.slots.size() > 45 && !this.slots.get(45).hasItem()) {
                    moved = this.moveItemStackTo(stack, 45, 46, false);
                }
                // 3) Hotbar (36..45), then center main inventory (9..36)
                if (!moved) {
                    moved = this.moveItemStackTo(stack, 36, 45, false);
                }
                if (!moved) {
                    moved = this.moveItemStackTo(stack, 9, 36, false);
                }
            } else if (self instanceof net.minecraft.world.inventory.EnchantmentMenu) {
                // Route Lapis Lazuli straight to Slot 1 and enchantable items (1 max) to Slot 0!
                if (stack.is(net.minecraft.world.item.Items.LAPIS_LAZULI)) {
                    moved = this.moveItemStackTo(stack, 1, 2, false);
                } else if (!this.slots.get(0).hasItem() && this.slots.get(0).mayPlace(stack)) {
                    ItemStack single = stack.copyWithCount(1);
                    stack.shrink(1);
                    this.slots.get(0).setByPlayer(single);
                    moved = true;
                }
                if (!moved && hotbarEnd > invMainEnd) {
                    moved = this.moveItemStackTo(stack, invMainEnd, hotbarEnd, false);
                }
                if (!moved && invMainEnd > firstInv) {
                    moved = this.moveItemStackTo(stack, firstInv, invMainEnd, false);
                }
            } else {
                // Try container slots before player inventory (skipping output-only slots via Slot.mayPlace)
                if (firstInv > 0) {
                    moved = genshincraft$moveIntoPlaceableRange(stack, 0, firstInv);
                }
                // Overflow into other pages of tripled Small Chests (81) & Double Chests (162)!
                if (!stack.isEmpty() && self instanceof com.genshincraft.inventory.PagedChestMenuAccess pagedChest) {
                    if (pagedChest.genshincraft$insertIntoOtherChestPages(stack)) {
                        moved = true;
                    }
                }
                // Also support GenshinCraft's 3 extra furnace culinary slots (39..42)
                if (!moved && self instanceof AbstractFurnaceMenu && this.genshincraft$extraSlotStart >= 42) {
                    moved = genshincraft$moveIntoPlaceableRange(stack, 39, 42);
                }
                // Fallback: move between wing -> hotbar -> main inventory
                if (!moved && hotbarEnd > invMainEnd) {
                    moved = this.moveItemStackTo(stack, invMainEnd, hotbarEnd, false);
                }
                if (!moved && invMainEnd > firstInv) {
                    moved = this.moveItemStackTo(stack, firstInv, invMainEnd, false);
                }
            }
        } finally {
            this.genshincraft$inWingOverflow = false;
        }

        if (moved) {
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            slot.onTake(player, stack);
        }
        ci.cancel();
    }

    @Unique
    private boolean genshincraft$moveIntoPlaceableRange(ItemStack stack, int start, int end) {
        boolean movedAny = false;
        for (int i = start; i < end && !stack.isEmpty(); i++) {
            Slot target = this.slots.get(i);
            if (target.mayPlace(stack)) {
                if (this.moveItemStackTo(stack, i, i + 1, false)) {
                    movedAny = true;
                }
            }
        }
        return movedAny;
    }

    /**
     * When ANY vanilla menu Shift-Clicks items into the player's standard 27/36 inventory slots and
     * those slots are full, automatically spill the remainder into the 72 Bag II & Bag III wing slots!
     */
    @Inject(method = "moveItemStackTo", at = @At("RETURN"), cancellable = true)
    private void genshincraft$overflowShiftClickToWings(ItemStack stack, int startIndex, int endIndex,
                                                        boolean reverseDirection, CallbackInfoReturnable<Boolean> cir) {
        if (this.genshincraft$inWingOverflow || !this.genshincraft$hasExpandedSlots() || stack.isEmpty()) {
            return;
        }
        int firstInv = this.genshincraft$firstPlayerInvMenuSlot;
        int extraStart = this.genshincraft$extraSlotStart;
        // Trigger only when vanilla targeted the standard player inventory range (and did NOT already include wings)
        if (startIndex >= firstInv && startIndex <= firstInv + 27
                && endIndex >= firstInv + 27 && endIndex <= extraStart) {
            this.genshincraft$inWingOverflow = true;
            try {
                boolean extraMoved = this.moveItemStackTo(stack, extraStart,
                        Math.min(this.slots.size(), extraStart + ExpandedInventoryRules.EXTRA_SLOTS_COUNT),
                        reverseDirection);
                if (!stack.isEmpty() && extraStart < this.slots.size()
                        && this.slots.get(extraStart).container instanceof com.genshincraft.inventory.ExpandedInventoryAccess exp) {
                    if (exp.genshincraft$insertIntoBackgroundOrNewPages(stack)) {
                        extraMoved = true;
                    }
                }
                if (extraMoved && !cir.getReturnValue()) {
                    cir.setReturnValue(true);
                }
            } finally {
                this.genshincraft$inWingOverflow = false;
            }
        }
    }

    /** Handles vanilla button-click page switching for tripled Small Chests (81) & Double Chests (162)! */
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void genshincraft$handlePagedChestButtons(Player player, int buttonId, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof com.genshincraft.inventory.PagedChestMenuAccess chest
                && chest.genshincraft$getTotalChestPages() > 1) {
            if (buttonId == com.genshincraft.inventory.TripleChestRules.BTN_PREV_PAGE) {
                cir.setReturnValue(chest.genshincraft$setChestPage(chest.genshincraft$getChestPage() - 1));
                return;
            }
            if (buttonId == com.genshincraft.inventory.TripleChestRules.BTN_NEXT_PAGE) {
                cir.setReturnValue(chest.genshincraft$setChestPage(chest.genshincraft$getChestPage() + 1));
                return;
            }
            if (buttonId >= com.genshincraft.inventory.TripleChestRules.BTN_JUMP_PAGE_BASE
                    && buttonId < com.genshincraft.inventory.TripleChestRules.BTN_JUMP_PAGE_BASE + chest.genshincraft$getTotalChestPages()) {
                cir.setReturnValue(chest.genshincraft$setChestPage(
                        buttonId - com.genshincraft.inventory.TripleChestRules.BTN_JUMP_PAGE_BASE));
                return;
            }
        }
    }

    /**
     * Keep Creative middle-drag (`quickCraftType == 2`) placing 64 per slot (or 1 for durability items)
     * instead of 999,999,999 per slot.
     */
    @Inject(method = "getQuickCraftPlaceCount", at = @At("HEAD"), cancellable = true)
    private static void genshincraft$cleanCreativeDragPlaceCount(int dragSlotCount, int quickCraftType,
                                                                 ItemStack carried, CallbackInfoReturnable<Integer> cir) {
        if (quickCraftType == 2) {
            cir.setReturnValue(StackLimitRules.getCreativePickCount(carried));
        }
    }
}
