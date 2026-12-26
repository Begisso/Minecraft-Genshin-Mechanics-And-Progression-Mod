package com.genshincraft.entity;

import com.genshincraft.GenshinCraftMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    private ModEntities() {}

    public static final ResourceKey<EntityType<?>> DENDRO_CORE_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "dendro_core"));

    public static final ResourceKey<EntityType<?>> CRYSTALLIZE_SHARD_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "crystallize_shard"));

    public static final ResourceKey<EntityType<?>> OCULUS_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "oculus"));

    public static final ResourceKey<EntityType<?>> TRAINING_DUMMY_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "training_dummy"));

    public static final ResourceKey<EntityType<?>> BARON_BUNNY_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "baron_bunny"));

    public static final ResourceKey<EntityType<?>> REPLICA_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "replica"));

    public static final EntityType<DendroCoreEntity> DENDRO_CORE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            DENDRO_CORE_KEY,
            EntityType.Builder.of(DendroCoreEntity::new, MobCategory.MISC)
                    .sized(0.55f, 0.55f)
                    .clientTrackingRange(48)
                    .updateInterval(2)
                    .build(DENDRO_CORE_KEY)
    );

    public static final EntityType<CrystallizeShardEntity> CRYSTALLIZE_SHARD = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            CRYSTALLIZE_SHARD_KEY,
            EntityType.Builder.of(CrystallizeShardEntity::new, MobCategory.MISC)
                    .sized(0.45f, 0.45f)
                    .clientTrackingRange(48)
                    .updateInterval(2)
                    .build(CRYSTALLIZE_SHARD_KEY)
    );

    public static final EntityType<OculusEntity> OCULUS = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            OCULUS_KEY,
            EntityType.Builder.of(OculusEntity::new, MobCategory.MISC)
                    .sized(0.85f, 0.95f)
                    .clientTrackingRange(96)
                    .updateInterval(5)
                    .build(OCULUS_KEY)
    );

    public static final EntityType<TrainingDummyEntity> TRAINING_DUMMY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            TRAINING_DUMMY_KEY,
            EntityType.Builder.of(TrainingDummyEntity::new, MobCategory.MISC)
                    .sized(0.85f, 2.05f)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build(TRAINING_DUMMY_KEY)
    );

    public static final EntityType<BaronBunnyEntity> BARON_BUNNY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            BARON_BUNNY_KEY,
            EntityType.Builder.of(BaronBunnyEntity::new, MobCategory.MISC)
                    .sized(0.65f, 0.95f)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build(BARON_BUNNY_KEY)
    );

    public static final EntityType<ReplicaEntity> REPLICA = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            REPLICA_KEY,
            EntityType.Builder.of(ReplicaEntity::new, MobCategory.MISC)
                    .sized(0.70f, 1.85f)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build(REPLICA_KEY)
    );

    public static void init() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(
                TRAINING_DUMMY, TrainingDummyEntity.createAttributes());
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(
                BARON_BUNNY, BaronBunnyEntity.createAttributes());
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(
                REPLICA, ReplicaEntity.createAttributes());
    }
}
