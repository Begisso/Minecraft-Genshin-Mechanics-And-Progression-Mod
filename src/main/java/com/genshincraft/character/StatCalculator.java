package com.genshincraft.character;

import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.element.Element;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Computes Minecraft-scaled character stats and Genshin damage formulas
 * with full Artifact set bonuses, Weapon stats, A1/A4 Ascension Passives,
 * Constellations, and 4-slot Party Elemental Resonances.
 */
public final class StatCalculator {
    private StatCalculator() {}

    public record ActiveTeamBuffs(
            double bonusAtkPct,
            double bonusFlatAtk,
            double bonusEm,
            double bonusAllDmg,
            double bonusCritRate,
            double bonusDefPct,
            double bonusHealing
    ) {
        public static final ActiveTeamBuffs NONE = new ActiveTeamBuffs(0, 0, 0, 0, 0, 0, 0);
    }

    public record DamageRoll(
            double finalDamage,
            boolean isCrit
    ) {}

    public static ComputedStats compute(
            CharacterInstance inst,
            WeaponInstance weapon,
            List<ArtifactInstance> artifacts,
            List<Element> partyElements,
            ActiveTeamBuffs teamBuffs
    ) {
        CharacterDef def = inst.def();
        EnumMap<StatType, Double> sums = new EnumMap<>(StatType.class);

        // Base character stats
        double baseHp = def.baseHpAt(inst.level, inst.ascension);
        double baseAtk = def.baseAtkAt(inst.level, inst.ascension);
        double baseDef = def.baseDefAt(inst.level, inst.ascension);

        // Ascension bonus stat
        addStat(sums, def.ascensionStat(), def.ascensionStatAt(inst.ascension));

        // Weapon base ATK + secondary + passive
        if (weapon != null) {
            WeaponDef wDef = weapon.def();
            baseAtk += wDef.baseAtkAt(weapon.level, weapon.ascension);
            addStat(sums, wDef.secondaryStat(), wDef.secondaryAt(weapon.level));
            addStat(sums, wDef.passiveStat(), wDef.passiveValueAt(weapon.refinement));
        }

        // Artifacts main stats, substats, and set piece counts
        EnumMap<ArtifactSet, Integer> setCounts = new EnumMap<>(ArtifactSet.class);
        if (artifacts != null) {
            for (ArtifactInstance art : artifacts) {
                if (art == null) continue;
                addStat(sums, art.mainStat, art.mainStatValue());
                for (Map.Entry<StatType, Double> sub : art.substats.entrySet()) {
                    addStat(sums, sub.getKey(), sub.getValue());
                }
                setCounts.merge(art.set, 1, Integer::sum);
            }
        }

        EnumSet<ArtifactSet> twoPiece = EnumSet.noneOf(ArtifactSet.class);
        EnumSet<ArtifactSet> fourPiece = EnumSet.noneOf(ArtifactSet.class);
        double normalDmgBonus = 0.0;
        double burstDmgBonus = 0.0;

        for (Map.Entry<ArtifactSet, Integer> e : setCounts.entrySet()) {
            ArtifactSet set = e.getKey();
            int count = e.getValue();
            if (count >= 2) {
                twoPiece.add(set);
                if (set == ArtifactSet.NOBLESSE_OBLIGE) {
                    burstDmgBonus += 0.20;
                } else if (set == ArtifactSet.MARECHAUSSEE_HUNTER) {
                    normalDmgBonus += 0.15;
                } else {
                    addStat(sums, set.twoPieceStat(), set.twoPieceValue());
                }
            }
            if (count >= 4) {
                fourPiece.add(set);
                switch (set) {
                    case CRIMSON_WITCH -> addStat(sums, StatType.PYRO_DMG, 0.15);
                    case GLADIATORS_FINALE, ECHOES_OF_AN_OFFERING, DESERT_PAVILION -> normalDmgBonus += 0.35;
                    case HEART_OF_DEPTH -> normalDmgBonus += 0.30;
                    case SHIMENAWAS_REMINISCENCE, BLOODSTAINED_CHIVALRY, RETRACING_BOLIDE, LONG_NIGHTS_OATH -> normalDmgBonus += 0.40;
                    case WANDERERS_TROUPE -> normalDmgBonus += 0.30;
                    case PALE_FLAME -> {
                        addStat(sums, StatType.ATK_PCT, 0.18);
                        addStat(sums, StatType.PHYSICAL_DMG, 0.25);
                    }
                    case HUSK_OF_OPULENT_DREAMS -> {
                        addStat(sums, StatType.DEF_PCT, 0.24);
                        addStat(sums, StatType.GEO_DMG, 0.24);
                    }
                    case NYMPHS_DREAM -> {
                        addStat(sums, StatType.ATK_PCT, 0.20);
                        addStat(sums, StatType.HYDRO_DMG, 0.15);
                    }
                    case VERMILLION_HEREAFTER -> {
                        if (inst.infusionTicks > 0) addStat(sums, StatType.ATK_PCT, 0.40);
                        else addStat(sums, StatType.ATK_PCT, 0.16);
                    }
                    case VOURUKASHAS_GLOW -> burstDmgBonus += 0.35;
                    case MARECHAUSSEE_HUNTER, OBSIDIAN_CODEX -> addStat(sums, StatType.CRIT_RATE, 0.24);
                    case GOLDEN_TROUPE -> addStat(sums, StatType.dmgBonusFor(def.element()), 0.35);
                    case NIGHTTIME_WHISPERS -> addStat(sums, StatType.GEO_DMG, 0.30);
                    case FRAGMENT_OF_HARMONIC_WHIMSY -> addStat(sums, StatType.dmgBonusFor(def.element()), 0.36);
                    case FINALE_OF_DEEP_GALLERIES -> {
                        normalDmgBonus += 0.35;
                        burstDmgBonus += 0.35;
                    }
                    case MAIDEN_BELOVED -> addStat(sums, StatType.HEALING_BONUS, 0.20);
                    case SONG_OF_DAYS_PAST -> addStat(sums, StatType.dmgBonusFor(def.element()), 0.18);
                    case GILDED_DREAMS -> {
                        int same = 0, diff = 0;
                        if (partyElements != null) {
                            for (Element pe : partyElements) {
                                if (pe == def.element()) same++;
                                else diff++;
                            }
                        }
                        addStat(sums, StatType.ATK_PCT, Math.max(0, same - 1) * 0.14);
                        addStat(sums, StatType.EM, Math.min(3, diff) * 50.0);
                    }
                    case BERSERKER -> addStat(sums, StatType.CRIT_RATE, 0.15);
                    case NOBLESSE_OBLIGE, TENACITY_OF_THE_MILLELITH -> addStat(sums, StatType.ATK_PCT, 0.20);
                    case SCROLL_OF_CINDER_CITY -> addStat(sums, StatType.dmgBonusFor(def.element()), 0.25);
                    default -> {}
                }
            }
        }

        // Party Elemental Resonance (authentic Genshin 4-slot party bonuses!)
        List<String> resonances = new ArrayList<>();
        if (partyElements != null && partyElements.size() >= 4) {
            EnumMap<Element, Integer> elCounts = new EnumMap<>(Element.class);
            for (Element el : partyElements) {
                if (el != null && el != Element.PHYSICAL) {
                    elCounts.merge(el, 1, Integer::sum);
                }
            }
            if (elCounts.getOrDefault(Element.PYRO, 0) >= 2) {
                addStat(sums, StatType.ATK_PCT, 0.25);
                resonances.add("Fervent Flames (+25% ATK)");
            }
            if (elCounts.getOrDefault(Element.HYDRO, 0) >= 2) {
                addStat(sums, StatType.HP_PCT, 0.25);
                resonances.add("Soothing Water (+25% Max HP)");
            }
            if (elCounts.getOrDefault(Element.CRYO, 0) >= 2) {
                addStat(sums, StatType.CRIT_RATE, 0.15);
                resonances.add("Shattering Ice (+15% CRIT Rate)");
            }
            if (elCounts.getOrDefault(Element.ELECTRO, 0) >= 2) {
                addStat(sums, StatType.ER_PCT, 0.15);
                resonances.add("High Voltage (+15% ER & Extra Particles)");
            }
            if (elCounts.getOrDefault(Element.ANEMO, 0) >= 2) {
                resonances.add("Impetuous Winds (+10% Move Speed, -5% CD)");
            }
            if (elCounts.getOrDefault(Element.GEO, 0) >= 2) {
                addStat(sums, StatType.GEO_DMG, 0.15);
                resonances.add("Enduring Rock (+15% Shield & Geo DMG)");
            }
            if (elCounts.getOrDefault(Element.DENDRO, 0) >= 2) {
                addStat(sums, StatType.EM, 80.0);
                resonances.add("Sprawling Greenery (+80 EM)");
            }
            if (elCounts.size() >= 4) {
                resonances.add("Protective Canopy (+15% All RES)");
            }
        }

        // Permanent A4 Passives, Character Special Passives & Constellations stat contributions
        if ("arlecchino".equals(def.id())) {
            addStat(sums, StatType.PYRO_DMG, 0.40); // Balemoon Alone May Know!
        }
        if ("kokomi".equals(def.id())) {
            addStat(sums, StatType.HEALING_BONUS, 0.25); // Flawless Strategy: +25% Heal, -100% CRIT Rate!
            addStat(sums, StatType.HYDRO_DMG, 0.35);     // Balanced compensation for non-crit kit!
        }
        if ("hu_tao".equals(def.id()) && inst.hasA4Passive()) {
            double estMaxHp = Math.max(6.0, (baseHp * (1.0 + sums.getOrDefault(StatType.HP_PCT, 0.0)) + sums.getOrDefault(StatType.HP_FLAT, 0.0)) * 0.50);
            if (inst.currentHp > 0.1f && inst.currentHp <= estMaxHp * 0.50) {
                addStat(sums, StatType.PYRO_DMG, 0.33); // Sanguine Rouge!
            }
        }
        if ("kuki_shinobu".equals(def.id()) && inst.hasA1Passive()) {
            double estMaxHp = Math.max(6.0, (baseHp * (1.0 + sums.getOrDefault(StatType.HP_PCT, 0.0)) + sums.getOrDefault(StatType.HP_FLAT, 0.0)) * 0.50);
            if (inst.currentHp > 0.1f && inst.currentHp <= estMaxHp * 0.50) {
                addStat(sums, StatType.HEALING_BONUS, 0.15); // Breaking Free!
            }
        }
        if (inst.hasA4Passive()) {
            switch (def.id()) {
                case "xingqiu" -> addStat(sums, StatType.HYDRO_DMG, 0.20);
                case "diluc" -> {
                    if (inst.infusionTicks > 0) addStat(sums, StatType.PYRO_DMG, 0.25);
                }
                case "raiden" -> {
                    double erAbove = Math.max(0.0, sums.getOrDefault(StatType.ER_PCT, 0.0));
                    addStat(sums, StatType.ELECTRO_DMG, erAbove * 0.40);
                }
                case "xilonen" -> addStat(sums, StatType.DEF_PCT, 0.20);
                case "zibai" -> {
                    // Authentic gcsim Zibai A4: +15% DEF per OTHER Geo party member, +60 EM per Hydro party member!
                    if (partyElements != null) {
                        int otherGeos = 0;
                        int hydros = 0;
                        boolean skippedSelf = false;
                        for (Element pe : partyElements) {
                            if (pe == Element.GEO) {
                                if (!skippedSelf) skippedSelf = true;
                                else otherGeos++;
                            } else if (pe == Element.HYDRO) {
                                hydros++;
                            }
                        }
                        if (otherGeos > 0) addStat(sums, StatType.DEF_PCT, 0.15 * otherGeos);
                        if (hydros > 0) addStat(sums, StatType.EM, 60.0 * hydros);
                    }
                }
                default -> {}
            }
        }
        if (inst.constellation >= 2) {
            if ("traveler_anemo".equals(def.id())) addStat(sums, StatType.ER_PCT, 0.16);
            if ("collei".equals(def.id())) addStat(sums, StatType.ER_PCT, 0.20);
            if ("mavuika".equals(def.id())) addStat(sums, StatType.ATK_PCT, 0.15);
        }

        // Team Buffs
        ActiveTeamBuffs buffs = teamBuffs == null ? ActiveTeamBuffs.NONE : teamBuffs;
        addStat(sums, StatType.ATK_PCT, buffs.bonusAtkPct());
        addStat(sums, StatType.ATK_FLAT, buffs.bonusFlatAtk());
        addStat(sums, StatType.EM, buffs.bonusEm());
        addStat(sums, StatType.CRIT_RATE, buffs.bonusCritRate());
        addStat(sums, StatType.DEF_PCT, buffs.bonusDefPct());
        addStat(sums, StatType.HEALING_BONUS, buffs.bonusHealing());

        // Final aggregate totals (Character HP halved for sharper vanilla Minecraft survival pacing!)
        double maxHp = Math.max(6.0, (baseHp * (1.0 + sums.getOrDefault(StatType.HP_PCT, 0.0)) + sums.getOrDefault(StatType.HP_FLAT, 0.0)) * 0.50);
        double totalAtk = baseAtk * (1.0 + sums.getOrDefault(StatType.ATK_PCT, 0.0)) + sums.getOrDefault(StatType.ATK_FLAT, 0.0);
        double totalDef = baseDef * (1.0 + sums.getOrDefault(StatType.DEF_PCT, 0.0)) + sums.getOrDefault(StatType.DEF_FLAT, 0.0);
        double em = Math.max(0.0, sums.getOrDefault(StatType.EM, 0.0));
        double er = 1.0 + sums.getOrDefault(StatType.ER_PCT, 0.0);
        double critRate = "kokomi".equals(def.id()) ? 0.0
                : Math.min(1.0, Math.max(0.0, 0.05 + sums.getOrDefault(StatType.CRIT_RATE, 0.0)));
        double critDmg = Math.max(0.50, 0.50 + sums.getOrDefault(StatType.CRIT_DMG, 0.0));
        double healingBonus = sums.getOrDefault(StatType.HEALING_BONUS, 0.0);
        double allDmgBonus = buffs.bonusAllDmg();

        // Emblem of Severed Fate 4pc Burst DMG Bonus
        if (fourPiece.contains(ArtifactSet.EMBLEM_OF_SEVERED_FATE)) {
            burstDmgBonus += Math.min(0.75, er * 0.25);
        }

        // Noelle Sweeping Time DEF -> ATK conversion (unified DEF scaling!)
        if ("noelle".equals(def.id()) && inst.infusionTicks > 0) {
            double conv = inst.constellation >= 6 ? 1.25 : 0.75;
            totalAtk += totalDef * conv;
        }

        // Furina A4 HP -> Skill/Hydro DMG scaling (recalibrated for halved HP so buff stays intact!)
        if ("furina".equals(def.id()) && inst.hasA4Passive()) {
            addStat(sums, StatType.HYDRO_DMG, Math.min(0.28, (maxHp / 2.0) * 0.02));
        }

        EnumMap<Element, Double> elBonus = new EnumMap<>(Element.class);
        for (Element el : Element.values()) {
            elBonus.put(el, sums.getOrDefault(StatType.dmgBonusFor(el), 0.0));
        }

        return new ComputedStats(
                maxHp, baseAtk, totalAtk, baseDef, totalDef,
                em, er, critRate, critDmg, healingBonus,
                allDmgBonus, normalDmgBonus, burstDmgBonus,
                elBonus, twoPiece, fourPiece, resonances
        );
    }

    /**
     * Exact Genshin damage formula adapted cleanly to Minecraft DEF/Armor and RES curves.
     */
    public static DamageRoll calculateDamage(
            double scalingStat,
            double motionValue,
            double talentLevelFactor,
            double constellationFactor,
            double additiveReactionBonus,
            double dmgBonusFraction,
            double critRate,
            double critDmg,
            double amplifyingMultiplier,
            int attackerLevel,
            int targetLevel,
            double defIgnoreFraction,
            double baseResistance,
            double resShredFraction,
            Random rng
    ) {
        double baseHit = scalingStat * motionValue * talentLevelFactor * constellationFactor + additiveReactionBonus;
        double withBonus = baseHit * (1.0 + Math.max(0.0, dmgBonusFraction));

        boolean isCrit = rng.nextDouble() < Math.min(1.0, Math.max(0.0, critRate));
        double critMult = isCrit ? (1.0 + critDmg) : 1.0;

        // Authentic Genshin DEF formula
        double attackerTerm = attackerLevel + 100.0;
        double targetTerm = (targetLevel + 100.0) * (1.0 - Math.min(0.9, Math.max(0.0, defIgnoreFraction)));
        double defMult = attackerTerm / (attackerTerm + targetTerm);

        // Authentic Genshin RES formula (negative RES is halved!)
        double netRes = baseResistance - resShredFraction;
        double resMult;
        if (netRes < 0.0) {
            resMult = 1.0 - (netRes / 2.0);
        } else if (netRes < 0.75) {
            resMult = 1.0 - netRes;
        } else {
            resMult = 1.0 / (4.0 * netRes + 1.0);
        }

        double rawDmg = Math.max(0.15, withBonus * critMult * amplifyingMultiplier * defMult * resMult);
        double finalDmg = scaleToVanillaMinecraft(rawDmg);
        return new DamageRoll(finalDmg, isCrit);
    }

    /**
     * Smooth, strictly monotonic Genshin-Curved Vanilla-Minecraft Damage Formula:
     * Keeps Minecraft mobs at 100% vanilla HP (Zombie 20, Enderman 40, Ravager 100, Dragon 200, Wither 300, Warden 500)
     * while faithfully preserving Genshin Impact's steep accelerating Lv.1 -> Lv.90 progression curve:
     * - Lv.1 Starter: ~0.4-0.6 NA, ~0.8 Skill, ~1.2-2.0 Burst (truly weak Lv.1 rookie — encourages leveling & gear!)
     * - Lv.40-50 Midgame: ~3.5-5.0 NA, ~5.5-7.5 Skill, ~13-20 Melt Burst (stone/iron/diamond sword tier!)
     * - Lv.90 Full Build: ~13-15 NA, ~18-22 Skill, ~27-33 Raw Burst, ~55-60 C0 / ~68-73 C6 Melt/Vape Burst!
     */
    public static double scaleToVanillaMinecraft(double rawDmg) {
        if (rawDmg <= 0.15) return 0.15;
        return 0.284 * Math.pow(rawDmg, 0.65);
    }

    private static void addStat(EnumMap<StatType, Double> map, StatType stat, double value) {
        if (stat == null || value == 0.0) return;
        map.merge(stat, value, Double::sum);
    }
}
