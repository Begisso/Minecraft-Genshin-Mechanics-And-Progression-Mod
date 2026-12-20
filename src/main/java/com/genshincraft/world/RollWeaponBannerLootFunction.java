package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.item.WeaponBannerItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

import java.util.Random;

/**
 * Stamps a freshly rolled individual 5-star Weapon Event Banner + 3 distinct random non-prototype 4-star rate-up weapons
 * onto every {@link WeaponBannerItem} generated inside Minecraft structure chests!
 */
public final class RollWeaponBannerLootFunction implements LootItemFunction {
    public static final RollWeaponBannerLootFunction INSTANCE = new RollWeaponBannerLootFunction();
    public static final MapCodec<RollWeaponBannerLootFunction> CODEC = MapCodec.unit(INSTANCE);

    public static void init() {
        Registry.register(
                BuiltInRegistries.LOOT_FUNCTION_TYPE,
                Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "roll_weapon_banner"),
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
        BannerDef rolled = BannerRegistry.rollRandomWeaponBanner(rng);
        WeaponBannerItem.writeToStack(stack, rolled);
        return stack;
    }
}
