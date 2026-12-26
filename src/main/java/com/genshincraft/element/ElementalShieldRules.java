package com.genshincraft.element;

/**
 * Pure-Java Elemental Shield counter-shred rules (safe for JUnit tests without Minecraft bootstrap!).
 */
public final class ElementalShieldRules {
    private ElementalShieldRules() {}

    /**
     * Authentic Genshin elemental shield shred multiplier when attacking a shield-bearing mob:
     * - Counter elements shred 3.0x - 4.0x durability
     * - Same element (except Geo) is heavily resisted (0.2x)
     */
    public static double shieldBreakMultiplier(Element shieldEl, Element attackEl, boolean isBlunt) {
        if (shieldEl == null) return 1.0;
        if (attackEl == shieldEl && shieldEl != Element.GEO) return 0.20;
        return switch (shieldEl) {
            case DENDRO -> switch (attackEl) {
                case PYRO -> 4.0;
                case ELECTRO -> 2.0;
                default -> isBlunt ? 1.6 : 1.0;
            };
            case CRYO -> switch (attackEl) {
                case PYRO -> 4.0;
                case ELECTRO -> 2.5;
                case GEO -> 2.5;
                default -> isBlunt ? 2.5 : 1.0;
            };
            case PYRO -> switch (attackEl) {
                case HYDRO -> 4.0;
                case ELECTRO -> 2.5;
                case CRYO -> 2.0;
                default -> isBlunt ? 1.5 : 1.0;
            };
            case HYDRO -> switch (attackEl) {
                case DENDRO -> 4.0;
                case CRYO -> 3.0;
                case ELECTRO -> 2.2;
                default -> isBlunt ? 1.4 : 1.0;
            };
            case GEO -> {
                if (attackEl == Element.GEO || isBlunt) yield 4.0;
                if (attackEl == Element.PYRO || attackEl == Element.ELECTRO) yield 1.8;
                yield 0.9;
            }
            case ELECTRO -> switch (attackEl) {
                case PYRO, CRYO, DENDRO -> 3.5;
                default -> isBlunt ? 1.5 : 1.0;
            };
            case ANEMO -> switch (attackEl) {
                case PYRO, HYDRO, CRYO, ELECTRO, ABYSS -> 3.0;
                default -> isBlunt ? 1.5 : 1.0;
            };
            case PHOTO -> attackEl == Element.ABYSS ? 4.0 : (isBlunt ? 1.5 : 1.0);
            case ABYSS -> attackEl == Element.PHOTO ? 4.0 : (isBlunt ? 1.5 : 1.0);
            default -> 1.0;
        };
    }
}
