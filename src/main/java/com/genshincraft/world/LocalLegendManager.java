package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rare World Bosses — ALL 50 Official Genshin Impact Local Legends (2,500 HP each!):
 * - Fontaine (4.0–4.6, 17 Legends): Vivianne, Ninianne, Iron Viscount, Ocean Circuit Judge,
 *   Dobharcu, Fading Veteran, Fairy Knight Twins (Angelica & Medoro), Swords of the Gorge
 *   (Cortana & Murgleis), Luachra the Brilliant, Yseut, Automated Supercomputing Field Generator,
 *   Rocky Avildsen, Liam, Deianeira of Snezhevna, Chassanion, Mageblade Corrouge, Cineas.
 * - Liyue / Chenyu Vale (4.4, 1 Duo Legend): Chizhang Rulers (Yiji & Tianyu).
 * - Natlan (5.0–5.8, 24 Legends): Polychrome Tri-Stars (Vasily, Sidorenko, Nomokonov), Cocijo,
 *   Sappho Amidst the Waves, Balachko, He Never Dies, Cihuacoatl of Chimeric Bone, Tlatzacuilotl,
 *   Ichcahuipilli's Aegis, Chimalli's Shade, Atlatl's Blessing, Rilai, Spirit of the Fallen Dawnstar,
 *   Potapo's Solidarity, Tupayo's Aid, Ironbeard, Bronzelock, The Peak, Battlegoat & Ironclaw,
 *   Infinitesimal, Reji, Tupu's Lushness, The Last Survivor of Tenochtzitoc.
 * - Nod-Krai (6.0–6.3, 6 Legends): Sigurd, Crab Tsar, Raskolnikov, Hexadecatonic Mandragora,
 *   Hiljetta, The Homesick Lone Wolf.
 * - Mondstadt / Temple of Space (6.5, 2 Legends): Churldric, Maha Vasudevayaputra.
 *
 * Every Local Legend uses a fitting vanilla Minecraft mob model, spawns rarely with glowing outline +
 * Boss Bar + through-walls sky beacon, and drops massive thematic mob materials + THREE guaranteed
 * random 5★ Artifacts + ONE Dust of Enlightenment (substat-correcting feather)!
 */
public final class LocalLegendManager {
    public static final double LOCAL_LEGEND_MAX_HP = 2500.0;
    public static final int GUARANTEED_FIVE_STAR_ARTIFACTS = 3;
    public static final String LEGEND_TAG = "genshincraft_local_legend";
    /** Each spawned Local Legend independently despawns 1 Minecraft week (7 days = 168,000 ticks) after spawn/last combat. */
    public static final long DESPAWN_DURATION_TICKS = 7L * 24_000L;
    public static final String EXPIRE_TAG_PREFIX = "gc_ll_expire:";
    public static final String TYPE_TAG_PREFIX = "gc_ll_type:";

    private static final Random RNG = new Random();

    public enum LegendType {
        // === FONTAINE (4.0 - 4.6) : 17 Local Legends ===
        VIVIANNE("vivianne", "Vivianne of the Lake", "Fontaine", Element.HYDRO, 0x38C6FF, BossEvent.BossBarColor.BLUE),
        NINIANNE("ninianne", "Ninianne of the Lake", "Fontaine", Element.HYDRO, 0x4CE4FF, BossEvent.BossBarColor.BLUE),
        IRON_VISCOUNT("iron_viscount", "Iron Viscount · Armored Crab", "Fontaine", Element.GEO, 0xD4A85C, BossEvent.BossBarColor.YELLOW),
        OCEAN_CIRCUIT_JUDGE("ocean_circuit_judge", "Ocean Circuit Judge", "Fontaine", Element.HYDRO, 0x44A8FF, BossEvent.BossBarColor.BLUE),
        DOBHARCU("dobharcu", "Dobharcu · Lord of the Hidden", "Fontaine", Element.HYDRO, 0x58B4FF, BossEvent.BossBarColor.BLUE),
        FADING_VETERAN("fading_veteran", "Fading Veteran", "Fontaine", Element.HYDRO, 0x62C8EE, BossEvent.BossBarColor.BLUE),
        FAIRY_KNIGHT_TWINS("fairy_knight_twins", "Fairy Knight Twins: Angelica & Medoro", "Fontaine", Element.PHOTO, 0xB8F0FF, BossEvent.BossBarColor.WHITE),
        SWORDS_OF_THE_GORGE("swords_of_the_gorge", "Swords of the Gorge: Cortana & Murgleis", "Fontaine", Element.HYDRO, 0x3EE4FF, BossEvent.BossBarColor.BLUE),
        LUACHRA("luachra", "Luachra the Brilliant", "Fontaine", Element.ELECTRO, 0xB86BFF, BossEvent.BossBarColor.PURPLE),
        YSEUT("yseut", "Yseut · The Cold Hand", "Fontaine", Element.CRYO, 0x8EEBFF, BossEvent.BossBarColor.WHITE),
        FIELD_GENERATOR("field_generator", "Automated Supercomputing Field Generator", "Fontaine", Element.GEO, 0xF2C24B, BossEvent.BossBarColor.YELLOW),
        ROCKY_AVILDSEN("rocky", "Rocky Avildsen · Pugilist", "Fontaine", Element.GEO, 0xF2B844, BossEvent.BossBarColor.YELLOW),
        LIAM("liam", "Liam · Overloaded Bomber", "Fontaine", Element.PYRO, 0xFF6A38, BossEvent.BossBarColor.RED),
        DEIANEIRA("deianeira", "Deianeira of Snezhevna", "Fontaine", Element.ANEMO, 0x6EF2C8, BossEvent.BossBarColor.GREEN),
        CHASSANION("chassanion", "Chassanion · Abyssal Hat Jelly", "Fontaine", Element.HYDRO, 0x54D0FF, BossEvent.BossBarColor.BLUE),
        MAGEBLADE_CORROUGE("mageblade_corrouge", "Mageblade Corrouge", "Fontaine", Element.HYDRO, 0x42B4FF, BossEvent.BossBarColor.BLUE),
        CINEAS("cineas", "Cineas · Unreturned Envoy", "Fontaine", Element.HYDRO, 0x3AA0FF, BossEvent.BossBarColor.BLUE),

        // === LIYUE / CHENYU VALE (4.4) : 1 Duo Local Legend ===
        CHIZHANG_RULERS("chizhang_rulers", "Chizhang Rulers: Yiji & Tianyu", "Liyue", Element.GEO, 0xFF9C4A, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.0 (Duelist: Series I) : 12 Bosses (incl. all 3 Polychrome Tri-Stars!) ===
        VASILY("vasily", "Polychrome Tri-Stars: Vasily", "Natlan", Element.PYRO, 0xFF7A38, BossEvent.BossBarColor.RED),
        SIDORENKO("sidorenko", "Polychrome Tri-Stars: Sidorenko", "Natlan", Element.CRYO, 0x8AEFFF, BossEvent.BossBarColor.WHITE),
        NOMOKONOV("nomokonov", "Polychrome Tri-Stars: Nomokonov", "Natlan", Element.ELECTRO, 0xC878FF, BossEvent.BossBarColor.PURPLE),
        COCIJO("cocijo", "Cocijo · Thunderhide", "Natlan", Element.ELECTRO, 0xC670FF, BossEvent.BossBarColor.PURPLE),
        SAPPHO("sappho", "Sappho Amidst the Waves", "Natlan", Element.CRYO, 0x8CEFFF, BossEvent.BossBarColor.WHITE),
        BALACHKO("balachko", "Balachko · Shadowblade", "Natlan", Element.PYRO, 0xFF4238, BossEvent.BossBarColor.RED),
        HE_NEVER_DIES("capybara", "He Never Dies", "Natlan", Element.GEO, 0xFFA644, BossEvent.BossBarColor.YELLOW),
        CIHUACOATL("cihuacoatl", "Cihuacoatl of Chimeric Bone", "Natlan", Element.DENDRO, 0x82E852, BossEvent.BossBarColor.GREEN),
        TLATZACUILOTL("tlatzacuilotl", "Tlatzacuilotl · Obsidian Aegis", "Natlan", Element.GEO, 0xE6B84C, BossEvent.BossBarColor.YELLOW),
        ICHCAHUIPILLI("ichcahuipilli", "Ichcahuipilli's Aegis", "Natlan", Element.ABYSS, 0xA858FF, BossEvent.BossBarColor.PURPLE),
        CHIMALLI("chimalli", "Chimalli's Shade", "Natlan", Element.HYDRO, 0x4CD4FF, BossEvent.BossBarColor.BLUE),
        ATLATL("atlatl", "Atlatl's Blessing", "Natlan", Element.GEO, 0xF0C248, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.2 (Duelist: Series II) : 6 Local Legends ===
        RILAI("rilai", "Rilai · Fusion Star", "Natlan", Element.CRYO, 0x9AE4FF, BossEvent.BossBarColor.WHITE),
        FALLEN_DAWNSTAR("fallen_dawnstar", "Spirit of the Fallen Dawnstar", "Natlan", Element.ABYSS, 0x9C64FF, BossEvent.BossBarColor.PURPLE),
        POTAPO("potapo", "Potapo's Solidarity", "Natlan", Element.HYDRO, 0x6EE8FF, BossEvent.BossBarColor.BLUE),
        TUPAYO("tupayo", "Tupayo's Aid", "Natlan", Element.ANEMO, 0x6CF2C2, BossEvent.BossBarColor.GREEN),
        IRONBEARD("ironbeard", "Ironbeard · Molten Breaker", "Natlan", Element.PYRO, 0xFF6830, BossEvent.BossBarColor.RED),
        BRONZELOCK("bronzelock", "Bronzelock · Adaptive Drake", "Natlan", Element.GEO, 0xD8A24C, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.5 (Duelist: Series III) : 5 Local Legends ===
        THE_PEAK("the_peak", "The Peak · Tatankasaurus", "Natlan", Element.ELECTRO, 0xD478FF, BossEvent.BossBarColor.PURPLE),
        BATTLEGOAT_IRONCLAW("battlegoat_ironclaw", "Battlegoat & Ironclaw", "Natlan", Element.GEO, 0xFFB04C, BossEvent.BossBarColor.YELLOW),
        INFINITESIMAL("infinitesimal", "Infinitesimal · Seismic Core", "Natlan", Element.GEO, 0xE8C864, BossEvent.BossBarColor.YELLOW),
        REJI("reji", "Reji · Crystal Marksman", "Natlan", Element.GEO, 0xF4D058, BossEvent.BossBarColor.YELLOW),
        TUPUS_LUSHNESS("tupus_lushness", "Tupu's Lushness", "Natlan", Element.ELECTRO, 0xBF6EFF, BossEvent.BossBarColor.PURPLE),

        // === NATLAN 5.8 (Mare Jivari / Tenochtzitoc) : 1 Local Legend ===
        TENOCHTZITOC("tenochtzitoc", "The Last Survivor of Tenochtzitoc", "Natlan", Element.PYRO, 0xFF4C2A, BossEvent.BossBarColor.RED),

        // === NOD-KRAI (6.0 Luna I & 6.3 Luna IV) : 6 Local Legends ===
        SIGURD("sigurd", "Sigurd · Bell of Mourning Echoes", "Nod-Krai", Element.ELECTRO, 0xB878FF, BossEvent.BossBarColor.PURPLE),
        CRAB_TSAR("crab_tsar", "Crab Tsar · Mirror Sovereign", "Nod-Krai", Element.HYDRO, 0x4CC4FF, BossEvent.BossBarColor.BLUE),
        RASKOLNIKOV("raskolnikov", "Raskolnikov · Shoemaker's Shadow", "Nod-Krai", Element.ABYSS, 0xA854FF, BossEvent.BossBarColor.PURPLE),
        MANDRAGORA("mandragora", "Hexadecatonic Mandragora", "Nod-Krai", Element.DENDRO, 0x7CE844, BossEvent.BossBarColor.GREEN),
        HILJETTA("hiljetta", "Hiljetta · Wavechaser", "Nod-Krai", Element.CRYO, 0x86EAFF, BossEvent.BossBarColor.WHITE),
        HOMESICK_WOLF("homesick_wolf", "The Homesick Lone Wolf", "Nod-Krai", Element.ABYSS, 0xB466FF, BossEvent.BossBarColor.PURPLE),

        // === MONDSTADT / TEMPLE OF SPACE (6.5 Luna VI) : 2 Local Legends ===
        CHURLDRIC("churldric", "Churldric · Dornman Challenger", "Mondstadt", Element.ANEMO, 0x72F5CC, BossEvent.BossBarColor.GREEN),
        MAHA_VASUDEVAYAPUTRA("maha_vasudevayaputra", "Maha Vasudevayaputra · Astral Warden", "Temple of Space", Element.PHOTO, 0xFFF098, BossEvent.BossBarColor.YELLOW);

        public final String id;
        public final String displayName;
        public final String region;
        public final Element element;
        public final int rgb;
        public final BossEvent.BossBarColor barColor;

        LegendType(String id, String displayName, String region, Element element, int rgb, BossEvent.BossBarColor barColor) {
            this.id = id;
            this.displayName = displayName;
            this.region = region;
            this.element = element;
            this.rgb = rgb;
            this.barColor = barColor;
        }

        public static LegendType fromId(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String k = raw.trim().toLowerCase(Locale.ROOT);
            for (LegendType t : values()) {
                if (t.id.equals(k) || t.name().equalsIgnoreCase(k)) return t;
            }
            // Partial prefix / displayName convenience lookup
            for (LegendType t : values()) {
                if (t.id.contains(k) || t.displayName.toLowerCase(Locale.ROOT).contains(k)) return t;
            }
            return null;
        }
    }

    private static final class ActiveLegend {
        final UUID mobUuid;
        final String dimId;
        final LegendType type;
        final ServerBossEvent bossBar;
        int skillTimer = 60;
        int mechanicChargeTicks = 0; // Interruptible charge telegraph (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl)
        int stunnedTicks = 0;
        int cocijoShieldHitsLeft = 0; // Cocijo 34-hit Electro reflection shield!
        int curseStackCounter = 0;    // Ichcahuipilli's Aegis Wayob curse stacks
        boolean usedRevivePhase = false; // Chizhang Rulers low-HP resurrection phase
        Element adaptedElement = null;   // Bronzelock elemental adaptation
        int adaptedHitCount = 0;
        long lastActivityDayTime;
        long despawnAtDayTime;
        double lastX, lastY, lastZ;

        ActiveLegend(UUID mobUuid, String dimId, LegendType type, double x, double y, double z,
                     long currentDayTime, long despawnAtDayTime) {
            this.mobUuid = mobUuid;
            this.dimId = dimId;
            this.type = type;
            this.lastX = x; this.lastY = y; this.lastZ = z;
            this.lastActivityDayTime = Math.max(0L, currentDayTime);
            this.despawnAtDayTime = despawnAtDayTime;
            this.bossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("★ LOCAL LEGEND [" + type.region + "]: " + type.displayName + " ★")
                            .withStyle(s -> s.withColor(type.rgb)),
                    type.barColor,
                    BossEvent.BossBarOverlay.NOTCHED_10
            );
            this.bossBar.setProgress(1.0f);
        }
    }

    private static final Map<UUID, ActiveLegend> ACTIVE_LEGENDS = new ConcurrentHashMap<>();

    private LocalLegendManager() {}

    public static boolean isLocalLegend(LivingEntity entity) {
        return entity != null && (ACTIVE_LEGENDS.containsKey(entity.getUUID()) || entity.entityTags().contains(LEGEND_TAG));
    }

    /** Pure helper: deadline 1 Minecraft week (7 days = 168,000 ticks) from {@code currentDayTime}. */
    public static long computeDespawnDeadline(long currentDayTime) {
        return Math.max(0L, currentDayTime) + DESPAWN_DURATION_TICKS;
    }

    /** Pure helper: true once world day time reaches or passes this Local Legend's individual deadline. */
    public static boolean shouldDespawnAt(long currentDayTime, long despawnDeadlineDayTime) {
        return currentDayTime >= despawnDeadlineDayTime;
    }

    /** Pure helper: preserves remaining countdown cleanly if an admin rewinds world time backwards. */
    public static long adjustDeadlineForClockRewind(long currentDayTime, long lastActivityDayTime, long currentDeadline) {
        if (currentDayTime >= lastActivityDayTime) return currentDeadline;
        long remaining = Math.max(0L, currentDeadline - lastActivityDayTime);
        return Math.max(0L, currentDayTime) + Math.min(DESPAWN_DURATION_TICKS, remaining);
    }

    public static long parseExpireTag(Iterable<String> tags) {
        if (tags == null) return -1L;
        for (String t : tags) {
            if (t != null && t.startsWith(EXPIRE_TAG_PREFIX)) {
                try {
                    return Long.parseLong(t.substring(EXPIRE_TAG_PREFIX.length()));
                } catch (NumberFormatException ignored) {}
            }
        }
        return -1L;
    }

    public static LegendType parseTypeTag(Iterable<String> tags) {
        if (tags == null) return null;
        for (String t : tags) {
            if (t != null && t.startsWith(TYPE_TAG_PREFIX)) {
                return LegendType.fromId(t.substring(TYPE_TAG_PREFIX.length()));
            }
        }
        return null;
    }

    private static void writeExpireTag(LivingEntity mob, long expireDayTime) {
        if (mob == null) return;
        List<String> stale = new ArrayList<>();
        for (String tag : mob.entityTags()) {
            if (tag.startsWith(EXPIRE_TAG_PREFIX)) {
                stale.add(tag);
            }
        }
        for (String tag : stale) {
            mob.removeTag(tag);
        }
        mob.addTag(EXPIRE_TAG_PREFIX + expireDayTime);
    }

    private static long currentOverworldDayTime(ServerLevel world) {
        if (world == null || world.getServer() == null || world.getServer().overworld() == null) return 0L;
        return world.getServer().overworld().getOverworldClockTime();
    }

    /**
     * Resets THIS SPECIFIC Local Legend's independent 1-Minecraft-week despawn timer (called whenever
     * the Local Legend is attacked OR deals damage to a player!).
     */
    public static void resetDespawnTimer(ServerLevel world, LivingEntity mob) {
        if (world == null || mob == null) return;
        long nowDayTime = currentOverworldDayTime(world);
        long newDeadline = computeDespawnDeadline(nowDayTime);
        ActiveLegend leg = ACTIVE_LEGENDS.get(mob.getUUID());
        if (leg != null) {
            leg.lastActivityDayTime = nowDayTime;
            leg.despawnAtDayTime = newDeadline;
        }
        if (mob.entityTags().contains(LEGEND_TAG)) {
            writeExpireTag(mob, newDeadline);
        }
    }

    /** Called whenever a Local Legend deals damage to a player — resets ONLY that legend's 1-week despawn timer! */
    public static void onLegendDealtDamageToPlayer(ServerLevel world, LivingEntity legend, ServerPlayer victimPlayer) {
        if (world == null || legend == null || victimPlayer == null || !isLocalLegend(legend)) return;
        resetDespawnTimer(world, legend);
    }

    /**
     * Restores tracking (or immediately despawns expired legends!) when a Local Legend entity loads
     * from a chunk or saved world, ensuring every legend's 1-week timer persists across unloads/restarts!
     */
    public static void onEntityLoaded(ServerLevel world, Entity entity) {
        if (world == null || !(entity instanceof Mob mob) || !mob.entityTags().contains(LEGEND_TAG)) return;
        long nowDayTime = currentOverworldDayTime(world);
        long expireAt = parseExpireTag(mob.entityTags());
        if (expireAt < 0L) {
            expireAt = computeDespawnDeadline(nowDayTime);
            writeExpireTag(mob, expireAt);
        }
        if (shouldDespawnAt(nowDayTime, expireAt)) {
            ActiveLegend existing = ACTIVE_LEGENDS.remove(mob.getUUID());
            if (existing != null) existing.bossBar.removeAllPlayers();
            mob.discard();
            return;
        }
        if (!ACTIVE_LEGENDS.containsKey(mob.getUUID())) {
            LegendType type = parseTypeTag(mob.entityTags());
            if (type == null) type = LegendType.ROCKY_AVILDSEN;
            ACTIVE_LEGENDS.put(mob.getUUID(), new ActiveLegend(
                    mob.getUUID(), world.dimension().identifier().toString(),
                    type, mob.getX(), mob.getY(), mob.getZ(),
                    nowDayTime, expireAt));
        }
    }

    /** Natural rare spawning + authentic mechanic ticking + independent 1-week despawn timers for all Local Legends. */
    public static void tick(MinecraftServer server) {
        if (server == null) return;
        long time = server.overworld().getGameTime();
        long currentDayTime = server.overworld().getOverworldClockTime();

        // 1. Tick all active Local Legends (each tracks its own separate 1-Minecraft-week despawn timer!)
        Iterator<Map.Entry<UUID, ActiveLegend>> it = ACTIVE_LEGENDS.entrySet().iterator();
        while (it.hasNext()) {
            ActiveLegend leg = it.next().getValue();
            ServerLevel world = findWorldById(server, leg.dimId);
            if (world == null) {
                leg.bossBar.removeAllPlayers();
                it.remove();
                continue;
            }

            // Preserve remaining time cleanly if world time was rewound via /time set
            if (currentDayTime < leg.lastActivityDayTime) {
                leg.despawnAtDayTime = adjustDeadlineForClockRewind(currentDayTime, leg.lastActivityDayTime, leg.despawnAtDayTime);
                leg.lastActivityDayTime = currentDayTime;
                Entity loaded = world.getEntity(leg.mobUuid);
                if (loaded instanceof Mob loadedMob) {
                    writeExpireTag(loadedMob, leg.despawnAtDayTime);
                }
            }

            Entity ent = world.getEntity(leg.mobUuid);

            // Check individual 1-Minecraft-week despawn deadline (even if chunk is unloaded!)
            if (shouldDespawnAt(currentDayTime, leg.despawnAtDayTime)) {
                if (ent instanceof Mob expiredMob && expiredMob.isAlive()) {
                    world.sendParticles(ParticleTypes.PORTAL,
                            expiredMob.getX(), expiredMob.getY() + expiredMob.getBbHeight() * 0.5, expiredMob.getZ(),
                            28, 0.7, 0.9, 0.7, 0.12);
                    for (ServerPlayer sp : world.players()) {
                        if (sp.distanceToSqr(expiredMob) <= 96.0 * 96.0) {
                            sp.sendSystemMessage(Component.literal("✦ Local Legend [" + leg.type.region + "]: "
                                    + leg.type.displayName + " faded away after 1 week without battle.")
                                    .withStyle(s -> s.withColor(0xAAAAAA)));
                        }
                    }
                    expiredMob.discard();
                }
                leg.bossBar.removeAllPlayers();
                it.remove();
                continue;
            }

            // Chunk temporarily unloaded: hide boss bar while unloaded, but keep tracking its independent 1-week timer!
            if (ent == null) {
                leg.bossBar.removeAllPlayers();
                continue;
            }
            if (!(ent instanceof Mob mob) || !mob.isAlive()) {
                leg.bossBar.removeAllPlayers();
                it.remove();
                continue;
            }

            leg.lastX = mob.getX();
            leg.lastY = mob.getY();
            leg.lastZ = mob.getZ();
            mob.setGlowingTag(true);
            leg.bossBar.setProgress(Math.max(0f, Math.min(1f, mob.getHealth() / Math.max(1f, mob.getMaxHealth()))));

            ServerPlayer closestPlayer = null;
            double closestDistSq = Double.MAX_VALUE;
            for (ServerPlayer sp : world.players()) {
                double dSq = sp.distanceToSqr(mob);
                if (dSq <= 52.0 * 52.0) {
                    leg.bossBar.addPlayer(sp);
                } else {
                    leg.bossBar.removePlayer(sp);
                }
                if (dSq < closestDistSq) {
                    closestDistSq = dSq;
                    closestPlayer = sp;
                }
            }

            if (time % 8 == 0) {
                world.sendParticles(new DustParticleOptions(leg.type.rgb, 1.8f),
                        mob.getX(), mob.getY() + mob.getBbHeight() + 0.35, mob.getZ(), 3, 0.45, 0.35, 0.45, 0.02);
            }

            if (leg.stunnedTicks > 0) {
                leg.stunnedTicks--;
                mob.getNavigation().stop();
                mob.setDeltaMovement(0, Math.min(0, mob.getDeltaMovement().y), 0);
                if (time % 6 == 0) {
                    world.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(), 4, 0.4, 0.2, 0.4, 0.05);
                }
                continue;
            }

            if (closestPlayer != null && closestDistSq <= 36.0 * 36.0 && !closestPlayer.isCreative() && !closestPlayer.isSpectator()) {
                if (mob.getTarget() == null) {
                    mob.setTarget(closestPlayer);
                }
                tickLegendMechanics(world, mob, leg, closestPlayer, time);
            }
        }

        // 2. Rare natural Overworld/Nether/End spawning (~1.0% every 200 ticks = 10s -> ~1 every 15m)
        if (time % 200 == 120) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isSpectator()) continue;
                ServerLevel sw = player.level();
                String dimId = sw.dimension().identifier().toString();
                if (AbyssalDomainManager.isAbyssalDomain(sw)) continue;
                if (hasActiveLegendNear(dimId, player.getX(), player.getZ(), 140.0)) continue;
                if (ACTIVE_LEGENDS.size() >= 4) continue;
                if (RNG.nextDouble() < 0.010) {
                    LegendType picked = pickLegendForDimension(dimId);
                    spawnLocalLegendNear(sw, player, picked);
                }
            }
        }
    }

    private static void tickLegendMechanics(ServerLevel world, Mob mob, ActiveLegend leg, ServerPlayer target, long time) {
        Vec3 mPos = mob.position();
        Vec3 tPos = target.position();
        double dist = mPos.distanceTo(tPos);

        // Passive persistent auras & environmental fields
        if ((leg.type == LegendType.VIVIANNE || leg.type == LegendType.NINIANNE || leg.type == LegendType.CHIMALLI) && time % 10 == 0) {
            GenshinAttachments.getAura(mob).setAura(Element.HYDRO, 1.0f, 0.05f);
        }
        if (leg.type == LegendType.MANDRAGORA && time % 10 == 0) {
            GenshinAttachments.getAura(mob).setAura(Element.DENDRO, 1.0f, 0.05f);
        }
        if (leg.type == LegendType.FIELD_GENERATOR && time % 20 == 0 && dist <= 18.0) {
            // Automated Supercomputing Field Generator: low-gravity jump field empowering player Plunge Attacks!
            target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 3, true, false, true));
        }
        if (leg.type == LegendType.CHIZHANG_RULERS && !leg.usedRevivePhase && mob.getHealth() < LOCAL_LEGEND_MAX_HP * 0.25f) {
            // Chizhang Rulers (Yiji & Tianyu): Twin Resurrection surge at low HP unless interrupted!
            leg.usedRevivePhase = true;
            leg.mechanicChargeTicks = 60;
            GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                    "⚠ TWIN REVIVE! Interrupt w/ Heavy/Geo!", 0xFFFFAA44, true, true);
        }

        // Unified interruptible telegraph charge state (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl, Chizhang Rulers)
        if (leg.mechanicChargeTicks > 0) {
            leg.mechanicChargeTicks--;
            mob.getNavigation().stop();
            world.sendParticles(new DustParticleOptions(leg.type.rgb, 2.0f), mPos.x, mPos.y + 1.1, mPos.z, 6, 0.7, 0.5, 0.7, 0.04);
            if (leg.mechanicChargeTicks == 0) {
                unleashChargedFinisher(world, mob, leg, target, mPos, tPos, dist);
            }
            return;
        }

        if (leg.skillTimer > 0) {
            leg.skillTimer--;
            return;
        }

        switch (leg.type) {
            // === FONTAINE ===
            case VIVIANNE, NINIANNE -> {
                leg.skillTimer = 58;
                fireDirectionalBeam(world, mPos, tPos, 0x38C6FF, 16.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.HYDRO, 6.2f, 0.48f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 1.1f, 0.9f);
                if (dist <= 12.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "hydro_legend_" + time);
                }
            }
            case IRON_VISCOUNT, OCEAN_CIRCUIT_JUDGE -> {
                leg.skillTimer = 85;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(leg.type == LegendType.IRON_VISCOUNT ? Element.GEO : Element.HYDRO, 130.0f, 220, leg.type.id);
                    AbilityVfxEngine.playShieldDome(world, mob, leg.type.element, 2.8f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, leg.type.element, 5.4f, 0.46f);
                if (dist <= 12.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_" + time);
                }
            }
            case DOBHARCU, FADING_VETERAN -> {
                // Stealth cloak + sweeping Hydro sonar shockwaves!
                leg.skillTimer = 75;
                mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 38, 0, false, false, false));
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.6, mPos.z, Element.HYDRO, 8.5f, 0.55f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.GUARDIAN_AMBIENT, SoundSource.HOSTILE, 1.1f, 0.7f);
                if (dist <= 10.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "sonar_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "💧 SONAR PULSE!", 0xFF58C8FF, true, true);
            }
            case FAIRY_KNIGHT_TWINS, SWORDS_OF_THE_GORGE -> {
                // Twin synchronized sweeping water-blade cross-slashes!
                leg.skillTimer = 60;
                fireDirectionalBeam(world, mPos, tPos, leg.type.rgb, 14.0);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.4, tPos.z, leg.type.element, 5.2f, 0.42f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, "twins_slash_" + time);
                }
            }
            case LUACHRA -> {
                // Hyper-speed dash + interruptible glowing purple bubble charge!
                leg.skillTimer = 110;
                leg.mechanicChargeTicks = 45;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ LUACHRA SURGING! Interrupt w/ Heavy/Geo!", 0xFFD488FF, true, true);
            }
            case YSEUT, DEIANEIRA -> {
                // Fatui Operative blitz inflicting Bond of Life (HP drain + healing absorption)!
                leg.skillTimer = 68;
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, leg.type.element, 5.5f, 0.44f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, "operative_" + time);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    CharacterInstance active = pd.getActiveCharacter();
                    if (active != null) {
                        pd.gcsim.addBondOfLife(active.characterId, 35);
                        GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                                "✖ BOND OF LIFE (+35%)", 0xFFFF5577, true, true);
                    }
                }
            }
            case FIELD_GENERATOR -> {
                // Low-gravity Geo seismic shockwave + heavy Geo shield!
                leg.skillTimer = 80;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.GEO, 160.0f, 260, "field_generator");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.GEO, 3.0f);
                }
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.GEO, 9.5f, 0.55f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.2f, 0.65f);
                if (dist <= 9.5 && target.onGround()) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "fg_quake");
                }
            }
            case ROCKY_AVILDSEN -> {
                leg.skillTimer = 65;
                dashToward(mob, mPos, tPos, 1.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.GEO, 5.8f, 0.48f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.1f, 0.8f);
                if (dist <= 6.2) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "rocky_slam");
                }
            }
            case LIAM -> {
                leg.skillTimer = 55;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.PYRO, 4.2f, 0.42f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, Element.ELECTRO, 4.2f, 0.45f);
                world.sendParticles(ParticleTypes.EXPLOSION, tPos.x, tPos.y + 0.8, tPos.z, 2, 0.4, 0.3, 0.4, 0.02);
                world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.85f, 1.15f);
                if (dist <= 16.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "liam_pyro_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "liam_elec_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "⚡ LIAM: OVERLOAD VOLLEY!", 0xFFFF7A38, true, true);
            }
            case CHASSANION -> {
                leg.skillTimer = 62;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.4, tPos.z, Element.HYDRO, 5.2f, 0.45f);
                world.sendParticles(ParticleTypes.BUBBLE_POP, tPos.x, tPos.y + 1.0, tPos.z, 22, 1.2, 0.9, 1.2, 0.08);
                if (dist <= 15.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "chassanion_" + time);
                }
            }
            case MAGEBLADE_CORROUGE -> {
                leg.skillTimer = 54;
                dashToward(mob, mPos, tPos, 1.25);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 5.4f, 0.42f);
                if (dist <= 6.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "corrouge_" + time);
                }
            }
            case CINEAS -> {
                // Primordial Bathysmal Vishap: Hydro Shield + Cleansing Shower draining player's Burst Energy!
                leg.skillTimer = 76;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 150.0f, 260, "cineas");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 3.0f);
                }
                fireDirectionalBeam(world, mPos, tPos, 0x3AA0FF, 16.0);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "cineas_" + time);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    CharacterInstance active = pd.getActiveCharacter();
                    if (active != null && active.currentEnergy > 0f) {
                        active.currentEnergy = Math.max(0f, active.currentEnergy - 15.0f);
                        GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z, "💧 ENERGY DRAIN (-15)", 0xFF66CCFF, true, true);
                    }
                }
            }

            // === LIYUE (CHENYU VALE) ===
            case CHIZHANG_RULERS -> {
                // Alternating Pyro & Cryo Geovishap Melt volleys!
                leg.skillTimer = 58;
                Element el = ((time / 60) % 2 == 0) ? Element.PYRO : Element.CRYO;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, el, 6.5f, 0.48f);
                if (el == Element.CRYO) ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 3);
                if (dist <= 9.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, el, 1.5f, 90, "chizhang_" + el.id());
                }
            }

            // === NATLAN 5.0 ===
            case VASILY, SIDORENKO, NOMOKONOV -> {
                leg.skillTimer = 78;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(leg.type.element, 130.0f, 240, leg.type.id);
                    AbilityVfxEngine.playShieldDome(world, mob, leg.type.element, 2.5f);
                }
                if (leg.type == LegendType.NOMOKONOV) dashToward(mob, mPos, tPos, 1.05);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, leg.type.element, 4.8f, 0.44f);
                if (leg.type == LegendType.SIDORENKO) ElementalCombatEngine.freezeWaterLayerAround(world, tPos.x, tPos.y, tPos.z, 3);
                if (dist <= (leg.type == LegendType.VASILY ? 16.0 : 9.0)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_" + time);
                }
            }
            case COCIJO -> {
                leg.skillTimer = 110;
                if (leg.cocijoShieldHitsLeft <= 0) {
                    leg.cocijoShieldHitsLeft = 34;
                    GenshinAttachments.getAura(mob).grantShield(Element.ELECTRO, 140.0f, 240, "cocijo");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ELECTRO, 2.8f);
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                            "⚡ COCIJO: REFLECTION SHIELD (34 HITS)!", 0xFFD488FF, true, true);
                } else {
                    AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ELECTRO, 6.5f, 0.50f);
                    if (dist <= 6.8) {
                        target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                        ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "cocijo_spin");
                    }
                }
            }
            case SAPPHO -> {
                leg.skillTimer = 60;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.CRYO, 6.5f, 0.50f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 4);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.0f, 1.4f);
                if (dist <= 8.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "sappho_cryo");
                }
            }
            case BALACHKO -> {
                leg.skillTimer = 85;
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.PYRO, 5.2f, 0.45f);
                if (dist <= 6.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "balachko_blade");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔥 BALACHKO: SHADOW BLITZ!", 0xFFFF5538, true, true);
            }
            case HE_NEVER_DIES -> {
                leg.skillTimer = 115;
                leg.mechanicChargeTicks = 55;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.HOGLIN_ANGRY, SoundSource.HOSTILE, 1.3f, 0.7f);
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ CHARGING MEGA TACKLE! Interrupt w/ Geo/Heavy!", 0xFFFFCC44, true, true);
            }
            case CIHUACOATL -> {
                // Dendro Grapple Leap + Toxic Spore Rings!
                leg.skillTimer = 70;
                dashToward(mob, mPos, tPos, 0.95);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.DENDRO, 5.6f, 0.48f);
                if (dist <= 11.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.DENDRO, 1.5f, 90, "cihuacoatl_" + time);
                }
            }
            case TLATZACUILOTL -> {
                leg.skillTimer = 88;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.GEO, 160.0f, 240, "tlatzacuilotl");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.GEO, 2.7f);
                }
                dashToward(mob, mPos, tPos, 1.05);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.GEO, 5.5f, 0.45f);
                if (dist <= 6.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "tlatz_slam");
                }
            }
            case ICHCAHUIPILLI -> {
                leg.skillTimer = 90;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ABYSS, 7.5f, 0.55f);
                world.sendParticles(ParticleTypes.WITCH, tPos.x, tPos.y + 1.0, tPos.z, 16, 0.6, 0.6, 0.6, 0.04);
                if (dist <= 14.0) {
                    leg.curseStackCounter = Math.min(6, leg.curseStackCounter + 1);
                    target.hurtServer(world, world.damageSources().magic(), 3.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.0f, 90, "wayob_curse");
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    pd.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                            "wayob_curse_dmg", "ichcahuipilli", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 220)
                            .dmgBonus(0.25 * leg.curseStackCounter));
                    GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                            "✦ WAYOB CURSE ×" + leg.curseStackCounter + " (+" + (25 * leg.curseStackCounter) + "% DMG!)",
                            0xFFC878FF, true, true);
                }
            }
            case CHIMALLI -> {
                // Hydro Absorb Orbs + Hydro Shield (weak to Freeze/Cryo!)
                leg.skillTimer = 76;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 140.0f, 240, "chimalli");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 2.7f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.HYDRO, 5.4f, 0.46f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "chimalli_orb");
                }
            }
            case ATLATL -> {
                leg.skillTimer = 105;
                leg.mechanicChargeTicks = 45;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ ATLATL EARTH SLAM! Interrupt w/ Geo/Heavy!", 0xFFFFD866, true, true);
            }

            // === NATLAN 5.2 ===
            case RILAI -> {
                // Fusion Nova: Cryo + Pyro dual meteor blasts!
                leg.skillTimer = 64;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.CRYO, 5.2f, 0.45f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.PYRO, 4.4f, 0.45f);
                ElementalCombatEngine.freezeWaterLayerAround(world, tPos.x, tPos.y, tPos.z, 3);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.0f, 90, "rilai_cryo_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "rilai_pyro_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "❄🔥 RILAI: FUSION NOVA!", 0xFFB0EEFF, true, true);
            }
            case FALLEN_DAWNSTAR -> {
                // Obsidian Cryo/Abyss storm shield (broken by Pyro!)
                leg.skillTimer = 78;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.CRYO, 145.0f, 240, "fallen_dawnstar");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ABYSS, 2.8f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.ABYSS, 6.0f, 0.50f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "dawnstar_" + time);
                }
            }
            case POTAPO -> {
                // Healing Solidarity trial: drains HP while granting +40% DMG bonus when player heals / stays healthy!
                leg.skillTimer = 85;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 7.0f, 0.50f);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().magic(), 4.5f);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    if (target.getHealth() >= target.getMaxHealth() * 0.70f) {
                        pd.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                                "potapo_solidarity", "potapo", true, false, null,
                                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 160).dmgBonus(0.45));
                        GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                                "✦ SOLIDARITY BLESSING (+45% DMG!)", 0xFF70EEFF, true, true);
                    }
                }
            }
            case TUPAYO -> {
                // Anemo updrafts (grants Levitation!) + soaring wind lance!
                leg.skillTimer = 70;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ANEMO, 7.5f, 0.50f);
                if (dist <= 11.0) {
                    target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 26, 2, true, false, true));
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ANEMO, 1.5f, 90, "tupayo_gale");
                }
            }
            case IRONBEARD -> {
                leg.skillTimer = 105;
                leg.mechanicChargeTicks = 48;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ IRONBEARD MOLTEN HAMMER! Interrupt w/ Geo/Heavy!", 0xFFFF7838, true, true);
            }
            case BRONZELOCK -> {
                leg.skillTimer = 72;
                Element atkEl = leg.adaptedElement != null ? leg.adaptedElement : Element.GEO;
                fireDirectionalBeam(world, mPos, tPos, atkEl.rgbColor() & 0xFFFFFF, 16.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, atkEl, 6.2f, 0.48f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, atkEl, 1.5f, 90, "bronzelock_" + time);
                }
            }

            // === NATLAN 5.5 ===
            case THE_PEAK -> {
                leg.skillTimer = 115;
                leg.mechanicChargeTicks = 55;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.3f, 0.75f);
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                        "⚠ SAURIAN STOMP CHARGING! Break w/ Geo/Overload!", 0xFFD888FF, true, true);
            }
            case BATTLEGOAT_IRONCLAW -> {
                leg.skillTimer = 60;
                dashToward(mob, mPos, tPos, 1.35);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.GEO, 5.5f, 0.45f);
                if (dist <= 7.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "battlegoat_" + time);
                }
            }
            case INFINITESIMAL -> {
                leg.skillTimer = 50;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.15, mPos.z, Element.GEO, 6.5f, 0.42f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.20, mPos.z, Element.ELECTRO, 5.0f, 0.42f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "infinitesimal_" + time);
                }
            }
            case REJI -> {
                // Crystal Marksman: deflectable Geo crystal barrage (blocking with a Shield reflects huge damage!)
                leg.skillTimer = 64;
                fireDirectionalBeam(world, mPos, tPos, 0xF4D058, 18.0);
                if (dist <= 16.0) {
                    if (target.isBlocking()) {
                        mob.hurtServer(world, world.damageSources().playerAttack(target), 120.0f);
                        leg.stunnedTicks = 50;
                        world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.1f, 1.25f);
                        GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                                "★ CRYSTAL BULLET DEFLECTED! (-120 HP)", 0xFF88FFAA, true, true);
                    } else {
                        target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                        ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "reji_shot");
                    }
                }
            }
            case TUPUS_LUSHNESS -> {
                leg.skillTimer = 72;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.ELECTRO, 145.0f, 240, "tupus_lushness");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ELECTRO, 2.7f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.ELECTRO, 6.2f, 0.48f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.5f, 90, "tupu_arc");
                }
            }

            // === NATLAN 5.8 ===
            case TENOCHTZITOC -> {
                // Mare Jivari Flame-Abyssal Inferno!
                leg.skillTimer = 64;
                dashToward(mob, mPos, tPos, 1.10);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.PYRO, 7.2f, 0.50f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, Element.ABYSS, 4.8f, 0.45f);
                if (dist <= 11.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "tenoch_pyro_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.0f, 90, "tenoch_abyss_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔥 MARE JIVARI ASH FLARE!", 0xFFFF5830, true, true);
            }

            // === NOD-KRAI (6.0 - 6.3) ===
            case SIGURD -> {
                // Bell of Mourning Echoes: resonant acoustic Electro/Abyss rings!
                leg.skillTimer = 66;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.3f, 0.72f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.4, mPos.z, Element.ELECTRO, 8.0f, 0.54f);
                if (dist <= 9.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.5f, 90, "sigurd_bell");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔔 MOURNING ECHO!", 0xFFC488FF, true, true);
            }
            case CRAB_TSAR -> {
                leg.skillTimer = 82;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 165.0f, 260, "crab_tsar");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 3.0f);
                }
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 6.8f, 0.50f);
                if (dist <= 9.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "crab_tsar_" + time);
                }
            }
            case RASKOLNIKOV -> {
                leg.skillTimer = 68;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.ABYSS, 135.0f, 220, "raskolnikov");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ABYSS, 2.5f);
                }
                dashToward(mob, mPos, tPos, 1.20);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.ELECTRO, 5.4f, 0.44f);
                if (dist <= 7.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.5f, 90, "raskolnikov_" + time);
                }
            }
            case MANDRAGORA -> {
                // Hexadecatonic Mandragora: 135% Dendro RES (heals slightly if hit by Dendro!) + Sporebloom bursts!
                leg.skillTimer = 64;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.DENDRO, 7.5f, 0.52f);
                world.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, mPos.x, mPos.y + 1.4, mPos.z, 26, 2.4, 1.2, 2.4, 0.05);
                if (dist <= 9.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.DENDRO, 1.5f, 90, "mandragora_spore");
                }
            }
            case HILJETTA -> {
                leg.skillTimer = 58;
                dashToward(mob, mPos, tPos, 1.20);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.CRYO, 6.0f, 0.46f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 3);
                if (dist <= 8.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "hiljetta_wave");
                }
            }
            case HOMESICK_WOLF -> {
                // Night-Realm Lone Wolf: relentless howl + Abyssal corrosion bleed rush!
                leg.skillTimer = 62;
                dashToward(mob, mPos, tPos, 1.35);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 0.75f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ABYSS, 6.2f, 0.48f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.5f, 90, "lone_wolf_claw");
                }
            }

            // === MONDSTADT / TEMPLE OF SPACE (6.5) ===
            case CHURLDRIC -> {
                leg.skillTimer = 60;
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ANEMO, 6.8f, 0.48f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 3);
                if (dist <= 8.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ANEMO, 1.5f, 90, "churldric_gale");
                }
            }
            case MAHA_VASUDEVAYAPUTRA -> {
                // Temple of Space Cosmic Guardian: Photo + Abyss dual astral beams!
                leg.skillTimer = 68;
                Element el = ((time / 70) % 2 == 0) ? Element.PHOTO : Element.ABYSS;
                fireDirectionalBeam(world, mPos, tPos, el.rgbColor() & 0xFFFFFF, 18.0);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, el, 6.2f, 0.50f);
                if (dist <= 16.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, el, 1.5f, 90, "maha_" + el.id());
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z, "✦ ASTRAL CONVERGENCE!", 0xFFFFEE88, true, true);
            }
        }
    }

    private static void unleashChargedFinisher(ServerLevel world, Mob mob, ActiveLegend leg, ServerPlayer target,
                                               Vec3 mPos, Vec3 tPos, double dist) {
        if (leg.type == LegendType.CHIZHANG_RULERS) {
            mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + 450.0f));
            AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.4, mPos.z, Element.GEO, 7.0f, 0.55f);
            GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z, "★ TWIN REVIVED (+450 HP)!", 0xFFFF8844, true, true);
            return;
        }
        dashToward(mob, mPos, tPos, 1.45);
        AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, leg.type.element, 7.2f, 0.54f);
        world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.25f, 0.85f);
        if (dist <= 8.5) {
            target.hurtServer(world, world.damageSources().mobAttack(mob), 14.0f);
            ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_finisher");
        }
        String msg = switch (leg.type) {
            case HE_NEVER_DIES -> "★ MEGA TACKLE!";
            case THE_PEAK -> "★ SAURIAN STOMP!";
            case LUACHRA -> "★ BRILLIANT SURGE!";
            case IRONBEARD -> "★ MOLTEN CRATER!";
            default -> "★ SEISMIC SLAM!";
        };
        GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, msg, 0xFFFFB044, true, true);
    }

    private static void dashToward(Mob mob, Vec3 from, Vec3 to, double speed) {
        Vec3 dir = to.subtract(from);
        double len = Math.max(0.1, dir.length());
        mob.setDeltaMovement((dir.x / len) * speed, 0.30, (dir.z / len) * speed);
        mob.syncVelocity = true;
    }

    private static void fireDirectionalBeam(ServerLevel world, Vec3 from, Vec3 to, int rgb, double maxLen) {
        Vec3 diff = to.add(0, 1.0, 0).subtract(from.add(0, 1.3, 0));
        float yaw = (float) Math.atan2(-diff.x, diff.z);
        float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                from.x, from.y + 1.3, from.z, yaw, pitch, (float) Math.min(maxLen, Math.max(3.0, diff.length())),
                0.50f, rgb, 1);
    }

    /** Called when a Local Legend takes a hit (resets its 1-week despawn timer + handles Cocijo Reflection, Charge Interrupts, Bronzelock Adaptation, Mandragora Dendro RES!). */
    public static void onLegendDamaged(ServerLevel world, LivingEntity victim, LivingEntity attacker, Element hitEl, boolean isBlunt) {
        resetDespawnTimer(world, victim);
        ActiveLegend leg = ACTIVE_LEGENDS.get(victim.getUUID());
        if (leg == null) return;

        // 1. Cocijo: 34-hit Electro Reflection Shield zaps attacker back until shattered -> 4s Stun!
        if (leg.type == LegendType.COCIJO && leg.cocijoShieldHitsLeft > 0) {
            leg.cocijoShieldHitsLeft--;
            if (attacker != null && attacker.isAlive() && attacker.distanceToSqr(victim) <= 144.0) {
                attacker.hurtServer(world, world.damageSources().mobAttack(victim), 2.5f);
                ElementalCombatEngine.applyExternalElement(world, attacker, victim, Element.ELECTRO, 0.5f, 90, "cocijo_reflect");
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 8, 0.35, 0.4, 0.35, 0.06);
            }
            if (leg.cocijoShieldHitsLeft == 0) {
                leg.stunnedTicks = 80;
                GenshinAttachments.getAura(victim).clearShield();
                GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.6, victim.getZ(),
                        "★ COCIJO SHIELD SHATTERED!", 0xFF88FFAA, true, true);
            }
        }

        // 2. Interruptible charge attacks (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl, Chizhang Revive) -> 4s Stun!
        if (leg.mechanicChargeTicks > 0 && (isBlunt || hitEl == Element.GEO || hitEl == Element.PYRO || hitEl == Element.ELECTRO)) {
            leg.mechanicChargeTicks = 0;
            leg.stunnedTicks = 80;
            world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.85f, 1.25f);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.6, victim.getZ(),
                    "★ INTERRUPTED & STUNNED!", 0xFF88FFAA, true, true);
        }

        // 3. Chimalli's Shade: Cryo shatters its Hydro Absorb Orbs for massive bonus damage!
        if (leg.type == LegendType.CHIMALLI && hitEl == Element.CRYO) {
            victim.setHealth(Math.max(1f, victim.getHealth() - 45.0f));
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                    "❄ HYDRO ORB SHATTERED (-45 HP)!", 0xFF99EEFF, true, true);
        }

        // 4. Bronzelock: adapts to repeated hits of the same element (heals back part of damage until player swaps elements!)
        if (leg.type == LegendType.BRONZELOCK && hitEl != null && hitEl != Element.PHYSICAL) {
            if (hitEl == leg.adaptedElement) {
                leg.adaptedHitCount++;
                if (leg.adaptedHitCount >= 4) {
                    victim.setHealth(Math.min(victim.getMaxHealth(), victim.getHealth() + 18.0f));
                    if (leg.adaptedHitCount % 4 == 0) {
                        GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                                "🛡 ADAPTED TO " + hitEl.displayName().toUpperCase() + "! Switch Element!", 0xFFFFCC66, true, true);
                    }
                }
            } else {
                leg.adaptedElement = hitEl;
                leg.adaptedHitCount = 1;
            }
        }

        // 5. Hexadecatonic Mandragora: 135% Dendro RES resists Dendro hits strongly!
        if (leg.type == LegendType.MANDRAGORA && hitEl == Element.DENDRO) {
            victim.setHealth(Math.min(victim.getMaxHealth(), victim.getHealth() + 25.0f));
        }
    }

    /** Awards massive thematic mob materials + THREE guaranteed random 5★ Artifacts + 1× Dust of Enlightenment on kill! */
    public static void onLegendKilled(ServerLevel world, LivingEntity mob, ServerPlayer killer) {
        ActiveLegend leg = ACTIVE_LEGENDS.remove(mob.getUUID());
        if (leg == null && !mob.entityTags().contains(LEGEND_TAG)) return;
        LegendType type = leg != null ? leg.type : LegendType.ROCKY_AVILDSEN;
        if (leg != null) leg.bossBar.removeAllPlayers();

        double x = mob.getX(), y = mob.getY() + 0.6, z = mob.getZ();
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.5, z, 45, 1.4, 1.2, 1.4, 0.15);
        world.playSound(null, x, y, z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);

        // 1. Massive thematic Minecraft mob material drops!
        List<ItemStack> drops = buildMassiveMaterialDrops(type);
        for (ItemStack st : drops) {
            ItemEntity ie = new ItemEntity(world, x, y, z, st);
            ie.setDeltaMovement((RNG.nextDouble() - 0.5) * 0.25, 0.35, (RNG.nextDouble() - 0.5) * 0.25);
            world.addFreshEntity(ie);
        }

        // 2. THREE guaranteed random 5★ Artifacts + 1× Dust of Enlightenment + progression rewards!
        if (killer != null) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(killer);
            ArtifactSet[] sets = ArtifactSet.values();
            StringBuilder artSummary = new StringBuilder();
            for (int i = 0; i < GUARANTEED_FIVE_STAR_ARTIFACTS; i++) {
                ArtifactSet set = sets[RNG.nextInt(sets.length)];
                ArtifactInstance art = ArtifactGenerator.generateRandom(set, 5, RNG);
                data.artifacts.put(art.uuid, art);
                if (i > 0) artSummary.append(" · ");
                artSummary.append("5★ ").append(set.displayName()).append(" ").append(art.slot.name());
            }
            data.crowns += 1;
            data.talentBooks += 8;
            data.dustOfAzoth += 20;
            Element gemEl = (type.element == Element.PHYSICAL || type.element == Element.PHOTO || type.element == Element.ABYSS)
                    ? Element.GEO : type.element;
            data.addGems(gemEl, MinecraftProgressionMaterials.TIER_GEM, 2);
            for (Element el : Element.sevenElements()) {
                data.addGems(el, MinecraftProgressionMaterials.TIER_STONE, 2);
            }
            ItemStack fates = new ItemStack(ModItems.INTERTWINED_FATE, 2);
            if (!killer.getInventory().add(fates)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, fates));
            }
            ItemStack feather = new ItemStack(ModItems.DUST_OF_ENLIGHTENMENT, 1);
            if (!killer.getInventory().add(feather)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, feather));
            }
            PartyManager.syncToClient(killer);

            killer.sendSystemMessage(Component.literal("★ LOCAL LEGEND DEFEATED [" + type.region + "]: " + type.displayName + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            killer.sendSystemMessage(Component.literal("  ✦ Guaranteed 3× 5★ Artifacts: " + artSummary)
                    .withStyle(s -> s.withColor(0xFFEE88)));
            killer.sendSystemMessage(Component.literal("  ✦ Bonus Rewards: 1× Dust of Enlightenment (Substat Feather) + Massive Mob Materials + 1 Crown + 8 Talent Books + 2 Intertwined Fates + Elemental Gems!")
                    .withStyle(s -> s.withColor(0x88FFCC)));
        }
    }

    public static List<ItemStack> buildMassiveMaterialDrops(LegendType type) {
        List<ItemStack> list = new ArrayList<>();
        switch (type.element) {
            case PYRO -> {
                list.add(new ItemStack(Items.BLAZE_ROD, 32));
                list.add(new ItemStack(Items.GUNPOWDER, 64));
                list.add(new ItemStack(Items.REDSTONE, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
            }
            case HYDRO -> {
                list.add(new ItemStack(Items.PRISMARINE_SHARD, 64));
                list.add(new ItemStack(Items.PRISMARINE_CRYSTALS, 48));
                list.add(new ItemStack(Items.SLIME_BALL, 64));
                list.add(new ItemStack(Items.COPPER_INGOT, 64));
            }
            case CRYO -> {
                list.add(new ItemStack(Items.BONE, 64));
                list.add(new ItemStack(Items.BLUE_ICE, 32));
                list.add(new ItemStack(Items.LAPIS_LAZULI, 64));
                list.add(new ItemStack(Items.ARROW, 64));
            }
            case ELECTRO -> {
                list.add(new ItemStack(Items.REDSTONE_BLOCK, 16));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.PHANTOM_MEMBRANE, 24));
            }
            case ANEMO -> {
                list.add(new ItemStack(Items.FEATHER, 64));
                list.add(new ItemStack(Items.BREEZE_ROD, 24));
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.QUARTZ, 64));
            }
            case DENDRO -> {
                list.add(new ItemStack(Items.SLIME_BALL, 64));
                list.add(new ItemStack(Items.BONE_BLOCK, 32));
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.SPIDER_EYE, 48));
            }
            case PHOTO -> {
                list.add(new ItemStack(Items.GLOWSTONE, 32));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
                list.add(new ItemStack(Items.DIAMOND, 12));
            }
            case ABYSS -> {
                list.add(new ItemStack(Items.ENDER_PEARL, 32));
                list.add(new ItemStack(Items.OBSIDIAN, 32));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.GHAST_TEAR, 16));
            }
            default -> { // GEO / PHYSICAL
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.QUARTZ, 64));
                list.add(new ItemStack(Items.DIAMOND, 12));
            }
        }
        return list;
    }

    /** Spawns a specific (or random) 2,500 HP Local Legend near {@code player}. */
    public static Mob spawnLocalLegendNear(ServerLevel world, ServerPlayer player, LegendType type) {
        if (world == null || player == null) return null;
        if (type == null) type = LegendType.values()[RNG.nextInt(LegendType.values().length)];

        double ang = RNG.nextDouble() * Math.PI * 2.0;
        double dist = 16.0 + RNG.nextDouble() * 14.0;
        int sx = (int) Math.round(player.getX() + Math.cos(ang) * dist);
        int sz = (int) Math.round(player.getZ() + Math.sin(ang) * dist);
        int sy = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
        if (sy <= world.getMinY() + 2 || sy >= world.getMaxY() - 4) {
            sy = (int) player.getY() + 1;
        }
        return spawnLocalLegendAt(world, new BlockPos(sx, sy, sz), type, player);
    }

    public static Mob spawnLocalLegendAt(ServerLevel world, BlockPos pos, LegendType type, ServerPlayer announceTo) {
        Mob mob = createMobForLegend(world, type);
        if (mob == null) return null;

        mob.snapTo(pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, RNG.nextFloat() * 360f, 0f);
        var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(LOCAL_LEGEND_MAX_HP);
        mob.setHealth((float) LOCAL_LEGEND_MAX_HP);
        var atkAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(Math.max(9.0, atkAttr.getBaseValue() * 2.2));
        var kbAttr = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(0.85);
        var scaleAttr = mob.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) {
            double sc = switch (type) {
                case HOMESICK_WOLF -> 2.10;
                case INFINITESIMAL -> 1.85;
                case HE_NEVER_DIES, THE_PEAK -> 1.55;
                case BATTLEGOAT_IRONCLAW -> 1.75;
                default -> 1.35;
            };
            scaleAttr.setBaseValue(sc);
        }
        var followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null) followAttr.setBaseValue(48.0);

        mob.setPersistenceRequired();
        mob.setGlowingTag(true);
        mob.addTag(LEGEND_TAG);
        mob.addTag(TYPE_TAG_PREFIX + type.id);
        long nowDayTime = currentOverworldDayTime(world);
        long despawnAt = computeDespawnDeadline(nowDayTime);
        writeExpireTag(mob, despawnAt);
        mob.setCustomName(Component.literal("★ " + type.displayName + " ★").withStyle(s -> s.withColor(type.rgb)));
        mob.setCustomNameVisible(true);

        if (mob instanceof Hoglin hog) hog.setImmuneToZombification(true);
        if (mob instanceof AbstractPiglin pig) pig.setImmuneToZombification(true);
        if ((type == LegendType.NINIANNE || type == LegendType.LUACHRA) && mob instanceof Slime slime) {
            slime.setSize(4, true);
            if (slime instanceof ElementalSlimeAccess acc) acc.genshincraft$setSlimeElement(type.element);
            if (hpAttr != null) hpAttr.setBaseValue(LOCAL_LEGEND_MAX_HP);
            mob.setHealth((float) LOCAL_LEGEND_MAX_HP);
        }
        equipLegendWeapon(mob, type);
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0f);

        world.addFreshEntity(mob);
        ActiveLegend active = new ActiveLegend(mob.getUUID(), world.dimension().identifier().toString(),
                type, mob.getX(), mob.getY(), mob.getZ(), nowDayTime, despawnAt);
        ACTIVE_LEGENDS.put(mob.getUUID(), active);

        for (ServerPlayer sp : world.players()) {
            if (sp.distanceToSqr(mob) <= 96.0 * 96.0 || sp == announceTo) {
                sp.sendSystemMessage(Component.literal("★ LOCAL LEGEND APPEARED [" + type.region + "]: " + type.displayName
                        + " (2,500 HP) at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]!")
                        .withStyle(s -> s.withColor(type.rgb)));
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(world);
        return mob;
    }

    private static void equipLegendWeapon(Mob mob, LegendType type) {
        switch (type) {
            case VIVIANNE, HILJETTA -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            case MAGEBLADE_CORROUGE, CHURLDRIC -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            case BALACHKO, DEIANEIRA, TENOCHTZITOC -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
            case YSEUT, SIGURD, RASKOLNIKOV -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            case VASILY, REJI -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
            case ROCKY_AVILDSEN, NOMOKONOV, IRONBEARD -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            case CIHUACOATL, SAPPHO, SIDORENKO -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            default -> {}
        }
    }

    private static Mob createMobForLegend(ServerLevel world, LegendType type) {
        return switch (type) {
            // Fontaine
            case VIVIANNE, MAGEBLADE_CORROUGE -> EntityTypes.DROWNED.create(world, EntitySpawnReason.EVENT);
            case NINIANNE, LUACHRA -> EntityTypes.SLIME.create(world, EntitySpawnReason.EVENT);
            case IRON_VISCOUNT, CINEAS -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case OCEAN_CIRCUIT_JUDGE, FADING_VETERAN -> EntityTypes.GUARDIAN.create(world, EntitySpawnReason.EVENT);
            case DOBHARCU -> EntityTypes.ELDER_GUARDIAN.create(world, EntitySpawnReason.EVENT);
            case FAIRY_KNIGHT_TWINS, SWORDS_OF_THE_GORGE -> EntityTypes.PHANTOM.create(world, EntitySpawnReason.EVENT);
            case YSEUT -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
            case FIELD_GENERATOR -> EntityTypes.IRON_GOLEM.create(world, EntitySpawnReason.EVENT);
            case ROCKY_AVILDSEN, DEIANEIRA -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case LIAM -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            case CHASSANION -> EntityTypes.GHAST.create(world, EntitySpawnReason.EVENT);
            // Liyue
            case CHIZHANG_RULERS -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.0
            case VASILY -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            case SIDORENKO, SAPPHO -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
            case NOMOKONOV -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case COCIJO -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case BALACHKO -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            case HE_NEVER_DIES -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            case CIHUACOATL -> EntityTypes.SKELETON.create(world, EntitySpawnReason.EVENT);
            case TLATZACUILOTL -> EntityTypes.IRON_GOLEM.create(world, EntitySpawnReason.EVENT);
            case ICHCAHUIPILLI -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
            case CHIMALLI -> EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
            case ATLATL -> EntityTypes.HUSK.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.2
            case RILAI -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            case FALLEN_DAWNSTAR -> EntityTypes.PHANTOM.create(world, EntitySpawnReason.EVENT);
            case POTAPO -> EntityTypes.EVOKER.create(world, EntitySpawnReason.EVENT);
            case TUPAYO -> EntityTypes.BREEZE.create(world, EntitySpawnReason.EVENT);
            case IRONBEARD -> EntityTypes.PIGLIN_BRUTE.create(world, EntitySpawnReason.EVENT);
            case BRONZELOCK -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.5 - 5.8
            case THE_PEAK -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            case BATTLEGOAT_IRONCLAW -> EntityTypes.GOAT.create(world, EntitySpawnReason.EVENT);
            case INFINITESIMAL -> EntityTypes.SILVERFISH.create(world, EntitySpawnReason.EVENT);
            case REJI -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            case TUPUS_LUSHNESS -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
            case TENOCHTZITOC -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            // Nod-Krai 6.0 - 6.3
            case SIGURD -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            case CRAB_TSAR -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case RASKOLNIKOV -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case MANDRAGORA -> EntityTypes.BOGGED.create(world, EntitySpawnReason.EVENT);
            case HILJETTA -> EntityTypes.DROWNED.create(world, EntitySpawnReason.EVENT);
            case HOMESICK_WOLF -> EntityTypes.WOLF.create(world, EntitySpawnReason.EVENT);
            // Mondstadt / Temple of Space 6.5
            case CHURLDRIC -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case MAHA_VASUDEVAYAPUTRA -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
        };
    }

    private static LegendType pickLegendForDimension(String dimId) {
        if ("minecraft:the_end".equals(dimId)) {
            LegendType[] end = {
                    LegendType.ICHCAHUIPILLI, LegendType.MAHA_VASUDEVAYAPUTRA, LegendType.FALLEN_DAWNSTAR,
                    LegendType.RASKOLNIKOV, LegendType.HOMESICK_WOLF, LegendType.TUPUS_LUSHNESS, LegendType.SIGURD
            };
            return end[RNG.nextInt(end.length)];
        }
        if ("minecraft:the_nether".equals(dimId)) {
            LegendType[] nether = {
                    LegendType.BALACHKO, LegendType.TENOCHTZITOC, LegendType.IRONBEARD, LegendType.VASILY,
                    LegendType.LIAM, LegendType.HE_NEVER_DIES, LegendType.THE_PEAK, LegendType.CHIZHANG_RULERS
            };
            return nether[RNG.nextInt(nether.length)];
        }
        LegendType[] all = LegendType.values();
        return all[RNG.nextInt(all.length)];
    }

    private static boolean hasActiveLegendNear(String dimId, double x, double z, double radius) {
        double rSq = radius * radius;
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            double dx = leg.lastX - x, dz = leg.lastZ - z;
            if (dx * dx + dz * dz <= rSq) return true;
        }
        return false;
    }

    private static ServerLevel findWorldById(MinecraftServer server, String dimId) {
        for (ServerLevel lvl : server.getAllLevels()) {
            if (lvl.dimension().identifier().toString().equals(dimId)) return lvl;
        }
        return null;
    }

    /** Appends active Local Legend highlight beacons to synced world zones so clients draw through-walls markers! */
    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        String dimId = world.dimension().identifier().toString();
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            Entity ent = world.getEntity(leg.mobUuid);
            if (!(ent instanceof LivingEntity living) || !living.isAlive()) continue;
            out.add(new GenshinNetworking.WorldZoneSnapshot(
                    GenshinNetworking.ZONE_LOCAL_LEGEND,
                    living.getX(), living.getY(), living.getZ(),
                    living.getBbHeight(),
                    (int) Math.ceil(living.getHealth()),
                    (int) LOCAL_LEGEND_MAX_HP,
                    leg.type.rgb
            ));
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            leg.bossBar.removeAllPlayers();
        }
        ACTIVE_LEGENDS.clear();
    }
}
