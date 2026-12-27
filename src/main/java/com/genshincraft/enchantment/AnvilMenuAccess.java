package com.genshincraft.enchantment;

/**
 * Mixin bridge on {@code AnvilMenu} exposing live repair mode, material surcharge / tool efficiency,
 * and Diluc forge-passive status synced via vanilla {@code DataSlot}s to {@code AnvilScreen}.
 */
public interface AnvilMenuAccess {
    int genshincraft$getRepairMode();

    int genshincraft$getRepairValue();

    boolean genshincraft$isDilucActive();
}
