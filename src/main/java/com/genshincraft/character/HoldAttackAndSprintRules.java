package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Pure metadata & kit classification for character-specific Hold-Attack (Charged Attack),
 * Bow Aimed-Shot charge timing, Plunge Attack height clearance,
 * and Hold-Run / Hold-Shift (Alternate Sprint & Dash) mechanics across the Genshin roster.
 */
public final class HoldAttackAndSprintRules {
    private HoldAttackAndSprintRules() {}

    /** Minimum airborne clearance above solid ground required to start a Genshin Plunge Attack (2.0 blocks). */
    public static final double PLUNGE_MIN_HEIGHT_BLOCKS = 2.0;

    /** Standard Catalyst Charged Attack hold delay (8 ticks = 0.40s) and repeat cooldown while held (12 ticks = 0.60s). */
    public static final int CATALYST_HOLD_CHARGE_TICKS = 8;
    public static final int CATALYST_HOLD_REPEAT_TICKS = 12;

    /** Standard full Bow Charged Attack hold duration (20 ticks = 1.00s, matching vanilla Minecraft Bow). */
    public static final int BASE_BOW_CHARGE_TICKS = 20;

    /** Minimum snappy floor for instant-charge Bow passives (Tighnari E, Ganyu C6, Yelan Breakthrough). */
    public static final int MIN_BOW_CHARGE_TICKS = 4;

    public record BowChargeProfile(int chargeTicks, String speedupLabel) {
        public boolean isShortened() {
            return chargeTicks < BASE_BOW_CHARGE_TICKS;
        }
    }

    public static boolean meetsPlungeMinHeight(double heightAboveGround) {
        return heightAboveGround >= PLUNGE_MIN_HEIGHT_BLOCKS - 1.0e-3;
    }

    /** Client-side hook registered in GenshinCraftClient so Plunge checks know if player is in Chasca/Ifa/Wanderer flight! */
    public static Predicate<Player> clientInFlightPredicate = p -> false;

    public static boolean isPlayerInGenshinFlight(Player player) {
        if (player == null) return false;
        if (player instanceof ServerPlayer sp) {
            return GenshinAttachments.getPlayerData(sp).isInGenshinFlight();
        }
        return clientInFlightPredicate.test(player);
    }

    /**
     * Checks whether the player has at least {@link #PLUNGE_MIN_HEIGHT_BLOCKS} (2.0 blocks) of unobstructed
     * vertical clearance beneath their feet above BOTH solid collision shapes (blocks, slabs, stairs, fences, etc.)
     * AND water surfaces!
     * Strictly disabled while in Creative flight or Genshin flight states (Chasca, Ifa, Wanderer, Sandrone, Vesna)!
     */
    public static boolean hasPlungeMinHeightClearance(Level level, Player player) {
        if (level == null || player == null) return false;
        if (player.onGround()
                || player.isInWater()
                || player.isInLava()
                || player.isFallFlying()
                || player.getAbilities().flying
                || isPlayerInGenshinFlight(player)
                || player.isPassenger()
                || player.onClimbable()) {
            return false;
        }
        AABB bb = player.getBoundingBox();
        double shrink = Math.min(0.05, Math.max(0.0, (bb.maxX - bb.minX) * 0.1));
        AABB clearanceBox = new AABB(
                bb.minX + shrink,
                player.getY() - (PLUNGE_MIN_HEIGHT_BLOCKS - 0.001),
                bb.minZ + shrink,
                bb.maxX - shrink,
                player.getY() - 0.001,
                bb.maxZ - shrink
        );
        if (!level.noCollision(player, clearanceBox)) {
            return false;
        }
        return !hasWaterWithinPlungeClearance(level, clearanceBox, player.getY());
    }

    /**
     * Pure helper: returns {@code true} if any water fluid surface beneath {@code clearanceBox}
     * is less than {@link #PLUNGE_MIN_HEIGHT_BLOCKS} (2.0 blocks) below {@code playerY}.
     */
    public static boolean hasWaterWithinPlungeClearance(Level level, AABB clearanceBox, double playerY) {
        if (level == null || clearanceBox == null) return false;
        int minX = Mth.floor(clearanceBox.minX);
        int maxX = Mth.floor(clearanceBox.maxX);
        int minY = Mth.floor(clearanceBox.minY);
        int maxY = Mth.floor(clearanceBox.maxY);
        int minZ = Mth.floor(clearanceBox.minZ);
        int maxZ = Mth.floor(clearanceBox.maxZ);

        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = maxY; y >= minY; y--) {
                    mpos.set(x, y, z);
                    FluidState fs = level.getFluidState(mpos);
                    if (!fs.is(FluidTags.WATER)) continue;
                    double waterSurfaceY = y + fs.getHeight(level, mpos);
                    if (isWaterSurfaceBlockingPlunge(playerY, waterSurfaceY)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Pure vertical clearance check against a water surface: blocks plunging whenever {@code playerY - waterSurfaceY < 2.0}. */
    public static boolean isWaterSurfaceBlockingPlunge(double playerY, double waterSurfaceY) {
        return !meetsPlungeMinHeight(playerY - waterSurfaceY);
    }

    /**
     * True if the character's Hold Left-Click uses vanilla-bow-style hold-to-charge Aimed Shot mechanics.
     * Excludes Tartaglia while in Foul Legacy dual-dagger melee stance ({@code infusionTicks > 0}).
     */
    public static boolean usesBowHoldCharge(CharacterInstance ci) {
        if (ci == null) return false;
        if (ci.def().weaponType() != WeaponType.BOW) return false;
        return !("tartaglia".equals(ci.characterId) && ci.infusionTicks > 0);
    }

    /**
     * Computes exact Bow Charged Attack hold duration (in ticks at 20 TPS) for a Bow character,
     * applying character-specific charge-time reductions stated in their kits & constellations:
     * - Standard Bow: 20 ticks (1.00s, exact vanilla Minecraft bow full draw)
     * - Ganyu: 14 ticks (0.70s Frostflake Aim), or 4 ticks (0.20s) after Skill at C6 (The Clement)
     * - Lyney: 14 ticks (0.70s Prop Arrow), or 12 ticks (0.60s) at C1+ / after Skill Prop Mastery
     * - Diona: 8 ticks (0.40s, -60%) inside Signature Mix Burst at C4+ (Wine Industry Slayer), or 13 ticks (0.65s) inside Burst
     * - Tighnari: 4 ticks (0.20s, -80%) for 3 shots after Skill (Vijnana Suffusion), or 11 ticks (0.55s) at C6
     * - Kujou Sara: 8 ticks (0.40s, -60%) after Skill with A1 (Immovable Will)
     * - Faruzan: 8 ticks (0.40s, -60%) after Skill with A1 (Impetuous Flow)
     * - Sethos: 6 ticks (0.30s, -70%) with A1 (Black Kite's Enigma) & >=10 Energy, or 14 ticks (0.70s) at low Energy
     * - Yelan: 4 ticks (0.20s, -80%) with Breakthrough Barb after Skill
     * - Chasca: 8 ticks (0.40s, -60%) during Skill Nightsoul hover (Shadowhunt Shells)
     */
    public static BowChargeProfile computeBowChargeProfile(PlayerGenshinData data, CharacterInstance ci) {
        if (ci == null || ci.def().weaponType() != WeaponType.BOW) {
            return new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
        }
        String id = ci.characterId;
        boolean hasFastCharge = data != null
                && data.bowFastChargeTicks > 0
                && data.bowFastChargeCharges > 0
                && id.equals(data.bowFastChargeCharId);

        return switch (id) {
            case "tighnari" -> {
                if (hasFastCharge) yield new BowChargeProfile(MIN_BOW_CHARGE_TICKS, "Vijnana Suffusion (-80%)");
                if (ci.constellation >= 6) yield new BowChargeProfile(11, "C6 Quick-Wreath (-45%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "ganyu" -> {
                if (hasFastCharge && ci.constellation >= 6) yield new BowChargeProfile(MIN_BOW_CHARGE_TICKS, "C6 The Clement (-80%)");
                yield new BowChargeProfile(14, "Frostflake Aim (-30%)");
            }
            case "lyney" -> {
                if (hasFastCharge || ci.constellation >= 1) yield new BowChargeProfile(12, "Prop Mastery (-40%)");
                yield new BowChargeProfile(14, "Prop Arrow (-30%)");
            }
            case "diona" -> {
                boolean inBurst = data != null && data.dionaBurstTicks > 0;
                if (ci.constellation >= 4 && inBurst) yield new BowChargeProfile(8, "C4 Wine Industry Slayer (-60%)");
                if (ci.constellation >= 4) yield new BowChargeProfile(12, "C4 Nimble Aim (-40%)");
                if (inBurst) yield new BowChargeProfile(13, "Signature Mix (-35%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "kujou_sara" -> {
                if (ci.hasA1Passive() && hasFastCharge) yield new BowChargeProfile(8, "A1 Immovable Will (-60%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "faruzan" -> {
                if (ci.hasA1Passive() && hasFastCharge) yield new BowChargeProfile(8, "A1 Impetuous Flow (-60%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "sethos" -> {
                if (ci.hasA1Passive()) {
                    if (ci.currentEnergy >= 10.0f) yield new BowChargeProfile(6, "A1 Black Kite's Enigma (-70%)");
                    yield new BowChargeProfile(14, "A1 Quick Draw (-30%)");
                }
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "yelan" -> {
                if (hasFastCharge) yield new BowChargeProfile(MIN_BOW_CHARGE_TICKS, "Breakthrough Barb (-80%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            case "chasca" -> {
                if (ci.infusionTicks > 0) yield new BowChargeProfile(8, "Shadowhunt Shells (-60%)");
                yield new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
            }
            default -> new BowChargeProfile(BASE_BOW_CHARGE_TICKS, "");
        };
    }

    public static int computeBowChargeTicks(PlayerGenshinData data, CharacterInstance ci) {
        return computeBowChargeProfile(data, ci).chargeTicks();
    }

    /** Client-side hook registered in GenshinCraftClient so LiquidBlockMixin & LivingEntityMixin share exact water-walk state! */
    public static Predicate<Player> clientWaterWalkPredicate = p -> false;

    /** Client-side hook registered in GenshinCraftClient so LivingEntityMixin can lock frozen entity interpolation cleanly! */
    public static IntPredicate clientFrozenEntityPredicate = id -> false;

    /** Client-side hook registered in GenshinCraftClient so LivingEntityMixin can apply 0.25s Electro-Charged microstun cleanly! */
    public static IntPredicate clientStunnedEntityPredicate = id -> false;

    /** Client-side hook registered in GenshinCraftClient so LivingEntityMixin locks movement during Elemental Burst animations! */
    public static IntPredicate clientBurstLockedPredicate = id -> false;

    public enum HoldAttackStyle {
        SPIRIT_ENVOY_MORPH,   // Lauma: transforms into luminous Spirit Envoy Stag, high-speed glide + water-skim + Dendro exit burst!
        HYDRO_PUMP_BEAM,      // Neuvillette: continuous piercing Equitable Judgment Hydro Pump laser!
        WINGED_DASH,          // Arlecchino: Crimson Moon one-winged glide over ground & water + Pyro cleave finisher!
        CLAYMORE_SPIN,        // Noelle, Razor, Beidou, Xinyan, Chongyun, Mavuika: continuous 360° spinning Claymore cyclone!
        FROSTFLAKE_BLOOM,     // Ganyu: 2-stage Frostflake Arrow exploding into wide Cryo AoE!
        WREATH_HOMING,        // Tighnari: Wreath Arrow splitting into 4 homing Clusterbloom Dendro bolts!
        PROP_ARROW,           // Lyney: Pyro AoE Prop Arrow + Grin-Malkin Hat turret!
        HURRICANE_VORTEX,     // Faruzan: Anemo Hurricane Arrow pulling foes into a Pressurized Collapse vortex!
        JUDGEMENT_CUT,        // Ayaka: rapid 3-slash Cryo Judgment Cut cone!
        ARKHE_TOGGLE,         // Furina: switches Ousia (Salon DPS) <-> Pneuma (Healing Oceanid)!
        POLEARM_DRILL,        // Hu Tao, Xiangling, Zhongli, Rosaria, Xiao, Shenhe, etc.: forward elemental drill lunge!
        KESAGIRI_SLASH,       // Itto: rapid Arataki Kesagiri Geo claymore combo + heavy slam!
        CATALYST_SIGIL,       // Klee, Yanfei, Nahida, Ningguang, Mona, etc.: signature catalyst heavy burst!
        STANDARD_CHARGED      // Crisp weapon-specific charged attack with full 3D VFX
    }

    public enum AlternateSprintStyle {
        SENHO_FROST,          // Ayaka: frost-mist glide over land & water -> Cryo splash + 5s Cryo Infusion on exit!
        ILLUSORY_TORRENT,     // Mona: Hydro-stream glide over land & water -> Wet splash on exit!
        SPIRIT_ENVOY_STRIDE,  // Lauma: Spirit Envoy Stag morph stride over land & water -> Dendro burst on exit!
        CRIMSON_WING_GLIDE,   // Arlecchino: Crimson Moon wing glide over land & water!
        FLAMESTRIDER_TURBO,   // Mavuika: blazing Flamestrider speed & water-skim!
        SHARKY_SURF,          // Mualani: Sharky Surfboard high-speed water & ground surfing!
        ROLLERBLADE_SKATE,    // Xilonen: Geo rollerblade skate + high hill-climb jump boost!
        WATER_WALK,           // Furina, Kokomi: graceful water-surface walking & sprinting!
        ELEMENTAL_SURGE,      // Yelan, Sayu, Kirara, Varesa, Iansan, Kachina: rapid elemental dash / cliff-climb!
        WINDBORNE_HOVER,      // Wanderer, Chasca, Ifa, Xianyun, Ororon: Anemo aerial hover-glide!
        BUTTERFLY_DASH,       // Hu Tao: fluttering crimson butterfly phantom dash!
        STANDARD_DASH         // Standard Genshin dodge i-frame burst + element trail
    }

    public static HoldAttackStyle holdAttackStyle(String charId) {
        if (charId == null) return HoldAttackStyle.STANDARD_CHARGED;
        return switch (charId) {
            case "lauma" -> HoldAttackStyle.SPIRIT_ENVOY_MORPH;
            case "neuvillette" -> HoldAttackStyle.HYDRO_PUMP_BEAM;
            case "arlecchino" -> HoldAttackStyle.WINGED_DASH;
            case "noelle", "razor", "beidou", "xinyan", "chongyun", "mavuika" -> HoldAttackStyle.CLAYMORE_SPIN;
            case "ganyu" -> HoldAttackStyle.FROSTFLAKE_BLOOM;
            case "tighnari" -> HoldAttackStyle.WREATH_HOMING;
            case "lyney" -> HoldAttackStyle.PROP_ARROW;
            case "faruzan" -> HoldAttackStyle.HURRICANE_VORTEX;
            case "ayaka" -> HoldAttackStyle.JUDGEMENT_CUT;
            case "furina" -> HoldAttackStyle.ARKHE_TOGGLE;
            case "itto" -> HoldAttackStyle.KESAGIRI_SLASH;
            case "hu_tao", "xiangling", "zhongli", "rosaria", "xiao", "shenhe", "cyno",
                 "candace", "emilie", "escoffier", "flins", "ineffa" -> HoldAttackStyle.POLEARM_DRILL;
            case "klee", "yanfei", "ningguang", "nahida", "mona", "wanderer", "wriothesley",
                 "shikanoin_heizou", "citlali", "columbina" -> HoldAttackStyle.CATALYST_SIGIL;
            default -> HoldAttackStyle.STANDARD_CHARGED;
        };
    }

    /** True for characters whose Hold Left-Click enters a continuous channeled morph, beam, glide, or spin! */
    public static boolean isContinuousHoldAttack(String charId) {
        HoldAttackStyle st = holdAttackStyle(charId);
        return st == HoldAttackStyle.SPIRIT_ENVOY_MORPH
                || st == HoldAttackStyle.HYDRO_PUMP_BEAM
                || st == HoldAttackStyle.WINGED_DASH
                || st == HoldAttackStyle.CLAYMORE_SPIN;
    }

    /** True for Catalysts that fire a single heavy Charged Attack burst (2.0s / 40-tick cooldown). */
    public static boolean isOneBurstCatalystCharged(String charId, WeaponType weaponType) {
        return weaponType == WeaponType.CATALYST && !isContinuousHoldAttack(charId);
    }

    public static AlternateSprintStyle alternateSprintStyle(String charId) {
        if (charId == null) return AlternateSprintStyle.STANDARD_DASH;
        return switch (charId) {
            case "ayaka" -> AlternateSprintStyle.SENHO_FROST;
            case "mona" -> AlternateSprintStyle.ILLUSORY_TORRENT;
            case "lauma" -> AlternateSprintStyle.SPIRIT_ENVOY_STRIDE;
            case "arlecchino" -> AlternateSprintStyle.CRIMSON_WING_GLIDE;
            case "mavuika" -> AlternateSprintStyle.FLAMESTRIDER_TURBO;
            case "mualani" -> AlternateSprintStyle.SHARKY_SURF;
            case "xilonen" -> AlternateSprintStyle.ROLLERBLADE_SKATE;
            case "furina", "kokomi" -> AlternateSprintStyle.WATER_WALK;
            case "yelan", "sayu", "kirara", "varesa", "iansan", "kachina" -> AlternateSprintStyle.ELEMENTAL_SURGE;
            case "wanderer", "chasca", "ifa", "xianyun", "ororon" -> AlternateSprintStyle.WINDBORNE_HOVER;
            case "hu_tao" -> AlternateSprintStyle.BUTTERFLY_DASH;
            default -> AlternateSprintStyle.STANDARD_DASH;
        };
    }

    public static boolean hasAlternateSprint(String charId) {
        return alternateSprintStyle(charId) != AlternateSprintStyle.STANDARD_DASH;
    }

    public static boolean canSkimWater(AlternateSprintStyle style) {
        return style == AlternateSprintStyle.SENHO_FROST
                || style == AlternateSprintStyle.ILLUSORY_TORRENT
                || style == AlternateSprintStyle.SPIRIT_ENVOY_STRIDE
                || style == AlternateSprintStyle.CRIMSON_WING_GLIDE
                || style == AlternateSprintStyle.FLAMESTRIDER_TURBO
                || style == AlternateSprintStyle.SHARKY_SURF
                || style == AlternateSprintStyle.WATER_WALK;
    }

    /** True for characters with an authentic 1x mid-air Double Jump / Night-Wind Leap (never turns into infinite flight!). */
    public static boolean hasMidAirDoubleJump(String charId) {
        return "lauma".equals(charId) || "ororon".equals(charId) || "citlali".equals(charId) || "mavuika".equals(charId);
    }

    /** Pure rule check for whether a character's current state grants solid water-surface walking/running! */
    public static boolean canDataWalkOnWater(PlayerGenshinData data, boolean isSprinting, boolean isHoldAttackChanneling) {
        if (data == null) return false;
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko) return false;
        String id = ci.characterId;
        boolean running = isSprinting || data.activeSprintTicks > 0;
        boolean channeling = isHoldAttackChanneling || data.activeChannelTicks > 0;

        if ("furina".equals(id)) {
            // Authentic Furina: walks/runs on water whenever her Skill summon is active OR when running/sprinting!
            boolean hasFurinaSkill = data.deployables.stream()
                    .anyMatch(d -> "turret_furina".equals(d.kind) || "heal_pulse_furina".equals(d.kind));
            return running || hasFurinaSkill;
        }
        if ("kokomi".equals(id)) {
            // Authentic Kokomi: walks/runs on water during Burst (infusion) OR while running!
            return running || ci.infusionTicks > 0;
        }
        if ("mavuika".equals(id)) {
            return running || channeling || ci.infusionTicks > 0 || data.mavuikaBikeTicks > 0;
        }
        if ("mualani".equals(id)) {
            return running || data.mualaniSurfTicks > 0;
        }
        if ("lauma".equals(id) || "arlecchino".equals(id)) {
            return running || channeling;
        }
        return running && canSkimWater(alternateSprintStyle(id));
    }

    /** Shared client + server check used by LiquidBlockMixin & LivingEntityMixin for silky-smooth water-surface walking. */
    public static boolean canPlayerWalkOnWater(Player player) {
        if (player == null || player.isSpectator() || player.isCrouching()) return false;
        if (player instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            return canDataWalkOnWater(data, sp.isSprinting(), data.activeChannelTicks > 0);
        }
        return clientWaterWalkPredicate.test(player);
    }

    /**
     * Pure guard matching vanilla MC 26.4.1 {@code LocalPlayer.isSprintingPossible(false)} so holding
     * Left Shift (Dash/Sprint) NEVER fights vanilla's {@code LocalPlayer.aiStep()} on the water surface
     * ({@code isInShallowWater() == true && !isSwimming()}), when hungry, when using an item, when crouching,
     * or when not pressing forward — eliminating 20 Hz sprint/FOV/swim-pose jitter on the water surface!
     */
    public static boolean canClientForceSprint(
            boolean crouching,
            boolean usingItem,
            boolean hasForwardInput,
            boolean hasEnoughFoodOrMayFly,
            boolean inWater,
            boolean underWater,
            boolean isSwimming,
            boolean canWalkOnWater
    ) {
        if (crouching || usingItem || !hasForwardInput || !hasEnoughFoodOrMayFly) {
            return false;
        }
        boolean inShallowSurfaceWater = inWater && !underWater;
        if (inShallowSurfaceWater && !isSwimming && !canWalkOnWater) {
            return false;
        }
        return true;
    }

    /**
     * Pure rule: true while actively raising or blocking with a Shield item (vanilla Shield,
     * any GenshinCraft Elemental Shield, or any item with {@code BLOCKS_ATTACKS}).
     * Distinct from Genshin character elemental shields (Zhongli, Noelle, Lan Yan, etc.), which still allow attacks!
     */
    public static boolean isBlockingWithShieldItem(boolean isBlocking, boolean isUsingItem, boolean useItemIsShield) {
        return isBlocking || (isUsingItem && useItemIsShield);
    }

    /** True if {@code item} is a vanilla Shield or GenshinCraft Elemental Shield. */
    public static boolean isShieldItem(net.minecraft.world.item.Item item) {
        return item instanceof net.minecraft.world.item.ShieldItem;
    }

    /** True if {@code stack} is a vanilla Shield, Elemental Shield, or any shield-like item with {@code BLOCKS_ATTACKS}. */
    public static boolean isShieldItemStack(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return isShieldItem(stack.getItem())
                || stack.has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);
    }

    /** Shared client + server check: disables Genshin basic, hold/charged, and plunge attacks while shielded with a shield item. */
    public static boolean isPlayerBlockingWithShieldItem(Player player) {
        if (player == null) return false;
        boolean using = player.isUsingItem();
        return isBlockingWithShieldItem(player.isBlocking(), using, using && isShieldItemStack(player.getUseItem()));
    }

    public static String holdAttackLabel(String charId) {
        return switch (holdAttackStyle(charId)) {
            case SPIRIT_ENVOY_MORPH -> "Hold LMB: Spirit Envoy Stag Morph (1× Double-Jump + Water-Run + Dendro Burst!)";
            case HYDRO_PUMP_BEAM -> "Hold LMB: Equitable Judgment (Continuous Hydro Pump Beam!)";
            case WINGED_DASH -> "Hold LMB: Crimson Wing Glide (Water-Run + Blood-Debt Cleave!)";
            case CLAYMORE_SPIN -> "Hold LMB: 360° Spinning Claymore Cyclone!";
            case FROSTFLAKE_BLOOM -> "Hold LMB: Level-2 Frostflake Cryo Bloom AoE";
            case WREATH_HOMING -> "Hold LMB: Wreath Arrow -> 4× Homing Clusterblooms";
            case PROP_ARROW -> "Hold LMB: Prop Arrow + Grin-Malkin Hat";
            case HURRICANE_VORTEX -> "Hold LMB: Hurricane Arrow Anemo Vortex";
            case JUDGEMENT_CUT -> "Hold LMB: Triple Cryo Judgment Cut";
            case ARKHE_TOGGLE -> "Hold LMB: Switch Arkhe (Ousia DPS <-> Pneuma Heal)";
            case POLEARM_DRILL -> "Hold LMB: Forward Elemental Drill Lunge";
            case KESAGIRI_SLASH -> "Hold LMB: Arataki Kesagiri Geo Combo";
            case CATALYST_SIGIL -> "Hold LMB: Signature Elemental Heavy Strike";
            default -> "Hold LMB: Charged Attack";
        };
    }

    public static String sprintLabel(String charId) {
        return switch (alternateSprintStyle(charId)) {
            case SENHO_FROST -> "Run / Hold Sprint: Kamisato Art: Senho (Water-Run + Cryo Infusion on Exit!)";
            case ILLUSORY_TORRENT -> "Run / Hold Sprint: Illusory Torrent (Water-Run + Wet Splash!)";
            case SPIRIT_ENVOY_STRIDE -> "Run / Hold Sprint: Spirit Envoy Stride (1× Double-Jump + Water-Run!)";
            case CRIMSON_WING_GLIDE -> "Run / Hold Sprint: Crimson Moon Wing Glide (Water-Run!)";
            case FLAMESTRIDER_TURBO -> "Run / Hold Sprint: Flamestrider Turbo Boost (Water-Run!)";
            case SHARKY_SURF -> "Run / Hold Sprint: Sharky Surfboard (Ultra-Fast Water Surf!)";
            case ROLLERBLADE_SKATE -> "Run / Hold Sprint: Geo Rollerblade Skate + Cliff Leap!";
            case WATER_WALK -> "Water-Surface Walk/Run (active while sprinting or with Skill/Burst!)";
            case ELEMENTAL_SURGE -> "Run / Hold Sprint: High-Speed Elemental Dash!";
            case WINDBORNE_HOVER -> "Run / Hold Sprint: Windborne Aerial Hover-Glide!";
            case BUTTERFLY_DASH -> "Run / Hold Sprint: Crimson Butterfly Phantom Dash!";
            default -> "";
        };
    }

    public static String hudActiveStateBanner(String charId, boolean fromHoldAttack) {
        if (fromHoldAttack) {
            return switch (holdAttackStyle(charId)) {
                case SPIRIT_ENVOY_MORPH -> "✦ Spirit Envoy Morph";
                case HYDRO_PUMP_BEAM -> "✦ Equitable Judgment (Hydro Pump)";
                case WINGED_DASH -> "✦ Crimson Moon Wing Glide";
                case CLAYMORE_SPIN -> "✦ Spinning Cyclone";
                default -> "";
            };
        }
        return switch (alternateSprintStyle(charId)) {
            case SENHO_FROST -> "✦ Kamisato Art: Senho";
            case ILLUSORY_TORRENT -> "✦ Illusory Torrent";
            case SPIRIT_ENVOY_STRIDE -> "✦ Spirit Envoy Stride";
            case CRIMSON_WING_GLIDE -> "✦ Crimson Wing Glide";
            case FLAMESTRIDER_TURBO -> "✦ Flamestrider Turbo";
            case SHARKY_SURF -> "✦ Sharky Surfboard";
            case ROLLERBLADE_SKATE -> "✦ Geo Rollerblade Skate";
            case WATER_WALK -> "✦ Water-Surface Stride";
            case ELEMENTAL_SURGE -> "✦ Elemental Surge Dash";
            case WINDBORNE_HOVER -> "✦ Windborne Hover";
            case BUTTERFLY_DASH -> "✦ Butterfly Phantom Dash";
            default -> "";
        };
    }
}
