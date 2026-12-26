package com.genshincraft.character;

import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.gcsim.GcsimBuffEngine;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure, testable rules for:
 * 1. All 7 Travelers' Nod-Krai ("Song of the Welkin Moon: Act VIII — True Moon") & Snezhnaya Granted Passives:
 *    - Permanent cross-element resonance stat bonuses active on EVERY Traveler element based on unlocked Traveler elements:
 *      Anemo: +10% CRIT Rate | Geo: +20% DEF | Electro: +20% ER | Dendro: +60 EM | Hydro: +20% HP | Pyro: +20% ATK | Cryo: +20% CRIT DMG
 *    - True Moon Enhanced Charged Attack (elemental wave +25% CA DMG)
 *    - Snezhnaya Boreal / Stellar passive: upgrades Superconduct & Cryo Swirl into CRIT-able Stellar reactions (+0.35% per 100 ATK equivalent)
 * 2. Hexerei: Secret Rite ("Witch's Homework" — >= 2 Hexerei party members)
 * 3. Witch's Revelation: Radiance: Stellar-Conduct (Superconduct Special Quest Buff — Sandrone, Wriothesley, Cyno, Qiqi, Diona, Beidou + Cryo Traveler/Alyosha/Eula/Mika/Freminet)
 */
public final class SpecialQuestBuffs {
    private SpecialQuestBuffs() {}

    /** Characters upgraded by the Witch's Revelation (Stellar-Conduct / Superconduct) questline. */
    private static final Set<String> WITCH_REVELATION_CHARS = Set.of(
            "wriothesley", "cyno", "qiqi", "diona", "beidou", "yae_miko"
    );

    /** Native enablers that upgrade Superconduct into CRIT-able Stellar-Conduct + Polestar Star Field. */
    private static final Set<String> STELLAR_CONDUCT_ENABLERS = Set.of(
            "sandrone", "traveler_cryo", "alyosha", "anastasya", "valeriy", "danica", "mitya", "odette", "vesna"
    );

    /** Additional classic Superconduct / Physical characters that gain enhanced Superconduct synergy. */
    private static final Set<String> SUPERCONDUCT_SYNERGY_CHARS = Set.of(
            "eula", "mika", "freminet", "razor", "rosaria", "kaeya", "shenhe", "fischl", "danica"
    );

    public record TravelerResonanceBonuses(
            int unlockedCount,
            boolean hasAnemo,
            boolean hasGeo,
            boolean hasElectro,
            boolean hasDendro,
            boolean hasHydro,
            boolean hasPyro,
            boolean hasCryo,
            double critRate,
            double defPct,
            double erPct,
            double em,
            double hpPct,
            double atkPct,
            double critDmg
    ) {
        public static final TravelerResonanceBonuses NONE = new TravelerResonanceBonuses(
                0, false, false, false, false, false, false, false, 0, 0, 0, 0, 0, 0, 0);

        public boolean hasSnezhnayaPassive() {
            return hasCryo;
        }
    }

    /** True for any of the 7 Elemental Travelers. */
    public static boolean isTraveler(String charId) {
        return charId != null && charId.startsWith("traveler_");
    }

    /**
     * Computes permanent Nod-Krai ("True Moon") & Snezhnaya resonance stat bonuses for ALL 7 Travelers
     * from the player's unlocked Traveler roster & collected Oculi.
     */
    public static TravelerResonanceBonuses computeTravelerResonance(PlayerGenshinData data) {
        if (data == null) return TravelerResonanceBonuses.NONE;
        Set<String> unlocked = new LinkedHashSet<>(data.roster.keySet());
        // Also count elements whose 20 Oculi unlock threshold is reached
        for (Element el : Element.sevenElements()) {
            if (data.getOculiCount(el) >= com.genshincraft.progression.TravelerOculiProgression.UNLOCK_OCULI_COST) {
                unlocked.add(com.genshincraft.progression.TravelerOculiProgression.travelerIdFor(el));
            }
        }
        return computeTravelerResonance(unlocked);
    }

    /** Pure testable computation from unlocked character IDs. */
    public static TravelerResonanceBonuses computeTravelerResonance(Set<String> unlockedCharIds) {
        if (unlockedCharIds == null || unlockedCharIds.isEmpty()) return TravelerResonanceBonuses.NONE;
        boolean anemo = unlockedCharIds.contains("traveler_anemo");
        boolean geo = unlockedCharIds.contains("traveler_geo");
        boolean electro = unlockedCharIds.contains("traveler_electro");
        boolean dendro = unlockedCharIds.contains("traveler_dendro");
        boolean hydro = unlockedCharIds.contains("traveler_hydro");
        boolean pyro = unlockedCharIds.contains("traveler_pyro");
        boolean cryo = unlockedCharIds.contains("traveler_cryo");

        int count = (anemo ? 1 : 0) + (geo ? 1 : 0) + (electro ? 1 : 0) + (dendro ? 1 : 0)
                + (hydro ? 1 : 0) + (pyro ? 1 : 0) + (cryo ? 1 : 0);

        return new TravelerResonanceBonuses(
                count,
                anemo, geo, electro, dendro, hydro, pyro, cryo,
                anemo ? 0.10 : 0.0,     // Anemo: +10% CRIT Rate
                geo ? 0.20 : 0.0,       // Geo: +20% DEF
                electro ? 0.20 : 0.0,   // Electro: +20% ER
                dendro ? 60.0 : 0.0,    // Dendro: +60 EM
                hydro ? 0.20 : 0.0,     // Hydro: +20% HP
                pyro ? 0.20 : 0.0,      // Pyro: +20% ATK
                cryo ? 0.20 : 0.0       // Cryo (Snezhnaya): +20% CRIT DMG
        );
    }

    /**
     * Snezhnaya Granted Passive: Superconduct/Stellar-Conduct & Cryo/Stellar Swirl Base DMG
     * increased by +0.35% per 100 GI ATK (Minecraft-scaled ATK -> up to +28% Base DMG!).
     */
    public static double computeSnezhnayaStellarBaseBonus(double totalAtk) {
        return Math.min(0.28, Math.max(0.0, totalAtk * 0.004));
    }

    /** True if the active party has a Traveler with Snezhnaya Cryo resonance unlocked. */
    public static boolean hasSnezhnayaTravelerInParty(PlayerGenshinData data) {
        if (data == null) return false;
        boolean hasCryoResonated = data.roster.containsKey("traveler_cryo")
                || data.getOculiCount(Element.CRYO) >= com.genshincraft.progression.TravelerOculiProgression.UNLOCK_OCULI_COST;
        if (!hasCryoResonated) return false;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && isTraveler(m.characterId)) return true;
        }
        return false;
    }

    // ==================== HEXEREI ("WITCH'S HOMEWORK" / SECRET RITE) ====================

    public static boolean isHexerei(String charId) {
        return GcsimBuffEngine.isHexereiChar(charId);
    }

    public static int countHexereiInParty(PlayerGenshinData data) {
        if (data == null) return 0;
        int c = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && isHexerei(m.characterId)) c++;
        }
        return c;
    }

    public static boolean isHexereiSecretRiteActive(PlayerGenshinData data) {
        return countHexereiInParty(data) >= 2;
    }

    // ==================== WITCH'S REVELATION (SUPERCONDUCT / STELLAR-CONDUCT) ====================

    public static boolean isWitchRevelationChar(String charId) {
        return charId != null && WITCH_REVELATION_CHARS.contains(charId);
    }

    public static boolean isStellarConductEnabler(String charId) {
        return charId != null && STELLAR_CONDUCT_ENABLERS.contains(charId);
    }

    public static boolean isSuperconductSynergyChar(String charId) {
        return charId != null && (WITCH_REVELATION_CHARS.contains(charId)
                || STELLAR_CONDUCT_ENABLERS.contains(charId)
                || SUPERCONDUCT_SYNERGY_CHARS.contains(charId));
    }

    public static int countWitchRevelationInParty(PlayerGenshinData data) {
        if (data == null) return 0;
        int c = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && isWitchRevelationChar(m.characterId)) c++;
        }
        return c;
    }

    /**
     * True if the current 4-slot party enables Radiance: Stellar-Conduct (upgrading Superconduct into a
     * CRIT-able Stellar-Conduct reaction that spawns a 12s Polestar Field):
     * - Sandrone, Cryo Traveler, Alyosha, OR any Traveler with Snezhnaya Cryo unlocked
     * - OR >= 2 Witch's Revelation characters (Wriothesley, Cyno, Qiqi, Diona, Beidou) together!
     */
    public static boolean hasStellarConductEnabler(PlayerGenshinData data) {
        if (data == null) return false;
        if (hasSnezhnayaTravelerInParty(data)) return true;
        int revCount = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m == null) continue;
            if (isStellarConductEnabler(m.characterId)) return true;
            if (isWitchRevelationChar(m.characterId)) revCount++;
        }
        return revCount >= 2;
    }

    /** Human-readable Hexerei ("Witch's Homework") quest buff description for Talent UI. */
    public static String hexereiDescription(String charId) {
        if (charId == null) return "";
        return switch (charId) {
            case "venti" -> "Wind's Hurricane Arrows (Anemo-infused NA during Burst, extends Stormeye +2s). Swirl during Stormeye grants active ally +50% DMG (4s) & Stormeye deals 135% DMG! C2: -24% RES + Skill reset; C6: +100% CRIT DMG.";
            case "klee" -> "NA/Skill/Burst stack Boom-Boom Enhancement (up to 3): Spark Charged Attacks deal 115%/130%/150% DMG & 3rd NA launches a coordinated Boom-Boom strike!";
            case "albedo" -> "Indestructible Silver Isotoma! Casting Skill grants party +12% All DMG (+30% for Hexerei allies) scaled from DEF for 20s & +25% Blossom DEF scaling.";
            case "mona" -> "Astral Glow of Mercury stacks (+15% Vaporize/Hydro reaction DMG each, max +45%). Extends Omen +2s & grants party +80 EM + +20% CRIT DMG during Omen!";
            case "fischl" -> "With Oz deployed: Overloaded grants Fischl & active ally +22.5% ATK (+45% C6) for 10s; Electro-Charged/Lunar-Charged grants +90 EM (+180 C6) for 10s!";
            case "sucrose" -> "Skill grants party +5.7% All DMG (15s) & Burst grants +7.1% All DMG (20s) — DOUBLED (+11.4%/+14.2%) for Hexerei allies + +20% Swirl DMG!";
            case "razor" -> "Overflowing Electro Sigils trigger bonus Electro nova, restore +7 Energy, grant +15% CRIT Rate & +45% CRIT DMG during Burst, & boost Wolf Within +35%!";
            case "durin" -> "Secret Rite amplifies Dragonspine passives by +75%: Pyro RES shred -35%, party Pyro DMG +43.75%, & Melt/Vaporize DMG +35%!";
            case "varka" -> "Secret Rite amplifies A4 Swirl stacks by +75% (up to +52.5% DMG) & reduces Skill CD by 2s on Swirl!";
            case "nicole" -> "Secret Rite amplifies Coven's Insight to +36% party ATK, +35% All DMG & -30% Pyro RES shred!";
            case "alice" -> "Hexenzirkel Matriarch: amplifies all Hexerei allies' Elemental & Reaction DMG by +25%!";
            default -> "";
        };
    }

    /** Human-readable Witch's Revelation / Superconduct quest buff description for Talent UI. */
    public static String witchRevelationDescription(String charId) {
        if (charId == null) return "";
        return switch (charId) {
            case "sandrone" -> "Stellar-Conduct Enabler: Converts Superconduct into CRIT-able Stellar-Conduct + 12s Polestar Field (+30% Cryo/Electro DMG, -20% Cryo/Electro RES). Automaton gains +40% DMG in Field!";
            case "wriothesley" -> "Unveiling for Injustice: HP < 60% grants Luster Vaulting Fist (+50% CA DMG, 0 Stamina, heals 30% HP). Inside Polestar Field: Radiance (+35% Cryo/Stellar DMG & +20% CRIT DMG)!";
            case "cyno" -> "Judication Revelation: Skill grants 5s Electro infusion outside Burst! Inside Polestar Field: Radiance converts Duststalker/Skill hits into CRIT-able Stellar-Conduct (+45% DMG, +120 EM)!";
            case "qiqi" -> "Revelation Support: Skill CD lowered to 15s + coordinated Cryo hits while Herald of Frost is active! Grants party +50% Superconduct/Stellar-Conduct DMG & +15% Cryo/Electro DMG!";
            case "diona" -> "Revelation Paws: Whenever allies trigger Superconduct, Stellar-Conduct, or Cryo Swirl, Diona automatically fires off-field Icy Paws (3.5s CD) + +20% party Superconduct DMG!";
            case "beidou" -> "Stormbreaker Revelation: Inside Polestar Field, Stormbreaker arcs gain +35% Electro/Stellar-Conduct DMG, +15% CRIT Rate & chain Stellar pulses!";
            case "yae_miko" -> "Kitsune Revelation: Inside Polestar Field or after Stellar-Conduct, Sesshou Sakura & Tenko Kenshin gain +35% Electro/Stellar DMG, +15% CRIT Rate, +25% CRIT DMG & +120 EM, and boost party Superconduct/Stellar-Conduct DMG by +25%!";
            case "traveler_cryo" -> "Snezhnaya Boreal Revelation: Upgrades Superconduct & Cryo Swirl into CRIT-able Stellar reactions scaled by Traveler ATK (+0.35% per 100 ATK) + spawns Polestar Field!";
            case "alyosha" -> "Winter Guard Enabler: Enables Stellar-Conduct Polestar Field & grants party +20% Electro & Superconduct/Stellar-Conduct DMG!";
            case "eula", "mika", "freminet" -> "Superconduct Vanguard: Triggering Superconduct/Stellar-Conduct grants +25% Physical & Cryo DMG for 12s!";
            default -> "";
        };
    }

    /** Clean bullet list of unlocked Traveler Nod-Krai / Snezhnaya bonuses for Talent UI. */
    public static List<String> travelerPassiveLines(PlayerGenshinData data) {
        TravelerResonanceBonuses b = computeTravelerResonance(data);
        List<String> lines = new ArrayList<>();
        lines.add("True Moon Resonance (" + b.unlockedCount() + "/7 Elements — Permanent across ALL Travelers):");
        lines.add((b.hasAnemo() ? "★" : "○") + " Anemo +10% CR  "
                + (b.hasGeo() ? "★" : "○") + " Geo +20% DEF  "
                + (b.hasElectro() ? "★" : "○") + " Electro +20% ER  "
                + (b.hasDendro() ? "★" : "○") + " Dendro +60 EM");
        lines.add((b.hasHydro() ? "★" : "○") + " Hydro +20% HP  "
                + (b.hasPyro() ? "★" : "○") + " Pyro +20% ATK  "
                + (b.hasCryo() ? "★" : "○") + " Cryo (Snezhnaya) +20% CD");
        lines.add("True Moon Charged Attack: Launches elemental resonance sword wave (+25% CA DMG, 1U Element).");
        lines.add(b.hasSnezhnayaPassive()
                ? "Snezhnaya Boreal Passive [ACTIVE]: Upgrades Superconduct & Cryo Swirl into Stellar variants scaled by ATK!"
                : "Snezhnaya Boreal Passive [Unlock Cryo Traveler]: Upgrades Superconduct & Cryo Swirl into Stellar variants!");
        return lines;
    }
}
