package com.genshincraft.data;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.AuraState;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Registers persistent Fabric Data Attachments for player Genshin progression (soulbound across death!),
 * per-entity Elemental Aura / Shield state, and world-wide Statues of the Seven + spawned Oculi.
 */
@SuppressWarnings("UnstableApiUsage")
public final class GenshinAttachments {
    private GenshinAttachments() {}

    public static final AttachmentType<PlayerGenshinData> PLAYER_DATA = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "player_data"),
            builder -> builder
                    .initializer(PlayerGenshinData::new)
                    .persistent(CompoundTag.CODEC.xmap(PlayerGenshinData::fromNbt, PlayerGenshinData::toNbt))
                    .copyOnDeath()
    );

    public static final AttachmentType<AuraState> ENTITY_AURA = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "entity_aura"),
            builder -> builder
                    .initializer(AuraState::new)
                    .persistent(CompoundTag.CODEC.xmap(AuraState::fromNbt, AuraState::toNbt))
    );

    public static final AttachmentType<GenshinWorldData> WORLD_DATA = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "world_data"),
            builder -> builder
                    .initializer(GenshinWorldData::new)
                    .persistent(CompoundTag.CODEC.xmap(GenshinWorldData::fromNbt, GenshinWorldData::toNbt))
    );

    public static void init() {}

    public static PlayerGenshinData getPlayerData(ServerPlayer player) {
        PlayerGenshinData data = player.getAttachedOrCreate(PLAYER_DATA);
        data.ensureInitialized();
        return data;
    }

    public static AuraState getAura(LivingEntity entity) {
        return entity.getAttachedOrCreate(ENTITY_AURA);
    }

    public static AuraState getAuraIfPresent(LivingEntity entity) {
        return entity.getAttached(ENTITY_AURA);
    }

    public static GenshinWorldData getWorldData(MinecraftServer server) {
        return server.overworld().getAttachedOrCreate(WORLD_DATA);
    }

    /** Explicitly re-attaches {@link GenshinWorldData} so Fabric marks the Overworld persistent state dirty immediately. */
    public static void markWorldDataDirty(MinecraftServer server) {
        if (server == null || server.overworld() == null) return;
        GenshinWorldData data = server.overworld().getAttachedOrCreate(WORLD_DATA);
        server.overworld().setAttached(WORLD_DATA, data);
    }
}
