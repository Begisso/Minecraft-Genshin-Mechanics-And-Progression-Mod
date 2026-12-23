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
import com.genshincraft.character.WeaponType;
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
 * equipped with their signature Lv.90 R5 weapon and a dedicated 5★ Lv.20 Best-in-Slot Artifact set
 * with optimal main stats & rolled substats!
 */
public final class MaxAllLoadoutBuilder {
    private MaxAllLoadoutBuilder() {}

    /** Lore-accurate Signature & Best-in-Slot 5★ weapons mapped to WeaponRegistry IDs. */
    private static final Map<String, String> SIGNATURE_WEAPONS = Map.ofEntries(
            // Swords
            Map.entry("ayaka", "mistsplitter_reforged"),
            Map.entry("keqing", "mistsplitter_reforged"),
            Map.entry("bennett", "mistsplitter_reforged"),
            Map.entry("clorinde", "mistsplitter_reforged"),
            Map.entry("skirk", "mistsplitter_reforged"),
            Map.entry("alhaitham", "mistsplitter_reforged"),
            Map.entry("kaeya", "mistsplitter_reforged"),
            Map.entry("furina", "splendor_tranquil_waters"),
            Map.entry("nilou", "primordial_jade_cutter"),
            Map.entry("ayato", "primordial_jade_cutter"),
            Map.entry("xingqiu", "primordial_jade_cutter"),
            Map.entry("jean", "primordial_jade_cutter"),
            Map.entry("layla", "primordial_jade_cutter"),
            Map.entry("kirara", "primordial_jade_cutter"),
            Map.entry("dahlia", "primordial_jade_cutter"),
            Map.entry("kazuha", "freedom_sworn"),
            Map.entry("kuki_shinobu", "freedom_sworn"),
            Map.entry("lynette", "freedom_sworn"),
            Map.entry("xilonen", "peak_patrol_song"),
            Map.entry("albedo", "peak_patrol_song"),
            Map.entry("chiori", "peak_patrol_song"),
            Map.entry("zibai", "peak_patrol_song"),
            Map.entry("qiqi", "primordial_jade_cutter"),
            Map.entry("durin", "mistsplitter_reforged"),

            // Claymores
            Map.entry("diluc", "wolfs_gravestone"),
            Map.entry("eula", "wolfs_gravestone"),
            Map.entry("razor", "wolfs_gravestone"),
            Map.entry("beidou", "wolfs_gravestone"),
            Map.entry("chongyun", "wolfs_gravestone"),
            Map.entry("freminet", "wolfs_gravestone"),
            Map.entry("sayu", "wolfs_gravestone"),
            Map.entry("dori", "wolfs_gravestone"),
            Map.entry("mavuika", "thousand_blazing_suns"),
            Map.entry("kinich", "thousand_blazing_suns"),
            Map.entry("gaming", "thousand_blazing_suns"),
            Map.entry("varka", "thousand_blazing_suns"),
            Map.entry("itto", "redhorn_stonethresher"),
            Map.entry("noelle", "redhorn_stonethresher"),
            Map.entry("xinyan", "redhorn_stonethresher"),
            Map.entry("navia", "verdict"),
            Map.entry("dehya", "beacon_reed_sea"),
            Map.entry("kaveh", "beacon_reed_sea"),
            Map.entry("aino", "beacon_reed_sea"),

            // Polearms
            Map.entry("hu_tao", "staff_of_homa"),
            Map.entry("zhongli", "staff_of_homa"),
            Map.entry("candace", "staff_of_homa"),
            Map.entry("chevreuse", "staff_of_homa"),
            Map.entry("thoma", "staff_of_homa"),
            Map.entry("yaoyao", "staff_of_homa"),
            Map.entry("mika", "staff_of_homa"),
            Map.entry("raiden", "engulfing_lightning"),
            Map.entry("xiangling", "engulfing_lightning"),
            Map.entry("shenhe", "engulfing_lightning"),
            Map.entry("rosaria", "engulfing_lightning"),
            Map.entry("yunjin", "engulfing_lightning"),
            Map.entry("iansan", "engulfing_lightning"),
            Map.entry("xiao", "primordial_jade_spear"),
            Map.entry("emilie", "primordial_jade_spear"),
            Map.entry("escoffier", "primordial_jade_spear"),
            Map.entry("arlecchino", "crimson_moons_semblance"),
            Map.entry("flins", "crimson_moons_semblance"),
            Map.entry("cyno", "staff_scarlet_sands"),
            Map.entry("ineffa", "staff_scarlet_sands"),
            Map.entry("kachina", "staff_of_homa"),

            // Bows
            Map.entry("yelan", "aqua_simulacra"),
            Map.entry("ganyu", "aqua_simulacra"),
            Map.entry("lyney", "aqua_simulacra"),
            Map.entry("sigewinne", "aqua_simulacra"),
            Map.entry("diona", "aqua_simulacra"),
            Map.entry("tartaglia", "polar_star"),
            Map.entry("fischl", "polar_star"),
            Map.entry("venti", "polar_star"),
            Map.entry("faruzan", "polar_star"),
            Map.entry("collei", "polar_star"),
            Map.entry("yoimiya", "thundering_pulse"),
            Map.entry("sara", "skyward_harp"),
            Map.entry("amber", "skyward_harp"),
            Map.entry("aloy", "skyward_harp"),
            Map.entry("gorou", "skyward_harp"),
            Map.entry("chasca", "astral_vulture_plumage"),
            Map.entry("tighnari", "astral_vulture_plumage"),
            Map.entry("sethos", "astral_vulture_plumage"),
            Map.entry("ororon", "astral_vulture_plumage"),
            Map.entry("jahoda", "astral_vulture_plumage"),

            // Catalysts
            Map.entry("nahida", "thousand_floating_dreams"),
            Map.entry("lauma", "thousand_floating_dreams"),
            Map.entry("nefer", "thousand_floating_dreams"),
            Map.entry("sucrose", "thousand_floating_dreams"),
            Map.entry("mizuki", "thousand_floating_dreams"),
            Map.entry("ifa", "thousand_floating_dreams"),
            Map.entry("neuvillette", "tome_eternal_flow"),
            Map.entry("columbina", "tome_eternal_flow"),
            Map.entry("barbara", "tome_eternal_flow"),
            Map.entry("kokomi", "tome_eternal_flow"),
            Map.entry("baizhu", "tome_eternal_flow"),
            Map.entry("mualani", "tome_eternal_flow"),
            Map.entry("yae_miko", "kaguras_verity"),
            Map.entry("lisa", "kaguras_verity"),
            Map.entry("xianyun", "kaguras_verity"),
            Map.entry("varesa", "kaguras_verity"),
            Map.entry("wanderer", "lost_prayer"),
            Map.entry("klee", "lost_prayer"),
            Map.entry("yanfei", "lost_prayer"),
            Map.entry("ningguang", "lost_prayer"),
            Map.entry("mona", "lost_prayer"),
            Map.entry("wriothesley", "lost_prayer"),
            Map.entry("shikanoin_heizou", "lost_prayer"),
            Map.entry("charlotte", "lost_prayer"),
            Map.entry("citlali", "starcallers_watch"),
            Map.entry("lan_yan", "starcallers_watch")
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
                case HP -> "tome_eternal_flow";
                case EM -> "thousand_floating_dreams";
                default -> "kaguras_verity";
            };
        };
    }

    public static ArtifactSet bestArtifactSetFor(CharacterDef def) {
        return switch (def.id()) {
            case "nilou" -> ArtifactSet.VOURUKASHAS_GLOW;
            case "nahida", "baizhu", "collei", "yaoyao", "traveler_dendro" -> ArtifactSet.DEEPWOOD_MEMORIES;
            case "lauma" -> ArtifactSet.SILKEN_MOONS_SERENADE;
            case "ineffa" -> ArtifactSet.SILKEN_MOONS_SERENADE;
            case "columbina" -> ArtifactSet.AUBADE_OF_MORNINGSTAR_AND_MOON;
            case "zibai", "flins", "nefer" -> ArtifactSet.NIGHT_OF_THE_SKYS_UNVEILING;
            case "varka", "durin" -> ArtifactSet.A_DAY_CARVED_FROM_RISING_WINDS;
            case "nicole" -> ArtifactSet.CELESTIAL_GIFT;
            case "kuki_shinobu", "kaveh", "thoma" -> ArtifactSet.FLOWER_OF_PARADISE_LOST;
            case "barbara", "kokomi", "qiqi", "sigewinne" -> ArtifactSet.OCEAN_HUED_CLAM;
            case "furina", "fischl", "yae_miko", "escoffier", "chiori", "albedo" -> ArtifactSet.GOLDEN_TROUPE;
            case "raiden", "xiangling", "xingqiu", "yelan", "beidou", "sara", "mona" -> ArtifactSet.EMBLEM_OF_SEVERED_FATE;
            case "arlecchino", "clorinde" -> ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY;
            case "neuvillette", "wriothesley", "lyney", "gaming", "xiao" -> ArtifactSet.MARECHAUSSEE_HUNTER;
            case "mavuika", "mualani", "kinich", "chasca", "varesa", "citlali" -> ArtifactSet.OBSIDIAN_CODEX;
            case "xilonen", "iansan", "ororon", "kachina", "ifa" -> ArtifactSet.SCROLL_OF_CINDER_CITY;
            case "itto", "noelle", "yunjin", "gorou" -> ArtifactSet.HUSK_OF_OPULENT_DREAMS;
            case "navia", "ningguang" -> ArtifactSet.NIGHTTIME_WHISPERS;
            case "zhongli", "layla", "diona", "kirara", "faruzan" -> ArtifactSet.TENACITY_OF_THE_MILLELITH;
            case "kazuha", "venti", "sucrose", "jean", "xianyun", "sayu", "lynette", "lan_yan", "mizuki", "traveler_anemo" -> ArtifactSet.VIRIDESCENT_VENERER;
            case "wanderer", "shikanoin_heizou" -> ArtifactSet.DESERT_PAVILION;
            case "hu_tao", "diluc", "klee", "yanfei", "amber", "dehya" -> ArtifactSet.CRIMSON_WITCH;
            case "ayaka", "ganyu", "kaeya", "rosaria", "chongyun", "aloy", "shenhe" -> ArtifactSet.BLIZZARD_STRAYER;
            case "skirk" -> ArtifactSet.FINALE_OF_DEEP_GALLERIES;
            case "tartaglia", "ayato" -> ArtifactSet.NYMPHS_DREAM;
            case "alhaitham", "tighnari", "cyno", "sethos" -> ArtifactSet.GILDED_DREAMS;
            case "emilie" -> ArtifactSet.UNFINISHED_REVERIE;
            case "eula", "razor", "freminet", "xinyan" -> ArtifactSet.PALE_FLAME;
            case "bennett", "chevreuse", "mika", "charlotte", "candace", "dahlia" -> ArtifactSet.NOBLESSE_OBLIGE;
            case "yoimiya" -> ArtifactSet.SHIMENAWAS_REMINISCENCE;
            case "keqing", "lisa", "dori" -> ArtifactSet.THUNDERING_FURY;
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
            case PHYSICAL -> StatType.PHYSICAL_DMG;
        };
    }

    private static StatType[] bestMainStatsFor(CharacterDef def) {
        String id = def.id();
        // Pure HP-stacking Bloom / Shield specialists
        if ("nilou".equals(id) || "zhongli".equals(id) || "layla".equals(id) || "diona".equals(id) || "kirara".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.HP_PCT, StatType.HP_PCT, StatType.HP_PCT};
        }
        // Pure EM Swirl / Bloom specialists
        if ("kazuha".equals(id) || "sucrose".equals(id) || "lauma".equals(id) || "kuki_shinobu".equals(id)
                || "mizuki".equals(id) || "citlali".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.EM, StatType.EM, StatType.EM};
        }
        // Kokomi (0% CRIT passive!) & pure healers
        if ("kokomi".equals(id) || "barbara".equals(id) || "baizhu".equals(id) || "qiqi".equals(id)
                || "sigewinne".equals(id) || "yaoyao".equals(id) || "chevreuse".equals(id)) {
            StatType sands = (def.scalingStat() == ScalingStat.ATK) ? StatType.ATK_PCT : StatType.HP_PCT;
            StatType goblet = "kokomi".equals(id) ? StatType.HYDRO_DMG : sands;
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, sands, goblet, StatType.HEALING_BONUS};
        }
        // Physical carries
        if ("eula".equals(id) || "razor".equals(id) || "freminet".equals(id)) {
            return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, StatType.ATK_PCT, StatType.PHYSICAL_DMG, StatType.CRIT_RATE};
        }
        // ER-scaling burst carries
        StatType sands;
        if ("raiden".equals(id) || "xiangling".equals(id) || "bennett".equals(id) || "mona".equals(id)) {
            sands = StatType.ER_PCT;
        } else {
            sands = switch (def.scalingStat()) {
                case HP -> StatType.HP_PCT;
                case DEF -> StatType.DEF_PCT;
                case EM -> StatType.EM;
                default -> StatType.ATK_PCT;
            };
        }
        StatType goblet = elementDmgStat(def.element());
        StatType circlet = (def.ascensionStat() == StatType.CRIT_RATE) ? StatType.CRIT_DMG : StatType.CRIT_RATE;
        return new StatType[]{StatType.HP_FLAT, StatType.ATK_FLAT, sands, goblet, circlet};
    }

    private static List<StatType> bestSubstatsFor(CharacterDef def) {
        if ("kokomi".equals(def.id()) || "nilou".equals(def.id()) || "barbara".equals(def.id())) {
            return List.of(StatType.HP_PCT, StatType.EM, StatType.ER_PCT, StatType.HP_FLAT, StatType.ATK_PCT);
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

    /** Creates a god-rolled 5★ Lv.20 artifact with optimal substats matching the character's kit. */
    private static ArtifactInstance createGodArtifact(ArtifactSet set, ArtifactSlot slot, StatType mainStat, List<StatType> subPriority) {
        ArtifactInstance art = new ArtifactInstance(UUID.randomUUID(), set, slot, 5, 20, mainStat);
        int added = 0;
        for (StatType sub : subPriority) {
            if (sub == mainStat || art.substats.containsKey(sub)) continue;
            // Base roll + focused Lv.4/8/12/16/20 upgrade rolls weighted onto top 2 priority substats!
            int rolls = (added == 0) ? 4 : (added == 1 ? 3 : 1);
            art.substats.put(sub, highRollValue(sub) * rolls);
            added++;
            if (added >= 4) break;
        }
        return art;
    }

    /**
     * Unlocks and maxes EVERY character in the game to Lv.100, Asc 6, C6, Talents 10/10/10,
     * with a dedicated Lv.90 R5 signature weapon and 5★ Lv.20 BiS artifacts, plus full Traveler Oculi & banners.
     *
     * @return count of characters maxed.
     */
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

            // Dedicated Signature 5* Weapon at Lv.90, Asc 6, R5!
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
        // Only unlock missing 5* Character/Weapon banners so repeated /maxall never bloats unlockedBanners!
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
