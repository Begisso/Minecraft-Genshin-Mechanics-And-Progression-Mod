package com.genshincraft.mixin.client;

import com.genshincraft.client.ui.InlineIconTextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Enhances Minecraft's action-bar overlay notifications so ANY item or material mention
 * automatically renders with its crisp Minecraft/Genshin icon inline!
 */
@Mixin(Hud.class)
public abstract class HudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private Component overlayMessageString;

    @Shadow
    private int overlayMessageTime;

    @Inject(method = "extractOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void genshincraft$renderOverlayWithItemIcons(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (this.overlayMessageString == null || this.overlayMessageTime <= 0) return;
        String raw = this.overlayMessageString.getString();
        if (!InlineIconTextRenderer.hasAnyIcon(raw)) return;

        float alpha = Math.min(1.0f, this.overlayMessageTime / 20.0f);
        if (alpha <= 0.04f) {
            ci.cancel();
            return;
        }
        int centerX = g.guiWidth() / 2;
        int y = g.guiHeight() - 68;
        int maxW = Math.min(380, g.guiWidth() - 24);
        InlineIconTextRenderer.drawCenteredPill(g, this.minecraft.font, this.overlayMessageString, centerX, y, maxW, alpha);
        ci.cancel();
    }
}
