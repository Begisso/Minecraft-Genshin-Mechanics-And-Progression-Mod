package com.genshincraft.network;

import com.genshincraft.GenshinCraftMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Minecraft 26.4.1 CustomPacketPayload definitions for server <-> client synchronization.
 */
public final class GenshinNetworking {
    private GenshinNetworking() {}

    /**
     * GZIP-compressed CompoundTag codec immune to Minecraft's default 2 MB NbtAccounter limit
     * (shrinks large 130-character + 650-artifact saves from >2 MB down to ~45 KB on the wire!).
     */
    public static byte[] compressNbt(CompoundTag tag) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8192);
        try {
            NbtIo.writeCompressed(tag == null ? new CompoundTag() : tag, baos);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to compress PlayerGenshinData NBT", e);
        }
        return baos.toByteArray();
    }

    public static CompoundTag decompressNbt(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return new CompoundTag();
        try {
            return NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to decompress PlayerGenshinData NBT", e);
        }
    }

    public record SyncPlayerDataPayload(CompoundTag data, int activeSlot, float shieldHp, float shieldMaxHp, String shieldEl)
            implements CustomPacketPayload {
        public static final Type<SyncPlayerDataPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_player"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncPlayerDataPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    byte[] gz = compressNbt(p.data);
                    buf.writeByteArray(gz);
                    buf.writeVarInt(p.activeSlot);
                    buf.writeFloat(p.shieldHp);
                    buf.writeFloat(p.shieldMaxHp);
                    buf.writeUtf(p.shieldEl == null ? "" : p.shieldEl);
                },
                buf -> {
                    byte[] gz = buf.readByteArray(8 * 1024 * 1024);
                    CompoundTag tag = decompressNbt(gz);
                    return new SyncPlayerDataPayload(
                            tag,
                            buf.readVarInt(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readUtf()
                    );
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncEntityAuraPayload(int entityId, List<String> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked)
            implements CustomPacketPayload {
        public static final Type<SyncEntityAuraPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_aura"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncEntityAuraPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeVarInt(p.auras.size());
                    for (String a : p.auras) buf.writeUtf(a);
                    buf.writeBoolean(p.frozen);
                    buf.writeBoolean(p.quickened);
                    buf.writeBoolean(p.burning);
                    buf.writeBoolean(p.stunned);
                    buf.writeBoolean(p.seedMarked);
                },
                buf -> {
                    int eid = buf.readVarInt();
                    int n = buf.readVarInt();
                    java.util.List<String> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(buf.readUtf());
                    return new SyncEntityAuraPayload(eid, list, buf.readBoolean(), buf.readBoolean(),
                            buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record DamagePopupPayload(double x, double y, double z, String text, int argbColor, boolean crit, boolean reaction)
            implements CustomPacketPayload {
        public static final Type<DamagePopupPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "dmg_popup"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DamagePopupPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeDouble(p.x);
                    buf.writeDouble(p.y);
                    buf.writeDouble(p.z);
                    buf.writeUtf(p.text);
                    buf.writeInt(p.argbColor);
                    buf.writeBoolean(p.crit);
                    buf.writeBoolean(p.reaction);
                },
                buf -> new DamagePopupPayload(
                        buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readUtf(), buf.readInt(), buf.readBoolean(), buf.readBoolean()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record WishResultPayload(CompoundTag resultTag) implements CustomPacketPayload {
        public static final Type<WishResultPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "wish_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WishResultPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, WishResultPayload::resultTag,
                WishResultPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record OpenScreenPayload(String screenName, String extraId) implements CustomPacketPayload {
        public static final Type<OpenScreenPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "open_screen"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreenPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, OpenScreenPayload::screenName,
                ByteBufCodecs.STRING_UTF8, OpenScreenPayload::extraId,
                OpenScreenPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BloomFlashPayload(double x, double y, double z, int rgbColor, float radius) implements CustomPacketPayload {
        public static final Type<BloomFlashPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "bloom_flash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BloomFlashPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeDouble(p.x);
                    buf.writeDouble(p.y);
                    buf.writeDouble(p.z);
                    buf.writeInt(p.rgbColor);
                    buf.writeFloat(p.radius);
                },
                buf -> new BloomFlashPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt(), buf.readFloat())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SkillVfxPayload(
            int kind,
            double x, double y, double z,
            float yawRad, float pitchRad,
            float radius, float durationSec,
            int rgbColor, int variant
    ) implements CustomPacketPayload {
        public static final int SLASH_ARC = 0;
        public static final int THRUST_SPEAR = 1;
        public static final int CLAYMORE_SLAM = 2;
        public static final int BEAM_SHOT = 3;
        public static final int CATALYST_ORB = 4;
        public static final int SHOCKWAVE_RING = 5;
        public static final int VORTEX_SPIRAL = 6;
        public static final int SHIELD_DOME = 7;
        public static final int FIELD_CIRCLE = 8;
        public static final int BURST_PILLAR = 9;
        public static final int METEOR_IMPACT = 10;
        public static final int CAMERA_MARK = 11;
        public static final int BLOOM_STAR_BURST = 12;
        public static final int MOON_ANTLER_BURST = 13;
        public static final int BARBARA_FOUNTAIN = 14;
        public static final int NAHIDA_KEYCAP = 15;
        public static final int NAHIDA_DRAG_BOX = 16;
        public static final int NILOU_CRESCENT = 17;
        public static final int ZIBAI_HORSE_CHARGE = 18;
        public static final int MOONDRIFT_BEAM = 19;
        public static final int THUNDERCLOUD_BOLT = 20;
        public static final int SKILL_OBJ_3D = 21;
        public static final int BARBARA_NA_SPLASH = 22;
        public static final int BARBARA_SKILL_BURST = 23;
        public static final int NILOU_LOTUS_BURST = 24;
        public static final int HYPERBLOOM_TRACE = 25;
        public static final int CRYO_HOMING_TRACE = 26;
        public static final int CRYO_SMALL_BURST = 27;

        public static final Type<SkillVfxPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "skill_vfx"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SkillVfxPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.kind);
                    buf.writeDouble(p.x);
                    buf.writeDouble(p.y);
                    buf.writeDouble(p.z);
                    buf.writeFloat(p.yawRad);
                    buf.writeFloat(p.pitchRad);
                    buf.writeFloat(p.radius);
                    buf.writeFloat(p.durationSec);
                    buf.writeInt(p.rgbColor);
                    buf.writeVarInt(p.variant);
                },
                buf -> new SkillVfxPayload(
                        buf.readVarInt(),
                        buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(),
                        buf.readInt(), buf.readVarInt()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CastAbilityPayload(int action, float dirX, float dirZ) implements CustomPacketPayload {
        public static final int NORMAL = 0;
        public static final int CHARGED = 1;
        public static final int SKILL = 2;
        public static final int BURST = 3;
        public static final int SKILL_HOLD = 4;
        public static final int CHARGED_HOLD_TICK = 5;
        public static final int CHARGED_RELEASE = 6;
        public static final int SPRINT_TICK = 7;
        public static final int SPRINT_RELEASE = 8;
        public static final int DOUBLE_JUMP = 9;
        public static final int DASH = 10;
        public static final int PLUNGE = 11;
        public static final int SKILL_HOLD_GUARD = 12;

        public CastAbilityPayload(int action) {
            this(action, 0f, 0f);
        }

        public static final Type<CastAbilityPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "cast_ability"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CastAbilityPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CastAbilityPayload::action,
                ByteBufCodecs.FLOAT, CastAbilityPayload::dirX,
                ByteBufCodecs.FLOAT, CastAbilityPayload::dirZ,
                CastAbilityPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ViewfinderSkillPayload(List<Integer> lockedEntityIds) implements CustomPacketPayload {
        public static final Type<ViewfinderSkillPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "viewfinder_skill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ViewfinderSkillPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ViewfinderSkillPayload::lockedEntityIds,
                ViewfinderSkillPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SwitchPartyPayload(int slotIndex) implements CustomPacketPayload {
        public static final Type<SwitchPartyPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "switch_party"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SwitchPartyPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SwitchPartyPayload::slotIndex,
                SwitchPartyPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record PerformWishPayload(String bannerId, String targetFiveStarId, int count) implements CustomPacketPayload {
        public static final Type<PerformWishPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "perform_wish"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PerformWishPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, PerformWishPayload::bannerId,
                ByteBufCodecs.STRING_UTF8, PerformWishPayload::targetFiveStarId,
                ByteBufCodecs.VAR_INT, PerformWishPayload::count,
                PerformWishPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CharacterActionPayload(String action, String targetId, String extraId, int value) implements CustomPacketPayload {
        public static final Type<CharacterActionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "char_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CharacterActionPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, CharacterActionPayload::action,
                ByteBufCodecs.STRING_UTF8, CharacterActionPayload::targetId,
                ByteBufCodecs.STRING_UTF8, CharacterActionPayload::extraId,
                ByteBufCodecs.VAR_INT, CharacterActionPayload::value,
                CharacterActionPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncStatuesPayload(CompoundTag worldDataTag, String activeStatueId, boolean openScreen)
            implements CustomPacketPayload {
        public static final Type<SyncStatuesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_statues"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncStatuesPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, SyncStatuesPayload::worldDataTag,
                ByteBufCodecs.STRING_UTF8, SyncStatuesPayload::activeStatueId,
                ByteBufCodecs.BOOL, SyncStatuesPayload::openScreen,
                SyncStatuesPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record OculusCompassTargetPayload(boolean active, String elementId, int x, int y, int z, String dimId)
            implements CustomPacketPayload {
        public static final Type<OculusCompassTargetPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "oculus_compass"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OculusCompassTargetPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.active);
                    buf.writeUtf(p.elementId);
                    buf.writeInt(p.x);
                    buf.writeInt(p.y);
                    buf.writeInt(p.z);
                    buf.writeUtf(p.dimId);
                },
                buf -> new OculusCompassTargetPayload(
                        buf.readBoolean(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.clientboundPlay().register(SyncPlayerDataPayload.TYPE, SyncPlayerDataPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncEntityAuraPayload.TYPE, SyncEntityAuraPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DamagePopupPayload.TYPE, DamagePopupPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WishResultPayload.TYPE, WishResultPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenScreenPayload.TYPE, OpenScreenPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BloomFlashPayload.TYPE, BloomFlashPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SkillVfxPayload.TYPE, SkillVfxPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncStatuesPayload.TYPE, SyncStatuesPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OculusCompassTargetPayload.TYPE, OculusCompassTargetPayload.CODEC);

        PayloadTypeRegistry.serverboundPlay().register(CastAbilityPayload.TYPE, CastAbilityPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ViewfinderSkillPayload.TYPE, ViewfinderSkillPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SwitchPartyPayload.TYPE, SwitchPartyPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PerformWishPayload.TYPE, PerformWishPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CharacterActionPayload.TYPE, CharacterActionPayload.CODEC);
    }

    public static void broadcastPopup(ServerLevel world, double x, double y, double z,
                                      String text, int color, boolean crit, boolean reaction) {
        DamagePopupPayload payload = new DamagePopupPayload(x, y, z, text, color, crit, reaction);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 48.0 * 48.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    public static void broadcastBloomFlash(ServerLevel world, double x, double y, double z, int rgbColor, float radius) {
        BloomFlashPayload payload = new BloomFlashPayload(x, y, z, rgbColor, radius);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 64.0 * 64.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    public static void broadcastSkillVfx(ServerLevel world, int kind,
                                         double x, double y, double z,
                                         float yawRad, float pitchRad,
                                         float radius, float durationSec,
                                         int rgbColor, int variant) {
        SkillVfxPayload payload = new SkillVfxPayload(kind, x, y, z, yawRad, pitchRad, radius, durationSec, rgbColor & 0xFFFFFF, variant);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 64.0 * 64.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    public static void broadcastAura(ServerLevel world, int entityId, double x, double y, double z,
                                     List<String> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked) {
        SyncEntityAuraPayload payload = new SyncEntityAuraPayload(entityId, auras, frozen, quickened, burning, stunned, seedMarked);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 48.0 * 48.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }
}
