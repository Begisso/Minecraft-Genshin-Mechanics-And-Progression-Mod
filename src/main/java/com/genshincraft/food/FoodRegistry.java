package com.genshincraft.food;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

/**
 * Central registry & shapeless 4-slot Furnace recipe matcher for all 239 Genshin Dishes
 * (120 Base Dishes + 119 Character Specialty Dishes) using vanilla Minecraft ingredients!
 */
public final class FoodRegistry {
    private static final Map<String, FoodDef> BY_ID = new LinkedHashMap<>();
    private static final List<FoodDef> BASE_DISHES = new ArrayList<>();
    private static final Map<String, FoodDef> BY_RECIPE_SIGNATURE = new HashMap<>();
    private static final Map<String, FoodDef> SPECIALTY_BY_BASE_AND_CHAR = new HashMap<>();
    private static final Map<String, List<FoodDef>> SPECIALTIES_BY_BASE = new HashMap<>();
    private static final Set<String> STARTER_RECIPES = new LinkedHashSet<>();

    static {
        FoodCatalog.registerAll(FoodRegistry::register);
    }

    private FoodRegistry() {}

    private static void register(FoodDef def) {
        BY_ID.put(def.id(), def);
        if (!def.isSpecialty()) {
            BASE_DISHES.add(def);
            if (!def.vanillaIngredients().isEmpty()) {
                List<String> sorted = new ArrayList<>(def.vanillaIngredients());
                Collections.sort(sorted);
                BY_RECIPE_SIGNATURE.put(String.join("+", sorted), def);
            }
            if (def.starterUnlocked()) {
                STARTER_RECIPES.add(def.id());
            }
        } else {
            SPECIALTY_BY_BASE_AND_CHAR.put(def.baseDishId() + "|" + def.specialtyCharId(), def);
            SPECIALTIES_BY_BASE.computeIfAbsent(def.baseDishId(), k -> new ArrayList<>()).add(def);
        }
    }

    public static FoodDef get(String id) {
        if (id == null) return null;
        return BY_ID.get(id);
    }

    public static boolean exists(String id) {
        return id != null && BY_ID.containsKey(id);
    }

    public static Collection<FoodDef> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    public static List<FoodDef> allBaseDishes() {
        return Collections.unmodifiableList(BASE_DISHES);
    }

    public static Set<String> starterRecipeIds() {
        return Collections.unmodifiableSet(STARTER_RECIPES);
    }

    public static int baseCount() {
        return BASE_DISHES.size();
    }

    public static int totalCount() {
        return BY_ID.size();
    }

    /** Returns the Character Specialty Dish for (baseDishId, activeCharId), or null if none. */
    public static FoodDef specialtyFor(String baseDishId, String activeCharId) {
        if (baseDishId == null || activeCharId == null) return null;
        return SPECIALTY_BY_BASE_AND_CHAR.get(baseDishId + "|" + activeCharId);
    }

    public static List<FoodDef> specialtiesForBase(String baseDishId) {
        return SPECIALTIES_BY_BASE.getOrDefault(baseDishId, List.of());
    }

    /**
     * Picks a random base dish recipe NOT in {@code learned} (and optionally not in {@code exclude}),
     * returning null when the player has learned EVERY recipe in the game!
     */
    public static FoodDef pickRandomUnlearned(Set<String> learned, Set<String> exclude, int minRarity, int maxRarity, Random rng) {
        List<FoodDef> pool = new ArrayList<>();
        for (FoodDef d : BASE_DISHES) {
            if (learned != null && learned.contains(d.id())) continue;
            if (exclude != null && exclude.contains(d.id())) continue;
            if (d.rarity() >= minRarity && d.rarity() <= maxRarity) pool.add(d);
        }
        if (pool.isEmpty()) {
            // Fallback across all rarities if that rarity band is already 100% learned!
            for (FoodDef d : BASE_DISHES) {
                if (learned != null && learned.contains(d.id())) continue;
                if (exclude != null && exclude.contains(d.id())) continue;
                pool.add(d);
            }
        }
        if (pool.isEmpty()) return null;
        return pool.get(rng.nextInt(pool.size()));
    }

    public static FoodDef pickRandomUnlearned(Set<String> learned, Random rng) {
        return pickRandomUnlearned(learned, null, 1, 5, rng);
    }

    /** Matches a collection of ingredient keys (pure Java, order-independent, 2-4 ingredients). */
    public static FoodDef matchIngredientKeys(List<String> keys) {
        if (keys == null || keys.size() < 2 || keys.size() > 4) return null;
        List<String> sorted = new ArrayList<>(keys);
        Collections.sort(sorted);
        return BY_RECIPE_SIGNATURE.get(String.join("+", sorted));
    }

    /** Matches the 4 Furnace ingredient slots (indices 0, 3, 4, 5) against all 120 Genshin Base Recipes! */
    public static FoodDef matchFurnaceSlots(ItemStack s0, ItemStack s3, ItemStack s4, ItemStack s5) {
        List<String> keys = new ArrayList<>(4);
        for (ItemStack st : new ItemStack[]{s0, s3, s4, s5}) {
            if (st == null || st.isEmpty()) continue;
            String k = ingredientKeyOf(st.getItem());
            if (k == null) return null; // Non-culinary item -> not a Genshin recipe!
            keys.add(k);
        }
        return matchIngredientKeys(keys);
    }

    public static boolean isCulinaryIngredient(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ingredientKeyOf(stack.getItem()) != null;
    }

    public static Item itemForIngredientKey(String key) {
        if (key == null) return Items.WHEAT;
        return switch (key) {
            case "beef" -> Items.BEEF;
            case "porkchop" -> Items.PORKCHOP;
            case "mutton" -> Items.MUTTON;
            case "chicken" -> Items.CHICKEN;
            case "rabbit" -> Items.RABBIT;
            case "cod" -> Items.COD;
            case "salmon" -> Items.SALMON;
            case "tropical_fish" -> Items.TROPICAL_FISH;
            case "egg" -> Items.EGG;
            case "wheat" -> Items.WHEAT;
            case "sugar" -> Items.SUGAR;
            case "honey_bottle" -> Items.HONEY_BOTTLE;
            case "milk_bucket" -> Items.MILK_BUCKET;
            case "apple" -> Items.APPLE;
            case "carrot" -> Items.CARROT;
            case "potato" -> Items.POTATO;
            case "beetroot" -> Items.BEETROOT;
            case "pumpkin" -> Items.PUMPKIN;
            case "melon_slice" -> Items.MELON_SLICE;
            case "sweet_berries" -> Items.SWEET_BERRIES;
            case "glow_berries" -> Items.GLOW_BERRIES;
            case "brown_mushroom" -> Items.BROWN_MUSHROOM;
            case "red_mushroom" -> Items.RED_MUSHROOM;
            case "dried_kelp" -> Items.DRIED_KELP;
            case "cocoa_beans" -> Items.COCOA_BEANS;
            case "bowl" -> Items.BOWL;
            case "bread" -> Items.BREAD;
            case "gold_nugget" -> Items.GOLD_NUGGET;
            case "golden_apple" -> Items.GOLDEN_APPLE;
            default -> Items.WHEAT;
        };
    }

    public static String ingredientKeyOf(Item item) {
        if (item == Items.BEEF) return "beef";
        if (item == Items.PORKCHOP) return "porkchop";
        if (item == Items.MUTTON) return "mutton";
        if (item == Items.CHICKEN) return "chicken";
        if (item == Items.RABBIT) return "rabbit";
        if (item == Items.COD) return "cod";
        if (item == Items.SALMON) return "salmon";
        if (item == Items.TROPICAL_FISH) return "tropical_fish";
        if (item == Items.EGG) return "egg";
        if (item == Items.WHEAT) return "wheat";
        if (item == Items.SUGAR) return "sugar";
        if (item == Items.HONEY_BOTTLE) return "honey_bottle";
        if (item == Items.MILK_BUCKET) return "milk_bucket";
        if (item == Items.APPLE) return "apple";
        if (item == Items.CARROT) return "carrot";
        if (item == Items.POTATO) return "potato";
        if (item == Items.BEETROOT) return "beetroot";
        if (item == Items.PUMPKIN) return "pumpkin";
        if (item == Items.MELON_SLICE) return "melon_slice";
        if (item == Items.SWEET_BERRIES) return "sweet_berries";
        if (item == Items.GLOW_BERRIES) return "glow_berries";
        if (item == Items.BROWN_MUSHROOM) return "brown_mushroom";
        if (item == Items.RED_MUSHROOM) return "red_mushroom";
        if (item == Items.DRIED_KELP) return "dried_kelp";
        if (item == Items.COCOA_BEANS) return "cocoa_beans";
        if (item == Items.BOWL) return "bowl";
        if (item == Items.BREAD) return "bread";
        if (item == Items.GOLD_NUGGET) return "gold_nugget";
        if (item == Items.GOLDEN_APPLE) return "golden_apple";
        return null;
    }

    public static String ingredientDisplayName(String key) {
        if (key == null) return "";
        String[] parts = key.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!sb.isEmpty()) sb.append(' ');
            if (!p.isEmpty()) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
