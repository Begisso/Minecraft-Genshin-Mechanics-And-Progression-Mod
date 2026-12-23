package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Pure metadata & kit classification for character-specific Hold-Attack (Charged Attack)
 * and Hold-Run / Hold-Shift (Alternate Sprint & Dash) mechanics across the Genshin roster.
 */
public final class HoldAttackAndSprintRules {
    private HoldAttackAndSprintRules() {}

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
        return "lauma".equals(charId) || "ororon".equals(charId) || "citlali".equals(charId);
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
            return running || channeling || ci.infusionTicks > 0;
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
