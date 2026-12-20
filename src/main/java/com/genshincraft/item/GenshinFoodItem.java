package com.genshincraft.item;

import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodEffectHandler;
import com.genshincraft.food.FoodRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Consumable Genshin Impact Dish carrying its dishId in CustomData (supports all 239 Base & Character Specialty Dishes!).
 */
public class GenshinFoodItem extends Item {
    public GenshinFoodItem(Properties properties) {
        super(properties
                .food(new FoodProperties(0, 0f, true), Consumables.DEFAULT_FOOD));
    }

    public static ItemStack createStack(String dishId, int count) {
        ItemStack stack = new ItemStack(ModItems.GENSHIN_DISH, Math.max(1, count));
        setDishId(stack, dishId);
        return stack;
    }

    public static void setDishId(ItemStack stack, String dishId) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dishId", dishId == null ? "sweet_madame" : dishId);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static String getDishId(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return "sweet_madame";
        String id = cd.copyTag().getStringOr("dishId", "sweet_madame");
        return FoodRegistry.exists(id) ? id : "sweet_madame";
    }

    @Override
    public Component getName(ItemStack stack) {
        FoodDef def = FoodRegistry.get(getDishId(stack));
        if (def == null) return super.getName(stack);
        String prefix = def.isSpecialty() ? "★ " : "";
        return Component.literal(prefix + def.displayName()).withStyle(s -> s.withColor(def.rarityRgb()));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        FoodDef def = FoodRegistry.get(getDishId(stack));
        if (!level.isClientSide() && entity instanceof ServerPlayer sp && def != null) {
            FoodEffectHandler.applyDishEffects(sp, def);
        }
        return super.finishUsingItem(stack, level, entity);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        FoodDef def = FoodRegistry.get(getDishId(stack));
        if (def == null) return;
        String stars = "★".repeat(Math.max(1, def.rarity()));
        tooltip.accept(Component.literal(stars + " " + def.category().label + (def.isSpecialty() ? " · Specialty Dish" : ""))
                .withStyle(s -> s.withColor(def.rarityRgb())));
        tooltip.accept(Component.literal(def.effectSummary()).withStyle(s -> s.withColor(0x99FFBB)));
        if (def.isSpecialty() && !def.specialtyCharId().isEmpty()) {
            String cname = CharacterRegistry.exists(def.specialtyCharId())
                    ? CharacterRegistry.get(def.specialtyCharId()).displayName()
                    : def.specialtyCharId();
            tooltip.accept(Component.literal("Special Dish of " + cname).withStyle(s -> s.withColor(0xFFD740)));
        }
    }
}
