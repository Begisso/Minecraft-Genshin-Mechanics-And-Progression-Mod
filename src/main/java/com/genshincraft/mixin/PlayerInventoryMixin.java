package com.genshincraft.mixin;

import com.genshincraft.inventory.ExpandedInventoryAccess;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Preserves GenshinCraft's locked Character Party tokens (hotbar slots 0-3) against dropping.
 * 2) Triples Player Inventory storage from 36 slots to 108 slots by adding 72 extra slots at
 *    container indices 43..114 (Bag II = 43..78, Bag III = 79..114) while leaving vanilla
 *    Equipment slot indices 36..42 (Armor, Offhand, Body, Saddle) 100% untouched!
 */
@Mixin(Inventory.class)
public abstract class PlayerInventoryMixin implements ExpandedInventoryAccess {
    @Shadow
    @Final
    private NonNullList<ItemStack> items;

    @Shadow
    private int selected;

    @Shadow
    @Final
    public Player player;

    @Shadow
    public abstract int getSelectedSlot();

    @Shadow
    public abstract void setSelectedSlot(int slot);

    @Shadow
    public abstract int getSuitableHotbarSlot();

    @Shadow
    public abstract ItemStack getItem(int slot);

    @Shadow
    public abstract void setItem(int slot, ItemStack stack);

    @Shadow
    public abstract int getContainerSize();

    @Shadow
    public abstract int getFreeSlot();

    @Shadow
    private boolean hasRemainingSpaceForItem(ItemStack existing, ItemStack incoming) {
        return false;
    }

    @Unique
    private final NonNullList<ItemStack> genshincraft$extraItems =
            NonNullList.withSize(ExpandedInventoryRules.EXTRA_SLOTS_COUNT, ItemStack.EMPTY);

    @Unique
    private ItemStack genshincraft$elytraItem = ItemStack.EMPTY;

    @Override
    public NonNullList<ItemStack> genshincraft$getExtraItems() {
        return this.genshincraft$extraItems;
    }

    @Override
    public ItemStack genshincraft$getElytraItem() {
        return this.genshincraft$elytraItem;
    }

    @Override
    public void genshincraft$setElytraItem(ItemStack stack) {
        this.genshincraft$elytraItem = stack == null ? ItemStack.EMPTY : stack;
    }

    // -------------------------------------------------------------------------
    // Character slot protection (existing behavior)
    // -------------------------------------------------------------------------

    @Inject(method = "removeFromSelected", at = @At("HEAD"), cancellable = true)
    private void genshincraft$preventDroppingCharacterSlot(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        int sel = this.getSelectedSlot();
        if (sel >= 0 && sel < 4) {
            ItemStack st = this.getItem(sel);
            if (st.getItem() instanceof CharacterSlotItem) {
                cir.setReturnValue(ItemStack.EMPTY);
            }
        }
    }

    @Inject(method = "dropAll", at = @At("HEAD"))
    private void genshincraft$preserveCharacterSlotsBeforeDropAll(CallbackInfo ci) {
        for (int i = 0; i < this.getContainerSize(); i++) {
            if (this.getItem(i).getItem() instanceof CharacterSlotItem) {
                this.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tripled Inventory (indices 43..114 -> 72 extra slots; total 108 slots!)
    // -------------------------------------------------------------------------

    @Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
    private void genshincraft$expandedContainerSize(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ExpandedInventoryRules.TOTAL_CONTAINER_SIZE);
    }

    @Inject(method = "getItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$getExtraItem(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            cir.setReturnValue(this.genshincraft$extraItems.get(ExpandedInventoryRules.extraArrayIndex(slot)));
        } else if (ExpandedInventoryRules.isElytraInventoryIndex(slot)) {
            cir.setReturnValue(this.genshincraft$elytraItem);
        }
    }

    @Inject(method = "setItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$setExtraItem(int slot, ItemStack stack, CallbackInfo ci) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            this.genshincraft$extraItems.set(ExpandedInventoryRules.extraArrayIndex(slot), stack);
            ci.cancel();
        } else if (ExpandedInventoryRules.isElytraInventoryIndex(slot)) {
            this.genshincraft$elytraItem = stack == null ? ItemStack.EMPTY : stack;
            ci.cancel();
        }
    }

    @Inject(method = "removeItem(II)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void genshincraft$removeExtraItemCount(int slot, int count, CallbackInfoReturnable<ItemStack> cir) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            cir.setReturnValue(ContainerHelper.removeItem(
                    this.genshincraft$extraItems, ExpandedInventoryRules.extraArrayIndex(slot), count));
        } else if (ExpandedInventoryRules.isElytraInventoryIndex(slot)) {
            if (this.genshincraft$elytraItem.isEmpty() || count <= 0) {
                cir.setReturnValue(ItemStack.EMPTY);
            } else {
                ItemStack split = this.genshincraft$elytraItem.split(count);
                if (this.genshincraft$elytraItem.isEmpty()) {
                    this.genshincraft$elytraItem = ItemStack.EMPTY;
                }
                cir.setReturnValue(split);
            }
        }
    }

    @Inject(method = "removeItemNoUpdate", at = @At("HEAD"), cancellable = true)
    private void genshincraft$removeExtraItemNoUpdate(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            int idx = ExpandedInventoryRules.extraArrayIndex(slot);
            ItemStack old = this.genshincraft$extraItems.get(idx);
            this.genshincraft$extraItems.set(idx, ItemStack.EMPTY);
            cir.setReturnValue(old);
        } else if (ExpandedInventoryRules.isElytraInventoryIndex(slot)) {
            ItemStack old = this.genshincraft$elytraItem;
            this.genshincraft$elytraItem = ItemStack.EMPTY;
            cir.setReturnValue(old);
        }
    }

    @Inject(method = "removeItem(Lnet/minecraft/world/item/ItemStack;)V", at = @At("TAIL"))
    private void genshincraft$removeExtraItemByRef(ItemStack stack, CallbackInfo ci) {
        if (this.genshincraft$elytraItem == stack) {
            this.genshincraft$elytraItem = ItemStack.EMPTY;
            return;
        }
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            if (this.genshincraft$extraItems.get(i) == stack) {
                this.genshincraft$extraItems.set(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    @Inject(method = "isEmpty", at = @At("RETURN"), cancellable = true)
    private void genshincraft$isEmptyCheckExtra(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;
        if (!this.genshincraft$elytraItem.isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        for (ItemStack st : this.genshincraft$extraItems) {
            if (!st.isEmpty()) {
                cir.setReturnValue(false);
                return;
            }
        }
    }

    @Inject(method = "clearContent", at = @At("TAIL"))
    private void genshincraft$clearExtraContent(CallbackInfo ci) {
        this.genshincraft$extraItems.clear();
        this.genshincraft$elytraItem = ItemStack.EMPTY;
    }

    @Inject(method = "dropAll", at = @At("TAIL"))
    private void genshincraft$dropAllExtraItems(CallbackInfo ci) {
        if (!this.genshincraft$elytraItem.isEmpty()) {
            ItemEntity dropped = this.player.createItemStackToDrop(this.genshincraft$elytraItem, true, false);
            if (dropped != null) {
                this.player.level().addFreshEntity(dropped);
            }
            this.genshincraft$elytraItem = ItemStack.EMPTY;
        }
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            ItemStack stack = this.genshincraft$extraItems.get(i);
            if (!stack.isEmpty()) {
                ItemEntity dropped = this.player.createItemStackToDrop(stack, true, false);
                if (dropped != null) {
                    this.player.level().addFreshEntity(dropped);
                }
                this.genshincraft$extraItems.set(i, ItemStack.EMPTY);
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void genshincraft$tickExtraItems(CallbackInfo ci) {
        if (!this.genshincraft$elytraItem.isEmpty()) {
            this.genshincraft$elytraItem.inventoryTick(this.player.level(), this.player, net.minecraft.world.entity.EquipmentSlot.CHEST);
        }
        for (ItemStack stack : this.genshincraft$extraItems) {
            if (!stack.isEmpty()) {
                stack.inventoryTick(this.player.level(), this.player, null);
            }
        }
    }

    @Inject(method = "fillStackedContents", at = @At("TAIL"))
    private void genshincraft$fillStackedContentsExtra(StackedItemContents contents, CallbackInfo ci) {
        for (ItemStack stack : this.genshincraft$extraItems) {
            if (!stack.isEmpty()) {
                contents.accountSimpleStack(stack);
            }
        }
    }

    @Inject(method = "getFreeSlot", at = @At("RETURN"), cancellable = true)
    private void genshincraft$getFreeSlotExtra(CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            if (this.genshincraft$extraItems.get(i).isEmpty()) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    @Inject(method = "getSlotWithRemainingSpace", at = @At("RETURN"), cancellable = true)
    private void genshincraft$getSlotWithSpaceExtra(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            if (this.hasRemainingSpaceForItem(this.genshincraft$extraItems.get(i), stack)) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    @Inject(method = "findSlotMatchingItem", at = @At("RETURN"), cancellable = true)
    private void genshincraft$findSlotMatchingItemExtra(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            ItemStack cur = this.genshincraft$extraItems.get(i);
            if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(stack, cur)) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    @Inject(method = "findSlotMatchingCraftingIngredient", at = @At("RETURN"), cancellable = true)
    private void genshincraft$findSlotMatchingCraftingExtra(Holder<Item> item, ItemStack match,
                                                            CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            ItemStack cur = this.genshincraft$extraItems.get(i);
            if (!cur.isEmpty() && cur.is(item) && Inventory.isUsableForCrafting(cur)
                    && (match.isEmpty() || ItemStack.isSameItemSameComponents(match, cur))) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    /**
     * Vanilla `Inventory.add(int, ItemStack)` writes directly to `this.items.set(slot, ...)` when
     * `stack.isDamaged()` is true, which would throw IndexOutOfBoundsException if `slot >= 43`!
     */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safeAddDamagedToExtraSlot(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.isEmpty() || !stack.isDamaged()) return;
        int target = slot == -1 ? this.getFreeSlot() : slot;
        if (ExpandedInventoryRules.isExtraInventoryIndex(target)) {
            ItemStack copy = stack.copyAndClear();
            copy.setPopTime(5);
            this.setItem(target, copy);
            cir.setReturnValue(true);
        }
    }

    /** Safely swap hotbar item with an extra Bag II/III slot during Survival Pick Block. */
    @Inject(method = "pickSlot", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safePickFromExtraSlot(int slot, CallbackInfo ci) {
        if (!ExpandedInventoryRules.isExtraInventoryIndex(slot)) return;
        this.setSelectedSlot(this.getSuitableHotbarSlot());
        ItemStack held = this.getItem(this.selected);
        this.setItem(this.selected, this.getItem(slot));
        this.setItem(slot, held);
        ci.cancel();
    }

    /** Safely move displaced hotbar item into an extra Bag II/III slot during Creative Pick Block. */
    @Inject(method = "addAndPickItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safeAddAndPickItem(ItemStack stack, CallbackInfo ci) {
        this.setSelectedSlot(this.getSuitableHotbarSlot());
        if (!this.items.get(this.selected).isEmpty()) {
            int free = this.getFreeSlot();
            if (free != -1) {
                this.setItem(free, this.items.get(this.selected));
            }
        }
        this.items.set(this.selected, stack);
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // Persistence: saves/loads extra slots 43..114 inside vanilla ItemStackWithSlot list (0..255)!
    // -------------------------------------------------------------------------

    @Inject(method = "save", at = @At("TAIL"))
    private void genshincraft$saveExtraSlots(ValueOutput.TypedOutputList<ItemStackWithSlot> output, CallbackInfo ci) {
        for (int i = 0; i < this.genshincraft$extraItems.size(); i++) {
            ItemStack stack = this.genshincraft$extraItems.get(i);
            if (!stack.isEmpty()) {
                output.add(new ItemStackWithSlot(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i, stack));
            }
        }
        if (!this.genshincraft$elytraItem.isEmpty()) {
            output.add(new ItemStackWithSlot(ExpandedInventoryRules.ELYTRA_SLOT_INDEX, this.genshincraft$elytraItem));
        }
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void genshincraft$clearExtraSlotsBeforeLoad(ValueInput.TypedInputList<ItemStackWithSlot> input, CallbackInfo ci) {
        this.genshincraft$extraItems.clear();
        this.genshincraft$elytraItem = ItemStack.EMPTY;
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void genshincraft$loadExtraSlots(ValueInput.TypedInputList<ItemStackWithSlot> input, CallbackInfo ci) {
        for (ItemStackWithSlot entry : input) {
            if (ExpandedInventoryRules.isExtraInventoryIndex(entry.slot())
                    || ExpandedInventoryRules.isElytraInventoryIndex(entry.slot())) {
                this.setItem(entry.slot(), entry.stack());
            }
        }
    }
}
