package com.genshincraft.item;

import com.genshincraft.GenshinCraftMod;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ModItems {
    private ModItems() {}

    public static final Item CHARACTER_SLOT = register("character_slot",
            new CharacterSlotItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));

    public static final Item INTERTWINED_FATE = register("intertwined_fate",
            new Item(new Item.Settings().maxCount(64).rarity(Rarity.RARE)));

    public static final Item RESIN_GRAIN = register("resin_grain",
            new Item(new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final Item DOMAIN_SEAL = register("domain_seal",
            new DomainSealItem(new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON)));

    public static final Item HERO_WIT = register("hero_wit",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.HERO_WIT, new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final Item TALENT_BOOK = register("talent_book",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.TALENT_BOOK, new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final Item CROWN_OF_INSIGHT = register("crown_of_insight",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.CROWN_OF_INSIGHT, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));

    public static final Item ARTIFACT_ESSENCE = register("artifact_essence",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.ARTIFACT_ESSENCE, new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final Item WEAPON_ORE = register("weapon_ore",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.WEAPON_ORE, new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final Item ELEMENTAL_GEM_BUNDLE = register("elemental_gem_bundle",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.ELEMENTAL_GEMS, new Item.Settings().maxCount(64).rarity(Rarity.RARE)));

    public static final Item NORTHLANDER_BILLET = register("northlander_billet",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.WEAPON_BILLET, new Item.Settings().maxCount(16).rarity(Rarity.RARE)));

    public static final Item SEALED_WEAPON = register("sealed_weapon",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.SEALED_WEAPON, new Item.Settings().maxCount(16).rarity(Rarity.RARE)));

    public static final Item ARTIFACT_RELIQUARY = register("artifact_reliquary",
            new ResourceConsumableItem(ResourceConsumableItem.Kind.ARTIFACT_RELIQUARY, new Item.Settings().maxCount(16).rarity(Rarity.RARE)));

    // 5 Specific Prototype Billets (guaranteed random drop from Wither & Ender Dragon!)
    public static final PrototypeBilletItem SWORD_BILLET = register("sword_billet",
            new PrototypeBilletItem(com.genshincraft.character.WeaponType.SWORD, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));
    public static final PrototypeBilletItem CLAYMORE_BILLET = register("claymore_billet",
            new PrototypeBilletItem(com.genshincraft.character.WeaponType.CLAYMORE, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));
    public static final PrototypeBilletItem POLEARM_BILLET = register("polearm_billet",
            new PrototypeBilletItem(com.genshincraft.character.WeaponType.POLEARM, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));
    public static final PrototypeBilletItem BOW_BILLET = register("bow_billet",
            new PrototypeBilletItem(com.genshincraft.character.WeaponType.BOW, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));
    public static final PrototypeBilletItem CATALYST_BILLET = register("catalyst_billet",
            new PrototypeBilletItem(com.genshincraft.character.WeaponType.CATALYST, new Item.Settings().maxCount(16).rarity(Rarity.EPIC)));

    public static PrototypeBilletItem randomBillet(java.util.Random rng) {
        PrototypeBilletItem[] all = {SWORD_BILLET, CLAYMORE_BILLET, POLEARM_BILLET, BOW_BILLET, CATALYST_BILLET};
        return all[rng.nextInt(all.length)];
    }

    // Dynamic Individual Character Event Banner item (stores featured 5* + 3 random 4* rate-ups!)
    public static final CharacterBannerItem CHARACTER_BANNER = register("character_banner",
            new CharacterBannerItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC)));

    // Static Wish Banners + legacy regional item registrations (so older worlds never lose items)
    public static final Map<String, BannerItem> BANNER_ITEMS = new LinkedHashMap<>();

    public static final BannerItem BANNER_STANDARD = registerBanner("standard", "banner_standard");
    public static final BannerItem BANNER_WEAPONS = registerBanner("banner_weapons", "banner_weapons");
    public static final BannerItem BANNER_MONDSTADT = registerBanner("banner_mondstadt", "banner_mondstadt");
    public static final BannerItem BANNER_LIYUE = registerBanner("banner_liyue", "banner_liyue");
    public static final BannerItem BANNER_INAZUMA = registerBanner("banner_inazuma", "banner_inazuma");
    public static final BannerItem BANNER_SUMERU = registerBanner("banner_sumeru", "banner_sumeru");
    public static final BannerItem BANNER_FONTAINE = registerBanner("banner_fontaine", "banner_fontaine");
    public static final BannerItem BANNER_NATLAN = registerBanner("banner_natlan", "banner_natlan");

    public static final ItemGroup GENSHIN_TAB = Registry.register(
            Registries.ITEM_GROUP,
            Identifier.of(GenshinCraftMod.MOD_ID, "genshin_tab"),
            FabricItemGroup.builder()
                    .displayName(Text.literal("GenshinCraft"))
                    .icon(() -> new ItemStack(INTERTWINED_FATE))
                    .entries((ctx, entries) -> {
                        entries.add(INTERTWINED_FATE);
                        entries.add(com.genshincraft.block.ModBlocks.RESIN_ORE);
                        entries.add(com.genshincraft.block.ModBlocks.DEEPSLATE_RESIN_ORE);
                        entries.add(RESIN_GRAIN);
                        entries.add(DOMAIN_SEAL);
                        entries.add(HERO_WIT);
                        entries.add(TALENT_BOOK);
                        entries.add(CROWN_OF_INSIGHT);
                        entries.add(ARTIFACT_ESSENCE);
                        entries.add(WEAPON_ORE);
                        entries.add(ELEMENTAL_GEM_BUNDLE);
                        entries.add(SWORD_BILLET);
                        entries.add(CLAYMORE_BILLET);
                        entries.add(POLEARM_BILLET);
                        entries.add(BOW_BILLET);
                        entries.add(CATALYST_BILLET);
                        entries.add(NORTHLANDER_BILLET);
                        entries.add(SEALED_WEAPON);
                        entries.add(ARTIFACT_RELIQUARY);
                        entries.add(BANNER_STANDARD);
                        entries.add(BANNER_WEAPONS);
                        for (String charId : com.genshincraft.character.CharacterRegistry.allPullableFiveStars()) {
                            var rolled = com.genshincraft.gacha.BannerRegistry.rollCharacterBanner(
                                    charId, new java.util.Random(charId.hashCode() * 9973L + 17L));
                            entries.add(CharacterBannerItem.createStack(rolled));
                        }
                    })
                    .build()
    );

    private static <T extends Item> T register(String path, T item) {
        return Registry.register(Registries.ITEM, Identifier.of(GenshinCraftMod.MOD_ID, path), item);
    }

    private static BannerItem registerBanner(String bannerId, String itemId) {
        BannerItem item = register(itemId, new BannerItem(bannerId, new Item.Settings().maxCount(1).rarity(Rarity.EPIC)));
        BANNER_ITEMS.put(bannerId, item);
        return item;
    }

    public static void init() {}
}
