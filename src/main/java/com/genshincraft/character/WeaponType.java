package com.genshincraft.character;

public enum WeaponType {
    SWORD("sword", "Sword", false, 3.8),
    CLAYMORE("claymore", "Claymore", true, 4.2),
    POLEARM("polearm", "Polearm", false, 4.5),
    BOW("bow", "Bow", false, 18.0),
    CATALYST("catalyst", "Catalyst", false, 12.0);

    private final String id;
    private final String displayName;
    private final boolean blunt;
    private final double attackReach;

    WeaponType(String id, String displayName, boolean blunt, double attackReach) {
        this.id = id;
        this.displayName = displayName;
        this.blunt = blunt;
        this.attackReach = attackReach;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** Claymores count as blunt attacks for Shatter on Frozen targets. */
    public boolean isBlunt() {
        return blunt;
    }

    public double attackReach() {
        return attackReach;
    }

    public boolean isRanged() {
        return this == BOW || this == CATALYST;
    }
}
