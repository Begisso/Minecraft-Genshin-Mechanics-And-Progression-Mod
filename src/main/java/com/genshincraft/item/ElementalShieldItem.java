package com.genshincraft.item;

import com.genshincraft.element.Element;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.Bogged;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Elemental Shield variations crafted in the EXACT vanilla Shield Y-shape (keeping the Iron Ingot):
 * - Vanilla Shield (untouched) = Dendro Shield
 * - Cryo Shield = 6 Ice + 1 Iron Ingot
 * - Pyro Shield = 6 Blaze Rods + 1 Iron Ingot
 * - Hydro Shield = 6 Water Buckets + 1 Iron Ingot (empty buckets kept after crafting!)
 * - Geo Shield = 6 Cobblestone + 1 Iron Ingot
 * - Electro Shield = 6 Redstone + 1 Iron Ingot
 * - Anemo Shield = 6 Feathers + 1 Iron Ingot
 *
 * Mobs can naturally spawn holding any of all 7 shields (equal vanilla-style spawn chance!),
 * blocking physical/same-element blows until shattered by Genshin counter-elements!
 */
public class ElementalShieldItem extends ShieldItem {
    private final Element element;
    private final String materialHint;

    public ElementalShieldItem(Element element, String materialHint, Properties properties) {
        super(properties);
        this.element = element;
        this.materialHint = materialHint;
    }

    public Element element() {
        return element;
    }

    /** Builds standard vanilla-equivalent 26.4.1 Shield Item.Properties with matching repair material. */
    public static Item.Properties shieldProperties(Item repairItem) {
        return new Item.Properties()
                .durability(336)
                .repairable(repairItem)
                .equippableUnswappable(EquipmentSlot.OFFHAND)
                .delayedComponent(DataComponents.BLOCKS_ATTACKS, registries -> new BlocksAttacks(
                        0.25f,
                        1.0f,
                        List.of(new BlocksAttacks.DamageReduction(90.0f, Optional.empty(), 0.0f, 1.0f)),
                        new BlocksAttacks.ItemDamageFunction(3.0f, 1.0f, 1.0f),
                        Optional.of(registries.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)),
                        Optional.of(SoundEvents.SHIELD_BLOCK),
                        Optional.of(SoundEvents.SHIELD_BREAK)
                ))
                .component(DataComponents.BREAK_SOUND, SoundEvents.SHIELD_BREAK);
    }

    /**
     * Resolves the Genshin Element of any held shield:
     * - Vanilla minecraft:shield -> Element.DENDRO (untouched vanilla item!)
     * - ElementalShieldItem -> its bound element (Cryo/Pyro/Hydro/Geo/Electro/Anemo)
     * - Anything else -> null
     */
    public static Element elementOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof ElementalShieldItem es) {
            return es.element();
        }
        if (stack.is(Items.SHIELD)) {
            return Element.DENDRO;
        }
        return null;
    }

    /** Returns the Item corresponding to each of the 7 Elemental Shields (Dendro = vanilla Shield!). */
    public static Item itemForElement(Element el) {
        return switch (el) {
            case CRYO -> ModItems.CRYO_SHIELD;
            case PYRO -> ModItems.PYRO_SHIELD;
            case HYDRO -> ModItems.HYDRO_SHIELD;
            case GEO -> ModItems.GEO_SHIELD;
            case ELECTRO -> ModItems.ELECTRO_SHIELD;
            case ANEMO -> ModItems.ANEMO_SHIELD;
            case ABYSS -> ModItems.ABYSSAL_SHIELD;
            case PHOTO -> ModItems.PHOTO_SHIELD;
            default -> Items.SHIELD; // Dendro = Vanilla Shield!
        };
    }

    /**
     * Picks one of the 7 shields for a newly-spawned humanoid mob:
     * All 7 shields (including vanilla Dendro Shield!) share equal base weight, with gentle thematic affinity
     * for naturally elemental mob subtypes (Stray -> Cryo, Drowned -> Hydro, Nether -> Pyro, etc.).
     */
    public static Item pickRandomShieldForMob(Mob mob, RandomSource rng) {
        if (rng.nextFloat() < 0.45f) {
            if (mob instanceof Stray) return ModItems.CRYO_SHIELD;
            if (mob instanceof Drowned) return ModItems.HYDRO_SHIELD;
            if (mob instanceof Bogged) return Items.SHIELD; // Dendro!
            if (mob instanceof Husk) return ModItems.GEO_SHIELD;
            if (mob instanceof WitherSkeleton || mob instanceof AbstractPiglin) return ModItems.PYRO_SHIELD;
        }
        Element[] seven = Element.sevenElements();
        return itemForElement(seven[rng.nextInt(seven.length)]);
    }

    /**
     * Authentic Genshin elemental shield shred multiplier when attacking a shield-bearing mob!
     * - Counter elements shred 3.5x - 4.0x durability!
     * - Same element is heavily resisted (0.2x)!
     */
    public static double shieldBreakMultiplier(Element shieldEl, Element attackEl, boolean isBlunt) {
        return com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(shieldEl, attackEl, isBlunt);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(this.getDescriptionId()).withStyle(s -> s.withColor(element.rgbColor()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal(element.displayName() + " Elemental Shield · Crafted from " + materialHint)
                .withStyle(s -> s.withColor(element.rgbColor())));
        tooltip.accept(Component.literal("Blocking melee attacks applies " + element.displayName() + " Aura to attackers!")
                .withStyle(s -> s.withColor(0xCCCCCC)));
        tooltip.accept(Component.literal("250% resistance vs " + element.displayName() + " elemental damage.")
                .withStyle(s -> s.withColor(0x88FFAA)));
    }
}
