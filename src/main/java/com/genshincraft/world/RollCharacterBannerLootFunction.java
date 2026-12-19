package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.item.CharacterBannerItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.function.LootFunction;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import java.util.Random;

/**
 * Stamps a freshly rolled individual 5-star Character Event Banner + 3 distinct random 4-star rate-ups
 * onto every {@link CharacterBannerItem} generated inside Minecraft structure chests!
 */
public record RollCharacterBannerLootFunction(String region) implements LootFunction {
    public static final MapCodec<RollCharacterBannerLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.STRING.optionalFieldOf("region", "").forGetter(RollCharacterBannerLootFunction::region)
            ).apply(instance, RollCharacterBannerLootFunction::new)
    );

    public static final LootFunctionType<RollCharacterBannerLootFunction> TYPE = Registry.register(
            Registries.LOOT_FUNCTION_TYPE,
            Identifier.of(GenshinCraftMod.MOD_ID, "roll_character_banner"),
            new LootFunctionType<>(CODEC)
    );

    public static void init() {
        // Triggers static registration of TYPE
    }

    @Override
    public LootFunctionType<? extends LootFunction> getType() {
        return TYPE;
    }

    @Override
    public ItemStack apply(ItemStack stack, LootContext context) {
        Random rng = new Random(context.getRandom().nextLong());
        BannerDef rolled = BannerRegistry.rollRandomCharacterBanner(region, rng);
        CharacterBannerItem.writeToStack(stack, rolled);
        return stack;
    }
}
