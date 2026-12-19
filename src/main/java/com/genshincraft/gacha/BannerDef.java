package com.genshincraft.gacha;

import java.util.List;

/**
 * Definition of an exploration-unlocked Wish Banner.
 */
public record BannerDef(
        String id,
        String displayName,
        String subtitle,
        BannerKind kind,
        int themeColor,
        List<String> featuredFiveStars,
        List<String> featuredFourStars,
        String explorationHint
) {
    public enum BannerKind {
        STANDARD,
        CHARACTER_EVENT,
        WEAPON_EVENT
    }
}
