package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.item.CharacterBannerItem;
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
 * Stamps a freshly rolled individual 5-star Character Event Banner + 3 distinct random 4-star rate-ups
 * onto every {@link CharacterBannerItem} generated inside Minecraft structure chests!
 */
public record RollCharacterBannerLootFunction(String region) implements LootItemFunction {
    public static final MapCodec<RollCharacterBannerLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.STRING.optionalFieldOf("region", "").forGetter(RollCharacterBannerLootFunction::region)
            ).apply(instance, RollCharacterBannerLootFunction::new)
    );

    public static void init() {
        Registry.register(
                BuiltInRegistries.LOOT_FUNCTION_TYPE,
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "roll_character_banner"),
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
        BannerDef rolled = BannerRegistry.rollRandomCharacterBanner(region, rng);
        CharacterBannerItem.writeToStack(stack, rolled);
        return stack;
    }
}
