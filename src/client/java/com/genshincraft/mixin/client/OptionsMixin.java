package com.genshincraft.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Performs a safe one-time migration of existing vanilla options.txt profiles so Crouch becomes
 * Left Ctrl and Dash/Sprint becomes Left Shift without overwriting future manual user rebinds.
 */
@Mixin(Options.class)
public abstract class OptionsMixin {
    @Shadow @Final public KeyMapping keyShift;
    @Shadow @Final public KeyMapping keySprint;
    @Shadow @Final private File optionsFile;
    @Shadow public abstract void save();

    @Inject(method = "load", at = @At("RETURN"))
    private void genshincraft$migrateVanillaCrouchAndSprintOnce(CallbackInfo ci) {
        if (this.optionsFile == null || this.keyShift == null || this.keySprint == null) return;
        File gameDir = this.optionsFile.getParentFile();
        if (gameDir == null) return;
        File marker = new File(new File(gameDir, "config"), "genshincraft_ctrl_shift_v1.flag");
        if (marker.exists()) return;

        InputConstants.Key lShift = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LSHIFT);
        InputConstants.Key lCtrl = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LCONTROL);

        boolean changed = false;
        // Only migrate when the profile still has untouched vanilla Shift=Sneak + Ctrl=Sprint defaults!
        if (this.keyShift.matches(lShift) && this.keySprint.matches(lCtrl)) {
            this.keyShift.setKey(lCtrl);
            this.keySprint.setKey(lShift);
            KeyMapping.resetMapping();
            changed = true;
        }
        try {
            File parent = marker.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Files.writeString(marker.toPath(), "migrated=true\n", StandardCharsets.UTF_8);
        } catch (Exception ignored) {}

        if (changed) {
            this.save();
        }
    }
}
