package com.genshincraft.world;

import com.genshincraft.item.ModItems;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.item.Item;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.LootTables;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.registry.RegistryKey;

/**
 * Injects all 8 Exploration Chronicle Banners, Domain Seals, Weapon Billets, Hero's Wit,
 * Talent Books, Elemental Gems, and Crowns of Insight across Minecraft's world structures!
 */
public final class ModLootTables {
    private ModLootTables() {}

    public static void init() {
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (!source.isBuiltin()) return;

            // Standard Banner + Mondstadt Chronicle: Villages, Dungeons, Pillager Outposts, Ruined Portals
            if (matches(key, LootTables.VILLAGE_PLAINS_CHEST, LootTables.VILLAGE_TAIGA_HOUSE_CHEST,
                    LootTables.SIMPLE_DUNGEON_CHEST, LootTables.PILLAGER_OUTPOST_CHEST, LootTables.RUINED_PORTAL_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_STANDARD, 0.25f);
                addItemPool(tableBuilder, ModItems.BANNER_MONDSTADT, 0.28f);
                addItemPool(tableBuilder, ModItems.HERO_WIT, 0.35f);
                addItemPool(tableBuilder, ModItems.DOMAIN_SEAL, 0.22f);
            }

            // Liyue Chronicle: Mineshafts, Strongholds, Dungeons
            if (matches(key, LootTables.ABANDONED_MINESHAFT_CHEST, LootTables.STRONGHOLD_CORRIDOR_CHEST,
                    LootTables.STRONGHOLD_LIBRARY_CHEST, LootTables.SIMPLE_DUNGEON_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_LIYUE, 0.28f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_ESSENCE, 0.35f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.35f);
            }

            // Inazuma Chronicle: Shipwrecks, Ruined Portals, Underwater Ruins
            if (matches(key, LootTables.SHIPWRECK_TREASURE_CHEST, LootTables.RUINED_PORTAL_CHEST,
                    LootTables.UNDERWATER_RUIN_BIG_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_INAZUMA, 0.30f);
                addItemPool(tableBuilder, ModItems.WEAPON_ORE, 0.35f);
            }

            // Sumeru Chronicle: Jungle Temples, Desert Pyramids, Woodland Mansions
            if (matches(key, LootTables.JUNGLE_TEMPLE_CHEST, LootTables.DESERT_PYRAMID_CHEST,
                    LootTables.WOODLAND_MANSION_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_SUMERU, 0.32f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.45f);
            }

            // Fontaine Chronicle: Buried Treasure, Underwater Ruins, Trial Chambers
            if (matches(key, LootTables.BURIED_TREASURE_CHEST, LootTables.UNDERWATER_RUIN_BIG_CHEST,
                    LootTables.TRIAL_CHAMBERS_REWARD_RARE_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_FONTAINE, 0.32f);
                addItemPool(tableBuilder, ModItems.DOMAIN_SEAL, 0.30f);
            }

            // Natlan Chronicle: Nether Fortresses, Bastion Remnants, Ancient Cities
            if (matches(key, LootTables.NETHER_BRIDGE_CHEST, LootTables.BASTION_TREASURE_CHEST,
                    LootTables.BASTION_OTHER_CHEST, LootTables.ANCIENT_CITY_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_NATLAN, 0.32f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.35f);
                addItemPool(tableBuilder, ModItems.NORTHLANDER_BILLET, 0.20f);
            }

            // Weapon Banner + Billets + Crowns: End Cities, Bastion Treasure, Ancient Cities
            if (matches(key, LootTables.END_CITY_TREASURE_CHEST, LootTables.BASTION_TREASURE_CHEST,
                    LootTables.ANCIENT_CITY_CHEST, LootTables.STRONGHOLD_LIBRARY_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_WEAPONS, 0.32f);
                addItemPool(tableBuilder, ModItems.NORTHLANDER_BILLET, 0.28f);
                addItemPool(tableBuilder, ModItems.CROWN_OF_INSIGHT, 0.16f);
            }
        });
    }

    @SafeVarargs
    private static boolean matches(RegistryKey<LootTable> key, RegistryKey<LootTable>... targets) {
        for (RegistryKey<LootTable> t : targets) {
            if (key.equals(t)) return true;
        }
        return false;
    }

    private static void addItemPool(LootTable.Builder builder, Item item, float chance) {
        LootPool.Builder pool = LootPool.builder()
                .rolls(ConstantLootNumberProvider.create(1))
                .conditionally(RandomChanceLootCondition.builder(chance))
                .with(ItemEntry.builder(item));
        builder.pool(pool);
    }
}
