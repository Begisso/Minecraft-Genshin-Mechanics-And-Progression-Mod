package com.genshincraft.item;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.WeaponType;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

public final class ModItems {
    private ModItems() {}

    public static final Item CHARACTER_SLOT = register("character_slot",
            CharacterSlotItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());

    public static final Item INTERTWINED_FATE = register("intertwined_fate",
            Item::new, new Item.Properties().stacksTo(64).rarity(Rarity.RARE));

    public static final Item DOMAIN_SEAL = register("domain_seal",
            DomainSealItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    public static final Item TALENT_BOOK = register("talent_book",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.TALENT_BOOK, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final Item CROWN_OF_INSIGHT = register("crown_of_insight",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.CROWN_OF_INSIGHT, p),
            new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static final Item ARTIFACT_ESSENCE = register("artifact_essence",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.ARTIFACT_ESSENCE, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final Item WEAPON_ORE = register("weapon_ore",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.WEAPON_ORE, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final Item ELEMENTAL_GEM_BUNDLE = register("elemental_gem_bundle",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.ELEMENTAL_GEMS, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.RARE));

    public static final Item NORTHLANDER_BILLET = register("northlander_billet",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.WEAPON_BILLET, p),
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    public static final Item SEALED_WEAPON = register("sealed_weapon",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.SEALED_WEAPON, p),
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    public static final Item ARTIFACT_RELIQUARY = register("artifact_reliquary",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.ARTIFACT_RELIQUARY, p),
            new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    public static final PrototypeBilletItem SWORD_BILLET = register("sword_billet",
            p -> new PrototypeBilletItem(WeaponType.SWORD, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final PrototypeBilletItem CLAYMORE_BILLET = register("claymore_billet",
            p -> new PrototypeBilletItem(WeaponType.CLAYMORE, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final PrototypeBilletItem POLEARM_BILLET = register("polearm_billet",
            p -> new PrototypeBilletItem(WeaponType.POLEARM, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final PrototypeBilletItem BOW_BILLET = register("bow_billet",
            p -> new PrototypeBilletItem(WeaponType.BOW, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final PrototypeBilletItem CATALYST_BILLET = register("catalyst_billet",
            p -> new PrototypeBilletItem(WeaponType.CATALYST, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static PrototypeBilletItem randomBillet(java.util.Random rng) {
        PrototypeBilletItem[] all = {SWORD_BILLET, CLAYMORE_BILLET, POLEARM_BILLET, BOW_BILLET, CATALYST_BILLET};
        return all[rng.nextInt(all.length)];
    }

    public static final CharacterBannerItem CHARACTER_BANNER = register("character_banner",
            CharacterBannerItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    public static final Map<String, BannerItem> BANNER_ITEMS = new LinkedHashMap<>();

    public static final BannerItem BANNER_STANDARD = registerBanner("standard", "banner_standard");
    public static final BannerItem BANNER_WEAPONS = registerBanner("banner_weapons", "banner_weapons");
    public static final BannerItem BANNER_MONDSTADT = registerBanner("banner_mondstadt", "banner_mondstadt");
    public static final BannerItem BANNER_LIYUE = registerBanner("banner_liyue", "banner_liyue");
    public static final BannerItem BANNER_INAZUMA = registerBanner("banner_inazuma", "banner_inazuma");
    public static final BannerItem BANNER_SUMERU = registerBanner("banner_sumeru", "banner_sumeru");
    public static final BannerItem BANNER_FONTAINE = registerBanner("banner_fontaine", "banner_fontaine");
    public static final BannerItem BANNER_NATLAN = registerBanner("banner_natlan", "banner_natlan");

    public static final CreativeModeTab GENSHIN_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "genshin_tab"),
            FabricCreativeModeTab.builder()
                    .title(Component.literal("GenshinCraft"))
                    .icon(() -> new ItemStack(INTERTWINED_FATE))
                    .displayItems((ctx, entries) -> {
                        entries.accept(INTERTWINED_FATE);
                        entries.accept(DOMAIN_SEAL);
                        entries.accept(TALENT_BOOK);
                        entries.accept(CROWN_OF_INSIGHT);
                        entries.accept(ARTIFACT_ESSENCE);
                        entries.accept(WEAPON_ORE);
                        entries.accept(ELEMENTAL_GEM_BUNDLE);
                        entries.accept(SWORD_BILLET);
                        entries.accept(CLAYMORE_BILLET);
                        entries.accept(POLEARM_BILLET);
                        entries.accept(BOW_BILLET);
                        entries.accept(CATALYST_BILLET);
                        entries.accept(NORTHLANDER_BILLET);
                        entries.accept(SEALED_WEAPON);
                        entries.accept(ARTIFACT_RELIQUARY);
                        entries.accept(BANNER_STANDARD);
                        entries.accept(BANNER_WEAPONS);
                        for (String charId : com.genshincraft.character.CharacterRegistry.allPullableFiveStars()) {
                            var rolled = com.genshincraft.gacha.BannerRegistry.rollCharacterBanner(
                                    charId, new java.util.Random(charId.hashCode() * 9973L + 17L));
                            entries.accept(CharacterBannerItem.createStack(rolled));
                        }
                    })
                    .build()
    );

    private static <T extends Item> T register(String path, Function<Item.Properties, T> factory, Item.Properties props) {
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, path);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
    }

    private static BannerItem registerBanner(String bannerId, String itemId) {
        BannerItem item = register(itemId, p -> new BannerItem(bannerId, p), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
        BANNER_ITEMS.put(bannerId, item);
        return item;
    }

    public static void init() {}
}
