package com.genshincraft.mixin;

import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Maps all Genshin Impact Character & Food Stamina consumption reduction effects directly
 * into Minecraft's Hunger exhaustion system (sprinting, swimming, climbing, gliding,
 * Barbara Melody Loop, Diona Shield, Anemo Resonance, and Stamina-category Foods).
 */
@Mixin(Player.class)
public abstract class PlayerExhaustionMixin {

    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float genshincraft$applyGenshinStaminaToHungerExhaustion(float exhaustion) {
        if (exhaustion <= 0f) return exhaustion;
        if ((Object) this instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            float mult = CharacterSpecialPassives.computeHungerExhaustionMultiplier(sp, data);
            return exhaustion * mult;
        }
        return exhaustion;
    }
}
