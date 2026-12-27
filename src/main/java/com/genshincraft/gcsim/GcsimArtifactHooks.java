package com.genshincraft.gcsim;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.WeaponType;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Event-driven gcsim 2pc & 4pc Artifact Set hook engine covering ALL 55 Genshin Artifact Sets!
 * Wires into Skill cast, Burst cast, Elemental Hit, Reaction trigger, Healing, HP Change, Kill, Swap,
 * Crystallize pickup, and per-tick updates (Husk Curiosity, Ocean-Hued Clam Foam, Aubade off-field timer).
 */
public final class GcsimArtifactHooks {
    private GcsimArtifactHooks() {}

    /** Evaluates instantaneous per-hit 2pc & 4pc Artifact DMG/CRIT/Reaction/Lunar bonuses directly from gcsim! */
    public static GcsimBuffEngine.HitBonuses evaluatePerHit(
            PlayerGenshinData data,
            CharacterInstance actor,
            ComputedStats stats,
            LivingEntity target,
            AuraState targetAura,
            Element hitElement,
            GcsimBuffEngine.AttackKind kind,
            boolean isActorActive,
            boolean playerHasShield
    ) {
        if (stats == null || actor == null) return GcsimBuffEngine.HitBonuses.NONE;
        double dmg = 0.0, cr = 0.0, cd = 0.0, flat = 0.0, defIg = 0.0, react = 0.0, lunar = 0.0;
        var g = data != null ? data.gcsim : null;
        String cid = actor.characterId;

        // 2pc attack-tag bonuses not modeled as flat stats
        if (stats.activeTwoPieceSets().contains(ArtifactSet.GOLDEN_TROUPE) && kind == GcsimBuffEngine.AttackKind.SKILL) {
            dmg += 0.20;
        }
        if (stats.activeTwoPieceSets().contains(ArtifactSet.GAMBLER) && kind == GcsimBuffEngine.AttackKind.SKILL) {
            dmg += 0.20;
        }
        if (stats.activeTwoPieceSets().contains(ArtifactSet.MARTIAL_ARTIST)
                && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
            dmg += 0.15;
        }
        if (stats.activeTwoPieceSets().contains(ArtifactSet.LONG_NIGHTS_OATH) && kind == GcsimBuffEngine.AttackKind.PLUNGE) {
            dmg += 0.25;
        }
        if (stats.activeTwoPieceSets().contains(ArtifactSet.OBSIDIAN_CODEX)
                && ((g != null && g.getNightsoul(cid) > 0) || actor.infusionTicks > 0)) {
            dmg += 0.15; // Authentic gcsim Obsidian Codex 2pc: +15% DMG while in Nightsoul's Blessing!
        }

        // 4pc dynamic / conditional bonuses
        if (stats.hasFourPiece(ArtifactSet.GOLDEN_TROUPE) && kind == GcsimBuffEngine.AttackKind.SKILL) {
            dmg += isActorActive ? 0.25 : 0.50; // 20% 2pc + 25% 4pc + 25% off-field = 70% exact gcsim!
        }
        if (stats.hasFourPiece(ArtifactSet.GLADIATORS_FINALE) && kind == GcsimBuffEngine.AttackKind.NORMAL) {
            WeaponType wt = actor.def().weaponType();
            if (wt == WeaponType.SWORD || wt == WeaponType.CLAYMORE || wt == WeaponType.POLEARM) {
                dmg += 0.35;
            }
        }
        if (stats.hasFourPiece(ArtifactSet.WANDERERS_TROUPE) && kind == GcsimBuffEngine.AttackKind.CHARGED) {
            WeaponType wt = actor.def().weaponType();
            if (wt == WeaponType.BOW || wt == WeaponType.CATALYST) {
                dmg += 0.35;
            }
        }
        if (stats.hasFourPiece(ArtifactSet.RETRACING_BOLIDE) && playerHasShield
                && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
            dmg += 0.40;
        }
        if (stats.hasFourPiece(ArtifactSet.RESOLUTION_OF_SOJOURNER) && kind == GcsimBuffEngine.AttackKind.CHARGED) {
            cr += 0.30;
        }
        if (stats.hasFourPiece(ArtifactSet.BRAVE_HEART) && target != null
                && target.getHealth() > target.getMaxHealth() * 0.50f) {
            dmg += 0.30;
        }
        if (stats.hasFourPiece(ArtifactSet.BERSERKER) && actor.currentHp > 0.1f && actor.currentHp < stats.maxHp() * 0.70) {
            cr += 0.24;
        }
        if (stats.hasFourPiece(ArtifactSet.NIGHTTIME_WHISPERS) && hitElement == Element.GEO && playerHasShield) {
            dmg += 0.30; // +20% on Skill + 150% (= +30% extra -> +50% total Geo DMG) while shielded!
        }
        if (stats.hasFourPiece(ArtifactSet.FINALE_OF_DEEP_GALLERIES)
                && actor.currentEnergy <= 0.1f
                && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.BURST)) {
            dmg += 0.60; // Authentic 0-Energy Skirk / Deep Galleries +60% NA/Burst DMG!
        }
        if (stats.hasFourPiece(ArtifactSet.DISENCHANTMENT_IN_DEEP_SHADOW) && targetAura != null && targetAura.hasSuperconduct()) {
            cr += 0.16;
        }
        if (stats.hasFourPiece(ArtifactSet.AUBADE_OF_MORNINGSTAR_AND_MOON) && data != null) {
            boolean offFieldOrFresh = !isActorActive || (g != null && g.hasStatus("aubade_onfield_" + cid));
            if (offFieldOrFresh) {
                lunar += GcsimBuffEngine.getMoonsignLevel(data) >= 2 ? 0.60 : 0.20;
            }
        }
        if (stats.hasFourPiece(ArtifactSet.LONG_NIGHTS_OATH) && kind == GcsimBuffEngine.AttackKind.PLUNGE && g != null) {
            int stacks = g.getStacks("lno_stacks_" + cid);
            dmg += stacks * 0.15; // Up to 5 stacks = +75% Plunge DMG (+25% 2pc = +100%!)
        }
        if (stats.hasFourPiece(ArtifactSet.ECHOES_OF_AN_OFFERING) && kind == GcsimBuffEngine.AttackKind.NORMAL) {
            flat += stats.totalAtk() * 0.28; // Average expected 70% ATK proc!
        }
        if (stats.hasFourPiece(ArtifactSet.VOURUKASHAS_GLOW)
                && (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST)) {
            int stacks = g != null ? g.getStacks("vourukasha_" + cid) : 0;
            dmg += 0.10 + stacks * 0.08;
        }
        // Song of Days Past active party record charges (consumes 1 charge per hit, up to 5 hits!)
        if (g != null && g.getStacks("sodp_charges") > 0 && g.getAccum("sodp_bonus") > 0.05) {
            flat += g.getAccum("sodp_bonus");
            int left = g.addStacks("sodp_charges", "", -1, 5);
            if (left <= 0) g.setAccum("sodp_bonus", 0.0);
        }

        // Party-wide Gleaming Moon Lunar Reaction DMG (+10% per distinct Gleaming Moon buff active in party!)
        if (g != null) {
            int gleamTypes = 0;
            if (g.hasStatus("gleaming_devotion")) gleamTypes++;
            if (g.hasStatus("gleaming_intent")) gleamTypes++;
            if (gleamTypes > 0) lunar += gleamTypes * 0.10;
        }

        return new GcsimBuffEngine.HitBonuses(dmg, cr, cd, flat, defIg, react, lunar);
    }

    /** Called when a character casts their Elemental Skill. */
    public static void onSkillCast(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ComputedStats stats) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        if (stats.hasFourPiece(ArtifactSet.CRIMSON_WITCH)) {
            int st = g.addStacks("cw_stacks_" + cid, cid, 1, 3);
            g.putMod(new GcsimBuffEngine.TimedMod("cw_4pc_" + cid, cid, false, false, Element.PYRO,
                    GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(st * 0.075));
        }
        if (stats.hasFourPiece(ArtifactSet.HEART_OF_DEPTH)) {
            g.putMod(new GcsimBuffEngine.TimedMod("hod_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.NORMAL, 300).dmgBonus(0.30));
            g.putMod(new GcsimBuffEngine.TimedMod("hod_4pc_ca_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.CHARGED, 300).dmgBonus(0.30));
        }
        if (stats.hasFourPiece(ArtifactSet.MARTIAL_ARTIST)) {
            g.putMod(new GcsimBuffEngine.TimedMod("ma_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.NORMAL, 160).dmgBonus(0.25));
            g.putMod(new GcsimBuffEngine.TimedMod("ma_4pc_ca_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.CHARGED, 160).dmgBonus(0.25));
        }
        if (stats.hasFourPiece(ArtifactSet.NIGHTTIME_WHISPERS)) {
            g.putMod(new GcsimBuffEngine.TimedMod("nw_4pc_" + cid, cid, false, false, Element.GEO,
                    GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.20));
        }
        if (stats.hasFourPiece(ArtifactSet.SHIMENAWAS_REMINISCENCE) && actor.currentEnergy >= 15.0f) {
            actor.currentEnergy -= 15.0f;
            g.putMod(new GcsimBuffEngine.TimedMod("shim_4pc_na_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.NORMAL, 200).dmgBonus(0.50));
            g.putMod(new GcsimBuffEngine.TimedMod("shim_4pc_ca_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.CHARGED, 200).dmgBonus(0.50));
            g.putMod(new GcsimBuffEngine.TimedMod("shim_4pc_pl_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.PLUNGE, 200).dmgBonus(0.50));
        }
        if (stats.hasFourPiece(ArtifactSet.OBSIDIAN_CODEX)
                && (GcsimBuffEngine.isNightsoulChar(cid) || actor.infusionTicks > 0)) {
            g.putMod(new GcsimBuffEngine.TimedMod("obsidian_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).critRate(0.40));
        }
        // Scholar 4pc: Skill Energy particles restore +3 bonus Energy to Bow & Catalyst party members (3s ICD)!
        if (!g.hasStatus("scholar_icd_" + cid)) {
            boolean hasScholar = false;
            for (int i = 0; i < 4; i++) {
                CharacterInstance m = data.getPartyCharacter(i);
                if (m != null && data.computeStats(m).hasFourPiece(ArtifactSet.SCHOLAR)) {
                    hasScholar = true;
                    break;
                }
            }
            if (hasScholar) {
                g.setStatus("scholar_icd_" + cid, cid, 60);
                for (int i = 0; i < 4; i++) {
                    CharacterInstance m = data.getPartyCharacter(i);
                    if (m != null && (m.def().weaponType() == WeaponType.BOW || m.def().weaponType() == WeaponType.CATALYST)) {
                        m.addEnergy(3.0f, 1.0);
                    }
                }
            }
        }
        if (stats.hasFourPiece(ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY)) {
            int st = g.addStacks("whimsy_" + cid, cid, 1, 3);
            g.putMod(new GcsimBuffEngine.TimedMod("whimsy_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).dmgBonus(st * 0.18));
        }
        if (stats.hasFourPiece(ArtifactSet.CELESTIAL_GIFT) && GcsimBuffEngine.isHexereiChar(cid)) {
            boolean secretRite = GcsimBuffEngine.hasHexereiSecretRite(data);
            double bonus = secretRite ? 0.40 : 0.20;
            g.putMod(new GcsimBuffEngine.TimedMod("celestial_gift_el", cid, true, false, actor.def().element(),
                    GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(bonus));
            if (secretRite && data.getActiveCharacter() != null && data.getActiveCharacter().def().element() != actor.def().element()) {
                g.putMod(new GcsimBuffEngine.TimedMod("celestial_gift_act", cid, true, false, data.getActiveCharacter().def().element(),
                        GcsimBuffEngine.AttackKind.ANY, 400).dmgBonus(0.40));
            }
        }
    }

    /** Called when a character casts their Elemental Burst. */
    public static void onBurstCast(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ComputedStats stats) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        if (stats.hasFourPiece(ArtifactSet.NOBLESSE_OBLIGE)) {
            g.putMod(new GcsimBuffEngine.TimedMod("noblesse_4pc_party", cid, true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.20));
        }
        if (stats.hasFourPiece(ArtifactSet.MAIDEN_BELOVED)) {
            g.putMod(new GcsimBuffEngine.TimedMod("maiden_4pc_party", cid, true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 200).healingBonus(0.20));
        }
        if (stats.hasFourPiece(ArtifactSet.VERMILLION_HEREAFTER)) {
            g.setStatus("vermillion_burst_" + cid, cid, 320); // 16s Nascent Light
            g.setStacks("vermillion_stacks_" + cid, cid, 0, 4);
            g.putMod(new GcsimBuffEngine.TimedMod("vermillion_base_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 320).atkPct(0.08));
        }
        if (stats.hasFourPiece(ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY)) {
            int st = g.addStacks("whimsy_" + cid, cid, 1, 3);
            g.putMod(new GcsimBuffEngine.TimedMod("whimsy_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).dmgBonus(st * 0.18));
        }
    }

    /** Called after any elemental/physical hit lands on a target. */
    public static void onHitLanded(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                   AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;

        // Tenacity of the Millelith 4pc: Skill hit (even off-field!) grants party +20% ATK & +30% Shield for 3s!
        if (kind == GcsimBuffEngine.AttackKind.SKILL && stats.hasFourPiece(ArtifactSet.TENACITY_OF_THE_MILLELITH)) {
            g.putMod(new GcsimBuffEngine.TimedMod("tenacity_4pc_party", cid, true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 60).atkPct(0.20).shieldStrength(0.30));
        }
        // Deepwood Memories 4pc: Skill or Burst hit shreds -30% Dendro RES for 8s (gcsim value)!
        if ((kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST)
                && stats.hasFourPiece(ArtifactSet.DEEPWOOD_MEMORIES) && targetAura != null) {
            targetAura.applyNamedResShred("deepwood", Element.DENDRO, 0.30, 160);
        }
        // Pale Flame 4pc: Skill hit stacks +9% ATK (×2 = +18% ATK + +25% extra Physical DMG!)
        if (kind == GcsimBuffEngine.AttackKind.SKILL && stats.hasFourPiece(ArtifactSet.PALE_FLAME)) {
            int st = g.addStacks("pf_stacks_" + cid, cid, 1, 2);
            g.putMod(new GcsimBuffEngine.TimedMod("pf_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 140).atkPct(st * 0.09));
            if (st >= 2) {
                g.putMod(new GcsimBuffEngine.TimedMod("pf_4pc_phys_" + cid, cid, false, false, Element.PHYSICAL,
                        GcsimBuffEngine.AttackKind.ANY, 140).dmgBonus(0.25));
            }
        }
        // Husk of Opulent Dreams 4pc: Geo hit grants Curiosity stack (up to 4: +24% DEF & +24% Geo DMG!)
        if (hitElement == Element.GEO && stats.hasFourPiece(ArtifactSet.HUSK_OF_OPULENT_DREAMS)) {
            int st = g.addStacks("husk_curiosity_" + cid, cid, 1, 4);
            g.putMod(new GcsimBuffEngine.TimedMod("husk_def_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).defPct(st * 0.06));
            g.putMod(new GcsimBuffEngine.TimedMod("husk_geo_" + cid, cid, false, false, Element.GEO,
                    GcsimBuffEngine.AttackKind.ANY, 120).dmgBonus(st * 0.06));
        }
        // Nymph's Dream 4pc: stacks Mirrored Nymph (1/2/3+ -> 7%/16%/25% ATK & 4%/9%/15% Hydro DMG!)
        if (stats.hasFourPiece(ArtifactSet.NYMPHS_DREAM)) {
            int st = g.addStacks("nymph_" + cid, cid, 1, 3);
            double atk = st >= 3 ? 0.25 : (st == 2 ? 0.16 : 0.07);
            double hyd = st >= 3 ? 0.15 : (st == 2 ? 0.09 : 0.04);
            g.putMod(new GcsimBuffEngine.TimedMod("nymph_atk_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 160).atkPct(atk));
            g.putMod(new GcsimBuffEngine.TimedMod("nymph_hyd_" + cid, cid, false, false, Element.HYDRO,
                    GcsimBuffEngine.AttackKind.ANY, 160).dmgBonus(hyd));
        }
        // Desert Pavilion Chronicle 4pc: Charged Attack grants +40% NA/CA/Plunge DMG for 15s!
        if (kind == GcsimBuffEngine.AttackKind.CHARGED && stats.hasFourPiece(ArtifactSet.DESERT_PAVILION)) {
            g.putMod(new GcsimBuffEngine.TimedMod("dpc_na_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.NORMAL, 300).dmgBonus(0.40));
            g.putMod(new GcsimBuffEngine.TimedMod("dpc_ca_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.CHARGED, 300).dmgBonus(0.40));
            g.putMod(new GcsimBuffEngine.TimedMod("dpc_pl_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.PLUNGE, 300).dmgBonus(0.40));
        }
        // Long Night's Oath 4pc: Plunge/CA/Skill builds Radiance stacks (up to 5 = +75% Plunge DMG!)
        if ((kind == GcsimBuffEngine.AttackKind.PLUNGE || kind == GcsimBuffEngine.AttackKind.CHARGED
                || kind == GcsimBuffEngine.AttackKind.SKILL) && stats.hasFourPiece(ArtifactSet.LONG_NIGHTS_OATH)) {
            int add = kind == GcsimBuffEngine.AttackKind.PLUNGE ? 1 : 2;
            g.addStacks("lno_stacks_" + cid, cid, add, 5);
            g.setStatus("lno_dur_" + cid, cid, 120);
        }
        // Silken Moon's Serenade 4pc (Nod-Krai!): Elemental DMG grants party +60/120 EM & Gleaming Moon Devotion (+10% Lunar DMG!)
        if (hitElement != Element.PHYSICAL && stats.hasFourPiece(ArtifactSet.SILKEN_MOONS_SERENADE)) {
            int ml = GcsimBuffEngine.getMoonsignLevel(data);
            if (ml > 0) {
                double emGrant = ml >= 2 ? 120.0 : 60.0;
                g.putMod(new GcsimBuffEngine.TimedMod("silken_moon_em", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 160).em(emGrant));
                g.setStatus("gleaming_devotion", cid, 160);
            }
        }
        // A Day Carved From Rising Winds 4pc (Hexerei!): Attacks grant +25% ATK (+20% CRIT Rate for Hexerei!) for 6s!
        if (stats.hasFourPiece(ArtifactSet.A_DAY_CARVED_FROM_RISING_WINDS)) {
            double bonusCr = GcsimBuffEngine.isHexereiChar(cid) ? 0.20 : 0.0;
            g.putMod(new GcsimBuffEngine.TimedMod("rising_winds_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).atkPct(0.25).critRate(bonusCr));
        }
    }

    /** Called whenever ANY Elemental Reaction triggers! */
    public static void onReaction(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                  CharacterInstance actor, ComputedStats stats, AuraState targetAura,
                                  ReactionType reaction, Element triggerEl, Element otherEl, boolean isLunar) {
        if (data == null || actor == null || stats == null) return;
        String cid = actor.characterId;
        var g = data.gcsim;
        boolean isActive = (actor == data.getActiveCharacter());

        // Viridescent Venerer 4pc: Swirl shreds -40% RES (authentic gcsim!) for 10s!
        if (reaction == ReactionType.SWIRL && stats.hasFourPiece(ArtifactSet.VIRIDESCENT_VENERER)
                && targetAura != null && otherEl != null) {
            targetAura.applyNamedResShred("vv", otherEl, 0.40, 200);
        }
        // Thundering Fury 4pc: Electro reaction reduces Skill CD by 1s (0.8s ICD)!
        if (stats.hasFourPiece(ArtifactSet.THUNDERING_FURY) && !g.hasStatus("tf_icd_" + cid)
                && (reaction == ReactionType.OVERLOADED || reaction == ReactionType.ELECTRO_CHARGED
                || reaction == ReactionType.SUPERCONDUCT || reaction == ReactionType.HYPERBLOOM
                || reaction == ReactionType.AGGRAVATE || reaction == ReactionType.QUICKEN)) {
            g.setStatus("tf_icd_" + cid, cid, 16);
            actor.skillCooldownTicks = Math.max(0, actor.skillCooldownTicks - 20);
        }
        // Instructor 4pc: On-field reaction grants entire party +120 EM for 8s!
        if (isActive && stats.hasFourPiece(ArtifactSet.INSTRUCTOR)) {
            g.putMod(new GcsimBuffEngine.TimedMod("instructor_4pc_party", cid, true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 160).em(120.0));
        }
        // Gilded Dreams 4pc: Reaction grants +14% ATK per same-element ally & +50 EM per different-element ally (8s)!
        if (stats.hasFourPiece(ArtifactSet.GILDED_DREAMS) && !g.hasStatus("gd_icd_" + cid)) {
            g.setStatus("gd_icd_" + cid, cid, 160);
            int same = 0, diff = 0;
            for (int i = 0; i < 4; i++) {
                CharacterInstance m = data.getPartyCharacter(i);
                if (m == null || m == actor) continue;
                if (m.def().element() == actor.def().element()) same++;
                else diff++;
            }
            g.putMod(new GcsimBuffEngine.TimedMod("gilded_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 160).atkPct(same * 0.14).em(diff * 50.0));
        }
        // Scroll of the Hero of Cinder City 4pc: Party +12% (+40% total if Nightsoul character!) DMG for BOTH elements for 15-20s!
        if (stats.hasFourPiece(ArtifactSet.SCROLL_OF_CINDER_CITY)) {
            boolean ns = GcsimBuffEngine.isNightsoulChar(cid);
            double bonus = ns ? 0.40 : 0.12;
            int dur = ns ? 400 : 300;
            if (triggerEl != null && triggerEl != Element.PHYSICAL) {
                g.putMod(new GcsimBuffEngine.TimedMod("cinder_" + triggerEl.id(), cid, true, false, triggerEl,
                        GcsimBuffEngine.AttackKind.ANY, dur).dmgBonus(bonus));
            }
            if (otherEl != null && otherEl != Element.PHYSICAL && otherEl != triggerEl) {
                g.putMod(new GcsimBuffEngine.TimedMod("cinder_" + otherEl.id(), cid, true, false, otherEl,
                        GcsimBuffEngine.AttackKind.ANY, dur).dmgBonus(bonus));
            }
            // Also restores 6 Energy on Nightsoul Burst!
            if (ns && !g.hasStatus("cinder_energy_icd_" + cid)) {
                g.setStatus("cinder_energy_icd_" + cid, cid, 240);
                actor.addEnergy(6.0f, 1.0);
            }
        }
        // Night of the Sky's Unveiling 4pc (Nod-Krai!): On-field Lunar reaction grants +15%/30% CR & Gleaming Moon Intent (+10% Lunar DMG)!
        if (isLunar && isActive && stats.hasFourPiece(ArtifactSet.NIGHT_OF_THE_SKYS_UNVEILING)) {
            int ml = GcsimBuffEngine.getMoonsignLevel(data);
            double cr = ml >= 2 ? 0.30 : (ml == 1 ? 0.15 : 0.0);
            if (cr > 0) {
                g.putMod(new GcsimBuffEngine.TimedMod("skys_unveiling_cr_" + cid, cid, false, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 80).critRate(cr));
                g.setStatus("gleaming_intent", cid, 80);
            }
        }
        // Heart of the Furnace 4pc: Reaction grants +12% ATK & +50% party Reaction DMG for 12s!
        if (stats.hasFourPiece(ArtifactSet.HEART_OF_THE_FURNACE)) {
            g.putMod(new GcsimBuffEngine.TimedMod("furnace_atk_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 240).atkPct(0.12));
            g.putMod(new GcsimBuffEngine.TimedMod("furnace_rx_party", cid, true, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 240).reactionDmgBonus(0.50));
        }
        // Scarlet Proof 4pc: Swirl grants +16% CRIT Rate & +40% Swirl DMG for 10s!
        if (reaction == ReactionType.SWIRL && stats.hasFourPiece(ArtifactSet.SCARLET_PROOF)) {
            g.putMod(new GcsimBuffEngine.TimedMod("scarlet_proof_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 200).critRate(0.16).reactionDmgBonus(0.40));
        }
    }

    /** Called on party healing — drives Ocean-Hued Clam (Sea-Dyed Foam) & Song of Days Past! */
    public static void onPartyHeal(ServerPlayer player, PlayerGenshinData data, float healAmount) {
        if (data == null || healAmount <= 0.05f) return;
        var g = data.gcsim;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            ComputedStats st = data.computeStats(m);
            if (st.hasFourPiece(ArtifactSet.OCEAN_HUED_CLAM)) {
                if (!g.hasStatus("clam_bubble_" + m.characterId) && !g.hasStatus("clam_icd_" + m.characterId)) {
                    g.setStatus("clam_bubble_" + m.characterId, m.characterId, 60); // 3.0s bubble accumulation!
                    g.setAccum("clam_heal_" + m.characterId, 0.0);
                    if (player != null && player.level() != null) {
                        ServerLevel sw = player.level();
                        net.minecraft.world.phys.Vec3 bPos = oceanClamShoulderPos(player);
                        com.genshincraft.sound.GenshinSounds.playOceanClamBubbleSpawn(sw, bPos);
                        GenshinNetworking.broadcastSkillVfx(sw,
                                GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_SPAWN,
                                bPos.x, bPos.y, bPos.z, 0f, 0f, 0.72f, 3.0f, 0x98EEFF, player.getId());
                        sw.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                                bPos.x, bPos.y, bPos.z, 6, 0.18, 0.18, 0.18, 0.02);
                        sw.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0x98EEFF, 1.25f),
                                bPos.x, bPos.y, bPos.z, 6, 0.20, 0.20, 0.20, 0.02);
                    }
                }
                if (g.hasStatus("clam_bubble_" + m.characterId)) {
                    g.addAccum("clam_heal_" + m.characterId, healAmount, 60.0);
                }
            }
            if (st.hasFourPiece(ArtifactSet.SONG_OF_DAYS_PAST)) {
                g.addAccum("sodp_heal_" + m.characterId, healAmount, 30.0);
                if (!g.hasStatus("sodp_record_" + m.characterId)) {
                    g.setStatus("sodp_record_" + m.characterId, m.characterId, 120); // 6.0s recording!
                }
            }
        }
    }

    /** Called whenever active/party HP increases or decreases — drives Marechaussee Hunter (+36% CR) & Vermillion Hereafter (+66% ATK)! */
    public static void onHpChanged(PlayerGenshinData data, CharacterInstance ci, boolean decreased) {
        if (data == null || ci == null) return;
        ComputedStats st = data.computeStats(ci);
        String cid = ci.characterId;
        var g = data.gcsim;

        if (st.hasFourPiece(ArtifactSet.MARECHAUSSEE_HUNTER)) {
            int stacks = g.addStacks("mh_stacks_" + cid, cid, 1, 3);
            g.putMod(new GcsimBuffEngine.TimedMod("mh_4pc_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 100).critRate(stacks * 0.12));
        }
        if (decreased && st.hasFourPiece(ArtifactSet.VERMILLION_HEREAFTER) && g.hasStatus("vermillion_burst_" + cid)) {
            int stacks = g.addStacks("vermillion_stacks_" + cid, cid, 1, 4);
            g.putMod(new GcsimBuffEngine.TimedMod("vermillion_stack_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, g.getStatusTicks("vermillion_burst_" + cid)).atkPct(stacks * 0.10));
        }
        if (decreased && st.hasFourPiece(ArtifactSet.VOURUKASHAS_GLOW)) {
            g.addStacks("vourukasha_" + cid, cid, 1, 5);
        }
    }

    /** Called when player picks up a Crystallize shard — drives Archaic Petra 4pc (+35% Elemental DMG for 10s)! */
    public static void onCrystallizePickup(PlayerGenshinData data, Element shardElement) {
        if (data == null || shardElement == null || shardElement == Element.PHYSICAL) return;
        CharacterInstance active = data.getActiveCharacter();
        if (active == null) return;
        if (data.computeStats(active).hasFourPiece(ArtifactSet.ARCHAIC_PETRA)) {
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("petra_4pc_party", active.characterId, true, false, shardElement,
                    GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.35));
        }
    }

    /** Called when player defeats a mob — drives Gambler 4pc (Skill CD reset) & Bloodstained Chivalry 4pc (+50% CA DMG for 10s)! */
    public static void onEnemyKilled(PlayerGenshinData data) {
        if (data == null) return;
        CharacterInstance active = data.getActiveCharacter();
        if (active == null) return;
        ComputedStats st = data.computeStats(active);
        if (st.hasFourPiece(ArtifactSet.GAMBLER)
                && !data.gcsim.hasStatus("gambler_icd_" + active.characterId)) {
            active.skillCooldownTicks = 0;
            data.gcsim.setStatus("gambler_icd_" + active.characterId, active.characterId, 300);
        }
        if (st.hasFourPiece(ArtifactSet.BLOODSTAINED_CHIVALRY)) {
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("bloodstained_4pc_" + active.characterId, active.characterId,
                    false, false, null, GcsimBuffEngine.AttackKind.CHARGED, 200).dmgBonus(0.50));
        }
    }

    /** Called on character swap — drives Aubade 3s on-field grace window! */
    public static void onCharacterSwap(PlayerGenshinData data, CharacterInstance prev, CharacterInstance next) {
        if (data == null) return;
        if (prev != null) {
            data.gcsim.clearStatus("aubade_onfield_" + prev.characterId);
        }
        if (next != null) {
            data.gcsim.setStatus("aubade_onfield_" + next.characterId, next.characterId, 60); // 3.0s grace
        }
    }

    /** Per-tick server update for Sea-Dyed Foam bubble pops & Song of Days Past discharge! */
    public static void tickServerArtifacts(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null) return;
        var g = data.gcsim;
        ServerLevel world = player.level();
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            String cid = m.characterId;
            // Ocean-Hued Clam 3.0s floaty bubble beside player -> bubble explosion sound + radial splash VFX + 90% heal AoE DMG!
            int clamTicks = g.getStatusTicks("clam_bubble_" + cid);
            if (clamTicks > 1 && clamTicks % 8 == 0) {
                net.minecraft.world.phys.Vec3 bPos = oceanClamShoulderPos(player);
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                        bPos.x, bPos.y, bPos.z, 2, 0.16, 0.16, 0.16, 0.015);
            }
            if (clamTicks == 1) {
                double healed = g.getAccum("clam_heal_" + cid);
                g.setAccum("clam_heal_" + cid, 0.0);
                g.setStatus("clam_icd_" + cid, cid, 10);
                net.minecraft.world.phys.Vec3 popPos = oceanClamShoulderPos(player);
                com.genshincraft.sound.GenshinSounds.playOceanClamBubblePop(world, popPos);
                GenshinNetworking.broadcastSkillVfx(world,
                        GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_POP,
                        popPos.x, popPos.y, popPos.z, 0f, 0f, 5.5f, 0.68f, 0xA8EEFF, player.getId());
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP,
                        popPos.x, popPos.y, popPos.z, 22, 0.95, 0.85, 0.95, 0.10);
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,
                        popPos.x, popPos.y, popPos.z, 20, 1.15, 0.75, 1.15, 0.14);
                world.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xA6EEFF, 1.85f),
                        popPos.x, popPos.y, popPos.z, 18, 1.10, 0.85, 1.10, 0.06);
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        popPos.x, popPos.y, popPos.z, 10, 0.85, 0.75, 0.85, 0.08);
                if (healed > 0.05) {
                    double foamDmg = healed * 0.90;
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.5, 3.0, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealRawReactionDamage(world, player, mob, foamDmg, Element.PHYSICAL, ReactionType.SHATTER);
                    }
                    GenshinNetworking.broadcastPopup(world, popPos.x, popPos.y + 0.75, popPos.z,
                            "✦ SEA-DYED FOAM!", 0xFFB8ECFF, false, true);
                }
            }
            // Song of Days Past 6.0s record finish -> grants 5 flat-DMG buff charges to party!
            if (g.getStatusTicks("sodp_record_" + cid) == 1) {
                double healed = g.getAccum("sodp_heal_" + cid);
                g.setAccum("sodp_heal_" + cid, 0.0);
                if (healed > 0.5) {
                    g.setAccum("sodp_bonus", healed * 0.25);
                    g.setStacks("sodp_charges", cid, 5, 5);
                }
            }
        }
    }

    /** Computes the shoulder-side floaty Sea-Dyed Foam bubble anchor next to {@code player}. */
    public static net.minecraft.world.phys.Vec3 oceanClamShoulderPos(ServerPlayer player) {
        double yawRad = Math.toRadians(player.getYRot());
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;
        return new net.minecraft.world.phys.Vec3(
                player.getX() + rightX * 0.92 - fwdX * 0.12,
                player.getY() + 1.32,
                player.getZ() + rightZ * 0.92 - fwdZ * 0.12
        );
    }
}
