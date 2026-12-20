package com.genshincraft.character;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of all 25 authentic Genshin Impact Alternate Outfits (19 extracted directly from GI-Assets
 * alternate costume folders + 6 curated 5.x/6.x outfits).
 * Raising any of these characters to Lv.100 via Masterless Stella Fortuna (Nether Stars) unlocks their Alternate Skin!
 */
public final class AlternateSkinRegistry {
    private static final Map<String, String> OUTFIT_NAMES = new LinkedHashMap<>();

    static {
        OUTFIT_NAMES.put("furina", "Funingna (White Atelier)");
        OUTFIT_NAMES.put("diluc", "Red Dead of Night");
        OUTFIT_NAMES.put("ayaka", "Springbloom Missive");
        OUTFIT_NAMES.put("barbara", "Summertime Sparkle");
        OUTFIT_NAMES.put("jean", "Sea Breeze Dandelion");
        OUTFIT_NAMES.put("ganyu", "Twilight Blossom");
        OUTFIT_NAMES.put("shenhe", "Frostflower Dew");
        OUTFIT_NAMES.put("keqing", "Opulent Splendor");
        OUTFIT_NAMES.put("nilou", "Breeze of Sabaa");
        OUTFIT_NAMES.put("klee", "Blossoming Starlight");
        OUTFIT_NAMES.put("fischl", "Ein Immernachtstraum");
        OUTFIT_NAMES.put("ningguang", "Orchid's Evening Gown");
        OUTFIT_NAMES.put("kaeya", "Sailwind Shadow");
        OUTFIT_NAMES.put("lisa", "A Sobriquet Under Shade");
        OUTFIT_NAMES.put("xingqiu", "Bamboo Rain");
        OUTFIT_NAMES.put("kirara", "Phantom in Boots");
        OUTFIT_NAMES.put("amber", "100% Outrider");
        OUTFIT_NAMES.put("mona", "Pact of Stars and Moon");
        OUTFIT_NAMES.put("rosaria", "To the Church's Free Spirit");
        OUTFIT_NAMES.put("hu_tao", "Cherries Snow-Laden");
        OUTFIT_NAMES.put("xiangling", "New Year's Cheer");
        OUTFIT_NAMES.put("bennett", "Adventures in Blazing Hue");
        OUTFIT_NAMES.put("yelan", "Tranquil Banquet");
        OUTFIT_NAMES.put("charlotte", "Hurlock Variations");
        OUTFIT_NAMES.put("citlali", "Stars and Smoke");
    }

    private AlternateSkinRegistry() {}

    public static boolean hasAlternateSkin(String charId) {
        return charId != null && OUTFIT_NAMES.containsKey(charId);
    }

    public static String outfitName(String charId) {
        return charId == null ? "" : OUTFIT_NAMES.getOrDefault(charId, "");
    }

    public static Map<String, String> all() {
        return Collections.unmodifiableMap(OUTFIT_NAMES);
    }
}
