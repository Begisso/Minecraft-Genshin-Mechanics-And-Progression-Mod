package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.item.OculusItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

import java.util.Random;

/**
 * Rolls an Elemental Oculus element (optional preferred element or random across all 7 elements)
 * onto {@link OculusItem} found inside structure chests!
 */
public record RollOculusLootFunction(String preferredElement) implements LootItemFunction {
    public static final MapCodec<RollOculusLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.STRING.optionalFieldOf("preferred_element", "").forGetter(RollOculusLootFunction::preferredElement)
            ).apply(instance, RollOculusLootFunction::new)
    );

    public static void init() {
        Registry.register(
                BuiltInRegistries.LOOT_FUNCTION_TYPE,
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "roll_oculus"),
                CODEC
        );
    }

    @Override
    public MapCodec<? extends LootItemFunction> codec() {
        return CODEC;
    }

    @Override
    public void validate(ValidationContext context) {}

    @Override
    public ItemStack apply(ItemStack stack, LootContext context) {
        Random rng = new Random(context.getRandom().nextLong());
        Element chosen = null;
        if (preferredElement != null && !preferredElement.isEmpty() && rng.nextDouble() < 0.65) {
            Element pref = Element.fromId(preferredElement);
            if (pref != Element.PHYSICAL) chosen = pref;
        }
        if (chosen == null) {
            Element[] seven = Element.sevenElements();
            chosen = seven[rng.nextInt(seven.length)];
        }
        OculusItem.setElement(stack, chosen);
        return stack;
    }
}
