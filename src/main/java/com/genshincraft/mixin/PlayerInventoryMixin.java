package com.genshincraft.mixin;

import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.inventory.ExpandedInventoryAccess;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * 1) Preserves GenshinCraft's locked Character Party tokens (hotbar slots 0-3) against dropping.
 * 2) Provides an Infinite Paged Player Inventory:
 *    - Vanilla hotbar (0..8), center main inventory (9..35), equipment (36..42), and dedicated
 *      Elytra slot (115) remain permanently pinned across every page.
 *    - Active page's 72 wing slots (43..114 = 36 Left + 36 Right) map to {@code pages.get(currentPage)},
 *      and additional pages (Page 2, Page 3, ..., Page ∞) grow dynamically on demand or auto-pickup!
 *    - Page 1 persists in vanilla slots 43..114 (100% backwards-compatible); Pages 2..∞ persist
 *      losslessly via {@link PlayerMixin} ValueOutput/ValueInput with full 26.4.1 DataComponents!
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
    public abstract int getSlotWithRemainingSpace(ItemStack stack);

    @Shadow
    public abstract void setChanged();

    @Shadow
    private boolean hasRemainingSpaceForItem(ItemStack existing, ItemStack incoming) {
        return false;
    }

    @Unique
    private final List<NonNullList<ItemStack>> genshincraft$pages = new ArrayList<>();

    @Unique
    private int genshincraft$currentPage = 0;

    @Unique
    private ItemStack genshincraft$elytraItem = ItemStack.EMPTY;

    @Unique
    private static NonNullList<ItemStack> genshincraft$createEmptyPage() {
        return NonNullList.withSize(ExpandedInventoryRules.SLOTS_PER_PAGE, ItemStack.EMPTY);
    }

    @Unique
    private NonNullList<ItemStack> genshincraft$ensurePage(int pageIndex) {
        int idx = Math.max(0, pageIndex);
        while (this.genshincraft$pages.size() <= idx) {
            this.genshincraft$pages.add(genshincraft$createEmptyPage());
        }
        return this.genshincraft$pages.get(idx);
    }

    @Unique
    private boolean genshincraft$isPageNonEmpty(NonNullList<ItemStack> page) {
        for (ItemStack st : page) {
            if (!st.isEmpty()) return true;
        }
        return false;
    }

    @Unique
    private void genshincraft$syncPageIfServer() {
        if (this.player instanceof ServerPlayer sp) {
            GenshinNetworking.syncInventoryPage(sp);
        }
    }

    @Override
    public NonNullList<ItemStack> genshincraft$getExtraItems() {
        return genshincraft$ensurePage(this.genshincraft$currentPage);
    }

    @Override
    public List<NonNullList<ItemStack>> genshincraft$getAllPages() {
        genshincraft$ensurePage(0);
        return Collections.unmodifiableList(this.genshincraft$pages);
    }

    @Override
    public int genshincraft$getCurrentPage() {
        return this.genshincraft$currentPage;
    }

    @Override
    public int genshincraft$getHighestNonEmptyPage() {
        genshincraft$ensurePage(0);
        for (int p = this.genshincraft$pages.size() - 1; p >= 0; p--) {
            if (genshincraft$isPageNonEmpty(this.genshincraft$pages.get(p))) {
                return p;
            }
        }
        return 0;
    }

    @Override
    public int genshincraft$getTotalDisplayPages() {
        return ExpandedInventoryRules.computeTotalDisplayPages(
                this.genshincraft$currentPage, genshincraft$getHighestNonEmptyPage());
    }

    @Override
    public int genshincraft$setCurrentPage(int requestedPage) {
        int highest = genshincraft$getHighestNonEmptyPage();
        int clamped = ExpandedInventoryRules.clampTargetPage(requestedPage, highest);
        genshincraft$ensurePage(clamped);
        this.genshincraft$currentPage = clamped;
        this.setChanged();
        return clamped;
    }

    @Override
    public ItemStack genshincraft$getElytraItem() {
        return this.genshincraft$elytraItem;
    }

    @Override
    public void genshincraft$setElytraItem(ItemStack stack) {
        this.genshincraft$elytraItem = stack == null ? ItemStack.EMPTY : stack;
    }

    /**
     * Merges {@code stack} into existing partial stacks on background pages (without creating new slots yet).
     * Returns true if any items were merged into a background page.
     */
    @Unique
    private boolean genshincraft$stackIntoBackgroundPages(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged()) return false;
        Inventory self = (Inventory) (Object) this;
        boolean movedAny = false;
        for (int p = 0; p < this.genshincraft$pages.size() && !stack.isEmpty(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            NonNullList<ItemStack> page = this.genshincraft$pages.get(p);
            for (int i = 0; i < page.size() && !stack.isEmpty(); i++) {
                ItemStack existing = page.get(i);
                if (!existing.isEmpty() && this.hasRemainingSpaceForItem(existing, stack)) {
                    int max = self.getMaxStackSize(existing);
                    int space = max - existing.getCount();
                    int add = Math.min(stack.getCount(), space);
                    if (add > 0) {
                        existing.grow(add);
                        existing.setPopTime(5);
                        stack.shrink(add);
                        movedAny = true;
                    }
                }
            }
        }
        if (movedAny) {
            this.setChanged();
            genshincraft$syncPageIfServer();
        }
        return movedAny;
    }

    /**
     * Inserts remaining items from {@code stack} across all existing pages and, if every page is full,
     * automatically allocates brand-new 72-slot pages so the player's inventory never runs out of room!
     */
    @Override
    public boolean genshincraft$insertIntoBackgroundOrNewPages(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Inventory self = (Inventory) (Object) this;
        boolean movedAny = false;
        genshincraft$ensurePage(0);

        // Pass 1: Merge with any existing partial stacks across ALL pages
        if (!stack.isDamaged()) {
            for (int p = 0; p < this.genshincraft$pages.size() && !stack.isEmpty(); p++) {
                NonNullList<ItemStack> page = this.genshincraft$pages.get(p);
                for (int i = 0; i < page.size() && !stack.isEmpty(); i++) {
                    ItemStack existing = page.get(i);
                    if (!existing.isEmpty() && this.hasRemainingSpaceForItem(existing, stack)) {
                        int max = self.getMaxStackSize(existing);
                        int add = Math.min(stack.getCount(), max - existing.getCount());
                        if (add > 0) {
                            existing.grow(add);
                            existing.setPopTime(5);
                            stack.shrink(add);
                            movedAny = true;
                        }
                    }
                }
            }
        }

        // Pass 2: Place into free slots across ALL existing pages (0..N-1)
        for (int p = 0; p < this.genshincraft$pages.size() && !stack.isEmpty(); p++) {
            NonNullList<ItemStack> page = this.genshincraft$pages.get(p);
            for (int i = 0; i < page.size() && !stack.isEmpty(); i++) {
                if (page.get(i).isEmpty()) {
                    int max = self.getMaxStackSize(stack);
                    int take = Math.min(stack.getCount(), Math.max(1, max));
                    ItemStack placed = stack.split(take);
                    placed.setPopTime(5);
                    page.set(i, placed);
                    movedAny = true;
                }
            }
        }

        // Pass 3: Auto-allocate new 72-slot pages infinitely until stack is completely stored!
        int safety = 0;
        while (!stack.isEmpty() && safety++ < 64) {
            NonNullList<ItemStack> newPage = genshincraft$createEmptyPage();
            this.genshincraft$pages.add(newPage);
            int max = self.getMaxStackSize(stack);
            int take = Math.min(stack.getCount(), Math.max(1, max));
            ItemStack placed = stack.split(take);
            placed.setPopTime(5);
            newPage.set(0, placed);
            movedAny = true;
        }

        if (movedAny) {
            this.setChanged();
            genshincraft$syncPageIfServer();
        }
        return movedAny;
    }

    @Override
    public long genshincraft$countBackgroundPageMora() {
        int nuggets = genshincraft$countBackgroundPageItem(Items.GOLD_NUGGET);
        int ingots = genshincraft$countBackgroundPageItem(Items.GOLD_INGOT);
        int blocks = genshincraft$countBackgroundPageItem(Items.GOLD_BLOCK);
        return GoldMoraEconomy.computeMoraFromGold(nuggets, ingots, blocks);
    }

    @Override
    public int genshincraft$countBackgroundPageItem(Item item) {
        if (item == null) return 0;
        int total = 0;
        for (int p = 0; p < this.genshincraft$pages.size(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            for (ItemStack st : this.genshincraft$pages.get(p)) {
                if (st.is(item)) total += st.getCount();
            }
        }
        return total;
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
    // Active Page Window (indices 43..114 -> current page's 72 slots; 115 -> Elytra)
    // -------------------------------------------------------------------------

    @Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
    private void genshincraft$expandedContainerSize(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ExpandedInventoryRules.TOTAL_CONTAINER_SIZE);
    }

    @Inject(method = "getItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$getExtraItem(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            cir.setReturnValue(genshincraft$getExtraItems().get(ExpandedInventoryRules.extraArrayIndex(slot)));
        } else if (ExpandedInventoryRules.isElytraInventoryIndex(slot)) {
            cir.setReturnValue(this.genshincraft$elytraItem);
        }
    }

    @Inject(method = "setItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$setExtraItem(int slot, ItemStack stack, CallbackInfo ci) {
        if (ExpandedInventoryRules.isExtraInventoryIndex(slot)) {
            genshincraft$getExtraItems().set(ExpandedInventoryRules.extraArrayIndex(slot), stack == null ? ItemStack.EMPTY : stack);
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
                    genshincraft$getExtraItems(), ExpandedInventoryRules.extraArrayIndex(slot), count));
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
            NonNullList<ItemStack> activePage = genshincraft$getExtraItems();
            int idx = ExpandedInventoryRules.extraArrayIndex(slot);
            ItemStack old = activePage.get(idx);
            activePage.set(idx, ItemStack.EMPTY);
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
        for (NonNullList<ItemStack> page : this.genshincraft$pages) {
            for (int i = 0; i < page.size(); i++) {
                if (page.get(i) == stack) {
                    page.set(i, ItemStack.EMPTY);
                    return;
                }
            }
        }
    }

    @Inject(method = "isEmpty", at = @At("RETURN"), cancellable = true)
    private void genshincraft$isEmptyCheckAllPages(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;
        if (!this.genshincraft$elytraItem.isEmpty()) {
            cir.setReturnValue(false);
            return;
        }
        for (NonNullList<ItemStack> page : this.genshincraft$pages) {
            for (ItemStack st : page) {
                if (!st.isEmpty()) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
    }

    @Inject(method = "clearContent", at = @At("TAIL"))
    private void genshincraft$clearAllPagesContent(CallbackInfo ci) {
        this.genshincraft$pages.clear();
        this.genshincraft$pages.add(genshincraft$createEmptyPage());
        this.genshincraft$currentPage = 0;
        this.genshincraft$elytraItem = ItemStack.EMPTY;
        genshincraft$syncPageIfServer();
    }

    @Inject(method = "dropAll", at = @At("TAIL"))
    private void genshincraft$dropAllPagesItems(CallbackInfo ci) {
        if (!this.genshincraft$elytraItem.isEmpty()) {
            ItemEntity dropped = this.player.createItemStackToDrop(this.genshincraft$elytraItem, true, false);
            if (dropped != null) {
                this.player.level().addFreshEntity(dropped);
            }
            this.genshincraft$elytraItem = ItemStack.EMPTY;
        }
        for (NonNullList<ItemStack> page : this.genshincraft$pages) {
            for (int i = 0; i < page.size(); i++) {
                ItemStack stack = page.get(i);
                if (!stack.isEmpty() && !(stack.getItem() instanceof CharacterSlotItem)) {
                    ItemEntity dropped = this.player.createItemStackToDrop(stack, true, false);
                    if (dropped != null) {
                        this.player.level().addFreshEntity(dropped);
                    }
                }
                page.set(i, ItemStack.EMPTY);
            }
        }
        this.genshincraft$pages.clear();
        this.genshincraft$pages.add(genshincraft$createEmptyPage());
        this.genshincraft$currentPage = 0;
        genshincraft$syncPageIfServer();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void genshincraft$tickAllPagesItems(CallbackInfo ci) {
        if (!this.genshincraft$elytraItem.isEmpty()) {
            this.genshincraft$elytraItem.inventoryTick(this.player.level(), this.player, net.minecraft.world.entity.EquipmentSlot.CHEST);
        }
        for (NonNullList<ItemStack> page : this.genshincraft$pages) {
            for (ItemStack stack : page) {
                if (!stack.isEmpty()) {
                    stack.inventoryTick(this.player.level(), this.player, null);
                }
            }
        }
    }

    @Inject(method = "fillStackedContents", at = @At("TAIL"))
    private void genshincraft$fillStackedContentsAllPages(StackedItemContents contents, CallbackInfo ci) {
        for (NonNullList<ItemStack> page : this.genshincraft$pages) {
            for (ItemStack stack : page) {
                if (!stack.isEmpty()) {
                    contents.accountSimpleStack(stack);
                }
            }
        }
    }

    @Inject(method = "contains(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void genshincraft$containsStackAllPages(ItemStack target, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        for (int p = 0; p < this.genshincraft$pages.size(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            for (ItemStack st : this.genshincraft$pages.get(p)) {
                if (!st.isEmpty() && ItemStack.isSameItemSameComponents(st, target)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Inject(method = "contains(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"), cancellable = true)
    private void genshincraft$containsTagAllPages(TagKey<Item> tag, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        for (int p = 0; p < this.genshincraft$pages.size(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            for (ItemStack st : this.genshincraft$pages.get(p)) {
                if (!st.isEmpty() && st.is(tag)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Inject(method = "contains(Ljava/util/function/Predicate;)Z", at = @At("RETURN"), cancellable = true)
    private void genshincraft$containsPredicateAllPages(Predicate<ItemStack> predicate, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        for (int p = 0; p < this.genshincraft$pages.size(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            for (ItemStack st : this.genshincraft$pages.get(p)) {
                if (!st.isEmpty() && predicate.test(st)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Inject(method = "clearOrCountMatchingItems", at = @At("RETURN"), cancellable = true)
    private void genshincraft$clearOrCountBackgroundPages(Predicate<ItemStack> predicate, boolean simulate, int maxCount,
                                                          Container craftSlots, CallbackInfoReturnable<Integer> cir) {
        int total = cir.getReturnValue();
        boolean unlimited = (maxCount == 0);
        if (!unlimited && total >= maxCount) return;
        boolean changedAny = false;
        for (int p = 0; p < this.genshincraft$pages.size(); p++) {
            if (p == this.genshincraft$currentPage) continue;
            NonNullList<ItemStack> page = this.genshincraft$pages.get(p);
            for (int i = 0; i < page.size(); i++) {
                ItemStack st = page.get(i);
                if (!st.isEmpty() && predicate.test(st)) {
                    int take = unlimited ? st.getCount() : Math.min(maxCount - total, st.getCount());
                    total += take;
                    if (!simulate) {
                        st.shrink(take);
                        if (st.isEmpty()) page.set(i, ItemStack.EMPTY);
                        changedAny = true;
                    }
                    if (!unlimited && total >= maxCount) break;
                }
            }
            if (!unlimited && total >= maxCount) break;
        }
        if (changedAny) {
            this.setChanged();
            genshincraft$syncPageIfServer();
        }
        cir.setReturnValue(total);
    }

    @Inject(method = "replaceWith", at = @At("TAIL"))
    private void genshincraft$replaceWithAllPages(Inventory other, CallbackInfo ci) {
        if (!(other instanceof ExpandedInventoryAccess otherExp)) return;
        this.genshincraft$pages.clear();
        for (NonNullList<ItemStack> srcPage : otherExp.genshincraft$getAllPages()) {
            NonNullList<ItemStack> copyPage = genshincraft$createEmptyPage();
            for (int i = 0; i < srcPage.size() && i < copyPage.size(); i++) {
                ItemStack st = srcPage.get(i);
                copyPage.set(i, st.isEmpty() ? ItemStack.EMPTY : st.copy());
            }
            this.genshincraft$pages.add(copyPage);
        }
        genshincraft$ensurePage(0);
        this.genshincraft$currentPage = Math.max(0, Math.min(otherExp.genshincraft$getCurrentPage(), this.genshincraft$pages.size() - 1));
        ItemStack srcElytra = otherExp.genshincraft$getElytraItem();
        this.genshincraft$elytraItem = srcElytra.isEmpty() ? ItemStack.EMPTY : srcElytra.copy();
        genshincraft$syncPageIfServer();
    }

    @Inject(method = "getFreeSlot", at = @At("RETURN"), cancellable = true)
    private void genshincraft$getFreeSlotExtra(CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        NonNullList<ItemStack> activePage = genshincraft$getExtraItems();
        for (int i = 0; i < activePage.size(); i++) {
            if (activePage.get(i).isEmpty()) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    @Inject(method = "getSlotWithRemainingSpace", at = @At("RETURN"), cancellable = true)
    private void genshincraft$getSlotWithSpaceExtra(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        NonNullList<ItemStack> activePage = genshincraft$getExtraItems();
        for (int i = 0; i < activePage.size(); i++) {
            if (this.hasRemainingSpaceForItem(activePage.get(i), stack)) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    @Inject(method = "findSlotMatchingItem", at = @At("RETURN"), cancellable = true)
    private void genshincraft$findSlotMatchingItemExtra(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != -1) return;
        NonNullList<ItemStack> activePage = genshincraft$getExtraItems();
        for (int i = 0; i < activePage.size(); i++) {
            ItemStack cur = activePage.get(i);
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
        NonNullList<ItemStack> activePage = genshincraft$getExtraItems();
        for (int i = 0; i < activePage.size(); i++) {
            ItemStack cur = activePage.get(i);
            if (!cur.isEmpty() && cur.is(item) && Inventory.isUsableForCrafting(cur)
                    && (match.isEmpty() || ItemStack.isSameItemSameComponents(match, cur))) {
                cir.setReturnValue(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i);
                return;
            }
        }
    }

    /**
     * 1) Handles damaged items going into extra slots 43..114 safely (vanilla writes directly to `this.items`).
     * 2) Consolidates matching partial stacks into background pages before consuming a brand-new empty slot!
     */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safeAddHead(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.isEmpty()) return;
        if (stack.isDamaged()) {
            int target = slot == -1 ? this.getFreeSlot() : slot;
            if (ExpandedInventoryRules.isExtraInventoryIndex(target)) {
                ItemStack copy = stack.copyAndClear();
                copy.setPopTime(5);
                this.setItem(target, copy);
                cir.setReturnValue(true);
            } else if (slot == -1 && target == -1) {
                if (genshincraft$insertIntoBackgroundOrNewPages(stack)) {
                    cir.setReturnValue(true);
                }
            }
            return;
        }
        if (slot == -1 && this.genshincraft$pages.size() > 1 && this.getSlotWithRemainingSpace(stack) == -1) {
            if (genshincraft$stackIntoBackgroundPages(stack) && stack.isEmpty()) {
                cir.setReturnValue(true);
            }
        }
    }

    /**
     * Infinite auto-overflow: if vanilla slots (0..35) AND the active page (43..114) are completely full,
     * automatically store the remainder across background pages or allocate a brand-new page!
     */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void genshincraft$infiniteAutoExpandOverflow(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot == -1 && !stack.isEmpty()) {
            if (genshincraft$insertIntoBackgroundOrNewPages(stack)) {
                cir.setReturnValue(true);
            }
        }
    }

    /** Safely swap hotbar item with an extra wing slot during Survival Pick Block. */
    @Inject(method = "pickSlot", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safePickFromExtraSlot(int slot, CallbackInfo ci) {
        if (!ExpandedInventoryRules.isExtraInventoryIndex(slot)) return;
        this.setSelectedSlot(this.getSuitableHotbarSlot());
        ItemStack held = this.getItem(this.selected);
        this.setItem(this.selected, this.getItem(slot));
        this.setItem(slot, held);
        ci.cancel();
    }

    /** Safely move displaced hotbar item into an extra wing slot or new page during Creative Pick Block. */
    @Inject(method = "addAndPickItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$safeAddAndPickItem(ItemStack stack, CallbackInfo ci) {
        this.setSelectedSlot(this.getSuitableHotbarSlot());
        if (!this.items.get(this.selected).isEmpty()) {
            ItemStack displaced = this.items.get(this.selected);
            int free = this.getFreeSlot();
            if (free != -1) {
                this.setItem(free, displaced);
            } else {
                genshincraft$insertIntoBackgroundOrNewPages(displaced.copy());
            }
        }
        this.items.set(this.selected, stack);
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // Persistence:
    // - Page 0 (Page 1) ALWAYS saves/loads inside vanilla ItemStackWithSlot slots 43..114 (100% backwards-compatible!)
    // - Pages 1..∞ & currentPage save/load inside Player ValueOutput/ValueInput (`genshincraft_inv_pages`)!
    // -------------------------------------------------------------------------

    @Inject(method = "save", at = @At("TAIL"))
    private void genshincraft$savePageZeroAndElytra(ValueOutput.TypedOutputList<ItemStackWithSlot> output, CallbackInfo ci) {
        NonNullList<ItemStack> pageZero = genshincraft$ensurePage(0);
        for (int i = 0; i < pageZero.size(); i++) {
            ItemStack stack = pageZero.get(i);
            if (!stack.isEmpty()) {
                output.add(new ItemStackWithSlot(ExpandedInventoryRules.EXTRA_SLOT_INDEX_START + i, stack));
            }
        }
        if (!this.genshincraft$elytraItem.isEmpty()) {
            output.add(new ItemStackWithSlot(ExpandedInventoryRules.ELYTRA_SLOT_INDEX, this.genshincraft$elytraItem));
        }
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void genshincraft$clearPagesBeforeLoad(ValueInput.TypedInputList<ItemStackWithSlot> input, CallbackInfo ci) {
        this.genshincraft$pages.clear();
        this.genshincraft$pages.add(genshincraft$createEmptyPage());
        this.genshincraft$currentPage = 0;
        this.genshincraft$elytraItem = ItemStack.EMPTY;
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void genshincraft$loadPageZeroAndElytra(ValueInput.TypedInputList<ItemStackWithSlot> input, CallbackInfo ci) {
        NonNullList<ItemStack> pageZero = genshincraft$ensurePage(0);
        for (ItemStackWithSlot entry : input) {
            if (ExpandedInventoryRules.isExtraInventoryIndex(entry.slot())) {
                pageZero.set(ExpandedInventoryRules.extraArrayIndex(entry.slot()), entry.stack());
            } else if (ExpandedInventoryRules.isElytraInventoryIndex(entry.slot())) {
                this.genshincraft$elytraItem = entry.stack();
            }
        }
    }

    @Override
    public void genshincraft$saveExtraPages(ValueOutput output) {
        if (output == null) return;
        output.putInt("genshincraft_inv_cur_page", this.genshincraft$currentPage);
        ValueOutput.ValueOutputList pagesOut = output.childrenList("genshincraft_inv_pages");
        for (int p = 1; p < this.genshincraft$pages.size(); p++) {
            NonNullList<ItemStack> page = this.genshincraft$pages.get(p);
            if (!genshincraft$isPageNonEmpty(page)) continue;
            ValueOutput pageChild = pagesOut.addChild();
            pageChild.putInt("page", p);
            ValueOutput.TypedOutputList<ItemStackWithSlot> itemsOut = pageChild.list("items", ItemStackWithSlot.CODEC);
            for (int i = 0; i < page.size(); i++) {
                ItemStack st = page.get(i);
                if (!st.isEmpty()) {
                    itemsOut.add(new ItemStackWithSlot(i, st));
                }
            }
        }
    }

    @Override
    public void genshincraft$loadExtraPages(ValueInput input) {
        if (input == null) return;
        genshincraft$ensurePage(0);
        for (ValueInput pageChild : input.childrenListOrEmpty("genshincraft_inv_pages")) {
            int p = pageChild.getIntOr("page", -1);
            if (p < 1 || p > 10_000) continue;
            NonNullList<ItemStack> page = genshincraft$ensurePage(p);
            for (ItemStackWithSlot entry : pageChild.listOrEmpty("items", ItemStackWithSlot.CODEC)) {
                if (entry.slot() >= 0 && entry.slot() < ExpandedInventoryRules.SLOTS_PER_PAGE) {
                    page.set(entry.slot(), entry.stack());
                }
            }
        }
        int savedPage = Math.max(0, input.getIntOr("genshincraft_inv_cur_page", 0));
        this.genshincraft$currentPage = ExpandedInventoryRules.clampTargetPage(savedPage, genshincraft$getHighestNonEmptyPage());
        genshincraft$ensurePage(this.genshincraft$currentPage);
    }
}
