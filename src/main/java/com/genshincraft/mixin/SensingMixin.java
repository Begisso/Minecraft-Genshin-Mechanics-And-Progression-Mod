package com.genshincraft.mixin;

import com.genshincraft.world.LocalLegendManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows Local Legends (and their paired twins/copies/summons) to sense, aggro, and track targets
 * cleanly THROUGH WALLS without line-of-sight occlusion breaking their pursuit!
 */
@Mixin(Sensing.class)
public abstract class SensingMixin {
    @Shadow
    @Final
    private Mob mob;

    @Inject(method = "hasLineOfSight", at = @At("HEAD"), cancellable = true)
    private void genshincraft$localLegendAggroThroughWalls(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (this.mob != null && entity != null && LocalLegendManager.isLocalLegend(this.mob)) {
            cir.setReturnValue(true);
        }
    }
}
