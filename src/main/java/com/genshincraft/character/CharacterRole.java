package com.genshincraft.character;

/**
 * Standardized role archetypes used by the anti-powercreep balance framework.
 * Characters within the same role & rarity share a unified power budget regardless of release era.
 */
public enum CharacterRole {
    HYPERCARRY("On-Field Carry", 1.00),
    SUB_DPS("Off-Field Sub-DPS", 0.96),
    DRIVER("Elemental Driver", 0.95),
    SUPPORT_BUFFER("Team Buffer", 0.94),
    HEALER_SUPPORT("Healer / Support", 0.92),
    SHIELDER_SUPPORT("Shielder / Carry", 0.94);

    private final String label;
    private final double budgetWeight;

    CharacterRole(String label, double budgetWeight) {
        this.label = label;
        this.budgetWeight = budgetWeight;
    }

    public String label() {
        return label;
    }

    public double budgetWeight() {
        return budgetWeight;
    }
}
