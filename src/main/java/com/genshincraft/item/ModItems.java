package com.genshincraft.item;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.WeaponType;
import com.genshincraft.element.Element;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

public final class ModItems {
    private ModItems() {}

    public static final Item CHARACTER_SLOT = register("character_slot",
            CharacterSlotItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());

    public static final Item INTERTWINED_FATE = register("intertwined_fate",
            IntertwinedFateItem::new, new Item.Properties().stacksTo(64).rarity(Rarity.RARE));

    public static final OculusItem ELEMENTAL_OCULUS = register("elemental_oculus",
            OculusItem::new, new Item.Properties().stacksTo(64).rarity(Rarity.RARE).fireResistant());

    public static final Item DOMAIN_SEAL = register("domain_seal",
            DomainSealItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    public static final OculiCompassItem OCULI_COMPASS = register("oculi_compass",
            OculiCompassItem::new, new Item.Properties().durability(OculiCompassItem.MAX_USES).rarity(Rarity.RARE));

    public static final TrainingDummyItem TRAINING_DUMMY = register("training_dummy",
            TrainingDummyItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    // === 9 CREATIVE-EXCLUSIVE ELEMENT-INFUSED TARGET DUMMIES (Uncraftable!) ===
    public static final TrainingDummyItem TRAINING_DUMMY_PYRO = register("training_dummy_pyro",
            p -> new TrainingDummyItem(Element.PYRO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_HYDRO = register("training_dummy_hydro",
            p -> new TrainingDummyItem(Element.HYDRO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_CRYO = register("training_dummy_cryo",
            p -> new TrainingDummyItem(Element.CRYO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_ELECTRO = register("training_dummy_electro",
            p -> new TrainingDummyItem(Element.ELECTRO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_ANEMO = register("training_dummy_anemo",
            p -> new TrainingDummyItem(Element.ANEMO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_GEO = register("training_dummy_geo",
            p -> new TrainingDummyItem(Element.GEO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_DENDRO = register("training_dummy_dendro",
            p -> new TrainingDummyItem(Element.DENDRO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_PHOTO = register("training_dummy_photo",
            p -> new TrainingDummyItem(Element.PHOTO, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));
    public static final TrainingDummyItem TRAINING_DUMMY_ABYSS = register("training_dummy_abyss",
            p -> new TrainingDummyItem(Element.ABYSS, p), new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static TrainingDummyItem trainingDummyItemFor(Element element) {
        if (element == null) return TRAINING_DUMMY;
        return switch (element) {
            case PYRO -> TRAINING_DUMMY_PYRO;
            case HYDRO -> TRAINING_DUMMY_HYDRO;
            case CRYO -> TRAINING_DUMMY_CRYO;
            case ELECTRO -> TRAINING_DUMMY_ELECTRO;
            case ANEMO -> TRAINING_DUMMY_ANEMO;
            case GEO -> TRAINING_DUMMY_GEO;
            case DENDRO -> TRAINING_DUMMY_DENDRO;
            case PHOTO -> TRAINING_DUMMY_PHOTO;
            case ABYSS -> TRAINING_DUMMY_ABYSS;
            default -> TRAINING_DUMMY;
        };
    }

    public static final Item TALENT_BOOK = register("talent_book",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.TALENT_BOOK, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final Item CROWN_OF_INSIGHT = register("crown_of_insight",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.CROWN_OF_INSIGHT, p),
            new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static final Item ARTIFACT_ESSENCE = register("artifact_essence",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.ARTIFACT_ESSENCE, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final SanctifyingElixirItem SANCTIFYING_ELIXIR = register("sanctifying_elixir",
            SanctifyingElixirItem::new,
            new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static final DustOfEnlightenmentItem DUST_OF_ENLIGHTENMENT = register("dust_of_enlightenment",
            DustOfEnlightenmentItem::new,
            new Item.Properties().stacksTo(16).rarity(Rarity.EPIC));

    public static final AbyssCoreItem ABYSS_CORE = register("abyss_core",
            AbyssCoreItem::new,
            new Item.Properties().stacksTo(64).rarity(Rarity.EPIC));

    public static final Item WEAPON_ORE = register("weapon_ore",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.WEAPON_ORE, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));

    public static final Item ELEMENTAL_GEM_BUNDLE = register("elemental_gem_bundle",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.ELEMENTAL_GEMS, p),
            new Item.Properties().stacksTo(64).rarity(Rarity.RARE));

    public static final Item DUST_OF_AZOTH = register("dust_of_azoth",
            p -> new ResourceConsumableItem(ResourceConsumableItem.Kind.DUST_OF_AZOTH, p),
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

    // === 6 ELEMENTAL SHIELDS (Vanilla Shield = Dendro, untouched!) ===
    public static final ElementalShieldItem CRYO_SHIELD = register("cryo_shield",
            p -> new ElementalShieldItem(Element.CRYO, "Blocks of Ice", p), ElementalShieldItem.shieldProperties(Items.ICE));
    public static final ElementalShieldItem PYRO_SHIELD = register("pyro_shield",
            p -> new ElementalShieldItem(Element.PYRO, "Blaze Rods", p), ElementalShieldItem.shieldProperties(Items.BLAZE_ROD));
    public static final ElementalShieldItem HYDRO_SHIELD = register("hydro_shield",
            p -> new ElementalShieldItem(Element.HYDRO, "Water Buckets", p), ElementalShieldItem.shieldProperties(Items.IRON_INGOT));
    public static final ElementalShieldItem GEO_SHIELD = register("geo_shield",
            p -> new ElementalShieldItem(Element.GEO, "Cobblestone", p), ElementalShieldItem.shieldProperties(Items.COBBLESTONE));
    public static final ElementalShieldItem ELECTRO_SHIELD = register("electro_shield",
            p -> new ElementalShieldItem(Element.ELECTRO, "Redstone", p), ElementalShieldItem.shieldProperties(Items.REDSTONE));
    public static final ElementalShieldItem ANEMO_SHIELD = register("anemo_shield",
            p -> new ElementalShieldItem(Element.ANEMO, "Feathers", p), ElementalShieldItem.shieldProperties(Items.FEATHER));
    public static final ElementalShieldItem ABYSSAL_SHIELD = register("abyssal_shield",
            p -> new ElementalShieldItem(Element.ABYSS, "Ender Pearls", p), ElementalShieldItem.shieldProperties(Items.ENDER_PEARL));
    public static final ElementalShieldItem PHOTO_SHIELD = register("photo_shield",
            p -> new ElementalShieldItem(Element.PHOTO, "Glowstone", p), ElementalShieldItem.shieldProperties(Items.GLOWSTONE));

    // === GENSHIN COOKING & FOOD (239 Base + Character Specialty Dishes & Collectible Recipe Scrolls!) ===
    public static final GenshinFoodItem GENSHIN_DISH = register("genshin_dish",
            GenshinFoodItem::new, new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));
    public static final RecipeScrollItem RECIPE_SCROLL = register("recipe_scroll",
            RecipeScrollItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    // === ALL 32 GENSHIN IMPACT GADGETS (10% Drop from Local Legends & Bosses!) ===
    public static final Map<GenshinGadgetType, GenshinGadgetItem> GADGET_ITEMS = new LinkedHashMap<>();
    static {
        for (GenshinGadgetType gt : GenshinGadgetType.values()) {
            GenshinGadgetItem item = register(gt.itemId,
                    p -> new GenshinGadgetItem(gt, p),
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
            GADGET_ITEMS.put(gt, item);
        }
    }

    public static GenshinGadgetItem gadgetItemFor(GenshinGadgetType type) {
        return type == null ? null : GADGET_ITEMS.get(type);
    }

    public static PrototypeBilletItem randomBillet(java.util.Random rng) {
        PrototypeBilletItem[] all = {SWORD_BILLET, CLAYMORE_BILLET, POLEARM_BILLET, BOW_BILLET, CATALYST_BILLET};
        return all[rng.nextInt(all.length)];
    }

    public static final CharacterBannerItem CHARACTER_BANNER = register("character_banner",
            CharacterBannerItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    public static final WeaponBannerItem WEAPON_BANNER = register("weapon_banner",
            WeaponBannerItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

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
                        entries.accept(com.genshincraft.block.ModBlocks.STATUE_OF_THE_SEVEN);
                        entries.accept(OCULI_COMPASS);
                        for (Element el : Element.sevenElements()) {
                            entries.accept(OculusItem.createStack(el, 1));
                        }
                        entries.accept(TRAINING_DUMMY);
                        entries.accept(TRAINING_DUMMY_PYRO);
                        entries.accept(TRAINING_DUMMY_HYDRO);
                        entries.accept(TRAINING_DUMMY_CRYO);
                        entries.accept(TRAINING_DUMMY_ELECTRO);
                        entries.accept(TRAINING_DUMMY_ANEMO);
                        entries.accept(TRAINING_DUMMY_GEO);
                        entries.accept(TRAINING_DUMMY_DENDRO);
                        entries.accept(TRAINING_DUMMY_PHOTO);
                        entries.accept(TRAINING_DUMMY_ABYSS);
                        entries.accept(INTERTWINED_FATE);
                        entries.accept(DOMAIN_SEAL);
                        entries.accept(TALENT_BOOK);
                        entries.accept(CROWN_OF_INSIGHT);
                        entries.accept(SANCTIFYING_ELIXIR);
                        entries.accept(DUST_OF_ENLIGHTENMENT);
                        entries.accept(ABYSS_CORE);
                        entries.accept(ARTIFACT_ESSENCE);
                        entries.accept(WEAPON_ORE);
                        entries.accept(ELEMENTAL_GEM_BUNDLE);
                        entries.accept(DUST_OF_AZOTH);
                        entries.accept(SWORD_BILLET);
                        entries.accept(CLAYMORE_BILLET);
                        entries.accept(POLEARM_BILLET);
                        entries.accept(BOW_BILLET);
                        entries.accept(CATALYST_BILLET);
                        entries.accept(CRYO_SHIELD);
                        entries.accept(PYRO_SHIELD);
                        entries.accept(HYDRO_SHIELD);
                        entries.accept(GEO_SHIELD);
                        entries.accept(ELECTRO_SHIELD);
                        entries.accept(ANEMO_SHIELD);
                        entries.accept(ABYSSAL_SHIELD);
                        entries.accept(PHOTO_SHIELD);
                        entries.accept(RECIPE_SCROLL);
                        for (GenshinGadgetItem gItem : GADGET_ITEMS.values()) {
                            entries.accept(gItem);
                        }
                        entries.accept(GenshinFoodItem.createStack("sweet_madame", 1));
                        entries.accept(GenshinFoodItem.createStack("adeptus_temptation", 1));
                        entries.accept(GenshinFoodItem.createStack("mushroom_pizza", 1));
                        entries.accept(GenshinFoodItem.createStack("almond_tofu", 1));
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
                        for (String weapId : com.genshincraft.weapon.WeaponRegistry.pullableByRarity(5)) {
                            var rolled = com.genshincraft.gacha.BannerRegistry.rollWeaponBanner(
                                    weapId, new java.util.Random(weapId.hashCode() * 7919L + 23L));
                            entries.accept(WeaponBannerItem.createStack(rolled));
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
