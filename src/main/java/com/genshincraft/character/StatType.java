package com.genshincraft.character;

import com.genshincraft.element.Element;

public enum StatType {
    HP_FLAT("HP", false),
    HP_PCT("HP%", true),
    ATK_FLAT("ATK", false),
    ATK_PCT("ATK%", true),
    DEF_FLAT("DEF", false),
    DEF_PCT("DEF%", true),
    EM("Elemental Mastery", false),
    ER_PCT("Energy Recharge%", true),
    CRIT_RATE("CRIT Rate%", true),
    CRIT_DMG("CRIT DMG%", true),
    HEALING_BONUS("Healing Bonus%", true),
    PYRO_DMG("Pyro DMG%", true),
    HYDRO_DMG("Hydro DMG%", true),
    CRYO_DMG("Cryo DMG%", true),
    ELECTRO_DMG("Electro DMG%", true),
    ANEMO_DMG("Anemo DMG%", true),
    GEO_DMG("Geo DMG%", true),
    DENDRO_DMG("Dendro DMG%", true),
    PHYSICAL_DMG("Physical DMG%", true);

    private final String label;
    private final boolean percentage;

    StatType(String label, boolean percentage) {
        this.label = label;
        this.percentage = percentage;
    }

    public String label() {
        return label;
    }

    public boolean isPercentage() {
        return percentage;
    }

    public String formatValue(double value) {
        if (percentage) {
            return String.format("%.1f%%", value * 100.0);
        }
        return String.format("%.1f", value);
    }

    public static StatType dmgBonusFor(Element element) {
        return switch (element) {
            case PYRO -> PYRO_DMG;
            case HYDRO -> HYDRO_DMG;
            case CRYO -> CRYO_DMG;
            case ELECTRO -> ELECTRO_DMG;
            case ANEMO -> ANEMO_DMG;
            case GEO -> GEO_DMG;
            case DENDRO -> DENDRO_DMG;
            case PHOTO, ABYSS, PHYSICAL -> PHYSICAL_DMG;
        };
    }
}
