package com.genshincraft.mixin;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.food.FurnaceCookingAccess;
import com.genshincraft.item.GenshinFoodItem;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Expands vanilla Furnace / Smoker from 3 slots -> 6 slots (adding 3 extra ingredient slots: indices 3, 4, 5!)
 * so players can cook all 120 Genshin Base Dishes (2-4 vanilla Minecraft ingredients!) + 25% Character Specialty Dishes
 * while keeping 100% of vanilla single-slot smelting untouched!
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceBlockEntityMixin implements FurnaceCookingAccess {
    @Shadow
    protected NonNullList<ItemStack> items;

    @Shadow
    private int litTimeRemaining;

    @Shadow
    private int litTotalTime;

    @Shadow
    private int cookingTimer;

    @Shadow
    private int cookingTotalTime;

    @Shadow
    protected abstract int getBurnDuration(ServerLevel level, ItemStack fuel);

    @Unique
    private UUID genshincraft$lastCookerUuid;

    @Unique
    private static final Random GENSHIN_COOK_RNG = new Random();

    @Override
    public UUID genshincraft$getLastCookerUuid() {
        return this.genshincraft$lastCookerUuid;
    }

    @Override
    public void genshincraft$setLastCookerUuid(UUID uuid) {
        this.genshincraft$lastCookerUuid = uuid;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void genshincraft$expandToSixSlots(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                               RecipeType<? extends AbstractCookingRecipe> recipeType, CallbackInfo ci) {
        if (this.items.size() < 6) {
            this.items = NonNullList.withSize(6, ItemStack.EMPTY);
        }
    }

    @Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
    private void genshincraft$returnSixSlots(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(6);
    }

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void genshincraft$allowExtraIngredientSlots(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot >= 3 && slot <= 5) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void genshincraft$tickMultiSlotCooking(ServerLevel level, BlockPos pos, BlockState state,
                                                          AbstractFurnaceBlockEntity be, CallbackInfo ci) {
        FurnaceBlockEntityMixin self = (FurnaceBlockEntityMixin) (Object) be;
        if (self.items.size() < 6) {
            NonNullList<ItemStack> expanded = NonNullList.withSize(6, ItemStack.EMPTY);
            for (int i = 0; i < self.items.size(); i++) expanded.set(i, self.items.get(i));
            self.items = expanded;
        }

        ItemStack s0 = self.items.get(0);
        ItemStack s3 = self.items.get(3);
        ItemStack s4 = self.items.get(4);
        ItemStack s5 = self.items.get(5);

        // If extra slots 3,4,5 are ALL empty, let vanilla smelting handle Slot 0 normally!
        if (s3.isEmpty() && s4.isEmpty() && s5.isEmpty()) {
            return;
        }

        // Multi-ingredient Genshin Cooking active!
        FoodDef matched = FoodRegistry.matchFurnaceSlots(s0, s3, s4, s5);

        // Verify the cooking player has unlocked this recipe (starters are always unlocked!)
        ServerPlayer cooker = self.genshincraft$lastCookerUuid == null ? null
                : level.getServer().getPlayerList().getPlayer(self.genshincraft$lastCookerUuid);
        Set<String> unlocked = cooker != null
                ? GenshinAttachments.getPlayerData(cooker).unlockedRecipes
                : FoodRegistry.starterRecipeIds();
        boolean recipeUnlocked = matched != null && (matched.starterUnlocked() || unlocked.contains(matched.id()));

        boolean wasLit = self.litTimeRemaining > 0;
        boolean dirty = false;

        if (self.litTimeRemaining > 0) {
            self.litTimeRemaining--;
        }

        ItemStack resultSlot = self.items.get(2);
        ItemStack fuelSlot = self.items.get(1);
        ItemStack expectedOut = recipeUnlocked ? GenshinFoodItem.createStack(matched.id(), 1) : ItemStack.EMPTY;

        boolean canAcceptOutput = recipeUnlocked && (resultSlot.isEmpty()
                || (ItemStack.isSameItemSameComponents(resultSlot, expectedOut)
                && resultSlot.getCount() < resultSlot.getMaxStackSize()));

        if (canAcceptOutput && self.litTimeRemaining <= 0 && !fuelSlot.isEmpty()) {
            int burnDur = self.getBurnDuration(level, fuelSlot);
            if (burnDur > 0) {
                self.litTimeRemaining = burnDur;
                self.litTotalTime = burnDur;
                ItemStackTemplate remainder = fuelSlot.getItem().getCraftingRemainder();
                if (remainder != null && fuelSlot.getCount() == 1) {
                    self.items.set(1, remainder.create());
                } else {
                    fuelSlot.shrink(1);
                }
                dirty = true;
            }
        }

        int targetCookTime = (be instanceof SmokerBlockEntity) ? 100 : 200;
        if (self.litTimeRemaining > 0 && canAcceptOutput) {
            self.cookingTotalTime = targetCookTime;
            self.cookingTimer++;
            if (self.cookingTimer >= self.cookingTotalTime) {
                self.cookingTimer = 0;

                // Check 25% Character Specialty Dish proc if active party character matches,
                // AND 15% Culinary Mastery Double-Cook Special Passive (Barbara, Jean, Diona, Noelle, Xiangling, Xinyan, Yun Jin, Escoffier)!
                FoodDef finalDish = matched;
                boolean proccedSpecialty = false;
                boolean proccedBonusDish = false;
                if (cooker != null) {
                    PlayerGenshinData pData = GenshinAttachments.getPlayerData(cooker);
                    CharacterInstance active = pData.getActiveCharacter();
                    if (active != null) {
                        FoodDef spec = FoodRegistry.specialtyFor(matched.id(), active.characterId);
                        if (spec != null && GENSHIN_COOK_RNG.nextDouble() < 0.25) {
                            finalDish = spec;
                            proccedSpecialty = true;
                        }
                    }
                    if (CharacterSpecialPassives.hasDoubleCookPassive(pData) && GENSHIN_COOK_RNG.nextDouble() < 0.15) {
                        proccedBonusDish = true;
                    }
                }

                ItemStack crafted = GenshinFoodItem.createStack(finalDish.id(), 1);
                if (resultSlot.isEmpty()) {
                    self.items.set(2, crafted);
                } else if (ItemStack.isSameItemSameComponents(resultSlot, crafted)
                        && resultSlot.getCount() < resultSlot.getMaxStackSize()) {
                    resultSlot.grow(1);
                } else if (proccedSpecialty) {
                    // Result slot already holds base dish -> give specialty directly to cooker or drop cleanly!
                    if (cooker != null && cooker.getInventory().add(crafted)) {
                        // Added straight to inventory
                    } else {
                        net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, crafted);
                    }
                }

                if (proccedBonusDish) {
                    ItemStack bonusDish = GenshinFoodItem.createStack(matched.id(), 1);
                    ItemStack curOut = self.items.get(2);
                    if (ItemStack.isSameItemSameComponents(curOut, bonusDish) && curOut.getCount() < curOut.getMaxStackSize()) {
                        curOut.grow(1);
                    } else if (cooker != null && cooker.getInventory().add(bonusDish)) {
                        // Added directly to cooker inventory
                    } else {
                        net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, bonusDish);
                    }
                    if (cooker != null) {
                        cooker.sendOverlayMessage(Component.literal("★ Culinary Mastery! +1 Bonus " + matched.displayName() + "!")
                                .withStyle(s -> s.withColor(0x88FF99)));
                    }
                }

                if (proccedSpecialty && cooker != null) {
                    GenshinSounds.play(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                            GenshinSounds.UI_COOK_FINISH, SoundSource.BLOCKS, 0.9f, 1.05f);
                    cooker.sendSystemMessage(Component.literal("★ Specialty Dish! " + finalDish.displayName() + " crafted!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                } else {
                    GenshinSounds.play(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                            GenshinSounds.UI_COOK_FINISH, SoundSource.BLOCKS, 0.75f, 1.0f);
                }

                // Consume 1 of each non-empty ingredient slot (keeping empty buckets/bottles cleanly!)
                for (int idx : new int[]{0, 3, 4, 5}) {
                    ItemStack st = self.items.get(idx);
                    if (st.isEmpty()) continue;
                    ItemStackTemplate rem = st.getItem().getCraftingRemainder();
                    if (rem != null && st.getCount() == 1) {
                        self.items.set(idx, rem.create());
                    } else if (st.is(Items.HONEY_BOTTLE) && st.getCount() == 1) {
                        self.items.set(idx, new ItemStack(Items.GLASS_BOTTLE));
                    } else {
                        st.shrink(1);
                    }
                }
                dirty = true;
            }
        } else {
            if (self.cookingTimer > 0) {
                self.cookingTimer = Math.max(0, self.cookingTimer - 2);
            }
        }

        if (wasLit != (self.litTimeRemaining > 0)) {
            dirty = true;
            state = state.setValue(AbstractFurnaceBlock.LIT, self.litTimeRemaining > 0);
            level.setBlock(pos, state, 3);
        }

        if (dirty) {
            be.setChanged();
        }
        ci.cancel();
    }
}
