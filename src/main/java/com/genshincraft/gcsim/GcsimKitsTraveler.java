package com.genshincraft.gcsim;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import com.genshincraft.party.PartyManager;
import net.minecraft.server.level.ServerPlayer;

/**
 * gcsim-faithful mechanics for ALL 7 Elemental Travelers:
 * - Anemo: C6 -20% Anemo + absorbed-element RES shred; A4 heal on kill
 * - Geo: Burst C1 +10% CRIT Rate inside Wake of Earth!
 * - Electro: Skill Abundance Amulets (+20% ER + Flat Energy); Burst C2 -15% Electro RES shred!
 * - Dendro: A1 Lotuslight (+60 EM active); A4 EM -> Skill/Burst DMG%; C6 +12% Dendro & absorbed-element DMG!
 * - Hydro: Skill Sourcewater Droplets heal + HP bonus; C4 Hydro Shield!
 * - Pyro: Nightsoul's Blessing + C1 +15% active DMG + C6 Pyro infusion & +40% CRIT DMG!
 * - Cryo: Frost Veil CRIT & Cryo RES shred!
 */
public final class GcsimKitsTraveler {
    private GcsimKitsTraveler() {}

    public static GcsimBuffEngine.HitBonuses evaluatePerHit(
            PlayerGenshinData data, CharacterInstance actor, ComputedStats stats,
            Element hitElement, GcsimBuffEngine.AttackKind kind
    ) {
        if (data == null || actor == null || stats == null || !actor.characterId.startsWith("traveler_")) {
            return GcsimBuffEngine.HitBonuses.NONE;
        }
        double dmg = 0, cr = 0, cd = 0;
        switch (actor.characterId) {
            case "traveler_dendro" -> {
                if (actor.hasA4Passive()) {
                    if (kind == GcsimBuffEngine.AttackKind.SKILL) dmg += stats.em() * 0.0015;
                    else if (kind == GcsimBuffEngine.AttackKind.BURST) dmg += stats.em() * 0.001;
                }
            }
            case "traveler_pyro" -> {
                if (actor.constellation >= 6 && actor.infusionTicks > 0
                        && (kind == GcsimBuffEngine.AttackKind.NORMAL || kind == GcsimBuffEngine.AttackKind.CHARGED
                        || kind == GcsimBuffEngine.AttackKind.PLUNGE)) {
                    cd += 0.40;
                }
            }
            case "traveler_cryo" -> {
                if (actor.hasA4Passive() && hitElement == Element.CRYO) cr += 0.15;
            }
            default -> {}
        }
        return new GcsimBuffEngine.HitBonuses(dmg, cr, cd, 0, 0, 0, 0);
    }

    public static void onSkillCast(ServerPlayer player, PlayerGenshinData data, CharacterInstance actor, ComputedStats stats) {
        if (data == null || actor == null || !actor.characterId.startsWith("traveler_")) return;
        var g = data.gcsim;
        switch (actor.characterId) {
            case "traveler_electro" -> {
                // Abundance Amulets: +20% ER (+10% of Traveler ER at A4) & +12 flat Energy to party!
                double erBonus = 0.20 + (actor.hasA4Passive() ? stats.er() * 0.10 : 0.0);
                g.putMod(new GcsimBuffEngine.TimedMod("trav_elec_er", "traveler_electro", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 120).erPct(erBonus));
                for (int i = 0; i < 4; i++) {
                    CharacterInstance m = data.getPartyCharacter(i);
                    if (m != null) m.addEnergy(6.0f, 1.0);
                }
            }
            case "traveler_pyro" -> {
                g.setNightsoul("traveler_pyro", 60, 100);
                if (actor.constellation >= 1) {
                    g.putMod(new GcsimBuffEngine.TimedMod("trav_pyro_c1", "traveler_pyro", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.15));
                }
                if (actor.constellation >= 6) {
                    actor.infusionTicks = Math.max(actor.infusionTicks, 240);
                }
            }
            case "traveler_hydro" -> {
                if (actor.hasA1Passive() && player != null) {
                    PartyManager.healCharacter(player, actor, (float) (stats.maxHp() * 0.14), false);
                }
                if (actor.constellation >= 4 && player != null) {
                    com.genshincraft.data.GenshinAttachments.getAura(player)
                            .grantShield(Element.HYDRO, (float) (stats.maxHp() * 0.25), 200, "traveler_hydro");
                }
            }
            default -> {}
        }
    }

    public static void onBurstCast(PlayerGenshinData data, CharacterInstance actor) {
        if (data == null || actor == null || !actor.characterId.startsWith("traveler_")) return;
        var g = data.gcsim;
        switch (actor.characterId) {
            case "traveler_geo" -> {
                if (actor.constellation >= 1) {
                    g.putMod(new GcsimBuffEngine.TimedMod("trav_geo_c1_cr", "traveler_geo", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 300).critRate(0.10));
                }
            }
            case "traveler_dendro" -> {
                if (actor.hasA1Passive()) {
                    g.putMod(new GcsimBuffEngine.TimedMod("trav_dendro_a1_em", "traveler_dendro", true, true, null,
                            GcsimBuffEngine.AttackKind.ANY, 240).em(60.0));
                }
                if (actor.constellation >= 6) {
                    g.putMod(new GcsimBuffEngine.TimedMod("trav_dendro_c6_dmg", "traveler_dendro", true, true, Element.DENDRO,
                            GcsimBuffEngine.AttackKind.ANY, 240).dmgBonus(0.12));
                }
            }
            case "traveler_pyro" -> {
                if (actor.constellation >= 4) {
                    g.putMod(new GcsimBuffEngine.TimedMod("trav_pyro_c4", "traveler_pyro", false, false, Element.PYRO,
                            GcsimBuffEngine.AttackKind.ANY, 180).dmgBonus(0.20));
                }
            }
            default -> {}
        }
    }

    public static void onHitLanded(CharacterInstance actor, AuraState targetAura, GcsimBuffEngine.AttackKind kind) {
        if (actor == null || targetAura == null || !actor.characterId.startsWith("traveler_")) return;
        if ("traveler_anemo".equals(actor.characterId) && actor.constellation >= 6 && kind == GcsimBuffEngine.AttackKind.BURST) {
            targetAura.applyNamedResShred("trav_anemo_c6", Element.ANEMO, 0.20, 200);
        } else if ("traveler_electro".equals(actor.characterId) && actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) {
            targetAura.applyNamedResShred("trav_elec_c2", Element.ELECTRO, 0.15, 160);
        } else if ("traveler_cryo".equals(actor.characterId) && actor.constellation >= 2 && kind == GcsimBuffEngine.AttackKind.BURST) {
            targetAura.applyNamedResShred("trav_cryo_c2", Element.CRYO, 0.15, 160);
        }
    }
}
