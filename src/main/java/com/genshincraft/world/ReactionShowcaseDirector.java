package com.genshincraft.world;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.entity.CrystallizeShardEntity;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.ReplicaEntity;
import com.genshincraft.entity.TrainingDummyEntity;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Automated in-game Director that showcases all 19 GenshinCraft custom (non-vanilla-Genshin)
 * elemental reactions on a sunlit Superflat stage with live combat engine execution and
 * synced Minecraft-font title & description banners.
 */
public final class ReactionShowcaseDirector {
    private static final int TOTAL_SECTIONS = 19;

    private static final class ActiveShowcase {
        final UUID playerUuid;
        final double stageX;
        final double stageY;
        final double stageZ;
        final double camX;
        final double camY;
        final double camZ;
        final float camYaw;
        final float camPitch;
        int phase = -1; // -1 = warmup, 0 = intro, 1..19 = reactions, 20 = outro
        int tickInPhase = 0;
        final List<Entity> stageEntities = new ArrayList<>();
        boolean startFlagWritten = false;
        boolean doneFlagWritten = false;

        ActiveShowcase(UUID playerUuid, double stageX, double stageY, double stageZ) {
            this.playerUuid = playerUuid;
            this.stageX = stageX;
            this.stageY = stageY;
            this.stageZ = stageZ;
            this.camX = stageX;
            this.camY = stageY + 2.65;
            this.camZ = stageZ - 7.6;
            this.camYaw = 0.0f;
            this.camPitch = 22.5f;
        }
    }

    private static ActiveShowcase active = null;
    private static boolean autoTriggered = false;

    private ReactionShowcaseDirector() {}

    public static boolean isRunning() {
        return active != null;
    }

    public static boolean isAutoShowcaseEnabled() {
        return "1".equals(System.getenv("GENSHINCRAFT_AUTO_SHOWCASE"))
                || Boolean.getBoolean("genshincraft.autoShowcase");
    }

    public static void start(ServerPlayer player) {
        if (player == null) return;
        ServerLevel sw = player.level();
        MinecraftServer server = sw.getServer();

        sw.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        sw.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        sw.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        sw.getGameRules().set(GameRules.MOB_GRIEFING, false, server);
        sw.getGameRules().set(GameRules.MOB_DROPS, false, server);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 4500");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "weather clear");

        int cx = 0;
        int cz = 3;
        int groundY = sw.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        if (groundY < -62 || groundY > 250) groundY = -60;

        // Clean flush 15x13 stage inlaid right into the Superflat grass so the sunlit horizon stays 100% open
        int floorY = groundY - 1;
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                boolean border = Math.abs(dx) == 7 || Math.abs(dz) == 6;
                boolean innerRing = Math.abs(dx) == 6 || Math.abs(dz) == 5;
                boolean centerCross = (dx == 0 && Math.abs(dz) <= 1) || (dz == 0 && Math.abs(dx) <= 1);
                var block = border ? Blocks.POLISHED_DEEPSLATE
                        : (centerCross ? Blocks.CHISELED_QUARTZ_BLOCK
                        : (innerRing ? Blocks.SMOOTH_STONE : ((dx + dz) % 2 == 0 ? Blocks.STONE_BRICKS : Blocks.SMOOTH_STONE)));
                sw.setBlockAndUpdate(new BlockPos(cx + dx, floorY, cz + dz), block.defaultBlockState());
                for (int ay = 0; ay <= 8; ay++) {
                    sw.setBlockAndUpdate(new BlockPos(cx + dx, groundY + ay, cz + dz), Blocks.AIR.defaultBlockState());
                }
            }
        }

        AABB clearBox = new AABB(cx - 56, groundY - 8, cz - 56, cx + 56, groundY + 32, cz + 56);
        for (Entity e : sw.getEntities(player, clearBox, ent -> !(ent instanceof ServerPlayer))) {
            e.discard();
        }
        SandstormAndRimegrassManager.clearAll(server);
        SandstormAndRimegrassManager.syncWorldZones(sw);

        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.getInventory().setSelectedSlot(8);

        PlayerGenshinData pData = GenshinAttachments.getPlayerData(player);
        pData.sandboxImbueElement = "";
        CharacterInstance actor = pData.getActiveCharacter();
        if (actor != null) {
            actor.level = 90;
            actor.ascension = 6;
            actor.normalTalent = 10;
            actor.skillTalent = 10;
            actor.burstTalent = 10;
        }
        PartyManager.syncToClient(player);

        active = new ActiveShowcase(player.getUUID(), cx + 0.5, groundY, cz + 0.5);
        lockCamera(sw, player, active, true);
        sendBanner(player, false, 0, TOTAL_SECTIONS, "", "", "", "", "", 0xFFFFD966);
    }

    public static void stop(MinecraftServer server) {
        if (active == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(active.playerUuid);
        if (p != null) {
            clearStageEntities(p.level(), active);
            sendBanner(p, false, 0, TOTAL_SECTIONS, "", "", "", "", "", 0xFFFFFFFF);
            p.setNoGravity(false);
        }
        SandstormAndRimegrassManager.clearAll(server);
        active = null;
    }

    public static void tick(MinecraftServer server) {
        if (server == null) return;
        if (!autoTriggered && isAutoShowcaseEnabled()) {
            List<ServerPlayer> players = server.getPlayerList().getPlayers();
            if (!players.isEmpty()) {
                ServerPlayer p = players.get(0);
                if (p.tickCount >= 40) {
                    autoTriggered = true;
                    start(p);
                }
            }
        }
        if (active == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(active.playerUuid);
        if (player == null || !player.isAlive()) {
            active = null;
            return;
        }
        ServerLevel sw = player.level();
        lockCamera(sw, player, active, false);

        if (active.phase == -1) {
            if (active.tickInPhase == 25) {
                if (!active.startFlagWritten) {
                    active.startFlagWritten = true;
                    writeFlag("showcase_start.flag", "READY");
                }
                advancePhase(sw, player, 0);
                return;
            }
            active.tickInPhase++;
            return;
        }

        // Keep showcase mobs alive cleanly without giving them >=150 boss max HP (which would make them CC/pull immune!)
        for (LivingEntity le : liveStageMobs()) {
            if (le.getHealth() < le.getMaxHealth() * 0.45f) {
                le.setHealth(le.getMaxHealth());
            }
        }

        int t = active.tickInPhase;
        switch (active.phase) {
            case 0 -> tickIntro(sw, player, t);
            case 1 -> tickSandstorm(sw, player, t);
            case 2 -> tickRimequod(sw, player, t);
            case 3 -> tickRimeline(sw, player, t);
            case 4 -> tickGalvanized(sw, player, t);
            case 5 -> tickRoot(sw, player, t);
            case 6 -> tickSolidify(sw, player, t);
            case 7 -> tickDispersion(sw, player, t);
            case 8 -> tickInfrared(sw, player, t);
            case 9 -> tickUltraviolet(sw, player, t);
            case 10 -> tickPhotosynthesis(sw, player, t);
            case 11 -> tickGrowth(sw, player, t);
            case 12 -> tickLuminescence(sw, player, t);
            case 13 -> tickDiffraction(sw, player, t);
            case 14 -> tickPurify(sw, player, t);
            case 15 -> tickCorrupt(sw, player, t);
            case 16 -> tickAbsorb(sw, player, t);
            case 17 -> tickWither(sw, player, t);
            case 18 -> tickDisrupt(sw, player, t);
            case 19 -> tickReplica(sw, player, t);
            case 20 -> tickOutro(sw, player, t);
            default -> stop(server);
        }
        if (active != null) {
            active.tickInPhase++;
        }
    }

    // === 00. INTRO (3.8s = 76 ticks) ===
    private static void tickIntro(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 0, TOTAL_SECTIONS,
                    "GENSHINCRAFT MOD SHOWCASE",
                    "ALL 19 NEW REACTIONS",
                    "Every Custom Elemental Reaction Not in Main-Game Genshin Impact",
                    "Rimegrass & Galvanized  ·  Geo-Dendro  ·  Photo (Light)  ·  Abyss (Void)",
                    "Recorded live in Minecraft 26.4.1 (Native 1440p Superflat)",
                    0xFFFFD966);
        }
        if (t == 76) advancePhase(sw, p, 1);
    }

    // === 01. SANDSTORM (Anemo + Geo Crystal, 7.2s = 144 ticks) ===
    private static void tickSandstorm(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 1, TOTAL_SECTIONS,
                    "GEO / ANEMO REACTION",
                    "SANDSTORM",
                    "Anemo  +  Geo Crystallize Shard (or Geo Aura)",
                    "Ignites Geo Crystallize shards into static golden Geo Tornadoes that pull enemies inward.",
                    "Deals rapid periodical AoE Geo DMG to all mobs caught inside the storm!",
                    ReactionType.SANDSTORM.argbColor());
            spawnShowcaseHusk(sw, active.stageX - 3.0, active.stageY, active.stageZ + 0.6, 120.0);
            spawnShowcaseHusk(sw, active.stageX - 1.0, active.stageY, active.stageZ + 1.5, 120.0);
            spawnShowcaseHusk(sw, active.stageX + 1.0, active.stageY, active.stageZ + 1.5, 120.0);
            spawnShowcaseHusk(sw, active.stageX + 3.0, active.stageY, active.stageZ + 0.6, 120.0);
            spawnCrystallizeShard(sw, active.stageX - 1.6, active.stageY + 0.25, active.stageZ - 0.3, Element.PYRO, 18.0f);
            spawnCrystallizeShard(sw, active.stageX + 1.6, active.stageY + 0.25, active.stageZ - 0.3, Element.HYDRO, 18.0f);
        }
        if (t == 26) {
            fireElementBeam(sw, p, active.stageX - 1.6, active.stageY + 0.6, active.stageZ - 0.3, Element.ANEMO);
            fireElementBeam(sw, p, active.stageX + 1.6, active.stageY + 0.6, active.stageZ - 0.3, Element.ANEMO);
            SandstormAndRimegrassManager.tryTriggerSandstorm(sw, p, new Vec3(active.stageX, active.stageY, active.stageZ), 5.5, 90, 500.0, 0.0);
        }
        if (t == 144) advancePhase(sw, p, 2);
    }

    // === 02. RIMEGRASS: RIMEQUOD (Dendro -> Cryo, 8.4s = 168 ticks) ===
    private static void tickRimequod(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 2, TOTAL_SECTIONS,
                    "RIMEGRASS (DENDRO + CRYO)",
                    "RIMEQUOD",
                    "Dendro applied onto Cryo Aura",
                    "Snares enemies in a 6s curling Frost-Thorn cage (rooting mobs & -30% Dendro/Cryo/Electro RES).",
                    "When the 6s Thornveil expires, it erupts in a massive AoE Rimequod Dendro Bloom!",
                    ReactionType.RIMEQUOD.argbColor());
            Mob m1 = spawnShowcaseHusk(sw, active.stageX + 1.8, active.stageY, active.stageZ, 120.0);
            Mob m2 = spawnShowcaseHusk(sw, active.stageX - 1.8, active.stageY, active.stageZ, 120.0);
            primeAura(sw, m1, Element.CRYO);
            primeAura(sw, m2, Element.CRYO);
        }
        if (t == 20) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.DENDRO);
                strikeElement(sw, p, mob, Element.DENDRO, 2.0f, 500.0, "show_rimequod");
            }
        }
        if (t == 168) advancePhase(sw, p, 3);
    }

    // === 03. RIMEGRASS: RIMELINE (Cryo -> Dendro, 6.8s = 136 ticks) ===
    private static void tickRimeline(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 3, TOTAL_SECTIONS,
                    "RIMEGRASS (CRYO + DENDRO)",
                    "RIMELINE",
                    "Cryo applied onto Dendro Aura",
                    "Deals initial Cryo DMG and sprouts a 10s frosty Rimeline Sporefield on the ground.",
                    "Every 2 seconds, the Sporefield flares with icy AoE Cryo DMG!",
                    ReactionType.RIMELINE.argbColor());
            spawnShowcaseDummy(sw, active.stageX, active.stageY, active.stageZ, Element.DENDRO);
            Mob m1 = spawnShowcaseHusk(sw, active.stageX + 2.2, active.stageY, active.stageZ + 0.5, 120.0);
            Mob m2 = spawnShowcaseHusk(sw, active.stageX - 2.2, active.stageY, active.stageZ + 0.5, 120.0);
            primeAura(sw, m1, Element.DENDRO);
            primeAura(sw, m2, Element.DENDRO);
        }
        if (t == 22) {
            LivingEntity center = firstLiveMob();
            if (center != null) {
                fireElementBeam(sw, p, center.getX(), center.getY() + 1.0, center.getZ(), Element.CRYO);
                strikeElement(sw, p, center, Element.CRYO, 2.0f, 500.0, "show_rimeline");
            }
        }
        if (t == 136) advancePhase(sw, p, 4);
    }

    // === 04. RIMELINE: GALVANIZED (Electro inside Rimeline Sporefield, 7.6s = 152 ticks) ===
    private static void tickGalvanized(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 4, TOTAL_SECTIONS,
                    "RIMEGRASS SYNERGY",
                    "GALVANIZED",
                    "Electro Hits inside an Active Rimeline Sporefield",
                    "Electro strikes inside a Rimeline Sporefield build Galvanized stacks (x1 -> x2 -> x3).",
                    "When the Sporefield flares (every 2s), all 3 stacks detonate as massive bonus Electro DMG!",
                    0xFFD08CFF);
            spawnShowcaseHusk(sw, active.stageX + 1.5, active.stageY, active.stageZ, 120.0);
            spawnShowcaseHusk(sw, active.stageX - 1.5, active.stageY, active.stageZ, 120.0);
            SandstormAndRimegrassManager.spawnRimelineSporefield(sw, p, new Vec3(active.stageX, active.stageY, active.stageZ), 90, 500.0, 0.0);
        }
        // Stack x1 -> x2 -> x3 BEFORE the first 40-tick flare, then stack x3 again BEFORE the 80-tick flare!
        if (t == 10 || t == 20 || t == 30 || t == 58 || t == 66 || t == 74) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.ELECTRO);
                strikeElement(sw, p, mob, Element.ELECTRO, 1.0f, 500.0, "show_galv_" + t);
            }
        }
        if (t == 152) advancePhase(sw, p, 5);
    }

    // === 05. ROOT (Geo + Dendro side-by-side walking slowness demo, 6.8s = 136 ticks) ===
    private static void tickRoot(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 5, TOTAL_SECTIONS,
                    "GEO + DENDRO REACTION",
                    "ROOT",
                    "Geo  +  Dendro Aura  (Front: Rooted  vs  Back: Normal)",
                    "Deals 0.5x Burning-tier Geo DMG and tints enemies earthy green-brown.",
                    "Inflicts heavy Slowness lasting 2x Freeze duration — watch the Rooted mob fall far behind!",
                    ReactionType.ROOT.argbColor());
            Mob rootedHusk = spawnShowcaseHusk(sw, active.stageX + 4.0, active.stageY, active.stageZ - 0.8, 120.0);
            Mob normalHusk = spawnShowcaseHusk(sw, active.stageX + 4.0, active.stageY, active.stageZ + 1.1, 120.0);
            rootedHusk.setYRot(90.0f);
            normalHusk.setYRot(90.0f);
            primeAura(sw, rootedHusk, Element.DENDRO);
        }
        // Keep both walking screen-left (+X) to screen-right (-X) across the stage!
        if (t >= 4 && t % 10 == 0) {
            for (LivingEntity le : liveStageMobs()) {
                if (le instanceof Mob m) {
                    m.getNavigation().moveTo(active.stageX - 4.8, active.stageY, m.getZ(), 1.25);
                }
            }
        }
        if (t == 22) {
            List<LivingEntity> mobs = liveStageMobs();
            if (!mobs.isEmpty()) {
                LivingEntity target = mobs.get(0);
                fireElementBeam(sw, p, target.getX(), target.getY() + 1.0, target.getZ(), Element.GEO);
                strikeElement(sw, p, target, Element.GEO, 2.0f, 500.0, "show_root");
            }
        }
        if (t == 136) advancePhase(sw, p, 6);
    }

    // === 06. SOLIDIFY (Geo -> Dendro Core -> Golden Proximity Mines + Detonation!, 7.8s = 156 ticks) ===
    private static void tickSolidify(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 6, TOTAL_SECTIONS,
                    "GEO + BLOOM SYNERGY",
                    "SOLIDIFY",
                    "Geo applied onto Bloom Dendro Cores",
                    "Transforms Bloom Cores into Golden Proximity Mines (2x lifetime, 2x cap, 2x DMG, 0.5x radius).",
                    "Watch the husks walk onto the Golden Mines and trigger concentrated 2x Bloom blasts!",
                    ReactionType.SOLIDIFY.argbColor());
            spawnShowcaseHusk(sw, active.stageX + 2.6, active.stageY, active.stageZ - 0.3, 120.0);
            spawnShowcaseHusk(sw, active.stageX - 2.6, active.stageY, active.stageZ - 0.3, 120.0);
            spawnDendroCore(sw, p, active.stageX - 1.0, active.stageY + 0.1, active.stageZ - 0.3);
            spawnDendroCore(sw, p, active.stageX, active.stageY + 0.1, active.stageZ - 0.3);
            spawnDendroCore(sw, p, active.stageX + 1.0, active.stageY + 0.1, active.stageZ - 0.3);
        }
        if (t == 26) {
            fireElementBeam(sw, p, active.stageX, active.stageY + 0.4, active.stageZ - 0.3, Element.GEO);
            ElementalCombatEngine.triggerSolidifyOnNearbyBlooms(sw, p, new Vec3(active.stageX, active.stageY, active.stageZ), 5.5, 90, 500.0, 0.0);
        }
        // Walk the two husks straight onto the Golden Proximity Mines so they step on & detonate them live!
        if (t >= 54 && t <= 120) {
            for (LivingEntity le : liveStageMobs()) {
                if (le instanceof Mob m) {
                    if (t % 6 == 0) {
                        m.getNavigation().moveTo(active.stageX, active.stageY, active.stageZ - 0.3, 1.35);
                    }
                    double dx = active.stageX - m.getX();
                    double dz = (active.stageZ - 0.3) - m.getZ();
                    double dist = Math.hypot(dx, dz);
                    if (dist > 0.35 && t % 4 == 0) {
                        m.setDeltaMovement((dx / dist) * 0.17, m.getDeltaMovement().y, (dz / dist) * 0.17);
                        m.syncVelocity = true;
                    }
                }
            }
        }
        if (t == 156) advancePhase(sw, p, 7);
    }

    // === 07. DISPERSION (Photo + Hydro -> 6-Color Rainbow Spectrum Across 6 Targets!, 7.2s = 144 ticks) ===
    private static void tickDispersion(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 7, TOTAL_SECTIONS,
                    "PHOTO (LIGHT) REACTION",
                    "DISPERSION",
                    "Photo  +  Hydro Aura  (Center Prism -> 6 Surrounding Targets)",
                    "Refracts light through Hydro to hit up to 6 nearby enemies left-to-right!",
                    "Applies & Swirls all 6 spectrum elements: Pyro · Geo · Dendro · Anemo · Cryo · Electro.",
                    ReactionType.DISPERSION.argbColor());
            // Center Hydro prism dummy in front, PLUS 6 completely aura-less Husks behind it left-to-right!
            spawnShowcaseDummy(sw, active.stageX, active.stageY, active.stageZ - 1.4, Element.HYDRO);
            double[] xs = {-4.4, -2.65, -0.9, 0.9, 2.65, 4.4};
            for (int i = 0; i < xs.length; i++) {
                double zOff = (i == 0 || i == 5) ? 0.5 : 1.3;
                spawnShowcaseHusk(sw, active.stageX + xs[i], active.stageY, active.stageZ + zOff, 120.0);
            }
        }
        if (t == 36) {
            LivingEntity prism = firstLiveMob();
            if (prism != null) {
                fireElementBeam(sw, p, prism.getX(), prism.getY() + 1.0, prism.getZ(), Element.PHOTO);
                strikeElement(sw, p, prism, Element.PHOTO, 1.0f, 500.0, "show_disp_" + t);
            }
        }
        if (t == 144) advancePhase(sw, p, 8);
    }

    // === 08. INFRARED (Photo + Pyro Single-Target + AoE 3x Delayed Flares!, 8.6s = 172 ticks) ===
    private static void tickInfrared(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 8, TOTAL_SECTIONS,
                    "PHOTO (LIGHT) REACTION",
                    "INFRARED",
                    "Photo  +  Pyro Aura (Works Single-Target & AoE!)",
                    "Grants 3 crimson Infrared charges (pulsing ring on the target).",
                    "Each of the next 3 elemental hits fires a 1s-delayed 1U Pyro + 3x Burning AoE Flare!",
                    ReactionType.INFRARED.argbColor());
            spawnShowcaseDummy(sw, active.stageX, active.stageY, active.stageZ, Element.PYRO);
        }
        if (t == 20) {
            LivingEntity dummy = firstLiveMob();
            if (dummy != null) {
                fireElementBeam(sw, p, dummy.getX(), dummy.getY() + 1.0, dummy.getZ(), Element.PHOTO);
                strikeElement(sw, p, dummy, Element.PHOTO, 1.0f, 500.0, "show_ir_init");
            }
        }
        // 3 spaced elemental hits -> 3 distinct 1s-delayed crimson Infrared Flares!
        if (t == 46 || t == 78 || t == 110) {
            LivingEntity dummy = firstLiveMob();
            if (dummy != null) {
                Element hitEl = (t == 46) ? Element.HYDRO : (t == 78 ? Element.ELECTRO : Element.CRYO);
                fireElementBeam(sw, p, dummy.getX(), dummy.getY() + 1.0, dummy.getZ(), hitEl);
                strikeElement(sw, p, dummy, hitEl, 1.0f, 500.0, "show_ir_hit_" + t);
            }
        }
        if (t == 172) advancePhase(sw, p, 9);
    }

    // === 09. ULTRAVIOLET (Photo + Electro -> UV Glow & +Elemental DMG Comparison!, 7.2s = 144 ticks) ===
    private static void tickUltraviolet(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 9, TOTAL_SECTIONS,
                    "PHOTO (LIGHT) REACTION",
                    "ULTRAVIOLET",
                    "Photo  +  Electro Aura  (Left: Normal  vs  Right: UV-Debuffed)",
                    "Deals Superconduct-tier Electro DMG and inflicts a 12s UV Violet glow.",
                    "Boosts all Elemental DMG taken by +(30% + 0.03% x EM) — compare right vs left hits!",
                    ReactionType.ULTRAVIOLET.argbColor());
            // Screen-Left (+X): normal control dummy vs Screen-Right (-X): Electro-infused UV dummy + Husk!
            spawnShowcaseDummy(sw, active.stageX + 2.8, active.stageY, active.stageZ, null);
            spawnShowcaseDummy(sw, active.stageX - 0.2, active.stageY, active.stageZ, Element.ELECTRO);
            Mob m = spawnShowcaseHusk(sw, active.stageX - 2.8, active.stageY, active.stageZ, 120.0);
            primeAura(sw, m, Element.ELECTRO);
        }
        if (t == 22) {
            List<LivingEntity> mobs = liveStageMobs();
            for (int i = 1; i < mobs.size(); i++) {
                LivingEntity mob = mobs.get(i);
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PHOTO);
                strikeElement(sw, p, mob, Element.PHOTO, 1.0f, 1000.0, "show_uv_init_" + i);
            }
        }
        // Strike BOTH control (left) and UV-glowing (right) with identical Pyro hits so +60% damage jump is obvious!
        if (t == 64 || t == 96) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PYRO);
                strikeElement(sw, p, mob, Element.PYRO, 1.0f, 500.0, "show_uv_cmp_" + t);
            }
        }
        if (t == 144) advancePhase(sw, p, 10);
    }

    // === 10. PHOTOSYNTHESIS (Photo + Dendro -> 3s 10% Recorded DMG Dendro Burst!, 7.8s = 156 ticks) ===
    private static void tickPhotosynthesis(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 10, TOTAL_SECTIONS,
                    "PHOTO (LIGHT) REACTION",
                    "PHOTOSYNTHESIS",
                    "Photo  +  Dendro Aura",
                    "Activates a 12s radiant lime ring that accumulates all damage taken by the target.",
                    "Every 3s, detonates 10% of accumulated DMG as bonus Dendro DMG + reapplies 1U Dendro!",
                    ReactionType.PHOTOSYNTHESIS.argbColor());
            spawnShowcaseDummy(sw, active.stageX, active.stageY, active.stageZ, Element.DENDRO);
        }
        if (t == 18) {
            LivingEntity dummy = firstLiveMob();
            if (dummy != null) {
                fireElementBeam(sw, p, dummy.getX(), dummy.getY() + 1.0, dummy.getZ(), Element.PHOTO);
                strikeElement(sw, p, dummy, Element.PHOTO, 1.0f, 500.0, "show_ps_init");
            }
        }
        if (t == 34 || t == 46 || t == 58 || t == 70) {
            LivingEntity dummy = firstLiveMob();
            if (dummy != null) {
                fireElementBeam(sw, p, dummy.getX(), dummy.getY() + 1.0, dummy.getZ(), Element.ELECTRO);
                strikeElement(sw, p, dummy, Element.ELECTRO, 1.0f, 500.0, "show_ps_dmg_" + t);
            }
        }
        if (t == 156) advancePhase(sw, p, 11);
    }

    // === 11. GROWTH (Photo -> Dendro Core -> Swells Huge & Detonates +150% Bloom!, 8.0s = 160 ticks) ===
    private static void tickGrowth(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 11, TOTAL_SECTIONS,
                    "PHOTO + BLOOM SYNERGY",
                    "GROWTH",
                    "Photo applied onto Bloom Dendro Cores",
                    "Every 1U Photo swells existing Dendro Cores by +50% volume & +50% base Bloom DMG!",
                    "Watch all 3 Cores grow x1 -> x2 -> x3 massive and erupt in giant boosted Bloom blasts!",
                    ReactionType.GROWTH.argbColor());
            spawnShowcaseHusk(sw, active.stageX + 2.6, active.stageY, active.stageZ + 1.2, 120.0);
            spawnShowcaseHusk(sw, active.stageX - 2.6, active.stageY, active.stageZ + 1.2, 120.0);
            spawnDendroCore(sw, p, active.stageX - 1.8, active.stageY + 0.1, active.stageZ - 0.2);
            spawnDendroCore(sw, p, active.stageX, active.stageY + 0.1, active.stageZ - 0.2);
            spawnDendroCore(sw, p, active.stageX + 1.8, active.stageY + 0.1, active.stageZ - 0.2);
        }
        if (t == 22 || t == 44 || t == 66) {
            fireElementBeam(sw, p, active.stageX, active.stageY + 0.45, active.stageZ - 0.2, Element.PHOTO);
            SandstormAndRimegrassManager.tryTriggerGrowthOnNearbyBlooms(sw, new Vec3(active.stageX, active.stageY, active.stageZ), 5.5, 1.0f);
        }
        // Cores naturally detonate at t=120 with huge grown AoE & +150% DMG!
        if (t == 160) advancePhase(sw, p, 12);
    }

    // === 12. LUMINESCENCE (Photo + Cryo Side-by-Side: Direct Blocked, Auras Apply, Transformative +50% DMG!, 9.0s = 180 ticks) ===
    private static void tickLuminescence(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 12, TOTAL_SECTIONS,
                    "PHOTO (LIGHT) REACTION",
                    "LUMINESCENCE",
                    "Photo + Cryo  (Left: Normal Control  vs  Center & Right: Luminescent)",
                    "Turns targets light-blue & transparent; blocks direct DMG while STILL applying elemental auras.",
                    "ONLY Transformative reactions can hurt them — and deal +50% DMG (compare Center vs Left)!",
                    ReactionType.LUMINESCENCE.argbColor());
            // Screen-Left (+X): normal control dummy; Center: Luminescent dummy; Screen-Right (-X): Luminescent Husk!
            spawnShowcaseDummy(sw, active.stageX + 2.8, active.stageY, active.stageZ, null);
            TrainingDummyEntity lumDummy = spawnShowcaseDummy(sw, active.stageX, active.stageY, active.stageZ, null);
            Mob lumHusk = spawnShowcaseHusk(sw, active.stageX - 2.8, active.stageY, active.stageZ, 120.0);
            // Prime exact 1.0U Cryo so Photo consumes 100% of Cryo -> clean Pyro aura + clean +50% Overloaded & Swirl!
            primeAura(sw, lumDummy, Element.CRYO, 1.0f);
            primeAura(sw, lumHusk, Element.CRYO, 1.0f);
        }
        if (t == 18) {
            // Trigger Luminescence on Center Dummy & Screen-Right Husk (EM=1500 -> 7.0s = 140 ticks duration!)
            List<LivingEntity> mobs = liveStageMobs();
            for (int i = 1; i < mobs.size(); i++) {
                LivingEntity mob = mobs.get(i);
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PHOTO);
                strikeElement(sw, p, mob, Element.PHOTO, 1.0f, 1500.0, "show_lum_init_" + i);
            }
        }
        if (t == 46) {
            // 1. Direct Pyro hit on ALL 3: Left takes direct Pyro DMG; Center & Right block direct DMG ("LUMINESCENT") yet cleanly gain Pyro aura!
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PYRO);
                strikeElement(sw, p, mob, Element.PYRO, 2.0f, 500.0, "show_lum_pyro");
            }
        }
        if (t == 80) {
            // 2. Electro onto Pyro -> Transformative OVERLOADED! Center & Right take +50% HIGHER Overloaded DMG (18.7 vs 12.5 on Left)!
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.ELECTRO);
                strikeElement(sw, p, mob, Element.ELECTRO, 2.0f, 500.0, "show_lum_overload");
            }
        }
        if (t == 112) {
            // 3. Reapply Hydro on ALL 3 + Anemo -> Transformative SWIRL (+50% DMG on Center & Right vs Left)!
            for (LivingEntity mob : liveStageMobs()) {
                primeAura(sw, mob, Element.HYDRO, 1.0f);
            }
        }
        if (t == 120) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.ANEMO);
                strikeElement(sw, p, mob, Element.ANEMO, 1.0f, 500.0, "show_lum_swirl");
            }
        }
        if (t == 180) advancePhase(sw, p, 13);
    }

    // === 13. DIFFRACTION (Photo -> Geo Crystallize Shards -> Photo AoE + Chain Photo Reactions!, 7.0s = 140 ticks) ===
    private static void tickDiffraction(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 13, TOTAL_SECTIONS,
                    "PHOTO + GEO SYNERGY",
                    "DIFFRACTION",
                    "Photo applied near Geo Crystallize Shards",
                    "Shatters Geo Crystallize shards for AoE Photo DMG equal to each crystal's Shield HP.",
                    "Also sparks 1U Photo across nearby enemies — chaining straight into Photo reactions!",
                    ReactionType.DIFFRACTION.argbColor());
            Mob m1 = spawnShowcaseHusk(sw, active.stageX + 2.0, active.stageY, active.stageZ + 0.6, 120.0);
            Mob m2 = spawnShowcaseHusk(sw, active.stageX - 2.0, active.stageY, active.stageZ + 0.6, 120.0);
            primeAura(sw, m1, Element.ELECTRO);
            primeAura(sw, m2, Element.PYRO);
            spawnCrystallizeShard(sw, active.stageX - 1.3, active.stageY + 0.25, active.stageZ - 0.6, Element.PYRO, 24.0f);
            spawnCrystallizeShard(sw, active.stageX, active.stageY + 0.25, active.stageZ - 0.1, Element.HYDRO, 24.0f);
            spawnCrystallizeShard(sw, active.stageX + 1.3, active.stageY + 0.25, active.stageZ - 0.6, Element.ELECTRO, 24.0f);
            spawnCrystallizeShard(sw, active.stageX, active.stageY + 0.25, active.stageZ + 0.9, Element.CRYO, 24.0f);
        }
        if (t == 30) {
            fireElementBeam(sw, p, active.stageX, active.stageY + 0.5, active.stageZ, Element.PHOTO);
            SandstormAndRimegrassManager.tryTriggerDiffraction(sw, p, new Vec3(active.stageX, active.stageY, active.stageZ), 5.5, 90, 500.0, 0.0);
        }
        if (t == 140) advancePhase(sw, p, 14);
    }

    // === 14. PURIFY (Photo + Abyss -> Golden AoE Strip + 1.5x Photo DMG + Coexisting Dispersion!, 7.4s = 148 ticks) ===
    private static void tickPurify(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 14, TOTAL_SECTIONS,
                    "PHOTO + ABYSS REACTION",
                    "PURIFY",
                    "Photo  +  Abyss Aura (Also reacts with coexisting elements!)",
                    "Strips Abyss in an AoE golden wave & amplifies Photo DMG taken by 1.5x for 4 + 0.01xEM s.",
                    "Simultaneously triggers coexisting reactions (here: Abyss + Hydro triggers Purify + Dispersion)!",
                    ReactionType.PURIFY.argbColor());
            Mob center = spawnShowcaseHusk(sw, active.stageX, active.stageY, active.stageZ - 0.8, 120.0);
            Mob left = spawnShowcaseHusk(sw, active.stageX + 2.6, active.stageY, active.stageZ + 0.8, 120.0);
            Mob right = spawnShowcaseHusk(sw, active.stageX - 2.6, active.stageY, active.stageZ + 0.8, 120.0);
            primeAura(sw, center, Element.ABYSS);
            primeAura(sw, center, Element.HYDRO);
            primeAura(sw, left, Element.ABYSS);
            primeAura(sw, right, Element.ABYSS);
        }
        if (t == 26) {
            LivingEntity center = firstLiveMob();
            if (center != null) {
                fireElementBeam(sw, p, center.getX(), center.getY() + 1.0, center.getZ(), Element.PHOTO);
                strikeElement(sw, p, center, Element.PHOTO, 1.0f, 500.0, "show_purify_1");
            }
        }
        if (t == 76) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PHOTO);
                strikeElement(sw, p, mob, Element.PHOTO, 1.0f, 500.0, "show_purify_2");
            }
        }
        if (t == 148) advancePhase(sw, p, 15);
    }

    // === 15. CORRUPT (Abyss + Pyro -> Static Circular Purple Scorch Field!, 7.0s = 140 ticks) ===
    private static void tickCorrupt(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 15, TOTAL_SECTIONS,
                    "ABYSS (VOID) REACTION",
                    "CORRUPT",
                    "Abyss  +  Pyro Aura",
                    "Ignites a static circular purple Scorch Field lasting 3x Burning duration.",
                    "Continuously pulses Burning Pyro DMG and reapplies BOTH Pyro & Abyss auras inside!",
                    ReactionType.CORRUPT.argbColor());
            Mob m1 = spawnShowcaseHusk(sw, active.stageX + 1.5, active.stageY, active.stageZ, 120.0);
            Mob m2 = spawnShowcaseHusk(sw, active.stageX - 1.5, active.stageY, active.stageZ, 120.0);
            primeAura(sw, m1, Element.PYRO);
            primeAura(sw, m2, Element.PYRO);
        }
        if (t == 24) {
            LivingEntity first = firstLiveMob();
            if (first != null) {
                fireElementBeam(sw, p, first.getX(), first.getY() + 1.0, first.getZ(), Element.ABYSS);
                strikeElement(sw, p, first, Element.ABYSS, 2.0f, 500.0, "show_corrupt");
            }
        }
        if (t == 140) advancePhase(sw, p, 16);
    }

    // === 16. ABSORB (Abyss + Electro WIDE-RANGE GROUPING & COLLISION!, 8.0s = 160 ticks) ===
    private static void tickAbsorb(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 16, TOTAL_SECTIONS,
                    "ABYSS (VOID) REACTION",
                    "ABSORB",
                    "Abyss Aura + Electro Aura across Two Enemies (Up to 10 Blocks Apart!)",
                    "Links enemies with an Abyssal Void Tether that yanks & groups them tightly within 2 blocks!",
                    "When the tethered pair slams together, both detonate with Overload-scaled Collision DMG!",
                    ReactionType.ABSORB.argbColor());
            // Two pairs spread WIDE apart (7.6 & 7.0 blocks apart!) with normal HP (<150) so Absorb yanks them flying together!
            Mob a1 = spawnShowcaseHusk(sw, active.stageX + 3.8, active.stageY, active.stageZ - 0.7, 120.0);
            Mob b1 = spawnShowcaseHusk(sw, active.stageX - 3.8, active.stageY, active.stageZ - 0.7, 120.0);
            Mob a2 = spawnShowcaseHusk(sw, active.stageX + 3.5, active.stageY, active.stageZ + 1.5, 120.0);
            Mob b2 = spawnShowcaseHusk(sw, active.stageX - 3.5, active.stageY, active.stageZ + 1.5, 120.0);
            primeAura(sw, a1, Element.ABYSS);
            primeAura(sw, a1, Element.ELECTRO);
            primeAura(sw, b1, Element.ABYSS);
            primeAura(sw, b1, Element.ELECTRO);
            primeAura(sw, a2, Element.ABYSS);
            primeAura(sw, a2, Element.ELECTRO);
            primeAura(sw, b2, Element.ABYSS);
            primeAura(sw, b2, Element.ELECTRO);
        }
        if (t == 24) {
            List<LivingEntity> mobs = liveStageMobs();
            if (mobs.size() >= 4) {
                // Pair 1 (front pair, 7.6 blocks apart!)
                fireElementBeam(sw, p, mobs.get(0).getX(), mobs.get(0).getY() + 1.0, mobs.get(0).getZ(), Element.ABYSS);
                fireElementBeam(sw, p, mobs.get(1).getX(), mobs.get(1).getY() + 1.0, mobs.get(1).getZ(), Element.ELECTRO);
                SandstormAndRimegrassManager.tryPairAbsorbEntities(sw, p, mobs.get(0), 90, 500.0, 0.0);
                // Pair 2 (back pair, 7.0 blocks apart!)
                fireElementBeam(sw, p, mobs.get(2).getX(), mobs.get(2).getY() + 1.0, mobs.get(2).getZ(), Element.ABYSS);
                fireElementBeam(sw, p, mobs.get(3).getX(), mobs.get(3).getY() + 1.0, mobs.get(3).getZ(), Element.ELECTRO);
                SandstormAndRimegrassManager.tryPairAbsorbEntities(sw, p, mobs.get(2), 90, 500.0, 0.0);
            }
        }
        if (t == 160) advancePhase(sw, p, 17);
    }

    // === 17. WITHER (Abyss + Dendro -> Domino Infectious Spread across 4 Mobs!, 8.0s = 160 ticks) ===
    private static void tickWither(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 17, TOTAL_SECTIONS,
                    "ABYSS (VOID) REACTION",
                    "WITHER",
                    "Abyss  +  Dendro Aura  (Infectious Domino Spread!)",
                    "Deals 0.5x Burning Abyss DMG over 2x duration while keeping BOTH Abyss & Dendro active.",
                    "Watch Wither infectiously jump from the leftmost mob across every nearby Dendro target!",
                    ReactionType.WITHER.argbColor());
            // Spaced 3.0 blocks apart (<= 4.5m spread radius, while skipping 2 hops = 6.0m > 4.5m) for a crisp 1->2->3->4 domino infection wave!
            double[] xs = {4.5, 1.5, -1.5, -4.5};
            for (double dx : xs) {
                Mob m = spawnShowcaseHusk(sw, active.stageX + dx, active.stageY, active.stageZ, 120.0);
                primeAura(sw, m, Element.DENDRO, 2.5f);
            }
        }
        if (t == 20) {
            LivingEntity leftmost = firstLiveMob();
            if (leftmost != null) {
                fireElementBeam(sw, p, leftmost.getX(), leftmost.getY() + 1.0, leftmost.getZ(), Element.ABYSS);
                strikeElement(sw, p, leftmost, Element.ABYSS, 2.0f, 500.0, "show_wither");
            }
        }
        if (t == 160) advancePhase(sw, p, 18);
    }

    // === 18. DISRUPT (Abyss + Cryo -> Breaks Freeze, CC-Immune & +60% DMG Taken!, 7.4s = 148 ticks) ===
    private static void tickDisrupt(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 18, TOTAL_SECTIONS,
                    "ABYSS (VOID) REACTION",
                    "DISRUPT",
                    "Abyss  +  Cryo / Frozen Aura  (Left: Normal  vs  Right: Disrupted)",
                    "Instantly shatters Freeze & grants complete CC-immunity for 3 + 0.01xEM seconds.",
                    "Target turns berserk: takes +60% ALL DMG (compare Right vs Left) & deals +100% Cryo DMG!",
                    ReactionType.DISRUPT.argbColor());
            spawnShowcaseDummy(sw, active.stageX + 2.8, active.stageY, active.stageZ, null);
            Mob m1 = spawnShowcaseHusk(sw, active.stageX - 0.2, active.stageY, active.stageZ, 120.0);
            Mob m2 = spawnShowcaseHusk(sw, active.stageX - 2.6, active.stageY, active.stageZ, 120.0);
            for (Mob m : List.of(m1, m2)) {
                primeAura(sw, m, Element.CRYO);
                GenshinAttachments.getAura(m).applyFrozen(3.0f, false);
                ElementalCombatEngine.syncEntityAura(sw, m, GenshinAttachments.getAura(m));
            }
        }
        if (t == 26) {
            // Shatter Freeze into Disrupt!
            List<LivingEntity> mobs = liveStageMobs();
            for (int i = 1; i < mobs.size(); i++) {
                LivingEntity mob = mobs.get(i);
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.ABYSS);
                strikeElement(sw, p, mob, Element.ABYSS, 2.0f, 1000.0, "show_disrupt_init_" + i);
            }
        }
        if (t == 66 || t == 98) {
            // Compare identical Pyro hits on Normal Control (Left) vs +60% Disrupted (Right)!
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.0, mob.getZ(), Element.PYRO);
                strikeElement(sw, p, mob, Element.PYRO, 1.0f, 500.0, "show_disrupt_cmp_" + t);
            }
        }
        if (t == 148) advancePhase(sw, p, 19);
    }

    // === 19. REPLICA (Abyss + Hydro -> Translucent Purple Exact-Model Clones!, 8.2s = 164 ticks) ===
    private static void tickReplica(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, 19, TOTAL_SECTIONS,
                    "ABYSS (VOID) REACTION",
                    "REPLICA",
                    "Abyss  +  Hydro Aura",
                    "Summons translucent cosmic-purple Hydro clones replicating the EXACT enemy models!",
                    "Each Replica hunts & battles its original target (and cannot trigger recursive Replicas).",
                    ReactionType.REPLICA.argbColor());
            IronGolem golem = new IronGolem(EntityTypes.IRON_GOLEM, sw);
            golem.snapTo(active.stageX + 2.2, active.stageY, active.stageZ, 180.0f, 0.0f);
            golem.setPersistenceRequired();
            if (golem.getAttribute(Attributes.MAX_HEALTH) != null) {
                golem.getAttribute(Attributes.MAX_HEALTH).setBaseValue(140.0);
                golem.setHealth(140.0f);
            }
            sw.addFreshEntity(golem);
            active.stageEntities.add(golem);
            primeAura(sw, golem, Element.HYDRO);

            WitherSkeleton ws = new WitherSkeleton(EntityTypes.WITHER_SKELETON, sw);
            ws.snapTo(active.stageX - 2.2, active.stageY, active.stageZ, 180.0f, 0.0f);
            ws.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            ws.setPersistenceRequired();
            if (ws.getAttribute(Attributes.MAX_HEALTH) != null) {
                ws.getAttribute(Attributes.MAX_HEALTH).setBaseValue(135.0);
                ws.setHealth(135.0f);
            }
            sw.addFreshEntity(ws);
            active.stageEntities.add(ws);
            primeAura(sw, ws, Element.HYDRO);
        }
        if (t == 26) {
            for (LivingEntity mob : liveStageMobs()) {
                fireElementBeam(sw, p, mob.getX(), mob.getY() + 1.3, mob.getZ(), Element.ABYSS);
                strikeElement(sw, p, mob, Element.ABYSS, 2.0f, 500.0, "show_replica");
            }
        }
        if (t == 164) advancePhase(sw, p, 20);
    }

    // === 20. OUTRO (3.5s = 70 ticks) ===
    private static void tickOutro(ServerLevel sw, ServerPlayer p, int t) {
        if (t == 0) {
            clearStageEntities(sw, active);
            sendBanner(p, true, -1, TOTAL_SECTIONS,
                    "GENSHINCRAFT MOD SHOWCASE",
                    "ALL 19 NEW REACTIONS COMPLETE!",
                    "Rimegrass & Galvanized · Geo-Dendro · Photo (Light) · Abyss (Void)",
                    "Every reaction works with Characters, Elemental Enchantments & Infused Target Dummies!",
                    "GenshinCraft for Minecraft 26.4.1",
                    0xFFFFD966);
        }
        if (t == 65 && !active.doneFlagWritten) {
            active.doneFlagWritten = true;
            writeFlag("showcase_done.flag", "DONE");
        }
        if (t == 75) {
            stop(sw.getServer());
        }
    }

    // === HELPERS ===
    private static void advancePhase(ServerLevel sw, ServerPlayer p, int next) {
        active.phase = next;
        active.tickInPhase = -1;
        SandstormAndRimegrassManager.clearAll(sw.getServer());
        SandstormAndRimegrassManager.syncWorldZones(sw);
    }

    private static void clearStageEntities(ServerLevel sw, ActiveShowcase s) {
        for (Entity e : s.stageEntities) {
            if (e != null && !e.isRemoved()) e.discard();
        }
        s.stageEntities.clear();
        AABB box = new AABB(s.stageX - 24, s.stageY - 4, s.stageZ - 24, s.stageX + 24, s.stageY + 18, s.stageZ + 24);
        for (Entity e : sw.getEntitiesOfClass(Entity.class, box,
                ent -> !(ent instanceof ServerPlayer)
                        && (ent instanceof Mob || ent instanceof DendroCoreEntity
                        || ent instanceof CrystallizeShardEntity || ent instanceof ReplicaEntity))) {
            e.discard();
        }
        SandstormAndRimegrassManager.clearAll(sw.getServer());
        SandstormAndRimegrassManager.syncWorldZones(sw);
    }

    private static void lockCamera(ServerLevel sw, ServerPlayer player, ActiveShowcase s, boolean forceTeleport) {
        if (forceTeleport || player.distanceToSqr(s.camX, s.camY, s.camZ) > 0.04
                || Math.abs(player.getYRot() - s.camYaw) > 0.5f || Math.abs(player.getXRot() - s.camPitch) > 0.5f) {
            player.teleportTo(sw, s.camX, s.camY, s.camZ, Set.of(), s.camYaw, s.camPitch, false);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.setNoGravity(true);
        player.getAbilities().flying = true;
    }

    private static Mob spawnShowcaseHusk(ServerLevel sw, double x, double y, double z, double hp) {
        Husk mob = new Husk(EntityTypes.HUSK, sw);
        mob.snapTo(x, y, z, 180.0f, 0.0f);
        mob.setPersistenceRequired();
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        if (mob.getAttribute(Attributes.MAX_HEALTH) != null) {
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            mob.setHealth((float) hp);
        }
        sw.addFreshEntity(mob);
        active.stageEntities.add(mob);
        return mob;
    }

    private static TrainingDummyEntity spawnShowcaseDummy(ServerLevel sw, double x, double y, double z, Element infused) {
        TrainingDummyEntity dummy = new TrainingDummyEntity(ModEntities.TRAINING_DUMMY, sw);
        dummy.snapTo(x, y, z, 180.0f, 0.0f);
        dummy.setYHeadRot(180.0f);
        dummy.yBodyRot = 180.0f;
        if (infused != null) {
            dummy.setInfusedElement(infused);
        }
        sw.addFreshEntity(dummy);
        if (infused != null) {
            primeAura(sw, dummy, infused);
        }
        active.stageEntities.add(dummy);
        return dummy;
    }

    private static void spawnCrystallizeShard(ServerLevel sw, double x, double y, double z, Element el, float shieldHp) {
        CrystallizeShardEntity shard = new CrystallizeShardEntity(ModEntities.CRYSTALLIZE_SHARD, sw);
        shard.snapTo(x, y, z, 0f, 0f);
        shard.configure(el, shieldHp);
        sw.addFreshEntity(shard);
        active.stageEntities.add(shard);
    }

    private static void spawnDendroCore(ServerLevel sw, ServerPlayer p, double x, double y, double z) {
        DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, sw);
        core.snapTo(x, y, z, 0f, 0f);
        core.configure(p.getUUID(), 90, 500.0, DendroCoreEntity.BloomVariant.STANDARD, 0.0, 0.0, 1.0, false);
        sw.addFreshEntity(core);
        active.stageEntities.add(core);
    }

    private static void primeAura(ServerLevel sw, LivingEntity entity, Element el) {
        primeAura(sw, entity, el, 2.0f);
    }

    private static void primeAura(ServerLevel sw, LivingEntity entity, Element el, float gauge) {
        AuraState aura = GenshinAttachments.getAura(entity);
        if (el == Element.PHOTO || el == Element.ANEMO || el == Element.GEO) {
            aura.setInnateAura(el, gauge, 0.04f);
        } else {
            aura.setAura(el, gauge, 0.05f);
        }
        ElementalCombatEngine.syncEntityAura(sw, entity, aura);
    }

    private static void strikeElement(ServerLevel sw, ServerPlayer p, LivingEntity target,
                                      Element el, float gauge, double showcaseEm, String icdKey) {
        PlayerGenshinData pd = GenshinAttachments.getPlayerData(p);
        CharacterInstance ci = pd.getActiveCharacter();
        ComputedStats baseStats = pd.computeStats(ci);
        ComputedStats showStats = new ComputedStats(
                baseStats.maxHp(), baseStats.baseAtk(), Math.max(24.0, baseStats.totalAtk()),
                baseStats.baseDef(), baseStats.totalDef(),
                Math.max(showcaseEm, baseStats.em()), baseStats.er(),
                Math.max(0.55, baseStats.critRate()), Math.max(1.20, baseStats.critDmg()),
                baseStats.healingBonus(), baseStats.allDmgBonus(),
                baseStats.normalDmgBonus(), baseStats.burstDmgBonus(),
                baseStats.elementDmgBonus(),
                baseStats.activeTwoPieceSets(), baseStats.activeFourPieceSets(),
                baseStats.activeResonances()
        );
        ElementalCombatEngine.dealElementalHit(
                sw, p, target, ci, showStats, el,
                showStats.totalAtk(), 1.35, 1.5, gauge,
                icdKey, true, false, false, false);
    }

    private static void fireElementBeam(ServerLevel sw, ServerPlayer p, double tx, double ty, double tz, Element el) {
        Vec3 from = new Vec3(active.camX, active.camY + 1.15, active.camZ + 0.9);
        Vec3 diff = new Vec3(tx - from.x, ty - from.y, tz - from.z);
        float yaw = (float) Math.atan2(diff.x, diff.z);
        float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                from.x, from.y, from.z, yaw, pitch, (float) Math.max(1.5, diff.length()), 0.34f, el.rgbColor(), 1);
        GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                tx, ty - 0.5, tz, 0f, 0f, 2.4f, 0.32f, el.rgbColor(), 0);
    }

    private static List<LivingEntity> liveStageMobs() {
        List<LivingEntity> list = new ArrayList<>();
        for (Entity e : active.stageEntities) {
            if (e instanceof LivingEntity le && le.isAlive()) {
                list.add(le);
            }
        }
        return list;
    }

    private static LivingEntity firstLiveMob() {
        for (Entity e : active.stageEntities) {
            if (e instanceof LivingEntity le && le.isAlive()) return le;
        }
        return null;
    }

    private static void sendBanner(ServerPlayer p, boolean show, int idx, int total,
                                   String category, String title, String formula,
                                   String desc1, String desc2, int accentArgb) {
        ServerPlayNetworking.send(p, new GenshinNetworking.ShowcaseBannerPayload(
                show, idx, total, category, title, formula, desc1, desc2, accentArgb));
    }

    private static void writeFlag(String fileName, String content) {
        try {
            Files.writeString(Path.of(fileName), content);
        } catch (Exception ignored) {
        }
    }
}
