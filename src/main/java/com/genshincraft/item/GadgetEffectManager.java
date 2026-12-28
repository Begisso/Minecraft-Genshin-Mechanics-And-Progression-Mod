package com.genshincraft.item;

import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.WorldSenseRules;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodEffectHandler;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.gcsim.GcsimBuffEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.world.AbyssalDomainManager;
import com.genshincraft.world.LocalLegendManager;
import com.genshincraft.world.SandstormAndRimegrassManager;
import com.genshincraft.world.StygianDomainManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side execution engine for ALL 32 Genshin Impact Gadgets + 10% Local Legend / Boss drop roller!
 */
public final class GadgetEffectManager {
    private static final Random RNG = new Random();

    private static final class ActiveWindField {
        final String dimId;
        final double x, y, z;
        int remainingTicks;
        ActiveWindField(String dimId, double x, double y, double z, int ticks) {
            this.dimId = dimId; this.x = x; this.y = y; this.z = z; this.remainingTicks = ticks;
        }
    }

    private static final Map<UUID, ActiveWindField> ACTIVE_WIND_FIELDS = new ConcurrentHashMap<>();

    private GadgetEffectManager() {}

    /**
     * Rolls the exact 10% chance to drop a random Genshin Impact Gadget from a defeated Local Legend or Boss!
     * Pure chance constant: {@link GenshinGadgetType#BOSS_AND_LEGEND_DROP_CHANCE} (0.10).
     */
    public static GenshinGadgetType tryDropRandomGadget(ServerLevel world, ServerPlayer killer,
                                                        double x, double y, double z,
                                                        String sourceLabel, Random rng) {
        if (world == null || rng == null) return null;
        if (rng.nextDouble() >= GenshinGadgetType.BOSS_AND_LEGEND_DROP_CHANCE) return null;
        GenshinGadgetType picked = GenshinGadgetType.random(rng);
        Item item = ModItems.gadgetItemFor(picked);
        if (item == null) return null;
        ItemStack stack = new ItemStack(item, 1);
        if (killer != null && killer.getInventory().add(stack)) {
            // Added straight to inventory!
        } else {
            ItemEntity ie = new ItemEntity(world, x, y + 0.4, z, stack);
            ie.setDeltaMovement((rng.nextDouble() - 0.5) * 0.22, 0.35, (rng.nextDouble() - 0.5) * 0.22);
            world.addFreshEntity(ie);
        }
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.8, z, 28, 0.9, 0.9, 0.9, 0.14);
        world.playSound(null, x, y, z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.35f);
        if (killer != null) {
            com.genshincraft.archive.ArchiveCatalog.recordGadgetDiscovery(killer, picked, false);
            killer.sendSystemMessage(Component.literal("★ GADGET DROP (10% · " + sourceLabel + "): "
                    + picked.displayName + " [" + picked.region + "]!")
                    .withStyle(s -> s.withColor(picked.accentRgb)));
            killer.sendSystemMessage(Component.literal("  ✦ " + picked.effectSummary)
                    .withStyle(s -> s.withColor(0xD8EEFF)));
        }
        return picked;
    }

    /** Executes the activated Genshin Gadget's Minecraft + GenshinCraft adapted effect! */
    public static boolean activateGadget(ServerLevel world, ServerPlayer player, ItemStack stack, GenshinGadgetType type) {
        if (world == null || player == null || type == null) return false;
        com.genshincraft.archive.ArchiveCatalog.recordGadgetDiscovery(player, type, false);
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance active = data.getActiveCharacter();
        ComputedStats stats = active != null ? data.computeStats(active) : null;
        Vec3 pos = player.position();
        Vec3 look = player.getLookAngle();

        return switch (type) {
            case NRE -> useNre(world, player, data, active);
            case WIND_CATCHER -> useWindCatcher(world, player, pos);
            case PORTABLE_WAYPOINT -> usePortableWaypoint(world, player, stack, pos);
            case PARAMETRIC_TRANSFORMER -> useParametricTransformer(world, player, data, pos);
            case ADEPTI_STOVE -> useAdeptiStove(world, player, data, pos);
            case TREASURE_COMPASS -> useTreasureCompass(world, player, pos);
            case RED_FEATHER_FAN -> useRedFeatherFan(world, player, data, pos);
            case OMNI_NET -> useOmniNet(world, player, pos, look);
            case SEED_DISPENSARY -> useSeedDispensary(world, player);
            case MEMENTO_LENS -> useMementoLens(world, player, pos);
            case PECULIAR_PINION -> usePeculiarPinion(world, player, active, stats, pos);
            case LUMENSTONE_ADJUVANT -> useLumenstoneAdjuvant(world, player, pos);
            case ELDER_TREE_BOON -> useElderTreeBoon(world, player);
            case WINDSONG_LYRE -> useWindsongLyre(world, player, data, pos);
            case KUSAVA -> useKusava(world, player, data, active, stats, pos);
            case SORUSH -> useSorush(world, player, active, stats, pos);
            case CRYSTALFLY_TRAP -> useCrystalflyTrap(world, player, data, pos);
            case WIND_GENERATOR -> useWindGenerator(world, player, pos);
            case KAMERA -> useKamera(world, player, pos, look);
            case SERENITEA_POT -> useSereniteaPot(world, player, data, pos);
            case WARMING_BOTTLE -> useWarmingBottle(world, player, pos);
            case LAUNCH_TUBE -> useLaunchTube(world, player, active, stats, pos, look);
            case XIAO_LANTERN -> useXiaoLantern(world, player, data, pos);
            case MINI_SEELIE -> useMiniSeelie(world, player, data, pos);
            case CLOUD_RETAINER_DEVICE -> useCloudRetainerDevice(world, player, active, stats, pos);
            case LILOUPAR -> useLiloupar(world, player, data, active, stats, pos, look);
            case NIGHTSOUL_TOTEM -> useNightsoulTotem(world, player, data, active, pos);
            case PHLOGISTON_JET -> usePhlogistonJet(world, player, pos, look);
            case MOONWHEEL_RESONATOR -> useMoonwheelResonator(world, player, data, active, stats, pos);
            case KUUHENKI_LANTERN -> useKuuhenkiLantern(world, player, pos);
            case FISHING_STABILIZER -> useFishingStabilizer(world, player, pos);
            case CASKET_OF_TOMES -> useCasketOfTomes(world, player, data, pos);
        };
    }

    /** Ticks active ongoing gadget buffs (Mini Seelie loot magnet, Red Feather Fan Elytra boost, Wind Generator updraft!). */
    public static void tickPlayerGadgetBuffs(ServerPlayer player, PlayerGenshinData data, long time) {
        if (player == null || data == null || !player.isAlive()) return;
        ServerLevel world = player.level();

        // 1. Mini Seelie Companion: 6-block loot magnet + golden Seelie orb particles!
        if (data.gcsim.hasStatus("gadget_mini_seelie")) {
            if (time % 4 == 0) {
                double ang = (time * 0.14);
                world.sendParticles(new DustParticleOptions(0xFFE678, 1.25f),
                        player.getX() + Math.cos(ang) * 1.15,
                        player.getY() + 1.55 + Math.sin(time * 0.2) * 0.18,
                        player.getZ() + Math.sin(ang) * 1.15,
                        2, 0.05, 0.05, 0.05, 0.01);
                for (ItemEntity ie : world.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6.5),
                        e -> e.isAlive() && !e.hasPickUpDelay())) {
                    Vec3 pull = player.position().add(0, 0.6, 0).subtract(ie.position());
                    double len = pull.length();
                    if (len > 0.35) {
                        ie.setDeltaMovement(ie.getDeltaMovement().add(pull.scale(0.18 / len)));
                        ie.syncVelocity = true;
                    }
                }
            }
        }

        // 2. Red Feather Fan: boosts Elytra flight speed smoothly & sparkles red feathers!
        if (data.gcsim.hasStatus("gadget_red_feather_fan") && player.isFallFlying()) {
            Vec3 look = player.getLookAngle();
            Vec3 vel = player.getDeltaMovement();
            double speed = vel.length();
            if (speed < 1.55) {
                player.setDeltaMovement(vel.add(look.x * 0.055, look.y * 0.035, look.z * 0.055));
                player.syncVelocity = true;
            }
            if (time % 3 == 0) {
                world.sendParticles(new DustParticleOptions(0xFF5C66, 1.3f),
                        player.getX(), player.getY() + 0.6, player.getZ(), 2, 0.25, 0.15, 0.25, 0.02);
            }
        }

        // 3. Wind-Powered Wind Generator persistent 8s Anemo Updraft Field!
        ActiveWindField wf = ACTIVE_WIND_FIELDS.get(player.getUUID());
        if (wf != null) {
            wf.remainingTicks--;
            if (wf.remainingTicks <= 0 || !wf.dimId.equals(world.dimension().identifier().toString())) {
                ACTIVE_WIND_FIELDS.remove(player.getUUID());
            } else {
                if (time % 5 == 0) {
                    world.sendParticles(ParticleTypes.CLOUD, wf.x, wf.y + 0.5, wf.z, 6, 1.6, 1.4, 1.6, 0.08);
                    world.sendParticles(new DustParticleOptions(0x6EEAC8, 1.4f), wf.x, wf.y + 1.2, wf.z, 8, 1.8, 1.8, 1.8, 0.05);
                }
                double dx = player.getX() - wf.x;
                double dz = player.getZ() - wf.z;
                if (dx * dx + dz * dz <= 4.2 * 4.2 && player.getY() >= wf.y - 1.0 && player.getY() <= wf.y + 9.5) {
                    Vec3 v = player.getDeltaMovement();
                    if (v.y < 0.62 && !player.isShiftKeyDown()) {
                        player.setDeltaMovement(v.x, Math.min(0.65, v.y + 0.16), v.z);
                        player.fallDistance = 0f;
                        player.syncVelocity = true;
                    }
                }
                if (time % 10 == 0) {
                    AABB box = new AABB(wf.x - 5.0, wf.y - 1.0, wf.z - 5.0, wf.x + 5.0, wf.y + 5.0, wf.z + 5.0);
                    for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class, box,
                            e -> ElementalCombatEngine.canAffectEntity(player, e) && !ElementalCombatEngine.isBossEntity(e))) {
                        Vec3 pull = new Vec3(wf.x - near.getX(), 0.18, wf.z - near.getZ()).scale(0.14);
                        near.setDeltaMovement(near.getDeltaMovement().add(pull));
                        near.syncVelocity = true;
                    }
                }
            }
        }
    }

    public static void clearAll() {
        ACTIVE_WIND_FIELDS.clear();
    }

    // ==================== INDIVIDUAL GADGET IMPLEMENTATIONS ====================

    private static boolean useNre(ServerLevel world, ServerPlayer player, PlayerGenshinData data, CharacterInstance active) {
        int bestSlot = -1;
        double bestScore = -1.0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (st.getItem() instanceof GenshinFoodItem) {
                FoodDef fd = FoodRegistry.get(GenshinFoodItem.getDishId(st));
                if (fd != null && (fd.category() == FoodDef.Category.HEAL || fd.category() == FoodDef.Category.REVIVE)) {
                    double score = 100.0 + fd.rarity() * 25.0 + fd.healPercent() * 100.0;
                    if (score > bestScore) { bestScore = score; bestSlot = i; }
                }
            } else {
                FoodProperties fp = st.get(DataComponents.FOOD);
                if (fp != null && fp.nutrition() > 0) {
                    double score = fp.nutrition() * 5.0 + fp.saturation() * 3.0;
                    if (score > bestScore) { bestScore = score; bestSlot = i; }
                }
            }
        }
        if (bestSlot < 0) {
            player.sendOverlayMessage(Component.literal("NRE: No healing dish or food found in inventory!").withStyle(s -> s.withColor(0xFF9966)));
            return false;
        }
        ItemStack food = inv.getItem(bestSlot);
        String name = food.getHoverName().getString();
        if (food.getItem() instanceof GenshinFoodItem) {
            FoodDef fd = FoodRegistry.get(GenshinFoodItem.getDishId(food));
            if (fd != null) FoodEffectHandler.applyDishEffects(player, fd);
        } else {
            FoodProperties fp = food.get(DataComponents.FOOD);
            if (fp != null) {
                player.getFoodData().eat(fp.nutrition(), fp.saturation());
                if (active != null) {
                    PartyManager.healCharacter(player, active, Math.max(4f, fp.nutrition() * 1.4f), false);
                }
            }
        }
        if (!player.isCreative()) food.shrink(1);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.0f, 1.15f);
        world.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 6, 0.4, 0.4, 0.4, 0.05);
        player.sendOverlayMessage(Component.literal("✦ NRE Quick-Ate: " + name).withStyle(s -> s.withColor(0x88FFAA)));
        PartyManager.syncToClient(player);
        return true;
    }

    private static boolean useWindCatcher(ServerLevel world, ServerPlayer player, Vec3 pos) {
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x * 1.15, 1.18, v.z * 1.15);
        player.fallDistance = 0f;
        player.syncVelocity = true;
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, true, false, true));
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.ANEMO, 4.5f, 0.45f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 1.1f, 1.2f);
        player.sendOverlayMessage(Component.literal("✦ Wind Catcher: Anemo Wind Current!").withStyle(s -> s.withColor(0x6EF2C8)));
        return true;
    }

    private static boolean usePortableWaypoint(ServerLevel world, ServerPlayer player, ItemStack stack, Vec3 pos) {
        if (player.isShiftKeyDown()) {
            if (AbyssalDomainManager.isPocketArenaDimension(world)) {
                player.sendOverlayMessage(Component.literal("Cannot place Portable Waypoint inside an Abyssal/Stygian Arena!").withStyle(s -> s.withColor(0xFF7766)));
                return false;
            }
            String dim = world.dimension().identifier().toString();
            int bx = player.blockPosition().getX();
            int by = player.blockPosition().getY();
            int bz = player.blockPosition().getZ();
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putString("wp_dim", dim);
                tag.putInt("wp_x", bx);
                tag.putInt("wp_y", by);
                tag.putInt("wp_z", bz);
            });
            world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
            world.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.0, pos.z, 20, 0.5, 0.8, 0.5, 0.04);
            player.sendOverlayMessage(Component.literal("✦ Portable Waypoint anchored at [" + bx + ", " + by + ", " + bz + "]!").withStyle(s -> s.withColor(0x66DDFF)));
            return false; // No long cooldown just for anchoring
        }
        if (AbyssalDomainManager.isPocketArenaDimension(world)) {
            player.sendOverlayMessage(Component.literal("Cannot teleport out of a sealed Domain challenge!").withStyle(s -> s.withColor(0xFF7766)));
            return false;
        }
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || !cd.copyTag().contains("wp_dim")) {
            player.sendOverlayMessage(Component.literal("Shift+Right-Click first to anchor your Portable Waypoint!").withStyle(s -> s.withColor(0xFFCC66)));
            return false;
        }
        CompoundTag tag = cd.copyTag();
        String dim = tag.getStringOr("wp_dim", "");
        int wx = tag.getIntOr("wp_x", 0);
        int wy = tag.getIntOr("wp_y", 64);
        int wz = tag.getIntOr("wp_z", 0);
        ServerLevel targetLevel = null;
        if (world.getServer() != null) {
            for (ServerLevel lvl : world.getServer().getAllLevels()) {
                if (lvl.dimension().identifier().toString().equals(dim)) { targetLevel = lvl; break; }
            }
        }
        if (targetLevel == null) {
            player.sendOverlayMessage(Component.literal("Saved waypoint dimension is unavailable!").withStyle(s -> s.withColor(0xFF8866)));
            return false;
        }
        player.teleportTo(targetLevel, wx + 0.5, wy + 0.2, wz + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
        targetLevel.playSound(null, wx + 0.5, wy + 0.5, wz + 0.5, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.15f);
        targetLevel.sendParticles(ParticleTypes.PORTAL, wx + 0.5, wy + 1.0, wz + 0.5, 32, 0.6, 0.9, 0.6, 0.12);
        player.sendOverlayMessage(Component.literal("✦ Teleported to Portable Waypoint!").withStyle(s -> s.withColor(0x66DDFF)));
        return true;
    }

    private static boolean useParametricTransformer(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        Item[] fuels = {Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK, Items.ROTTEN_FLESH, Items.BONE, Items.STRING, Items.MELON_SEEDS, Items.WHEAT_SEEDS, Items.SAND, Items.GRAVEL};
        int needed = player.isCreative() ? 0 : 16;
        int avail = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && avail < needed; i++) {
            ItemStack st = inv.getItem(i);
            for (Item f : fuels) {
                if (st.is(f)) { avail += st.getCount(); break; }
            }
        }
        if (avail < needed) {
            player.sendOverlayMessage(Component.literal("Parametric Transformer needs 16 common materials (Stone/Dirt/Rotten Flesh/Bones/etc.)!").withStyle(s -> s.withColor(0xFFAA66)));
            return false;
        }
        int left = needed;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack st = inv.getItem(i);
            for (Item f : fuels) {
                if (st.is(f)) {
                    int take = Math.min(left, st.getCount());
                    st.shrink(take);
                    left -= take;
                    break;
                }
            }
        }
        Element gemEl = Element.sevenElements()[RNG.nextInt(7)];
        data.addGems(gemEl, MinecraftProgressionMaterials.TIER_SHARD, 2);
        data.talentBooks += 2;
        data.dustOfAzoth += 4;
        ItemStack[] bonus = {
                new ItemStack(Items.GOLD_INGOT, 4 + RNG.nextInt(5)),
                new ItemStack(Items.REDSTONE, 8 + RNG.nextInt(9)),
                new ItemStack(Items.AMETHYST_SHARD, 4 + RNG.nextInt(5))
        };
        for (ItemStack b : bonus) {
            if (!player.getInventory().add(b)) {
                world.addFreshEntity(new ItemEntity(world, pos.x, pos.y + 0.5, pos.z, b));
            }
        }
        PartyManager.syncToClient(player);
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, gemEl, 5.0f, 0.5f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.1f, 1.2f);
        player.sendSystemMessage(Component.literal("✦ Parametric Transformer: +2 " + gemEl.displayName()
                + " Shards, +2 Talent Books, +4 Dust of Azoth, Gold, Redstone & Amethyst!")
                .withStyle(s -> s.withColor(0xFFD858)));
        return true;
    }

    private static boolean useAdeptiStove(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        player.getFoodData().eat(6, 6.0f);
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_adepti_stove", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 900).atkPct(0.15));
        PartyManager.syncToClient(player);
        ServerPlayNetworking.send(player, new GenshinNetworking.OpenScreenPayload("cook", ""));
        world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.6, pos.z, 18, 0.5, 0.3, 0.5, 0.03);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.PLAYERS, 1.0f, 1.1f);
        player.sendOverlayMessage(Component.literal("✦ Adepti Stove: Cooking Book Opened + +15% ATK Warmth (45s)!").withStyle(s -> s.withColor(0xFF9955)));
        return true;
    }

    private static boolean useTreasureCompass(ServerLevel world, ServerPlayer player, Vec3 pos) {
        BlockPos origin = player.blockPosition();
        String dimId = world.dimension().identifier().toString();
        var worldData = GenshinAttachments.getWorldData(world.getServer());
        int rad = 96;
        int minCx = (origin.getX() - rad) >> 4, maxCx = (origin.getX() + rad) >> 4;
        int minCz = (origin.getZ() - rad) >> 4, maxCz = (origin.getZ() + rad) >> 4;
        BlockPos best = null;
        double bestDistSq = (double) rad * rad;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                var chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos bp = entry.getKey();
                    double dSq = bp.distSqr(origin);
                    if (dSq >= bestDistSq) continue;
                    var be = entry.getValue();
                    if (be == null || !WorldSenseRules.isHighlightableChestBlock(be.getBlockState())) continue;
                    if (worldData.isPlayerPlacedChest(dimId, bp)) continue;
                    boolean hasLoot = (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity rbe)
                            ? (rbe.getLootTable() != null || !rbe.isEmpty())
                            : (be instanceof net.minecraft.world.Container c && !c.isEmpty());
                    if (!hasLoot) continue;
                    bestDistSq = dSq;
                    best = bp;
                }
            }
        }
        if (best == null) {
            player.sendOverlayMessage(Component.literal("✦ Treasure Compass: No unopened world-gen chests within 96m.").withStyle(s -> s.withColor(0xFFCC88)));
            return false;
        }
        Vec3 eye = player.getEyePosition().add(0, -0.2, 0);
        Vec3 dest = new Vec3(best.getX() + 0.5, best.getY() + 0.5, best.getZ() + 0.5);
        Vec3 diff = dest.subtract(eye);
        double dist = diff.length();
        Vec3 dir = dist > 1e-4 ? diff.normalize() : player.getLookAngle();
        for (double d = 1.0; d <= Math.min(dist, 22.0); d += 0.75) {
            Vec3 p = eye.add(dir.scale(d));
            world.sendParticles(new DustParticleOptions(0xFFE066, 1.5f), p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.01);
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.4f);
        String card = OculiCompassItem.cardinalDirection(diff.x, diff.z);
        player.sendOverlayMessage(Component.literal("✦ Treasure Chest " + Math.round(dist) + "m " + card
                + " [" + best.getX() + ", " + best.getY() + ", " + best.getZ() + "]!").withStyle(s -> s.withColor(0xFFE066)));
        return true;
    }

    private static boolean useRedFeatherFan(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        data.gcsim.setStatus("gadget_red_feather_fan", "gadget", 600);
        if (player.isFallFlying()) {
            Vec3 look = player.getLookAngle();
            player.setDeltaMovement(player.getDeltaMovement().add(look.scale(0.65)));
            player.syncVelocity = true;
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.9f, 1.3f);
        world.sendParticles(new DustParticleOptions(0xFF5C66, 1.6f), pos.x, pos.y + 1.0, pos.z, 22, 0.6, 0.5, 0.6, 0.05);
        player.sendOverlayMessage(Component.literal("✦ Red Feather Fan: +40% Elytra Flight Boost (30s)!").withStyle(s -> s.withColor(0xFF707A)));
        return true;
    }

    private static boolean useOmniNet(ServerLevel world, ServerPlayer player, Vec3 pos, Vec3 look) {
        LivingEntity target = findTargetInFront(world, player, pos, look, 14.0);
        if (target == null || ElementalCombatEngine.isBossEntity(target) || LocalLegendManager.isLocalLegend(target)) {
            player.sendOverlayMessage(Component.literal("Omni-Ubiquity Net: Aim at a non-boss mob/animal within 14m!").withStyle(s -> s.withColor(0xFFCC66)));
            return false;
        }
        if (target.getHealth() <= 60.0f) {
            ItemStack egg = SpawnEggItem.byId(target.getType())
                    .map(h -> new ItemStack(h.value()))
                    .orElse(ItemStack.EMPTY);
            if (!egg.isEmpty()) {
                if (!player.getInventory().add(egg)) {
                    world.addFreshEntity(new ItemEntity(world, target.getX(), target.getY() + 0.5, target.getZ(), egg));
                }
                world.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 0.8, target.getZ(), 24, 0.5, 0.6, 0.5, 0.06);
                world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.4f);
                String tName = target.getDisplayName().getString();
                target.discard();
                player.sendOverlayMessage(Component.literal("✦ Omni-Ubiquity Net captured: " + tName + " Spawn Egg!").withStyle(s -> s.withColor(0xFFD966)));
                return true;
            }
        }
        // Fallback if no spawn egg or >60 HP: golden snare roots target for 6s!
        AuraState ta = GenshinAttachments.getAura(target);
        ta.applyRoot(120);
        ElementalCombatEngine.syncEntityAura(world, target, ta);
        world.sendParticles(new DustParticleOptions(0xFFD966, 1.7f), target.getX(), target.getY() + 0.8, target.getZ(), 20, 0.5, 0.6, 0.5, 0.04);
        player.sendOverlayMessage(Component.literal("✦ Omni-Ubiquity Net snared target for 6s!").withStyle(s -> s.withColor(0xFFD966)));
        return true;
    }

    private static boolean useSeedDispensary(ServerLevel world, ServerPlayer player) {
        BlockPos origin = player.blockPosition();
        int harvested = 0;
        int grown = 0;
        for (int dx = -7; dx <= 7; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -7; dz <= 7; dz++) {
                    BlockPos bp = origin.offset(dx, dy, dz);
                    BlockState st = world.getBlockState(bp);
                    if (st.getBlock() instanceof CropBlock crop) {
                        if (crop.isMaxAge(st)) {
                            List<ItemStack> drops = Block.getDrops(st, world, bp, null, player, ItemStack.EMPTY);
                            for (ItemStack d : drops) {
                                if (!player.getInventory().add(d)) {
                                    world.addFreshEntity(new ItemEntity(world, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, d));
                                }
                            }
                            world.setBlockAndUpdate(bp, crop.getStateForAge(0));
                            harvested++;
                        } else {
                            int nextAge = Math.min(crop.getMaxAge(), crop.getAge(st) + 2);
                            world.setBlockAndUpdate(bp, crop.getStateForAge(nextAge));
                            grown++;
                        }
                    }
                }
            }
        }
        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 0.8, player.getZ(), 24, 3.5, 0.6, 3.5, 0.04);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BONE_MEAL_USE, SoundSource.PLAYERS, 1.0f, 1.1f);
        player.sendOverlayMessage(Component.literal("✦ Seed Dispensary: Harvested & replanted " + harvested + " crops, grew " + grown + " plants!")
                .withStyle(s -> s.withColor(0x88E858)));
        return true;
    }

    private static boolean useMementoLens(ServerLevel world, ServerPlayer player, Vec3 pos) {
        int count = 0;
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32.0),
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 240, 0, false, false, false));
            mob.removeEffect(MobEffects.INVISIBILITY);
            AuraState ma = GenshinAttachments.getAura(mob);
            for (Element el : Element.values()) ma.applyNamedResShred("memento_lens", el, 0.15, 240);
            if (LocalLegendManager.isLocalLegend(mob)) {
                LocalLegendManager.revealCloakedLegend(world, mob);
            }
            count++;
        }
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.ELECTRO, 10.0f, 0.55f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.3f);
        player.sendOverlayMessage(Component.literal("✦ Memento Lens: Revealed & -15% RES shredded " + count + " enemies (12s)!")
                .withStyle(s -> s.withColor(0xC89BFF)));
        return true;
    }

    private static boolean usePeculiarPinion(ServerLevel world, ServerPlayer player, CharacterInstance active, ComputedStats stats, Vec3 pos) {
        world.resetWeatherCycle();
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.DARKNESS);
        player.removeEffect(MobEffects.POISON);
        player.removeEffect(MobEffects.WITHER);
        player.removeEffect(MobEffects.SLOWNESS);
        player.removeEffect(MobEffects.WEAKNESS);
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, Element.ELECTRO, 7.5f, 0.50f);
        if (active != null && stats != null) {
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7.5),
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, active, stats, Element.ELECTRO,
                        stats.totalAtk(), 1.45, 1.0, 1.0f, "gadget_pinion", true, false, false, false);
            }
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.35f);
        player.sendOverlayMessage(Component.literal("✦ Peculiar Pinion: Cleared skies, cleansed debuffs & pulsed Electro!").withStyle(s -> s.withColor(0xB878FF)));
        return true;
    }

    private static boolean useLumenstoneAdjuvant(ServerLevel world, ServerPlayer player, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, true, false, true));
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.PHOTO, 8.5f, 0.55f);
        int broken = 0;
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8.5),
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            if (LocalLegendManager.stripLegendShield(world, mob, 180.0f)) broken++;
            else {
                AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                if (ma != null && ma.hasShield()) {
                    ma.absorbShieldDamage(180.0f, Element.PHOTO);
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    broken++;
                }
            }
            ElementalCombatEngine.applyExternalElement(world, mob, player, Element.PHOTO, 1.5f, 90, "gadget_lumenstone");
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 1.4f);
        player.sendOverlayMessage(Component.literal("✦ Lumenstone Adjuvant: Night Vision 60s · Purified " + broken + " enemy shields!").withStyle(s -> s.withColor(0xFFE680)));
        return true;
    }

    private static boolean useElderTreeBoon(ServerLevel world, ServerPlayer player) {
        if (AbyssalDomainManager.isPocketArenaDimension(world)) return false;
        BlockPos origin = player.blockPosition();
        int logs = 0;
        for (int dx = -6; dx <= 6 && logs < 32; dx++) {
            for (int dy = -2; dy <= 8 && logs < 32; dy++) {
                for (int dz = -6; dz <= 6 && logs < 32; dz++) {
                    BlockPos bp = origin.offset(dx, dy, dz);
                    BlockState st = world.getBlockState(bp);
                    if (st.is(BlockTags.LOGS)) {
                        List<ItemStack> drops = Block.getDrops(st, world, bp, null, player, ItemStack.EMPTY);
                        for (ItemStack d : drops) {
                            if (!player.getInventory().add(d)) {
                                world.addFreshEntity(new ItemEntity(world, player.getX(), player.getY() + 0.5, player.getZ(), d));
                            }
                        }
                        world.removeBlock(bp, false);
                        logs++;
                    }
                }
            }
        }
        world.sendParticles(new DustParticleOptions(0x8CE064, 1.5f), player.getX(), player.getY() + 1.0, player.getZ(), 24, 3.0, 2.0, 3.0, 0.04);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AXE_STRIP, SoundSource.PLAYERS, 1.0f, 1.2f);
        player.sendOverlayMessage(Component.literal("✦ Boon of the Elder Tree: Harvested " + logs + " wood logs!").withStyle(s -> s.withColor(0x8CE064)));
        return logs > 0;
    }

    private static boolean useWindsongLyre(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = data.getPartyCharacter(i);
            if (ci != null && !ci.ko) {
                float heal = (float) (data.computeStats(ci).maxHp() * 0.15);
                PartyManager.healCharacter(player, ci, heal, false);
            }
        }
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 0, true, false, true));
        for (Mob mob : world.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(10.0),
                m -> m.isAlive() && !ElementalCombatEngine.isBossEntity(m) && !LocalLegendManager.isLocalLegend(m))) {
            mob.setTarget(null);
            mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 3, false, false, false));
        }
        world.sendParticles(ParticleTypes.NOTE, pos.x, pos.y + 1.5, pos.z, 18, 1.4, 0.6, 1.4, 0.5);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 1.1f, 1.2f);
        PartyManager.syncToClient(player);
        player.sendOverlayMessage(Component.literal("✦ Windsong Lyre: Party Healed +15% · Soothed nearby mobs!").withStyle(s -> s.withColor(0x88F0D4)));
        return true;
    }

    private static boolean useKusava(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                     CharacterInstance active, ComputedStats stats, Vec3 pos) {
        if (active != null && stats != null) {
            float missing = Math.max(0f, (float) stats.maxHp() - player.getHealth());
            PartyManager.healCharacter(player, active, Math.max(4f, missing * 0.35f), false);
        }
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_kusava_em", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 300).em(100.0));
        LivingEntity near = world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(14.0),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
        Vec3 center = near != null ? near.position() : pos.add(player.getLookAngle().scale(3.5));
        for (int i = 0; i < 3; i++) {
            double ang = (Math.PI * 2.0 * i) / 3.0;
            DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, world);
            core.snapTo(center.x + Math.cos(ang) * 1.4, center.y + 0.3, center.z + Math.sin(ang) * 1.4, 0f, 0f);
            core.configure(player.getUUID(), active != null ? active.level : 60, stats != null ? stats.em() : 100.0);
            world.addFreshEntity(core);
        }
        AbilityVfxEngine.playShockwave(world, center.x, center.y + 0.3, center.z, Element.DENDRO, 4.5f, 0.45f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BONE_MEAL_USE, SoundSource.PLAYERS, 1.1f, 1.25f);
        PartyManager.syncToClient(player);
        player.sendOverlayMessage(Component.literal("✦ Kusava: Restored HP, +100 EM & spawned 3 Dendro Cores!").withStyle(s -> s.withColor(0x7CE852)));
        return true;
    }

    private static boolean useSorush(ServerLevel world, ServerPlayer player, CharacterInstance active, ComputedStats stats, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 28, 1, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false, true));
        player.removeEffect(MobEffects.WITHER);
        player.removeEffect(MobEffects.DARKNESS);
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.6, pos.z, Element.PHOTO, 7.5f, 0.50f);
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, Element.DENDRO, 6.5f, 0.48f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32.0),
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 180, 0, false, false, false));
            if (mob.distanceToSqr(player) <= 64.0 && active != null && stats != null) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, active, stats, Element.PHOTO,
                        stats.totalAtk(), 1.35, 1.0, 1.0f, "gadget_sorush", true, false, false, false);
            }
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, SoundSource.PLAYERS, 1.0f, 1.25f);
        player.sendOverlayMessage(Component.literal("✦ Sorush: Khvarena Bloom Pulse & 32m Scout!").withStyle(s -> s.withColor(0xFFAA68)));
        return true;
    }

    private static boolean useCrystalflyTrap(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        Element el = Element.sevenElements()[RNG.nextInt(7)];
        data.addGems(el, MinecraftProgressionMaterials.TIER_SHARD, 2);
        data.dustOfAzoth += 4;
        player.giveExperiencePoints(120);
        ItemStack glow = new ItemStack(Items.GLOWSTONE_DUST, 2);
        if (!player.getInventory().add(glow)) world.addFreshEntity(new ItemEntity(world, pos.x, pos.y + 0.5, pos.z, glow));
        PartyManager.syncToClient(player);
        world.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.0, pos.z, 26, 0.8, 0.8, 0.8, 0.08);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.35f);
        player.sendOverlayMessage(Component.literal("✦ Crystalfly Trap: Condensed +2 " + el.displayName() + " Shards, +4 Azoth & +120 XP!").withStyle(s -> s.withColor(0x78E8FF)));
        return true;
    }

    private static boolean useWindGenerator(ServerLevel world, ServerPlayer player, Vec3 pos) {
        ACTIVE_WIND_FIELDS.put(player.getUUID(), new ActiveWindField(
                world.dimension().identifier().toString(), pos.x, pos.y, pos.z, 160));
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.ANEMO, 4.5f, 0.45f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 1.1f, 1.1f);
        player.sendOverlayMessage(Component.literal("✦ Wind Generator: 8s Anemo Plunge Updraft Field deployed!").withStyle(s -> s.withColor(0x6EEAC8)));
        return true;
    }

    private static boolean useKamera(ServerLevel world, ServerPlayer player, Vec3 pos, Vec3 look) {
        LivingEntity target = findTargetInFront(world, player, pos, look, 20.0);
        world.sendParticles(ParticleTypes.END_ROD, pos.x + look.x * 2.0, pos.y + 1.4, pos.z + look.z * 2.0, 14, 0.3, 0.3, 0.3, 0.05);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1.0f, 1.8f);
        if (target == null) {
            player.sendOverlayMessage(Component.literal("✦ Kamera Snap! Aim at an enemy within 20m to analyze & inflict Ultraviolet!").withStyle(s -> s.withColor(0x70D8FF)));
            return true;
        }
        AuraState ta = GenshinAttachments.getAura(target);
        ta.applyUltraviolet(200, 0.25);
        if (!ElementalCombatEngine.isBossEntity(target) && !LocalLegendManager.isLocalLegend(target)) {
            ta.applyElectroStun(50);
        }
        ElementalCombatEngine.syncEntityAura(world, target, ta);
        String info = String.format("✦ Analysis [%s]: %.0f / %.0f HP · Ultraviolet (+25%% Elem DMG, 10s)!",
                target.getDisplayName().getString(), target.getHealth(), target.getMaxHealth());
        player.sendSystemMessage(Component.literal(info).withStyle(s -> s.withColor(0x70D8FF)));
        return true;
    }

    private static boolean useSereniteaPot(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = data.getPartyCharacter(i);
            if (ci != null && !ci.ko) {
                PartyManager.healCharacter(player, ci, (float) (data.computeStats(ci).maxHp() * 0.50), false);
            }
        }
        player.getFoodData().eat(16, 16.0f);
        player.removeAllEffects();
        AuraState pa = GenshinAttachments.getAura(player);
        pa.grantShield(Element.GEO, 24.0f, 300, "serenitea_pot");
        PartyManager.syncToClient(player);
        AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.5f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.25f);
        player.sendOverlayMessage(Component.literal("✦ Serenitea Pot: Full Party Sanctuary (+50% HP, Hunger & Geo Shield)!").withStyle(s -> s.withColor(0x72E4B4)));
        return true;
    }

    private static boolean useWarmingBottle(ServerLevel world, ServerPlayer player, Vec3 pos) {
        player.setTicksFrozen(0);
        player.removeEffect(MobEffects.SLOWNESS);
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0, true, false, true));
        AuraState pa = GenshinAttachments.getAura(player);
        pa.clearFrozen();
        ElementalCombatEngine.syncEntityAura(world, player, pa);
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, Element.PYRO, 6.0f, 0.45f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0),
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
            if (ma != null && ma.hasShield() && ma.getShieldElement() == Element.CRYO) {
                LocalLegendManager.stripLegendShield(world, mob, 220.0f);
            }
            ElementalCombatEngine.applyExternalElement(world, mob, player, Element.PYRO, 1.5f, 80, "gadget_warming");
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9f, 1.15f);
        player.sendOverlayMessage(Component.literal("✦ Warming Bottle: Thawed Frost, Fire Res 30s & Melted Cryo Shields!").withStyle(s -> s.withColor(0xFF7038)));
        return true;
    }

    private static boolean useLaunchTube(ServerLevel world, ServerPlayer player, CharacterInstance active, ComputedStats stats, Vec3 pos, Vec3 look) {
        Vec3 impact = pos.add(look.scale(7.5)).add(0, 1.0, 0);
        world.sendParticles(ParticleTypes.FIREWORK, impact.x, impact.y + 1.0, impact.z, 36, 1.4, 1.4, 1.4, 0.18);
        AbilityVfxEngine.playShockwave(world, impact.x, impact.y, impact.z, Element.PYRO, 5.8f, 0.48f);
        world.playSound(null, impact.x, impact.y, impact.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.1f, 1.05f);
        if (active != null && stats != null) {
            AABB box = new AABB(impact.x - 5.5, impact.y - 3.5, impact.z - 5.5, impact.x + 5.5, impact.y + 3.5, impact.z + 5.5);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box, e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, active, stats, Element.PYRO,
                        stats.totalAtk(), 1.80, 1.0, 1.5f, "gadget_launch_tube", true, false, false, false);
            }
        }
        player.sendOverlayMessage(Component.literal("✦ Launch Tube: Pyro Firework Barrage!").withStyle(s -> s.withColor(0xFF6648)));
        return true;
    }

    private static boolean useXiaoLantern(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 400, 1, true, false, true));
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_xiao_lantern", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 400).critRate(0.20));
        PartyManager.syncToClient(player);
        for (int i = 0; i < 14; i++) {
            world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 1.4 + i * 0.25, pos.z, 2, 0.35, 0.1, 0.35, 0.02);
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.35f);
        player.sendOverlayMessage(Component.literal("✦ Xiao Lantern: Luck II + +20% CRIT Rate (20s)!").withStyle(s -> s.withColor(0xFFCE54)));
        return true;
    }

    private static boolean useMiniSeelie(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        data.gcsim.setStatus("gadget_mini_seelie", "gadget", 1200);
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_mini_seelie_er", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 1200).erPct(0.15));
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 1200, 0, true, false, true));
        PartyManager.syncToClient(player);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ALLAY_AMBIENT_WITH_ITEM, SoundSource.PLAYERS, 1.0f, 1.3f);
        player.sendOverlayMessage(Component.literal("✦ Mini Seelie Active (60s): +15% ER, Speed & 6m Loot Magnet!").withStyle(s -> s.withColor(0xFFE678)));
        return true;
    }

    private static boolean useCloudRetainerDevice(ServerLevel world, ServerPlayer player, CharacterInstance active, ComputedStats stats, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 400, 1, true, false, true));
        Element el = active != null ? active.def().element() : Element.ANEMO;
        List<LivingEntity> targets = world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(18.0),
                e -> ElementalCombatEngine.canAffectEntity(player, e));
        if (!targets.isEmpty() && active != null && stats != null) {
            for (int i = 0; i < 5; i++) {
                LivingEntity t = targets.get(i % targets.size());
                ElementalCombatEngine.dealElementalHit(world, player, t, active, stats, el,
                        stats.totalAtk(), 0.72, 1.0, 0.8f, "gadget_cloud_retainer_" + i, true, false, false, false);
                Vec3 diff = t.position().add(0, 0.9, 0).subtract(pos.add(0, 1.4, 0));
                float yaw = (float) Math.atan2(diff.x, diff.z);
                float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        pos.x, pos.y + 1.4, pos.z, yaw, pitch, (float) Math.max(2.0, diff.length()), 0.35f, el.rgbColor() & 0xFFFFFF, 0);
            }
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 1.0f, 1.35f);
        player.sendOverlayMessage(Component.literal("✦ Cloud Retainer's Device: 5 Homing " + el.displayName() + " Bolts + Jump Boost II!").withStyle(s -> s.withColor(0x78E8D8)));
        return true;
    }

    private static boolean useLiloupar(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                       CharacterInstance active, ComputedStats stats, Vec3 pos, Vec3 look) {
        world.resetWeatherCycle();
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_liloupar_em", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 400).em(120.0));
        Vec3 spawn = pos.add(look.x * 5.0, 0.1, look.z * 5.0);
        SandstormAndRimegrassManager.spawnSandstormTornado(world, player, spawn.x, spawn.y, spawn.z,
                active != null ? active.level : 70, stats != null ? stats.em() : 120.0, 0.0);
        PartyManager.syncToClient(player);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.0f, 0.85f);
        player.sendOverlayMessage(Component.literal("✦ Liloupar: Summoned Geo Sandstorm Tornado + +120 EM (20s)!").withStyle(s -> s.withColor(0xE6B85C)));
        return true;
    }

    private static boolean useNightsoulTotem(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                             CharacterInstance active, Vec3 pos) {
        data.gcsim.setStatus("nightsoul_totem", "gadget", 300);
        data.gcsim.activeNightsoulBlessing = true;
        data.gcsim.activeNightsoulMax = Math.max(100f, data.gcsim.activeNightsoulMax);
        data.gcsim.activeNightsoulValue = Math.min(data.gcsim.activeNightsoulMax, data.gcsim.activeNightsoulValue + 40f);
        if (active != null) {
            active.currentEnergy = Math.min(active.def().burstEnergyCost(), active.currentEnergy + 25f);
        }
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 1, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 1, true, false, true));
        int wardsShred = 0;
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                e -> LocalLegendManager.isLocalLegend(e))) {
            if (LocalLegendManager.shredVoidWardHits(world, mob, 8)) wardsShred++;
        }
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, Element.PYRO, 6.0f, 0.48f);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 1.0f, 1.25f);
        PartyManager.syncToClient(player);
        player.sendOverlayMessage(Component.literal("✦ Saurian Nightsoul Totem: +40 Nightsoul · +25 Energy · 3× Void Ward Shred (15s)"
                + (wardsShred > 0 ? " · -8 Ward Hits!" : "!")).withStyle(s -> s.withColor(0xFF8C38)));
        return true;
    }

    private static boolean usePhlogistonJet(ServerLevel world, ServerPlayer player, Vec3 pos, Vec3 look) {
        player.setDeltaMovement(look.x * 1.45, Math.max(0.72, look.y * 1.2 + 0.48), look.z * 1.45);
        player.fallDistance = 0f;
        player.syncVelocity = true;
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false, true));
        world.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.5, pos.z, 26, 0.45, 0.35, 0.45, 0.08);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.1f);
        player.sendOverlayMessage(Component.literal("✦ Phlogiston Jet Boost!").withStyle(s -> s.withColor(0xFF6030)));
        return true;
    }

    private static boolean useMoonwheelResonator(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                 CharacterInstance active, ComputedStats stats, Vec3 pos) {
        data.gcsim.setStatus("moonwheel_resonator", "gadget", 300);
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_moonwheel_dmg", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.15));
        AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.4, pos.z, Element.HYDRO, 9.0f, 0.55f);
        int wildShred = 0;
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12.0),
                e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            if (LocalLegendManager.shredWildHuntGrayHp(world, mob, 650.0f)) {
                wildShred++;
            } else if (active != null && stats != null) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, active, stats, Element.HYDRO,
                        stats.totalAtk(), 1.35, 1.0, 1.0f, "gadget_moonwheel", true, false, false, false);
            }
        }
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.8f, 1.55f);
        PartyManager.syncToClient(player);
        player.sendOverlayMessage(Component.literal("✦ Moonwheel Resonator: Lunar Wave"
                + (wildShred > 0 ? " (-650 Wild Hunt Gray HP!)" : "") + " · Lunar Shred Empowered 15s!")
                .withStyle(s -> s.withColor(0x98FFEE)));
        return true;
    }

    private static boolean useKuuhenkiLantern(ServerLevel world, ServerPlayer player, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 900, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 900, 0, true, false, true));
        world.sendParticles(new DustParticleOptions(0xC8A6FF, 1.7f), pos.x, pos.y + 1.5, pos.z, 26, 0.9, 0.9, 0.9, 0.05);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.15f);
        List<GenshinNetworking.WorldZoneSnapshot> snaps = new java.util.ArrayList<>();
        LocalLegendManager.appendZoneSnapshots(world, snaps);
        AbyssalDomainManager.appendZoneSnapshots(world, snaps);
        StygianDomainManager.appendZoneSnapshots(world, snaps);
        int found = 0;
        for (var z : snaps) {
            if (z.kind() == GenshinNetworking.ZONE_LOCAL_LEGEND) {
                double d = Math.hypot(z.x() - pos.x, z.z() - pos.z);
                player.sendSystemMessage(Component.literal(String.format("  ☽ Local Legend: %.0fm away at [%.0f, %.0f, %.0f] (%d/%d HP)",
                        d, z.x(), z.y(), z.z(), z.remainingTicks(), z.maxTicks())).withStyle(s -> s.withColor(0xD8B4FF)));
                found++;
            } else if (z.kind() == GenshinNetworking.ZONE_ABYSSAL_GATE || z.kind() == GenshinNetworking.ZONE_STYGIAN_GATE) {
                double d = Math.hypot(z.x() - pos.x, z.z() - pos.z);
                String gName = z.kind() == GenshinNetworking.ZONE_STYGIAN_GATE ? "Stygian Domain Gate" : "Abyssal Domain Gate";
                player.sendSystemMessage(Component.literal(String.format("  ☽ %s: %.0fm away at [%.0f, %.0f, %.0f]",
                        gName, d, z.x(), z.y(), z.z())).withStyle(s -> s.withColor(0xFF9966)));
                found++;
            }
        }
        player.sendOverlayMessage(Component.literal("✦ Kuuhenki Lantern: Night Vision + Slow Falling (45s) · Detected " + found + " Legends/Gates!")
                .withStyle(s -> s.withColor(0xC8A6FF)));
        return true;
    }

    private static boolean useFishingStabilizer(ServerLevel world, ServerPlayer player, Vec3 pos) {
        player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1200, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 1200, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 1200, 0, true, false, true));
        ItemStack[] pool = {
                new ItemStack(Items.COD, 2), new ItemStack(Items.SALMON, 2),
                new ItemStack(Items.PRISMARINE_SHARD, 3), new ItemStack(Items.PRISMARINE_CRYSTALS, 2),
                new ItemStack(Items.NAUTILUS_SHELL, 1), new ItemStack(Items.GOLD_INGOT, 2)
        };
        ItemStack catchItem = pool[RNG.nextInt(pool.length)];
        if (!player.getInventory().add(catchItem)) {
            world.addFreshEntity(new ItemEntity(world, pos.x, pos.y + 0.5, pos.z, catchItem));
        }
        world.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 1.0, pos.z, 20, 0.7, 0.5, 0.7, 0.08);
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.PLAYERS, 1.0f, 1.2f);
        player.sendOverlayMessage(Component.literal("✦ Fishing Stabilizer: Reeled in " + catchItem.getCount() + "× "
                + catchItem.getHoverName().getString() + " + Ocean Buffs (60s)!").withStyle(s -> s.withColor(0x4CC8FF)));
        return true;
    }

    private static boolean useCasketOfTomes(ServerLevel world, ServerPlayer player, PlayerGenshinData data, Vec3 pos) {
        data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gadget_casket_dmg", "gadget", true, false, null,
                GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(0.18));
        PartyManager.syncToClient(player);
        ServerPlayNetworking.send(player, new GenshinNetworking.OpenScreenPayload("artifact_shaper", ""));
        world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BOOK_PAGE_TURN.value(), SoundSource.PLAYERS, 1.0f, 1.15f);
        player.sendOverlayMessage(Component.literal("✦ Casket of Tomes: Artifact Shaper Opened + +18% DMG Insight (20s)!").withStyle(s -> s.withColor(0xD498FF)));
        return true;
    }

    private static LivingEntity findTargetInFront(ServerLevel world, ServerPlayer player, Vec3 pos, Vec3 look, double range) {
        Vec3 eye = player.getEyePosition();
        LivingEntity best = null;
        double bestDot = 0.82;
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                ent -> ent != player && ent.isAlive() && !ElementalCombatEngine.isProtectedTamedDog(ent))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            double dist = to.length();
            if (dist < 0.2 || dist > range) continue;
            double dot = to.normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }
}
