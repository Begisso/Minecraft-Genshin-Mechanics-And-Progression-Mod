package com.genshincraft.gcsim;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Unified gcsim-faithful timed combat modifier, stack, status, Nightsoul, Bond of Life,
 * and Moonsign/Hexerei engine attached to {@link PlayerGenshinData}.
 *
 * Mirrors gcsim's core modifier semantics:
 * - Named StatMods / AttackMods / ReactBonusMods with exact tick expiry & auto-purge on party removal
 * - Stackable counters (Navia Shrapnel, Alhaitham Mirrors, Itto Superstrength, Raiden Resolve, etc.)
 * - Nightsoul Points (0..100), Mavuika Fighting Spirit (0..200), Bond of Life (0..200%), Skirk Serpent's Subtlety (0..100)
 * - Auto-synced active-character HUD gauge snapshot for client display
 */
public final class GcsimBuffEngine {
    public enum AttackKind {
        ANY,
        NORMAL,
        CHARGED,
        PLUNGE,
        SKILL,
        BURST,
        LUNAR
    }

    public static final class TimedMod {
        public final String key;
        public final String ownerCharId; // "" for player/food/global; characterId for character/artifact/weapon mods
        public final boolean partyWide;
        public final boolean activeOnly;
        public final Element elementFilter; // null = all elements
        public final AttackKind tagFilter;
        public int remainingTicks;

        public double atkPct;
        public double flatAtk;
        public double hpPct;
        public double defPct;
        public double em;
        public double erPct;
        public double critRate;
        public double critDmg;
        public double dmgBonus;
        public double reactionDmgBonus;
        public double lunarDmgBonus;
        public double healingBonus;
        public double defIgnore;
        public double flatDmgBonus;
        public double shieldStrength;

        public TimedMod(String key, String ownerCharId, boolean partyWide, boolean activeOnly,
                        Element elementFilter, AttackKind tagFilter, int durationTicks) {
            this.key = key;
            this.ownerCharId = ownerCharId == null ? "" : ownerCharId;
            this.partyWide = partyWide;
            this.activeOnly = activeOnly;
            this.elementFilter = elementFilter;
            this.tagFilter = tagFilter == null ? AttackKind.ANY : tagFilter;
            this.remainingTicks = Math.max(1, durationTicks);
        }

        public TimedMod atkPct(double v) { this.atkPct = v; return this; }
        public TimedMod flatAtk(double v) { this.flatAtk = v; return this; }
        public TimedMod hpPct(double v) { this.hpPct = v; return this; }
        public TimedMod defPct(double v) { this.defPct = v; return this; }
        public TimedMod em(double v) { this.em = v; return this; }
        public TimedMod erPct(double v) { this.erPct = v; return this; }
        public TimedMod critRate(double v) { this.critRate = v; return this; }
        public TimedMod critDmg(double v) { this.critDmg = v; return this; }
        public TimedMod dmgBonus(double v) { this.dmgBonus = v; return this; }
        public TimedMod reactionDmgBonus(double v) { this.reactionDmgBonus = v; return this; }
        public TimedMod lunarDmgBonus(double v) { this.lunarDmgBonus = v; return this; }
        public TimedMod healingBonus(double v) { this.healingBonus = v; return this; }
        public TimedMod defIgnore(double v) { this.defIgnore = v; return this; }
        public TimedMod flatDmgBonus(double v) { this.flatDmgBonus = v; return this; }
        public TimedMod shieldStrength(double v) { this.shieldStrength = v; return this; }

        public boolean appliesToCharacter(String targetCharId, boolean isTargetActive) {
            if (remainingTicks <= 0) return false;
            if (activeOnly && !isTargetActive) return false;
            if (partyWide) return true;
            return !ownerCharId.isEmpty() && ownerCharId.equals(targetCharId);
        }

        public boolean appliesToHit(Element hitElement, AttackKind hitKind) {
            if (elementFilter != null && elementFilter != hitElement) return false;
            return tagFilter == AttackKind.ANY || tagFilter == hitKind;
        }
    }

    public record HitBonuses(
            double extraDmgBonus,
            double extraCritRate,
            double extraCritDmg,
            double extraFlatDmg,
            double extraDefIgnore,
            double extraReactionDmg,
            double extraLunarDmg
    ) {
        public static final HitBonuses NONE = new HitBonuses(0, 0, 0, 0, 0, 0, 0);
    }

    public record StatModSummary(
            double atkPct,
            double flatAtk,
            double hpPct,
            double defPct,
            double em,
            double erPct,
            double critRate,
            double critDmg,
            double allDmg,
            double normalDmg,
            double burstDmg,
            double healingBonus,
            double shieldStrength
    ) {
        public static final StatModSummary NONE = new StatModSummary(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public final Map<String, TimedMod> mods = new LinkedHashMap<>();
    public final Map<String, Integer> statuses = new LinkedHashMap<>();
    public final Map<String, String> statusOwners = new LinkedHashMap<>();
    public final Map<String, Integer> stacks = new LinkedHashMap<>();
    public final Map<String, String> stackOwners = new LinkedHashMap<>();
    public final Map<String, Double> accumulators = new LinkedHashMap<>();

    // Synced compact HUD gauge snapshot for active character's unique gcsim resource bar + dedicated Natlan Nightsoul bar!
    public String hudGaugeLabel = "";
    public float hudGaugeValue = 0f;
    public float hudGaugeMax = 100f;
    public int hudGaugeRgb = 0xFFFFFF;
    public float activeNightsoulValue = 0f;
    public float activeNightsoulMax = 100f;
    public boolean activeNightsoulBlessing = false;
    public int nightsoulBurstCooldownTicks = 0;
    private int nightsoulDrainSubTick = 0;

    // Exact gcsim Moonsign (Nod-Krai) & Hexerei (Witch's Homework) rosters
    private static final Set<String> MOONSIGN_CHARS = Set.of(
            "aino", "columbina", "flins", "illuga", "ineffa", "jahoda", "lauma", "linnea", "nefer", "zibai"
    );
    private static final Set<String> HEXEREI_CHARS = Set.of(
            "durin", "fischl", "mona", "nicole", "razor", "sucrose", "varka", "alice", "albedo", "klee", "venti"
    );
    private static final Set<String> NATLAN_NIGHTSOUL_CHARS = Set.of(
            "traveler_pyro", "mavuika", "xilonen", "citlali", "mualani", "kinich", "chasca",
            "ororon", "iansan", "varesa", "ifa", "kachina"
    );

    public static boolean isMoonsignChar(String charId) {
        return charId != null && MOONSIGN_CHARS.contains(charId);
    }

    public static boolean isHexereiChar(String charId) {
        return charId != null && HEXEREI_CHARS.contains(charId);
    }

    public static boolean isNightsoulChar(String charId) {
        return charId != null && NATLAN_NIGHTSOUL_CHARS.contains(charId);
    }

    public static int getMoonsignLevel(PlayerGenshinData data) {
        if (data == null) return 0;
        int lvl = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && isMoonsignChar(m.characterId)) lvl++;
        }
        return lvl;
    }

    public static boolean hasHexereiSecretRite(PlayerGenshinData data) {
        if (data == null) return false;
        int count = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && isHexereiChar(m.characterId)) count++;
        }
        return count >= 2;
    }

    public static int countNatlanParty(PlayerGenshinData data) {
        if (data == null) return 0;
        int count = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null && (isNightsoulChar(m.characterId) || "Natlan".equalsIgnoreCase(m.def().region()))) {
                count++;
            }
        }
        return count;
    }

    public void putMod(TimedMod mod) {
        if (mod == null || mod.key == null || mod.key.isEmpty()) return;
        mods.put(mod.key, mod);
    }

    public void removeMod(String key) {
        mods.remove(key);
    }

    public boolean hasMod(String key) {
        TimedMod m = mods.get(key);
        return m != null && m.remainingTicks > 0;
    }

    public void setStatus(String key, String ownerCharId, int ticks) {
        if (ticks <= 0) {
            statuses.remove(key);
            statusOwners.remove(key);
            return;
        }
        statuses.put(key, ticks);
        statusOwners.put(key, ownerCharId == null ? "" : ownerCharId);
    }

    public boolean hasStatus(String key) {
        return statuses.getOrDefault(key, 0) > 0;
    }

    public int getStatusTicks(String key) {
        return statuses.getOrDefault(key, 0);
    }

    public void clearStatus(String key) {
        statuses.remove(key);
        statusOwners.remove(key);
    }

    public int getStacks(String key) {
        return stacks.getOrDefault(key, 0);
    }

    public void setStacks(String key, String ownerCharId, int val, int max) {
        int clamped = Math.max(0, Math.min(max, val));
        if (clamped == 0) {
            stacks.remove(key);
            stackOwners.remove(key);
        } else {
            stacks.put(key, clamped);
            stackOwners.put(key, ownerCharId == null ? "" : ownerCharId);
        }
    }

    public int addStacks(String key, String ownerCharId, int delta, int max) {
        int next = Math.max(0, Math.min(max, getStacks(key) + delta));
        setStacks(key, ownerCharId, next, max);
        return next;
    }

    public double getAccum(String key) {
        return accumulators.getOrDefault(key, 0.0);
    }

    public void setAccum(String key, double val) {
        if (Math.abs(val) < 1e-6) accumulators.remove(key);
        else accumulators.put(key, val);
    }

    public double addAccum(String key, double delta, double max) {
        double next = Math.max(0.0, Math.min(max, getAccum(key) + delta));
        setAccum(key, next);
        return next;
    }

    // === Bond of Life (0..200% per character) ===
    public int getBondOfLife(String charId) {
        return getStacks("bol_" + charId);
    }

    public int addBondOfLife(String charId, int delta) {
        return addStacks("bol_" + charId, charId, delta, 200);
    }

    public void setBondOfLife(String charId, int val) {
        setStacks("bol_" + charId, charId, val, 200);
    }

    // === Nightsoul Points (0..100 per Natlan char + Pyro Traveler; smooth Nightsoul's Blessing drain!) ===
    public int getNightsoul(String charId) {
        return getStacks("nightsoul_" + charId);
    }

    public boolean isInNightsoulBlessing(String charId) {
        return isNightsoulChar(charId) && getNightsoul(charId) > 0;
    }

    public int addNightsoul(String charId, int delta, int max) {
        int next = addStacks("nightsoul_" + charId, charId, delta, max);
        if (next > 0 && isNightsoulChar(charId)) {
            setStatus("nightsoul_blessing_" + charId, charId, Math.max(40, next * 3));
        } else if (next <= 0) {
            clearStatus("nightsoul_blessing_" + charId);
        }
        return next;
    }

    public void setNightsoul(String charId, int val, int max) {
        setStacks("nightsoul_" + charId, charId, val, max);
        if (val > 0 && isNightsoulChar(charId)) {
            setStatus("nightsoul_blessing_" + charId, charId, Math.max(60, val * 3));
        } else {
            clearStatus("nightsoul_blessing_" + charId);
        }
    }

    public boolean tryTriggerNightsoulBurst(PlayerGenshinData data) {
        if (data == null || nightsoulBurstCooldownTicks > 0) return false;
        int natlan = countNatlanParty(data);
        if (natlan <= 0) return false;
        // Authentic Natlan Nightsoul Burst CD: 18s (1 Natlan), 12s (2 Natlan), 9s (3+ Natlan)!
        nightsoulBurstCooldownTicks = natlan >= 3 ? 180 : (natlan == 2 ? 240 : 360);
        return true;
    }

    public void tick() {
        if (nightsoulBurstCooldownTicks > 0) nightsoulBurstCooldownTicks--;
        nightsoulDrainSubTick++;
        if (nightsoulDrainSubTick >= 3) { // Drains ~6.67 Nightsoul pts/sec (100 pts ~ 15s, 60 pts ~ 9s!)
            nightsoulDrainSubTick = 0;
            for (String nc : NATLAN_NIGHTSOUL_CHARS) {
                int cur = getNightsoul(nc);
                if (cur > 0) {
                    int next = cur - 1;
                    setStacks("nightsoul_" + nc, nc, next, 100);
                    if (next <= 0) clearStatus("nightsoul_blessing_" + nc);
                }
            }
        }
        Iterator<Map.Entry<String, TimedMod>> mit = mods.entrySet().iterator();
        while (mit.hasNext()) {
            TimedMod m = mit.next().getValue();
            m.remainingTicks--;
            if (m.remainingTicks <= 0) mit.remove();
        }
        Iterator<Map.Entry<String, Integer>> sit = statuses.entrySet().iterator();
        while (sit.hasNext()) {
            Map.Entry<String, Integer> e = sit.next();
            int next = e.getValue() - 1;
            if (next <= 0) {
                sit.remove();
                statusOwners.remove(e.getKey());
            } else {
                e.setValue(next);
            }
        }
    }

    /** Automatically purges every mod, status, and stack owned by characters who left the 4-slot party! */
    public int purgeNonParty(Set<String> inParty) {
        int cleared = 0;
        Iterator<Map.Entry<String, TimedMod>> mit = mods.entrySet().iterator();
        while (mit.hasNext()) {
            String owner = mit.next().getValue().ownerCharId;
            if (!owner.isEmpty() && !inParty.contains(owner)) {
                mit.remove();
                cleared++;
            }
        }
        Iterator<Map.Entry<String, Integer>> sit = statuses.entrySet().iterator();
        while (sit.hasNext()) {
            String key = sit.next().getKey();
            String owner = statusOwners.getOrDefault(key, "");
            if (!owner.isEmpty() && !inParty.contains(owner)) {
                sit.remove();
                statusOwners.remove(key);
                cleared++;
            }
        }
        Iterator<Map.Entry<String, Integer>> stit = stacks.entrySet().iterator();
        while (stit.hasNext()) {
            String key = stit.next().getKey();
            String owner = stackOwners.getOrDefault(key, "");
            if (!owner.isEmpty() && !inParty.contains(owner)) {
                stit.remove();
                stackOwners.remove(key);
                cleared++;
            }
        }
        return cleared;
    }

    /** Aggregates persistent character-sheet stat bonuses (used by StatCalculator.compute). */
    public StatModSummary summarizeForCharacter(String charId, boolean isActive) {
        if (mods.isEmpty()) return StatModSummary.NONE;
        double atkPct = 0, flatAtk = 0, hpPct = 0, defPct = 0, em = 0, erPct = 0;
        double cr = 0, cd = 0, allDmg = 0, normDmg = 0, burstDmg = 0, heal = 0, shield = 0;
        for (TimedMod m : mods.values()) {
            if (!m.appliesToCharacter(charId, isActive)) continue;
            if (m.elementFilter != null) continue; // element-specific mods apply per-hit in evaluateHit
            if (m.tagFilter == AttackKind.ANY) {
                atkPct += m.atkPct;
                flatAtk += m.flatAtk;
                hpPct += m.hpPct;
                defPct += m.defPct;
                em += m.em;
                erPct += m.erPct;
                cr += m.critRate;
                cd += m.critDmg;
                allDmg += m.dmgBonus;
                heal += m.healingBonus;
                shield += m.shieldStrength;
            } else if (m.tagFilter == AttackKind.NORMAL) {
                normDmg += m.dmgBonus;
            } else if (m.tagFilter == AttackKind.BURST) {
                burstDmg += m.dmgBonus;
            }
        }
        return new StatModSummary(atkPct, flatAtk, hpPct, defPct, em, erPct, cr, cd, allDmg, normDmg, burstDmg, heal, shield);
    }

    /** Aggregates attack-specific & element-specific combat bonuses on a concrete damage roll! */
    public HitBonuses evaluateHit(String actorCharId, boolean isActorActive, Element hitElement, AttackKind hitKind) {
        if (mods.isEmpty()) return HitBonuses.NONE;
        double dmg = 0, cr = 0, cd = 0, flat = 0, defIg = 0, react = 0, lunar = 0;
        for (TimedMod m : mods.values()) {
            if (!m.appliesToCharacter(actorCharId, isActorActive)) continue;
            if (!m.appliesToHit(hitElement, hitKind)) continue;
            // Avoid double-counting general stats already folded into StatCalculator.compute
            boolean alreadyInStats = (m.elementFilter == null && m.tagFilter == AttackKind.ANY);
            boolean alreadyNormOrBurst = (m.elementFilter == null
                    && ((m.tagFilter == AttackKind.NORMAL && hitKind == AttackKind.NORMAL)
                        || (m.tagFilter == AttackKind.BURST && hitKind == AttackKind.BURST)));
            if (!alreadyInStats) {
                if (!alreadyNormOrBurst) dmg += m.dmgBonus;
                cr += m.critRate;
                cd += m.critDmg;
            }
            flat += m.flatDmgBonus;
            defIg += m.defIgnore;
            react += m.reactionDmgBonus;
            lunar += m.lunarDmgBonus;
        }
        return new HitBonuses(dmg, cr, cd, flat, Math.min(0.85, defIg), react, lunar);
    }

    /** Refreshes the compact active-character HUD resource bar for client sync! */
    public void refreshHudGauge(PlayerGenshinData data) {
        CharacterInstance act = data.getActiveCharacter();
        if (act == null) {
            hudGaugeLabel = "";
            hudGaugeValue = 0f;
            activeNightsoulValue = 0f;
            activeNightsoulBlessing = false;
            return;
        }
        String cid = act.characterId;
        int nsNow = getNightsoul(cid);
        activeNightsoulBlessing = isNightsoulChar(cid) && nsNow > 0;
        activeNightsoulValue = activeNightsoulBlessing ? nsNow : 0f;
        activeNightsoulMax = 100f;
        if ("wanderer".equals(cid) && data.wandererFlyingActive && data.wandererFlightPoints > 0f) {
            hudGaugeLabel = "Kuugoryoku";
            hudGaugeValue = data.wandererFlightPoints;
            hudGaugeMax = Math.max(100f, data.wandererFlightMaxPoints);
            hudGaugeRgb = 0x5EEAFF;
            return;
        }
        int bol = getBondOfLife(cid);
        if (bol > 0 && ("arlecchino".equals(cid) || "clorinde".equals(cid) || "sigewinne".equals(cid))) {
            hudGaugeLabel = "Bond of Life";
            hudGaugeValue = bol;
            hudGaugeMax = 200f;
            hudGaugeRgb = 0xFF3355;
            return;
        }
        if ("mavuika".equals(cid) && getStacks("fighting_spirit") > 0) {
            hudGaugeLabel = "Fighting Spirit";
            hudGaugeValue = getStacks("fighting_spirit");
            hudGaugeMax = 200f;
            hudGaugeRgb = 0xFF6A2B;
            return;
        }
        int ns = getNightsoul(cid);
        if (ns > 0 && isNightsoulChar(cid)) {
            hudGaugeLabel = "Nightsoul";
            hudGaugeValue = ns;
            hudGaugeMax = 100f;
            hudGaugeRgb = act.def().element().rgbColor();
            return;
        }
        if ("navia".equals(cid) && getStacks("navia_shrapnel") > 0) {
            hudGaugeLabel = "Crystal Shrapnel";
            hudGaugeValue = getStacks("navia_shrapnel");
            hudGaugeMax = 6f;
            hudGaugeRgb = 0xFFD966;
            return;
        }
        if ("alhaitham".equals(cid) && getStacks("alhaitham_mirrors") > 0) {
            hudGaugeLabel = "Chisel Mirrors";
            hudGaugeValue = getStacks("alhaitham_mirrors");
            hudGaugeMax = 3f;
            hudGaugeRgb = 0x66EE77;
            return;
        }
        if (("arataki_itto".equals(cid) || "itto".equals(cid)) && getStacks("itto_superstrength") > 0) {
            hudGaugeLabel = "Superstrength";
            hudGaugeValue = getStacks("itto_superstrength");
            hudGaugeMax = 5f;
            hudGaugeRgb = 0xFFCC44;
            return;
        }
        if ("raiden".equals(cid) && getStacks("raiden_resolve") > 0) {
            hudGaugeLabel = "Resolve";
            hudGaugeValue = getStacks("raiden_resolve");
            hudGaugeMax = 60f;
            hudGaugeRgb = 0xC878FF;
            return;
        }
        if ("skirk".equals(cid) && getStacks("skirk_subtlety") > 0) {
            hudGaugeLabel = "Serpent's Subtlety";
            hudGaugeValue = getStacks("skirk_subtlety");
            hudGaugeMax = 100f;
            hudGaugeRgb = 0x88E4FF;
            return;
        }
        if ("lyney".equals(cid) && getStacks("lyney_props") > 0) {
            hudGaugeLabel = "Prop Surplus";
            hudGaugeValue = getStacks("lyney_props");
            hudGaugeMax = 5f;
            hudGaugeRgb = 0xFF6655;
            return;
        }
        if ("flins".equals(cid) && hasStatus("flins_flame")) {
            hudGaugeLabel = "Manifest Flame";
            hudGaugeValue = getStatusTicks("flins_flame") / 20.0f;
            hudGaugeMax = 10f;
            hudGaugeRgb = 0xB888FF;
            return;
        }
        if ("furina".equals(cid) && data.furinaBurstTicks > 0) {
            hudGaugeLabel = "Fanfare";
            hudGaugeValue = data.furinaFanfareStacks;
            hudGaugeMax = 300f;
            hudGaugeRgb = 0x66CCFF;
            return;
        }
        hudGaugeLabel = "";
        hudGaugeValue = 0f;
    }
}
