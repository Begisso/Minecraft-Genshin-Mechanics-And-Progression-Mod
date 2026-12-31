package com.genshincraft.enchantment;

import com.genshincraft.element.Element;

/** Mixin bridge storing GenshinCraft Arrow enchantment metadata directly on fired AbstractArrows. */
public interface ElementalArrowAccess {
    Element genshincraft$getArrowElement();
    void genshincraft$setArrowElement(Element element);
    boolean genshincraft$markTargetHitHandled(int entityId);
    boolean genshincraft$isVolleyChild();
    void genshincraft$setVolleyChild(boolean child);
    boolean genshincraft$markExplosiveTriggered();
}
