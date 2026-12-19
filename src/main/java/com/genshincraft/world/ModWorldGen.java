package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;

/**
 * Generates Resin Ore uniformly from world bottom (-64) to top (+320) across the Overworld
 * with the same vein size & frequency as Coal Ore!
 */
public final class ModWorldGen {
    public static final RegistryKey<PlacedFeature> RESIN_ORE_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE,
            Identifier.of(GenshinCraftMod.MOD_ID, "resin_ore")
    );

    private ModWorldGen() {}

    public static void init() {
        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Feature.UNDERGROUND_ORES,
                RESIN_ORE_PLACED_KEY
        );
    }
}
