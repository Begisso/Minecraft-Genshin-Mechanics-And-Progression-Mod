package com.genshincraft.element;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The 7 Genshin Impact Elements plus Physical damage.
 */
public enum Element {
    PYRO("pyro", "Pyro", 0xFFEF6C3B, ChatFormatting.RED, true),
    HYDRO("hydro", "Hydro", 0xFF33B5FF, ChatFormatting.AQUA, true),
    CRYO("cryo", "Cryo", 0xFF9BE8FF, ChatFormatting.WHITE, true),
    ELECTRO("electro", "Electro", 0xFFC074FF, ChatFormatting.LIGHT_PURPLE, true),
    ANEMO("anemo", "Anemo", 0xFF64E2B7, ChatFormatting.GREEN, false),
    GEO("geo", "Geo", 0xFFF3BA44, ChatFormatting.GOLD, false),
    DENDRO("dendro", "Dendro", 0xFFA5DE45, ChatFormatting.DARK_GREEN, true),
    PHOTO("photo", "Photo", 0xFFFFF2A6, ChatFormatting.YELLOW, false),
    ABYSS("abyss", "Abyss", 0xFF8C52FF, ChatFormatting.DARK_PURPLE, true),
    PHYSICAL("physical", "Physical", 0xFFE6E6E6, ChatFormatting.GRAY, false);

    private final String id;
    private final String displayName;
    private final int argbColor;
    private final ChatFormatting formatting;
    private final boolean canPersistAsAura;

    Element(String id, String displayName, int argbColor, ChatFormatting formatting, boolean canPersistAsAura) {
        this.id = id;
        this.displayName = displayName;
        this.argbColor = argbColor;
        this.formatting = formatting;
        this.canPersistAsAura = canPersistAsAura;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public int argbColor() { return argbColor; }
    public int rgbColor() { return argbColor & 0xFFFFFF; }
    public ChatFormatting formatting() { return formatting; }
    public boolean canPersistAsAura() { return canPersistAsAura; }
    public boolean isSwirlable() { return this == PYRO || this == HYDRO || this == CRYO || this == ELECTRO || this == ABYSS; }
    public boolean isCrystallizable() { return this == PYRO || this == HYDRO || this == CRYO || this == ELECTRO || this == ABYSS; }

    public Component styledName() {
        return Component.literal(displayName).withStyle(s -> s.withColor(rgbColor()));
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

    public static Element[] nineElements() {
        return new Element[]{PYRO, HYDRO, CRYO, ELECTRO, ANEMO, GEO, DENDRO, PHOTO, ABYSS};
    }
}
