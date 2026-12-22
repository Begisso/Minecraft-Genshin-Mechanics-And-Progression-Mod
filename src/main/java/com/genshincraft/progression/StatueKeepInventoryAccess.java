package com.genshincraft.progression;

/**
 * Bridge interface implemented by {@code ServerPlayerMixin} so {@code PlayerMixin} (on death)
 * and {@code ServerPlayerMixin} (on respawn) share Statue of the Seven KeepInventory protection state cleanly.
 */
public interface StatueKeepInventoryAccess {
    boolean genshincraft$wasKeptInventoryByStatue();
    String genshincraft$getProtectingStatueName();
    void genshincraft$markKeptInventoryByStatue(String statueName);
}
