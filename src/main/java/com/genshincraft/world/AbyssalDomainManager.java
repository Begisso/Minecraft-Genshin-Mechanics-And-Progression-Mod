package com.genshincraft.world;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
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
 * Rare Endgame Challenge — Abyssal Domain (Pocket Arena Dimension for 1× Sanctifying Elixir!):
 * - Small 2-block-tall see-through gate spawns rarely in the Overworld showing a live parallax vista
 *   of the expanded cosmic Abyssal Arena.
 * - Stepping through seamlessly enters the expanded circular arena (`genshincraft:abyssal_domain`).
 * - 10-second warning grace timer lets the player leave safely through the gate behind them; once 10s
 *   expires, the gate SEALS until 200 random empowered enemies are defeated!
 * - Maintains 20 concurrent arena enemies at a time (summons do NOT count toward the 20 cap or 200 kills!),
 *   instantly spawning the next enemy far away across the arena upon every kill.
 * - Each arena enemy has 10× HP and 10× DMG compared to overworld mobs!
 * - Global 3-night cooldown (72,000 day-time ticks): once one pocket dimension is finished, ALL other
 *   open gates close immediately and no new gates spawn until 3 nights later!
 * - Arena blocks cannot be destroyed, and players cannot place blocks manually (Genshin character kit
 *   constructs still work cleanly!).
 */
public final class AbyssalDomainManager {
    public static final ResourceKey<Level> ABYSSAL_DOMAIN_KEY = ResourceKey.create(
            Registries.DIMENSION, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "abyssal_domain"));

    public static final String ARENA_MOB_TAG = "genshincraft_abyss_arena_mob";
    public static final int ARENA_RADIUS = 36;
    public static final int ARENA_FLOOR_Y = 64;
    public static final int GRACE_TIMER_TICKS = 200;       // 10 seconds warning before gate seals!
    public static final int GOAL_KILLS = 200;              // 200 random enemies to defeat!
    public static final int MAX_CONCURRENT_MOBS = 20;      // Exactly 20 active at once (summons excluded!)
    public static final double MOB_STAT_MULTIPLIER = 10.0; // 10x HP & 10x DMG!
    public static final long THREE_NIGHTS_TICKS = 72_000L; // 3 full Minecraft day/night cycles (3 * 24,000)!
    public static final int ELIXIR_REWARD_COUNT = 3;       // 3x Sanctifying Elixirs!
    public static final int ABYSS_CORE_REWARD_COUNT = 1;   // Exactly 1x Abyss Core!
    public static final int RANDOM_BUNDLE_REWARD_COUNT = 6; // Bunch of 6 loot-filled random Bundles!
    public static final long GATE_EXPIRE_TICKS = 24_000L;   // 1 full Minecraft day before untouched natural gate closes
    public static final int EMPTY_ARENA_ABORT_TICKS = 40;   // 2s grace when players are online outside the arena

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

    // Active pocket dimension challenge state (persisted in GenshinWorldData across save/reload!)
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
    private static UUID challengerUuid = null;
    private static ResourceKey<Level> returnDim = null;
    private static Vec3 returnPos = new Vec3(0.0, 80.0, 0.0);
    private static float returnYaw = 0.0f;
    private static final Set<UUID> ACTIVE_ARENA_MOBS = ConcurrentHashMap.newKeySet();
    private static ServerBossEvent domainBossBar = null;
    private static List<EntityType<?>> cachedModdedHostilePool = null;

    private static final List<String> MODDED_MOB_EXCLUDED_TOKENS = List.of(
            "boss", "dragon", "wither", "warden", "dummy", "projectile", "summon",
            "part", "hitbox", "mount", "npc", "trader", "villager", "effect",
            "marker", "display", "spawner", "minecart", "boat", "egg", "orb",
            "arrow", "fireball", "laser", "beam", "falling_block"
    );

    private AbyssalDomainManager() {}

    public static boolean isAbyssalDomain(Level level) {
        return level != null && ABYSSAL_DOMAIN_KEY.equals(level.dimension());
    }

    /** True if {@code level} is ANY pocket arena endgame dimension (Abyssal Domain OR Stygian Domain). */
    public static boolean isPocketArenaDimension(Level level) {
        return isAbyssalDomain(level) || StygianDomainManager.isStygianDomain(level);
    }

    /**
     * Generates a bunch of colorful vanilla Bundles filled with random progression & treasure items
     * (shared reward helper for both Abyssal Domain and Stygian Domain!).
     */
    public static List<ItemStack> createRandomTreasureBundles(Random rng, int bundleCount) {
        List<ItemStack> bundles = new ArrayList<>();
        List<Item> dyed = Items.DYED_BUNDLE.asList();
        Item[] treasurePool = {
                Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT, Items.IRON_INGOT, Items.COPPER_INGOT,
                Items.LAPIS_LAZULI, Items.REDSTONE, Items.GLOWSTONE_DUST, Items.AMETHYST_SHARD, Items.QUARTZ,
                Items.BLAZE_ROD, Items.ENDER_PEARL, Items.BREEZE_ROD, Items.PHANTOM_MEMBRANE, Items.GHAST_TEAR,
                Items.COPPER_NUGGET, Items.GOLD_NUGGET, Items.SLIME_BALL, Items.BONE, Items.GUNPOWDER,
                Items.GOLDEN_APPLE, Items.EXPERIENCE_BOTTLE, Items.NETHERITE_SCRAP, Items.PRISMARINE_CRYSTALS
        };
        int[] maxCounts = {
                4, 8, 12, 16, 16,
                16, 20, 16, 12, 20,
                6, 6, 6, 6, 4,
                24, 16, 12, 16, 16,
                2, 12, 2, 12
        };

        for (int b = 0; b < bundleCount; b++) {
            Item bundleItem = (!dyed.isEmpty() && rng.nextDouble() < 0.85)
                    ? dyed.get(rng.nextInt(dyed.size()))
                    : Items.BUNDLE;
            ItemStack bundle = new ItemStack(bundleItem, 1);

            List<ItemStackTemplate> contents = new ArrayList<>();
            int usedWeight = 0; // Total weight <= 64 (standard stackable items weigh 1 per item)
            int distinctItems = 3 + rng.nextInt(3); // 3..5 varied item stacks per bundle!
            for (int k = 0; k < distinctItems && usedWeight < 56; k++) {
                int idx = rng.nextInt(treasurePool.length);
                Item pick = treasurePool[idx];
                int maxStack = Math.min(maxCounts[idx], pick.getDefaultMaxStackSize());
                int unitWeight = Math.max(1, 64 / Math.max(1, pick.getDefaultMaxStackSize()));
                int maxFit = (60 - usedWeight) / unitWeight;
                if (maxFit <= 0) continue;
                int amt = 1 + rng.nextInt(Math.max(1, Math.min(maxStack, maxFit)));
                contents.add(new ItemStackTemplate(pick, amt));
                usedWeight += amt * unitWeight;
            }
            if (!contents.isEmpty()) {
                bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(contents));
            }
            bundles.add(bundle);
        }
        return bundles;
    }

    public static boolean isArenaMob(LivingEntity entity) {
        return entity != null && (ACTIVE_ARENA_MOBS.contains(entity.getUUID()) || entity.entityTags().contains(ARENA_MOB_TAG));
    }

    public static boolean isChallengeActive() {
        return runActive;
    }

    public static int getCurrentKills() {
        return kills;
    }

    /** Adjusts the active Abyssal Domain kill count (helpful for restoring progress from pre-persistence saves). */
    public static boolean setCurrentKills(ServerLevel arena, ServerPlayer player, int newKills) {
        if (!isAbyssalDomain(arena)) return false;
        ensureStateLoaded(arena.getServer());
        if (!runActive) {
            tryRecoverLegacyActiveRun(arena, arena.players());
        }
        if (!runActive) return false;
        int clamped = Math.max(0, Math.min(GOAL_KILLS, newKills));
        kills = clamped;
        scanLiveArenaMobs(arena);
        totalSpawned = Math.min(GOAL_KILLS, kills + ACTIVE_ARENA_MOBS.size());
        ensureBossBarSynced(arena.players());
        if (kills >= GOAL_KILLS && !runCompleted) {
            completeChallenge(arena, player);
        } else {
            persistState(arena.getServer());
        }
        return true;
    }

    public static List<OpenGate> getOpenOverworldGates() {
        return List.copyOf(OPEN_OVERWORLD_GATES);
    }

    /**
     * Pure disconnect/reload safety helper: an active pocket-dimension run MUST NEVER abort when
     * no players are online (singleplayer quit, server shutdown, or world startup before join!).
     * It only aborts after {@link #EMPTY_ARENA_ABORT_TICKS} ticks when players are online outside the arena.
     */
    public static boolean shouldAbortActiveRun(boolean active, int playersInsideArena, int totalOnlinePlayers, int emptyTicks) {
        return active && playersInsideArena <= 0 && totalOnlinePlayers > 0 && emptyTicks >= EMPTY_ARENA_ABORT_TICKS;
    }

    /** Serializes all open Overworld Abyssal Gates and active arena challenge progress to NBT. */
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
        if (challengerUuid != null) nbt.putString("challenger", challengerUuid.toString());
        if (returnDim != null) nbt.putString("returnDim", returnDim.identifier().toString());
        nbt.putDouble("returnX", returnPos.x);
        nbt.putDouble("returnY", returnPos.y);
        nbt.putDouble("returnZ", returnPos.z);
        nbt.putFloat("returnYaw", returnYaw);

        ListTag mobList = new ListTag();
        for (UUID mobId : ACTIVE_ARENA_MOBS) {
            mobList.add(StringTag.valueOf(mobId.toString()));
        }
        nbt.put("activeMobs", mobList);
        return nbt;
    }

    /** Restores open Overworld Abyssal Gates and active arena challenge state from persisted NBT. */
    public static void loadStateFromNbt(CompoundTag nbt) {
        OPEN_OVERWORLD_GATES.clear();
        ACTIVE_ARENA_MOBS.clear();
        emptyArenaTicks = 0;
        if (nbt == null || nbt.isEmpty()) {
            arenaBuilt = false;
            runActive = false;
            gateSealed = false;
            runCompleted = false;
            graceTicksLeft = 0;
            kills = 0;
            totalSpawned = 0;
            challengerUuid = null;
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

        String chStr = nbt.getStringOr("challenger", "");
        challengerUuid = null;
        if (!chStr.isEmpty()) {
            try { challengerUuid = UUID.fromString(chStr); } catch (Exception ignored) {}
        }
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

        ListTag mobList = nbt.getListOrEmpty("activeMobs");
        for (int i = 0; i < mobList.size(); i++) {
            String raw = mobList.getStringOr(i, "");
            if (!raw.isEmpty()) {
                try { ACTIVE_ARENA_MOBS.add(UUID.fromString(raw)); } catch (Exception ignored) {}
            }
        }
        rehydrateGraceTicks = runActive ? 40 : 0;
    }

    private static void ensureStateLoaded(MinecraftServer server) {
        if (stateLoaded || server == null) return;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        loadStateFromNbt(worldData.getAbyssalDomainState());
        stateLoaded = true;
        if (runActive) {
            ServerLevel arena = server.getLevel(ABYSSAL_DOMAIN_KEY);
            ensureBossBarSynced(arena != null ? arena.players() : List.of());
        }
    }

    private static void persistState(MinecraftServer server) {
        if (server == null || !stateLoaded) return;
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        worldData.setAbyssalDomainState(saveStateToNbt());
        GenshinAttachments.markWorldDataDirty(server);
    }

    public static void onServerStarted(MinecraftServer server) {
        ensureStateLoaded(server);
    }

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) return;
        ensureStateLoaded(server);
        if (isAbyssalDomain(player.level())) {
            ServerLevel arena = player.level();
            emptyArenaTicks = 0;
            rehydrateGraceTicks = Math.max(rehydrateGraceTicks, 40);
            if (!runActive) {
                tryRecoverLegacyActiveRun(arena, List.of(player));
            }
            if (runActive) {
                scanLiveArenaMobs(arena);
                ensureBossBarSynced(arena.players());
                if (domainBossBar != null) domainBossBar.addPlayer(player);
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(player.level());
    }

    public static void onEntityLoaded(ServerLevel world, Entity entity) {
        if (!isAbyssalDomain(world) || !(entity instanceof LivingEntity le) || !le.isAlive()) return;
        if (!le.entityTags().contains(ARENA_MOB_TAG)) return;
        ensureStateLoaded(world.getServer());
        if (runActive && gateSealed && !runCompleted) {
            ACTIVE_ARENA_MOBS.add(le.getUUID());
        }
    }

    private static void ensureBossBarSynced(List<ServerPlayer> insidePlayers) {
        if (!runActive) return;
        if (domainBossBar == null) {
            domainBossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("⚔ ABYSSAL DOMAIN"),
                    BossEvent.BossBarColor.PURPLE,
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
            domainBossBar.setName(Component.literal("★ ABYSSAL DOMAIN CONQUERED (" + GOAL_KILLS + "/" + GOAL_KILLS + ")! Exit Gate Open ★")
                    .withStyle(s -> s.withColor(0xFFD740)));
            domainBossBar.setColor(BossEvent.BossBarColor.YELLOW);
            domainBossBar.setProgress(1.0f);
        } else if (!gateSealed) {
            float sec = graceTicksLeft / 20.0f;
            domainBossBar.setName(Component.literal(String.format(
                    "⚠ DANGER: ABYSSAL DOMAIN — Exit Gate seals in %.1fs! (200 Mobs · 10× HP/DMG)", Math.max(0f, sec)))
                    .withStyle(s -> s.withColor(0xFF7755)));
            domainBossBar.setColor(BossEvent.BossBarColor.RED);
            domainBossBar.setProgress(Math.max(0f, Math.min(1f, graceTicksLeft / (float) GRACE_TIMER_TICKS)));
        } else {
            int remainActive = Math.min(MAX_CONCURRENT_MOBS, Math.max(0, GOAL_KILLS - kills));
            domainBossBar.setName(Component.literal("⚔ ABYSSAL DOMAIN: " + kills + " / " + GOAL_KILLS
                    + " Enemies Defeated (" + remainActive + " Active)")
                    .withStyle(s -> s.withColor(0xCC88FF)));
            domainBossBar.setColor(BossEvent.BossBarColor.PURPLE);
            domainBossBar.setProgress(Math.min(1.0f, kills / (float) GOAL_KILLS));
        }
    }

    private static int scanLiveArenaMobs(ServerLevel arena) {
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        int found = 0;
        for (Entity e : arena.getEntities((Entity) null, box,
                ent -> ent instanceof LivingEntity le && le.isAlive() && le.entityTags().contains(ARENA_MOB_TAG))) {
            ACTIVE_ARENA_MOBS.add(e.getUUID());
            found++;
        }
        return found;
    }

    /**
     * Auto-recovers an already-in-progress Abyssal Domain challenge loaded from an older save created
     * before full NBT persistence was added (detecting live tagged arena mobs or a sealed exit gate).
     */
    private static void tryRecoverLegacyActiveRun(ServerLevel arena, List<ServerPlayer> insidePlayers) {
        if (runActive || arena == null || insidePlayers == null || insidePlayers.isEmpty()) return;
        int found = scanLiveArenaMobs(arena);
        boolean gateBlockSealed = arena.getBlockState(new BlockPos(0, ARENA_FLOOR_Y, (int) RETURN_GATE_Z)).is(Blocks.TINTED_GLASS);
        if (found <= 0 && !gateBlockSealed) return;

        arenaBuilt = true;
        runActive = true;
        gateSealed = true;
        runCompleted = false;
        graceTicksLeft = 0;
        emptyArenaTicks = 0;
        rehydrateGraceTicks = 40;
        totalSpawned = Math.max(totalSpawned, kills + ACTIVE_ARENA_MOBS.size());
        if (returnDim == null) {
            returnDim = Level.OVERWORLD;
            returnPos = computeSafeOverworldReturnPos(arena.getServer());
        }
        ensureBossBarSynced(insidePlayers);
        persistState(arena.getServer());
        SandstormAndRimegrassManager.syncWorldZones(arena);
        for (ServerPlayer sp : insidePlayers) {
            sp.sendSystemMessage(Component.literal("✦ Resumed active Abyssal Domain challenge ("
                    + kills + " / " + GOAL_KILLS + " defeated)!").withStyle(s -> s.withColor(0xCC88FF)));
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

    /** Spawns a rare 2-block-tall see-through Abyssal Gate near {@code player} in the Overworld. */
    public static OpenGate spawnGateNear(ServerLevel overworld, ServerPlayer player, boolean ignoreCooldown) {
        if (overworld == null || player == null) return null;
        ensureStateLoaded(overworld.getServer());
        GenshinWorldData worldData = GenshinAttachments.getWorldData(overworld.getServer());
        long dayTime = overworld.getOverworldClockTime();
        if (!ignoreCooldown && !worldData.isAbyssalDomainOffCooldown(dayTime)) {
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
                sp.sendSystemMessage(Component.literal("✦ A rare Abyssal Domain Gate has opened nearby at ["
                        + gx + ", " + gy + ", " + gz + "]! (Rewards: 3× Sanctifying Elixirs · 1× Abyss Core · Random Bundles)")
                        .withStyle(s -> s.withColor(0xC878FF)));
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(overworld);
        return gate;
    }

    /** Main server tick: manages rare Overworld gate spawns, seamless entry/exit, 10s grace timer, and 20-mob spawning! */
    public static void tick(MinecraftServer server) {
        if (server == null) return;
        ensureStateLoaded(server);
        ServerLevel overworld = server.overworld();
        ServerLevel arena = server.getLevel(ABYSSAL_DOMAIN_KEY);
        long time = overworld.getGameTime();
        long dayTime = overworld.getOverworldClockTime();
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);

        // 1. If global 3-night cooldown is active, close natural Overworld gates (forced command gates stay until beaten!)
        if (!worldData.isAbyssalDomainOffCooldown(dayTime)) {
            if (OPEN_OVERWORLD_GATES.removeIf(g -> !g.forced)) {
                persistState(server);
                SandstormAndRimegrassManager.syncWorldZones(overworld);
            }
        } else {
            // Rebase gate spawn tick if world gameTime ever rolled back, and expire untouched natural gates after 1 Minecraft day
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

            // Rare natural Overworld spawn (~0.6% every 200 ticks when off cooldown & no open gate nearby)
            if (time % 200 == 60 && OPEN_OVERWORLD_GATES.isEmpty() && !runActive) {
                for (ServerPlayer sp : overworld.players()) {
                    if (sp.isSpectator()) continue;
                    if (RNG.nextDouble() < 0.006) {
                        spawnGateNear(overworld, sp, false);
                        break;
                    }
                }
            }
        }

        // 2. Check Overworld players stepping into a 2-block-tall Abyssal Gate -> seamless enter!
        if (arena != null && !OPEN_OVERWORLD_GATES.isEmpty()) {
            for (OpenGate g : OPEN_OVERWORLD_GATES) {
                if (time % 6 == 0) {
                    overworld.sendParticles(new DustParticleOptions(0xA448FF, 1.3f),
                            g.x, g.y + 1.0, g.z, 3, 0.45, 0.75, 0.45, 0.02);
                }
                for (ServerPlayer sp : new ArrayList<>(overworld.players())) {
                    if (sp.isSpectator()) continue;
                    if (isOnTeleportCooldown(sp.getUUID(), time)) continue;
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

        // 3. Tick active Abyssal Domain dimension
        if (arena == null) return;
        List<ServerPlayer> insidePlayers = new ArrayList<>(arena.players());
        int totalOnlinePlayers = server.getPlayerList().getPlayerCount();

        // Ambient exit gate particles inside the arena
        if (!insidePlayers.isEmpty() && time % 6 == 0) {
            int pCol = gateSealed ? 0xFF3858 : 0xA858FF;
            arena.sendParticles(new DustParticleOptions(pCol, 1.4f),
                    RETURN_GATE_X, RETURN_GATE_Y + 1.0, RETURN_GATE_Z, 4, 0.6, 0.85, 0.35, 0.02);
        }

        // Recover an active run from older pre-persistence saves if players are in an arena with live mobs or sealed gate
        if (!runActive && !insidePlayers.isEmpty() && time % 10 == 0) {
            tryRecoverLegacyActiveRun(arena, insidePlayers);
        }

        // Pause cleanly when nobody is online (disconnect / shutdown / startup); ONLY abort when online players left/died!
        if (runActive && insidePlayers.isEmpty()) {
            if (totalOnlinePlayers <= 0) {
                return;
            }
            emptyArenaTicks++;
            if (shouldAbortActiveRun(runActive, 0, totalOnlinePlayers, emptyArenaTicks)) {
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

        // Check stepping back through the OPEN return gate (during 10s grace timer OR after 200 kills victory!)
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

        // Tick active challenge (10s grace timer -> sealed 200-enemy gauntlet!)
        if (runActive && !runCompleted) {
            ServerPlayer mainPlayer = insidePlayers.isEmpty() ? null : insidePlayers.get(0);
            if (mainPlayer == null) return;

            if (!gateSealed) {
                graceTicksLeft--;
                updateBossBarAppearance();
                if (graceTicksLeft == 100 || graceTicksLeft == 60 || graceTicksLeft == 40 || graceTicksLeft == 20) {
                    arena.playSound(null, mainPlayer.getX(), mainPlayer.getY(), mainPlayer.getZ(),
                            SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.HOSTILE, 0.9f, 0.85f);
                }
                if (graceTicksLeft <= 0) {
                    sealGateAndStartGauntlet(arena, insidePlayers);
                }
            } else {
                if (rehydrateGraceTicks > 0) {
                    rehydrateGraceTicks--;
                    if (rehydrateGraceTicks % 5 == 0) {
                        scanLiveArenaMobs(arena);
                    }
                } else if (time % 10 == 0) {
                    // Ensure all live tagged arena mobs are tracked, prune missing/dead, and top up cleanly without soft-lock!
                    scanLiveArenaMobs(arena);
                    Iterator<UUID> it = ACTIVE_ARENA_MOBS.iterator();
                    while (it.hasNext()) {
                        Entity e = arena.getEntity(it.next());
                        if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                            it.remove();
                        }
                    }
                    totalSpawned = Math.min(GOAL_KILLS, kills + ACTIVE_ARENA_MOBS.size());
                    topUpArenaMobs(arena, mainPlayer);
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

        // Save player's exact Overworld return coordinates slightly outside the gate!
        if (!runActive) {
            challengerUuid = player.getUUID();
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
            ACTIVE_ARENA_MOBS.clear();

            if (domainBossBar != null) domainBossBar.removeAllPlayers();
            domainBossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("⚠ DANGER: ABYSSAL DOMAIN — Exit Gate seals in 10.0s!").withStyle(s -> s.withColor(0xFF7755)),
                    BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.PROGRESS
            );
            setArenaReturnGateSeal(arena, false);
            emptyArenaTicks = 0;
            rehydrateGraceTicks = 0;
            persistState(server);
        }

        // Seamless teleport straight onto the expanded Abyssal Arena facing the center (+Z)!
        Vec3 entryPos = new Vec3(0.0, ARENA_FLOOR_Y + 0.1, -26.5);
        TeleportTransition transition = new TeleportTransition(
                arena, entryPos, player.getDeltaMovement(), 0.0f, player.getXRot(), TeleportTransition.DO_NOTHING);
        ServerPlayer moved = player.teleport(transition);
        if (moved != null) {
            com.genshincraft.archive.ArchiveCatalog.recordBossDiscovery(moved, "abyssal_domain");
            if (domainBossBar != null) domainBossBar.addPlayer(moved);
            arena.playSound(null, entryPos.x, entryPos.y + 1.0, entryPos.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 0.72f);
            moved.sendSystemMessage(Component.literal("⚠ ENTERED ABYSSAL DOMAIN! Dangerous challenge: 200 enemies (10× HP & 10× DMG, 20 active at once).")
                    .withStyle(s -> s.withColor(0xFF6666)));
            moved.sendSystemMessage(Component.literal("  ✦ You have 10 SECONDS to walk back through the gate behind you — after 10s it SEALS until all 200 are slain! Rewards: 3× Sanctifying Elixirs + 1× Abyss Core + Random Bundles.")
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
                moved.sendSystemMessage(Component.literal("✦ You left the Abyssal Domain before the gate sealed.")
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
            arena.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.85f, 0.85f);
            sp.sendSystemMessage(Component.literal("✦ THE ABYSSAL GATE HAS SEALED! Defeat 200 Empowered Enemies to unlock the exit & claim 3× Sanctifying Elixirs + 1× Abyss Core + Random Bundles!")
                    .withStyle(s -> s.withColor(0xDD88FF)));
        }
        if (!players.isEmpty()) {
            topUpArenaMobs(arena, players.get(0));
        }
        persistState(arena.getServer());
        SandstormAndRimegrassManager.syncWorldZones(arena);
    }

    /** Called immediately on mob death (`ServerLivingEntityEvents.AFTER_DEATH`) -> instant far-away replacement spawn! */
    public static void onMobKilled(ServerLevel world, LivingEntity deadMob, ServerPlayer killer) {
        if (!isAbyssalDomain(world)) return;
        ensureStateLoaded(world.getServer());
        if (!runActive || !gateSealed || runCompleted) return;
        // Strictly ignore summons (Vexes, Replicas, Slime splits, etc.) — ONLY tagged spawned arena enemies count!
        boolean tracked = ACTIVE_ARENA_MOBS.remove(deadMob.getUUID());
        if (!tracked && !deadMob.entityTags().contains(ARENA_MOB_TAG)) {
            return;
        }
        kills++;
        updateBossBarAppearance();

        if (kills >= GOAL_KILLS) {
            completeChallenge(world, killer);
            return;
        }

        // INSTANTLY spawn the next random enemy far away across the arena!
        ServerPlayer targetPlayer = killer != null ? killer : (world.players().isEmpty() ? null : world.players().get(0));
        if (targetPlayer != null && (kills + ACTIVE_ARENA_MOBS.size()) < GOAL_KILLS && ACTIVE_ARENA_MOBS.size() < MAX_CONCURRENT_MOBS) {
            spawnOneEmpoweredEnemyFarAway(world, targetPlayer);
        }
        persistState(world.getServer());
    }

    private static void completeChallenge(ServerLevel arena, ServerPlayer killer) {
        runCompleted = true;
        gateSealed = false;
        setArenaReturnGateSeal(arena, false);
        // Preserve ALL regular mob item drops on the arena floor so players can loot them before exiting!
        clearNonItemEntitiesInArena(arena);

        MinecraftServer server = arena.getServer();
        ServerLevel overworld = server.overworld();
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);

        // Enforce 3-night global cooldown: close ALL other open gates immediately & prevent spawning for 3 nights!
        worldData.setAbyssalDomainCooldownUntilDayTime(overworld.getOverworldClockTime() + THREE_NIGHTS_TICKS);
        OPEN_OVERWORLD_GATES.clear();
        persistState(server);
        SandstormAndRimegrassManager.syncWorldZones(overworld);
        SandstormAndRimegrassManager.syncWorldZones(arena);

        if (domainBossBar != null) {
            domainBossBar.setName(Component.literal("★ ABYSSAL DOMAIN CONQUERED (200/200)! Exit Gate Open ★")
                    .withStyle(s -> s.withColor(0xFFD740)));
            domainBossBar.setColor(BossEvent.BossBarColor.YELLOW);
            domainBossBar.setProgress(1.0f);
        }

        // Award 3× Sanctifying Elixirs + exactly 1× Abyss Core + 6× Random Treasure Bundles!
        List<ServerPlayer> winners = new ArrayList<>(arena.players());
        if (winners.isEmpty() && killer != null) winners.add(killer);
        for (ServerPlayer sp : winners) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            data.sanctifyingElixirs += ELIXIR_REWARD_COUNT;
            ItemStack elixirs = new ItemStack(ModItems.SANCTIFYING_ELIXIR, ELIXIR_REWARD_COUNT);
            if (!sp.getInventory().add(elixirs)) {
                arena.addFreshEntity(new ItemEntity(arena, sp.getX(), sp.getY() + 0.5, sp.getZ(), elixirs));
            }
            ItemStack abyssCore = new ItemStack(ModItems.ABYSS_CORE, ABYSS_CORE_REWARD_COUNT);
            if (!sp.getInventory().add(abyssCore)) {
                arena.addFreshEntity(new ItemEntity(arena, sp.getX(), sp.getY() + 0.5, sp.getZ(), abyssCore));
            }
            for (ItemStack bundle : createRandomTreasureBundles(RNG, RANDOM_BUNDLE_REWARD_COUNT)) {
                ItemEntity ie = new ItemEntity(arena, sp.getX(), sp.getY() + 0.6, sp.getZ(), bundle);
                ie.setDeltaMovement((RNG.nextDouble() - 0.5) * 0.25, 0.30, (RNG.nextDouble() - 0.5) * 0.25);
                arena.addFreshEntity(ie);
            }
            PartyManager.syncToClient(sp);
            arena.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
            arena.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sp.getX(), sp.getY() + 1.2, sp.getZ(), 50, 1.5, 1.5, 1.5, 0.2);
            sp.sendSystemMessage(Component.literal("★ ABYSSAL DOMAIN CONQUERED (200 / 200)!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            sp.sendSystemMessage(Component.literal("  ✦ Rewards: " + ELIXIR_REWARD_COUNT + "× Sanctifying Elixirs · "
                    + ABYSS_CORE_REWARD_COUNT + "× Abyss Core · " + RANDOM_BUNDLE_REWARD_COUNT + "× Random Treasure Bundles! Collect arena drops & exit at (0, 64, -30).")
                    .withStyle(s -> s.withColor(0xCC88FF)));
            sp.sendSystemMessage(Component.literal("  ✦ All other Abyssal Gates have closed for 3 Minecraft nights.")
                    .withStyle(s -> s.withColor(0xAAAAAA)));
        }
    }

    private static void topUpArenaMobs(ServerLevel arena, ServerPlayer player) {
        int safety = 0;
        while ((kills + ACTIVE_ARENA_MOBS.size()) < GOAL_KILLS && ACTIVE_ARENA_MOBS.size() < MAX_CONCURRENT_MOBS && safety++ < 25) {
            spawnOneEmpoweredEnemyFarAway(arena, player);
        }
    }

    /** Spawns 1 random enemy at 10× HP & 10× DMG far away (18..32 blocks) from the player inside the arena! */
    private static void spawnOneEmpoweredEnemyFarAway(ServerLevel arena, ServerPlayer player) {
        // Pick a point far away from the player inside the circular arena (radius <= 31)
        double sx = 0.0, sz = 0.0;
        double bestDistSq = -1.0;
        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            double r = 10.0 + RNG.nextDouble() * (ARENA_RADIUS - 15.0);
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

        Mob mob = createRandomArenaMob(arena, sx, sz);
        if (mob == null) return;

        mob.snapTo(sx, ARENA_FLOOR_Y, sz, RNG.nextFloat() * 360f, 0f);
        // 10× Max HP!
        var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            double baseHp = Math.min(250.0, Math.max(20.0, hpAttr.getBaseValue()));
            double boostedHp = baseHp * MOB_STAT_MULTIPLIER;
            hpAttr.setBaseValue(boostedHp);
            mob.setHealth((float) boostedHp);
        }
        // 10× Attack Damage!
        var atkAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) {
            double baseAtk = Math.min(35.0, Math.max(2.0, atkAttr.getBaseValue()));
            double boostedAtk = baseAtk * MOB_STAT_MULTIPLIER;
            atkAttr.setBaseValue(boostedAtk);
        }
        var followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null) followAttr.setBaseValue(90.0);

        if (mob instanceof Hoglin hog) hog.setImmuneToZombification(true);
        mob.setPersistenceRequired();
        mob.addTag(ARENA_MOB_TAG);
        mob.setTarget(player);
        equipRandomMobGear(mob, arena);

        // Open the same glowing purple Abyssal Rift Portal on the arena floor and raise the mob smoothly up out of it!
        AbyssalMoonManager.beginMobPortalEmergence(arena, mob);
        if (!arena.addFreshEntity(mob)) {
            AbyssalMoonManager.cancelMobPortalEmergence(mob.getUUID());
            return;
        }
        ACTIVE_ARENA_MOBS.add(mob.getUUID());
        totalSpawned++;
    }

    /**
     * Pure eligibility check for third-party modded entities in the Abyssal Domain Pocket Arena:
     * includes all summonable hostile {@link MobCategory#MONSTER} mobs from installed mods while
     * safely excluding bosses, dummies, projectiles, passive creatures, and oversized colossi.
     */
    public static boolean isEligibleModdedArenaMob(Identifier id, MobCategory category, boolean canSummon,
                                                   float width, float height) {
        if (id == null || category != MobCategory.MONSTER || !canSummon) return false;
        String ns = id.getNamespace();
        if ("minecraft".equals(ns) || GenshinCraftMod.MOD_ID.equals(ns)) return false;
        if (width <= 0.1f || width > 4.5f || height <= 0.1f || height > 6.5f) return false;
        String path = id.getPath().toLowerCase(Locale.ROOT);
        for (String bad : MODDED_MOB_EXCLUDED_TOKENS) {
            if (path.contains(bad)) return false;
        }
        return true;
    }

    private static List<EntityType<?>> resolveModdedHostilePool() {
        if (cachedModdedHostilePool != null) return cachedModdedHostilePool;
        List<EntityType<?>> found = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (isEligibleModdedArenaMob(id, type.getCategory(), type.canSummon(), type.getWidth(), type.getHeight())) {
                found.add(type);
            }
        }
        cachedModdedHostilePool = found;
        return cachedModdedHostilePool;
    }

    private static boolean isDisallowedArenaMobInstance(Mob mob) {
        if (mob == null) return true;
        if (mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || mob instanceof net.minecraft.world.entity.monster.warden.Warden
                || mob instanceof com.genshincraft.entity.TrainingDummyEntity
                || mob instanceof com.genshincraft.entity.ReplicaEntity) {
            return true;
        }
        var hp = mob.getAttribute(Attributes.MAX_HEALTH);
        return hp != null && hp.getBaseValue() > 250.0;
    }

    private static Mob trySpawnModdedArenaMob(ServerLevel arena, double sx, double sz) {
        List<EntityType<?>> pool = resolveModdedHostilePool();
        for (int tries = 0; tries < 5 && !pool.isEmpty(); tries++) {
            int idx = RNG.nextInt(pool.size());
            EntityType<?> type = pool.get(idx);
            try {
                Entity created = type.create(arena, EntitySpawnReason.EVENT);
                if (created instanceof Mob mob && !isDisallowedArenaMobInstance(mob)) {
                    mob.snapTo(sx, ARENA_FLOOR_Y, sz, RNG.nextFloat() * 360f, 0f);
                    try {
                        mob.finalizeSpawn(arena, arena.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.EVENT, null);
                    } catch (Throwable ignored) {
                        // Some modded mobs only initialize cleanly without finalizeSpawn
                    }
                    return mob;
                }
                if (created != null) created.discard();
                pool.remove(idx);
            } catch (Throwable t) {
                pool.remove(idx);
            }
        }
        return null;
    }

    private static Mob createElementalSlime(ServerLevel arena) {
        Slime slime = EntityTypes.SLIME.create(arena, EntitySpawnReason.EVENT);
        if (slime != null) {
            slime.setSize(RNG.nextBoolean() ? 2 : 3, true);
            if (slime instanceof ElementalSlimeAccess acc) {
                Element[] nine = Element.nineElements();
                acc.genshincraft$setSlimeElement(nine[RNG.nextInt(nine.length)]);
            }
        }
        return slime;
    }

    private static Mob createRandomArenaMob(ServerLevel arena, double sx, double sz) {
        List<EntityType<?>> moddedPool = resolveModdedHostilePool();
        double rollType = RNG.nextDouble();
        if (!moddedPool.isEmpty()) {
            // When third-party mob mods are installed: 45% Modded Mobs, 20% GenshinCraft Elemental Slimes, 35% Vanilla Mobs!
            if (rollType < 0.45) {
                Mob modded = trySpawnModdedArenaMob(arena, sx, sz);
                if (modded != null) return modded;
            } else if (rollType < 0.65) {
                Mob slime = createElementalSlime(arena);
                if (slime != null) return slime;
            }
        } else if (rollType < 0.28) {
            // No third-party mob mods installed: 28% GenshinCraft Elemental Slimes (all 9 elements!), 72% Vanilla Mobs!
            Mob slime = createElementalSlime(arena);
            if (slime != null) return slime;
        }

        int roll = RNG.nextInt(22);
        return switch (roll) {
            case 0 -> EntityTypes.ZOMBIE.create(arena, EntitySpawnReason.EVENT);
            case 1 -> EntityTypes.HUSK.create(arena, EntitySpawnReason.EVENT);
            case 2 -> EntityTypes.DROWNED.create(arena, EntitySpawnReason.EVENT);
            case 3 -> EntityTypes.SKELETON.create(arena, EntitySpawnReason.EVENT);
            case 4 -> EntityTypes.STRAY.create(arena, EntitySpawnReason.EVENT);
            case 5 -> EntityTypes.BOGGED.create(arena, EntitySpawnReason.EVENT);
            case 6 -> EntityTypes.SPIDER.create(arena, EntitySpawnReason.EVENT);
            case 7 -> EntityTypes.CAVE_SPIDER.create(arena, EntitySpawnReason.EVENT);
            case 8 -> EntityTypes.ENDERMAN.create(arena, EntitySpawnReason.EVENT);
            case 9 -> EntityTypes.PILLAGER.create(arena, EntitySpawnReason.EVENT);
            case 10 -> EntityTypes.VINDICATOR.create(arena, EntitySpawnReason.EVENT);
            case 11 -> EntityTypes.EVOKER.create(arena, EntitySpawnReason.EVENT);
            case 12 -> EntityTypes.WITCH.create(arena, EntitySpawnReason.EVENT);
            case 13 -> EntityTypes.BLAZE.create(arena, EntitySpawnReason.EVENT);
            case 14 -> EntityTypes.WITHER_SKELETON.create(arena, EntitySpawnReason.EVENT);
            case 15 -> EntityTypes.BREEZE.create(arena, EntitySpawnReason.EVENT);
            case 16 -> EntityTypes.HOGLIN.create(arena, EntitySpawnReason.EVENT);
            case 17 -> EntityTypes.RAVAGER.create(arena, EntitySpawnReason.EVENT);
            case 18 -> EntityTypes.FROSTBITE.create(arena, EntitySpawnReason.EVENT);
            case 19 -> EntityTypes.PARCHED.create(arena, EntitySpawnReason.EVENT);
            case 20 -> EntityTypes.CREAKING.create(arena, EntitySpawnReason.EVENT);
            default -> EntityTypes.MAGMA_CUBE.create(arena, EntitySpawnReason.EVENT);
        };
    }

    private static void equipRandomMobGear(Mob mob, ServerLevel arena) {
        if (mob instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton) {
            if (mob instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            } else {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            }
        } else if (mob instanceof net.minecraft.world.entity.monster.illager.Pillager) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        } else if (mob instanceof net.minecraft.world.entity.monster.illager.Vindicator) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        }
        // 25% chance for humanoid arena mobs with an empty offhand to wield one of GenshinCraft's Elemental Shields!
        if (mob.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()
                && (mob instanceof net.minecraft.world.entity.monster.zombie.Zombie
                || mob instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton
                || mob instanceof net.minecraft.world.entity.monster.illager.Vindicator)
                && RNG.nextDouble() < 0.25) {
            Element[] nine = Element.nineElements();
            Element shieldEl = nine[RNG.nextInt(nine.length)];
            mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ElementalShieldItem.itemForElement(shieldEl)));
        }
        for (EquipmentSlot s : EquipmentSlot.values()) mob.setDropChance(s, 0.0f);
    }

    /** Builds the monumental 72-block circular indestructible Abyssal Arena floor, rune rings, and cosmic crystal rim! */
    private static void ensureArenaBuilt(ServerLevel arena) {
        if (arenaBuilt && arena.getBlockState(new BlockPos(0, ARENA_FLOOR_Y - 1, 0)).is(Blocks.CRYING_OBSIDIAN)) {
            return;
        }
        int r = ARENA_RADIUS;
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > r + 0.5) continue;

                // Indestructible bedrock foundation + obsidian/amethyst cosmic floor
                mpos.set(dx, ARENA_FLOOR_Y - 2, dz);
                arena.setBlock(mpos, Blocks.BEDROCK.defaultBlockState(), 2);

                mpos.set(dx, ARENA_FLOOR_Y - 1, dz);
                if (dist < 4.5 || Math.abs(dist - 14.0) < 1.0 || Math.abs(dist - 26.0) < 1.0) {
                    arena.setBlock(mpos, Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
                } else if ((Math.abs(dx) <= 1 || Math.abs(dz) <= 1) && dist < r - 2) {
                    arena.setBlock(mpos, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
                } else if (((dx & 3) == 0 && (dz & 3) == 0)) {
                    arena.setBlock(mpos, Blocks.SEA_LANTERN.defaultBlockState(), 2);
                } else {
                    arena.setBlock(mpos, Blocks.OBSIDIAN.defaultBlockState(), 2);
                }

                // Clear interior air above floor
                for (int dy = 0; dy <= 14; dy++) {
                    mpos.set(dx, ARENA_FLOOR_Y + dy, dz);
                    if (dist >= r - 1.2) {
                        // Tall cosmic perimeter rim wall + invisible barrier cap so no mob/player can fall out
                        if (dy <= 5) {
                            arena.setBlock(mpos, (dy == 5 || ((dx + dz) & 3) == 0)
                                    ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                                    : Blocks.OBSIDIAN.defaultBlockState(), 2);
                        } else {
                            arena.setBlock(mpos, Blocks.BARRIER.defaultBlockState(), 2);
                        }
                    } else if (!arena.getBlockState(mpos).isAir()) {
                        arena.setBlock(mpos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }

        // Build 8 tall cosmic obelisk pillars around the arena edge
        for (int p = 0; p < 8; p++) {
            double ang = p * (Math.PI / 4.0);
            int px = (int) Math.round(Math.cos(ang) * (r - 2.5));
            int pz = (int) Math.round(Math.sin(ang) * (r - 2.5));
            for (int dy = 0; dy <= 10; dy++) {
                arena.setBlock(new BlockPos(px, ARENA_FLOOR_Y + dy, pz),
                        dy == 10 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
            }
        }

        // Build the Return Gate obsidian archway frame at (0, ARENA_FLOOR_Y, -30)
        int gz = (int) RETURN_GATE_Z;
        for (int dy = 0; dy <= 3; dy++) {
            arena.setBlock(new BlockPos(-1, ARENA_FLOOR_Y + dy, gz), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
            arena.setBlock(new BlockPos(1, ARENA_FLOOR_Y + dy, gz), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
        }
        arena.setBlock(new BlockPos(0, ARENA_FLOOR_Y + 3, gz), Blocks.AMETHYST_BLOCK.defaultBlockState(), 2);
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
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        for (Entity e : arena.getEntities((Entity) null, box, ent -> !(ent instanceof ServerPlayer) && !(ent instanceof ItemEntity))) {
            e.discard();
        }
        ACTIVE_ARENA_MOBS.clear();
        AbyssalMoonManager.clearEmergingMobsInDimension(arena.dimension());
    }

    private static void clearAllMobsInArena(ServerLevel arena) {
        AABB box = new AABB(-ARENA_RADIUS - 10, ARENA_FLOOR_Y - 10, -ARENA_RADIUS - 10,
                ARENA_RADIUS + 10, ARENA_FLOOR_Y + 40, ARENA_RADIUS + 10);
        for (Entity e : arena.getEntities((Entity) null, box, ent -> !(ent instanceof ServerPlayer))) {
            e.discard();
        }
        ACTIVE_ARENA_MOBS.clear();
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
        challengerUuid = null;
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

    /** Appends active 2-block-tall Overworld Abyssal Gates & Arena Return Gate for client parallax portal rendering! */
    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        if (world == null) return;
        if (Level.OVERWORLD.equals(world.dimension())) {
            for (OpenGate g : OPEN_OVERWORLD_GATES) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_ABYSSAL_GATE,
                        g.x, g.y, g.z,
                        g.yawDeg, // pack gate yaw degrees into radius!
                        1, 1,
                        0 // flags: 0 = Overworld open 2-block see-through gate
                ));
            }
        } else if (isAbyssalDomain(world)) {
            out.add(new GenshinNetworking.WorldZoneSnapshot(
                    GenshinNetworking.ZONE_ABYSSAL_GATE,
                    RETURN_GATE_X, RETURN_GATE_Y, RETURN_GATE_Z,
                    0.0f,
                    gateSealed ? 0 : 1, 1,
                    gateSealed ? 2 : 1 // flags: 1 = open exit gate, 2 = sealed crimson barrier!
            ));
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (server != null && stateLoaded) {
            persistState(server);
        }
        OPEN_OVERWORLD_GATES.clear();
        TELEPORT_COOLDOWN.clear();
        ACTIVE_ARENA_MOBS.clear();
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
        challengerUuid = null;
        returnDim = null;
        returnPos = new Vec3(0.0, 80.0, 0.0);
        returnYaw = 0.0f;
        arenaBuilt = false;
        cachedModdedHostilePool = null;
    }
}
