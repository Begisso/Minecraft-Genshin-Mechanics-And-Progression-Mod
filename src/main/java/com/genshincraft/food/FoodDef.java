package com.genshincraft.food;

import java.util.List;

/**
 * Definition for every Genshin Impact Dish (Base Dish or Character Specialty Dish).
 */
public record FoodDef(
        String id,
        String displayName,
        int rarity,
        Category category,
        boolean isSpecialty,
        String baseDishId,
        String specialtyCharId,
        boolean starterUnlocked,
        List<String> vanillaIngredients
) {
    public enum Category {
        HEAL("HP Recovery", 0xFF70F088),
        REVIVE("Revival", 0xFFFFE066),
        ATK_BUFF("ATK / CRIT Buff", 0xFFFF7850),
        DEF_BUFF("DEF / Shield Buff", 0xFF66CCFF),
        STAMINA_BUFF("Adventure / Speed", 0xFFB896FF);

        public final String label;
        public final int argbColor;

        Category(String label, int argbColor) {
            this.label = label;
            this.argbColor = argbColor;
        }
    }

    public int rarityRgb() {
        return switch (rarity) {
            case 5 -> 0xFFD740;
            case 4 -> 0xC074FF;
            case 3 -> 0x55BBFF;
            case 2 -> 0x66D878;
            default -> 0xD0D4DC;
        };
    }

    public int rarityArgb() {
        return rarityRgb() | 0xFF000000;
    }

    public int hungerNutrition() {
        int base = 3 + rarity * 2;
        return isSpecialty ? base + 2 : base;
    }

    public float saturationMod() {
        return 0.55f + rarity * 0.14f + (isSpecialty ? 0.18f : 0f);
    }

    public double healPercent() {
        double base = switch (rarity) {
            case 5 -> 0.42;
            case 4 -> 0.36;
            case 3 -> 0.30;
            case 2 -> 0.24;
            default -> 0.18;
        };
        return isSpecialty ? base * 1.30 : base;
    }

    public double atkBuffPct() {
        double base = switch (rarity) {
            case 5 -> 0.32;
            case 4 -> 0.25;
            case 3 -> 0.18;
            case 2 -> 0.13;
            default -> 0.08;
        };
        return isSpecialty ? base * 1.25 : base;
    }

    public double critRateBuff() {
        double base = switch (rarity) {
            case 5 -> 0.16;
            case 4 -> 0.12;
            case 3 -> 0.09;
            case 2 -> 0.06;
            default -> 0.04;
        };
        return isSpecialty ? base * 1.25 : base;
    }

    public double defBuffPct() {
        double base = switch (rarity) {
            case 5 -> 0.36;
            case 4 -> 0.28;
            case 3 -> 0.22;
            case 2 -> 0.16;
            default -> 0.10;
        };
        return isSpecialty ? base * 1.25 : base;
    }

    public String effectSummary() {
        return switch (category) {
            case HEAL -> String.format("Restores %.0f%% Max HP + Regeneration", healPercent() * 100);
            case REVIVE -> String.format("Revives a KO'd ally with %.0f%% HP (or heals)", healPercent() * 100);
            case ATK_BUFF -> String.format("+%.0f%% ATK & +%.0f%% CRIT Rate (5 min)", atkBuffPct() * 100, critRateBuff() * 100);
            case DEF_BUFF -> String.format("+%.0f%% DEF & Shield Strength (5 min)", defBuffPct() * 100);
            case STAMINA_BUFF -> "Speed II & Haste II for 5 min + heals HP";
        };
    }
}
