package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void genshincraft$swapActiveCharacterSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player == self && ClientGenshinState.playerData != null) {
            CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
            if (active != null) {
                boolean alt = active.useAlternateSkin && active.hasUnlockedAlternateSkin();
                cir.setReturnValue(CharacterSkinManager.getSkinForCharacter(active.characterId, alt));
            }
        }
    }
}
