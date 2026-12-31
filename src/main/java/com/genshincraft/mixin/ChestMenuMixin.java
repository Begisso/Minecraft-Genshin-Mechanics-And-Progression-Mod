package com.genshincraft.mixin;

import com.genshincraft.inventory.PagedChestMenuAccess;
import com.genshincraft.inventory.PagedChestSlot;
import com.genshincraft.inventory.TripleChestRules;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds 3-page navigation & multi-page Shift-Click overflow to Small Chests (81 slots = 3×27)
 * and Double Chests (162 slots = 3×54) while leaving Barrels, Ender Chests, and other 1-page
 * containers completely untouched!
 */
@Mixin(ChestMenu.class)
public abstract class ChestMenuMixin extends AbstractContainerMenu implements PagedChestMenuAccess {

    @Shadow
    @Final
    private Container container;

    @Shadow
    @Final
    private int containerRows;

    @Unique
    private final DataSlot genshincraft$chestPage = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$chestTotalPages = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$chestOccupancyMask = new DataSlot() {
        private int clientMask = 0;

        @Override
        public int get() {
            int pages = genshincraft$getTotalChestPages();
            int slotsPerPage = ChestMenuMixin.this.containerRows * 9;
            if (pages <= 1 || ChestMenuMixin.this.container.getContainerSize() <= slotsPerPage) {
                return this.clientMask;
            }
            return TripleChestRules.computePageOccupancyMask(ChestMenuMixin.this.container, slotsPerPage, pages);
        }

        @Override
        public void set(int value) {
            this.clientMask = value;
        }
    };

    protected ChestMenuMixin(@Nullable MenuType<?> menuType, int containerId) {
        super(menuType, containerId);
    }

    @Inject(method = "addChestGrid", at = @At("HEAD"), cancellable = true)
    private void genshincraft$addPagedChestGrid(Container container, int x, int y, CallbackInfo ci) {
        int slotsPerPage = this.containerRows * 9;
        int totalPages = TripleChestRules.computeTotalPages(container.getContainerSize(), slotsPerPage);
        if (totalPages <= 1) {
            return; // Normal 1-page container (Barrel, Ender Chest, client mirror SimpleContainer)
        }
        for (int row = 0; row < this.containerRows; row++) {
            for (int col = 0; col < 9; col++) {
                int localIdx = col + row * 9;
                this.addSlot(new PagedChestSlot(
                        container, localIdx, x + col * 18, y + row * 18, this, slotsPerPage));
            }
        }
        ci.cancel();
    }

    @Inject(
            method = "<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/Container;I)V",
            at = @At("TAIL")
    )
    private void genshincraft$registerChestPageDataSlots(MenuType<?> type, int containerId, Inventory inv,
                                                         Container container, int rows, CallbackInfo ci) {
        int slotsPerPage = rows * 9;
        int totalPages = TripleChestRules.computeTotalPages(container.getContainerSize(), slotsPerPage);
        this.genshincraft$chestPage.set(0);
        this.genshincraft$chestTotalPages.set(totalPages);
        this.addDataSlot(this.genshincraft$chestPage);
        this.addDataSlot(this.genshincraft$chestTotalPages);
        this.addDataSlot(this.genshincraft$chestOccupancyMask);
    }

    @Override
    public int genshincraft$getChestPage() {
        return TripleChestRules.clampPage(this.genshincraft$chestPage.get(), genshincraft$getTotalChestPages());
    }

    @Override
    public int genshincraft$getTotalChestPages() {
        return Math.max(1, this.genshincraft$chestTotalPages.get());
    }

    @Override
    public int genshincraft$getChestOccupancyMask() {
        return this.genshincraft$chestOccupancyMask.get();
    }

    @Override
    public int genshincraft$getChestTotalSlots() {
        return this.containerRows * 9 * genshincraft$getTotalChestPages();
    }

    @Override
    public boolean genshincraft$setChestPage(int targetPage) {
        int total = genshincraft$getTotalChestPages();
        if (total <= 1) return false;
        int clamped = TripleChestRules.clampPage(targetPage, total);
        if (clamped == this.genshincraft$chestPage.get()) {
            return true;
        }
        this.genshincraft$chestPage.set(clamped);
        this.broadcastFullState();
        return true;
    }

    @Override
    public boolean genshincraft$insertIntoOtherChestPages(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        int total = genshincraft$getTotalChestPages();
        int slotsPerPage = this.containerRows * 9;
        if (total <= 1 || this.container.getContainerSize() <= slotsPerPage) {
            return false;
        }
        return TripleChestRules.insertIntoAllPages(this.container, stack);
    }

    /**
     * When Shift-Clicking from the player's inventory into a paged Small/Double Chest and the
     * currently displayed chest page is full, automatically spill items into the remaining chest pages!
     */
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$quickMoveWithMultiPageChestOverflow(Player player, int slotIndex,
                                                                  CallbackInfoReturnable<ItemStack> cir) {
        int slotsPerPage = this.containerRows * 9;
        if (genshincraft$getTotalChestPages() <= 1 || this.container.getContainerSize() <= slotsPerPage) {
            return;
        }
        if (slotIndex < slotsPerPage || slotIndex >= this.slots.size()) {
            return; // Moving OUT of chest into player inventory uses vanilla + ExpandedInventory wing overflow!
        }
        Slot slot = this.slots.get(slotIndex);
        if (slot == null || !slot.hasItem()) {
            return;
        }
        ItemStack stack = slot.getItem();
        ItemStack originalCopy = stack.copy();

        // First try active visible chest page, then spill seamlessly into all 3 chest pages (81 or 162 slots)!
        boolean moved = this.moveItemStackTo(stack, 0, slotsPerPage, false);
        if (!stack.isEmpty()) {
            if (TripleChestRules.insertIntoAllPages(this.container, stack)) {
                moved = true;
            }
        }
        if (!moved) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        cir.setReturnValue(originalCopy);
    }
}
