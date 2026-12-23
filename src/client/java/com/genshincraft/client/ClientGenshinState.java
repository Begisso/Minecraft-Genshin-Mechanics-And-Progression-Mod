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

    public record EntityAuraSnapshot(List<Element> auras, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked, long updatedMs) {}

    public static final Map<Integer, EntityAuraSnapshot> ENTITY_AURAS = new HashMap<>();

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

    public static final List<FloatingPopup> POPUPS = new ArrayList<>();
    public static final List<BloomFlash> BLOOM_FLASHES = new ArrayList<>();
    public static final List<ActiveSkillVfx> ACTIVE_VFX = new ArrayList<>();
    public static CompoundTag lastWishResult = null;
    public static long lastWishResultTimeMs = 0L;

    // Live Hold-Skill & Nahida/Charlotte Camera Viewfinder state
    public static boolean skillHoldActive = false;
    public static int skillHoldTicks = 0;
    public static boolean viewfinderActive = false;
    public static String viewfinderCharId = "";
    public static final Set<Integer> viewfinderLockedIds = new LinkedHashSet<>();

    // Live Hold-Attack Morph/Beam & Hold-Run Alternate Sprint state
    public static boolean activeHoldAttackChannel = false;
    public static boolean activeAlternateSprint = false;
    public static int sprintHoldTicks = 0;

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
        long now = System.currentTimeMillis();
        long durMs = Math.max(900L, durationTicks * 50L);
        burstCinematicStartMs = now;
        burstCinematicEndMs = now + durMs;
        burstCinematicYaw = playerYaw;
        burstCinematicCharId = charId == null ? "" : charId;
        burstCinematicColor = elementRgb & 0xFFFFFF;
        lastGenshinBurstMs = now;
        lastWeaponDrawnMs = now;
    }

    public static boolean isBurstCinematicActive() {
        return System.currentTimeMillis() < burstCinematicEndMs;
    }

    public static float getBurstCinematicProgress() {
        long dur = Math.max(1L, burstCinematicEndMs - burstCinematicStartMs);
        long elapsed = System.currentTimeMillis() - burstCinematicStartMs;
        return Math.max(0.0f, Math.min(1.0f, elapsed / (float) dur));
    }

    public static boolean isLocalPlayerBurstLocked() {
        return isBurstCinematicActive() || (playerData != null && playerData.burstAnimTicks > 0);
    }

    public static boolean isWeaponDrawn(boolean inCombatSlot) {
        if (!inCombatSlot) return false;
        long now = System.currentTimeMillis();
        if (activeHoldAttackChannel || skillHoldActive) return true;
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
    }

    public static void updatePlayer(CompoundTag dataTag, int activeSlot, float sHp, float sMax, String sEl) {
        playerData = PlayerGenshinData.fromNbt(dataTag);
        playerData.activePartyIndex = Math.max(0, Math.min(3, activeSlot));
        shieldHp = sHp;
        shieldMaxHp = sMax;
        shieldElement = Element.fromId(sEl);
    }

    public static void updateEntityAura(int entityId, List<String> auraIds, boolean frozen, boolean quickened, boolean burning, boolean stunned, boolean seedMarked) {
        List<Element> list = new ArrayList<>(auraIds.size());
        for (String id : auraIds) list.add(Element.fromId(id));
        if (list.isEmpty() && !frozen && !quickened && !burning && !stunned && !seedMarked) {
            ENTITY_AURAS.remove(entityId);
        } else {
            ENTITY_AURAS.put(entityId, new EntityAuraSnapshot(list, frozen, quickened, burning, stunned, seedMarked, System.currentTimeMillis()));
        }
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
        ENTITY_AURAS.entrySet().removeIf(e -> now - e.getValue().updatedMs() > 8000L);
    }

    public static void reset() {
        playerData = new PlayerGenshinData();
        shieldHp = 0f;
        shieldMaxHp = 0f;
        ENTITY_AURAS.clear();
        POPUPS.clear();
        BLOOM_FLASHES.clear();
        ACTIVE_VFX.clear();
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
    }
}
