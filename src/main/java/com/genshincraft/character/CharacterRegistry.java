package com.genshincraft.character;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Complete Genshin Impact Playable Character Registry (ALL 104 Characters across every Region & Element!),
 * uniformly rebalanced under our Anti-Powercreep Power Budget.
 */
public final class CharacterRegistry {
    private static final Map<String, CharacterDef> REGISTRY = new LinkedHashMap<>();

    public static final String[] STARTER_PARTY = {
            "traveler_anemo", "barbara", "kaeya", "bennett"
    };

    static {
        CharacterCatalogA.registerAll(CharacterRegistry::register);
        CharacterCatalogB.registerAll(CharacterRegistry::register);
        CharacterCatalogC.registerAll(CharacterRegistry::register);
    }

    private CharacterRegistry() {}

    public static void register(CharacterDef def) {
        REGISTRY.put(def.id(), def);
    }

    public static CharacterDef get(String id) {
        if (id == null) return REGISTRY.get("traveler_anemo");
        return REGISTRY.getOrDefault(id, REGISTRY.get("traveler_anemo"));
    }

    public static boolean exists(String id) {
        return id != null && REGISTRY.containsKey(id);
    }

    public static int count() {
        return REGISTRY.size();
    }

    public static Collection<CharacterDef> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static List<String> byRegionAndRarity(String region, int rarity) {
        List<String> out = new ArrayList<>();
        for (CharacterDef def : REGISTRY.values()) {
            if (def.rarity() == rarity && def.region().equalsIgnoreCase(region) && !def.id().startsWith("traveler_")) {
                out.add(def.id());
            }
        }
        return out;
    }

    public static List<String> allPullableFiveStars() {
        List<String> out = new ArrayList<>();
        for (CharacterDef def : REGISTRY.values()) {
            if (def.rarity() == 5 && !def.id().startsWith("traveler_")) {
                out.add(def.id());
            }
        }
        return out;
    }

    public static List<String> standardFiveStars() {
        return List.of("diluc", "jean", "mona", "qiqi", "keqing", "tighnari", "dehya", "mizuki");
    }

    public static List<String> allFourStars() {
        List<String> out = new ArrayList<>();
        for (CharacterDef def : REGISTRY.values()) {
            if (def.rarity() == 4) out.add(def.id());
        }
        return out;
    }
}
