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
    CRYSTALLIZE("Crystallize", Category.UTILITY, 0xFFF7C95C, 0.0, Element.GEO),

    // Custom GenshinCraft Reactions: Sandstorm (Anemo + Geo Crystals), Rimegrass (Cryo + Dendro), Root & Solidify (Geo + Dendro)
    SANDSTORM("Sandstorm", Category.TRANSFORMATIVE, 0xFFE8B84B, 1.35, Element.GEO),
    RIMEQUOD("Rimequod", Category.TRANSFORMATIVE, 0xFF74F2DC, 1.80, Element.DENDRO),
    RIMELINE("Rimeline", Category.TRANSFORMATIVE, 0xFF8BE5FF, 1.25, Element.CRYO),
    ROOT("Root", Category.TRANSFORMATIVE, 0xFF8C9E54, 0.125, Element.GEO),
    SOLIDIFY("Solidify", Category.UTILITY, 0xFFFFCC33, 0.0, Element.GEO),

    // Photo Element Reactions
    DISPERSION("Dispersion", Category.TRANSFORMATIVE, 0xFFFFF4B0, 0.60, Element.PHOTO),
    INFRARED("Infrared", Category.TRANSFORMATIVE, 0xFFFF5A36, 0.75, Element.PYRO),
    ULTRAVIOLET("Ultraviolet", Category.TRANSFORMATIVE, 0xFFBB55FF, 0.50, Element.ELECTRO),
    PHOTOSYNTHESIS("Photosynthesis", Category.TRANSFORMATIVE, 0xFFC8FF62, 0.25, Element.DENDRO),
    GROWTH("Growth", Category.UTILITY, 0xFFEAFF70, 0.0, Element.DENDRO),
    LUMINESCENCE("Luminescence", Category.UTILITY, 0xFF9BE6FF, 0.0, Element.CRYO),
    DIFFRACTION("Diffraction", Category.TRANSFORMATIVE, 0xFFFFF6C2, 1.00, Element.PHOTO),
    PURIFY("Purify", Category.UTILITY, 0xFFFFEE99, 0.0, Element.PHOTO),

    // Abyss Element Reactions
    CORRUPT("Corrupt", Category.TRANSFORMATIVE, 0xFF9A44FF, 0.25, Element.PYRO),
    ABSORB("Absorb", Category.TRANSFORMATIVE, 0xFFA45AFF, 2.00, Element.ELECTRO),
    WITHER("Wither", Category.TRANSFORMATIVE, 0xFF6B4890, 0.125, Element.ABYSS),
    DISRUPT("Disrupt", Category.UTILITY, 0xFF8CD6FF, 0.0, Element.CRYO),
    REPLICA("Replica", Category.UTILITY, 0xFF9C66FF, 0.0, Element.HYDRO);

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
