package com.genshincraft.mixin;

import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.enchantment.EnchantingTableRules;
import com.genshincraft.enchantment.EnchantmentTableAccess;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Supports 30 bookshelves on the Enchanting Table and lets players choose the first 2 enchantments
 * once surrounded by 30 valid bookshelves, syncing bookshelf count, player choices, and dual clues
 * cleanly via vanilla {@code DataSlot}s!
 */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin extends AbstractContainerMenu implements EnchantmentTableAccess {

    @Shadow
    @Final
    private Container enchantSlots;

    @Shadow
    @Final
    private ContainerLevelAccess access;

    @Shadow
    @Final
    private RandomSource random;

    @Shadow
    @Final
    private DataSlot enchantmentSeed;

    @Shadow
    @Final
    public int[] costs;

    @Shadow
    @Final
    public int[] enchantClue;

    @Shadow
    @Final
    public int[] levelClue;

    @Shadow
    private List<EnchantmentInstance> getEnchantmentList(HolderGetter.Provider registries, ItemStack stack, int slot, int cost) {
        throw new AssertionError();
    }

    @Shadow
    public abstract void slotsChanged(Container container);

    @Unique
    private final DataSlot genshincraft$bookshelfCount = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$chosenEnchant1 = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$chosenEnchant2 = DataSlot.standalone();

    @Unique
    private final int[] genshincraft$secondEnchantClue = new int[]{-1, -1, -1};

    @Unique
    private final int[] genshincraft$secondLevelClue = new int[]{-1, -1, -1};

    protected EnchantmentMenuMixin(@Nullable MenuType<?> menuType, int containerId) {
        super(menuType, containerId);
    }

    @Inject(
            method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("TAIL")
    )
    private void genshincraft$registerDualChoiceDataSlots(int containerId, Inventory inv, ContainerLevelAccess access, CallbackInfo ci) {
        this.genshincraft$bookshelfCount.set(0);
        this.genshincraft$chosenEnchant1.set(-1);
        this.genshincraft$chosenEnchant2.set(-1);

        this.addDataSlot(this.genshincraft$bookshelfCount);
        this.addDataSlot(this.genshincraft$chosenEnchant1);
        this.addDataSlot(this.genshincraft$chosenEnchant2);
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 0));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 1));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 2));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 0));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 1));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 2));

        // Immediately count surrounding bookshelves so the 30-book badge & dual chooser appear as soon as the table opens!
        this.access.execute((level, pos) -> this.genshincraft$bookshelfCount.set(
                EnchantingTableRules.countValidBookshelves(level, pos)));
    }

    @Override
    public int genshincraft$getBookshelfCount() {
        return this.genshincraft$bookshelfCount.get();
    }

    @Override
    public int genshincraft$getChosenEnchantment1() {
        return this.genshincraft$chosenEnchant1.get();
    }

    @Override
    public int genshincraft$getChosenEnchantment2() {
        return this.genshincraft$chosenEnchant2.get();
    }

    @Override
    public int genshincraft$getSecondEnchantClue(int slot) {
        return (slot >= 0 && slot < 3) ? this.genshincraft$secondEnchantClue[slot] : -1;
    }

    @Override
    public int genshincraft$getSecondLevelClue(int slot) {
        return (slot >= 0 && slot < 3) ? this.genshincraft$secondLevelClue[slot] : -1;
    }

    @Override
    public void genshincraft$setChosenEnchantment(int choiceSlot, int enchantRegistryId) {
        if (choiceSlot != 0 && choiceSlot != 1) return;
        this.access.execute((level, pos) -> {
            int books = EnchantingTableRules.countValidBookshelves(level, pos);
            this.genshincraft$bookshelfCount.set(books);
            if (!EnchantingTableRules.canChooseTwoEnchantments(books)) {
                this.genshincraft$chosenEnchant1.set(-1);
                this.genshincraft$chosenEnchant2.set(-1);
                this.broadcastChanges();
                return;
            }
            ItemStack item = this.enchantSlots.getItem(0);
            int validatedId = -1;
            if (enchantRegistryId >= 0 && !item.isEmpty() && item.isEnchantable()) {
                Holder<Enchantment> h = EnchantingTableRules.resolveValidChosenHolder(
                        level.registryAccess(), item, enchantRegistryId);
                if (h != null) {
                    validatedId = enchantRegistryId;
                }
            }
            if (choiceSlot == 0) {
                this.genshincraft$chosenEnchant1.set(validatedId);
                // Clear choice #2 if now duplicate or mutually incompatible with new choice #1
                int otherId = this.genshincraft$chosenEnchant2.get();
                if (validatedId >= 0 && otherId >= 0) {
                    Holder<Enchantment> h1 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, validatedId);
                    Holder<Enchantment> h2 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, otherId);
                    if (h1 == null || h2 == null || h1.equals(h2) || !Enchantment.areCompatible(h1, h2)) {
                        this.genshincraft$chosenEnchant2.set(-1);
                    }
                }
            } else {
                int firstId = this.genshincraft$chosenEnchant1.get();
                if (validatedId >= 0 && firstId >= 0) {
                    Holder<Enchantment> h1 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, firstId);
                    Holder<Enchantment> h2 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, validatedId);
                    if (h1 != null && h2 != null && (h1.equals(h2) || !Enchantment.areCompatible(h1, h2))) {
                        validatedId = -1;
                    }
                }
                this.genshincraft$chosenEnchant2.set(validatedId);
            }
            this.slotsChanged(this.enchantSlots);
        });
    }

    @Inject(method = "slotsChanged", at = @At("TAIL"))
    private void genshincraft$resetSecondCluesOnEmptyOrUnenchantable(Container container, CallbackInfo ci) {
        if (container != this.enchantSlots) return;
        ItemStack stack = container.getItem(0);
        if (stack.isEmpty() || !stack.isEnchantable()) {
            for (int i = 0; i < 3; i++) {
                this.genshincraft$secondEnchantClue[i] = -1;
                this.genshincraft$secondLevelClue[i] = -1;
            }
            this.genshincraft$chosenEnchant1.set(-1);
            this.genshincraft$chosenEnchant2.set(-1);
            this.access.execute((level, pos) -> this.genshincraft$bookshelfCount.set(
                    EnchantingTableRules.countValidBookshelves(level, pos)));
            this.broadcastChanges();
        }
    }

    @Inject(method = "lambda$slotsChanged$0", at = @At("HEAD"), cancellable = true)
    private void genshincraft$compute30BookCostsAndDualClues(ItemStack stack, Level level, BlockPos pos, CallbackInfo ci) {
        IdMap<Holder<Enchantment>> idMap = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .asHolderIdMap();

        int books = EnchantingTableRules.countValidBookshelves(level, pos);
        this.genshincraft$bookshelfCount.set(books);

        boolean dualMode = EnchantingTableRules.canChooseTwoEnchantments(books);
        if (!dualMode) {
            this.genshincraft$chosenEnchant1.set(-1);
            this.genshincraft$chosenEnchant2.set(-1);
        } else {
            // Auto-prune any choice that is no longer valid for the newly inserted item (e.g. swapped Sword -> Bow)
            int c1 = this.genshincraft$chosenEnchant1.get();
            if (c1 >= 0 && EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), stack, c1) == null) {
                this.genshincraft$chosenEnchant1.set(-1);
                c1 = -1;
            }
            int c2 = this.genshincraft$chosenEnchant2.get();
            if (c2 >= 0) {
                Holder<Enchantment> h2 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), stack, c2);
                Holder<Enchantment> h1 = c1 >= 0 ? EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), stack, c1) : null;
                if (h2 == null || (h1 != null && (h1.equals(h2) || !Enchantment.areCompatible(h1, h2)))) {
                    this.genshincraft$chosenEnchant2.set(-1);
                }
            }
        }

        this.random.setSeed(this.enchantmentSeed.get());
        for (int slot = 0; slot < 3; slot++) {
            this.costs[slot] = EnchantmentHelper.getEnchantmentCost(this.random, slot, books, stack);
            this.enchantClue[slot] = -1;
            this.levelClue[slot] = -1;
            this.genshincraft$secondEnchantClue[slot] = -1;
            this.genshincraft$secondLevelClue[slot] = -1;
            if (this.costs[slot] < slot + 1) {
                this.costs[slot] = 0;
            }
        }

        for (int slot = 0; slot < 3; slot++) {
            if (this.costs[slot] > 0) {
                List<EnchantmentInstance> list = this.getEnchantmentList(level.registryAccess(), stack, slot, this.costs[slot]);
                if (list != null && !list.isEmpty()) {
                    if (dualMode) {
                        // At 30 bookshelves: always show exact 1st AND 2nd enchantments as clues!
                        EnchantmentInstance first = list.get(0);
                        this.enchantClue[slot] = idMap.getId(first.enchantment());
                        this.levelClue[slot] = first.level();
                        if (list.size() >= 2) {
                            EnchantmentInstance second = list.get(1);
                            this.genshincraft$secondEnchantClue[slot] = idMap.getId(second.enchantment());
                            this.genshincraft$secondLevelClue[slot] = second.level();
                        }
                    } else {
                        EnchantmentInstance clue = list.get(this.random.nextInt(list.size()));
                        this.enchantClue[slot] = idMap.getId(clue.enchantment());
                        this.levelClue[slot] = clue.level();
                    }
                }
            }
        }

        this.broadcastChanges();
        ci.cancel();
    }

    @Inject(method = "getEnchantmentList", at = @At("RETURN"), cancellable = true)
    private void genshincraft$applyChosenFirstTwoEnchantments(
            HolderGetter.Provider registries, ItemStack stack, int slot, int cost,
            CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        if (!EnchantingTableRules.canChooseTwoEnchantments(this.genshincraft$bookshelfCount.get())) {
            return;
        }
        int c1 = this.genshincraft$chosenEnchant1.get();
        int c2 = this.genshincraft$chosenEnchant2.get();
        if (c1 < 0 && c2 < 0) {
            return;
        }
        List<EnchantmentInstance> updated = EnchantingTableRules.applyChosenEnchantments(
                cir.getReturnValue(), registries, stack, cost, c1, c2);
        cir.setReturnValue(updated);
    }

    /** Enchanting Table checks & spends flat XP POINTS instead of XP LEVELS! */
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void genshincraft$enchantUsingXpPointsInsteadOfLevels(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (id < 0 || id >= this.costs.length) {
            cir.setReturnValue(false);
            return;
        }
        ItemStack item = this.enchantSlots.getItem(0);
        ItemStack lapis = this.enchantSlots.getItem(1);
        int lapisCost = id + 1;
        if ((lapis.isEmpty() || lapis.getCount() < lapisCost) && !player.hasInfiniteMaterials()) {
            cir.setReturnValue(false);
            return;
        }
        int powerCost = this.costs[id];
        int xpPointCost = AnvilAndXpRules.enchantmentXpCost(id, powerCost);
        if (powerCost > 0 && !item.isEmpty()
                && (player.hasInfiniteMaterials() || AnvilAndXpRules.getPlayerCurrentXp(player) >= xpPointCost)) {
            this.access.execute((level, pos) -> {
                ItemStack target = item;
                List<EnchantmentInstance> list = this.getEnchantmentList(level.registryAccess(), target, id, powerCost);
                if (list != null && !list.isEmpty()) {
                    // Spend flat XP points (0 levels!) and reroll enchantmentSeed cleanly
                    if (!player.hasInfiniteMaterials()) {
                        AnvilAndXpRules.consumePlayerXpPoints(player, xpPointCost);
                    }
                    player.onEnchantmentPerformed(target, 0);

                    if (target.is(Items.BOOK)) {
                        target = item.transmuteCopy(Items.ENCHANTED_BOOK);
                        this.enchantSlots.setItem(0, target);
                    }
                    for (EnchantmentInstance inst : list) {
                        target.enchant(inst.enchantment(), inst.level());
                    }

                    lapis.consume(lapisCost, player);
                    if (lapis.isEmpty()) {
                        this.enchantSlots.setItem(1, ItemStack.EMPTY);
                    }

                    player.awardStat(Stats.ENCHANT_ITEM);
                    if (player instanceof ServerPlayer sp) {
                        CriteriaTriggers.ENCHANTED_ITEM.trigger(sp, target, lapisCost);
                    }

                    this.enchantSlots.setChanged();
                    this.enchantmentSeed.set(player.getEnchantmentSeed());
                    this.slotsChanged(this.enchantSlots);
                    level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS,
                            1.0f, level.getRandom().nextFloat() * 0.1f + 0.9f);
                }
            });
            cir.setReturnValue(true);
            return;
        }
        cir.setReturnValue(false);
    }
}
