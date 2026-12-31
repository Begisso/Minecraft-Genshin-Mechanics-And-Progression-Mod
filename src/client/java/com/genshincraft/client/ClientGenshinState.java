package com.genshincraft.client;

import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClientGenshinState {
    public static PlayerGenshinData playerData = new PlayerGenshinData();
    public static float shieldHp = 0f;
    public static float shieldMaxHp = 0f;
    public static Element shieldElement = Element.GEO;
    public static String shieldOwnerCharId = "";

    public record EntityAuraSnapshot(List<Element> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, int statusFlags,
                                     float shieldHp, float shieldMaxHp, Element shieldElement, long updatedMs) {
        public boolean hasShield() { return shieldHp > 0.05f && shieldMaxHp > 0.05f && shieldElement != null; }
        public boolean rooted() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_ROOTED) != 0; }
        public boolean ultraviolet() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_ULTRAVIOLET) != 0; }
        public boolean luminescent() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_LUMINESCENT) != 0; }
        public boolean disrupted() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_DISRUPTED) != 0; }
        public boolean withering() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_WITHERING) != 0; }
        public boolean purified() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_PURIFIED) != 0; }
        public boolean infrared() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_INFRARED) != 0; }
        public boolean photosynthesis() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_PHOTOSYNTHESIS) != 0; }
        public int lisaStacks() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_LISA_STACK_MASK) >>> com.genshincraft.network.GenshinNetworking.AURA_FLAG_LISA_STACK_SHIFT; }
        public boolean riptide() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_RIPTIDE) != 0; }
        public boolean huTaoBloom() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_HU_TAO_BLOOM) != 0; }
        public boolean yoimiyaBlaze() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_YOIMIYA_BLAZE) != 0; }
        public boolean yelanMarked() { return (statusFlags & com.genshincraft.network.GenshinNetworking.AURA_FLAG_YELAN_MARKED) != 0; }
    }

    public static final Map<Integer, EntityAuraSnapshot> ENTITY_AURAS = new HashMap<>();
    public static volatile List<com.genshincraft.network.GenshinNetworking.WorldZoneSnapshot> WORLD_ZONES = List.of();
    public static volatile List<com.genshincraft.network.GenshinNetworking.ArtifactTreeSnapshot> ARTIFACT_TREES = List.of();
    public static volatile List<com.genshincraft.network.GenshinNetworking.LegendHudEntry> NEARBY_LEGENDS = List.of();

    public static com.genshincraft.network.GenshinNetworking.LegendHudEntry findLegendForEntity(int entityId) {
        for (var e : NEARBY_LEGENDS) {
            if (e.leaderEntityId() == entityId || e.memberEntityIds().contains(entityId)) {
                return e;
            }
        }
        return null;
    }
    public static volatile com.genshincraft.network.GenshinNetworking.ShowcaseBannerPayload showcaseBanner = null;
    public static volatile boolean abyssalMoonActive = false;
    public static volatile int inventoryCurrentPage = 0;
    public static volatile int inventoryTotalPages = 1;
    public static volatile long backgroundPageMora = 0L;
    public static volatile int backgroundPageCopperIngots = 0;
    /** Suppresses vanilla LocalPlayer.hurtTo() damage camera shake & red flash during character/team swaps! */
    public static volatile long suppressHealthShakeUntilMs = 0L;
    public static volatile String lastSyncedActiveCharId = "";
    public static volatile float lastSyncedMaxHp = -1f;

    public static void suppressHealthShake(long durationMs) {
        suppressHealthShakeUntilMs = Math.max(suppressHealthShakeUntilMs, System.currentTimeMillis() + durationMs);
    }

    public static boolean shouldSuppressHealthShake() {
        return System.currentTimeMillis() < suppressHealthShakeUntilMs;
    }

    public static final class FloatingPopup {
        public final double x, y, z;
        public final String text;
        public final int argbColor;
        public final boolean crit;
        public final boolean reaction;
        public final long createdMs;

        public FloatingPopup(double x, double y, double z, String text, int argbColor, boolean crit, boolean reaction) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.text = text;
            this.argbColor = argbColor;
            this.crit = crit;
            this.reaction = reaction;
            this.createdMs = System.currentTimeMillis();
        }
    }

    public static final class BloomFlash {
        public final double x, y, z;
        public final int rgbColor;
        public final float radius;
        public final long createdMs;

        public BloomFlash(double x, double y, double z, int rgbColor, float radius) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.rgbColor = rgbColor;
            this.radius = radius;
            this.createdMs = System.currentTimeMillis();
        }
    }

    public static final class ActiveSkillVfx {
        public final int kind;
        public final double x, y, z;
        public final float yawRad, pitchRad;
        public final float radius;
        public final long durationMs;
        public final int rgbColor;
        public final int variant;
        public final long createdMs;

        public ActiveSkillVfx(int kind, double x, double y, double z, float yawRad, float pitchRad,
                              float radius, float durationSec, int rgbColor, int variant) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yawRad = yawRad;
            this.pitchRad = pitchRad;
            this.radius = radius;
            this.durationMs = Math.max(120L, (long) (durationSec * 1000.0f));
            this.rgbColor = rgbColor & 0xFFFFFF;
            this.variant = variant;
            this.createdMs = System.currentTimeMillis();
        }
    }

    public record ClamBubbleState(long startMs, long expiryMs) {}

    public static final List<FloatingPopup> POPUPS = new ArrayList<>();
    public static final List<BloomFlash> BLOOM_FLASHES = new ArrayList<>();
    public static final List<ActiveSkillVfx> ACTIVE_VFX = new ArrayList<>();
    public static final List<ActiveSkillVfx> ABYSSAL_PORTALS = new ArrayList<>();
    /** Active floaty Ocean-Hued Clam (Sea-Dyed Foam) bubbles attached to players by entity ID! */
    public static final Map<Integer, ClamBubbleState> CLAM_BUBBLES = new java.util.concurrent.ConcurrentHashMap<>();
    public static CompoundTag lastWishResult = null;
    public static long lastWishResultTimeMs = 0L;

    // Live Hold-Skill & Nahida/Charlotte Camera Viewfinder state
    public static boolean skillHoldActive = false;
    public static int skillHoldTicks = 0;
    public static boolean burstHoldActive = false;
    public static int burstHoldTicks = 0;
    public static boolean viewfinderActive = false;
    public static String viewfinderCharId = "";
    public static final Set<Integer> viewfinderLockedIds = new LinkedHashSet<>();

        // Live Hold-Attack Morph/Beam, Bow Aimed-Shot Charge & Hold-Run Alternate Sprint state
    public static boolean activeHoldAttackChannel = false;
    public static boolean activeAlternateSprint = false;
    public static int sprintHoldTicks = 0;
    public static boolean bowChargeActive = false;
    public static int bowChargeTicks = 0;
    public static int bowChargeRequiredTicks = com.genshincraft.character.HoldAttackAndSprintRules.BASE_BOW_CHARGE_TICKS;
    public static String bowChargeSpeedupLabel = "";
    public static boolean bowChargeReadySoundPlayed = false;

    public static float getBowChargeProgress() {
        if (!bowChargeActive) return 0.0f;
        return Math.min(1.0f, bowChargeTicks / (float) Math.max(1, bowChargeRequiredTicks));
    }

    // Live 3D Weapon & Genshin Combat Animation timers (client-visual only)
    public static long barbaraSkillCastStartMs = 0L;
    public static long lastGenshinAttackMs = 0L;
    public static int genshinComboStep = 0;
    public static boolean lastAttackWasCharged = false;
    public static long lastGenshinSkillMs = 0L;
    public static long lastGenshinBurstMs = 0L;
    public static long lastWeaponDrawnMs = 0L;

    // Authentic Genshin Elemental Burst Animation Lock & 3rd-Person Close-Up Camera state
    public static long burstCinematicStartMs = 0L;
    public static long burstCinematicEndMs = 0L;
    public static float burstCinematicYaw = 0f;
    public static int burstCinematicColor = 0xFFFFFF;
    public static String burstCinematicCharId = "";

    // World Statues of the Seven registry (synced from server) & live Oculi Compass beacon!
    public static com.genshincraft.data.GenshinWorldData worldStatues = new com.genshincraft.data.GenshinWorldData();
    public static boolean compassTargetActive = false;
    public static Element compassElement = Element.ANEMO;
    public static int compassX = 0, compassY = 0, compassZ = 0;
    public static String compassDimId = "";
    public static long compassUpdatedMs = 0L;

    private ClientGenshinState() {}

    public static void setCompassTarget(boolean active, String elId, int x, int y, int z, String dimId) {
        compassTargetActive = active;
        if (active) {
            Element el = Element.fromId(elId);
            compassElement = (el == Element.PHYSICAL) ? Element.ANEMO : el;
            compassX = x;
            compassY = y;
            compassZ = z;
            compassDimId = dimId == null ? "" : dimId;
            compassUpdatedMs = System.currentTimeMillis();
        }
    }

    public static boolean hasActiveCompassTarget(String currentDimId) {
        if (!compassTargetActive) return false;
        if (System.currentTimeMillis() - compassUpdatedMs > 90_000L) {
            compassTargetActive = false;
            return false;
        }
        return compassDimId.isEmpty() || compassDimId.equals(currentDimId);
    }

    public static void triggerAttackAnim(boolean charged) {
        long now = System.currentTimeMillis();
        // Match server attack cooldown (~340ms) so fast clicks never desync client combo step ahead of server audio/VFX!
        if (!charged && now - lastGenshinAttackMs < 320L) {
            return;
        }
        if (charged) {
            lastGenshinAttackMs = now;
            lastAttackWasCharged = true;
            lastWeaponDrawnMs = now;
            return;
        }
        // Match server comboResetTicks (35 ticks = 1750ms)!
        if (now - lastGenshinAttackMs > 1750L || lastAttackWasCharged) {
            genshinComboStep = 0;
        } else {
            genshinComboStep = (genshinComboStep + 1) & 3;
        }
        lastGenshinAttackMs = now;
        lastAttackWasCharged = false;
        lastWeaponDrawnMs = now;
    }

    /** Authoritatively locks client combo step to server hitStep so pose, VFX & audio stay 100% synchronized! */
    public static void syncComboStepFromServer(int hitStep) {
        genshinComboStep = Math.floorMod(hitStep, 4);
        lastAttackWasCharged = false;
        lastGenshinAttackMs = System.currentTimeMillis();
        lastWeaponDrawnMs = lastGenshinAttackMs;
    }

    public static void triggerSkillAnim() {
        long now = System.currentTimeMillis();
        lastGenshinSkillMs = now;
        lastWeaponDrawnMs = now;
    }

    public static void triggerBurstAnim() {
        long now = System.currentTimeMillis();
        lastGenshinBurstMs = now;
        lastWeaponDrawnMs = now;
    }

    public static void triggerBurstCinematic(float playerYaw, String charId, int elementRgb, int durationTicks) {
        // Ultimate animation, burst close-up camera, and invulnerability removed.
    }

    public static boolean isBurstCinematicActive() {
        return false;
    }

    public static float getBurstCinematicProgress() {
        return 1.0f;
    }

    public static boolean isLocalPlayerBurstLocked() {
        return false;
    }

    public static boolean isWeaponDrawn(boolean inCombatSlot) {
        if (!inCombatSlot) return false;
        long now = System.currentTimeMillis();
        if (activeHoldAttackChannel || skillHoldActive || bowChargeActive) return true;
        if (now - lastWeaponDrawnMs < 5500L) return true;
        return playerData != null && playerData.combatSwapLockTicks > 0;
    }

    public static void clearSkillHoldState() {
        skillHoldActive = false;
        skillHoldTicks = 0;
        viewfinderActive = false;
        viewfinderCharId = "";
        viewfinderLockedIds.clear();
    }

    public static void clearHoldAndSprintState() {
        activeHoldAttackChannel = false;
        activeAlternateSprint = false;
        sprintHoldTicks = 0;
        bowChargeActive = false;
        bowChargeTicks = 0;
        bowChargeRequiredTicks = com.genshincraft.character.HoldAttackAndSprintRules.BASE_BOW_CHARGE_TICKS;
        bowChargeSpeedupLabel = "";
        bowChargeReadySoundPlayed = false;
    }

    public static void updatePlayer(CompoundTag dataTag, int activeSlot, float sHp, float sMax, String sEl, String sOwner) {
        if (dataTag != null && dataTag.getBooleanOr(PlayerGenshinData.DELTA_TAG_KEY, false)
                && playerData != null && !playerData.roster.isEmpty()) {
            playerData.applyRuntimeHudNbt(dataTag);
        } else {
            playerData = PlayerGenshinData.fromNbt(dataTag);
        }
        playerData.activePartyIndex = Math.max(0, Math.min(3, activeSlot));
        shieldHp = sHp;
        shieldMaxHp = sMax;
        shieldElement = Element.fromId(sEl);
        shieldOwnerCharId = sOwner == null ? "" : sOwner;
    }

    public static void updateEntityAura(int entityId, List<String> auraIds, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, int statusFlags,
                                        float shHp, float shMax, String shEl) {
        List<Element> list = new ArrayList<>(auraIds.size());
        for (String id : auraIds) list.add(Element.fromId(id));
        Element parsedShEl = (shEl != null && !shEl.isEmpty()) ? Element.fromId(shEl) : null;
        boolean hasSh = shHp > 0.05f && shMax > 0.05f && parsedShEl != null;
        if (list.isEmpty() && !frozen && !quickened && !burning && !stunned && !seedMarked && statusFlags == 0 && !hasSh) {
            ENTITY_AURAS.remove(entityId);
        } else {
            ENTITY_AURAS.put(entityId, new EntityAuraSnapshot(list, frozen, quickened, burning, stunned, seedMarked, statusFlags,
                    hasSh ? shHp : 0f, hasSh ? shMax : 0f, hasSh ? parsedShEl : null, System.currentTimeMillis()));
        }
    }

    public static boolean isEntityRooted(int entityId) {
        EntityAuraSnapshot snap = ENTITY_AURAS.get(entityId);
        return snap != null && snap.rooted();
    }

    public static int getEntityStatusFlags(int entityId) {
        EntityAuraSnapshot snap = ENTITY_AURAS.get(entityId);
        return snap != null ? snap.statusFlags() : 0;
    }

    public static void updateWorldZones(List<com.genshincraft.network.GenshinNetworking.WorldZoneSnapshot> zones) {
        WORLD_ZONES = zones == null ? List.of() : List.copyOf(zones);
    }

    public static EntityAuraSnapshot getEntityAura(int entityId) {
        return ENTITY_AURAS.get(entityId);
    }

    public static boolean isEntityFrozen(int entityId) {
        EntityAuraSnapshot snap = ENTITY_AURAS.get(entityId);
        return snap != null && snap.frozen();
    }

    public static boolean isEntityStunned(int entityId) {
        EntityAuraSnapshot snap = ENTITY_AURAS.get(entityId);
        return snap != null && snap.stunned();
    }

    public static void addPopup(double x, double y, double z, String text, int color, boolean crit, boolean reaction) {
        if (POPUPS.size() > 80) POPUPS.remove(0);
        POPUPS.add(new FloatingPopup(x, y, z, text, color, crit, reaction));
    }

    public static void addBloomFlash(double x, double y, double z, int rgbColor, float radius) {
        if (BLOOM_FLASHES.size() > 32) BLOOM_FLASHES.remove(0);
        BLOOM_FLASHES.add(new BloomFlash(x, y, z, rgbColor, radius));
    }

    public static void addSkillVfx(int kind, double x, double y, double z, float yawRad, float pitchRad,
                                   float radius, float durationSec, int rgbColor, int variant) {
        if (kind == com.genshincraft.network.GenshinNetworking.SkillVfxPayload.ABYSSAL_SPAWN_PORTAL) {
            if (ABYSSAL_PORTALS.size() >= 128) ABYSSAL_PORTALS.remove(0);
            ABYSSAL_PORTALS.add(new ActiveSkillVfx(kind, x, y, z, yawRad, pitchRad, radius, durationSec, rgbColor, variant));
            return;
        }
        if (kind == com.genshincraft.network.GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_SPAWN) {
            long now = System.currentTimeMillis();
            long durMs = Math.max(500L, (long) (durationSec * 1000.0f));
            CLAM_BUBBLES.put(variant, new ClamBubbleState(now, now + durMs));
            return;
        }
        if (kind == com.genshincraft.network.GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_POP) {
            CLAM_BUBBLES.remove(variant);
        }
        if (ACTIVE_VFX.size() > 96) ACTIVE_VFX.remove(0);
        ACTIVE_VFX.add(new ActiveSkillVfx(kind, x, y, z, yawRad, pitchRad, radius, durationSec, rgbColor, variant));
        if (kind == com.genshincraft.network.GenshinNetworking.SkillVfxPayload.BARBARA_SKILL_BURST) {
            barbaraSkillCastStartMs = System.currentTimeMillis();
        }
    }

    public static void pruneExpired() {
        long now = System.currentTimeMillis();
        Iterator<FloatingPopup> it = POPUPS.iterator();
        while (it.hasNext()) {
            if (now - it.next().createdMs > 1350L) it.remove();
        }
        BLOOM_FLASHES.removeIf(f -> now - f.createdMs > 460L);
        ACTIVE_VFX.removeIf(v -> now - v.createdMs > v.durationMs);
        ABYSSAL_PORTALS.removeIf(p -> now - p.createdMs > p.durationMs);
        CLAM_BUBBLES.entrySet().removeIf(e -> now > e.getValue().expiryMs() + 200L);
        ENTITY_AURAS.entrySet().removeIf(e -> now - e.getValue().updatedMs() > 8000L);
    }

    public static void reset() {
        playerData = new PlayerGenshinData();
        shieldHp = 0f;
        shieldMaxHp = 0f;
        shieldOwnerCharId = "";
        ENTITY_AURAS.clear();
        WORLD_ZONES = List.of();
        NEARBY_LEGENDS = List.of();
        POPUPS.clear();
        BLOOM_FLASHES.clear();
        ACTIVE_VFX.clear();
        ABYSSAL_PORTALS.clear();
        CLAM_BUBBLES.clear();
        clearSkillHoldState();
        clearHoldAndSprintState();
        lastGenshinAttackMs = 0L;
        genshinComboStep = 0;
        lastAttackWasCharged = false;
        lastGenshinSkillMs = 0L;
        barbaraSkillCastStartMs = 0L;
        lastGenshinBurstMs = 0L;
        lastWeaponDrawnMs = 0L;
        burstCinematicStartMs = 0L;
        burstCinematicEndMs = 0L;
        burstCinematicCharId = "";
        worldStatues = new com.genshincraft.data.GenshinWorldData();
        compassTargetActive = false;
        lastWishResult = null;
        inventoryCurrentPage = 0;
        inventoryTotalPages = 1;
        backgroundPageMora = 0L;
        backgroundPageCopperIngots = 0;
    }
}
