package com.genshincraft.enchantment;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.inventory.ExpandedInventoryRules;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime engine & constants for GenshinCraft's 30 brand-new Custom Minecraft Enchantments
 * (joining the 25 Elemental Aspect/Arrow/Thorns enchantments for 55 Custom Minecraft Enchantments total,
 * all scaling cleanly with World Level!):
 * - Melee (8): vampiric_strike, executioner, armor_piercing, boss_slayer, thunder_caller, frostbite_edge, venomous_blade, reaper_harvest
 * - Ranged (4): sniper, volley, homing_shot, explosive_arrow
 * - Mining & Tools (5): vein_miner, auto_smelt, telekinesis, experience_surge, timber_feller
 * - Armor, Shields, Elytra, Fishing & Mace (13): vitality, swift_stride, spring_step, aegis_ward, leyline_attunement,
 *   night_owl, saturation_blessing, shield_bash, sky_soarer, wind_step, titan_poise, abyss_angler, meteor_slam
 */
public final class GenshinCustomEnchantments {
    private GenshinCustomEnchantments() {}

    public static final List<String> ALL_NEW_CUSTOM_IDS = List.of(
            "vampiric_strike", "executioner", "armor_piercing", "boss_slayer",
            "thunder_caller", "frostbite_edge", "venomous_blade", "reaper_harvest",
            "sniper", "volley", "homing_shot", "explosive_arrow",
            "vein_miner", "auto_smelt", "telekinesis", "experience_surge", "timber_feller",
            "vitality", "swift_stride", "spring_step", "aegis_ward", "leyline_attunement",
            "night_owl", "saturation_blessing", "shield_bash", "sky_soarer",
            "wind_step", "titan_poise", "abyss_angler", "meteor_slam"
    );

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final Identifier MOD_VITALITY = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "enchant_vitality");
    private static final Identifier MOD_SWIFT_STRIDE = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "enchant_swift_stride");
    private static final Identifier MOD_WIND_STEP = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "enchant_wind_step");
    private static final Identifier MOD_TITAN_POISE = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "enchant_titan_poise");

    private static final Map<UUID, Long> VAMPIRIC_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> THUNDER_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SHIELD_BASH_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> AEGIS_WARD_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SATURATION_TICK = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_CUSTOM_EFFECT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private record PendingLootMagnet(UUID playerUuid, String dimId, double x, double y, double z, int ticksLeft) {}
    private static final List<PendingLootMagnet> PENDING_MAGNETS = new ArrayList<>();

    public static void clearAll() {
        VAMPIRIC_CD.clear();
        THUNDER_CD.clear();
        SHIELD_BASH_CD.clear();
        AEGIS_WARD_TICK.clear();
        SATURATION_TICK.clear();
        synchronized (PENDING_MAGNETS) {
            PENDING_MAGNETS.clear();
        }
    }

    /** Reads the level of {@code genshincraft:<path>} on {@code stack} safely (0 if absent). */
    public static int getLevel(ItemStack stack, String path) {
        if (stack == null || stack.isEmpty() || path == null || path.isEmpty()) return 0;
        ItemEnchantments enchs = stack.getEnchantments();
        if (enchs == null || enchs.isEmpty()) return 0;
        for (var entry : enchs.entrySet()) {
            int lv = entry.getIntValue();
            if (lv <= 0) continue;
            var optKey = entry.getKey().unwrapKey();
            if (optKey.isEmpty()) continue;
            Identifier id = optKey.get().identifier();
            if (GenshinCraftMod.MOD_ID.equals(id.getNamespace()) && path.equals(id.getPath())) {
                return lv;
            }
        }
        return 0;
    }

    /** Sums {@code genshincraft:<path>} across all 4 armor slots of {@code entity}. */
    public static int getArmorSum(LivingEntity entity, String path) {
        if (entity == null) return 0;
        int sum = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            sum += getLevel(entity.getItemBySlot(slot), path);
        }
        return sum;
    }

    /** Reads {@code sky_soarer} from either the dedicated Elytra slot (115) or the Chest armor slot. */
    public static int getSkySoarerLevel(Player player) {
        if (player == null) return 0;
        int best = getLevel(player.getItemBySlot(EquipmentSlot.CHEST), "sky_soarer");
        ItemStack dedicated = player.getInventory().getItem(ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
        best = Math.max(best, getLevel(dedicated, "sky_soarer"));
        return best;
    }

    /** Pure ore/block smelting helper for Auto-Smelt (returns null if item does not smelt). */
    public static Item autoSmeltResult(Item raw) {
        if (raw == Items.RAW_IRON || raw == Items.IRON_ORE || raw == Items.DEEPSLATE_IRON_ORE) return Items.IRON_INGOT;
        if (raw == Items.RAW_GOLD || raw == Items.GOLD_ORE || raw == Items.DEEPSLATE_GOLD_ORE) return Items.GOLD_INGOT;
        if (raw == Items.RAW_COPPER || raw == Items.COPPER_ORE || raw == Items.DEEPSLATE_COPPER_ORE) return Items.COPPER_INGOT;
        if (raw == Items.ANCIENT_DEBRIS) return Items.NETHERITE_SCRAP;
        if (raw == Items.COBBLESTONE) return Items.STONE;
        if (raw == Items.COBBLED_DEEPSLATE) return Items.DEEPSLATE;
        if (raw == Items.SAND || raw == Items.RED_SAND) return Items.GLASS;
        if (raw == Items.CLAY_BALL) return Items.BRICK;
        if (raw == Items.NETHERRACK) return Items.NETHER_BRICK;
        return null;
    }

    public static int veinMinerBlockLimit(int level) {
        return Math.min(64, 4 + 4 * Math.max(1, level));
    }

    public static int timberFellerBlockLimit(int level) {
        return Math.min(96, 8 + 8 * Math.max(1, level));
    }

    public static float sniperDamageMultiplier(int level, double distanceBlocks) {
        if (level <= 0) return 1.0f;
        double factor = Math.min(1.0, Math.max(0.0, distanceBlocks / 24.0));
        return (float) (1.0 + 0.10 * level * factor);
    }

    public static double aegisWardShieldStrengthBonus(ServerPlayer player) {
        if (player == null) return 0.0;
        int lv = getLevel(player.getItemBySlot(EquipmentSlot.CHEST), "aegis_ward");
        return lv > 0 ? 0.08 * lv : 0.0;
    }

    /**
     * Unified Melee & Ranged damage modifier for all custom combat enchantments:
     * vampiric_strike, executioner, armor_piercing, boss_slayer, thunder_caller,
     * frostbite_edge, venomous_blade, meteor_slam, sniper, explosive_arrow!
     */
    public static float processCombatHit(ServerLevel world, DamageSource source, LivingEntity target, float amount) {
        if (world == null || source == null || target == null || !target.isAlive() || amount <= 0f) return amount;
        if (Boolean.TRUE.equals(IN_CUSTOM_EFFECT.get()) || ElementalCombatEngine.isInternalGenshinDamage()) return amount;

        IN_CUSTOM_EFFECT.set(Boolean.TRUE);
        try {
            float modified = amount;

            // === 1. RANGED ARROW ENCHANTMENTS (Sniper & Explosive Shot) ===
            if (source.getDirectEntity() instanceof AbstractArrow arrow) {
                ItemStack bow = arrow.getWeaponItem();
                if (bow != null && !bow.isEmpty()) {
                    int sniperLv = getLevel(bow, "sniper");
                    if (sniperLv > 0 && arrow.getOwner() != null) {
                        double dist = arrow.getOwner().distanceTo(target);
                        modified *= sniperDamageMultiplier(sniperLv, dist);
                    }
                    int expLv = getLevel(bow, "explosive_arrow");
                    if (expLv > 0) {
                        triggerExplosiveArrow(world, arrow, target.position(), expLv);
                    }
                }
            }

            // === 2. DIRECT MELEE ENCHANTMENTS ===
            if (source.isDirect() && source.getEntity() instanceof LivingEntity attacker
                    && !(attacker instanceof com.genshincraft.entity.ReplicaEntity)) {
                ItemStack weapon = attacker.getMainHandItem();
                if (!weapon.isEmpty()) {
                    long now = world.getGameTime();
                    int execLv = getLevel(weapon, "executioner");
                    if (execLv > 0 && target.getHealth() < target.getMaxHealth() * 0.50f) {
                        modified *= (1.0f + 0.12f * execLv);
                    }
                    int bossLv = getLevel(weapon, "boss_slayer");
                    if (bossLv > 0 && (ElementalCombatEngine.isBossEntity(target)
                            || com.genshincraft.world.LocalLegendManager.isLocalLegend(target)
                            || com.genshincraft.world.AbyssalDomainManager.isArenaMob(target))) {
                        modified *= (1.0f + 0.15f * bossLv);
                    }
                    int pierceLv = getLevel(weapon, "armor_piercing");
                    if (pierceLv > 0) {
                        float bonus = Math.max(0.5f, modified * (0.08f * pierceLv));
                        modified += bonus;
                    }
                    int vampLv = getLevel(weapon, "vampiric_strike");
                    if (vampLv > 0 && now >= VAMPIRIC_CD.getOrDefault(attacker.getUUID(), 0L)) {
                        VAMPIRIC_CD.put(attacker.getUUID(), now + 30L);
                        float heal = 0.5f + 0.35f * vampLv;
                        if (attacker instanceof ServerPlayer sp) {
                            PlayerGenshinData pData = GenshinAttachments.getPlayerData(sp);
                            PartyManager.healCharacter(sp, pData.getActiveCharacter(), heal, false);
                        } else {
                            attacker.heal(heal);
                        }
                        world.sendParticles(ParticleTypes.HEART, attacker.getX(), attacker.getY() + 1.3, attacker.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
                    }
                    int frostLv = getLevel(weapon, "frostbite_edge");
                    if (frostLv > 0) {
                        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (2 + frostLv) * 20, Math.min(4, frostLv - 1)));
                        target.setTicksFrozen(Math.min(400, target.getTicksFrozen() + (2 + frostLv) * 40));
                    }
                    int venomLv = getLevel(weapon, "venomous_blade");
                    if (venomLv > 0) {
                        target.addEffect(new MobEffectInstance(MobEffects.POISON, (3 + venomLv) * 20, Math.min(3, venomLv - 1)));
                    }
                    int thunderLv = getLevel(weapon, "thunder_caller");
                    if (thunderLv > 0 && now >= THUNDER_CD.getOrDefault(attacker.getUUID(), 0L)
                            && world.getRandom().nextDouble() < Math.min(0.85, 0.10 * thunderLv)) {
                        THUNDER_CD.put(attacker.getUUID(), now + 80L);
                        AbilityVfxEngine.playBurstPillar(world, target.getX(), target.getY(), target.getZ(), Element.ELECTRO, 2.2f, false);
                        world.playSound(null, target.getX(), target.getY(), target.getZ(),
                                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.75f, 1.15f);
                        world.playSound(null, target.getX(), target.getY(), target.getZ(),
                                SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.85f, 1.10f);
                        int srcLv = attacker instanceof ServerPlayer sp
                                ? Math.max(1, GenshinAttachments.getPlayerData(sp).getActiveCharacter().level) : 40;
                        ElementalCombatEngine.applyExternalElement(world, target, attacker, Element.ELECTRO, 1.0f, srcLv, "thunder_caller");
                        modified += 2.0f + 1.2f * thunderLv;
                    }
                    int meteorLv = getLevel(weapon, "meteor_slam");
                    if (meteorLv > 0 && (attacker.fallDistance >= 1.5f || !attacker.onGround())) {
                        modified *= (1.0f + 0.15f * meteorLv);
                        AbilityVfxEngine.playShockwave(world, target.getX(), target.getY() + 0.25, target.getZ(), Element.GEO, 4.4f, 0.42f);
                        world.playSound(null, target.getX(), target.getY(), target.getZ(),
                                SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 0.85f, 1.0f);
                        float shockDmg = 4.0f + 2.0f * meteorLv;
                        for (LivingEntity near : world.getEntitiesOfClass(LivingEntity.class,
                                target.getBoundingBox().inflate(4.4, 2.5, 4.4),
                                e -> e != attacker && e != target && e.isAlive()
                                        && (!(attacker instanceof ServerPlayer sp) || ElementalCombatEngine.canAffectEntity(sp, e)))) {
                            near.hurtServer(world, world.damageSources().magic(), shockDmg);
                        }
                    }
                }
            }

            // === 3. DEFENSIVE BOOT/LEGGING MITIGATION (Spring Step Fall DR & Titan's Poise Crouch DR) ===
            if (target instanceof ServerPlayer defender) {
                if (source.is(DamageTypes.FALL)) {
                    int springLv = getLevel(defender.getItemBySlot(EquipmentSlot.FEET), "spring_step");
                    if (springLv > 0) {
                        modified *= (float) Math.max(0.10, 1.0 - 0.15 * springLv);
                    }
                }
                if (defender.isCrouching()) {
                    int poiseLv = getLevel(defender.getItemBySlot(EquipmentSlot.LEGS), "titan_poise");
                    if (poiseLv > 0) {
                        modified *= (float) Math.max(0.40, 1.0 - 0.10 * poiseLv);
                    }
                }
            }

            return modified;
        } finally {
            IN_CUSTOM_EFFECT.set(Boolean.FALSE);
        }
    }

    /** Shield Bash retaliation when a player blocks an attack with an enchanted Shield / Elemental Shield! */
    public static void onShieldBlockedHit(ServerLevel world, ServerPlayer defender, ItemStack blockingShield, DamageSource source) {
        if (world == null || defender == null || blockingShield == null || blockingShield.isEmpty() || source == null) return;
        int bashLv = getLevel(blockingShield, "shield_bash");
        if (bashLv <= 0) return;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == defender || !attacker.isAlive()) return;
        long now = world.getGameTime();
        if (now < SHIELD_BASH_CD.getOrDefault(defender.getUUID(), 0L)) return;
        SHIELD_BASH_CD.put(defender.getUUID(), now + 20L);

        Vec3 knock = attacker.position().subtract(defender.position());
        double len = Math.max(0.01, Math.hypot(knock.x, knock.z));
        double strength = 0.65 + 0.18 * bashLv;
        attacker.push(knock.x / len * strength, 0.32, knock.z / len * strength);
        attacker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1));
        float dmg = 3.0f + 1.5f * bashLv;
        attacker.hurtServer(world, world.damageSources().playerAttack(defender), dmg);
        world.playSound(null, defender.getX(), defender.getY() + 1.0, defender.getZ(),
                SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.0f, 0.72f);
        GenshinNetworking.broadcastPopup(world, attacker.getX(), attacker.getY() + attacker.getBbHeight() + 0.5, attacker.getZ(),
                String.format("✦ BASH %.1f!", dmg), 0xFFFFD866, true, true);
    }

    /** Fires Volley extra fan arrows & applies Sniper initial velocity boost on the first flight tick of a player arrow. */
    public static void onArrowFirstFlightTick(ServerLevel world, AbstractArrow arrow) {
        if (world == null || arrow == null || !(arrow instanceof ElementalArrowAccess acc)) return;
        if (acc.genshincraft$isVolleyChild()) return;
        ItemStack bow = arrow.getWeaponItem();
        if (bow == null || bow.isEmpty()) return;

        int sniperLv = getLevel(bow, "sniper");
        if (sniperLv > 0) {
            double mult = Math.min(2.2, 1.0 + 0.12 * sniperLv);
            arrow.setDeltaMovement(arrow.getDeltaMovement().scale(mult));
        }

        int volleyLv = getLevel(bow, "volley");
        if (volleyLv > 0 && arrow.getOwner() instanceof LivingEntity shooter) {
            int extraCount = Math.min(6, volleyLv);
            Vec3 baseVel = arrow.getDeltaMovement();
            double speed = baseVel.length();
            if (speed > 0.2) {
                Element el = ElementalEnchantments.resolveArrowElement(arrow);
                for (int i = 0; i < extraCount; i++) {
                    int side = (i % 2 == 0) ? 1 : -1;
                    int ring = (i / 2) + 1;
                    float yawOffset = (float) Math.toRadians(side * ring * 6.5);
                    Vec3 spreadVel = baseVel.yRot(yawOffset);
                    Arrow copy = new Arrow(world, shooter, new ItemStack(Items.ARROW), bow.copy());
                    copy.setPos(arrow.getX(), arrow.getY(), arrow.getZ());
                    copy.setDeltaMovement(spreadVel);
                    copy.setCritArrow(arrow.isCritArrow());
                    copy.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                    if (copy instanceof ElementalArrowAccess copyAcc) {
                        copyAcc.genshincraft$setVolleyChild(true);
                        if (el != null) copyAcc.genshincraft$setArrowElement(el);
                    }
                    world.addFreshEntity(copy);
                }
            }
        }
    }

    /** Homing Shot arrow guidance: gently curves arrow toward closest hostile mob ahead! */
    public static void tickHomingArrow(ServerLevel world, AbstractArrow arrow) {
        if (world == null || arrow == null || arrow.tickCount < 2) return;
        ItemStack bow = arrow.getWeaponItem();
        if (bow == null || bow.isEmpty()) return;
        int homingLv = getLevel(bow, "homing_shot");
        if (homingLv <= 0) return;

        Vec3 vel = arrow.getDeltaMovement();
        double speed = vel.length();
        if (speed < 0.25) return;
        Vec3 dir = vel.scale(1.0 / speed);

        double range = Math.min(36.0, 14.0 + 4.0 * homingLv);
        LivingEntity shooter = arrow.getOwner() instanceof LivingEntity le ? le : null;
        LivingEntity best = world.getEntitiesOfClass(LivingEntity.class, arrow.getBoundingBox().inflate(range), e -> {
            if (!e.isAlive() || e == shooter || !(e instanceof Enemy)) return false;
            Vec3 toTarget = e.getBoundingBox().getCenter().subtract(arrow.position()).normalize();
            return toTarget.dot(dir) > 0.35;
        }).stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(arrow))).orElse(null);

        if (best != null) {
            Vec3 desired = best.getBoundingBox().getCenter().subtract(arrow.position()).normalize();
            double turn = Math.min(0.35, 0.08 + 0.05 * homingLv);
            Vec3 steered = dir.lerp(desired, turn).normalize().scale(speed);
            arrow.setDeltaMovement(steered);
            if (arrow.tickCount % 3 == 0) {
                world.sendParticles(ParticleTypes.END_ROD, arrow.getX(), arrow.getY(), arrow.getZ(), 1, 0.02, 0.02, 0.02, 0.0);
            }
        }
    }

    /** Block-safe Explosive Shot AoE detonation (deduplicated per arrow!). */
    public static void triggerExplosiveArrow(ServerLevel world, AbstractArrow arrow, Vec3 impactPos, int level) {
        if (world == null || arrow == null || impactPos == null || level <= 0) return;
        if (arrow instanceof ElementalArrowAccess acc && !acc.genshincraft$markExplosiveTriggered()) {
            return;
        }
        double radius = Math.min(6.5, 2.8 + 0.45 * level);
        float dmg = 2.5f + 1.5f * level;
        world.sendParticles(ParticleTypes.EXPLOSION, impactPos.x, impactPos.y + 0.25, impactPos.z, 2, 0.4, 0.4, 0.4, 0.0);
        world.playSound(null, impactPos.x, impactPos.y, impactPos.z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.75f, 1.15f);
        LivingEntity shooter = arrow.getOwner() instanceof LivingEntity le ? le : null;
        AABB box = new AABB(impactPos.x - radius, impactPos.y - radius, impactPos.z - radius,
                impactPos.x + radius, impactPos.y + radius, impactPos.z + radius);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box, e ->
                e.isAlive() && e != shooter && (!(shooter instanceof ServerPlayer sp) || ElementalCombatEngine.canAffectEntity(sp, e)))) {
            mob.hurtServer(world, shooter instanceof ServerPlayer sp ? world.damageSources().playerAttack(sp) : world.damageSources().magic(), dmg);
        }
    }

    /** Handles Mob Kill enchantments: Reaper's Harvest, Experience Surge, and Telekinesis loot magnet! */
    public static void onPlayerKilledMob(ServerLevel world, ServerPlayer player, LivingEntity mob) {
        if (world == null || player == null || mob == null) return;
        ItemStack tool = player.getMainHandItem();
        if (tool.isEmpty()) return;

        int reaperLv = getLevel(tool, "reaper_harvest");
        if (reaperLv > 0) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
            CharacterInstance active = data.getActiveCharacter();
            if (active != null && !active.ko) {
                PartyManager.healCharacter(player, active, 2.0f + reaperLv, false);
                active.addEnergy(2.0f + reaperLv, 1.0);
            }
        }
        int expLv = getLevel(tool, "experience_surge");
        if (expLv > 0) {
            int bonusXp = Math.max(1, (int) Math.round(Math.min(35.0, mob.getMaxHealth() * 0.25) * 0.25 * expLv));
            player.giveExperiencePoints(bonusXp);
        }
        if (getLevel(tool, "telekinesis") > 0) {
            synchronized (PENDING_MAGNETS) {
                PENDING_MAGNETS.add(new PendingLootMagnet(
                        player.getUUID(), world.dimension().identifier().toString(),
                        mob.getX(), mob.getY() + 0.4, mob.getZ(), 4));
            }
        }
    }

    /** Handles Block Break enchantments: Vein Miner, Timber Feller, Auto-Smelt, Telekinesis, and Experience Surge! */
    public static void onPlayerBrokeBlock(ServerLevel world, ServerPlayer player, BlockPos pos, BlockState state) {
        if (world == null || player == null || pos == null || state == null || player.isCreative()) return;
        ItemStack tool = player.getMainHandItem();
        if (tool.isEmpty()) return;

        boolean autoSmelt = getLevel(tool, "auto_smelt") > 0;
        boolean telekinesis = getLevel(tool, "telekinesis") > 0;
        int expLv = getLevel(tool, "experience_surge");
        int veinLv = getLevel(tool, "vein_miner");
        int timberLv = getLevel(tool, "timber_feller");

        boolean isOre = state.is(BlockTags.ORES) || state.is(Blocks.ANCIENT_DEBRIS)
                || state.is(Blocks.GLOWSTONE) || state.is(Blocks.AMETHYST_CLUSTER);
        boolean isLog = state.is(BlockTags.LOGS);

        if (expLv > 0 && isOre) {
            player.giveExperiencePoints(Math.max(1, expLv * 2));
        }

        // Apply Auto-Smelt & Telekinesis to freshly spawned drops of the primary block!
        if (autoSmelt || telekinesis) {
            AABB nearBox = new AABB(pos).inflate(1.8);
            for (ItemEntity ie : world.getEntitiesOfClass(ItemEntity.class, nearBox, e -> e.isAlive() && e.getAge() <= 3)) {
                ItemStack st = ie.getItem();
                if (st.isEmpty()) continue;
                if (autoSmelt) {
                    Item smelted = autoSmeltResult(st.getItem());
                    if (smelted != null) {
                        int cnt = st.getCount();
                        st = new ItemStack(smelted, cnt);
                        ie.setItem(st);
                        player.giveExperiencePoints(Math.max(1, cnt));
                    }
                }
                if (telekinesis) {
                    ItemStack copy = st.copy();
                    if (player.getInventory().add(copy) || copy.isEmpty()) {
                        ie.discard();
                    } else {
                        ie.setItem(copy);
                    }
                }
            }
        }

        // Vein Miner & Timber Feller BFS chain mining
        if (veinLv > 0 && isOre) {
            chainMineBlocks(world, player, pos, state.getBlock(), tool, veinMinerBlockLimit(veinLv),
                    autoSmelt, telekinesis, expLv, true);
        } else if (timberLv > 0 && isLog) {
            chainMineBlocks(world, player, pos, state.getBlock(), tool, timberFellerBlockLimit(timberLv),
                    autoSmelt, telekinesis, 0, false);
        }
    }

    private static void chainMineBlocks(ServerLevel world, ServerPlayer player, BlockPos origin, Block targetBlock,
                                        ItemStack tool, int limit, boolean autoSmelt, boolean telekinesis,
                                        int expLv, boolean isOreChain) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        visited.add(origin);
        enqueueNeighbors(origin, queue, visited, isOreChain);

        int mined = 0;
        while (!queue.isEmpty() && mined < limit) {
            if (tool.isDamageableItem() && tool.getDamageValue() >= tool.getMaxDamage() - 1) {
                break; // Protect player's tool from breaking unexpectedly at 1 durability!
            }
            BlockPos next = queue.poll();
            BlockState st = world.getBlockState(next);
            if (!st.is(targetBlock)) continue;

            List<ItemStack> drops = Block.getDrops(st, world, next, world.getBlockEntity(next), player, tool);
            world.destroyBlock(next, false, player);
            mined++;
            if (tool.isDamageableItem()) {
                tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
            if (isOreChain && expLv > 0) {
                player.giveExperiencePoints(Math.max(1, expLv));
            }
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                ItemStack finalDrop = drop;
                if (autoSmelt) {
                    Item smelted = autoSmeltResult(drop.getItem());
                    if (smelted != null) {
                        finalDrop = new ItemStack(smelted, drop.getCount());
                        player.giveExperiencePoints(Math.max(1, drop.getCount()));
                    }
                }
                if (telekinesis) {
                    if (!player.getInventory().add(finalDrop) && !finalDrop.isEmpty()) {
                        Block.popResource(world, next, finalDrop);
                    }
                } else {
                    Block.popResource(world, next, finalDrop);
                }
            }
            enqueueNeighbors(next, queue, visited, isOreChain);
        }
    }

    private static void enqueueNeighbors(BlockPos p, Queue<BlockPos> queue, Set<BlockPos> visited, boolean includeBelow) {
        int minY = includeBelow ? -1 : 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = minY; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    BlockPos np = p.offset(dx, dy, dz);
                    if (visited.add(np)) {
                        queue.add(np);
                    }
                }
            }
        }
    }

    /** Abyssal Angler fishing bonus triggered when {@code Stats.FISH_CAUGHT} increments! */
    public static void onPlayerCaughtFish(ServerPlayer player) {
        if (player == null) return;
        int lv = Math.max(getLevel(player.getMainHandItem(), "abyss_angler"),
                getLevel(player.getOffhandItem(), "abyss_angler"));
        if (lv <= 0) return;

        int nuggets = Math.max(1, lv);
        ItemStack nuggetStack = new ItemStack(Items.GOLD_NUGGET, nuggets);
        if (!player.getInventory().add(nuggetStack)) {
            player.drop(nuggetStack, false, Prediction.SERVER_ONLY);
        }
        String moraLabel = GoldMoraEconomy.formatMora(nuggets * GoldMoraEconomy.MORA_PER_NUGGET);
        player.giveExperiencePoints(4 * lv);

        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        double bonusChance = Math.min(0.85, 0.06 * lv);
        if (player.getRandom().nextDouble() < bonusChance) {
            if (player.getRandom().nextBoolean()) {
                Element el = Element.sevenElements()[player.getRandom().nextInt(7)];
                data.addGems(el, MinecraftProgressionMaterials.TIER_SHARD, 1);
                player.sendOverlayMessage(Component.literal("✦ Abyssal Angler: +" + moraLabel + " Mora & +1 "
                        + el.displayName() + " Shard!").withStyle(s -> s.withColor(0x66E8FF)));
            } else {
                data.weaponOre += 2;
                player.sendOverlayMessage(Component.literal("✦ Abyssal Angler: +" + moraLabel + " Mora & +2 Mystic Ore!")
                        .withStyle(s -> s.withColor(0x66E8FF)));
            }
            PartyManager.syncToClient(player);
        } else {
            player.sendOverlayMessage(Component.literal("✦ Abyssal Angler: +" + moraLabel + " Mora & +" + (4 * lv) + " XP")
                    .withStyle(s -> s.withColor(0x88E5FF)));
        }
    }

    /** Per-tick global queue processor for Telekinesis mob loot magnets. */
    public static void tickServer(net.minecraft.server.MinecraftServer server) {
        if (server == null) return;
        synchronized (PENDING_MAGNETS) {
            if (PENDING_MAGNETS.isEmpty()) return;
            Iterator<PendingLootMagnet> it = PENDING_MAGNETS.iterator();
            List<PendingLootMagnet> nextPass = new ArrayList<>();
            while (it.hasNext()) {
                PendingLootMagnet m = it.next();
                it.remove();
                ServerPlayer player = server.getPlayerList().getPlayer(m.playerUuid());
                if (player == null || !player.isAlive()) continue;
                ServerLevel sw = player.level();
                if (!sw.dimension().identifier().toString().equals(m.dimId())) continue;
                AABB box = new AABB(m.x() - 3.5, m.y() - 2.5, m.z() - 3.5, m.x() + 3.5, m.y() + 2.5, m.z() + 3.5);
                for (ItemEntity ie : sw.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.getAge() <= 10)) {
                    ItemStack st = ie.getItem().copy();
                    if (st.isEmpty()) continue;
                    if (player.getInventory().add(st) || st.isEmpty()) {
                        ie.discard();
                    } else {
                        ie.setItem(st);
                    }
                }
                if (m.ticksLeft() > 1) {
                    nextPass.add(new PendingLootMagnet(m.playerUuid(), m.dimId(), m.x(), m.y(), m.z(), m.ticksLeft() - 1));
                }
            }
            PENDING_MAGNETS.addAll(nextPass);
        }
    }

    /**
     * Per-second player armor enchantment tick:
     * Vitality (+HP), Swift Stride (+Speed), Spring Step (Jump Boost), Aegis Ward (out-of-combat shield),
     * Leyline Attunement (Genshin Energy/s), Night Owl (Night Vision), Feast Blessing (Hunger/Saturation),
     * Wind Dash (sprint/sneak speed), and Titan's Poise (Knockback Resistance)!
     */
    public static void tickPlayerArmorEnchantments(ServerPlayer player, PlayerGenshinData data, long gameTime) {
        if (player == null || !player.isAlive() || data == null) return;

        // 1. Vitality (+2.0 Max HP per total level across all 4 armor slots)
        int vitTotal = getArmorSum(player, "vitality");
        syncModifier(player.getAttribute(Attributes.MAX_HEALTH), MOD_VITALITY,
                vitTotal > 0 ? (2.0 * vitTotal) : 0.0, AttributeModifier.Operation.ADD_VALUE);

        // 2. Swift Stride (Boots: +7% move speed per level)
        int strideLv = getLevel(player.getItemBySlot(EquipmentSlot.FEET), "swift_stride");
        syncModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOD_SWIFT_STRIDE,
                strideLv > 0 ? Math.min(1.5, 0.07 * strideLv) : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // 3. Wind Dash (Leggings: +6% speed while sprinting or crouching)
        int windLv = getLevel(player.getItemBySlot(EquipmentSlot.LEGS), "wind_step");
        boolean windActive = windLv > 0 && (player.isSprinting() || player.isCrouching());
        syncModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOD_WIND_STEP,
                windActive ? Math.min(1.2, 0.06 * windLv) : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // 4. Titan's Poise (Leggings: +25% Knockback Resistance per level)
        int poiseLv = getLevel(player.getItemBySlot(EquipmentSlot.LEGS), "titan_poise");
        syncModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), MOD_TITAN_POISE,
                poiseLv > 0 ? Math.min(1.0, 0.25 * poiseLv) : 0.0, AttributeModifier.Operation.ADD_VALUE);

        // 5. Spring Step (Boots: Jump Boost)
        int springLv = getLevel(player.getItemBySlot(EquipmentSlot.FEET), "spring_step");
        if (springLv > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 35, Math.min(4, springLv - 1), true, false));
        }

        // 6. Night Owl (Helmet: Permanent Night Vision)
        if (getLevel(player.getItemBySlot(EquipmentSlot.HEAD), "night_owl") > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
        }

        // 7. Leyline Attunement (Helmet: passive Genshin Energy regeneration every second!)
        int leyLv = getLevel(player.getItemBySlot(EquipmentSlot.HEAD), "leyline_attunement");
        if (leyLv > 0) {
            for (int i = 0; i < 4; i++) {
                CharacterInstance ci = data.getPartyCharacter(i);
                if (ci != null && !ci.ko) {
                    float gain = (i == data.activePartyIndex) ? (0.40f * leyLv) : (0.20f * leyLv);
                    ci.addEnergy(gain, 1.0);
                }
            }
        }

        // 8. Feast Blessing / Saturation Blessing (Helmet: periodic food & saturation restore)
        int satLv = getLevel(player.getItemBySlot(EquipmentSlot.HEAD), "saturation_blessing");
        if (satLv > 0 && player.getFoodData().needsFood()) {
            long interval = Math.max(60L, (14L - 2L * satLv) * 20L);
            long last = SATURATION_TICK.getOrDefault(player.getUUID(), 0L);
            if (gameTime - last >= interval) {
                SATURATION_TICK.put(player.getUUID(), gameTime);
                player.getFoodData().eat(1, 0.8f);
            }
        }

        // 9. Aegis Ward (Chestplate: out-of-combat shield buffer refresh every 6 seconds!)
        int aegisLv = getLevel(player.getItemBySlot(EquipmentSlot.CHEST), "aegis_ward");
        if (aegisLv > 0 && data.combatSwapLockTicks <= 0) {
            long last = AEGIS_WARD_TICK.getOrDefault(player.getUUID(), 0L);
            if (gameTime - last >= 120L) {
                AEGIS_WARD_TICK.put(player.getUUID(), gameTime);
                var aura = GenshinAttachments.getAura(player);
                float bufferHp = 3.0f + 1.5f * aegisLv;
                if (!aura.hasShield() || aura.getShieldHp() < bufferHp) {
                    CharacterInstance active = data.getActiveCharacter();
                    Element shEl = active != null ? active.def().element() : Element.GEO;
                    aura.grantShield(shEl == Element.PHYSICAL ? Element.GEO : shEl, bufferHp, 200, "aegis_ward");
                }
            }
        }
    }

    private static void syncModifier(AttributeInstance attr, Identifier id, double value, AttributeModifier.Operation op) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (value <= 0.0001) {
            if (existing != null) attr.removeModifier(id);
            return;
        }
        if (existing != null && Math.abs(existing.amount() - value) < 0.0001 && existing.operation() == op) {
            return;
        }
        attr.removeModifier(id);
        attr.addTransientModifier(new AttributeModifier(id, value, op));
    }
}
