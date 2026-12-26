package com.genshincraft.mixin.client;

import com.genshincraft.client.ui.InlineIconTextRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Renders the official Artifact Set Flower icon directly inside focused/open Minecraft chat lines for Artifact Tree announcements! */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess")
public abstract class ChatFocusedGraphicsAccessMixin {
    @Shadow @Final private GuiGraphicsExtractor graphics;

    @Inject(method = "handleMessage", at = @At("RETURN"))
    private void genshincraft$drawFocusedChatArtifactIcon(int y, float alpha, FormattedCharSequence line, CallbackInfoReturnable<Boolean> cir) {
        InlineIconTextRenderer.drawChatLineArtifactIcon(this.graphics, line, y, alpha);
    }
}
