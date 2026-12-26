package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.ElementalCombatEngine;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents Frozen Shulkers from teleporting away when hit while encased in Cryo + Hydro Freeze.
 */
@Mixin(Shulker.class)
public abstract class ShulkerFreezeMixin {

    @Inject(method = "teleportSomewhere", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockShulkerTeleportWhileFrozen(CallbackInfoReturnable<Boolean> cir) {
        Shulker self = (Shulker) (Object) this;
        if (self.isDeadOrDying()) return;
        AuraState aura = GenshinAttachments.getAuraIfPresent(self);
        if (aura != null && aura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(self)) {
            cir.setReturnValue(false);
        }
    }
}
