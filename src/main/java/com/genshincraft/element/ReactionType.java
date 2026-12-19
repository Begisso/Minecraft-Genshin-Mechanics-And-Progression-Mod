package com.genshincraft.element;

/**
 * All authentic Genshin Impact elemental reactions.
 */
public enum ReactionType {
    // Amplifying
    VAPORIZE("Vaporize", Category.AMPLIFYING, 0xFFFFB25E, 0.0, Element.HYDRO),
    MELT("Melt", Category.AMPLIFYING, 0xFFFFC97A, 0.0, Element.PYRO),

    // Transformative
    OVERLOADED("Overloaded", Category.TRANSFORMATIVE, 0xFFFF6E7F, 2.0, Element.PYRO),
    SUPERCONDUCT("Superconduct", Category.TRANSFORMATIVE, 0xFFB9A8FF, 0.5, Element.CRYO),
    ELECTRO_CHARGED("Electro-Charged", Category.TRANSFORMATIVE, 0xFFD08CFF, 1.2, Element.ELECTRO),
    SWIRL("Swirl", Category.TRANSFORMATIVE, 0xFF7BF2C8, 0.6, Element.ANEMO),
    SHATTER("Shatter", Category.TRANSFORMATIVE, 0xFFEAF6FF, 1.5, Element.PHYSICAL),
    BLOOM("Bloom", Category.TRANSFORMATIVE, 0xFF9DF065, 2.0, Element.DENDRO),
    BURGEON("Burgeon", Category.TRANSFORMATIVE, 0xFFFF8F42, 3.0, Element.DENDRO),
    HYPERBLOOM("Hyperbloom", Category.TRANSFORMATIVE, 0xFFAEFF4A, 3.0, Element.DENDRO),
    BURNING("Burning", Category.TRANSFORMATIVE, 0xFFFF5722, 0.25, Element.PYRO),

    // Additive (Quicken family)
    QUICKEN("Quicken", Category.UTILITY, 0xFFB8F255, 0.0, Element.DENDRO),
    AGGRAVATE("Aggravate", Category.ADDITIVE, 0xFFD488FF, 1.15, Element.ELECTRO),
    SPREAD("Spread", Category.ADDITIVE, 0xFFA2F04D, 1.25, Element.DENDRO),

    // Utility / CC
    FROZEN("Frozen", Category.UTILITY, 0xFF8BE5FF, 0.0, Element.CRYO),
    CRYSTALLIZE("Crystallize", Category.UTILITY, 0xFFF7C95C, 0.0, Element.GEO);

    public enum Category {
        AMPLIFYING,
        TRANSFORMATIVE,
        ADDITIVE,
        UTILITY
    }

    private final String displayName;
    private final Category category;
    private final int argbColor;
    private final double reactionCoefficient;
    private final Element defaultDamageElement;

    ReactionType(String displayName, Category category, int argbColor, double reactionCoefficient, Element defaultDamageElement) {
        this.displayName = displayName;
        this.category = category;
        this.argbColor = argbColor;
        this.reactionCoefficient = reactionCoefficient;
        this.defaultDamageElement = defaultDamageElement;
    }

    public String displayName() {
        return displayName;
    }

    public Category category() {
        return category;
    }

    public int argbColor() {
        return argbColor;
    }

    public int rgbColor() {
        return argbColor & 0xFFFFFF;
    }

    public double reactionCoefficient() {
        return reactionCoefficient;
    }

    public Element defaultDamageElement() {
        return defaultDamageElement;
    }
}
