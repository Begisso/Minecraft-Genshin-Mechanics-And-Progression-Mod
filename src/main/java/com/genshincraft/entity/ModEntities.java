package com.genshincraft.entity;

import com.genshincraft.GenshinCraftMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<DendroCoreEntity> DENDRO_CORE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(GenshinCraftMod.MOD_ID, "dendro_core"),
            EntityType.Builder.create(DendroCoreEntity::new, SpawnGroup.MISC)
                    .dimensions(0.55f, 0.55f)
                    .maxTrackingRange(48)
                    .trackingTickInterval(2)
                    .build()
    );

    public static final EntityType<CrystallizeShardEntity> CRYSTALLIZE_SHARD = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(GenshinCraftMod.MOD_ID, "crystallize_shard"),
            EntityType.Builder.create(CrystallizeShardEntity::new, SpawnGroup.MISC)
                    .dimensions(0.45f, 0.45f)
                    .maxTrackingRange(48)
                    .trackingTickInterval(2)
                    .build()
    );

    public static void init() {
        // Static initializer registers entity types
    }
}
