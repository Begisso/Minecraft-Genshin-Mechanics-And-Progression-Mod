package com.genshincraft.element;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tracks elemental auras (Gauge Units + decay), special composite auras (Frozen, Quicken, Burning),
 * debuffs (Superconduct Phys RES shred, VV Elemental RES shred, Xilonen Sample shred),
 * per-entity Elemental Shield, and Internal Cooldown (ICD) state.
 */
public class AuraState {
    public static final class GaugeEntry {
        public float gauge;
        public float decayPerSecond;

        public GaugeEntry(float gauge, float decayPerSecond) {
            this.gauge = gauge;
            this.decayPerSecond = decayPerSecond;
        }
    }

    public static final class IcdTracker {
        public long lastResetTick;
        public int hitCount;

        public IcdTracker(long tick) {
            this.lastResetTick = tick;
            this.hitCount = 0;
        }
    }

    private final EnumMap<Element, GaugeEntry> auras = new EnumMap<>(Element.class);

    public static final float PLAYER_FREEZE_DURATION_MULTIPLIER = 0.25f;
    public static final int ELECTRO_CHARGED_MICROSTUN_TICKS = 5; // 0.25s at 20 TPS

    // Special composite auras / durations (in ticks, 20 ticks = 1 second)
    private float frozenGauge = 0f;
    private float quickenGauge = 0f;
    private int burningTicks = 0;
    private int burningTickAccum = 0;
    private int burningSourceLevel = 1;
    private double burningSourceEm = 0.0;

    private int electroChargedTickAccum = 0;
    private int electroChargedSourceLevel = 1;
    private double electroChargedSourceEm = 0.0;
    private int electroStunTicks = 0;

    // Debuffs
    private int superconductTicks = 0; // -40% Physical RES for 12s (240 ticks)
    private final EnumMap<Element, Integer> resShredTicks = new EnumMap<>(Element.class);
    private final EnumMap<Element, Double> resShredAmount = new EnumMap<>(Element.class);
    // Authentic gcsim stacking named RES shreds, DEF shreds, and target marks (Riptide, Blood Blossom, Omen, etc.)
    public static final class TimedDebuff {
        public double value;
        public int ticks;
        public Element element;
        public TimedDebuff(double value, int ticks, Element element) {
            this.value = value;
            this.ticks = ticks;
            this.element = element;
        }
    }
    private final Map<String, TimedDebuff> namedResShreds = new HashMap<>();
    private final Map<String, TimedDebuff> namedDefShreds = new HashMap<>();
    private final Map<String, Integer> targetMarks = new HashMap<>();
    private int seedOfSkandhaTicks = 0; // Nahida E mark
    private int qiqiTalismanTicks = 0;  // Qiqi Burst / A4 Fortune-Preserving Talisman mark
    // Nilou Burst delayed 2nd hit (Lingering Aeon — detonates ~2.0s after initial Lotus Burst!)
    private int nilouLingeringAeonTicks = 0;
    private java.util.UUID nilouAeonOwnerUuid = null;
    private double nilouAeonScaling = 0.0;
    private double nilouAeonMult = 0.0;

    // Shield (for players or shielded entities)
    private Element shieldElement = Element.GEO;
    private float shieldHp = 0f;
    private float shieldMaxHp = 0f;
    private int shieldDurationTicks = 0;
    private String shieldOwnerCharId = ""; // "" for Crystallize shards; characterId for character-cast shields

    // Standard ICD: 2.5s (50 ticks) or every 3 hits per attack source key
    private final Map<String, IcdTracker> icdMap = new HashMap<>();

    public boolean hasAura(Element element) {
        GaugeEntry entry = auras.get(element);
        return entry != null && entry.gauge > 0.001f;
    }

    public float getGauge(Element element) {
        GaugeEntry entry = auras.get(element);
        return entry == null ? 0f : entry.gauge;
    }

    public void setAura(Element element, float gauge, float decayPerSecond) {
        if (!element.canPersistAsAura() || gauge <= 0.001f) {
            auras.remove(element);
            return;
        }
        GaugeEntry existing = auras.get(element);
        if (existing != null) {
            // Refreshing an existing aura keeps the existing decay rate and takes the max gauge
            existing.gauge = Math.max(existing.gauge, gauge);
        } else {
            auras.put(element, new GaugeEntry(gauge, decayPerSecond));
        }
    }

    public void consumeAura(Element element, float amount) {
        GaugeEntry existing = auras.get(element);
        if (existing == null) return;
        existing.gauge -= amount;
        if (existing.gauge <= 0.001f) {
            auras.remove(element);
        }
    }

    public void clearAura(Element element) {
        auras.remove(element);
    }

    public List<Element> getActiveAuraElements() {
        List<Element> list = new ArrayList<>();
        for (Map.Entry<Element, GaugeEntry> e : auras.entrySet()) {
            if (e.getValue().gauge > 0.001f) {
                list.add(e.getKey());
            }
        }
        return list;
    }

    public boolean isFrozen() {
        return frozenGauge > 0.001f;
    }

    public float getFrozenGauge() {
        return frozenGauge;
    }

    public void applyFrozen(float gauge) {
        applyFrozen(gauge, false);
    }

    /**
     * Applies Freeze gauge; on players, Freeze duration is quartered (0.25x).
     */
    public void applyFrozen(float gauge, boolean isPlayer) {
        float scaled = isPlayer ? gauge * PLAYER_FREEZE_DURATION_MULTIPLIER : gauge;
        float cap = isPlayer ? (4.0f * PLAYER_FREEZE_DURATION_MULTIPLIER) : 4.0f;
        this.frozenGauge = Math.max(this.frozenGauge, Math.min(cap, Math.max(0f, scaled)));
    }

    public void clearFrozen() {
        this.frozenGauge = 0f;
    }

    public boolean isElectroStunned() {
        return electroStunTicks > 0;
    }

    public int getElectroStunTicks() {
        return electroStunTicks;
    }

    public void applyElectroStun(int ticks) {
        this.electroStunTicks = Math.max(this.electroStunTicks, Math.max(0, ticks));
    }

    public void clearElectroStun() {
        this.electroStunTicks = 0;
    }

    /**
     * Clears ALL active elemental applications (auras, Frozen, Quicken, Burning,
     * Electro-Charged stun/ticks, Superconduct, elemental RES shreds, and elemental marks).
     * Used when drinking Milk Bucket or cleansing effects. Preserves active protective Shields.
     *
     * @return true if at least one elemental application or debuff was active and cleared.
     */
    public boolean clearElementalApplications() {
        boolean hadAny = !auras.isEmpty()
                || frozenGauge > 0.001f
                || quickenGauge > 0.001f
                || burningTicks > 0
                || electroChargedTickAccum > 0
                || electroStunTicks > 0
                || superconductTicks > 0
                || seedOfSkandhaTicks > 0
                || qiqiTalismanTicks > 0
                || nilouLingeringAeonTicks > 0
                || !resShredTicks.isEmpty();
        auras.clear();
        frozenGauge = 0f;
        quickenGauge = 0f;
        burningTicks = 0;
        burningTickAccum = 0;
        electroChargedTickAccum = 0;
        electroStunTicks = 0;
        superconductTicks = 0;
        seedOfSkandhaTicks = 0;
        qiqiTalismanTicks = 0;
        nilouLingeringAeonTicks = 0;
        nilouAeonOwnerUuid = null;
        resShredTicks.clear();
        resShredAmount.clear();
        return hadAny;
    }

    public boolean isQuickened() {
        return quickenGauge > 0.001f;
    }

    public float getQuickenGauge() {
        return quickenGauge;
    }

    public void applyQuicken(float gauge) {
        this.quickenGauge = Math.max(this.quickenGauge, gauge);
    }

    public void consumeQuicken(float amount) {
        this.quickenGauge = Math.max(0f, this.quickenGauge - amount);
    }

    public boolean isBurning() {
        return burningTicks > 0 && hasAura(Element.DENDRO);
    }

    public void startBurning(int durationTicks, int sourceLevel, double sourceEm) {
        this.burningTicks = Math.max(this.burningTicks, durationTicks);
        this.burningSourceLevel = sourceLevel;
        this.burningSourceEm = sourceEm;
        // Burning maintains a Pyro aura
        setAura(Element.PYRO, Math.max(getGauge(Element.PYRO), 1.6f), 0.1333f);
    }

    public void setElectroChargedSource(int sourceLevel, double sourceEm) {
        this.electroChargedSourceLevel = sourceLevel;
        this.electroChargedSourceEm = sourceEm;
    }

    public int getElectroChargedSourceLevel() {
        return electroChargedSourceLevel;
    }

    public double getElectroChargedSourceEm() {
        return electroChargedSourceEm;
    }

    public int getBurningSourceLevel() {
        return burningSourceLevel;
    }

    public double getBurningSourceEm() {
        return burningSourceEm;
    }

    public boolean hasSuperconduct() {
        return superconductTicks > 0;
    }

    public void applySuperconduct(int ticks) {
        this.superconductTicks = Math.max(this.superconductTicks, ticks);
    }

    public void applyResShred(Element element, double shredFraction, int ticks) {
        int currentTicks = resShredTicks.getOrDefault(element, 0);
        double currentShred = resShredAmount.getOrDefault(element, 0.0);
        resShredTicks.put(element, Math.max(currentTicks, ticks));
        resShredAmount.put(element, Math.max(currentShred, shredFraction));
    }

    /** Authentic gcsim keyed stacking RES shred (distinct keys like "vv_pyro" + "zhongli" + "citlali" stack!). */
    public void applyNamedResShred(String sourceKey, Element element, double shredFraction, int ticks) {
        if (sourceKey == null || sourceKey.isEmpty() || element == null || shredFraction <= 0.0 || ticks <= 0) return;
        namedResShreds.put(sourceKey + "_" + element.id(), new TimedDebuff(shredFraction, ticks, element));
    }

    /** Authentic gcsim keyed stacking enemy DEF shred (Lisa A4 -15%, Razor C4 -15%, Klee C2 -23%, Ayaka C4 -30%, Mavuika C2 -20%, etc.). */
    public void applyDefShred(String sourceKey, double shredFraction, int ticks) {
        if (sourceKey == null || sourceKey.isEmpty() || shredFraction <= 0.0 || ticks <= 0) return;
        namedDefShreds.put(sourceKey, new TimedDebuff(shredFraction, ticks, null));
    }

    public double getTotalDefShred() {
        double sum = 0.0;
        for (TimedDebuff d : namedDefShreds.values()) {
            if (d.ticks > 0) sum += d.value;
        }
        return Math.min(0.90, sum);
    }

    public void applyMark(String markKey, int ticks) {
        if (markKey == null || markKey.isEmpty() || ticks <= 0) return;
        targetMarks.put(markKey, Math.max(targetMarks.getOrDefault(markKey, 0), ticks));
    }

    public boolean hasMark(String markKey) {
        return targetMarks.getOrDefault(markKey, 0) > 0;
    }

    public void clearMark(String markKey) {
        targetMarks.remove(markKey);
    }

    public double getTotalResShred(Element element) {
        double shred = 0.0;
        if (element == Element.PHYSICAL && superconductTicks > 0) {
            shred += 0.40;
        }
        if (resShredTicks.getOrDefault(element, 0) > 0) {
            shred += resShredAmount.getOrDefault(element, 0.0);
        }
        for (TimedDebuff d : namedResShreds.values()) {
            if (d.ticks > 0 && (d.element == element || d.element == null)) {
                shred += d.value;
            }
        }
        return shred;
    }

    public boolean hasSeedOfSkandha() {
        return seedOfSkandhaTicks > 0;
    }

    public void applySeedOfSkandha(int ticks) {
        this.seedOfSkandhaTicks = Math.max(this.seedOfSkandhaTicks, ticks);
    }

    public boolean hasQiqiTalisman() {
        return qiqiTalismanTicks > 0;
    }

    public void applyQiqiTalisman(int ticks) {
        this.qiqiTalismanTicks = Math.max(this.qiqiTalismanTicks, ticks);
    }

    public boolean hasNilouLingeringAeon() {
        return nilouLingeringAeonTicks > 0;
    }

    public void applyNilouLingeringAeon(int delayTicks, java.util.UUID ownerUuid, double scaling, double mult) {
        this.nilouLingeringAeonTicks = Math.max(1, delayTicks);
        this.nilouAeonOwnerUuid = ownerUuid;
        this.nilouAeonScaling = scaling;
        this.nilouAeonMult = mult;
    }

    public java.util.UUID getNilouAeonOwnerUuid() { return nilouAeonOwnerUuid; }
    public double getNilouAeonScaling() { return nilouAeonScaling; }
    public double getNilouAeonMult() { return nilouAeonMult; }

    // Shield management
    public void grantShield(Element element, float amount, int durationTicks) {
        grantShield(element, amount, durationTicks, "");
    }

    public void grantShield(Element element, float amount, int durationTicks, String ownerCharId) {
        String normalizedOwner = ownerCharId == null ? "" : ownerCharId;
        if (amount >= this.shieldHp || this.shieldHp <= 0.01f) {
            this.shieldElement = element;
            this.shieldHp = amount;
            this.shieldMaxHp = Math.max(amount, 1.0f);
            this.shieldDurationTicks = durationTicks;
            this.shieldOwnerCharId = normalizedOwner;
        } else {
            this.shieldDurationTicks = Math.max(this.shieldDurationTicks, durationTicks);
        }
    }

    public boolean hasShield() {
        return shieldHp > 0.01f && shieldDurationTicks > 0;
    }

    public Element getShieldElement() {
        return shieldElement;
    }

    public float getShieldHp() {
        return shieldHp;
    }

    public float getShieldMaxHp() {
        return shieldMaxHp;
    }

    public String getShieldOwnerCharId() {
        return shieldOwnerCharId;
    }

    public void clearShield() {
        this.shieldHp = 0f;
        this.shieldMaxHp = 0f;
        this.shieldDurationTicks = 0;
        this.shieldOwnerCharId = "";
    }

    /**
     * Clears an active character-cast shield if its caster is no longer in the active 4-slot party.
     * Crystallize shard shields (empty ownerCharId) are left intact.
     *
     * @return true if a character-cast shield was cleared.
     */
    public boolean clearShieldIfOwnerNotIn(Set<String> activePartyIds) {
        if (!hasShield() || shieldOwnerCharId == null || shieldOwnerCharId.isEmpty()) {
            return false;
        }
        if (activePartyIds == null || !activePartyIds.contains(shieldOwnerCharId)) {
            clearShield();
            return true;
        }
        return false;
    }

    /**
     * Absorbs incoming damage with the shield (250% effectiveness vs matching element,
     * 150% vs all elements for Geo shields, matching Genshin).
     *
     * @return remaining unabsorbed damage.
     */
    public float absorbShieldDamage(float incomingDamage, Element damageElement) {
        if (!hasShield() || incomingDamage <= 0f) {
            return incomingDamage;
        }
        float effectiveness = 1.0f;
        if (shieldElement == Element.GEO) {
            effectiveness = 1.5f;
        } else if (damageElement == shieldElement) {
            effectiveness = 2.5f;
        }
        float effectiveShield = shieldHp * effectiveness;
        if (effectiveShield >= incomingDamage) {
            shieldHp -= incomingDamage / effectiveness;
            return 0f;
        } else {
            float leftover = incomingDamage - effectiveShield;
            clearShield();
            return leftover;
        }
    }

    /**
     * Standard Genshin ICD rule: 2.5s (50 ticks) OR every 3rd hit (hit 1, 4, 7...) passes.
     */
    public boolean checkAndConsumeIcd(String sourceKey, long currentTick, boolean ignoreIcd) {
        if (ignoreIcd || sourceKey == null || sourceKey.isEmpty()) {
            return true;
        }
        IcdTracker tracker = icdMap.get(sourceKey);
        if (tracker == null || (currentTick - tracker.lastResetTick) >= 50L) {
            tracker = new IcdTracker(currentTick);
            tracker.hitCount = 1;
            icdMap.put(sourceKey, tracker);
            return true;
        }
        tracker.hitCount++;
        // Every 3rd hit after the 1st: 1, 4, 7, ... -> (hitCount - 1) % 3 == 0
        return ((tracker.hitCount - 1) % 3) == 0;
    }

    public record TickEvents(boolean triggerElectroCharged, boolean triggerBurning, boolean triggerNilouAeon) {}

    /**
     * Advances auras, composite effects, debuffs, and shields by 1 server tick (1/20 s).
     */
    public TickEvents tick() {
        float dt = 0.05f; // 1/20 second

        // Decay standard auras
        Iterator<Map.Entry<Element, GaugeEntry>> it = auras.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Element, GaugeEntry> e = it.next();
            e.getValue().gauge -= e.getValue().decayPerSecond * dt;
            if (e.getValue().gauge <= 0.001f) {
                it.remove();
            }
        }

        // Decay Frozen (~0.4 U/s base)
        if (frozenGauge > 0f) {
            frozenGauge = Math.max(0f, frozenGauge - 0.45f * dt);
        }

        // Decay Quicken (1U ~ 9s)
        if (quickenGauge > 0f) {
            quickenGauge = Math.max(0f, quickenGauge - 0.11f * dt);
        }

        // Electro-Charged coexistence tick every 20 ticks (1.0s)
        boolean ecTick = false;
        if (hasAura(Element.HYDRO) && hasAura(Element.ELECTRO)) {
            electroChargedTickAccum++;
            if (electroChargedTickAccum >= 20) {
                electroChargedTickAccum = 0;
                consumeAura(Element.HYDRO, 0.4f);
                consumeAura(Element.ELECTRO, 0.4f);
                ecTick = true;
            }
        } else {
            electroChargedTickAccum = 0;
        }

        // Burning tick every 5 ticks (0.25s) while Dendro remains
        boolean burnTick = false;
        if (burningTicks > 0 && hasAura(Element.DENDRO)) {
            burningTicks--;
            consumeAura(Element.DENDRO, 0.4f * dt);
            burningTickAccum++;
            if (burningTickAccum >= 5) {
                burningTickAccum = 0;
                burnTick = true;
            }
            if (!hasAura(Element.DENDRO)) {
                burningTicks = 0;
            }
        } else {
            burningTicks = 0;
            burningTickAccum = 0;
        }

        if (electroStunTicks > 0) electroStunTicks--;
        if (superconductTicks > 0) superconductTicks--;
        if (seedOfSkandhaTicks > 0) seedOfSkandhaTicks--;
        if (qiqiTalismanTicks > 0) qiqiTalismanTicks--;
        boolean nilouAeonTrigger = false;
        if (nilouLingeringAeonTicks > 0) {
            nilouLingeringAeonTicks--;
            if (nilouLingeringAeonTicks == 0) {
                nilouAeonTrigger = true;
            }
        }

        for (Element el : Element.values()) {
            int rem = resShredTicks.getOrDefault(el, 0);
            if (rem > 0) {
                if (rem == 1) {
                    resShredTicks.remove(el);
                    resShredAmount.remove(el);
                } else {
                    resShredTicks.put(el, rem - 1);
                }
            }
        }
        namedResShreds.values().removeIf(d -> --d.ticks <= 0);
        namedDefShreds.values().removeIf(d -> --d.ticks <= 0);
        targetMarks.entrySet().removeIf(e -> {
            int n = e.getValue() - 1;
            if (n <= 0) return true;
            e.setValue(n);
            return false;
        });

        if (shieldDurationTicks > 0) {
            shieldDurationTicks--;
            if (shieldDurationTicks == 0) {
                clearShield();
            }
        }

        return new TickEvents(ecTick, burnTick, nilouAeonTrigger);
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        CompoundTag auraTag = new CompoundTag();
        for (Map.Entry<Element, GaugeEntry> e : auras.entrySet()) {
            CompoundTag ge = new CompoundTag();
            ge.putFloat("g", e.getValue().gauge);
            ge.putFloat("d", e.getValue().decayPerSecond);
            auraTag.put(e.getKey().id(), ge);
        }
        nbt.put("auras", auraTag);
        nbt.putFloat("frozen", frozenGauge);
        nbt.putFloat("quicken", quickenGauge);
        nbt.putInt("burning", burningTicks);
        nbt.putInt("ecStun", electroStunTicks);
        nbt.putInt("superconduct", superconductTicks);
        nbt.putInt("skandha", seedOfSkandhaTicks);
        nbt.putString("shieldEl", shieldElement.id());
        nbt.putFloat("shieldHp", shieldHp);
        nbt.putFloat("shieldMax", shieldMaxHp);
        nbt.putInt("shieldDur", shieldDurationTicks);
        nbt.putString("shieldOwner", shieldOwnerCharId == null ? "" : shieldOwnerCharId);
        return nbt;
    }

    public static AuraState fromNbt(CompoundTag nbt) {
        AuraState state = new AuraState();
        CompoundTag auraTag = nbt.getCompoundOrEmpty("auras");
        for (String key : auraTag.keySet()) {
            Element el = Element.fromId(key);
            CompoundTag ge = auraTag.getCompoundOrEmpty(key);
            state.setAura(el, ge.getFloatOr("g", 0f), Math.max(0.05f, ge.getFloatOr("d", 0.1f)));
        }
        state.frozenGauge = nbt.getFloatOr("frozen", 0f);
        state.quickenGauge = nbt.getFloatOr("quicken", 0f);
        state.burningTicks = nbt.getIntOr("burning", 0);
        state.electroStunTicks = Math.max(0, nbt.getIntOr("ecStun", 0));
        state.superconductTicks = nbt.getIntOr("superconduct", 0);
        state.seedOfSkandhaTicks = nbt.getIntOr("skandha", 0);
        state.shieldElement = Element.fromId(nbt.getStringOr("shieldEl", "geo"));
        state.shieldHp = nbt.getFloatOr("shieldHp", 0f);
        state.shieldMaxHp = nbt.getFloatOr("shieldMax", 0f);
        state.shieldDurationTicks = nbt.getIntOr("shieldDur", 0);
        state.shieldOwnerCharId = nbt.getStringOr("shieldOwner", "");
        return state;
    }
}
