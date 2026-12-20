package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.item.RecipeScrollItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.Random;
import java.util.Set;

/**
 * Rolls an UNLEARNED Genshin Cooking Recipe onto RecipeScrollItem inside vanilla chests!
 * - Already-learned recipes NEVER roll.
 * - Once the player learns ALL recipes, returns ItemStack.EMPTY so recipe scrolls stop spawning completely!
 */
public record RollRecipeScrollLootFunction(int minRarity, int maxRarity) implements LootItemFunction {
    public static final MapCodec<RollRecipeScrollLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.INT.optionalFieldOf("min_rarity", 1).forGetter(RollRecipeScrollLootFunction::minRarity),
                    Codec.INT.optionalFieldOf("max_rarity", 5).forGetter(RollRecipeScrollLootFunction::maxRarity)
            ).apply(instance, RollRecipeScrollLootFunction::new)
    );

    public static void init() {
        Registry.register(
                BuiltInRegistries.LOOT_FUNCTION_TYPE,
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "roll_recipe_scroll"),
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
        Set<String> learned = FoodRegistry.starterRecipeIds();
        Entity opener = context.getOptional(LootContextParams.THIS_ENTITY);
        if (opener instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            learned = data.unlockedRecipes;
        }
        Random rng = new Random(context.getRandom().nextLong());
        FoodDef rolled = FoodRegistry.pickRandomUnlearned(learned, null, minRarity, maxRarity, rng);
        if (rolled == null) {
            // All recipes already learned -> stop spawning recipe scrolls!
            return ItemStack.EMPTY;
        }
        RecipeScrollItem.setRecipeId(stack, rolled.id());
        return stack;
    }
}
