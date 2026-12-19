package com.genshincraft.element;

import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Locale;

/**
 * The 7 Genshin Impact Elements plus Physical damage.
 */
public enum Element {
    PYRO("pyro", "Pyro", 0xFFEF6C3B, Formatting.RED, true),
    HYDRO("hydro", "Hydro", 0xFF33B5FF, Formatting.AQUA, true),
    CRYO("cryo", "Cryo", 0xFF9BE8FF, Formatting.WHITE, true),
    ELECTRO("electro", "Electro", 0xFFC074FF, Formatting.LIGHT_PURPLE, true),
    ANEMO("anemo", "Anemo", 0xFF64E2B7, Formatting.GREEN, false),
    GEO("geo", "Geo", 0xFFF3BA44, Formatting.GOLD, false),
    DENDRO("dendro", "Dendro", 0xFFA5DE45, Formatting.DARK_GREEN, true),
    PHYSICAL("physical", "Physical", 0xFFE6E6E6, Formatting.GRAY, false);

    private final String id;
    private final String displayName;
    private final int argbColor;
    private final Formatting formatting;
    private final boolean canPersistAsAura;

    Element(String id, String displayName, int argbColor, Formatting formatting, boolean canPersistAsAura) {
        this.id = id;
        this.displayName = displayName;
        this.argbColor = argbColor;
        this.formatting = formatting;
        this.canPersistAsAura = canPersistAsAura;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public int argbColor() {
        return argbColor;
    }

    public int rgbColor() {
        return argbColor & 0xFFFFFF;
    }

    public Formatting formatting() {
        return formatting;
    }

    /**
     * Anemo, Geo, and Physical do not persist as elemental auras on targets
     * (except Frozen/Quicken handled as special composite auras).
     */
    public boolean canPersistAsAura() {
        return canPersistAsAura;
    }

    public boolean isSwirlable() {
        return this == PYRO || this == HYDRO || this == CRYO || this == ELECTRO;
    }

    public boolean isCrystallizable() {
        return this == PYRO || this == HYDRO || this == CRYO || this == ELECTRO;
    }

    public Text styledName() {
        return Text.literal(displayName).styled(s -> s.withColor(rgbColor()));
    }

    public static Element fromId(String id) {
        if (id == null) return PHYSICAL;
        String norm = id.toLowerCase(Locale.ROOT);
        for (Element e : values()) {
            if (e.id.equals(norm)) return e;
        }
        return PHYSICAL;
    }

    public static Element[] sevenElements() {
        return new Element[]{PYRO, HYDRO, CRYO, ELECTRO, ANEMO, GEO, DENDRO};
    }
}
