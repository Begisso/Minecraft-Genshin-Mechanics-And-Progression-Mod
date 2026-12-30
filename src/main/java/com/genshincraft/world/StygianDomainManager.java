package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rare Endgame Boss Rush — Stygian Domain (Pocket Arena Dimension `genshincraft:stygian_domain`):
 * - Same Overworld spawn rate (~0.6% every 200 ticks when off cooldown), 2-block-tall see-through gate,
 *   3-night global cooldown, 72-block circular indestructible arena, and 10-second grace warning timer
 *   as the Abyssal Domain.
 * - Instead of 200 mobs: 12 random Local Legends (or Bosses from third-party installed mods when present!).
 * - Max 4 active Boss encounters at once; the instant 1 is defeated, the next spawns far away through an
 *   opening purple portal!
 * - Every Local Legend / modded boss drops its own full regular items & rewards (preserved on victory!).
 * - Completion drops exactly 1× Abyss Core (needed for Talents past Lv.6) + 6× Random Treasure Bundles!
 */
public final class StygianDomainManager {
    public static final ResourceKey<Level> STYGIAN_DOMAIN_KEY = ResourceKey.create(
            Registries.DIMENSION, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "stygian_domain"));

    public static final String STYGIAN_BOSS_TAG = "genshincraft_stygian_boss";
    public static final int ARENA_RADIUS = AbyssalDomainManager.ARENA_RADIUS;
    public static final int ARENA_FLOOR_Y = AbyssalDomainManager.ARENA_FLOOR_Y;
    public static final int GRACE_TIMER_TICKS = AbyssalDomainManager.GRACE_TIMER_TICKS; // 10 seconds!
    public static final int GOAL_BOSSES = 12;              // 12 random Local Legends / Modded Bosses!
    public static final int MAX_CONCURRENT_BOSSES = 4;     // Max 4 active at once; instant replacement on kill!
    public static final long THREE_NIGHTS_TICKS = AbyssalDomainManager.THREE_NIGHTS_TICKS;
    public static final int ABYSS_CORE_REWARD_COUNT = 1;   // Exactly 1x Abyss Core!
    public static final int RANDOM_BUNDLE_REWARD_COUNT = 6; // Bunch of 6 random treasure bundles!
    public static final long GATE_EXPIRE_TICKS = AbyssalDomainManager.GATE_EXPIRE_TICKS;

    private static final double RETURN_GATE_X = 0.0;
    private static final double RETURN_GATE_Y = ARENA_FLOOR_Y;
    private static final double RETURN_GATE_Z = -30.0;

    private static final Random RNG = new Random();

    public record OpenGate(UUID id, double x, double y, double z, float yawDeg, long spawnedTick, boolean forced) {
        public OpenGate(UUID id, double x, double y, double z, float yawDeg, long spawnedTick) {
            this(id, x, y, z, yawDeg, spawnedTick, false);
        }
    }

    private static final List<OpenGate> OPEN_OVERWORLD_GATES = new ArrayList<>();
    private static final Map<UUID, Long> TELEPORT_COOLDOWN = new ConcurrentHashMap<>();

    // Active Stygian Boss Rush state (persisted in GenshinWorldData across save/reload!)
    private static boolean stateLoaded = false;
    private static int emptyArenaTicks = 0;
    private static int rehydrateGraceTicks = 0;
    private static boolean arenaBuilt = false;
    private static boolean runActive = false;
    private static boolean gateSealed = false;
    private static boolean runCompleted = false;
    private static int graceTicksLeft = 0;
    private static int kills = 0;
    private static int totalSpawned = 0;
    private static ResourceKey<Level> returnDim = null;
    private static Vec3 returnPos = new Vec3(0.0, 80.0, 0.0);
    private static float returnYaw = 0.0f;

    /** Tracks active Local Legend encounterIds spawned by Stygian Domain. */
    private static final Set<UUID> ACTIVE_LEGEND_ENCOUNTERS = ConcurrentHashMap.newKeySet();
    /** Tracks active third-party modded boss mob UUIDs spawned by Stygian Domain. */
    private static final Set<UUID> ACTIVE_MODDED_BOSSES = ConcurrentHashMap.newKeySet();
    private static final List<LocalLegendManager.LegendType> RECENT_LEGENDS = new ArrayList<>();
    private static ServerBossEvent domainBossBar = null;
    private static List<EntityType<?>> cachedModdedBossPool = null;

    private static final List<String> MODDED_BOSS_INCLUDE_TOKENS = List.of(
            "boss", "king", "queen", "lord", "emperor", "monarch", "overlord", "titan",
            "colossus", "leviathan", "harbinger", "ignis", "monstrosity", "maledictus",
            "remnant", "scylla", "lich", "hydra", "naga", "ur_ghast", "snow_queen",
            "minoshroom", "valkyrie_queen", "sun_spirit", "slider", "wroughtnaut",
            "frostmaw", "umvuthi", "gaia", "void_blossom", "gauntlet", "obsidian_monolith",
            "night_lich", "ancient_knight", "ender_guardian", "abyssal_warden"
    );

    private static final List<String> MODDED_BOSS_EXCLUDE_TOKENS = List.of(
            "projectile", "part", "hitbox", "dummy", "marker", "display", "effect",
            "spawner", "egg", "orb", "arrow", "fireball", "laser", "beam", "falling_block",
            "summon", "minion", "clone", "minecart", "boat"
    );

    private StygianDomainManager() {}

    public static boolean isStygianDomain(Level level) {
        return level != null && STYGIAN_DOMAIN_KEY.equals(level.dimension());
    }

    public static boolean isStygianBoss(LivingEntity entity) {
        return entity != null && (ACTIVE_MODDED_BOSSES.contains(entity.getUUID())
                || entity.entityTags().contains(STYGIAN_BOSS_TAG));
    }

    public static int getActiveBossCount() {
        return ACTIVE_LEGEND_ENCOUNTERS.size() + ACTIVE_MODDED_BOSSES.size();
    }

    /** Pure HUD layout helper: bottom Y occupied by {@code vanillaBossBarCount} vanilla BossHealthOverlay bars (19px each). */
    public static int computeVanillaBossBarsBottomY(int vanillaBossBarCount) {
        if (vanillaBossBarCount <= 0) return 0;
        return 4 + Math.min(vanillaBossBarCount, 4) * 19;
    }

    /** Pure HUD layout helper: top Y for the Abyssal Moon top-center banner so it never overlaps domain/vanilla boss bars. */
    public static int computeAbyssalMoonBannerTopY(int vanillaBossBarCount) {
        int bossBottom = computeVanillaBossBarsBottomY(vanillaBossBarCount);
        return bossBottom > 0 ? (bossBottom + 2) : 4;
    }

    /** Pure HUD layout helper: top Y for the Local Legend multi-bar Boss HUD so it never overlaps Stygian Domain enemy bar or Abyssal Moon banner. */
    public static int computeLocalLegendHudTopY(int vanillaBossBarCount, boolean abyssalMoonBannerVisible) {
        int bossBottom = computeVanillaBossBarsBottomY(vanillaBossBarCount);
        int base = bossBottom > 0 ? (bossBottom + 4) : 6;
        if (abyssalMoonBannerVisible) {
            int moonBottom = computeAbyssalMoonBannerTopY(vanillaBossBarCount) + 12;
            return Math.max(base, moonBottom + 4);
        }
        return base;
    }

    public static int getCurrentKills() {
        return kills;
    }

    /** Adjusts the active Stygian Domain defeated boss count (helpful for restoring progress from pre-persistence saves). */
    public static boolean setCurrentKills(ServerLevel arena, ServerPlayer player, int newKills) {
        if (!isStygianDomain(arena)) return false;
        ensureStateLoaded(arena.getServer());
        if (!runActive) {
            tryRecoverLegacyActiveRun(arena, arena.players());
        }
        if (!runActive) return false;
        int clamped = Math.max(0, Math.min(GOAL_BOSSES, newKills));
        kills = clamped;
        scanLiveArenaBosses(arena);
        totalSpawned = Math.min(GOAL_BOSSES, kills + getActiveBossCount());
        ensureBossBarSynced(arena.players());
        if (kills >= GOAL_BOSSES && !runCompleted) {
            completeChallenge(arena, player);
        } else {
            persistState(arena.getServer());
        }
        return true;
    }

    public static boolean isChallengeActive() {
        return runActive;
    }

    public static List<OpenGate> getOpenOverworldGates() {
        return List.copyOf(OPEN_OVERWORLD_GATES);
    }

    /** Serializes all open Overworld Stygian Gates and active boss-rush challenge progress to NBT. */
    public static CompoundTag saveStateToNbt() {
        CompoundTag nbt = new CompoundTag();
        ListTag gateList = new ListTag();
        for (OpenGate g : OPEN_OVERWORLD_GATES) {
            CompoundTag gt = new CompoundTag();
            gt.putString("id", g.id.toString());
            gt.putDouble("x", g.x);
            gt.putDouble("y", g.y);
            gt.putDouble("z", g.z);
            gt.putFloat("yaw", g.yawDeg);
            gt.putLong("tick", g.spawnedTick);
            gt.putBoolean("forced", g.forced);
            gateList.add(gt);
        }
        nbt.put("openGates", gateList);
        nbt.putBoolean("arenaBuilt", arenaBuilt);
        nbt.putBoolean("runActive", runActive);
        nbt.putBoolean("gateSealed", gateSealed);
        nbt.putBoolean("runCompleted", runCompleted);
        nbt.putInt("graceTicksLeft", graceTicksLeft);
        nbt.putInt("kills", kills);
        nbt.putInt("totalSpawned", totalSpawned);
        if (returnDim != null) nbt.putString("returnDim", returnDim.identifier().toString());
        nbt.putDouble("returnX", returnPos.x);
        nbt.putDouble("returnY", returnPos.y);
        nbt.putDouble("returnZ", returnPos.z);
        nbt.putFloat("returnYaw", returnYaw);

        ListTag legList = new ListTag();
        for (UUID id : ACTIVE_LEGEND_ENCOUNTERS) {
            legList.add(StringTag.valueOf(id.toString()));
        }
        nbt.put("activeLegends", legList);

        ListTag modList = new ListTag();
        for (UUID id : ACTIVE_MODDED_BOSSES) {
            modList.add(StringTag.valueOf(id.toString()));
        }
        nbt.put("activeModdedBosses", modList);

        ListTag recList = new ListTag();
        for (LocalLegendManager.LegendType lt : RECENT_LEGENDS) {
            if (lt != null) recList.add(StringTag.valueOf(lt.id));
        }
        nbt.put("recentLegends", recList);
        return nbt;
    }

    /** Restores open Overworld Stygian Gates and active boss-rush state from persisted NBT. */
    public static void loadStateFromNbt(CompoundTag nbt) {
        OPEN_OVERWORLD_GATES.clear();
        ACTIVE_LEGEND_ENCOUNTERS.clear();
        ACTIVE_MODDED_BOSSES.clear();
        RECENT_LEGENDS.clear();
        emptyArenaTicks = 0;
        if (nbt == null || nbt.isEmpty()) {
            arenaBuilt = false;
            runActive = false;
            gateSealed = false;
            runCompleted = false;
            graceTicksLeft = 0;
            kills = 0;
            totalSpawned = 0;
            returnDim = null;
            returnPos = new Vec3(0.0, 80.0, 0.0);
            returnYaw = 0.0f;
            rehydrateGraceTicks = 0;
            return;
        }

        ListTag gateList = nbt.getListOrEmpty("openGates");
        for (int i = 0; i < gateList.size(); i++) {
            CompoundTag gt = gateList.getCompoundOrEmpty(i);
            UUID gid;
            try { gid = UUID.fromString(gt.getStringOr("id", "")); }
            catch (Exception e) { gid = UUID.randomUUID(); }
            OPEN_OVERWORLD_GATES.add(new OpenGate(
                    gid,
                    gt.getDoubleOr("x", 0.5),
                    gt.getDoubleOr("y", 64.0),
                    gt.getDoubleOr("z", 0.5),
                    gt.getFloatOr("yaw", 0.0f),
                    gt.getLongOr("tick", 0L),
                    gt.getBooleanOr("forced", false)
            ));
        }

        arenaBuilt = nbt.getBooleanOr("arenaBuilt", false);
        runActive = nbt.getBooleanOr("runActive", false);
        gateSealed = nbt.getBooleanOr("gateSealed", false);
        runCompleted = nbt.getBooleanOr("runCompleted", false);
        graceTicksLeft = Math.max(0, nbt.getIntOr("graceTicksLeft", 0));
        kills = Math.max(0, nbt.getIntOr("kills", 0));
        totalSpawned = Math.max(kills, nbt.getIntOr("totalSpawned", kills));

        String rDimStr = nbt.getStringOr("returnDim", "");
        returnDim = null;
        if (!rDimStr.isEmpty()) {
            Identifier id = Identifier.tryParse(rDimStr);
            if (id != null) returnDim = ResourceKey.create(Registries.DIMENSION, id);
        }
        returnPos = new Vec3(
                nbt.getDoubleOr("returnX", 0.0),
                nbt.getDoubleOr("returnY", 80.0),
                nbt.getDoubleOr("returnZ", 0.0));
        returnYaw = nbt.getFloatOr("returnYaw", 0.0f);

        ListTag legList = nbt.getListOrEmpty("activeLegends");
        for (int i = 0; i < legList.size(); i++) {
            String raw = legList.getStringOr(i, "");
            if (!raw.isEmpty()) {
                try { ACTIVE_LEGEND_ENCOUNTERS.add(UUID.fromString(raw)); } catch (Exception ignored) {}
            }
        }
        ListTag modList = nbt.getListOrEmpty("activeModdedBosses");
        for (int i = 0; i < modList.size(); i++) {
            String raw = modList.getStringOr(i, "");
            if (!raw.isEmpty()) {
                try { ACTIVE_MODDED_BOSSES.add(UUID.fromString(raw)); } catch (Exception ignored) {}
            }
        }
        ListTag recList = nbt.getListOrEmpty("recentLegends");
        for (int i = 0; i < recList.size(); i++) {
            LocalLegendManager.LegendType lt = LocalLegendManager.LegendType.fromId(recList.getStringOr(i, ""));
            if (lt != null) RECENT_LEGENDS.add(lt);
        }
        rehydrateGraceTicks = runActive ? 40 : 0;
    }

    private static void ensureStateLoaded(MinecraftServer server) {
        if (stateLoaded || server == null) return;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        loadStateFromNbt(worldData.getStygianDomainState());
        stateLoaded = true;
        if (runActive) {
            ServerLevel arena = server.getLevel(STYGIAN_DOMAIN_KEY);
            ensureBossBarSynced(arena != null ? arena.players() : List.of());
        }
    }

    private static void persistState(MinecraftServer server) {
        if (server == null || !stateLoaded) return;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        worldData.setStygianDomainState(saveStateToNbt());
        GenshinAttachments.markWorldDataDirty(server);
    }

    public static void onServerStarted(MinecraftServer server) {
        ensureStateLoaded(server);
    }

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) return;
        ensureStateLoaded(server);
        if (isStygianDomain(player.level())) {
            ServerLevel arena = player.level();
            emptyArenaTicks = 0;
            rehydrateGraceTicks = Math.max(rehydrateGraceTicks, 40);
            if (!runActive) {
                tryRecoverLegacyActiveRun(arena, List.of(player));
            }
            if (runActive) {
                scanLiveArenaBosses(arena);
                ensureBossBarSynced(arena.players());
                if (domainBossBar != null) domainBossBar.addPlayer(player);
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(player.level());
    }

    public static void onEntityLoaded(ServerLevel world, Entity entity) {
        if (!isStygianDomain(world) || !(entity instanceof LivingEntity le) || !le.isAlive()) return;
        ensureStateLoaded(world.getServer());
        if (!runActive || !gateSealed || runCompleted) return;
        UUID encId = LocalLegendManager.getEncounterIdForMob(le);
        if (encId != null) {
            ACTIVE_LEGEND_ENCOUNTERS.add(encId);
        } else if (le.entityTags().contains(STYGIAN_BOSS_TAG)) {
            ACTIVE_MODDED_BOSSES.add(le.getUUID());
        }
    }

    private static void ensureBossBarSynced(List<ServerPlayer> insidePlayers) {
        if (!runActive) return;
        if (domainBossBar == null) {
            domainBossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("⚔ STYGIAN DOMAIN"),
                    BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.PROGRESS
            );
        }
        updateBossBarAppearance();
        if (insidePlayers != null) {
            for (ServerPlayer sp : insidePlayers) {
                domainBossBar.addPlayer(sp);
            }
        }
    }

    private static void updateBossBarAppearance() {
        if (domainBossBar == null) return;
        if (runCompleted) {
            domainBossBar.setName(Component.literal("★ STYGIAN DOMAIN CONQUERED (" + GOAL_BOSSES + "/" + GOAL_BOSSES + ")! Exit Gate Open ★")
                    .withStyle(s -> s.withColor(0xFFD740)));
            domainBossBar.setColor(BossEvent.BossBarColor.YELLOW);
            domainBossBar.setProgress(1.0f);
        } else if (!gateSealed) {
            float sec = graceTicksLeft / 20.0f;
            domainBossBar.setName(Component.literal(String.format(
                    "⚠ DANGER: STYGIAN DOMAIN — Exit Gate seals in %.1fs! (" + GOAL_BOSSES + " Bosses · Max " + MAX_CONCURRENT_BOSSES + " Active)", Math.max(0f, sec)))
                    .withStyle(s -> s.withColor(0xFF7755)));
            domainBossBar.setColor(BossEvent.BossBarColor.RED);
            domainBossBar.setProgress(Math.max(0f, Math.min(1f, graceTicksLeft / (float) GRACE_TIMER_TICKS)));
        } else {
            updateBossBarTitle();
            domainBossBar.setColor(BossEvent.BossBarColor.RED);
            domainBossBar.setProgress(Math.min(1.0f, kills / (float) GOAL_BOSSES));
        }
    }

    private static int scanLiveArenaBosses(ServerLevel arena) {
        int found = 0;
        for (UUID encId : LocalLegendManager.getActiveEncounterIdsInDimension(arena)) {
            ACTIVE_LEGEND_ENCOUNTERS.add(encId);
            found++;
        }
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        for (Entity e : arena.getEntities((Entity) null, box, ent -> ent instanceof LivingEntity le && le.isAlive())) {
            UUID encId = LocalLegendManager.getEncounterIdForMob(e);
            if (encId != null) {
                ACTIVE_LEGEND_ENCOUNTERS.add(encId);
                found++;
            } else if (e.entityTags().contains(STYGIAN_BOSS_TAG)) {
                ACTIVE_MODDED_BOSSES.add(e.getUUID());
                found++;
            }
        }
        return found;
    }

    /**
     * Auto-recovers an already-in-progress Stygian Domain boss rush loaded from an older save created
     * before full NBT persistence was added (detecting live Local Legends / modded bosses or a sealed exit gate).
     */
    private static void tryRecoverLegacyActiveRun(ServerLevel arena, List<ServerPlayer> insidePlayers) {
        if (runActive || arena == null || insidePlayers == null || insidePlayers.isEmpty()) return;
        int found = scanLiveArenaBosses(arena);
        boolean gateBlockSealed = arena.getBlockState(new BlockPos(0, ARENA_FLOOR_Y, (int) RETURN_GATE_Z)).is(Blocks.TINTED_GLASS);
        if (found <= 0 && !gateBlockSealed) return;

        arenaBuilt = true;
        runActive = true;
        gateSealed = true;
        runCompleted = false;
        graceTicksLeft = 0;
        emptyArenaTicks = 0;
        rehydrateGraceTicks = 40;
        totalSpawned = Math.max(totalSpawned, kills + getActiveBossCount());
        if (returnDim == null) {
            returnDim = Level.OVERWORLD;
            returnPos = computeSafeOverworldReturnPos(arena.getServer());
        }
        ensureBossBarSynced(insidePlayers);
        persistState(arena.getServer());
        SandstormAndRimegrassManager.syncWorldZones(arena);
        for (ServerPlayer sp : insidePlayers) {
            sp.sendSystemMessage(Component.literal("✦ Resumed active Stygian Domain Boss Rush ("
                    + kills + " / " + GOAL_BOSSES + " defeated)!").withStyle(s -> s.withColor(0xFF8855)));
        }
    }

    private static Vec3 computeSafeOverworldReturnPos(MinecraftServer server) {
        if (server == null) return new Vec3(0.0, 80.0, 0.0);
        if (!OPEN_OVERWORLD_GATES.isEmpty()) {
            OpenGate g = OPEN_OVERWORLD_GATES.get(OPEN_OVERWORLD_GATES.size() - 1);
            return new Vec3(g.x, g.y + 0.2, g.z + 2.5);
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) return new Vec3(0.0, 80.0, 0.0);
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        if (y <= overworld.getMinY() + 2) y = 80;
        return new Vec3(0.5, y + 0.5, 0.5);
    }

    /**
     * Pure eligibility check for third-party modded Bosses inside the Stygian Domain:
     * matches non-vanilla, non-GenshinCraft summonable hostile/boss entities whose registry path
     * identifies a boss (excluding projectiles, parts, dummies, minions & effects).
     */
    public static boolean isEligibleModdedStygianBoss(Identifier id, MobCategory category, boolean canSummon,
                                                      float width, float height) {
        if (id == null || !canSummon) return false;
        if (category != MobCategory.MONSTER && category != MobCategory.MISC && category != MobCategory.CREATURE) return false;
        String ns = id.getNamespace();
        if ("minecraft".equals(ns) || GenshinCraftMod.MOD_ID.equals(ns)) return false;
        if (width <= 0.2f || width > 10.0f || height <= 0.2f || height > 12.0f) return false;
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String bad : MODDED_BOSS_EXCLUDE_TOKENS) {
            if (path.contains(bad)) return false;
        }
        for (String good : MODDED_BOSS_INCLUDE_TOKENS) {
            if (path.contains(good)) return true;
        }
        return false;
    }

    private static List<EntityType<?>> resolveModdedBossPool() {
        if (cachedModdedBossPool != null) return cachedModdedBossPool;
        List<EntityType<?>> found = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (isEligibleModdedStygianBoss(id, type.getCategory(), type.canSummon(), type.getWidth(), type.getHeight())) {
                found.add(type);
            }
        }
        cachedModdedBossPool = found;
        return cachedModdedBossPool;
    }

    /** Spawns a rare 2-block-tall see-through Stygian Gate near {@code player} in the Overworld. */
    public static OpenGate spawnGateNear(ServerLevel overworld, ServerPlayer player, boolean ignoreCooldown) {
        if (overworld == null || player == null) return null;
        ensureStateLoaded(overworld.getServer());
        GenshinWorldData worldData = GenshinAttachments.getWorldData(overworld.getServer());
        long dayTime = overworld.getOverworldClockTime();
        if (!ignoreCooldown && !worldData.isStygianDomainOffCooldown(dayTime)) {
            return null;
        }
        if (OPEN_OVERWORLD_GATES.size() >= 4) {
            OPEN_OVERWORLD_GATES.remove(0);
        }

        Vec3 look = player.getLookAngle();
        double dist = ignoreCooldown ? 6.0 : (18.0 + RNG.nextDouble() * 16.0);
        double ang = ignoreCooldown ? Math.atan2(look.z, look.x) : (RNG.nextDouble() * Math.PI * 2.0);
        int gx = (int) Math.round(player.getX() + Math.cos(ang) * dist);
        int gz = (int) Math.round(player.getZ() + Math.sin(ang) * dist);
        int gy = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
        if (gy <= overworld.getMinY() + 2 || gy >= overworld.getMaxY() - 6) {
            gy = (int) Math.floor(player.getY());
        }
        float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - (gz + 0.5), player.getX() - (gx + 0.5))) - 90.0f;
        OpenGate gate = new OpenGate(UUID.randomUUID(), gx + 0.5, gy, gz + 0.5, yaw, overworld.getGameTime(), ignoreCooldown);
        OPEN_OVERWORLD_GATES.add(gate);
        persistState(overworld.getServer());

        for (ServerPlayer sp : overworld.players()) {
            if (sp.distanceToSqr(gate.x, gate.y, gate.z) <= 96.0 * 96.0 || sp == player) {
                sp.sendSystemMessage(Component.literal("✦ A rare STYGIAN DOMAIN Gate has opened nearby at ["
                        + gx + ", " + gy + ", " + gz + "]! (" + GOAL_BOSSES + " Local Legends / Modded Bosses · Max " + MAX_CONCURRENT_BOSSES + " Active · Rewards: 1× Abyss Core · Random Bundles)")
                        .withStyle(s -> s.withColor(0xFF6644)));
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(overworld);
        return gate;
    }

    /** Main server tick: manages rare Overworld Stygian gate spawns, seamless entry/exit, 10s grace timer, and max-4 Boss Rush! */
    public static void tick(MinecraftServer server) {
        if (server == null) return;
        ensureStateLoaded(server);
        ServerLevel overworld = server.overworld();
        ServerLevel arena = server.getLevel(STYGIAN_DOMAIN_KEY);
        long time = overworld.getGameTime();
        long dayTime = overworld.getOverworldClockTime();
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);

        // 1. Global 3-night cooldown
        if (!worldData.isStygianDomainOffCooldown(dayTime)) {
            if (OPEN_OVERWORLD_GATES.removeIf(g -> !g.forced)) {
                persistState(server);
                SandstormAndRimegrassManager.syncWorldZones(overworld);
            }
        } else {
            boolean changedGates = false;
            for (int i = 0; i < OPEN_OVERWORLD_GATES.size(); i++) {
                OpenGate g = OPEN_OVERWORLD_GATES.get(i);
                if (g.spawnedTick > time) {
                    OPEN_OVERWORLD_GATES.set(i, new OpenGate(g.id, g.x, g.y, g.z, g.yawDeg, time, g.forced));
                    changedGates = true;
                }
            }
            if (!runActive && OPEN_OVERWORLD_GATES.removeIf(g -> !g.forced && (time - g.spawnedTick) > GATE_EXPIRE_TICKS)) {
                changedGates = true;
            }
            if (changedGates) {
                persistState(server);
                SandstormAndRimegrassManager.syncWorldZones(overworld);
            }

            // Exact same rare natural Overworld spawn rate as Abyssal Domain (~0.6% every 200 ticks!)
            if (time % 200 == 160 && OPEN_OVERWORLD_GATES.isEmpty() && !runActive) {
                for (ServerPlayer sp : overworld.players()) {
                    if (sp.isSpectator()) continue;
                    if (RNG.nextDouble() < 0.006) {
                        spawnGateNear(overworld, sp, false);
                        break;
                    }
                }
            }
        }

        // 2. Check Overworld players stepping into a 2-block-tall Stygian Gate -> seamless enter!
        if (arena != null && !OPEN_OVERWORLD_GATES.isEmpty()) {
            for (OpenGate g : OPEN_OVERWORLD_GATES) {
                if (time % 6 == 0) {
                    overworld.sendParticles(new DustParticleOptions(0xFF4838, 1.35f),
                            g.x, g.y + 1.0, g.z, 3, 0.45, 0.75, 0.45, 0.02);
                }
                for (ServerPlayer sp : new ArrayList<>(overworld.players())) {
                    if (sp.isSpectator() || isOnTeleportCooldown(sp.getUUID(), time)) continue;
                    double dx = sp.getX() - g.x;
                    double dz = sp.getZ() - g.z;
                    double dy = sp.getY() - g.y;
                    if (dx * dx + dz * dz <= 1.05 * 1.05 && dy >= -0.8 && dy <= 2.1) {
                        enterArena(server, sp, arena, g, time);
                        break;
                    }
                }
            }
        }

        // 3. Tick active Stygian Domain dimension
        if (arena == null) return;
        List<ServerPlayer> insidePlayers = new ArrayList<>(arena.players());
        int totalOnlinePlayers = server.getPlayerList().getPlayerCount();

        if (!insidePlayers.isEmpty() && time % 6 == 0) {
            int pCol = gateSealed ? 0xFF2838 : 0xFF9640;
            arena.sendParticles(new DustParticleOptions(pCol, 1.4f),
                    RETURN_GATE_X, RETURN_GATE_Y + 1.0, RETURN_GATE_Z, 4, 0.6, 0.85, 0.35, 0.02);
        }

        // Recover an active run from older pre-persistence saves if players are in an arena with live bosses or sealed gate
        if (!runActive && !insidePlayers.isEmpty() && time % 10 == 0) {
            tryRecoverLegacyActiveRun(arena, insidePlayers);
        }

        // Pause cleanly when nobody is online (disconnect / shutdown / startup); ONLY abort when online players left/died!
        if (runActive && insidePlayers.isEmpty()) {
            if (totalOnlinePlayers <= 0) {
                return;
            }
            emptyArenaTicks++;
            if (AbyssalDomainManager.shouldAbortActiveRun(runActive, 0, totalOnlinePlayers, emptyArenaTicks)) {
                abortAndResetArena(arena);
                persistState(server);
            }
            return;
        }
        emptyArenaTicks = 0;

        // Always keep Boss Bar synced to ALL players inside the arena (grace timer, sealed gauntlet, AND victory!)
        if (runActive && !insidePlayers.isEmpty()) {
            ensureBossBarSynced(insidePlayers);
        }

        if (!gateSealed) {
            for (ServerPlayer sp : insidePlayers) {
                if (isOnTeleportCooldown(sp.getUUID(), time)) continue;
                double dx = sp.getX() - RETURN_GATE_X;
                double dz = sp.getZ() - RETURN_GATE_Z;
                double dy = sp.getY() - RETURN_GATE_Y;
                if (dx * dx + dz * dz <= 1.45 * 1.45 && dy >= -1.0 && dy <= 2.5) {
                    exitArena(server, sp, arena, time);
                }
            }
        }

        if (runActive && !runCompleted) {
            ServerPlayer mainPlayer = insidePlayers.isEmpty() ? null : insidePlayers.get(0);
            if (mainPlayer == null) return;

            if (!gateSealed) {
                graceTicksLeft--;
                updateBossBarAppearance();
                if (graceTicksLeft == 100 || graceTicksLeft == 60 || graceTicksLeft == 40 || graceTicksLeft == 20) {
                    arena.playSound(null, mainPlayer.getX(), mainPlayer.getY(), mainPlayer.getZ(),
                            SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.HOSTILE, 0.9f, 0.78f);
                }
                if (graceTicksLeft <= 0) {
                    sealGateAndStartGauntlet(arena, insidePlayers);
                }
            } else {
                if (rehydrateGraceTicks > 0) {
                    rehydrateGraceTicks--;
                    if (rehydrateGraceTicks % 5 == 0) {
                        scanLiveArenaBosses(arena);
                    }
                } else if (time % 20 == 0) {
                    scanLiveArenaBosses(arena);
                    ACTIVE_LEGEND_ENCOUNTERS.removeIf(encId -> !LocalLegendManager.hasActiveEncounter(encId));
                    Iterator<UUID> it = ACTIVE_MODDED_BOSSES.iterator();
                    while (it.hasNext()) {
                        Entity e = arena.getEntity(it.next());
                        if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                            it.remove();
                        }
                    }
                    totalSpawned = Math.min(GOAL_BOSSES, kills + getActiveBossCount());
                    topUpArenaBosses(arena, mainPlayer);
                    updateBossBarAppearance();
                }
            }
            if (time % 20 == 0) {
                persistState(server);
            }
        }
    }

    private static void enterArena(MinecraftServer server, ServerPlayer player, ServerLevel arena, OpenGate gate, long time) {
        ensureArenaBuilt(arena);
        TELEPORT_COOLDOWN.put(player.getUUID(), time + 40L);

        if (!runActive) {
            returnDim = player.level().dimension();
            double backRad = Math.toRadians(gate.yawDeg);
            returnPos = new Vec3(gate.x + Math.sin(backRad) * 2.5, gate.y + 0.2, gate.z - Math.cos(backRad) * 2.5);
            returnYaw = gate.yawDeg;

            clearAllMobsInArena(arena);
            runActive = true;
            gateSealed = false;
            runCompleted = false;
            graceTicksLeft = GRACE_TIMER_TICKS;
            kills = 0;
            totalSpawned = 0;
            ACTIVE_LEGEND_ENCOUNTERS.clear();
            ACTIVE_MODDED_BOSSES.clear();
            RECENT_LEGENDS.clear();

            if (domainBossBar != null) domainBossBar.removeAllPlayers();
            domainBossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("⚠ DANGER: STYGIAN DOMAIN — Exit Gate seals in 10.0s!").withStyle(s -> s.withColor(0xFF7755)),
                    BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.PROGRESS
            );
            setArenaReturnGateSeal(arena, false);
            emptyArenaTicks = 0;
            rehydrateGraceTicks = 0;
            persistState(server);
        }

        Vec3 entryPos = new Vec3(0.0, ARENA_FLOOR_Y + 0.1, -26.5);
        TeleportTransition transition = new TeleportTransition(
                arena, entryPos, player.getDeltaMovement(), 0.0f, player.getXRot(), TeleportTransition.DO_NOTHING);
        ServerPlayer moved = player.teleport(transition);
        if (moved != null) {
            com.genshincraft.archive.ArchiveCatalog.recordBossDiscovery(moved, "stygian_domain");
            if (domainBossBar != null) domainBossBar.addPlayer(moved);
            arena.playSound(null, entryPos.x, entryPos.y + 1.0, entryPos.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 0.65f);
            moved.sendSystemMessage(Component.literal("⚠ ENTERED STYGIAN DOMAIN! Boss Rush: " + GOAL_BOSSES + " Random Local Legends / Modded Bosses (Max " + MAX_CONCURRENT_BOSSES + " Active at once!).")
                    .withStyle(s -> s.withColor(0xFF5544)));
            moved.sendSystemMessage(Component.literal("  ✦ You have 10 SECONDS to walk back through the gate behind you — after 10s it SEALS until all " + GOAL_BOSSES + " Bosses fall! Rewards: 1× Abyss Core + Random Bundles + Boss Loot.")
                    .withStyle(s -> s.withColor(0xFFD966)));
            SandstormAndRimegrassManager.syncWorldZones(arena);
        }
    }

    public static void exitArena(MinecraftServer server, ServerPlayer player, ServerLevel arena, long time) {
        if (player == null) return;
        TELEPORT_COOLDOWN.put(player.getUUID(), time + 40L);
        if (domainBossBar != null) domainBossBar.removePlayer(player);

        ServerLevel targetWorld = returnDim != null ? server.getLevel(returnDim) : null;
        if (targetWorld == null) targetWorld = server.overworld();
        TeleportTransition transition = new TeleportTransition(
                targetWorld, returnPos, Vec3.ZERO, returnYaw, player.getXRot(), TeleportTransition.DO_NOTHING);
        ServerPlayer moved = player.teleport(transition);
        if (moved != null) {
            targetWorld.playSound(null, returnPos.x, returnPos.y + 1.0, returnPos.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.15f);
            if (!runCompleted) {
                moved.sendSystemMessage(Component.literal("✦ You left the Stygian Domain before the gate sealed.")
                        .withStyle(s -> s.withColor(0xCCCCCC)));
            }
        }
        if (arena.players().isEmpty()) {
            abortAndResetArena(arena);
            persistState(server);
        }
    }

    private static void sealGateAndStartGauntlet(ServerLevel arena, List<ServerPlayer> players) {
        gateSealed = true;
        setArenaReturnGateSeal(arena, true);
        ensureBossBarSynced(players);
        for (ServerPlayer sp : players) {
            arena.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.9f, 0.72f);
            sp.sendSystemMessage(Component.literal("✦ THE STYGIAN GATE HAS SEALED! Defeat " + GOAL_BOSSES + " Bosses (Max " + MAX_CONCURRENT_BOSSES + " Active) to unlock the exit & claim 1× Abyss Core + Random Bundles!")
                    .withStyle(s -> s.withColor(0xFF7744)));
        }
        if (!players.isEmpty()) {
            topUpArenaBosses(arena, players.get(0));
        }
        persistState(arena.getServer());
        SandstormAndRimegrassManager.syncWorldZones(arena);
    }

    /** Called by LocalLegendManager the instant a unified Local Legend encounter inside Stygian Domain is completely defeated! */
    public static void onLegendEncounterDefeated(ServerLevel world, UUID encounterId, ServerPlayer killer) {
        if (!isStygianDomain(world)) return;
        ensureStateLoaded(world.getServer());
        if (!runActive || !gateSealed || runCompleted) return;
        ACTIVE_LEGEND_ENCOUNTERS.remove(encounterId);
        recordBossDefeated(world, killer);
    }

    /** Called from ServerLivingEntityEvents.AFTER_DEATH for any non-Local-Legend modded Boss slain inside Stygian Domain! */
    public static void onMobKilled(ServerLevel world, LivingEntity deadMob, ServerPlayer killer) {
        if (!isStygianDomain(world)) return;
        ensureStateLoaded(world.getServer());
        if (!runActive || !gateSealed || runCompleted) return;
        boolean tracked = ACTIVE_MODDED_BOSSES.remove(deadMob.getUUID());
        if (!tracked && !deadMob.entityTags().contains(STYGIAN_BOSS_TAG)) return;
        recordBossDefeated(world, killer);
    }

    private static void recordBossDefeated(ServerLevel world, ServerPlayer killer) {
        kills++;
        updateBossBarAppearance();
        if (kills >= GOAL_BOSSES) {
            completeChallenge(world, killer);
            return;
        }
        // INSTANTLY spawn the next boss far away across the arena!
        ServerPlayer targetPlayer = killer != null ? killer : (world.players().isEmpty() ? null : world.players().get(0));
        if (targetPlayer != null && (kills + getActiveBossCount()) < GOAL_BOSSES && getActiveBossCount() < MAX_CONCURRENT_BOSSES) {
            spawnOneBossFarAway(world, targetPlayer);
        }
        persistState(world.getServer());
    }

    private static void updateBossBarTitle() {
        if (domainBossBar == null) return;
        int remainActive = Math.min(MAX_CONCURRENT_BOSSES, Math.max(0, GOAL_BOSSES - kills));
        domainBossBar.setName(Component.literal("⚔ STYGIAN DOMAIN: " + kills + " / " + GOAL_BOSSES
                + " Bosses Defeated (" + remainActive + " Active)")
                .withStyle(s -> s.withColor(0xFF8855)));
    }

    private static void completeChallenge(ServerLevel arena, ServerPlayer killer) {
        runCompleted = true;
        gateSealed = false;
        setArenaReturnGateSeal(arena, false);
        // Preserve ALL dropped Boss items, Local Legend loot & reward bundles on the arena floor!
        clearNonItemEntitiesInArena(arena);

        MinecraftServer server = arena.getServer();
        ServerLevel overworld = server.overworld();
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);

        worldData.setStygianDomainCooldownUntilDayTime(overworld.getOverworldClockTime() + THREE_NIGHTS_TICKS);
        OPEN_OVERWORLD_GATES.clear();
        persistState(server);
        SandstormAndRimegrassManager.syncWorldZones(overworld);
        SandstormAndRimegrassManager.syncWorldZones(arena);

        if (domainBossBar != null) {
            domainBossBar.setName(Component.literal("★ STYGIAN DOMAIN CONQUERED (" + GOAL_BOSSES + "/" + GOAL_BOSSES + ")! Exit Gate Open ★")
                    .withStyle(s -> s.withColor(0xFFD740)));
            domainBossBar.setColor(BossEvent.BossBarColor.YELLOW);
            domainBossBar.setProgress(1.0f);
        }

        List<ServerPlayer> winners = new ArrayList<>(arena.players());
        if (winners.isEmpty() && killer != null) winners.add(killer);
        for (ServerPlayer sp : winners) {
            ItemStack abyssCore = new ItemStack(ModItems.ABYSS_CORE, ABYSS_CORE_REWARD_COUNT);
            if (!sp.getInventory().add(abyssCore)) {
                arena.addFreshEntity(new ItemEntity(arena, sp.getX(), sp.getY() + 0.5, sp.getZ(), abyssCore));
            }
            for (ItemStack bundle : AbyssalDomainManager.createRandomTreasureBundles(RNG, RANDOM_BUNDLE_REWARD_COUNT)) {
                ItemEntity ie = new ItemEntity(arena, sp.getX(), sp.getY() + 0.6, sp.getZ(), bundle);
                ie.setDeltaMovement((RNG.nextDouble() - 0.5) * 0.25, 0.30, (RNG.nextDouble() - 0.5) * 0.25);
                arena.addFreshEntity(ie);
            }
            PartyManager.syncToClient(sp);
            arena.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 0.95f);
            arena.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sp.getX(), sp.getY() + 1.2, sp.getZ(), 60, 1.8, 1.6, 1.8, 0.22);
            sp.sendSystemMessage(Component.literal("★ STYGIAN DOMAIN CONQUERED (" + GOAL_BOSSES + " / " + GOAL_BOSSES + " BOSSES)!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            sp.sendSystemMessage(Component.literal("  ✦ Rewards: " + ABYSS_CORE_REWARD_COUNT + "× Abyss Core · "
                    + RANDOM_BUNDLE_REWARD_COUNT + "× Random Treasure Bundles (+ all Boss drops on the floor)! Exit at (0, 64, -30).")
                    .withStyle(s -> s.withColor(0xFF9966)));
            sp.sendSystemMessage(Component.literal("  ✦ All other Stygian Gates have closed for 3 Minecraft nights.")
                    .withStyle(s -> s.withColor(0xAAAAAA)));
        }
    }

    private static void topUpArenaBosses(ServerLevel arena, ServerPlayer player) {
        int safety = 0;
        while ((kills + getActiveBossCount()) < GOAL_BOSSES && getActiveBossCount() < MAX_CONCURRENT_BOSSES && safety++ < 8) {
            spawnOneBossFarAway(arena, player);
        }
    }

    private static void spawnOneBossFarAway(ServerLevel arena, ServerPlayer player) {
        double sx = 0.0, sz = 0.0;
        double bestDistSq = -1.0;
        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            double r = 12.0 + RNG.nextDouble() * (ARENA_RADIUS - 17.0);
            double cx = Math.cos(ang) * r;
            double cz = Math.sin(ang) * r;
            double dSq = (cx - player.getX()) * (cx - player.getX()) + (cz - player.getZ()) * (cz - player.getZ());
            if (dSq >= 18.0 * 18.0) {
                sx = cx; sz = cz; bestDistSq = dSq;
                break;
            }
            if (dSq > bestDistSq) {
                bestDistSq = dSq; sx = cx; sz = cz;
            }
        }

        // If third-party boss mods are installed, 45% chance to summon a modded Boss, 55% random Local Legend!
        List<EntityType<?>> moddedPool = resolveModdedBossPool();
        if (!moddedPool.isEmpty() && RNG.nextDouble() < 0.45) {
            if (trySpawnModdedBossAt(arena, sx, ARENA_FLOOR_Y, sz, player)) {
                totalSpawned++;
                return;
            }
        }

        // Pick a random Genshin Local Legend (avoiding immediate back-to-back repeats!)
        LocalLegendManager.LegendType[] all = LocalLegendManager.LegendType.values();
        LocalLegendManager.LegendType picked = all[RNG.nextInt(all.length)];
        for (int tries = 0; tries < 8 && RECENT_LEGENDS.contains(picked); tries++) {
            picked = all[RNG.nextInt(all.length)];
        }
        RECENT_LEGENDS.add(picked);
        if (RECENT_LEGENDS.size() > GOAL_BOSSES) RECENT_LEGENDS.remove(0);

        UUID encId = LocalLegendManager.spawnLocalLegendForStygianArena(arena, sx, ARENA_FLOOR_Y, sz, picked, player);
        if (encId != null) {
            ACTIVE_LEGEND_ENCOUNTERS.add(encId);
            totalSpawned++;
        }
    }

    private static boolean trySpawnModdedBossAt(ServerLevel arena, double sx, double sy, double sz, ServerPlayer target) {
        List<EntityType<?>> pool = resolveModdedBossPool();
        for (int tries = 0; tries < 5 && !pool.isEmpty(); tries++) {
            int idx = RNG.nextInt(pool.size());
            EntityType<?> type = pool.get(idx);
            try {
                Entity created = type.create(arena, EntitySpawnReason.EVENT);
                if (created instanceof Mob mob) {
                    mob.snapTo(sx, sy, sz, RNG.nextFloat() * 360f, 0f);
                    try {
                        mob.finalizeSpawn(arena, arena.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.EVENT, null);
                    } catch (Throwable ignored) {}
                    var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
                    if (hpAttr != null && hpAttr.getBaseValue() < 1500.0) {
                        hpAttr.setBaseValue(2500.0);
                        mob.setHealth(2500.0f);
                    }
                    var followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
                    if (followAttr != null) followAttr.setBaseValue(96.0);
                    mob.setPersistenceRequired();
                    mob.setGlowingTag(true);
                    mob.addTag(STYGIAN_BOSS_TAG);
                    mob.setTarget(target);

                    AbyssalMoonManager.beginMobPortalEmergence(arena, mob);
                    if (arena.addFreshEntity(mob)) {
                        ACTIVE_MODDED_BOSSES.add(mob.getUUID());
                        return true;
                    }
                    AbyssalMoonManager.cancelMobPortalEmergence(mob.getUUID());
                } else if (created != null) {
                    created.discard();
                }
                pool.remove(idx);
            } catch (Throwable t) {
                pool.remove(idx);
            }
        }
        return false;
    }

    /** Builds the monumental 72-block circular indestructible Stygian Arena (Polished Blackstone, Gilded Blackstone, Crying Obsidian & Shroomlight!). */
    private static void ensureArenaBuilt(ServerLevel arena) {
        if (arenaBuilt && arena.getBlockState(new BlockPos(0, ARENA_FLOOR_Y - 1, 0)).is(Blocks.GILDED_BLACKSTONE)) {
            return;
        }
        int r = ARENA_RADIUS;
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > r + 0.5) continue;

                mpos.set(dx, ARENA_FLOOR_Y - 2, dz);
                arena.setBlock(mpos, Blocks.BEDROCK.defaultBlockState(), 2);

                mpos.set(dx, ARENA_FLOOR_Y - 1, dz);
                if (dist < 4.5 || Math.abs(dist - 14.0) < 1.0 || Math.abs(dist - 26.0) < 1.0) {
                    arena.setBlock(mpos, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 2);
                } else if ((Math.abs(dx) <= 1 || Math.abs(dz) <= 1) && dist < r - 2) {
                    arena.setBlock(mpos, Blocks.RED_NETHER_BRICKS.defaultBlockState(), 2);
                } else if (((dx & 3) == 0 && (dz & 3) == 0)) {
                    arena.setBlock(mpos, Blocks.SHROOMLIGHT.defaultBlockState(), 2);
                } else {
                    arena.setBlock(mpos, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 2);
                }

                for (int dy = 0; dy <= 14; dy++) {
                    mpos.set(dx, ARENA_FLOOR_Y + dy, dz);
                    if (dist >= r - 1.2) {
                        if (dy <= 5) {
                            arena.setBlock(mpos, (dy == 5 || ((dx + dz) & 3) == 0)
                                    ? Blocks.GILDED_BLACKSTONE.defaultBlockState()
                                    : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
                        } else {
                            arena.setBlock(mpos, Blocks.BARRIER.defaultBlockState(), 2);
                        }
                    } else if (!arena.getBlockState(mpos).isAir()) {
                        arena.setBlock(mpos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }

        for (int p = 0; p < 8; p++) {
            double ang = p * (Math.PI / 4.0);
            int px = (int) Math.round(Math.cos(ang) * (r - 2.5));
            int pz = (int) Math.round(Math.sin(ang) * (r - 2.5));
            for (int dy = 0; dy <= 10; dy++) {
                arena.setBlock(new BlockPos(px, ARENA_FLOOR_Y + dy, pz),
                        dy == 10 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.GILDED_BLACKSTONE.defaultBlockState(), 2);
            }
        }

        int gz = (int) RETURN_GATE_Z;
        for (int dy = 0; dy <= 3; dy++) {
            arena.setBlock(new BlockPos(-1, ARENA_FLOOR_Y + dy, gz), Blocks.GILDED_BLACKSTONE.defaultBlockState(), 2);
            arena.setBlock(new BlockPos(1, ARENA_FLOOR_Y + dy, gz), Blocks.GILDED_BLACKSTONE.defaultBlockState(), 2);
        }
        arena.setBlock(new BlockPos(0, ARENA_FLOOR_Y + 3, gz), Blocks.SHROOMLIGHT.defaultBlockState(), 2);
        setArenaReturnGateSeal(arena, false);
        arenaBuilt = true;
    }

    private static void setArenaReturnGateSeal(ServerLevel arena, boolean sealed) {
        int gz = (int) RETURN_GATE_Z;
        var state = sealed ? Blocks.TINTED_GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState();
        arena.setBlock(new BlockPos(0, ARENA_FLOOR_Y, gz), state, 2);
        arena.setBlock(new BlockPos(0, ARENA_FLOOR_Y + 1, gz), state, 2);
        arena.setBlock(new BlockPos(0, ARENA_FLOOR_Y + 2, gz), state, 2);
    }

    private static void clearNonItemEntitiesInArena(ServerLevel arena) {
        for (UUID encId : new ArrayList<>(ACTIVE_LEGEND_ENCOUNTERS)) {
            LocalLegendManager.removeEncounterById(arena, encId);
        }
        ACTIVE_LEGEND_ENCOUNTERS.clear();
        ACTIVE_MODDED_BOSSES.clear();
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        for (Entity e : arena.getEntities((Entity) null, box, ent -> !(ent instanceof ServerPlayer) && !(ent instanceof ItemEntity))) {
            e.discard();
        }
        AbyssalMoonManager.clearEmergingMobsInDimension(arena.dimension());
    }

    private static void clearAllMobsInArena(ServerLevel arena) {
        for (UUID encId : new ArrayList<>(ACTIVE_LEGEND_ENCOUNTERS)) {
            LocalLegendManager.removeEncounterById(arena, encId);
        }
        ACTIVE_LEGEND_ENCOUNTERS.clear();
        ACTIVE_MODDED_BOSSES.clear();
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        for (Entity e : arena.getEntities((Entity) null, box, ent -> !(ent instanceof ServerPlayer))) {
            e.discard();
        }
        AbyssalMoonManager.clearEmergingMobsInDimension(arena.dimension());
    }

    private static void abortAndResetArena(ServerLevel arena) {
        clearAllMobsInArena(arena);
        if (domainBossBar != null) {
            domainBossBar.removeAllPlayers();
            domainBossBar = null;
        }
        runActive = false;
        gateSealed = false;
        runCompleted = false;
        graceTicksLeft = 0;
        kills = 0;
        totalSpawned = 0;
        emptyArenaTicks = 0;
        rehydrateGraceTicks = 0;
        if (arenaBuilt) {
            setArenaReturnGateSeal(arena, false);
        }
        persistState(arena.getServer());
    }

    private static boolean isOnTeleportCooldown(UUID uuid, long time) {
        Long until = TELEPORT_COOLDOWN.get(uuid);
        return until != null && time < until;
    }

    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        if (world == null) return;
        if (Level.OVERWORLD.equals(world.dimension())) {
            for (OpenGate g : OPEN_OVERWORLD_GATES) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_STYGIAN_GATE,
                        g.x, g.y, g.z,
                        g.yawDeg,
                        1, 1,
                        0
                ));
            }
        } else if (isStygianDomain(world)) {
            out.add(new GenshinNetworking.WorldZoneSnapshot(
                    GenshinNetworking.ZONE_STYGIAN_GATE,
                    RETURN_GATE_X, RETURN_GATE_Y, RETURN_GATE_Z,
                    0.0f,
                    gateSealed ? 0 : 1, 1,
                    gateSealed ? 2 : 1
            ));
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (server != null && stateLoaded) {
            persistState(server);
        }
        OPEN_OVERWORLD_GATES.clear();
        TELEPORT_COOLDOWN.clear();
        ACTIVE_LEGEND_ENCOUNTERS.clear();
        ACTIVE_MODDED_BOSSES.clear();
        RECENT_LEGENDS.clear();
        if (domainBossBar != null) {
            domainBossBar.removeAllPlayers();
            domainBossBar = null;
        }
        stateLoaded = false;
        emptyArenaTicks = 0;
        rehydrateGraceTicks = 0;
        runActive = false;
        gateSealed = false;
        runCompleted = false;
        graceTicksLeft = 0;
        kills = 0;
        totalSpawned = 0;
        returnDim = null;
        returnPos = new Vec3(0.0, 80.0, 0.0);
        returnYaw = 0.0f;
        arenaBuilt = false;
        cachedModdedBossPool = null;
    }
}
