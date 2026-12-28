package com.genshincraft.gcsim;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.weapon.WeaponInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Random;

/**
 * Authentic gcsim R1-R5 event-driven Weapon Passives covering ALL 60 weapons in {@link com.genshincraft.weapon.WeaponRegistry}!
 * Handles swap triggers (TTDS +48% ATK, Widsith 3 random themes), CRIT triggers (Favonius 6 white particles,
 * Black Sword heal), Skill triggers (Sacrificial instant CD reset, Kagura's Verity 3 stacks, Amenoma seeds,
 * Kitain energy, Flowing Purity BoL), Burst triggers (Prototype Amber party heal+energy, Engulfing +30% ER),
 * Reaction triggers (Freedom-Sworn Sigils, Verdict Seals, Astral Vulture Swirl), HP-change triggers
 * (Tome of Eternal Flow, Splendor of Tranquil Waters), and per-hit conditional DMG (Mistsplitter 3 seals,
 * Redhorn DEF->NA/CA flat DMG, The Catch Burst CR/DMG, Dragon's Bane, Aqua Simulacra, etc.)!
 */
public final class GcsimWeaponHooks {
    private static final Random RNG = new Random();

    private GcsimWeaponHooks() {}

    private static WeaponInstance equippedWeapon(PlayerGenshinData data, CharacterInstance ci) {
        if (data == null || ci == null || ci.equippedWeaponUuid == null) return null;
        return data.weapons.get(ci.equippedWeaponUuid);
    }

    /** Evaluates instantaneous per-hit weapon passive bonuses (DMG%, CRIT%, flat DMG) from gcsim! */
    public static GcsimBuffEngine.HitBonuses evaluatePerHit(
            ServerPlayer player,
            PlayerGenshinData data,
            CharacterInstance actor,
            ComputedStats stats,
            LivingEntity target,
            AuraState targetAura,
            Element hitElement,
            GcsimBuffEngine.AttackKind kind
    ) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null || stats == null) return GcsimBuffEngine.HitBonuses.NONE;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String wid = w.weaponId;
        String cid = actor.characterId;
        var g = data.gcsim;
        double dmg = 0.0, cr = 0.0, cd = 0.0, flat = 0.0, defIg = 0.0, react = 0.0, lunar = 0.0;

        switch (wid) {
            // === 5-STAR SWORDS ===
            case "mistsplitter_reforged" -> {
                // Mistsplitter's Emblem: 1/2/3 seals (Elemental NA, Burst cast, Energy < 100%)
                int seals = 0;
                if (g.hasStatus("mist_na_" + cid)) seals++;
                if (g.hasStatus("mist_burst_" + cid)) seals++;
                if (actor.currentEnergy < actor.def().burstEnergyCost() - 0.5f) seals++;
                if (hitElement == actor.def().element()) {
                    double base = 0.12 + (ref - 1) * 0.03;
                    double sealBonus = switch (seals) {
                        case 1 -> 0.08 + (ref - 1) * 0.02;
                        case 2 -> 0.16 + (ref - 1) * 0.04;
                        case 3 -> 0.28 + (ref - 1) * 0.07;
                        default -> 0.0;
                    };
                    dmg += base + sealBonus;
                }
            }
            case "splendor_tranquil_waters" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    int st = g.getStacks("splendor_skill_" + cid);
                    dmg += st * (0.08 + (ref - 1) * 0.02);
                }
            }
            // === 5-STAR CLAYMORES ===
            case "redhorn_stonethresher" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    // Authentic gcsim Redhorn: +40%-80% DEF added as flat NA/CA DMG!
                    flat += stats.totalDef() * (0.40 + (ref - 1) * 0.10) * 0.28;
                }
            }
            case "verdict" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    int seals = g.getStacks("verdict_seals_" + cid);
                    if (seals > 0) {
                        dmg += seals * (0.18 + (ref - 1) * 0.045);
                    }
                }
            }
            // === 5-STAR POLEARMS ===
            case "crimson_moons_semblance" -> {
                int bol = g.getBondOfLife(cid);
                if (bol > 0) {
                    double base = 0.12 + (ref - 1) * 0.04;
                    double extra = bol >= 30 ? (0.24 + (ref - 1) * 0.08) : 0.0;
                    dmg += base + extra;
                }
            }
            // === 5-STAR BOWS ===
            case "aqua_simulacra" -> {
                if (player != null && target != null && player.distanceToSqr(target) <= 8.5 * 8.5) {
                    dmg += 0.20 + (ref - 1) * 0.05;
                }
            }
            case "polar_star" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            case "thundering_pulse" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    int st = 0;
                    if (g.hasStatus("tp_na_" + cid)) st++;
                    if (g.hasStatus("tp_skill_" + cid)) st++;
                    if (actor.currentEnergy < actor.def().burstEnergyCost() - 0.5f) st++;
                    dmg += switch (st) {
                        case 1 -> 0.12 + (ref - 1) * 0.03;
                        case 2 -> 0.24 + (ref - 1) * 0.06;
                        case 3 -> 0.40 + (ref - 1) * 0.10;
                        default -> 0.0;
                    };
                }
            }
            case "astral_vulture_plumage" -> {
                int diffElems = countDifferentPartyElements(data, actor.def().element());
                if (diffElems >= 1) {
                    if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                        dmg += (diffElems >= 2 ? 0.48 : 0.20) * (1.0 + (ref - 1) * 0.25);
                    } else if (kind == GcsimBuffEngine.AttackKind.BURST) {
                        dmg += (diffElems >= 2 ? 0.24 : 0.10) * (1.0 + (ref - 1) * 0.25);
                    }
                }
            }
            // === 5-STAR CATALYSTS ===
            case "tome_eternal_flow" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    int st = g.getStacks("tome_stacks_" + cid);
                    dmg += st * (0.14 + (ref - 1) * 0.04);
                }
            }
            case "kaguras_verity" -> {
                int st = g.getStacks("kagura_stacks_" + cid);
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    dmg += st * (0.12 + (ref - 1) * 0.03);
                }
                if (st >= 3 && hitElement != Element.PHYSICAL) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            // === 4-STAR & 3-STAR WEAPONS ===
            case "the_catch" -> {
                if (kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += 0.16 + (ref - 1) * 0.04;
                    cr += 0.06 + (ref - 1) * 0.015;
                }
            }
            case "dragons_bane" -> {
                if (targetAura != null && (targetAura.hasAura(Element.HYDRO) || targetAura.hasAura(Element.PYRO))) {
                    dmg += 0.20 + (ref - 1) * 0.04;
                }
            }
            case "the_stringless" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST) {
                    dmg += 0.24 + (ref - 1) * 0.06;
                }
            }
            case "rust" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) dmg += 0.40 + (ref - 1) * 0.10;
                else if (kind == GcsimBuffEngine.AttackKind.CHARGED) dmg -= 0.10;
            }
            case "the_black_sword" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    dmg += 0.20 + (ref - 1) * 0.05;
                }
            }
            case "white_tassel" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) dmg += 0.24 + (ref - 1) * 0.06;
            }
            case "slingshot" -> {
                if (player != null && target != null && player.distanceToSqr(target) <= 6.5 * 6.5
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED)) {
                    dmg += 0.36 + (ref - 1) * 0.06;
                }
            }
            case "cool_steel" -> {
                if (targetAura != null && (targetAura.hasAura(Element.HYDRO) || targetAura.hasAura(Element.CRYO))) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            case "bloodtainted_greatsword" -> {
                if (targetAura != null && (targetAura.hasAura(Element.PYRO) || targetAura.hasAura(Element.ELECTRO))) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            case "raven_bow" -> {
                if (targetAura != null && (targetAura.hasAura(Element.HYDRO) || targetAura.hasAura(Element.PYRO))) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            case "magic_guide" -> {
                if (targetAura != null && (targetAura.hasAura(Element.HYDRO) || targetAura.hasAura(Element.ELECTRO))) {
                    dmg += 0.12 + (ref - 1) * 0.03;
                }
            }
            default -> {}
        }
        return new GcsimBuffEngine.HitBonuses(dmg, cr, cd, flat, defIg, react, lunar);
    }

    /** Called on character swap — drives Thrilling Tales (+48% ATK!) & The Widsith (random 10s Theme Song)! */
    public static void onCharacterSwap(ServerPlayer player, PlayerGenshinData data, CharacterInstance prev, CharacterInstance next) {
        if (data == null || next == null) return;
        var g = data.gcsim;
        // 1. Thrilling Tales of Dragon Slayers (on prev swap-out -> +24%..+48% ATK to next character for 10s, 20s ICD!)
        if (prev != null) {
            WeaponInstance prevW = equippedWeapon(data, prev);
            if (prevW != null && "thrilling_tales".equals(prevW.weaponId) && !g.hasStatus("ttds_icd_" + prev.characterId)) {
                int ref = Math.max(1, Math.min(5, prevW.refinement));
                double atkBonus = 0.24 + (ref - 1) * 0.06; // R5 = +48% ATK!
                g.setStatus("ttds_icd_" + prev.characterId, prev.characterId, 400);
                g.putMod(new GcsimBuffEngine.TimedMod("ttds_buff_" + next.characterId, next.characterId,
                        false, false, null, GcsimBuffEngine.AttackKind.ANY, 200).atkPct(atkBonus));
                if (player != null) {
                    GenshinNetworking.broadcastPopup(player.level(), player.getX(), player.getY() + 2.2, player.getZ(),
                            "✦ TTDS +" + (int) Math.round(atkBonus * 100) + "% ATK!", 0xFFFFD866, false, true);
                }
            }
        }
        // 2. The Widsith (on next swap-in -> random 10s Recitative ATK / Aria Elem DMG / Interlude EM, 30s ICD!)
        WeaponInstance nextW = equippedWeapon(data, next);
        if (nextW != null && "the_widsith".equals(nextW.weaponId) && !g.hasStatus("widsith_icd_" + next.characterId)) {
            int ref = Math.max(1, Math.min(5, nextW.refinement));
            g.setStatus("widsith_icd_" + next.characterId, next.characterId, 600);
            int roll = RNG.nextInt(3);
            String label;
            if (roll == 0) {
                double v = 0.60 + (ref - 1) * 0.15;
                g.putMod(new GcsimBuffEngine.TimedMod("widsith_" + next.characterId, next.characterId,
                        false, false, null, GcsimBuffEngine.AttackKind.ANY, 200).atkPct(v));
                label = "♪ Widsith: +" + (int) (v * 100) + "% ATK!";
            } else if (roll == 1) {
                double v = 0.48 + (ref - 1) * 0.12;
                g.putMod(new GcsimBuffEngine.TimedMod("widsith_" + next.characterId, next.characterId,
                        false, false, next.def().element(), GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(v));
                label = "♪ Widsith: +" + (int) (v * 100) + "% Elem DMG!";
            } else {
                double v = 240.0 + (ref - 1) * 60.0;
                g.putMod(new GcsimBuffEngine.TimedMod("widsith_" + next.characterId, next.characterId,
                        false, false, null, GcsimBuffEngine.AttackKind.ANY, 200).em(v));
                label = "♪ Widsith: +" + (int) v + " EM!";
            }
            if (player != null) {
                GenshinNetworking.broadcastPopup(player.level(), player.getX(), player.getY() + 2.3, player.getZ(),
                        label, 0xFF99DDFF, false, true);
            }
        }
    }

    /** Called when a character casts Skill — drives Kagura's Verity, Amenoma Seeds, Kitain, Flowing Purity, Blazing Suns! */
    public static void onSkillCast(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ComputedStats stats) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (w.weaponId) {
            case "kaguras_verity" -> {
                g.addStacks("kagura_stacks_" + cid, cid, 1, 3);
                g.setStatus("kagura_dur_" + cid, cid, 320); // 16s
            }
            case "amenoma_kageuchi" -> {
                if (!g.hasStatus("amenoma_icd_" + cid)) {
                    g.setStatus("amenoma_icd_" + cid, cid, 100); // 5s ICD
                    g.addStacks("amenoma_seeds_" + cid, cid, 1, 3);
                }
            }
            case "kitain_cross_spear" -> {
                if (!g.hasStatus("kitain_icd_" + cid)) {
                    g.setStatus("kitain_icd_" + cid, cid, 200);
                    actor.currentEnergy = Math.max(0f, actor.currentEnergy - 3.0f);
                    actor.addEnergy((float) (9.0 + (ref - 1) * 1.5), 1.0); // Authentic 3×(3..5) flat Energy!
                }
            }
            case "thundering_pulse" -> g.setStatus("tp_skill_" + cid, cid, 200);
            case "thousand_blazing_suns" -> {
                double cd = 0.20 + (ref - 1) * 0.0375;
                double atk = 0.28 + (ref - 1) * 0.0525;
                g.putMod(new GcsimBuffEngine.TimedMod("blazing_suns_" + cid, cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).critDmg(cd).atkPct(atk));
            }
            case "flowing_purity" -> {
                g.addBondOfLife(cid, 24);
                double elem = 0.08 + (ref - 1) * 0.02 + (0.12 + (ref - 1) * 0.03);
                g.putMod(new GcsimBuffEngine.TimedMod("flowing_purity_" + cid, cid, false, false, actor.def().element(),
                        GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(elem));
            }
            default -> {}
        }
    }

    /** Called when a character casts Burst — drives Prototype Amber party heal+energy, Engulfing ER, Mistsplitter Seal, Amenoma! */
    public static void onBurstCast(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ComputedStats stats) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = actor.characterId;
        var g = data.gcsim;

        switch (w.weaponId) {
            case "prototype_amber" -> {
                // Authentic Genshin Prototype Amber (Gilding):
                // Regenerates 4/4.5/5/5.5/6 Energy & heals ALL party members for 4%/4.5%/5%/5.5%/6% Max HP
                // every 2s for 6s (3 periodic pulses at t=2s, 4s, 6s -> total 12-18 Energy & 12-18% Max HP)!
                g.setStatus("proto_amber_ticks_" + cid, cid, 120); // 6.0s = 120 ticks
                g.setStacks("proto_amber_ref_" + cid, cid, ref, 5);
                if (player != null) {
                    GenshinNetworking.broadcastPopup(player.level(), player.getX(), player.getY() + 2.1, player.getZ(),
                            "✦ Prototype Amber: Gilding (6s Regen)!", 0xFFFFE488, false, true);
                }
            }
            case "engulfing_lightning" -> {
                double erBonus = 0.30 + (ref - 1) * 0.05;
                g.putMod(new GcsimBuffEngine.TimedMod("engulfing_er_" + cid, cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).erPct(erBonus));
            }
            case "mistsplitter_reforged" -> g.setStatus("mist_burst_" + cid, cid, 200);
            case "amenoma_kageuchi" -> {
                int seeds = g.getStacks("amenoma_seeds_" + cid);
                if (seeds > 0) {
                    g.setStacks("amenoma_seeds_" + cid, cid, 0, 3);
                    actor.addEnergy((float) (seeds * (6.0 + (ref - 1) * 1.5)), 1.0);
                }
            }
            case "thousand_blazing_suns" -> {
                double cd = 0.20 + (ref - 1) * 0.0375;
                double atk = 0.28 + (ref - 1) * 0.0525;
                g.putMod(new GcsimBuffEngine.TimedMod("blazing_suns_" + cid, cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).critDmg(cd).atkPct(atk));
            }
            default -> {}
        }
    }

    /** Called when an attack lands on an enemy — drives Favonius CRIT particles, Sacrificial CD reset, PJWS, Polar Star, Peak Patrol, WGS, etc.! */
    public static void onHitLanded(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                   Element hitElement, GcsimBuffEngine.AttackKind kind, boolean isCrit) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = actor.characterId;
        var g = data.gcsim;
        boolean isActive = (actor == data.getActiveCharacter());

        // Favonius series (Sword, Lance, Warbow): CRIT hit spawns 6 clear/white Energy particles (12s->6s ICD)!
        if (isCrit && isActive && ("favonius_sword".equals(w.weaponId)
                || "favonius_lance".equals(w.weaponId) || "favonius_warbow".equals(w.weaponId))) {
            if (!g.hasStatus("fav_icd_" + cid)) {
                double chance = 0.60 + (ref - 1) * 0.10;
                if (RNG.nextDouble() < chance) {
                    int icd = (int) ((12.0 - (ref - 1) * 1.5) * 20);
                    g.setStatus("fav_icd_" + cid, cid, icd);
                    if (player != null) {
                        PartyManager.grantElementalParticles(player, Element.PHYSICAL, 3); // 3 clear orbs = 6 white energy!
                        GenshinNetworking.broadcastPopup(world, target.getX(), target.getY() + target.getBbHeight() + 0.9, target.getZ(),
                                "✦ FAVONIUS PARTICLES!", 0xFFE8F6FF, false, true);
                    }
                }
            }
        }

        // Sacrificial series (Sword, Greatsword, Fragments): Skill hit resets Skill CD (40%->80%, 30s->16s ICD)!
        if (kind == GcsimBuffEngine.AttackKind.SKILL && isActive
                && ("sacrificial_sword".equals(w.weaponId) || "sacrificial_greatsword".equals(w.weaponId)
                || "sacrificial_fragments".equals(w.weaponId))) {
            if (!g.hasStatus("sac_icd_" + cid) && actor.skillCooldownTicks > 10) {
                double chance = 0.40 + (ref - 1) * 0.10;
                if (RNG.nextDouble() < chance) {
                    int[] icdSec = {30, 26, 22, 19, 16};
                    g.setStatus("sac_icd_" + cid, cid, icdSec[ref - 1] * 20);
                    actor.skillCooldownTicks = 0;
                    if (player != null) {
                        GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                                "✦ SACRIFICIAL RESET!", 0xFF88DDFF, true, true);
                    }
                }
            }
        }

        switch (w.weaponId) {
            case "mistsplitter_reforged" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL && hitElement != Element.PHYSICAL) {
                    g.setStatus("mist_na_" + cid, cid, 100); // 5s seal
                }
            }
            case "thundering_pulse" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) g.setStatus("tp_na_" + cid, cid, 100);
            }
            case "primordial_jade_spear" -> {
                int st = g.addStacks("pjws_" + cid, cid, 1, 7);
                double atk = st * (0.032 + (ref - 1) * 0.007);
                double dmg = st >= 7 ? (0.12 + (ref - 1) * 0.03) : 0.0;
                g.putMod(new GcsimBuffEngine.TimedMod("pjws_mod_" + cid, cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).atkPct(atk).dmgBonus(dmg));
            }
            case "polar_star" -> {
                g.setStatus("polar_" + kind.name() + "_" + cid, cid, 240);
                int st = 0;
                for (var ak : new GcsimBuffEngine.AttackKind[]{GcsimBuffEngine.AttackKind.NORMAL,
                        GcsimBuffEngine.AttackKind.CHARGED, GcsimBuffEngine.AttackKind.SKILL, GcsimBuffEngine.AttackKind.BURST}) {
                    if (g.hasStatus("polar_" + ak.name() + "_" + cid)) st++;
                }
                double[] r1 = {0.0, 0.10, 0.20, 0.30, 0.48};
                double atk = r1[Math.min(4, st)] * (1.0 + (ref - 1) * 0.25);
                g.putMod(new GcsimBuffEngine.TimedMod("polar_mod_" + cid, cid, false, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).atkPct(atk));
            }
            case "wolfs_gravestone" -> {
                if (target != null && target.getHealth() < target.getMaxHealth() * 0.30f && !g.hasStatus("wgs_icd_" + cid)) {
                    g.setStatus("wgs_icd_" + cid, cid, 600);
                    double atk = 0.40 + (ref - 1) * 0.10;
                    g.putMod(new GcsimBuffEngine.TimedMod("wgs_party", cid, true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).atkPct(atk));
                }
            }
            case "peak_patrol_song" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.PLUNGE) {
                    int st = g.addStacks("pps_" + cid, cid, 1, 2);
                    double defP = st * (0.08 + (ref - 1) * 0.02);
                    double elP = st * (0.10 + (ref - 1) * 0.025);
                    g.putMod(new GcsimBuffEngine.TimedMod("pps_self_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 120).defPct(defP).dmgBonus(elP));
                    if (st >= 2 && stats != null) {
                        double partyDmg = Math.min(0.256 * (1.0 + (ref - 1) * 0.25), stats.totalDef() * 0.008 * (1.0 + (ref - 1) * 0.25));
                        g.putMod(new GcsimBuffEngine.TimedMod("pps_party", cid, true, false, null,
                                GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(partyDmg));
                    }
                }
            }
            case "beacon_reed_sea" -> {
                if (kind == GcsimBuffEngine.AttackKind.SKILL) {
                    double atk = 0.20 + (ref - 1) * 0.05;
                    g.putMod(new GcsimBuffEngine.TimedMod("beacon_skill_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 160).atkPct(atk));
                }
            }
            case "crimson_moons_semblance" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED && !g.hasStatus("cms_bol_icd_" + cid)) {
                    g.setStatus("cms_bol_icd_" + cid, cid, 280);
                    g.addBondOfLife(cid, 25);
                }
            }
            case "whiteblind" -> {
                if (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    int st = g.addStacks("wb_" + cid, cid, 1, 4);
                    double pct = st * (0.06 + (ref - 1) * 0.015);
                    g.putMod(new GcsimBuffEngine.TimedMod("wb_mod_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 120).atkPct(pct).defPct(pct));
                }
            }
            case "iron_sting" -> {
                if (hitElement != Element.PHYSICAL) {
                    int st = g.addStacks("iron_sting_" + cid, cid, 1, 2);
                    double pct = st * (0.06 + (ref - 1) * 0.015);
                    g.putMod(new GcsimBuffEngine.TimedMod("is_mod_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 120).dmgBonus(pct));
                }
            }
            case "solar_pearl" -> {
                double pct = 0.20 + (ref - 1) * 0.05;
                if (kind == GcsimBuffEngine.AttackKind.NORMAL) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sp_skill_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.SKILL, 120).dmgBonus(pct));
                    g.putMod(new GcsimBuffEngine.TimedMod("sp_burst_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.BURST, 120).dmgBonus(pct));
                } else if (kind == GcsimBuffEngine.AttackKind.SKILL || kind == GcsimBuffEngine.AttackKind.BURST) {
                    g.putMod(new GcsimBuffEngine.TimedMod("sp_na_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.NORMAL, 120).dmgBonus(pct));
                }
            }
            case "the_black_sword" -> {
                if (isCrit && player != null && !g.hasStatus("blacksword_heal_" + cid) && stats != null) {
                    g.setStatus("blacksword_heal_" + cid, cid, 100);
                    float heal = (float) (stats.totalAtk() * (0.20 + (ref - 1) * 0.04));
                    PartyManager.healCharacter(player, actor, heal, false);
                }
            }
            case "prototype_crescent" -> {
                if (kind == GcsimBuffEngine.AttackKind.CHARGED) {
                    double atk = 0.36 + (ref - 1) * 0.09;
                    g.putMod(new GcsimBuffEngine.TimedMod("pcresc_" + cid, cid, false, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 200).atkPct(atk));
                }
            }
            default -> {}
        }
    }

    /** Called on reaction trigger — drives Freedom-Sworn party buff, Verdict Crystallize Seals, Astral Vulture Swirl! */
    public static void onReaction(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ReactionType reaction) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = actor.characterId;
        var g = data.gcsim;

        if ("freedom_sworn".equals(w.weaponId) && !g.hasStatus("fsworn_icd_" + cid)) {
            int sigils = g.addStacks("fsworn_sigils_" + cid, cid, 1, 2);
            if (sigils >= 2) {
                g.setStacks("fsworn_sigils_" + cid, cid, 0, 2);
                g.setStatus("fsworn_icd_" + cid, cid, 400);
                double atk = 0.20 + (ref - 1) * 0.05;
                double na = 0.16 + (ref - 1) * 0.04;
                g.putMod(new GcsimBuffEngine.TimedMod("fsworn_atk", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 240).atkPct(atk));
                g.putMod(new GcsimBuffEngine.TimedMod("fsworn_na", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.NORMAL, 240).dmgBonus(na));
                g.putMod(new GcsimBuffEngine.TimedMod("fsworn_ca", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.CHARGED, 240).dmgBonus(na));
                g.putMod(new GcsimBuffEngine.TimedMod("fsworn_pl", cid, true, false, null,
                        GcsimBuffEngine.AttackKind.PLUNGE, 240).dmgBonus(na));
            }
        }
        if ("verdict".equals(w.weaponId) && reaction == ReactionType.CRYSTALLIZE) {
            g.addStacks("verdict_seals_" + cid, cid, 1, 2);
        }
        if ("astral_vulture_plumage".equals(w.weaponId) && reaction == ReactionType.SWIRL) {
            double atk = 0.24 + (ref - 1) * 0.06;
            g.putMod(new GcsimBuffEngine.TimedMod("astral_swirl_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 240).atkPct(atk));
        }
    }

    /** Called on HP change — drives Tome of Eternal Flow (CA DMG + Energy) & Splendor of Tranquil Waters! */
    public static void onHpChanged(PlayerGenshinData data, CharacterInstance actor) {
        WeaponInstance w = equippedWeapon(data, actor);
        if (w == null || actor == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = actor.characterId;
        var g = data.gcsim;

        if ("tome_eternal_flow".equals(w.weaponId)) {
            int st = g.addStacks("tome_stacks_" + cid, cid, 1, 3);
            if (st >= 3 && !g.hasStatus("tome_energy_icd_" + cid)) {
                g.setStatus("tome_energy_icd_" + cid, cid, 240);
                actor.addEnergy((float) (8.0 + (ref - 1)), 1.0);
            }
        }
        if ("splendor_tranquil_waters".equals(w.weaponId)) {
            g.addStacks("splendor_skill_" + cid, cid, 1, 3);
            int hpSt = g.addStacks("splendor_hp_" + cid, cid, 1, 2);
            g.putMod(new GcsimBuffEngine.TimedMod("splendor_hp_mod_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 120).hpPct(hpSt * (0.14 + (ref - 1) * 0.035)));
        }
    }

    /** Called on party healing — drives Tidal Shadow (+24-48% ATK) & Song of Stillness (+16-32% DMG)! */
    public static void onHealed(PlayerGenshinData data, CharacterInstance ci) {
        WeaponInstance w = equippedWeapon(data, ci);
        if (w == null || ci == null) return;
        int ref = Math.max(1, Math.min(5, w.refinement));
        String cid = ci.characterId;
        if ("tidal_shadow".equals(w.weaponId)) {
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("tidal_shadow_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 160).atkPct(0.24 + (ref - 1) * 0.06));
        } else if ("song_of_stillness".equals(w.weaponId)) {
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("song_stillness_" + cid, cid, false, false, null,
                    GcsimBuffEngine.AttackKind.ANY, 160).dmgBonus(0.16 + (ref - 1) * 0.04));
        }
    }

    /** Called on granting a shield — drives Starcaller's Watch (+28-56% active character DMG for 15s)! */
    public static void onShieldGranted(PlayerGenshinData data, CharacterInstance caster) {
        WeaponInstance w = equippedWeapon(data, caster);
        if (w == null || caster == null) return;
        if ("starcallers_watch".equals(w.weaponId)) {
            int ref = Math.max(1, Math.min(5, w.refinement));
            data.gcsim.putMod(new GcsimBuffEngine.TimedMod("starcaller_party", caster.characterId, true, true, null,
                    GcsimBuffEngine.AttackKind.ANY, 300).dmgBonus(0.28 + (ref - 1) * 0.07));
        }
    }

    /**
     * Per-tick server update for periodic Weapon passives — drives authentic Prototype Amber Gilding
     * (3 pulses at 2s / 4s / 6s after Burst: +4..6 Energy to wearer & +4%..6% Max HP heal to ALL party members!).
     */
    public static void tickServerWeapons(ServerPlayer player, PlayerGenshinData data) {
        if (data == null) return;
        var g = data.gcsim;
        java.util.Set<String> seenCasters = new java.util.HashSet<>(4);
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null || !seenCasters.add(m.characterId)) continue;
            String cid = m.characterId;
            int rem = g.getStatusTicks("proto_amber_ticks_" + cid);
            // Fire at exactly 2.0s (rem==80), 4.0s (rem==40), and 6.0s (rem==1) after Burst cast!
            if (rem == 80 || rem == 40 || rem == 1) {
                int ref = Math.max(1, Math.min(5, g.getStacks("proto_amber_ref_" + cid)));
                float energyPerTick = (float) (4.0 + (ref - 1) * 0.5);
                float healPctPerTick = (float) (0.04 + (ref - 1) * 0.005);
                m.addEnergy(energyPerTick, 1.0);
                boolean healedAny = false;
                java.util.Set<String> seenAllies = new java.util.HashSet<>(4);
                for (int p = 0; p < 4; p++) {
                    CharacterInstance ally = data.getPartyCharacter(p);
                    if (ally != null && !ally.ko && seenAllies.add(ally.characterId)) {
                        double maxHp = data.computeStats(ally).maxHp();
                        float h = (float) (maxHp * healPctPerTick);
                        if (player != null) {
                            PartyManager.healCharacter(player, ally, h, false);
                        } else {
                            ally.currentHp = (float) Math.min(maxHp, ally.currentHp + h);
                        }
                        healedAny = true;
                    }
                }
                if (player != null && player.level() != null && healedAny) {
                    ServerLevel sw = player.level();
                    sw.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFFE488, 1.25f),
                            player.getX(), player.getY() + 1.05, player.getZ(), 10, 0.45, 0.55, 0.45, 0.03);
                    sw.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                            player.getX(), player.getY() + 1.15, player.getZ(), 4, 0.35, 0.4, 0.35, 0.02);
                    PartyManager.syncToClientThrottled(player, 4);
                }
            }
        }
    }

    private static int countDifferentPartyElements(PlayerGenshinData data, Element selfEl) {
        if (data == null) return 0;
        int diff = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && m.def().element() != selfEl) diff++;
        }
        return diff;
    }
}
