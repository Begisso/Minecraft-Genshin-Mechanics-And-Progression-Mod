package com.genshincraft.data;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.AuraState;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Registers persistent Fabric Data Attachments for player Genshin progression (soulbound across death!)
 * and per-entity Elemental Aura / Shield state.
 */
@SuppressWarnings("UnstableApiUsage")
public final class GenshinAttachments {
    private GenshinAttachments() {}

    public static final AttachmentType<PlayerGenshinData> PLAYER_DATA = AttachmentRegistry.create(
            Identifier.of(GenshinCraftMod.MOD_ID, "player_data"),
            builder -> builder
                    .initializer(PlayerGenshinData::new)
                    .persistent(NbtCompound.CODEC.xmap(PlayerGenshinData::fromNbt, PlayerGenshinData::toNbt))
                    .copyOnDeath()
    );

    public static final AttachmentType<AuraState> ENTITY_AURA = AttachmentRegistry.create(
            Identifier.of(GenshinCraftMod.MOD_ID, "entity_aura"),
            builder -> builder
                    .initializer(AuraState::new)
                    .persistent(NbtCompound.CODEC.xmap(AuraState::fromNbt, AuraState::toNbt))
    );

    public static void init() {
        // Static initializer registers attachments
    }

    public static PlayerGenshinData getPlayerData(ServerPlayerEntity player) {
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
}
