package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Collectible Genshin Cooking Recipe Scroll found in vanilla chests and sold by Cook (Butcher) Villagers!
 * Right-click to permanently learn the recipe for cooking in any Furnace or Smoker!
 * Already-learned recipes stop spawning and are automatically replaced inside chests and traders!
 */
public class RecipeScrollItem extends Item {
    private static final Random RNG = new Random();

    public RecipeScrollItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createStack(String recipeId) {
        ItemStack stack = new ItemStack(ModItems.RECIPE_SCROLL, 1);
        if (recipeId != null && !recipeId.isEmpty()) {
            setRecipeId(stack, recipeId);
        }
        return stack;
    }

    public static void setRecipeId(ItemStack stack, String recipeId) {
        CompoundTag tag = new CompoundTag();
        tag.putString("recipeId", recipeId == null ? "" : recipeId);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static String getRecipeId(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return "";
        return cd.copyTag().getStringOr("recipeId", "");
    }

    @Override
    public Component getName(ItemStack stack) {
        String id = getRecipeId(stack);
        FoodDef def = FoodRegistry.get(id);
        if (def != null) {
            return Component.literal("Recipe: " + def.displayName()).withStyle(s -> s.withColor(def.rarityRgb()));
        }
        return Component.literal("Genshin Cooking Recipe Scroll").withStyle(s -> s.withColor(0xFFD966));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            String id = getRecipeId(stack);
            FoodDef target = FoodRegistry.get(id);

            // If blank or already learned, smartly reroll to a fresh unlearned recipe so no scroll is ever wasted!
            if (target == null || target.isSpecialty() || data.unlockedRecipes.contains(target.id())) {
                target = FoodRegistry.pickRandomUnlearned(data.unlockedRecipes, RNG);
            }

            if (target == null) {
                sp.sendSystemMessage(Component.literal("★ You have already mastered ALL " + FoodRegistry.baseCount() + " Genshin Cooking Recipes!")
                        .withStyle(s -> s.withColor(0xFFD740)));
                return InteractionResult.SUCCESS;
            }

            data.unlockedRecipes.add(target.id());
            if (!sp.isCreative()) {
                stack.shrink(1);
            }
            GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    GenshinSounds.WORLD_RECIPE_LEARN, SoundSource.PLAYERS, 0.9f, 1.0f);

            String ings = target.vanillaIngredients().stream()
                    .map(FoodRegistry::ingredientDisplayName)
                    .collect(Collectors.joining(" + "));
            int col = target.rarityRgb();
            sp.sendSystemMessage(Component.literal("★ Learned Recipe: " + target.displayName()
                    + " (" + target.rarity() + "★ " + target.category().label + ")!")
                    .withStyle(s -> s.withColor(col)));
            sp.sendSystemMessage(Component.literal("  Cook in Furnace/Smoker: " + ings
                    + "  [" + data.unlockedRecipes.size() + "/" + FoodRegistry.baseCount() + " unlocked]")
                    .withStyle(s -> s.withColor(0xCCEEFF)));
            PartyManager.syncToClient(sp);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        FoodDef def = FoodRegistry.get(getRecipeId(stack));
        if (def != null) {
            String stars = "★".repeat(Math.max(1, def.rarity()));
            tooltip.accept(Component.literal(stars + " " + def.category().label).withStyle(s -> s.withColor(def.rarityRgb())));
            tooltip.accept(Component.literal(def.effectSummary()).withStyle(s -> s.withColor(0x99FFBB)));
            String ings = def.vanillaIngredients().stream()
                    .map(FoodRegistry::ingredientDisplayName)
                    .collect(Collectors.joining(" + "));
            tooltip.accept(Component.literal("Furnace: " + ings).withStyle(s -> s.withColor(0xCCCCCC)));
        } else {
            tooltip.accept(Component.literal("Contains an undiscovered Genshin Food Recipe!").withStyle(s -> s.withColor(0xFFE088)));
        }
        tooltip.accept(Component.literal("Right-click to learn permanently.").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
