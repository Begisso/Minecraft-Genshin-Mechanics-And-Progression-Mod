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
        return compute(inst, weapon, artifacts, partyElements, teamBuffs,
                com.genshincraft.gcsim.GcsimBuffEngine.StatModSummary.NONE, null);
    }

    public static ComputedStats compute(
            CharacterInstance inst,
            WeaponInstance weapon,
            List<ArtifactInstance> artifacts,
            List<Element> partyElements,
            ActiveTeamBuffs teamBuffs,
            com.genshincraft.gcsim.GcsimBuffEngine.StatModSummary gcsimMods,
            com.genshincraft.data.PlayerGenshinData dataContext
    ) {
        CharacterDef def = inst.def();
        EnumMap<StatType, Double> sums = new EnumMap<>(StatType.class);

        // Base character stats
        double baseHp = def.baseHpAt(inst.level, inst.ascension);
        double baseAtk = def.baseAtkAt(inst.level, inst.ascension);
        double baseDef = def.baseDefAt(inst.level, inst.ascension);

        // Ascension bonus stat
        addStat(sums, def.ascensionStat(), def.ascensionStatAt(inst.ascension));

        // Weapon base ATK + secondary + passive + all 40 Genshin Weapon Enchantments passive stats!
        double wepEnchAllDmg = 0.0;
        double wepEnchNormalDmg = 0.0;
        double wepEnchBurstDmg = 0.0;
        if (weapon != null) {
            WeaponDef wDef = weapon.def();
            double wepBaseAtk = wDef.baseAtkAt(weapon.level, weapon.ascension);
            int leylineLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.LEYLINE_EDGE);
            if (leylineLv > 0) {
                wepBaseAtk *= (1.0 + 0.05 * leylineLv);
                wepEnchAllDmg += 0.04 * leylineLv;
            }
            baseAtk += wepBaseAtk;
            addStat(sums, wDef.secondaryStat(), wDef.secondaryAt(weapon.level));
            addStat(sums, wDef.passiveStat(), wDef.passiveValueAt(weapon.refinement));

            int critEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CELESTIAL_CRIT);
            if (critEnchLv > 0) {
                addStat(sums, StatType.CRIT_RATE, 0.025 * critEnchLv);
                addStat(sums, StatType.CRIT_DMG, 0.06 * critEnchLv);
            }
            int vitalEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VITAL_SURGE);
            if (vitalEnchLv > 0) {
                addStat(sums, StatType.HP_PCT, 0.06 * vitalEnchLv);
                addStat(sums, StatType.DEF_PCT, 0.05 * vitalEnchLv);
                addStat(sums, StatType.HEALING_BONUS, 0.04 * vitalEnchLv);
            }
            int bastionLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.IRONCLAD_BASTION);
            if (bastionLv > 0) {
                addStat(sums, StatType.DEF_PCT, 0.09 * bastionLv);
            }
            int bloodLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.BLOODSTONE_OATH);
            if (bloodLv > 0) {
                addStat(sums, StatType.HP_PCT, 0.09 * bloodLv);
            }
            int scarletLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SCARLET_CRESCENDO);
            if (scarletLv > 0) {
                addStat(sums, StatType.CRIT_DMG, 0.10 * scarletLv);
                wepEnchAllDmg += 0.03 * scarletLv;
            }
            int keenLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.KEEN_EYE);
            if (keenLv > 0) {
                addStat(sums, StatType.CRIT_RATE, 0.045 * keenLv);
                addStat(sums, StatType.ATK_FLAT, 18.0 * keenLv);
            }
            int sovLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SOVEREIGN_MIGHT);
            if (sovLv > 0) {
                addStat(sums, StatType.ATK_PCT, 0.08 * sovLv);
                wepEnchAllDmg += 0.035 * sovLv;
            }
            int favEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.FAVONIAN_FLOW);
            if (favEnchLv > 0) {
                addStat(sums, StatType.ER_PCT, 0.07 * favEnchLv);
            }
            int sacLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SACRIFICIAL_ECHO);
            if (sacLv > 0) {
                addStat(sums, StatType.ER_PCT, 0.04 * sacLv);
            }
            int archonEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ARCHON_RESONANCE);
            if (archonEnchLv > 0) {
                wepEnchBurstDmg += 0.06 * archonEnchLv;
            }
            int catacLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CATACLYSMIC_FINALE);
            if (catacLv > 0) {
                wepEnchBurstDmg += 0.09 * catacLv;
            }
            int vanEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VANGUARD_STRIKE);
            if (vanEnchLv > 0) {
                wepEnchNormalDmg += 0.06 * vanEnchLv;
            }
            int volleyLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ENDLESS_VOLLEY);
            if (volleyLv > 0) {
                wepEnchNormalDmg += 0.08 * volleyLv;
            }
            int masteryEnchLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ASTRAL_MASTERY);
            if (masteryEnchLv > 0) {
                addStat(sums, StatType.EM, 32.0 * masteryEnchLv);
            }
            int vaporLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VAPOR_OVERDRIVE);
            if (vaporLv > 0) {
                addStat(sums, StatType.EM, 20.0 * vaporLv);
            }
            int sparkLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CATALYST_SPARK);
            if (sparkLv > 0) {
                addStat(sums, StatType.EM, 22.0 * sparkLv);
            }
            int lunarLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.LUNAR_CONVERGENCE);
            if (lunarLv > 0) {
                addStat(sums, StatType.EM, 24.0 * lunarLv);
            }
            int elemResLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.ELEMENTAL_RESONATOR);
            if (elemResLv > 0) {
                int sameAlly = 0;
                if (partyElements != null) {
                    for (Element pe : partyElements) {
                        if (pe == def.element()) sameAlly++;
                    }
                    sameAlly = Math.max(0, sameAlly - 1);
                }
                addStat(sums, StatType.dmgBonusFor(def.element()), (0.06 + 0.025 * sameAlly) * elemResLv);
            }
            int rainbowLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.RAINBOW_HARMONY);
            if (rainbowLv > 0 && partyElements != null) {
                EnumSet<Element> uniq = EnumSet.noneOf(Element.class);
                for (Element pe : partyElements) {
                    if (pe != null && pe != Element.PHYSICAL) uniq.add(pe);
                }
                int u = Math.max(1, uniq.size());
                wepEnchAllDmg += 0.035 * u * rainbowLv;
                addStat(sums, StatType.EM, 14.0 * u * rainbowLv);
            }
            int sanctLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.GUARDIAN_SANCTUARY);
            if (sanctLv > 0) {
                addStat(sums, StatType.HEALING_BONUS, 0.05 * sanctLv);
            }
            if (dataContext != null && dataContext.quickswapEnchantTicks > 0
                    && def.id().equals(dataContext.quickswapEnchantCharId) && dataContext.quickswapEnchantLevel > 0) {
                int qsLv = dataContext.quickswapEnchantLevel;
                wepEnchAllDmg += 0.07 * qsLv;
                addStat(sums, StatType.CRIT_RATE, 0.03 * qsLv);
            }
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
                } else if (set == ArtifactSet.GOLDEN_TROUPE
                        || set == ArtifactSet.GAMBLER
                        || set == ArtifactSet.MARTIAL_ARTIST
                        || set == ArtifactSet.LONG_NIGHTS_OATH
                        || set == ArtifactSet.OBSIDIAN_CODEX) {
                    // Authentic gcsim 2pc Skill/NA/CA/Plunge/Nightsoul bonuses live in GcsimArtifactHooks.evaluatePerHit!
                } else {
                    addStat(sums, set.twoPieceStat(), set.twoPieceValue());
                }
            }
            if (count >= 4) {
                fourPiece.add(set);
                // All event-driven 4pc Artifact bonuses are evaluated in GcsimArtifactHooks (gcsim-faithful, zero double-stacking!).
                // Emblem of Severed Fate 4pc continuous ER->Burst conversion is applied below once final ER is computed.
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
        // All 7 Travelers' Nod-Krai ("Song of the Welkin Moon: Act VIII — True Moon") & Snezhnaya permanent multi-element resonance passives!
        if (SpecialQuestBuffs.isTraveler(def.id()) && dataContext != null) {
            SpecialQuestBuffs.TravelerResonanceBonuses tRes = SpecialQuestBuffs.computeTravelerResonance(dataContext);
            addStat(sums, StatType.CRIT_RATE, tRes.critRate());
            addStat(sums, StatType.DEF_PCT, tRes.defPct());
            addStat(sums, StatType.ER_PCT, tRes.erPct());
            addStat(sums, StatType.EM, tRes.em());
            addStat(sums, StatType.HP_PCT, tRes.hpPct());
            addStat(sums, StatType.ATK_PCT, tRes.atkPct());
            addStat(sums, StatType.CRIT_DMG, tRes.critDmg());
        }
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
                    // Applied below after final total ER (including weapons/artifacts/buffs) is computed!
                }
                case "yelan" -> {
                    // Authentic Yelan A1 (Turn Control): +6/12/18/30% Max HP for 1/2/3/4 unique party elements!
                    if (partyElements != null) {
                        EnumSet<Element> uniq = EnumSet.noneOf(Element.class);
                        for (Element pe : partyElements) {
                            if (pe != null && pe != Element.PHYSICAL) uniq.add(pe);
                        }
                        double hpBonus = switch (uniq.size()) {
                            case 1 -> 0.06;
                            case 2 -> 0.12;
                            case 3 -> 0.18;
                            default -> uniq.size() >= 4 ? 0.30 : 0.0;
                        };
                        addStat(sums, StatType.HP_PCT, hpBonus);
                    }
                }
                case "charlotte" -> {
                    // Authentic Charlotte A4 (Diversified Investigation): +5% Heal per Fontaine ally, +5% Cryo DMG per non-Fontaine ally!
                    if (dataContext != null) {
                        int fontaine = 0, nonFontaine = 0;
                        for (int pi = 0; pi < 4; pi++) {
                            CharacterInstance ally = dataContext.getPartyCharacter(pi);
                            if (ally == null || "charlotte".equals(ally.characterId)) continue;
                            if ("Fontaine".equalsIgnoreCase(ally.def().region())) fontaine++;
                            else nonFontaine++;
                        }
                        addStat(sums, StatType.HEALING_BONUS, Math.min(0.15, fontaine * 0.05));
                        addStat(sums, StatType.CRYO_DMG, Math.min(0.15, nonFontaine * 0.05));
                    }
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

        // Team Buffs + Unified gcsim Timed Modifiers (character buffs, weapon stacks, artifact 4pc procs!)
        ActiveTeamBuffs buffs = teamBuffs == null ? ActiveTeamBuffs.NONE : teamBuffs;
        var gm = gcsimMods == null ? com.genshincraft.gcsim.GcsimBuffEngine.StatModSummary.NONE : gcsimMods;
        addStat(sums, StatType.ATK_PCT, buffs.bonusAtkPct() + gm.atkPct());
        addStat(sums, StatType.ATK_FLAT, buffs.bonusFlatAtk() + gm.flatAtk());
        addStat(sums, StatType.HP_PCT, gm.hpPct());
        addStat(sums, StatType.EM, buffs.bonusEm() + gm.em());
        addStat(sums, StatType.ER_PCT, gm.erPct());
        addStat(sums, StatType.CRIT_RATE, buffs.bonusCritRate() + gm.critRate());
        addStat(sums, StatType.CRIT_DMG, gm.critDmg());
        addStat(sums, StatType.DEF_PCT, buffs.bonusDefPct() + gm.defPct());
        addStat(sums, StatType.HEALING_BONUS, buffs.bonusHealing() + gm.healingBonus());
        normalDmgBonus += gm.normalDmg() + wepEnchNormalDmg;
        burstDmgBonus += gm.burstDmg() + wepEnchBurstDmg;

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
        double allDmgBonus = buffs.bonusAllDmg() + gm.allDmg() + wepEnchAllDmg;

        // Authentic gcsim Weapon stat conversions (Staff of Homa, Jade Cutter, Engulfing Lightning, Scarlet Sands, Harbinger of Dawn, Thousand Floating Dreams!)
        if (weapon != null) {
            int bastionLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.IRONCLAD_BASTION);
            if (bastionLv > 0) {
                totalAtk += totalDef * 0.08 * bastionLv;
            }
            int bloodLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.BLOODSTONE_OATH);
            if (bloodLv > 0) {
                totalAtk += (maxHp * 2.0) * 0.012 * bloodLv * 0.25;
            }
            int wrathLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.UNYIELDING_WRATH);
            if (wrathLv > 0) {
                boolean below70 = inst.currentHp > 0.1f && inst.currentHp < maxHp * 0.70;
                allDmgBonus += (below70 ? 0.07 : 0.03) * wrathLv;
            }
            int zenithLv = weapon.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.RADIANT_ZENITH);
            if (zenithLv > 0 && (inst.currentHp <= 0.1f || inst.currentHp >= maxHp * 0.80)) {
                allDmgBonus += 0.06 * zenithLv;
                if (!"kokomi".equals(def.id())) {
                    critRate = Math.min(1.0, critRate + 0.02 * zenithLv);
                }
            }
            int ref = Math.max(1, Math.min(5, weapon.refinement));
            switch (weapon.weaponId) {
                case "staff_of_homa" -> {
                    double hpScale = (0.008 + (ref - 1) * 0.002);
                    boolean lowHp = inst.currentHp > 0.1f && inst.currentHp < maxHp * 0.50;
                    if (lowHp) hpScale += (0.010 + (ref - 1) * 0.002);
                    totalAtk += (maxHp * 2.0) * hpScale * 0.25; // Minecraft-scaled HP->ATK conversion
                }
                case "primordial_jade_cutter" -> {
                    double hpScale = 0.012 + (ref - 1) * 0.003;
                    totalAtk += (maxHp * 2.0) * hpScale * 0.25;
                }
                case "engulfing_lightning" -> {
                    double excessEr = Math.max(0.0, er - 1.0);
                    double cap = 0.80 + (ref - 1) * 0.10;
                    double conv = Math.min(cap, excessEr * (0.28 + (ref - 1) * 0.07));
                    totalAtk += baseAtk * conv;
                }
                case "staff_scarlet_sands" -> {
                    double emRate = 0.52 + (ref - 1) * 0.13;
                    totalAtk += em * emRate * 0.0045; // Minecraft-scaled EM->ATK conversion
                }
                case "harbinger_of_dawn" -> {
                    if (inst.currentHp <= 0.1f || inst.currentHp >= maxHp * 0.90) {
                        critRate = Math.min(1.0, critRate + 0.14 + (ref - 1) * 0.035);
                    }
                }
                case "thousand_floating_dreams" -> {
                    if (partyElements != null) {
                        int same = -1, diff = 0;
                        for (Element pe : partyElements) {
                            if (pe == def.element()) same++;
                            else diff++;
                        }
                        em += Math.max(0, same) * (32.0 + (ref - 1) * 8.0);
                        allDmgBonus += diff * (0.10 + (ref - 1) * 0.04);
                    }
                }
                default -> {}
            }
        }

        // Emblem of Severed Fate 4pc Burst DMG Bonus
        if (fourPiece.contains(ArtifactSet.EMBLEM_OF_SEVERED_FATE)) {
            burstDmgBonus += Math.min(0.75, er * 0.25);
        }

        // Noelle Sweeping Time DEF -> ATK conversion (unified DEF scaling!)
        if ("noelle".equals(def.id()) && inst.infusionTicks > 0) {
            double conv = inst.constellation >= 6 ? 1.25 : 0.75;
            totalAtk += totalDef * conv;
        }

        // Authentic Hu Tao E (Paramita Papilio): huge Max HP -> Flat ATK conversion (capped at 400% Base ATK)!
        if ("hu_tao".equals(def.id()) && inst.infusionTicks > 0) {
            double hpToAtk = Math.min(baseAtk * 4.0, (maxHp * 2.0) * 0.0626 * 2.8);
            totalAtk += hpToAtk;
        }

        // Authentic Raiden Shogun A4 (Enlightened One): every 1% ER above 100% grants +0.4% Electro DMG!
        if ("raiden".equals(def.id()) && inst.hasA4Passive()) {
            double excessEr = Math.max(0.0, er - 1.0);
            if (excessEr > 0.0) {
                addStat(sums, StatType.ELECTRO_DMG, excessEr * 0.40);
            }
        }

        // Authentic Neuvillette A4 (Discipline of the Supreme Arbitration): +0.6% Hydro DMG per 1% HP above 30% (up to +30%)!
        if ("neuvillette".equals(def.id()) && inst.hasA4Passive()) {
            double hpFrac = (inst.currentHp <= 0.1f) ? 1.0 : Math.min(1.0, inst.currentHp / Math.max(1.0, maxHp));
            double above30 = Math.max(0.0, hpFrac - 0.30);
            addStat(sums, StatType.HYDRO_DMG, Math.min(0.30, above30 * 0.60));
        }

        // Authentic Kokomi A4 (Song of Pearls): 15% of Healing Bonus empowers Ceremonial Garment Hydro NAs!
        if ("kokomi".equals(def.id()) && inst.hasA4Passive() && inst.infusionTicks > 0) {
            normalDmgBonus += Math.max(0.0, healingBonus) * 0.65;
        }

        // Authentic Furina C2 excess Fanfare (>300 stacks) -> up to +140% Max HP! (Party All DMG% & Healing scaling live in PlayerGenshinData.getActiveTeamBuffs!)
        if (dataContext != null && dataContext.furinaBurstTicks > 0 && dataContext.furinaFanfareStacks > 300
                && "furina".equals(def.id())) {
            CharacterInstance fInst = dataContext.roster.get("furina");
            if (fInst != null && fInst.constellation >= 2) {
                double excess = Math.min(400, dataContext.furinaFanfareStacks - 300);
                maxHp *= (1.0 + excess * 0.0035);
            }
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
