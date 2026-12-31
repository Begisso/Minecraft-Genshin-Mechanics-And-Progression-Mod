package com.genshincraft.mixin;

import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.enchantment.EnchantingTableRules;
import com.genshincraft.enchantment.EnchantmentTableAccess;
import com.genshincraft.progression.WorldLevelProgression;
import net.minecraft.advancements.triggers.CriteriaTriggers;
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
import net.minecraft.world.item.enchantment.ItemEnchantments;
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
 * Supports 30 bookshelves on the Enchanting Table:
 * - Fresh Enchanting: Choose the first 2 enchantments directly at 30 books, spending flat XP points!
 * - Tier Upgrading (30 Books): Place ALREADY-ENCHANTED gear (or Enchanted Books) into the table to upgrade
 *   existing enchantment tiers up to {@code baseMax + World Level}, preserving all other enchantments!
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
    private Player genshincraft$ownerPlayer;

    @Unique
    private final DataSlot genshincraft$bookshelfCount = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$worldLevel = DataSlot.standalone();

    @Unique
    private final DataSlot genshincraft$tierUpgradeMode = DataSlot.standalone();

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
        this.genshincraft$ownerPlayer = inv.player;
        this.genshincraft$bookshelfCount.set(0);
        this.genshincraft$worldLevel.set(WorldLevelProgression.getWorldLevel(inv.player));
        this.genshincraft$tierUpgradeMode.set(0);
        this.genshincraft$chosenEnchant1.set(-1);
        this.genshincraft$chosenEnchant2.set(-1);

        this.addDataSlot(this.genshincraft$bookshelfCount);
        this.addDataSlot(this.genshincraft$worldLevel);
        this.addDataSlot(this.genshincraft$tierUpgradeMode);
        this.addDataSlot(this.genshincraft$chosenEnchant1);
        this.addDataSlot(this.genshincraft$chosenEnchant2);
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 0));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 1));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondEnchantClue, 2));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 0));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 1));
        this.addDataSlot(DataSlot.shared(this.genshincraft$secondLevelClue, 2));

        this.access.execute((level, pos) -> {
            this.genshincraft$bookshelfCount.set(EnchantingTableRules.countValidBookshelves(level, pos));
            this.genshincraft$worldLevel.set(WorldLevelProgression.getWorldLevel(this.genshincraft$ownerPlayer));
        });
    }

    @Override
    public int genshincraft$getBookshelfCount() {
        return this.genshincraft$bookshelfCount.get();
    }

    @Override
    public int genshincraft$getWorldLevel() {
        return this.genshincraft$worldLevel.get();
    }

    @Override
    public boolean genshincraft$isTierUpgradeMode() {
        return this.genshincraft$tierUpgradeMode.get() != 0;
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
            int wl = WorldLevelProgression.getWorldLevel(this.genshincraft$ownerPlayer);
            this.genshincraft$bookshelfCount.set(books);
            this.genshincraft$worldLevel.set(wl);
            if (!EnchantingTableRules.canChooseTwoEnchantments(books)) {
                this.genshincraft$chosenEnchant1.set(-1);
                this.genshincraft$chosenEnchant2.set(-1);
                this.broadcastChanges();
                return;
            }
            ItemStack item = this.enchantSlots.getItem(0);
            boolean upgradeMode = EnchantingTableRules.isUpgradeableEnchantedGear(item, books, wl);
            int validatedId = -1;
            if (enchantRegistryId >= 0 && !item.isEmpty()) {
                if (upgradeMode) {
                    if (EnchantingTableRules.resolveValidUpgradeChosenHolder(level.registryAccess(), item, wl, enchantRegistryId) != null) {
                        validatedId = enchantRegistryId;
                    }
                } else if (item.isEnchantable()) {
                    if (EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, enchantRegistryId) != null) {
                        validatedId = enchantRegistryId;
                    }
                }
            }

            if (choiceSlot == 0) {
                this.genshincraft$chosenEnchant1.set(validatedId);
                int otherId = this.genshincraft$chosenEnchant2.get();
                if (validatedId >= 0 && otherId >= 0) {
                    if (upgradeMode) {
                        if (validatedId == otherId) {
                            this.genshincraft$chosenEnchant2.set(-1);
                        }
                    } else {
                        Holder<Enchantment> h1 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, validatedId);
                        Holder<Enchantment> h2 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, otherId);
                        if (h1 == null || h2 == null || h1.equals(h2) || !Enchantment.areCompatible(h1, h2)) {
                            this.genshincraft$chosenEnchant2.set(-1);
                        }
                    }
                }
            } else {
                int firstId = this.genshincraft$chosenEnchant1.get();
                if (validatedId >= 0 && firstId >= 0) {
                    if (upgradeMode) {
                        if (validatedId == firstId) {
                            validatedId = -1;
                        }
                    } else {
                        Holder<Enchantment> h1 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, firstId);
                        Holder<Enchantment> h2 = EnchantingTableRules.resolveValidChosenHolder(level.registryAccess(), item, validatedId);
                        if (h1 != null && h2 != null && (h1.equals(h2) || !Enchantment.areCompatible(h1, h2))) {
                            validatedId = -1;
                        }
                    }
                }
                this.genshincraft$chosenEnchant2.set(validatedId);
            }
            this.slotsChanged(this.enchantSlots);
        });
    }

    @Unique
    private void genshincraft$clearTableState() {
        for (int i = 0; i < 3; i++) {
            this.costs[i] = 0;
            this.enchantClue[i] = -1;
            this.levelClue[i] = -1;
            this.genshincraft$secondEnchantClue[i] = -1;
            this.genshincraft$secondLevelClue[i] = -1;
        }
        this.genshincraft$tierUpgradeMode.set(0);
        this.genshincraft$chosenEnchant1.set(-1);
        this.genshincraft$chosenEnchant2.set(-1);
    }

    /**
     * Unified slotsChanged override handling BOTH:
     * 1) Fresh Enchanting (with 30-bookshelf dual choice)
     * 2) 30-Bookshelf Tier Upgrading on ALREADY-ENCHANTED gear & Enchanted Books (where vanilla isEnchantable() is false!)
     */
    @Inject(method = "slotsChanged", at = @At("HEAD"), cancellable = true)
    private void genshincraft$handleFreshAndTierUpgradeSlotsChanged(Container container, CallbackInfo ci) {
        if (container != this.enchantSlots) return;
        ItemStack stack = container.getItem(0);

        if (stack.isEmpty()) {
            genshincraft$clearTableState();
            this.access.execute((level, pos) -> {
                this.genshincraft$bookshelfCount.set(EnchantingTableRules.countValidBookshelves(level, pos));
                this.genshincraft$worldLevel.set(WorldLevelProgression.getWorldLevel(this.genshincraft$ownerPlayer));
            });
            this.broadcastChanges();
            ci.cancel();
            return;
        }

        this.access.execute((level, pos) -> {
            IdMap<Holder<Enchantment>> idMap = level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .asHolderIdMap();

            int books = EnchantingTableRules.countValidBookshelves(level, pos);
            int wl = WorldLevelProgression.getWorldLevel(this.genshincraft$ownerPlayer);
            this.genshincraft$bookshelfCount.set(books);
            this.genshincraft$worldLevel.set(wl);

            boolean dualMode = EnchantingTableRules.canChooseTwoEnchantments(books);
            boolean upgradeMode = EnchantingTableRules.isUpgradeableEnchantedGear(stack, books, wl);

            if (upgradeMode) {
                this.genshincraft$tierUpgradeMode.set(1);
                // Auto-prune invalid upgrade choices
                int c1 = this.genshincraft$chosenEnchant1.get();
                if (c1 >= 0 && EnchantingTableRules.resolveValidUpgradeChosenHolder(level.registryAccess(), stack, wl, c1) == null) {
                    this.genshincraft$chosenEnchant1.set(-1);
                    c1 = -1;
                }
                int c2 = this.genshincraft$chosenEnchant2.get();
                if (c2 >= 0 && (c2 == c1 || EnchantingTableRules.resolveValidUpgradeChosenHolder(level.registryAccess(), stack, wl, c2) == null)) {
                    this.genshincraft$chosenEnchant2.set(-1);
                    c2 = -1;
                }

                ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
                List<Holder<Enchantment>> upgradeable = EnchantingTableRules.getUpgradeableExistingEnchantments(stack, wl);
                int sumCur = 0;
                for (Holder<Enchantment> h : upgradeable) sumCur += existing.getLevel(h);
                int avgCur = Math.max(1, sumCur / Math.max(1, upgradeable.size()));

                for (int slot = 0; slot < 3; slot++) {
                    this.enchantClue[slot] = -1;
                    this.levelClue[slot] = -1;
                    this.genshincraft$secondEnchantClue[slot] = -1;
                    this.genshincraft$secondLevelClue[slot] = -1;

                    this.random.setSeed(this.enchantmentSeed.get() + slot * 31L);
                    List<EnchantmentInstance> upList = EnchantingTableRules.buildTierUpgradeResults(
                            level.registryAccess(), stack, slot, wl, c1, c2, this.random);
                    if (upList.isEmpty()) {
                        this.costs[slot] = 0;
                    } else {
                        this.costs[slot] = EnchantingTableRules.computeTierUpgradePowerCost(slot, avgCur);
                        EnchantmentInstance first = upList.get(0);
                        this.enchantClue[slot] = idMap.getId(first.enchantment());
                        this.levelClue[slot] = first.level();
                        if (upList.size() >= 2) {
                            EnchantmentInstance second = upList.get(1);
                            this.genshincraft$secondEnchantClue[slot] = idMap.getId(second.enchantment());
                            this.genshincraft$secondLevelClue[slot] = second.level();
                        }
                    }
                }
                this.broadcastChanges();
                return;
            }

            // === FRESH ENCHANTING MODE ===
            this.genshincraft$tierUpgradeMode.set(0);
            if (!stack.isEnchantable()) {
                genshincraft$clearTableState();
                this.broadcastChanges();
                return;
            }

            if (!dualMode) {
                this.genshincraft$chosenEnchant1.set(-1);
                this.genshincraft$chosenEnchant2.set(-1);
            } else {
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
        });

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

    /** Enchanting Table checks & spends flat XP POINTS instead of XP LEVELS, supporting BOTH Fresh Enchanting & 30-Book Tier Upgrading! */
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
                int books = EnchantingTableRules.countValidBookshelves(level, pos);
                int wl = WorldLevelProgression.getWorldLevel(player);
                boolean upgradeMode = EnchantingTableRules.isUpgradeableEnchantedGear(target, books, wl);

                List<EnchantmentInstance> list;
                if (upgradeMode) {
                    this.random.setSeed(this.enchantmentSeed.get() + id * 31L);
                    list = EnchantingTableRules.buildTierUpgradeResults(
                            level.registryAccess(), target, id, wl,
                            this.genshincraft$chosenEnchant1.get(),
                            this.genshincraft$chosenEnchant2.get(),
                            this.random);
                } else {
                    list = this.getEnchantmentList(level.registryAccess(), target, id, powerCost);
                }

                if (list != null && !list.isEmpty()) {
                    if (!player.hasInfiniteMaterials()) {
                        AnvilAndXpRules.consumePlayerXpPoints(player, xpPointCost);
                    }
                    player.onEnchantmentPerformed(target, 0);

                    if (upgradeMode) {
                        EnchantingTableRules.applyTierUpgrades(target, list);
                        this.enchantSlots.setItem(0, target);
                    } else {
                        if (target.is(Items.BOOK)) {
                            target = item.transmuteCopy(Items.ENCHANTED_BOOK);
                            this.enchantSlots.setItem(0, target);
                        }
                        for (EnchantmentInstance inst : list) {
                            target.enchant(inst.enchantment(), inst.level());
                        }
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
                            1.0f, level.getRandom().nextFloat() * 0.1f + (upgradeMode ? 1.08f : 0.9f));
                }
            });
            cir.setReturnValue(true);
            return;
        }
        cir.setReturnValue(false);
    }
}
