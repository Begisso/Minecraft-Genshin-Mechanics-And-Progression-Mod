package com.genshincraft.network;

import com.genshincraft.GenshinCraftMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * 1.21.1 CustomPayload definitions for server <-> client synchronization.
 */
public final class GenshinNetworking {
    private GenshinNetworking() {}

    // === S2C PAYLOADS ===

    public record SyncPlayerDataPayload(NbtCompound data, int activeSlot, float shieldHp, float shieldMaxHp, String shieldEl)
            implements CustomPayload {
        public static final Id<SyncPlayerDataPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "sync_player"));
        public static final PacketCodec<RegistryByteBuf, SyncPlayerDataPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.NBT_COMPOUND, SyncPlayerDataPayload::data,
                PacketCodecs.VAR_INT, SyncPlayerDataPayload::activeSlot,
                PacketCodecs.FLOAT, SyncPlayerDataPayload::shieldHp,
                PacketCodecs.FLOAT, SyncPlayerDataPayload::shieldMaxHp,
                PacketCodecs.STRING, SyncPlayerDataPayload::shieldEl,
                SyncPlayerDataPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record SyncEntityAuraPayload(int entityId, List<String> auras, boolean frozen, boolean quickened, boolean burning)
            implements CustomPayload {
        public static final Id<SyncEntityAuraPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "sync_aura"));
        public static final PacketCodec<RegistryByteBuf, SyncEntityAuraPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, SyncEntityAuraPayload::entityId,
                PacketCodecs.STRING.collect(PacketCodecs.toList()), SyncEntityAuraPayload::auras,
                PacketCodecs.BOOL, SyncEntityAuraPayload::frozen,
                PacketCodecs.BOOL, SyncEntityAuraPayload::quickened,
                PacketCodecs.BOOL, SyncEntityAuraPayload::burning,
                SyncEntityAuraPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record DamagePopupPayload(double x, double y, double z, String text, int argbColor, boolean crit, boolean reaction)
            implements CustomPayload {
        public static final Id<DamagePopupPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "dmg_popup"));
        public static final PacketCodec<RegistryByteBuf, DamagePopupPayload> CODEC = PacketCodec.ofStatic(
                (buf, p) -> {
                    buf.writeDouble(p.x);
                    buf.writeDouble(p.y);
                    buf.writeDouble(p.z);
                    buf.writeString(p.text);
                    buf.writeInt(p.argbColor);
                    buf.writeBoolean(p.crit);
                    buf.writeBoolean(p.reaction);
                },
                buf -> new DamagePopupPayload(
                        buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readString(), buf.readInt(), buf.readBoolean(), buf.readBoolean()
                )
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record WishResultPayload(NbtCompound resultTag) implements CustomPayload {
        public static final Id<WishResultPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "wish_result"));
        public static final PacketCodec<RegistryByteBuf, WishResultPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.NBT_COMPOUND, WishResultPayload::resultTag,
                WishResultPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record OpenScreenPayload(String screenName, String extraId) implements CustomPayload {
        public static final Id<OpenScreenPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "open_screen"));
        public static final PacketCodec<RegistryByteBuf, OpenScreenPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, OpenScreenPayload::screenName,
                PacketCodecs.STRING, OpenScreenPayload::extraId,
                OpenScreenPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    // === C2S PAYLOADS ===

    public record CastAbilityPayload(int action) implements CustomPayload {
        public static final int NORMAL = 0;
        public static final int CHARGED = 1;
        public static final int SKILL = 2;
        public static final int BURST = 3;

        public static final Id<CastAbilityPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "cast_ability"));
        public static final PacketCodec<RegistryByteBuf, CastAbilityPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, CastAbilityPayload::action,
                CastAbilityPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record SwitchPartyPayload(int slotIndex) implements CustomPayload {
        public static final Id<SwitchPartyPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "switch_party"));
        public static final PacketCodec<RegistryByteBuf, SwitchPartyPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, SwitchPartyPayload::slotIndex,
                SwitchPartyPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record PerformWishPayload(String bannerId, String targetFiveStarId, int count) implements CustomPayload {
        public static final Id<PerformWishPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "perform_wish"));
        public static final PacketCodec<RegistryByteBuf, PerformWishPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, PerformWishPayload::bannerId,
                PacketCodecs.STRING, PerformWishPayload::targetFiveStarId,
                PacketCodecs.VAR_INT, PerformWishPayload::count,
                PerformWishPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record CharacterActionPayload(String action, String targetId, String extraId, int value) implements CustomPayload {
        public static final Id<CharacterActionPayload> ID = new Id<>(Identifier.of(GenshinCraftMod.MOD_ID, "char_action"));
        public static final PacketCodec<RegistryByteBuf, CharacterActionPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, CharacterActionPayload::action,
                PacketCodecs.STRING, CharacterActionPayload::targetId,
                PacketCodecs.STRING, CharacterActionPayload::extraId,
                PacketCodecs.VAR_INT, CharacterActionPayload::value,
                CharacterActionPayload::new
        );

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playS2C().register(SyncPlayerDataPayload.ID, SyncPlayerDataPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SyncEntityAuraPayload.ID, SyncEntityAuraPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DamagePopupPayload.ID, DamagePopupPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WishResultPayload.ID, WishResultPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenScreenPayload.ID, OpenScreenPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(CastAbilityPayload.ID, CastAbilityPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SwitchPartyPayload.ID, SwitchPartyPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PerformWishPayload.ID, PerformWishPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CharacterActionPayload.ID, CharacterActionPayload.CODEC);
    }

    public static void broadcastPopup(ServerWorld world, double x, double y, double z,
                                      String text, int color, boolean crit, boolean reaction) {
        DamagePopupPayload payload = new DamagePopupPayload(x, y, z, text, color, crit, reaction);
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (p.squaredDistanceTo(x, y, z) <= 48.0 * 48.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    public static void broadcastAura(ServerWorld world, int entityId, double x, double y, double z,
                                     List<String> auras, boolean frozen, boolean quickened, boolean burning) {
        SyncEntityAuraPayload payload = new SyncEntityAuraPayload(entityId, auras, frozen, quickened, burning);
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (p.squaredDistanceTo(x, y, z) <= 48.0 * 48.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }
}
