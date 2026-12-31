package com.genshincraft.enchantment;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Locale;

/**
 * Dynamic, level-scaled tooltip descriptions for ALL 55 GenshinCraft Custom Minecraft Enchantments
 * AND all 43 Vanilla Minecraft Enchantments — displayed right underneath each enchantment on
 * hovered gear, Enchanted Books, and Enchanting Table previews!
 */
public final class EnchantmentDescriptions {
    private EnchantmentDescriptions() {}

    /** Resolves a live level-scaled description for any Minecraft or GenshinCraft enchantment Holder, or "" if unknown. */
    public static String describe(Holder<Enchantment> holder, int level) {
        if (holder == null) return "";
        var optKey = holder.unwrapKey();
        if (optKey.isEmpty()) return "";
        Identifier id = optKey.get().identifier();
        return describe(id.getNamespace(), id.getPath(), level);
    }

    /** Formats a styled indented tooltip Component for {@code holder} at {@code level}, or null if no description exists. */
    public static Component formatTooltipLine(Holder<Enchantment> holder, int level) {
        String desc = describe(holder, level);
        if (desc.isEmpty()) return null;
        boolean isGenshin = holder.unwrapKey()
                .map(k -> GenshinCraftMod.MOD_ID.equals(k.identifier().getNamespace()))
                .orElse(false);
        return Component.literal("  ↳ " + desc)
                .withStyle(isGenshin ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY);
    }

    /** Pure testable description resolver by namespace, path, and enchantment level. */
    public static String describe(String namespace, String path, int level) {
        if (namespace == null || path == null || path.isEmpty()) return "";
        int lv = Math.max(1, level);
        String ns = namespace.toLowerCase(Locale.ROOT);
        String p = path.toLowerCase(Locale.ROOT);

        if (GenshinCraftMod.MOD_ID.equals(ns)) {
            return describeGenshinCraft(p, lv);
        }
        if ("minecraft".equals(ns)) {
            return describeVanilla(p, lv);
        }
        return "";
    }

    private static String describeGenshinCraft(String path, int lv) {
        // 1. 8 Elemental Melee Aspect Enchantments
        Element aspectEl = ElementalEnchantments.elementForEnchantmentPath(path, true);
        if (aspectEl != null) {
            int bonusPct = 15 * lv;
            String gaugeTxt = lv >= 2 ? "2U strong" : "1U";
            String extra = aspectEl == Element.CRYO ? " & freezes water" : "";
            return "Applies " + gaugeTxt + " " + aspectEl.displayName() + " aura (+" + bonusPct + "% DMG" + extra + ") on melee hits";
        }

        // 2. 8 Elemental Bow Arrow Enchantments
        Element arrowEl = ElementalEnchantments.elementForEnchantmentPath(path, false);
        if (arrowEl != null) {
            int bonusPct = 15 * lv;
            String extra = arrowEl == Element.CRYO ? " & freezes water along flight" : "";
            return "Arrows apply " + arrowEl.displayName() + " aura (+" + bonusPct + "% DMG" + extra + ") & trigger reactions";
        }

        // 3. 9 Elemental Armor Thorns Enchantments
        Element thornsEl = ElementalEnchantments.elementForThornsPath(path);
        if (thornsEl != null) {
            int chancePct = (int) Math.round(ElementalEnchantments.thornsProcChance(lv) * 100.0);
            float dmg = ElementalEnchantments.thornsBaseDamage(lv);
            return String.format(Locale.ROOT, "%d%% chance on hit to counter with %.1f %s DMG & %s aura",
                    chancePct, dmg, thornsEl.displayName(), thornsEl.displayName());
        }

        // 4. 30 Brand-New Custom Minecraft Enchantments
        return switch (path) {
            case "vampiric_strike" -> String.format(Locale.ROOT,
                    "Heals %.2f HP on direct melee hits (1.5s CD)", 0.5 + 0.35 * lv);
            case "executioner" -> "+" + (12 * lv) + "% melee DMG vs targets below 50% HP";
            case "armor_piercing" -> "+" + (8 * lv) + "% bonus armor-ignoring melee DMG on hit";
            case "boss_slayer" -> "+" + (15 * lv) + "% DMG vs Bosses, Local Legends & Domain Elites";
            case "thunder_caller" -> String.format(Locale.ROOT,
                    "%d%% chance on melee hit (4s CD) to strike lightning (+%.1f Electro DMG)",
                    Math.min(85, 10 * lv), 2.0 + 1.2 * lv);
            case "frostbite_edge" -> "Inflicts Slowness & Freezing for " + (2 + lv) + "s on melee hit";
            case "venomous_blade" -> "Inflicts Poison " + GenshinWeaponEnchantment.toRoman(Math.min(4, lv))
                    + " for " + (3 + lv) + "s on melee hit";
            case "reaper_harvest" -> "Kills heal " + (2 + lv) + " HP & restore " + (2 + lv) + " Genshin Energy";
            case "sniper" -> "+" + Math.min(120, 12 * lv) + "% arrow speed & up to +" + (10 * lv) + "% long-range DMG";
            case "volley" -> "Fires +" + Math.min(6, lv) + " extra spread arrow" + (lv == 1 ? "" : "s") + " per shot";
            case "homing_shot" -> "Arrows curve toward nearby hostile mobs within " + Math.min(36, 14 + 4 * lv) + " blocks";
            case "explosive_arrow" -> String.format(Locale.ROOT,
                    "Block-safe %.1f AoE blast DMG on impact (%.1fm radius)",
                    2.5 + 1.5 * lv, Math.min(6.5, 2.8 + 0.45 * lv));
            case "vein_miner" -> "Mines up to " + GenshinCustomEnchantments.veinMinerBlockLimit(lv)
                    + " connected matching ore blocks at once";
            case "auto_smelt" -> "Automatically smelts mined ores, stone & sand into ingots, stone & glass";
            case "telekinesis" -> "Teleports mined block drops & slain mob loot straight into your inventory";
            case "experience_surge" -> "+" + (25 * lv) + "% bonus XP from mining ores & slaying mobs";
            case "timber_feller" -> "Fells up to " + GenshinCustomEnchantments.timberFellerBlockLimit(lv)
                    + " connected tree logs in one chop";
            case "vitality" -> "+" + (2 * lv) + " Max HP (" + lv + " Heart" + (lv == 1 ? "" : "s") + ") while worn";
            case "swift_stride" -> "+" + Math.min(150, 7 * lv) + "% movement speed while worn on boots";
            case "spring_step" -> "Grants Jump Boost " + GenshinWeaponEnchantment.toRoman(Math.min(5, lv))
                    + " & -" + Math.min(90, 15 * lv) + "% fall DMG";
            case "aegis_ward" -> String.format(Locale.ROOT,
                    "+%d%% Genshin Shield Strength & refreshes %.1f HP shield out of combat",
                    8 * lv, 3.0 + 1.5 * lv);
            case "leyline_attunement" -> String.format(Locale.ROOT,
                    "Generates +%.1f Genshin Energy/s for active character (+%.1f/s off-field)",
                    0.4 * lv, 0.2 * lv);
            case "night_owl" -> "Grants permanent Night Vision while worn on helmet";
            case "saturation_blessing" -> "Restores hunger & saturation automatically every "
                    + Math.max(3, 14 - 2 * lv) + "s";
            case "shield_bash" -> String.format(Locale.ROOT,
                    "Blocking slams attackers back, slows them & deals %.1f DMG", 3.0 + 1.5 * lv);
            case "sky_soarer" -> "+" + (8 * lv) + "% Elytra glide speed & -" + Math.min(90, 10 * lv) + "% Elytra wear";
            case "wind_step" -> "+" + Math.min(120, 6 * lv) + "% sprint/sneak speed & -"
                    + Math.min(65, 6 * lv) + "% sprint hunger drain";
            case "titan_poise" -> "+" + Math.min(100, 25 * lv) + "% Knockback RES & -"
                    + Math.min(60, 10 * lv) + "% DMG taken while sneaking";
            case "abyss_angler" -> "Fishing grants +" + lv + " Gold Nugget" + (lv == 1 ? "" : "s")
                    + ", +" + (4 * lv) + " XP & " + Math.min(85, 6 * lv) + "% bonus Gem/Ore chance";
            case "meteor_slam" -> String.format(Locale.ROOT,
                    "+%d%% airborne/Mace smash DMG & %.1f Geo AoE tremor on impact",
                    15 * lv, 4.0 + 2.0 * lv);
            default -> "";
        };
    }

    private static String describeVanilla(String path, int lv) {
        return switch (path) {
            case "sharpness" -> String.format(Locale.ROOT, "+%.1f bonus melee damage", 0.5 * lv + 0.5);
            case "smite" -> String.format(Locale.ROOT, "+%.1f bonus damage vs Undead mobs", 2.5 * lv);
            case "bane_of_arthropods" -> String.format(Locale.ROOT, "+%.1f bonus damage & Slowness vs Arthropods", 2.5 * lv);
            case "knockback" -> "Increases melee knockback distance (Lv." + lv + ")";
            case "fire_aspect" -> "Ignites targets for " + (4 * lv) + "s & applies Pyro aura on melee hit";
            case "looting" -> "Increases mob loot drops & rare drop chance (Lv." + lv + ")";
            case "sweeping_edge" -> "Boosts sword sweeping AoE damage (Lv." + lv + ")";
            case "unbreaking" -> "Reduces item durability loss chance (Lv." + lv + ")";
            case "mending" -> "Repairs item durability using collected Experience orbs";
            case "protection" -> "Reduces all incoming damage & reinforces shields (Lv." + lv + ")";
            case "fire_protection" -> "Reduces Fire/Lava damage & burn duration (Lv." + lv + ")";
            case "blast_protection" -> "Reduces Explosion damage & blast knockback (Lv." + lv + ")";
            case "projectile_protection" -> "Reduces Arrow & Projectile damage (Lv." + lv + ")";
            case "feather_falling" -> "Greatly reduces Fall & Ender Pearl damage (Lv." + lv + ")";
            case "respiration" -> "Extends underwater breathing time by +" + (15 * lv) + "s";
            case "aqua_affinity" -> "Removes underwater mining speed penalty";
            case "thorns" -> "Chance to reflect melee damage back at attackers (Lv." + lv + ")";
            case "depth_strider" -> "Increases underwater movement speed (Lv." + lv + ")";
            case "frost_walker" -> "Freezes water into Frosted Ice beneath your feet (Lv." + lv + ")";
            case "soul_speed" -> "Increases movement speed on Soul Sand & Soul Soil (Lv." + lv + ")";
            case "swift_sneak" -> "Increases movement speed while sneaking (Lv." + lv + ")";
            case "efficiency" -> "Greatly increases block mining speed (Lv." + lv + ")";
            case "silk_touch" -> "Mined blocks drop themselves intact instead of raw drops";
            case "fortune" -> "Multiplies ore & crop harvest drops (Lv." + lv + ")";
            case "power" -> "Increases Bow arrow damage by +" + (25 * (lv + 1)) + "%";
            case "punch" -> "Increases Bow arrow knockback (Lv." + lv + ")";
            case "flame" -> "Fires flaming Pyro arrows that ignite targets & trigger reactions";
            case "infinity" -> "Shooting normal arrows consumes no ammunition";
            case "quick_charge" -> "Speeds up Crossbow reload time (Lv." + lv + ")";
            case "multishot" -> "Fires 3 spread projectiles from a Crossbow for 1 ammo";
            case "piercing" -> "Crossbow arrows pierce through " + (lv + 1) + " targets & shields";
            case "loyalty" -> "Thrown Trident automatically returns to your hand (Lv." + lv + ")";
            case "impaling" -> String.format(Locale.ROOT, "+%.1f bonus Trident damage vs aquatic targets", 2.5 * lv);
            case "riptide" -> "Launches you forward with your Trident in water or rain (Lv." + lv + ")";
            case "channeling" -> "Thrown Trident summons lightning during thunderstorms";
            case "luck_of_the_sea" -> "Increases treasure fishing odds (Lv." + lv + ")";
            case "lure" -> "Reduces waiting time before a fish bites (Lv." + lv + ")";
            case "density" -> String.format(Locale.ROOT, "+%.1f extra Mace damage per block fallen", 0.5 * lv);
            case "breach" -> "Mace ignores " + Math.min(100, 15 * lv) + "% of target armor protection";
            case "wind_burst" -> "Mace smash attacks launch you upward with a wind burst (Lv." + lv + ")";
            case "lunge" -> "Grants forward dash strike momentum on Spear attacks (Lv." + lv + ")";
            case "binding_curse" -> "Curse: equipped armor cannot be removed until broken or death";
            case "vanishing_curse" -> "Curse: item disappears on death instead of dropping";
            default -> "";
        };
    }
}
