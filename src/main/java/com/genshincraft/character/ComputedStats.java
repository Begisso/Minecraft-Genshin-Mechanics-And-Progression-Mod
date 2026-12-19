package com.genshincraft.character;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.element.Element;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

/**
 * Snapshot of a character's fully computed Minecraft-adapted stats, active set bonuses, and resonances.
 */
public record ComputedStats(
        double maxHp,
        double baseAtk,
        double totalAtk,
        double baseDef,
        double totalDef,
        double em,
        double er,               // 1.0 = 100%
        double critRate,         // 0.05 = 5%
        double critDmg,          // 0.50 = 50%
        double healingBonus,
        double allDmgBonus,
        double normalDmgBonus,
        double burstDmgBonus,
        EnumMap<Element, Double> elementDmgBonus,
        EnumSet<ArtifactSet> activeTwoPieceSets,
        EnumSet<ArtifactSet> activeFourPieceSets,
        List<String> activeResonances
) {
    public double dmgBonusFor(Element element, boolean isNormal, boolean isBurst) {
        double bonus = allDmgBonus + elementDmgBonus.getOrDefault(element, 0.0);
        if (isNormal) bonus += normalDmgBonus;
        if (isBurst) bonus += burstDmgBonus;
        return bonus;
    }

    public boolean hasFourPiece(ArtifactSet set) {
        return activeFourPieceSets.contains(set);
    }
}
