package com.genshincraft.progression;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;

/**
 * Pure-JVM rules for:
 * 1) Collecting the 7 Elemental Oculi to unlock Traveler elements (20 Oculi) and
 *    Constellations C1..C6 (40, 60, 80, 100, 120, 140 Oculi).
 * 2) Global Statue of the Seven Mastery scaling across ALL obtained Traveler elements
 *    and ALL their constellations (stored healing pool, teleport range, middle-level
 *    Nether/End cross-dimension teleport, and max-level universal modded-dimension deploy & teleport!).
 */
public final class TravelerOculiProgression {
    /** Exact Oculi count milestones: Unlock (C0)=20, C1=40, C2=60, C3=80, C4=100, C5=120, C6=140. */
    public static final int[] OCULI_MILESTONES = {20, 40, 60, 80, 100, 120, 140};
    public static final int UNLOCK_OCULI_COST = 20;
    public static final int MAX_OCULI_PER_ELEMENT = 140;

    /** Maximum possible mastery points across all 7 Travelers (7 elements × (1 unlock + 6 constellations) = 49). */
    public static final int MAX_MASTERY_POINTS = 49;
    /** Statue Resonance Level thresholds (Lv.1..10): Lv.5 = Middle (Nether/End cross-dim), Lv.10 = Max (All/Modded dims!). */
    public static final int[] STATUE_LEVEL_POINTS = {1, 4, 8, 13, 18, 24, 30, 36, 42, 47};
    public static final int MIDDLE_CROSS_DIM_LEVEL = 5;
    public static final int MAX_ALL_DIM_LEVEL = 10;

    public static final String DIM_OVERWORLD = "minecraft:overworld";
    public static final String DIM_NETHER = "minecraft:the_nether";
    public static final String DIM_END = "minecraft:the_end";

    private TravelerOculiProgression() {}

    public static String travelerIdFor(Element el) {
        if (el == null || el == Element.PHYSICAL) return "traveler_anemo";
        return "traveler_" + el.id();
    }

    public static String oculusName(Element el) {
        if (el == null) return "Oculus";
        return switch (el) {
            case ANEMO -> "Anemoculus";
            case GEO -> "Geoculus";
            case ELECTRO -> "Electroculus";
            case DENDRO -> "Dendroculus";
            case HYDRO -> "Hydroculus";
            case PYRO -> "Pyroculus";
            case CRYO -> "Cryoculus";
            case PHOTO -> "Photoculus";
            case ABYSS -> "Abyssoculus";
            case PHYSICAL -> "Oculus";
        };
    }

    /** Constellation threshold: c=0 (unlock) -> 20, c=1 -> 40, ..., c=6 -> 140. */
    public static int oculiRequiredForConstellation(int targetConstellation) {
        int idx = Math.max(0, Math.min(6, targetConstellation));
        return OCULI_MILESTONES[idx];
    }

    /** Highest constellation earned from {@code oculiCount} (-1 if < 20, 0 if 20..39, 1 if 40..59, ..., 6 if >= 140). */
    public static int earnedConstellationFromOculi(int oculiCount) {
        int earned = -1;
        for (int c = 0; c < OCULI_MILESTONES.length; c++) {
            if (oculiCount >= OCULI_MILESTONES[c]) {
                earned = c;
            }
        }
        return earned;
    }

    /** Next Oculi milestone target for display, or -1 if already at C6 (>= 140). */
    public static int nextOculiMilestone(int oculiCount, boolean alreadyUnlocked) {
        int startIdx = alreadyUnlocked ? 1 : 0;
        for (int i = startIdx; i < OCULI_MILESTONES.length; i++) {
            if (oculiCount < OCULI_MILESTONES[i]) {
                return OCULI_MILESTONES[i];
            }
        }
        return -1;
    }

    /**
     * Counts EVERY obtained Traveler element (+1 each) AND EVERY unlocked Traveler constellation (+1 each)
     * regardless of element (1..49 points total!).
     */
    public static int computeTravelerMasteryPoints(PlayerGenshinData data) {
        if (data == null) return 1;
        int pts = 0;
        for (Element el : Element.sevenElements()) {
            CharacterInstance ci = data.roster.get(travelerIdFor(el));
            if (ci != null) {
                pts += 1 + Math.max(0, Math.min(6, ci.constellation));
            }
        }
        return Math.max(1, Math.min(MAX_MASTERY_POINTS, pts));
    }

    /** Maps global Traveler Mastery points (1..49) into Statue Resonance Level 1..10. */
    public static int statueLevel(int masteryPoints) {
        int lvl = 1;
        for (int i = 0; i < STATUE_LEVEL_POINTS.length; i++) {
            if (masteryPoints >= STATUE_LEVEL_POINTS[i]) {
                lvl = i + 1;
            }
        }
        return lvl;
    }

    /** Stored healing capacity of Statue of the Seven — scales up with EVERY Traveler element & constellation! */
    public static float statueMaxStoredHeal(int masteryPoints) {
        int pts = Math.max(1, masteryPoints);
        return 60.0f + pts * 28.0f; // Lv.1 (1 pt)=88 HP -> Lv.5 (18 pts)=564 HP -> Lv.10 (49 pts)=1432 HP
    }

    /** Passive stored healing regeneration per second (refills ~1.5% of max pool every second). */
    public static float statueHealRegenPerTick(int masteryPoints) {
        return (statueMaxStoredHeal(masteryPoints) * 0.015f) / 20.0f;
    }

    /** Maximum same-dimension teleport distance in blocks (unlimited at Max Level 10!). */
    public static double statueTeleportMaxDistance(int masteryPoints) {
        int pts = Math.max(1, masteryPoints);
        if (statueLevel(pts) >= MAX_ALL_DIM_LEVEL) {
            return Double.POSITIVE_INFINITY;
        }
        return 400.0 + pts * 320.0 + (pts * pts) * 35.0;
    }

    public static boolean isVanillaDimension(String dimId) {
        return DIM_OVERWORLD.equals(dimId) || DIM_NETHER.equals(dimId) || DIM_END.equals(dimId);
    }

    /**
     * Checks whether a player with {@code masteryPoints} can deploy a Statue of the Seven in {@code dimId}:
     * - Overworld: ALWAYS allowed (Lv.1+).
     * - Nether, End, and ANY modded dimension: unlocked at MAX Statue Level (Lv.10)!
     */
    public static boolean canDeployStatueInDimension(int masteryPoints, String dimId) {
        if (DIM_OVERWORLD.equals(dimId)) return true;
        return statueLevel(masteryPoints) >= MAX_ALL_DIM_LEVEL;
    }

    /**
     * Checks whether a player with {@code masteryPoints} can teleport from {@code fromDim} to {@code toDim}:
     * - Same dimension: always allowed (distance checked separately).
     * - Cross-dimension between Overworld / Nether / End: unlocked at MIDDLE Level (Lv.5+, 18+ mastery points).
     * - Cross-dimension FROM or TO ANY dimension (including modded dimensions!): unlocked at MAX Level (Lv.10, 47+ mastery points).
     */
    public static boolean canTeleportCrossDimension(int masteryPoints, String fromDim, String toDim) {
        if (fromDim != null && fromDim.equals(toDim)) return true;
        int lvl = statueLevel(masteryPoints);
        if (lvl >= MAX_ALL_DIM_LEVEL) return true;
        if (lvl >= MIDDLE_CROSS_DIM_LEVEL) {
            return isVanillaDimension(fromDim) && isVanillaDimension(toDim);
        }
        return false;
    }

    public record TeleportValidation(boolean allowed, String reason) {}

    public static TeleportValidation validateTeleport(int masteryPoints, boolean inCombat,
                                                      String fromDim, double fromX, double fromY, double fromZ,
                                                      String toDim, double toX, double toY, double toZ) {
        if (inCombat) {
            return new TeleportValidation(false, "Cannot teleport during combat!");
        }
        if (!canTeleportCrossDimension(masteryPoints, fromDim, toDim)) {
            if (!isVanillaDimension(fromDim) || !isVanillaDimension(toDim)) {
                return new TeleportValidation(false,
                        "Requires Max Statue Resonance Lv." + MAX_ALL_DIM_LEVEL + " (47+ Traveler Mastery) for modded dimensions!");
            }
            return new TeleportValidation(false,
                    "Requires Statue Resonance Lv." + MIDDLE_CROSS_DIM_LEVEL + " (18+ Traveler Mastery) for Nether/End cross-dim teleport!");
        }
        if (fromDim != null && fromDim.equals(toDim)) {
            double maxDist = statueTeleportMaxDistance(masteryPoints);
            double dist = Math.sqrt(Math.pow(toX - fromX, 2) + Math.pow(toY - fromY, 2) + Math.pow(toZ - fromZ, 2));
            if (dist > maxDist) {
                return new TeleportValidation(false,
                        String.format("Out of range (%.0fm > %.0fm max — unlock more Traveler elements/constellations!)", dist, maxDist));
            }
        }
        return new TeleportValidation(true, "OK");
    }

    /**
     * Returns the closest deployed Statue of the Seven whose allowed teleport zone covers the player's
     * current position & dimension (ignoring combat lock so dying during combat inside a Statue's
     * teleport zone still grants KeepInventory protection!), or {@code null} if outside all Statue zones.
     */
    public static com.genshincraft.data.GenshinWorldData.StatueRecord findProtectingStatue(
            int masteryPoints, com.genshincraft.data.GenshinWorldData worldData,
            String playerDim, double px, double py, double pz) {
        if (worldData == null || worldData.getStatues().isEmpty()) return null;
        com.genshincraft.data.GenshinWorldData.StatueRecord best = null;
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (com.genshincraft.data.GenshinWorldData.StatueRecord s : worldData.getStatues()) {
            TeleportValidation v = validateTeleport(masteryPoints, false,
                    playerDim, px, py, pz,
                    s.dimensionId(), s.x() + 0.5, s.y() + 1.0, s.z() + 0.5);
            if (!v.allowed()) continue;
            if (playerDim != null && playerDim.equals(s.dimensionId())) {
                double dx = (s.x() + 0.5) - px;
                double dy = (s.y() + 1.0) - py;
                double dz = (s.z() + 0.5) - pz;
                double dSq = dx * dx + dy * dy + dz * dz;
                if (best == null || dSq < bestDistSq) {
                    best = s;
                    bestDistSq = dSq;
                }
            } else if (best == null) {
                // Cross-dimension Statue protection (unlocked at Middle Lv.5+ for Nether/End, Max Lv.10 for all dims!)
                best = s;
            }
        }
        return best;
    }
}
