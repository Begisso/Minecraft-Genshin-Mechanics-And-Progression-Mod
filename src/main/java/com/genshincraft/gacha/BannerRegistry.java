package com.genshincraft.gacha;

import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.weapon.WeaponRegistry;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of all 8 Exploration Chronicle & Specialty Banners covering ALL 104 Characters & 60 Weapons!
 * Players discover Banner Items in Minecraft structures, unlock them permanently, and CHOOSE
 * which Featured 5* Character (or Weapon) to target with exact Genshin 50/50 + Pity rates!
 */
public final class BannerRegistry {
    private static final Map<String, BannerDef> REGISTRY = new LinkedHashMap<>();

    static {
        registerDefaults();
    }

    private BannerRegistry() {}

    public static void register(BannerDef def) {
        REGISTRY.put(def.id(), def);
    }

    public static BannerDef get(String id) {
        return REGISTRY.getOrDefault(id, REGISTRY.get("standard"));
    }

    public static boolean exists(String id) {
        return id != null && REGISTRY.containsKey(id);
    }

    public static Collection<BannerDef> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    private static void registerDefaults() {
        register(new BannerDef(
                "standard", "Wanderlust Invocation", "Standard Wish — All Standard 5★ & 4★",
                BannerDef.BannerKind.STANDARD, 0xFF6B8BFF,
                CharacterRegistry.standardFiveStars(),
                CharacterRegistry.allFourStars(),
                "Villages, Ruined Portals, Shipwrecks & Mineshafts"
        ));

        register(new BannerDef(
                "banner_mondstadt", "Mondstadt Chronicle", "Choose ANY Mondstadt 5★ (Diluc, Venti, Jean, Mona, Klee, Albedo, Eula)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFF64E2B7,
                CharacterRegistry.byRegionAndRarity("Mondstadt", 5),
                CharacterRegistry.byRegionAndRarity("Mondstadt", 4),
                "Plains/Taiga Villages, Dungeons & Pillager Outposts"
        ));

        register(new BannerDef(
                "banner_liyue", "Liyue Chronicle", "Choose ANY Liyue 5★ (Zhongli, Hu Tao, Ganyu, Xiao, Yelan, Shenhe, Childe...)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFFF3BA44,
                CharacterRegistry.byRegionAndRarity("Liyue", 5),
                CharacterRegistry.byRegionAndRarity("Liyue", 4),
                "Mineshafts, Strongholds & Dungeons"
        ));

        register(new BannerDef(
                "banner_inazuma", "Inazuma Chronicle", "Choose ANY Inazuma 5★ (Raiden, Kazuha, Ayaka, Yoimiya, Kokomi, Itto, Yae...)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFFB86BFF,
                CharacterRegistry.byRegionAndRarity("Inazuma", 5),
                CharacterRegistry.byRegionAndRarity("Inazuma", 4),
                "Ocean Monuments, Shipwrecks & Ruined Portals"
        ));

        register(new BannerDef(
                "banner_sumeru", "Sumeru Chronicle", "Choose ANY Sumeru 5★ (Nahida, Alhaitham, Nilou, Wanderer, Cyno, Tighnari, Dehya)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFF9BE043,
                CharacterRegistry.byRegionAndRarity("Sumeru", 5),
                CharacterRegistry.byRegionAndRarity("Sumeru", 4),
                "Jungle Temples, Desert Pyramids & Woodland Mansions"
        ));

        register(new BannerDef(
                "banner_fontaine", "Fontaine Chronicle", "Choose ANY Fontaine 5★ (Furina, Neuvillette, Arlecchino, Navia, Clorinde, Skirk...)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFF39B5FF,
                CharacterRegistry.byRegionAndRarity("Fontaine", 5),
                CharacterRegistry.byRegionAndRarity("Fontaine", 4),
                "Buried Treasure, Underwater Ruins & Trial Chambers"
        ));

        register(new BannerDef(
                "banner_natlan", "Natlan Chronicle", "Choose ANY Natlan 5★ (Mavuika, Xilonen, Citlali, Chasca, Mualani, Kinich, Varesa)",
                BannerDef.BannerKind.CHARACTER_EVENT, 0xFFFF6830,
                CharacterRegistry.byRegionAndRarity("Natlan", 5),
                CharacterRegistry.byRegionAndRarity("Natlan", 4),
                "Nether Fortresses, Bastion Remnants & Ancient Cities"
        ));

        register(new BannerDef(
                "banner_weapons", "Epitome Invocation", "Choose ANY of 25 5★ Signature Weapons",
                BannerDef.BannerKind.WEAPON_EVENT, 0xFFEAC85C,
                WeaponRegistry.byRarity(5),
                WeaponRegistry.byRarity(4),
                "End Cities, Bastion Treasure & Ancient Cities"
        ));
    }
}
