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
 * Injects exploration Chronicle Banners AND rare Intertwined Fates, Prototype Billets,
 * Sealed Non-Banner Weapons (3*-4*), Artifact Reliquaries, Talent Books, and Crowns
 * into vanilla Minecraft structure chests!
 */
public final class ModLootTables {
    private ModLootTables() {}

    public static void init() {
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (!source.isBuiltin()) return;

            // Standard & Mondstadt: Villages, Dungeons, Pillager Outposts, Ruined Portals
            if (matches(key, LootTables.VILLAGE_PLAINS_CHEST, LootTables.VILLAGE_TAIGA_HOUSE_CHEST,
                    LootTables.SIMPLE_DUNGEON_CHEST, LootTables.PILLAGER_OUTPOST_CHEST, LootTables.RUINED_PORTAL_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_STANDARD, 0.25f);
                addItemPool(tableBuilder, ModItems.BANNER_MONDSTADT, 0.25f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.06f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
                addItemPool(tableBuilder, ModItems.HERO_WIT, 0.28f);
            }

            // Liyue: Mineshafts, Strongholds, Dungeons
            if (matches(key, LootTables.ABANDONED_MINESHAFT_CHEST, LootTables.STRONGHOLD_CORRIDOR_CHEST,
                    LootTables.STRONGHOLD_LIBRARY_CHEST, LootTables.SIMPLE_DUNGEON_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_LIYUE, 0.26f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.08f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.30f);
                addRandomBilletPool(tableBuilder, 0.05f);
            }

            // Inazuma: Shipwrecks, Ruined Portals, Underwater Ruins
            if (matches(key, LootTables.SHIPWRECK_TREASURE_CHEST, LootTables.RUINED_PORTAL_CHEST,
                    LootTables.UNDERWATER_RUIN_BIG_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_INAZUMA, 0.28f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.08f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.10f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.12f);
            }

            // Sumeru: Jungle Temples, Desert Pyramids, Woodland Mansions
            if (matches(key, LootTables.JUNGLE_TEMPLE_CHEST, LootTables.DESERT_PYRAMID_CHEST,
                    LootTables.WOODLAND_MANSION_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_SUMERU, 0.30f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.10f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.14f);
                addItemPool(tableBuilder, ModItems.TALENT_BOOK, 0.38f);
                addRandomBilletPool(tableBuilder, 0.06f);
            }

            // Fontaine: Buried Treasure, Underwater Ruins, Trial Chambers
            if (matches(key, LootTables.BURIED_TREASURE_CHEST, LootTables.UNDERWATER_RUIN_BIG_CHEST,
                    LootTables.TRIAL_CHAMBERS_REWARD_RARE_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_FONTAINE, 0.30f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.10f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.14f);
                addRandomBilletPool(tableBuilder, 0.07f);
            }

            // Natlan: Nether Fortresses, Bastion Remnants, Ancient Cities
            if (matches(key, LootTables.NETHER_BRIDGE_CHEST, LootTables.BASTION_TREASURE_CHEST,
                    LootTables.BASTION_OTHER_CHEST, LootTables.ANCIENT_CITY_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_NATLAN, 0.30f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.12f);
                addItemPool(tableBuilder, ModItems.SEALED_WEAPON, 0.12f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.16f);
                addItemPool(tableBuilder, ModItems.ELEMENTAL_GEM_BUNDLE, 0.30f);
                addRandomBilletPool(tableBuilder, 0.08f);
            }

            // End Cities, Bastion Treasure, Ancient Cities, Stronghold Libraries
            if (matches(key, LootTables.END_CITY_TREASURE_CHEST, LootTables.BASTION_TREASURE_CHEST,
                    LootTables.ANCIENT_CITY_CHEST, LootTables.STRONGHOLD_LIBRARY_CHEST)) {
                addItemPool(tableBuilder, ModItems.BANNER_WEAPONS, 0.30f);
                addItemPool(tableBuilder, ModItems.INTERTWINED_FATE, 0.14f);
                addItemPool(tableBuilder, ModItems.ARTIFACT_RELIQUARY, 0.18f);
                addItemPool(tableBuilder, ModItems.CROWN_OF_INSIGHT, 0.14f);
                addRandomBilletPool(tableBuilder, 0.10f);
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

    private static void addRandomBilletPool(LootTable.Builder builder, float chance) {
        LootPool.Builder pool = LootPool.builder()
                .rolls(ConstantLootNumberProvider.create(1))
                .conditionally(RandomChanceLootCondition.builder(chance))
                .with(ItemEntry.builder(ModItems.SWORD_BILLET))
                .with(ItemEntry.builder(ModItems.CLAYMORE_BILLET))
                .with(ItemEntry.builder(ModItems.POLEARM_BILLET))
                .with(ItemEntry.builder(ModItems.BOW_BILLET))
                .with(ItemEntry.builder(ModItems.CATALYST_BILLET));
        builder.pool(pool);
    }
}
