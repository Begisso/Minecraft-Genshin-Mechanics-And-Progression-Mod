package com.genshincraft.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/**
 * Plays crisp stereo Genshin Impact UI / Menu sounds directly on the Minecraft client SoundManager.
 */
public final class GenshinClientSounds {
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
}
