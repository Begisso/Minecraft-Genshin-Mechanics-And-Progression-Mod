package com.genshincraft.entity;

import com.genshincraft.element.Element;

/**
 * Mixin accessor on {@link net.minecraft.world.entity.monster.cubemob.AbstractCubeMob}
 * giving Slimes any of the 9 GenshinCraft elements (Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro, Photo, Abyss)
 * while dropping normal Slimeballs!
 */
public interface ElementalSlimeAccess {
    Element genshincraft$getSlimeElement();
    void genshincraft$setSlimeElement(Element element);
    boolean genshincraft$hasAssignedSlimeElement();
}
