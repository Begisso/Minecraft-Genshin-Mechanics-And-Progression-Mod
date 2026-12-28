package com.genshincraft.world;

import com.genshincraft.block.GeoConstructBlock;
import com.genshincraft.block.ModBlocks;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.gcsim.GcsimBuffEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified server-authoritative manager for GenshinCraft's physical Geo constructs, homing/ricocheting
 * projectiles, ground pickups (Electro Sigils, Sourcewater Droplets, Guoba Chili Peppers), interactive
 * fields (Dendro Traveler Transfiguration Lamp, Lisa Lightning Rose, Venti Black Hole & Updraft,
 * Albedo Elevator Isotoma, Ningguang Projectile-Blocking Jade Screen, Zhongli Resonating Stone Steles,
 * Ganyu Cryo Domain, Chongyun Frost Field, Keqing Clone Arena, Mona Taunt Phantom, etc.).
 */
public final class ElementalConstructAndProjectileManager {
    private ElementalConstructAndProjectileManager() {}

    // ==================== DATA STRUCTURES ====================

    public enum ProjectileKind {
        HYDRO_MC_DEWDROP,   // Ricochets up to 4x!
        LISA_ORB,           // Slow-homing Conductive orb
        FISCHL_BOLT,        // Fast homing Oz electro bolt
        NINGGUANG_JADE,     // Rises upward first, then curves & homes onto foe
        YANFEI_FIREBALL,    // Homing Pyro fireball
        YAOYAO_RADISH,      // Arcs upward then homes onto foe (or heals player if HP < 70%)
        KLEE_BOLT,          // Fire bolt from behind-player laser flower
        DIONA_COCKTAIL,     // Parabolic cocktail bottle deploying Cryo DoT circle on impact
        XINGQIU_SWORD,      // Homing Hydro rain sword from behind player
        TARTAGLIA_BOW_ULT,  // Ranged Hydro arrow exploding in huge AoE + Riptide
        DILUC_PHOENIX,      // Huge fiery Phoenix gliding forward knocking enemies back
        CHONGYUN_SWORD,     // Giant diagonal falling Cryo claymore
        GANYU_ICICLE,       // Falling AoE Cryo icicle inside Ganyu Q
        ZHONGLI_METEOR,     // Giant falling Planet Befall meteor from high behind Zhongli
        YELAN_BOLT,         // 3 homing Hydro bolts from Depth-Clarion Dice
        BAIZHU_SNAKE,       // Dendro snake jumping up to 3 enemies then returning to Baizhu & healing!
        THOMA_FLAME_WAVE,   // Moving forward ground fan-like flame breath
        HEIZOU_VACUUM,      // Big spinning Anemo ball exploding on 1st hit & pulling enemies once
        KOKOMI_FISH,        // Homing translucent aqua water fish projectile
        MIZUKI_ANEMO_BOLT,  // Homing Anemo bolt from Mini Baku cloud
        COLLEI_BOOMERANG,   // Arcing Dendro boomerang piercing foes (stopped only by obstacles) & returning!
        LAYLA_STAR_BOLT,    // Homing Cryo Night Star / Dreamsphere slug with icy trace
        TIGHNARI_ARROW,     // Fans outward then curves & homes onto foes with Dendro trace
        WANDERER_BLADE,     // Homing Anemo wind blade arc
        LYNETTE_SHOT,       // Homing Anemo/absorbed shot from Bogglecat Hat
        SIGEWINNE_BUBBLE,   // Giant bouncing pastel Hydro bubble steering to foes (5 bounces)
        EMILIE_BOLT,        // Homing Dendro puff bolt from Lumidouce Case
        ORORON_ORB,         // Bouncing Electro Spirit Orb (3 jumps)
        MUALANI_SHARK,      // Flies high then dives & homes onto enemy from far away -> huge Hydro AoE!
        MUALANI_BITE_MISSILE, // Additional overhead Hydro Shark Missile plunging from above after Sharky's Bite!
        CHASCA_SHELL,        // Elemental AoE Shadowhunt Shell!
        CHASCA_SOUL_SHELL    // Chasca Q homing PECH Radiant Soul-Shell!
    }

    public static final class HomingProjectile {
        public final ProjectileKind kind;
        public final UUID ownerUuid;
        public final String ownerCharId;
        public final Element element;
        public double x, y, z;
        public double vx, vy, vz;
        public int targetEntityId = -1;
        public double destX, destY, destZ;
        public boolean hasFixedDest = false;
        public final double scaling;
        public final double mv;
        public final double talentFactor;
        public final float gauge;
        public final boolean isBurst;
        public int ageTicks = 0;
        public int maxTicks;
        public int riseTicks = 0;
        public int bouncesLeft = 0;
        public boolean returningToOwner = false;
        public double startX, startY, startZ;
        public final Set<Integer> hitEntityIds = new HashSet<>();
        public double speed = 0.85;
        public float aoeRadius = 0f;

        public HomingProjectile(ProjectileKind kind, UUID ownerUuid, String ownerCharId, Element element,
                                double x, double y, double z, double vx, double vy, double vz,
                                double scaling, double mv, double talentFactor, float gauge, boolean isBurst, int maxTicks) {
            this.kind = kind;
            this.ownerUuid = ownerUuid;
            this.ownerCharId = ownerCharId;
            this.element = element;
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.scaling = scaling;
            this.mv = mv;
            this.talentFactor = talentFactor;
            this.gauge = gauge;
            this.isBurst = isBurst;
            this.maxTicks = maxTicks;
        }
    }

    public static final class GeoConstructRecord {
        public final UUID ownerUuid;
        public final List<BlockPos> blocks;
        public final double cx, cy, cz;
        public final Direction facing;
        public final double scaling;
        public final double talentFactor;
        public final boolean hasC2;
        public int remainingTicks;
        public final int maxTicks;

        public GeoConstructRecord(UUID ownerUuid, List<BlockPos> blocks, double cx, double cy, double cz,
                                  Direction facing, double scaling, double talentFactor, boolean hasC2, int duration) {
            this.ownerUuid = ownerUuid;
            this.blocks = blocks;
            this.cx = cx; this.cy = cy; this.cz = cz;
            this.facing = facing;
            this.scaling = scaling;
            this.talentFactor = talentFactor;
            this.hasC2 = hasC2;
            this.remainingTicks = duration;
            this.maxTicks = duration;
        }
    }

    public enum PickupKind { ELECTRO_SIGIL, SOURCEWATER_DROPLET, GUOBA_CHILI }

    public static final class GroundPickup {
        public final PickupKind kind;
        public final UUID ownerUuid;
        public final double x, y, z;
        public int remainingTicks;
        public final int maxTicks;

        public GroundPickup(PickupKind kind, UUID ownerUuid, double x, double y, double z, int duration) {
            this.kind = kind;
            this.ownerUuid = ownerUuid;
            this.x = x; this.y = y; this.z = z;
            this.remainingTicks = duration;
            this.maxTicks = duration;
        }
    }

    public static final class PersistentField {
        public final int zoneKind;
        public final UUID ownerUuid;
        public final String ownerCharId;
        public Element element;
        public double x, y, z;
        public double vx, vy, vz;
        public float radius;
        public int remainingTicks;
        public final int maxTicks;
        public int tickAccum = 0;
        public int intervalTicks;
        public final double scaling;
        public final double mv;
        public final double talentFactor;
        public int stateFlags = 0;   // Generic encoded flags (yaw, form, flap boost, etc.)
        public float hp = 0f;        // For Ningguang Jade Screen HP!
        public float yawDeg = 0f;    // Facing yaw for Oz, Guoba, Jade Screen, Keqing Arena!
        public boolean triggerOnEnd = false;
        public int extraCounter = 0; // E.g. Dendro MC Pyro fuse countdown, Keqing clone wave counter
        public int standDelayTicks = 0; // Albedo Isotoma short stand delay before lifting!
        public final List<BlockPos> placedPlatformBlocks = new ArrayList<>(); // Albedo solid elevator barrier blocks!
        public int platformLiftY = -9999; // Last placed solid platform Y for Albedo flower!

        public PersistentField(int zoneKind, UUID ownerUuid, String ownerCharId, Element element,
                               double x, double y, double z, float radius, int duration, int intervalTicks,
                               double scaling, double mv, double talentFactor) {
            this.zoneKind = zoneKind;
            this.ownerUuid = ownerUuid;
            this.ownerCharId = ownerCharId;
            this.element = element;
            this.x = x; this.y = y; this.z = z;
            this.radius = radius;
            this.remainingTicks = duration;
            this.maxTicks = Math.max(1, duration);
            this.intervalTicks = Math.max(1, intervalTicks);
            this.scaling = scaling;
            this.mv = mv;
            this.talentFactor = talentFactor;
        }
    }

    private static final Map<String, List<HomingProjectile>> PROJECTILES = new ConcurrentHashMap<>();
    private static final Map<String, List<GeoConstructRecord>> GEO_CONSTRUCTS = new ConcurrentHashMap<>();
    private static final Map<String, List<GroundPickup>> PICKUPS = new ConcurrentHashMap<>();
    private static final Map<String, List<PersistentField>> FIELDS = new ConcurrentHashMap<>();

    private static String dimKey(ServerLevel world) {
        return world.dimension().identifier().toString();
    }

    // ==================== PUBLIC SPAWNERS ====================

    /** Spawns Geo Traveler's solid 2×2×2 breakable Geo Construct oriented 0° (UP), 90° (wall), or 180° (DOWN). */
    public static void spawnGeoTravelerConstruct(ServerLevel world, ServerPlayer player, BlockPos baseCorner,
                                                 Direction facing, double scaling, double talentFactor, boolean hasC2) {
        String key = dimKey(world);
        List<GeoConstructRecord> list = GEO_CONSTRUCTS.computeIfAbsent(key, k -> new ArrayList<>());

        // Enforce max 3 Geo Traveler constructs per player (oldest despawns with C2 boom!)
        List<GeoConstructRecord> mine = list.stream().filter(g -> player.getUUID().equals(g.ownerUuid)).toList();
        if (mine.size() >= 3) {
            GeoConstructRecord oldest = mine.get(0);
            removeGeoConstruct(world, oldest, true);
            list.remove(oldest);
        }

        BlockState state = ModBlocks.GEO_CONSTRUCT.defaultBlockState().setValue(GeoConstructBlock.FACING, facing);
        List<BlockPos> placed = new ArrayList<>(8);
        for (int dx = 0; dx < 2; dx++) {
            for (int dy = 0; dy < 2; dy++) {
                for (int dz = 0; dz < 2; dz++) {
                    BlockPos p = baseCorner.offset(dx, dy, dz);
                    BlockState cur = world.getBlockState(p);
                    if (cur.isAir() || cur.canBeReplaced()) {
                        world.setBlockAndUpdate(p, state);
                        placed.add(p);
                    }
                }
            }
        }
        double cx = baseCorner.getX() + 1.0;
        double cy = baseCorner.getY() + 1.0;
        double cz = baseCorner.getZ() + 1.0;
        // Lift any player or entity slightly if standing right inside the newly raised 2×2×2 construct!
        AABB liftBox = new AABB(baseCorner.getX(), baseCorner.getY(), baseCorner.getZ(),
                baseCorner.getX() + 2.0, baseCorner.getY() + 2.2, baseCorner.getZ() + 2.0);
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, liftBox, LivingEntity::isAlive)) {
            if (facing == Direction.UP) {
                e.teleportTo(e.getX(), baseCorner.getY() + 2.05, e.getZ());
            }
        }
        if (!placed.isEmpty()) {
            list.add(new GeoConstructRecord(player.getUUID(), placed, cx, cy, cz, facing, scaling, talentFactor, hasC2, 600));
        }
        world.sendParticles(new DustParticleOptions(Element.GEO.rgbColor(), 1.7f), cx, cy, cz, 26, 1.1, 1.1, 1.1, 0.08);
        GenshinSounds.play(world, cx, cy, cz, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.75f, 0.72f);
    }

    public static void spawnGeoSpikeRing(ServerLevel world, ServerPlayer player, Vec3 center,
                                         double scaling, double talentFactor) {
        PersistentField f = new PersistentField(GenshinNetworking.ZONE_GEO_MC_SPIKE_RING, player.getUUID(),
                "traveler_geo", Element.GEO, center.x, center.y, center.z, 6.2f, 300, 40, scaling, 1.0, talentFactor);
        f.extraCounter = 18; // 0.9s delay while multi-hit AoE shockwaves erupt, then spikes rise!
        addField(world, f, 1);
    }

    public static void spawnPickup(ServerLevel world, PickupKind kind, UUID ownerUuid, double x, double y, double z, int duration) {
        List<GroundPickup> list = PICKUPS.computeIfAbsent(dimKey(world), k -> new ArrayList<>());
        if (list.size() >= 48) list.remove(0);
        list.add(new GroundPickup(kind, ownerUuid, x, y, z, duration));
    }

    /** Absorbs up to {@code maxCount} nearby Sourcewater Droplets (used by Neuvillette CA & Hydro Traveler / Sigewinne). */
    public static int absorbNearbySourcewaterDroplets(ServerLevel world, ServerPlayer player, double radius, int maxCount) {
        List<GroundPickup> list = PICKUPS.get(dimKey(world));
        if (list == null || list.isEmpty()) return 0;
        double rSq = radius * radius;
        int absorbed = 0;
        Iterator<GroundPickup> it = list.iterator();
        while (it.hasNext() && absorbed < maxCount) {
            GroundPickup p = it.next();
            if (p.kind != PickupKind.SOURCEWATER_DROPLET) continue;
            double dx = p.x - player.getX();
            double dy = p.y - player.getY();
            double dz = p.z - player.getZ();
            if (dx * dx + dy * dy + dz * dz <= rSq) {
                world.sendParticles(new DustParticleOptions(Element.HYDRO.rgbColor(), 1.5f), p.x, p.y + 0.4, p.z, 10, 0.25, 0.25, 0.25, 0.04);
                it.remove();
                absorbed++;
            }
        }
        return absorbed;
    }

    public static void spawnProjectile(ServerLevel world, HomingProjectile proj) {
        List<HomingProjectile> list = PROJECTILES.computeIfAbsent(dimKey(world), k -> new ArrayList<>());
        if (list.size() >= 96) list.remove(0);
        list.add(proj);
    }

    public static void addField(ServerLevel world, PersistentField field, int maxPerOwnerAndKind) {
        List<PersistentField> list = FIELDS.computeIfAbsent(dimKey(world), k -> new ArrayList<>());
        if (maxPerOwnerAndKind > 0) {
            List<PersistentField> same = new ArrayList<>();
            for (PersistentField pf : list) {
                if (pf.zoneKind == field.zoneKind && pf.ownerUuid.equals(field.ownerUuid)) {
                    same.add(pf);
                }
            }
            while (same.size() >= maxPerOwnerAndKind) {
                PersistentField rem = same.remove(0);
                clearAlbedoPlatformBlocks(world, rem);
                list.remove(rem);
            }
        }
        list.add(field);
    }

    private static void clearAlbedoPlatformBlocks(ServerLevel world, PersistentField f) {
        if (world == null || f == null || f.placedPlatformBlocks.isEmpty()) return;
        for (BlockPos bp : f.placedPlatformBlocks) {
            if (world.getBlockState(bp).is(Blocks.BARRIER)) {
                world.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
            }
        }
        f.placedPlatformBlocks.clear();
        f.platformLiftY = -9999;
    }

    private static void syncAlbedoPlatformBlocks(ServerLevel world, PersistentField f, int targetBlockY) {
        if (f.platformLiftY == targetBlockY && !f.placedPlatformBlocks.isEmpty()) return;
        clearAlbedoPlatformBlocks(world, f);
        int cx = (int) Math.floor(f.x);
        int cz = (int) Math.floor(f.z);
        // Solid 3x3 cross of invisible barrier blocks right under Albedo's 3D flower so players stand solidly & CANNOT plunge through!
        int[][] offsets = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] off : offsets) {
            BlockPos bp = new BlockPos(cx + off[0], targetBlockY, cz + off[1]);
            BlockState cur = world.getBlockState(bp);
            if (cur.isAir() || cur.canBeReplaced()) {
                world.setBlockAndUpdate(bp, Blocks.BARRIER.defaultBlockState());
                f.placedPlatformBlocks.add(bp);
            }
        }
        f.platformLiftY = targetBlockY;
    }

    private static void removeFieldClean(ServerLevel world, List<PersistentField> list, PersistentField f) {
        clearAlbedoPlatformBlocks(world, f);
        list.remove(f);
    }

    /** Clears all temporary obstacle/platform BARRIER blocks cleanly when the server stops. */
    public static void clearAll(net.minecraft.server.MinecraftServer server) {
        if (server != null) {
            for (ServerLevel sw : server.getAllLevels()) {
                List<PersistentField> list = FIELDS.get(dimKey(sw));
                if (list != null) {
                    for (PersistentField f : list) {
                        clearAlbedoPlatformBlocks(sw, f);
                    }
                }
            }
        }
        FIELDS.clear();
        PROJECTILES.clear();
        PICKUPS.clear();
        GEO_CONSTRUCTS.clear();
    }

    /**
     * Raises solid invisible BARRIER obstacle columns along Geo Traveler's Q spike ring
     * matching the exact 18 raised visual spikes (leaving the 3 walkable gaps completely open!).
     */
    private static void placeGeoSpikeRingObstacles(ServerLevel world, PersistentField f) {
        if (world == null || f == null || !f.placedPlatformBlocks.isEmpty()) return;
        int total = 24;
        int baseY = (int) Math.floor(f.y);
        Set<BlockPos> placedSet = new HashSet<>();
        for (int i = 0; i < total; i++) {
            int mod = i % 8;
            if (mod == 0 || mod == 1) continue; // Keep the 3 evenly spaced walkable gaps completely open!
            double a = (Math.PI * 2.0 * i) / total;
            double sx = f.x + Math.cos(a) * f.radius;
            double sz = f.z + Math.sin(a) * f.radius;
            int bx = (int) Math.floor(sx);
            int bz = (int) Math.floor(sz);
            for (int dy = 0; dy <= 2; dy++) {
                BlockPos bp = new BlockPos(bx, baseY + dy, bz);
                if (placedSet.contains(bp)) continue;
                BlockState cur = world.getBlockState(bp);
                if (cur.isAir() || cur.canBeReplaced()) {
                    world.setBlockAndUpdate(bp, Blocks.BARRIER.defaultBlockState());
                    placedSet.add(bp);
                    f.placedPlatformBlocks.add(bp);
                }
            }
            // Gently nudge any living entity standing right inside a newly raised spike inward so nobody suffocates!
            AABB col = new AABB(bx, baseY, bz, bx + 1.0, baseY + 3.0, bz + 1.0);
            for (LivingEntity ent : world.getEntitiesOfClass(LivingEntity.class, col, LivingEntity::isAlive)) {
                double inX = f.x - ent.getX();
                double inZ = f.z - ent.getZ();
                double len = Math.hypot(inX, inZ);
                if (len > 1e-4) {
                    ent.teleportTo(ent.getX() + (inX / len) * 0.95, ent.getY(), ent.getZ() + (inZ / len) * 0.95);
                }
            }
        }
    }

    public static boolean hasActiveField(ServerLevel world, UUID ownerUuid, int zoneKind) {
        if (world == null || ownerUuid == null) return false;
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        for (PersistentField pf : list) {
            if (pf.zoneKind == zoneKind && pf.ownerUuid.equals(ownerUuid) && pf.remainingTicks > 0) return true;
        }
        return false;
    }

    /** Extends remaining duration of all matching active PersistentFields owned by {@code ownerUuid} (e.g. Venti Hexerei, Shenhe C2, Faruzan C2). */
    public static boolean extendFieldDuration(ServerLevel world, UUID ownerUuid, int zoneKind, int extraTicks) {
        if (world == null || ownerUuid == null || extraTicks <= 0) return false;
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        boolean extended = false;
        for (PersistentField pf : list) {
            if (pf.zoneKind == zoneKind && pf.ownerUuid.equals(ownerUuid) && pf.remainingTicks > 0) {
                pf.remainingTicks += extraTicks;
                extended = true;
            }
        }
        return extended;
    }

    public static void removeFieldsByOwnerAndKind(ServerLevel world, UUID ownerUuid, int zoneKind) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return;
        for (PersistentField pf : new ArrayList<>(list)) {
            if (pf.zoneKind == zoneKind && pf.ownerUuid.equals(ownerUuid)) {
                removeFieldClean(world, list, pf);
            }
        }
    }

    public static void spawnStellarSuperconductStar(ServerLevel world, ServerPlayer owner, Vec3 center) {
        if (world == null || owner == null || center == null) return;
        PersistentField star = new PersistentField(GenshinNetworking.ZONE_STELLAR_STAR, owner.getUUID(),
                "traveler_cryo", Element.CRYO, center.x, center.y, center.z, 6.5f, 240, 20, 1.0, 0.0, 1.0);
        addField(world, star, 1);
    }

    /** True if the owner has an active persistent field of {@code zoneKind} within {@code radius} blocks of {@code pos}. */
    public static boolean hasActiveFieldNear(ServerLevel world, UUID ownerUuid, int zoneKind, Vec3 pos, double radius) {
        if (world == null || ownerUuid == null || pos == null) return false;
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        double rSq = radius * radius;
        for (PersistentField pf : list) {
            if (pf.zoneKind == zoneKind && ownerUuid.equals(pf.ownerUuid) && pf.remainingTicks > 0) {
                double dx = pos.x - pf.x, dz = pos.z - pf.z;
                if (dx * dx + dz * dz <= rSq) return true;
            }
        }
        return false;
    }

    /** True if the player (or target) is inside an active Stellar Superconduct Polestar Star area! */
    public static boolean isInsideStellarStar(ServerLevel world, Vec3 pos) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        for (PersistentField pf : list) {
            if (pf.zoneKind == GenshinNetworking.ZONE_STELLAR_STAR && pf.remainingTicks > 0) {
                double dx = pos.x - pf.x, dz = pos.z - pf.z;
                if (dx * dx + dz * dz <= pf.radius * pf.radius) return true;
            }
        }
        return false;
    }

    /** Kujou Sara: shooting her ground Electro Crowfeather Orb detonates it, activating her ATK & C6 Electro CD buff! */
    public static boolean tryDetonateSaraFeatherOrb(ServerLevel world, ServerPlayer player, Vec3 eye, Vec3 look,
                                                    CharacterInstance ci, ComputedStats stats) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        Vec3 rayEnd = eye.add(look.scale(26.0));
        Iterator<PersistentField> it = list.iterator();
        while (it.hasNext()) {
            PersistentField pf = it.next();
            if (pf.zoneKind != GenshinNetworking.ZONE_SARA_FEATHER_ORB || !pf.ownerUuid.equals(player.getUUID())) continue;
            AABB orbBox = AABB.ofSize(new Vec3(pf.x, pf.y + 0.6, pf.z), 2.4, 2.4, 2.4);
            if (orbBox.clip(eye, rayEnd).isPresent()) {
                detonateSaraFeatherOrb(world, player, pf, ci, stats);
                it.remove();
                return true;
            }
        }
        return false;
    }

    private static void detonateSaraFeatherOrb(ServerLevel world, ServerPlayer owner, PersistentField pf,
                                               CharacterInstance ci, ComputedStats st) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
        AbilityVfxEngine.playShockwave(world, pf.x, pf.y + 0.25, pf.z, Element.ELECTRO, 5.2f, 0.45f);
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                pf.x, pf.y, pf.z, 0f, 0f, 4.2f, 0.55f, Element.ELECTRO.rgbColor(), 0);
        GenshinSounds.play(world, pf.x, pf.y + 0.6, pf.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.3f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(new Vec3(pf.x, pf.y + 0.8, pf.z), 10.4, 4.5, 10.4),
                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                    pf.scaling, pf.mv, pf.talentFactor, 1.0f, "sara_crowfeather", true, false, false, false);
        }
        // Activate Kujou Sara's ATK buff + C6 +60% Electro CRIT DMG!
        double atkBuff = st.baseAtk() * 0.78 * pf.talentFactor;
        var mod = new GcsimBuffEngine.TimedMod("sara_crowfeather_buff", "kujou_sara", true, true, null,
                GcsimBuffEngine.AttackKind.ANY, 120).flatAtk(atkBuff);
        data.gcsim.putMod(mod);
        if (ci.constellation >= 6) {
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("sara_c6_cd", "kujou_sara", true, true, Element.ELECTRO,
                    GcsimBuffEngine.AttackKind.ANY, 120).critDmg(0.60));
        }
        // Authentic Kujou Sara A4 (Decorum): restores flat Energy to ALL party members scaled by Sara's ER!
        if (ci.hasA4Passive()) {
            float a4Energy = (float) Math.max(1.2, 1.2 * st.er());
            for (int i = 0; i < 4; i++) {
                CharacterInstance ally = data.getPartyCharacter(i);
                if (!ally.ko) ally.addEnergy(a4Energy, 1.0);
            }
        }
        GenshinNetworking.broadcastPopup(world, pf.x, pf.y + 1.8, pf.z,
                ci.constellation >= 6 ? "⚡ TENGU JUURAI (+ATK & +60% ELECTRO CD)!" : "⚡ TENGU JUURAI (+ATK)!",
                Element.ELECTRO.argbColor(), true, true);
        PartyManager.grantElementalParticles(owner, Element.ELECTRO, 3);
        PartyManager.syncToClient(owner);
    }

    /** Shatters Ningguang's active Jade Screen into 6 extra rising-then-homing Star Jades on Q! */
    public static boolean shatterNingguangJadeScreen(ServerLevel world, ServerPlayer player,
                                                     double scaling, double mv, double talentFactor) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return false;
        Iterator<PersistentField> it = list.iterator();
        while (it.hasNext()) {
            PersistentField pf = it.next();
            if (pf.zoneKind == GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN && pf.ownerUuid.equals(player.getUUID())) {
                double sx = pf.x, sy = pf.y + 1.6, sz = pf.z;
                it.remove();
                world.sendParticles(new DustParticleOptions(Element.GEO.rgbColor(), 1.9f), sx, sy, sz, 28, 1.5, 1.0, 1.5, 0.1);
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0;
                    HomingProjectile jade = new HomingProjectile(
                            ProjectileKind.NINGGUANG_JADE, player.getUUID(), "ningguang", Element.GEO,
                            sx + Math.cos(ang) * 0.9, sy, sz + Math.sin(ang) * 0.9,
                            Math.cos(ang) * 0.18, 0.42 + (i % 2) * 0.08, Math.sin(ang) * 0.18,
                            scaling, mv, talentFactor, 1.0f, true, 70);
                    jade.riseTicks = 7 + (i % 3) * 2;
                    jade.speed = 0.95;
                    spawnProjectile(world, jade);
                }
                return true;
            }
        }
        return false;
    }

    /** Notifies Dendro Traveler's Lea Lotus Lamp of an elemental application near it (Hydro/Electro/Pyro transfiguration!). */
    public static void notifyElementNearDendroLamp(ServerLevel world, Vec3 pos, Element el) {
        if (el != Element.HYDRO && el != Element.ELECTRO && el != Element.PYRO) return;
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return;
        for (PersistentField pf : list) {
            if (pf.zoneKind != GenshinNetworking.ZONE_DENDRO_MC_BURST || pf.remainingTicks <= 0) continue;
            if (pf.stateFlags != 0) continue; // Already transfigured — stays in that form until Q ends or resummoned!
            double dx = pos.x - pf.x;
            double dz = pos.z - pf.z;
            if (dx * dx + dz * dz <= (pf.radius + 3.0) * (pf.radius + 3.0)) {
                if (el == Element.HYDRO) {
                    pf.stateFlags = 1; // HYDRO FORM: expanded AoE!
                    pf.radius = 8.5f;
                    GenshinNetworking.broadcastPopup(world, pf.x, pf.y + 2.2, pf.z,
                            "✦ LOTUS: HYDRO EXPAND!", Element.HYDRO.argbColor(), true, true);
                    AbilityVfxEngine.playShockwave(world, pf.x, pf.y + 0.2, pf.z, Element.HYDRO, 8.5f, 0.55f);
                } else if (el == Element.ELECTRO) {
                    pf.stateFlags = 2; // ELECTRO FORM: 2x attack speed + fast idle spin!
                    pf.intervalTicks = Math.max(10, pf.intervalTicks / 2);
                    GenshinNetworking.broadcastPopup(world, pf.x, pf.y + 2.2, pf.z,
                            "✦ LOTUS: ELECTRO OVERCLOCK!", Element.ELECTRO.argbColor(), true, true);
                    AbilityVfxEngine.playShockwave(world, pf.x, pf.y + 0.2, pf.z, Element.ELECTRO, 5.5f, 0.45f);
                } else if (el == Element.PYRO) {
                    pf.stateFlags = 3; // PYRO FORM: short delay explosion, then disappears!
                    pf.extraCounter = 18; // 0.9s fuse!
                    GenshinNetworking.broadcastPopup(world, pf.x, pf.y + 2.2, pf.z,
                            "✦ LOTUS: PYRO DETONATION!", Element.PYRO.argbColor(), true, true);
                }
            }
        }
    }

    /** Notifies Albedo's active Solar Isotoma when the player deals damage to trigger a Transient Blossom flower explosion! */
    public static void triggerAlbedoBlossomIfInRange(ServerLevel world, ServerPlayer player, LivingEntity target) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null) return;
        for (PersistentField pf : list) {
            if (pf.zoneKind != GenshinNetworking.ZONE_ALBEDO_ISOTOMA || !pf.ownerUuid.equals(player.getUUID())) continue;
            if (pf.extraCounter > 0) continue; // 2.0s ICD
            double dx = target.getX() - pf.x;
            double dz = target.getZ() - pf.z;
            if (dx * dx + dz * dz <= pf.radius * pf.radius) {
                pf.extraCounter = 38;
                PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
                CharacterInstance alb = data.roster.get("albedo");
                if (alb == null) continue;
                ComputedStats st = data.computeStats(alb);
                double defScale = st.totalDef() * 1.35;
                // Geo flower explosion visual at target!
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ALBEDO_FLOWER_BOOM,
                        target.getX(), target.getY() + 0.3, target.getZ(), 0f, 0f, 3.2f, 0.52f, Element.GEO.rgbColor(), 0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.2),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, alb, st, Element.GEO,
                            defScale, 1.35, pf.talentFactor, 1.0f, "albedo_blossom", true, false, false, false);
                }
            }
        }
    }

    /** Launches 2/3 (or 5 every 3rd wave + +3 Energy at C6!) Xingqiu homing Hydro Rain Swords from behind the player toward target! */
    public static void fireXingqiuCoordinatedSwords(ServerLevel world, ServerPlayer player, LivingEntity primaryTarget,
                                                    CharacterInstance xq, ComputedStats st, PlayerGenshinData data) {
        if (xq == null || st == null) return;
        data.xingqiuBurstWaveCount++;
        int count;
        if (xq.constellation >= 6 && data.xingqiuBurstWaveCount % 3 == 0) {
            count = 5; // Authentic C6 Hence, Call Them My Own Verses: 5-sword empowered wave + +3 Energy!
            xq.addEnergy(3.0f, 1.0);
        } else {
            count = (data.xingqiuBurstWaveCount % 2 == 0) ? 3 : 2;
        }
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0, look.z);
        if (horiz.lengthSqr() < 1e-4) horiz = new Vec3(0, 0, 1);
        horiz = horiz.normalize();
        Vec3 right = new Vec3(-horiz.z, 0, horiz.x);
        Vec3 behind = player.position().add(0, 1.45, 0).subtract(horiz.scale(0.85));
        double scaling = xq.def().extractScalingValue(st, xq.level);
        double tf = CharacterDef.talentLevelFactor(xq.effectiveBurstTalent());

        for (int i = 0; i < count; i++) {
            double spread = (i - (count - 1) * 0.5) * 0.48;
            Vec3 sp = behind.add(right.scale(spread)).add(0, (i % 2) * 0.25, 0);
            Vec3 dir = primaryTarget != null
                    ? primaryTarget.position().add(0, primaryTarget.getBbHeight() * 0.55, 0).subtract(sp).normalize()
                    : look;
            HomingProjectile sw = new HomingProjectile(
                    ProjectileKind.XINGQIU_SWORD, player.getUUID(), "xingqiu", Element.HYDRO,
                    sp.x, sp.y, sp.z, dir.x * 1.15, dir.y * 1.15, dir.z * 1.15,
                    scaling, 0.72, tf, 1.0f, true, 48);
            if (primaryTarget != null) sw.targetEntityId = primaryTarget.getId();
            sw.speed = 1.25;
            spawnProjectile(world, sw);
        }
        GenshinSounds.play(world, player.getX(), player.getY() + 1.2, player.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.55f, 1.45f);
    }

    /** Fires a homing Fischl Oz electro bolt from active Oz (making Oz turn to face the enemy!). */
    public static boolean fireOzCoordinatedBolt(ServerLevel world, ServerPlayer player, LivingEntity target,
                                                CharacterInstance fischl, ComputedStats st, double mv) {
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null || fischl == null) return false;
        for (PersistentField pf : list) {
            if (pf.zoneKind == GenshinNetworking.ZONE_FISCHL_OZ && pf.ownerUuid.equals(player.getUUID())) {
                Vec3 from = new Vec3(pf.x, pf.y + 1.45, pf.z);
                Vec3 to = target.position().add(0, target.getBbHeight() * 0.55, 0);
                Vec3 diff = to.subtract(from);
                pf.yawDeg = (float) Math.toDegrees(Math.atan2(-diff.x, diff.z));
                pf.stateFlags = ((int) pf.yawDeg) & 0xFFFF;
                Vec3 dir = diff.normalize();
                HomingProjectile bolt = new HomingProjectile(
                        ProjectileKind.FISCHL_BOLT, player.getUUID(), "fischl", Element.ELECTRO,
                        from.x, from.y, from.z, dir.x * 1.15, dir.y * 1.15, dir.z * 1.15,
                        fischl.def().extractScalingValue(st, fischl.level), mv,
                        CharacterDef.talentLevelFactor(fischl.effectiveSkillTalent()), 1.0f, false, 45);
                bolt.targetEntityId = target.getId();
                bolt.speed = 1.30;
                spawnProjectile(world, bolt);
                return true;
            }
        }
        return false;
    }

    // ==================== MAIN TICK LOOP ====================

    public static void tickWorld(ServerLevel world) {
        if (world == null) return;
        String key = dimKey(world);
        tickGeoConstructs(world, key);
        tickPickups(world, key);
        tickProjectiles(world, key);
        tickFields(world, key);
    }

    private static void tickGeoConstructs(ServerLevel world, String key) {
        List<GeoConstructRecord> list = GEO_CONSTRUCTS.get(key);
        if (list == null || list.isEmpty()) return;
        Iterator<GeoConstructRecord> it = list.iterator();
        while (it.hasNext()) {
            GeoConstructRecord g = it.next();
            g.remainingTicks--;
            // Check if all 8 blocks were mined by pickaxe
            boolean anyLeft = false;
            for (BlockPos p : g.blocks) {
                if (world.getBlockState(p).is(ModBlocks.GEO_CONSTRUCT)) {
                    anyLeft = true;
                    break;
                }
            }
            if (!anyLeft || g.remainingTicks <= 0) {
                removeGeoConstruct(world, g, g.hasC2);
                it.remove();
            }
        }
    }

    private static void removeGeoConstruct(ServerLevel world, GeoConstructRecord g, boolean explodeC2) {
        for (BlockPos p : g.blocks) {
            if (world.getBlockState(p).is(ModBlocks.GEO_CONSTRUCT)) {
                world.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }
        world.sendParticles(new DustParticleOptions(Element.GEO.rgbColor(), 1.5f), g.cx, g.cy, g.cz, 18, 1.0, 1.0, 1.0, 0.08);
        if (explodeC2) {
            ServerPlayer owner = world.getServer().getPlayerList().getPlayer(g.ownerUuid);
            if (owner != null) {
                PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
                CharacterInstance ci = data.roster.get("traveler_geo");
                if (ci != null) {
                    ComputedStats st = data.computeStats(ci);
                    AbilityVfxEngine.playShockwave(world, g.cx, g.cy, g.cz, Element.GEO, 4.5f, 0.45f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(g.cx, g.cy, g.cz), 9.0, 5.0, 9.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                g.scaling, 1.80, g.talentFactor, 1.0f, "geo_mc_c2_boom", true, false, false, true);
                    }
                }
            }
        }
    }

    private static void tickPickups(ServerLevel world, String key) {
        List<GroundPickup> list = PICKUPS.get(key);
        if (list == null || list.isEmpty()) return;
        for (GroundPickup p : new ArrayList<>(list)) {
            p.remainingTicks--;
            if (p.remainingTicks <= 0) {
                list.remove(p);
                continue;
            }
            // Check player pickup within 1.85 blocks!
            AABB box = AABB.ofSize(new Vec3(p.x, p.y + 0.5, p.z), 3.7, 2.5, 3.7);
            List<ServerPlayer> near = world.getEntitiesOfClass(ServerPlayer.class, box, LivingEntity::isAlive);
            if (near.isEmpty()) continue;

            ServerPlayer picker = near.get(0);
            PlayerGenshinData data = GenshinAttachments.getPlayerData(picker);
            CharacterInstance act = data.getActiveCharacter();
            if (act == null || act.ko) continue;

            if (p.kind == PickupKind.ELECTRO_SIGIL) {
                // Restores Energy + +20% ER for 6s to ANY character who picks it up!
                act.addEnergy(5.0f, 1.0);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("emc_amulet_er", "traveler_electro", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).erPct(0.20));
                world.sendParticles(new DustParticleOptions(Element.ELECTRO.rgbColor(), 1.4f), p.x, p.y + 0.5, p.z, 12, 0.3, 0.3, 0.3, 0.05);
                GenshinSounds.play(world, p.x, p.y + 0.5, p.z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.45f);
                GenshinNetworking.broadcastPopup(world, p.x, p.y + 1.2, p.z, "⚡ +Energy & +20% ER", Element.ELECTRO.argbColor(), false, false);
                PartyManager.syncToClient(picker);
                list.remove(p);
            } else if (p.kind == PickupKind.GUOBA_CHILI) {
                // +10% ATK for 10s when picking up Guoba's Chili Pepper!
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("guoba_chili_atk", "xiangling", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.10));
                world.sendParticles(ParticleTypes.FLAME, p.x, p.y + 0.4, p.z, 12, 0.25, 0.25, 0.25, 0.04);
                GenshinSounds.play(world, p.x, p.y + 0.5, p.z, SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.6f, 1.35f);
                GenshinNetworking.broadcastPopup(world, p.x, p.y + 1.2, p.z, "🌶 +10% ATK (10s)!", Element.PYRO.argbColor(), false, false);
                PartyManager.syncToClient(picker);
                list.remove(p);
            } else if (p.kind == PickupKind.SOURCEWATER_DROPLET) {
                // Hydro Traveler & Sigewinne pick up droplets on touch for HP + Energy; Neuvillette absorbs via CA!
                if ("traveler_hydro".equals(act.characterId) || "sigewinne".equals(act.characterId)) {
                    float heal = Math.max(1.5f, picker.getMaxHealth() * 0.08f);
                    picker.heal(heal);
                    act.currentHp = picker.getHealth();
                    act.addEnergy(2.5f, 1.0);
                    world.sendParticles(new DustParticleOptions(Element.HYDRO.rgbColor(), 1.4f), p.x, p.y + 0.4, p.z, 10, 0.25, 0.25, 0.25, 0.04);
                    GenshinSounds.play(world, p.x, p.y + 0.5, p.z, SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 0.55f, 1.5f);
                    PartyManager.syncToClient(picker);
                    list.remove(p);
                }
            }
        }
    }

    private static void tickProjectiles(ServerLevel world, String key) {
        List<HomingProjectile> list = PROJECTILES.get(key);
        if (list == null || list.isEmpty()) return;
        for (HomingProjectile p : new ArrayList<>(list)) {
            p.ageTicks++;
            if (p.ageTicks > p.maxTicks) {
                if (p.kind == ProjectileKind.DIONA_COCKTAIL) {
                    deployDionaCryoField(world, p);
                } else if (p.kind == ProjectileKind.ZHONGLI_METEOR) {
                    detonateZhongliMeteor(world, p);
                }
                list.remove(p);
                continue;
            }
            ServerPlayer owner = world.getServer().getPlayerList().getPlayer(p.ownerUuid);
            if (owner == null) { list.remove(p); continue; }
            PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
            CharacterInstance ci = data.roster.get(p.ownerCharId);
            if (ci == null) { list.remove(p); continue; }
            ComputedStats st = data.computeStats(ci);

            // 1. Special trajectory types
            if (p.kind == ProjectileKind.COLLEI_BOOMERANG) {
                // Flies forward in a wide arc (piercing ALL enemies, ONLY stopped/turned back by solid obstacles!), then returns to Collei!
                if (!p.returningToOwner) {
                    double prevDist = Math.hypot(p.x - p.startX, p.z - p.startZ);
                    // Gentle horizontal boomerang arc curve
                    double cYaw = Math.atan2(-p.vx, p.vz) + 0.032;
                    double spd = Math.max(0.72, p.speed);
                    p.vx = -Math.sin(cYaw) * spd;
                    p.vz = Math.cos(cYaw) * spd;
                    p.x += p.vx; p.y += p.vy; p.z += p.vz;
                    BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
                    boolean obstacle = !world.getBlockState(bp).isAir() && !world.getBlockState(bp).canBeReplaced();
                    if (obstacle || prevDist >= 11.5 || p.ageTicks >= 16) {
                        p.returningToOwner = true;
                        p.hitEntityIds.clear(); // Can hit every enemy AGAIN on the return path!
                    }
                } else {
                    Vec3 toOwner = owner.position().add(0, 1.1, 0).subtract(p.x, p.y, p.z);
                    if (toOwner.lengthSqr() <= 2.25) {
                        // Returned to Collei: trigger A1 Floral Sidewinder Dendro Sprout ring around player!
                        if (ci.hasA1Passive()) {
                            AbilityVfxEngine.playShockwave(world, owner.getX(), owner.getY() + 0.3, owner.getZ(), Element.DENDRO, 3.6f, 0.35f);
                        }
                        list.remove(p);
                        continue;
                    }
                    Vec3 dir = toOwner.normalize();
                    p.vx = dir.x * 0.92; p.vy = dir.y * 0.92; p.vz = dir.z * 0.92;
                    p.x += p.vx; p.y += p.vy; p.z += p.vz;
                }
                world.sendParticles(new DustParticleOptions(Element.DENDRO.rgbColor(), 1.45f), p.x, p.y, p.z, 3, 0.14, 0.10, 0.14, 0.01);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(new Vec3(p.x, p.y, p.z), 2.5, 2.4, 2.5),
                        e -> !p.hitEntityIds.contains(e.getId()) && ElementalCombatEngine.canAffectEntity(owner, e))) {
                    p.hitEntityIds.add(mob.getId());
                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                            p.scaling, p.mv, p.talentFactor, 1.0f, p.returningToOwner ? "collei_e_return" : "collei_e_out", true, false, false, false);
                }
                continue;
            }

            if (p.kind == ProjectileKind.THOMA_FLAME_WAVE) {
                // Moving away ground fan-like fiery flame breath hitting all enemies along its path!
                p.x += p.vx; p.z += p.vz;
                world.sendParticles(ParticleTypes.FLAME, p.x, p.y + 0.35, p.z, 8, 1.1, 0.25, 1.1, 0.04);
                world.sendParticles(new DustParticleOptions(0xFF5518, 1.65f), p.x, p.y + 0.3, p.z, 6, 1.2, 0.2, 1.2, 0.03);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(new Vec3(p.x, p.y + 0.6, p.z), 3.6, 2.6, 3.6),
                        e -> !p.hitEntityIds.contains(e.getId()) && ElementalCombatEngine.canAffectEntity(owner, e))) {
                    p.hitEntityIds.add(mob.getId());
                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                            p.scaling, p.mv, p.talentFactor, 1.0f, "thoma_fiery_collapse", false, false, true, false);
                }
                continue;
            }

            if (p.kind == ProjectileKind.SIGEWINNE_BUBBLE) {
                // Giant pastel Bolstering Bubblebalm thrown up then bouncing on ground toward enemies up to 5 times!
                p.vy -= 0.048;
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(new DustParticleOptions(0x88ECFF, 1.65f), p.x, p.y, p.z, 4, 0.28, 0.28, 0.28, 0.02);
                world.sendParticles(ParticleTypes.BUBBLE_POP, p.x, p.y, p.z, 2, 0.2, 0.2, 0.2, 0.02);
                BlockPos below = BlockPos.containing(p.x, p.y - 0.35, p.z);
                boolean hitGround = p.vy < 0 && !world.getBlockState(below).isAir() && !world.getBlockState(below).canBeReplaced();
                LivingEntity hitMob = findHitMob(world, owner, p);
                if (hitGround || hitMob != null) {
                    // Bounce! Deal Hydro AoE + heal whole party + steer toward nearest enemy!
                    AbilityVfxEngine.playShockwave(world, p.x, p.y + 0.15, p.z, Element.HYDRO, 3.6f, 0.36f);
                    GenshinSounds.play(world, p.x, p.y, p.z, SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 0.75f, 1.35f);
                    float partyHeal = (float) Math.max(1.5, st.maxHp() * 0.075 * (1.0 + st.healingBonus()));
                    PartyManager.healEntireParty(owner, partyHeal, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(p.x, p.y + 0.6, p.z), 6.2, 3.5, 6.2),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                p.scaling, p.mv, p.talentFactor, 1.0f, "sigewinne_bounce_" + p.bouncesLeft, true, false, false, false);
                    }
                    if (p.bouncesLeft <= 0) {
                        list.remove(p);
                        continue;
                    }
                    p.bouncesLeft--;
                    p.vy = 0.44;
                    LivingEntity next = world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(p.x, p.y, p.z), 14.0, 6.0, 14.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(p.x, p.y, p.z))).orElse(null);
                    if (next != null) {
                        Vec3 to = next.position().subtract(p.x, p.y, p.z);
                        double hLen = Math.hypot(to.x, to.z);
                        if (hLen > 0.2) {
                            p.vx = (to.x / hLen) * 0.38;
                            p.vz = (to.z / hLen) * 0.38;
                        }
                    }
                }
                continue;
            }

            if (p.kind == ProjectileKind.HEIZOU_VACUUM) {
                // Big spinning Anemo ball exploding on 1st hit & pulling nearby enemies inward once!
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(new DustParticleOptions(Element.ANEMO.rgbColor(), 1.9f), p.x, p.y, p.z, 7, 0.45, 0.45, 0.45, 0.04);
                LivingEntity hit = findHitMob(world, owner, p);
                BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
                boolean hitBlock = !world.getBlockState(bp).isAir() && !world.getBlockState(bp).canBeReplaced();
                if (hit != null || hitBlock || p.ageTicks >= p.maxTicks - 1) {
                    Vec3 boom = hit != null ? hit.position().add(0, 0.6, 0) : new Vec3(p.x, p.y, p.z);
                    AbilityVfxEngine.playVortex(world, boom.x, boom.y, boom.z, Element.ANEMO, 6.4f, 0.62f);
                    AbilityVfxEngine.playShockwave(world, boom.x, boom.y, boom.z, Element.ANEMO, 6.4f, 0.48f);
                    GenshinSounds.play(world, boom.x, boom.y, boom.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.0f, 0.85f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(boom, 12.8, 6.0, 12.8),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        Vec3 pull = boom.subtract(mob.position()).scale(0.55);
                        mob.setDeltaMovement(pull.x, Math.max(0.24, pull.y * 0.4), pull.z);
                        mob.syncVelocity = true;
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                p.scaling, p.mv, p.talentFactor, 2.0f, "heizou_q_boom", true, false, true, false);
                    }
                    list.remove(p);
                }
                continue;
            }

            if (p.kind == ProjectileKind.BAIZHU_SNAKE && p.returningToOwner) {
                Vec3 toOwner = owner.position().add(0, 1.1, 0).subtract(p.x, p.y, p.z);
                world.sendParticles(new DustParticleOptions(Element.DENDRO.rgbColor(), 1.45f), p.x, p.y, p.z, 3, 0.1, 0.1, 0.1, 0.01);
                if (toOwner.lengthSqr() <= 2.4) {
                    float partyHeal = (float) Math.max(2.5, st.maxHp() * 0.16 * (1.0 + st.healingBonus()));
                    PartyManager.healEntireParty(owner, partyHeal, false);
                    world.sendParticles(ParticleTypes.HEART, owner.getX(), owner.getY() + 1.4, owner.getZ(), 10, 0.7, 0.4, 0.7, 0.03);
                    GenshinNetworking.broadcastPopup(world, owner.getX(), owner.getY() + 2.0, owner.getZ(),
                            "✦ GOSSAMER SPRITE HEAL!", Element.DENDRO.argbColor(), false, true);
                    list.remove(p);
                    continue;
                }
                Vec3 dir = toOwner.normalize();
                p.vx = dir.x * 0.95; p.vy = dir.y * 0.95; p.vz = dir.z * 0.95;
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                continue;
            }

            if (p.kind == ProjectileKind.MUALANI_BITE_MISSILE) {
                // Overhead Hydro Shark Missile spawned above bitten/marked enemies -> hovers briefly then plunges straight down!
                if (p.ageTicks <= p.riseTicks) {
                    LivingEntity target = resolveTargetWide(world, owner, p, 24.0);
                    if (target != null) {
                        p.x = target.getX();
                        p.z = target.getZ();
                        p.destX = target.getX();
                        p.destY = target.getY() + 0.5;
                        p.destZ = target.getZ();
                    }
                    world.sendParticles(new DustParticleOptions(0x42E6FF, 1.7f), p.x, p.y, p.z, 4, 0.25, 0.25, 0.25, 0.02);
                    continue;
                }
                LivingEntity target = resolveTargetWide(world, owner, p, 24.0);
                double tx = target != null ? target.getX() : p.destX;
                double ty = target != null ? (target.getY() + target.getBbHeight() * 0.45) : p.destY;
                double tz = target != null ? target.getZ() : p.destZ;
                Vec3 to = new Vec3(tx - p.x, ty - p.y, tz - p.z);
                double distSq = to.lengthSqr();
                if (distSq <= 1.35 * 1.35 || p.ageTicks >= p.maxTicks - 1) {
                    Vec3 boom = new Vec3(tx, ty, tz);
                    AbilityVfxEngine.playBurstPillar(world, boom.x, boom.y - 0.3, boom.z, Element.HYDRO, 4.4f, false);
                    AbilityVfxEngine.playShockwave(world, boom.x, boom.y, boom.z, Element.HYDRO, 4.6f, 0.45f);
                    world.sendParticles(ParticleTypes.SPLASH, boom.x, boom.y + 0.3, boom.z, 22, 0.85, 0.5, 0.85, 0.16);
                    GenshinSounds.play(world, boom.x, boom.y, boom.z, SoundEvents.DOLPHIN_SPLASH, SoundSource.PLAYERS, 0.95f, 1.05f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(boom, 7.6, 4.5, 7.6),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                p.scaling, p.mv, p.talentFactor, 1.0f, "mualani_overhead_missile", true, true, false, false);
                    }
                    GenshinNetworking.broadcastPopup(world, boom.x, boom.y + 1.5, boom.z,
                            "🦈 SHARK MISSILE!", Element.HYDRO.argbColor(), false, true);
                    list.remove(p);
                    continue;
                }
                Vec3 dir = to.normalize();
                p.vx = dir.x * 1.25;
                p.vy = dir.y * 1.25;
                p.vz = dir.z * 1.25;
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(new DustParticleOptions(0x36DCFF, 1.8f), p.x, p.y, p.z, 5, 0.18, 0.18, 0.18, 0.02);
                world.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 4, 0.2, 0.2, 0.2, 0.06);
                continue;
            }

            if (p.kind == ProjectileKind.MUALANI_SHARK) {
                // Flies high into the sky during riseTicks, then dives & homes onto enemy from far away (32 blocks) -> massive Hydro AoE explosion!
                if (p.ageTicks <= p.riseTicks) {
                    p.x += p.vx; p.y += p.vy; p.z += p.vz;
                } else {
                    LivingEntity target = resolveTargetWide(world, owner, p, 34.0);
                    if (target != null) {
                        Vec3 aim = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(p.x, p.y, p.z);
                        if (aim.lengthSqr() > 0.04) {
                            Vec3 dir = aim.normalize();
                            p.vx = p.vx * 0.55 + dir.x * 1.15 * 0.45;
                            p.vy = p.vy * 0.55 + dir.y * 1.15 * 0.45;
                            p.vz = p.vz * 0.55 + dir.z * 1.15 * 0.45;
                        }
                    } else {
                        p.vy -= 0.06;
                    }
                    p.x += p.vx; p.y += p.vy; p.z += p.vz;
                }
                world.sendParticles(new DustParticleOptions(0x36DCFF, 1.9f), p.x, p.y, p.z, 6, 0.35, 0.35, 0.35, 0.03);
                world.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 5, 0.35, 0.35, 0.35, 0.08);
                LivingEntity hit = findHitMob(world, owner, p);
                BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
                boolean solid = p.ageTicks > p.riseTicks && !world.getBlockState(bp).isAir() && !world.getBlockState(bp).canBeReplaced();
                if (hit != null || solid || p.ageTicks >= p.maxTicks - 1) {
                    Vec3 boom = hit != null ? hit.position().add(0, 0.5, 0) : new Vec3(p.x, p.y, p.z);
                    AbilityVfxEngine.playBurstPillar(world, boom.x, boom.y, boom.z, Element.HYDRO, 8.2f, true);
                    AbilityVfxEngine.playShockwave(world, boom.x, boom.y + 0.2, boom.z, Element.HYDRO, 8.5f, 0.60f);
                    GenshinSounds.play(world, boom.x, boom.y, boom.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.95f, 0.95f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(boom, 16.0, 6.5, 16.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                p.scaling, p.mv, p.talentFactor, 2.0f, "mualani_shark_boom", true, false, true, true);
                    }
                    GenshinNetworking.broadcastPopup(world, boom.x, boom.y + 2.2, boom.z,
                            "🦈 BOOMSHARKA-LAKA!", Element.HYDRO.argbColor(), true, true);
                    list.remove(p);
                }
                continue;
            }

            if (p.kind == ProjectileKind.DILUC_PHOENIX) {
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(ParticleTypes.FLAME, p.x, p.y + 0.8, p.z, 10, 1.3, 0.8, 1.3, 0.06);
                world.sendParticles(new DustParticleOptions(0xFF5518, 1.85f), p.x, p.y + 0.6, p.z, 8, 1.5, 0.7, 1.5, 0.04);
                AABB hitBox = AABB.ofSize(new Vec3(p.x, p.y + 0.8, p.z), 5.6, 3.8, 5.6);
                if (p.ageTicks % 4 == 0) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, hitBox,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                p.scaling, p.mv, p.talentFactor, 1.0f, "diluc_phoenix_" + (p.ageTicks / 4), true, false, true, false);
                        // Knock enemies forward along Phoenix's flight path!
                        mob.setDeltaMovement(p.vx * 0.75, Math.max(mob.getDeltaMovement().y, 0.25), p.vz * 0.75);
                        mob.syncVelocity = true;
                    }
                }
                continue;
            }

            if (p.kind == ProjectileKind.DIONA_COCKTAIL) {
                p.vy -= 0.055; // Smooth gravity arc
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 3, 0.15, 0.15, 0.15, 0.02);
                BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
                boolean hitSolid = !world.getBlockState(bp).isAir() && !world.getBlockState(bp).canBeReplaced();
                boolean hitMob = !world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(new Vec3(p.x, p.y, p.z), 1.8, 1.8, 1.8),
                        e -> ElementalCombatEngine.canAffectEntity(owner, e)).isEmpty();
                if (hitSolid || hitMob) {
                    deployDionaCryoField(world, p);
                    list.remove(p);
                }
                continue;
            }

            if (p.kind == ProjectileKind.ZHONGLI_METEOR || p.kind == ProjectileKind.CHONGYUN_SWORD || p.kind == ProjectileKind.GANYU_ICICLE) {
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(new DustParticleOptions(p.element.rgbColor(), 1.65f), p.x, p.y, p.z, 4, 0.25, 0.25, 0.25, 0.03);
                if (p.y <= p.destY + 0.35 || p.ageTicks >= p.maxTicks) {
                    if (p.kind == ProjectileKind.ZHONGLI_METEOR) {
                        detonateZhongliMeteor(world, p);
                    } else if (p.kind == ProjectileKind.CHONGYUN_SWORD) {
                        ElementalCombatEngine.freezeWaterLayerAround(world, p.destX, p.destY, p.destZ, 2);
                        AbilityVfxEngine.playShockwave(world, p.destX, p.destY + 0.15, p.destZ, Element.CRYO, 4.0f, 0.42f);
                        GenshinSounds.play(world, p.destX, p.destY, p.destZ, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.95f, 0.85f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(p.destX, p.destY + 0.8, p.destZ), 7.5, 4.2, 7.5),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    p.scaling, p.mv, p.talentFactor, 1.0f, "chongyun_blade_" + p.ageTicks, true, false, p.isBurst, true);
                        }
                    } else { // GANYU_ICICLE
                        ElementalCombatEngine.freezeWaterLayerAround(world, p.destX, p.destY, p.destZ, 2);
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CRYO_SMALL_BURST,
                                p.destX, p.destY + 0.2, p.destZ, 0f, 0f, 3.0f, 0.38f, Element.CRYO.rgbColor(), 0);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(p.destX, p.destY + 0.8, p.destZ), 6.0, 3.8, 6.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    p.scaling, p.mv, p.talentFactor, 1.0f, "ganyu_icicle", false, false, true, false);
                        }
                    }
                    list.remove(p);
                }
                continue;
            }

            // 2. Yaoyao Radish healing ally if player HP < 70%!
            if (p.kind == ProjectileKind.YAOYAO_RADISH && p.ageTicks > p.riseTicks
                    && owner.getHealth() / Math.max(1f, owner.getMaxHealth()) < 0.70f) {
                Vec3 toOwner = owner.position().add(0, 1.1, 0).subtract(p.x, p.y, p.z);
                if (toOwner.lengthSqr() <= 2.25) {
                    float heal = (float) Math.max(1.5, st.maxHp() * 0.08 * (1.0 + st.healingBonus()));
                    owner.heal(heal);
                    CharacterInstance active = data.getActiveCharacter();
                    if (active != null && !active.ko) active.currentHp = owner.getHealth();
                    world.sendParticles(ParticleTypes.HEART, owner.getX(), owner.getY() + 1.4, owner.getZ(), 4, 0.35, 0.25, 0.35, 0.02);
                    PartyManager.syncToClient(owner);
                    list.remove(p);
                    continue;
                }
                Vec3 dir = toOwner.normalize();
                p.vx = p.vx * 0.55 + dir.x * p.speed * 0.45;
                p.vy = p.vy * 0.55 + dir.y * p.speed * 0.45;
                p.vz = p.vz * 0.55 + dir.z * p.speed * 0.45;
                p.x += p.vx; p.y += p.vy; p.z += p.vz;
                world.sendParticles(new DustParticleOptions(Element.DENDRO.rgbColor(), 1.15f), p.x, p.y, p.z, 2, 0.06, 0.06, 0.06, 0.0);
                continue;
            }

            // 3. Homing steering (after optional rise phase for Ningguang Star Jades & Yaoyao Radishes!)
            LivingEntity target = resolveTarget(world, owner, p);
            if (p.ageTicks > p.riseTicks && target != null) {
                Vec3 aim = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(p.x, p.y, p.z);
                double len = aim.length();
                if (len > 0.01) {
                    Vec3 dir = aim.scale(1.0 / len);
                    double turn = (p.kind == ProjectileKind.LISA_ORB) ? 0.22 : 0.42;
                    p.vx = p.vx * (1.0 - turn) + dir.x * p.speed * turn;
                    p.vy = p.vy * (1.0 - turn) + dir.y * p.speed * turn;
                    p.vz = p.vz * (1.0 - turn) + dir.z * p.speed * turn;
                    double curSpd = Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
                    if (curSpd > 0.01) {
                        p.vx = p.vx / curSpd * p.speed;
                        p.vy = p.vy / curSpd * p.speed;
                        p.vz = p.vz / curSpd * p.speed;
                    }
                }
            }
            p.x += p.vx; p.y += p.vy; p.z += p.vz;

            // Crisp colored trace particles
            world.sendParticles(new DustParticleOptions(p.element.rgbColor(), 1.25f), p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.0);
            if (p.kind == ProjectileKind.NINGGUANG_JADE) {
                world.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
            }

            // 4. Collision with enemy (or solid block for non-homing arrows)
            LivingEntity hit = findHitMob(world, owner, p);
            if (hit != null) {
                onProjectileHit(world, owner, data, ci, st, p, hit);
                if ((p.kind == ProjectileKind.HYDRO_MC_DEWDROP || p.kind == ProjectileKind.ORORON_ORB) && p.bouncesLeft > 0) {
                    p.bouncesLeft--;
                    p.hitEntityIds.add(hit.getId());
                    LivingEntity nextTarget = findNextRicochetTarget(world, owner, hit, p.hitEntityIds);
                    if (nextTarget != null) {
                        p.targetEntityId = nextTarget.getId();
                        Vec3 d = nextTarget.position().add(0, nextTarget.getBbHeight() * 0.55, 0).subtract(p.x, p.y, p.z).normalize();
                        p.vx = d.x * p.speed; p.vy = d.y * p.speed; p.vz = d.z * p.speed;
                        continue;
                    }
                }
                if (p.kind == ProjectileKind.BAIZHU_SNAKE) {
                    p.hitEntityIds.add(hit.getId());
                    if (p.bouncesLeft > 0) {
                        p.bouncesLeft--;
                        LivingEntity nextTarget = findNextRicochetTarget(world, owner, hit, p.hitEntityIds);
                        if (nextTarget != null) {
                            p.targetEntityId = nextTarget.getId();
                            Vec3 d = nextTarget.position().add(0, nextTarget.getBbHeight() * 0.55, 0).subtract(p.x, p.y, p.z).normalize();
                            p.vx = d.x * p.speed; p.vy = d.y * p.speed; p.vz = d.z * p.speed;
                            continue;
                        }
                    }
                    p.returningToOwner = true;
                    p.maxTicks = Math.max(p.maxTicks, p.ageTicks + 50);
                    continue;
                }
                if (p.kind == ProjectileKind.CHASCA_SHELL || p.kind == ProjectileKind.CHASCA_SOUL_SHELL) {
                    // AoE explosive Shadowhunt / Radiant Soul-Shell!
                    AbilityVfxEngine.playShockwave(world, hit.getX(), hit.getY() + 0.4, hit.getZ(), p.element, 4.4f, 0.38f);
                    for (LivingEntity splash : world.getEntitiesOfClass(LivingEntity.class,
                            hit.getBoundingBox().inflate(4.0), e -> e != hit && ElementalCombatEngine.canAffectEntity(owner, e))) {
                        ElementalCombatEngine.dealElementalHit(world, owner, splash, ci, st, p.element,
                                p.scaling, p.mv * 0.85, p.talentFactor, 1.0f,
                                p.kind == ProjectileKind.CHASCA_SOUL_SHELL ? "chasca_soul_shell_aoe" : "chasca_shell_aoe",
                                true, true, p.isBurst, false);
                    }
                }
                list.remove(p);
            } else if (p.kind == ProjectileKind.TARTAGLIA_BOW_ULT) {
                BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
                if (!world.getBlockState(bp).isAir() && !world.getBlockState(bp).canBeReplaced()) {
                    detonateTartagliaBowUlt(world, owner, ci, st, p, new Vec3(p.x, p.y, p.z));
                    list.remove(p);
                }
            }
        }
    }

    private static void onProjectileHit(ServerLevel world, ServerPlayer owner, PlayerGenshinData data,
                                        CharacterInstance ci, ComputedStats st, HomingProjectile p, LivingEntity hit) {
        if (p.kind == ProjectileKind.TARTAGLIA_BOW_ULT) {
            detonateTartagliaBowUlt(world, owner, ci, st, p, hit.position().add(0, hit.getBbHeight() * 0.5, 0));
            return;
        }
        ElementalCombatEngine.dealElementalHit(world, owner, hit, ci, st, p.element,
                p.scaling, p.mv, p.talentFactor, p.gauge,
                p.ownerCharId + "_proj_" + p.kind.name(),
                p.kind == ProjectileKind.LISA_ORB || p.kind == ProjectileKind.NINGGUANG_JADE,
                p.kind == ProjectileKind.YANFEI_FIREBALL || p.kind == ProjectileKind.NINGGUANG_JADE,
                p.isBurst, false);

        if (p.kind == ProjectileKind.LISA_ORB) {
            // Apply +1 Conductive stack (max 3) & broadcast immediately so big purple number renders on top of enemy!
            AuraState aura = GenshinAttachments.getAura(hit);
            int stacks = aura.addLisaConductiveStack(1);
            ElementalCombatEngine.syncEntityAura(world, hit, aura);
            GenshinNetworking.broadcastPopup(world, hit.getX(), hit.getY() + hit.getBbHeight() + 0.9, hit.getZ(),
                    "⚡ Conductive ×" + stacks, Element.ELECTRO.argbColor(), false, false);
        } else if (p.kind == ProjectileKind.YANFEI_FIREBALL) {
            int maxSeals = ci.constellation >= 6 ? 4 : 3;
            data.yanfeiSealCount = Math.min(maxSeals, data.yanfeiSealCount + 1);
            data.yanfeiSealTicks = 200;
            PartyManager.syncToClient(owner);
        } else if (p.kind == ProjectileKind.HYDRO_MC_DEWDROP) {
            notifyElementNearDendroLamp(world, hit.position(), Element.HYDRO);
            if (p.bouncesLeft == 4) { // Spawn Sourcewater Droplet on initial hits!
                double ox = hit.getX() + (world.getRandom().nextDouble() - 0.5) * 2.5;
                double oz = hit.getZ() + (world.getRandom().nextDouble() - 0.5) * 2.5;
                spawnPickup(world, PickupKind.SOURCEWATER_DROPLET, owner.getUUID(), ox, hit.getY() + 0.25, oz, 300);
            }
        } else if (p.kind == ProjectileKind.YAOYAO_RADISH) {
            // Splash heal to owner if close!
            if (owner.distanceToSqr(hit) <= 16.0) {
                owner.heal((float) Math.max(1.0, st.maxHp() * 0.04));
            }
        }
    }

    private static void detonateTartagliaBowUlt(ServerLevel world, ServerPlayer owner, CharacterInstance ci,
                                                ComputedStats st, HomingProjectile p, Vec3 impact) {
        AbilityVfxEngine.playBurstPillar(world, impact.x, impact.y, impact.z, Element.HYDRO, 6.2f, false);
        AbilityVfxEngine.playShockwave(world, impact.x, impact.y + 0.2, impact.z, Element.HYDRO, 6.8f, 0.55f);
        GenshinSounds.play(world, impact.x, impact.y, impact.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9f, 1.15f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(impact, 13.0, 6.0, 13.0), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                    p.scaling, p.mv, p.talentFactor, 2.0f, "tartaglia_bow_q", true, false, true, false);
            AuraState a = GenshinAttachments.getAura(mob);
            a.applyRiptide(360);
            ElementalCombatEngine.syncEntityAura(world, mob, a);
        }
        // Authentic Bow Ult perk: refunds 20 Energy!
        ci.addEnergy(20.0f, 1.0);
        PartyManager.syncToClient(owner);
    }

    private static void deployDionaCryoField(ServerLevel world, HomingProjectile p) {
        ServerPlayer owner = world.getServer().getPlayerList().getPlayer(p.ownerUuid);
        if (owner == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
        CharacterInstance ci = data.roster.get("diona");
        if (ci == null) return;
        ComputedStats st = data.computeStats(ci);
        ElementalCombatEngine.freezeWaterLayerAround(world, p.x, p.y, p.z, 3);
        AbilityVfxEngine.playShockwave(world, p.x, p.y + 0.15, p.z, Element.CRYO, 5.8f, 0.55f);
        GenshinSounds.play(world, p.x, p.y, p.z, SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.95f, 1.05f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(new Vec3(p.x, p.y + 0.6, p.z), 11.5, 4.5, 11.5),
                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                    p.scaling, p.mv * 0.65, p.talentFactor, 1.0f, "diona_q_impact", true, false, true, false);
        }
        PersistentField field = new PersistentField(GenshinNetworking.ZONE_DIONA_CRYO_FIELD, owner.getUUID(), "diona",
                Element.CRYO, p.x, p.y, p.z, 5.8f, 240, 40, p.scaling, p.mv * 0.35, p.talentFactor);
        addField(world, field, 1);
        data.dionaBurstTicks = 240;
        PartyManager.syncToClient(owner);
    }

    private static void detonateZhongliMeteor(ServerLevel world, HomingProjectile p) {
        ServerPlayer owner = world.getServer().getPlayerList().getPlayer(p.ownerUuid);
        if (owner == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
        CharacterInstance ci = data.roster.get("zhongli");
        if (ci == null) return;
        ComputedStats st = data.computeStats(ci);
        double hpBonus = st.maxHp() * 0.33;
        // Authentic Zhongli C4 (Topaz, Unbreakable and Fearless): +20% Planet Befall AoE & +2s Petrification!
        boolean hasC4 = ci.constellation >= 4;
        double aoeSize = hasC4 ? 19.2 : 16.0;
        float petrifyGauge = hasC4 ? 4.8f : 3.2f;
        AbilityVfxEngine.playBurstPillar(world, p.destX, p.destY, p.destZ, Element.GEO, hasC4 ? 9.8f : 8.2f, true);
        GenshinSounds.play(world, p.destX, p.destY, p.destZ, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.25f, 0.65f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(new Vec3(p.destX, p.destY + 1.0, p.destZ), aoeSize, 7.5, aoeSize),
                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                    p.scaling + hpBonus, p.mv, p.talentFactor, 4.0f, "zhongli_meteor", true, false, true, true);
            // Authentic Planet Befall Petrification (Freeze-style total stun for 4s, or 6s at C4!)
            AuraState a = GenshinAttachments.getAura(mob);
            a.applyFrozen(petrifyGauge, false);
            ElementalCombatEngine.syncEntityAura(world, mob, a);
        }
        // Authentic Zhongli C2 (Stone, the Cradle of Jade): Planet Befall grants a full Jade Shield!
        if (ci.constellation >= 2) {
            float shieldHp = (float) Math.max(14.0, st.maxHp() * 0.65 + 8.0);
            GenshinAttachments.getAura(owner).grantShield(Element.GEO, shieldHp, 400, "zhongli");
            com.genshincraft.gcsim.GcsimWeaponHooks.onShieldGranted(data, ci);
            AbilityVfxEngine.playShieldDome(world, owner, Element.GEO, 2.8f);
        }
        GenshinNetworking.broadcastPopup(world, p.destX, p.destY + 2.4, p.destZ,
                ci.constellation >= 2 ? "★ PLANET BEFALL (C2 SHIELD)!" : "★ PLANET BEFALL!", Element.GEO.argbColor(), true, true);
    }

    private static LivingEntity resolveTarget(ServerLevel world, ServerPlayer owner, HomingProjectile p) {
        if (p.targetEntityId >= 0) {
            Entity e = world.getEntity(p.targetEntityId);
            if (e instanceof LivingEntity le && le.isAlive() && ElementalCombatEngine.canAffectEntity(owner, le)
                    && !p.hitEntityIds.contains(le.getId())) {
                return le;
            }
        }
        List<LivingEntity> cands = world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(new Vec3(p.x, p.y, p.z), 28.0, 14.0, 28.0),
                e -> ElementalCombatEngine.canAffectEntity(owner, e) && !p.hitEntityIds.contains(e.getId()));
        LivingEntity best = cands.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(p.x, p.y, p.z)))
                .orElse(null);
        if (best != null) p.targetEntityId = best.getId();
        return best;
    }

    private static LivingEntity findHitMob(ServerLevel world, ServerPlayer owner, HomingProjectile p) {
        AABB box = AABB.ofSize(new Vec3(p.x, p.y, p.z), 1.65, 1.8, 1.65);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box,
                e -> ElementalCombatEngine.canAffectEntity(owner, e) && !p.hitEntityIds.contains(e.getId()))) {
            return mob;
        }
        return null;
    }

    private static LivingEntity findNextRicochetTarget(ServerLevel world, ServerPlayer owner, LivingEntity from, Set<Integer> exclude) {
        return world.getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(10.0, 5.0, 10.0),
                        e -> e != from && !exclude.contains(e.getId()) && ElementalCombatEngine.canAffectEntity(owner, e))
                .stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(from)))
                .orElse(null);
    }

    // ==================== PERSISTENT FIELDS TICK ====================

    private static void tickFields(ServerLevel world, String key) {
        List<PersistentField> list = FIELDS.get(key);
        if (list == null || list.isEmpty()) return;
        // Iterate snapshot copy so nested addField() (e.g. Anastasya Spire triggering Stellar Superconduct Star!) NEVER throws ConcurrentModificationException!
        for (PersistentField f : new ArrayList<>(list)) {
            if (!list.contains(f)) continue;
            f.remainingTicks--;
            f.tickAccum++;

            ServerPlayer owner = world.getServer().getPlayerList().getPlayer(f.ownerUuid);
            if (owner == null) {
                if (f.remainingTicks <= 0) removeFieldClean(world, list, f);
                continue;
            }
            PlayerGenshinData data = GenshinAttachments.getPlayerData(owner);
            CharacterInstance ci = data.roster.get(f.ownerCharId);
            ComputedStats st = ci != null ? data.computeStats(ci) : null;

            switch (f.zoneKind) {
                case GenshinNetworking.ZONE_GEO_MC_SPIKE_RING -> {
                    if (f.extraCounter > 0) {
                        f.extraCounter--;
                    } else if (f.placedPlatformBlocks.isEmpty()) {
                        // Spikes have risen: place solid obstacle columns along all 18 spikes (leaving 3 walkable gaps open!)
                        placeGeoSpikeRingObstacles(world, f);
                        GenshinSounds.play(world, f.x, f.y + 0.8, f.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.72f, 0.65f);
                    }
                }
                case GenshinNetworking.ZONE_DENDRO_MC_BURST -> {
                    // Check Pyro fuse explosion
                    if (f.stateFlags == 3) {
                        f.extraCounter--;
                        world.sendParticles(ParticleTypes.FLAME, f.x, f.y + 1.0, f.z, 6, 0.8, 0.8, 0.8, 0.05);
                        if (f.extraCounter <= 0) {
                            AbilityVfxEngine.playBurstPillar(world, f.x, f.y, f.z, Element.PYRO, 7.2f, false);
                            GenshinSounds.play(world, f.x, f.y, f.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0f, 0.9f);
                            if (ci != null && st != null) {
                                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                        AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), 14.0, 5.5, 14.0),
                                        e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                            f.scaling, f.mv * 3.8, f.talentFactor, 2.0f, "dendro_mc_pyro_boom", true, false, true, false);
                                }
                            }
                            removeFieldClean(world, list, f);
                            continue;
                        }
                    } else if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        // Also auto-detect Hydro/Electro/Pyro aura on enemies right inside base-form lamp!
                        List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e));
                        if (f.stateFlags == 0) {
                            for (LivingEntity m : mobs) {
                                AuraState ma = GenshinAttachments.getAuraIfPresent(m);
                                if (ma == null) continue;
                                if (ma.hasAura(Element.HYDRO)) { notifyElementNearDendroLamp(world, m.position(), Element.HYDRO); break; }
                                if (ma.hasAura(Element.ELECTRO)) { notifyElementNearDendroLamp(world, m.position(), Element.ELECTRO); break; }
                                if (ma.hasAura(Element.PYRO)) { notifyElementNearDendroLamp(world, m.position(), Element.PYRO); break; }
                            }
                        }
                        if (!mobs.isEmpty() && f.stateFlags != 3) {
                            LivingEntity primary = mobs.get(world.getRandom().nextInt(mobs.size()));
                            double hitR = (f.stateFlags == 1) ? 4.8 : 2.8;
                            if (f.stateFlags == 1) {
                                // Hydro-affected form: big opening green lotus on hit!
                                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.DENDRO_LOTUS_BLOOM_HIT,
                                        primary.getX(), primary.getY() + 0.25, primary.getZ(), 0f, 0f, (float) hitR, 0.55f, Element.DENDRO.rgbColor(), 0);
                            } else if (f.stateFlags == 2) {
                                // Electro-affected form: instant straight Dendro strike from above!
                                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.DENDRO_SKY_STRIKE,
                                        primary.getX(), primary.getY() + 0.1, primary.getZ(), 0f, 0f, 2.4f, 0.32f, Element.DENDRO.rgbColor(), 0);
                            } else {
                                // Base form: simple Dendro flash!
                                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                                        primary.getX(), primary.getY() + 0.8, primary.getZ(), 0f, 0f, 1.8f, 0.30f, Element.DENDRO.rgbColor(), 0);
                            }
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    primary.getBoundingBox().inflate(hitR), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "dendro_mc_lamp", false, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_HYDRO_MC_VORTEX -> {
                    f.x += f.vx; f.y += f.vy; f.z += f.vz;
                    // Group enemies & rapidly deal periodic Hydro DMG!
                    AABB box = AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.2, 4.5, f.radius * 2.2);
                    List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, box,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    for (LivingEntity mob : mobs) {
                        Vec3 pull = new Vec3(f.x - mob.getX(), 0, f.z - mob.getZ());
                        double d = pull.length();
                        if (d > 0.6) {
                            mob.setDeltaMovement(mob.getDeltaMovement().add(pull.normalize().scale(0.08)));
                            mob.syncVelocity = true;
                        }
                    }
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        notifyElementNearDendroLamp(world, new Vec3(f.x, f.y, f.z), Element.HYDRO);
                        for (LivingEntity mob : mobs) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "hydro_mc_q", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_LISA_ULT_FIELD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e));
                        int hits = ci.constellation >= 4 ? Math.min(3, mobs.size()) : Math.min(1, mobs.size());
                        for (int i = 0; i < hits; i++) {
                            LivingEntity m = mobs.get(world.getRandom().nextInt(mobs.size()));
                            // Lightning arc from floating Rose Lantern (+2.6 blocks) down to enemy!
                            Vec3 from = new Vec3(f.x, f.y + 2.6, f.z);
                            Vec3 to = m.position().add(0, m.getBbHeight() * 0.55, 0);
                            Vec3 diff = to.subtract(from);
                            float yaw = (float) Math.atan2(-diff.x, diff.z);
                            float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CHAIN_LIGHTNING_ARC,
                                    from.x, from.y, from.z, yaw, pitch, (float) Math.max(1.0, diff.length()), 0.28f, Element.ELECTRO.rgbColor(), 0);
                            ElementalCombatEngine.dealElementalHit(world, owner, m, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "lisa_q_zap", false, false, true, false);
                            // Lisa A4: -15% DEF for 10s!
                            if (ci.hasA4Passive()) {
                                GenshinAttachments.getAura(m).applyDefShred("lisa_a4", 0.15, 200);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_FISCHL_OZ -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), 22.0, 10.0, 22.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            Vec3 from = new Vec3(f.x, f.y + 1.45, f.z);
                            Vec3 diff = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(from);
                            f.yawDeg = (float) Math.toDegrees(Math.atan2(-diff.x, diff.z));
                            f.stateFlags = ((int) f.yawDeg) & 0xFFFF;
                            Vec3 dir = diff.normalize();
                            HomingProjectile bolt = new HomingProjectile(
                                    ProjectileKind.FISCHL_BOLT, owner.getUUID(), "fischl", Element.ELECTRO,
                                    from.x, from.y, from.z, dir.x * 1.2, dir.y * 1.2, dir.z * 1.2,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, false, 45);
                            bolt.targetEntityId = target.getId();
                            bolt.speed = 1.25;
                            spawnProjectile(world, bolt);
                            GenshinSounds.play(world, from.x, from.y, from.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.25f, 1.8f);
                        }
                    }
                }
                case GenshinNetworking.ZONE_SUCROSE_BUTTERFLY -> {
                    // Continuously slowly pull nearby enemies inward across Sucrose's wide 9.5-block domain!
                    double pullDiam = Math.max(18.0, f.radius * 2.15);
                    AABB pullBox = AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), pullDiam, 7.0, pullDiam);
                    List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, pullBox,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    for (LivingEntity mob : mobs) {
                        Vec3 d = new Vec3(f.x - mob.getX(), 0, f.z - mob.getZ());
                        if (d.lengthSqr() > 0.4) {
                            mob.setDeltaMovement(mob.getDeltaMovement().add(d.normalize().scale(0.032)));
                            mob.syncVelocity = true;
                        }
                    }
                    if (f.extraCounter > 0) f.extraCounter--; // Flap-harder decay flag
                    f.stateFlags = (f.extraCounter > 0 ? 1 : 0);
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        f.extraCounter = 10; // Flaps harder for 0.5s on proc!
                        f.stateFlags = 1;
                        // Wind-up blow effect!
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SUCROSE_WIND_UP,
                                f.x, f.y + 0.15, f.z, 0f, 0f, f.radius, 0.52f, f.element.rgbColor(), 0);
                        GenshinSounds.play(world, f.x, f.y + 1.0, f.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.65f, 1.25f);
                        for (LivingEntity mob : mobs) {
                            if (mob.distanceToSqr(f.x, f.y, f.z) <= f.radius * f.radius) {
                                // Send airborne ~0.5 block every tick!
                                mob.setDeltaMovement(mob.getDeltaMovement().x, Math.max(mob.getDeltaMovement().y, 0.34), mob.getDeltaMovement().z);
                                mob.syncVelocity = true;
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "sucrose_q_tick", true, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_DIONA_CRYO_FIELD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        ElementalCombatEngine.freezeWaterLayerAround(world, f.x, f.y, f.z, 3);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "diona_q_dot", false, false, true, false);
                        }
                        if (owner.distanceToSqr(f.x, f.y, f.z) <= f.radius * f.radius) {
                            float heal = (float) Math.max(1.2, st.maxHp() * 0.065 * (1.0 + st.healingBonus()));
                            owner.heal(heal);
                            if (data.getActiveCharacter() != null && !data.getActiveCharacter().ko) {
                                data.getActiveCharacter().currentHp = owner.getHealth();
                            }
                            if (ci.constellation >= 6) {
                                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("diona_c6_em", "diona", true, true, null,
                                        GcsimBuffEngine.AttackKind.ANY, 50).em(200.0));
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_ROSARIA_SPEAR_FIELD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        ElementalCombatEngine.freezeWaterLayerAround(world, f.x, f.y, f.z, 3);
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.15, f.z, Element.CRYO, f.radius, 0.45f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "rosaria_q_pulse", true, false, true, false);
                            if (ci.constellation >= 6) {
                                GenshinAttachments.getAura(mob).applyNamedResShred("rosaria_c6", Element.PHYSICAL, 0.20, 200);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_JEAN_DANDELION_FIELD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        // Rapid Anemo ticks + Sunfire self-swirl + healing!
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "jean_q_tick", true, false, true, false);
                        }
                        if (owner.distanceToSqr(f.x, f.y, f.z) <= f.radius * f.radius) {
                            float heal = (float) Math.max(1.0, st.totalAtk() * 0.12 * (1.0 + st.healingBonus()));
                            owner.heal(heal);
                            if (data.getActiveCharacter() != null && !data.getActiveCharacter().ko) {
                                data.getActiveCharacter().currentHp = owner.getHealth();
                            }
                            // Authentic Sunfire Jean self-swirl: swirls self-applied Pyro (Bennett Q!) / Hydro / Electro / Cryo onto all enemies in field!
                            AuraState ownerAura = GenshinAttachments.getAura(owner);
                            Element sunfireEl = null;
                            for (Element cand : new Element[]{Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO, Element.ABYSS}) {
                                if (ownerAura.hasAura(cand)) {
                                    sunfireEl = cand;
                                    break;
                                }
                            }
                            if (sunfireEl != null) {
                                ownerAura.consumeAura(sunfireEl, 0.5f);
                                ElementalCombatEngine.syncEntityAura(world, owner, ownerAura);
                                AbilityVfxEngine.playShockwave(world, owner.getX(), owner.getY() + 0.35, owner.getZ(), sunfireEl, f.radius * 0.85f, 0.42f);
                                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                        AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                        e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, sunfireEl,
                                            f.scaling, f.mv * 0.65, f.talentFactor, 1.0f, "jean_sunfire_" + sunfireEl.id(), true, false, true, false);
                                }
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_MONA_PHANTOM -> {
                    // Constantly taunts nearby enemies toward Mona's chibi hologram!
                    AABB tauntBox = AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), 12.0, 5.0, 12.0);
                    List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, tauntBox,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    if (f.tickAccum % 8 == 0) {
                        for (LivingEntity m : mobs) {
                            if (m instanceof Mob mob && !GenshinAttachments.getAura(mob).isFrozen()) {
                                mob.setTarget(null);
                                mob.getNavigation().moveTo(f.x, f.y, f.z, 1.15);
                            }
                        }
                    }
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        notifyElementNearDendroLamp(world, new Vec3(f.x, f.y, f.z), Element.HYDRO);
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.HYDRO, f.radius, 0.35f);
                        for (LivingEntity mob : mobs) {
                            if (mob.distanceToSqr(f.x, f.y, f.z) <= f.radius * f.radius) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "mona_e_dot", false, false, false, false);
                            }
                        }
                    }
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        // Final Phantom Shatter burst!
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.3, f.z, Element.HYDRO, f.radius + 1.2f, 0.5f);
                        for (LivingEntity mob : mobs) {
                            if (mob.distanceToSqr(f.x, f.y, f.z) <= (f.radius + 1.5) * (f.radius + 1.5)) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                        f.scaling, f.mv * 2.8, f.talentFactor, 1.0f, "mona_e_boom", true, false, false, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_VENTI_BLACK_HOLE -> {
                    // Wide 12-block Anemo Black Hole pull!
                    AABB pullBox = AABB.ofSize(new Vec3(f.x, f.y + 1.5, f.z), 24.0, 10.0, 24.0);
                    List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, pullBox,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    for (LivingEntity mob : mobs) {
                        Vec3 toCenter = new Vec3(f.x - mob.getX(), (f.y + 1.6) - mob.getY(), f.z - mob.getZ());
                        double d = toCenter.length();
                        if (d > 0.7 && d <= 12.5) {
                            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.65).add(toCenter.normalize().scale(0.24)));
                            mob.syncVelocity = true;
                        }
                    }
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        for (LivingEntity mob : mobs) {
                            if (mob.distanceToSqr(f.x, f.y + 1.4, f.z) <= f.radius * f.radius) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "venti_q_vortex", false, false, true, false);
                                if (f.element != Element.ANEMO) {
                                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, f.element,
                                            f.scaling, f.mv * 0.55, f.talentFactor, 1.0f, "venti_q_abs", false, false, true, false);
                                } else {
                                    AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                                    if (ma != null) {
                                        for (Element cand : new Element[]{Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO}) {
                                            if (ma.hasAura(cand)) { f.element = cand; f.stateFlags = cand.ordinal(); break; }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_VENTI_UPDRAFT -> {
                    // Long-staying Anemo updraft area: jump high & descend slowly!
                    double dx = owner.getX() - f.x;
                    double dz = owner.getZ() - f.z;
                    if (dx * dx + dz * dz <= f.radius * f.radius && owner.getY() >= f.y - 1.0 && owner.getY() <= f.y + 12.0) {
                        owner.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 35, 0, true, false));
                        if (!owner.onGround() && !owner.isShiftKeyDown()) {
                            Vec3 v = owner.getDeltaMovement();
                            if (owner.getY() < f.y + 8.5 && v.y < 0.42) {
                                owner.setDeltaMovement(v.x, Math.min(0.45, v.y + 0.14), v.z);
                                owner.syncVelocity = true;
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_KLEE_MINE -> {
                    List<LivingEntity> hit = world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(f.x, f.y + 0.4, f.z), 2.4, 2.2, 2.4),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    if (!hit.isEmpty() || f.remainingTicks <= 0) {
                        if (ci != null && st != null) {
                            AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.PYRO, 3.0f, 0.35f);
                            GenshinSounds.play(world, f.x, f.y, f.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.65f, 1.35f);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    AABB.ofSize(new Vec3(f.x, f.y + 0.4, f.z), 5.6, 3.2, 5.6),
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "klee_mine", true, false, false, false);
                            }
                        }
                        removeFieldClean(world, list, f);
                        continue;
                    }
                }
                case GenshinNetworking.ZONE_ALBEDO_ISOTOMA -> {
                    if (f.extraCounter > 0) f.extraCounter--; // Blossom ICD
                    // Solid block flower elevator! Waits a short delay (~0.7s = 14 ticks standing on flower) before rising;
                    // once lifted, STAYS UP at +4 blocks with a solid Barrier platform underneath so you stand solidly & CANNOT plunge through!
                    double dx = owner.getX() - f.x;
                    double dz = owner.getZ() - f.z;
                    int liftStep = f.stateFlags & 0xFF;
                    boolean onFlower = dx * dx + dz * dz <= 1.75 * 1.75
                            && owner.getY() >= f.y - 0.5 && owner.getY() <= f.y + 5.6;
                    if (onFlower && liftStep < 40) {
                        if (liftStep == 0 && f.standDelayTicks < 14) {
                            f.standDelayTicks++;
                            if (f.standDelayTicks == 1 || f.standDelayTicks == 7) {
                                world.sendParticles(new DustParticleOptions(Element.GEO.rgbColor(), 1.25f),
                                        f.x, f.y + 0.15, f.z, 6, 0.75, 0.08, 0.75, 0.01);
                            }
                        } else {
                            liftStep = Math.min(40, liftStep + 4);
                            f.stateFlags = liftStep;
                        }
                    } else if (!onFlower && liftStep == 0) {
                        f.standDelayTicks = 0;
                    }
                    // Stays lifted once raised (never drops back down!)
                    int liftedBlocks = (int) Math.round((liftStep / 40.0) * 4.0);
                    int blockY = (int) Math.floor(f.y) + liftedBlocks;
                    if (liftedBlocks > 0) {
                        syncAlbedoPlatformBlocks(world, f, blockY - 1);
                    }
                    double standY = liftedBlocks > 0 ? (double) blockY : f.y;
                    if (onFlower && liftStep > 0 && liftStep < 40 && owner.getY() < standY + 0.15) {
                        owner.teleportTo(owner.getX(), standY + 0.05, owner.getZ());
                        owner.fallDistance = 0f;
                    }
                }
                case GenshinNetworking.ZONE_XIANGLING_GUOBA -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), 12.0, 5.0, 12.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            Vec3 diff = target.position().subtract(f.x, f.y, f.z);
                            f.yawDeg = (float) Math.toDegrees(Math.atan2(-diff.x, diff.z));
                            f.stateFlags = ((int) f.yawDeg) & 0xFFFF;
                            Vec3 dir = new Vec3(diff.x, 0, diff.z).normalize();
                            // Flame breath cone facing enemy!
                            for (int s = 1; s <= 7; s++) {
                                world.sendParticles(ParticleTypes.FLAME, f.x + dir.x * s * 0.65, f.y + 0.65, f.z + dir.z * s * 0.65, 3, 0.25, 0.2, 0.25, 0.03);
                            }
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    AABB.ofSize(new Vec3(f.x + dir.x * 2.5, f.y + 0.8, f.z + dir.z * 2.5), 5.2, 3.2, 5.2),
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "guoba_fire", true, false, false, false);
                                if (ci.constellation >= 1) {
                                    GenshinAttachments.getAura(mob).applyNamedResShred("xiangling_c1", Element.PYRO, 0.15, 120);
                                }
                            }
                        }
                    }
                    if (f.remainingTicks <= 0) {
                        // Drop Xiangling's Chili Pepper on ground for +10% ATK pickup!
                        spawnPickup(world, PickupKind.GUOBA_CHILI, owner.getUUID(), f.x, f.y + 0.1, f.z, 240);
                    }
                }
                case GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN -> {
                    // 1. Block hostile projectiles (with Jade Screen's own HP!) while letting players & mobs walk through freely!
                    AABB screenBox = AABB.ofSize(new Vec3(f.x, f.y + 2.3, f.z), 6.8, 4.8, 6.8);
                    for (Projectile proj : world.getEntitiesOfClass(Projectile.class, screenBox, Entity::isAlive)) {
                        if (proj.getOwner() != null && proj.getOwner().getUUID().equals(owner.getUUID())) continue;
                        // Check thin plane distance perpendicular to Jade Screen facing!
                        double rad = Math.toRadians(f.yawDeg);
                        double nx = -Math.sin(rad), nz = Math.cos(rad);
                        double perpDist = Math.abs((proj.getX() - f.x) * nx + (proj.getZ() - f.z) * nz);
                        if (perpDist <= 1.35) {
                            world.sendParticles(new DustParticleOptions(Element.GEO.rgbColor(), 1.5f), proj.getX(), proj.getY(), proj.getZ(), 10, 0.25, 0.25, 0.25, 0.04);
                            GenshinSounds.play(world, proj.getX(), proj.getY(), proj.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.4f);
                            proj.discard();
                            f.hp -= 3.5f;
                            if (f.hp <= 0f) {
                                f.remainingTicks = 0;
                                break;
                            }
                        }
                    }
                    // 2. Passing through Jade Screen grants +15% Geo DMG Bonus for 10s (authentic A4 Strategic Reserve!)
                    if (owner.distanceToSqr(f.x, f.y + 1.4, f.z) <= 3.2 * 3.2) {
                        data.ningguangPassThroughBuffTicks = 200;
                        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("ningguang_jade_screen_geo", "ningguang", true, true,
                                Element.GEO, GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.15));
                    }
                }
                case GenshinNetworking.ZONE_CHONGYUN_FROST_FIELD -> {
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        // A4 Rimechaser Blade: when Chongyun E ends, drop 1 giant Cryo claymore onto nearest enemy!
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.2, 5.0, f.radius * 2.2),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        Vec3 dst = target != null ? target.position() : new Vec3(f.x, f.y, f.z);
                        HomingProjectile blade = new HomingProjectile(
                                ProjectileKind.CHONGYUN_SWORD, owner.getUUID(), "chongyun", Element.CRYO,
                                dst.x + 1.8, dst.y + 6.5, dst.z + 1.2, -0.22, -0.82, -0.15,
                                f.scaling, 1.50, f.talentFactor, 1.0f, false, 12);
                        blade.destX = dst.x; blade.destY = dst.y; blade.destZ = dst.z;
                        blade.hasFixedDest = true;
                        spawnProjectile(world, blade);
                    }
                }
                case GenshinNetworking.ZONE_YAOYAO_YUEGUI -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 16.0, 8.0, 16.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        HomingProjectile radish = new HomingProjectile(
                                ProjectileKind.YAOYAO_RADISH, owner.getUUID(), "yaoyao", Element.DENDRO,
                                f.x, f.y + 0.85, f.z,
                                (world.getRandom().nextDouble() - 0.5) * 0.25, 0.45, (world.getRandom().nextDouble() - 0.5) * 0.25,
                                f.scaling, f.mv, f.talentFactor, 1.0f, false, 60);
                        radish.riseTicks = 7;
                        radish.speed = 0.85;
                        if (target != null) radish.targetEntityId = target.getId();
                        spawnProjectile(world, radish);
                    }
                }
                case GenshinNetworking.ZONE_KEQING_ULT_ARENA -> {
                    // Keep Keqing invulnerable throughout her Starward Sword flurry!
                    owner.setInvulnerableTime(10);
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        f.extraCounter++;
                        boolean isFinal = (f.remainingTicks <= f.intervalTicks);
                        if (isFinal) {
                            // Final massive horizontal-diagonal Electro splash cut across full 10.5-block arena!
                            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KEQING_FINAL_SLASH,
                                    f.x, f.y + 1.2, f.z, (float) Math.toRadians(-owner.getYRot()), 0f, f.radius, 0.62f, Element.ELECTRO.rgbColor(), 0);
                            GenshinSounds.play(world, f.x, f.y + 1.0, f.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.35f);
                        } else {
                            // 4 simultaneous dense intersecting Electro Keqing clone slashes across the arena!
                            for (int s = 0; s < 4; s++) {
                                float randYaw = (float) (world.getRandom().nextDouble() * Math.PI * 2.0);
                                double dist = 1.0 + world.getRandom().nextDouble() * (f.radius * 0.65);
                                double ox = f.x + Math.cos(randYaw) * dist;
                                double oz = f.z + Math.sin(randYaw) * dist;
                                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KEQING_CLONE_SLASH,
                                        ox, f.y + 0.65 + world.getRandom().nextDouble() * 1.8, oz,
                                        randYaw + (s * 0.78f), 0f, f.radius * 0.85f, 0.42f, Element.ELECTRO.rgbColor(), f.extraCounter * 4 + s);
                            }
                            GenshinSounds.play(world, f.x, f.y + 1.0, f.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.75f, 1.55f);
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, isFinal ? f.mv * 3.2 : f.mv, f.talentFactor, 1.0f,
                                    isFinal ? "keqing_q_final" : "keqing_q_cut", isFinal, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ZHONGLI_STELE -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        // Pulse from Stone Stele itself AND resonate with EVERY nearby Geo Construct!
                        pulseZhongliGeoResonance(world, owner, ci, st, f.x, f.y, f.z, f.scaling, f.mv, f.talentFactor);
                        // 1) Resonate with Geo Traveler Constructs!
                        List<GeoConstructRecord> gcs = GEO_CONSTRUCTS.get(key);
                        if (gcs != null) {
                            for (GeoConstructRecord g : gcs) {
                                if (distSqXZ(g.cx, g.cz, f.x, f.z) <= 14.0 * 14.0) {
                                    pulseZhongliGeoResonance(world, owner, ci, st, g.cx, g.cy - 0.5, g.cz, f.scaling, f.mv, f.talentFactor);
                                }
                            }
                        }
                        // 2) Resonate with Albedo Isotoma, Ningguang Jade Screen, Geo Traveler Spike Ring, and 2nd Zhongli Stele!
                        for (PersistentField other : list) {
                            if (other == f || other.remainingTicks <= 0) continue;
                            if (other.zoneKind == GenshinNetworking.ZONE_ALBEDO_ISOTOMA
                                    || other.zoneKind == GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN
                                    || other.zoneKind == GenshinNetworking.ZONE_ITTO_USHI
                                    || other.zoneKind == GenshinNetworking.ZONE_GEO_MC_SPIKE_RING
                                    || other.zoneKind == GenshinNetworking.ZONE_ZHONGLI_STELE) {
                                if (distSqXZ(other.x, other.z, f.x, f.z) <= 14.0 * 14.0) {
                                    pulseZhongliGeoResonance(world, owner, ci, st, other.x, other.y, other.z, f.scaling, f.mv, f.talentFactor);
                                }
                            }
                        }
                    }
                }
                    case GenshinNetworking.ZONE_GANYU_CRYO_DOMAIN -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.5, f.z), f.radius * 2.0, 6.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e));
                        double tx, ty, tz;
                        if (!mobs.isEmpty()) {
                            LivingEntity m = mobs.get(world.getRandom().nextInt(mobs.size()));
                            tx = m.getX(); ty = m.getY(); tz = m.getZ();
                        } else {
                            double a = world.getRandom().nextDouble() * Math.PI * 2.0;
                            double r = world.getRandom().nextDouble() * (f.radius * 0.85);
                            tx = f.x + Math.cos(a) * r; ty = f.y; tz = f.z + Math.sin(a) * r;
                        }
                        HomingProjectile icicle = new HomingProjectile(
                                ProjectileKind.GANYU_ICICLE, owner.getUUID(), "ganyu", Element.CRYO,
                                tx, ty + 7.0, tz, 0.0, -0.95, 0.0,
                                f.scaling, f.mv, f.talentFactor, 1.0f, true, 12);
                        icicle.destX = tx; icicle.destY = ty; icicle.destZ = tz;
                        icicle.hasFixedDest = true;
                        spawnProjectile(world, icicle);
                    }
                }
                // ==================== STAGE 2-4 NEW FIELDS ====================
                case GenshinNetworking.ZONE_SHENHE_BURST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        ElementalCombatEngine.freezeWaterLayerAround(world, f.x, f.y, f.z, 3);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            AuraState ma = GenshinAttachments.getAura(mob);
                            ma.applyNamedResShred("shenhe_q", Element.CRYO, 0.15, 80);
                            ma.applyNamedResShred("shenhe_q", Element.PHYSICAL, 0.15, 80);
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "shenhe_q_dot", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_SAYU_DARUMA -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        float hpRatio = owner.getHealth() / Math.max(1f, owner.getMaxHealth());
                        double c6HealEm = ci.constellation >= 6 ? (st.em() * 0.015) : 0.0;
                        double c6AtkScale = ci.constellation >= 6 ? Math.min(4.0, st.em() * 0.002) : 0.0;
                        if (hpRatio < 0.72f || ci.constellation >= 1) {
                            float heal = (float) Math.max(1.8, (st.totalAtk() * 0.16 + st.em() * 0.008 + c6HealEm) * (1.0 + st.healingBonus()));
                            PartyManager.healCharacter(owner, data.getActiveCharacter(), heal, false);
                            world.sendParticles(ParticleTypes.HEART, owner.getX(), owner.getY() + 1.4, owner.getZ(), 4, 0.4, 0.3, 0.4, 0.02);
                        }
                        if (hpRatio >= 0.70f || ci.constellation >= 1) {
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                        f.scaling, f.mv * (1.0 + c6AtkScale * 0.45), f.talentFactor, 1.0f, "sayu_daruma", false, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_SARA_FEATHER_ORB -> {
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        detonateSaraFeatherOrb(world, owner, f, ci, st);
                    }
                }
                case GenshinNetworking.ZONE_GOROU_BANNER -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        if (distSqXZ(owner.getX(), owner.getZ(), f.x, f.z) <= f.radius * f.radius) {
                            int geoCount = 0;
                            for (int pi = 0; pi < 4; pi++) {
                                if (data.getPartyCharacter(pi).def().element() == Element.GEO) geoCount++;
                            }
                            // Authentic 1/2/3 Geo Tiered Buffs + C6 Geo CRIT DMG (+10/20/40%)!
                            double defPct = geoCount >= 1 ? 0.25 : 0.12;
                            double geoDmg = geoCount >= 3 ? 0.15 : 0.0;
                            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gorou_banner_def", "gorou", true, true, null,
                                    GcsimBuffEngine.AttackKind.ANY, 50).defPct(defPct));
                            if (geoDmg > 0.0) {
                                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gorou_3geo_dmg", "gorou", true, true, Element.GEO,
                                        GcsimBuffEngine.AttackKind.ANY, 50).dmgBonus(geoDmg));
                            }
                            if (ci.constellation >= 6 && geoCount >= 1) {
                                double c6Cd = geoCount >= 3 ? 0.40 : (geoCount == 2 ? 0.20 : 0.10);
                                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gorou_c6_geo_cd", "gorou", true, true, Element.GEO,
                                        GcsimBuffEngine.AttackKind.ANY, 50).critDmg(c6Cd));
                            }
                            // Authentic C4 Lapping Hound: heals active character inside Q when >=2 Geo!
                            if (ci.constellation >= 4 && geoCount >= 2 && data.gorouQMovingTicks > 0) {
                                float gHeal = (float) Math.max(1.2, st.totalDef() * 0.18 * (1.0 + st.healingBonus()));
                                PartyManager.healCharacter(owner, data.getActiveCharacter(), gHeal, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_KUKI_ULT_KNIVES -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "kuki_q_knife", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_KIRARA_MINE -> {
                    List<LivingEntity> stepped = world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(f.x, f.y + 0.4, f.z), 2.5, 2.2, 2.5),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    if (!stepped.isEmpty() || f.remainingTicks <= 0) {
                        if (ci != null && st != null) {
                            AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.DENDRO, 3.6f, 0.36f);
                            GenshinSounds.play(world, f.x, f.y, f.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.55f, 1.45f);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    AABB.ofSize(new Vec3(f.x, f.y + 0.5, f.z), 6.4, 3.4, 6.4),
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "kirara_mine", true, false, true, false);
                            }
                        }
                        removeFieldClean(world, list, f);
                        continue;
                    }
                }
                case GenshinNetworking.ZONE_KAZUHA_ULT_WALL -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        // Vibrant full-area Anemo + swirling Autumn Maple Leaf burst VFX on EVERY damage tick!
                        Element pulseEl = f.element != null ? f.element : Element.ANEMO;
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KAZUHA_MAPLE_PULSE,
                                f.x, f.y + 0.25, f.z, (float) (world.getGameTime() * 0.15), 0f, f.radius, 0.68f, pulseEl.rgbColor(), f.extraCounter++);
                        world.sendParticles(new DustParticleOptions(Element.ANEMO.rgbColor(), 1.6f), f.x, f.y + 1.4, f.z, 22, f.radius * 0.55, 1.1, f.radius * 0.55, 0.05);
                        world.sendParticles(new DustParticleOptions(0xFF6B38, 1.5f), f.x, f.y + 1.6, f.z, 18, f.radius * 0.55, 1.2, f.radius * 0.55, 0.04);
                        GenshinSounds.play(world, f.x, f.y + 1.0, f.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.72f, 1.15f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.5, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "kazuha_q_tick", true, false, true, false);
                            if (f.element != Element.ANEMO) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, f.element,
                                        f.scaling, f.mv * 0.45, f.talentFactor, 1.0f, "kazuha_q_abs", true, false, true, false);
                            } else {
                                AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                                if (ma != null) {
                                    for (Element cand : new Element[]{Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO}) {
                                        if (ma.hasAura(cand)) { f.element = cand; f.stateFlags = cand.ordinal(); break; }
                                    }
                                }
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_KOKOMI_MEDUSA -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        // Big water ripple expanding across the entire Medusa AoE every tick!
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KOKOMI_RIPPLE,
                                f.x, f.y + 0.14, f.z, 0f, 0f, f.radius, 0.65f, Element.HYDRO.rgbColor(), 0);
                        notifyElementNearDendroLamp(world, new Vec3(f.x, f.y, f.z), Element.HYDRO);
                        if (distSqXZ(owner.getX(), owner.getZ(), f.x, f.z) <= f.radius * f.radius) {
                            float heal = (float) Math.max(2.0, st.maxHp() * 0.11 * (1.0 + st.healingBonus()));
                            PartyManager.healCharacter(owner, data.getActiveCharacter(), heal, false);
                            world.sendParticles(ParticleTypes.HEART, owner.getX(), owner.getY() + 1.4, owner.getZ(), 4, 0.4, 0.3, 0.4, 0.02);
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.8, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "kokomi_jelly", true, false, false, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_AYATO_BURST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e));
                        if (!mobs.isEmpty()) {
                            LivingEntity m = mobs.get(world.getRandom().nextInt(mobs.size()));
                            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.AYATO_LOTUS_HIT,
                                    m.getX(), m.getY() + 0.25, m.getZ(), 0f, 0f, 2.8f, 0.50f, Element.HYDRO.rgbColor(), 0);
                            for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                                    m.getBoundingBox().inflate(3.0), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, near, ci, st, Element.HYDRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "ayato_q_bloom", false, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_MIZUKI_CLOUD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y, f.z), 18.0, 8.0, 18.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            Vec3 dir = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(f.x, f.y + 2.2, f.z).normalize();
                            HomingProjectile bolt = new HomingProjectile(
                                    ProjectileKind.MIZUKI_ANEMO_BOLT, owner.getUUID(), "mizuki", Element.ANEMO,
                                    f.x, f.y + 2.2, f.z, dir.x * 0.9, dir.y * 0.9, dir.z * 0.9,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, true, 55);
                            bolt.speed = 0.92;
                            bolt.targetEntityId = target.getId();
                            spawnProjectile(world, bolt);
                        }
                    }
                }
                case GenshinNetworking.ZONE_COLLEI_BURST -> {
                    // Ticks 2x faster (12 ticks = 0.6s), popping Cuilein-Anbar up at a random spot inside the circle every tick!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        double a = world.getRandom().nextDouble() * Math.PI * 2.0;
                        double r = world.getRandom().nextDouble() * (f.radius * 0.72);
                        int offX = (int) Math.round(Math.cos(a) * r * 10.0);
                        int offZ = (int) Math.round(Math.sin(a) * r * 10.0);
                        f.stateFlags = ((offX & 0xFF) << 8) | (offZ & 0xFF); // Client pops Cuilein-Anbar at (cx+offX/10, cz+offZ/10)!
                        double px = f.x + offX * 0.1, pz = f.z + offZ * 0.1;
                        AbilityVfxEngine.playShockwave(world, px, f.y + 0.15, pz, Element.DENDRO, 2.2f, 0.30f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.9, f.z), f.radius * 2.0, 4.2, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "collei_q_kitty", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_DORI_TEAPOT -> {
                    // Connects teapot and active player with continuous Electro chain lightning; ANY enemy touching segment takes Electro DoT!
                    f.stateFlags = owner.getId();
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        Vec3 a = new Vec3(f.x, f.y + 0.9, f.z);
                        Vec3 b = owner.position().add(0, 1.05, 0);
                        if (a.distanceToSqr(b) <= 18.0 * 18.0) {
                            data.getActiveCharacter().addEnergy(2.2f, 1.0);
                            float heal = (float) Math.max(1.2, st.maxHp() * 0.065 * (1.0 + st.healingBonus()));
                            PartyManager.healCharacter(owner, data.getActiveCharacter(), heal, false);
                            AABB lineBox = new AABB(a, b).inflate(1.65);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, lineBox,
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                if (distPointToSegmentSq(mob.position().add(0, mob.getBbHeight() * 0.5, 0), a, b) <= 1.85 * 1.85) {
                                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                            f.scaling, f.mv, f.talentFactor, 1.0f, "dori_tether", false, false, true, false);
                                }
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_LAYLA_BURST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.4, 8.0, f.radius * 2.4),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            Vec3 sp = new Vec3(f.x, f.y + 2.7, f.z);
                            Vec3 dir = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(sp).normalize();
                            HomingProjectile star = new HomingProjectile(
                                    ProjectileKind.LAYLA_STAR_BOLT, owner.getUUID(), "layla", Element.CRYO,
                                    sp.x, sp.y, sp.z, dir.x * 0.88, dir.y * 0.88, dir.z * 0.88,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, true, 55);
                            star.speed = 0.92;
                            star.targetEntityId = target.getId();
                            spawnProjectile(world, star);
                        }
                    }
                }
                case GenshinNetworking.ZONE_TIGHNARI_CHAOS -> {
                    // Big Dendro circle with floating pollen where non-boss enemies LOSE AGGRO and wander aimlessly in circles!
                    if (f.tickAccum % 4 == 0) {
                        world.sendParticles(new DustParticleOptions(Element.DENDRO.rgbColor(), 1.35f),
                                f.x, f.y + 1.2, f.z, 8, f.radius * 0.6, 0.9, f.radius * 0.6, 0.02);
                    }
                    if (f.tickAccum >= 8) {
                        f.tickAccum = 0;
                        for (LivingEntity m : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e) && !ElementalCombatEngine.isFreezeImmune(e))) {
                            if (m instanceof Mob mob && !GenshinAttachments.getAura(mob).isFrozen()) {
                                mob.setTarget(null);
                                double ang = (world.getGameTime() * 0.14 + mob.getId() * 1.3) % (Math.PI * 2.0);
                                mob.getNavigation().moveTo(f.x + Math.cos(ang) * 2.8, f.y, f.z + Math.sin(ang) * 2.8, 0.85);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_ALHAITHAM_OCTAGON -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        float ang = (float) (world.getRandom().nextDouble() * Math.PI * 2.0);
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.ALHAITHAM_LASER_SLASH,
                                f.x, f.y + 1.4, f.z, ang, 0f, f.radius, 0.40f, Element.DENDRO.rgbColor(), f.extraCounter++);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.5, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "alhaitham_q_laser", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_DEHYA_SANCTUM -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.PYRO, f.radius * 0.85f, 0.35f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "dehya_sanctum", false, false, false, true);
                        }
                    }
                }
                case GenshinNetworking.ZONE_LYNETTE_HAT -> {
                    AABB hatBox = AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 14.0, 6.0, 14.0);
                    List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class, hatBox,
                            e -> ElementalCombatEngine.canAffectEntity(owner, e));
                    if (f.tickAccum % 10 == 0) {
                        for (LivingEntity m : mobs) {
                            if (m instanceof Mob mob && !GenshinAttachments.getAura(mob).isFrozen()) {
                                mob.setTarget(null);
                                mob.getNavigation().moveTo(f.x, f.y, f.z, 1.1);
                            }
                        }
                    }
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = mobs.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            if (f.element == Element.ANEMO) {
                                AuraState ma = GenshinAttachments.getAuraIfPresent(target);
                                if (ma != null) {
                                    for (Element cand : new Element[]{Element.CRYO, Element.PYRO, Element.HYDRO, Element.ELECTRO}) {
                                        if (ma.hasAura(cand)) { f.element = cand; f.stateFlags = cand.ordinal(); break; }
                                    }
                                }
                            }
                            Vec3 dir = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(f.x, f.y + 1.6, f.z).normalize();
                            HomingProjectile shot = new HomingProjectile(
                                    ProjectileKind.LYNETTE_SHOT, owner.getUUID(), "lynette", f.element,
                                    f.x, f.y + 1.6, f.z, dir.x * 0.95, dir.y * 0.95, dir.z * 0.95,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, true, 50);
                            shot.speed = 0.98;
                            shot.targetEntityId = target.getId();
                            spawnProjectile(world, shot);
                        }
                    }
                }
                case GenshinNetworking.ZONE_CHARLOTTE_BURST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        if (distSqXZ(owner.getX(), owner.getZ(), f.x, f.z) <= f.radius * f.radius) {
                            float heal = (float) Math.max(1.5, st.totalAtk() * 0.14 * (1.0 + st.healingBonus()));
                            PartyManager.healEntireParty(owner, heal, false);
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            AbilityVfxEngine.playCameraLockMark(world, mob, Element.CRYO);
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "charlotte_q_flash", true, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_FURINA_SALON -> {
                    // 3 Salon Members follow player around, and when they spot an enemy within 18 blocks they physically fly over to attack!
                    int idx = f.stateFlags & 0x3;
                    double baseAng = world.getGameTime() * 0.08 + idx * (Math.PI * 2.0 / 3.0);
                    double homeX = owner.getX() + Math.cos(baseAng) * 2.1;
                    double homeY = owner.getY() + 1.35 + Math.sin(world.getGameTime() * 0.15 + idx) * 0.25;
                    double homeZ = owner.getZ() + Math.sin(baseAng) * 2.1;
                    LivingEntity foe = world.getEntitiesOfClass(LivingEntity.class,
                            owner.getBoundingBox().inflate(18.0, 8.0, 18.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                    double goalX = foe != null ? foe.getX() + Math.cos(baseAng) * 1.4 : homeX;
                    double goalY = foe != null ? foe.getY() + foe.getBbHeight() + 0.55 : homeY;
                    double goalZ = foe != null ? foe.getZ() + Math.sin(baseAng) * 1.4 : homeZ;
                    f.x += (goalX - f.x) * 0.22;
                    f.y += (goalY - f.y) * 0.22;
                    f.z += (goalZ - f.z) * 0.22;
                    if (f.tickAccum >= f.intervalTicks && foe != null && ci != null && st != null
                            && foe.distanceToSqr(f.x, f.y, f.z) <= 4.5 * 4.5) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, foe.getX(), foe.getY() + 0.4, foe.getZ(), Element.HYDRO, 2.2f, 0.28f);
                        ElementalCombatEngine.dealElementalHit(world, owner, foe, ci, st, Element.HYDRO,
                                f.scaling, f.mv, f.talentFactor, 1.0f, "furina_salon_" + idx, idx == 0, false, false, false);
                    }
                }
                case GenshinNetworking.ZONE_EMILIE_CASE -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        List<LivingEntity> nearbyMobs = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 18.0, 8.0, 18.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e));
                        // Detect nearby Burning enemies -> collect Scents -> upgrade Lv.1 -> Lv.2 + A1 Cleardew Cologne!
                        boolean anyBurning = false;
                        for (LivingEntity nm : nearbyMobs) {
                            AuraState na = GenshinAttachments.getAuraIfPresent(nm);
                            if (na != null && na.isBurning()) {
                                anyBurning = true;
                                break;
                            }
                        }
                        if (anyBurning && f.stateFlags < 3) {
                            data.emilieScentCount++;
                            if (f.stateFlags < 2 && data.emilieScentCount >= 2) {
                                f.stateFlags = 2; // Upgraded to Lv.2 Case (fires 2 Dewdrop bolts)!
                                GenshinNetworking.broadcastPopup(world, f.x, f.y + 2.1, f.z,
                                        "✦ LUMIDOUCE CASE LV.2!", Element.DENDRO.argbColor(), false, true);
                            }
                            // A1 Cleardew Cologne: every 2 Scents at Lv.2 unleashes 600% ATK Dendro AoE burst!
                            if (f.stateFlags == 2 && ci.hasA1Passive() && data.emilieScentCount % 2 == 0) {
                                LivingEntity colTarget = nearbyMobs.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                                if (colTarget != null) {
                                    AbilityVfxEngine.playBurstPillar(world, colTarget.getX(), colTarget.getY(), colTarget.getZ(), Element.DENDRO, 4.6f, true);
                                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                            colTarget.getBoundingBox().inflate(4.4), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                        ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                                st.totalAtk(), 2.65, f.talentFactor, 1.0f, "emilie_a1_cologne", true, false, false, false);
                                    }
                                    GenshinNetworking.broadcastPopup(world, colTarget.getX(), colTarget.getY() + 2.2, colTarget.getZ(),
                                            "✦ CLEARDEW COLOGNE (A1)!", Element.DENDRO.argbColor(), true, true);
                                }
                            }
                        }
                        LivingEntity target = nearbyMobs.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            if (f.stateFlags >= 3) {
                                // Q Lv.3 Case: big falling Dendro scent strikes from the sky onto the ground!
                                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.EMILIE_SKY_STRIKE,
                                        target.getX(), target.getY(), target.getZ(), 0f, 0f, 3.6f, 0.48f, Element.DENDRO.rgbColor(), 0);
                                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                        target.getBoundingBox().inflate(3.4), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                    ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                            f.scaling, f.mv * 1.45, f.talentFactor, 1.0f, "emilie_q_sky", true, false, true, false);
                                }
                            } else {
                                int boltCount = f.stateFlags >= 2 ? 2 : 1;
                                for (int bi = 0; bi < boltCount; bi++) {
                                    Vec3 dir = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(f.x, f.y + 1.4, f.z).normalize();
                                    double spread = bi == 0 ? 0.0 : 0.22;
                                    HomingProjectile bolt = new HomingProjectile(
                                            ProjectileKind.EMILIE_BOLT, owner.getUUID(), "emilie", Element.DENDRO,
                                            f.x + spread, f.y + 1.4 + bi * 0.15, f.z - spread,
                                            dir.x * 0.95, dir.y * 0.95, dir.z * 0.95,
                                            f.scaling, f.mv, f.talentFactor, 1.0f, false, 50);
                                    bolt.speed = 0.98;
                                    bolt.targetEntityId = target.getId();
                                    spawnProjectile(world, bolt);
                                }
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_KACHINA_TURRET -> {
                    boolean drillBoosted = false;
                    for (PersistentField other : list) {
                        if (other.zoneKind == GenshinNetworking.ZONE_KACHINA_DRILL_FIELD && other.ownerUuid.equals(owner.getUUID()) && other.remainingTicks > 0) {
                            drillBoosted = true;
                            break;
                        }
                    }
                    int effInterval = drillBoosted ? Math.max(12, (int) (f.intervalTicks * 0.65)) : f.intervalTicks;
                    float effRad = drillBoosted ? (f.radius + 2.0f) : f.radius;
                    if (f.tickAccum >= effInterval && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.15, f.z, Element.GEO, effRad, 0.36f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), effRad * 2.0, 4.0, effRad * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                    f.scaling, f.mv * (drillBoosted ? 1.25 : 1.0), f.talentFactor, 1.0f, "kachina_twirly", true, false, false, true);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ORORON_ULT -> {
                    // Black spikey Electro orb spinning 3 Electro lightning cones damaging enemies around!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            if (mob instanceof Mob m && !GenshinAttachments.getAura(m).isFrozen()) {
                                m.setTarget(null);
                                m.getNavigation().moveTo(f.x, f.y, f.z, 1.1);
                            }
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "ororon_q_cone", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_KINICH_AJAW -> {
                    // Pixel Dragon Ajaw flies 3 blocks above & periodically attacks ground with AoE Dendro laser breath!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y - 2.0, f.z), 18.0, 10.0, 18.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y - 3.0, f.z))).orElse(null);
                        Vec3 dst = target != null ? target.position() : new Vec3(f.x, f.y - 3.0, f.z);
                        Vec3 diff = dst.subtract(f.x, f.y, f.z);
                        float bYaw = (float) Math.atan2(-diff.x, diff.z);
                        float bPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KINICH_AJAW_BREATH,
                                f.x, f.y, f.z, bYaw, bPitch, (float) Math.max(3.5, diff.length()), 0.55f, Element.DENDRO.rgbColor(), 0);
                        AbilityVfxEngine.playShockwave(world, dst.x, dst.y + 0.2, dst.z, Element.DENDRO, 4.2f, 0.42f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(dst.add(0, 0.8, 0), 8.2, 4.2, 8.2),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.DENDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "kinich_ajaw_breath", true, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_STELLAR_STAR -> {
                    // Floating Stellar Superconduct Star activating Stellar mechanics for characters inside its area!
                    if (f.tickAccum >= 20) {
                        f.tickAccum = 0;
                        world.sendParticles(ParticleTypes.SNOWFLAKE, f.x, f.y + 2.6, f.z, 8, 1.2, 0.6, 1.2, 0.02);
                        world.sendParticles(ParticleTypes.END_ROD, f.x, f.y + 2.8, f.z, 4, 0.5, 0.5, 0.5, 0.01);
                    }
                }
                case GenshinNetworking.ZONE_ANASTASYA_SPIRE -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.CRYO, f.radius, 0.40f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "anastasya_offfield", true, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_MITYA_CUBE -> {
                    // Mitya's Electro Tesseract Cube follows smoothly beside/behind Mitya!
                    Vec3 flatLook = new Vec3(owner.getLookAngle().x, 0.0, owner.getLookAngle().z);
                    if (flatLook.lengthSqr() > 1e-4) flatLook = flatLook.normalize();
                    else flatLook = new Vec3(0.0, 0.0, 1.0);
                    Vec3 right = new Vec3(-flatLook.z, 0.0, flatLook.x);
                    double tx = owner.getX() + right.x * 1.15 - flatLook.x * 0.65;
                    double ty = owner.getY();
                    double tz = owner.getZ() + right.z * 1.15 - flatLook.z * 0.65;
                    double dSq = (tx - f.x) * (tx - f.x) + (ty - f.y) * (ty - f.y) + (tz - f.z) * (tz - f.z);
                    if (dSq > 144.0) {
                        f.x = tx; f.y = ty; f.z = tz;
                    } else {
                        f.x += (tx - f.x) * 0.25;
                        f.y += (ty - f.y) * 0.25;
                        f.z += (tz - f.z) * 0.25;
                    }
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            com.genshincraft.character.CharacterKitSpecialExecutor.broadcastChainLightning(
                                    world, new Vec3(f.x, f.y + 1.4, f.z), mob.position().add(0, mob.getBbHeight() * 0.55, 0), Element.ELECTRO.rgbColor());
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "mitya_cube", false, false, false, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ODETTE_CLONE -> {
                    // Transparent Cryo Odette Clone periodically teleports onto enemy position & deals AoE Cryo DMG!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                owner.getBoundingBox().inflate(18.0, 8.0, 18.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
                        if (target != null) {
                            f.x = target.getX(); f.y = target.getY(); f.z = target.getZ();
                            AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.CRYO, 4.0f, 0.36f);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    target.getBoundingBox().inflate(3.8), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "odette_clone_e", true, false, false, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_VODYANITSA_INSTRUMENT -> {
                    // Hydro musical instrument periodically teleports onto enemy position & hits Hydro AoE + heals allies!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                owner.getBoundingBox().inflate(18.0, 8.0, 18.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
                        if (target != null) {
                            f.x = target.getX(); f.y = target.getY(); f.z = target.getZ();
                            AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.HYDRO, 4.2f, 0.38f);
                            GenshinSounds.play(world, f.x, f.y + 0.6, f.z, SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 0.85f, 1.15f);
                            float heal = (float) Math.max(1.5, st.maxHp() * 0.08 * (1.0 + st.healingBonus()));
                            PartyManager.healEntireParty(owner, heal, false);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    target.getBoundingBox().inflate(4.0), e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "vodyanitsa_inst_e", true, false, false, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_AINO_BURST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.15, f.z, Element.HYDRO, f.radius * 0.88f, 0.36f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.8, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "aino_q_dot", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_LINNEA_LUMI -> {
                    // Lumi follows Linnea, then rushes over to enemies & bonks them for Geo / Lunar-Crystallize DMG!
                    LivingEntity foe = world.getEntitiesOfClass(LivingEntity.class,
                            owner.getBoundingBox().inflate(16.0, 8.0, 16.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                    double gx = foe != null ? foe.getX() : (owner.getX() - owner.getLookAngle().x * 1.6);
                    double gy = foe != null ? (foe.getY() + 0.65) : (owner.getY() + 1.15);
                    double gz = foe != null ? foe.getZ() : (owner.getZ() - owner.getLookAngle().z * 1.6);
                    f.x += (gx - f.x) * 0.24;
                    f.y += (gy - f.y) * 0.24;
                    f.z += (gz - f.z) * 0.24;
                    if (f.tickAccum >= f.intervalTicks && foe != null && ci != null && st != null
                            && foe.distanceToSqr(f.x, f.y, f.z) <= 3.6 * 3.6) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, foe.getX(), foe.getY() + 0.2, foe.getZ(), Element.GEO, 3.2f, 0.34f);
                        GenshinSounds.play(world, foe.getX(), foe.getY(), foe.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.45f, 1.55f);
                        ElementalCombatEngine.dealElementalHit(world, owner, foe, ci, st, Element.GEO,
                                f.scaling, f.mv, f.talentFactor, 1.0f, "linnea_lumi_bonk", true, false, false, true);
                        ElementalCombatEngine.dealLunarDamage(world, owner, data, ci, st, foe, Element.GEO,
                                st.totalDef() * 0.22 * f.talentFactor, 0.0, 0xFFFFEA88);
                    }
                }
                case GenshinNetworking.ZONE_DAHLIA_PLATFORM -> {
                    // Short-duration Hydro trampoline platform: sends ANY player or enemy who steps on it high airborne ONCE!
                    AABB pad = AABB.ofSize(new Vec3(f.x, f.y + 0.5, f.z), 3.2, 1.8, 3.2);
                    List<LivingEntity> onPad = world.getEntitiesOfClass(LivingEntity.class, pad, LivingEntity::isAlive);
                    if (!onPad.isEmpty()) {
                        for (LivingEntity ent : onPad) {
                            if (ent instanceof ServerPlayer sp) {
                                com.genshincraft.character.AbilityExecutor.launchPlayer(sp, sp.getDeltaMovement().x * 1.1, 1.15, sp.getDeltaMovement().z * 1.1);
                            } else {
                                ent.setDeltaMovement(ent.getDeltaMovement().x, 1.05, ent.getDeltaMovement().z);
                                ent.syncVelocity = true;
                            }
                        }
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.HYDRO, 4.0f, 0.42f);
                        GenshinSounds.play(world, f.x, f.y, f.z, SoundEvents.DOLPHIN_JUMP, SoundSource.PLAYERS, 0.9f, 1.25f);
                        removeFieldClean(world, list, f);
                        continue;
                    }
                }
                case GenshinNetworking.ZONE_AYAKA_SOUMETSU -> {
                    // Authentic Ayaka Q (Frostflake Seki no To): big Cryo spiral spinning swirl that treats BOTH
                    // solid world obstacles AND enemies as obstacles (stops & grinds into enemies!), slightly knocking
                    // enemies back EXCEPT when they are Frozen or Bosses!
                    double dirLen = Math.hypot(f.vx, f.vz);
                    double ux = dirLen > 1e-4 ? f.vx / dirLen : 0.0;
                    double uz = dirLen > 1e-4 ? f.vz / dirLen : 1.0;

                    if (f.extraCounter == 0 && dirLen > 1e-4) {
                        double nx = f.x + f.vx;
                        double nz = f.z + f.vz;
                        boolean blockHit = com.genshincraft.character.AbilityExecutor.isAnemoTornadoObstacle(
                                world, nx, f.y, nz, ux, uz);
                        if (blockHit) {
                            // Permanently stopped by solid wall/pillar/Geo spike!
                            f.extraCounter = 1;
                        } else {
                            // Treat ANY living enemy in front/inside the swirl as an obstacle so Soumetsu locks onto them!
                            AABB enemyObstacleBox = AABB.ofSize(new Vec3(f.x + ux * 0.95, f.y + 1.35, f.z + uz * 0.95),
                                    3.4, 3.8, 3.4);
                            boolean enemyBlocking = !world.getEntitiesOfClass(LivingEntity.class, enemyObstacleBox,
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e)).isEmpty();
                            if (!enemyBlocking) {
                                f.x = nx;
                                f.z = nz;
                                BlockPos belowPos = BlockPos.containing(nx, f.y - 0.55, nz);
                                if (world.getBlockState(belowPos).getCollisionShape(world, belowPos).isEmpty()) {
                                    BlockPos below2 = belowPos.below();
                                    if (!world.getBlockState(below2).getCollisionShape(world, below2).isEmpty()) {
                                        f.y = below2.getY() + 1.0;
                                    }
                                }
                            }
                        }
                    }

                    if (f.remainingTicks % 2 == 0) {
                        world.sendParticles(ParticleTypes.SNOWFLAKE, f.x, f.y + 1.6, f.z, 6, 1.35, 1.45, 1.35, 0.04);
                        world.sendParticles(new DustParticleOptions(0xA8F0FF, 1.45f), f.x, f.y + 1.4, f.z, 5, 1.25, 1.2, 1.25, 0.02);
                    }

                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        ElementalCombatEngine.freezeWaterLayerAround(world, f.x, f.y, f.z, 2);
                        GenshinSounds.play(world, f.x, f.y + 1.2, f.z,
                                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.36f, 1.65f);
                        double cutMult = f.mv * (ci.constellation >= 2 ? 0.34 : 0.24);
                        AABB hitBox = AABB.ofSize(new Vec3(f.x, f.y + 1.6, f.z), f.radius * 2.0, 4.8, f.radius * 2.0);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, hitBox,
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, cutMult, f.talentFactor, 1.0f, "ayaka_q_cut", false, false, true, false);
                            // Slightly knock enemy back along Soumetsu direction, EXCEPT when Frozen or a Boss!
                            AuraState mobAura = GenshinAttachments.getAura(mob);
                            if (!mobAura.isFrozen() && !ElementalCombatEngine.isBossEntity(mob)) {
                                Vec3 cur = mob.getDeltaMovement();
                                mob.setDeltaMovement(cur.x * 0.45 + ux * 0.18, Math.min(0.12, cur.y + 0.02), cur.z * 0.45 + uz * 0.18);
                                mob.syncVelocity = true;
                            }
                        }
                    }

                    // Final Frostflake Seki no To Bloom explosion when duration ends!
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.3, f.z, Element.CRYO, 5.2f, 0.55f);
                        GenshinSounds.play(world, f.x, f.y + 1.2, f.z,
                                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.05f, 0.95f);
                        world.sendParticles(ParticleTypes.SNOWFLAKE, f.x, f.y + 1.6, f.z, 36, 2.0, 1.6, 2.0, 0.12);
                        AABB bloomBox = AABB.ofSize(new Vec3(f.x, f.y + 1.6, f.z), 9.2, 5.4, 9.2);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, bloomBox,
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv * 1.15, f.talentFactor, 2.0f, "ayaka_q_bloom", true, false, true, false);
                            AuraState mobAura = GenshinAttachments.getAura(mob);
                            if (!mobAura.isFrozen() && !ElementalCombatEngine.isBossEntity(mob)) {
                                Vec3 away = mob.position().subtract(f.x, mob.getY(), f.z);
                                double al = Math.hypot(away.x, away.z);
                                double kx = al > 1e-4 ? (away.x / al) * 0.28 : ux * 0.28;
                                double kz = al > 1e-4 ? (away.z / al) * 0.28 : uz * 0.28;
                                mob.push(kx, 0.14, kz);
                                mob.syncVelocity = true;
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_DURIN_ULT_LIGHT -> {
                    // Durin Light / Pure Dragon Form Off-Field Ult: follows active player & unleashes periodic AoE Pyro blasts + RES shred!
                    Vec3 flatLook = new Vec3(owner.getLookAngle().x, 0.0, owner.getLookAngle().z);
                    if (flatLook.lengthSqr() > 1e-4) flatLook = flatLook.normalize();
                    else flatLook = new Vec3(0.0, 0.0, 1.0);
                    Vec3 right = new Vec3(-flatLook.z, 0.0, flatLook.x);
                    double gx = owner.getX() - right.x * 1.10 - flatLook.x * 0.65;
                    double gy = owner.getY() + 1.55;
                    double gz = owner.getZ() - right.z * 1.10 - flatLook.z * 0.65;
                    f.x += (gx - f.x) * 0.28;
                    f.y += (gy - f.y) * 0.28;
                    f.z += (gz - f.z) * 0.28;
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                owner.getBoundingBox().inflate(14.0, 6.0, 14.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
                        if (target != null) {
                            Vec3 center = target.position();
                            AbilityVfxEngine.playShockwave(world, center.x, center.y + 0.25, center.z, Element.PYRO, 5.6f, 0.44f);
                            AbilityVfxEngine.playFieldCircle(world, center.x, center.y, center.z, Element.PYRO, 5.4f, 0.50f);
                            world.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.7, center.z, 18, 1.4, 0.6, 1.4, 0.08);
                            GenshinSounds.play(world, center.x, center.y + 0.6, center.z, SoundEvents.BLAZE_SHOOT.value(), SoundSource.PLAYERS, 0.75f, 1.05f);
                            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                    AABB.ofSize(center.add(0, 0.8, 0), 11.2, 5.0, 11.2),
                                    e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                                AuraState ma = GenshinAttachments.getAura(mob);
                                ma.applyNamedResShred("durin_light", Element.PYRO, 0.30, 160);
                                ma.applyNamedResShred("durin_light", Element.ELECTRO, 0.30, 160);
                                ma.applyNamedResShred("durin_light", Element.ANEMO, 0.30, 160);
                                ma.applyNamedResShred("durin_light", Element.GEO, 0.30, 160);
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                        f.scaling, f.mv, f.talentFactor, 1.0f, "durin_light_ult_aoe", true, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_DURIN_ULT_DARK -> {
                    // Durin Dark / Abyssal Dragon Form Off-Field Ult: follows active player & fires heavy SINGLE-TARGET Abyssal Pyro strikes!
                    Vec3 flatLook = new Vec3(owner.getLookAngle().x, 0.0, owner.getLookAngle().z);
                    if (flatLook.lengthSqr() > 1e-4) flatLook = flatLook.normalize();
                    else flatLook = new Vec3(0.0, 0.0, 1.0);
                    Vec3 right = new Vec3(-flatLook.z, 0.0, flatLook.x);
                    double gx = owner.getX() + right.x * 1.10 - flatLook.x * 0.65;
                    double gy = owner.getY() + 1.55;
                    double gz = owner.getZ() + right.z * 1.10 - flatLook.z * 0.65;
                    f.x += (gx - f.x) * 0.28;
                    f.y += (gy - f.y) * 0.28;
                    f.z += (gz - f.z) * 0.28;
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                owner.getBoundingBox().inflate(16.0, 7.0, 16.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
                        if (target != null) {
                            Vec3 tp = target.position().add(0, target.getBbHeight() * 0.55, 0);
                            Vec3 diff = tp.subtract(f.x, f.y, f.z);
                            float byaw = (float) Math.atan2(-diff.x, diff.z);
                            float bpitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                                    f.x, f.y, f.z, byaw, bpitch, (float) Math.max(1.5, diff.length()), 0.34f, 0xFF3355, 2);
                            world.sendParticles(new DustParticleOptions(0xFF2855, 1.8f), tp.x, tp.y, tp.z, 16, 0.45, 0.45, 0.45, 0.04);
                            world.sendParticles(ParticleTypes.FLAME, tp.x, tp.y, tp.z, 10, 0.35, 0.35, 0.35, 0.06);
                            GenshinSounds.play(world, tp.x, tp.y, tp.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.85f, 0.82f);
                            // Strictly SINGLE-TARGET high-multiplier Pyro strike ideal for Melt/Vaporize!
                            ElementalCombatEngine.dealElementalHit(world, owner, target, ci, st, Element.PYRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "durin_dark_ult_st", true, false, true, true);
                        }
                    }
                }
                case GenshinNetworking.ZONE_VESNA_STORM -> {
                    // Vesna staggered back-to-back multi-hit Anemo & Stellar Swirl storm waves (fires every 4 ticks!)
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        f.extraCounter++;
                        boolean isBurstWave = (f.stateFlags == 1);
                        boolean isSpecialEWave = (f.stateFlags == 2);
                        int waveIdx = f.extraCounter;
                        float rad = f.radius;
                        AbilityVfxEngine.playVortex(world, f.x, f.y + 0.15, f.z, Element.ANEMO, rad * 0.92f, 0.36f);
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.20, f.z,
                                (waveIdx % 2 == 0) ? Element.CRYO : Element.ANEMO, rad * 0.95f, 0.32f);
                        world.sendParticles(ParticleTypes.SNOWFLAKE, f.x, f.y + 1.0, f.z, 12, rad * 0.4, 0.8, rad * 0.4, 0.04);
                        GenshinSounds.play(world, f.x, f.y + 0.8, f.z,
                                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.65f, 1.05f + waveIdx * 0.09f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), rad * 2.0, 5.6, rad * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            // Gentle inward pull on each staggered gale wave!
                            if (!ElementalCombatEngine.isBossEntity(mob) && !GenshinAttachments.getAura(mob).isFrozen()) {
                                Vec3 pull = new Vec3(f.x - mob.getX(), 0.0, f.z - mob.getZ()).scale(0.14);
                                mob.setDeltaMovement(mob.getDeltaMovement().x * 0.6 + pull.x, Math.min(0.18, mob.getDeltaMovement().y + 0.04), mob.getDeltaMovement().z * 0.6 + pull.z);
                                mob.syncVelocity = true;
                            }
                            // Alternate Anemo primary hit + Cryo-laced Stellar Swirl resonance on Special E / Burst waves!
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f,
                                    "vesna_wave_" + f.stateFlags + "_" + waveIdx, true, false, isBurstWave, false);
                            if (isSpecialEWave && waveIdx % 2 == 0) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                        f.scaling, f.mv * 0.45, f.talentFactor, 1.0f,
                                        "vesna_stellar_echo_" + waveIdx, true, false, false, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_ITTO_USHI -> {
                    // Authentic Ushi Geo Bull Construct: taunts nearby foes & grants Itto Superstrength stacks on hit/leaving!
                    if (f.tickAccum >= f.intervalTicks) {
                        f.tickAccum = 0;
                        boolean mobClose = false;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 12.0, 5.0, 12.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            if (mob instanceof Mob m && !GenshinAttachments.getAura(m).isFrozen()) {
                                m.setTarget(null);
                                m.getNavigation().moveTo(f.x, f.y, f.z, 1.15);
                            }
                            if (mob.distanceToSqr(f.x, f.y, f.z) <= 3.2 * 3.2) mobClose = true;
                        }
                        if (mobClose && f.extraCounter < 2) {
                            f.extraCounter++;
                            data.gcsim.addStacks("itto_superstrength", "itto", 1, 5);
                        }
                    }
                    if (f.remainingTicks <= 0) {
                        // Leaving field grants +1 Superstrength stack!
                        data.gcsim.addStacks("itto_superstrength", "itto", 1, 5);
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.GEO, 3.6f, 0.35f);
                    }
                }
                case GenshinNetworking.ZONE_NAVIA_CANNON_SALUTE -> {
                    // 12s continuous Rosula Cannon Support Fire generating +1 Crystal Shrapnel every 2.4s (48t)!
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        f.extraCounter++;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.2, 6.0, f.radius * 2.2),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        double bx = target != null ? target.getX() : f.x + (world.getRandom().nextDouble() - 0.5) * 6.0;
                        double by = target != null ? target.getY() : f.y;
                        double bz = target != null ? target.getZ() : f.z + (world.getRandom().nextDouble() - 0.5) * 6.0;
                        AbilityVfxEngine.playShockwave(world, bx, by + 0.2, bz, Element.GEO, 3.6f, 0.36f);
                        GenshinSounds.play(world, bx, by + 0.5, bz, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.55f, 1.35f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(bx, by + 0.8, bz), 7.2, 4.2, 7.2),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "navia_cannon_support", true, false, true, true);
                        }
                        if (f.extraCounter % 3 == 0) {
                            data.gcsim.addStacks("navia_shrapnel", "navia", 1, 6);
                        }
                    }
                }
                case GenshinNetworking.ZONE_FARUZAN_POLYHEDRON -> {
                    // Moving triangular Dazzling Polyhedron pulsing Whirlwind Pulse + Prayerful Wind's Benefit!
                    double phase = (f.maxTicks - f.remainingTicks) * 0.045;
                    f.x += Math.cos(phase) * 0.11;
                    f.z += Math.sin(phase * 1.5) * 0.11;
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playVortex(world, f.x, f.y + 0.25, f.z, Element.ANEMO, 6.2f, 0.48f);
                        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("faruzan_q_anemo", "faruzan", true, true, Element.ANEMO,
                                GcsimBuffEngine.AttackKind.ANY, 80).dmgBonus(0.32));
                        if (ci.constellation >= 6) {
                            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("faruzan_c6_cd", "faruzan", true, true, Element.ANEMO,
                                    GcsimBuffEngine.AttackKind.ANY, 80).critDmg(0.40));
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 13.0, 5.5, 13.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            GenshinAttachments.getAura(mob).applyNamedResShred("faruzan_q", Element.ANEMO, 0.30, 100);
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "faruzan_polyhedron", true, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_CITLALI_SKULL -> {
                    // Spiritvessel Skull latches onto nearest foe and explodes after 2s for EM-scaled Cryo AoE + +8 Nightsoul!
                    LivingEntity foe = world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 14.0, 6.0, 14.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                    if (foe != null) {
                        f.x += (foe.getX() - f.x) * 0.16;
                        f.y += (foe.getY() + 0.9 - f.y) * 0.16;
                        f.z += (foe.getZ() - f.z) * 0.16;
                    }
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        AbilityVfxEngine.playBurstPillar(world, f.x, f.y, f.z, Element.CRYO, 4.8f, true);
                        GenshinSounds.play(world, f.x, f.y + 0.5, f.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 1.25f);
                        double emBonus = ci.hasA4Passive() ? (st.em() * 0.06) : 0.0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.5, f.z), 9.6, 4.8, 9.6),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling + emBonus, f.mv, f.talentFactor, 1.0f, "citlali_skull_pop", true, false, true, false);
                        }
                        data.gcsim.addStacks("nightsoul", "citlali", 8, 100);
                    }
                }
                case GenshinNetworking.ZONE_CHEVREUSE_SHELLS -> {
                    // Splits into 8 Secondary Explosive Pyro Shells on timer end!
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.3, f.z, Element.PYRO, 6.4f, 0.50f);
                        GenshinSounds.play(world, f.x, f.y + 0.5, f.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9f, 1.35f);
                        for (int s = 0; s < 8; s++) {
                            double a = (Math.PI * 2.0 * s) / 8.0;
                            double sx = f.x + Math.cos(a) * 2.8;
                            double sz = f.z + Math.sin(a) * 2.8;
                            world.sendParticles(ParticleTypes.FLAME, sx, f.y + 0.5, sz, 6, 0.3, 0.3, 0.3, 0.04);
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), 12.8, 4.8, 12.8),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.PYRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "chevreuse_q_shells", true, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_TRAVELER_CRYO_HAIL -> {
                    // Glacial Starfall orbiting hailstorm following active player!
                    f.x = owner.getX(); f.y = owner.getY(); f.z = owner.getZ();
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.CRYO, f.radius, 0.36f);
                        world.sendParticles(ParticleTypes.SNOWFLAKE, f.x, f.y + 1.8, f.z, 16, f.radius * 0.5, 0.8, f.radius * 0.5, 0.04);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.CRYO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "traveler_cryo_hail", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ALYOSHA_TEMPEST -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.ELECTRO, f.radius, 0.40f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "alyosha_q_tempest", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_MITYA_SINGULARITY -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        int chained = 0;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            chained++;
                            if (!ElementalCombatEngine.isBossEntity(mob) && !GenshinAttachments.getAura(mob).isFrozen()) {
                                Vec3 pull = new Vec3(f.x - mob.getX(), 0.0, f.z - mob.getZ()).scale(0.14);
                                mob.setDeltaMovement(mob.getDeltaMovement().x * 0.65 + pull.x, mob.getDeltaMovement().y, mob.getDeltaMovement().z * 0.65 + pull.z);
                                mob.syncVelocity = true;
                            }
                            com.genshincraft.character.CharacterKitSpecialExecutor.broadcastChainLightning(
                                    world, new Vec3(f.x, f.y + 1.8, f.z), mob.position().add(0, mob.getBbHeight() * 0.55, 0), Element.ELECTRO.rgbColor());
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "mitya_q_singularity", false, false, true, false);
                        }
                        if (chained > 0 && ci.hasA1Passive()) {
                            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("mitya_a1_lattice", "mitya", true, true, null,
                                    GcsimBuffEngine.AttackKind.ANY, 160).em(Math.min(160.0, chained * 40.0)));
                        }
                    }
                }
                case GenshinNetworking.ZONE_LINNEA_STARSTONE -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.25, f.z, Element.GEO, f.radius * 0.9f, 0.42f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.2, f.z), f.radius * 2.0, 5.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "linnea_q_cascade", true, false, true, true);
                            ElementalCombatEngine.dealLunarDamage(world, owner, data, ci, st, mob, Element.GEO,
                                    st.totalDef() * 0.20 * f.talentFactor, 0.0, 0xFFFFEA88);
                        }
                    }
                }
                case GenshinNetworking.ZONE_KACHINA_DRILL_FIELD -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playFieldCircle(world, f.x, f.y, f.z, Element.GEO, f.radius, 0.44f);
                        if (ci.constellation >= 4 && distSqXZ(owner.getX(), owner.getZ(), f.x, f.z) <= f.radius * f.radius) {
                            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("kachina_c4_def", "kachina", true, true, null,
                                    GcsimBuffEngine.AttackKind.ANY, 80).defPct(0.16));
                        }
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "kachina_q_drill", false, false, true, true);
                        }
                    }
                }
                case GenshinNetworking.ZONE_AYATO_ILLUSION -> {
                    // Water Illusion decoy taunts enemies & explodes in Hydro AoE when approached or on expiry!
                    boolean triggered = false;
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 10.0, 4.5, 10.0),
                            e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                        if (mob instanceof Mob m && !GenshinAttachments.getAura(m).isFrozen()) {
                            m.setTarget(null);
                            m.getNavigation().moveTo(f.x, f.y, f.z, 1.15);
                        }
                        if (mob.distanceToSqr(f.x, f.y, f.z) <= 2.3 * 2.3 && f.remainingTicks < f.maxTicks - 18) {
                            triggered = true;
                        }
                    }
                    if ((triggered || f.remainingTicks <= 0) && ci != null && st != null) {
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.3, f.z, Element.HYDRO, 5.2f, 0.44f);
                        GenshinSounds.play(world, f.x, f.y + 0.5, f.z, SoundEvents.DOLPHIN_SPLASH, SoundSource.PLAYERS, 0.85f, 1.2f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 0.8, f.z), 10.4, 4.5, 10.4),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "ayato_illusion_pop", true, false, false, false);
                        }
                        f.remainingTicks = 0;
                    }
                }
                case GenshinNetworking.ZONE_MONA_BUBBLE -> {
                    // Illusory Bubble stasis ring: pops automatically on expiry if not already popped by a hit!
                    if (f.remainingTicks <= 0 && ci != null && st != null) {
                        AbilityVfxEngine.playBurstPillar(world, f.x, f.y, f.z, Element.HYDRO, 6.2f, true);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                            if (ma != null && ma.consumeMonaBubble()) {
                                ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.HYDRO,
                                        f.scaling, f.mv, f.talentFactor, 2.0f, "mona_bubble_pop", true, false, true, false);
                            }
                        }
                    }
                }
                case GenshinNetworking.ZONE_VALERIY_BEACON -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        boolean hitAny = false;
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.5, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            hitAny = true;
                            com.genshincraft.character.CharacterKitSpecialExecutor.broadcastChainLightning(
                                    world, new Vec3(f.x, f.y + 1.4, f.z), mob.position().add(0, mob.getBbHeight() * 0.5, 0), Element.ELECTRO.rgbColor());
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ELECTRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "valeriy_beacon", false, false, false, false);
                        }
                        if (hitAny && ci.hasA1Passive()) {
                            PartyManager.grantElementalParticles(owner, Element.ELECTRO, 1);
                        }
                    }
                }
                case GenshinNetworking.ZONE_ILLUGA_TREMOR -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playShockwave(world, f.x, f.y + 0.2, f.z, Element.GEO, f.radius * 0.92f, 0.40f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 4.8, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "illuga_q_tremor", true, false, true, true);
                        }
                    }
                }
                case GenshinNetworking.ZONE_JAHODA_ZEPHYR -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        AbilityVfxEngine.playVortex(world, f.x, f.y + 0.2, f.z, Element.ANEMO, f.radius * 0.9f, 0.42f);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), f.radius * 2.0, 5.0, f.radius * 2.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
                            if (!ElementalCombatEngine.isBossEntity(mob) && !GenshinAttachments.getAura(mob).isFrozen()) {
                                Vec3 pull = new Vec3(f.x - mob.getX(), 0.0, f.z - mob.getZ()).scale(0.14);
                                mob.setDeltaMovement(mob.getDeltaMovement().x * 0.65 + pull.x, mob.getDeltaMovement().y, mob.getDeltaMovement().z * 0.65 + pull.z);
                                mob.syncVelocity = true;
                            }
                            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.ANEMO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "jahoda_q_zephyr", false, false, true, false);
                        }
                    }
                }
                case GenshinNetworking.ZONE_NICOLE_SIGIL -> {
                    if (f.tickAccum >= f.intervalTicks && ci != null && st != null) {
                        f.tickAccum = 0;
                        LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(f.x, f.y + 1.0, f.z), 16.0, 7.0, 16.0),
                                e -> ElementalCombatEngine.canAffectEntity(owner, e))
                                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(f.x, f.y, f.z))).orElse(null);
                        if (target != null) {
                            AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.3, target.getZ(), Element.PYRO, 3.6f, 0.34f);
                            ElementalCombatEngine.dealElementalHit(world, owner, target, ci, st, Element.PYRO,
                                    f.scaling, f.mv, f.talentFactor, 1.0f, "nicole_e_sigil", true, false, false, false);
                            PartyManager.grantElementalParticles(owner, Element.PYRO, 1);
                        }
                    }
                }
                default -> {}
            }

            if (f.remainingTicks <= 0) {
                removeFieldClean(world, list, f);
            }
        }
    }

    private static void pulseZhongliGeoResonance(ServerLevel world, ServerPlayer owner, CharacterInstance ci,
                                                 ComputedStats st, double x, double y, double z,
                                                 double scaling, double mv, double talentFactor) {
        AbilityVfxEngine.playShockwave(world, x, y + 0.15, z, Element.GEO, 5.2f, 0.45f);
        GenshinSounds.play(world, x, y + 0.5, z, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.35f, 0.65f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(new Vec3(x, y + 0.8, z), 10.4, 4.5, 10.4),
                e -> ElementalCombatEngine.canAffectEntity(owner, e))) {
            ElementalCombatEngine.dealElementalHit(world, owner, mob, ci, st, Element.GEO,
                    scaling, mv, talentFactor, 1.0f, "zhongli_resonance", false, false, false, false);
        }
    }

    private static double distSqXZ(double ax, double az, double bx, double bz) {
        double dx = ax - bx, dz = az - bz;
        return dx * dx + dz * dz;
    }

    private static double distPointToSegmentSq(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1e-6) return p.distanceToSqr(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / lenSq));
        Vec3 proj = a.add(ab.scale(t));
        return p.distanceToSqr(proj);
    }

    private static LivingEntity resolveTargetWide(ServerLevel world, ServerPlayer owner, HomingProjectile p, double range) {
        if (p.targetEntityId >= 0) {
            Entity e = world.getEntity(p.targetEntityId);
            if (e instanceof LivingEntity le && le.isAlive()) return le;
        }
        return world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(new Vec3(p.x, p.y, p.z), range * 2.0, range, range * 2.0),
                        e -> ElementalCombatEngine.canAffectEntity(owner, e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(p.x, p.y, p.z))).orElse(null);
    }

    /** Consumes Odette's active Cryo Clone for her 2nd Active E recast and returns its position (or null if none). */
    public static Vec3 consumeOdetteClonePosition(ServerLevel world, UUID ownerUuid) {
        if (world == null || ownerUuid == null) return null;
        List<PersistentField> list = FIELDS.get(dimKey(world));
        if (list == null || list.isEmpty()) return null;
        for (int i = list.size() - 1; i >= 0; i--) {
            PersistentField f = list.get(i);
            if (f.zoneKind == GenshinNetworking.ZONE_ODETTE_CLONE && ownerUuid.equals(f.ownerUuid)) {
                Vec3 pos = new Vec3(f.x, f.y, f.z);
                removeFieldClean(world, list, f);
                return pos;
            }
        }
        return null;
    }

    // ==================== CLIENT VISUAL SNAPSHOTS ====================

    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        if (world == null || out == null) return;
        String key = dimKey(world);

        List<GeoConstructRecord> gcs = GEO_CONSTRUCTS.get(key);
        if (gcs != null) {
            for (GeoConstructRecord g : gcs) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_GEO_CONSTRUCT_RUNES, g.cx, g.cy, g.cz, 1.05f, g.remainingTicks, g.maxTicks, g.facing.ordinal()));
            }
        }
        List<GroundPickup> pks = PICKUPS.get(key);
        if (pks != null) {
            for (GroundPickup p : pks) {
                int zk = switch (p.kind) {
                    case ELECTRO_SIGIL -> GenshinNetworking.ZONE_ELECTRO_MC_SIGIL;
                    case SOURCEWATER_DROPLET -> GenshinNetworking.ZONE_SOURCEWATER_DROPLET;
                    case GUOBA_CHILI -> GenshinNetworking.ZONE_GUOBA_CHILI;
                };
                out.add(new GenshinNetworking.WorldZoneSnapshot(zk, p.x, p.y, p.z, 0.55f, p.remainingTicks, p.maxTicks, 0));
            }
        }
        List<PersistentField> flds = FIELDS.get(key);
        if (flds != null) {
            for (PersistentField f : flds) {
                int flags = f.stateFlags;
                if (f.zoneKind == GenshinNetworking.ZONE_GEO_MC_SPIKE_RING) {
                    flags = f.extraCounter > 0 ? 0 : 1; // 1 = spikes raised!
                } else if (f.zoneKind == GenshinNetworking.ZONE_NINGGUANG_JADE_SCREEN) {
                    flags = ((int) f.yawDeg) & 0xFFFF;
                }
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        f.zoneKind, f.x, f.y, f.z, f.radius, f.remainingTicks, f.maxTicks, flags));
            }
        }
        List<HomingProjectile> projs = PROJECTILES.get(key);
        if (projs != null) {
            for (HomingProjectile p : projs) {
                int zk = switch (p.kind) {
                    case DILUC_PHOENIX -> GenshinNetworking.ZONE_DILUC_PHOENIX;
                    case CHONGYUN_SWORD -> GenshinNetworking.ZONE_CHONGYUN_GIANT_SWORD;
                    case GANYU_ICICLE -> GenshinNetworking.ZONE_GANYU_ICICLE_DROP;
                    case ZHONGLI_METEOR -> GenshinNetworking.ZONE_ZHONGLI_METEOR_FALL;
                    case MUALANI_SHARK, MUALANI_BITE_MISSILE -> GenshinNetworking.ZONE_MUALANI_SHARK;
                    case COLLEI_BOOMERANG -> GenshinNetworking.ZONE_COLLEI_BOOMERANG;
                    case BAIZHU_SNAKE -> GenshinNetworking.ZONE_BAIZHU_SNAKE;
                    case THOMA_FLAME_WAVE -> GenshinNetworking.ZONE_THOMA_WAVE;
                    case SIGEWINNE_BUBBLE -> GenshinNetworking.ZONE_SIGEWINNE_BUBBLE;
                    case HEIZOU_VACUUM -> GenshinNetworking.ZONE_HEIZOU_VACUUM;
                    default -> GenshinNetworking.ZONE_HOMING_PROJECTILE;
                };
                int yawInt = (int) Math.toDegrees(Math.atan2(-p.vx, p.vz));
                int flags = (p.kind.ordinal() << 16) | (yawInt & 0xFFFF);
                if (p.kind == ProjectileKind.MUALANI_SHARK) {
                    flags = (yawInt & 0xFFFF);
                } else if (p.kind == ProjectileKind.MUALANI_BITE_MISSILE) {
                    flags = (1 << 16) | ((p.targetEntityId & 0xFF) << 20) | (yawInt & 0xFFFF);
                } else if (zk == GenshinNetworking.ZONE_HOMING_PROJECTILE) {
                    flags = (p.element.ordinal() << 24) | (p.kind.ordinal() << 16) | (yawInt & 0xFFFF);
                }
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        zk, p.x, p.y, p.z, 0.45f, Math.max(1, p.maxTicks - p.ageTicks), Math.max(1, p.maxTicks), flags));
            }
        }
    }

    public static boolean hasAnyActive(ServerLevel world) {
        String key = dimKey(world);
        List<?> a = GEO_CONSTRUCTS.get(key), b = PICKUPS.get(key), c = FIELDS.get(key), d = PROJECTILES.get(key);
        return (a != null && !a.isEmpty()) || (b != null && !b.isEmpty()) || (c != null && !c.isEmpty()) || (d != null && !d.isEmpty());
    }
}
