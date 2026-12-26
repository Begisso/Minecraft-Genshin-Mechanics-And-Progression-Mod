package com.genshincraft.world;

import com.genshincraft.item.ModItems;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;

/**
 * Injects Individual Character Event Wish Banners across ALL 7 Nations (including Snezhnaya!),
 * Standard & Weapon Banners, Intertwined Fates, Prototype Billets, Sealed Weapons, Artifact Reliquaries,
 * Talent Books, Elemental Gems, and Crowns into vanilla Minecraft structure chests!
 */
public final class ModLootTables {
    private ModLootTables() {}

    public static void init() {
        RollCharacterBannerLootFunction.init();
        RollWeaponBannerLootFunction.init();
        RollRecipeScrollLootFunction.init();
        RollOculusLootFunction.init();

        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (!source.isBuiltin()) return;

            // Elemental Oculi inside chests across EVERY structure (villages, caves/mineshafts, underwater, temples, nether, end)!
            if (matches(key, BuiltInLootTables.VILLAGE_PLAINS_HOUSE, BuiltInLootTables.VILLAGE_TAIGA_HOUSE,
                    BuiltInLootTables.VILLAGE_SAVANNA_HOUSE, BuiltInLootTables.VILLAGE_DESERT_HOUSE,
                    BuiltInLootTables.VILLAGE_SNOWY_HOUSE, BuiltInLootTables.VILLAGE_BUTCHER,
                    BuiltInLootTables.SIMPLE_DUNGEON, BuiltInLootTables.PILLAGER_OUTPOST, BuiltInLootTables.RUINED_PORTAL)) {
                addOculusPool(tableBuilder, "anemo", 0.24f);
            }
            if (matches(key, BuiltInLootTables.ABANDONED_MINESHAFT, BuiltInLootTables.STRONGHOLD_CORRIDOR,
                    BuiltInLootTables.STRONGHOLD_LIBRARY)) {
                addOculusPool(tableBuilder, "geo", 0.28f);
            }
            if (matches(key, BuiltInLootTables.SHIPWRECK_TREASURE, BuiltInLootTables.UNDERWATER_RUIN_BIG,
                    BuiltInLootTables.BURIED_TREASURE, BuiltInLootTables.TRIAL_CHAMBERS_REWARD_RARE)) {
                addOculusPool(tableBuilder, "hydro", 0.30f);
            }
            if (matches(key, BuiltInLootTables.JUNGLE_TEMPLE, BuiltInLootTables.DESERT_PYRAMID,
                    BuiltInLootTables.WOODLAND_MANSION)) {
                addOculusPool(tableBuilder, "dendro", 0.30f);
            }
            if (matches(key, BuiltInLootTables.NETHER_BRIDGE, BuiltInLootTables.BASTION_TREASURE,
                    BuiltInLootTables.BASTION_OTHER)) {
                addOculusPool(tableBuilder, "pyro", 0.30f);
            }
            if (matches(key, BuiltInLootTables.IGLOO_CHEST, BuiltInLootTables.ANCIENT_CITY_ICE_BOX,
                    BuiltInLootTables.ANCIENT_CITY)) {
                addOculusPool(tableBuilder, "cryo", 0.30f);
            }
            if (matches(key, BuiltInLootTables.END_CITY_TREASURE)) {
                addOculusPool(tableBuilder, "electro", 0.34f);
            }

            // Cook / Village Kitchen & House Chests: Genshin Cooking Recipe Scrolls!
            if (matches(key, BuiltInLootTables.VILLAGE_BUTCHER, BuiltInLootTables.VILLAGE_PLAINS_HOUSE,
                    BuiltInLootTables.VILLAGE_TAIGA_HOUSE, BuiltInLootTables.VILLAGE_SAVANNA_HOUSE,
                    BuiltInLootTables.VILLAGE_DESERT_HOUSE, BuiltInLootTables.VILLAGE_SNOWY_HOUSE)) {
                addRecipeScrollPool(tableBuilder, 1, 3, key.equals(BuiltInLootTables.VILLAGE_BUTCHER) ? 0.55f : 0.28f);
            }

            // Standard & Mondstadt 5* Character Banners
            if (matches(key, BuiltInLootTables.VILLAGE_PLAINS_HOUSE, BuiltInLootTables.VILLAGE_TAIGA_HOUSE,
                    BuiltInLootTables.SIMPLE_DUNGEON, BuiltInLootTables.PILLAGER_OUTPOST, BuiltInLootTables.RUINED_PORTAL)) {
                addItemPool(tableBuilder, ModItems.BANNER_STANDARD, 0.22f);
                addCharacterBannerPool(tableBuilder, "Mondstadt", 0.34f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.06f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.22f);
                addItemPool(tableBuilder, ModItems.DUST_OF_AZOTH, 0.25f);
            }

            // Liyue 5* Character Banners + Weapon Banners
            if (matches(key, BuiltInLootTables.ABANDONED_MINESHAFT, BuiltInLootTables.STRONGHOLD_CORRIDOR,
                    BuiltInLootTables.STRONGHOLD_LIBRARY, BuiltInLootTables.SIMPLE_DUNGEON)) {
                addCharacterBannerPool(tableBuilder, "Liyue", 0.34f);
                addWeaponBannerPool(tableBuilder, 0.20f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.08f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.34f);
                addRandomBilletPool(tableBuilder, 0.05f);
                addRecipeScrollPool(tableBuilder, 1, 3, 0.24f);
            }

            // Inazuma 5* Character Banners
            if (matches(key, BuiltInLootTables.SHIPWRECK_TREASURE, BuiltInLootTables.RUINED_PORTAL,
                    BuiltInLootTables.UNDERWATER_RUIN_BIG)) {
                addCharacterBannerPool(tableBuilder, "Inazuma", 0.35f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.08f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.22f);
                addItemPool(tableBuilder, ModItems.DUST_OF_AZOTH, 0.25f);
            }

            // Sumeru 5* Character Banners + Weapon Banners
            if (matches(key, BuiltInLootTables.JUNGLE_TEMPLE, BuiltInLootTables.DESERT_PYRAMID,
                    BuiltInLootTables.WOODLAND_MANSION)) {
                addCharacterBannerPool(tableBuilder, "Sumeru", 0.36f);
                addWeaponBannerPool(tableBuilder, 0.24f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.10f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.14f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.38f);
                addRandomBilletPool(tableBuilder, 0.06f);
                addRecipeScrollPool(tableBuilder, 2, 4, 0.30f);
            }

            // Fontaine 5* Character Banners + Weapon Banners
            if (matches(key, BuiltInLootTables.BURIED_TREASURE, BuiltInLootTables.UNDERWATER_RUIN_BIG,
                    BuiltInLootTables.TRIAL_CHAMBERS_REWARD_RARE)) {
                addCharacterBannerPool(tableBuilder, "Fontaine", 0.36f);
                addWeaponBannerPool(tableBuilder, 0.24f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.10f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.14f);
                addRandomBilletPool(tableBuilder, 0.07f);
            }

            // Natlan 5* Character Banners
            if (matches(key, BuiltInLootTables.NETHER_BRIDGE, BuiltInLootTables.BASTION_TREASURE,
                    BuiltInLootTables.BASTION_OTHER, BuiltInLootTables.ANCIENT_CITY)) {
                addCharacterBannerPool(tableBuilder, "Natlan", 0.36f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.12f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.16f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.32f);
                addItemPool(tableBuilder, ModItems.DUST_OF_AZOTH, 0.30f);
                addRandomBilletPool(tableBuilder, 0.08f);
            }

            // Snezhnaya 5* Character Banners: Snowy Villages, Igloos, Ancient City Ice Boxes!
            if (matches(key, BuiltInLootTables.VILLAGE_SNOWY_HOUSE, BuiltInLootTables.IGLOO_CHEST,
                    BuiltInLootTables.ANCIENT_CITY_ICE_BOX, BuiltInLootTables.ANCIENT_CITY)) {
                addCharacterBannerPool(tableBuilder, "Snezhnaya", 0.36f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.12f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.34f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.28f);
                addItemPool(tableBuilder, ModItems.DUST_OF_AZOTH, 0.28f);
                addRandomBilletPool(tableBuilder, 0.08f);
            }

            // End Cities, Bastion Treasure, Ancient Cities, Stronghold Libraries: Individual Weapon & Character Banners!
            if (matches(key, BuiltInLootTables.END_CITY_TREASURE, BuiltInLootTables.BASTION_TREASURE,
                    BuiltInLootTables.ANCIENT_CITY, BuiltInLootTables.STRONGHOLD_LIBRARY)) {
                addWeaponBannerPool(tableBuilder, 0.42f);
                addCharacterBannerPool(tableBuilder, "", 0.30f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.14f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.18f);
                addItemPool(tableBuilder, ModItems.CROWN_OF_INSIGHT, 0.14f);
                addRandomBilletPool(tableBuilder, 0.10f);
                addRecipeScrollPool(tableBuilder, 3, 5, 0.35f);
            }
        });
    }

    @SafeVarargs
    private static boolean matches(ResourceKey<LootTable> key, ResourceKey<LootTable>... targets) {
        for (ResourceKey<LootTable> t : targets) {
            if (key.equals(t)) return true;
        }
        return false;
    }

    private static void addItemPool(LootTable.Builder builder, Item item, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(item));
        builder.withPool(pool);
    }

    private static void addCharacterBannerPool(LootTable.Builder builder, String region, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModItems.CHARACTER_BANNER)
                        .apply(() -> new RollCharacterBannerLootFunction(region)));
        builder.withPool(pool);
    }

    private static void addWeaponBannerPool(LootTable.Builder builder, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModItems.WEAPON_BANNER)
                        .apply(() -> RollWeaponBannerLootFunction.INSTANCE));
        builder.withPool(pool);
    }

    private static void addRecipeScrollPool(LootTable.Builder builder, int minRarity, int maxRarity, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModItems.RECIPE_SCROLL)
                        .apply(() -> new RollRecipeScrollLootFunction(minRarity, maxRarity)));
        builder.withPool(pool);
    }

    private static void addOculusPool(LootTable.Builder builder, String preferredElement, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModItems.ELEMENTAL_OCULUS)
                        .apply(() -> new RollOculusLootFunction(preferredElement)));
        builder.withPool(pool);
    }

    private static void addRandomBilletPool(LootTable.Builder builder, float chance) {
        LootPool.Builder pool = LootPool.lootPool()
                .setRolls(Holder.direct(new ConstantValue(1)))
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .add(LootItem.lootTableItem(ModItems.SWORD_BILLET))
                .add(LootItem.lootTableItem(ModItems.CLAYMORE_BILLET))
                .add(LootItem.lootTableItem(ModItems.POLEARM_BILLET))
                .add(LootItem.lootTableItem(ModItems.BOW_BILLET))
                .add(LootItem.lootTableItem(ModItems.CATALYST_BILLET));
        builder.withPool(pool);
    }
}
