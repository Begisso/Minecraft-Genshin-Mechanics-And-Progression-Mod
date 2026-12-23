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

    public int nahidaShrineTicks = 0;
    public double nahidaEmShare = 0.0;
    public double nahidaShrineX = 0.0;
    public double nahidaShrineY = 0.0;
    public double nahidaShrineZ = 0.0;
    public int nahidaTriKarmaCooldownTicks = 0;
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
        double furinaFanfareDmg = furinaBurstTicks > 0
                ? Math.min(0.45, (furinaHasC1 ? 0.25 : 0.15) + furinaFanfareStacks * 0.0025)
                : 0.0;
        double allDmg = furinaFanfareDmg
                + (mavuikaBuffTicks > 0 ? 0.20 : 0.0)
                + (barbaraLoopTicks > 0 && barbaraHasA4 ? 0.15 : 0.0)
                + (kazuhaDmgBonusTicks > 0 ? kazuhaDmgBonus : 0.0);
        double critRate = (foodAtkBuffTicks > 0 ? foodCritRate : 0.0)
                + (columbinaA1Ticks > 0 ? columbinaA1Stacks * 0.05 : 0.0);
        double defPct = foodDefBuffTicks > 0 ? foodDefPct : 0.0;
        double heal = furinaBurstTicks > 0 ? Math.min(0.30, 0.12 + furinaFanfareStacks * 0.0015) : 0.0;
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

    /**
     * Strongbox: Recycles 3 unequipped 5* artifacts into 1 fresh 5* artifact of the chosen set!
     */
    public ArtifactInstance strongboxRecycle(ArtifactSet targetSet, Random rng) {
        Set<UUID> equipped = getAllEquippedArtifactUuids();
        List<UUID> fodder = new ArrayList<>();
        for (ArtifactInstance art : artifacts.values()) {
            if (art.rarity == 5 && art.level == 0 && !equipped.contains(art.uuid)) {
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
     * Feeds a specific unequipped fodder artifact into a target artifact, removing the consumed fodder.
     */
    public ArtifactInstance.FeedResult feedArtifactToTarget(UUID targetUuid, UUID fodderUuid, Random rng) {
        if (targetUuid == null || fodderUuid == null || targetUuid.equals(fodderUuid)) return null;
        ArtifactInstance target = artifacts.get(targetUuid);
        ArtifactInstance fodder = artifacts.get(fodderUuid);
        if (target == null || fodder == null || target.level >= target.maxLevel()) return null;
        if (getAllEquippedArtifactUuids().contains(fodderUuid)) return null; // never eat equipped artifacts!
        ArtifactInstance.FeedResult result = target.feedArtifact(fodder, rng);
        artifacts.remove(fodderUuid);
        return result;
    }

    /**
     * Auto-feeds up to {@code maxCount} unequipped fodder artifacts of rarity <= {@code maxFodderRarity}
     * (lowest rarity first!) into {@code targetUuid}.
     */
    public int autoFeedFodder(UUID targetUuid, int maxFodderRarity, int maxCount, Random rng) {
        ArtifactInstance target = artifacts.get(targetUuid);
        if (target == null || target.level >= target.maxLevel()) return 0;
        Set<UUID> equipped = getAllEquippedArtifactUuids();
        List<ArtifactInstance> candidates = new ArrayList<>();
        for (ArtifactInstance a : artifacts.values()) {
            if (!a.uuid.equals(targetUuid) && !equipped.contains(a.uuid) && a.rarity <= maxFodderRarity) {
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
    public KoResolution resolvePotentialKo() {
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
        nbt.putInt("swapLock", combatSwapLockTicks);
        nbt.putInt("barbC6Cd", barbaraC6CooldownTicks);
        nbt.putInt("burstAnim", burstAnimTicks);
        nbt.putInt("foodStamTicks", foodStaminaBuffTicks);
        nbt.putDouble("foodStamRed", foodStaminaReduction);
        // Sync live persistent combat aura & Verdant Dew HUD/3D VFX state
        nbt.putInt("vDew", verdantDewStacks);
        nbt.putInt("paleHymn", laumaPaleHymnStacks);
        nbt.putInt("paleHymnT", laumaPaleHymnTicks);
        nbt.putInt("laumaSanc", laumaSanctuaryTicks);
        nbt.putInt("nilouRing", nilouWaterRingTicks);
        nbt.putInt("barbLoop", barbaraLoopTicks);
        nbt.putInt("nahidaShrine", nahidaShrineTicks);
        nbt.putDouble("nSX", nahidaShrineX);
        nbt.putDouble("nSY", nahidaShrineY);
        nbt.putDouble("nSZ", nahidaShrineZ);
        nbt.putInt("benFld", bennettFieldTicks);
        nbt.putString("benOwn", bennettFieldOwnerCharId == null ? "" : bennettFieldOwnerCharId);
        nbt.putDouble("benX", bennettFieldX);
        nbt.putDouble("benY", bennettFieldY);
        nbt.putDouble("benZ", bennettFieldZ);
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
        // Sync Nod-Krai Lunar HUD & 3D World Construct state (Zibai / Columbina / Ineffa / Moondrift / Thundercloud)
        nbt.putInt("zibaiPhase", zibaiPhaseTicks);
        nbt.putFloat("zibaiRad", zibaiRadiance);
        nbt.putInt("zibaiStrides", zibaiStridesUsed);
        nbt.putInt("colRipple", columbinaRippleTicks);
        nbt.putFloat("colGrav", columbinaGravity);
        nbt.putInt("colDomType", columbinaDominantLunar);
        nbt.putInt("colDomT", columbinaDomainTicks);
        nbt.putDouble("colDX", columbinaDomainX);
        nbt.putDouble("colDY", columbinaDomainY);
        nbt.putDouble("colDZ", columbinaDomainZ);
        nbt.putInt("inefBirgT", ineffaBirgittaTicks);
        nbt.putDouble("inefBX", ineffaBirgittaX);
        nbt.putDouble("inefBY", ineffaBirgittaY);
        nbt.putDouble("inefBZ", ineffaBirgittaZ);
        nbt.putInt("mdTicks", moondriftTicks);
        nbt.putInt("mdCnt", moondriftTriggerCount);
        nbt.putDouble("mdX", moondriftX);
        nbt.putDouble("mdY", moondriftY);
        nbt.putDouble("mdZ", moondriftZ);
        nbt.putInt("tcTicks", thundercloudTicks);
        nbt.putDouble("tcX", thundercloudX);
        nbt.putDouble("tcY", thundercloudY);
        nbt.putDouble("tcZ", thundercloudZ);
        if (gcsim.hudGaugeLabel != null && !gcsim.hudGaugeLabel.isEmpty() && gcsim.hudGaugeValue > 0f) {
            nbt.putString("gHudL", gcsim.hudGaugeLabel);
            nbt.putFloat("gHudV", gcsim.hudGaugeValue);
            nbt.putFloat("gHudM", gcsim.hudGaugeMax);
            nbt.putInt("gHudC", gcsim.hudGaugeRgb);
        }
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
        return nbt;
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
        data.combatSwapLockTicks = Math.max(0, nbt.getIntOr("swapLock", 0));
        data.barbaraC6CooldownTicks = Math.max(0, nbt.getIntOr("barbC6Cd", 0));
        data.burstAnimTicks = Math.max(0, nbt.getIntOr("burstAnim", 0));
        data.foodStaminaBuffTicks = Math.max(0, nbt.getIntOr("foodStamTicks", 0));
        data.foodStaminaReduction = Math.max(0.0, Math.min(0.60, nbt.getDoubleOr("foodStamRed", 0.0)));
        data.verdantDewStacks = Math.max(0, Math.min(3, nbt.getIntOr("vDew", 0)));
        data.laumaPaleHymnStacks = Math.max(0, Math.min(36, nbt.getIntOr("paleHymn", 0)));
        data.laumaPaleHymnTicks = Math.max(0, nbt.getIntOr("paleHymnT", 0));
        data.laumaSanctuaryTicks = Math.max(0, nbt.getIntOr("laumaSanc", 0));
        data.nilouWaterRingTicks = Math.max(0, nbt.getIntOr("nilouRing", 0));
        data.barbaraLoopTicks = Math.max(0, nbt.getIntOr("barbLoop", 0));
        data.nahidaShrineTicks = Math.max(0, nbt.getIntOr("nahidaShrine", 0));
        data.nahidaShrineX = nbt.getDoubleOr("nSX", 0.0);
        data.nahidaShrineY = nbt.getDoubleOr("nSY", 0.0);
        data.nahidaShrineZ = nbt.getDoubleOr("nSZ", 0.0);
        data.bennettFieldTicks = Math.max(0, nbt.getIntOr("benFld", 0));
        data.bennettFieldOwnerCharId = nbt.getStringOr("benOwn", "");
        data.bennettFieldX = nbt.getDoubleOr("benX", 0.0);
        data.bennettFieldY = nbt.getDoubleOr("benY", 0.0);
        data.bennettFieldZ = nbt.getDoubleOr("benZ", 0.0);
        data.raidenEyeTicks = Math.max(0, nbt.getIntOr("raidenEye", 0));
        data.anemoTornadoTicks = Math.max(0, nbt.getIntOr("anemoTornT", 0));
        if (data.anemoTornadoTicks > 0) {
            data.anemoTornadoX = nbt.getDoubleOr("aTX", 0.0);
            data.anemoTornadoY = nbt.getDoubleOr("aTY", 0.0);
            data.anemoTornadoZ = nbt.getDoubleOr("aTZ", 0.0);
            data.anemoTornadoDirX = nbt.getDoubleOr("aTDX", 0.0);
            data.anemoTornadoDirZ = nbt.getDoubleOr("aTDZ", 1.0);
            try {
                data.anemoTornadoElement = Element.valueOf(nbt.getStringOr("aTEl", "ANEMO"));
            } catch (IllegalArgumentException ignored) {
                data.anemoTornadoElement = Element.ANEMO;
            }
        } else {
            data.anemoTornadoElement = Element.ANEMO;
        }
        data.zibaiPhaseTicks = Math.max(0, nbt.getIntOr("zibaiPhase", 0));
        data.zibaiRadiance = Math.max(0f, Math.min(100f, nbt.getFloatOr("zibaiRad", 0f)));
        data.zibaiStridesUsed = Math.max(0, nbt.getIntOr("zibaiStrides", 0));
        data.columbinaRippleTicks = Math.max(0, nbt.getIntOr("colRipple", 0));
        data.columbinaGravity = Math.max(0f, Math.min(60f, nbt.getFloatOr("colGrav", 0f)));
        data.columbinaDominantLunar = Math.max(0, Math.min(2, nbt.getIntOr("colDomType", 0)));
        data.columbinaDomainTicks = Math.max(0, nbt.getIntOr("colDomT", 0));
        data.columbinaDomainX = nbt.getDoubleOr("colDX", 0.0);
        data.columbinaDomainY = nbt.getDoubleOr("colDY", 0.0);
        data.columbinaDomainZ = nbt.getDoubleOr("colDZ", 0.0);
        data.ineffaBirgittaTicks = Math.max(0, nbt.getIntOr("inefBirgT", 0));
        data.ineffaBirgittaX = nbt.getDoubleOr("inefBX", 0.0);
        data.ineffaBirgittaY = nbt.getDoubleOr("inefBY", 0.0);
        data.ineffaBirgittaZ = nbt.getDoubleOr("inefBZ", 0.0);
        data.moondriftTicks = Math.max(0, nbt.getIntOr("mdTicks", 0));
        data.moondriftTriggerCount = Math.max(0, Math.min(6, nbt.getIntOr("mdCnt", 0)));
        data.moondriftX = nbt.getDoubleOr("mdX", 0.0);
        data.moondriftY = nbt.getDoubleOr("mdY", 0.0);
        data.moondriftZ = nbt.getDoubleOr("mdZ", 0.0);
        data.thundercloudTicks = Math.max(0, nbt.getIntOr("tcTicks", 0));
        data.thundercloudX = nbt.getDoubleOr("tcX", 0.0);
        data.thundercloudY = nbt.getDoubleOr("tcY", 0.0);
        data.thundercloudZ = nbt.getDoubleOr("tcZ", 0.0);
        data.gcsim.hudGaugeLabel = nbt.getStringOr("gHudL", "");
        data.gcsim.hudGaugeValue = Math.max(0f, nbt.getFloatOr("gHudV", 0f));
        data.gcsim.hudGaugeMax = Math.max(1f, nbt.getFloatOr("gHudM", 100f));
        data.gcsim.hudGaugeRgb = nbt.getIntOr("gHudC", 0xFFFFFF);
        data.deployables.clear();
        if (nbt.contains("deps")) {
            ListTag depList = nbt.getListOrEmpty("deps");
            for (int i = 0; i < depList.size(); i++) {
                CompoundTag dt = depList.getCompoundOrEmpty(i);
                int rem = Math.max(0, dt.getIntOr("t", 0));
                if (rem <= 0) continue;
                data.deployables.add(new ActiveDeployable(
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

        data.ensureInitialized();
        return data;
    }
}
