package com.genshincraft.mixin.client;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Live-swaps the player's Minecraft skin to match the active Genshin character in slots 1-4!
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkinTextures", at = @At("HEAD"), cancellable = true)
    private void genshincraft$swapActiveCharacterSkin(CallbackInfoReturnable<SkinTextures> cir) {
        AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.player == self && ClientGenshinState.playerData != null) {
            CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
            if (active != null) {
                cir.setReturnValue(CharacterSkinManager.getSkinForCharacter(active.characterId));
            }
        }
    }
}
