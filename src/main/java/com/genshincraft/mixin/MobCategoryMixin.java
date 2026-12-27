package com.genshincraft.mixin;

import com.genshincraft.world.AbyssalMoonManager;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Multiplies the hostile MONSTER spawn cap (global & local per-player) by 5x during the weekly Abyssal Moon!
 */
@Mixin(MobCategory.class)
public abstract class MobCategoryMixin {

    @Inject(method = "getMaxInstancesPerChunk", at = @At("RETURN"), cancellable = true)
    private void genshincraft$boostMonsterCapUnderAbyssalMoon(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == MobCategory.MONSTER && AbyssalMoonManager.isSpawnCapBoostActive()) {
            cir.setReturnValue(cir.getReturnValue() * AbyssalMoonManager.HOSTILE_SPAWN_CAP_MULTIPLIER);
        }
    }
}
