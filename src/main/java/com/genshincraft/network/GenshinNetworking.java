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

    public record SyncPlayerDataPayload(CompoundTag data, int activeSlot, float shieldHp, float shieldMaxHp, String shieldEl, String shieldOwner)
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
                    buf.writeUtf(p.shieldOwner == null ? "" : p.shieldOwner);
                },
                buf -> {
                    byte[] gz = buf.readByteArray(8 * 1024 * 1024);
                    CompoundTag tag = decompressNbt(gz);
                    return new SyncPlayerDataPayload(
                            tag,
                            buf.readVarInt(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readUtf(),
                            buf.readUtf()
                    );
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static final int AURA_FLAG_ROOTED = 1 << 0;
    public static final int AURA_FLAG_ULTRAVIOLET = 1 << 1;
    public static final int AURA_FLAG_LUMINESCENT = 1 << 2;
    public static final int AURA_FLAG_DISRUPTED = 1 << 3;
    public static final int AURA_FLAG_WITHERING = 1 << 4;
    public static final int AURA_FLAG_PURIFIED = 1 << 5;
    public static final int AURA_FLAG_INFRARED = 1 << 6;
    public static final int AURA_FLAG_PHOTOSYNTHESIS = 1 << 7;
    public static final int AURA_FLAG_LISA_STACK_SHIFT = 8; // 2 bits (8..9): 0..3 Conductive stacks!
    public static final int AURA_FLAG_LISA_STACK_MASK = 0x3 << AURA_FLAG_LISA_STACK_SHIFT;
    public static final int AURA_FLAG_RIPTIDE = 1 << 10;
    public static final int AURA_FLAG_HU_TAO_BLOOM = 1 << 11;
    public static final int AURA_FLAG_YOIMIYA_BLAZE = 1 << 12;
    public static final int AURA_FLAG_YELAN_MARKED = 1 << 13;

    // Extended WorldZoneSnapshot kinds (0..4 = Sandstorm/Rimeline/Rimequod/Corrupt/Absorb)
    public static final int ZONE_GEO_CONSTRUCT_RUNES = 10;
    public static final int ZONE_GEO_MC_SPIKE_RING = 11;
    public static final int ZONE_ELECTRO_MC_SIGIL = 12;
    public static final int ZONE_DENDRO_MC_BURST = 13;
    public static final int ZONE_HYDRO_MC_VORTEX = 14;
    public static final int ZONE_SOURCEWATER_DROPLET = 15;
    public static final int ZONE_LISA_ULT_FIELD = 16;
    public static final int ZONE_FISCHL_OZ = 17;
    public static final int ZONE_SUCROSE_BUTTERFLY = 18;
    public static final int ZONE_DIONA_CRYO_FIELD = 19;
    public static final int ZONE_ROSARIA_SPEAR_FIELD = 20;
    public static final int ZONE_JEAN_DANDELION_FIELD = 21;
    public static final int ZONE_MONA_PHANTOM = 22;
    public static final int ZONE_VENTI_BLACK_HOLE = 23;
    public static final int ZONE_VENTI_UPDRAFT = 24;
    public static final int ZONE_KLEE_MINE = 25;
    public static final int ZONE_ALBEDO_ISOTOMA = 26;
    public static final int ZONE_XIANGLING_GUOBA = 27;
    public static final int ZONE_GUOBA_CHILI = 28;
    public static final int ZONE_NINGGUANG_JADE_SCREEN = 29;
    public static final int ZONE_CHONGYUN_FROST_FIELD = 30;
    public static final int ZONE_YAOYAO_YUEGUI = 31;
    public static final int ZONE_KEQING_ULT_ARENA = 32;
    public static final int ZONE_ZHONGLI_STELE = 33;
    public static final int ZONE_ZHONGLI_METEOR_WARN = 34;
    public static final int ZONE_GANYU_CRYO_DOMAIN = 35;
    public static final int ZONE_HOMING_PROJECTILE = 36;
    public static final int ZONE_DILUC_PHOENIX = 37;
    public static final int ZONE_LISA_HOLD_CIRCLES = 38;
    public static final int ZONE_CHONGYUN_GIANT_SWORD = 39;
    public static final int ZONE_GANYU_ICICLE_DROP = 40;
    public static final int ZONE_ZHONGLI_METEOR_FALL = 41;
    // Stage 2-4 Extended Zones (Inazuma, Sumeru, Fontaine, Natlan, Snezhnaya, Nod-Krai!)
    public static final int ZONE_SHENHE_BURST = 42;
    public static final int ZONE_SAYU_DARUMA = 43;
    public static final int ZONE_SARA_FEATHER_ORB = 44;
    public static final int ZONE_GOROU_BANNER = 45;
    public static final int ZONE_KUKI_ULT_KNIVES = 46;
    public static final int ZONE_KIRARA_MINE = 47;
    public static final int ZONE_KAZUHA_ULT_WALL = 48;
    public static final int ZONE_KOKOMI_MEDUSA = 49;
    public static final int ZONE_AYATO_BURST = 50;
    public static final int ZONE_MIZUKI_CLOUD = 51;
    public static final int ZONE_COLLEI_BURST = 52;
    public static final int ZONE_DORI_TEAPOT = 53;
    public static final int ZONE_LAYLA_BURST = 54;
    public static final int ZONE_TIGHNARI_CHAOS = 55;
    public static final int ZONE_ALHAITHAM_OCTAGON = 56;
    public static final int ZONE_DEHYA_SANCTUM = 57;
    public static final int ZONE_LYNETTE_HAT = 58;
    public static final int ZONE_CHARLOTTE_BURST = 59;
    public static final int ZONE_FURINA_SALON = 60;
    public static final int ZONE_EMILIE_CASE = 61;
    public static final int ZONE_KACHINA_TURRET = 62;
    public static final int ZONE_ORORON_ULT = 63;
    public static final int ZONE_KINICH_AJAW = 64;
    public static final int ZONE_STELLAR_STAR = 65;
    public static final int ZONE_ANASTASYA_SPIRE = 66;
    public static final int ZONE_MITYA_CUBE = 67;
    public static final int ZONE_ODETTE_CLONE = 68;
    public static final int ZONE_VODYANITSA_INSTRUMENT = 69;
    public static final int ZONE_AINO_BURST = 70;
    public static final int ZONE_LINNEA_LUMI = 71;
    public static final int ZONE_DAHLIA_PLATFORM = 72;
    public static final int ZONE_MUALANI_SHARK = 73;
    public static final int ZONE_COLLEI_BOOMERANG = 74;
    public static final int ZONE_BAIZHU_SNAKE = 75;
    public static final int ZONE_THOMA_WAVE = 76;
    public static final int ZONE_SIGEWINNE_BUBBLE = 77;
    public static final int ZONE_HEIZOU_VACUUM = 78;
    public static final int ZONE_AYAKA_SOUMETSU = 79;
    public static final int ZONE_DURIN_ULT_LIGHT = 80;
    public static final int ZONE_DURIN_ULT_DARK = 81;
    public static final int ZONE_VESNA_STORM = 82;
    public static final int ZONE_ITTO_USHI = 83;
    public static final int ZONE_NAVIA_CANNON_SALUTE = 84;
    public static final int ZONE_FARUZAN_POLYHEDRON = 85;
    public static final int ZONE_CITLALI_SKULL = 86;
    public static final int ZONE_CHEVREUSE_SHELLS = 87;
    public static final int ZONE_TRAVELER_CRYO_HAIL = 88;
    public static final int ZONE_ALYOSHA_TEMPEST = 89;
    public static final int ZONE_MITYA_SINGULARITY = 90;
    public static final int ZONE_LINNEA_STARSTONE = 91;
    public static final int ZONE_KACHINA_DRILL_FIELD = 92;
    public static final int ZONE_AYATO_ILLUSION = 93;
    public static final int ZONE_MONA_BUBBLE = 94;
    public static final int ZONE_VALERIY_BEACON = 95;
    public static final int ZONE_ILLUGA_TREMOR = 96;
    public static final int ZONE_JAHODA_ZEPHYR = 97;
    public static final int ZONE_NICOLE_SIGIL = 98;
    public static final int ZONE_LOCAL_LEGEND = 99;
    public static final int ZONE_ABYSSAL_GATE = 100;
    public static final int ZONE_STYGIAN_GATE = 101;
    public static final int ZONE_LEGEND_TETHER = 102;
    public static final int ZONE_LEGEND_CHARGE_RING = 103;
    public static final int ZONE_LEGEND_ORBS = 104;

    public record SyncEntityAuraPayload(int entityId, List<String> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, int statusFlags,
                                        float shieldHp, float shieldMaxHp, String shieldEl)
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
                    buf.writeVarInt(p.statusFlags);
                    buf.writeFloat(p.shieldHp);
                    buf.writeFloat(p.shieldMaxHp);
                    buf.writeUtf(p.shieldEl == null ? "" : p.shieldEl);
                },
                buf -> {
                    int eid = buf.readVarInt();
                    int n = buf.readVarInt();
                    java.util.List<String> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(buf.readUtf());
                    return new SyncEntityAuraPayload(eid, list, buf.readBoolean(), buf.readBoolean(),
                            buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(),
                            buf.readFloat(), buf.readFloat(), buf.readUtf());
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Live multi-bar status snapshot for every nearby Local Legend (HP, Wild Hunt Gray Max-HP, Shields, Void Wards, Mechanics!). */
    public record LegendHudEntry(
            int leaderEntityId,
            List<Integer> memberEntityIds,
            String legendId,
            String displayName,
            String region,
            String archetype,
            int accentRgb,
            float hp,
            float maxHp,
            float grayMaxHp,
            int griefStrickenTicks,
            int griefStrickenMaxTicks,
            String shieldElement,
            float shieldHp,
            float shieldMaxHp,
            int shieldHitsLeft,
            int shieldHitsMax,
            String mechanicLabel,
            float mechanicProgress,
            int mechanicRgb,
            String counterTip,
            int aliveCount,
            int stunnedTicks,
            int chargingTicks
    ) {}

    public record SyncLegendStatusPayload(List<LegendHudEntry> legends) implements CustomPacketPayload {
        public static final Type<SyncLegendStatusPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_legends"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncLegendStatusPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.legends.size());
                    for (LegendHudEntry e : p.legends) {
                        buf.writeVarInt(e.leaderEntityId);
                        buf.writeVarInt(e.memberEntityIds.size());
                        for (int mid : e.memberEntityIds) buf.writeVarInt(mid);
                        buf.writeUtf(e.legendId == null ? "" : e.legendId);
                        buf.writeUtf(e.displayName == null ? "" : e.displayName);
                        buf.writeUtf(e.region == null ? "" : e.region);
                        buf.writeUtf(e.archetype == null ? "" : e.archetype);
                        buf.writeInt(e.accentRgb);
                        buf.writeFloat(e.hp);
                        buf.writeFloat(e.maxHp);
                        buf.writeFloat(e.grayMaxHp);
                        buf.writeVarInt(e.griefStrickenTicks);
                        buf.writeVarInt(e.griefStrickenMaxTicks);
                        buf.writeUtf(e.shieldElement == null ? "" : e.shieldElement);
                        buf.writeFloat(e.shieldHp);
                        buf.writeFloat(e.shieldMaxHp);
                        buf.writeVarInt(e.shieldHitsLeft);
                        buf.writeVarInt(e.shieldHitsMax);
                        buf.writeUtf(e.mechanicLabel == null ? "" : e.mechanicLabel);
                        buf.writeFloat(e.mechanicProgress);
                        buf.writeInt(e.mechanicRgb);
                        buf.writeUtf(e.counterTip == null ? "" : e.counterTip);
                        buf.writeVarInt(e.aliveCount);
                        buf.writeVarInt(e.stunnedTicks);
                        buf.writeVarInt(e.chargingTicks);
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    java.util.List<LegendHudEntry> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        int leaderId = buf.readVarInt();
                        int mc = buf.readVarInt();
                        java.util.List<Integer> mids = new java.util.ArrayList<>(mc);
                        for (int j = 0; j < mc; j++) mids.add(buf.readVarInt());
                        list.add(new LegendHudEntry(
                                leaderId, mids,
                                buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                                buf.readInt(),
                                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                                buf.readVarInt(), buf.readVarInt(),
                                buf.readUtf(), buf.readFloat(), buf.readFloat(),
                                buf.readVarInt(), buf.readVarInt(),
                                buf.readUtf(), buf.readFloat(), buf.readInt(),
                                buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()
                        ));
                    }
                    return new SyncLegendStatusPayload(list);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record WorldZoneSnapshot(int kind, double x, double y, double z, float radius, int remainingTicks, int maxTicks, int flags) {}

    public record SyncWorldZonesPayload(List<WorldZoneSnapshot> zones) implements CustomPacketPayload {
        public static final Type<SyncWorldZonesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_world_zones"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncWorldZonesPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.zones.size());
                    for (WorldZoneSnapshot z : p.zones) {
                        buf.writeVarInt(z.kind);
                        buf.writeDouble(z.x);
                        buf.writeDouble(z.y);
                        buf.writeDouble(z.z);
                        buf.writeFloat(z.radius);
                        buf.writeVarInt(z.remainingTicks);
                        buf.writeVarInt(z.maxTicks);
                        buf.writeVarInt(z.flags);
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    java.util.List<WorldZoneSnapshot> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new WorldZoneSnapshot(
                                buf.readVarInt(),
                                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                                buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()
                        ));
                    }
                    return new SyncWorldZonesPayload(list);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record UiSoundPayload(String soundKey) implements CustomPacketPayload {
        public static final Type<UiSoundPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "ui_sound"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UiSoundPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, UiSoundPayload::soundKey,
                UiSoundPayload::new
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
        public static final int KAEYA_FROSTGNAW_FAN = 28;
        public static final int ANEMO_PALM_VORTEX = 29;
        public static final int CHAIN_LIGHTNING_ARC = 30;
        public static final int DENDRO_FAN_SLASH = 31;
        public static final int DENDRO_LOTUS_BLOOM_HIT = 32;
        public static final int DENDRO_SKY_STRIKE = 33;
        public static final int NATLAN_SPIKED_BURST = 34;
        public static final int MONA_ASTROLABE_CA = 35;
        public static final int KLEE_LASER_FLOWER = 36;
        public static final int ALBEDO_FLOWER_BOOM = 37;
        public static final int XINYAN_ROCK_FLAMES = 38;
        public static final int YANFEI_SEAL_STAMP = 39;
        public static final int KEQING_CLONE_SLASH = 40;
        public static final int KEQING_FINAL_SLASH = 41;
        public static final int XIAO_PLUNGE_SPEARS = 42;
        public static final int TARTAGLIA_MELEE_SLASH = 43;
        public static final int QIQI_ULT_CIRCLE = 44;
        public static final int EULA_LIGHTFALL_BOOM = 45;
        public static final int SUCROSE_WIND_UP = 46;
        public static final int YELAN_ULT_THREADS = 47;
        public static final int AYAKA_CRYO_E_SIGIL = 48;
        public static final int AYAKA_CA_SLASHES = 49;
        public static final int RAIDEN_Q_SLASHES = 50;
        public static final int KOKOMI_RIPPLE = 51;
        public static final int AYATO_LOTUS_HIT = 52;
        public static final int AYATO_HYDRO_SLASH = 53;
        public static final int ALHAITHAM_LASER_SLASH = 54;
        public static final int NAVIA_GEO_FAN = 55;
        public static final int SIGEWINNE_HEART_RINGS = 56;
        public static final int EMILIE_SKY_STRIKE = 57;
        public static final int SKIRK_RAPID_SLASHES = 58;
        public static final int NEUVILLETTE_HYDRO_BEAM = 59;
        public static final int SANDRONE_CRYO_LASER = 60;
        public static final int NICOLE_HEX_PHANTOM = 61;
        public static final int FLINS_LUNAR_PLUNGE = 62;
        public static final int FLINS_HOLD_LIGHTNING = 63;
        public static final int SARA_LIGHTNING_PILLAR = 64;
        public static final int KINICH_AJAW_BREATH = 65;
        public static final int KAZUHA_MAPLE_PULSE = 66;
        public static final int VARKA_DUAL_SLASH = 67;
        public static final int ABYSSAL_SPAWN_PORTAL = 68;
        public static final int RAINBOW_HALO = 69;
        public static final int OCEAN_CLAM_BUBBLE_SPAWN = 70;
        public static final int OCEAN_CLAM_BUBBLE_POP = 71;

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
        public static final int SKILL_HOLD_TICK = 13;
        public static final int WATER_LEAP = 14;
        public static final int WANDERER_FLIGHT_INPUT = 15;
        public static final int BURST_HOLD = 17;
        public static final int SAYU_CANCEL_ROLL = 18;
        public static final int KIRARA_CATBOX_JUMP = 19;
        public static final int NEUVILLETTE_CHARGE_TICK = 20;
        public static final int CHASCA_CHARGE_TICK = 21;
        public static final int CHASCA_FIRE_VOLLEY = 22;
        public static final int KACHINA_BOUNCE_TICK = 23;
        public static final int YAE_DASH_SKILL = 24;
        public static final int VESNA_FLIGHT_INPUT = 25;
        public static final int MAVUIKA_BIKE_FLIGHT = 26;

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

    public record ArtifactTreeSnapshot(int x, int y, int z, String setId, boolean activated, int wave, int mobsLeft) {}

    public record SyncArtifactTreesPayload(List<ArtifactTreeSnapshot> trees) implements CustomPacketPayload {
        public static final Type<SyncArtifactTreesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_trees"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncArtifactTreesPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.trees.size());
                    for (ArtifactTreeSnapshot t : p.trees) {
                        buf.writeInt(t.x);
                        buf.writeInt(t.y);
                        buf.writeInt(t.z);
                        buf.writeUtf(t.setId == null ? "" : t.setId);
                        buf.writeBoolean(t.activated);
                        buf.writeVarInt(t.wave);
                        buf.writeVarInt(t.mobsLeft);
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    java.util.List<ArtifactTreeSnapshot> list = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new ArtifactTreeSnapshot(
                                buf.readInt(), buf.readInt(), buf.readInt(),
                                buf.readUtf(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt()
                        ));
                    }
                    return new SyncArtifactTreesPayload(list);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ShowcaseBannerPayload(
            boolean active, int sectionIndex, int totalSections,
            String category, String title, String formula,
            String descLine1, String descLine2, int accentArgb
    ) implements CustomPacketPayload {
        public static final Type<ShowcaseBannerPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "showcase_banner"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShowcaseBannerPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.active);
                    buf.writeVarInt(p.sectionIndex);
                    buf.writeVarInt(p.totalSections);
                    buf.writeUtf(p.category == null ? "" : p.category);
                    buf.writeUtf(p.title == null ? "" : p.title);
                    buf.writeUtf(p.formula == null ? "" : p.formula);
                    buf.writeUtf(p.descLine1 == null ? "" : p.descLine1);
                    buf.writeUtf(p.descLine2 == null ? "" : p.descLine2);
                    buf.writeInt(p.accentArgb);
                },
                buf -> new ShowcaseBannerPayload(
                        buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                        buf.readUtf(), buf.readUtf(), buf.readUtf(),
                        buf.readUtf(), buf.readUtf(), buf.readInt()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record AbyssalMoonPayload(boolean active) implements CustomPacketPayload {
        public static final Type<AbyssalMoonPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "abyssal_moon"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AbyssalMoonPayload> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBoolean(p.active),
                buf -> new AbyssalMoonPayload(buf.readBoolean())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** C2S packet sent from Enchanting Table at 30 bookshelves to choose the 1st or 2nd enchantment. */
    public record SelectTableEnchantmentPayload(int containerId, int choiceSlot, int enchantId) implements CustomPacketPayload {
        public static final Type<SelectTableEnchantmentPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "select_table_enchant"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SelectTableEnchantmentPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.containerId);
                    buf.writeVarInt(p.choiceSlot);
                    buf.writeVarInt(p.enchantId);
                },
                buf -> new SelectTableEnchantmentPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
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
        PayloadTypeRegistry.clientboundPlay().register(SyncWorldZonesPayload.TYPE, SyncWorldZonesPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncArtifactTreesPayload.TYPE, SyncArtifactTreesPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(UiSoundPayload.TYPE, UiSoundPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ShowcaseBannerPayload.TYPE, ShowcaseBannerPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AbyssalMoonPayload.TYPE, AbyssalMoonPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncLegendStatusPayload.TYPE, SyncLegendStatusPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SyncInventoryPagePayload.TYPE, SyncInventoryPagePayload.CODEC);

        PayloadTypeRegistry.serverboundPlay().register(CastAbilityPayload.TYPE, CastAbilityPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ViewfinderSkillPayload.TYPE, ViewfinderSkillPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SwitchPartyPayload.TYPE, SwitchPartyPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PerformWishPayload.TYPE, PerformWishPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CharacterActionPayload.TYPE, CharacterActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SelectTableEnchantmentPayload.TYPE, SelectTableEnchantmentPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SwitchInventoryPagePayload.TYPE, SwitchInventoryPagePayload.CODEC);
    }

    public record SwitchInventoryPagePayload(int targetPage) implements CustomPacketPayload {
        public static final Type<SwitchInventoryPagePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "switch_inv_page"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SwitchInventoryPagePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SwitchInventoryPagePayload::targetPage,
                SwitchInventoryPagePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncInventoryPagePayload(int currentPage, int totalPages,
                                           long backgroundMora, int backgroundCopperIngots) implements CustomPacketPayload {
        public static final Type<SyncInventoryPagePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "sync_inv_page"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncInventoryPagePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SyncInventoryPagePayload::currentPage,
                ByteBufCodecs.VAR_INT, SyncInventoryPagePayload::totalPages,
                ByteBufCodecs.VAR_LONG, SyncInventoryPagePayload::backgroundMora,
                ByteBufCodecs.VAR_INT, SyncInventoryPagePayload::backgroundCopperIngots,
                SyncInventoryPagePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void syncInventoryPage(ServerPlayer player) {
        if (player == null || player.connection == null) return;
        if (player.getInventory() instanceof com.genshincraft.inventory.ExpandedInventoryAccess exp) {
            ServerPlayNetworking.send(player, new SyncInventoryPagePayload(
                    exp.genshincraft$getCurrentPage(),
                    exp.genshincraft$getTotalDisplayPages(),
                    exp.genshincraft$countBackgroundPageMora(),
                    exp.genshincraft$countBackgroundPageItem(net.minecraft.world.item.Items.COPPER_INGOT)
            ));
        }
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

    /** Sentinel ARGB color instructing the client popup renderer to draw animated per-letter rainbow text (Photo+Hydro Dispersion!). */
    public static final int RAINBOW_POPUP_ARGB = 0xFEFFFFFF;

    /** Broadcasts an Abyssal Moon purple rift portal up to 88 blocks away so players see mobs emerging across the landscape. */
    public static void broadcastAbyssalSpawnPortal(ServerLevel world, double x, double y, double z,
                                                   float radius, float durationSec) {
        if (world == null || world.players().isEmpty()) return;
        SkillVfxPayload payload = new SkillVfxPayload(
                SkillVfxPayload.ABYSSAL_SPAWN_PORTAL, x, y, z, 0f, 0f, radius, durationSec, 0xA844FF, 0);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 88.0 * 88.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    public static void broadcastAura(ServerLevel world, int entityId, double x, double y, double z,
                                     List<String> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, int statusFlags) {
        broadcastAura(world, entityId, x, y, z, auras, frozen, quickened, burning, stunned, seedMarked, statusFlags, 0f, 0f, "");
    }

    public static void broadcastAura(ServerLevel world, int entityId, double x, double y, double z,
                                     List<String> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, int statusFlags,
                                     float shieldHp, float shieldMaxHp, String shieldEl) {
        SyncEntityAuraPayload payload = new SyncEntityAuraPayload(entityId, auras, frozen, quickened, burning, stunned, seedMarked, statusFlags,
                shieldHp, shieldMaxHp, shieldEl == null ? "" : shieldEl);
        for (ServerPlayer p : world.players()) {
            if (p.distanceToSqr(x, y, z) <= 64.0 * 64.0) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }
}
