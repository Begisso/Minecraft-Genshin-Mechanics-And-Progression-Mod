package com.genshincraft.data;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.StatCalculator;
import com.genshincraft.element.Element;
import com.genshincraft.gacha.GachaEngine;
import com.genshincraft.gacha.PityState;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Server-authoritative per-player Genshin progression & live combat state.
 * Persisted via Fabric Attachment API with copyOnDeath() so party characters,
 * weapons, artifacts, materials, unlocked banners, and gacha pity are NEVER lost on death.
 */
public class PlayerGenshinData {
    public final Map<String, CharacterInstance> roster = new LinkedHashMap<>();
    public final String[] party = new String[4];
    public int activePartyIndex = 0;
    public static final int COMBAT_SWAP_LOCK_TICKS = 400; // 20 seconds after taking or dealing damage
    public static final int BARBARA_C6_COOLDOWN_TICKS = 15 * 60 * 20; // 15 minutes (18,000 ticks) authentic Barbara C6 CD
    public static final int BURST_ANIM_TICKS = 28; // 1.40s authentic Genshin Burst i-frames + movement lock + 3rd-person camera!

    public int swapCooldownTicks = 0;
    public int combatSwapLockTicks = 0;
    public int barbaraC6CooldownTicks = 0;
    public int burstAnimTicks = 0;
    /** Optional OP sandbox element imbue ("photo", "abyss", or "") for testing Photo/Abyss reactions directly. */
    public String sandboxImbueElement = "";

    public final Map<UUID, WeaponInstance> weapons = new LinkedHashMap<>();
    public final Map<UUID, ArtifactInstance> artifacts = new LinkedHashMap<>();

    // Banners discovered through exploration
    public final Set<String> unlockedBanners = new LinkedHashSet<>();
    public PityState pity = new PityState();

    // Upgrade materials (Minecraft-native pools)
    public int characterExpPool = 1500;
    public int talentBooks = 6;
    public int crowns = 0;
    public int weaponOre = 20;
    public int artifactEssence = 15;
    public int mora = 5000;
    public int dustOfAzoth = 18;
    /** 4-tier Elemental Ascension Gems per Element: [0]=Grain, [1]=Shard, [2]=Stone, [3]=Gem */
    public final EnumMap<Element, int[]> elementalGemTiers = new EnumMap<>(Element.class);
    /** Collected Oculi per Element (20=Unlock Traveler Element, 40/60/80/100/120/140=C1..C6!). */
    public final EnumMap<Element, Integer> oculiCollected = new EnumMap<>(Element.class);
    /** Persistent Team Presets (6 slots × 4 characters). */
    public static final int TEAM_PRESET_COUNT = 6;
    public final String[][] teamPresets = new String[TEAM_PRESET_COUNT][4];
    public final String[] teamPresetNames = new String[TEAM_PRESET_COUNT];
    /** Statue of the Seven stored healing pool (regenerates passively; max scales with ALL Traveler elements & constellations!). */
    public float statueStoredHeal = 88.0f;
    public final Set<String> unlockedRecipes = new LinkedHashSet<>();

    // Persistent Archive discoveries (Characters discovered = roster.keySet(); undiscovered entries show as "???")
    public final Set<String> discoveredWeapons = new LinkedHashSet<>();
    public final Set<String> discoveredArtifactSets = new LinkedHashSet<>();
    public final Set<String> discoveredGadgets = new LinkedHashSet<>();
    public final Set<String> discoveredMobs = new LinkedHashSet<>();
    public final Set<String> discoveredBosses = new LinkedHashSet<>();
    public final Set<String> discoveredLocalLegends = new LinkedHashSet<>();
    public final Set<String> discoveredShields = new LinkedHashSet<>();

    public boolean discoverWeapon(String id) { return id != null && !id.isBlank() && discoveredWeapons.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public boolean discoverArtifactSet(String id) { return id != null && !id.isBlank() && discoveredArtifactSets.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public long peakWorldLevelExp = 0L;
    public int lastNotifiedWorldLevel = 0;
    public transient long favonianEnchantCdTick = 0L;
    public transient long harmonicEnchantCdTick = 0L;
    public transient long sacrificialEnchantCdTick = 0L;
    public transient long siphonEnchantCdTick = 0L;
    public transient long prismaticEnchantCdTick = 0L;
    public transient long volleyEnergyCdTick = 0L;
    public transient long detonatorEnchantCdTick = 0L;
    public transient long crystalAegisCdTick = 0L;
    public transient long sanctuaryEnchantCdTick = 0L;
    public transient int quickswapEnchantTicks = 0;
    public transient String quickswapEnchantCharId = "";
    public transient int quickswapEnchantLevel = 0;

    public int getWorldLevel() {
        return com.genshincraft.progression.WorldLevelProgression.computeWorldLevel(this);
    }

    public WeaponInstance getEquippedWeapon(CharacterInstance ci) {
        if (ci == null || ci.equippedWeaponUuid == null) return null;
        return weapons.get(ci.equippedWeaponUuid);
    }

    public Set<UUID> getAllEquippedWeaponUuids() {
        Set<UUID> equipped = new LinkedHashSet<>();
        for (CharacterInstance ci : roster.values()) {
            if (ci != null && ci.equippedWeaponUuid != null) {
                equipped.add(ci.equippedWeaponUuid);
            }
        }
        return equipped;
    }

    /**
     * Strict weapon fodder eligibility rule:
     * 5★ weapons can NEVER be consumed as leveling fodder! Also protects equipped weapons and the target itself.
     */
    public static boolean isWeaponConsumableFodder(WeaponInstance weapon, Set<UUID> equippedWeapons, UUID excludeTargetUuid) {
        if (weapon == null) return false;
        if (weapon.def().rarity() >= 5) return false;
        if (weapon.uuid.equals(excludeTargetUuid)) return false;
        return equippedWeapons == null || !equippedWeapons.contains(weapon.uuid);
    }

    public static int weaponFodderLevelGain(WeaponInstance fodder) {
        if (fodder == null || fodder.def().rarity() >= 5) return 0;
        int rar = fodder.def().rarity();
        return rar >= 4 ? (8 + fodder.level / 8) : (4 + fodder.level / 10);
    }

    /** Consumes one eligible 1★-4★ weapon as fodder to level {@code targetUuid}. Strictly blocks 5★ weapons! */
    public int feedWeaponFodder(UUID targetUuid, UUID fodderUuid) {
        if (targetUuid == null || fodderUuid == null) return 0;
        WeaponInstance target = weapons.get(targetUuid);
        WeaponInstance fodder = weapons.get(fodderUuid);
        if (target == null || fodder == null || target.level >= target.maxLevelForAscension()) return 0;
        if (!isWeaponConsumableFodder(fodder, getAllEquippedWeaponUuids(), targetUuid)) return 0;
        int gain = weaponFodderLevelGain(fodder);
        int before = target.level;
        if (!target.levelUp(gain)) return 0;
        weapons.remove(fodderUuid);
        return target.level - before;
    }

    /** Auto-feeds up to {@code maxPieces} unequipped 1★-4★ weapons (strictly clamped <= 4★ — NEVER 5★!). */
    public int autoFeedWeaponFodder(UUID targetUuid, int maxRarity, int maxPieces) {
        WeaponInstance target = weapons.get(targetUuid);
        if (target == null || target.level >= target.maxLevelForAscension()) return 0;
        int safeMaxRarity = Math.min(4, Math.max(1, maxRarity));
        Set<UUID> equipped = getAllEquippedWeaponUuids();
        List<WeaponInstance> candidates = new ArrayList<>();
        for (WeaponInstance w : weapons.values()) {
            if (isWeaponConsumableFodder(w, equipped, targetUuid) && w.def().rarity() <= safeMaxRarity) {
                candidates.add(w);
            }
        }
        candidates.sort((a, b) -> {
            int cmp = Integer.compare(a.def().rarity(), b.def().rarity());
            return cmp != 0 ? cmp : Integer.compare(a.level, b.level);
        });
        int fed = 0;
        for (WeaponInstance fodder : candidates) {
            if (fed >= maxPieces || target.level >= target.maxLevelForAscension()) break;
            if (feedWeaponFodder(targetUuid, fodder.uuid) > 0) {
                fed++;
            }
        }
        return fed;
    }

    public boolean discoverGadget(String id) { return id != null && !id.isBlank() && discoveredGadgets.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public boolean discoverMob(String id) { return id != null && !id.isBlank() && discoveredMobs.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public boolean discoverBoss(String id) { return id != null && !id.isBlank() && discoveredBosses.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public boolean discoverLocalLegend(String id) { return id != null && !id.isBlank() && discoveredLocalLegends.add(id.toLowerCase(java.util.Locale.ROOT)); }
    public boolean discoverShield(String id) { return id != null && !id.isBlank() && discoveredShields.add(id.toLowerCase(java.util.Locale.ROOT)); }

    /** Auto-records all currently owned Genshin Weapons & Artifact Sets into the persistent Archive sets. */
    public boolean syncOwnedCollectionDiscoveries() {
        boolean changed = false;
        for (WeaponInstance w : weapons.values()) {
            if (w != null && w.weaponId != null && discoverWeapon(w.weaponId)) changed = true;
        }
        for (ArtifactInstance a : artifacts.values()) {
            if (a != null && a.set != null && discoverArtifactSet(a.set.id())) changed = true;
        }
        return changed;
    }

    public long archiveDiscoveryHash() {
        long h = 17L;
        h = h * 31L + discoveredWeapons.size();
        h = h * 31L + discoveredArtifactSets.size();
        h = h * 31L + discoveredGadgets.size();
        h = h * 31L + discoveredMobs.size();
        h = h * 31L + discoveredBosses.size();
        h = h * 31L + discoveredLocalLegends.size();
        h = h * 31L + discoveredShields.size();
        return h;
    }

    // Transient active combat deployables / team buffs (not persisted across restarts)
    public final List<ActiveDeployable> deployables = new ArrayList<>();
    /** Unified gcsim timed buff, stack, status, Nightsoul, Bond-of-Life & resource engine! */
    public final com.genshincraft.gcsim.GcsimBuffEngine gcsim = new com.genshincraft.gcsim.GcsimBuffEngine();
    public int foodAtkBuffTicks = 0;
    public double foodAtkPct = 0.0;
    public double foodCritRate = 0.0;
    public int foodDefBuffTicks = 0;
    public double foodDefPct = 0.0;
    public int foodStaminaBuffTicks = 0;
    public double foodStaminaReduction = 0.0;
    public static final double BENNETT_FIELD_RADIUS = 12.0; // Doubled Fantastic Voyage red circle radius!
    public int bennettFieldTicks = 0;
    public double bennettBaseAtkBuff = 0.0;
    public String bennettFieldOwnerCharId = "";
    public double bennettFieldX = 0.0;
    public double bennettFieldY = 0.0;
    public double bennettFieldZ = 0.0;

    public boolean isInBennettField(double px, double pz) {
        if (bennettFieldTicks <= 0) return false;
        if (bennettFieldX == 0.0 && bennettFieldZ == 0.0) return true;
        double dx = px - bennettFieldX;
        double dz = pz - bennettFieldZ;
        return (dx * dx + dz * dz) <= BENNETT_FIELD_RADIUS * BENNETT_FIELD_RADIUS;
    }
    public int barbaraLoopTicks = 0;
    public boolean barbaraHasA4 = false;
    public int furinaBurstTicks = 0;
    public boolean furinaHasC1 = false;
    public int furinaFanfareStacks = 0;
    public int xilonenSampleTicks = 0;
    public static final int ANEMO_TORNADO_DURATION_TICKS = 120; // Authentic 6.0s Gust Surge Tornado!
    public static final double ANEMO_TORNADO_SPEED = 0.16;      // Blocks/tick (~3.2 blocks/sec forward surge)
    public int anemoTornadoTicks = 0;
    public double anemoTornadoX = 0.0;
    public double anemoTornadoY = 0.0;
    public double anemoTornadoZ = 0.0;
    public double anemoTornadoDirX = 0.0;
    public double anemoTornadoDirZ = 1.0;
    public Element anemoTornadoElement = Element.ANEMO;
    public int anemoTornadoHitCd = 0;

    /** Authentic Genshin / gcsim Anemo Traveler Gust Surge absorption priority: Cryo > Pyro > Hydro > Electro! */
    public static Element resolveTornadoAbsorptionPriority(boolean hasCryo, boolean hasPyro,
                                                           boolean hasHydro, boolean hasElectro) {
        if (hasCryo) return Element.CRYO;
        if (hasPyro) return Element.PYRO;
        if (hasHydro) return Element.HYDRO;
        if (hasElectro) return Element.ELECTRO;
        return null;
    }

    public static final double NAHIDA_SHRINE_RADIUS = 20.4;
    public static final double NAHIDA_SHRINE_Y_BELOW = 4.0;
    public static final double NAHIDA_SHRINE_Y_ABOVE = 18.0;

    public int nahidaShrineTicks = 0;
    public double nahidaEmShare = 0.0;
    public double nahidaShrineX = 0.0;
    public double nahidaShrineY = 0.0;
    public double nahidaShrineZ = 0.0;
    public int nahidaTriKarmaCooldownTicks = 0;

    /** True if the given world position lies inside Nahida's active Shrine of Maya dome area. */
    public boolean isInsideNahidaShrine(double x, double y, double z) {
        if (nahidaShrineTicks <= 0) return false;
        double dx = x - nahidaShrineX;
        double dz = z - nahidaShrineZ;
        if (dx * dx + dz * dz > NAHIDA_SHRINE_RADIUS * NAHIDA_SHRINE_RADIUS) return false;
        return y >= (nahidaShrineY - NAHIDA_SHRINE_Y_BELOW) && y <= (nahidaShrineY + NAHIDA_SHRINE_Y_ABOVE);
    }
    public int nilouBountyTicks = 0;
    public int nilouWaterRingTicks = 0;
    // Authentic Nod-Krai Lunar-Bloom Verdant Dew (0..3 crescent moons) & Lauma Frostgrove / Pale Hymn!
    public int verdantDewStacks = 0;
    public int verdantDewCooldownTicks = 0;
    public int laumaMoonSongStacks = 0;
    public int laumaPaleHymnStacks = 0;
    public int laumaPaleHymnTicks = 0;
    public double laumaPaleHymnBonus = 0.0;
    public int laumaSanctuaryTicks = 0;
    // Authentic Nod-Krai Ineffa (Birgitta + A4 EM), Columbina (Gravity Ripple + Lunar Domain),
    // Zibai (Lunar Phase Shift + Radiance 0..100 + Spirit Steed's Stride),
    // Lunar-Crystallize (3 Moondrift Statues + Moondrift Harmony), & Lunar-Charged (Thundercloud)!
    public int zibaiPhaseTicks = 0;
    public float zibaiRadiance = 0f;
    public int zibaiStridesUsed = 0;
    public int zibaiRadianceNaIcdTicks = 0;
    public int zibaiRadianceLcrIcdTicks = 0;
    public int zibaiSelenicDescentTicks = 0;
    public boolean zibaiC1FirstStrideBonus = false;
    public boolean zibaiC4ScattermoonReady = false;

    public int columbinaRippleTicks = 0;
    public float columbinaGravity = 0f;
    public float columbinaGravLc = 0f;
    public float columbinaGravLb = 0f;
    public float columbinaGravLcr = 0f;
    public int columbinaGravityWindowTicks = 0;
    public int columbinaDominantLunar = 0; // 0=Bloom, 1=Charged, 2=Crystallize
    public int columbinaDomainTicks = 0;
    public double columbinaDomainX = 0.0;
    public double columbinaDomainY = 0.0;
    public double columbinaDomainZ = 0.0;
    public int columbinaA1Stacks = 0;
    public int columbinaA1Ticks = 0;

    public int ineffaBirgittaTicks = 0;
    public double ineffaBirgittaX = 0.0;
    public double ineffaBirgittaY = 0.0;
    public double ineffaBirgittaZ = 0.0;
    public int ineffaA4EmTicks = 0;
    public double ineffaA4EmBonus = 0.0;

    public int moondriftTicks = 0;
    public int moondriftTriggerCount = 0;
    public int moondriftHarmonyIcdTicks = 0;
    public double moondriftX = 0.0;
    public double moondriftY = 0.0;
    public double moondriftZ = 0.0;

    public int thundercloudTicks = 0;
    public int thundercloudStrikeCdTicks = 0;
    public double thundercloudX = 0.0;
    public double thundercloudY = 0.0;
    public double thundercloudZ = 0.0;

    // Genshin Dash charges (2 consecutive dashes) & Universal Plunge state
    public int dashCharges = 2;
    public int dashChargeCooldownTicks = 0;
    public int dashInternalCdTicks = 0;
    public boolean plungingActive = false;
    public double plungeStartY = 0.0;
    public int plungeTicks = 0;
    public boolean furinaPneumaMode = false;
    public int keqingStilettoTicks = 0;
    public double keqingStilettoX = 0.0;
    public double keqingStilettoY = 0.0;
    public double keqingStilettoZ = 0.0;
    public int mavuikaBuffTicks = 0;
    public int xingqiuRaincutterTicks = 0;
    public int raidenEyeTicks = 0;
    public int travelerEmBuffTicks = 0;
    public int kazuhaDmgBonusTicks = 0;
    public double kazuhaDmgBonus = 0.0;
    public int sucroseEmShareTicks = 0;
    public double sucroseEmShare = 0.0;
    public int shenheQuillCharges = 0;
    public double shenheQuillBonus = 0.0;
    public int yunjinFlagTicks = 0;
    public double yunjinFlagBonus = 0.0;
    public int normalComboStep = 0;
    public int comboResetTicks = 0;
    public int normalAttackCooldownTicks = 0;
    public int catalystChargedCdTicks = 0;
    public int counterHoldImmortalTicks = 0;
    public int dashIframeCooldownTicks = 0;
    public int activeChannelTicks = 0;
    public int activeSprintTicks = 0;
    public int noelleDevotionCooldownTicks = 0;

    // Bow hold-to-charge speedup states (Tighnari E, Ganyu C6, Lyney E, Kujou Sara A1, Faruzan A1, Yelan Breakthrough, Diona Burst!)
    public int bowFastChargeTicks = 0;
    public int bowFastChargeCharges = 0;
    public String bowFastChargeCharId = "";
    public int dionaBurstTicks = 0;

    // Party-wide elemental infusion fields (Chongyun E Cryo field, Candace Q Hydro infusion) + Mika Q NA heal
    public int chongyunFieldTicks = 0;
    public int candaceInfusionTicks = 0;
    public int mikaBurstHealTicks = 0;

    // Wanderer E Creative Flight Kuugoryoku state (1x base, 2x Shift speedup, 4x ascending!)
    public boolean wandererFlyingActive = false;
    public float wandererFlightPoints = 0f;
    public float wandererFlightMaxPoints = 100f;
    public boolean wandererFlightBoost = false;
    public boolean wandererFlightAscend = false;

    // Witch's Revelation: Stellar-Conduct Polestar Field (12s = 240 ticks!)
    public int polestarFieldTicks = 0;
    public double polestarFieldX = 0.0;
    public double polestarFieldY = 0.0;
    public double polestarFieldZ = 0.0;
    public String polestarOwnerCharId = "";

    // Amber Ultimate: Fiery Rain static red arrow-rain circle (3.0s = 60 ticks!)
    public static final int AMBER_RAIN_DURATION_TICKS = 60;
    public static final int AMBER_RAIN_WAVE_INTERVAL = 3; // 20 rapid fiery arrow waves across 3 seconds!
    public int amberRainTicks = 0;
    public double amberRainX = 0.0;
    public double amberRainY = 0.0;
    public double amberRainZ = 0.0;
    public float amberRainRadius = 5.4f;
    public int amberRainWaveCd = 0;

    // Kaeya Burst: Glacial Waltz spinning Cryo icicles (3 icicles; 4 icicles at C6!)
    public static final int KAEYA_BURST_BASE_TICKS = 160;   // 8.0s base duration
    public static final int KAEYA_BURST_MAX_TICKS = 300;    // 15.0s max with C2 Never-Ending Performance
    public static final double KAEYA_ORBIT_RADIUS = 2.15;
    public static final double KAEYA_ORBIT_OMEGA = 0.21;    // rad/tick (~1 full revolution every ~1.5s)
    public int kaeyaBurstTicks = 0;
    public int kaeyaBurstAgeTicks = 0;
    public int kaeyaIcicleCount = 3;
    public int kaeyaC2ExtendedTicks = 0;

    // Player-attached visual & mechanical combat timers (synced cleanly for 60 FPS 3D rendering!)
    public int electroMcBurstTicks = 0;       // 3 orbiting violet sigils (off-field too!) + chain lightning coordinated attacks
    public int pyroMcRingTicks = 0;           // Natlan-style spiked Pyro ring around Traveler during E!
    public int fischlOzBirdTicks = 0;         // Fischl Q Oz-bird form: 2x move speed forced forward!
    public int noelleBurstTicks = 0;          // Sweeping Time: translucent prolonged golden Geo claymore + huge AoE!
    public int noelleSpinTicks = 0;           // Claymore spin visual timer
    public int razorWolfBurstTicks = 0;       // Lightning Fang: spectral Electro wolf behind Razor!
    public int eulaLightfallTicks = 0;        // Glacial Illumination Lightfall Sword timer (140 ticks = 7s)
    public int eulaLightfallStacks = 0;       // 0..14 visual reconstruction stacks (handle -> full blade!)
    public double eulaLightfallScaling = 0.0; // Snapshotted scaling stat for Lightfall boom
    public double eulaLightfallTalent = 1.0;
    public int xianglingPyronadoTicks = 0;    // Spinning fiery polearm disk around player (NO Guoba under her!)
    public int xingqiuSkillSwordTicks = 0;    // Orbiting Rain Swords during E (thicker/brighter during Q!)
    public int xingqiuBurstWaveCount = 0;     // Alternates 3 / 5 (or 2 / 3 / 5 at C6) homing rain swords!
    public int yanfeiSealCount = 0;           // 0..4 Scarlet Seals floating BEHIND Yanfei!
    public int yanfeiSealTicks = 0;
    public int yunjinHoldFlagTicks = 0;       // Static 4 opera flags behind Yun Jin ONLY while holding E (and during Q via yunjinFlagTicks)!
    public int qiqiHeraldTicks = 0;           // Static orbiting Cryo frost ball around Qiqi
    public int qiqiHeraldSpinTicks = 0;       // Spins fast ONLY during each heal/cryo tick!
    public int lisaHoldAtmosphereTicks = 0;   // Purple sky & atmosphere while holding Lisa E!
    public int keqingUltDarkSkyTicks = 0;     // Darkened violet-night atmosphere during Keqing Q!
    public int beidouBurstTicks = 0;          // Stormbreaker bouncing chain-lightning timer!
    public int ningguangPassThroughBuffTicks = 0; // +15% Geo DMG bonus after walking through Jade Screen!
    public int xiaoC6FreeSkillTicks = 0;      // Xiao C6 1s free E spam window after hitting >=2 foes!
    public int jeanHoldTargetEntityId = -1;   // Enemy lifted in front of Jean's sword while holding E!
    public int monaSprintPhantomCdTicks = 0;  // Periodically summons 2s short-duration phantom while Mona sprints!

    // Stage 2-4 Extended Inazuma, Sumeru, Fontaine, Natlan, Snezhnaya & Nod-Krai Live States
    public int yelanLifelineTicks = 0;        // Yelan translucent blue high-speed Lifeline run!
    public int yelanDiceTicks = 0;            // Yelan self-spinning Depth-Clarion Dice behind player!
    public int sayuRollTicks = 0;             // Sayu Fuufuu Windwheel spinning Anemo ball (up to 200t, jump cancels!)
    public Element sayuRollElement = Element.ANEMO;
    public int saraWingsTicks = 0;            // Static Kujou Sara crow wings behind her during E and Q!
    public int gorouQMovingTicks = 0;         // Gorou Q moving Geo buff circle centered on player!
    public int kukiRingTicks = 0;             // Kuki Shinobu E chain of 6 bright knives orbiting & pulsing outward!
    public int kukiRingPulseTicks = 0;        // Brief radial outward expansion timer on each Kuki E tick!
    public int kukiC6CdTicks = 0;             // Kuki Shinobu C6 Immortal Totem 60s CD (1200 ticks)!
    public int kiraraCatboxTicks = 0;         // Kirara Hold-E Catbox SkillObj form + wall crawling!
    public int ayakaSprintInvisTicks = 0;     // Ayaka invisible Senho special sprint!
    public int monaSprintInvisTicks = 0;      // Mona invisible Illusory Torrent special sprint!
    public int candaceHoldShieldTicks = 0;    // Candace static front shield ONLY while holding E!
    public int laylaStarCount = 0;            // Layla E Night Stars (0..4, firing all 4 homing Cryo bolts at 4!)
    public int laylaStarAccumTicks = 0;       // Progressive 1.5s star buildup (accelerated by teammate E hits!)
    public int cynoEndseerTicks = 0;          // Cyno Q golden Endseer Eye screen overlay active window!
    public int cynoEndseerCdTicks = 0;        // 4.0s interval between Endseer Eye windows during Cyno Q!
    public int alhaithamMirrorCount = 0;      // Synced 0..3 glowing green Chisel-Light Mirrors behind Alhaitham!
    public int dehyaFlurryTicks = 0;          // Dehya Q forced punch flurry duration!
    public int dehyaFlurryHitsLeft = 0;       // Remaining forced fiery punches before final kick & E recast!
    public int dehyaFlurryCdTicks = 0;
    public int lynetteShadowTicks = 0;        // Lynette Hold-E high-speed Pilfering Shadow dash!
    public int freminetPersTicks = 0;         // Freminet Q Pers penguin model beside him!
    public int freminetPressureHits = 0;      // Freminet NA pressure counter resetting E!
    public int lyneyHatCrawlTicks = 0;        // Lyney Q transformed into crawling Grin-Malkin Cat Hat!
    public int neuvChargeTicks = 0;           // Neuvillette 80-tick (4.0s) Equitable Judgment charge bar (-20t per droplet!)
    public int neuvBeamTicks = 0;             // Neuvillette 60-tick (3.0s) thick long Hydro Pump beam!
    public int kachinaMountedTicks = 0;       // Kachina mounted on Turbo Twirly drill (hold LMB bounces & plunges!)
    public int mualaniSurfTicks = 0;          // Mualani riding Sharky Surfboard during E!
    public int mualaniWaveStacks = 0;         // Mualani 0..3 Wave Momentum stacks built by surfing into foes!
    public int chascaFlightTicks = 0;         // Chasca forced temporary Creative flight during E!
    public int chascaBulletsLoaded = 0;       // 0..6 progressively loaded Shadowhunt Shells!
    public int chascaBulletElements = 0;      // Packed 6x4-bit element indices for loaded shells!
    public int chascaChargeAccumTicks = 0;
    public int chascaPendingVolleyTicks = 0;  // 2nd half of 3+3 salvo!
    public int chascaPendingVolleyElems = 0;
    public int ifaFlightTicks = 0;            // Ifa temporary Creative flight during E!
    public int mavuikaSunringTicks = 0;       // Static spikey sunring BEHIND Mavuika (never spins!)
    public int mavuikaBikeTicks = 0;          // Flamestrider bike form (temp flight + double jump + water ride!)
    public float mavuikaFlyFuel = 40f;
    public int varesaPlungeReadyTicks = 0;    // Post-E window allowing 30-Energy Tap Q auto Electro plunge!
    public int varesaEnhancedPlungeTicks = 0; // Post-E airborne Enhanced Manual Electro Plunge buff!
    public int varesaAutoPlungeDelayTicks = 0;// Short apex hang before Varesa Short Q auto-plunges down!
    public boolean varesaAutoPlungeActive = false;
    public int flinsMiniBurstReadyTicks = 0;  // Post-E window allowing 30-Energy Tap Q circular lunar plunge!
    public int flinsAutoPlungeDelayTicks = 0; // Short apex hang before Flins Short Q auto-plunges down!
    public boolean flinsAutoPlungeActive = false;
    public int anastasyaMode = 0;             // 0=none, 1=Off-Field (can't swap back in), 2=On-Field (can't swap out!)
    public int anastasyaStellarRemaining = 0; // Stellar reactions needed to unlock Anastasya swap-lock!
    public int anastasyaModeTicks = 0;
    public int sandroneMechTicks = 0;         // Sandrone E flying + Maid Automaton Robot behind her + Cryo lasers!
    public int sandroneLaserStellarCd = 0;
    public int vesnaFlightTicks = 0;          // Vesna short Shift Creative flight active!
    public float vesnaFlightFuel = 60f;       // Recharges when grounded (3.0s max flight!)
    public int vesnaStellarInfusionTicks = 0; // Vesna Anemo + Stellar Swirl weapon infusion timer!
    public int vesnaSpecialEReadyTicks = 0;   // Vesna Special E (Stellar Gale Waltz) ready window!
    public int jahodaRunDotCdTicks = 0;       // Jahoda periodic Anemo DoT while running!
    public int neferStrikeCharges = 0;        // 0..3 triple Lunar-Bloom strikes per E!
    public int durinForm = 0;                 // 0=none, 1=Dark/Abyssal (E->E), 2=Light/Pure (E->NA)
    public int durinFormWindowTicks = 0;
    public int columbinaHaloTicks = 0;        // Single non-spinning SkillObj flying serenely behind Columbina!
    public int mizukiFloatTicks = 0;          // Mizuki E horizontal floating state (cannot NA/CA while floating!)
    public double mizukiFloatY = 0.0;

    // Extended Full-Roster Kit States (Tartaglia toggleable Melee, Freminet Pers Lv0..4, Skirk Void Rifts, Kinich Grapple, Iansan Kinetic, Dehya Redmane, Citlali Itzpapa, Chiori Tailor, Mavuika Sunring, Alhaitham Projection, Wanderer A1/A4, Hu Tao C6)
    public int tartagliaMeleeTicks = 0;       // Elapsed ticks spent in Tartaglia Foul Legacy Melee stance (scales proportional CD 6s..45s!)
    public int freminetPersLevel = 0;         // Freminet Pers Timer Pressure Level (0..4; Lv.4 = massive Physical Shattering Pressure!)
    public int freminetPersTimerTicks = 0;    // Active Pers Timer duration (10s = 200t)
    public int skirkVoidRifts = 0;            // 0..3 Void Rifts generated by Cryo reactions (vacuumed by Hold-E or Extinction Q!)
    public int skirkStanceTicks = 0;          // Skirk Seven-Phase Flash Cryo NA stance timer
    public int kinichGrappleTicks = 0;        // Kinich E grapple-orbit Loop Shot state (builds Nightsoul -> Scalespiker Cannon!)
    public int kinichTargetEntityId = -1;
    public int kinichNightsoulCannonPts = 0;  // 0..20 points -> fires huge Scalespiker Cannon at 20!
    public float iansanKineticScore = 0f;     // 0..100 kinetic momentum built by moving/dashing/plunging (scales Iansan Q ATK buff!)
    public int iansanBurstTicks = 0;          // Iansan 12s Kinetic Energy Scale Q timer

    // Nicole World-Gen Chest Sense (server-authoritative single closest world-gen chest, synced to client!)
    public boolean nicoleChestActive = false;
    public int nicoleChestX = 0;
    public int nicoleChestY = 0;
    public int nicoleChestZ = 0;
    public String nicoleChestDim = "";

    // Illuga QoL Pathlight toggle (Hold E -> dynamic Light Lv.15 emitter, consumes 1 Illuga energy/s!)
    public boolean illugaPathlightActive = false;
    public int sanctifyingElixirs = 0;
    public double iansanLastX = Double.NaN;
    public double iansanLastZ = Double.NaN;
    public float dehyaRedmanePool = 0f;       // Damage mitigated by Fiery Sanctum (50%) bled safely over 10s
    public int dehyaA4CdTicks = 0;            // Dehya A4 Stalwart and True auto-heal <40% HP (20s CD)
    public int citlaliItzpapaTicks = 0;       // Citlali 3D orbiting Itzpapa spirit visual & Cryo AoE timer
    public int chioriTailorWindowTicks = 0;   // Pressing E twice quickly auto-switches to next party member!
    public int mavuikaSunringDotCd = 0;       // Off-field Ring of Searing Radiance periodic Pyro strike cadence
    public int huTaoC6CdTicks = 0;            // Hu Tao C6 Butterfly's Embrace 60s CD
    public int alhaithamProjIcdTicks = 0;     // Alhaitham 1.6s (32t) Chisel-Light Mirror Projection Attack ICD
    public int wandererA1Mask = 0;            // Bitmask of PECH elements absorbed on Wanderer E (1=Pyro,2=Hydro,4=Cryo,8=Electro)
    public boolean wandererA4DescentReady = false; // Gales of Reverie free mid-air Wind Arrow burst on dash/NA!
    public int faruzanC6IcdTicks = 0;         // Faruzan C6 automatic off-field Pressurized Collapse 3s (60t) ICD
    public int emilieScentCount = 0;          // Burning Scents collected -> upgrades Case Lv1->Lv2 & triggers A1 Cleardew Cologne!
    public int travelerPyroHoldTicks = 0;     // Pyro MC Hold-E Scorching Threshold off-field coordinated Pyro timer!
    public int travelerPyroHoldIcd = 0;
    public int xiaoQDrainAccum = 0;           // Xiao Q continuous 2% HP/s drain tick accumulator!
    public int dionaA1BuffTicks = 0;          // Diona A1 speed buff while shielded
    public int beidouA4Ticks = 0;             // Beidou A4 +15% NA/CA after perfect/max Tidecaller
    public int kleeSparkCharges = 0;          // Klee A1 Explosive Spark (+50% free CA!)
    public int noelleA1CdTicks = 0;           // Noelle A1 Devotion emergency shield 60s CD
    public int noelleA4HitCount = 0;          // Noelle A4 every 4 NA/CA hits -> -1s E CD!
    public int baizhuC2IcdTicks = 0;          // Baizhu C2 off-field Gossamer Sprite every 5s!
    public int kiraraC4IcdTicks = 0;          // Kirara C4 off-field mini-catbox every 3.8s!
    public int candaceC6IcdTicks = 0;         // Candace C6 off-field Hydro wave every 2.3s!
    public int candaceSwapWavesLeft = 0;      // Candace Q up to 3 Hydro AoE waves on character swap!
    public int kavehC6IcdTicks = 0;           // Kaveh C6 Pairidaeza's Dreams extra AoE every 3s!
    public int razorC6IcdTicks = 0;           // Razor C6 10s lightning sword strike ICD!
    public int mikaDetectorStacks = 0;        // Mika 0..3 (4 at C6) Detector stacks (+10% Phys DMG each!)
    public int mikaSoulwindTicks = 0;         // Mika E Soulwind timer
    public int dahliaBenisonStacks = 0;       // Dahlia Q Benison stacks auto-refreshing Shield of Sacred Favor!
    public int dahliaQNaHits = 0;             // 4 NAs -> +1 Benison stack!
    public int xilonenSampleHits = 0;         // Xilonen 2 NAs in Rollerblade stance activate Source Samples!
    public int xilonenBurstTicks = 0;         // Xilonen Q timer
    public int chevreuseHotTicks = 0;         // Chevreuse E 12s active-ally HoT timer!
    public int escoffierHotTicks = 0;         // Escoffier Q A1 9s active-ally HoT timer!
    public int gamingA1HotTicks = 0;          // Gaming A1 post-plunge HoT!
    public int varesaPassionPlunges = 0;      // Varesa 2 plunges -> Fiery Passion overdrive!
    public int sethosDuskBoltTicks = 0;       // Sethos Q Dusk Bolt piercing EM-scaled NA stance!
    public int heizouHoldChargeTicks = 0;     // Heizou Hold-E manual Declension stack charging!

    public boolean isInGenshinFlight() {
        return wandererFlyingActive || chascaFlightTicks > 0 || ifaFlightTicks > 0
                || sandroneMechTicks > 0 || vesnaFlightTicks > 0 || mizukiFloatTicks > 0;
    }

    public static int kaeyaIcicleCountForConstellation(int constellation) {
        return constellation >= 6 ? 4 : 3;
    }

    public static net.minecraft.world.phys.Vec3 kaeyaIcicleOffset(int ageTicks, int index, int count) {
        int n = Math.max(1, count);
        double angle = ageTicks * KAEYA_ORBIT_OMEGA + (2.0 * Math.PI * index) / n;
        return new net.minecraft.world.phys.Vec3(Math.cos(angle) * KAEYA_ORBIT_RADIUS, 1.05, Math.sin(angle) * KAEYA_ORBIT_RADIUS);
    }

    public void grantBowFastCharge(String charId, int charges, int durationTicks) {
        if (charId == null || charId.isEmpty() || charges <= 0 || durationTicks <= 0) return;
        this.bowFastChargeCharId = charId;
        this.bowFastChargeCharges = charges;
        this.bowFastChargeTicks = durationTicks;
    }

    public boolean consumeBowFastCharge(String charId) {
        if (charId == null || !charId.equals(this.bowFastChargeCharId)) return false;
        if (this.bowFastChargeTicks <= 0 || this.bowFastChargeCharges <= 0) return false;
        this.bowFastChargeCharges--;
        if (this.bowFastChargeCharges <= 0) {
            this.bowFastChargeTicks = 0;
            this.bowFastChargeCharId = "";
        }
        return true;
    }

    public static final class ActiveDeployable {
        public final String kind;         // "oz", "kaeya_icicles", "collei_zone", "barbara_ring", "mavuika_ring", "furina_salon", "bennett_field", "xilonen_heal"
        public final String ownerCharId;
        public final Element element;
        public double x, y, z;
        public final boolean followsPlayer;
        public int remainingTicks;
        public final int intervalTicks;
        public int tickAccum;
        public final double powerStat;
        public final double multiplier;

        public ActiveDeployable(String kind, String ownerCharId, Element element, double x, double y, double z,
                                boolean followsPlayer, int durationTicks, int intervalTicks, double powerStat, double multiplier) {
            this.kind = kind;
            this.ownerCharId = ownerCharId;
            this.element = element;
            this.x = x;
            this.y = y;
            this.z = z;
            this.followsPlayer = followsPlayer;
            this.remainingTicks = durationTicks;
            this.intervalTicks = intervalTicks;
            this.tickAccum = 0;
            this.powerStat = powerStat;
            this.multiplier = multiplier;
        }
    }

    public PlayerGenshinData() {
        for (Element el : Element.sevenElements()) {
            elementalGemTiers.put(el, new int[]{3, 0, 0, 0});
            oculiCollected.put(el, 0);
        }
        for (int i = 0; i < TEAM_PRESET_COUNT; i++) {
            teamPresetNames[i] = "Team " + (i + 1);
        }
        ensureInitialized();
    }

    public int getOculiCount(Element el) {
        if (el == null || el == Element.PHYSICAL) return 0;
        return oculiCollected.getOrDefault(el, 0);
    }

    public record OculusCollectResult(Element element, int newCount, boolean unlockedTraveler, int newConstellation) {}

    /**
     * Records 1 collected Oculus of {@code el} and automatically unlocks the Traveler element (at 20)
     * or advances Constellations C1..C6 (at 40, 60, 80, 100, 120, 140)!
     */
    public OculusCollectResult collectOculus(Element el) {
        if (el == null || el == Element.PHYSICAL) {
            return new OculusCollectResult(Element.ANEMO, 0, false, -1);
        }
        int next = getOculiCount(el) + 1;
        oculiCollected.put(el, next);
        String travId = com.genshincraft.progression.TravelerOculiProgression.travelerIdFor(el);
        int earnedC = com.genshincraft.progression.TravelerOculiProgression.earnedConstellationFromOculi(next);
        boolean unlockedNew = false;
        int bumpedC = -1;

        CharacterInstance existing = roster.get(travId);
        if (existing == null && earnedC >= 0) {
            CharacterInstance created = unlockOrUpgradeCharacter(travId, true);
            created.constellation = Math.max(created.constellation, earnedC);
            unlockedNew = true;
            bumpedC = created.constellation;
        } else if (existing != null && earnedC > existing.constellation) {
            existing.constellation = Math.min(6, earnedC);
            bumpedC = existing.constellation;
        }
        return new OculusCollectResult(el, next, unlockedNew, bumpedC);
    }

    public boolean hasTeamPreset(int presetIdx) {
        if (presetIdx < 0 || presetIdx >= TEAM_PRESET_COUNT) return false;
        return teamPresets[presetIdx][0] != null && !teamPresets[presetIdx][0].isEmpty();
    }

    public boolean saveTeamPreset(int presetIdx, String customName) {
        if (presetIdx < 0 || presetIdx >= TEAM_PRESET_COUNT) return false;
        ensureInitialized();
        for (int i = 0; i < 4; i++) {
            teamPresets[presetIdx][i] = party[i];
        }
        if (customName != null && !customName.isBlank()) {
            String trimmed = customName.trim();
            teamPresetNames[presetIdx] = trimmed.length() > 16 ? trimmed.substring(0, 16) : trimmed;
        } else if (teamPresetNames[presetIdx] == null || teamPresetNames[presetIdx].isBlank()) {
            teamPresetNames[presetIdx] = "Team " + (presetIdx + 1);
        }
        return true;
    }

    /**
     * Loads a saved 4-character Team Preset (supports multiple Elemental Travelers in the same team!)
     * and purges any buffs/deployables belonging to characters who left the party.
     *
     * @return number of purged effects (>= 0), or -1 if preset is empty/invalid.
     */
    public int loadTeamPreset(int presetIdx) {
        if (!hasTeamPreset(presetIdx)) return -1;
        String[] saved = teamPresets[presetIdx];
        String[] resolved = new String[4];
        Set<String> used = new LinkedHashSet<>();
        for (int i = 0; i < 4; i++) {
            String cid = saved[i];
            if (cid != null && roster.containsKey(cid) && used.add(cid)) {
                resolved[i] = cid;
            }
        }
        // Fill any missing slot cleanly from current party or roster
        for (int i = 0; i < 4; i++) {
            if (resolved[i] == null) {
                for (String fallback : party) {
                    if (fallback != null && roster.containsKey(fallback) && used.add(fallback)) {
                        resolved[i] = fallback;
                        break;
                    }
                }
            }
            if (resolved[i] == null) {
                for (String cid : roster.keySet()) {
                    if (used.add(cid)) {
                        resolved[i] = cid;
                        break;
                    }
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            if (resolved[i] != null) party[i] = resolved[i];
        }
        return purgeEffectsOfNonPartyMembers();
    }

    public record StatueHealOutcome(boolean blockedByCombat, float healedAmount, int revivedCount) {}

    /**
     * Restores HP to all injured/fallen party members using the Statue of the Seven's stored healing pool.
     * Strictly refused while in combat ({@code combatSwapLockTicks > 0})!
     */
    public StatueHealOutcome healPartyFromStatue() {
        ensureInitialized();
        if (combatSwapLockTicks > 0) {
            return new StatueHealOutcome(true, 0f, 0);
        }
        if (statueStoredHeal <= 0.05f) {
            return new StatueHealOutcome(false, 0f, 0);
        }
        float totalHealed = 0f;
        int revived = 0;
        for (int i = 0; i < 4; i++) {
            if (statueStoredHeal <= 0.05f) break;
            CharacterInstance ci = getPartyCharacter(i);
            float maxHp = (float) computeStats(ci).maxHp();
            float curHp = ci.ko ? 0f : ci.currentHp;
            float missing = Math.max(0f, maxHp - curHp);
            if (missing <= 0.05f && !ci.ko) continue;
            float grant = Math.min(missing, statueStoredHeal);
            if (grant <= 0.05f) continue;
            if (ci.ko) {
                ci.ko = false;
                ci.currentHp = Math.min(maxHp, Math.max(1.0f, grant));
                revived++;
            } else {
                ci.currentHp = Math.min(maxHp, ci.currentHp + grant);
            }
            statueStoredHeal = Math.max(0f, statueStoredHeal - grant);
            totalHealed += grant;
        }
        return new StatueHealOutcome(false, totalHealed, revived);
    }

    public int getGemCount(Element el, int tier) {
        if (el == null || el == Element.PHYSICAL || tier < 0 || tier >= 4) return 0;
        int[] arr = elementalGemTiers.computeIfAbsent(el, k -> new int[4]);
        return arr[tier];
    }

    public void addGems(Element el, int tier, int delta) {
        if (el == null || el == Element.PHYSICAL || tier < 0 || tier >= 4 || delta <= 0) return;
        int[] arr = elementalGemTiers.computeIfAbsent(el, k -> new int[4]);
        arr[tier] += delta;
    }

    public boolean consumeGems(Element el, int tier, int amount) {
        if (el == null || el == Element.PHYSICAL || tier < 0 || tier >= 4 || amount <= 0) return false;
        int[] arr = elementalGemTiers.computeIfAbsent(el, k -> new int[4]);
        if (arr[tier] < amount) return false;
        arr[tier] -= amount;
        return true;
    }

    /**
     * Guarantees every player starts with the 4 starter characters filling hotbar slots 1-4,
     * each equipped with a starter 3* weapon and valid HP.
     */
    public void ensureInitialized() {
        if (unlockedRecipes.isEmpty()) {
            unlockedRecipes.addAll(com.genshincraft.food.FoodRegistry.starterRecipeIds());
        }
        if (roster.isEmpty()) {
            for (int i = 0; i < 4; i++) {
                String charId = CharacterRegistry.STARTER_PARTY[i];
                CharacterInstance inst = unlockOrUpgradeCharacter(charId, false);
                party[i] = charId;
                // Equip starter 3* weapon matching class
                WeaponDef starterWeap = WeaponRegistry.defaultStarterFor(inst.def().weaponType());
                WeaponInstance w = WeaponInstance.createNew(starterWeap.id());
                weapons.put(w.uuid, w);
                inst.equippedWeaponUuid = w.uuid;
            }
            activePartyIndex = 0;
        }
        // Validate party slots 0..3 are always occupied
        List<String> owned = new ArrayList<>(roster.keySet());
        for (int i = 0; i < 4; i++) {
            if (party[i] == null || !roster.containsKey(party[i])) {
                party[i] = owned.get(Math.min(i, owned.size() - 1));
            }
        }
        if (activePartyIndex < 0 || activePartyIndex >= 4) {
            activePartyIndex = 0;
        }
    }

    public CharacterInstance getActiveCharacter() {
        ensureInitialized();
        return roster.get(party[activePartyIndex]);
    }

    public CharacterInstance getPartyCharacter(int slot) {
        ensureInitialized();
        if (slot < 0 || slot >= 4) return getActiveCharacter();
        return roster.get(party[slot]);
    }

    public List<Element> getPartyElements() {
        ensureInitialized();
        List<Element> list = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = roster.get(party[i]);
            list.add(ci != null ? ci.def().element() : Element.ANEMO);
        }
        return list;
    }

    public StatCalculator.ActiveTeamBuffs getActiveTeamBuffs() {
        double atkPct = (mavuikaBuffTicks > 0 ? 0.18 : 0.0) + (foodAtkBuffTicks > 0 ? foodAtkPct : 0.0);
        double flatAtk = bennettFieldTicks > 0 ? bennettBaseAtkBuff : 0.0;
        double em = (barbaraLoopTicks > 0 && barbaraHasA4 ? 120.0 : 0.0)
                + (nahidaShrineTicks > 0 ? nahidaEmShare : 0.0)
                + (travelerEmBuffTicks > 0 ? 80.0 : 0.0)
                + (sucroseEmShareTicks > 0 ? sucroseEmShare : 0.0)
                + (ineffaA4EmTicks > 0 ? ineffaA4EmBonus : 0.0);
        CharacterInstance fInst = roster.get("furina");
        double fDmgCap = (fInst != null && fInst.constellation >= 3) ? 1.00 : 0.75;
        double furinaFanfareDmg = furinaBurstTicks > 0
                ? Math.min(fDmgCap, (furinaHasC1 ? 0.25 : 0.0) + furinaFanfareStacks * 0.0025)
                : 0.0;
        double allDmg = furinaFanfareDmg
                + (mavuikaBuffTicks > 0 ? 0.20 : 0.0)
                + (barbaraLoopTicks > 0 && barbaraHasA4 ? 0.15 : 0.0)
                + (kazuhaDmgBonusTicks > 0 ? kazuhaDmgBonus : 0.0);
        double critRate = (foodAtkBuffTicks > 0 ? foodCritRate : 0.0)
                + (columbinaA1Ticks > 0 ? columbinaA1Stacks * 0.05 : 0.0);
        double defPct = foodDefBuffTicks > 0 ? foodDefPct : 0.0;
        double heal = furinaBurstTicks > 0 ? Math.min(0.40, (furinaHasC1 ? 0.12 : 0.0) + furinaFanfareStacks * 0.0012) : 0.0;
        return new StatCalculator.ActiveTeamBuffs(atkPct, flatAtk, em, allDmg, critRate, defPct, heal);
    }

    public ComputedStats computeStats(CharacterInstance inst) {
        if (inst == null) inst = getActiveCharacter();
        WeaponInstance w = inst.equippedWeaponUuid == null ? null : weapons.get(inst.equippedWeaponUuid);
        List<ArtifactInstance> arts = new ArrayList<>(5);
        for (UUID id : inst.equippedArtifactUuids) {
            if (id != null && artifacts.containsKey(id)) {
                arts.add(artifacts.get(id));
            }
        }
        boolean isActive = (inst == getActiveCharacter());
        var gSummary = gcsim.summarizeForCharacter(inst.characterId, isActive);
        return StatCalculator.compute(inst, w, arts, getPartyElements(), getActiveTeamBuffs(), gSummary, this);
    }

    public CharacterInstance unlockOrUpgradeCharacter(String charId, boolean grantStarterWeapon) {
        if (!CharacterRegistry.exists(charId)) {
            charId = "traveler_anemo";
        }
        CharacterInstance existing = roster.get(charId);
        if (existing != null) {
            if (existing.constellation < 6) {
                existing.constellation++;
            }
            return existing;
        }
        CharacterInstance fresh = new CharacterInstance(charId);
        roster.put(charId, fresh);
        if (grantStarterWeapon) {
            WeaponDef starterWeap = WeaponRegistry.defaultStarterFor(fresh.def().weaponType());
            WeaponInstance w = WeaponInstance.createNew(starterWeap.id());
            weapons.put(w.uuid, w);
            fresh.equippedWeaponUuid = w.uuid;
        }
        return fresh;
    }

    /**
     * Grants a Gacha pull reward, applying exact Genshin dupe rules:
     * - New character -> unlocked at C0 + starter weapon
     * - Existing character (< C6) -> Constellation +1 (Stella Fortuna) + Starglitter
     * - Existing character (already C6) -> refunds 1 Intertwined Fate (4*) or 5 Intertwined Fates (5*)!
     * - Weapon -> added to weapon inventory + Starglitter/Stardust
     */
    public GachaEngine.PullOutcome applyGachaReward(boolean isCharacter, String rewardId, int rarity) {
        if (isCharacter) {
            CharacterDef def = CharacterRegistry.get(rewardId);
            CharacterInstance existing = roster.get(rewardId);
            if (existing == null) {
                CharacterInstance created = unlockOrUpgradeCharacter(rewardId, true);
                return new GachaEngine.PullOutcome(true, rewardId, def.displayName(), rarity, true, created.constellation, 0, 0, 0);
            }
            if (existing.constellation < 6) {
                existing.constellation++;
                int glitter = rarity == 5 ? 10 : 2;
                return new GachaEngine.PullOutcome(true, rewardId, def.displayName(), rarity, false, existing.constellation, 0, glitter, 0);
            }
            // C6 overflow -> Fate refund + Nether Star (Masterless Stella Fortuna) for 5* C6 dupes!
            int refundedFates = rarity == 5 ? 5 : 1;
            int glitter = rarity == 5 ? 25 : 5;
            int netherStars = rarity == 5 ? 1 : 0;
            return new GachaEngine.PullOutcome(true, rewardId, def.displayName(), rarity, false, 6, refundedFates, glitter, 0, netherStars);
        } else {
            WeaponDef def = WeaponRegistry.get(rewardId);
            WeaponInstance w = WeaponInstance.createNew(rewardId);
            weapons.put(w.uuid, w);
            int glitter = rarity == 5 ? 10 : (rarity == 4 ? 2 : 0);
            int dust = rarity == 3 ? 15 : 0;
            return new GachaEngine.PullOutcome(false, rewardId, def.displayName(), rarity, true, 0, 0, glitter, dust, 0);
        }
    }

    /**
     * Masterless Stella Fortuna (Nether Star) requirement:
     * Returns true ONLY if the player owns at least ONE 5-star character at C6!
     * Once satisfied, Nether Stars may be used on ANY Lv.90/95 character (even C0 or 4*).
     */
    public boolean hasAnyC6FiveStar() {
        for (CharacterInstance ci : roster.values()) {
            if (ci.constellation >= 6 && ci.def().rarity() == 5) {
                return true;
            }
        }
        return false;
    }

    public Set<String> getPartyMemberIds() {
        ensureInitialized();
        Set<String> ids = new LinkedHashSet<>(4);
        for (int i = 0; i < 4; i++) {
            if (party[i] != null && !party[i].isEmpty()) {
                ids.add(party[i]);
            }
        }
        return ids;
    }

    public boolean isInParty(String charId) {
        if (charId == null || charId.isEmpty()) return false;
        for (int i = 0; i < 4; i++) {
            if (charId.equals(party[i])) return true;
        }
        return false;
    }

    public boolean assignPartySlot(int slot, String charId) {
        return assignPartySlotWithPurgeCount(slot, charId) >= 0;
    }

    /**
     * Assigns {@code charId} into party slot 0..3 (swapping slots if already in party).
     * Automatically purges active buffs, deployables, and infusions belonging to any
     * character who left the 4-slot party to prevent out-of-combat buff stacking.
     *
     * @return number of removed-character effects purged (>= 0), or -1 if invalid.
     */
    public int assignPartySlotWithPurgeCount(int slot, String charId) {
        if (slot < 0 || slot >= 4 || !roster.containsKey(charId)) return -1;
        // If charId is already in another slot, swap the two slots (nobody left the team)
        for (int i = 0; i < 4; i++) {
            if (charId.equals(party[i])) {
                party[i] = party[slot];
                party[slot] = charId;
                return purgeEffectsOfNonPartyMembers();
            }
        }
        party[slot] = charId;
        return purgeEffectsOfNonPartyMembers();
    }

    /**
     * Purges all active character buffs, deployables, and personal infusions belonging to
     * characters NOT currently in the 4-slot party. Food buffs are player-owned and remain untouched.
     *
     * @return number of active character effects/buffs/deployables/infusions cleared.
     */
    public int purgeEffectsOfNonPartyMembers() {
        Set<String> inParty = getPartyMemberIds();
        int cleared = 0;

        int beforeDeployables = deployables.size();
        deployables.removeIf(dep -> dep.ownerCharId == null || !inParty.contains(dep.ownerCharId));
        cleared += (beforeDeployables - deployables.size());
        cleared += gcsim.purgeNonParty(inParty);

        if (bennettFieldTicks > 0) {
            boolean ownerStillInParty = (bennettFieldOwnerCharId != null && !bennettFieldOwnerCharId.isEmpty())
                    ? inParty.contains(bennettFieldOwnerCharId)
                    : (inParty.contains("bennett") || inParty.contains("iansan"));
            if (!ownerStillInParty) {
                bennettFieldTicks = 0;
                bennettBaseAtkBuff = 0.0;
                bennettFieldOwnerCharId = "";
                cleared++;
            }
        }
        if (barbaraLoopTicks > 0 && !inParty.contains("barbara")) {
            barbaraLoopTicks = 0;
            barbaraHasA4 = false;
            cleared++;
        }
        if (furinaBurstTicks > 0 && !inParty.contains("furina")) {
            furinaBurstTicks = 0;
            furinaHasC1 = false;
            furinaFanfareStacks = 0;
            cleared++;
        }
        if (kazuhaDmgBonusTicks > 0 && !inParty.contains("kazuha")) {
            kazuhaDmgBonusTicks = 0;
            kazuhaDmgBonus = 0.0;
            cleared++;
        }
        if (sucroseEmShareTicks > 0 && !inParty.contains("sucrose")) {
            sucroseEmShareTicks = 0;
            sucroseEmShare = 0.0;
            cleared++;
        }
        if (shenheQuillCharges > 0 && !inParty.contains("shenhe")) {
            shenheQuillCharges = 0;
            shenheQuillBonus = 0.0;
            cleared++;
        }
        if (yunjinFlagTicks > 0 && !inParty.contains("yunjin")) {
            yunjinFlagTicks = 0;
            yunjinFlagBonus = 0.0;
            cleared++;
        }
        if (xilonenSampleTicks > 0 && !inParty.contains("xilonen")) {
            xilonenSampleTicks = 0;
            cleared++;
        }
        if (nahidaShrineTicks > 0 && !inParty.contains("nahida")) {
            nahidaShrineTicks = 0;
            nahidaEmShare = 0.0;
            cleared++;
        }
        if (nilouBountyTicks > 0 && !inParty.contains("nilou")) {
            nilouBountyTicks = 0;
            cleared++;
        }
        if (nilouWaterRingTicks > 0 && !inParty.contains("nilou")) {
            nilouWaterRingTicks = 0;
            cleared++;
        }
        if ((laumaPaleHymnTicks > 0 || laumaPaleHymnStacks > 0 || laumaMoonSongStacks > 0 || laumaSanctuaryTicks > 0)
                && !inParty.contains("lauma")) {
            laumaPaleHymnTicks = 0;
            laumaPaleHymnStacks = 0;
            laumaPaleHymnBonus = 0.0;
            laumaMoonSongStacks = 0;
            laumaSanctuaryTicks = 0;
            cleared++;
        }
        if (verdantDewStacks > 0 && !hasLunarBloomEnabler()) {
            verdantDewStacks = 0;
            verdantDewCooldownTicks = 0;
            cleared++;
        }
        if ((zibaiPhaseTicks > 0 || zibaiRadiance > 0f || zibaiSelenicDescentTicks > 0) && !inParty.contains("zibai")) {
            zibaiPhaseTicks = 0;
            zibaiRadiance = 0f;
            zibaiStridesUsed = 0;
            zibaiSelenicDescentTicks = 0;
            zibaiC1FirstStrideBonus = false;
            zibaiC4ScattermoonReady = false;
            cleared++;
        }
        if ((columbinaRippleTicks > 0 || columbinaDomainTicks > 0 || columbinaGravity > 0f || columbinaA1Ticks > 0) && !inParty.contains("columbina")) {
            columbinaRippleTicks = 0;
            columbinaGravity = 0f;
            columbinaGravLc = 0f;
            columbinaGravLb = 0f;
            columbinaGravLcr = 0f;
            columbinaGravityWindowTicks = 0;
            columbinaDomainTicks = 0;
            columbinaA1Stacks = 0;
            columbinaA1Ticks = 0;
            cleared++;
        }
        if ((ineffaBirgittaTicks > 0 || ineffaA4EmTicks > 0) && !inParty.contains("ineffa")) {
            ineffaBirgittaTicks = 0;
            ineffaA4EmTicks = 0;
            ineffaA4EmBonus = 0.0;
            cleared++;
        }
        if (moondriftTicks > 0 && !hasLunarCrystallizeEnabler()) {
            moondriftTicks = 0;
            moondriftTriggerCount = 0;
            cleared++;
        }
        if (thundercloudTicks > 0 && !hasLunarChargedEnabler()) {
            thundercloudTicks = 0;
            cleared++;
        }
        if (keqingStilettoTicks > 0 && !inParty.contains("keqing")) {
            keqingStilettoTicks = 0;
            cleared++;
        }
        if (furinaPneumaMode && !inParty.contains("furina")) {
            furinaPneumaMode = false;
        }
        if (mavuikaBuffTicks > 0 && !inParty.contains("mavuika")) {
            mavuikaBuffTicks = 0;
            cleared++;
        }
        if (xingqiuRaincutterTicks > 0 && !inParty.contains("xingqiu")) {
            xingqiuRaincutterTicks = 0;
            cleared++;
        }
        if (raidenEyeTicks > 0 && !inParty.contains("raiden")) {
            raidenEyeTicks = 0;
            cleared++;
        }
        if (anemoTornadoTicks > 0 && !inParty.contains("traveler_anemo")) {
            anemoTornadoTicks = 0;
            anemoTornadoElement = Element.ANEMO;
            cleared++;
        }
        if (amberRainTicks > 0 && !inParty.contains("amber")) {
            amberRainTicks = 0;
            cleared++;
        }
        if (kaeyaBurstTicks > 0 && !inParty.contains("kaeya")) {
            kaeyaBurstTicks = 0;
            kaeyaBurstAgeTicks = 0;
            kaeyaC2ExtendedTicks = 0;
            cleared++;
        }
        if (dionaBurstTicks > 0 && !inParty.contains("diona")) {
            dionaBurstTicks = 0;
            cleared++;
        }
        if (chongyunFieldTicks > 0 && !inParty.contains("chongyun")) {
            chongyunFieldTicks = 0;
            cleared++;
        }
        if (candaceInfusionTicks > 0 && !inParty.contains("candace")) {
            candaceInfusionTicks = 0;
            cleared++;
        }
        if (mikaBurstHealTicks > 0 && !inParty.contains("mika")) {
            mikaBurstHealTicks = 0;
            cleared++;
        }
        if (wandererFlyingActive && !inParty.contains("wanderer")) {
            wandererFlyingActive = false;
            wandererFlightPoints = 0f;
            wandererFlightBoost = false;
            wandererFlightAscend = false;
            cleared++;
        }
        if (polestarFieldTicks > 0 && !com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(this)) {
            polestarFieldTicks = 0;
            polestarOwnerCharId = "";
            cleared++;
        }
        if (bowFastChargeTicks > 0 && !bowFastChargeCharId.isEmpty() && !inParty.contains(bowFastChargeCharId)) {
            bowFastChargeTicks = 0;
            bowFastChargeCharges = 0;
            bowFastChargeCharId = "";
            cleared++;
        }
        if (travelerEmBuffTicks > 0) {
            boolean hasTraveler = false;
            for (String id : inParty) {
                if (id.startsWith("traveler_")) {
                    hasTraveler = true;
                    break;
                }
            }
            if (!hasTraveler) {
                travelerEmBuffTicks = 0;
                cleared++;
            }
        }

        for (CharacterInstance ci : roster.values()) {
            if (!inParty.contains(ci.characterId)) {
                if (ci.infusionTicks > 0) {
                    ci.infusionTicks = 0;
                    cleared++;
                }
                if (ci.skillRecastStep > 0 || ci.skillRecastWindowTicks > 0) {
                    ci.skillRecastStep = 0;
                    ci.skillRecastWindowTicks = 0;
                    cleared++;
                }
            }
        }

        return cleared;
    }

    public boolean equipWeapon(String charId, UUID weaponUuid) {
        CharacterInstance inst = roster.get(charId);
        WeaponInstance w = weapons.get(weaponUuid);
        if (inst == null || w == null) return false;
        if (w.def().weaponType() != inst.def().weaponType()) return false;
        // Unequip from any other character wearing this weapon
        for (CharacterInstance other : roster.values()) {
            if (weaponUuid.equals(other.equippedWeaponUuid)) {
                other.equippedWeaponUuid = inst.equippedWeaponUuid;
            }
        }
        inst.equippedWeaponUuid = weaponUuid;
        return true;
    }

    public boolean equipArtifact(String charId, UUID artifactUuid) {
        CharacterInstance inst = roster.get(charId);
        ArtifactInstance art = artifacts.get(artifactUuid);
        if (inst == null || art == null) return false;
        int slotIdx = art.slot.index();
        for (CharacterInstance other : roster.values()) {
            if (artifactUuid.equals(other.equippedArtifactUuids[slotIdx])) {
                other.equippedArtifactUuids[slotIdx] = null;
            }
        }
        inst.equippedArtifactUuids[slotIdx] = artifactUuid;
        return true;
    }

    /** Toggles lock protection on an owned artifact (locked artifacts cannot be used in Strongbox or as leveling fodder). */
    public Boolean toggleArtifactLock(UUID artifactUuid) {
        if (artifactUuid == null) return null;
        ArtifactInstance art = artifacts.get(artifactUuid);
        if (art == null) return null;
        art.locked = !art.locked;
        return art.locked;
    }

    /** True when {@code art} is eligible to be consumed as leveling fodder (not locked, not equipped, not the target itself). */
    public static boolean isConsumableFodder(ArtifactInstance art, Set<UUID> equipped, UUID excludeTargetUuid) {
        return art != null && !art.locked && !art.uuid.equals(excludeTargetUuid) && !equipped.contains(art.uuid);
    }

    /** True when {@code art} is eligible for Strongbox 3->1 recycling (5★, +0, unequipped, and NOT locked!). */
    public static boolean isStrongboxEligible(ArtifactInstance art, Set<UUID> equipped) {
        return art != null && art.rarity == 5 && art.level == 0 && !art.locked && !equipped.contains(art.uuid);
    }

    /**
     * Strongbox: Recycles 3 unequipped, unlocked +0 5* artifacts into 1 fresh 5* artifact of the chosen set!
     */
    public ArtifactInstance strongboxRecycle(ArtifactSet targetSet, Random rng) {
        Set<UUID> equipped = getAllEquippedArtifactUuids();
        List<UUID> fodder = new ArrayList<>();
        for (ArtifactInstance art : artifacts.values()) {
            if (isStrongboxEligible(art, equipped)) {
                fodder.add(art.uuid);
                if (fodder.size() == 3) break;
            }
        }
        if (fodder.size() < 3) return null;
        for (UUID id : fodder) artifacts.remove(id);
        ArtifactInstance fresh = ArtifactGenerator.generateRandom(targetSet, 5, rng);
        artifacts.put(fresh.uuid, fresh);
        return fresh;
    }

    public Set<UUID> getAllEquippedArtifactUuids() {
        Set<UUID> equipped = new LinkedHashSet<>();
        for (CharacterInstance ci : roster.values()) {
            for (UUID id : ci.equippedArtifactUuids) {
                if (id != null) equipped.add(id);
            }
        }
        return equipped;
    }

    /**
     * Feeds a specific unequipped, unlocked fodder artifact into a target artifact, removing the consumed fodder.
     */
    public ArtifactInstance.FeedResult feedArtifactToTarget(UUID targetUuid, UUID fodderUuid, Random rng) {
        if (targetUuid == null || fodderUuid == null || targetUuid.equals(fodderUuid)) return null;
        ArtifactInstance target = artifacts.get(targetUuid);
        ArtifactInstance fodder = artifacts.get(fodderUuid);
        if (target == null || fodder == null || target.level >= target.maxLevel()) return null;
        if (fodder.locked) return null; // never eat locked artifacts!
        if (getAllEquippedArtifactUuids().contains(fodderUuid)) return null; // never eat equipped artifacts!
        ArtifactInstance.FeedResult result = target.feedArtifact(fodder, rng);
        if (result.expGained() <= 0) return null;
        artifacts.remove(fodderUuid);
        return result;
    }

    /**
     * Auto-feeds up to {@code maxCount} unequipped, unlocked fodder artifacts of rarity <= {@code maxFodderRarity}
     * (lowest rarity first!) into {@code targetUuid}.
     */
    public int autoFeedFodder(UUID targetUuid, int maxFodderRarity, int maxCount, Random rng) {
        ArtifactInstance target = artifacts.get(targetUuid);
        if (target == null || target.level >= target.maxLevel()) return 0;
        Set<UUID> equipped = getAllEquippedArtifactUuids();
        List<ArtifactInstance> candidates = new ArrayList<>();
        for (ArtifactInstance a : artifacts.values()) {
            if (isConsumableFodder(a, equipped, targetUuid) && a.rarity <= maxFodderRarity) {
                candidates.add(a);
            }
        }
        candidates.sort((a, b) -> Integer.compare(a.rarity, b.rarity));
        int consumed = 0;
        for (ArtifactInstance f : candidates) {
            if (consumed >= maxCount || target.level >= target.maxLevel()) break;
            target.feedArtifact(f, rng);
            artifacts.remove(f.uuid);
            consumed++;
        }
        return consumed;
    }

    public void healEntirePartyFull() {
        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = getPartyCharacter(i);
            ComputedStats st = computeStats(ci);
            ci.ko = false;
            ci.currentHp = (float) st.maxHp();
        }
    }

    /**
     * Sleeping in a bed revives every fallen (KO'd) character across the roster with 50% Max HP
     * (and rests any surviving party members below 50% HP up to 50% HP).
     *
     * @return count of fallen characters revived by sleeping.
     */
    public int reviveCharactersHalfHpFromSleep() {
        int revived = 0;
        for (CharacterInstance ci : roster.values()) {
            ComputedStats st = computeStats(ci);
            float halfHp = Math.max(1.0f, (float) (st.maxHp() * 0.50));
            if (ci.ko) {
                ci.ko = false;
                ci.currentHp = halfHp;
                revived++;
            } else if (ci.currentHp < halfHp) {
                ci.currentHp = halfHp;
            }
        }
        return revived;
    }

    public enum KoAction {
        BARBARA_C6_REVIVE,
        AUTO_SWAP,
        ALL_DOWN_DEATH
    }

    public record KoResolution(KoAction action, int targetSlot, String fallenCharId, String helperCharId) {}

    /**
     * Returns true if an alive C6 Barbara is currently off-field in the 4-slot party.
     */
    public boolean hasOffFieldC6Barbara() {
        ensureInitialized();
        for (int i = 0; i < 4; i++) {
            if (i == activePartyIndex) continue;
            CharacterInstance ally = getPartyCharacter(i);
            if (ally != null && "barbara".equals(ally.characterId)
                    && ally.constellation >= 6 && !ally.ko && ally.currentHp > 0.1f) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns true when Barbara's C6 (Dedicating Everything to You) is armed and ready to intercept a lethal hit.
     */
    public boolean isBarbaraC6ReviveReady() {
        return barbaraC6CooldownTicks <= 0 && hasOffFieldC6Barbara();
    }

    /**
     * Resolves a lethal hit against the currently active character, prioritizing:
     * 1) Barbara's C6 off-field auto-revive to 100% HP (if alive, C6, off-field, and 15-min CD ready) -> NO KO, NO swap!
     * 2) Marking active character KO'd and auto-swapping to the next alive party member.
     * 3) If all 4 party members are KO'd -> player death.
     */
    /**
     * Checks whether an off-field alive C6 Barbara can revive the active character for free (15m CD)
     * without consuming a held Totem of Undying or KO'ing the character.
     */
    public KoResolution tryBarbaraC6Revive() {
        ensureInitialized();
        CharacterInstance fallen = getActiveCharacter();
        if (barbaraC6CooldownTicks <= 0) {
            for (int i = 0; i < 4; i++) {
                if (i == activePartyIndex) continue; // Barbara must be in party and OFF-FIELD!
                CharacterInstance ally = getPartyCharacter(i);
                if (ally != null && "barbara".equals(ally.characterId)
                        && ally.constellation >= 6 && !ally.ko && ally.currentHp > 0.1f) {
                    ComputedStats st = computeStats(fallen);
                    fallen.ko = false;
                    fallen.currentHp = (float) st.maxHp();
                    barbaraC6CooldownTicks = BARBARA_C6_COOLDOWN_TICKS;
                    return new KoResolution(KoAction.BARBARA_C6_REVIVE, activePartyIndex, fallen.characterId, ally.characterId);
                }
            }
        }
        return null;
    }

    public KoResolution resolvePotentialKo() {
        ensureInitialized();
        KoResolution barbRevive = tryBarbaraC6Revive();
        if (barbRevive != null) {
            return barbRevive;
        }
        CharacterInstance fallen = getActiveCharacter();

        fallen.ko = true;
        fallen.currentHp = 0f;
        fallen.infusionTicks = 0;

        int nextSlot = findNextAlivePartySlot(activePartyIndex);
        if (nextSlot >= 0) {
            return new KoResolution(KoAction.AUTO_SWAP, nextSlot, fallen.characterId, party[nextSlot]);
        }
        return new KoResolution(KoAction.ALL_DOWN_DEATH, -1, fallen.characterId, "");
    }

    public int findNextAlivePartySlot(int excludingSlot) {
        for (int i = 0; i < 4; i++) {
            if (i == excludingSlot) continue;
            CharacterInstance ci = getPartyCharacter(i);
            if (!ci.ko && ci.currentHp > 0.1f) return i;
        }
        return -1;
    }

    public void triggerCombatSwapLock() {
        this.combatSwapLockTicks = COMBAT_SWAP_LOCK_TICKS;
    }

    /** True if the active 4-slot party contains a Nod-Krai Lunar-Bloom enabler (Lauma, Columbina, or Nefer + Nod-Krai ally). */
    public boolean hasLunarBloomEnabler() {
        boolean hasNefer = false;
        boolean hasOtherNodKrai = false;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = getPartyCharacter(i);
            if (m == null) continue;
            String cid = m.characterId;
            if ("lauma".equals(cid) || "columbina".equals(cid)) return true;
            if ("nefer".equals(cid)) hasNefer = true;
            else if ("Nod-Krai".equalsIgnoreCase(m.def().region())) hasOtherNodKrai = true;
        }
        return hasNefer && hasOtherNodKrai;
    }

    /** True if the active 4-slot party enables Lunar-Charged (Ineffa, Columbina, or Flins). */
    public boolean hasLunarChargedEnabler() {
        return isInParty("ineffa") || isInParty("columbina") || isInParty("flins");
    }

    /** True if the active 4-slot party enables Lunar-Crystallize (Zibai, Columbina, Illuga, or Linnea). */
    public boolean hasLunarCrystallizeEnabler() {
        return isInParty("zibai") || isInParty("columbina") || isInParty("illuga") || isInParty("linnea");
    }

    /** True if the party reaches Moonsign: Ascendant Gleam (2+ Nod-Krai / Moonsign characters!). */
    public boolean hasAscendantGleam() {
        int count = 0;
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = getPartyCharacter(i);
            if (m == null) continue;
            if ("Nod-Krai".equalsIgnoreCase(m.def().region()) || "zibai".equals(m.characterId)) {
                count++;
            }
        }
        return count >= 2;
    }

    /** Adds Zibai Phase Shift Radiance (0..100), respecting C6's +50% Radiance gain rate! */
    public void addZibaiRadiance(float amount) {
        if (zibaiPhaseTicks <= 0 || amount <= 0f) return;
        CharacterInstance zibai = roster.get("zibai");
        float mult = (zibai != null && zibai.constellation >= 6) ? 1.5f : 1.0f;
        zibaiRadiance = Math.min(100f, zibaiRadiance + amount * mult);
    }

    /** Opens Columbina's 2.0s Gravity accumulation window for the given Lunar reaction (0=Bloom, 1=Charged, 2=Crystallize). */
    public void notifyColumbinaLunarReaction(int lunarKind) {
        if (columbinaRippleTicks <= 0 || !isInParty("columbina")) return;
        columbinaDominantLunar = Math.max(0, Math.min(2, lunarKind));
        columbinaGravityWindowTicks = 40; // Authentic 2.0s accumulation window per gcsim!
    }

    /** Grants +1 Verdant Dew stack (up to 3 crescent moons) when Lunar-Bloom triggers. */
    public boolean grantVerdantDew() {
        if (verdantDewStacks >= 3 || verdantDewCooldownTicks > 0) return false;
        verdantDewStacks = Math.min(3, verdantDewStacks + 1);
        verdantDewCooldownTicks = 30; // 1.5s crisp Verdant Dew recharge pacing
        return true;
    }

    /** Consumes up to {@code maxConsume} Verdant Dew stacks for Nod-Krai kits (Lauma Hold E, Nefer CA, Columbina). */
    public int consumeVerdantDew(int maxConsume) {
        if (maxConsume <= 0 || verdantDewStacks <= 0) return 0;
        int taken = Math.min(verdantDewStacks, maxConsume);
        verdantDewStacks -= taken;
        return taken;
    }

    /** Consumes 1 Lauma Pale Hymn stack (if active) to add EM-scaled flat Bloom/Lunar-Bloom bonus damage. */
    public double consumeLaumaPaleHymnBonus() {
        if (laumaPaleHymnTicks <= 0 || laumaPaleHymnStacks <= 0) return 0.0;
        laumaPaleHymnStacks--;
        double bonus = laumaPaleHymnBonus;
        if (laumaPaleHymnStacks == 0) {
            laumaPaleHymnTicks = 0;
            laumaPaleHymnBonus = 0.0;
        }
        return bonus;
    }

    public void tickTimers() {
        if (swapCooldownTicks > 0) swapCooldownTicks--;
        if (quickswapEnchantTicks > 0) {
            quickswapEnchantTicks--;
            if (quickswapEnchantTicks == 0) {
                quickswapEnchantCharId = "";
                quickswapEnchantLevel = 0;
            }
        }
        if (combatSwapLockTicks > 0) combatSwapLockTicks--;
        if (barbaraC6CooldownTicks > 0) barbaraC6CooldownTicks--;
        if (burstAnimTicks > 0) burstAnimTicks--;
        if (normalAttackCooldownTicks > 0) normalAttackCooldownTicks--;
        if (catalystChargedCdTicks > 0) catalystChargedCdTicks--;
        if (counterHoldImmortalTicks > 0) counterHoldImmortalTicks--;
        if (dashIframeCooldownTicks > 0) dashIframeCooldownTicks--;
        if (activeChannelTicks > 0) activeChannelTicks--;
        if (activeSprintTicks > 0) activeSprintTicks--;
        if (noelleDevotionCooldownTicks > 0) noelleDevotionCooldownTicks--;
        if (comboResetTicks > 0) {
            comboResetTicks--;
            if (comboResetTicks == 0) normalComboStep = 0;
        }
        if (bennettFieldTicks > 0) {
            bennettFieldTicks--;
            if (bennettFieldTicks == 0) {
                bennettBaseAtkBuff = 0.0;
                bennettFieldOwnerCharId = "";
            }
        }
        if (barbaraLoopTicks > 0) {
            barbaraLoopTicks--;
            if (barbaraLoopTicks == 0) barbaraHasA4 = false;
        }
        if (furinaBurstTicks > 0) {
            furinaBurstTicks--;
            if (furinaBurstTicks == 0) {
                furinaHasC1 = false;
                furinaFanfareStacks = 0;
            }
        }
        if (kazuhaDmgBonusTicks > 0) {
            kazuhaDmgBonusTicks--;
            if (kazuhaDmgBonusTicks == 0) kazuhaDmgBonus = 0.0;
        }
        if (sucroseEmShareTicks > 0) {
            sucroseEmShareTicks--;
            if (sucroseEmShareTicks == 0) sucroseEmShare = 0.0;
        }
        if (yunjinFlagTicks > 0) {
            yunjinFlagTicks--;
            if (yunjinFlagTicks == 0) yunjinFlagBonus = 0.0;
        }
        if (xilonenSampleTicks > 0) xilonenSampleTicks--;
        if (nahidaShrineTicks > 0) {
            nahidaShrineTicks--;
            if (nahidaShrineTicks == 0) nahidaEmShare = 0.0;
        }
        if (nahidaTriKarmaCooldownTicks > 0) nahidaTriKarmaCooldownTicks--;
        if (nilouBountyTicks > 0) nilouBountyTicks--;
        if (nilouWaterRingTicks > 0) nilouWaterRingTicks--;
        if (verdantDewCooldownTicks > 0) verdantDewCooldownTicks--;
        if (laumaSanctuaryTicks > 0) laumaSanctuaryTicks--;
        if (laumaPaleHymnTicks > 0) {
            laumaPaleHymnTicks--;
            if (laumaPaleHymnTicks == 0) {
                laumaPaleHymnStacks = 0;
                laumaPaleHymnBonus = 0.0;
            }
        }
        if (dashInternalCdTicks > 0) dashInternalCdTicks--;
        if (dashCharges < 2) {
            if (dashChargeCooldownTicks > 0) dashChargeCooldownTicks--;
            if (dashChargeCooldownTicks <= 0) {
                dashCharges++;
                if (dashCharges < 2) dashChargeCooldownTicks = 18;
            }
        }
        if (zibaiRadianceNaIcdTicks > 0) zibaiRadianceNaIcdTicks--;
        if (zibaiRadianceLcrIcdTicks > 0) zibaiRadianceLcrIcdTicks--;
        if (zibaiSelenicDescentTicks > 0) zibaiSelenicDescentTicks--;
        if (zibaiPhaseTicks > 0) {
            zibaiPhaseTicks--;
            // Authentic gcsim Zibai Radiance passive ticker: +10 points per second (+0.5 per tick, ×1.5 at C6)!
            addZibaiRadiance(0.5f);
            if (zibaiPhaseTicks == 0) {
                zibaiRadiance = 0f;
                zibaiStridesUsed = 0;
                zibaiC1FirstStrideBonus = false;
            }
        }
        if (columbinaRippleTicks > 0) {
            columbinaRippleTicks--;
            if (columbinaRippleTicks == 0) {
                columbinaGravity = 0f;
                columbinaGravLc = 0f;
                columbinaGravLb = 0f;
                columbinaGravLcr = 0f;
                columbinaGravityWindowTicks = 0;
            }
        }
        if (columbinaGravityWindowTicks > 0) columbinaGravityWindowTicks--;
        if (columbinaDomainTicks > 0) columbinaDomainTicks--;
        if (columbinaA1Ticks > 0) {
            columbinaA1Ticks--;
            if (columbinaA1Ticks == 0) columbinaA1Stacks = 0;
        }
        if (ineffaBirgittaTicks > 0) ineffaBirgittaTicks--;
        if (ineffaA4EmTicks > 0) {
            ineffaA4EmTicks--;
            if (ineffaA4EmTicks == 0) ineffaA4EmBonus = 0.0;
        }
        if (moondriftHarmonyIcdTicks > 0) moondriftHarmonyIcdTicks--;
        if (moondriftTicks > 0) {
            moondriftTicks--;
            if (moondriftTicks == 0) moondriftTriggerCount = 0;
        }
        if (thundercloudStrikeCdTicks > 0) thundercloudStrikeCdTicks--;
        if (thundercloudTicks > 0) thundercloudTicks--;
        gcsim.tick();
        gcsim.refreshHudGauge(this);
        if (keqingStilettoTicks > 0) keqingStilettoTicks--;
        if (mavuikaBuffTicks > 0) mavuikaBuffTicks--;
        if (xingqiuRaincutterTicks > 0) xingqiuRaincutterTicks--;
        if (raidenEyeTicks > 0) raidenEyeTicks--;
        if (travelerEmBuffTicks > 0) travelerEmBuffTicks--;
        if (dionaBurstTicks > 0) dionaBurstTicks--;
        if (chongyunFieldTicks > 0) chongyunFieldTicks--;
        if (candaceInfusionTicks > 0) candaceInfusionTicks--;
        if (mikaBurstHealTicks > 0) mikaBurstHealTicks--;
        if (varesaEnhancedPlungeTicks > 0) varesaEnhancedPlungeTicks--;
        if (electroMcBurstTicks > 0) electroMcBurstTicks--;
        if (pyroMcRingTicks > 0) pyroMcRingTicks--;
        if (fischlOzBirdTicks > 0) fischlOzBirdTicks--;
        if (noelleBurstTicks > 0) noelleBurstTicks--;
        if (noelleSpinTicks > 0) noelleSpinTicks--;
        if (razorWolfBurstTicks > 0) razorWolfBurstTicks--;
        if (xianglingPyronadoTicks > 0) xianglingPyronadoTicks--;
        if (xingqiuSkillSwordTicks > 0) xingqiuSkillSwordTicks--;
        if (yanfeiSealTicks > 0) {
            yanfeiSealTicks--;
            if (yanfeiSealTicks == 0) yanfeiSealCount = 0;
        }
        if (yunjinHoldFlagTicks > 0) yunjinHoldFlagTicks--;
        if (qiqiHeraldTicks > 0) qiqiHeraldTicks--;
        if (qiqiHeraldSpinTicks > 0) qiqiHeraldSpinTicks--;
        if (lisaHoldAtmosphereTicks > 0) lisaHoldAtmosphereTicks--;
        if (keqingUltDarkSkyTicks > 0) keqingUltDarkSkyTicks--;
        if (beidouBurstTicks > 0) beidouBurstTicks--;
        if (ningguangPassThroughBuffTicks > 0) ningguangPassThroughBuffTicks--;
        if (xiaoC6FreeSkillTicks > 0) xiaoC6FreeSkillTicks--;
        if (monaSprintPhantomCdTicks > 0) monaSprintPhantomCdTicks--;
        if (yelanLifelineTicks > 0) yelanLifelineTicks--;
        if (yelanDiceTicks > 0) yelanDiceTicks--;
        if (saraWingsTicks > 0) saraWingsTicks--;
        if (gorouQMovingTicks > 0) gorouQMovingTicks--;
        if (kukiRingTicks > 0) kukiRingTicks--;
        if (kukiRingPulseTicks > 0) kukiRingPulseTicks--;
        if (kukiC6CdTicks > 0) kukiC6CdTicks--;
        if (kiraraCatboxTicks > 0) kiraraCatboxTicks--;
        if (ayakaSprintInvisTicks > 0) ayakaSprintInvisTicks--;
        if (monaSprintInvisTicks > 0) monaSprintInvisTicks--;
        if (candaceHoldShieldTicks > 0) candaceHoldShieldTicks--;
        if (cynoEndseerTicks > 0) cynoEndseerTicks--;
        if (cynoEndseerCdTicks > 0) cynoEndseerCdTicks--;
        if (lynetteShadowTicks > 0) lynetteShadowTicks--;
        if (freminetPersTicks > 0) freminetPersTicks--;
        if (mualaniSurfTicks > 0) {
            mualaniSurfTicks--;
            if (mualaniSurfTicks == 0) mualaniWaveStacks = 0;
        }
        if (mavuikaSunringTicks > 0) mavuikaSunringTicks--;
        if (mavuikaBikeTicks > 0) mavuikaBikeTicks--;
        if (varesaPlungeReadyTicks > 0) varesaPlungeReadyTicks--;
        if (flinsMiniBurstReadyTicks > 0) flinsMiniBurstReadyTicks--;
        if (anastasyaModeTicks > 0) {
            anastasyaModeTicks--;
            if (anastasyaModeTicks == 0) {
                anastasyaMode = 0;
                anastasyaStellarRemaining = 0;
            }
        }
        if (sandroneLaserStellarCd > 0) sandroneLaserStellarCd--;
        if (vesnaStellarInfusionTicks > 0) vesnaStellarInfusionTicks--;
        if (vesnaSpecialEReadyTicks > 0) vesnaSpecialEReadyTicks--;
        if (jahodaRunDotCdTicks > 0) jahodaRunDotCdTicks--;
        if (durinFormWindowTicks > 0) {
            durinFormWindowTicks--;
            if (durinFormWindowTicks == 0) durinForm = 0;
        }
        if (columbinaHaloTicks > 0) columbinaHaloTicks--;
        if (freminetPersTimerTicks > 0) {
            freminetPersTimerTicks--;
            if (freminetPersTimerTicks == 0) freminetPersLevel = 0;
        }
        if (skirkStanceTicks > 0) skirkStanceTicks--;
        if (kinichGrappleTicks > 0) {
            kinichGrappleTicks--;
            if (kinichGrappleTicks == 0) { kinichTargetEntityId = -1; kinichNightsoulCannonPts = 0; }
        }
        if (iansanBurstTicks > 0) {
            iansanBurstTicks--;
            if (iansanBurstTicks == 0) iansanKineticScore = 0f;
        }
        if (dehyaA4CdTicks > 0) dehyaA4CdTicks--;
        if (citlaliItzpapaTicks > 0) citlaliItzpapaTicks--;
        if (chioriTailorWindowTicks > 0) chioriTailorWindowTicks--;
        if (mavuikaSunringDotCd > 0) mavuikaSunringDotCd--;
        if (huTaoC6CdTicks > 0) huTaoC6CdTicks--;
        if (alhaithamProjIcdTicks > 0) alhaithamProjIcdTicks--;
        if (faruzanC6IcdTicks > 0) faruzanC6IcdTicks--;
        if (travelerPyroHoldTicks > 0) travelerPyroHoldTicks--;
        if (travelerPyroHoldIcd > 0) travelerPyroHoldIcd--;
        if (dionaA1BuffTicks > 0) dionaA1BuffTicks--;
        if (beidouA4Ticks > 0) beidouA4Ticks--;
        if (noelleA1CdTicks > 0) noelleA1CdTicks--;
        if (baizhuC2IcdTicks > 0) baizhuC2IcdTicks--;
        if (kiraraC4IcdTicks > 0) kiraraC4IcdTicks--;
        if (candaceC6IcdTicks > 0) candaceC6IcdTicks--;
        if (kavehC6IcdTicks > 0) kavehC6IcdTicks--;
        if (razorC6IcdTicks > 0) razorC6IcdTicks--;
        if (mikaSoulwindTicks > 0) {
            mikaSoulwindTicks--;
            if (mikaSoulwindTicks == 0) mikaDetectorStacks = 0;
        }
        if (xilonenBurstTicks > 0) xilonenBurstTicks--;
        if (chevreuseHotTicks > 0) chevreuseHotTicks--;
        if (escoffierHotTicks > 0) escoffierHotTicks--;
        if (gamingA1HotTicks > 0) gamingA1HotTicks--;
        if (sethosDuskBoltTicks > 0) sethosDuskBoltTicks--;
        if (candaceInfusionTicks == 0) candaceSwapWavesLeft = 0;
        alhaithamMirrorCount = gcsim.getStacks("alhaitham_mirrors");
        if (polestarFieldTicks > 0) {
            polestarFieldTicks--;
            if (polestarFieldTicks == 0) polestarOwnerCharId = "";
        }
        if (bowFastChargeTicks > 0) {
            bowFastChargeTicks--;
            if (bowFastChargeTicks == 0) {
                bowFastChargeCharges = 0;
                bowFastChargeCharId = "";
            }
        }
        if (foodAtkBuffTicks > 0) {
            foodAtkBuffTicks--;
            if (foodAtkBuffTicks == 0) { foodAtkPct = 0.0; foodCritRate = 0.0; }
        }
        if (foodDefBuffTicks > 0) {
            foodDefBuffTicks--;
            if (foodDefBuffTicks == 0) { foodDefPct = 0.0; }
        }
        if (foodStaminaBuffTicks > 0) {
            foodStaminaBuffTicks--;
            if (foodStaminaBuffTicks == 0) { foodStaminaReduction = 0.0; }
        }

        for (CharacterInstance ci : roster.values()) {
            ci.tickCooldowns();
        }

        // Passively recharge Statue of the Seven stored healing pool (scaled by ALL Traveler elements & constellations!)
        int mastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(this);
        float maxStatueHeal = com.genshincraft.progression.TravelerOculiProgression.statueMaxStoredHeal(mastery);
        if (statueStoredHeal < maxStatueHeal) {
            statueStoredHeal = Math.min(maxStatueHeal, statueStoredHeal
                    + com.genshincraft.progression.TravelerOculiProgression.statueHealRegenPerTick(mastery));
        } else if (statueStoredHeal > maxStatueHeal) {
            statueStoredHeal = maxStatueHeal;
        }
    }

    public CompoundTag toNbt() {
        ensureInitialized();
        CompoundTag nbt = new CompoundTag();

        ListTag rosterList = new ListTag();
        for (CharacterInstance ci : roster.values()) {
            rosterList.add(ci.toNbt());
        }
        nbt.put("roster", rosterList);

        ListTag partyList = new ListTag();
        for (int i = 0; i < 4; i++) {
            partyList.add(StringTag.valueOf(party[i] == null ? CharacterRegistry.STARTER_PARTY[i] : party[i]));
        }
        nbt.put("party", partyList);
        nbt.putInt("activeIdx", activePartyIndex);

        ListTag weapList = new ListTag();
        for (WeaponInstance w : weapons.values()) {
            weapList.add(w.toNbt());
        }
        nbt.put("weapons", weapList);

        ListTag artList = new ListTag();
        for (ArtifactInstance a : artifacts.values()) {
            artList.add(a.toNbt());
        }
        nbt.put("artifacts", artList);

        ListTag bannerList = new ListTag();
        for (String b : unlockedBanners) {
            bannerList.add(StringTag.valueOf(b));
        }
        nbt.put("banners", bannerList);
        ListTag recipeList = new ListTag();
        for (String r : unlockedRecipes) {
            recipeList.add(StringTag.valueOf(r));
        }
        nbt.put("recipes", recipeList);
        nbt.put("pity", pity.toNbt());

        nbt.putInt("expPool", characterExpPool);
        nbt.putInt("tBooks", talentBooks);
        nbt.putInt("crowns", crowns);
        nbt.putInt("wOre", weaponOre);
        nbt.putInt("aEss", artifactEssence);
        nbt.putInt("mora", mora);
        nbt.putInt("azoth", dustOfAzoth);
        writeRuntimeHudFields(nbt);

        CompoundTag gemsTag = new CompoundTag();
        for (Element el : Element.sevenElements()) {
            int[] arr = elementalGemTiers.computeIfAbsent(el, k -> new int[4]);
            gemsTag.putIntArray(el.id(), arr);
        }
        nbt.put("gemTiers", gemsTag);

        CompoundTag oculiTag = new CompoundTag();
        for (Element el : Element.sevenElements()) {
            oculiTag.putInt(el.id(), getOculiCount(el));
        }
        nbt.put("oculi", oculiTag);
        nbt.putFloat("statueHeal", statueStoredHeal);

        ListTag presetList = new ListTag();
        for (int i = 0; i < TEAM_PRESET_COUNT; i++) {
            CompoundTag pt = new CompoundTag();
            pt.putString("name", teamPresetNames[i] == null ? ("Team " + (i + 1)) : teamPresetNames[i]);
            ListTag members = new ListTag();
            for (int s = 0; s < 4; s++) {
                members.add(StringTag.valueOf(teamPresets[i][s] == null ? "" : teamPresets[i][s]));
            }
            pt.put("m", members);
            presetList.add(pt);
        }
        nbt.put("teamPresets", presetList);

        syncOwnedCollectionDiscoveries();
        CompoundTag archiveTag = new CompoundTag();
        archiveTag.put("weapons", stringSetToListTag(discoveredWeapons));
        archiveTag.put("artifacts", stringSetToListTag(discoveredArtifactSets));
        archiveTag.put("gadgets", stringSetToListTag(discoveredGadgets));
        archiveTag.put("mobs", stringSetToListTag(discoveredMobs));
        archiveTag.put("bosses", stringSetToListTag(discoveredBosses));
        archiveTag.put("legends", stringSetToListTag(discoveredLocalLegends));
        archiveTag.put("shields", stringSetToListTag(discoveredShields));
        nbt.put("archive", archiveTag);
        nbt.putLong("peakWlExp", Math.max(peakWorldLevelExp,
                com.genshincraft.progression.WorldLevelProgression.computeLiveWorldLevelExp(this)));
        nbt.putInt("notifiedWl", lastNotifiedWorldLevel);
        return nbt;
    }

    private static ListTag stringSetToListTag(Set<String> set) {
        ListTag list = new ListTag();
        for (String s : set) {
            if (s != null && !s.isBlank()) list.add(StringTag.valueOf(s));
        }
        return list;
    }

    private static void readStringSetFromListTag(CompoundTag parent, String key, Set<String> target) {
        target.clear();
        ListTag list = parent.getListOrEmpty(key);
        for (int i = 0; i < list.size(); i++) {
            String s = list.getStringOr(i, "");
            if (!s.isBlank()) target.add(s);
        }
    }

    public static PlayerGenshinData fromNbt(CompoundTag nbt) {
        PlayerGenshinData data = new PlayerGenshinData();
        data.roster.clear();
        data.weapons.clear();
        data.artifacts.clear();
        data.unlockedBanners.clear();

        ListTag rosterList = nbt.getListOrEmpty("roster");
        for (int i = 0; i < rosterList.size(); i++) {
            CharacterInstance ci = CharacterInstance.fromNbt(rosterList.getCompoundOrEmpty(i));
            if (CharacterRegistry.exists(ci.characterId)) {
                data.roster.put(ci.characterId, ci);
            }
        }
        ListTag partyList = nbt.getListOrEmpty("party");
        for (int i = 0; i < Math.min(4, partyList.size()); i++) {
            String s = partyList.getStringOr(i, "");
            if (!s.isEmpty()) data.party[i] = s;
        }
        data.activePartyIndex = nbt.getIntOr("activeIdx", 0);

        ListTag weapList = nbt.getListOrEmpty("weapons");
        for (int i = 0; i < weapList.size(); i++) {
            WeaponInstance w = WeaponInstance.fromNbt(weapList.getCompoundOrEmpty(i));
            data.weapons.put(w.uuid, w);
        }
        ListTag artList = nbt.getListOrEmpty("artifacts");
        for (int i = 0; i < artList.size(); i++) {
            ArtifactInstance a = ArtifactInstance.fromNbt(artList.getCompoundOrEmpty(i));
            data.artifacts.put(a.uuid, a);
        }
        ListTag bannerList = nbt.getListOrEmpty("banners");
        for (int i = 0; i < bannerList.size(); i++) {
            String raw = bannerList.getStringOr(i, "");
            String migrated = com.genshincraft.gacha.BannerRegistry.migrateLegacyBannerId(raw);
            if (migrated != null && com.genshincraft.gacha.BannerRegistry.exists(migrated)) {
                data.unlockedBanners.add(migrated);
            }
        }
        data.unlockedRecipes.clear();
        ListTag recipeList = nbt.getListOrEmpty("recipes");
        for (int i = 0; i < recipeList.size(); i++) {
            String rid = recipeList.getStringOr(i, "");
            if (com.genshincraft.food.FoodRegistry.exists(rid)) {
                data.unlockedRecipes.add(rid);
            }
        }
        data.unlockedRecipes.addAll(com.genshincraft.food.FoodRegistry.starterRecipeIds());
        if (nbt.contains("pity")) {
            data.pity = PityState.fromNbt(nbt.getCompoundOrEmpty("pity"));
        }
        data.characterExpPool = nbt.getIntOr("expPool", data.characterExpPool);
        data.talentBooks = nbt.getIntOr("tBooks", data.talentBooks);
        data.crowns = nbt.getIntOr("crowns", data.crowns);
        data.weaponOre = nbt.getIntOr("wOre", data.weaponOre);
        data.artifactEssence = nbt.getIntOr("aEss", data.artifactEssence);
        data.mora = nbt.getIntOr("mora", data.mora);
        data.dustOfAzoth = Math.max(0, nbt.getIntOr("azoth", data.dustOfAzoth));
        data.readRuntimeHudFields(nbt);
        if (nbt.contains("gemTiers")) {
            CompoundTag gemsTag = nbt.getCompoundOrEmpty("gemTiers");
            for (Element el : Element.sevenElements()) {
                int[] raw = gemsTag.getIntArray(el.id()).orElse(new int[]{0, 0, 0, 0});
                int[] fixed = new int[4];
                for (int t = 0; t < Math.min(4, raw.length); t++) {
                    fixed[t] = Math.max(0, raw[t]);
                }
                data.elementalGemTiers.put(el, fixed);
            }
        } else if (nbt.contains("gems")) {
            // Migrate legacy single-tier gem counts into Tier 0 Grains so existing players keep their gems
            CompoundTag gemsTag = nbt.getCompoundOrEmpty("gems");
            for (Element el : Element.sevenElements()) {
                data.elementalGemTiers.put(el, new int[]{Math.max(0, gemsTag.getIntOr(el.id(), 0)), 0, 0, 0});
            }
        }
        if (nbt.contains("oculi")) {
            CompoundTag oculiTag = nbt.getCompoundOrEmpty("oculi");
            for (Element el : Element.sevenElements()) {
                data.oculiCollected.put(el, Math.max(0, oculiTag.getIntOr(el.id(), 0)));
            }
        }
        int mastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(data);
        float defaultHeal = com.genshincraft.progression.TravelerOculiProgression.statueMaxStoredHeal(mastery);
        data.statueStoredHeal = Math.max(0f, Math.min(defaultHeal, nbt.getFloatOr("statueHeal", defaultHeal)));

        ListTag presetList = nbt.getListOrEmpty("teamPresets");
        for (int i = 0; i < Math.min(TEAM_PRESET_COUNT, presetList.size()); i++) {
            CompoundTag pt = presetList.getCompoundOrEmpty(i);
            String pname = pt.getStringOr("name", "Team " + (i + 1));
            data.teamPresetNames[i] = pname.isBlank() ? ("Team " + (i + 1)) : pname;
            ListTag members = pt.getListOrEmpty("m");
            for (int s = 0; s < Math.min(4, members.size()); s++) {
                String cid = members.getStringOr(s, "");
                data.teamPresets[i][s] = cid.isEmpty() ? null : cid;
            }
        }

        if (nbt.contains("archive")) {
            CompoundTag archiveTag = nbt.getCompoundOrEmpty("archive");
            readStringSetFromListTag(archiveTag, "weapons", data.discoveredWeapons);
            readStringSetFromListTag(archiveTag, "artifacts", data.discoveredArtifactSets);
            readStringSetFromListTag(archiveTag, "gadgets", data.discoveredGadgets);
            readStringSetFromListTag(archiveTag, "mobs", data.discoveredMobs);
            readStringSetFromListTag(archiveTag, "bosses", data.discoveredBosses);
            readStringSetFromListTag(archiveTag, "legends", data.discoveredLocalLegends);
            readStringSetFromListTag(archiveTag, "shields", data.discoveredShields);
        }

        data.ensureInitialized();
        data.syncOwnedCollectionDiscoveries();
        data.peakWorldLevelExp = Math.max(0L, nbt.getLongOr("peakWlExp", 0L));
        long liveWlExp = com.genshincraft.progression.WorldLevelProgression.computeLiveWorldLevelExp(data);
        if (liveWlExp > data.peakWorldLevelExp) data.peakWorldLevelExp = liveWlExp;
        data.lastNotifiedWorldLevel = Math.max(0, nbt.getIntOr("notifiedWl",
                com.genshincraft.progression.WorldLevelProgression.worldLevelForExp(data.peakWorldLevelExp)));
        return data;
    }

    /**
     * Sorts character IDs so current active party members ALWAYS appear first in slot order [1], [2], [3], [4],
     * followed by all remaining owned characters in their original order.
     */
    public static List<String> sortRosterTeamFirst(List<String> characterIds, String[] party) {
        if (characterIds == null || characterIds.size() <= 1 || party == null) return characterIds;
        List<String> sorted = new ArrayList<>(characterIds);
        sorted.sort((a, b) -> {
            int pa = -1;
            int pb = -1;
            for (int i = 0; i < party.length; i++) {
                if (a != null && a.equals(party[i]) && pa < 0) pa = i;
                if (b != null && b.equals(party[i]) && pb < 0) pb = i;
            }
            boolean aIn = pa >= 0;
            boolean bIn = pb >= 0;
            if (aIn != bIn) return aIn ? -1 : 1;
            if (aIn) return Integer.compare(pa, pb);
            return 0;
        });
        return sorted;
    }

    /**
     * Order-independent structural fingerprint of player progression & equipment state for UI menus.
     * Prevents periodic 0.5s server sync packets from needlessly tearing down and rebuilding
     * Artifact Grid widgets when nothing structurally changed (eliminates Artifact menu flicker!).
     */
    public static long computeMenuSyncSignature(PlayerGenshinData data) {
        if (data == null) return 0L;
        return computePersistentUiSignature(data) * 31L + (data.combatSwapLockTicks > 0 ? 1L : 0L);
    }

    private static long computePersistentUiSignature(PlayerGenshinData data) {
        long h = 0x9E3779B97F4A7C15L;
        h = h * 31L + data.activePartyIndex;
        h = h * 31L + data.talentBooks;
        h = h * 31L + data.dustOfAzoth;
        h = h * 31L + data.roster.size();
        h = h * 31L + data.weapons.size();
        h = h * 31L + data.artifacts.size();
        for (int i = 0; i < 4; i++) {
            h = h * 31L + (data.party[i] == null ? 0L : data.party[i].hashCode());
        }
        for (int p = 0; p < TEAM_PRESET_COUNT; p++) {
            h = h * 31L + (data.teamPresetNames[p] == null ? 0L : data.teamPresetNames[p].hashCode());
            for (int s = 0; s < 4; s++) {
                String cid = data.teamPresets[p][s];
                h = h * 31L + (cid == null ? 0L : cid.hashCode());
            }
        }
        long rosterMix = 0L;
        for (CharacterInstance c : data.roster.values()) {
            long ch = c.characterId.hashCode();
            ch = ch * 31L + c.level;
            ch = ch * 31L + c.ascension;
            ch = ch * 31L + c.constellation;
            ch = ch * 31L + c.normalTalent;
            ch = ch * 31L + c.skillTalent;
            ch = ch * 31L + c.burstTalent;
            ch = ch * 31L + (c.useAlternateSkin ? 1 : 0);
            ch = ch * 31L + (c.equippedWeaponUuid == null ? 0L : c.equippedWeaponUuid.hashCode());
            for (UUID aid : c.equippedArtifactUuids) {
                ch = ch * 31L + (aid == null ? 0L : aid.hashCode());
            }
            rosterMix ^= Long.rotateLeft(ch * 0xBF58476D1CE4E5B9L, 17);
        }
        h ^= rosterMix;

        long wepMix = 0L;
        for (WeaponInstance w : data.weapons.values()) {
            long wh = w.uuid.hashCode();
            wh = wh * 31L + w.level;
            wh = wh * 31L + w.ascension;
            wh = wh * 31L + w.refinement;
            for (Map.Entry<String, Integer> en : w.enchantments.entrySet()) {
                wh = wh * 31L + (en.getKey() == null ? 0 : en.getKey().hashCode());
                wh = wh * 31L + (en.getValue() == null ? 0 : en.getValue());
            }
            wepMix ^= Long.rotateLeft(wh * 0x94D049BB133111EBL, 11);
        }
        h ^= wepMix;
        h = h * 31L + data.peakWorldLevelExp;

        long artMix = 0L;
        for (ArtifactInstance a : data.artifacts.values()) {
            long ah = a.uuid.hashCode();
            ah = ah * 31L + a.set.ordinal();
            ah = ah * 31L + a.slot.index();
            ah = ah * 31L + a.rarity;
            ah = ah * 31L + a.level;
            ah = ah * 31L + (a.mainStat == null ? 0 : a.mainStat.ordinal());
            ah = ah * 31L + (a.locked ? 1 : 0);
            for (Map.Entry<com.genshincraft.character.StatType, Double> sub : a.substats.entrySet()) {
                ah = ah * 31L + sub.getKey().ordinal();
                ah = ah * 31L + Math.round(sub.getValue() * 10000.0);
            }
            artMix ^= Long.rotateLeft(ah * 0xD6E8FEB86659FD93L, 23);
        }
        return h ^ artMix;
    }

    public static final String DELTA_TAG_KEY = "__delta";

    /**
     * Lightweight runtime-only delta NBT for periodic 0.5s HUD ticks (~300 bytes instead of 100+ KB!).
     * Serializes ONLY the 4 active party members' live HP/energy/cooldowns + active combat/HUD timers,
     * completely skipping the 130-character roster, weapons, artifacts, presets, banners, and recipes!
     */
    public CompoundTag toRuntimeHudNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putBoolean(DELTA_TAG_KEY, true);
        nbt.putInt("activeIdx", activePartyIndex);
        nbt.putFloat("statueHeal", statueStoredHeal);
        ListTag partyRt = new ListTag();
        for (int i = 0; i < 4; i++) {
            String cid = party[i];
            CharacterInstance ci = cid == null ? null : roster.get(cid);
            if (ci == null) continue;
            CompoundTag ct = new CompoundTag();
            ct.putString("id", ci.characterId);
            ct.putFloat("hp", ci.currentHp);
            ct.putFloat("en", ci.currentEnergy);
            ct.putInt("scd", ci.skillCooldownTicks);
            ct.putInt("bcd", ci.burstCooldownTicks);
            ct.putInt("inf", ci.infusionTicks);
            ct.putBoolean("ko", ci.ko);
            ct.putInt("srs", ci.skillRecastStep);
            ct.putInt("srw", ci.skillRecastWindowTicks);
            ct.putInt("sch", ci.skillCharges);
            partyRt.add(ct);
        }
        nbt.put("partyRt", partyRt);
        writeRuntimeHudFields(nbt);
        return nbt;
    }

    /** Applies a lightweight runtime-only delta NBT IN-PLACE without reallocating roster/weapons/artifacts! */
    public void applyRuntimeHudNbt(CompoundTag nbt) {
        if (nbt == null) return;
        this.activePartyIndex = Math.max(0, Math.min(3, nbt.getIntOr("activeIdx", this.activePartyIndex)));
        this.statueStoredHeal = Math.max(0f, nbt.getFloatOr("statueHeal", this.statueStoredHeal));
        ListTag partyRt = nbt.getListOrEmpty("partyRt");
        for (int i = 0; i < partyRt.size(); i++) {
            CompoundTag ct = partyRt.getCompoundOrEmpty(i);
            String cid = ct.getStringOr("id", "");
            CharacterInstance ci = roster.get(cid);
            if (ci == null) continue;
            ci.currentHp = ct.getFloatOr("hp", ci.currentHp);
            ci.currentEnergy = ct.getFloatOr("en", ci.currentEnergy);
            ci.skillCooldownTicks = Math.max(0, ct.getIntOr("scd", 0));
            ci.burstCooldownTicks = Math.max(0, ct.getIntOr("bcd", 0));
            ci.infusionTicks = Math.max(0, ct.getIntOr("inf", 0));
            ci.ko = ct.getBooleanOr("ko", false);
            ci.skillRecastStep = Math.max(0, ct.getIntOr("srs", 0));
            ci.skillRecastWindowTicks = Math.max(0, ct.getIntOr("srw", 0));
            ci.skillCharges = Math.max(0, ct.getIntOr("sch", 0));
        }
        readRuntimeHudFields(nbt);
    }

    private void writeRuntimeHudFields(CompoundTag nbt) {
        nbt.putInt("swapLock", combatSwapLockTicks);
        nbt.putInt("barbC6Cd", barbaraC6CooldownTicks);
        nbt.putInt("burstAnim", burstAnimTicks);
        nbt.putInt("foodStamTicks", foodStaminaBuffTicks);
        nbt.putDouble("foodStamRed", foodStaminaReduction);
        nbt.putInt("vDew", verdantDewStacks);
        nbt.putInt("paleHymn", laumaPaleHymnStacks);
        nbt.putInt("paleHymnT", laumaPaleHymnTicks);
        nbt.putInt("laumaSanc", laumaSanctuaryTicks);
        nbt.putInt("nilouRing", nilouWaterRingTicks);
        nbt.putInt("barbLoop", barbaraLoopTicks);
        nbt.putInt("nahidaShrine", nahidaShrineTicks);
        if (nahidaShrineTicks > 0) {
            nbt.putDouble("nSX", nahidaShrineX);
            nbt.putDouble("nSY", nahidaShrineY);
            nbt.putDouble("nSZ", nahidaShrineZ);
        }
        nbt.putInt("benFld", bennettFieldTicks);
        if (bennettFieldTicks > 0) {
            nbt.putString("benOwn", bennettFieldOwnerCharId == null ? "" : bennettFieldOwnerCharId);
            nbt.putDouble("benX", bennettFieldX);
            nbt.putDouble("benY", bennettFieldY);
            nbt.putDouble("benZ", bennettFieldZ);
        }
        nbt.putInt("raidenEye", raidenEyeTicks);
        nbt.putInt("anemoTornT", anemoTornadoTicks);
        if (anemoTornadoTicks > 0) {
            nbt.putDouble("aTX", anemoTornadoX);
            nbt.putDouble("aTY", anemoTornadoY);
            nbt.putDouble("aTZ", anemoTornadoZ);
            nbt.putDouble("aTDX", anemoTornadoDirX);
            nbt.putDouble("aTDZ", anemoTornadoDirZ);
            nbt.putString("aTEl", anemoTornadoElement == null ? "ANEMO" : anemoTornadoElement.name());
        }
        nbt.putInt("bowFcT", bowFastChargeTicks);
        nbt.putInt("bowFcC", bowFastChargeCharges);
        if (bowFastChargeTicks > 0 && bowFastChargeCharId != null && !bowFastChargeCharId.isEmpty()) {
            nbt.putString("bowFcId", bowFastChargeCharId);
        }
        nbt.putInt("dionaBT", dionaBurstTicks);
        nbt.putInt("chongFld", chongyunFieldTicks);
        nbt.putInt("candInf", candaceInfusionTicks);
        nbt.putBoolean("wandFly", wandererFlyingActive);
        nbt.putFloat("wandPts", wandererFlightPoints);
        nbt.putFloat("wandMax", wandererFlightMaxPoints);
        nbt.putInt("poleT", polestarFieldTicks);
        if (polestarFieldTicks > 0) {
            nbt.putDouble("poleX", polestarFieldX);
            nbt.putDouble("poleY", polestarFieldY);
            nbt.putDouble("poleZ", polestarFieldZ);
        }
        nbt.putInt("ambRainT", amberRainTicks);
        if (amberRainTicks > 0) {
            nbt.putDouble("ambRX", amberRainX);
            nbt.putDouble("ambRY", amberRainY);
            nbt.putDouble("ambRZ", amberRainZ);
            nbt.putFloat("ambRR", amberRainRadius);
        }
        nbt.putInt("kaeyaBT", kaeyaBurstTicks);
        if (kaeyaBurstTicks > 0) {
            nbt.putInt("kaeyaBA", kaeyaBurstAgeTicks);
            nbt.putInt("kaeyaIC", kaeyaIcicleCount);
        }
        nbt.putInt("zibaiPhase", zibaiPhaseTicks);
        nbt.putFloat("zibaiRad", zibaiRadiance);
        nbt.putInt("zibaiStrides", zibaiStridesUsed);
        nbt.putInt("colRipple", columbinaRippleTicks);
        nbt.putFloat("colGrav", columbinaGravity);
        nbt.putInt("colDomType", columbinaDominantLunar);
        nbt.putInt("colDomT", columbinaDomainTicks);
        if (columbinaDomainTicks > 0) {
            nbt.putDouble("colDX", columbinaDomainX);
            nbt.putDouble("colDY", columbinaDomainY);
            nbt.putDouble("colDZ", columbinaDomainZ);
        }
        nbt.putInt("inefBirgT", ineffaBirgittaTicks);
        if (ineffaBirgittaTicks > 0) {
            nbt.putDouble("inefBX", ineffaBirgittaX);
            nbt.putDouble("inefBY", ineffaBirgittaY);
            nbt.putDouble("inefBZ", ineffaBirgittaZ);
        }
        nbt.putInt("mdTicks", moondriftTicks);
        nbt.putInt("mdCnt", moondriftTriggerCount);
        if (moondriftTicks > 0) {
            nbt.putDouble("mdX", moondriftX);
            nbt.putDouble("mdY", moondriftY);
            nbt.putDouble("mdZ", moondriftZ);
        }
        nbt.putInt("tcTicks", thundercloudTicks);
        if (thundercloudTicks > 0) {
            nbt.putDouble("tcX", thundercloudX);
            nbt.putDouble("tcY", thundercloudY);
            nbt.putDouble("tcZ", thundercloudZ);
        }
        if (gcsim.hudGaugeLabel != null && !gcsim.hudGaugeLabel.isEmpty() && gcsim.hudGaugeValue > 0f) {
            nbt.putString("gHudL", gcsim.hudGaugeLabel);
            nbt.putFloat("gHudV", gcsim.hudGaugeValue);
            nbt.putFloat("gHudM", gcsim.hudGaugeMax);
            nbt.putInt("gHudC", gcsim.hudGaugeRgb);
        }
        if (gcsim.activeNightsoulBlessing && gcsim.activeNightsoulValue > 0f) {
            nbt.putFloat("nsVal", gcsim.activeNightsoulValue);
            nbt.putFloat("nsMax", gcsim.activeNightsoulMax);
        }
        if (electroMcBurstTicks > 0) nbt.putInt("emcQ", electroMcBurstTicks);
        if (pyroMcRingTicks > 0) nbt.putInt("pmcE", pyroMcRingTicks);
        if (fischlOzBirdTicks > 0) nbt.putInt("fischlBird", fischlOzBirdTicks);
        if (noelleBurstTicks > 0) nbt.putInt("noelleQ", noelleBurstTicks);
        if (noelleSpinTicks > 0) nbt.putInt("noelleSpin", noelleSpinTicks);
        if (razorWolfBurstTicks > 0) nbt.putInt("razorQ", razorWolfBurstTicks);
        if (eulaLightfallTicks > 0) {
            nbt.putInt("eulaQT", eulaLightfallTicks);
            nbt.putInt("eulaQS", eulaLightfallStacks);
        }
        if (xianglingPyronadoTicks > 0) nbt.putInt("xlQ", xianglingPyronadoTicks);
        if (xingqiuSkillSwordTicks > 0) nbt.putInt("xqE", xingqiuSkillSwordTicks);
        if (xingqiuRaincutterTicks > 0) nbt.putInt("xqQ", xingqiuRaincutterTicks);
        if (yanfeiSealCount > 0 && yanfeiSealTicks > 0) nbt.putInt("yfSeals", yanfeiSealCount);
        if (yunjinFlagTicks > 0) nbt.putInt("yjQ", yunjinFlagTicks);
        if (yunjinHoldFlagTicks > 0) nbt.putInt("yjHold", yunjinHoldFlagTicks);
        if (qiqiHeraldTicks > 0) nbt.putInt("qiqiE", qiqiHeraldTicks);
        if (qiqiHeraldSpinTicks > 0) nbt.putInt("qiqiSpin", qiqiHeraldSpinTicks);
        if (lisaHoldAtmosphereTicks > 0) nbt.putInt("lisaSky", lisaHoldAtmosphereTicks);
        if (keqingUltDarkSkyTicks > 0) nbt.putInt("kqSky", keqingUltDarkSkyTicks);
        if (beidouBurstTicks > 0) nbt.putInt("beidouQ", beidouBurstTicks);
        if (ningguangPassThroughBuffTicks > 0) nbt.putInt("ningGeo", ningguangPassThroughBuffTicks);
        if (yelanLifelineTicks > 0) nbt.putInt("yelanE", yelanLifelineTicks);
        if (yelanDiceTicks > 0) nbt.putInt("yelanQ", yelanDiceTicks);
        if (sayuRollTicks > 0) {
            nbt.putInt("sayuRoll", sayuRollTicks);
            nbt.putString("sayuEl", sayuRollElement != null ? sayuRollElement.id() : "anemo");
        }
        if (saraWingsTicks > 0) nbt.putInt("saraW", saraWingsTicks);
        if (gorouQMovingTicks > 0) nbt.putInt("gorouQ", gorouQMovingTicks);
        if (kukiRingTicks > 0) {
            nbt.putInt("kukiE", kukiRingTicks);
            nbt.putInt("kukiP", kukiRingPulseTicks);
        }
        if (kiraraCatboxTicks > 0) nbt.putInt("kiraraBox", kiraraCatboxTicks);
        if (ayakaSprintInvisTicks > 0) nbt.putInt("ayakaInv", ayakaSprintInvisTicks);
        if (monaSprintInvisTicks > 0) nbt.putInt("monaInv", monaSprintInvisTicks);
        if (candaceHoldShieldTicks > 0) nbt.putInt("candShd", candaceHoldShieldTicks);
        if (laylaStarCount > 0) nbt.putInt("laylaSt", laylaStarCount);
        if (cynoEndseerTicks > 0) nbt.putInt("cynoEye", cynoEndseerTicks);
        if (alhaithamMirrorCount > 0) nbt.putInt("alhMir", alhaithamMirrorCount);
        if (dehyaFlurryTicks > 0) nbt.putInt("dehyaQ", dehyaFlurryTicks);
        if (lynetteShadowTicks > 0) nbt.putInt("lynE", lynetteShadowTicks);
        if (freminetPersTicks > 0) nbt.putInt("fremQ", freminetPersTicks);
        if (lyneyHatCrawlTicks > 0) nbt.putInt("lyneyQ", lyneyHatCrawlTicks);
        if (neuvChargeTicks > 0) nbt.putInt("neuvCh", neuvChargeTicks);
        if (neuvBeamTicks > 0) nbt.putInt("neuvBm", neuvBeamTicks);
        if (kachinaMountedTicks > 0) nbt.putInt("kachMnt", kachinaMountedTicks);
        if (mualaniSurfTicks > 0) {
            nbt.putInt("mualSurf", mualaniSurfTicks);
            nbt.putInt("mualWave", mualaniWaveStacks);
        }
        if (chascaFlightTicks > 0) nbt.putInt("chascFly", chascaFlightTicks);
        if (chascaBulletsLoaded > 0) {
            nbt.putInt("chascB", chascaBulletsLoaded);
            nbt.putInt("chascBE", chascaBulletElements);
        }
        if (ifaFlightTicks > 0) nbt.putInt("ifaFly", ifaFlightTicks);
        if (mavuikaSunringTicks > 0) nbt.putInt("mavSun", mavuikaSunringTicks);
        if (mavuikaBikeTicks > 0) nbt.putInt("mavBike", mavuikaBikeTicks);
        if (varesaPlungeReadyTicks > 0) nbt.putInt("varRdy", varesaPlungeReadyTicks);
        if (flinsMiniBurstReadyTicks > 0) nbt.putInt("flinRdy", flinsMiniBurstReadyTicks);
        if (anastasyaMode > 0) {
            nbt.putInt("anasM", anastasyaMode);
            nbt.putInt("anasSt", anastasyaStellarRemaining);
            nbt.putInt("anasT", anastasyaModeTicks);
        }
        if (sandroneMechTicks > 0) nbt.putInt("sandM", sandroneMechTicks);
        if (vesnaFlightTicks > 0) nbt.putInt("vesnFly", vesnaFlightTicks);
        if (vesnaStellarInfusionTicks > 0) nbt.putInt("vesnInf", vesnaStellarInfusionTicks);
        if (vesnaSpecialEReadyTicks > 0) nbt.putInt("vesnSpE", vesnaSpecialEReadyTicks);
        if (neferStrikeCharges > 0) nbt.putInt("neferCh", neferStrikeCharges);
        if (durinForm > 0) {
            nbt.putInt("durinF", durinForm);
            nbt.putInt("durinFT", durinFormWindowTicks);
        }
        if (columbinaHaloTicks > 0) nbt.putInt("colHalo", columbinaHaloTicks);
        if (mizukiFloatTicks > 0) nbt.putInt("mizFlt", mizukiFloatTicks);
        if (tartagliaMeleeTicks > 0) nbt.putInt("tartMel", tartagliaMeleeTicks);
        if (freminetPersTimerTicks > 0) {
            nbt.putInt("fremPT", freminetPersTimerTicks);
            nbt.putInt("fremPL", freminetPersLevel);
        }
        if (skirkVoidRifts > 0) nbt.putInt("skirkVR", skirkVoidRifts);
        if (skirkStanceTicks > 0) nbt.putInt("skirkSt", skirkStanceTicks);
        if (iansanBurstTicks > 0) {
            nbt.putInt("ianQT", iansanBurstTicks);
            nbt.putFloat("ianKin", iansanKineticScore);
        }
        if (citlaliItzpapaTicks > 0) nbt.putInt("citItz", citlaliItzpapaTicks);
        if (nicoleChestActive && nicoleChestDim != null && !nicoleChestDim.isEmpty()) {
            nbt.putBoolean("nicCh", true);
            nbt.putInt("nicCx", nicoleChestX);
            nbt.putInt("nicCy", nicoleChestY);
            nbt.putInt("nicCz", nicoleChestZ);
            nbt.putString("nicCd", nicoleChestDim);
        }
        if (illugaPathlightActive) nbt.putBoolean("ilPath", true);
        if (sanctifyingElixirs > 0) nbt.putInt("elixirs", sanctifyingElixirs);
        if (kinichGrappleTicks > 0) {
            nbt.putInt("kinGr", kinichGrappleTicks);
            nbt.putInt("kinPts", kinichNightsoulCannonPts);
        }
        if (mikaDetectorStacks > 0 && mikaSoulwindTicks > 0) nbt.putInt("mikaDet", mikaDetectorStacks);
        if (!deployables.isEmpty()) {
            ListTag depList = new ListTag();
            for (ActiveDeployable dep : deployables) {
                if (dep.remainingTicks <= 0) continue;
                CompoundTag dt = new CompoundTag();
                dt.putString("k", dep.kind);
                dt.putString("o", dep.ownerCharId);
                dt.putString("e", dep.element.id());
                dt.putDouble("x", dep.x);
                dt.putDouble("y", dep.y);
                dt.putDouble("z", dep.z);
                dt.putBoolean("f", dep.followsPlayer);
                dt.putInt("t", dep.remainingTicks);
                depList.add(dt);
            }
            if (!depList.isEmpty()) nbt.put("deps", depList);
        }
    }

    private void readRuntimeHudFields(CompoundTag nbt) {
        this.combatSwapLockTicks = Math.max(0, nbt.getIntOr("swapLock", 0));
        this.barbaraC6CooldownTicks = Math.max(0, nbt.getIntOr("barbC6Cd", 0));
        this.burstAnimTicks = Math.max(0, nbt.getIntOr("burstAnim", 0));
        this.foodStaminaBuffTicks = Math.max(0, nbt.getIntOr("foodStamTicks", 0));
        this.foodStaminaReduction = Math.max(0.0, Math.min(0.60, nbt.getDoubleOr("foodStamRed", 0.0)));
        this.verdantDewStacks = Math.max(0, Math.min(3, nbt.getIntOr("vDew", 0)));
        this.laumaPaleHymnStacks = Math.max(0, Math.min(36, nbt.getIntOr("paleHymn", 0)));
        this.laumaPaleHymnTicks = Math.max(0, nbt.getIntOr("paleHymnT", 0));
        this.laumaSanctuaryTicks = Math.max(0, nbt.getIntOr("laumaSanc", 0));
        this.nilouWaterRingTicks = Math.max(0, nbt.getIntOr("nilouRing", 0));
        this.barbaraLoopTicks = Math.max(0, nbt.getIntOr("barbLoop", 0));
        this.nahidaShrineTicks = Math.max(0, nbt.getIntOr("nahidaShrine", 0));
        this.nahidaShrineX = nbt.getDoubleOr("nSX", 0.0);
        this.nahidaShrineY = nbt.getDoubleOr("nSY", 0.0);
        this.nahidaShrineZ = nbt.getDoubleOr("nSZ", 0.0);
        this.bennettFieldTicks = Math.max(0, nbt.getIntOr("benFld", 0));
        this.bennettFieldOwnerCharId = nbt.getStringOr("benOwn", "");
        this.bennettFieldX = nbt.getDoubleOr("benX", 0.0);
        this.bennettFieldY = nbt.getDoubleOr("benY", 0.0);
        this.bennettFieldZ = nbt.getDoubleOr("benZ", 0.0);
        this.raidenEyeTicks = Math.max(0, nbt.getIntOr("raidenEye", 0));
        this.anemoTornadoTicks = Math.max(0, nbt.getIntOr("anemoTornT", 0));
        if (this.anemoTornadoTicks > 0) {
            this.anemoTornadoX = nbt.getDoubleOr("aTX", 0.0);
            this.anemoTornadoY = nbt.getDoubleOr("aTY", 0.0);
            this.anemoTornadoZ = nbt.getDoubleOr("aTZ", 0.0);
            this.anemoTornadoDirX = nbt.getDoubleOr("aTDX", 0.0);
            this.anemoTornadoDirZ = nbt.getDoubleOr("aTDZ", 1.0);
            try {
                this.anemoTornadoElement = Element.valueOf(nbt.getStringOr("aTEl", "ANEMO"));
            } catch (IllegalArgumentException ignored) {
                this.anemoTornadoElement = Element.ANEMO;
            }
        } else {
            this.anemoTornadoElement = Element.ANEMO;
        }
        this.bowFastChargeTicks = Math.max(0, nbt.getIntOr("bowFcT", 0));
        this.bowFastChargeCharges = Math.max(0, nbt.getIntOr("bowFcC", 0));
        this.bowFastChargeCharId = this.bowFastChargeTicks > 0 ? nbt.getStringOr("bowFcId", "") : "";
        this.dionaBurstTicks = Math.max(0, nbt.getIntOr("dionaBT", 0));
        this.chongyunFieldTicks = Math.max(0, nbt.getIntOr("chongFld", 0));
        this.candaceInfusionTicks = Math.max(0, nbt.getIntOr("candInf", 0));
        this.wandererFlyingActive = nbt.getBooleanOr("wandFly", false);
        this.wandererFlightPoints = Math.max(0f, nbt.getFloatOr("wandPts", 0f));
        this.wandererFlightMaxPoints = Math.max(100f, nbt.getFloatOr("wandMax", 100f));
        this.polestarFieldTicks = Math.max(0, nbt.getIntOr("poleT", 0));
        if (this.polestarFieldTicks > 0) {
            this.polestarFieldX = nbt.getDoubleOr("poleX", 0.0);
            this.polestarFieldY = nbt.getDoubleOr("poleY", 0.0);
            this.polestarFieldZ = nbt.getDoubleOr("poleZ", 0.0);
        }
        this.amberRainTicks = Math.max(0, nbt.getIntOr("ambRainT", 0));
        if (this.amberRainTicks > 0) {
            this.amberRainX = nbt.getDoubleOr("ambRX", 0.0);
            this.amberRainY = nbt.getDoubleOr("ambRY", 0.0);
            this.amberRainZ = nbt.getDoubleOr("ambRZ", 0.0);
            this.amberRainRadius = Math.max(2.5f, nbt.getFloatOr("ambRR", 5.4f));
        }
        this.kaeyaBurstTicks = Math.max(0, nbt.getIntOr("kaeyaBT", 0));
        if (this.kaeyaBurstTicks > 0) {
            this.kaeyaBurstAgeTicks = Math.max(0, nbt.getIntOr("kaeyaBA", 0));
            this.kaeyaIcicleCount = Math.max(3, Math.min(4, nbt.getIntOr("kaeyaIC", 3)));
        } else {
            this.kaeyaBurstAgeTicks = 0;
            this.kaeyaIcicleCount = 3;
        }
        this.zibaiPhaseTicks = Math.max(0, nbt.getIntOr("zibaiPhase", 0));
        this.zibaiRadiance = Math.max(0f, Math.min(100f, nbt.getFloatOr("zibaiRad", 0f)));
        this.zibaiStridesUsed = Math.max(0, nbt.getIntOr("zibaiStrides", 0));
        this.columbinaRippleTicks = Math.max(0, nbt.getIntOr("colRipple", 0));
        this.columbinaGravity = Math.max(0f, Math.min(60f, nbt.getFloatOr("colGrav", 0f)));
        this.columbinaDominantLunar = Math.max(0, Math.min(2, nbt.getIntOr("colDomType", 0)));
        this.columbinaDomainTicks = Math.max(0, nbt.getIntOr("colDomT", 0));
        this.columbinaDomainX = nbt.getDoubleOr("colDX", 0.0);
        this.columbinaDomainY = nbt.getDoubleOr("colDY", 0.0);
        this.columbinaDomainZ = nbt.getDoubleOr("colDZ", 0.0);
        this.ineffaBirgittaTicks = Math.max(0, nbt.getIntOr("inefBirgT", 0));
        this.ineffaBirgittaX = nbt.getDoubleOr("inefBX", 0.0);
        this.ineffaBirgittaY = nbt.getDoubleOr("inefBY", 0.0);
        this.ineffaBirgittaZ = nbt.getDoubleOr("inefBZ", 0.0);
        this.moondriftTicks = Math.max(0, nbt.getIntOr("mdTicks", 0));
        this.moondriftTriggerCount = Math.max(0, Math.min(6, nbt.getIntOr("mdCnt", 0)));
        this.moondriftX = nbt.getDoubleOr("mdX", 0.0);
        this.moondriftY = nbt.getDoubleOr("mdY", 0.0);
        this.moondriftZ = nbt.getDoubleOr("mdZ", 0.0);
        this.thundercloudTicks = Math.max(0, nbt.getIntOr("tcTicks", 0));
        this.thundercloudX = nbt.getDoubleOr("tcX", 0.0);
        this.thundercloudY = nbt.getDoubleOr("tcY", 0.0);
        this.thundercloudZ = nbt.getDoubleOr("tcZ", 0.0);
        this.gcsim.hudGaugeLabel = nbt.getStringOr("gHudL", "");
        this.gcsim.hudGaugeValue = Math.max(0f, nbt.getFloatOr("gHudV", 0f));
        this.gcsim.hudGaugeMax = Math.max(1f, nbt.getFloatOr("gHudM", 100f));
        this.gcsim.hudGaugeRgb = nbt.getIntOr("gHudC", 0xFFFFFF);
        this.gcsim.activeNightsoulValue = Math.max(0f, nbt.getFloatOr("nsVal", 0f));
        this.gcsim.activeNightsoulMax = Math.max(1f, nbt.getFloatOr("nsMax", 100f));
        this.gcsim.activeNightsoulBlessing = this.gcsim.activeNightsoulValue > 0f;
        this.electroMcBurstTicks = Math.max(0, nbt.getIntOr("emcQ", 0));
        this.pyroMcRingTicks = Math.max(0, nbt.getIntOr("pmcE", 0));
        this.fischlOzBirdTicks = Math.max(0, nbt.getIntOr("fischlBird", 0));
        this.noelleBurstTicks = Math.max(0, nbt.getIntOr("noelleQ", 0));
        this.noelleSpinTicks = Math.max(0, nbt.getIntOr("noelleSpin", 0));
        this.razorWolfBurstTicks = Math.max(0, nbt.getIntOr("razorQ", 0));
        this.eulaLightfallTicks = Math.max(0, nbt.getIntOr("eulaQT", 0));
        this.eulaLightfallStacks = Math.max(0, nbt.getIntOr("eulaQS", 0));
        this.xianglingPyronadoTicks = Math.max(0, nbt.getIntOr("xlQ", 0));
        this.xingqiuSkillSwordTicks = Math.max(0, nbt.getIntOr("xqE", 0));
        this.xingqiuRaincutterTicks = Math.max(0, nbt.getIntOr("xqQ", 0));
        this.yanfeiSealCount = Math.max(0, nbt.getIntOr("yfSeals", 0));
        this.yanfeiSealTicks = this.yanfeiSealCount > 0 ? 120 : 0;
        this.yunjinFlagTicks = Math.max(0, nbt.getIntOr("yjQ", 0));
        this.yunjinHoldFlagTicks = Math.max(0, nbt.getIntOr("yjHold", 0));
        this.qiqiHeraldTicks = Math.max(0, nbt.getIntOr("qiqiE", 0));
        this.qiqiHeraldSpinTicks = Math.max(0, nbt.getIntOr("qiqiSpin", 0));
        this.lisaHoldAtmosphereTicks = Math.max(0, nbt.getIntOr("lisaSky", 0));
        this.keqingUltDarkSkyTicks = Math.max(0, nbt.getIntOr("kqSky", 0));
        this.beidouBurstTicks = Math.max(0, nbt.getIntOr("beidouQ", 0));
        this.ningguangPassThroughBuffTicks = Math.max(0, nbt.getIntOr("ningGeo", 0));
        this.yelanLifelineTicks = Math.max(0, nbt.getIntOr("yelanE", 0));
        this.yelanDiceTicks = Math.max(0, nbt.getIntOr("yelanQ", 0));
        this.sayuRollTicks = Math.max(0, nbt.getIntOr("sayuRoll", 0));
        this.sayuRollElement = this.sayuRollTicks > 0 ? Element.fromId(nbt.getStringOr("sayuEl", "anemo")) : Element.ANEMO;
        this.saraWingsTicks = Math.max(0, nbt.getIntOr("saraW", 0));
        this.gorouQMovingTicks = Math.max(0, nbt.getIntOr("gorouQ", 0));
        this.kukiRingTicks = Math.max(0, nbt.getIntOr("kukiE", 0));
        this.kukiRingPulseTicks = Math.max(0, nbt.getIntOr("kukiP", 0));
        this.kiraraCatboxTicks = Math.max(0, nbt.getIntOr("kiraraBox", 0));
        this.ayakaSprintInvisTicks = Math.max(0, nbt.getIntOr("ayakaInv", 0));
        this.monaSprintInvisTicks = Math.max(0, nbt.getIntOr("monaInv", 0));
        this.candaceHoldShieldTicks = Math.max(0, nbt.getIntOr("candShd", 0));
        this.laylaStarCount = Math.max(0, Math.min(4, nbt.getIntOr("laylaSt", 0)));
        this.cynoEndseerTicks = Math.max(0, nbt.getIntOr("cynoEye", 0));
        this.alhaithamMirrorCount = Math.max(0, Math.min(3, nbt.getIntOr("alhMir", 0)));
        this.dehyaFlurryTicks = Math.max(0, nbt.getIntOr("dehyaQ", 0));
        this.lynetteShadowTicks = Math.max(0, nbt.getIntOr("lynE", 0));
        this.freminetPersTicks = Math.max(0, nbt.getIntOr("fremQ", 0));
        this.lyneyHatCrawlTicks = Math.max(0, nbt.getIntOr("lyneyQ", 0));
        this.neuvChargeTicks = Math.max(0, nbt.getIntOr("neuvCh", 0));
        this.neuvBeamTicks = Math.max(0, nbt.getIntOr("neuvBm", 0));
        this.kachinaMountedTicks = Math.max(0, nbt.getIntOr("kachMnt", 0));
        this.mualaniSurfTicks = Math.max(0, nbt.getIntOr("mualSurf", 0));
        this.mualaniWaveStacks = this.mualaniSurfTicks > 0 ? Math.max(0, Math.min(3, nbt.getIntOr("mualWave", 0))) : 0;
        this.chascaFlightTicks = Math.max(0, nbt.getIntOr("chascFly", 0));
        this.chascaBulletsLoaded = Math.max(0, Math.min(6, nbt.getIntOr("chascB", 0)));
        this.chascaBulletElements = nbt.getIntOr("chascBE", 0);
        this.ifaFlightTicks = Math.max(0, nbt.getIntOr("ifaFly", 0));
        this.mavuikaSunringTicks = Math.max(0, nbt.getIntOr("mavSun", 0));
        this.mavuikaBikeTicks = Math.max(0, nbt.getIntOr("mavBike", 0));
        this.varesaPlungeReadyTicks = Math.max(0, nbt.getIntOr("varRdy", 0));
        this.flinsMiniBurstReadyTicks = Math.max(0, nbt.getIntOr("flinRdy", 0));
        this.anastasyaMode = Math.max(0, Math.min(2, nbt.getIntOr("anasM", 0)));
        this.anastasyaStellarRemaining = Math.max(0, nbt.getIntOr("anasSt", 0));
        this.anastasyaModeTicks = Math.max(0, nbt.getIntOr("anasT", 0));
        this.sandroneMechTicks = Math.max(0, nbt.getIntOr("sandM", 0));
        this.vesnaFlightTicks = Math.max(0, nbt.getIntOr("vesnFly", 0));
        this.vesnaStellarInfusionTicks = Math.max(0, nbt.getIntOr("vesnInf", 0));
        this.vesnaSpecialEReadyTicks = Math.max(0, nbt.getIntOr("vesnSpE", 0));
        this.neferStrikeCharges = Math.max(0, Math.min(3, nbt.getIntOr("neferCh", 0)));
        this.durinForm = Math.max(0, Math.min(2, nbt.getIntOr("durinF", 0)));
        this.durinFormWindowTicks = Math.max(0, nbt.getIntOr("durinFT", 0));
        this.columbinaHaloTicks = Math.max(0, nbt.getIntOr("colHalo", 0));
        this.mizukiFloatTicks = Math.max(0, nbt.getIntOr("mizFlt", 0));
        this.tartagliaMeleeTicks = Math.max(0, nbt.getIntOr("tartMel", 0));
        this.freminetPersTimerTicks = Math.max(0, nbt.getIntOr("fremPT", 0));
        this.freminetPersLevel = this.freminetPersTimerTicks > 0 ? Math.max(0, Math.min(4, nbt.getIntOr("fremPL", 0))) : 0;
        this.skirkVoidRifts = Math.max(0, Math.min(3, nbt.getIntOr("skirkVR", 0)));
        this.skirkStanceTicks = Math.max(0, nbt.getIntOr("skirkSt", 0));
        this.iansanBurstTicks = Math.max(0, nbt.getIntOr("ianQT", 0));
        this.iansanKineticScore = this.iansanBurstTicks > 0 ? Math.max(0f, Math.min(100f, nbt.getFloatOr("ianKin", 0f))) : 0f;
        this.citlaliItzpapaTicks = Math.max(0, nbt.getIntOr("citItz", 0));
        this.nicoleChestActive = nbt.getBooleanOr("nicCh", false);
        if (this.nicoleChestActive) {
            this.nicoleChestX = nbt.getIntOr("nicCx", 0);
            this.nicoleChestY = nbt.getIntOr("nicCy", 0);
            this.nicoleChestZ = nbt.getIntOr("nicCz", 0);
            this.nicoleChestDim = nbt.getStringOr("nicCd", "");
            if (this.nicoleChestDim.isEmpty()) this.nicoleChestActive = false;
        }
        this.illugaPathlightActive = nbt.getBooleanOr("ilPath", false);
        this.sanctifyingElixirs = Math.max(0, nbt.getIntOr("elixirs", 0));
        this.kinichGrappleTicks = Math.max(0, nbt.getIntOr("kinGr", 0));
        this.kinichNightsoulCannonPts = this.kinichGrappleTicks > 0 ? Math.max(0, Math.min(20, nbt.getIntOr("kinPts", 0))) : 0;
        this.mikaDetectorStacks = Math.max(0, Math.min(4, nbt.getIntOr("mikaDet", 0)));
        this.deployables.clear();
        if (nbt.contains("deps")) {
            ListTag depList = nbt.getListOrEmpty("deps");
            for (int i = 0; i < depList.size(); i++) {
                CompoundTag dt = depList.getCompoundOrEmpty(i);
                int rem = Math.max(0, dt.getIntOr("t", 0));
                if (rem <= 0) continue;
                this.deployables.add(new ActiveDeployable(
                        dt.getStringOr("k", ""),
                        dt.getStringOr("o", ""),
                        Element.fromId(dt.getStringOr("e", "anemo")),
                        dt.getDoubleOr("x", 0.0),
                        dt.getDoubleOr("y", 0.0),
                        dt.getDoubleOr("z", 0.0),
                        dt.getBooleanOr("f", false),
                        rem, 20, 0.0, 0.0
                ));
            }
        }
    }

    /**
     * Full progression fingerprint (menu signature + gems, oculi, banners, recipes, pity, XP, materials).
     * When unchanged during periodic 0.5s ticks, the server skips full NBT serialization completely!
     */
    public static long computeFullSyncSignature(PlayerGenshinData data) {
        if (data == null) return 0L;
        long h = computePersistentUiSignature(data);
        h = h * 31L + data.characterExpPool;
        h = h * 31L + data.crowns;
        h = h * 31L + data.weaponOre;
        h = h * 31L + data.artifactEssence;
        h = h * 31L + data.mora;
        h = h * 31L + data.sanctifyingElixirs;
        h = h * 31L + data.unlockedBanners.size();
        h = h * 31L + data.unlockedRecipes.size();
        h = h * 31L + data.archiveDiscoveryHash();
        h = h * 31L + data.pity.starglitter;
        h = h * 31L + data.pity.stardust;
        h = h * 31L + data.pity.shared.fiveStarPity;
        h = h * 31L + data.pity.shared.fourStarPity;
        h = h * 31L + data.pity.shared.totalPulls;
        for (Element el : Element.sevenElements()) {
            h = h * 31L + data.getOculiCount(el);
            int[] tiers = data.elementalGemTiers.get(el);
            if (tiers != null) {
                for (int t : tiers) h = h * 31L + t;
            }
        }
        long xpMix = 0L;
        for (CharacterInstance c : data.roster.values()) {
            xpMix ^= Long.rotateLeft((c.characterId.hashCode() * 31L + c.xp) * 0x9E3779B97F4A7C15L, 7);
        }
        return h ^ xpMix;
    }

    /**
     * Lightweight runtime HUD/combat fingerprint for periodic 0.5s sync deduplication.
     * When identical to the previous tick (e.g., player standing idle out of combat), ZERO packets are sent!
     */
    public static long computeRuntimeHudSignature(PlayerGenshinData data, float shieldHp, float shieldMaxHp,
                                                  String shieldEl, String shieldOwner) {
        if (data == null) return 0L;
        long h = 0x517CC1B727220A95L;
        h = h * 31L + data.activePartyIndex;
        h = h * 31L + Math.round(shieldHp * 10f);
        h = h * 31L + Math.round(shieldMaxHp * 10f);
        h = h * 31L + (shieldEl == null ? 0 : shieldEl.hashCode());
        h = h * 31L + (shieldOwner == null ? 0 : shieldOwner.hashCode());
        h = h * 31L + Math.round(data.statueStoredHeal * 10f);
        h = h * 31L + data.combatSwapLockTicks;
        h = h * 31L + data.barbaraC6CooldownTicks;
        h = h * 31L + data.burstAnimTicks;
        h = h * 31L + data.foodStaminaBuffTicks;
        h = h * 31L + data.verdantDewStacks;
        h = h * 31L + data.laumaPaleHymnStacks + data.laumaPaleHymnTicks * 37L + data.laumaSanctuaryTicks * 13L;
        h = h * 31L + data.nilouWaterRingTicks + data.barbaraLoopTicks * 7L + data.nahidaShrineTicks * 17L;
        h = h * 31L + data.bennettFieldTicks + data.raidenEyeTicks * 11L + data.anemoTornadoTicks * 19L;
        h = h * 31L + data.bowFastChargeTicks + data.bowFastChargeCharges * 23L + data.dionaBurstTicks * 29L;
        h = h * 31L + data.chongyunFieldTicks + data.candaceInfusionTicks * 31L + (data.wandererFlyingActive ? 1 : 0);
        h = h * 31L + Math.round(data.wandererFlightPoints * 2f) + data.polestarFieldTicks * 7L + data.amberRainTicks * 13L;
        h = h * 31L + data.kaeyaBurstTicks + data.kaeyaBurstAgeTicks * 5L + data.zibaiPhaseTicks * 17L + Math.round(data.zibaiRadiance);
        h = h * 31L + data.columbinaRippleTicks + Math.round(data.columbinaGravity) + data.columbinaDomainTicks * 7L;
        h = h * 31L + data.ineffaBirgittaTicks + data.moondriftTicks * 11L + data.thundercloudTicks * 13L;
        h = h * 31L + Math.round(data.gcsim.hudGaugeValue * 4f) + Math.round(data.gcsim.activeNightsoulValue * 4f);
        h = h * 31L + (data.gcsim.hudGaugeLabel == null ? 0 : data.gcsim.hudGaugeLabel.hashCode());
        h = h * 31L + data.electroMcBurstTicks + data.pyroMcRingTicks + data.fischlOzBirdTicks + data.noelleBurstTicks + data.noelleSpinTicks;
        h = h * 31L + data.razorWolfBurstTicks + data.eulaLightfallTicks + data.eulaLightfallStacks * 17L + data.xianglingPyronadoTicks;
        h = h * 31L + data.xingqiuSkillSwordTicks + data.xingqiuRaincutterTicks + data.yanfeiSealCount * 13L + data.yunjinFlagTicks + data.yunjinHoldFlagTicks;
        h = h * 31L + data.qiqiHeraldTicks + data.qiqiHeraldSpinTicks + data.lisaHoldAtmosphereTicks + data.keqingUltDarkSkyTicks + data.beidouBurstTicks;
        h = h * 31L + data.ningguangPassThroughBuffTicks + data.yelanLifelineTicks + data.yelanDiceTicks + data.sayuRollTicks + data.saraWingsTicks;
        h = h * 31L + data.gorouQMovingTicks + data.kukiRingTicks + data.kiraraCatboxTicks + data.ayakaSprintInvisTicks + data.monaSprintInvisTicks;
        h = h * 31L + data.candaceHoldShieldTicks + data.laylaStarCount * 11L + data.cynoEndseerTicks + data.alhaithamMirrorCount * 13L + data.dehyaFlurryTicks;
        h = h * 31L + data.lynetteShadowTicks + data.freminetPersTicks + data.lyneyHatCrawlTicks + data.neuvChargeTicks + data.neuvBeamTicks + data.kachinaMountedTicks;
        h = h * 31L + data.mualaniSurfTicks + data.mualaniWaveStacks * 7L + data.chascaFlightTicks + data.chascaBulletsLoaded * 19L + data.ifaFlightTicks;
        h = h * 31L + data.mavuikaSunringTicks + data.mavuikaBikeTicks + data.varesaPlungeReadyTicks + data.flinsMiniBurstReadyTicks;
        h = h * 31L + data.anastasyaMode * 31L + data.anastasyaStellarRemaining * 13L + data.anastasyaModeTicks + data.sandroneMechTicks;
        h = h * 31L + data.vesnaFlightTicks + data.vesnaStellarInfusionTicks + data.vesnaSpecialEReadyTicks + data.neferStrikeCharges * 7L;
        h = h * 31L + data.durinForm * 17L + data.durinFormWindowTicks + data.columbinaHaloTicks + data.mizukiFloatTicks + data.tartagliaMeleeTicks;
        h = h * 31L + data.freminetPersTimerTicks + data.freminetPersLevel * 13L + data.skirkVoidRifts * 19L + data.skirkStanceTicks;
        h = h * 31L + data.iansanBurstTicks + Math.round(data.iansanKineticScore) + data.citlaliItzpapaTicks;
        h = h * 31L + (data.nicoleChestActive ? (data.nicoleChestX * 31L + data.nicoleChestY * 17L + data.nicoleChestZ * 13L) : 0L);
        h = h * 31L + (data.illugaPathlightActive ? 1L : 0L) + data.kinichGrappleTicks * 7L + data.kinichNightsoulCannonPts * 13L + data.mikaDetectorStacks * 17L;
        h = h * 31L + data.deployables.size();
        for (int i = 0; i < data.deployables.size(); i++) {
            ActiveDeployable dep = data.deployables.get(i);
            h = h * 31L + dep.remainingTicks + Math.round(dep.x) * 7L + Math.round(dep.z) * 13L;
        }
        for (int i = 0; i < 4; i++) {
            String cid = data.party[i];
            CharacterInstance ci = cid == null ? null : data.roster.get(cid);
            if (ci == null) continue;
            h = h * 31L + Math.round(ci.currentHp * 20f);
            h = h * 31L + Math.round(ci.currentEnergy * 10f);
            h = h * 31L + ci.skillCooldownTicks;
            h = h * 31L + ci.burstCooldownTicks;
            h = h * 31L + ci.infusionTicks;
            h = h * 31L + (ci.ko ? 1 : 0);
            h = h * 31L + ci.skillRecastStep * 7L + ci.skillRecastWindowTicks + ci.skillCharges * 13L;
        }
        return h;
    }
}
