package com.genshincraft.client.sound;

import com.genshincraft.sound.GenshinSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/**
 * Plays crisp stereo Genshin Impact UI / Menu sounds directly on the Minecraft client SoundManager.
 * Enforces single-channel non-overlapping playback for level-up / ascension / upgrade fanfares so
 * multiple progression sounds can never play simultaneously!
 */
public final class GenshinClientSounds {
    public static final long PROGRESSION_MIN_GAP_MS = 650L;

    private static SoundInstance activeProgressionSound = null;
    private static long lastProgressionSoundMs = 0L;

    private GenshinClientSounds() {}

    public static void playUi(SoundEvent event) {
        playUi(event, 0.85f, 1.0f);
    }

    public static void playUi(SoundEvent event, float volume, float pitch) {
        if (event == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event), pitch, volume));
    }

    /** Pure testable guard ensuring progression sounds (level-up, ascension, talent, forge) never overlap. */
    public static boolean canPlayProgressionSound(boolean previousStillActive, long nowMs, long lastPlayedMs) {
        if (previousStillActive) return false;
        return (nowMs - lastPlayedMs) >= PROGRESSION_MIN_GAP_MS;
    }

    /** Plays a progression fanfare strictly one at a time (never overlaps or stacks with another). */
    public static void playProgressionExclusive(SoundEvent event, float volume, float pitch) {
        if (event == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) return;
        SoundManager sm = mc.getSoundManager();
        long now = System.currentTimeMillis();
        boolean prevActive = activeProgressionSound != null && sm.isActive(activeProgressionSound);
        if (!canPlayProgressionSound(prevActive, now, lastProgressionSoundMs)) {
            return;
        }
        SimpleSoundInstance inst = SimpleSoundInstance.forUI(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event), pitch, volume);
        activeProgressionSound = inst;
        lastProgressionSoundMs = now;
        sm.play(inst);
    }

    /** Plays a server-confirmed UI progression sound by key without overlapping. */
    public static void playByKey(String soundKey) {
        if (soundKey == null || soundKey.isEmpty()) return;
        switch (soundKey) {
            case "level_up" -> playProgressionExclusive(GenshinSounds.UI_LEVEL_UP, 0.85f, 1.0f);
            case "ascend" -> playProgressionExclusive(GenshinSounds.UI_ASCEND, 0.90f, 1.0f);
            case "talent_upgrade" -> playProgressionExclusive(GenshinSounds.UI_TALENT_UPGRADE, 0.85f, 1.0f);
            case "forge" -> playProgressionExclusive(GenshinSounds.UI_FORGE, 0.85f, 1.0f);
            case "constellation" -> playProgressionExclusive(GenshinSounds.UI_CONSTELLATION, 0.85f, 1.05f);
            case "artifact_equip" -> playUi(GenshinSounds.UI_ARTIFACT_EQUIP, 0.85f, 1.0f);
            case "confirm" -> playProgressionExclusive(GenshinSounds.UI_CONFIRM, 0.85f, 1.0f);
            default -> playUi(GenshinSounds.UI_CONFIRM, 0.80f, 1.0f);
        }
    }
}
