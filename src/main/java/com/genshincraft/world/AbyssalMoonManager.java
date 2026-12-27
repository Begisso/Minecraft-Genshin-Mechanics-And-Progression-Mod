package com.genshincraft.world;

import com.genshincraft.element.Element;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Weekly Overworld Event — Abyssal Moon (every 7th Minecraft day: Night 7, 14, 21, 28...):
 * - Moon turns vivid Abyssal Violet-Purple and sky takes on an eerie cosmic hue.
 * - Hostile mob spawn cap is 5x (global & per-player local cap: 70 -> 350).
 * - Hostile mob spawn rate is 5x (5 spawn passes per chunk tick).
 * - Newly spawned hostile mobs have 2x Max HP and 2x Damage (both melee & ranged/magic).
 * - Greatly increased chance for hostile mobs to spawn wearing armor, enchanted weapons, & Elemental Shields!
 * - Night duration is doubled (Overworld clock rate smoothly slowed to 0.5x until dawn!).
 * - Sleeping in beds is impossible while the Abyssal Moon hangs overhead (right-clicking a bed STILL sets spawn!).
 */
public final class AbyssalMoonManager {
    public static final long TICKS_PER_DAY = 24_000L;
    public static final int DAYS_PER_WEEK = 7;
    public static final long NIGHT_START_TIME = 12_500L;
    public static final long NIGHT_END_TIME = 23_500L;

    public static final int HOSTILE_SPAWN_CAP_MULTIPLIER = 5;
    public static final int HOSTILE_SPAWN_RATE_MULTIPLIER = 10;     // Doubled (5x -> 10x)!
    public static final double HOSTILE_HP_MULTIPLIER = 4.0;         // Doubled (2x -> 4x)!
    public static final double HOSTILE_DMG_MULTIPLIER = 2.0;        // Stays 2x!
    public static final float NIGHT_CLOCK_RATE = 0.5f;
    public static final double ARTIFACT_HIGHER_TIER_MULTIPLIER = 2.0;
    public static final int TREE_DROP_AMOUNT_MULTIPLIER = 5;
    public static final int TREE_GUARDIAN_COUNT_MULTIPLIER = 2;     // Double Artifact Tree guards during Abyssal Moon!

    /** Purple rift portal & mob upward emergence timing (ticks / seconds). */
    public static final int PORTAL_OPEN_TICKS = 5;
    public static final int PORTAL_EMERGE_END_TICKS = 21;
    public static final float PORTAL_TOTAL_DURATION_SEC = 2.35f;

    public static final String ABYSSAL_MOON_MOB_TAG = "genshincraft_abyss_moon_mob";

    private static final ThreadLocal<Boolean> SPAWN_CAP_BOOST_ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final class EmergingMobState {
        final ResourceKey<Level> dimension;
        final double spawnX, spawnY, spawnZ;
        final double emergeDepth;
        final long startedGameTick;
        int ageTicks = 0;

        EmergingMobState(ResourceKey<Level> dimension, double spawnX, double spawnY, double spawnZ,
                         double emergeDepth, long startedGameTick) {
            this.dimension = dimension;
            this.spawnX = spawnX;
            this.spawnY = spawnY;
            this.spawnZ = spawnZ;
            this.emergeDepth = emergeDepth;
            this.startedGameTick = startedGameTick;
        }
    }

    private static final Map<UUID, EmergingMobState> EMERGING_MOBS = new ConcurrentHashMap<>();
    private static long lastPortalSoundTick = -100L;

    private static boolean lastBroadcastActive = false;
    private static boolean forcedActive = false;
    private static float appliedClockRate = 1.0f;

    private AbyssalMoonManager() {}

    /**
     * Pure weekly calendar check: true on every 7th Minecraft day (Day 7, 14, 21, 28...).
     * Day 1 = ticks [0, 24000), Day 7 = ticks [144000, 168000).
     */
    public static boolean isAbyssalMoonDay(long totalDayTime) {
        if (totalDayTime < 0L) return false;
        long dayNumber = (totalDayTime / TICKS_PER_DAY) + 1L;
        return dayNumber > 0L && (dayNumber % DAYS_PER_WEEK) == 0L;
    }

    /** True during the nighttime window [12500, 23500) of any day. */
    public static boolean isNightTimeOfDay(long totalDayTime) {
        long timeOfDay = Math.floorMod(totalDayTime, TICKS_PER_DAY);
        return timeOfDay >= NIGHT_START_TIME && timeOfDay < NIGHT_END_TIME;
    }

    /** True when the weekly Abyssal Moon is naturally active at {@code totalDayTime}. */
    public static boolean isAbyssalMoonTime(long totalDayTime) {
        return isAbyssalMoonDay(totalDayTime) && isNightTimeOfDay(totalDayTime);
    }

    /**
     * Pure rule: Abyssal Moon affects Overworld, Nether, The End, AND all modded dimensions,
     * excluding ONLY pocket arena challenge dimensions (Abyssal Domain & Stygian Domain).
     */
    public static boolean isDimensionAffectedByAbyssalMoon(ResourceKey<Level> dimension) {
        if (dimension == null) return false;
        return !AbyssalDomainManager.ABYSSAL_DOMAIN_KEY.equals(dimension)
                && !StygianDomainManager.STYGIAN_DOMAIN_KEY.equals(dimension);
    }

    /** True if the Weekly Abyssal Moon is currently active in {@code level} (Overworld, Nether, End & modded dimensions!). */
    public static boolean isAbyssalMoonActive(ServerLevel level) {
        if (level == null || !isDimensionAffectedByAbyssalMoon(level.dimension())) return false;
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server != null ? server.overworld() : level;
        if (overworld == null) return false;
        long dayTime = overworld.getOverworldClockTime();
        if (forcedActive) {
            if (!isNightTimeOfDay(dayTime)) {
                forcedActive = false;
                return false;
            }
            return true;
        }
        return isAbyssalMoonTime(dayTime);
    }

    public static boolean isAbyssalMoonMob(LivingEntity entity) {
        return entity != null && entity.entityTags().contains(ABYSSAL_MOON_MOB_TAG);
    }

    public static void setSpawnCapBoostThreadLocal(boolean active) {
        SPAWN_CAP_BOOST_ACTIVE.set(active ? Boolean.TRUE : Boolean.FALSE);
    }

    public static boolean isSpawnCapBoostActive() {
        return Boolean.TRUE.equals(SPAWN_CAP_BOOST_ACTIVE.get());
    }

    /** OP command trigger: jumps to dusk if currently daytime and activates the Abyssal Moon until dawn! */
    public static void forceStart(ServerLevel overworld) {
        if (overworld == null) return;
        MinecraftServer server = overworld.getServer();
        long dayTime = overworld.getOverworldClockTime();
        if (!isNightTimeOfDay(dayTime)) {
            long target = (dayTime / TICKS_PER_DAY) * TICKS_PER_DAY + 13_000L;
            Holder<WorldClock> clock = overworldClock(server);
            if (clock != null) {
                server.clockManager().setTotalTicks(clock, target);
            }
        }
        forcedActive = true;
        tick(server);
    }

    /** OP command override: immediately ends a forced Abyssal Moon and restores normal clock speed. */
    public static void forceStop(MinecraftServer server) {
        forcedActive = false;
        if (server != null) {
            ServerLevel overworld = server.overworld();
            if (overworld != null && isAbyssalMoonTime(overworld.getOverworldClockTime())) {
                long dayTime = overworld.getOverworldClockTime();
                long dawn = ((dayTime / TICKS_PER_DAY) + 1L) * TICKS_PER_DAY + 100L;
                Holder<WorldClock> clock = overworldClock(server);
                if (clock != null) {
                    server.clockManager().setTotalTicks(clock, dawn);
                }
            }
            tick(server);
        }
    }

    public static void syncToPlayer(ServerPlayer player) {
        if (player == null) return;
        boolean active = isAbyssalMoonActive(player.level().getServer().overworld());
        ServerPlayNetworking.send(player, new GenshinNetworking.AbyssalMoonPayload(active));
    }

    public static void tick(MinecraftServer server) {
        if (server == null) return;
        ServerLevel overworld = server.overworld();
        if (overworld == null) return;

        // Safety cleanup for any emerging mob (Overworld Abyssal Moon OR Abyssal Domain) whose chunk unloaded or timed out
        if (!EMERGING_MOBS.isEmpty()) {
            Iterator<Map.Entry<UUID, EmergingMobState>> it = EMERGING_MOBS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, EmergingMobState> entry = it.next();
                EmergingMobState st = entry.getValue();
                ServerLevel targetLevel = server.getLevel(st.dimension);
                if (targetLevel == null || targetLevel.getGameTime() - st.startedGameTick > 50L) {
                    if (targetLevel != null) {
                        Entity e = targetLevel.getEntity(entry.getKey());
                        if (e instanceof Mob m) {
                            m.noPhysics = false;
                            m.setPos(st.spawnX, st.spawnY + 0.02, st.spawnZ);
                        }
                    }
                    it.remove();
                }
            }
        }

        boolean activeNow = isAbyssalMoonActive(overworld);

        // Enforce 0.5x Overworld clock speed (2x night duration!) while Abyssal Moon is active, 1.0x otherwise
        float desiredRate = activeNow ? NIGHT_CLOCK_RATE : 1.0f;
        if (Math.abs(appliedClockRate - desiredRate) > 0.01f) {
            Holder<WorldClock> clock = overworldClock(server);
            if (clock != null) {
                server.clockManager().setRate(clock, desiredRate);
                appliedClockRate = desiredRate;
            }
        }

        if (activeNow != lastBroadcastActive) {
            lastBroadcastActive = activeNow;
            GenshinNetworking.AbyssalMoonPayload payload = new GenshinNetworking.AbyssalMoonPayload(activeNow);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(p, payload);
                if (activeNow) {
                    p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                            SoundEvents.WITHER_SPAWN, SoundSource.AMBIENT, 0.55f, 0.52f);
                    p.sendSystemMessage(Component.literal("☾ THE ABYSSAL MOON RISES ACROSS ALL REALMS!")
                            .withStyle(s -> s.withColor(0xC868FF)));
                    p.sendSystemMessage(Component.literal("  ✦ Night 2× longer · 10× Spawn Rate (5× Cap) · 4× Mob HP · 2× DMG · Elite Enchanted Gear · All Dimensions · Sleep impossible!")
                            .withStyle(s -> s.withColor(0xDDA8FF)));
                    p.sendSystemMessage(Component.literal("  ✦ Rewards: 2× Higher-Tier Artifact drop chance · Artifact Trees spawn 2× Guards & drop 5× loot!")
                            .withStyle(s -> s.withColor(0xFFD966)));
                } else {
                    p.sendSystemMessage(Component.literal("☀ Dawn breaks — the Abyssal Moon fades and the night returns to peace.")
                            .withStyle(s -> s.withColor(0xFFE082)));
                }
            }
        }
    }

    /**
     * Empowers newly spawned Overworld hostile mobs during an active Abyssal Moon:
     * - 2x Max HP & 2x Attack DMG (ranged/magic also doubled in LivingEntityMixin!)
     * - Dramatically increased chance of spawning in armor, weapons (often enchanted), and Elemental Shields!
     */
    public static void onMobSpawned(ServerLevel level, Mob mob) {
        if (mob == null || !isAbyssalMoonActive(level)) return;
        empowerMobForAbyssalMoon(level, mob);
    }

    /**
     * Directly applies Weekly Abyssal Moon mob empowerment (2x HP, 2x DMG, heavy enchanted gear & Elemental Shields)
     * to a hostile mob (used both on natural Overworld spawns and on Artifact Tree challenge wave guardians!).
     * Safe to call multiple times — idempotent via {@link #ABYSSAL_MOON_MOB_TAG}.
     */
    public static void empowerMobForAbyssalMoon(ServerLevel level, Mob mob) {
        if (level == null || mob == null) return;
        if (mob.getType().getCategory() != MobCategory.MONSTER) return;
        if (mob.entityTags().contains(ABYSSAL_MOON_MOB_TAG)) return;
        if (AbyssalDomainManager.isArenaMob(mob)
                || StygianDomainManager.isStygianBoss(mob)
                || LocalLegendManager.isLocalLegend(mob)
                || mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || mob instanceof net.minecraft.world.entity.monster.warden.Warden
                || mob instanceof net.minecraft.world.entity.monster.ElderGuardian
                || mob instanceof com.genshincraft.entity.TrainingDummyEntity
                || mob instanceof com.genshincraft.entity.ReplicaEntity) {
            return;
        }

        mob.addTag(ABYSSAL_MOON_MOB_TAG);

        // 2x Max HP!
        var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            double boostedHp = hpAttr.getBaseValue() * HOSTILE_HP_MULTIPLIER;
            hpAttr.setBaseValue(boostedHp);
            mob.setHealth((float) boostedHp);
        }
        // 2x Melee Attack DMG!
        var atkAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) {
            atkAttr.setBaseValue(atkAttr.getBaseValue() * HOSTILE_DMG_MULTIPLIER);
        }

        // Dramatically increased chance of being outfitted in armor, weapons & Elemental Shields!
        applyAbyssalMoonGear(level, mob, level.getRandom());

        // Open a glowing purple Abyssal Rift Portal beneath the mob and smoothly raise the mob up out of it!
        beginMobPortalEmergence(level, mob);
    }

    /**
     * Smoothstep emergence fraction in [0, 1] for a mob rising up out of its Abyssal Moon portal:
     * - ticks [0..PORTAL_OPEN_TICKS]: 0.0 (portal rips open first)
     * - ticks (PORTAL_OPEN_TICKS..PORTAL_EMERGE_END_TICKS): smooth rise from 0.0 -> 1.0
     * - ticks >= PORTAL_EMERGE_END_TICKS: 1.0 (fully emerged & free!)
     */
    public static float computePortalEmergenceFraction(int ageTicks) {
        if (ageTicks <= PORTAL_OPEN_TICKS) return 0.0f;
        if (ageTicks >= PORTAL_EMERGE_END_TICKS) return 1.0f;
        float u = (ageTicks - PORTAL_OPEN_TICKS) / (float) (PORTAL_EMERGE_END_TICKS - PORTAL_OPEN_TICKS);
        return u * u * (3.0f - 2.0f * u);
    }

    /**
     * Visual scale curve for the purple Abyssal Moon spawn portal across normalized progress t in [0, 1]:
     * - [0.00..0.14]: rapid pop-open (0.0 -> ~1.04 -> 1.0)
     * - [0.14..0.80]: open & subtly pulsing while mob rises out and for a small post-emergence delay
     * - [0.80..1.00]: smooth spiral collapse shut (1.0 -> 0.0)
     */
    public static float computePortalVisualScale(float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        if (clamped <= 0.0f || clamped >= 1.0f) return 0.0f;
        if (clamped < 0.14f) {
            float u = clamped / 0.14f;
            return (float) Math.sin(u * Math.PI * 0.5) * (1.0f + 0.10f * (1.0f - u));
        }
        if (clamped < 0.80f) {
            return 1.0f + 0.035f * (float) Math.sin(clamped * 28.0f);
        }
        float c = (clamped - 0.80f) / 0.20f;
        float rem = 1.0f - c;
        return rem * rem;
    }

    /**
     * Opens a glowing purple Abyssal Rift Portal beneath {@code mob} and smoothly lifts the mob upward out of it
     * before closing the portal after a brief delay. Shared by Overworld Abyssal Moon spawns and Abyssal Domain spawns!
     */
    public static void beginMobPortalEmergence(ServerLevel level, Mob mob) {
        if (level == null || mob == null) return;
        double spawnX = mob.getX();
        double spawnY = mob.getY();
        double spawnZ = mob.getZ();

        // Passengers (e.g. Spider Jockey riders) ride up with their vehicle's portal without spawning a duplicate rift
        if (!mob.isPassenger()) {
            double emergeDepth = Math.min(3.0, Math.max(0.85, mob.getBbHeight() * 0.96));
            float portalRadius = (float) Math.min(3.0, Math.max(0.95, mob.getBbWidth() * 0.95 + 0.45));

            EMERGING_MOBS.put(mob.getUUID(), new EmergingMobState(
                    level.dimension(), spawnX, spawnY, spawnZ, emergeDepth, level.getGameTime()));
            mob.noPhysics = true;
            mob.setPos(spawnX, spawnY - emergeDepth, spawnZ);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.fallDistance = 0f;

            GenshinNetworking.broadcastAbyssalSpawnPortal(
                    level, spawnX, spawnY, spawnZ, portalRadius, PORTAL_TOTAL_DURATION_SEC);

            level.sendParticles(new DustParticleOptions(0xA844FF, 1.45f),
                    spawnX, spawnY + 0.14, spawnZ, 8, portalRadius * 0.35, 0.12, portalRadius * 0.35, 0.02);
            level.sendParticles(ParticleTypes.PORTAL,
                    spawnX, spawnY + 0.35, spawnZ, 10, portalRadius * 0.32, 0.25, portalRadius * 0.32, 0.08);

            long gameTime = level.getGameTime();
            if (Math.abs(gameTime - lastPortalSoundTick) >= 5L) {
                lastPortalSoundTick = gameTime;
                float pitch = 0.54f + level.getRandom().nextFloat() * 0.22f;
                level.playSound(null, spawnX, spawnY + 0.5, spawnZ,
                        SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.30f, pitch);
            }
        } else {
            level.sendParticles(new DustParticleOptions(0x9C42FF, 1.35f),
                    spawnX, spawnY + mob.getBbHeight() * 0.55, spawnZ, 5, 0.35, 0.45, 0.35, 0.02);
        }
    }

    public static void cancelMobPortalEmergence(UUID mobUuid) {
        if (mobUuid != null) {
            EMERGING_MOBS.remove(mobUuid);
        }
    }

    public static void clearEmergingMobsInDimension(ResourceKey<Level> dimension) {
        if (dimension == null || EMERGING_MOBS.isEmpty()) return;
        EMERGING_MOBS.entrySet().removeIf(entry -> dimension.equals(entry.getValue().dimension));
    }

    /**
     * Smoothly lifts an emerging Abyssal Moon mob straight UP out of its opening purple portal.
     * Called from {@code ServerLevelMixin} in place of normal {@code Entity.tick()} during the ~1s emergence.
     * Returns {@code true} while the mob is still emerging (suppressing gravity/AI/wall suffocation),
     * and {@code false} once emerged so full combat AI resumes immediately!
     */
    public static boolean tickEmergingMob(Entity entity) {
        if (EMERGING_MOBS.isEmpty() || !(entity instanceof Mob mob)) return false;
        EmergingMobState state = EMERGING_MOBS.get(mob.getUUID());
        if (state == null) return false;

        if (!mob.isAlive() || mob.isRemoved()) {
            mob.noPhysics = false;
            EMERGING_MOBS.remove(mob.getUUID());
            return false;
        }

        state.ageTicks++;
        if (state.ageTicks >= PORTAL_EMERGE_END_TICKS) {
            EMERGING_MOBS.remove(mob.getUUID());
            mob.setPos(state.spawnX, state.spawnY + 0.02, state.spawnZ);
            mob.noPhysics = false;
            mob.fallDistance = 0f;
            mob.setDeltaMovement(0.0, 0.06, 0.0);
            if (mob.level() instanceof ServerLevel sl) {
                sl.sendParticles(new DustParticleOptions(0xC868FF, 1.35f),
                        state.spawnX, state.spawnY + 0.25, state.spawnZ, 7, 0.40, 0.25, 0.40, 0.03);
            }
            return false;
        }

        float riseFrac = computePortalEmergenceFraction(state.ageTicks);
        double prevY = mob.getY();
        double targetY = state.spawnY - state.emergeDepth * (1.0 - riseFrac);
        mob.noPhysics = true;
        mob.getNavigation().stop();
        mob.fallDistance = 0f;
        mob.setOnGround(false);
        mob.baseTick();
        mob.setPos(state.spawnX, targetY, state.spawnZ);
        mob.setDeltaMovement(0.0, Math.max(0.0, targetY - prevY), 0.0);

        if (state.ageTicks % 3 == 0 && mob.level() instanceof ServerLevel sl) {
            sl.sendParticles(new DustParticleOptions(0xBA52FF, 1.15f),
                    state.spawnX, state.spawnY + 0.18, state.spawnZ, 3, 0.35, 0.15, 0.35, 0.02);
            sl.sendParticles(ParticleTypes.PORTAL,
                    state.spawnX, state.spawnY + 0.45, state.spawnZ, 4, 0.30, 0.30, 0.30, 0.06);
        }
        return true;
    }

    private static void applyAbyssalMoonGear(ServerLevel level, Mob mob, RandomSource rng) {
        boolean humanoid = (mob instanceof Zombie || mob instanceof AbstractSkeleton
                || mob instanceof AbstractPiglin || mob instanceof AbstractIllager);
        if (!humanoid) return;

        // 94% chance to roll an elite Abyssal armor pass (heavily armored & enchanted!)
        if (rng.nextFloat() < 0.94f) {
            int tier = rollArmorTier(rng); // 0=chain, 1=iron, 2=gold, 3=diamond, 4=netherite
            EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (EquipmentSlot slot : armorSlots) {
                if (mob.getItemBySlot(slot).isEmpty() && rng.nextFloat() < 0.88f) {
                    ItemStack piece = new ItemStack(armorItemFor(tier, slot));
                    if (rng.nextFloat() < 0.72f) {
                        piece = EnchantmentHelper.enchantItem(rng, piece, 16 + rng.nextInt(15), level.registryAccess(), Optional.empty());
                    }
                    mob.setItemSlot(slot, piece);
                }
            }
        }

        // 90% chance for empty-handed zombies/husks/drowned to spawn armed with Iron/Diamond/Netherite melee weapons (78% enchanted!)
        if (mob.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty() && mob instanceof Zombie && rng.nextFloat() < 0.90f) {
            float wr = rng.nextFloat();
            Item weapon = wr < 0.14f ? Items.NETHERITE_SWORD
                    : (wr < 0.48f ? Items.DIAMOND_SWORD : (wr < 0.78f ? Items.IRON_SWORD : Items.DIAMOND_AXE));
            ItemStack stack = new ItemStack(weapon);
            if (rng.nextFloat() < 0.78f) {
                stack = EnchantmentHelper.enchantItem(rng, stack, 16 + rng.nextInt(15), level.registryAccess(), Optional.empty());
            }
            mob.setItemSlot(EquipmentSlot.MAINHAND, stack);
        } else if (!mob.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()
                && !mob.getItemBySlot(EquipmentSlot.MAINHAND).isEnchanted()
                && rng.nextFloat() < 0.78f) {
            // Enchant existing skeleton bows / vindicator axes / pillager crossbows / piglin weapons!
            ItemStack ench = EnchantmentHelper.enchantItem(
                    rng, mob.getItemBySlot(EquipmentSlot.MAINHAND).copy(),
                    16 + rng.nextInt(15), level.registryAccess(), Optional.empty());
            mob.setItemSlot(EquipmentSlot.MAINHAND, ench);
        }

        // 65% chance for empty offhand humanoids to carry an Elemental Shield (40% Abyssal Shield, 60% any other!)
        if (mob.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty() && rng.nextFloat() < 0.65f) {
            Item shield = rng.nextFloat() < 0.40f
                    ? ModItems.ABYSSAL_SHIELD
                    : ElementalShieldItem.itemForElement(Element.nineElements()[rng.nextInt(Element.nineElements().length)]);
            mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(shield));
        }
    }

    private static int rollArmorTier(RandomSource rng) {
        float r = rng.nextFloat();
        if (r < 0.10f) return 4; // Netherite (10%)
        if (r < 0.44f) return 3; // Diamond (34%)
        if (r < 0.84f) return 1; // Iron (40%)
        if (r < 0.94f) return 2; // Gold (10%)
        return 0;                // Chainmail (6%)
    }

    private static Item armorItemFor(int tier, EquipmentSlot slot) {
        return switch (tier) {
            case 4 -> switch (slot) {
                case HEAD -> Items.NETHERITE_HELMET;
                case CHEST -> Items.NETHERITE_CHESTPLATE;
                case LEGS -> Items.NETHERITE_LEGGINGS;
                default -> Items.NETHERITE_BOOTS;
            };
            case 3 -> switch (slot) {
                case HEAD -> Items.DIAMOND_HELMET;
                case CHEST -> Items.DIAMOND_CHESTPLATE;
                case LEGS -> Items.DIAMOND_LEGGINGS;
                default -> Items.DIAMOND_BOOTS;
            };
            case 1 -> switch (slot) {
                case HEAD -> Items.IRON_HELMET;
                case CHEST -> Items.IRON_CHESTPLATE;
                case LEGS -> Items.IRON_LEGGINGS;
                default -> Items.IRON_BOOTS;
            };
            case 0 -> switch (slot) {
                case HEAD -> Items.CHAINMAIL_HELMET;
                case CHEST -> Items.CHAINMAIL_CHESTPLATE;
                case LEGS -> Items.CHAINMAIL_LEGGINGS;
                default -> Items.CHAINMAIL_BOOTS;
            };
            default -> switch (slot) {
                case HEAD -> Items.GOLDEN_HELMET;
                case CHEST -> Items.GOLDEN_CHESTPLATE;
                case LEGS -> Items.GOLDEN_LEGGINGS;
                default -> Items.GOLDEN_BOOTS;
            };
        };
    }

    private static Holder<WorldClock> overworldClock(MinecraftServer server) {
        try {
            return server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (server != null) {
            if (Math.abs(appliedClockRate - 1.0f) > 0.01f) {
                Holder<WorldClock> clock = overworldClock(server);
                if (clock != null) {
                    server.clockManager().setRate(clock, 1.0f);
                }
            }
            if (!EMERGING_MOBS.isEmpty()) {
                for (Map.Entry<UUID, EmergingMobState> entry : EMERGING_MOBS.entrySet()) {
                    ServerLevel targetLevel = server.getLevel(entry.getValue().dimension);
                    if (targetLevel == null) continue;
                    Entity e = targetLevel.getEntity(entry.getKey());
                    if (e instanceof Mob m) {
                        m.noPhysics = false;
                        m.setPos(entry.getValue().spawnX, entry.getValue().spawnY + 0.02, entry.getValue().spawnZ);
                    }
                }
            }
        }
        EMERGING_MOBS.clear();
        lastPortalSoundTick = -100L;
        lastBroadcastActive = false;
        forcedActive = false;
        appliedClockRate = 1.0f;
        SPAWN_CAP_BOOST_ACTIVE.set(Boolean.FALSE);
    }
}
