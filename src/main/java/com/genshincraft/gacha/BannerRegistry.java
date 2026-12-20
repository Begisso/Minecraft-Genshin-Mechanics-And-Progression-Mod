package com.genshincraft.gacha;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponRegistry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Registry & resolver for GenshinCraft Wish Banners:
 * - "standard" (Wanderlust Invocation)
 * - "banner_weapons" (Epitome Invocation)
 * - Individual Character Event Banners ("char:<5starId>:<4starA>,<4starB>,<4starC>")!
 *
 * Each pullable 5-star character has their own individual Event Wish Banner, AND finding the same
 * character's banner again rolls a fresh trio of 3 distinct 4-star rate-up characters! Because the
 * canonical banner ID includes the sorted 4-star trio, players can collect and keep MULTIPLE banners
 * of the same 5-star character with different 4-star rate-up lineups!
 */
public final class BannerRegistry {
    public static final String STANDARD_ID = "standard";
    public static final String WEAPONS_ID = "banner_weapons";
    public static final String CHAR_PREFIX = "char:";
    public static final String WEAP_PREFIX = "weap:";

    private static final Map<String, BannerDef> STATIC_BANNERS = new LinkedHashMap<>();

    static {
        registerStaticDefaults();
    }

    private BannerRegistry() {}

    public static void register(BannerDef def) {
        STATIC_BANNERS.put(def.id(), def);
    }

    /**
     * Resolves any static banner ("standard", "banner_weapons") OR dynamic individual character banner
     * ("char:<5starId>:<4a>,<4b>,<4c>"). Also gracefully resolves legacy regional chronicle IDs.
     */
    public static BannerDef get(String id) {
        if (id == null || id.isBlank()) {
            return STATIC_BANNERS.get(STANDARD_ID);
        }
        if (STATIC_BANNERS.containsKey(id)) {
            return STATIC_BANNERS.get(id);
        }
        if (id.startsWith(CHAR_PREFIX)) {
            BannerDef parsed = parseCharacterBanner(id);
            if (parsed != null) return parsed;
        }
        if (id.startsWith(WEAP_PREFIX)) {
            BannerDef parsed = parseWeaponBanner(id);
            if (parsed != null) return parsed;
        }
        // Bare character ID convenience (e.g. "furina")
        if (CharacterRegistry.exists(id) && CharacterRegistry.get(id).rarity() == 5 && !id.startsWith("traveler_")) {
            return rollCharacterBanner(id, new Random(id.hashCode() * 31L + 7L));
        }
        // Bare 5-star weapon ID convenience (e.g. "staff_of_homa")
        if (WeaponRegistry.exists(id) && WeaponRegistry.get(id).rarity() == 5 && !WeaponRegistry.get(id).craftableWithBillet()) {
            return rollWeaponBanner(id, new Random(id.hashCode() * 31L + 11L));
        }
        // Legacy Chronicle ID fallback
        String migrated = migrateLegacyBannerId(id);
        if (migrated != null && !migrated.equals(id)) {
            return get(migrated);
        }
        return STATIC_BANNERS.get(STANDARD_ID);
    }

    public static boolean exists(String id) {
        if (id == null || id.isBlank()) return false;
        if (STATIC_BANNERS.containsKey(id)) return true;
        return parseCharacterBanner(id) != null || parseWeaponBanner(id) != null;
    }

    public static boolean isCharacterBannerId(String id) {
        return id != null && id.startsWith(CHAR_PREFIX) && parseCharacterBanner(id) != null;
    }

    public static boolean isWeaponBannerId(String id) {
        return id != null && id.startsWith(WEAP_PREFIX) && parseWeaponBanner(id) != null;
    }

    /** Extracts the featured 5-star character ID from a character banner ID, or "" if not a character banner. */
    public static String featuredCharacterId(String bannerId) {
        if (bannerId == null || !bannerId.startsWith(CHAR_PREFIX)) return "";
        String rest = bannerId.substring(CHAR_PREFIX.length());
        int colon = rest.indexOf(':');
        String cid = colon >= 0 ? rest.substring(0, colon) : rest;
        return CharacterRegistry.exists(cid) ? cid : "";
    }

    /** Extracts the featured 5-star weapon ID from an individual weapon banner ID, or "" if not a weapon banner. */
    public static String featuredWeaponId(String bannerId) {
        if (bannerId == null || !bannerId.startsWith(WEAP_PREFIX)) return "";
        String rest = bannerId.substring(WEAP_PREFIX.length());
        int colon = rest.indexOf(':');
        String wid = colon >= 0 ? rest.substring(0, colon) : rest;
        return WeaponRegistry.exists(wid) ? wid : "";
    }

    /** Returns the static banners (Standard & legacy Weapons). */
    public static Collection<BannerDef> allStatic() {
        return Collections.unmodifiableCollection(STATIC_BANNERS.values());
    }

    /** Returns Standard + deterministic showcase banners for every pullable 5-star character & 5-star weapon. */
    public static List<BannerDef> all() {
        List<BannerDef> out = new ArrayList<>();
        out.addAll(STATIC_BANNERS.values());
        for (String charId : CharacterRegistry.allPullableFiveStars()) {
            out.add(rollCharacterBanner(charId, new Random(charId.hashCode() * 9973L + 17L)));
        }
        for (String weapId : WeaponRegistry.pullableByRarity(5)) {
            out.add(rollWeaponBanner(weapId, new Random(weapId.hashCode() * 7919L + 23L)));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Builds the canonical Character Event Banner definition for {@code charId} with the given 3 four-stars.
     * The 4-star IDs are validated, deduplicated, padded to 3 if needed, and sorted alphabetically so
     * identical 4-star lineups share the exact same ID while different 4-star lineups get distinct IDs!
     */
    public static BannerDef createCharacterBanner(String charId, List<String> rawFourStars) {
        if (!CharacterRegistry.exists(charId) || CharacterRegistry.get(charId).rarity() != 5 || charId.startsWith("traveler_")) {
            charId = CharacterRegistry.allPullableFiveStars().get(0);
        }
        CharacterDef def = CharacterRegistry.get(charId);

        List<String> valid4 = new ArrayList<>();
        if (rawFourStars != null) {
            for (String f : rawFourStars) {
                if (f != null && CharacterRegistry.exists(f) && CharacterRegistry.get(f).rarity() == 4 && !valid4.contains(f)) {
                    valid4.add(f);
                    if (valid4.size() == 3) break;
                }
            }
        }
        if (valid4.size() < 3) {
            List<String> all4 = CharacterRegistry.allFourStars();
            for (String f : all4) {
                if (!valid4.contains(f)) {
                    valid4.add(f);
                    if (valid4.size() == 3) break;
                }
            }
        }
        Collections.sort(valid4);

        String canonicalId = CHAR_PREFIX + charId + ":" + String.join(",", valid4);
        String fourNames = CharacterRegistry.get(valid4.get(0)).displayName()
                + " · " + CharacterRegistry.get(valid4.get(1)).displayName()
                + " · " + CharacterRegistry.get(valid4.get(2)).displayName();

        return new BannerDef(
                canonicalId,
                "Event Wish: " + def.displayName(),
                "5★ " + def.displayName() + " | 4★: " + fourNames,
                BannerDef.BannerKind.CHARACTER_EVENT,
                def.element().argbColor(),
                List.of(charId),
                List.copyOf(valid4),
                regionExplorationHint(def.region())
        );
    }

    /**
     * Rolls a brand-new Character Event Banner for {@code charId} with 3 randomly chosen distinct 4-star rate-ups!
     */
    public static BannerDef rollCharacterBanner(String charId, Random rng) {
        List<String> pool4 = new ArrayList<>(CharacterRegistry.allFourStars());
        Collections.shuffle(pool4, rng);
        List<String> picked = pool4.subList(0, Math.min(3, pool4.size()));
        return createCharacterBanner(charId, picked);
    }

    /**
     * Rolls a random pullable 5-star Character Event Banner from {@code region} (or any region if null/blank/"any")
     * paired with 3 freshly randomized 4-star rate-up characters!
     */
    public static BannerDef rollRandomCharacterBanner(String region, Random rng) {
        List<String> pool5;
        if (region != null && !region.isBlank() && !"any".equalsIgnoreCase(region)) {
            pool5 = new ArrayList<>(CharacterRegistry.byRegionAndRarity(region, 5));
            if ("Snezhnaya".equalsIgnoreCase(region)) {
                pool5.addAll(CharacterRegistry.byRegionAndRarity("Nod-Krai", 5));
            }
            if (pool5.isEmpty()) {
                pool5 = CharacterRegistry.allPullableFiveStars();
            }
        } else {
            pool5 = CharacterRegistry.allPullableFiveStars();
        }
        String charId = pool5.get(rng.nextInt(pool5.size()));
        return rollCharacterBanner(charId, rng);
    }

    /**
     * Builds the canonical Individual Weapon Event Banner for {@code weaponId} paired with 3 distinct
     * non-prototype 4-star rate-up weapons (sorted alphabetically so different 4-star lineups form distinct editions!).
     */
    public static BannerDef createWeaponBanner(String weaponId, List<String> rawFourStars) {
        List<String> pullable5 = WeaponRegistry.pullableByRarity(5);
        if (weaponId == null || !WeaponRegistry.exists(weaponId)
                || WeaponRegistry.get(weaponId).rarity() != 5
                || WeaponRegistry.get(weaponId).craftableWithBillet()) {
            weaponId = pullable5.get(0);
        }
        WeaponDef wDef = WeaponRegistry.get(weaponId);

        List<String> valid4 = new ArrayList<>();
        if (rawFourStars != null) {
            for (String f : rawFourStars) {
                if (f != null && WeaponRegistry.exists(f)
                        && WeaponRegistry.get(f).rarity() == 4
                        && !WeaponRegistry.get(f).craftableWithBillet()
                        && !valid4.contains(f)) {
                    valid4.add(f);
                    if (valid4.size() == 3) break;
                }
            }
        }
        if (valid4.size() < 3) {
            for (String f : WeaponRegistry.pullableByRarity(4)) {
                if (!valid4.contains(f)) {
                    valid4.add(f);
                    if (valid4.size() == 3) break;
                }
            }
        }
        Collections.sort(valid4);

        String canonicalId = WEAP_PREFIX + weaponId + ":" + String.join(",", valid4);
        String fourNames = WeaponRegistry.get(valid4.get(0)).displayName()
                + " · " + WeaponRegistry.get(valid4.get(1)).displayName()
                + " · " + WeaponRegistry.get(valid4.get(2)).displayName();

        return new BannerDef(
                canonicalId,
                "Weapon Wish: " + wDef.displayName(),
                "5★ " + wDef.displayName() + " | 4★: " + fourNames,
                BannerDef.BannerKind.WEAPON_EVENT,
                0xFFEAC85C,
                List.of(weaponId),
                List.copyOf(valid4),
                "End Cities, Bastions, Ancient Cities, Temples & Strongholds"
        );
    }

    /** Rolls an individual 5-star Weapon Event Banner for {@code weaponId} with 3 random non-prototype 4-star weapons! */
    public static BannerDef rollWeaponBanner(String weaponId, Random rng) {
        List<String> pool4 = new ArrayList<>(WeaponRegistry.pullableByRarity(4));
        Collections.shuffle(pool4, rng);
        List<String> picked = pool4.subList(0, Math.min(3, pool4.size()));
        return createWeaponBanner(weaponId, picked);
    }

    /** Rolls a random pullable 5-star Weapon Event Banner paired with 3 random non-prototype 4-star rate-up weapons! */
    public static BannerDef rollRandomWeaponBanner(Random rng) {
        List<String> pool5 = WeaponRegistry.pullableByRarity(5);
        String weapId = pool5.get(rng.nextInt(pool5.size()));
        return rollWeaponBanner(weapId, rng);
    }

    /**
     * Migrates legacy regional Chronicle banner IDs from earlier worlds to a real individual
     * character banner from that region so existing saves never lose discovered banners.
     */
    public static String migrateLegacyBannerId(String id) {
        if (id == null) return null;
        String region = legacyRegionFor(id);
        if (region == null) return id;
        return rollRandomCharacterBanner(region, new Random(id.hashCode() * 7919L + 13L)).id();
    }

    public static String legacyRegionFor(String id) {
        if (id == null) return null;
        return switch (id) {
            case "banner_mondstadt" -> "Mondstadt";
            case "banner_liyue" -> "Liyue";
            case "banner_inazuma" -> "Inazuma";
            case "banner_sumeru" -> "Sumeru";
            case "banner_fontaine" -> "Fontaine";
            case "banner_natlan" -> "Natlan";
            default -> null;
        };
    }

    public static String regionExplorationHint(String region) {
        if (region == null) return "Structure Chests across Minecraft";
        return switch (region) {
            case "Mondstadt" -> "Villages, Dungeons & Pillager Outposts";
            case "Liyue" -> "Mineshafts, Strongholds & Dungeons";
            case "Inazuma" -> "Shipwrecks, Ruined Portals & Underwater Ruins";
            case "Sumeru" -> "Jungle Temples, Desert Pyramids & Woodland Mansions";
            case "Fontaine" -> "Buried Treasure, Underwater Ruins & Trial Chambers";
            case "Natlan" -> "Nether Fortresses, Bastion Remnants & Ancient Cities";
            case "Snezhnaya", "Nod-Krai" -> "Snowy Villages, Igloos & Ancient City Ice Boxes";
            default -> "Structure Chests across Minecraft";
        };
    }

    private static BannerDef parseCharacterBanner(String id) {
        if (id == null || !id.startsWith(CHAR_PREFIX)) return null;
        String rest = id.substring(CHAR_PREFIX.length());
        int colon = rest.indexOf(':');
        if (colon <= 0) return null;
        String charId = rest.substring(0, colon);
        if (!CharacterRegistry.exists(charId) || CharacterRegistry.get(charId).rarity() != 5 || charId.startsWith("traveler_")) {
            return null;
        }
        String fourPart = rest.substring(colon + 1);
        List<String> fourIds = new ArrayList<>();
        if (!fourPart.isBlank()) {
            for (String token : fourPart.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) fourIds.add(trimmed);
            }
        }
        return createCharacterBanner(charId, fourIds);
    }

    private static BannerDef parseWeaponBanner(String id) {
        if (id == null || !id.startsWith(WEAP_PREFIX)) return null;
        String rest = id.substring(WEAP_PREFIX.length());
        int colon = rest.indexOf(':');
        if (colon <= 0) return null;
        String weaponId = rest.substring(0, colon);
        if (!WeaponRegistry.exists(weaponId) || WeaponRegistry.get(weaponId).rarity() != 5
                || WeaponRegistry.get(weaponId).craftableWithBillet()) {
            return null;
        }
        String fourPart = rest.substring(colon + 1);
        List<String> fourIds = new ArrayList<>();
        if (!fourPart.isBlank()) {
            for (String token : fourPart.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) fourIds.add(trimmed);
            }
        }
        return createWeaponBanner(weaponId, fourIds);
    }

    private static void registerStaticDefaults() {
        register(new BannerDef(
                STANDARD_ID, "Wanderlust Invocation", "Standard Wish — All Standard 5★ & 4★",
                BannerDef.BannerKind.STANDARD, 0xFF6B8BFF,
                CharacterRegistry.standardFiveStars(),
                CharacterRegistry.allFourStars(),
                "Villages, Ruined Portals, Shipwrecks & Mineshafts"
        ));

        register(new BannerDef(
                WEAPONS_ID, "Epitome Invocation", "Individual 5★ Weapon Wish (Non-Prototype Pool)",
                BannerDef.BannerKind.WEAPON_EVENT, 0xFFEAC85C,
                WeaponRegistry.pullableByRarity(5),
                WeaponRegistry.pullableByRarity(4),
                "End Cities, Bastion Treasure & Ancient Cities"
        ));
    }
}
