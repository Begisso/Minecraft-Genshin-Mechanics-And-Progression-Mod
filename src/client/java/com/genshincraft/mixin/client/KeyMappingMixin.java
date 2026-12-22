package com.genshincraft.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sets Genshin Impact default movement controls:
 * - Default Crouch (key.sneak) = Left Ctrl
 * - Default Dash / Sprint (key.sprint) = Left Shift
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow @Final private String name;
    @Mutable @Shadow @Final private InputConstants.Key defaultKey;
    @Shadow protected InputConstants.Key key;

    @Inject(
            method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;I)V",
            at = @At("RETURN")
    )
    private void genshincraft$swapDefaultSneakAndSprint(String name, InputConstants.Type type, int keyCode,
                                                        KeyMapping.Category category, int order, CallbackInfo ci) {
        if ("key.sneak".equals(this.name)) {
            InputConstants.Key lCtrl = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LCONTROL);
            this.defaultKey = lCtrl;
            this.key = lCtrl;
            KeyMapping.resetMapping();
        } else if ("key.sprint".equals(this.name)) {
            InputConstants.Key lShift = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LSHIFT);
            this.defaultKey = lShift;
            this.key = lShift;
            KeyMapping.resetMapping();
        }
    }
}
