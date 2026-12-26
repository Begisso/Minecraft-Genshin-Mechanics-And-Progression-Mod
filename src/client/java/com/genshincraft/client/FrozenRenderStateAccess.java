package com.genshincraft.client;

public interface FrozenRenderStateAccess {
    boolean genshincraft$isFrozen();
    void genshincraft$setFrozen(boolean frozen);
    boolean genshincraft$isRooted();
    void genshincraft$setRooted(boolean rooted);
    int genshincraft$getStatusFlags();
    void genshincraft$setStatusFlags(int flags);
    int genshincraft$getSlimeTintRgb();
    void genshincraft$setSlimeTintRgb(int rgb);
    String genshincraft$getSlimeElementId();
    void genshincraft$setSlimeElementId(String elementId);
}
