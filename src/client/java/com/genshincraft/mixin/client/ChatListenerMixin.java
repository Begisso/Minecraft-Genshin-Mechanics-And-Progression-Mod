package com.genshincraft.mixin.client;

import com.genshincraft.client.ui.InlineIconTextRenderer;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mirrors GenshinCraft system notifications (drops, boss billets, tree rewards, domain clears,
 * sleep revives, ascension unlocks) into the rich inline-icon toast feed so every item mention
 * displays with its crisp icon right on screen!
 */
@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
    @Inject(method = "handleSystemMessage", at = @At("HEAD"))
    private void genshincraft$mirrorItemNotifications(Component message, boolean overlay, CallbackInfo ci) {
        if (!overlay && message != null) {
            InlineIconTextRenderer.pushSystemToast(message);
        }
    }
}
