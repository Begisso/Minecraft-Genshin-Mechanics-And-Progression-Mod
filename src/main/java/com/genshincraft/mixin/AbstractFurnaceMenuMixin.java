package com.genshincraft.mixin;

import com.genshincraft.food.FoodRegistry;
import com.genshincraft.food.FurnaceCookingAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipePropertySet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds 3 extra culinary ingredient slots (container indices 3, 4, 5 -> menu indices 39, 40, 41)
 * to every Furnace / Smoker menu so players have 4 total ingredient slots for Genshin Cooking!
 */
@Mixin(AbstractFurnaceMenu.class)
public abstract class AbstractFurnaceMenuMixin extends AbstractContainerMenu {
    @Shadow
    @Final
    private Container container;

    protected AbstractFurnaceMenuMixin(MenuType<?> type, int containerId) {
        super(type, containerId);
    }

    @ModifyArg(
            method = "<init>(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/inventory/RecipeBookType;ILnet/minecraft/world/entity/player/Inventory;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/SimpleContainer;<init>(I)V"),
            index = 0
    )
    private static int genshincraft$expandClientSimpleContainer(int size) {
        return 6;
    }

    @Inject(
            method = "<init>(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/inventory/RecipeBookType;ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/Container;Lnet/minecraft/world/inventory/ContainerData;)V",
            at = @At("TAIL")
    )
    private void genshincraft$addThreeExtraIngredientSlots(
            MenuType<?> menuType,
            ResourceKey<RecipePropertySet> acceptedInputsKey,
            RecipeBookType recipeBookType,
            int containerId,
            Inventory playerInventory,
            Container container,
            ContainerData data,
            CallbackInfo ci
    ) {
        if (container instanceof FurnaceCookingAccess access && playerInventory.player != null) {
            access.genshincraft$setLastCookerUuid(playerInventory.player.getUUID());
        }
        if (container.getContainerSize() >= 6) {
            // Menu slots 39, 40, 41 -> Container indices 3, 4, 5 (neatly arranged left of Vanilla Slot 0 at 56,17!)
            this.addSlot(new Slot(container, 3, 37, 17, Slot.Section.INPUT));
            this.addSlot(new Slot(container, 4, 18, 17, Slot.Section.INPUT));
            this.addSlot(new Slot(container, 5, 37, 36, Slot.Section.INPUT));
        }
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$quickMoveExtraSlots(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> cir) {
        if (this.slots.size() < 42) return;

        // Shift-click OUT of our 3 extra ingredient slots (39, 40, 41) -> player inventory (3..39)
        if (slotIndex >= 39 && slotIndex < 42) {
            Slot slot = this.slots.get(slotIndex);
            if (!slot.hasItem()) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            ItemStack stack = slot.getItem();
            ItemStack copy = stack.copy();
            if (!this.moveItemStackTo(stack, 3, 39, false)) {
                cir.setReturnValue(ItemStack.EMPTY);
                return;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player, stack);
            cir.setReturnValue(copy);
            return;
        }

        // Shift-click a culinary ingredient from player inventory (3..39) when Slot 0 is occupied -> fill extra slots 39..41!
        if (slotIndex >= 3 && slotIndex < 39) {
            Slot slot = this.slots.get(slotIndex);
            if (slot.hasItem() && FoodRegistry.isCulinaryIngredient(slot.getItem())
                    && this.slots.get(0).hasItem()
                    && !ItemStack.isSameItemSameComponents(this.slots.get(0).getItem(), slot.getItem())) {
                ItemStack stack = slot.getItem();
                ItemStack copy = stack.copy();
                if (this.moveItemStackTo(stack, 39, 42, false)) {
                    if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
                    else slot.setChanged();
                    slot.onTake(player, stack);
                    cir.setReturnValue(copy);
                }
            }
        }
    }
}
