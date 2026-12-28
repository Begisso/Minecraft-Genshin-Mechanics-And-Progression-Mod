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
    /** Wither tick interval: 10 ticks (0.5s — halved frequency, doubled tick damage -> same DPS, half the lag!). */
    public static final int WITHER_TICK_INTERVAL_TICKS = 10;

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
    private int lisaConductiveStacks = 0; // Lisa E Conductive stacks (0..3, shown as big purple numbers above foes!)
    private int lisaConductiveTicks = 0;
    private int tartagliaRiptideTicks = 0; // Tartaglia Riptide mark (18s, glowing 3-petal cyan mark!)
    private int tartagliaRiptideSlashIcd = 0;
    // Hu Tao Blood Blossom (crimson plum-blossom mark ticking Pyro DoT every 4s for 8s!)
    private int huTaoBloomTicks = 0;
    private int huTaoBloomAccum = 0;
    private java.util.UUID huTaoBloomOwner = null;
    private double huTaoBloomScaling = 0.0;
    private double huTaoBloomTf = 1.0;
    // Yoimiya Aurous Blaze (fire-flower mark from Q exploding in Pyro AoE every 2s when allies hit!)
    private int yoimiyaBlazeTicks = 0;
    private int yoimiyaBlazeIcd = 0;
    private java.util.UUID yoimiyaBlazeOwner = null;
    private double yoimiyaBlazeScaling = 0.0;
    private double yoimiyaBlazeTf = 1.0;
    // Yelan Lifeline Hydro thread mark (explodes on E release!)
    private int yelanMarkedTicks = 0;
    // Arlecchino Blood-Debt Directive -> upgrades after 5s (100t) to Blood-Debt Due (65% -> 130% BoL on CA absorb!)
    private int bloodDebtTicks = 0;
    private int bloodDebtAgeTicks = 0;
    private java.util.UUID bloodDebtOwner = null;
    // Charlotte Snappy Silhouette / Focused Impression periodic Cryo DoT mark (ticks every 1.5s = 30t!)
    private int charlotteMarkTicks = 0;
    private int charlotteMarkAccum = 0;
    private java.util.UUID charlotteMarkOwner = null;
    private double charlotteMarkScaling = 0.0;
    private double charlotteMarkTf = 1.0;
    // Mona Illusory Bubble stasis trap (pops on next hit for massive bonus Hydro AoE!)
    private int monaBubbleTicks = 0;
    private java.util.UUID monaBubbleOwner = null;
    private double monaBubbleScaling = 0.0;
    private double monaBubbleTf = 1.0;
    // Tartaglia C4 periodic off-field Riptide timer (every 4s = 80t!)
    private int tartagliaRiptideC4Accum = 0;
    private java.util.UUID tartagliaRiptideOwner = null;
    // Nilou Burst delayed 2nd hit (Lingering Aeon — detonates ~2.0s after initial Lotus Burst!)
    private int nilouLingeringAeonTicks = 0;
    private java.util.UUID nilouAeonOwnerUuid = null;
    private double nilouAeonScaling = 0.0;
    private double nilouAeonMult = 0.0;

    // Rimegrass (Cryo + Dendro): Rimequod 6s Thornveil & Galvanized Electro stacks (0..3)
    private int rimequodTicks = 0;
    private boolean rimequodRooted = false;
    private java.util.UUID rimequodOwnerUuid = null;
    private int rimequodSourceLevel = 1;
    private double rimequodSourceEm = 0.0;
    private double rimequodDmgBonus = 0.0;

    private int galvanizedStacks = 0;
    private int galvanizedTicks = 0;
    private java.util.UUID galvanizedOwnerUuid = null;
    private int galvanizedSourceLevel = 1;
    private double galvanizedSourceEm = 0.0;

    // Geo + Dendro Root slow (2x Freeze duration + earthy green-brown tint!)
    private int rootTicks = 0;

    // === PHOTO & ABYSS REACTION STATES ===
    // 1. Infrared (Photo + Pyro): next 3 elemental dmg instances trigger 1s delayed 1U Pyro + 3x Burn AoE
    public static final class DelayedInfrared {
        public int ticksLeft;
        public final java.util.UUID ownerUuid;
        public final int level;
        public final double em;
        public final double bonus;

        public DelayedInfrared(int ticksLeft, java.util.UUID ownerUuid, int level, double em, double bonus) {
            this.ticksLeft = ticksLeft;
            this.ownerUuid = ownerUuid;
            this.level = level;
            this.em = em;
            this.bonus = bonus;
        }
    }
    private int infraredCharges = 0;
    private java.util.UUID infraredOwnerUuid = null;
    private int infraredSourceLevel = 1;
    private double infraredSourceEm = 0.0;
    private double infraredSourceBonus = 0.0;
    private final List<DelayedInfrared> pendingInfrareds = new ArrayList<>();
    private final List<DelayedInfrared> readyInfrareds = new ArrayList<>();

    // 2. Ultraviolet (Photo + Electro): 12s UV glow, +(30% + 0.03% * EM) elemental DMG taken
    private int ultravioletTicks = 0;
    private double ultravioletDmgBonus = 0.30;

    // 3. Photosynthesis (Photo + Dendro): 12s, every 3s deals 10% of taken DMG as Dendro + applies 1U Dendro
    private int photosynthesisTicks = 0;
    private int photosynthesisTickAccum = 0;
    private double photosynthesisAccumDmg = 0.0;
    private java.util.UUID photosynthesisOwnerUuid = null;
    private int photosynthesisSourceLevel = 1;
    private double photosynthesisSourceEm = 0.0;

    // 4. Luminescence (Photo + Cryo): light-blue transparent, cannot deal DMG, allows elemental applications, takes ONLY Transformative reaction DMG (+50%)
    public static final double LUMINESCENCE_TRANSFORMATIVE_MULTIPLIER = 1.50;
    private int luminescenceTicks = 0;

    // 5. Purify (Photo + Abyss): 1.5x Photo (or Abyss) DMG taken for 4 + 0.01*EM seconds
    private int purifyPhotoTicks = 0;
    private int purifyAbyssTicks = 0;

    // 6. Wither (Abyss + Dendro): 0.5x Burning DMG, 2x duration, infectious, both Abyss & Dendro persist
    private int witherTicks = 0;
    private int witherTickAccum = 0;
    private java.util.UUID witherOwnerUuid = null;
    private int witherSourceLevel = 1;
    private double witherSourceEm = 0.0;

    // 7. Disrupt (Abyss + Cryo): +60% DMG taken, CC-immune, +100% DMG dealt converted to Cryo
    private int disruptTicks = 0;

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

    /** Applies an innate aura (used for Photo-elemental mobs like Stray, Shulker, Phantom, Guardian, Photo Slime). */
    public void setInnateAura(Element element, float gauge, float decayPerSecond) {
        if (element == null || element == Element.PHYSICAL || gauge <= 0.001f) return;
        GaugeEntry existing = auras.get(element);
        if (existing != null) {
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

    /**
     * Forces an active aura (e.g., Barbara's 1-tick self-Hydro pulse) to expire cleanly after exactly
     * {@code durationTicks} server ticks instead of lingering for seconds.
     */
    public void setTransientAuraDurationTicks(Element element, int durationTicks) {
        GaugeEntry existing = auras.get(element);
        if (existing == null || durationTicks <= 0) return;
        float rate = (existing.gauge * 20.0f) / durationTicks;
        existing.decayPerSecond = Math.max(existing.decayPerSecond, rate + 0.05f);
    }

    public int getLisaConductiveStacks() { return lisaConductiveTicks > 0 ? lisaConductiveStacks : 0; }

    public int addLisaConductiveStack(int add) {
        lisaConductiveStacks = Math.max(0, Math.min(3, getLisaConductiveStacks() + add));
        lisaConductiveTicks = lisaConductiveStacks > 0 ? 300 : 0; // 15s authentic duration
        return lisaConductiveStacks;
    }

    public int consumeLisaConductiveStacks() {
        int s = getLisaConductiveStacks();
        lisaConductiveStacks = 0;
        lisaConductiveTicks = 0;
        return s;
    }

    public boolean hasRiptide() { return tartagliaRiptideTicks > 0; }

    public void applyRiptide(int durationTicks) {
        tartagliaRiptideTicks = Math.max(tartagliaRiptideTicks, Math.max(1, durationTicks));
    }

    public boolean consumeRiptide() {
        if (tartagliaRiptideTicks <= 0) return false;
        tartagliaRiptideTicks = 0;
        return true;
    }

    public boolean tryConsumeRiptideSlashIcd() {
        if (tartagliaRiptideTicks <= 0 || tartagliaRiptideSlashIcd > 0) return false;
        tartagliaRiptideSlashIcd = 30; // 1.5s authentic Riptide Slash ICD
        return true;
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
        if (isDisrupted()) return; // Disrupt grants complete CC immunity!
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
        if (isDisrupted()) return; // Disrupt grants complete CC immunity!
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
                || rimequodTicks > 0
                || galvanizedStacks > 0
                || rootTicks > 0
                || infraredCharges > 0
                || !pendingInfrareds.isEmpty()
                || ultravioletTicks > 0
                || photosynthesisTicks > 0
                || luminescenceTicks > 0
                || purifyPhotoTicks > 0
                || purifyAbyssTicks > 0
                || witherTicks > 0
                || disruptTicks > 0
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
        rimequodTicks = 0;
        rimequodRooted = false;
        rimequodOwnerUuid = null;
        galvanizedStacks = 0;
        galvanizedTicks = 0;
        galvanizedOwnerUuid = null;
        rootTicks = 0;
        infraredCharges = 0;
        pendingInfrareds.clear();
        readyInfrareds.clear();
        ultravioletTicks = 0;
        ultravioletDmgBonus = 0.0;
        photosynthesisTicks = 0;
        photosynthesisTickAccum = 0;
        photosynthesisAccumDmg = 0.0;
        luminescenceTicks = 0;
        purifyPhotoTicks = 0;
        purifyAbyssTicks = 0;
        witherTicks = 0;
        witherTickAccum = 0;
        disruptTicks = 0;
        resShredTicks.clear();
        resShredAmount.clear();
        return hadAny;
    }

    public boolean isQuickened() {
        return quickenGauge > 0.001f;
    }

    /** True if any client-visible aura, debuff halo, or character mark is currently active on this entity. */
    public boolean hasVisibleClientState() {
        if (!auras.isEmpty()) {
            for (GaugeEntry e : auras.values()) {
                if (e.gauge > 0.001f) return true;
            }
        }
        return frozenGauge > 0.001f
                || quickenGauge > 0.001f
                || burningTicks > 0
                || electroStunTicks > 0
                || seedOfSkandhaTicks > 0
                || rootTicks > 0
                || ultravioletTicks > 0
                || luminescenceTicks > 0
                || disruptTicks > 0
                || witherTicks > 0
                || purifyPhotoTicks > 0
                || purifyAbyssTicks > 0
                || infraredCharges > 0
                || photosynthesisTicks > 0
                || lisaConductiveStacks > 0
                || tartagliaRiptideTicks > 0
                || huTaoBloomTicks > 0
                || yoimiyaBlazeTicks > 0
                || yelanMarkedTicks > 0
                || hasShield();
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

    // Rimequod Thornveil (6s = 120 ticks)
    public boolean hasRimequod() { return rimequodTicks > 0; }
    public boolean isRimequodActive() { return rimequodTicks > 0; }
    public boolean isRimequodRooted() { return rimequodTicks > 0 && rimequodRooted; }
    public int getRimequodTicks() { return rimequodTicks; }
    public java.util.UUID getRimequodOwnerUuid() { return rimequodOwnerUuid; }
    public int getRimequodSourceLevel() { return rimequodSourceLevel; }
    public double getRimequodSourceEm() { return rimequodSourceEm; }
    public double getRimequodDmgBonus() { return rimequodDmgBonus; }
    public double getRimequodSourceBonus() { return rimequodDmgBonus; }

    public void applyRimequod(int durationTicks, boolean rooted, java.util.UUID ownerUuid,
                              int sourceLevel, double sourceEm, double dmgBonus) {
        this.rimequodTicks = Math.max(this.rimequodTicks, Math.max(1, durationTicks));
        this.rimequodRooted = rooted && !isDisrupted();
        this.rimequodOwnerUuid = ownerUuid;
        this.rimequodSourceLevel = Math.max(1, sourceLevel);
        this.rimequodSourceEm = Math.max(0.0, sourceEm);
        this.rimequodDmgBonus = Math.max(0.0, dmgBonus);
    }

    // Galvanized (Electro inside Rimeline Sporefield, max 3 stacks)
    public int getGalvanizedStacks() { return galvanizedTicks > 0 ? galvanizedStacks : 0; }
    public java.util.UUID getGalvanizedOwnerUuid() { return galvanizedOwnerUuid; }
    public int getGalvanizedSourceLevel() { return galvanizedSourceLevel; }
    public double getGalvanizedSourceEm() { return galvanizedSourceEm; }

    public int addGalvanizedStack() {
        return addGalvanizedStack(this.galvanizedOwnerUuid, Math.max(1, this.galvanizedSourceLevel), this.galvanizedSourceEm);
    }

    public int addGalvanizedStack(java.util.UUID ownerUuid, int sourceLevel, double sourceEm) {
        this.galvanizedStacks = Math.min(3, (this.galvanizedTicks > 0 ? this.galvanizedStacks : 0) + 1);
        this.galvanizedTicks = 200; // 10s
        this.galvanizedOwnerUuid = ownerUuid;
        this.galvanizedSourceLevel = Math.max(1, sourceLevel);
        this.galvanizedSourceEm = Math.max(0.0, sourceEm);
        return this.galvanizedStacks;
    }

    public int consumeGalvanizedStacks() {
        int s = getGalvanizedStacks();
        this.galvanizedStacks = 0;
        this.galvanizedTicks = 0;
        return s;
    }

    // Geo + Dendro Root slow (2x Freeze duration + green-brown earthy tint)
    public boolean isRooted() { return rootTicks > 0; }
    public int getRootTicks() { return rootTicks; }
    public void applyRoot(int ticks) {
        if (isDisrupted()) return; // Disrupt grants CC immunity!
        this.rootTicks = Math.max(this.rootTicks, Math.max(0, ticks));
    }

    // === PHOTO & ABYSS ACCESSORS ===
    // 1. Infrared (Photo + Pyro)
    public int getInfraredCharges() { return infraredCharges; }
    public void applyInfrared(int charges, java.util.UUID ownerUuid, int level, double em, double bonus) {
        this.infraredCharges = Math.max(this.infraredCharges, Math.max(1, charges));
        this.infraredOwnerUuid = ownerUuid;
        this.infraredSourceLevel = Math.max(1, level);
        this.infraredSourceEm = Math.max(0.0, em);
        this.infraredSourceBonus = Math.max(0.0, bonus);
    }
    /** Called when an elemental DMG instance hits this target: consumes 1 Infrared charge & queues a 1-second (20-tick) flare! */
    public boolean consumeInfraredOnElementalHit() {
        if (this.infraredCharges <= 0) return false;
        this.infraredCharges--;
        this.pendingInfrareds.add(new DelayedInfrared(20, infraredOwnerUuid, infraredSourceLevel, infraredSourceEm, infraredSourceBonus));
        return true;
    }
    public List<DelayedInfrared> drainReadyInfrareds() {
        if (readyInfrareds.isEmpty()) return List.of();
        List<DelayedInfrared> out = new ArrayList<>(readyInfrareds);
        readyInfrareds.clear();
        return out;
    }

    // 2. Ultraviolet (Photo + Electro)
    public boolean isUltraviolet() { return ultravioletTicks > 0; }
    public int getUltravioletTicks() { return ultravioletTicks; }
    public double getUltravioletBonus() { return ultravioletTicks > 0 ? ultravioletDmgBonus : 0.0; }
    public double getUltravioletElementalDmgMultiplier(Element incoming) {
        if (ultravioletTicks <= 0 || incoming == null || incoming == Element.PHYSICAL) return 1.0;
        return 1.0 + ultravioletDmgBonus;
    }
    public void applyUltraviolet(int durationTicks, double bonusFraction) {
        this.ultravioletTicks = Math.max(this.ultravioletTicks, Math.max(1, durationTicks));
        this.ultravioletDmgBonus = Math.max(this.ultravioletDmgBonus, Math.max(0.30, bonusFraction));
    }

    // 3. Photosynthesis (Photo + Dendro)
    public boolean isPhotosynthesisActive() { return photosynthesisTicks > 0; }
    public int getPhotosynthesisTicks() { return photosynthesisTicks; }
    public double getPhotosynthesisAccumDmg() { return photosynthesisAccumDmg; }
    public java.util.UUID getPhotosynthesisOwnerUuid() { return photosynthesisOwnerUuid; }
    public int getPhotosynthesisSourceLevel() { return photosynthesisSourceLevel; }
    public double getPhotosynthesisSourceEm() { return photosynthesisSourceEm; }
    public void applyPhotosynthesis(int durationTicks, java.util.UUID ownerUuid, int level, double em) {
        this.photosynthesisTicks = Math.max(this.photosynthesisTicks, Math.max(1, durationTicks));
        this.photosynthesisOwnerUuid = ownerUuid;
        this.photosynthesisSourceLevel = Math.max(1, level);
        this.photosynthesisSourceEm = Math.max(0.0, em);
    }
    public void recordPhotosynthesisDamage(double dmg) {
        if (this.photosynthesisTicks > 0 && dmg > 0.0) {
            this.photosynthesisAccumDmg += dmg;
        }
    }

    // 4. Luminescence (Photo + Cryo)
    public boolean isLuminescent() { return luminescenceTicks > 0; }
    public int getLuminescenceTicks() { return luminescenceTicks; }
    public void applyLuminescence(int durationTicks) {
        this.luminescenceTicks = Math.max(this.luminescenceTicks, Math.max(1, durationTicks));
    }
    /**
     * While Luminescent, a target is immune to direct/non-transformative damage (0.0x),
     * still allows elemental applications, and takes +50% DMG (1.5x) from Transformative reactions!
     */
    public double getLuminescenceTransformativeMultiplier(ReactionType reactionType) {
        if (luminescenceTicks <= 0) return 1.0;
        if (reactionType != null && reactionType.category() == ReactionType.Category.TRANSFORMATIVE) {
            return LUMINESCENCE_TRANSFORMATIVE_MULTIPLIER;
        }
        return 0.0;
    }

    // 5. Purify (Photo + Abyss)
    public boolean isPurifiedForPhoto() { return purifyPhotoTicks > 0; }
    public boolean isPurifiedForAbyss() { return purifyAbyssTicks > 0; }
    public void applyPurifyPhoto(int durationTicks) {
        this.purifyPhotoTicks = Math.max(this.purifyPhotoTicks, Math.max(1, durationTicks));
    }
    public void applyPurifyAbyss(int durationTicks) {
        this.purifyAbyssTicks = Math.max(this.purifyAbyssTicks, Math.max(1, durationTicks));
    }
    public double getPurifyDmgMultiplier(Element incoming) {
        if (incoming == Element.PHOTO && purifyPhotoTicks > 0) return 1.5;
        if (incoming == Element.ABYSS && purifyAbyssTicks > 0) return 1.5;
        return 1.0;
    }

    // 6. Wither (Abyss + Dendro)
    public boolean isWithering() { return witherTicks > 0; }
    public int getWitherTicks() { return witherTicks; }
    public java.util.UUID getWitherOwnerUuid() { return witherOwnerUuid; }
    public int getWitherSourceLevel() { return witherSourceLevel; }
    public double getWitherSourceEm() { return witherSourceEm; }
    public void startWither(int durationTicks, int sourceLevel, double sourceEm, java.util.UUID ownerUuid) {
        this.witherTicks = Math.max(this.witherTicks, Math.max(1, durationTicks));
        this.witherSourceLevel = Math.max(1, sourceLevel);
        this.witherSourceEm = Math.max(0.0, sourceEm);
        if (ownerUuid != null) this.witherOwnerUuid = ownerUuid;
        // Both Abyss & Dendro auras persist while Wither is active!
        setAura(Element.ABYSS, Math.max(getGauge(Element.ABYSS), 1.0f), 0.1f);
        setAura(Element.DENDRO, Math.max(getGauge(Element.DENDRO), 1.0f), 0.1f);
    }

    // 7. Disrupt (Abyss + Cryo)
    public boolean isDisrupted() { return disruptTicks > 0; }
    public int getDisruptTicks() { return disruptTicks; }
    public void applyDisrupt(int durationTicks) {
        this.disruptTicks = Math.max(this.disruptTicks, Math.max(1, durationTicks));
        // Disrupt grants complete CC immunity — clear existing CC immediately!
        this.frozenGauge = 0f;
        this.electroStunTicks = 0;
        this.rimequodRooted = false;
        this.rootTicks = 0;
    }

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

    /** Stackable Elemental Shield (Thoma Blazing Barrier & Kirara Catbox hits): adds HP up to maxCap & refreshes duration! */
    public void stackShield(Element element, float addAmount, float maxCap, int durationTicks, String ownerCharId) {
        String normalizedOwner = ownerCharId == null ? "" : ownerCharId;
        if (this.shieldHp > 0.01f && this.shieldElement == element && normalizedOwner.equals(this.shieldOwnerCharId)) {
            this.shieldHp = Math.min(maxCap, this.shieldHp + addAmount);
            this.shieldMaxHp = Math.max(this.shieldMaxHp, this.shieldHp);
            this.shieldDurationTicks = Math.max(this.shieldDurationTicks, durationTicks);
        } else {
            grantShield(element, Math.min(maxCap, addAmount), durationTicks, normalizedOwner);
        }
    }

    /**
     * Restores HP to an active shield up to its original {@code shieldMaxHp} (used by Lan Yan C2 "Dance Fabrics"!).
     * Never exceeds {@code shieldMaxHp} and returns the actual amount restored.
     */
    public float regenerateShield(float restoreAmount) {
        if (!hasShield() || restoreAmount <= 0f) return 0f;
        float before = this.shieldHp;
        this.shieldHp = Math.min(this.shieldMaxHp, this.shieldHp + restoreAmount);
        return Math.max(0f, this.shieldHp - before);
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

    public record TickEvents(
            boolean triggerElectroCharged,
            boolean triggerBurning,
            boolean triggerNilouAeon,
            boolean triggerRimequodBloom,
            boolean triggerInfrared,
            boolean triggerPhotosynthesis,
            double photosynthesisBurstDmg,
            boolean triggerWither
    ) {}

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
        if (lisaConductiveTicks > 0) {
            lisaConductiveTicks--;
            if (lisaConductiveTicks == 0) lisaConductiveStacks = 0;
        }
        if (tartagliaRiptideTicks > 0) {
            tartagliaRiptideTicks--;
            tartagliaRiptideC4Accum++;
        } else {
            tartagliaRiptideC4Accum = 0;
        }
        if (tartagliaRiptideSlashIcd > 0) tartagliaRiptideSlashIcd--;
        if (bloodDebtTicks > 0) {
            bloodDebtTicks--;
            bloodDebtAgeTicks++;
        } else {
            bloodDebtAgeTicks = 0;
        }
        if (charlotteMarkTicks > 0) {
            charlotteMarkTicks--;
            charlotteMarkAccum++;
        } else {
            charlotteMarkAccum = 0;
        }
        if (monaBubbleTicks > 0) monaBubbleTicks--;
        if (huTaoBloomTicks > 0) {
            huTaoBloomTicks--;
            huTaoBloomAccum++;
        } else {
            huTaoBloomAccum = 0;
        }
        if (yoimiyaBlazeTicks > 0) yoimiyaBlazeTicks--;
        if (yoimiyaBlazeIcd > 0) yoimiyaBlazeIcd--;
        if (yelanMarkedTicks > 0) yelanMarkedTicks--;
        boolean nilouAeonTrigger = false;
        if (nilouLingeringAeonTicks > 0) {
            nilouLingeringAeonTicks--;
            if (nilouLingeringAeonTicks == 0) {
                nilouAeonTrigger = true;
            }
        }
        boolean rimequodBloomTrigger = false;
        if (rimequodTicks > 0) {
            rimequodTicks--;
            if (rimequodTicks == 0) {
                rimequodRooted = false;
                rimequodBloomTrigger = true;
            }
        }
        if (galvanizedTicks > 0) {
            galvanizedTicks--;
            if (galvanizedTicks == 0) {
                galvanizedStacks = 0;
            }
        }
        if (rootTicks > 0) {
            rootTicks--;
        }

        // Photo + Pyro: Infrared 1-second delayed procs
        boolean infraredReady = false;
        if (!pendingInfrareds.isEmpty()) {
            Iterator<DelayedInfrared> irIt = pendingInfrareds.iterator();
            while (irIt.hasNext()) {
                DelayedInfrared d = irIt.next();
                d.ticksLeft--;
                if (d.ticksLeft <= 0) {
                    readyInfrareds.add(d);
                    irIt.remove();
                    infraredReady = true;
                }
            }
        }

        // Photo + Electro: Ultraviolet 12s countdown
        if (ultravioletTicks > 0) {
            ultravioletTicks--;
            if (ultravioletTicks == 0) ultravioletDmgBonus = 0.0;
        }

        // Photo + Dendro: Photosynthesis 12s, fires every 3s (60 ticks) -> 10% taken DMG as Dendro + 1U Dendro!
        boolean photoSynthFire = false;
        double photoSynthDmg = 0.0;
        if (photosynthesisTicks > 0) {
            photosynthesisTicks--;
            photosynthesisTickAccum++;
            if (photosynthesisTickAccum >= 60) {
                photosynthesisTickAccum = 0;
                photoSynthFire = true;
                photoSynthDmg = photosynthesisAccumDmg * 0.10;
                photosynthesisAccumDmg = 0.0;
            }
            if (photosynthesisTicks == 0) {
                photosynthesisTickAccum = 0;
                photosynthesisAccumDmg = 0.0;
            }
        }

        if (luminescenceTicks > 0) luminescenceTicks--;
        if (purifyPhotoTicks > 0) purifyPhotoTicks--;
        if (purifyAbyssTicks > 0) purifyAbyssTicks--;
        if (disruptTicks > 0) disruptTicks--;

        // Abyss + Dendro: Wither (2x Burning duration, ticks every 10 ticks at 1.0x Burning DMG -> same DPS, half lag!)
        boolean witherTick = false;
        if (witherTicks > 0) {
            witherTicks--;
            setAura(Element.ABYSS, Math.max(getGauge(Element.ABYSS), 0.8f), 0.1f);
            setAura(Element.DENDRO, Math.max(getGauge(Element.DENDRO), 0.8f), 0.1f);
            witherTickAccum++;
            if (witherTickAccum >= WITHER_TICK_INTERVAL_TICKS) {
                witherTickAccum = 0;
                witherTick = true;
            }
        } else {
            witherTickAccum = 0;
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

        return new TickEvents(ecTick, burnTick, nilouAeonTrigger, rimequodBloomTrigger,
                infraredReady, photoSynthFire, photoSynthDmg, witherTick);
    }

    public void applyHuTaoBloom(int ticks, java.util.UUID owner, double scaling, double tf) {
        this.huTaoBloomTicks = Math.max(this.huTaoBloomTicks, ticks);
        this.huTaoBloomOwner = owner;
        this.huTaoBloomScaling = scaling;
        this.huTaoBloomTf = tf;
    }
    public boolean hasHuTaoBloom() { return huTaoBloomTicks > 0; }
    public boolean pollHuTaoBloomTick() {
        if (huTaoBloomTicks > 0 && huTaoBloomAccum >= 80) {
            huTaoBloomAccum = 0;
            return true;
        }
        return false;
    }
    public java.util.UUID getHuTaoBloomOwner() { return huTaoBloomOwner; }
    public double getHuTaoBloomScaling() { return huTaoBloomScaling; }
    public double getHuTaoBloomTf() { return huTaoBloomTf; }

    public void applyYoimiyaBlaze(int ticks, java.util.UUID owner, double scaling, double tf) {
        this.yoimiyaBlazeTicks = Math.max(this.yoimiyaBlazeTicks, ticks);
        this.yoimiyaBlazeOwner = owner;
        this.yoimiyaBlazeScaling = scaling;
        this.yoimiyaBlazeTf = tf;
    }
    public boolean hasYoimiyaBlaze() { return yoimiyaBlazeTicks > 0; }
    public boolean tryConsumeYoimiyaBlazeProc() {
        if (yoimiyaBlazeTicks > 0 && yoimiyaBlazeIcd <= 0) {
            yoimiyaBlazeIcd = 40; // 2.0s authentic Genshin Aurous Blaze ICD!
            return true;
        }
        return false;
    }
    public java.util.UUID getYoimiyaBlazeOwner() { return yoimiyaBlazeOwner; }
    public double getYoimiyaBlazeScaling() { return yoimiyaBlazeScaling; }
    public double getYoimiyaBlazeTf() { return yoimiyaBlazeTf; }

    public void applyYelanMarked(int ticks) { this.yelanMarkedTicks = Math.max(this.yelanMarkedTicks, ticks); }
    public void clearYelanMarked() { this.yelanMarkedTicks = 0; }
    public boolean isYelanMarked() { return yelanMarkedTicks > 0; }

    // Arlecchino Blood-Debt Directive (65% BoL) -> upgrades after 5s (100t) to Blood-Debt Due (130% BoL)!
    public void applyBloodDebt(int durationTicks, java.util.UUID ownerUuid) {
        if (this.bloodDebtTicks <= 0) this.bloodDebtAgeTicks = 0;
        this.bloodDebtTicks = Math.max(this.bloodDebtTicks, durationTicks);
        this.bloodDebtOwner = ownerUuid;
    }
    public boolean hasBloodDebt() { return bloodDebtTicks > 0; }
    public boolean isBloodDebtDue() { return bloodDebtTicks > 0 && bloodDebtAgeTicks >= 100; }
    public int consumeBloodDebt(java.util.UUID claimant) {
        if (bloodDebtTicks <= 0) return 0;
        if (claimant != null && bloodDebtOwner != null && !claimant.equals(bloodDebtOwner)) return 0;
        int bol = isBloodDebtDue() ? 130 : 65;
        bloodDebtTicks = 0;
        bloodDebtAgeTicks = 0;
        bloodDebtOwner = null;
        return bol;
    }

    // Charlotte Snappy Silhouette / Focused Impression periodic Cryo DoT
    public void applyCharlotteMark(int ticks, java.util.UUID ownerUuid, double scaling, double tf) {
        this.charlotteMarkTicks = Math.max(this.charlotteMarkTicks, ticks);
        this.charlotteMarkOwner = ownerUuid;
        this.charlotteMarkScaling = scaling;
        this.charlotteMarkTf = tf;
    }
    public boolean hasCharlotteMark() { return charlotteMarkTicks > 0; }
    public boolean pollCharlotteMarkTick() {
        if (charlotteMarkTicks > 0 && charlotteMarkAccum >= 30) {
            charlotteMarkAccum = 0;
            return true;
        }
        return false;
    }
    public java.util.UUID getCharlotteMarkOwner() { return charlotteMarkOwner; }
    public double getCharlotteMarkScaling() { return charlotteMarkScaling; }
    public double getCharlotteMarkTf() { return charlotteMarkTf; }

    // Mona Illusory Bubble stasis trap (pops on next hit!)
    public void applyMonaBubble(int ticks, java.util.UUID ownerUuid, double scaling, double tf) {
        this.monaBubbleTicks = Math.max(this.monaBubbleTicks, ticks);
        this.monaBubbleOwner = ownerUuid;
        this.monaBubbleScaling = scaling;
        this.monaBubbleTf = tf;
    }
    public boolean hasMonaBubble() { return monaBubbleTicks > 0; }
    public boolean consumeMonaBubble() {
        if (monaBubbleTicks <= 0) return false;
        monaBubbleTicks = 0;
        return true;
    }
    public java.util.UUID getMonaBubbleOwner() { return monaBubbleOwner; }
    public double getMonaBubbleScaling() { return monaBubbleScaling; }
    public double getMonaBubbleTf() { return monaBubbleTf; }

    // Tartaglia Riptide owner & C4 4s periodic trigger
    public void setTartagliaRiptideOwner(java.util.UUID ownerUuid) { this.tartagliaRiptideOwner = ownerUuid; }
    public java.util.UUID getTartagliaRiptideOwner() { return tartagliaRiptideOwner; }
    public boolean pollTartagliaC4Tick() {
        if (tartagliaRiptideTicks > 0 && tartagliaRiptideC4Accum >= 80) {
            tartagliaRiptideC4Accum = 0;
            return true;
        }
        return false;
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
