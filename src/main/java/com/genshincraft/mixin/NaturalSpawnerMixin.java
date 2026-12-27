package com.genshincraft.mixin;

import com.genshincraft.world.AbyssalMoonManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Multiplies hostile MONSTER spawn rate by 5x (5 spawn passes per chunk tick) during the weekly Abyssal Moon!
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {

    @Redirect(
            method = "spawnForChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"
            )
    )
    private static void genshincraft$boostAbyssalMoonSpawnRate(
            MobCategory category, ServerLevel level, LevelChunk chunk,
            NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn) {
        NaturalSpawner.spawnCategoryForChunk(category, level, chunk, predicate, afterSpawn);
        if (category == MobCategory.MONSTER && AbyssalMoonManager.isAbyssalMoonActive(level)) {
            for (int i = 1; i < AbyssalMoonManager.HOSTILE_SPAWN_RATE_MULTIPLIER; i++) {
                NaturalSpawner.spawnCategoryForChunk(category, level, chunk, predicate, afterSpawn);
            }
        }
    }
}
