package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Colors the glowing highlight outline vivid Ultraviolet violet (#CC55FF) on targets afflicted by
 * Photo + Electro (Ultraviolet)!
 */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void genshincraft$ultravioletOutlineColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if ((ClientGenshinState.getEntityStatusFlags(self.getId()) & GenshinNetworking.AURA_FLAG_ULTRAVIOLET) != 0) {
            cir.setReturnValue(0xCC55FF);
        }
    }
}
