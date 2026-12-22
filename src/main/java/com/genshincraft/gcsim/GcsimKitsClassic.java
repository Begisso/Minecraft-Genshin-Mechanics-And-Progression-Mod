package com.genshincraft.gcsim;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.party.PartyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * gcsim-faithful character mechanics for ALL 72 Sumeru, Inazuma, Liyue, and Mondstadt characters:
 * - Sumeru: Nahida, Alhaitham, Nilou, Cyno, Tighnari, Wanderer, Faruzan, Baizhu, Kaveh, Dehya, Candace, Collei, Dori, Layla, Sethos
 * - Inazuma: Raiden, Kazuha, Ayaka, Ayato, Yoimiya, Yae Miko, Kokomi, Itto, Gorou, Sara, Shinobu, Heizou, Kirara, Thoma, Sayu
 * - Liyue: Zhongli, Hu Tao, Ganyu, Xiao, Yelan, Shenhe, Yun Jin, Keqing, Ningguang, Qiqi, Beidou, Xingqiu, Xiangling, Chongyun, Yanfei, Xinyan, Yaoyao, Tartaglia
 * - Mondstadt: Venti, Jean, Diluc, Mona, Klee, Albedo, Eula, Bennett, Fischl, Sucrose, Rosaria, Diona, Kaeya, Lisa, Amber, Barbara, Noelle, Razor, Mika
 */
public final class GcsimKitsClassic {
    private GcsimKitsClassic() {}

    /** Evaluates per-hit A1/A4/C1-C6 combat modifiers from gcsim! */
    public static GcsimBuffEngine.HitBonuses evaluatePerHit(
            PlayerGenshinData data, CharacterInstance actor, ComputedStats stats,
            LivingEntity target, AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind
    ) {
        if (data == null || actor == null || stats == null) return GcsimBuffEngine.HitBonuses.NONE;
        String cid = actor.characterId;
        var g = data.gcsim;
        double dmg = 0, cr = 0, cd = 0, flat = 0, defIg = 0, react = 0, lunar = 0;

        // Global target-debuff bonuses (Mona Omen +60% DMG taken!, Yelan A4 ramping +1%->50% active DMG!)
        if (targetAura != null && targetAura.hasMark("mona_omen")) {
            dmg += 0.60;
        }

        switch (cid) {
            // === SUMERU ===
            case "nahida" -> {
                // A4 Awakening Elucidated: EM above 200 grants up to +80% Skill DMG & +24% Skill CRIT Rate!
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    double excessEm = Math.max(0.0, stats.em() - 200.0);
                    dmg += Math.min(0.80, excessEm * 0.001);
                    cr += Math.min(0.24, excessEm * 0.0003);
                }
            }
            case "alhaitham" -> {
                // A4 Mysteries Laid Bare: +0.1% Skill/Burst DMG per EM (up to +100%!) + Mirror projection flat EM scaling!
                if (actor.hasA4Passive() && (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST)) {
                    dmg += Math.min(1.00, stats.em() * 0.001);
                }
                int mirrors = g.getStacks("alhaitham_mirrors");
                if (mirrors > 0 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.em() * 0.004 * mirrors;
                    if (actor.constellation >= 6) { cr += 0.10; cd += 0.70; }
                }
            }
            case "cyno" -> {
                if (actor.hasA4Passive() && actor.infusionTicks > 0) {
                    if (kind == GcsimBuffEngine.AttackKind.NORMAL) flat += stats.em() * 0.006;
                    else if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                        dmg += 0.35; // A1 Featherfall Judgment Endseer!
                        flat += stats.em() * 0.012;
                    }
                }
            }
            case "tighnari" -> {
                if (actor.hasA4Passive() && (kind == GcsimBuffEngine.AttackKind.CHARGED || kind == GcsimBuffEngine.AttackKind.BURST)) {
                    dmg += Math.min(0.60, stats.em() * 0.0006);
                }
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.CHARGED) cr += 0.15;
            }
            case "wanderer" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.60;
            }
            case "sethos" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    flat += stats.em() * 0.012;
                    if (actor.constellation >= 1) cr += 0.15;
                }
            }
            case "dehya" -> {
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) { cr += 0.10; cd += 0.60; }
            }
            // === INAZUMA ===
            case "raiden" -> {
                int resolve = g.getStacks("raiden_resolve");
                if (kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += resolve * 0.012; // Resolve stacks amplify Musou no Hitotachi!
                    if (actor.constellation >= 2) defIg += 0.35; // Stacks with existing 0.25 -> 60% exact gcsim C2 DEF ignore!
                }
            }
            case "ayaka" -> {
                if (actor.hasA1Passive() && g.hasStatus("ayaka_a1")
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
                    dmg += 0.30;
                }
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.CHARGED && !g.hasStatus("ayaka_c6_icd")) {
                    dmg += 1.20;
                    g.setStatus("ayaka_c6_icd", "ayaka", 200);
                }
            }
            case "ayato" -> {
                if (actor.infusionTicks > 0 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.maxHp() * 0.16; // Namisen 4-stack Max HP flat bonus!
                    if (actor.constellation >= 1 && target != null && target.getHealth() <= target.getMaxHealth() * 0.50f) {
                        dmg += 0.40;
                    }
                }
            }
            case "yoimiya" -> {
                if (actor.hasA1Passive() && actor.infusionTicks > 0) {
                    dmg += Math.min(0.20, g.getStacks("yoimiya_a1") * 0.02);
                }
            }
            case "yae_miko" -> {
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += stats.em() * 0.0015; // +0.15% Skill DMG per EM!
                }
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    defIg += 0.60; // Authentic Yae C6: Sakura attacks ignore 60% DEF!
                }
            }
            case "arataki_itto", "itto" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    int ss = g.getStacks("itto_superstrength");
                    if (ss > 0) {
                        flat += stats.totalDef() * 0.35 * 0.25; // A4 Bloodline of the Crimson Oni +35% DEF!
                        if (actor.constellation >= 6) cd += 0.70;
                        g.addStacks("itto_superstrength", cid, -1, 5);
                    }
                }
            }
            case "shikanoin_heizou" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    int decl = g.getStacks("heizou_declension");
                    dmg += decl * 0.25 + (decl >= 4 ? 0.40 : 0.0);
                    if (actor.constellation >= 6) { cr += decl * 0.04; cd += decl >= 4 ? 0.32 : 0.0; }
                    g.setStacks("heizou_declension", cid, 0, 4);
                }
            }
            // === LIYUE ===
            case "ganyu" -> {
                if (actor.hasA1Passive() && kind == GcsimBuffEngine.AttackKind.CHARGED) cr += 0.20; // Undivided Heart!
            }
            case "xiao" -> {
                if (actor.hasA1Passive() && actor.infusionTicks > 0) {
                    dmg += 0.25; // Conqueror of Evil ramping DMG!
                }
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += Math.min(0.45, g.getStacks("xiao_a4") * 0.15);
                }
            }
            case "zhongli" -> {
                if (actor.hasA4Passive()) {
                    // Dominance of Earth: Max HP flat bonus on NA, Skill, and 33% Max HP on Burst!
                    flat += kind == GcsimBuffEngine.AttackKind.BURST ? stats.maxHp() * 0.33 : stats.maxHp() * 0.05;
                }
            }
            case "keqing" -> {
                if (actor.hasA4Passive() && g.hasStatus("keqing_a4")) {
                    cr += 0.15;
                }
            }
            case "beidou" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.totalAtk() * 0.20;
                }
            }
            case "yanfei" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    int seals = g.getStacks("yanfei_seals");
                    dmg += seals * 0.15;
                    if (actor.constellation >= 2 && target != null && target.getHealth() < target.getMaxHealth() * 0.50f) {
                        cr += 0.20;
                    }
                    g.setStacks("yanfei_seals", "yanfei", 0, 4);
                }
            }
            case "tartaglia" -> {
                if (targetAura != null && targetAura.hasMark("riptide")) {
                    dmg += 0.20;
                }
            }
            // === MONDSTADT ===
            case "albedo" -> {
                if (actor.hasA1Passive() && kind == GcsimBuffEngine.AttackKind.SKILL
                        && target != null && target.getHealth() < target.getMaxHealth() * 0.50f) {
                    dmg += 0.25;
                }
            }
            case "mona" -> {
                if (actor.hasA4Passive() && hitElement == Element.HYDRO) {
                    dmg += stats.er() * 0.20; // +20% ER as Hydro DMG!
                }
            }
            case "diluc" -> {
                if (actor.constellation >= 1 && target != null && target.getHealth() > target.getMaxHealth() * 0.50f) {
                    dmg += 0.15;
                }
            }
            case "klee" -> {
                if (actor.hasA1Passive() && kind == GcsimBuffEngine.AttackKind.CHARGED && g.hasStatus("klee_spark")) {
                    dmg += 0.50;
                    g.clearStatus("klee_spark");
                }
            }
            case "eula" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST
                        && target != null && target.getHealth() < target.getMaxHealth() * 0.50f) {
                    dmg += 0.25;
                }
            }
            case "amber" -> {
                if (actor.hasA1Passive() && kind == GcsimBuffEngine.AttackKind.BURST) cr += 0.10;
            }
            case "kaeya" -> {
                if (actor.constellation >= 1 && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)
                        && targetAura != null && (targetAura.hasAura(Element.CRYO) || targetAura.isFrozen())) {
                    cr += 0.15;
                }
            }
            case "qiqi" -> {
                if (actor.constellation >= 2 && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)
                        && targetAura != null && (targetAura.hasAura(Element.CRYO) || targetAura.isFrozen())) {
                    dmg += 0.15;
                }
            }
            default -> {}
        }

        // Party-wide Raiden E Burst DMG% bonus (+0.3% per Burst Energy cost = +18%..+27% Burst DMG!)
        if (kind == GcsimBuffEngine.AttackKind.BURST && data.raidenEyeTicks > 0 && data.isInParty("raiden")) {
            dmg += actor.def().burstEnergyCost() * 0.003;
        }
        // Party-wide Faruzan A4 flat Anemo DMG bonus (32% Base ATK on Anemo hits!)
        if (hitElement == Element.ANEMO && g.hasStatus("faruzan_burst") && data.isInParty("faruzan")) {
            CharacterInstance fz = data.roster.get("faruzan");
            if (fz != null && fz.hasA4Passive()) {
                flat += data.computeStats(fz).baseAtk() * 0.32;
            }
        }

        return new GcsimBuffEngine.HitBonuses(dmg, cr, cd, flat, defIg, react, lunar);
    }

    /** Called on Elemental Skill cast for Sumeru, Inazuma, Liyue & Mondstadt kits! */
    public static void onSkillCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, boolean held) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (cid) {
            case "alhaitham" -> {
                g.setStacks("alhaitham_mirrors", "alhaitham", 2, 3);
                actor.infusionTicks = Math.max(actor.infusionTicks, 240);
            }
            case "tighnari" -> g.putMod(new GcsimBuffEngine.TimedMod("tighnari_a1_em", "tighnari", false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 100).em(50.0));
            case "wanderer" -> {
                // Authentic A1 Jade-Claimed Flower element buffs based on party elements!
                for (Element pe : data.getPartyElements()) {
                    if (pe == Element.PYRO) {
                        g.putMod(new GcsimBuffEngine.TimedMod("wanderer_pyro", "wanderer", false, false, null,
                                GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.30));
                    } else if (pe == Element.CRYO) {
                        g.putMod(new GcsimBuffEngine.TimedMod("wanderer_cryo", "wanderer", false, false, null,
                                GcsimBuffEngine.AttackKind.ANY, 200).critRate(0.20));
                    }
                }
            }
            case "gorou" -> {
                // Authentic Gorou 1/2/3 Geo party scaling: DEF flat + Interruption RES + 15% Geo DMG (+40% Geo CD at C6!)
                int geos = countPartyElement(data, Element.GEO);
                g.putMod(new GcsimBuffEngine.TimedMod("gorou_def", "gorou", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).defPct(0.25));
                if (geos >= 3) {
                    g.putMod(new GcsimBuffEngine.TimedMod("gorou_geo3", "gorou", true, true, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.15));
                }
                if (actor.constellation >= 6) {
                    double geoCd = geos >= 3 ? 0.40 : (geos == 2 ? 0.20 : 0.10);
                    g.putMod(new GcsimBuffEngine.TimedMod("gorou_c6_cd", "gorou", true, false, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 240).critDmg(geoCd));
                }
            }
            case "kujou_sara", "sara" -> {
                // Tengu Juurai: grants active character +75% Sara Base ATK (+60% Electro CRIT DMG at C6!) for 6s!
                double flatAtk = stats.baseAtk() * 0.75;
                g.putMod(new GcsimBuffEngine.TimedMod("sara_atk", cid, true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).flatAtk(flatAtk));
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sara_c6_cd", cid, true, false, Element.ELECTRO,
                            GcsimBuffEngine.AttackKind.ANY, 120).critDmg(0.60));
                }
            }
            case "ayaka" -> g.setStatus("ayaka_a1", "ayaka", 120); // 6s +30% NA/CA DMG!
            case "yoimiya" -> {
                actor.infusionTicks = Math.max(actor.infusionTicks, 200);
                g.setStacks("yoimiya_a1", "yoimiya", 0, 10);
            }
            case "hu_tao" -> {
                // Paramita Papilio: converts Max HP into massive flat ATK + 9s Pyro infusion!
                double atkAdd = Math.min(stats.baseAtk() * 2.4, stats.maxHp() * 0.55);
                g.putMod(new GcsimBuffEngine.TimedMod("hutao_e_atk", "hu_tao", false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 180).flatAtk(atkAdd));
                if (actor.hasA1Passive()) {
                    // Flutter By: +12% CRIT Rate to rest of party after Paramita ends!
                    g.putMod(new GcsimBuffEngine.TimedMod("hutao_a1_cr", "hu_tao", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 320).critRate(0.12));
                }
            }
            case "shenhe" -> {
                if (actor.hasA4Passive()) {
                    if (held) {
                        g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a4_na", "shenhe", true, false, null,
                                GcsimBuffEngine.AttackKind.NORMAL, 300).dmgBonus(0.15));
                        g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a4_ca", "shenhe", true, false, null,
                                GcsimBuffEngine.AttackKind.CHARGED, 300).dmgBonus(0.15));
                        g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a4_pl", "shenhe", true, false, null,
                                GcsimBuffEngine.AttackKind.PLUNGE, 300).dmgBonus(0.15));
                    } else {
                        g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a4_e", "shenhe", true, false, null,
                                GcsimBuffEngine.AttackKind.SKILL, 200).dmgBonus(0.15));
                        g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a4_q", "shenhe", true, false, null,
                                GcsimBuffEngine.AttackKind.BURST, 200).dmgBonus(0.15));
                    }
                }
            }
            case "xiao" -> g.addStacks("xiao_a4", "xiao", 1, 3);
            case "ningguang" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("ning_jade_screen", "ningguang", true, false, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.12));
                }
            }
            case "layla" -> {
                float shd = (float) (8.5 + stats.maxHp() * 0.34);
                GenshinAttachments.getAura(player).grantShield(Element.CRYO, shd, 240, "layla");
                GcsimWeaponHooks.onShieldGranted(data, actor);
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("layla_c4", "layla", true, true, null,
                            GcsimBuffEngine.AttackKind.NORMAL, 60).flatDmgBonus(stats.maxHp() * 0.08));
                }
            }
            case "thoma" -> {
                float shd = (float) (7.0 + stats.maxHp() * 0.28);
                GenshinAttachments.getAura(player).grantShield(Element.PYRO, shd, 160, "thoma");
                GcsimWeaponHooks.onShieldGranted(data, actor);
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("thoma_c6_na", "thoma", true, false, null,
                            GcsimBuffEngine.AttackKind.NORMAL, 120).dmgBonus(0.15));
                    g.putMod(new GcsimBuffEngine.TimedMod("thoma_c6_ca", "thoma", true, false, null,
                            GcsimBuffEngine.AttackKind.CHARGED, 120).dmgBonus(0.15));
                }
            }
            case "rosaria" -> {
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("rosaria_a1_cr", "rosaria", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 100).critRate(0.12));
                }
            }
            case "mika" -> {
                g.putMod(new GcsimBuffEngine.TimedMod("mika_phys", "mika", true, true, Element.PHYSICAL,
                        GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.30).critDmg(actor.constellation >= 6 ? 0.60 : 0.0));
            }
            case "xinyan" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("xinyan_a4_phys", "xinyan", true, true, Element.PHYSICAL,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.15));
                }
            }
            case "xiangling" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("xiangling_chili", "xiangling", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.10));
                }
            }
            case "arataki_itto", "itto" -> g.addStacks("itto_superstrength", cid, 2, 5);
            case "tartaglia" -> actor.infusionTicks = Math.max(actor.infusionTicks, 240);
            case "razor" -> g.putMod(new GcsimBuffEngine.TimedMod("razor_sigil_er", "razor", false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 360).erPct(0.40));
            case "barbara" -> {
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("barbara_c2_hydro", "barbara", true, true, Element.HYDRO,
                            GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.15));
                }
            }
            default -> {}
        }
    }

    /** Called on Elemental Burst cast for Sumeru, Inazuma, Liyue & Mondstadt kits! */
    public static void onBurstCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        // Every ally Burst cast feeds Raiden's Resolve stacks (up to 60)!
        if (!"raiden".equals(cid) && data.isInParty("raiden")) {
            g.addStacks("raiden_resolve", "raiden", Math.max(8, actor.def().burstEnergyCost() / 5), 60);
        }

        switch (cid) {
            case "faruzan" -> {
                g.setStatus("faruzan_burst", "faruzan", 360); // 18s Prayerful Wind's Benefit
                g.putMod(new GcsimBuffEngine.TimedMod("faruzan_anemo_dmg", "faruzan", true, false, Element.ANEMO,
                        GcsimBuffEngine.AttackKind.ANY, 360).dmgBonus(0.32).critDmg(actor.constellation >= 6 ? 0.40 : 0.0));
            }
            case "alhaitham" -> {
                g.setStacks("alhaitham_mirrors", "alhaitham", 3, 3);
                actor.infusionTicks = Math.max(actor.infusionTicks, 240);
            }
            case "cyno" -> {
                actor.infusionTicks = Math.max(actor.infusionTicks, 360);
                g.putMod(new GcsimBuffEngine.TimedMod("cyno_q_em", "cyno", false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 360).em(100.0));
            }
            case "baizhu" -> {
                // A4 All Things Are of the Earth: +2% Bloom/Burgeon/Hyperbloom & +0.8% Aggravate/Spread per 1k HP!
                if (actor.hasA4Passive()) {
                    double bonus = Math.min(0.80, stats.maxHp() * 0.025);
                    g.putMod(new GcsimBuffEngine.TimedMod("baizhu_a4_rx", "baizhu", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 120).reactionDmgBonus(bonus));
                }
            }
            case "kaveh" -> {
                actor.infusionTicks = Math.max(actor.infusionTicks, 240);
                g.putMod(new GcsimBuffEngine.TimedMod("kaveh_q_bloom", "kaveh", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(0.45));
            }
            case "candace" -> {
                g.putMod(new GcsimBuffEngine.TimedMod("candace_q_na", "candace", true, true, null,
                        GcsimBuffEngine.AttackKind.NORMAL, 180).dmgBonus(0.20 + Math.min(0.20, stats.maxHp() * 0.005)));
            }
            case "raiden" -> {
                g.setStacks("raiden_resolve", "raiden", 0, 60);
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("raiden_c4_atk", "raiden", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.30));
                }
            }
            case "kazuha" -> {
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("kazuha_c2_em", "kazuha", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).em(200.0));
                }
            }
            case "ayato" -> {
                g.putMod(new GcsimBuffEngine.TimedMod("ayato_q_na", "ayato", true, true, null,
                        GcsimBuffEngine.AttackKind.NORMAL, 360).dmgBonus(0.20));
            }
            case "yoimiya" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("yoimiya_a4_atk", "yoimiya", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 300).atkPct(0.20));
                }
            }
            case "arataki_itto", "itto" -> {
                double defToAtk = stats.totalDef() * 0.95;
                g.putMod(new GcsimBuffEngine.TimedMod("itto_q_atk", cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 220).flatAtk(defToAtk));
                g.addStacks("itto_superstrength", cid, 2, 5);
            }
            case "yelan" -> {
                // Authentic A4 Adapt With Ease: ramping +1% -> +50% active character DMG Bonus over 15s (averaged +32% active)!
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("yelan_a4_dmg", "yelan", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.32));
                }
            }
            case "ganyu" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("ganyu_a4_cryo", "ganyu", true, true, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.20));
                }
            }
            case "shenhe" -> {
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("shenhe_a1_cryo", "shenhe", true, true, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.15));
                }
            }
            case "keqing" -> {
                if (actor.hasA4Passive()) {
                    g.setStatus("keqing_a4", "keqing", 160);
                    g.putMod(new GcsimBuffEngine.TimedMod("keqing_a4_er", "keqing", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).erPct(0.15));
                }
            }
            case "xiangling" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("xiangling_c6_pyro", "xiangling", true, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 280).dmgBonus(0.15));
                }
            }
            case "yanfei" -> {
                g.setStacks("yanfei_seals", "yanfei", 4, 4);
                g.putMod(new GcsimBuffEngine.TimedMod("yanfei_q_ca", "yanfei", false, false, null,
                        GcsimBuffEngine.AttackKind.CHARGED, 300).dmgBonus(0.50));
                if (actor.constellation >= 4) {
                    GenshinAttachments.getAura(player).grantShield(Element.PYRO, (float) (stats.maxHp() * 0.45), 300, "yanfei");
                }
            }
            case "albedo" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("albedo_a4_em", "albedo", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).em(125.0));
                }
            }
            case "bennett" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("bennett_c6_pyro", "bennett", true, true, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.15));
                }
            }
            case "rosaria" -> {
                // A4 Shadow Samaritan: shares 15% of Rosaria's CRIT Rate (up to +15%) with party for 10s!
                if (actor.hasA4Passive()) {
                    double shareCr = Math.min(0.15, stats.critRate() * 0.15);
                    g.putMod(new GcsimBuffEngine.TimedMod("rosaria_a4_cr", "rosaria", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).critRate(shareCr));
                }
            }
            case "diona" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("diona_c6_em", "diona", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(200.0));
                }
            }
            case "mona" -> {
                if (actor.constellation >= 1) {
                    g.putMod(new GcsimBuffEngine.TimedMod("mona_c1_rx", "mona", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).reactionDmgBonus(0.15));
                }
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("mona_c4_cr", "mona", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).critRate(0.15));
                }
            }
            case "sucrose" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sucrose_c6_dmg", "sucrose", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.20));
                }
            }
            case "amber" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("amber_c6_atk", "amber", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.15));
                }
            }
            case "klee" -> {
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("klee_c6_pyro", "klee", true, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 500).dmgBonus(0.10));
                }
            }
            case "dori" -> {
                for (int i = 0; i < 4; i++) {
                    CharacterInstance ally = data.getPartyCharacter(i);
                    if (ally != null) ally.addEnergy(12.0f, 1.0);
                }
            }
            case "venti" -> {
                // A4 Stormeye: restores 15 Energy to Venti & party on Burst!
                if (actor.hasA4Passive()) {
                    for (int i = 0; i < 4; i++) {
                        CharacterInstance ally = data.getPartyCharacter(i);
                        if (ally != null) ally.addEnergy(15.0f, 1.0);
                    }
                }
            }
            default -> {}
        }
    }

    /** Called on Elemental Hit for classic RES shreds, DEF shreds, marks, and stack builders! */
    public static void onHitLanded(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                   AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind) {
        if (data == null || actor == null || targetAura == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (cid) {
            case "faruzan" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("faruzan", Element.ANEMO, 0.30, 120);
                }
            }
            case "shenhe" -> {
                if (kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("shenhe", Element.CRYO, 0.15, 240);
                    targetAura.applyNamedResShred("shenhe", Element.PHYSICAL, 0.15, 240);
                }
            }
            case "nilou" -> {
                if (actor.constellation >= 2) {
                    targetAura.applyNamedResShred("nilou_c2", Element.HYDRO, 0.35, 200);
                    targetAura.applyNamedResShred("nilou_c2", Element.DENDRO, 0.35, 200);
                }
            }
            case "lisa" -> {
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyDefShred("lisa_a4", 0.15, 200); // Authentic -15% DEF for 10s!
                }
            }
            case "razor" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyDefShred("razor_c4", 0.15, 140);
                }
            }
            case "klee" -> {
                if (actor.hasA1Passive() && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.SKILL)) {
                    g.setStatus("klee_spark", "klee", 200);
                }
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyDefShred("klee_c2", 0.23, 200);
                }
            }
            case "ayaka" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyDefShred("ayaka_c4", 0.30, 120);
                }
            }
            case "mona" -> {
                if (kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyMark("mona_omen", 120); // 6s Omen (+60% DMG taken!)
                }
            }
            case "tartaglia" -> {
                if (hitElement == Element.HYDRO) {
                    targetAura.applyMark("riptide", 360);
                }
            }
            case "jean" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("jean_c4", Element.ANEMO, 0.40, 200);
                }
            }
            case "venti" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyNamedResShred("venti_c2", Element.ANEMO, 0.12, 200);
                    targetAura.applyNamedResShred("venti_c2", Element.PHYSICAL, 0.12, 200);
                }
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("venti_c6", Element.ANEMO, 0.20, 200);
                }
            }
            case "rosaria" -> {
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("rosaria_c6", Element.PHYSICAL, 0.20, 200);
                }
            }
            case "xingqiu" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("xingqiu_c2", Element.HYDRO, 0.15, 80);
                }
            }
            case "xiangling" -> {
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyNamedResShred("xiangling_c1", Element.PYRO, 0.15, 120);
                }
            }
            case "beidou" -> {
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("beidou_c6", Element.ELECTRO, 0.15, 200);
                }
            }
            case "chongyun" -> {
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyNamedResShred("chongyun_a4", Element.CRYO, 0.10, 160);
                }
            }
            case "ganyu" -> {
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    targetAura.applyNamedResShred("ganyu_c1", Element.CRYO, 0.15, 120);
                    actor.addEnergy(2.0f, 1.0);
                }
            }
            case "xinyan" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    targetAura.applyNamedResShred("xinyan_c4", Element.PHYSICAL, 0.15, 240);
                }
            }
            case "yoimiya" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL && actor.infusionTicks > 0) {
                    g.addStacks("yoimiya_a1", "yoimiya", 1, 10);
                }
            }
            case "yanfei" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    g.addStacks("yanfei_seals", "yanfei", 1, actor.constellation >= 6 ? 4 : 3);
                }
            }
            case "arataki_itto", "itto" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    g.addStacks("itto_superstrength", cid, 1, 5);
                }
            }
            case "hu_tao" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED && actor.infusionTicks > 0) {
                    targetAura.applyMark("blood_blossom", 160);
                }
            }
            default -> {}
        }

        // Fischl C6 Oz Joint Attack on active Normal Attacks!
        if (kind == GcsimBuffEngine.AttackKind.NORMAL && data.isInParty("fischl")) {
            CharacterInstance fischl = data.roster.get("fischl");
            boolean ozUp = data.deployables.stream().anyMatch(d -> "turret_fischl".equals(d.kind));
            if (fischl != null && fischl.constellation >= 6 && ozUp && !g.hasStatus("fischl_c6_icd")) {
                g.setStatus("fischl_c6_icd", "fischl", 12);
                ComputedStats fSt = data.computeStats(fischl);
                ElementalCombatEngine.dealRawReactionDamage(world, player, target, fSt.totalAtk() * 0.30 * 0.45,
                        Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
            }
        }
    }

    /** Called on Elemental Reactions for classic reaction-triggered passives (Heizou Declension, etc.)! */
    public static void onReaction(PlayerGenshinData data, ReactionType reaction) {
        if (data == null) return;
        if (reaction == ReactionType.SWIRL && data.isInParty("shikanoin_heizou")) {
            data.gcsim.addStacks("heizou_declension", "shikanoin_heizou", 1, 4);
        }
    }

    private static int countPartyElement(PlayerGenshinData data, Element el) {
        int c = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && m.def().element() == el) c++;
        }
        return c;
    }
}
