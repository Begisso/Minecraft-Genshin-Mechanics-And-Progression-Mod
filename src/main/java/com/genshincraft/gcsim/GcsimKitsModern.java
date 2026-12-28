package com.genshincraft.gcsim;

import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * gcsim-faithful character mechanics for Nod-Krai, Hexerei, Natlan, and Fontaine characters (44 kits):
 * - Nod-Krai & Hexerei: Flins, Jahoda, Illuga, Aino, Linnea, Durin, Varka, Nicole, Sandrone, Lauma, Ineffa, Columbina, Zibai
 * - Natlan & Late-5.x: Mavuika, Xilonen, Citlali, Chasca, Mualani, Kinich, Ororon, Iansan, Varesa, Ifa, Skirk, Escoffier, Dahlia, Mizuki, Lan Yan
 * - Fontaine: Neuvillette, Furina, Arlecchino, Clorinde, Navia, Wriothesley, Lyney, Lynette, Freminet, Charlotte, Chevreuse, Sigewinne, Emilie, Chiori, Gaming, Xianyun
 */
public final class GcsimKitsModern {
    private GcsimKitsModern() {}

    /** Evaluates per-hit A1/A4/C1-C6 kit modifiers from gcsim! */
    public static GcsimBuffEngine.HitBonuses evaluatePerHit(
            PlayerGenshinData data, CharacterInstance actor, ComputedStats stats,
            LivingEntity target, AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind
    ) {
        if (data == null || actor == null || stats == null) return GcsimBuffEngine.HitBonuses.NONE;
        String cid = actor.characterId;
        var g = data.gcsim;
        double dmg = 0, cr = 0, cd = 0, flat = 0, defIg = 0, react = 0, lunar = 0;

        switch (cid) {
            // === NOD-KRAI & HEXEREI ===
            case "flins" -> {
                if (actor.hasA1Passive() && GcsimBuffEngine.getMoonsignLevel(data) >= 2) {
                    lunar += 0.20;
                }
                if (g.hasStatus("flins_flame") && kind == GcsimBuffEngine.AttackKind.BURST) {
                    defIg += 0.35; // Manifest Flame Special Burst ignores DEF!
                }
                if (actor.constellation >= 6) lunar += 0.35;
            }
            case "lauma" -> {
                if (actor.hasA1Passive()) {
                    cr += 0.10;
                    cd += 0.20;
                }
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += Math.min(0.32, stats.em() * 0.004);
                }
                if (actor.constellation >= 2) lunar += 0.25;
                if (actor.constellation >= 6) { cr += 0.10; cd += 0.50; }
            }
            case "ineffa" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.SKILL) dmg += 0.35;
                if (actor.constellation >= 6) lunar += 0.40;
            }
            case "columbina" -> {
                if (actor.constellation >= 4) dmg += 0.25;
                if (actor.constellation >= 6) { cr += 0.10; cd += 0.60; }
            }
            case "varka" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                int a4St = g.getStacks("varka_a4");
                dmg += a4St * (hex ? 0.13125 : 0.075); // Hexerei Secret Rite +75% passive amplification!
                if (actor.constellation >= 2) dmg += 0.25;
                if (actor.constellation >= 6) cd += a4St * 0.20;
            }
            case "durin" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                if (hex) {
                    dmg += 0.1875; // Secret Rite +75% Dragonspine amplification!
                    react += 0.35; // Melt/Vaporize amplification!
                }
                if (actor.constellation >= 2) dmg += 0.40;
                if (actor.constellation >= 6) defIg += 0.30;
            }
            case "sandrone" -> {
                if (data.polestarFieldTicks > 0) {
                    dmg += 0.40; // Radiance: Stellar-Conduct Automaton amplification!
                }
                if (actor.constellation >= 2) cd += Math.min(0.60, g.getStacks("sandrone_c2") * 0.20);
                if (actor.constellation >= 6) defIg += 0.30;
            }
            case "linnea" -> {
                if (actor.constellation >= 2) cd += 0.40;
                if (actor.constellation >= 6) lunar += 0.35;
            }
            case "illuga" -> {
                if (kind == GcsimBuffEngine.AttackKind.LUNAR || hitElement == Element.GEO) {
                    flat += stats.em() * 0.015;
                }
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.30;
            }
            // === NATLAN & LATE-5.x ===
            case "mavuika" -> {
                int spirit = g.getStacks("fighting_spirit");
                if (g.hasStatus("mavuika_crucible")) {
                    // Authentic C4: A4 Kiongozi buff never decays & gains +10% extra DMG (up to +50%!)
                    double maxKion = actor.constellation >= 4 ? 0.50 : 0.40;
                    dmg += Math.min(maxKion, spirit * 0.002 + (actor.constellation >= 4 ? 0.10 : 0.0));
                    if (kind == GcsimBuffEngine.AttackKind.BURST || kind == GcsimBuffEngine.AttackKind.CHARGED) {
                        flat += stats.totalAtk() * (spirit * 0.0022);
                    }
                }
                if (actor.constellation >= 2) defIg += 0.20;
            }
            case "mualani" -> {
                if (g.getNightsoul("mualani") > 0 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    int waveSt = g.getStacks("mualani_wave");
                    dmg += 0.25 + waveSt * 0.18;
                    flat += stats.maxHp() * (0.14 + waveSt * 0.08);
                    if (actor.constellation >= 1 && !g.hasStatus("mualani_c1_used")) {
                        flat += stats.maxHp() * 0.40;
                        g.setStatus("mualani_c1_used", "mualani", 180);
                    }
                }
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.75;
            }
            case "kinich" -> {
                if (g.getNightsoul("kinich") > 0 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += 0.32;
                    if (targetAura != null && targetAura.isBurning()) dmg += 0.25;
                    if (actor.constellation >= 1) cd += 1.00; // Parrot's Beak: +100% Scalespiker Cannon CRIT DMG!
                }
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.70;
            }
            case "chasca" -> {
                if (g.getNightsoul("chasca") > 0 && (kind == GcsimBuffEngine.AttackKind.CHARGED || kind == GcsimBuffEngine.AttackKind.NORMAL)) {
                    int pech = countPechElements(data) + (actor.constellation >= 2 ? 1 : 0);
                    dmg += Math.min(4, pech) * 0.15; // A1 Bullet Trick (+1 stack at C2!)
                    if (actor.constellation >= 1) dmg += 0.18; // Extra Shining Shadowhunt Shell!
                    if (actor.constellation >= 2) dmg += 0.25; // C2 AoE blast bonus!
                    if (actor.constellation >= 6) cd += 1.20; // C6 Fatal Rounds +120% CRIT DMG!
                }
            }
            case "varesa" -> {
                if (kind == GcsimBuffEngine.AttackKind.PLUNGE) {
                    dmg += g.hasStatus("varesa_passion") ? 0.55 : 0.25;
                    if (actor.constellation >= 1) dmg += 0.25;
                    if (actor.constellation >= 4) dmg += 0.45;
                    if (actor.constellation >= 6) { cr += 0.10; cd += 1.00; }
                }
            }
            case "skirk" -> {
                int subtlety = g.getStacks("skirk_subtlety");
                if (kind == GcsimBuffEngine.AttackKind.NORMAL && actor.infusionTicks > 0) {
                    dmg += 0.30 + (actor.hasA4Passive() ? 0.25 : 0.0) + (actor.constellation >= 4 ? 0.25 : 0.0);
                    if (actor.constellation >= 6) flat += stats.totalAtk() * 0.55;
                } else if (kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += Math.min(0.65, subtlety * 0.008) + (actor.constellation >= 1 ? 0.35 : 0.0);
                } else if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += 0.50;
                }
            }
            case "escoffier" -> {
                if (actor.constellation >= 1 && isPureHydroCryoParty(data)) cd += 0.60;
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.SKILL) dmg += 0.45;
            }
            case "ororon" -> {
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.SKILL) dmg += 0.50;
                if (actor.constellation >= 2 && hitElement == Element.ELECTRO) dmg += 0.32;
            }
            case "ifa" -> {
                if (actor.constellation >= 6 && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.SKILL)) {
                    dmg += 0.35;
                }
            }
            case "mizuki", "yumemizuki_mizuki" -> {
                if (actor.constellation >= 1) flat += stats.em() * 0.015;
                if (actor.constellation >= 6) react += 0.60; // Swirl CRIT-like amplification!
            }
            case "xilonen" -> {
                // Authentic Xilonen C6 (Imperishable Night's Blessing): +300% DEF scaling on NA/Plunge for 5s!
                if (actor.constellation >= 6 && g.hasStatus("xilonen_c6")
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.PLUNGE)) {
                    flat += stats.totalDef() * 1.40;
                }
            }
            // === FONTAINE ===
            case "furina" -> {
                // Authentic Furina C6 (Center of Attention): Pneuma hits gain massive Max HP flat Hydro DMG!
                if (actor.constellation >= 6 && g.getStacks("furina_c6_hits") > 0 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.maxHp() * (data.furinaPneumaMode ? 0.43 : 0.18);
                }
            }
            case "neuvillette" -> {
                // Authentic A1 Past Draconic Glories: 1/2/3 distinct Hydro reactions -> 110%/125%/160% CA multiplier!
                // Authentic C1: +1 instant Draconic stack on entry/E; C6: extra +22% Max HP currents on Charged Beam!
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    int drac = Math.min(3, g.getStacks("neuv_draconic") + (actor.constellation >= 1 ? 1 : 0));
                    dmg += drac >= 3 ? 0.60 : (drac == 2 ? 0.25 : (drac == 1 ? 0.10 : 0.0));
                    if (actor.constellation >= 2) cd += drac * 0.14;
                    if (actor.constellation >= 6) flat += stats.maxHp() * 0.22;
                }
            }
            case "arlecchino" -> {
                // Authentic Bond of Life Masque of the Red Death NA flat bonus!
                int bol = g.getBondOfLife("arlecchino");
                if (bol >= 30 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.totalAtk() * (bol / 100.0) * 0.55;
                    if (actor.constellation >= 1) flat *= 1.40;
                }
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    cr += 0.10; cd += 0.70;
                }
            }
            case "clorinde" -> {
                int bol = g.getBondOfLife("clorinde");
                if (bol > 0 && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.SKILL)) {
                    dmg += Math.min(0.45, bol * 0.003);
                    if (actor.hasA1Passive()) {
                        int st = g.getStacks("clorinde_a1");
                        double c2Mult = actor.constellation >= 2 ? 0.24 : 0.16; // C2 boosts A1 scaling +50%!
                        flat += stats.totalAtk() * st * c2Mult;
                    }
                }
                // Authentic Clorinde C4 (+2% Burst DMG per 1% BoL, up to +200%) & C6 (+10% CR / +70% CD)!
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += Math.min(2.00, bol * 0.02);
                }
                if (actor.constellation >= 6 && actor.infusionTicks > 0) {
                    cr += 0.10;
                    cd += 0.70;
                }
            }
            case "chiori" -> {
                // Authentic Chiori C6 (Sole Principle Pursuit): Normal Attacks gain +235% DEF flat Geo DMG!
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    flat += stats.totalDef() * 1.15;
                }
            }
            case "navia" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    int shrapnel = g.getStacks("navia_shrapnel");
                    dmg += Math.min(0.90, shrapnel * 0.15);
                    if (actor.constellation >= 2) cr += Math.min(0.36, shrapnel * 0.12);
                    if (actor.constellation >= 6 && shrapnel > 3) cd += (shrapnel - 3) * 0.45;
                } else if (actor.hasA1Passive() && actor.infusionTicks > 0
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED
                        || kind == GcsimBuffEngine.AttackKind.PLUNGE)) {
                    dmg += 0.40; // A1 Undisclosed Distribution Channels +40% Geo NA/CA/Plunge!
                }
            }
            case "wriothesley" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED && g.hasStatus("wrio_rebuke")) {
                    // Authentic C1 (Terror for the Evildoers): Gracious Rebuke Vaulting Fist gains +200% DMG instead of +50%!
                    dmg += actor.constellation >= 1 ? 2.00 : 0.50;
                    if (actor.constellation >= 6) { cr += 0.10; cd += 0.80; }
                }
                // Authentic C2 (Shackles for the Arrogant): +40% Burst DMG per A4 Prosecution Edict stack (up to +200%)!
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += g.getStacks("wrio_a4") * 0.40;
                }
                // Witch's Revelation — Radiance: Stellar-Conduct inside Polestar Field!
                if (data.polestarFieldTicks > 0
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
                    dmg += 0.35;
                    cd += 0.20;
                }
            }
            case "freminet" -> {
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.SKILL) cr += 0.15;
                if (actor.constellation >= 6) cd += Math.min(0.36, g.getStacks("freminet_c6") * 0.12);
            }
            case "charlotte" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.15;
            }
            case "lyney" -> {
                // A4 Conclusive Ovation: +60% (+20% per extra Pyro ally, max +100%) vs Pyro-affected foes!
                if (targetAura != null && targetAura.hasAura(Element.PYRO) && actor.hasA4Passive()) {
                    int pyros = countPartyElement(data, Element.PYRO) - 1;
                    dmg += 0.60 + Math.min(2, Math.max(0, pyros)) * 0.20;
                }
                if (actor.constellation >= 2) cd += Math.min(0.60, g.getStacks("lyney_c2") * 0.20);
            }
            case "emilie" -> {
                if (targetAura != null && targetAura.isBurning() && actor.hasA4Passive()) {
                    dmg += Math.min(0.36, stats.totalAtk() * 0.015);
                }
                if (actor.constellation >= 6 && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
                    flat += stats.totalAtk() * 0.85;
                }
            }
            case "gaming" -> {
                if (kind == GcsimBuffEngine.AttackKind.PLUNGE) {
                    if (actor.constellation >= 6) { cr += 0.20; cd += 0.40; }
                    if (actor.hasA4Passive() && actor.currentHp >= stats.maxHp() * 0.50) dmg += 0.20;
                }
            }
            case "kachina" -> {
                // Authentic A4 Weight of Stone: +20% DEF added to Turbo Twirly Skill DMG!
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.SKILL) {
                    flat += stats.totalDef() * 0.20;
                }
            }
            case "citlali" -> {
                // Authentic A4 Itzpapalotl's Star Garment: EM scales Itzpapa Skill (+90% EM) & Q (+1200% EM)!
                if (actor.hasA4Passive()) {
                    if (kind == GcsimBuffEngine.AttackKind.SKILL) flat += stats.em() * 0.009;
                    else if (kind == GcsimBuffEngine.AttackKind.BURST) flat += stats.em() * 0.045;
                }
                if (actor.constellation >= 6) dmg += 0.60;
            }
            case "anastasya" -> {
                // Authentic A1 Crystalline Aim: +20% CRIT Rate on Charged Shots vs Cryo/Frozen foes!
                if (actor.hasA1Passive() && kind == GcsimBuffEngine.AttackKind.CHARGED
                        && targetAura != null && (targetAura.hasAura(Element.CRYO) || targetAura.isFrozen())) {
                    cr += 0.20;
                }
                if (actor.constellation >= 2) cd += 0.40;
                if (actor.constellation >= 6) { cr += 0.15; defIg += 0.30; }
            }
            case "danica" -> {
                // Authentic A1 Stormbreaker Stance (stacking +25% Electro DMG) & A4 Overvoltage Impact (+30% Q vs Electro)!
                if (actor.hasA1Passive() && hitElement == Element.ELECTRO) {
                    dmg += Math.min(0.25, g.getStacks("danica_a1") * 0.05);
                }
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.BURST
                        && targetAura != null && targetAura.hasAura(Element.ELECTRO)) {
                    dmg += 0.30;
                }
                if (actor.constellation >= 2) cd += 0.40;
                if (actor.constellation >= 6) defIg += 0.35;
            }
            case "odette" -> {
                if (actor.constellation >= 2) cr += 0.15;
                if (actor.constellation >= 6) { cd += 0.50; dmg += 0.25; }
            }
            case "mitya" -> {
                if (actor.constellation >= 2) react += 0.30;
                if (actor.constellation >= 6) { cr += 0.10; cd += 0.45; }
            }
            case "nefer" -> {
                // Authentic A4 Gilded Lotus: EM boosts Charged Attack & Burst CRIT DMG up to +60%!
                if (actor.hasA4Passive() && (kind == GcsimBuffEngine.AttackKind.CHARGED || kind == GcsimBuffEngine.AttackKind.BURST)) {
                    cd += Math.min(0.60, stats.em() * 0.0008);
                }
                if (actor.constellation >= 2) lunar += 0.30;
                if (actor.constellation >= 6) { cr += 0.12; cd += 0.60; }
            }
            case "lohen" -> {
                // Authentic A1 Cryo stacking (+20%) & A4 Boreal Chivalry (+15% CR vs Cryo/Frozen)!
                if (actor.hasA1Passive() && hitElement == Element.CRYO) {
                    dmg += Math.min(0.20, g.getStacks("lohen_a1") * 0.05);
                }
                if (actor.hasA4Passive() && targetAura != null && (targetAura.hasAura(Element.CRYO) || targetAura.isFrozen())) {
                    cr += 0.15;
                }
                if (actor.constellation >= 2) cd += 0.35;
                if (actor.constellation >= 6) { dmg += 0.30; defIg += 0.25; }
            }
            case "aino" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.SKILL) dmg += 0.25;
                if (actor.constellation >= 6) react += 0.35;
            }
            case "alyosha" -> {
                if (actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) dmg += 0.25;
                if (actor.constellation >= 6) cd += 0.40;
            }
            default -> {}
        }

        // Party-wide Xilonen C4 Blooming Blessing Quills (+65% Xilonen DEF as flat NA/CA/Plunge DMG, 6 charges!)
        if ((kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED
                || kind == GcsimBuffEngine.AttackKind.PLUNGE)
                && g.getStacks("xilonen_c4_quills") > 0 && data.isInParty("xilonen")) {
            CharacterInstance xil = data.roster.get("xilonen");
            if (xil != null && xil.constellation >= 4) {
                flat += data.computeStats(xil).totalDef() * 0.65;
                g.addStacks("xilonen_c4_quills", "xilonen", -1, 6);
            }
        }
        // Party-wide Citlali C1 Stellar Blade Quills (+160% Citlali EM as flat DMG, 10 charges!)
        if (!"citlali".equals(cid) && g.getStacks("citlali_c1_quills") > 0 && data.isInParty("citlali")) {
            CharacterInstance cit = data.roster.get("citlali");
            if (cit != null && cit.constellation >= 1) {
                flat += data.computeStats(cit).em() * 0.016;
                g.addStacks("citlali_c1_quills", "citlali", -1, 10);
            }
        }

        // Global Witch's Revelation Polestar Field party Cryo/Electro DMG + Qiqi/Alyosha/Diona Superconduct/Stellar-Conduct buffs!
        if (data.polestarFieldTicks > 0 && (hitElement == Element.CRYO || hitElement == Element.ELECTRO)) {
            dmg += 0.30;
            if (data.isInParty("qiqi")) dmg += 0.15;
        }
        if (data.isInParty("alyosha") && hitElement == Element.ELECTRO) {
            dmg += 0.20; // Alyosha A4 Winter Guard: +20% party Electro DMG!
        }

        // Party-wide support buffs active from Xianyun (A4 Plunge flat ATK!) & Sigewinne (Convalescence Skill buff!)
        if (kind == GcsimBuffEngine.AttackKind.PLUNGE && g.getStacks("xianyun_adeptal") > 0 && data.isInParty("xianyun")) {
            CharacterInstance xy = data.roster.get("xianyun");
            if (xy != null && xy.hasA4Passive()) {
                ComputedStats xSt = data.computeStats(xy);
                flat += Math.min(9.0, xSt.totalAtk() * 0.65);
                g.addStacks("xianyun_adeptal", "xianyun", -1, 8);
            }
        }
        if (kind == GcsimBuffEngine.AttackKind.SKILL && g.getStacks("sigewinne_convalescence") > 0
                && !"sigewinne".equals(cid) && data.isInParty("sigewinne")) {
            CharacterInstance sg = data.roster.get("sigewinne");
            if (sg != null && sg.hasA1Passive()) {
                ComputedStats sSt = data.computeStats(sg);
                flat += Math.min(5.0, sSt.maxHp() * 0.14);
                g.addStacks("sigewinne_convalescence", "sigewinne", -1, 10);
            }
        }
        return new GcsimBuffEngine.HitBonuses(dmg, cr, cd, flat, defIg, react, lunar);
    }

    /** Called on Elemental Skill cast for Nod-Krai, Natlan, and Fontaine kits! */
    public static void onSkillCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, boolean held) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (cid) {
            // === NOD-KRAI & HEXEREI ===
            case "flins" -> {
                g.setStatus("flins_flame", "flins", 200); // 10s Manifest Flame Electro infusion!
                actor.infusionTicks = Math.max(actor.infusionTicks, 200);
                if (actor.hasA4Passive()) {
                    double em = Math.min(160.0, stats.totalAtk() * 4.0);
                    g.putMod(new GcsimBuffEngine.TimedMod("flins_a4_em", "flins", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).em(em));
                }
            }
            case "illuga" -> {
                double em = 80.0 + (actor.constellation >= 6 ? 60.0 : 0.0);
                g.putMod(new GcsimBuffEngine.TimedMod("illuga_a1_em", "illuga", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).em(em).critRate(0.05).critDmg(0.10));
            }
            case "linnea" -> {
                // Summons Lumi (off-field Geo Lunar-Crystallize companion!) + A4 DEF->EM share!
                if (actor.hasA4Passive()) {
                    double em = Math.min(180.0, stats.totalDef() * 2.4);
                    g.putMod(new GcsimBuffEngine.TimedMod("linnea_a4_em", "linnea", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(em));
                }
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("linnea_c4_def", "linnea", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).defPct(0.25));
                }
            }
            case "varka" -> {
                actor.infusionTicks = Math.max(actor.infusionTicks, 200);
                g.putMod(new GcsimBuffEngine.TimedMod("varka_a1_anemo", "varka", false, false, Element.ANEMO,
                        GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(Math.min(0.50, stats.totalAtk() * 0.02)));
            }
            case "durin" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                g.putMod(new GcsimBuffEngine.TimedMod("durin_e_buff", "durin", true, false, Element.PYRO,
                        GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(hex ? 0.4375 : 0.25));
            }
            case "nicole" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                // Hexerei Shield + party DMG buff (+75% amplified under Hexerei Secret Rite!)
                float shd = (float) (7.5 + stats.totalAtk() * 0.85);
                if (player != null) GenshinAttachments.getAura(player).grantShield(Element.PYRO, shd, 300, "nicole");
                GcsimWeaponHooks.onShieldGranted(data, actor);
                g.putMod(new GcsimBuffEngine.TimedMod("nicole_a1_party", "nicole", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 300).atkPct(hex ? 0.36 : 0.24).dmgBonus(hex ? 0.35 : 0.20));
            }
            case "sandrone" -> {
                double em = Math.min(160.0, stats.totalAtk() * 4.0);
                g.putMod(new GcsimBuffEngine.TimedMod("sandrone_a4", "sandrone", false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).em(em));
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sandrone_a4_atk", "sandrone", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.18));
                }
                g.addStacks("sandrone_c2", "sandrone", 1, 3);
            }
            case "odette" -> {
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("odette_a1_cryo", "odette", false, false, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.15));
                }
            }
            case "vodyanitsa" -> {
                if (actor.hasA4Passive()) {
                    double hpScale = Math.min(0.30, stats.maxHp() * 0.012);
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_a4_rx", "vodyanitsa", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(hpScale).healingBonus(0.15));
                }
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_c2_hp", "vodyanitsa", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).hpPct(0.25));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_c6_dmg", "vodyanitsa", true, false, Element.HYDRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.40));
                }
            }
            case "lohen" -> {
                g.addStacks("lohen_a1", "lohen", 2, 4);
            }
            case "aino" -> {
                g.putMod(new GcsimBuffEngine.TimedMod("aino_moonsign", "aino", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).em(80.0));
            }
            // === NATLAN ===
            case "mavuika" -> {
                int maxNs = actor.constellation >= 1 ? 140 : 100;
                g.setNightsoul("mavuika", actor.constellation >= 1 ? 120 : 80, maxNs);
                g.addStacks("fighting_spirit", "mavuika", actor.constellation >= 1 ? 50 : 40, 200);
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("mavuika_a1_atk", "mavuika", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.30));
                }
                if (actor.constellation >= 1) {
                    g.putMod(new GcsimBuffEngine.TimedMod("mavuika_c1_atk", "mavuika", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).atkPct(0.40));
                }
            }
            case "xilonen" -> {
                g.setNightsoul("xilonen", actor.constellation >= 1 ? 120 : 90, actor.constellation >= 1 ? 130 : 100);
                g.addStacks("fighting_spirit", "mavuika", 25, 200);
                // C2 authentic element-specific party mega-buffs!
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("xilonen_c2_geo", "xilonen", true, false, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.50));
                    g.putMod(new GcsimBuffEngine.TimedMod("xilonen_c2_pyro", "xilonen", true, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 300).atkPct(0.45));
                    g.putMod(new GcsimBuffEngine.TimedMod("xilonen_c2_hydro", "xilonen", true, false, Element.HYDRO,
                            GcsimBuffEngine.AttackKind.ANY, 300).hpPct(0.45));
                    g.putMod(new GcsimBuffEngine.TimedMod("xilonen_c2_cryo", "xilonen", true, false, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 300).critDmg(0.60));
                }
                // Authentic C4 (Such Afternoon's Flower Trance): grants 6 Blooming Blessing Quills (+65% DEF flat DMG)!
                if (actor.constellation >= 4) {
                    g.setStacks("xilonen_c4_quills", "xilonen", 6, 6);
                }
                // Authentic C6 (Imperishable Night's Blessing): 5s DEF-scaled attacks + team heal!
                if (actor.constellation >= 6) {
                    g.setStatus("xilonen_c6", "xilonen", 100);
                    if (player != null) {
                        PartyManager.healEntireParty(player, (float) Math.max(2.0, stats.totalDef() * 0.25), false);
                    }
                }
            }
            case "citlali" -> {
                g.setNightsoul("citlali", 60, 100);
                g.addStacks("fighting_spirit", "mavuika", 20, 200);
                float shieldHp = (float) (7.5 + stats.em() * 0.028);
                if (player != null) GenshinAttachments.getAura(player).grantShield(Element.CRYO, shieldHp, 400, "citlali");
                GcsimWeaponHooks.onShieldGranted(data, actor);
                // Authentic C1 (Radiant Blades of Centzon Mimixcoa): 10 Stellar Blade EM-scaled Quills for party!
                if (actor.constellation >= 1) {
                    g.setStacks("citlali_c1_quills", "citlali", 10, 10);
                }
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("citlali_c2_em", "citlali", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 400).em(250.0));
                }
                // Authentic C6 (Teoiztac's Secret Pact): permanent Itzpapa + +45% Pyro & Hydro party DMG!
                if (actor.constellation >= 6) {
                    data.citlaliItzpapaTicks = Math.max(data.citlaliItzpapaTicks, 400);
                    g.putMod(new GcsimBuffEngine.TimedMod("citlali_c6_pyro", "citlali", true, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(0.45));
                    g.putMod(new GcsimBuffEngine.TimedMod("citlali_c6_hydro", "citlali", true, false, Element.HYDRO,
                            GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(0.45));
                }
            }
            case "mualani" -> {
                g.setNightsoul("mualani", 60, 100);
                // Wave Momentum stacks start at 0/3 (or 2/3 at C2!) and build by surfing through enemies!
                g.setStacks("mualani_wave", "mualani", actor.constellation >= 2 ? 2 : 0, 3);
                actor.infusionTicks = Math.max(actor.infusionTicks, 200);
            }
            case "kinich" -> g.setNightsoul("kinich", 80, 100);
            case "chasca" -> g.setNightsoul("chasca", actor.constellation >= 1 ? 105 : 80, actor.constellation >= 1 ? 120 : 100);
            case "ororon" -> g.setNightsoul("ororon", 60, 100);
            case "iansan" -> {
                g.setNightsoul("iansan", 70, 100);
                double flatAtk = Math.min(stats.baseAtk() * 0.55, stats.totalAtk() * 0.27);
                g.putMod(new GcsimBuffEngine.TimedMod("iansan_atk_buff", "iansan", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).flatAtk(flatAtk));
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("iansan_c2_atk", "iansan", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.30));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("iansan_c6_dmg", "iansan", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.25));
                }
            }
            case "varesa" -> {
                g.setNightsoul("varesa", 70, 100);
                g.setStatus("varesa_passion", "varesa", 200);
                g.putMod(new GcsimBuffEngine.TimedMod("varesa_atk", "varesa", false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).atkPct(0.35));
            }
            case "ifa" -> {
                g.setNightsoul("ifa", 70, 100);
                double cap = actor.constellation >= 2 ? 1.10 : 0.80;
                double swirlBonus = Math.min(cap, stats.em() * 0.0014);
                g.putMod(new GcsimBuffEngine.TimedMod("ifa_rescue", "ifa", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(swirlBonus));
                if (actor.constellation >= 1) actor.addEnergy(6.0f, 1.0);
            }
            case "skirk" -> {
                g.addStacks("skirk_subtlety", "skirk", actor.constellation >= 2 ? 57 : 45, 100);
                if (!held) {
                    actor.infusionTicks = Math.max(actor.infusionTicks, 240);
                    if (actor.constellation >= 2) {
                        g.putMod(new GcsimBuffEngine.TimedMod("skirk_c2_atk", "skirk", false, false, null,
                                GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.60));
                    }
                }
            }
            case "dahlia" -> {
                float c2Mult = actor.constellation >= 2 ? 1.25f : 1.0f;
                float shd = (float) ((6.5 + stats.maxHp() * 0.30) * c2Mult);
                if (player != null) GenshinAttachments.getAura(player).grantShield(Element.HYDRO, shd, 240, "dahlia");
                GcsimWeaponHooks.onShieldGranted(data, actor);
                if (actor.constellation >= 1) actor.addEnergy(5.0f, 1.0);
                g.putMod(new GcsimBuffEngine.TimedMod("dahlia_favor", "dahlia", true, true, null,
                        GcsimBuffEngine.AttackKind.NORMAL, 240).dmgBonus(actor.constellation >= 6 ? 0.35 : 0.20));
            }
            case "lanyan", "lan_yan" -> {
                // BUG FIX: Do NOT overwrite CharacterKitSpecialExecutor's Elemental-Absorbed shield back to Anemo!
                // Only grant fallback Anemo shield if none is active yet, and notify weapon shield hooks cleanly!
                if (player != null) {
                    AuraState pAura = GenshinAttachments.getAura(player);
                    if (!pAura.hasShield()) {
                        float shd = (float) Math.max(8.0, stats.totalAtk() * 1.45);
                        pAura.grantShield(Element.ANEMO, shd, 250, "lan_yan");
                    }
                }
                GcsimWeaponHooks.onShieldGranted(data, actor);
            }
            case "mizuki", "yumemizuki_mizuki" -> {
                double emSwirl = Math.min(1.10, stats.em() * 0.0015);
                g.putMod(new GcsimBuffEngine.TimedMod("mizuki_dream", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 160).reactionDmgBonus(emSwirl));
                if (actor.constellation >= 2) {
                    double dmgShare = Math.min(0.40, stats.em() * 0.0004);
                    g.putMod(new GcsimBuffEngine.TimedMod("mizuki_c2_dmg", cid, true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(dmgShare));
                }
            }
            case "furina" -> {
                // Authentic Furina C6 (Hear Me — Let Us Raise the Chalice of Love!): 10s Hydro NA infusion (6 hits)!
                if (actor.constellation >= 6) {
                    actor.infusionTicks = Math.max(actor.infusionTicks, 200);
                    g.setStacks("furina_c6_hits", "furina", 6, 6);
                }
            }
            case "neuvillette" -> {
                if (actor.constellation >= 1) {
                    g.addStacks("neuv_draconic", "neuvillette", 1, 3);
                }
            }
            case "charlotte" -> {
                // Authentic Charlotte C2 (A Duty to Pursue Truth): +10%/20%/30% ATK when Kamera marks foes!
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("charlotte_c2_atk", "charlotte", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.30));
                }
                if (actor.constellation >= 4) actor.addEnergy(4.0f, 1.0);
            }
            case "kachina" -> {
                if (actor.constellation >= 1) actor.addEnergy(3.0f, 1.0);
            }
            case "freminet" -> {
                if (actor.constellation >= 2) actor.addEnergy(3.0f, 1.0);
            }
            case "jahoda" -> {
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("jahoda_c2_em", "jahoda", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(80.0));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("jahoda_c6_cd", "jahoda", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).critDmg(0.35));
                }
            }
            case "valeriy" -> {
                if (actor.constellation >= 2) actor.addEnergy(6.0f, 1.0);
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("valeriy_c6_cd", "valeriy", true, false, Element.ELECTRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).critDmg(0.45));
                }
            }
            case "vesna" -> {
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vesna_c2_dmg", "vesna", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.25));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vesna_c6_cd", "vesna", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).critDmg(0.45));
                }
            }
            // === FONTAINE ===
            case "arlecchino" -> {
                // Authentic Arlecchino E applies Blood-Debt Directive onto hit foes (CA absorbs for 65%/130% BoL & Masque infusion)!
                // Do NOT auto-grant 85% BoL on cast!
            }
            case "clorinde" -> {
                g.addBondOfLife("clorinde", 55);
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("clorinde_a4_cr", "clorinde", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 300).critRate(0.20));
                }
            }
            case "navia" -> {
                actor.infusionTicks = Math.max(actor.infusionTicks, 80); // 4s un-overridable Geo infusion!
                // Consumes Crystal Shrapnel after firing (A4 also grants +20% ATK per Pyro/Hydro/Electro/Cryo ally up to 40%!)
                int pech = Math.min(2, countPechElements(data));
                if (actor.hasA4Passive() && pech > 0) {
                    g.putMod(new GcsimBuffEngine.TimedMod("navia_a4_atk", "navia", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(pech * 0.20));
                }
                g.setStacks("navia_shrapnel", "navia", 0, 6);
            }
            case "wriothesley" -> {
                // A4 Prosecution Edict stacks +6% ATK up to 5x (+30% ATK) & Gracious Rebuke if <60% HP!
                g.addStacks("wrio_a4", "wriothesley", 2, 5);
                g.putMod(new GcsimBuffEngine.TimedMod("wrio_a4_atk", "wriothesley", false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).atkPct(g.getStacks("wrio_a4") * 0.06));
                if (actor.currentHp < stats.maxHp() * 0.60) {
                    g.setStatus("wrio_rebuke", "wriothesley", 120);
                }
            }
            case "chevreuse" -> {
                // A4 Vertical Force Coordination: +1% ATK per 1k HP (up to +40% ATK for 30s!)
                if (actor.hasA4Passive()) {
                    double atk = Math.min(0.40, (stats.maxHp() * 2.0) * 0.01);
                    g.putMod(new GcsimBuffEngine.TimedMod("chevreuse_a4_atk", "chevreuse", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 600).atkPct(atk));
                }
                // Authentic Chevreuse C2 (Sniper Induced Explosion): Hold E triggers 2 extra chain-explosions!
                if (held && actor.constellation >= 2 && world != null && player != null) {
                    Vec3 blastPos = player.position().add(player.getLookAngle().scale(4.5));
                    AbilityVfxEngine.playShockwave(world, blastPos.x, blastPos.y + 0.5, blastPos.z, Element.PYRO, 4.8f, 0.42f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            net.minecraft.world.phys.AABB.ofSize(blastPos, 9.0, 4.0, 9.0),
                            e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, actor, stats, Element.PYRO,
                                stats.totalAtk(), 1.20, 1.0, 1.0f, "chevreuse_c2_chain", true, false, false, false);
                    }
                }
                // Authentic Chevreuse C4: consuming free Hold-E charges after Burst!
                if (actor.constellation >= 4 && g.getStacks("chevreuse_c4_free_e") > 0) {
                    g.addStacks("chevreuse_c4_free_e", "chevreuse", -1, 2);
                    actor.skillCooldownTicks = 0;
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("chevreuse_c6_pyro", "chevreuse", true, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.60));
                    g.putMod(new GcsimBuffEngine.TimedMod("chevreuse_c6_elec", "chevreuse", true, false, Element.ELECTRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.60));
                }
            }
            case "sigewinne" -> {
                g.addBondOfLife("sigewinne", 30);
                g.setStacks("sigewinne_convalescence", "sigewinne", 10, 10);
                if (actor.constellation >= 2 && player != null) {
                    GenshinAttachments.getAura(player).grantShield(Element.HYDRO, (float) (stats.maxHp() * 0.30), 200, "sigewinne");
                }
            }
            case "chiori" -> {
                if (actor.hasA1Passive()) {
                    actor.infusionTicks = Math.max(actor.infusionTicks, 100); // 5s Tailoring Geo infusion!
                }
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("chiori_a4_geo", "chiori", false, false, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(0.20));
                }
                // Authentic Chiori C6 (Sole Principle Pursuit): reduces Skill CD by 12s (to 4s)!
                if (actor.constellation >= 6) {
                    actor.skillCooldownTicks = Math.min(actor.skillCooldownTicks, 80);
                }
                // Authentic Chiori C4: enables extra Kinu doll follow-ups!
                if (actor.constellation >= 4) {
                    g.setStatus("chiori_kinu_active", "chiori", 200);
                }
            }
            case "lynette" -> {
                if (actor.constellation >= 6) {
                    actor.infusionTicks = Math.max(actor.infusionTicks, 120);
                    g.putMod(new GcsimBuffEngine.TimedMod("lynette_c6", "lynette", false, false, Element.ANEMO,
                            GcsimBuffEngine.AttackKind.ANY, 120).dmgBonus(0.20));
                }
            }
            case "lyney" -> {
                data.grantBowFastCharge("lyney", 2, 240); // Prop Mastery: faster Prop Arrow charges!
                int props = g.getStacks("lyney_props");
                if (props > 0 && player != null) {
                    float heal = (float) (stats.maxHp() * 0.20 * props);
                    PartyManager.healCharacter(player, actor, heal, false);
                    g.setStacks("lyney_props", "lyney", 0, 5);
                }
            }
            case "xianyun" -> {
                g.putMod(new GcsimBuffEngine.TimedMod("xianyun_a1_cr", "xianyun", true, false, null,
                        GcsimBuffEngine.AttackKind.PLUNGE, 400).critRate(0.10));
            }
            default -> {}
        }
    }

    /** Called on Elemental Burst cast for Nod-Krai, Natlan, and Fontaine kits! */
    public static void onBurstCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (cid) {
            case "mavuika" -> {
                g.setStatus("mavuika_crucible", "mavuika", 400); // 20s Kiongozi buff!
                g.setNightsoul("mavuika", actor.constellation >= 1 ? 140 : 100, actor.constellation >= 1 ? 140 : 100);
                g.addStacks("fighting_spirit", "mavuika", actor.constellation >= 1 ? 100 : 80, 200);
                g.putMod(new GcsimBuffEngine.TimedMod("mavuika_a4_party", "mavuika", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(actor.constellation >= 4 ? 0.50 : 0.40));
            }
            case "lanyan", "lan_yan" -> {
                // Authentic Lan Yan C4 ("With Drakefalcon's Blood-Pearls Adorned"): +60 EM to entire party for 12s!
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("lanyan_c4_em", "lan_yan", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(60.0));
                }
            }
            case "chevreuse" -> {
                // Authentic Chevreuse C4 (The Secret to Multi-Shot Techniques): Burst grants 2 zero-CD Hold Skills!
                if (actor.constellation >= 4) {
                    actor.skillCooldownTicks = 0;
                    g.setStacks("chevreuse_c4_free_e", "chevreuse", 2, 2);
                }
            }
            case "chiori" -> {
                // Authentic Chiori C2 (In Five Colors Dyed): Burst summons Kinu dolls attacking every 3s for 10s!
                if (actor.constellation >= 2) {
                    g.setStatus("chiori_kinu_active", "chiori", 200);
                }
            }
            case "charlotte" -> {
                // Authentic Charlotte C1: Burst grants additional party HoT heal!
                if (actor.constellation >= 1 && player != null) {
                    PartyManager.healEntireParty(player, (float) Math.max(2.0, stats.totalAtk() * 0.45), false);
                }
            }
            case "ororon" -> {
                if (actor.constellation >= 4) actor.addEnergy(8.0f, 1.0);
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("ororon_c6_atk", "ororon", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 180).atkPct(0.30));
                }
            }
            case "mizuki", "yumemizuki_mizuki" -> {
                if (actor.constellation >= 4) {
                    actor.addEnergy(5.0f, 1.0);
                    if (player != null) PartyManager.healEntireParty(player, (float) Math.max(1.5, stats.em() * 0.008), false);
                }
            }
            case "chasca" -> {
                if (actor.constellation >= 4) actor.addEnergy(6.0f, 1.0);
            }
            case "dahlia" -> {
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("dahlia_c4_ext", "dahlia", true, true, null,
                            GcsimBuffEngine.AttackKind.NORMAL, 300).dmgBonus(0.20));
                }
            }
            case "kachina" -> {
                if (actor.constellation >= 2) g.addNightsoul("kachina", 20, 100);
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("kachina_c4_def", "kachina", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).defPct(0.20));
                }
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("kachina_a1_geo", "kachina", false, false, Element.GEO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.20));
                }
            }
            case "varka" -> {
                if (actor.infusionTicks > 0) actor.infusionTicks += 46; // Exact gcsim +2.3s E extension!
            }
            case "jahoda" -> {
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("jahoda_a1_em", "jahoda", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(100.0));
                }
            }
            case "xianyun" -> {
                g.setStacks("xianyun_adeptal", "xianyun", 8, 8);
                // Jump height buff for party Plunge spam!
                if (player != null) {
                    player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.JUMP_BOOST, 320, 2, false, false));
                }
            }
            case "lynette" -> {
                int uniqueEls = countUniquePartyElements(data);
                double[] atkByEl = {0.0, 0.08, 0.12, 0.16, 0.20};
                g.putMod(new GcsimBuffEngine.TimedMod("lynette_a1_atk", "lynette", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).atkPct(atkByEl[Math.min(4, uniqueEls)]));
            }
            case "arlecchino" -> {
                // Clears remaining Bond of Life & resets Skill CD (heal bypasses Arlecchino combat immunity!)
                int bol = g.getBondOfLife("arlecchino");
                g.setBondOfLife("arlecchino", 0);
                actor.skillCooldownTicks = 0;
                if (actor.constellation >= 4) {
                    actor.burstCooldownTicks = Math.max(0, actor.burstCooldownTicks - 40);
                    actor.addEnergy(15.0f, 1.0);
                }
                if (player != null && bol > 0) {
                    PartyManager.healCharacter(player, actor, (float) (stats.maxHp() * (0.20 + bol * 0.002)), false, true);
                }
            }
            case "navia" -> g.addStacks("navia_shrapnel", "navia", 2, 6);
            case "skirk" -> {
                // Subtlety consumption handled by CharacterKitSpecialExecutorPart3 Dual Burst (Extinction vs Ruin)!
            }
            case "valeriy" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("valeriy_a4_rx", "valeriy", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(0.25));
                }
            }
            case "mitya" -> {
                if (actor.hasA4Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("mitya_a4_rx", "mitya", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(0.25));
                }
            }
            case "vodyanitsa" -> {
                if (actor.hasA4Passive()) {
                    double hpScale = Math.min(0.30, stats.maxHp() * 0.012);
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_a4_rx", "vodyanitsa", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(hpScale).healingBonus(0.15));
                }
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_c2_hp", "vodyanitsa", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).hpPct(0.25));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vodyanitsa_c6_dmg", "vodyanitsa", true, false, Element.HYDRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.40));
                }
            }
            case "gaming" -> {
                actor.skillCooldownTicks = 0;
                if (actor.constellation >= 2) {
                    g.putMod(new GcsimBuffEngine.TimedMod("gaming_c2_atk", "gaming", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 100).atkPct(0.20));
                }
            }
            default -> {}
        }
    }

    /** Called on Elemental Hit for target RES/DEF shreds & stack builders! */
    public static void onHitLanded(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                   AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind) {
        if (data == null || actor == null || targetAura == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (cid) {
            case "xilonen" -> {
                if (g.getNightsoul("xilonen") > 0) {
                    // Authentic gcsim Xilonen -36% RES shred for sampled elements (15s)!
                    for (Element pe : data.getPartyElements()) {
                        if (pe == Element.PYRO || pe == Element.HYDRO || pe == Element.CRYO
                                || pe == Element.ELECTRO || pe == Element.GEO) {
                            targetAura.applyNamedResShred("xilonen", pe, 0.36, 300);
                        }
                    }
                }
            }
            case "escoffier" -> {
                // Authentic gcsim Escoffier A4: -5%/10%/15%/55% Hydro & Cryo RES shred based on Hydro+Cryo count!
                int hc = countPartyElement(data, Element.HYDRO) + countPartyElement(data, Element.CRYO);
                double shred = hc >= 4 ? 0.55 : (hc == 3 ? 0.15 : (hc == 2 ? 0.10 : 0.05));
                targetAura.applyNamedResShred("escoffier", Element.HYDRO, shred, 240);
                targetAura.applyNamedResShred("escoffier", Element.CRYO, shred, 240);
            }
            case "durin" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                targetAura.applyNamedResShred("durin", Element.PYRO, hex ? 0.35 : 0.20, 160);
                if (actor.constellation >= 2) targetAura.applyDefShred("durin_c2", 0.25, 160);
            }
            case "sandrone" -> {
                if (data.polestarFieldTicks > 0 && !g.hasStatus("sandrone_pole_ext_icd")) {
                    g.setStatus("sandrone_pole_ext_icd", "sandrone", 60);
                    data.polestarFieldTicks = Math.min(360, data.polestarFieldTicks + 40); // +2s Polestar extension!
                }
            }
            case "flins" -> {
                if (actor.constellation >= 2) targetAura.applyNamedResShred("flins_c2", Element.ELECTRO, 0.25, 140);
            }
            case "linnea" -> {
                targetAura.applyNamedResShred("linnea", Element.GEO, 0.20, 200);
                if (actor.constellation >= 2) targetAura.applyDefShred("linnea_c2", 0.20, 200);
            }
            case "nicole" -> {
                boolean hex = com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                targetAura.applyNamedResShred("nicole", Element.PYRO, hex ? 0.30 : 0.20, 200);
                if (actor.constellation >= 2) targetAura.applyDefShred("nicole_c2", 0.20, 200);
            }
            case "wriothesley" -> {
                // Authentic Wriothesley C1 (Terror for the Evildoers): every 4th NA during E procs Gracious Rebuke
                // regardless of HP AND extends Icefang Rush duration by +4s!
                if (actor.constellation >= 1 && kind == GcsimBuffEngine.AttackKind.NORMAL && actor.infusionTicks > 0) {
                    int c1Hits = g.addStacks("wrio_c1_na", "wriothesley", 1, 4);
                    if (c1Hits >= 4) {
                        g.setStacks("wrio_c1_na", "wriothesley", 0, 4);
                        g.setStatus("wrio_rebuke", "wriothesley", 140);
                        actor.infusionTicks = Math.min(360, actor.infusionTicks + 80); // +4s E extension!
                    }
                }
                // Witch's Revelation — There Shall Be an Unveiling for Injustice: HP < 60% grants Luster Vaulting Fist (+30% HP heal on CA!)
                if (actor.currentHp < stats.maxHp() * 0.60 && !g.hasStatus("wrio_rebuke_cd")) {
                    g.setStatus("wrio_rebuke", "wriothesley", 140);
                    g.setStatus("wrio_rebuke_cd", "wriothesley", 100);
                }
                if (kind == GcsimBuffEngine.AttackKind.CHARGED && g.hasStatus("wrio_rebuke")) {
                    g.clearStatus("wrio_rebuke");
                    if (player != null) {
                        PartyManager.healCharacter(player, actor, (float) (stats.maxHp() * 0.30), false);
                    }
                }
            }
            case "furina" -> {
                // Authentic Furina C4 (They Know Not Life, Who Dwelt in the Netherworld): +4 Energy every 5s!
                if (actor.constellation >= 4 && !g.hasStatus("furina_c4_icd")) {
                    g.setStatus("furina_c4_icd", "furina", 100);
                    actor.addEnergy(4.0f, 1.0);
                }
                // Authentic Furina C6: up to 6 Hydro-infused NAs; Ousia hits heal entire party (+4% Max HP)!
                if (actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.NORMAL && g.getStacks("furina_c6_hits") > 0) {
                    g.addStacks("furina_c6_hits", "furina", -1, 6);
                    if (!data.furinaPneumaMode && player != null) {
                        PartyManager.healEntireParty(player, (float) Math.max(1.5, stats.maxHp() * 0.08), false);
                    }
                }
            }
            case "clorinde" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL && actor.infusionTicks > 0) {
                    g.addBondOfLife("clorinde", 35); // Swift Hunt pistols build 35% BoL up to 200%!
                    // Authentic Clorinde C1 (From This Day, I Pass the Candle's Shadow-Veil): 2 Nightvigil Shade strikes (1.2s ICD)!
                    if (actor.constellation >= 1 && world != null && player != null && !g.hasStatus("clorinde_c1_icd")) {
                        g.setStatus("clorinde_c1_icd", "clorinde", 24);
                        ElementalCombatEngine.dealRawReactionDamage(world, player, target, stats.totalAtk() * 0.60,
                                Element.ELECTRO, ReactionType.AGGRAVATE);
                    }
                }
            }
            case "mavuika" -> {
                if (actor.constellation >= 2) targetAura.applyDefShred("mavuika_c2", 0.20, 160);
                // Authentic Mavuika C6 ("Humanity's Name" Unbound): coordinated +180% ATK Pyro strike every 3s!
                if (actor.constellation >= 6 && world != null && player != null && g.getNightsoul("mavuika") > 0
                        && !g.hasStatus("mavuika_c6_icd")) {
                    g.setStatus("mavuika_c6_icd", "mavuika", 60);
                    ElementalCombatEngine.dealRawReactionDamage(world, player, target, stats.totalAtk() * 0.90,
                            Element.PYRO, ReactionType.OVERLOADED);
                }
            }
            case "citlali" -> {
                // Authentic Citlali C4 (Death Defier's Spirit Skull): bonus Obsidian skull AoE + 8 Energy every 8s!
                if (actor.constellation >= 4 && world != null && player != null && !g.hasStatus("citlali_c4_icd")) {
                    g.setStatus("citlali_c4_icd", "citlali", 160);
                    actor.addEnergy(8.0f, 1.0);
                    ElementalCombatEngine.dealRawReactionDamage(world, player, target, stats.em() * 0.018,
                            Element.CRYO, ReactionType.MELT);
                }
            }
            case "emilie" -> {
                if (actor.constellation >= 2) targetAura.applyNamedResShred("emilie_c2", Element.DENDRO, 0.30, 200);
            }
            case "kinich" -> {
                if (actor.constellation >= 2) targetAura.applyNamedResShred("kinich_c2", Element.DENDRO, 0.30, 120);
            }
            case "lyney" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    g.addStacks("lyney_props", "lyney", 1, 5);
                    if (actor.constellation >= 4) targetAura.applyNamedResShred("lyney_c4", Element.PYRO, 0.20, 120);
                }
            }
            case "sigewinne" -> {
                if (actor.constellation >= 2) targetAura.applyNamedResShred("sigewinne_c2", Element.HYDRO, 0.35, 160);
            }
            case "arlecchino" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL && g.getBondOfLife("arlecchino") >= 30) {
                    g.addBondOfLife("arlecchino", -7); // Consumes 7.5% BoL per NA hit & reduces Skill CD by 0.8s!
                    actor.skillCooldownTicks = Math.max(0, actor.skillCooldownTicks - 16);
                }
            }
            case "navia" -> {
                if (actor.constellation >= 4 && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("navia_c4", Element.GEO, 0.20, 160);
                }
            }
            case "anastasya" -> {
                // Authentic A4 Eternal Frost Crown: Burst shreds -20% Cryo RES for 10s!
                if (actor.hasA4Passive() && kind == GcsimBuffEngine.AttackKind.BURST) {
                    targetAura.applyNamedResShred("anastasya_a4", Element.CRYO, 0.20, 200);
                }
            }
            case "danica" -> {
                if (actor.hasA1Passive() && hitElement == Element.ELECTRO && kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    g.addStacks("danica_a1", "danica", 1, 5);
                }
            }
            default -> {}
        }

        // Authentic Lan Yan C2 ("Dance Fabrics"): while Swallow-Wisp Shield is active, Normal Attack damage
        // regenerates 40% of the shield's Max HP (up to original Max HP, 2.0s = 40-tick ICD)!
        if (kind == GcsimBuffEngine.AttackKind.NORMAL && player != null && data.isInParty("lan_yan")
                && !g.hasStatus("lanyan_c2_icd")) {
            CharacterInstance ly = data.roster.get("lan_yan");
            AuraState pAura = GenshinAttachments.getAura(player);
            if (ly != null && ly.constellation >= 2 && pAura.hasShield()
                    && "lan_yan".equals(pAura.getShieldOwnerCharId())
                    && pAura.getShieldHp() < pAura.getShieldMaxHp() - 0.01f) {
                float restored = pAura.regenerateShield(pAura.getShieldMaxHp() * 0.40f);
                if (restored > 0.01f) {
                    g.setStatus("lanyan_c2_icd", "lan_yan", 40); // 2.0s ICD!
                    if (world != null) {
                        AbilityVfxEngine.playShieldDome(world, player, pAura.getShieldElement(), 2.2f);
                    }
                    PartyManager.syncToClientThrottled(player, 2);
                }
            }
        }

        // Authentic Chiori C2/C4 Kinu Automaton Doll coordinated Geo strike (3s ICD while active)!
        if (data.isInParty("chiori") && g.hasStatus("chiori_kinu_active") && !g.hasStatus("chiori_kinu_icd")
                && world != null && player != null) {
            CharacterInstance chi = data.roster.get("chiori");
            if (chi != null && chi.constellation >= 2) {
                g.setStatus("chiori_kinu_icd", "chiori", 60);
                ComputedStats cSt = data.computeStats(chi);
                ElementalCombatEngine.dealRawReactionDamage(world, player, target, (cSt.totalDef() * 0.85 + cSt.totalAtk() * 0.35),
                        Element.GEO, ReactionType.CRYSTALLIZE);
            }
        }

        // Ororon A1 Nightshade Synesthesia: off-field Electro strike when Nightsoul / Electro-Charged hits!
        if (data.isInParty("ororon") && !"ororon".equals(cid) && g.getNightsoul("ororon") >= 10
                && !g.hasStatus("ororon_a1_icd")) {
            CharacterInstance oro = data.roster.get("ororon");
            if (oro != null && oro.hasA1Passive()) {
                g.setStatus("ororon_a1_icd", "ororon", 36); // 1.8s ICD
                g.addNightsoul("ororon", -10, 100);
                ComputedStats oSt = data.computeStats(oro);
                ElementalCombatEngine.dealRawReactionDamage(world, player, target, oSt.totalAtk() * 1.40 * 0.35,
                        Element.ELECTRO, ReactionType.ELECTRO_CHARGED);
            }
        }
    }

    /** Called on Elemental Reactions for Nod-Krai / Natlan / Fontaine reaction passives! */
    public static void onReaction(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                  CharacterInstance actor, AuraState targetAura, ReactionType reaction, Element el) {
        if (data == null || targetAura == null) return;
        var g = data.gcsim;

        // Citlali A1 Mamaloaco's Frigid Rain: Melt or Freeze shreds -20% Pyro & Hydro RES for 12s (-40% at C2)!
        if ((reaction == ReactionType.MELT || reaction == ReactionType.FROZEN) && data.isInParty("citlali")) {
            CharacterInstance cit = data.roster.get("citlali");
            double shred = (cit != null && cit.constellation >= 2) ? 0.40 : 0.20;
            targetAura.applyNamedResShred("citlali", Element.PYRO, shred, 240);
            targetAura.applyNamedResShred("citlali", Element.HYDRO, shred, 240);
        }
        // Navia: Crystallize / Lunar-Crystallize grants +1 Crystal Shrapnel (up to 6)!
        if (reaction == ReactionType.CRYSTALLIZE && data.isInParty("navia")) {
            g.addStacks("navia_shrapnel", "navia", 1, 6);
        }
        // Neuvillette A1 Past Draconic Glories: any Hydro reaction grants Draconic stack (up to 3)!
        if (data.isInParty("neuvillette") && (reaction == ReactionType.VAPORIZE || reaction == ReactionType.FROZEN
                || reaction == ReactionType.ELECTRO_CHARGED || reaction == ReactionType.BLOOM
                || reaction == ReactionType.SWIRL || reaction == ReactionType.CRYSTALLIZE)) {
            g.addStacks("neuv_draconic", "neuvillette", 1, 3);
        }
        // Clorinde A1: Electro reactions stack up to 3x (+20% ATK flat NA/Burst bonus)!
        if (data.isInParty("clorinde") && (reaction == ReactionType.ELECTRO_CHARGED || reaction == ReactionType.OVERLOADED
                || reaction == ReactionType.SUPERCONDUCT || reaction == ReactionType.QUICKEN
                || reaction == ReactionType.AGGRAVATE || reaction == ReactionType.HYPERBLOOM)) {
            g.addStacks("clorinde_a1", "clorinde", 1, 3);
        }
        // Varka A4: Swirl stacks +7.5% DMG (+13.1% with Hexerei Secret Rite, up to 4 stacks!) + -2s Skill CD on Swirl!
        if (reaction == ReactionType.SWIRL && data.isInParty("varka")) {
            g.addStacks("varka_a4", "varka", 1, 4);
            if (com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(data)) {
                CharacterInstance vk = data.roster.get("varka");
                if (vk != null) vk.skillCooldownTicks = Math.max(0, vk.skillCooldownTicks - 40);
            }
        }
        // Superconduct / Stellar-Conduct Vanguard buffs (Eula / Mika / Freminet / Alyosha / Witch's Revelation!)
        if (reaction == ReactionType.SUPERCONDUCT) {
            for (String scId : new String[]{"eula", "mika", "freminet"}) {
                if (data.isInParty(scId)) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sc_vanguard_phys_" + scId, scId, true, false, Element.PHYSICAL,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.25));
                    g.putMod(new GcsimBuffEngine.TimedMod("sc_vanguard_cryo_" + scId, scId, true, false, Element.CRYO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.25));
                }
            }
        }
        // Skirk A1: Frozen/Superconduct/Cryo-Swirl/Cryo-Crystallize generates Serpent's Subtlety (+8)!
        if (data.isInParty("skirk") && (reaction == ReactionType.FROZEN || reaction == ReactionType.SUPERCONDUCT
                || reaction == ReactionType.SWIRL || reaction == ReactionType.CRYSTALLIZE)) {
            g.addStacks("skirk_subtlety", "skirk", 8, 100);
        }
        // Ororon: Electro-Charged restores Nightsoul!
        if (reaction == ReactionType.ELECTRO_CHARGED && data.isInParty("ororon")) {
            g.addNightsoul("ororon", 15, 100);
        }
        // Freminet A4 (Parallel Condensers) + C4 (+18% ATK) + C6 (+12% CD x3) on Shatter/Superconduct/Frozen!
        if ((reaction == ReactionType.SHATTER || reaction == ReactionType.SUPERCONDUCT || reaction == ReactionType.FROZEN)
                && data.isInParty("freminet")) {
            g.setStatus("freminet_a4_shatter", "freminet", 100);
            CharacterInstance frem = data.roster.get("freminet");
            if (frem != null) {
                if (frem.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("freminet_c4_atk", "freminet", false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 120).atkPct(0.18));
                }
                if (frem.constellation >= 6) {
                    g.addStacks("freminet_c6", "freminet", 1, 3);
                }
            }
        }
        // Authentic Chevreuse C1 (Stable Front Line's Resolve): Overloaded restores +6 Energy to active ally (10s ICD)!
        if (reaction == ReactionType.OVERLOADED && data.isInParty("chevreuse") && !g.hasStatus("chevreuse_c1_icd")) {
            CharacterInstance chev = data.roster.get("chevreuse");
            CharacterInstance active = data.getActiveCharacter();
            if (chev != null && chev.constellation >= 1 && active != null && !"chevreuse".equals(active.characterId)) {
                g.setStatus("chevreuse_c1_icd", "chevreuse", 200);
                active.addEnergy(6.0f, 1.0);
            }
        }
        // Vesna A1 (Breeze of Renewal) + A4 (First Thaw): Swirl heals party, grants +80 EM & shreds -20% Swirled RES!
        if (reaction == ReactionType.SWIRL && data.isInParty("vesna")) {
            CharacterInstance ves = data.roster.get("vesna");
            if (ves != null) {
                if (ves.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("vesna_a1_em", "vesna", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).em(80.0));
                    if (player != null && !g.hasStatus("vesna_a1_heal_icd")) {
                        g.setStatus("vesna_a1_heal_icd", "vesna", 40);
                        PartyManager.healEntireParty(player, (float) Math.max(1.2, data.computeStats(ves).totalAtk() * 0.14), false);
                    }
                }
                if (ves.hasA4Passive() && el != null && el != Element.ANEMO && el != Element.PHYSICAL) {
                    targetAura.applyNamedResShred("vesna_a4", el, 0.20, 200);
                }
            }
        }
        // Nefer A1 (Desert Dew): Bloom / Lunar-Bloom grants +100 EM & +20% Dendro DMG for 10s!
        if (reaction == ReactionType.BLOOM && data.isInParty("nefer")) {
            CharacterInstance nef = data.roster.get("nefer");
            if (nef != null && nef.hasA1Passive()) {
                g.putMod(new GcsimBuffEngine.TimedMod("nefer_a1_dew", "nefer", false, false, Element.DENDRO,
                        GcsimBuffEngine.AttackKind.ANY, 200).em(100.0).dmgBonus(0.20));
            }
        }
        // Prune A1: Swirl grants +20% Healing Bonus for 10s!
        if (reaction == ReactionType.SWIRL && data.isInParty("prune")) {
            g.putMod(new GcsimBuffEngine.TimedMod("prune_a1_heal", "prune", true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 200).healingBonus(0.20));
        }
        // Jahoda A1 (Hunter's Gust): Swirl grants +60 EM for 10s!
        if (reaction == ReactionType.SWIRL && data.isInParty("jahoda")) {
            g.putMod(new GcsimBuffEngine.TimedMod("jahoda_a1_swirl", "jahoda", true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 200).em(60.0));
        }
        // Illuga A4 (Steadfast Spear) & Linnea A1 (Faceted Sight) on Crystallize!
        if (reaction == ReactionType.CRYSTALLIZE) {
            if (data.isInParty("illuga")) {
                g.putMod(new GcsimBuffEngine.TimedMod("illuga_a4_dmg", "illuga", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.15));
            }
            if (data.isInParty("linnea")) {
                g.putMod(new GcsimBuffEngine.TimedMod("linnea_a1_geo", "linnea", false, false, Element.GEO,
                        GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.20));
            }
        }
        // Aino A1 (Modular Efficiency Protocol): Hydro reactions grant +20% Hydro DMG!
        if (data.isInParty("aino") && (reaction == ReactionType.VAPORIZE || reaction == ReactionType.ELECTRO_CHARGED
                || reaction == ReactionType.FROZEN || reaction == ReactionType.BLOOM)) {
            g.putMod(new GcsimBuffEngine.TimedMod("aino_a1_hydro", "aino", false, false, Element.HYDRO,
                    GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.20));
        }
        // Alyosha A1 (Arctic Conduit): Electro reactions grant +15% ER for 10s!
        if (data.isInParty("alyosha") && (reaction == ReactionType.SUPERCONDUCT
                || reaction == ReactionType.ELECTRO_CHARGED || reaction == ReactionType.OVERLOADED || reaction == ReactionType.AGGRAVATE)) {
            g.putMod(new GcsimBuffEngine.TimedMod("alyosha_a1_er", "alyosha", false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 200).erPct(0.15));
        }
        // Sandrone A1: Freeze/Melt grants +25% Automaton Skill DMG for 10s!
        if (data.isInParty("sandrone") && (reaction == ReactionType.FROZEN || reaction == ReactionType.MELT)) {
            g.putMod(new GcsimBuffEngine.TimedMod("sandrone_a1_auto", "sandrone", false, false, Element.CRYO,
                    GcsimBuffEngine.AttackKind.SKILL, 200).dmgBonus(0.25));
        }
        // Kinich A1: Burning/Burgeon restores +7 Nightsoul Cannon points (0.8s ICD)!
        if ((reaction == ReactionType.BURNING || reaction == ReactionType.BURGEON) && data.isInParty("kinich")
                && !g.hasStatus("kinich_a1_icd")) {
            g.setStatus("kinich_a1_icd", "kinich", 16);
            data.kinichNightsoulCannonPts = Math.min(20, data.kinichNightsoulCannonPts + 7);
        }
    }

    /** Called on character swap (e.g. Neuvillette C1 instant Past Draconic Glories stack on switch-in!). */
    public static void onCharacterSwap(ServerPlayer player, PlayerGenshinData data,
                                       CharacterInstance prev, CharacterInstance next) {
        if (data == null || next == null) return;
        if ("neuvillette".equals(next.characterId) && next.constellation >= 1) {
            data.gcsim.addStacks("neuv_draconic", "neuvillette", 1, 3);
        }
    }

    /** Called on party/character heal (e.g. Neuvillette C4 spawns a Sourcewater Droplet every 4s when healed!). */
    public static void onHeal(ServerPlayer player, PlayerGenshinData data, CharacterInstance target, float healAmount) {
        if (player == null || data == null || target == null || healAmount <= 0.05f) return;
        if ("neuvillette".equals(target.characterId) && target.constellation >= 4
                && !data.gcsim.hasStatus("neuv_c4_icd")) {
            data.gcsim.setStatus("neuv_c4_icd", "neuvillette", 80); // 4s ICD
            ServerLevel world = player.level();
            Vec3 pos = player.position().add(player.getLookAngle().scale(2.0));
            com.genshincraft.world.ElementalConstructAndProjectileManager.spawnPickup(
                    world, com.genshincraft.world.ElementalConstructAndProjectileManager.PickupKind.SOURCEWATER_DROPLET,
                    player.getUUID(), pos.x, player.getY() + 0.1, pos.z, 300);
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

    private static int countPechElements(PlayerGenshinData data) {
        int c = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            Element e = m.def().element();
            if (e == Element.PYRO || e == Element.HYDRO || e == Element.CRYO || e == Element.ELECTRO) c++;
        }
        return c;
    }

    private static int countUniquePartyElements(PlayerGenshinData data) {
        java.util.EnumSet<Element> set = java.util.EnumSet.noneOf(Element.class);
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null) set.add(m.def().element());
        }
        return set.size();
    }

    private static boolean isPureHydroCryoParty(PlayerGenshinData data) {
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            if (m.def().element() != Element.HYDRO && m.def().element() != Element.CRYO) return false;
        }
        return true;
    }
}
