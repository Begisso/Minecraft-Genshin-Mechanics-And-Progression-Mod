package com.genshincraft.food;

import java.util.UUID;

/**
 * Duck interface implemented on AbstractFurnaceBlockEntity via FurnaceBlockEntityMixin
 * so the 4-slot Furnace/Smoker knows which player is cooking (for unlocked recipes & Character Specialty Dishes!).
 */
public interface FurnaceCookingAccess {
    UUID genshincraft$getLastCookerUuid();
    void genshincraft$setLastCookerUuid(UUID uuid);
}
