package com.genshincraft.command;

import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.CharacterRole;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.CharacterDef.ScalingStat;
import com.genshincraft.character.StatType;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.progression.TravelerOculiProgression;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Pure-JVM builder for the {@code /maxall} & {@code /genshin maxall} command:
 * Unlocks EVERY character in {@link CharacterRegistry} at Lv.100, Asc 6, C6, Talents 10/10/10,
 * equipped with their lore-accurate / kit-optimal Signature Lv.90 R5 weapon and a dedicated 5★ Lv.20
 * Best-in-Slot Artifact set with exact kit-matched main stats & substats!
 */
public final class MaxAllLoadoutBuilder {
    private MaxAllLoadoutBuilder() {}

    /** Lore-accurate & kit-optimal Weapons mapped cleanly across all 130 characters using WeaponRegistry's 60 weapons. */
    private static final Map<String, String> SIGNATURE_WEAPONS = Map.ofEntries(
            // ==================== TRAVELERS (7 Swords) ====================
            Map.entry("traveler_anemo", "freedom_sworn"),
            Map.entry("traveler_geo", "mistsplitter_reforged"),
            Map.entry("traveler_electro", "favonius_sword"),
            Map.entry("traveler_dendro", "freedom_sworn"),
            Map.entry("traveler_hydro", "primordial_jade_cutter"),
            Map.entry("traveler_pyro", "mistsplitter_reforged"),
            Map.entry("traveler_cryo", "mistsplitter_reforged"),

            // ==================== SWORDS ====================
            Map.entry("ayaka", "mistsplitter_reforged"),
            Map.entry("keqing", "mistsplitter_reforged"),
            Map.entry("bennett", "mistsplitter_reforged"),        // Highest Base ATK for Fantastic Voyage buff!
            Map.entry("clorinde", "mistsplitter_reforged"),
            Map.entry("skirk", "mistsplitter_reforged"),
            Map.entry("alhaitham", "mistsplitter_reforged"),
            Map.entry("kaeya", "mistsplitter_reforged"),
            Map.entry("durin", "mistsplitter_reforged"),
            Map.entry("odette", "mistsplitter_reforged"),
            Map.entry("furina", "splendor_tranquil_waters"),      // Literal signature!
            Map.entry("nilou", "primordial_jade_cutter"),         // Best HP% 5★ sword
            Map.entry("ayato", "primordial_jade_cutter"),
            Map.entry("xingqiu", "sacrificial_sword"),            // Iconic Sacrificial double-E / ER battery!
            Map.entry("jean", "favonius_sword"),                  // ER + ATK team healer/VV battery
            Map.entry("layla", "primordial_jade_cutter"),         // HP% shield scaling
            Map.entry("kirara", "primordial_jade_cutter"),        // HP% shield scaling
            Map.entry("dahlia", "favonius_sword"),                // ER/HP support shielder
            Map.entry("qiqi", "sacrificial_sword"),               // Resets 30s E CD + ATK healing
            Map.entry("kazuha", "freedom_sworn"),                 // Literal signature!
            Map.entry("kuki_shinobu", "freedom_sworn"),           // Pure EM Hyperbloom BiS!
            Map.entry("lynette", "favonius_sword"),               // Burst-reliant VV sub-DPS
            Map.entry("valeriy", "freedom_sworn"),                // EM-scaling Electro buffer!
            Map.entry("vesna", "freedom_sworn"),                  // EM-scaling Anemo buffer!
            Map.entry("xilonen", "peak_patrol_song"),             // Literal signature!
            Map.entry("albedo", "peak_patrol_song"),              // DEF% Geo BiS!
            Map.entry("chiori", "peak_patrol_song"),              // DEF% Geo BiS!
            Map.entry("zibai", "peak_patrol_song"),               // DEF% Geo Lunar carry BiS!

            // ==================== CLAYMORES ====================
            Map.entry("diluc", "wolfs_gravestone"),               // Literal signature!
            Map.entry("eula", "wolfs_gravestone"),
            Map.entry("razor", "wolfs_gravestone"),
            Map.entry("beidou", "wolfs_gravestone"),
            Map.entry("chongyun", "wolfs_gravestone"),
            Map.entry("freminet", "beacon_reed_sea"),             // High CRIT claymore for Shatter/Phys
            Map.entry("sayu", "sacrificial_greatsword"),          // ER/EM roll & Daruma battery
            Map.entry("dori", "sacrificial_greatsword"),          // ER battery for 70-cost Jinni burst
            Map.entry("mavuika", "thousand_blazing_suns"),        // Literal signature!
            Map.entry("kinich", "thousand_blazing_suns"),
            Map.entry("gaming", "thousand_blazing_suns"),
            Map.entry("varka", "thousand_blazing_suns"),
            Map.entry("danica", "thousand_blazing_suns"),         // Electro CRIT Hypercarry!
            Map.entry("sandrone", "beacon_reed_sea"),             // Cryo Skill/CRIT carry!
            Map.entry("itto", "redhorn_stonethresher"),           // Literal signature!
            Map.entry("noelle", "redhorn_stonethresher"),         // DEF% BiS!
            Map.entry("xinyan", "redhorn_stonethresher"),         // DEF% + CRIT DMG!
            Map.entry("navia", "verdict"),                        // Literal signature!
            Map.entry("dehya", "beacon_reed_sea"),                // Literal signature!
            Map.entry("kaveh", "bloodtainted_greatsword"),        // Pure EM Bloom driver (wait: use 4★/5★ -> beacon_reed_sea or tidal? Let's keep 5★ beacon? Wait: EM scaling!)
            Map.entry("aino", "sacrificial_greatsword"),          // Hydro off-field ER/HP sub-DPS!

            // ==================== POLEARMS ====================
            Map.entry("hu_tao", "staff_of_homa"),                 // Literal signature!
            Map.entry("zhongli", "staff_of_homa"),                // HP% + CRIT BiS!
            Map.entry("candace", "favonius_lance"),               // Burst ER support!
            Map.entry("chevreuse", "black_tassel"),               // Pure 46.9% HP% for A4 max +40% ATK cap! (Wait: or staff_of_homa? Homa gives 40% HP at R5 + 8.1 base ATK!)
            Map.entry("thoma", "kitain_cross_spear"),             // Authentic Burgeon EM + Energy refund!
            Map.entry("yaoyao", "favonius_lance"),                // Healer ER support!
            Map.entry("mika", "favonius_lance"),                  // Healer ER support!
            Map.entry("raiden", "engulfing_lightning"),           // Literal signature!
            Map.entry("xiangling", "engulfing_lightning"),        // BiS ER -> ATK%!
            Map.entry("shenhe", "engulfing_lightning"),           // High ATK + ER for Icy Quills!
            Map.entry("rosaria", "primordial_jade_spear"),        // CRIT Rate sharing passive!
            Map.entry("yunjin", "favonius_lance"),                // Burst ER battery for Flying Cloud Flag!
            Map.entry("iansan", "engulfing_lightning"),           // High ATK + ER for Kinetic Scale!
            Map.entry("xiao", "primordial_jade_spear"),           // Literal signature!
            Map.entry("emilie", "primordial_jade_spear"),
            Map.entry("escoffier", "primordial_jade_spear"),
            Map.entry("lohen", "primordial_jade_spear"),          // Cryo CRIT Hypercarry!
            Map.entry("alyosha", "engulfing_lightning"),          // Electro ER sub-DPS!
            Map.entry("arlecchino", "crimson_moons_semblance"),   // Literal signature!
            Map.entry("flins", "crimson_moons_semblance"),        // Electro CRIT polearm carry!
            Map.entry("cyno", "staff_scarlet_sands"),             // Literal signature!
            Map.entry("ineffa", "staff_scarlet_sands"),           // Electro CRIT/EM Lunar-Charged!
            Map.entry("kachina", "favonius_lance"),               // Off-field DEF Geo sub-DPS + team energy!
            Map.entry("illuga", "favonius_lance"),                // DEF Geo Shielder + Energy!

            // ==================== BOWS ====================
            Map.entry("yelan", "aqua_simulacra"),                 // Literal signature!
            Map.entry("sigewinne", "aqua_simulacra"),             // HP% passive!
            Map.entry("ganyu", "aqua_simulacra"),                 // Top CRIT DMG Charged Bow!
            Map.entry("lyney", "aqua_simulacra"),                 // Top CRIT DMG Charged Bow!
            Map.entry("anastasya", "aqua_simulacra"),             // Cryo CRIT DMG Hypercarry!
            Map.entry("diona", "favonius_warbow"),                // Shield/Heal ER battery!
            Map.entry("gorou", "favonius_warbow"),                // Geo DEF/ER support battery!
            Map.entry("faruzan", "favonius_warbow"),              // Anemo ER battery!
            Map.entry("collei", "favonius_warbow"),               // Off-field Dendro ER battery!
            Map.entry("tartaglia", "polar_star"),                 // Literal signature!
            Map.entry("fischl", "polar_star"),                    // BiS Skill ATK%/CRIT!
            Map.entry("venti", "the_stringless"),                 // EM + Skill/Burst Swirl BiS!
            Map.entry("yoimiya", "thundering_pulse"),             // Literal signature!
            Map.entry("kujou_sara", "skyward_harp"),              // Highest Base ATK Bow for ATK buff!
            Map.entry("amber", "skyward_harp"),
            Map.entry("aloy", "thundering_pulse"),
            Map.entry("chasca", "astral_vulture_plumage"),        // Literal signature!
            Map.entry("tighnari", "astral_vulture_plumage"),      // EM/Reaction CRIT DMG Bow!
            Map.entry("sethos", "astral_vulture_plumage"),        // EM/Reaction CRIT DMG Bow!
            Map.entry("ororon", "astral_vulture_plumage"),        // Electro-Charged sub-DPS!
            Map.entry("jahoda", "astral_vulture_plumage"),        // Anemo Swirl sub-DPS!
            Map.entry("linnea", "skyward_harp"),                  // Geo CRIT sub-DPS!

            // ==================== CATALYSTS ====================
            Map.entry("nahida", "thousand_floating_dreams"),      // Literal signature!
            Map.entry("lauma", "thousand_floating_dreams"),       // Pure EM Lunar-Bloom support!
            Map.entry("nefer", "thousand_floating_dreams"),       // EM Lunar-Bloom carry!
            Map.entry("sucrose", "thousand_floating_dreams"),     // Highest EM Catalyst!
            Map.entry("mizuki", "thousand_floating_dreams"),      // Pure EM Swirl driver!
            Map.entry("ifa", "thousand_floating_dreams"),         // Pure EM Swirl healer!
            Map.entry("mitya", "thousand_floating_dreams"),       // EM Electro sub-DPS!
            Map.entry("neuvillette", "tome_eternal_flow"),        // Literal signature!
            Map.entry("columbina", "tome_eternal_flow"),          // HP% + CRIT DMG Lunar support!
            Map.entry("mualani", "tome_eternal_flow"),            // HP% + CRIT DMG Hydro carry!
            Map.entry("kokomi", "prototype_amber"),               // HP% + Energy + Healing (0% CRIT -> NEVER Tome!)
            Map.entry("barbara", "prototype_amber"),              // Pure HP% + Healing!
            Map.entry("baizhu", "prototype_amber"),               // Pure HP% + Energy + Healing!
            Map.entry("vodyanitsa", "prototype_amber"),           // Pure HP% + Energy + Healing!
            Map.entry("yae_miko", "kaguras_verity"),              // Literal signature!
            Map.entry("lisa", "kaguras_verity"),
            Map.entry("xianyun", "kaguras_verity"),               // High Base ATK + Skill scaling!
            Map.entry("varesa", "kaguras_verity"),
            Map.entry("nicole", "kaguras_verity"),                // High ATK + Skill turret Hexerei!
            Map.entry("prune", "prototype_amber"),                // Healer support!
            Map.entry("wanderer", "lost_prayer"),                 // On-field CRIT Rate + Speed!
            Map.entry("klee", "lost_prayer"),
            Map.entry("yanfei", "lost_prayer"),
            Map.entry("ningguang", "lost_prayer"),
            Map.entry("mona", "the_widsith"),                     // Burst nuke / ER-EM!
            Map.entry("wriothesley", "lost_prayer"),
            Map.entry("shikanoin_heizou", "lost_prayer"),
            Map.entry("charlotte", "prototype_amber"),            // Team healer + Energy!
            Map.entry("citlali", "starcallers_watch"),            // Literal signature!
            Map.entry("lan_yan", "starcallers_watch")             // Shielder EM/ATK!
    );

    public static String signatureWeaponFor(CharacterDef def) {
        String mapped = SIGNATURE_WEAPONS.get(def.id());
        if (mapped != null && WeaponRegistry.exists(mapped)
                && WeaponRegistry.get(mapped).weaponType() == def.weaponType()) {
            return mapped;
        }
        return switch (def.weaponType()) {
            case SWORD -> switch (def.scalingStat()) {
                case DEF -> "peak_patrol_song";
                case HP -> "primordial_jade_cutter";
                case EM -> "freedom_sworn";
                default -> "mistsplitter_reforged";
            };
            case CLAYMORE -> switch (def.scalingStat()) {
                case DEF -> "redhorn_stonethresher";
                case HP -> "beacon_reed_sea";
                default -> "thousand_blazing_suns";
            };
            case POLEARM -> switch (def.scalingStat()) {
                case HP -> "staff_of_homa";
                case EM -> "staff_scarlet_sands";
                default -> def.element() == Element.ELECTRO ? "engulfing_lightning" : "crimson_moons_semblance";
            };
            case BOW -> switch (def.scalingStat()) {
                case HP -> "aqua_simulacra";
                case EM -> "astral_vulture_plumage";
                default -> "polar_star";
            };
            case CATALYST -> switch (def.scalingStat()) {
                case HP -> def.role() == CharacterRole.HEALER_SUPPORT ? "prototype_amber" : "tome_eternal_flow";
                case EM -> "thousand_floating_dreams";
                default -> "kaguras_verity";
            };
        };
    }

    public static ArtifactSet bestArtifactSetFor(CharacterDef def) {
        return switch (def.id()) {
            // === TRAVELERS (7) ===
            case "traveler_anemo" -> ArtifactSet.VIRIDESCENT_VENERER;
            case "traveler_geo" -> ArtifactSet.ARCHAIC_PETRA;
            case "traveler_electro", "traveler_hydro" -> ArtifactSet.EMBLEM_OF_SEVERED_FATE;
            case "traveler_dendro" -> ArtifactSet.DEEPWOOD_MEMORIES;
            case "traveler_pyro" -> ArtifactSet.SCROLL_OF_CINDER_CITY;
            case "traveler_cryo" -> ArtifactSet.DISENCHANTMENT_IN_DEEP_SHADOW;

            // === SNEZHNAYA & STELLAR-CONDUCT ===
            case "sandrone", "alyosha", "anastasya", "danica", "odette" -> ArtifactSet.DISENCHANTMENT_IN_DEEP_SHADOW;
            case "mitya", "valeriy" -> ArtifactSet.HEART_OF_THE_FURNACE;
            case "vesna" -> ArtifactSet.SCARLET_PROOF;
            case "vodyanitsa" -> ArtifactSet.OCEAN_HUED_CLAM;

            // === NOD-KRAI & HEXEREI ===
            case "lauma", "ineffa", "aino", "illuga" -> ArtifactSet.SILKEN_MOONS_SERENADE;
            case "columbina" -> ArtifactSet.AUBADE_OF_MORNINGSTAR_AND_MOON;
            case "zibai", "flins", "nefer", "linnea" -> ArtifactSet.NIGHT_OF_THE_SKYS_UNVEILING;
            case "varka", "durin" -> ArtifactSet.A_DAY_CARVED_FROM_RISING_WINDS;
            case "nicole" -> ArtifactSet.CELESTIAL_GIFT;
            case "jahoda" -> ArtifactSet.SCARLET_PROOF;
            case "lohen" -> ArtifactSet.BLIZZARD_STRAYER;
            case "prune" -> ArtifactSet.VIRIDESCENT_VENERER;

            // === SIGNATURE CHARACTER SETS ===
            case "xiao" -> ArtifactSet.VERMILLION_HEREAFTER;
            case "varesa" -> ArtifactSet.LONG_NIGHTS_OATH;
            case "dehya", "nilou" -> ArtifactSet.VOURUKASHAS_GLOW;
            case "ayato" -> ArtifactSet.ECHOES_OF_AN_OFFERING;
            case "nahida", "baizhu", "collei", "yaoyao" -> ArtifactSet.DEEPWOOD_MEMORIES;
            case "kuki_shinobu", "kaveh", "thoma" -> ArtifactSet.FLOWER_OF_PARADISE_LOST;
            case "barbara", "kokomi", "qiqi" -> ArtifactSet.OCEAN_HUED_CLAM;
            case "sigewinne", "chevreuse", "xianyun" -> ArtifactSet.SONG_OF_DAYS_PAST;
            case "furina", "fischl", "yae_miko", "escoffier", "albedo" -> ArtifactSet.GOLDEN_TROUPE;
            case "raiden", "xiangling", "xingqiu", "yelan", "beidou", "kujou_sara", "mona" -> ArtifactSet.EMBLEM_OF_SEVERED_FATE;
            case "arlecchino", "clorinde" -> ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY;
            case "neuvillette", "wriothesley", "lyney", "gaming" -> ArtifactSet.MARECHAUSSEE_HUNTER;
            case "mavuika", "mualani", "kinich", "chasca" -> ArtifactSet.OBSIDIAN_CODEX;
            case "citlali", "xilonen", "iansan", "ororon", "kachina", "ifa" -> ArtifactSet.SCROLL_OF_CINDER_CITY;
            case "itto", "noelle", "yunjin", "gorou", "chiori" -> ArtifactSet.HUSK_OF_OPULENT_DREAMS;
            case "navia", "ningguang" -> ArtifactSet.NIGHTTIME_WHISPERS;
            case "zhongli", "layla", "diona", "kirara", "faruzan" -> ArtifactSet.TENACITY_OF_THE_MILLELITH;
            case "kazuha", "venti", "sucrose", "jean", "sayu", "lynette", "lan_yan", "mizuki" -> ArtifactSet.VIRIDESCENT_VENERER;
            case "wanderer", "shikanoin_heizou" -> ArtifactSet.DESERT_PAVILION;
            case "hu_tao", "diluc", "klee", "yanfei", "amber" -> ArtifactSet.CRIMSON_WITCH;
            case "ayaka", "ganyu", "kaeya", "rosaria", "chongyun", "aloy" -> ArtifactSet.BLIZZARD_STRAYER;
            case "shenhe" -> ArtifactSet.GLADIATORS_FINALE;
            case "skirk" -> ArtifactSet.FINALE_OF_DEEP_GALLERIES;
            case "tartaglia" -> ArtifactSet.NYMPHS_DREAM;
            case "alhaitham", "tighnari", "cyno", "sethos" -> ArtifactSet.GILDED_DREAMS;
            case "emilie" -> ArtifactSet.UNFINISHED_REVERIE;
            case "eula", "razor", "freminet", "xinyan" -> ArtifactSet.PALE_FLAME;
            case "bennett", "mika", "charlotte", "candace", "dahlia", "dori" -> ArtifactSet.NOBLESSE_OBLIGE;
            case "yoimiya" -> ArtifactSet.SHIMENAWAS_REMINISCENCE;
            case "keqing", "lisa" -> ArtifactSet.THUNDERING_FURY;
            default -> {
                if (def.scalingStat() == ScalingStat.DEF) yield ArtifactSet.HUSK_OF_OPULENT_DREAMS;
                if (def.scalingStat() == ScalingStat.EM) yield ArtifactSet.GILDED_DREAMS;
                if (def.role() == CharacterRole.HEALER_SUPPORT) yield ArtifactSet.OCEAN_HUED_CLAM;
                if (def.element() == Element.ANEMO) yield ArtifactSet.VIRIDESCENT_VENERER;
                if (def.element() == Element.DENDRO) yield ArtifactSet.DEEPWOOD_MEMORIES;
                if (def.element() == Element.CRYO) yield ArtifactSet.BLIZZARD_STRAYER;
                if (def.element() == Element.PYRO) yield ArtifactSet.CRIMSON_WITCH;
                if (def.element() == Element.HYDRO) yield ArtifactSet.EMBLEM_OF_SEVERED_FATE;
                if (def.element() == Element.ELECTRO) yield ArtifactSet.GOLDEN_TROUPE;
                yield ArtifactSet.GLADIATORS_FINALE;
            }
        };
    }

    private static StatType elementDmgStat(Element el) {
        return switch (el) {
            case PYRO -> StatType.PYRO_DMG;
            case HYDRO -> StatType.HYDRO_DMG;
            case CRYO -> StatType.CRYO_DMG;
            case ELECTRO -> StatType.ELECTRO_DMG;
            case ANEMO -> StatType.ANEMO_DMG;
            case GEO -> StatType.GEO_DMG;
            case DENDRO -> StatType.DENDRO_DMG;
            case PHOTO, ABYSS, PHYSICAL -> StatType.PHYSICAL_DMG;
        };
    }

    private static StatType[] bestMainStatsFor(CharacterDef def) {
        String id = def.id();
        // Pure HP-stacking Bloom / Shield / Buffer specialists
        if ("nilou".equals(id) || "zhongli".equals(id) || "layla".equals(id) || "diona".equals(id)
                || "kirara".equals(id) || "chevreuse".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.HP_PCT, StatType.HP_PCT, StatType.HP_PCT};
        }
        // ER + HP% supports (Candace, Dahlia, Dori, Mika, Bennett)
        if ("bennett".equals(id) || "mika".equals(id) || "dori".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ER_PCT, StatType.HP_PCT, StatType.HEALING_BONUS};
        }
        if ("candace".equals(id) || "dahlia".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ER_PCT, StatType.HP_PCT, StatType.HP_PCT};
        }
        // Pure ATK-stacking buffers (Shenhe Icy Quills, Xianyun A4 Plunge buff, Iansan Kinetic Scale, Lan Yan Shield)
        if ("shenhe".equals(id) || "xianyun".equals(id) || "iansan".equals(id) || "lan_yan".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ATK_PCT, StatType.ATK_PCT, StatType.ATK_PCT};
        }
        // Pure DEF-stacking buffers/shielders (Yun Jin, Gorou, Xilonen, Illuga)
        if ("yunjin".equals(id) || "illuga".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.DEF_PCT, StatType.DEF_PCT, StatType.DEF_PCT};
        }
        if ("gorou".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ER_PCT, StatType.DEF_PCT, StatType.DEF_PCT};
        }
        if ("xilonen".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ER_PCT, StatType.DEF_PCT, StatType.HEALING_BONUS};
        }
        // Pure EM Swirl / Bloom / Burgeon / Shield specialists
        if ("kazuha".equals(id) || "sucrose".equals(id) || "lauma".equals(id) || "kuki_shinobu".equals(id)
                || "mizuki".equals(id) || "citlali".equals(id) || "thoma".equals(id) || "kaveh".equals(id)
                || "sayu".equals(id) || "ifa".equals(id) || "vesna".equals(id) || "valeriy".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.EM, StatType.EM, StatType.EM};
        }
        // ATK-scaling healers (Jean, Qiqi, Charlotte, Prune)
        if ("jean".equals(id) || "qiqi".equals(id) || "charlotte".equals(id) || "prune".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ER_PCT, StatType.ATK_PCT, StatType.HEALING_BONUS};
        }
        // Kokomi (0% CRIT passive!) & pure HP healers (Barbara, Baizhu, Yaoyao, Sigewinne, Vodyanitsa)
        if ("kokomi".equals(id) || "barbara".equals(id) || "baizhu".equals(id)
                || "sigewinne".equals(id) || "yaoyao".equals(id) || "vodyanitsa".equals(id)) {
            StatType goblet = "kokomi".equals(id) ? StatType.HYDRO_DMG : StatType.HP_PCT;
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.HP_PCT, goblet, StatType.HEALING_BONUS};
        }
        // Physical carries
        if ("eula".equals(id) || "razor".equals(id) || "freminet".equals(id) || "xinyan".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ATK_PCT, StatType.PHYSICAL_DMG, StatType.CRIT_RATE};
        }
        // ER-scaling burst carries & batteries
        StatType sands;
        if ("raiden".equals(id) || "xiangling".equals(id) || "mona".equals(id) || "faruzan".equals(id)
                || "traveler_electro".equals(id) || "kujou_sara".equals(id)) {
            sands = StatType.ER_PCT;
        } else {
            sands = switch (def.scalingStat()) {
                case HP -> StatType.HP_PCT;
                case DEF -> StatType.DEF_PCT;
                case EM -> StatType.EM;
                default -> StatType.ATK_PCT;
            };
        }
        StatType goblet = ("furina".equals(id) || "columbina".equals(id)) ? StatType.HP_PCT : elementDmgStat(def.element());
        StatType circlet = (def.ascensionStat() == StatType.CRIT_RATE) ? StatType.CRIT_DMG : StatType.CRIT_RATE;
        return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, sands, goblet, circlet};
    }

    private static List<StatType> bestSubstatsFor(CharacterDef def) {
        String id = def.id();
        if ("kokomi".equals(id) || "nilou".equals(id) || "barbara".equals(id) || "baizhu".equals(id) || "vodyanitsa".equals(id)) {
            return List.of(StatType.HP_PCT, StatType.ER_PCT, StatType.EM, StatType.HP_FLAT, StatType.ATK_PCT);
        }
        if ("shenhe".equals(id) || "xianyun".equals(id) || "iansan".equals(id)) {
            return List.of(StatType.ATK_PCT, StatType.ER_PCT, StatType.ATK_FLAT, StatType.CRIT_RATE, StatType.CRIT_DMG);
        }
        if ("yunjin".equals(id) || "gorou".equals(id) || "xilonen".equals(id) || "illuga".equals(id)) {
            return List.of(StatType.DEF_PCT, StatType.ER_PCT, StatType.DEF_FLAT, StatType.CRIT_RATE, StatType.HP_PCT);
        }
        return switch (def.scalingStat()) {
            case DEF -> List.of(StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.DEF_PCT, StatType.ER_PCT, StatType.EM);
            case HP -> List.of(StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.HP_PCT, StatType.ER_PCT, StatType.EM);
            case EM -> List.of(StatType.EM, StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.ER_PCT, StatType.ATK_PCT);
            default -> List.of(StatType.CRIT_RATE, StatType.CRIT_DMG, StatType.ATK_PCT, StatType.ER_PCT, StatType.EM);
        };
    }

    private static double highRollValue(StatType stat) {
        return switch (stat) {
            case HP_FLAT -> 0.65;
            case ATK_FLAT -> 0.33;
            case DEF_FLAT -> 0.39;
            case HP_PCT, ATK_PCT -> 0.054;
            case DEF_PCT -> 0.068;
            case EM -> 21.5;
            case ER_PCT -> 0.060;
            case CRIT_RATE -> 0.036;
            case CRIT_DMG -> 0.072;
            default -> 0.04;
        };
    }

    private static ArtifactInstance createGodArtifact(ArtifactSet set, ArtifactSlot slot, StatType mainStat, List<StatType> subPriority) {
        ArtifactInstance art = new ArtifactInstance(UUID.randomUUID(), set, slot, 5, 20, mainStat);
        int added = 0;
        for (StatType sub : subPriority) {
            if (sub == mainStat || art.substats.containsKey(sub)) continue;
            int rolls = (added == 0) ? 4 : (added == 1 ? 3 : 1);
            art.substats.put(sub, highRollValue(sub) * rolls);
            added++;
            if (added >= 4) break;
        }
        return art;
    }

    public static int applyMaxAll(PlayerGenshinData data, Random rng) {
        int count = 0;
        for (CharacterDef def : CharacterRegistry.all()) {
            CharacterInstance ci = data.roster.get(def.id());
            if (ci == null) {
                ci = new CharacterInstance(def.id());
                data.roster.put(def.id(), ci);
            }
            ci.ascension = 6;
            ci.level = 100;
            ci.xp = 0;
            ci.constellation = 6;
            ci.normalTalent = 10;
            ci.skillTalent = 10;
            ci.burstTalent = 10;
            ci.ko = false;
            ci.skillCooldownTicks = 0;
            ci.burstCooldownTicks = 0;
            ci.currentEnergy = def.burstEnergyCost();

            // Dedicated Signature / BiS Weapon at Lv.90, Asc 6, R5!
            String sigWeaponId = signatureWeaponFor(def);
            WeaponInstance existingW = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
            if (existingW != null && sigWeaponId.equals(existingW.weaponId)) {
                existingW.ascension = 6;
                existingW.level = 90;
                existingW.refinement = 5;
            } else {
                WeaponInstance sigW = new WeaponInstance(UUID.randomUUID(), sigWeaponId, 90, 6, 5);
                data.weapons.put(sigW.uuid, sigW);
                ci.equippedWeaponUuid = sigW.uuid;
            }

            // Dedicated 5-piece 5* Lv.20 Best-in-Slot Artifacts (idempotent: reuse already-equipped BiS pieces!)
            ArtifactSet bisSet = bestArtifactSetFor(def);
            StatType[] mains = bestMainStatsFor(def);
            List<StatType> subPrio = bestSubstatsFor(def);
            ArtifactSlot[] slots = ArtifactSlot.values();
            for (int s = 0; s < slots.length; s++) {
                UUID existingId = ci.equippedArtifactUuids[s];
                ArtifactInstance existingArt = existingId == null ? null : data.artifacts.get(existingId);
                if (existingArt != null && existingArt.set == bisSet && existingArt.slot == slots[s]
                        && existingArt.rarity == 5 && existingArt.mainStat == mains[s]) {
                    existingArt.level = 20;
                } else {
                    ArtifactInstance art = createGodArtifact(bisSet, slots[s], mains[s], subPrio);
                    data.artifacts.put(art.uuid, art);
                    ci.equippedArtifactUuids[s] = art.uuid;
                }
            }

            ComputedStats stats = data.computeStats(ci);
            ci.currentHp = (float) stats.maxHp();
            count++;
        }

        // Max Traveler Oculi (140 per element -> Statue Resonance Lv.10!), all Banners & Recipes, generous mats
        for (Element el : Element.sevenElements()) {
            data.oculiCollected.put(el, TravelerOculiProgression.MAX_OCULI_PER_ELEMENT);
            for (int tier = 0; tier < 4; tier++) {
                data.addGems(el, tier, 50);
            }
        }
        int mastery = TravelerOculiProgression.computeTravelerMasteryPoints(data);
        data.statueStoredHeal = TravelerOculiProgression.statueMaxStoredHeal(mastery);
        data.unlockedBanners.add(BannerRegistry.STANDARD_ID);
        java.util.Set<String> haveChars = new java.util.HashSet<>();
        java.util.Set<String> haveWeaps = new java.util.HashSet<>();
        for (String b : data.unlockedBanners) {
            String fc = BannerRegistry.featuredCharacterId(b);
            if (!fc.isEmpty()) haveChars.add(fc);
            String fw = BannerRegistry.featuredWeaponId(b);
            if (!fw.isEmpty()) haveWeaps.add(fw);
        }
        for (String cid : CharacterRegistry.allPullableFiveStars()) {
            if (!haveChars.contains(cid)) {
                data.unlockedBanners.add(BannerRegistry.rollCharacterBanner(cid, rng).id());
            }
        }
        for (String wid : WeaponRegistry.pullableByRarity(5)) {
            if (!haveWeaps.contains(wid)) {
                data.unlockedBanners.add(BannerRegistry.rollWeaponBanner(wid, rng).id());
            }
        }
        for (FoodDef d : FoodRegistry.allBaseDishes()) {
            data.unlockedRecipes.add(d.id());
        }
        data.combatSwapLockTicks = 0;
        data.barbaraC6CooldownTicks = 0;
        return count;
    }
}
