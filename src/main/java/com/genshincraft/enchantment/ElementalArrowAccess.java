package com.genshincraft.enchantment;

import com.genshincraft.element.Element;

/** Mixin bridge storing a GenshinCraft Elemental Arrow enchantment element directly on fired AbstractArrows. */
public interface ElementalArrowAccess {
    Element genshincraft$getArrowElement();
    void genshincraft$setArrowElement(Element element);
    boolean genshincraft$markTargetHitHandled(int entityId);
}
