package com.genshincraft.artifact;

public enum ArtifactSlot {
    FLOWER(0, "Flower of Life"),
    PLUME(1, "Plume of Death"),
    SANDS(2, "Sands of Eon"),
    GOBLET(3, "Goblet of Eonothem"),
    CIRCLET(4, "Circlet of Logos");

    private final int index;
    private final String displayName;

    ArtifactSlot(int index, String displayName) {
        this.index = index;
        this.displayName = displayName;
    }

    public int index() {
        return index;
    }

    public String displayName() {
        return displayName;
    }

    public static ArtifactSlot byIndex(int idx) {
        for (ArtifactSlot s : values()) {
            if (s.index == idx) return s;
        }
        return FLOWER;
    }
}
