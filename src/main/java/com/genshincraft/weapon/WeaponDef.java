package com.genshincraft.weapon;

import com.genshincraft.character.StatType;
import com.genshincraft.character.WeaponType;

/**
 * Immutable definition of a Genshin weapon adapted to Minecraft stat scaling.
 */
public record WeaponDef(
        String id,
        String displayName,
        int rarity,              // 3, 4, or 5
        WeaponType weaponType,
        double baseAtkLv1,
        double baseAtkLv90,
        StatType secondaryStat,
        double secondaryLv1,
        double secondaryLv90,
        String passiveName,
        String passiveDesc,
        StatType passiveStat,    // Primary stat buff granted by passive (scaled R1..R5)
        double passiveR1,
        double passiveR5,
        boolean craftableWithBillet
) {
    public double baseAtkAt(int level, int ascension) {
        int lv = Math.max(1, Math.min(90, level));
        int asc = Math.max(0, Math.min(6, ascension));
        double t = (lv - 1) / 89.0;
        double progress = 0.55 * t + 0.45 * t * t;
        double lv1Scaled = baseAtkLv1 * 0.45;
        return lv1Scaled + (baseAtkLv90 - lv1Scaled) * (0.82 * progress + 0.18 * (asc / 6.0));
    }

    public double secondaryAt(int level) {
        int lv = Math.max(1, Math.min(90, level));
        double t = (lv - 1) / 89.0;
        return secondaryLv1 + (secondaryLv90 - secondaryLv1) * t;
    }

    public double passiveValueAt(int refinement) {
        int r = Math.max(1, Math.min(5, refinement));
        return passiveR1 + (passiveR5 - passiveR1) * ((r - 1) / 4.0);
    }
}
